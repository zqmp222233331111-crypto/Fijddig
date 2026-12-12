package com.example.ai

import android.content.Context
import android.net.Uri
import android.util.Log
import com.example.model.AutoCaptionItem
import com.example.model.CaptionLanguage
import com.example.model.VideoMetadata
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.RequestTimeoutException
import com.google.firebase.ai.type.Schema
import com.google.firebase.ai.type.ServerException
import com.google.firebase.ai.type.ThinkingLevel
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

private const val TAG = "GeminiAutoCaption"
private const val PRIMARY_TIMEOUT_MS = 25_000L
private const val FALLBACK_TIMEOUT_MS = 35_000L
private const val MAX_INLINE_MEDIA_BYTES = 14L * 1024L * 1024L

private val CAPTION_TRANSIENT_STATUS_REGEX = Regex("\\b(?:429|503|504)\\b")
private val CAPTION_NON_TRANSIENT_STATUS_REGEX = Regex("\\b(?:400|401|403)\\b")
private val CAPTION_TRANSIENT_PHRASES = listOf(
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

class GeminiAutoCaptionRepository(private val context: Context) {

    private val captionSchema = Schema.obj(
        properties = mapOf(
            "captions" to Schema.array(
                description = "Short CapCut-style timed subtitle chunks (2 to 5 words per chunk)",
                items = Schema.obj(
                    properties = mapOf(
                        "startMs" to Schema.integer(description = "Start timestamp in milliseconds"),
                        "endMs" to Schema.integer(description = "End timestamp in milliseconds"),
                        "text" to Schema.string(description = "Punchy 2-5 word caption text")
                    )
                )
            )
        )
    )

    private fun createConfig(level: ThinkingLevel) = generationConfig {
        responseMimeType = "application/json"
        responseSchema = captionSchema
        maxOutputTokens = 4096
        thinkingConfig = thinkingConfig {
            thinkingLevel = level
        }
    }

    private val primaryModel: GenerativeModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-4-hydrogen",
            generationConfig = createConfig(ThinkingLevel.LOW)
        )
    }

    private val fallbackModel: GenerativeModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-3.5-flash-lite",
            generationConfig = createConfig(ThinkingLevel.MINIMAL)
        )
    }

    private fun isTransientAiFailure(e: Exception): Boolean {
        if (e is RequestTimeoutException || e is QuotaExceededException) return true
        if (e is ServerException) {
            val message = e.message.orEmpty().lowercase()
            if ("app check" in message || CAPTION_NON_TRANSIENT_STATUS_REGEX.containsMatchIn(message)) {
                return false
            }
            return CAPTION_TRANSIENT_STATUS_REGEX.containsMatchIn(message) ||
                CAPTION_TRANSIENT_PHRASES.any { phrase -> phrase in message }
        }
        return false
    }

    private suspend fun <T> runWithFallback(
        block: suspend (GenerativeModel) -> T
    ): T {
        try {
            return withTimeout(PRIMARY_TIMEOUT_MS) { block(primaryModel) }
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            Log.w(TAG, "Primary caption model timed out; falling back", e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!isTransientAiFailure(e)) throw e
            Log.w(TAG, "Primary caption model hit transient error; falling back", e)
        }
        return withTimeout(FALLBACK_TIMEOUT_MS) { block(fallbackModel) }
    }

    suspend fun generateAutoCaptions(
        videoUri: Uri,
        extractedAudioFile: File?,
        metadata: VideoMetadata,
        language: CaptionLanguage
    ): List<AutoCaptionItem> {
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
        } ?: throw IllegalStateException("ভিডিও বা অডিও ফাইলটি ক্যাপশনের জন্য অনেক বড়। অনুগ্রহ করে ছোট ক্লিপ ব্যবহার করুন।")

        val prompt = buildString {
            appendLine("You are an expert Reels/TikTok/CapCut auto-caption transcriber.")
            appendLine("Listen carefully to the speech in the attached media (total duration: $durationMs ms).")
            appendLine(language.promptInstruction)
            appendLine("Break speech into fast, punchy subtitle chunks of 2 to 5 words each with accurate startMs and endMs timestamps.")
            appendLine("Ensure captions are strictly ordered by startMs, do not overlap, and stay within [0..$durationMs].")
            appendLine("If there is no speech in the media, return an empty captions array.")
        }

        val inputContent = content {
            text(prompt)
            inlineData(mediaPayload.first, mediaPayload.second)
        }

        val jsonString = runWithFallback { model ->
            val buffer = StringBuilder()
            model.generateContentStream(inputContent).collect { chunk ->
                val delta = chunk.text
                if (!delta.isNullOrEmpty()) buffer.append(delta)
            }
            buffer.toString()
        }

        if (jsonString.isBlank()) {
            throw IllegalStateException("AI থেকে অটো ক্যাপশন পাওয়া যায়নি।")
        }

        return parseCaptions(jsonString, durationMs)
    }

    private fun parseCaptions(jsonString: String, maxDurationMs: Long): List<AutoCaptionItem> {
        val root = JSONObject(jsonString)
        val arr = root.optJSONArray("captions") ?: return emptyList()
        val items = mutableListOf<AutoCaptionItem>()
        var lastEnd = 0L

        for (i in 0 until arr.length()) {
            val obj = arr.getJSONObject(i)
            val rawStart = obj.optLong("startMs", lastEnd).coerceIn(0L, (maxDurationMs - 300L).coerceAtLeast(0L))
            val startMs = maxOf(rawStart, lastEnd)
            val rawEnd = obj.optLong("endMs", startMs + 1600L)
            val endMs = rawEnd.coerceIn(startMs + 350L, maxDurationMs)
            val text = obj.optString("text", "").trim()
            if (text.isBlank()) continue

            items.add(
                AutoCaptionItem(
                    id = UUID.randomUUID().toString(),
                    startMs = startMs,
                    endMs = endMs,
                    text = text
                )
            )
            lastEnd = endMs
        }
        return items
    }
}
