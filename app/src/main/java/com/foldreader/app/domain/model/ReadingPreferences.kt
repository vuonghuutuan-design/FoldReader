package com.foldreader.app.domain.model

enum class ReaderTheme(
    val label: String,
    val backgroundHex: String,
    val textHex: String,
    val secondaryTextHex: String,
    val gutterHex: String,
    val isDark: Boolean = false
) {
    LIGHT(
        label = "Ngày",
        backgroundHex = "#FFFFFF",
        textHex = "#1C1B1A",
        secondaryTextHex = "#5F5B55",
        gutterHex = "#ECEAE4",
        isDark = false
    ),
    EINK(
        label = "Giấy E-ink mờ",
        backgroundHex = "#F1F1EC",
        textHex = "#2B2B28",
        secondaryTextHex = "#63635C",
        gutterHex = "#DDDDD5",
        isDark = false
    ),
    SEPIA(
        label = "Giấy cũ",
        backgroundHex = "#F4ECD8",
        textHex = "#3E2F1C",
        secondaryTextHex = "#7A664D",
        gutterHex = "#DFD3B6",
        isDark = false
    ),
    MINT(
        label = "Xanh lá dịu mắt",
        backgroundHex = "#DCEAD8",
        textHex = "#223322",
        secondaryTextHex = "#4B634B",
        gutterHex = "#C2D6BC",
        isDark = false
    ),
    TWILIGHT(
        label = "Chạng vạng",
        backgroundHex = "#252930",
        textHex = "#D6D9DF",
        secondaryTextHex = "#959CA6",
        gutterHex = "#353B45",
        isDark = true
    ),
    AMOLED_DARK(
        label = "Ban đêm AMOLED",
        backgroundHex = "#000000",
        textHex = "#D8D4CC",
        secondaryTextHex = "#8C877E",
        gutterHex = "#1A1A1A",
        isDark = true
    ),
    WARM_NIGHT(
        label = "Đêm ấm",
        backgroundHex = "#19130E",
        textHex = "#DFC9AC",
        secondaryTextHex = "#9E876C",
        gutterHex = "#2C2219",
        isDark = true
    )
}

enum class ReaderFontFamily(val label: String, val cssFamily: String) {
    SERIF("Có chân (Serif)", "Georgia, 'Noto Serif', serif"),
    SANS("Không chân (Sans)", "'Roboto', 'Noto Sans', sans-serif"),
    MONO("Đều chữ (Mono)", "'Roboto Mono', monospace")
}

enum class PdfFitMode(val label: String) {
    FIT_PAGE("Vừa trang"),
    FIT_WIDTH("Vừa ngang")
}

enum class ScreenOrientationLock(val label: String) {
    AUTO("Tự động"),
    PORTRAIT("Khóa dọc"),
    LANDSCAPE("Khóa ngang")
}

enum class ReadingMode(val label: String) {
    VERTICAL_SCROLL("Cuộn dọc"),
    PAGED("Lật trang sách")
}

enum class TextAlignMode(val label: String) {
    LEFT("Trái"),
    JUSTIFY("Đều")
}

enum class TtsEngine(val label: String, val shortLabel: String, val modelId: String?) {
    GEMINI_FLASH("Gemini 3.8 Flash TTS", "Gemini", "gemini-3.8-flash-tts"),
    GEMINI_FLASH_LITE("Gemini 3.8 Flash-Lite TTS", "Gemini Lite", "gemini-3.8-flash-lite-tts"),
    ANDROID_LOCAL("Giọng máy (Offline)", "TTS máy", null)
}

enum class TtsSleepTimer(val label: String, val minutes: Int?) {
    OFF("Tắt", null),
    MIN_15("15 phút", 15),
    MIN_30("30 phút", 30),
    MIN_45("45 phút", 45),
    MIN_60("60 phút", 60),
    END_OF_CHAPTER("Hết chương", -1)
}

data class GeminiVoiceOption(
    val id: String,
    val displayName: String,
    val description: String = ""
) {
    companion object {
        val PREBUILT_DEFAULTS: List<GeminiVoiceOption> = listOf(
            GeminiVoiceOption("Sulafat", "Sulafat", "Ấm áp, kể chuyện"),
            GeminiVoiceOption("Kore", "Kore", "Rõ ràng, chắc chắn"),
            GeminiVoiceOption("Aoede", "Aoede", "Nhẹ nhàng, tự nhiên"),
            GeminiVoiceOption("Achernar", "Achernar", "Êm ái, dịu nhẹ"),
            GeminiVoiceOption("Vindemiatrix", "Vindemiatrix", "Ôn hòa, sâu lắng"),
            GeminiVoiceOption("Puck", "Puck", "Tươi vui, linh hoạt"),
            GeminiVoiceOption("Charon", "Charon", "Trầm ấm, truyền cảm"),
            GeminiVoiceOption("Fenrir", "Fenrir", "Mạnh mẽ, kịch tính"),
            GeminiVoiceOption("Gacrux", "Gacrux", "Trưởng thành, điềm tĩnh"),
            GeminiVoiceOption("Zephyr", "Zephyr", "Sáng, rõ lời"),
            GeminiVoiceOption("Leda", "Leda", "Trẻ trung"),
            GeminiVoiceOption("Enceladus", "Enceladus", "Thì thầm, nhẹ hơi"),
            GeminiVoiceOption("Algieba", "Algieba", "Mượt mà"),
            GeminiVoiceOption("Achird", "Achird", "Thân thiện"),
            GeminiVoiceOption("Sadaltager", "Sadaltager", "Trí thức, thuyết minh")
        )
    }
}

