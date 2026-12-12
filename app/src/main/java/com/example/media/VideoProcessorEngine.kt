package com.example.media

import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.os.Handler
import android.os.Looper
import android.provider.MediaStore
import android.provider.OpenableColumns
import androidx.annotation.OptIn
import androidx.media3.common.Effect
import androidx.media3.common.MediaItem
import androidx.media3.common.audio.AudioProcessor
import androidx.media3.common.audio.ChannelMixingAudioProcessor
import androidx.media3.common.audio.ChannelMixingMatrix
import androidx.media3.common.audio.SonicAudioProcessor
import androidx.media3.common.util.UnstableApi
import androidx.media3.effect.Crop
import androidx.media3.effect.OverlayEffect
import androidx.media3.effect.Presentation
import androidx.media3.effect.SpeedChangeEffect
import androidx.media3.transformer.Composition
import androidx.media3.transformer.EditedMediaItem
import androidx.media3.transformer.EditedMediaItemSequence
import androidx.media3.transformer.Effects
import androidx.media3.transformer.ExportException
import androidx.media3.transformer.ExportResult
import androidx.media3.transformer.ProgressHolder
import androidx.media3.transformer.Transformer
import com.example.model.ClipHighlight
import com.example.model.EditorAspectRatio
import com.example.model.ExportType
import com.example.model.ExportedVideo
import com.example.model.FocusRegion
import com.example.model.ProEditorProject
import com.example.model.ShotCut
import com.example.model.VideoMetadata
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import java.io.File
import java.util.UUID
import java.util.concurrent.atomic.AtomicReference
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlin.math.abs

@OptIn(UnstableApi::class)
class VideoProcessorEngine(private val context: Context) {

    private val exportsDir: File
        get() = File(context.filesDir, "exports").apply { mkdirs() }

    private val tempDir: File
        get() = File(context.cacheDir, "clipcraft_tmp").apply { mkdirs() }

    fun isUnsupportedPlatformWatchUrl(rawUrl: String): Boolean {
        val lower = rawUrl.trim().lowercase()
        val watchHosts = listOf(
            "youtube.com",
            "youtu.be",
            "m.youtube.com",
            "tiktok.com",
            "facebook.com",
            "fb.watch",
            "instagram.com",
            "vimeo.com"
        )
        return watchHosts.any { host -> lower.contains(host) } &&
            !lower.endsWith(".mp4") && !lower.endsWith(".mov") && !lower.endsWith(".webm")
    }

    private fun openRetrieverDataSource(
        retriever: MediaMetadataRetriever,
        uri: Uri
    ): android.os.ParcelFileDescriptor? {
        return try {
            retriever.setDataSource(context, uri)
            null
        } catch (primaryErr: Exception) {
            val pfd = context.contentResolver.openFileDescriptor(uri, "r")
                ?: throw primaryErr
            retriever.setDataSource(pfd.fileDescriptor)
            pfd
        }
    }

    suspend fun importSharedVideoUri(uri: Uri): Uri = withContext(Dispatchers.IO) {
        if (uri.scheme == "file") return@withContext uri
        val importsDir = File(context.filesDir, "shared_imports").apply { mkdirs() }
        // Keep only the newest previous import to prevent storage bloat
        importsDir.listFiles()
            ?.sortedByDescending { it.lastModified() }
            ?.drop(1)
            ?.forEach { runCatching { it.delete() } }

        var ext = "mp4"
        runCatching {
            context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
                ?.use { cursor ->
                    if (cursor.moveToFirst()) {
                        val nameIdx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                        if (nameIdx >= 0) {
                            val name = cursor.getString(nameIdx).orEmpty()
                            val candidate = name.substringAfterLast('.', "").lowercase()
                            if (candidate.length in 2..5 && candidate.all { it.isLetterOrDigit() }) {
                                ext = candidate
                            }
                        }
                    }
                }
        }

        val outFile = File(importsDir, "shared_${System.currentTimeMillis()}.$ext")
        context.contentResolver.openInputStream(uri)?.use { input ->
            outFile.outputStream().use { output ->
                input.copyTo(output, bufferSize = 64 * 1024)
            }
        } ?: throw IllegalStateException("শেয়ার করা ভিডিও ফাইলটি পড়া যায়নি।")

        Uri.fromFile(outFile)
    }

