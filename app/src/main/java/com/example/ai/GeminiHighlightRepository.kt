package com.example.ai

import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import android.util.Log
import com.example.model.ClipHighlight
import com.example.model.FocusRegion
import com.example.model.ShotCut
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
import java.util.UUID

private const val TAG = "GeminiHighlightRepo"
private const val PRIMARY_TIMEOUT_MS = 25_000L
private const val FALLBACK_TIMEOUT_MS = 35_000L
private const val MAX_INLINE_VIDEO_BYTES = 14L * 1024L * 1024L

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

class GeminiHighlightRepository(private val context: Context) {

    private val highlightSchema = Schema.obj(
        properties = mapOf(
            "clips" to Schema.array(
                description = "List of exciting 30-second viral highlight clips with shot-by-shot vertical 9:16 camera cuts",
                items = Schema.obj(
                    properties = mapOf(
                        "title" to Schema.string(description = "Short catchy clip title in Bengali"),
                        "reason" to Schema.string(description = "Brief explanation in Bengali of why this 30-second moment is exciting"),
                        "startSec" to Schema.integer(description = "Clip start time in seconds from start of source video"),
                        "endSec" to Schema.integer(description = "Clip end time in seconds (should be startSec + 30 when possible)"),
                        "shots" to Schema.array(
                            description = "Sequential shot-by-shot camera focus cuts covering 0 to 30 seconds of the clip, shifting LEFT/CENTER/RIGHT whenever action moves across the frame",
                            items = Schema.obj(
                                properties = mapOf(
                                    "startOffsetSec" to Schema.integer(description = "Offset from clip start in seconds, starting at 0"),
                                    "endOffsetSec" to Schema.integer(description = "End offset from clip start in seconds, up to 30"),
                                    "focusRegion" to Schema.enumeration(
                                        values = listOf("LEFT", "CENTER_LEFT", "CENTER", "CENTER_RIGHT", "RIGHT", "FULL_FIT"),
                                        description = "Where the 9:16 camera frame should cut to capture the active person or action"
                                    ),
                                    "actionNote" to Schema.string(description = "Short Bengali description of what happens in this shot")
                                )
                            )
                        )
                    )
                )
            )
        )
    )

