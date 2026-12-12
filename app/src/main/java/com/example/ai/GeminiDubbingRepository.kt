package com.example.ai

import android.content.Context
import android.net.Uri
import android.util.Log
import com.example.model.DubDialogueLine
import com.example.model.DubVoiceType
import com.example.model.VideoMetadata
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.InlineDataPart
import com.google.firebase.ai.type.PublicPreviewAPI
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.RequestTimeoutException
import com.google.firebase.ai.type.ResponseModality
import com.google.firebase.ai.type.Schema
import com.google.firebase.ai.type.ServerException
import com.google.firebase.ai.type.SpeechConfig
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.Voice
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.thinkingConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import org.json.JSONObject
import java.io.File
import java.util.UUID

private const val TAG = "GeminiDubbingRepo"
private const val PRIMARY_TIMEOUT_MS = 25_000L
private const val FALLBACK_TIMEOUT_MS = 35_000L
private const val MAX_INLINE_MEDIA_BYTES = 14L * 1024L * 1024L

private val TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:429|503|504)\\b")
private val NON_TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:400|401|403)\\b")
private val TRANSIENT_SERVER_ERROR_PHRASES = listOf(
    "unavailable",
    "overloaded",
    "high demand",
    "resource exhausted",
    "resource_exhausted",
    "quota",
    "rate limit",
    "too many requests",
    "deadline exceeded"
)

data class SynthesizedAudioData(
    val bytes: ByteArray,
    val mimeType: String
)

class GeminiDubbingRepository(private val context: Context) {

    private val scriptSchema = Schema.obj(
        properties = mapOf(
            "lines" to Schema.array(
                description = "Timed dialogue lines translated into concise natural target language matching speaker timing and gender",
                items = Schema.obj(
                    properties = mapOf(
                        "startMs" to Schema.integer(description = "Dialogue start time in milliseconds"),
                        "endMs" to Schema.integer(description = "Dialogue end time in milliseconds"),
                        "speakerLabel" to Schema.string(description = "Short speaker tag in Bengali like নায়ক, নায়িকা, ভিলেন, বর্ণনাকারী"),
                        "voiceType" to Schema.enumeration(
                            values = listOf("MALE_DEEP", "MALE_NORMAL", "FEMALE_SOFT", "FEMALE_EXPRESSIVE", "NARRATOR"),
                            description = "Speaker voice profile matching gender and tone"
                        ),
                        "originalText" to Schema.string(description = "Brief transcript of what was spoken in original language"),
                        "translatedText" to Schema.string(description = "Concise, natural spoken dialogue in the requested target language timed to fit inside startMs..endMs")
                    )
                )
            )
        )
    )

    private fun createScriptConfig(level: ThinkingLevel) = generationConfig {
        responseMimeType = "application/json"
        responseSchema = scriptSchema
        maxOutputTokens = 4096
        thinkingConfig = thinkingConfig {
            thinkingLevel = level
        }
    }

