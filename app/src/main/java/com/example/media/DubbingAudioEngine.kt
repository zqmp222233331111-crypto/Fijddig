package com.example.media

import android.content.Context
import android.os.Bundle
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.util.Log
import com.example.ai.GeminiDubbingRepository
import com.example.model.DubDialogueLine
import com.example.model.DubLanguage
import com.example.model.DubVoiceType
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.Locale
import java.util.UUID
import kotlin.coroutines.resume
import kotlin.math.roundToInt

private const val TAG = "DubbingAudioEngine"
private const val TARGET_SAMPLE_RATE = 24_000

class DubbingAudioEngine(
    private val context: Context,
    private val geminiDubbingRepo: GeminiDubbingRepository
) {

    private data class PcmClip(
        val samples: ShortArray,
        val sampleRate: Int
    )

    suspend fun buildTimedDubTrack(
        lines: List<DubDialogueLine>,
        targetLanguage: DubLanguage,
        targetLanguageName: String,
        totalDurationMs: Long,
        outputWavFile: File,
        onProgress: (Int, String) -> Unit
    ): File = withContext(Dispatchers.IO) {
        val sortedLines = lines.filter { it.translatedText.isNotBlank() }.sortedBy { it.startMs }
        val totalSamples = ((totalDurationMs.coerceAtLeast(1_000L) / 1000.0) * TARGET_SAMPLE_RATE).toInt()
        val masterBuffer = ShortArray(totalSamples)

        if (sortedLines.isEmpty()) {
            writeWavFile(masterBuffer, TARGET_SAMPLE_RATE, outputWavFile)
            return@withContext outputWavFile
        }

        val tempDir = File(context.cacheDir, "dub_tts").apply { mkdirs() }
        var fallbackTts: TextToSpeech? = null

        try {
            sortedLines.forEachIndexed { idx, line ->
                val pct = 15 + ((idx * 65) / sortedLines.size)
                onProgress(
                    pct,
                    "সংলাপ ${idx + 1}/${sortedLines.size}: ${line.speakerLabel}-এর $targetLanguageName ভয়েস তৈরি হচ্ছে..."
                )

                val geminiAudio = geminiDubbingRepo.synthesizeLineWithGeminiTts(
                    text = line.translatedText,
                    voiceType = line.voiceType,
                    targetLanguageName = targetLanguageName
                )

                val rawPcm: PcmClip? = if (geminiAudio != null) {
                    decodeAudioBytesToPcm(geminiAudio.bytes, geminiAudio.mimeType)
                } else {
                    if (fallbackTts == null) {
                        fallbackTts = createDeviceTts(targetLanguage)
                    }
                    fallbackTts?.let { tts ->
                        val wavFile = File(tempDir, "tts_${idx}_${System.currentTimeMillis()}.wav")
                        val ok = synthesizeWithDeviceTts(tts, line.translatedText, line.voiceType, wavFile)
                        if (ok && wavFile.exists()) {
                            val bytes = wavFile.readBytes()
                            wavFile.delete()
                            decodeAudioBytesToPcm(bytes, "audio/wav")
                        } else null
                    }
                }

                if (rawPcm != null && rawPcm.samples.isNotEmpty()) {
                    val resampledTo24k = resampleLinear(rawPcm.samples, rawPcm.sampleRate, TARGET_SAMPLE_RATE)
                    val nextLineStartMs = sortedLines.getOrNull(idx + 1)?.startMs ?: totalDurationMs
                    val maxAllowedEndMs = minOf(maxOf(line.endMs, line.startMs + 600L), nextLineStartMs)
                    val availableDurationMs = (maxAllowedEndMs - line.startMs).coerceAtLeast(600L)
                    val maxTargetSamples = ((availableDurationMs / 1000.0) * TARGET_SAMPLE_RATE).toInt()

                    val fitted = if (resampledTo24k.size > maxTargetSamples && maxTargetSamples > 0) {
                        val maxSpeedRatio = (resampledTo24k.size.toFloat() / maxTargetSamples.toFloat()).coerceAtMost(1.45f)
                        val compressedLength = (resampledTo24k.size / maxSpeedRatio).roundToInt().coerceAtLeast(1)
                        resampleToLength(resampledTo24k, compressedLength)
                    } else {
                        resampledTo24k
                    }

                    val startSampleIdx = ((line.startMs / 1000.0) * TARGET_SAMPLE_RATE).toInt().coerceIn(0, totalSamples - 1)
                    mixIntoMaster(masterBuffer, fitted, startSampleIdx)
                }
            }

            onProgress(85, "সব চরিত্রের ডাবিং ভয়েস একসাথে মিক্স হচ্ছে...")
            writeWavFile(masterBuffer, TARGET_SAMPLE_RATE, outputWavFile)
            outputWavFile
        } finally {
            runCatching {
                fallbackTts?.stop()
                fallbackTts?.shutdown()
            }
        }
    }

    private fun decodeAudioBytesToPcm(bytes: ByteArray, mimeType: String): PcmClip? {
        if (bytes.size < 44) return null
        val isRiffWav = bytes[0] == 'R'.code.toByte() &&
            bytes[1] == 'I'.code.toByte() &&
            bytes[2] == 'F'.code.toByte() &&
            bytes[3] == 'F'.code.toByte()

        if (isRiffWav) {
            return parseWavBytes(bytes)
        }

        val rateMatch = Regex("rate=(\\d+)", RegexOption.IGNORE_CASE).find(mimeType)
        val sampleRate = rateMatch?.groupValues?.getOrNull(1)?.toIntOrNull() ?: 24_000
        val sampleCount = bytes.size / 2
        val shorts = ShortArray(sampleCount)
        ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN).asShortBuffer().get(shorts)
        return PcmClip(shorts, sampleRate)
    }

    private fun parseWavBytes(bytes: ByteArray): PcmClip? {
        if (bytes.size < 44) return null
        val bb = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
        var channels = 1
        var sampleRate = 24_000
        var offset = 12
        var dataOffset = -1
        var dataSize = 0

        while (offset + 8 <= bytes.size) {
            val chunkId = String(bytes, offset, 4, Charsets.US_ASCII)
            val chunkSize = bb.getInt(offset + 4)
            val bodyStart = offset + 8
            if (chunkId == "fmt " && bodyStart + 16 <= bytes.size) {
                channels = bb.getShort(bodyStart + 2).toInt().coerceAtLeast(1)
                sampleRate = bb.getInt(bodyStart + 4).coerceAtLeast(8_000)
            } else if (chunkId == "data") {
                dataOffset = bodyStart
                dataSize = chunkSize.coerceAtMost(bytes.size - bodyStart)
                break
            }
            offset = bodyStart + chunkSize + (chunkSize and 1)
        }

        if (dataOffset < 0 || dataSize <= 2) return null
        val rawShortsCount = dataSize / 2
        val rawShorts = ShortArray(rawShortsCount)
        ByteBuffer.wrap(bytes, dataOffset, rawShortsCount * 2)
            .order(ByteOrder.LITTLE_ENDIAN)
            .asShortBuffer()
            .get(rawShorts)

        val monoSamples = if (channels == 1) {
            rawShorts
        } else {
            val monoLen = rawShortsCount / channels
            ShortArray(monoLen) { i ->
                var sum = 0
                for (c in 0 until channels) {
                    sum += rawShorts[i * channels + c]
                }
                (sum / channels).toShort()
            }
        }
        return PcmClip(monoSamples, sampleRate)
    }

    private fun resampleLinear(input: ShortArray, fromRate: Int, toRate: Int): ShortArray {
        if (fromRate == toRate || input.isEmpty()) return input
        val outLen = ((input.size.toDouble() * toRate) / fromRate).roundToInt().coerceAtLeast(1)
        return resampleToLength(input, outLen)
    }

    private fun resampleToLength(input: ShortArray, outLen: Int): ShortArray {
        if (input.size <= 1 || outLen <= 1) return input
        val out = ShortArray(outLen)
        val ratio = (input.size - 1).toDouble() / (outLen - 1).toDouble()
        for (i in 0 until outLen) {
            val pos = i * ratio
            val idx = pos.toInt().coerceIn(0, input.size - 2)
            val frac = pos - idx
            val sample = input[idx] * (1.0 - frac) + input[idx + 1] * frac
            out[i] = sample.roundToInt().coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt()).toShort()
        }
        return out
    }

    private fun mixIntoMaster(master: ShortArray, clip: ShortArray, startIdx: Int) {
        val limit = minOf(clip.size, master.size - startIdx)
        for (i in 0 until limit) {
            val mixed = master[startIdx + i].toInt() + clip[i].toInt()
            master[startIdx + i] = mixed.coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt()).toShort()
        }
    }

    private fun writeWavFile(samples: ShortArray, sampleRate: Int, outFile: File) {
        val dataSize = samples.size * 2
        val header = ByteBuffer.allocate(44).order(ByteOrder.LITTLE_ENDIAN).apply {
            put("RIFF".toByteArray(Charsets.US_ASCII))
            putInt(36 + dataSize)
            put("WAVE".toByteArray(Charsets.US_ASCII))
            put("fmt ".toByteArray(Charsets.US_ASCII))
            putInt(16)
            putShort(1)
            putShort(1)
            putInt(sampleRate)
            putInt(sampleRate * 2)
            putShort(2)
            putShort(16)
            put("data".toByteArray(Charsets.US_ASCII))
            putInt(dataSize)
        }.array()

        val pcmBytes = ByteBuffer.allocate(dataSize).order(ByteOrder.LITTLE_ENDIAN).apply {
            asShortBuffer().put(samples)
        }.array()

        FileOutputStream(outFile).use { fos ->
            fos.write(header)
            fos.write(pcmBytes)
        }
    }

    private suspend fun createDeviceTts(language: DubLanguage): TextToSpeech? =
        suspendCancellableCoroutine { cont ->
            var ttsRef: TextToSpeech? = null
            ttsRef = TextToSpeech(context) { status ->
                if (status == TextToSpeech.SUCCESS) {
                    val primary = Locale.forLanguageTag(language.localeTag)
                    val res = ttsRef?.setLanguage(primary)
                    if (res == TextToSpeech.LANG_MISSING_DATA || res == TextToSpeech.LANG_NOT_SUPPORTED) {
                        ttsRef?.setLanguage(Locale.forLanguageTag(language.fallbackLocaleTag))
                    }
                    if (cont.isActive) cont.resume(ttsRef)
                } else {
                    if (cont.isActive) cont.resume(null)
                }
            }
        }

    private suspend fun synthesizeWithDeviceTts(
        tts: TextToSpeech,
        text: String,
        voiceType: DubVoiceType,
        outFile: File
    ): Boolean = suspendCancellableCoroutine { cont ->
        val utteranceId = UUID.randomUUID().toString()
        tts.setPitch(voiceType.ttsPitch)
        tts.setSpeechRate(1.05f)
        tts.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
            override fun onStart(id: String?) {}
            override fun onDone(id: String?) {
                if (id == utteranceId && cont.isActive) cont.resume(true)
            }
            @Deprecated("Deprecated in Java")
            override fun onError(id: String?) {
                if (id == utteranceId && cont.isActive) cont.resume(false)
            }
            override fun onError(id: String?, errorCode: Int) {
                if (id == utteranceId && cont.isActive) cont.resume(false)
            }
        })
        val result = tts.synthesizeToFile(text, Bundle(), outFile, utteranceId)
        if (result != TextToSpeech.SUCCESS && cont.isActive) {
            Log.w(TAG, "Device TTS synthesizeToFile returned error=$result")
            cont.resume(false)
        }
    }
}
