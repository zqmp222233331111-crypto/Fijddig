package com.example

import android.app.Application
import android.net.Uri
import android.util.Log
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.ai.GeminiAutoCaptionRepository
import com.example.ai.GeminiDubbingRepository
import com.example.ai.GeminiHighlightRepository
import com.example.data.AppPreferencesRepository
import com.example.media.DubbingAudioEngine
import com.example.media.VideoProcessorEngine
import com.example.model.AiAnalysisState
import com.example.model.AutoCaptionItem
import com.example.model.AutoCaptionState
import com.example.model.CaptionAnimationStyle
import com.example.model.CaptionLanguage
import com.example.model.ClipHighlight
import com.example.model.ColorGradePreset
import com.example.model.ColorGradeSettings
import com.example.model.DubDialogueLine
import com.example.model.DubLanguage
import com.example.model.DubRenderState
import com.example.model.DubScriptState
import com.example.model.DubVoiceType
import com.example.model.EditorAspectRatio
import com.example.model.EditorTextOverlay
import com.example.model.ExportType
import com.example.model.ExportedVideo
import com.example.model.FocusRegion
import com.example.model.OverlayTextColor
import com.example.model.ProEditorProject
import com.example.model.ProExportState
import com.example.model.RenderState
import com.example.model.ShotCut
import com.example.model.VideoMetadata
import com.example.model.VoiceIsolationState
import com.example.model.VoiceIsolationStep
import com.example.network.ReplicateVocalService
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.io.File
import java.util.UUID

private const val TAG = "MainViewModel"

sealed interface TokenGateState {
    data object Loading : TokenGateState
    data object NeedsSetup : TokenGateState
    data class Ready(val token: String) : TokenGateState
}

class MainViewModel(application: Application) : AndroidViewModel(application) {

    private val prefsRepo = AppPreferencesRepository(application)
    private val geminiRepo = GeminiHighlightRepository(application)
    private val geminiDubbingRepo = GeminiDubbingRepository(application)
    private val geminiAutoCaptionRepo = GeminiAutoCaptionRepository(application)
    private val videoEngine = VideoProcessorEngine(application)
    private val dubbingAudioEngine = DubbingAudioEngine(application, geminiDubbingRepo)
    private val replicateService = ReplicateVocalService()

