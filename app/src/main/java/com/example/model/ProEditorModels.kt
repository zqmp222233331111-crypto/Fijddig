package com.example.model

enum class ColorGradePreset(
    val labelBn: String,
    val badgeText: String,
    val descriptionBn: String,
    val previewColorHex: Long
) {
    NONE(
        labelBn = "মূল",
        badgeText = "RAW",
        descriptionBn = "আসল ভিডিও কোনো কালার গ্রেডিং ছাড়া",
        previewColorHex = 0xFF64748B
    ),
    ULTRA_HDR_4K(
        labelBn = "Ultra HDR 4K",
        badgeText = "4K HDR",
        descriptionBn = "এক ক্লিকে ৪কে শার্পনেস, ক্রিস্প চোখ-চুল ও আল্ট্রা HDR",
        previewColorHex = 0xFF38BDF8
    ),
    ALIGHT_HDR_CC(
        labelBn = "Alight HDR CC",
        badgeText = "HDR CC",
        descriptionBn = "গ্লসি স্কিন, ডিপ শ্যাডো ও Alight Motion-এর মতো তীক্ষ্ণ CC",
        previewColorHex = 0xFFF59E0B
    ),
    HDR_BLUE(
        labelBn = "HDR & Blue",
        badgeText = "BLUE CC",
        descriptionBn = "ডিপ টিল-ব্লু শ্যাডো, ক্রিস্প ডিটেইল ও সিনেম্যাটিক নীল টোন",
        previewColorHex = 0xFF0EA5E9
    ),
    HDR_CRIMSON_GLOW(
        labelBn = "HDR Red Glow",
        badgeText = "RED GLOW",
        descriptionBn = "টিল ব্যাকড্রপ, উজ্জ্বল স্কিন গ্লো ও গাঢ় লাল পপ",
        previewColorHex = 0xFFF43F5E
    ),
    CRYSTAL_4K(
        labelBn = "4K Crystal",
        badgeText = "1080/4K",
        descriptionBn = "সুপার ক্রিস্প মাইক্রো-কনট্রাস্ট ও ন্যাচারাল ৪কে ক্ল্যারিটি",
        previewColorHex = 0xFF10B981
    ),
    GOLDEN_CINEMA(
        labelBn = "Golden Cinema",
        badgeText = "CINEMA",
        descriptionBn = "উষ্ণ গোল্ডেন হাইলাইট ও টিল শ্যাডো মুভি গ্রেডিং",
        previewColorHex = 0xFFD97706
    ),
    DARK_MOODY_HDR(
        labelBn = "Dark Moody",
        badgeText = "MOODY",
        descriptionBn = "গাঢ় কালো শ্যাডো, হাই ক্ল্যারিটি ও ভিনিয়েট ড্রামা",
        previewColorHex = 0xFF6366F1
    ),
    VIBRANT_REELS(
        labelBn = "Vibrant Reels",
        badgeText = "POP",
        descriptionBn = "রিলস ও শর্টসের জন্য উজ্জ্বল প্রাণবন্ত কালার পপ",
        previewColorHex = 0xFFEC4899
    );

    fun defaultSettings(): ColorGradeSettings = when (this) {
        NONE -> ColorGradeSettings(preset = this)
        ULTRA_HDR_4K -> ColorGradeSettings(
            preset = this,
            brightness = 0.03f,
            contrast = 0.24f,
            saturation = 0.22f,
            sharpness = 1.05f,
            hdrDepth = 1.00f,
            blueTealTone = 0.12f,
            crimsonGlow = 0.10f,
            vignette = 0.16f
        )
        ALIGHT_HDR_CC -> ColorGradeSettings(
            preset = this,
            brightness = 0.04f,
            contrast = 0.34f,
            saturation = 0.26f,
            sharpness = 1.25f,
            hdrDepth = 1.25f,
            blueTealTone = 0.18f,
            crimsonGlow = 0.22f,
            vignette = 0.28f
        )
        HDR_BLUE -> ColorGradeSettings(
            preset = this,
            brightness = -0.02f,
            contrast = 0.30f,
            saturation = 0.08f,
            sharpness = 1.15f,
            hdrDepth = 1.15f,
            blueTealTone = 0.85f,
            crimsonGlow = 0.04f,
            vignette = 0.42f
        )
        HDR_CRIMSON_GLOW -> ColorGradeSettings(
            preset = this,
            brightness = 0.06f,
            contrast = 0.28f,
            saturation = 0.18f,
            sharpness = 0.95f,
            hdrDepth = 0.95f,
            blueTealTone = 0.46f,
            crimsonGlow = 0.88f,
            vignette = 0.36f
        )
        CRYSTAL_4K -> ColorGradeSettings(
            preset = this,
            brightness = 0.02f,
            contrast = 0.18f,
            saturation = 0.16f,
            sharpness = 1.35f,
            hdrDepth = 0.72f,
            blueTealTone = 0.04f,
            crimsonGlow = 0.05f,
            vignette = 0.08f
        )
        GOLDEN_CINEMA -> ColorGradeSettings(
            preset = this,
            brightness = 0.01f,
            contrast = 0.26f,
            saturation = 0.20f,
            sharpness = 0.70f,
            hdrDepth = 0.82f,
            blueTealTone = 0.25f,
            crimsonGlow = 0.36f,
            vignette = 0.35f
        )
        DARK_MOODY_HDR -> ColorGradeSettings(
            preset = this,
            brightness = -0.07f,
            contrast = 0.42f,
            saturation = -0.18f,
            sharpness = 1.10f,
            hdrDepth = 1.20f,
            blueTealTone = 0.45f,
            crimsonGlow = 0.0f,
            vignette = 0.56f
        )
        VIBRANT_REELS -> ColorGradeSettings(
            preset = this,
            brightness = 0.06f,
            contrast = 0.20f,
            saturation = 0.45f,
            sharpness = 0.82f,
            hdrDepth = 0.65f,
            blueTealTone = 0.05f,
            crimsonGlow = 0.25f,
            vignette = 0.10f
        )
    }
}