    private val primaryScriptModel: GenerativeModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-4-hydrogen",
            generationConfig = createScriptConfig(ThinkingLevel.LOW)
        )
    }

    private val fallbackScriptModel: GenerativeModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-3.5-flash-lite",
            generationConfig = createScriptConfig(ThinkingLevel.MINIMAL)
        )
    }

    @OptIn(PublicPreviewAPI::class)
    private fun createTtsModel(voiceName: String): GenerativeModel =
        Firebase.ai.generativeModel(
            modelName = "gemini-3.1-flash-tts-preview",
            generationConfig = generationConfig {
                responseModalities = listOf(ResponseModality.AUDIO)
                speechConfig = SpeechConfig(voice = Voice(voiceName))
            }
        )

    private fun isTransientAiFailure(e: Exception): Boolean {
        if (e is RequestTimeoutException || e is QuotaExceededException) return true
        if (e is ServerException) {
            val message = e.message.orEmpty().lowercase()
            if ("app check" in message || NON_TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message)) {
                return false
            }
            return TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message) ||
                TRANSIENT_SERVER_ERROR_PHRASES.any { phrase -> phrase in message }
        }
        return false
    }

    private suspend fun <T> runScriptWithFallback(
        block: suspend (GenerativeModel) -> T
    ): T {
        try {
            return withTimeout(PRIMARY_TIMEOUT_MS) { block(primaryScriptModel) }
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            Log.w(TAG, "Primary dubbing script model timed out; falling back", e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!isTransientAiFailure(e)) throw e
            Log.w(TAG, "Primary dubbing script model hit transient error; falling back", e)
        }
        return withTimeout(FALLBACK_TIMEOUT_MS) { block(fallbackScriptModel) }
    }

    suspend fun extractTimedDubScript(
        videoUri: Uri,
        extractedAudioFile: File?,
        metadata: VideoMetadata,
        targetLanguageName: String
    ): List<DubDialogueLine> {
        val durationMs = metadata.durationMs.coerceAtLeast(1_000L)

        val mediaPayload: Pair<ByteArray, String> = withContext(Dispatchers.IO) {
            val videoBytes = if (metadata.fileSizeBytes in 1..MAX_INLINE_MEDIA_BYTES) {
                context.contentResolver.openInputStream(videoUri)?.use { it.readBytes() }
            } else null

            if (videoBytes != null && videoBytes.size <= MAX_INLINE_MEDIA_BYTES) {
                videoBytes to "video/mp4"
            } else if (extractedAudioFile != null && extractedAudioFile.exists() && extractedAudioFile.length() <= MAX_INLINE_MEDIA_BYTES) {
                extractedAudioFile.readBytes() to "audio/mp4"
            } else {
                null
            }
        } ?: throw IllegalStateException("ভিডিও বা অডিও ফাইলটি AI বিশ্লেষণের জন্য অনেক বড়। অনুগ্রহ করে ৩০-৯০ সেকেন্ডের ক্লিপ ব্যবহার করুন।")

        val prompt = buildString {
            appendLine("You are an expert multilingual movie/video dubbing director.")
            appendLine("Listen carefully to the attached audio/video (total duration: $durationMs ms).")
            appendLine("Identify every spoken dialogue turn (whether originally Hindi, English, Bengali, or any other language) with accurate startMs and endMs timestamps.")
            appendLine("Detect each speaker's gender and tone and assign voiceType from: MALE_DEEP, MALE_NORMAL, FEMALE_SOFT, FEMALE_EXPRESSIVE, NARRATOR.")
            appendLine("Translate each dialogue into natural, expressive spoken $targetLanguageName (written in native script of $targetLanguageName) that is concise enough to be spoken comfortably within [startMs..endMs].")
            appendLine("Ensure lines are ordered by startMs, never exceed $durationMs ms, and do not overlap.")
            appendLine("If there is no speech in the video, return an empty lines array.")
        }

        val inputContent = content {
            text(prompt)
            inlineData(mediaPayload.first, mediaPayload.second)
        }

        val jsonString = runScriptWithFallback { model ->
            val buffer = StringBuilder()
            model.generateContentStream(inputContent).collect { chunk ->
                val delta = chunk.text
                if (!delta.isNullOrEmpty()) buffer.append(delta)
            }
            buffer.toString()
        }

        if (jsonString.isBlank()) {
            throw IllegalStateException("AI থেকে ডাবিং স্ক্রিপ্ট পাওয়া যায়নি।")
        }

        return parseDubScript(jsonString, durationMs)
    }

    suspend fun synthesizeLineWithGeminiTts(
        text: String,
        voiceType: DubVoiceType,
        targetLanguageName: String
    ): SynthesizedAudioData? {
        return try {
            withTimeout(22_000L) {
                val ttsModel = createTtsModel(voiceType.geminiVoiceName)
                val prompt = "Speak this $targetLanguageName movie dubbing dialogue naturally with fitting emotion, speaking only the dialogue words: $text"
                val response = ttsModel.generateContent(prompt)
                val parts = response.candidates.firstOrNull()?.content?.parts.orEmpty()
                val audioPart = parts.filterIsInstance<InlineDataPart>().firstOrNull()
                if (audioPart != null && audioPart.inlineData.isNotEmpty()) {
                    SynthesizedAudioData(
                        bytes = audioPart.inlineData,
                        mimeType = audioPart.mimeType
                    )
                } else {
                    null
                }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "Gemini TTS failed for voice=${voiceType.geminiVoiceName}; will fallback to device TTS", e)
            null
        }
    }

    private fun parseDubScript(jsonString: String, maxDurationMs: Long): List<DubDialogueLine> {
        val root = JSONObject(jsonString)
        val arr = root.optJSONArray("lines") ?: return emptyList()
        val parsed = mutableListOf<DubDialogueLine>()
        var lastEnd = 0L

        for (i in 0 until arr.length()) {
            val obj = arr.getJSONObject(i)
            val rawStart = obj.optLong("startMs", lastEnd).coerceIn(0L, (maxDurationMs - 400L).coerceAtLeast(0L))
            val startMs = maxOf(rawStart, lastEnd)
            val rawEnd = obj.optLong("endMs", startMs + 2500L)
            val endMs = rawEnd.coerceIn(startMs + 500L, maxDurationMs)
            val translated = obj.optString("translatedText", "").trim()
            if (translated.isBlank()) continue

            parsed.add(
                DubDialogueLine(
                    id = UUID.randomUUID().toString(),
                    startMs = startMs,
                    endMs = endMs,
                    speakerLabel = obj.optString("speakerLabel", "চরিত্র ${i + 1}").ifBlank { "চরিত্র ${i + 1}" },
                    voiceType = DubVoiceType.fromCode(obj.optString("voiceType", "MALE_NORMAL")),
                    originalText = obj.optString("originalText", ""),
                    translatedText = translated
                )
            )
            lastEnd = endMs
        }
        return parsed
    }
}