    suspend fun extractMetadata(uri: Uri): VideoMetadata = withContext(Dispatchers.IO) {
        val retriever = MediaMetadataRetriever()
        var pfd: android.os.ParcelFileDescriptor? = null
        var durationMs = 0L
        var width = 1280
        var height = 720
        try {
            pfd = openRetrieverDataSource(retriever, uri)
            val hasVideo = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_HAS_VIDEO)
            durationMs = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)
                ?.toLongOrNull() ?: 0L
            if (hasVideo != "yes" && durationMs <= 0L) {
                throw IllegalArgumentException("এটি সঠিক ভিডিও ফাইল নয়। অনুগ্রহ করে .mp4, .mkv বা .mov ভিডিও বাছুন।")
            }
            val rawW = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)
                ?.toIntOrNull() ?: 1280
            val rawH = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)
                ?.toIntOrNull() ?: 720
            val rotation = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_ROTATION)
                ?.toIntOrNull() ?: 0
            if (rotation == 90 || rotation == 270) {
                width = rawH
                height = rawW
            } else {
                width = rawW
                height = rawH
            }
        } finally {
            runCatching { retriever.release() }
            runCatching { pfd?.close() }
        }

        var displayName = "ভিডিও"
        var sizeBytes = 0L
        if (uri.scheme == "file") {
            val file = File(uri.path.orEmpty())
            displayName = file.name
            sizeBytes = file.length()
        } else {
            runCatching {
                context.contentResolver.query(uri, null, null, null, null)?.use { cursor ->
                    if (cursor.moveToFirst()) {
                        val nameIdx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                        val sizeIdx = cursor.getColumnIndex(OpenableColumns.SIZE)
                        if (nameIdx >= 0) displayName = cursor.getString(nameIdx) ?: "ভিডিও"
                        if (sizeIdx >= 0) sizeBytes = cursor.getLong(sizeIdx)
                    }
                }
            }
        }

        VideoMetadata(
            uriString = uri.toString(),
            displayName = displayName,
            durationMs = durationMs,
            width = width,
            height = height,
            fileSizeBytes = sizeBytes
        )
    }

    suspend fun sampleFramesForAi(
        uri: Uri,
        durationMs: Long,
        frameCount: Int = 16
    ): List<Pair<Int, Bitmap>> = withContext(Dispatchers.IO) {
        val frames = mutableListOf<Pair<Int, Bitmap>>()
        val retriever = MediaMetadataRetriever()
        var pfd: android.os.ParcelFileDescriptor? = null
        try {
            pfd = openRetrieverDataSource(retriever, uri)
            val safeDurationMs = durationMs.coerceAtLeast(2_000L)
            val actualCount = frameCount.coerceIn(4, 20)
            for (i in 0 until actualCount) {
                val fraction = if (actualCount == 1) 0.5f else i.toFloat() / (actualCount - 1)
                val timeMs = (safeDurationMs * fraction).toLong().coerceIn(0L, safeDurationMs - 200L)
                val timeUs = timeMs * 1000L
                val rawBmp = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
                    retriever.getScaledFrameAtTime(
                        timeUs,
                        MediaMetadataRetriever.OPTION_CLOSEST_SYNC,
                        640,
                        360
                    )
                } else {
                    retriever.getFrameAtTime(timeUs, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
                }
                if (rawBmp != null) {
                    frames.add((timeMs / 1000L).toInt() to rawBmp)
                }
            }
        } finally {
            runCatching { retriever.release() }
            runCatching { pfd?.close() }
        }
        frames
    }

    suspend fun renderSmartShortsClip(
        sourceUri: Uri,
        highlight: ClipHighlight,
        sourceWidth: Int,
        sourceHeight: Int,
        onProgress: (Int) -> Unit
    ): ExportedVideo {
        val outFile = File(exportsDir, "ClipCraft_Short_${System.currentTimeMillis()}.mp4")
        val shots = highlight.shots.ifEmpty {
            listOf(
                ShotCut(
                    id = UUID.randomUUID().toString(),
                    startOffsetSec = 0,
                    endOffsetSec = highlight.durationSec,
                    focusRegion = FocusRegion.CENTER,
                    actionNote = "মূল ফোকাস"
                )
            )
        }

        val clipBaseMs = highlight.startSec * 1000L
        val editedItems = shots.map { shot ->
            val startMs = clipBaseMs + (shot.startOffsetSec * 1000L)
            val endMs = clipBaseMs + (shot.endOffsetSec * 1000L)

            val mediaItem = MediaItem.Builder()
                .setUri(sourceUri)
                .setClippingConfiguration(
                    MediaItem.ClippingConfiguration.Builder()
                        .setStartPositionMs(startMs)
                        .setEndPositionMs(endMs.coerceAtLeast(startMs + 500L))
                        .build()
                )
                .build()

            val videoEffects = buildShotVideoEffects(
                focusRegion = shot.focusRegion,
                sourceWidth = sourceWidth,
                sourceHeight = sourceHeight
            )

            EditedMediaItem.Builder(mediaItem)
                .setEffects(Effects(emptyList(), videoEffects))
                .build()
        }

        val sequence = EditedMediaItemSequence.withAudioAndVideoFrom(editedItems)
        val composition = Composition.Builder(sequence).build()

        runTransformerComposition(composition, outFile.absolutePath, onProgress)

        val galleryUri = saveVideoToGallery(outFile, outFile.name)
        return ExportedVideo(
            id = UUID.randomUUID().toString(),
            title = highlight.title,
            filePath = outFile.absolutePath,
            mediaStoreUri = galleryUri?.toString(),
            createdAtMs = System.currentTimeMillis(),
            durationSec = highlight.durationSec,
            exportTypeName = ExportType.SHORTS_CUT.name,
            sizeBytes = outFile.length()
        )
    }

    suspend fun extractAudioOnlyFile(
        sourceUri: Uri,
        onProgress: (Int) -> Unit
    ): File {
        val audioOut = File(tempDir, "extracted_audio_${System.currentTimeMillis()}.mp4")
        if (audioOut.exists()) audioOut.delete()
        val mediaItem = MediaItem.fromUri(sourceUri)
        val edited = EditedMediaItem.Builder(mediaItem)
            .setRemoveVideo(true)
            .build()
        val sequence = EditedMediaItemSequence.withAudioFrom(listOf(edited))
        val composition = Composition.Builder(sequence).build()
        runTransformerComposition(composition, audioOut.absolutePath, onProgress)
        return audioOut
    }

    suspend fun muxPureVoiceWithVideo(
        sourceVideoUri: Uri,
        vocalsAudioFile: File,
        title: String,
        durationSec: Int,
        exportType: ExportType,
        onProgress: (Int) -> Unit
    ): ExportedVideo {
        val outFile = File(exportsDir, "ClipCraft_Voice_${System.currentTimeMillis()}.mp4")
        val videoOnlyItem = EditedMediaItem.Builder(MediaItem.fromUri(sourceVideoUri))
            .setRemoveAudio(true)
            .build()
        val audioOnlyItem = EditedMediaItem.Builder(MediaItem.fromUri(Uri.fromFile(vocalsAudioFile)))
            .build()

        val videoSequence = EditedMediaItemSequence.withVideoFrom(listOf(videoOnlyItem))
        val audioSequence = EditedMediaItemSequence.withAudioFrom(listOf(audioOnlyItem))
        val composition = Composition.Builder(videoSequence, audioSequence).build()

        runTransformerComposition(composition, outFile.absolutePath, onProgress)

        val galleryUri = saveVideoToGallery(outFile, outFile.name)
        return ExportedVideo(
            id = UUID.randomUUID().toString(),
            title = title,
            filePath = outFile.absolutePath,
            mediaStoreUri = galleryUri?.toString(),
            createdAtMs = System.currentTimeMillis(),
            durationSec = durationSec,
            exportTypeName = exportType.name,
            sizeBytes = outFile.length()
        )
    }

    suspend fun renderProEditedVideo(
        project: ProEditorProject,
        onProgress: (Int) -> Unit
    ): ExportedVideo {
        val meta = project.sourceVideo ?: throw IllegalStateException("কোনো ভিডিও নির্বাচন করা হয়নি।")
        val outFile = File(exportsDir, "ClipCraft_Pro1080p_${System.currentTimeMillis()}.mp4")
        val safeStartMs = project.trimStartMs.coerceIn(0L, (meta.durationMs - 500L).coerceAtLeast(0L))
        val safeEndMs = project.trimEndMs.coerceIn(safeStartMs + 500L, meta.durationMs.coerceAtLeast(1_000L))

        val mediaItem = MediaItem.Builder()
            .setUri(Uri.parse(meta.uriString))
            .setClippingConfiguration(
                MediaItem.ClippingConfiguration.Builder()
                    .setStartPositionMs(safeStartMs)
                    .setEndPositionMs(safeEndMs)
                    .build()
            )
            .build()

        val audioProcessors = mutableListOf<AudioProcessor>()
        val isMuted = project.volumeMultiplier <= 0.01f
        if (!isMuted && abs(project.volumeMultiplier - 1.0f) > 0.02f) {
            val vol = project.volumeMultiplier.coerceIn(0.05f, 1.5f)
            val gainProcessor = ChannelMixingAudioProcessor().apply {
                putChannelMixingMatrix(ChannelMixingMatrix.createForConstantGain(1, 1).scaleBy(vol))
                putChannelMixingMatrix(ChannelMixingMatrix.createForConstantGain(2, 2).scaleBy(vol))
            }
            audioProcessors.add(gainProcessor)
        }
        val speedChanged = abs(project.playbackSpeed - 1.0f) > 0.02f
        if (!isMuted && speedChanged) {
            audioProcessors.add(SonicAudioProcessor().apply { setSpeed(project.playbackSpeed) })
        }

        val videoEffects = mutableListOf<Effect>()
        // 1. Always export at crisp 1080p HD resolution
        val presentation = when (project.aspectRatio) {
            EditorAspectRatio.ORIGINAL -> Presentation.createForShortSide(1080)
            else -> Presentation.createForWidthAndHeight(
                project.aspectRatio.targetWidth,
                project.aspectRatio.targetHeight,
                Presentation.LAYOUT_SCALE_TO_FIT_WITH_CROP
            )
        }
        videoEffects.add(presentation)

        // 2. GPU HDR / 4K Color Grading Shader
        val colorEffect = HdrColorGradeGlEffect(
            settingsRef = AtomicReference(project.colorGrade),
            alwaysKeepPipelineActive = false
        )
        videoEffects.add(colorEffect)

        // 3. Animated Auto-Captions & Custom Text Overlay
        val overlayConfig = project.toOverlayConfig()
        val hasOverlayContent = (overlayConfig.captionsEnabled && overlayConfig.captions.isNotEmpty()) ||
            overlayConfig.customTextOverlay.text.isNotBlank()
        if (hasOverlayContent) {
            val canvasOverlay = CaptionCanvasOverlay(
                configRef = AtomicReference(overlayConfig),
                baseOffsetMs = safeStartMs
            )
            videoEffects.add(OverlayEffect(listOf(canvasOverlay)))
        }

        // 4. Playback Speed Effect (applied after caption timing)
        if (speedChanged) {
            videoEffects.add(SpeedChangeEffect(project.playbackSpeed))
        }

        val editedItem = EditedMediaItem.Builder(mediaItem)
            .setRemoveAudio(isMuted)
            .setEffects(Effects(audioProcessors, videoEffects))
            .build()

        val sequence = EditedMediaItemSequence.withAudioAndVideoFrom(listOf(editedItem))
        val composition = Composition.Builder(sequence).build()

        runTransformerComposition(composition, outFile.absolutePath, onProgress)

        val galleryUri = saveVideoToGallery(outFile, outFile.name)
        val outDurationSec = (((safeEndMs - safeStartMs) / project.playbackSpeed) / 1000f)
            .toInt()
            .coerceAtLeast(1)

        val presetTag = if (project.colorGrade.preset.name != "NONE") {
            " • ${project.colorGrade.preset.labelBn}"
        } else ""

        return ExportedVideo(
            id = UUID.randomUUID().toString(),
            title = "${meta.displayName.substringBeforeLast('.')}$presetTag (1080p)",
            filePath = outFile.absolutePath,
            mediaStoreUri = galleryUri?.toString(),
            createdAtMs = System.currentTimeMillis(),
            durationSec = outDurationSec,
            exportTypeName = ExportType.PRO_EDIT.name,
            sizeBytes = outFile.length()
        )
    }

    fun buildShotVideoEffects(
        focusRegion: FocusRegion,
        sourceWidth: Int,
        sourceHeight: Int
    ): List<Effect> {
        val targetAspect = 9f / 16f
        val safeW = sourceWidth.coerceAtLeast(1).toFloat()
        val safeH = sourceHeight.coerceAtLeast(1).toFloat()
        val inputAspect = safeW / safeH

        val effects = mutableListOf<Effect>()
        if (focusRegion != FocusRegion.FULL_FIT && inputAspect > targetAspect + 0.05f) {
            val cropWidthFraction = (targetAspect / inputAspect).coerceIn(0.15f, 1f)
            val ndcWidth = 2f * cropWidthFraction
            val centerNdcX = -1f + (ndcWidth / 2f) + focusRegion.normalizedCenterX * (2f - ndcWidth)
            val left = (centerNdcX - ndcWidth / 2f).coerceIn(-1f, 1f - ndcWidth)
            val right = (left + ndcWidth).coerceIn(left + 0.1f, 1f)
            effects.add(Crop(left, right, -1f, 1f))
        }
        effects.add(
            Presentation.createForWidthAndHeight(
                720,
                1280,
                Presentation.LAYOUT_SCALE_TO_FIT
            )
        )
        return effects
    }

    private suspend fun runTransformerComposition(
        composition: Composition,
        outputPath: String,
        onProgress: (Int) -> Unit
    ) = withContext(Dispatchers.Main) {
        suspendCancellableCoroutine { continuation ->
            val handler = Handler(Looper.getMainLooper())
            val progressHolder = ProgressHolder()
            var isFinished = false

            lateinit var transformer: Transformer
            val progressRunnable = object : Runnable {
                override fun run() {
                    if (isFinished) return
                    val state = transformer.getProgress(progressHolder)
                    if (state == Transformer.PROGRESS_STATE_AVAILABLE) {
                        onProgress(progressHolder.progress.coerceIn(0, 100))
                    }
                    if (state != Transformer.PROGRESS_STATE_NOT_STARTED) {
                        handler.postDelayed(this, 350L)
                    }
                }
            }

            transformer = Transformer.Builder(context)
                .addListener(object : Transformer.Listener {
                    override fun onCompleted(composition: Composition, exportResult: ExportResult) {
                        isFinished = true
                        handler.removeCallbacks(progressRunnable)
                        onProgress(100)
                        if (continuation.isActive) {
                            continuation.resume(Unit)
                        }
                    }

                    override fun onError(
                        composition: Composition,
                        exportResult: ExportResult,
                        exportException: ExportException
                    ) {
                        isFinished = true
                        handler.removeCallbacks(progressRunnable)
                        if (continuation.isActive) {
                            continuation.resumeWithException(exportException)
                        }
                    }
                })
                .build()

            transformer.start(composition, outputPath)
            handler.post(progressRunnable)

            continuation.invokeOnCancellation {
                isFinished = true
                handler.removeCallbacks(progressRunnable)
                transformer.cancel()
            }
        }
    }

    private suspend fun saveVideoToGallery(sourceFile: File, displayName: String): Uri? =
        withContext(Dispatchers.IO) {
            runCatching {
                val values = ContentValues().apply {
                    put(MediaStore.Video.Media.DISPLAY_NAME, displayName)
                    put(MediaStore.Video.Media.MIME_TYPE, "video/mp4")
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                        put(MediaStore.Video.Media.RELATIVE_PATH, Environment.DIRECTORY_MOVIES + "/ClipCraft")
                        put(MediaStore.Video.Media.IS_PENDING, 1)
                    }
                }
                val resolver = context.contentResolver
                val uri = resolver.insert(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, values)
                    ?: return@runCatching null

                resolver.openOutputStream(uri)?.use { out ->
                    sourceFile.inputStream().use { input ->
                        input.copyTo(out)
                    }
                }

                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    values.clear()
                    values.put(MediaStore.Video.Media.IS_PENDING, 0)
                    resolver.update(uri, values, null, null)
                }
                uri
            }.getOrNull()
        }
}