data class ColorGradeSettings(
    val preset: ColorGradePreset = ColorGradePreset.NONE,
    val brightness: Float = 0f,
    val contrast: Float = 0f,
    val saturation: Float = 0f,
    val sharpness: Float = 0f,
    val hdrDepth: Float = 0f,
    val blueTealTone: Float = 0f,
    val crimsonGlow: Float = 0f,
    val vignette: Float = 0f
)

enum class EditorAspectRatio(
    val labelBn: String,
    val targetWidth: Int,
    val targetHeight: Int
) {
    ORIGINAL("অরিজিনাল", 0, 0),
    PORTRAIT_9_16("৯:১৬ Reels", 1080, 1920),
    LANDSCAPE_16_9("১৬:৯ HD", 1920, 1080),
    SQUARE_1_1("১:১ Square", 1080, 1080),
    FEED_4_5("৪:৫ Feed", 1080, 1350)
}

enum class CaptionAnimationStyle(
    val labelBn: String,
    val tagText: String,
    val previewAccentHex: Long
) {
    HORMOZI_KARAOKE("হরমোজ়ি কারাওকে", "WORD POP", 0xFFFACC15),
    NEON_GLOW_POP("নিয়ন গ্লো পপ", "NEON", 0xFF22D3EE),
    YELLOW_COMIC_BOLD("বোল্ড ইয়েলো সিনেমা", "BOLD", 0xFFFBBF24),
    DARK_PILL_TYPEWRITER("ডার্ক পিল টাইপ", "TYPE", 0xFF94A3B8),
    FIRE_GRADIENT_BOUNCE("ফায়ার বাউন্স", "FIRE", 0xFFFB7185),
    MINIMAL_WHITE_FADE("মিনিমাল হোয়াইট", "CLEAN", 0xFFF8FAFC),
    CYBER_BOX_SLIDE("সাইবার স্লাইড বক্স", "CYBER", 0xFF38BDF8),
    RAINBOW_WORD_BURST("কালার ওয়ার্ড বার্স্ট", "BURST", 0xFFA855F7)
}