data class TtsStylePreset(
    val id: String,
    val label: String,
    val prompt: String
) {
    companion object {
        val DEFAULTS: List<TtsStylePreset> = listOf(
            TtsStylePreset("natural", "Tự nhiên", ""),
            TtsStylePreset("warm", "Kể chuyện ấm áp", "warm, calm audiobook narrator with gentle pacing"),
            TtsStylePreset("thriller", "Trinh thám kịch tính", "suspenseful, measured detective thriller narrator"),
            TtsStylePreset("bedtime", "Nhẹ nhàng ru ngủ", "soft, slow, soothing bedtime storyteller"),
            TtsStylePreset("news", "Rõ ràng, mạch lạc", "clear, crisp, neutral newsreader")
        )
    }
}

enum class TranslationEngine(val label: String, val shortLabel: String) {
    GOOGLE_CLOUD("Google Cloud Translation API", "Google Translate"),
    GEMINI_AI("Google Gemini AI (dịch văn học)", "Gemini AI")
}

enum class TranslationDisplayMode(val label: String, val description: String) {
    OFF("Tắt dịch", "Chỉ hiển thị nguyên bản"),
    BILINGUAL_SPREAD(
        "Song ngữ qua bản lề",
        "Trang trái nguyên văn · Trang phải tiếng Việt (tự hiện dưới đoạn khi gập)"
    ),
    INLINE_BELOW(
        "Song ngữ dưới đoạn",
        "Hiển thị bản dịch tiếng Việt ngay bên dưới từng đoạn gốc"
    ),
    VIETNAMESE_ONLY(
        "Chỉ tiếng Việt",
        "Thay thế toàn bộ nội dung đọc bằng bản dịch tiếng Việt"
    )
}

enum class TranslationSourceLang(val code: String?, val label: String) {
    AUTO(null, "Tự nhận diện"),
    EN("en", "Tiếng Anh"),
    ZH("zh-CN", "Tiếng Trung"),
    JA("ja", "Tiếng Nhật"),
    KO("ko", "Tiếng Hàn"),
    FR("fr", "Tiếng Pháp"),
    RU("ru", "Tiếng Nga")
}

data class ReadingPreferences(
    val theme: ReaderTheme = ReaderTheme.SEPIA,
    val fontSizeSp: Int = 18,
    val lineHeight: Float = 1.55f,
    val fontFamily: ReaderFontFamily = ReaderFontFamily.SERIF,
    val forceDualPageOnInner: Boolean = true,
    val marginHorizontalDp: Int = 16,
    val marginVerticalDp: Int = 14,
    val paragraphSpacingDp: Int = 12,
    val immersiveMode: Boolean = true,
    val pdfFitMode: PdfFitMode = PdfFitMode.FIT_PAGE,
    val autoCropPdfMargins: Boolean = false,
    val orientationLock: ScreenOrientationLock = ScreenOrientationLock.AUTO,
    val readingMode: ReadingMode = ReadingMode.PAGED,
    val pageTurnSoundEnabled: Boolean = true,
    val readingRulerEnabled: Boolean = false,
    val autoJoinBrokenLines: Boolean = true,
    val textAlignMode: TextAlignMode = TextAlignMode.JUSTIFY,
    val volumeKeysTurnPage: Boolean = false,
    val brightnessOverride: Float = -1f, // -1f = system default, else 0.02f..1.0f
    val dimmerAlpha: Float = 0f, // 0f..0.60f
    val autoOpenLastBook: Boolean = false,
    val autoCloseBackgroundMinutes: Int = 10, // 0 = off, 5 / 10 / 30
    // Physical book spread & hinge posture ergonomics
    val pageFlipAnimationEnabled: Boolean = true,
    val hingeFlexTurnEnabled: Boolean = true,
    // Gemini TTS settings
    val ttsEngine: TtsEngine = TtsEngine.GEMINI_FLASH,
    val geminiApiKeys: List<String> = emptyList(),
    val ttsVoice: String = "Sulafat",
    val ttsStyle: String = "warm, calm audiobook narrator with gentle pacing",
    val ttsSpeed: Float = 1.0f,
    // Vietnamese translation settings (Google Cloud Translation API v2 + Gemini AI)
    val translationEngine: TranslationEngine = TranslationEngine.GOOGLE_CLOUD,
    val googleTranslateApiKey: String = "",
    val translationDisplayMode: TranslationDisplayMode = TranslationDisplayMode.OFF,
    val translationSourceLang: TranslationSourceLang = TranslationSourceLang.AUTO
)