    val tokenGateState: StateFlow<TokenGateState> = prefsRepo.replicateTokenFlow
        .map { token ->
            if (token.isBlank()) TokenGateState.NeedsSetup else TokenGateState.Ready(token)
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000L), TokenGateState.Loading)

    val replicateToken: StateFlow<String> = prefsRepo.replicateTokenFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000L), "")

    val exportedVideos: StateFlow<List<ExportedVideo>> = prefsRepo.exportedVideosFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000L), emptyList())

    // Shorts Studio State
    private val _shortsSource = MutableStateFlow<VideoMetadata?>(null)
    val shortsSource: StateFlow<VideoMetadata?> = _shortsSource.asStateFlow()

    private val _urlInput = MutableStateFlow("")
    val urlInput: StateFlow<String> = _urlInput.asStateFlow()

    private val _urlLoadingProgress = MutableStateFlow<Int?>(null)
    val urlLoadingProgress: StateFlow<Int?> = _urlLoadingProgress.asStateFlow()

    private val _urlError = MutableStateFlow<String?>(null)
    val urlError: StateFlow<String?> = _urlError.asStateFlow()

    private val _aiState = MutableStateFlow<AiAnalysisState>(AiAnalysisState.Idle)
    val aiState: StateFlow<AiAnalysisState> = _aiState.asStateFlow()

    private val _clips = MutableStateFlow<List<ClipHighlight>>(emptyList())
    val clips: StateFlow<List<ClipHighlight>> = _clips.asStateFlow()

    private val _selectedClipId = MutableStateFlow<String?>(null)
    val selectedClipId: StateFlow<String?> = _selectedClipId.asStateFlow()

    private val _selectedShotId = MutableStateFlow<String?>(null)
    val selectedShotId: StateFlow<String?> = _selectedShotId.asStateFlow()

    private val _isolateVoiceOnExport = MutableStateFlow(false)
    val isolateVoiceOnExport: StateFlow<Boolean> = _isolateVoiceOnExport.asStateFlow()

    private val _renderState = MutableStateFlow<RenderState>(RenderState.Idle)
    val renderState: StateFlow<RenderState> = _renderState.asStateFlow()

    // Voice Isolator State (Separate section)
    private val _voiceSource = MutableStateFlow<VideoMetadata?>(null)
    val voiceSource: StateFlow<VideoMetadata?> = _voiceSource.asStateFlow()

    private val _voiceState = MutableStateFlow<VoiceIsolationState>(VoiceIsolationState.Idle)
    val voiceState: StateFlow<VoiceIsolationState> = _voiceState.asStateFlow()

    // Multi-Language AI Dubbing State (Separate section)
    private val _dubSource = MutableStateFlow<VideoMetadata?>(null)
    val dubSource: StateFlow<VideoMetadata?> = _dubSource.asStateFlow()

    private val _selectedDubLanguage = MutableStateFlow(DubLanguage.BENGALI)
    val selectedDubLanguage: StateFlow<DubLanguage> = _selectedDubLanguage.asStateFlow()

    private val _customDubLanguage = MutableStateFlow("")
    val customDubLanguage: StateFlow<String> = _customDubLanguage.asStateFlow()

    private val _dubScriptState = MutableStateFlow<DubScriptState>(DubScriptState.Idle)
    val dubScriptState: StateFlow<DubScriptState> = _dubScriptState.asStateFlow()

    private val _dubRenderState = MutableStateFlow<DubRenderState>(DubRenderState.Idle)
    val dubRenderState: StateFlow<DubRenderState> = _dubRenderState.asStateFlow()

    // CapCut-style Pro Video Editor State (Separate section)
    private val _proProject = MutableStateFlow(ProEditorProject())
    val proProject: StateFlow<ProEditorProject> = _proProject.asStateFlow()

    private val _autoCaptionState = MutableStateFlow<AutoCaptionState>(AutoCaptionState.Idle)
    val autoCaptionState: StateFlow<AutoCaptionState> = _autoCaptionState.asStateFlow()

    private val _proExportState = MutableStateFlow<ProExportState>(ProExportState.Idle)
    val proExportState: StateFlow<ProExportState> = _proExportState.asStateFlow()

    // Video preview modal
    private val _previewVideo = MutableStateFlow<ExportedVideo?>(null)
    val previewVideo: StateFlow<ExportedVideo?> = _previewVideo.asStateFlow()

    // Incoming ACTION_SEND video import status
    private val _sharedImportStatus = MutableStateFlow<String?>(null)
    val sharedImportStatus: StateFlow<String?> = _sharedImportStatus.asStateFlow()

    private val _sharedVideoMeta = MutableStateFlow<VideoMetadata?>(null)
    val sharedVideoMeta: StateFlow<VideoMetadata?> = _sharedVideoMeta.asStateFlow()

    fun dismissSharedBanner() {
        _sharedImportStatus.value = null
        _sharedVideoMeta.value = null
    }

    fun handleIncomingSharedVideo(uri: Uri) {
        viewModelScope.launch {
            try {
                _sharedImportStatus.value = "শেয়ার করা ভিডিও লোড হচ্ছে..."
                val importedUri = videoEngine.importSharedVideoUri(uri)
                val meta = videoEngine.extractMetadata(importedUri)
                _urlError.value = null
                _aiState.value = AiAnalysisState.Idle
                _renderState.value = RenderState.Idle
                _shortsSource.value = meta
                createInitialManualClip(meta)

                _voiceState.value = VoiceIsolationState.Idle
                _voiceSource.value = meta

                _dubScriptState.value = DubScriptState.Idle
                _dubRenderState.value = DubRenderState.Idle
                _dubSource.value = meta

                _autoCaptionState.value = AutoCaptionState.Idle
                _proExportState.value = ProExportState.Idle
                _proProject.value = ProEditorProject(
                    sourceVideo = meta,
                    trimStartMs = 0L,
                    trimEndMs = meta.durationMs.coerceAtLeast(1_000L),
                    colorGrade = ColorGradePreset.ULTRA_HDR_4K.defaultSettings()
                )

                _sharedVideoMeta.value = meta
                _sharedImportStatus.value = null
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Failed to import shared video", e)
                _sharedVideoMeta.value = null
                _sharedImportStatus.value = "শেয়ার করা ভিডিও লোড করা যায়নি: ${e.localizedMessage ?: "অজানা ত্রুটি"}"
            }
        }
    }

    fun saveReplicateToken(token: String) {
        viewModelScope.launch {
            prefsRepo.saveReplicateToken(token)
        }
    }

    fun updateUrlInput(value: String) {
        _urlInput.value = value
        _urlError.value = null
    }

    fun toggleIsolateVoiceOnExport(enabled: Boolean) {
        _isolateVoiceOnExport.value = enabled
    }

    fun setPreviewVideo(video: ExportedVideo?) {
        _previewVideo.value = video
    }

    fun loadShortsSourceFromUri(uri: Uri) {
        viewModelScope.launch {
            try {
                _urlError.value = null
                _aiState.value = AiAnalysisState.Idle
                _renderState.value = RenderState.Idle
                val meta = videoEngine.extractMetadata(uri)
                _shortsSource.value = meta
                createInitialManualClip(meta)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Failed to load video metadata", e)
                _urlError.value = "ভিডিওটি পড়া যায়নি: ${e.localizedMessage ?: "অজানা ত্রুটি"}"
            }
        }
    }

    fun loadShortsSourceFromUrl() {
        val raw = _urlInput.value.trim()
        if (raw.isBlank()) {
            _urlError.value = "অনুগ্রহ করে একটি ভিডিও লিংক পেস্ট করুন।"
            return
        }
        if (!raw.startsWith("http://") && !raw.startsWith("https://")) {
            _urlError.value = "সঠিক https:// ভিডিও লিংক দিন।"
            return
        }
        if (videoEngine.isUnsupportedPlatformWatchUrl(raw)) {
            _urlError.value =
                "YouTube বা সোশ্যাল প্ল্যাটফর্মের ওয়েবপেজ লিংক অ্যাপ থেকে সরাসরি ডাউনলোড করা যায় না। গ্যালারি থেকে ডাউনলোড করা ভিডিও বাছুন অথবা সরাসরি .mp4 লিংক দিন।"
            return
        }

        viewModelScope.launch {
            _urlError.value = null
            _urlLoadingProgress.value = 0
            try {
                val cacheDir = File(getApplication<Application>().cacheDir, "downloads").apply { mkdirs() }
                val targetFile = File(cacheDir, "source_${System.currentTimeMillis()}.mp4")
                replicateService.downloadDirectVideo(raw, targetFile) { pct ->
                    _urlLoadingProgress.value = pct
                }
                _urlLoadingProgress.value = null
                loadShortsSourceFromUri(Uri.fromFile(targetFile))
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Direct video download failed", e)
                _urlLoadingProgress.value = null
                _urlError.value = e.localizedMessage ?: "লিংক থেকে ভিডিও আনা যায়নি।"
            }
        }
    }

    fun analyzeWithGemini() {
        val meta = _shortsSource.value ?: return
        val uri = Uri.parse(meta.uriString)
        viewModelScope.launch {
            _aiState.value = AiAnalysisState.Analyzing("ভিডিও ফ্রেম প্রস্তুত করা হচ্ছে...")
            _renderState.value = RenderState.Idle
            try {
                val sampledFrames = videoEngine.sampleFramesForAi(uri, meta.durationMs, frameCount = 16)
                val generatedClips = geminiRepo.analyzeHighlights(
                    videoUri = uri,
                    metadata = meta,
                    sampledFrames = sampledFrames,
                    onStatusUpdate = { msg ->
                        _aiState.value = AiAnalysisState.Analyzing(msg)
                    }
                )
                if (generatedClips.isEmpty()) {
                    _aiState.value = AiAnalysisState.Error("ভিডিও থেকে কোনো ক্লিপ তৈরি করা যায়নি। আবার চেষ্টা করুন।")
                } else {
                    _clips.value = generatedClips
                    _selectedClipId.value = generatedClips.first().id
                    _selectedShotId.value = generatedClips.first().shots.firstOrNull()?.id
                    _aiState.value = AiAnalysisState.Success(generatedClips)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Gemini highlight analysis failed", e)
                _aiState.value = AiAnalysisState.Error(
                    e.localizedMessage ?: "AI বিশ্লেষণ ব্যর্থ হয়েছে। ইন্টারনেট সংযোগ পরীক্ষা করে আবার চেষ্টা করুন।"
                )
            }
        }
    }

    private fun createInitialManualClip(meta: VideoMetadata) {
        val len = minOf(30, meta.durationSec.coerceAtLeast(1))
        val shots = if (len >= 9) {
            val s1 = len / 3
            val s2 = (len * 2) / 3
            listOf(
                ShotCut(UUID.randomUUID().toString(), 0, s1, FocusRegion.LEFT, "শুরুর দৃশ্য (বাঁ পাশ)"),
                ShotCut(UUID.randomUUID().toString(), s1, s2, FocusRegion.RIGHT, "পরের কাট (ডান পাশ)"),
                ShotCut(UUID.randomUUID().toString(), s2, len, FocusRegion.CENTER, "শেষ দৃশ্য (মাঝখান)")
            )
        } else {
            listOf(
                ShotCut(UUID.randomUUID().toString(), 0, len, FocusRegion.CENTER, "মূল দৃশ্য")
            )
        }
        val clip = ClipHighlight(
            id = UUID.randomUUID().toString(),
            title = "৩০ সেকেন্ডের কাস্টম এডিট",
            reason = "নিজে নিজে শট কাট ও ফ্রেম এডিট করার জন্য প্রস্তুত",
            startSec = 0,
            endSec = len,
            shots = shots
        )
        _clips.value = listOf(clip)
        _selectedClipId.value = clip.id
        _selectedShotId.value = shots.firstOrNull()?.id
    }

    fun selectClip(clipId: String) {
        _selectedClipId.value = clipId
        val clip = _clips.value.firstOrNull { it.id == clipId }
        _selectedShotId.value = clip?.shots?.firstOrNull()?.id
        _renderState.value = RenderState.Idle
    }

    fun selectShot(shotId: String) {
        _selectedShotId.value = shotId
    }

    fun shiftSelectedClipWindow(deltaSec: Int) {
        val meta = _shortsSource.value ?: return
        val clipId = _selectedClipId.value ?: return
        _clips.value = _clips.value.map { clip ->
            if (clip.id != clipId) clip
            else {
                val len = clip.durationSec
                val maxStart = (meta.durationSec - len).coerceAtLeast(0)
                val newStart = (clip.startSec + deltaSec).coerceIn(0, maxStart)
                clip.copy(startSec = newStart, endSec = newStart + len)
            }
        }
    }

    fun updateShotFocusRegion(shotId: String, newRegion: FocusRegion) {
        val clipId = _selectedClipId.value ?: return
        _clips.value = _clips.value.map { clip ->
            if (clip.id != clipId) clip
            else {
                clip.copy(
                    shots = clip.shots.map { shot ->
                        if (shot.id == shotId) {
                            shot.copy(
                                focusRegion = newRegion,
                                actionNote = "${newRegion.labelBn} ফ্রেম কাট"
                            )
                        } else shot
                    }
                )
            }
        }
    }

    fun splitShot(shotId: String) {
        val clipId = _selectedClipId.value ?: return
        var newlyCreatedShotId: String? = null
        _clips.value = _clips.value.map { clip ->
            if (clip.id != clipId) clip
            else {
                val newShots = mutableListOf<ShotCut>()
                for (shot in clip.shots) {
                    if (shot.id == shotId && shot.durationSec >= 2) {
                        val mid = shot.startOffsetSec + (shot.durationSec / 2)
                        val nextRegion = when (shot.focusRegion) {
                            FocusRegion.LEFT, FocusRegion.CENTER_LEFT -> FocusRegion.RIGHT
                            FocusRegion.RIGHT, FocusRegion.CENTER_RIGHT -> FocusRegion.LEFT
                            else -> FocusRegion.RIGHT
                        }
                        val firstHalf = shot.copy(endOffsetSec = mid)
                        val secondHalf = ShotCut(
                            id = UUID.randomUUID().toString(),
                            startOffsetSec = mid,
                            endOffsetSec = shot.endOffsetSec,
                            focusRegion = nextRegion,
                            actionNote = "নতুন কাট (${nextRegion.labelBn})"
                        )
                        newlyCreatedShotId = secondHalf.id
                        newShots.add(firstHalf)
                        newShots.add(secondHalf)
                    } else {
                        newShots.add(shot)
                    }
                }
                clip.copy(shots = newShots)
            }
        }
        newlyCreatedShotId?.let { _selectedShotId.value = it }
    }

    fun deleteShot(shotId: String) {
        val clipId = _selectedClipId.value ?: return
        _clips.value = _clips.value.map { clip ->
            if (clip.id != clipId || clip.shots.size <= 1) clip
            else {
                val idx = clip.shots.indexOfFirst { it.id == shotId }
                if (idx == -1) clip
                else {
                    val mutable = clip.shots.toMutableList()
                    val removed = mutable.removeAt(idx)
                    if (idx > 0) {
                        mutable[idx - 1] = mutable[idx - 1].copy(endOffsetSec = removed.endOffsetSec)
                        _selectedShotId.value = mutable[idx - 1].id
                    } else {
                        mutable[0] = mutable[0].copy(startOffsetSec = removed.startOffsetSec)
                        _selectedShotId.value = mutable[0].id
                    }
                    clip.copy(shots = mutable)
                }
            }
        }
    }

    fun renderSelectedShort() {
        val meta = _shortsSource.value ?: return
        val clip = _clips.value.firstOrNull { it.id == _selectedClipId.value } ?: return
        val token = replicateToken.value
        val alsoRemoveAudio = _isolateVoiceOnExport.value

        viewModelScope.launch {
            try {
                _renderState.value = RenderState.Rendering(2, "৯:১৬ শর্ট-কাট রেন্ডার শুরু হচ্ছে...")
                val renderedShort = videoEngine.renderSmartShortsClip(
                    sourceUri = Uri.parse(meta.uriString),
                    highlight = clip,
                    sourceWidth = meta.width,
                    sourceHeight = meta.height,
                    onProgress = { pct ->
                        val scaled = if (alsoRemoveAudio) (pct * 0.45f).toInt() else pct
                        _renderState.value = RenderState.Rendering(
                            scaled,
                            "স্মার্ট শট-বাই-শট ৯:১৬ ফ্রেম রেন্ডার হচ্ছে ($pct%)..."
                        )
                    }
                )

                val finalExported = if (alsoRemoveAudio && token.isNotBlank()) {
                    val renderedUri = Uri.fromFile(File(renderedShort.filePath))
                    runVoiceIsolationPipeline(
                        sourceUri = renderedUri,
                        title = "${clip.title} (শুধু ভয়েস)",
                        durationSec = clip.durationSec,
                        token = token,
                        exportType = ExportType.SHORTS_CUT,
                        onProgress = { pct, msg ->
                            val scaled = 45 + (pct * 0.55f).toInt()
                            _renderState.value = RenderState.Rendering(scaled.coerceIn(45, 99), msg)
                        }
                    )
                } else {
                    renderedShort
                }

                prefsRepo.addExportedVideo(finalExported)
                _renderState.value = RenderState.Completed(finalExported)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Render failed", e)
                _renderState.value = RenderState.Error(
                    e.localizedMessage ?: "ভিডিও রেন্ডার করতে সমস্যা হয়েছে।"
                )
            }
        }
    }

    // Voice Isolator (Separate section)
    fun loadVoiceSourceFromUri(uri: Uri) {
        viewModelScope.launch {
            try {
                _voiceState.value = VoiceIsolationState.Idle
                _voiceSource.value = videoEngine.extractMetadata(uri)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Failed to read voice source metadata", e)
                _voiceState.value = VoiceIsolationState.Error("ভিডিওটি পড়া যায়নি: ${e.localizedMessage}")
            }
        }
    }

    fun loadVoiceSourceFromExport(exportedVideo: ExportedVideo) {
        val file = File(exportedVideo.filePath)
        if (file.exists()) {
            loadVoiceSourceFromUri(Uri.fromFile(file))
        } else if (!exportedVideo.mediaStoreUri.isNullOrBlank()) {
            loadVoiceSourceFromUri(Uri.parse(exportedVideo.mediaStoreUri))
        }
    }

    fun startPureVoiceIsolation() {
        val meta = _voiceSource.value ?: return
        val token = replicateToken.value
        if (token.isBlank()) {
            _voiceState.value = VoiceIsolationState.Error("Replicate API Token সেট করা নেই। উপরের সেটিংস থেকে Token দিন।")
            return
        }

        viewModelScope.launch {
            try {
                val result = runVoiceIsolationPipeline(
                    sourceUri = Uri.parse(meta.uriString),
                    title = "${meta.displayName.substringBeforeLast('.')} — শুধু ভয়েস",
                    durationSec = meta.durationSec,
                    token = token,
                    exportType = ExportType.VOICE_ISOLATED,
                    onProgress = { pct, detail ->
                        val step = when {
                            pct < 22 -> VoiceIsolationStep.EXTRACTING_AUDIO
                            pct < 42 -> VoiceIsolationStep.UPLOADING_AUDIO
                            pct < 82 -> VoiceIsolationStep.REMOVING_BACKGROUND
                            pct < 90 -> VoiceIsolationStep.DOWNLOADING_VOICE
                            else -> VoiceIsolationStep.MUXING_VIDEO
                        }
                        _voiceState.value = VoiceIsolationState.Processing(step, pct, detail)
                    }
                )
                prefsRepo.addExportedVideo(result)
                _voiceState.value = VoiceIsolationState.Completed(result)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Voice isolation failed", e)
                _voiceState.value = VoiceIsolationState.Error(
                    e.localizedMessage ?: "ব্যাকগ্রাউন্ড সাউন্ড রিমুভ করতে ব্যর্থ হয়েছে।"
                )
            }
        }
    }

    private suspend fun runVoiceIsolationPipeline(
        sourceUri: Uri,
        title: String,
        durationSec: Int,
        token: String,
        exportType: ExportType,
        onProgress: (Int, String) -> Unit
    ): ExportedVideo {
        onProgress(5, "ভিডিও থেকে অডিও ট্র্যাক বের করা হচ্ছে...")
        val extractedAudio = videoEngine.extractAudioOnlyFile(sourceUri) { pct ->
            onProgress((pct * 0.20f).toInt().coerceIn(2, 20), "অডিও আলাদা হচ্ছে ($pct%)...")
        }

        val tempDir = File(getApplication<Application>().cacheDir, "clipcraft_tmp").apply { mkdirs() }
        val pureVocalsFile = File(tempDir, "vocals_${System.currentTimeMillis()}.mp3")

        replicateService.isolatePureVocals(
            apiToken = token,
            inputAudioFile = extractedAudio,
            outputVocalsFile = pureVocalsFile
        ) { stageMsg, pct ->
            onProgress(pct, stageMsg)
        }

        onProgress(90, "পরিষ্কার ভয়েস ভিডিওর সাথে যুক্ত হচ্ছে...")
        val exported = videoEngine.muxPureVoiceWithVideo(
            sourceVideoUri = sourceUri,
            vocalsAudioFile = pureVocalsFile,
            title = title,
            durationSec = durationSec,
            exportType = exportType,
            onProgress = { pct ->
                onProgress(90 + (pct * 0.10f).toInt(), "ফাইনাল ভিডিও সেভ হচ্ছে ($pct%)...")
            }
        )

        runCatching {
            extractedAudio.delete()
            pureVocalsFile.delete()
        }
        return exported
    }

    // Multi-Language AI Dubbing (Separate section)
    fun loadDubSourceFromUri(uri: Uri) {
        viewModelScope.launch {
            try {
                _dubScriptState.value = DubScriptState.Idle
                _dubRenderState.value = DubRenderState.Idle
                _dubSource.value = videoEngine.extractMetadata(uri)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Failed to read dub source metadata", e)
                _dubScriptState.value = DubScriptState.Error("ভিডিওটি পড়া যায়নি: ${e.localizedMessage}")
            }
        }
    }

    fun loadDubSourceFromExport(exportedVideo: ExportedVideo) {
        val file = File(exportedVideo.filePath)
        if (file.exists()) {
            loadDubSourceFromUri(Uri.fromFile(file))
        } else if (!exportedVideo.mediaStoreUri.isNullOrBlank()) {
            loadDubSourceFromUri(Uri.parse(exportedVideo.mediaStoreUri))
        }
    }

    fun selectDubLanguage(language: DubLanguage) {
        if (_selectedDubLanguage.value != language) {
            _selectedDubLanguage.value = language
            _dubScriptState.value = DubScriptState.Idle
            _dubRenderState.value = DubRenderState.Idle
        }
    }

    fun updateCustomDubLanguage(value: String) {
        _customDubLanguage.value = value
        if (_selectedDubLanguage.value == DubLanguage.CUSTOM) {
            _dubScriptState.value = DubScriptState.Idle
            _dubRenderState.value = DubRenderState.Idle
        }
    }

    private fun resolveTargetLanguageName(): String {
        val lang = _selectedDubLanguage.value
        return if (lang == DubLanguage.CUSTOM) {
            _customDubLanguage.value.trim().ifBlank { "English" }
        } else {
            lang.englishName
        }
    }

    private fun resolveTargetLanguageLabelBn(): String {
        val lang = _selectedDubLanguage.value
        return if (lang == DubLanguage.CUSTOM) {
            _customDubLanguage.value.trim().ifBlank { "অন্য ভাষা" }
        } else {
            lang.labelBn
        }
    }

    fun extractDubScript() {
        val meta = _dubSource.value ?: return
        val lang = _selectedDubLanguage.value
        if (lang == DubLanguage.CUSTOM && _customDubLanguage.value.isBlank()) {
            _dubScriptState.value = DubScriptState.Error("অনুগ্রহ করে আপনি কোন ভাষায় ডাব করতে চান তার নাম লিখুন (যেমন: Japanese, Urdu, French)।")
            return
        }
        val targetLanguageName = resolveTargetLanguageName()
        val targetLabelBn = resolveTargetLanguageLabelBn()
        val uri = Uri.parse(meta.uriString)
        viewModelScope.launch {
            _dubScriptState.value = DubScriptState.Extracting("ভিডিওর অডিও ও সংলাপ বিশ্লেষণ হচ্ছে...")
            _dubRenderState.value = DubRenderState.Idle
            var extractedAudio: File? = null
            try {
                if (meta.fileSizeBytes > 14L * 1024L * 1024L) {
                    _dubScriptState.value = DubScriptState.Extracting("বড় ভিডিও থেকে অডিও আলাদা হচ্ছে...")
                    extractedAudio = videoEngine.extractAudioOnlyFile(uri) { _ -> }
                }
                _dubScriptState.value = DubScriptState.Extracting("AI দিয়ে $targetLabelBn অনুবাদ ও চরিত্রের কণ্ঠ ঠিক হচ্ছে...")
                val lines = geminiDubbingRepo.extractTimedDubScript(
                    videoUri = uri,
                    extractedAudioFile = extractedAudio,
                    metadata = meta,
                    targetLanguageName = targetLanguageName
                )
                _dubScriptState.value = DubScriptState.Ready(lines)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Dub script extraction failed", e)
                _dubScriptState.value = DubScriptState.Error(
                    e.localizedMessage ?: "$targetLabelBn সংলাপ তৈরি করতে সমস্যা হয়েছে।"
                )
            } finally {
                runCatching { extractedAudio?.delete() }
            }
        }
    }

    fun updateDubLineText(lineId: String, newText: String) {
        val current = _dubScriptState.value as? DubScriptState.Ready ?: return
        _dubScriptState.value = DubScriptState.Ready(
            current.lines.map { if (it.id == lineId) it.copy(translatedText = newText) else it }
        )
    }

    fun updateDubLineVoice(lineId: String, newVoice: DubVoiceType) {
        val current = _dubScriptState.value as? DubScriptState.Ready ?: return
        _dubScriptState.value = DubScriptState.Ready(
            current.lines.map {
                if (it.id == lineId) it.copy(voiceType = newVoice, speakerLabel = newVoice.labelBn) else it
            }
        )
    }

    fun deleteDubLine(lineId: String) {
        val current = _dubScriptState.value as? DubScriptState.Ready ?: return
        _dubScriptState.value = DubScriptState.Ready(
            current.lines.filterNot { it.id == lineId }
        )
    }

    fun renderDubbedVideo() {
        val meta = _dubSource.value ?: return
        val script = _dubScriptState.value as? DubScriptState.Ready ?: return
        if (script.lines.isEmpty()) return
        val selectedLang = _selectedDubLanguage.value
        val targetLanguageName = resolveTargetLanguageName()
        val targetLabelBn = resolveTargetLanguageLabelBn()

        viewModelScope.launch {
            val tempDir = File(getApplication<Application>().cacheDir, "clipcraft_tmp").apply { mkdirs() }
            val dubbedWav = File(tempDir, "dubbed_${System.currentTimeMillis()}.wav")
            try {
                _dubRenderState.value = DubRenderState.Rendering(5, "$targetLabelBn AI ভয়েস তৈরি শুরু হচ্ছে...")
                dubbingAudioEngine.buildTimedDubTrack(
                    lines = script.lines,
                    targetLanguage = selectedLang,
                    targetLanguageName = targetLanguageName,
                    totalDurationMs = meta.durationMs,
                    outputWavFile = dubbedWav
                ) { pct, msg ->
                    _dubRenderState.value = DubRenderState.Rendering(pct, msg)
                }

                _dubRenderState.value = DubRenderState.Rendering(88, "$targetLabelBn ডাবিং ভিডিওতে যুক্ত হচ্ছে...")
                val exported = videoEngine.muxPureVoiceWithVideo(
                    sourceVideoUri = Uri.parse(meta.uriString),
                    vocalsAudioFile = dubbedWav,
                    title = "${meta.displayName.substringBeforeLast('.')} — $targetLabelBn ডাব",
                    durationSec = meta.durationSec,
                    exportType = ExportType.AI_DUBBED,
                    onProgress = { pct ->
                        _dubRenderState.value = DubRenderState.Rendering(88 + (pct * 0.12f).toInt(), "ফাইনাল ডাবিং সেভ হচ্ছে ($pct%)...")
                    }
                )
                prefsRepo.addExportedVideo(exported)
                _dubRenderState.value = DubRenderState.Completed(exported)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Multi-language dub render failed", e)
                _dubRenderState.value = DubRenderState.Error(
                    e.localizedMessage ?: "ডাবিং ভিডিও তৈরি করতে সমস্যা হয়েছে।"
                )
            } finally {
                runCatching { dubbedWav.delete() }
            }
        }
    }

    // Pro Video Editor (CapCut-style HDR CC + Auto Captions + 1080p Free Export)
    fun loadProEditorSourceFromUri(uri: Uri) {
        viewModelScope.launch {
            try {
                _autoCaptionState.value = AutoCaptionState.Idle
                _proExportState.value = ProExportState.Idle
                val meta = videoEngine.extractMetadata(uri)
                _proProject.value = ProEditorProject(
                    sourceVideo = meta,
                    trimStartMs = 0L,
                    trimEndMs = meta.durationMs.coerceAtLeast(1_000L),
                    colorGrade = ColorGradePreset.ULTRA_HDR_4K.defaultSettings()
                )
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Failed to read Pro Editor source", e)
                _proExportState.value = ProExportState.Error("ভিডিওটি পড়া যায়নি: ${e.localizedMessage}")
            }
        }
    }

    fun loadProEditorSourceFromExport(exportedVideo: ExportedVideo) {
        val file = File(exportedVideo.filePath)
        if (file.exists()) {
            loadProEditorSourceFromUri(Uri.fromFile(file))
        } else if (!exportedVideo.mediaStoreUri.isNullOrBlank()) {
            loadProEditorSourceFromUri(Uri.parse(exportedVideo.mediaStoreUri))
        }
    }

    fun selectColorPreset(preset: ColorGradePreset) {
        _proProject.value = _proProject.value.copy(colorGrade = preset.defaultSettings())
    }

    fun updateColorGrade(transform: (ColorGradeSettings) -> ColorGradeSettings) {
        val current = _proProject.value
        _proProject.value = current.copy(colorGrade = transform(current.colorGrade))
    }

    fun updateProTrim(startMs: Long, endMs: Long) {
        val maxDur = _proProject.value.sourceVideo?.durationMs?.coerceAtLeast(1_000L) ?: return
        val safeStart = startMs.coerceIn(0L, (maxDur - 500L).coerceAtLeast(0L))
        val safeEnd = endMs.coerceIn(safeStart + 500L, maxDur)
        _proProject.value = _proProject.value.copy(trimStartMs = safeStart, trimEndMs = safeEnd)
    }

    fun updateProSpeed(speed: Float) {
        _proProject.value = _proProject.value.copy(playbackSpeed = speed.coerceIn(0.5f, 2.0f))
    }

    fun updateProVolume(volume: Float) {
        _proProject.value = _proProject.value.copy(volumeMultiplier = volume.coerceIn(0f, 1.5f))
    }

    fun updateProAspectRatio(ratio: EditorAspectRatio) {
        _proProject.value = _proProject.value.copy(aspectRatio = ratio)
    }

    fun updateCaptionLanguage(language: CaptionLanguage) {
        _proProject.value = _proProject.value.copy(captionLanguage = language)
    }

    fun updateCaptionStyle(style: CaptionAnimationStyle) {
        _proProject.value = _proProject.value.copy(captionStyle = style, captionsEnabled = true)
    }

    fun toggleCaptionsEnabled(enabled: Boolean) {
        _proProject.value = _proProject.value.copy(captionsEnabled = enabled)
    }

    fun updateCaptionScale(scale: Float) {
        _proProject.value = _proProject.value.copy(captionScale = scale.coerceIn(0.7f, 1.45f))
    }

    fun updateCaptionPositionY(posY: Float) {
        _proProject.value = _proProject.value.copy(captionPositionY = posY.coerceIn(0.14f, 0.88f))
    }

    fun updateCustomTextOverlay(transform: (EditorTextOverlay) -> EditorTextOverlay) {
        val current = _proProject.value
        _proProject.value = current.copy(customTextOverlay = transform(current.customTextOverlay))
    }

    fun generateAutoCaptions() {
        val project = _proProject.value
        val meta = project.sourceVideo ?: return
        val uri = Uri.parse(meta.uriString)
        viewModelScope.launch {
            _autoCaptionState.value = AutoCaptionState.Generating("অডিও শুনে অটো ক্যাপশন তৈরি হচ্ছে...")
            var extractedAudio: File? = null
            try {
                if (meta.fileSizeBytes > 14L * 1024L * 1024L) {
                    _autoCaptionState.value = AutoCaptionState.Generating("বড় ভিডিও থেকে অডিও আলাদা হচ্ছে...")
                    extractedAudio = videoEngine.extractAudioOnlyFile(uri) { _ -> }
                }
                val captions = geminiAutoCaptionRepo.generateAutoCaptions(
                    videoUri = uri,
                    extractedAudioFile = extractedAudio,
                    metadata = meta,
                    language = project.captionLanguage
                )
                _proProject.value = _proProject.value.copy(
                    captions = captions,
                    captionsEnabled = true
                )
                _autoCaptionState.value = AutoCaptionState.Ready(captions.size)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Auto caption generation failed", e)
                _autoCaptionState.value = AutoCaptionState.Error(
                    e.localizedMessage ?: "অটো ক্যাপশন তৈরি করতে সমস্যা হয়েছে।"
                )
            } finally {
                runCatching { extractedAudio?.delete() }
            }
        }
    }

    fun updateCaptionText(captionId: String, newText: String) {
        val current = _proProject.value
        _proProject.value = current.copy(
            captions = current.captions.map { if (it.id == captionId) it.copy(text = newText) else it }
        )
    }

    fun deleteCaptionItem(captionId: String) {
        val current = _proProject.value
        _proProject.value = current.copy(
            captions = current.captions.filterNot { it.id == captionId }
        )
    }

    fun addManualCaption(atMs: Long) {
        val current = _proProject.value
        val maxDur = current.sourceVideo?.durationMs ?: return
        val start = atMs.coerceIn(0L, (maxDur - 800L).coerceAtLeast(0L))
        val end = (start + 2000L).coerceAtMost(maxDur)
        val added = AutoCaptionItem(
            id = UUID.randomUUID().toString(),
            startMs = start,
            endMs = end,
            text = "নতুন ক্যাপশন"
        )
        _proProject.value = current.copy(
            captions = (current.captions + added).sortedBy { it.startMs },
            captionsEnabled = true
        )
    }

    fun exportProVideo1080p() {
        val project = _proProject.value
        if (project.sourceVideo == null) return
        viewModelScope.launch {
            try {
                _proExportState.value = ProExportState.Exporting(
                    progressPercent = 2,
                    stageLabel = "1080p Full HD HDR রেন্ডার শুরু হচ্ছে..."
                )
                val exported = videoEngine.renderProEditedVideo(project) { pct ->
                    _proExportState.value = ProExportState.Exporting(
                        progressPercent = pct,
                        stageLabel = "1080p HD ভিডিও + HDR ও ক্যাপশন প্রসেস হচ্ছে ($pct%)..."
                    )
                }
                prefsRepo.addExportedVideo(exported)
                _proExportState.value = ProExportState.Completed(exported)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "1080p Pro Export failed", e)
                _proExportState.value = ProExportState.Error(
                    e.localizedMessage ?: "1080p ভিডিও এক্সপোর্ট করতে সমস্যা হয়েছে।"
                )
            }
        }
    }

    fun deleteExport(video: ExportedVideo) {
        viewModelScope.launch(Dispatchers.IO) {
            runCatching { File(video.filePath).delete() }
            prefsRepo.removeExportedVideo(video.id)
        }
    }
}