enum class CaptionLanguage(
    val labelBn: String,
    val promptInstruction: String
) {
    AUTO_ORIGINAL(
        labelBn = "মূল ভাষা (অটো)",
        promptInstruction = "Write captions in the exact spoken language (using Bengali script if Bengali, Hindi Devanagari if Hindi, or English if English)."
    ),
    BENGALI(
        labelBn = "বাংলা",
        promptInstruction = "Transcribe and translate every spoken phrase into natural Bengali script."
    ),
    ENGLISH(
        labelBn = "English",
        promptInstruction = "Transcribe and translate every spoken phrase into crisp English."
    ),
    HINDI(
        labelBn = "হিন্দি",
        promptInstruction = "Transcribe and translate every spoken phrase into natural Hindi Devanagari."
    ),
    BANGLISH(
        labelBn = "Banglish",
        promptInstruction = "Transcribe/translate into punchy natural Banglish (Bengali words written in English/Roman script for Reels)."
    )
}

data class AutoCaptionItem(
    val id: String,
    val startMs: Long,
    val endMs: Long,
    val text: String
)

enum class OverlayTextColor(val labelBn: String, val argb: Int) {
    WHITE("সাদা", 0xFFFFFFFF.toInt()),
    GOLD("সোনালি", 0xFFFACC15.toInt()),
    CYAN("নিয়ন নীল", 0xFF22D3EE.toInt()),
    CORAL("লাল-গোলাপি", 0xFFFB7185.toInt())
}

data class EditorTextOverlay(
    val text: String = "",
    val color: OverlayTextColor = OverlayTextColor.WHITE,
    val positionYNormalized: Float = 0.14f,
    val scale: Float = 1.0f
)

data class CaptionOverlayConfig(
    val captions: List<AutoCaptionItem> = emptyList(),
    val captionsEnabled: Boolean = true,
    val style: CaptionAnimationStyle = CaptionAnimationStyle.HORMOZI_KARAOKE,
    val captionScale: Float = 1.0f,
    val captionPositionY: Float = 0.78f,
    val customTextOverlay: EditorTextOverlay = EditorTextOverlay()
)

data class ProEditorProject(
    val sourceVideo: VideoMetadata? = null,
    val trimStartMs: Long = 0L,
    val trimEndMs: Long = 0L,
    val playbackSpeed: Float = 1.0f,
    val volumeMultiplier: Float = 1.0f,
    val aspectRatio: EditorAspectRatio = EditorAspectRatio.ORIGINAL,
    val colorGrade: ColorGradeSettings = ColorGradePreset.NONE.defaultSettings(),
    val captions: List<AutoCaptionItem> = emptyList(),
    val captionStyle: CaptionAnimationStyle = CaptionAnimationStyle.HORMOZI_KARAOKE,
    val captionLanguage: CaptionLanguage = CaptionLanguage.AUTO_ORIGINAL,
    val captionScale: Float = 1.0f,
    val captionPositionY: Float = 0.78f,
    val captionsEnabled: Boolean = true,
    val customTextOverlay: EditorTextOverlay = EditorTextOverlay()
) {
    fun toOverlayConfig(): CaptionOverlayConfig = CaptionOverlayConfig(
        captions = captions,
        captionsEnabled = captionsEnabled,
        style = captionStyle,
        captionScale = captionScale,
        captionPositionY = captionPositionY,
        customTextOverlay = customTextOverlay
    )
}

sealed interface AutoCaptionState {
    data object Idle : AutoCaptionState
    data class Generating(val message: String) : AutoCaptionState
    data class Ready(val count: Int) : AutoCaptionState
    data class Error(val message: String) : AutoCaptionState
}

sealed interface ProExportState {
    data object Idle : ProExportState
    data class Exporting(val progressPercent: Int, val stageLabel: String) : ProExportState
    data class Completed(val exportedVideo: ExportedVideo) : ProExportState
    data class Error(val message: String) : ProExportState
}