    private fun createConfig(level: ThinkingLevel) = generationConfig {
        responseMimeType = "application/json"
        responseSchema = highlightSchema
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
        if (e is RequestTimeoutException || e is QuotaExceededException) {
            return true
        }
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

    private suspend fun <T> runWithFallback(
        block: suspend (GenerativeModel) -> T
    ): T {
        try {
            return withTimeout(PRIMARY_TIMEOUT_MS) { block(primaryModel) }
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            Log.w(TAG, "Primary model timed out after ${PRIMARY_TIMEOUT_MS}ms; falling back", e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!isTransientAiFailure(e)) {
                throw e
            }
            Log.w(TAG, "Primary model hit transient error; falling back", e)
        }
        return withTimeout(FALLBACK_TIMEOUT_MS) { block(fallbackModel) }
    }

    suspend fun analyzeHighlights(
        videoUri: Uri,
        metadata: VideoMetadata,
        sampledFrames: List<Pair<Int, Bitmap>>,
        onStatusUpdate: (String) -> Unit
    ): List<ClipHighlight> {
        val totalDurationSec = metadata.durationSec.coerceAtLeast(1)
        val targetClipCount = when {
            totalDurationSec <= 40 -> 1
            totalDurationSec <= 180 -> 3
            else -> 4
        }

        val canSendDirectVideo = metadata.fileSizeBytes in 1..MAX_INLINE_VIDEO_BYTES
        val videoBytes: ByteArray? = if (canSendDirectVideo) {
            onStatusUpdate("Gemini AI ভিডিওটি সরাসরি বিশ্লেষণ করছে...")
            withContext(Dispatchers.IO) {
                context.contentResolver.openInputStream(videoUri)?.use { it.readBytes() }
            }
        } else {
            null
        }

        val instructionPrompt = buildString {
            appendLine("You are an expert cinematic YouTube Shorts editor.")
            appendLine("Source video duration: $totalDurationSec seconds (${metadata.width}x${metadata.height}).")
            appendLine("Task 1: Find up to $targetClipCount of the most exciting, dramatic, funny, or action-packed highlight segments.")
            if (totalDurationSec >= 30) {
                appendLine("Each clip MUST be strictly 30 seconds long (endSec - startSec == 30) and within 0..$totalDurationSec seconds.")
            } else {
                appendLine("Since the source video is under 30 seconds, cover 0..$totalDurationSec seconds.")
            }
            appendLine("Task 2: For each clip, design a dynamic shot-by-shot 9:16 vertical camera cut list ('shots').")
            appendLine("Never use split screen. Instead, cut cleanly between LEFT, CENTER_LEFT, CENTER, CENTER_RIGHT, RIGHT, or FULL_FIT every 2 to 6 seconds so if an actor punches or moves out of frame, the next shot cuts directly to follow the action on that side of the wide frame.")
            appendLine("Each clip's 'shots' must start at startOffsetSec=0, be contiguous without gaps, and end at the clip's duration (30 seconds if source >= 30s).")
            appendLine("Write 'title', 'reason', and 'actionNote' in natural Bengali.")
        }

        val inputContent = content {
            text(instructionPrompt)
            if (videoBytes != null && videoBytes.isNotEmpty() && videoBytes.size <= MAX_INLINE_VIDEO_BYTES) {
                inlineData(videoBytes, "video/mp4")
            } else {
                onStatusUpdate("বড় ভিডিওর মূল দৃশ্যগুলো Gemini AI-তে বিশ্লেষণ হচ্ছে...")
                sampledFrames.forEach { (timestampSec, bitmap) ->
                    text("Keyframe at ${timestampSec}s:")
                    image(bitmap)
                }
            }
        }

        onStatusUpdate("আকর্ষণীয় ৩০ সেকেন্ডের ক্লিপ ও শট-কাট তৈরি হচ্ছে...")

        val jsonString = runWithFallback { model ->
            val buffer = StringBuilder()
            model.generateContentStream(inputContent).collect { chunk ->
                val delta = chunk.text
                if (!delta.isNullOrEmpty()) {
                    buffer.append(delta)
                }
            }
            buffer.toString()
        }

        if (jsonString.isBlank()) {
            throw IllegalStateException("Gemini AI থেকে কোনো উত্তর পাওয়া যায়নি। আবার চেষ্টা করুন।")
        }

        return parseAndNormalizeClips(jsonString, totalDurationSec)
    }

    private fun parseAndNormalizeClips(jsonString: String, totalDurationSec: Int): List<ClipHighlight> {
        val root = JSONObject(jsonString)
        val clipsArray = root.optJSONArray("clips") ?: return emptyList()
        val parsed = mutableListOf<ClipHighlight>()

        for (i in 0 until clipsArray.length()) {
            val obj = clipsArray.getJSONObject(i)
            val clipLen = minOf(30, totalDurationSec)
            val rawStart = obj.optInt("startSec", 0)
            val maxStart = (totalDurationSec - clipLen).coerceAtLeast(0)
            val startSec = rawStart.coerceIn(0, maxStart)
            val endSec = (startSec + clipLen).coerceAtMost(totalDurationSec)
            val actualClipLen = (endSec - startSec).coerceAtLeast(1)

            val rawShots = mutableListOf<ShotCut>()
            val shotsArray = obj.optJSONArray("shots")
            if (shotsArray != null) {
                for (j in 0 until shotsArray.length()) {
                    val shotObj = shotsArray.getJSONObject(j)
                    val sStart = shotObj.optInt("startOffsetSec", 0).coerceIn(0, actualClipLen - 1)
                    val sEnd = shotObj.optInt("endOffsetSec", sStart + 3).coerceIn(sStart + 1, actualClipLen)
                    val region = FocusRegion.fromCode(shotObj.optString("focusRegion", "CENTER"))
                    val note = shotObj.optString("actionNote", "মূল দৃশ্য").ifBlank { "মূল দৃশ্য" }
                    rawShots.add(
                        ShotCut(
                            id = UUID.randomUUID().toString(),
                            startOffsetSec = sStart,
                            endOffsetSec = sEnd,
                            focusRegion = region,
                            actionNote = note
                        )
                    )
                }
            }

            val normalizedShots = normalizeShotTimeline(rawShots, actualClipLen)
            parsed.add(
                ClipHighlight(
                    id = UUID.randomUUID().toString(),
                    title = obj.optString("title", "আকর্ষণীয় ক্লিপ ${i + 1}").ifBlank { "আকর্ষণীয় ক্লিপ ${i + 1}" },
                    reason = obj.optString("reason", "AI নির্বাচিত আকর্ষণীয় মুহূর্ত"),
                    startSec = startSec,
                    endSec = endSec,
                    shots = normalizedShots
                )
            )
        }
        return parsed
    }

    private fun normalizeShotTimeline(rawShots: List<ShotCut>, clipLenSec: Int): List<ShotCut> {
        if (rawShots.isEmpty()) {
            return buildDefaultShots(clipLenSec)
        }
        val sorted = rawShots.sortedBy { it.startOffsetSec }
        val result = mutableListOf<ShotCut>()
        var cursor = 0
        for (shot in sorted) {
            if (cursor >= clipLenSec) break
            val start = cursor
            val end = shot.endOffsetSec.coerceIn(start + 1, clipLenSec)
            result.add(
                shot.copy(
                    startOffsetSec = start,
                    endOffsetSec = end
                )
            )
            cursor = end
        }
        if (cursor < clipLenSec) {
            val last = result.lastOrNull()
            if (last != null) {
                result[result.lastIndex] = last.copy(endOffsetSec = clipLenSec)
            } else {
                return buildDefaultShots(clipLenSec)
            }
        }
        return result
    }

    private fun buildDefaultShots(clipLenSec: Int): List<ShotCut> {
        val pattern = listOf(FocusRegion.CENTER_LEFT, FocusRegion.RIGHT, FocusRegion.CENTER, FocusRegion.LEFT)
        val notes = listOf("শুরুতে মূল চরিত্র", "পাশের অ্যাকশন কাট", "মধ্যবর্তী নাটকীয় শট", "শেষ মুহূর্তের ফোকাস")
        val shots = mutableListOf<ShotCut>()
        val step = (clipLenSec / 4).coerceAtLeast(3)
        var cursor = 0
        var idx = 0
        while (cursor < clipLenSec) {
            val end = (cursor + step).coerceAtMost(clipLenSec)
            shots.add(
                ShotCut(
                    id = UUID.randomUUID().toString(),
                    startOffsetSec = cursor,
                    endOffsetSec = end,
                    focusRegion = pattern[idx % pattern.size],
                    actionNote = notes[idx % notes.size]
                )
            )
            cursor = end
            idx++
        }
        return shots
    }
}
