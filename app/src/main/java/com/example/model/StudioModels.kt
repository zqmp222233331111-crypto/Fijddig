package com.example.model

import com.squareup.moshi.JsonClass

enum class FocusRegion(
    val labelBn: String,
    val shortLabel: String,
    val normalizedCenterX: Float
) {
    LEFT("বাঁ পাশ", "বাঁ", 0.12f),
    CENTER_LEFT("মাঝ-বাঁ", "মা-বাঁ", 0.31f),
    CENTER("মাঝখান", "মাঝ", 0.50f),
    CENTER_RIGHT("মাঝ-ডান", "মা-ডান", 0.69f),
    RIGHT("ডান পাশ", "ডান", 0.88f),
    FULL_FIT("পুরো ফ্রেম", "ফিট", -1f);

    companion object {
        fun fromCode(code: String): FocusRegion {
            return entries.firstOrNull {
                it.name.equals(code.trim(), ignoreCase = true)
            } ?: CENTER
        }
    }
}

data class ShotCut(
    val id: String,
    val startOffsetSec: Int,
    val endOffsetSec: Int,
    val focusRegion: FocusRegion,
    val actionNote: String
) {
    val durationSec: Int get() = (endOffsetSec - startOffsetSec).coerceAtLeast(1)
}

data class ClipHighlight(
    val id: String,
    val title: String,
    val reason: String,
    val startSec: Int,
    val endSec: Int,
    val shots: List<ShotCut>
) {
    val durationSec: Int get() = (endSec - startSec).coerceAtLeast(1)
}

data class VideoMetadata(
    val uriString: String,
    val displayName: String,
    val durationMs: Long,
    val width: Int,
    val height: Int,
    val fileSizeBytes: Long
) {
    val durationSec: Int get() = (durationMs / 1000L).toInt().coerceAtLeast(1)
    val aspectLabel: String
        get() = when {
            width <= 0 || height <= 0 -> "HD"
            width > height -> "16:9 ল্যান্ডস্কেপ"
            height > width -> "9:16 পোর্ট্রেট"
            else -> "1:1 স্কয়ার"
        }
}

enum class ExportType(val labelBn: String) {
    SHORTS_CUT("স্মার্ট শর্টস (৯:১৬)"),
    VOICE_ISOLATED("শুধু ভয়েস (ব্যাকগ্রাউন্ড রিমুভড)"),
    AI_DUBBED("AI ডাবিং"),
    PRO_EDIT("Pro এডিট (1080p HD)")
}

@JsonClass(generateAdapter = true)
data class ExportedVideo(
    val id: String,
    val title: String,
    val filePath: String,
    val mediaStoreUri: String?,
    val createdAtMs: Long,
    val durationSec: Int,
    val exportTypeName: String,
    val sizeBytes: Long
) {
    val exportType: ExportType
        get() = when (exportTypeName) {
            "BENGALI_DUBBED" -> ExportType.AI_DUBBED
            else -> ExportType.entries.firstOrNull { it.name == exportTypeName } ?: ExportType.SHORTS_CUT
        }
}

sealed interface AiAnalysisState {
    data object Idle : AiAnalysisState
    data class Analyzing(val statusMessage: String) : AiAnalysisState
    data class Success(val clips: List<ClipHighlight>) : AiAnalysisState
    data class Error(val message: String) : AiAnalysisState
}

sealed interface RenderState {
    data object Idle : RenderState
    data class Rendering(val progressPercent: Int, val stageLabel: String) : RenderState
    data class Completed(val exportedVideo: ExportedVideo) : RenderState
    data class Error(val message: String) : RenderState
}

enum class VoiceIsolationStep(val labelBn: String) {
    EXTRACTING_AUDIO("১. ভিডিও থেকে অডিও আলাদা হচ্ছে..."),
    UPLOADING_AUDIO("২. নিরাপদ AI সার্ভারে পাঠানো হচ্ছে..."),
    REMOVING_BACKGROUND("৩. ব্যাকগ্রাউন্ড মিউজিক ও নয়েজ রিমুভ হচ্ছে..."),
    DOWNLOADING_VOICE("৪. পরিষ্কার ভয়েস ডাউনলোড হচ্ছে..."),
    MUXING_VIDEO("৫. পরিষ্কার ভয়েসসহ নতুন ভিডিও তৈরি হচ্ছে...")
}

sealed interface VoiceIsolationState {
    data object Idle : VoiceIsolationState
    data class Processing(
        val step: VoiceIsolationStep,
        val progressPercent: Int,
        val detail: String = ""
    ) : VoiceIsolationState
    data class Completed(val exportedVideo: ExportedVideo) : VoiceIsolationState
    data class Error(val message: String) : VoiceIsolationState
}

enum class DubLanguage(
    val labelBn: String,
    val englishName: String,
    val localeTag: String,
    val fallbackLocaleTag: String
) {
    BENGALI("বাংলা", "Bengali", "bn-BD", "bn-IN"),
    HINDI("হিন্দি (हिन्दी)", "Hindi", "hi-IN", "hi-IN"),
    ENGLISH("ইংলিশ (English)", "English", "en-US", "en-GB"),
    ARABIC("আরবি (العربية)", "Arabic", "ar-SA", "ar-EG"),
    SPANISH("স্প্যানিশ (Español)", "Spanish", "es-ES", "es-US"),
    CUSTOM("অন্য ভাষা", "Custom", "en-US", "en-US")
}

enum class DubVoiceType(
    val labelBn: String,
    val geminiVoiceName: String,
    val ttsPitch: Float
) {
    MALE_DEEP("ছেলে (গভীর)", "Fenrir", 0.82f),
    MALE_NORMAL("ছেলে (সাধারণ)", "Charon", 0.94f),
    FEMALE_SOFT("মেয়ে (কোমল)", "Aoede", 1.14f),
    FEMALE_EXPRESSIVE("মেয়ে (তেজী)", "Kore", 1.22f),
    NARRATOR("বর্ণনাকারী", "Puck", 1.0f);

    companion object {
        fun fromCode(code: String): DubVoiceType {
            return entries.firstOrNull {
                it.name.equals(code.trim(), ignoreCase = true)
            } ?: MALE_NORMAL
        }
    }
}

data class DubDialogueLine(
    val id: String,
    val startMs: Long,
    val endMs: Long,
    val speakerLabel: String,
    val voiceType: DubVoiceType,
    val originalText: String,
    val translatedText: String
)

sealed interface DubScriptState {
    data object Idle : DubScriptState
    data class Extracting(val message: String) : DubScriptState
    data class Ready(val lines: List<DubDialogueLine>) : DubScriptState
    data class Error(val message: String) : DubScriptState
}

sealed interface DubRenderState {
    data object Idle : DubRenderState
    data class Rendering(val progressPercent: Int, val stageLabel: String) : DubRenderState
    data class Completed(val exportedVideo: ExportedVideo) : DubRenderState
    data class Error(val message: String) : DubRenderState
}
