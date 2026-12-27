package com.foldreader.app.data.preferences

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.foldreader.app.domain.model.PdfFitMode
import com.foldreader.app.domain.model.ReaderFontFamily
import com.foldreader.app.domain.model.ReaderTheme
import com.foldreader.app.domain.model.ReadingMode
import com.foldreader.app.domain.model.ReadingPreferences
import com.foldreader.app.domain.model.ScreenOrientationLock
import com.foldreader.app.domain.model.TextAlignMode
import com.foldreader.app.domain.model.TranslationDisplayMode
import com.foldreader.app.domain.model.TranslationEngine
import com.foldreader.app.domain.model.TranslationSourceLang
import com.foldreader.app.domain.model.TtsEngine
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.readingPrefsDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "reading_preferences"
)

class ReadingPreferencesStore(private val context: Context) {

    private object Keys {
        val THEME = stringPreferencesKey("theme")
        val FONT_SIZE_SP = intPreferencesKey("font_size_sp")
        val LINE_HEIGHT = floatPreferencesKey("line_height")
        val FONT_FAMILY = stringPreferencesKey("font_family")
        val FORCE_DUAL_INNER = booleanPreferencesKey("force_dual_inner")
        val MARGIN_HORIZONTAL_DP = intPreferencesKey("margin_horizontal_dp")
        val MARGIN_VERTICAL_DP = intPreferencesKey("margin_vertical_dp")
        val PARAGRAPH_SPACING_DP = intPreferencesKey("paragraph_spacing_dp")
        val IMMERSIVE_MODE = booleanPreferencesKey("immersive_mode")
        val PDF_FIT_MODE = stringPreferencesKey("pdf_fit_mode")
        val AUTO_CROP_PDF = booleanPreferencesKey("auto_crop_pdf_margins")
        val ORIENTATION_LOCK = stringPreferencesKey("orientation_lock")
        val READING_MODE = stringPreferencesKey("reading_mode")
        val PAGE_TURN_SOUND = booleanPreferencesKey("page_turn_sound")
        val READING_RULER = booleanPreferencesKey("reading_ruler")
        val AUTO_JOIN_LINES = booleanPreferencesKey("auto_join_broken_lines")
        val TEXT_ALIGN = stringPreferencesKey("text_align_mode")
        val VOLUME_KEYS_TURN = booleanPreferencesKey("volume_keys_turn_page")
        val BRIGHTNESS_OVERRIDE = floatPreferencesKey("brightness_override")
        val DIMMER_ALPHA = floatPreferencesKey("dimmer_alpha")
        val AUTO_OPEN_LAST_BOOK = booleanPreferencesKey("auto_open_last_book")
        val AUTO_CLOSE_BG_MINUTES = intPreferencesKey("auto_close_bg_minutes")
        val PAGE_FLIP_ANIMATION = booleanPreferencesKey("page_flip_animation")
        val HINGE_FLEX_TURN = booleanPreferencesKey("hinge_flex_turn")
        val TTS_ENGINE = stringPreferencesKey("tts_engine")
        val GEMINI_API_KEYS = stringPreferencesKey("gemini_api_keys")
        val TTS_VOICE = stringPreferencesKey("tts_voice")
        val TTS_STYLE = stringPreferencesKey("tts_style")
        val TTS_SPEED = floatPreferencesKey("tts_speed")
        val TRANSLATION_ENGINE = stringPreferencesKey("translation_engine")
        val GOOGLE_TRANSLATE_API_KEY = stringPreferencesKey("google_translate_api_key")
        val TRANSLATION_DISPLAY_MODE = stringPreferencesKey("translation_display_mode")
        val TRANSLATION_SOURCE_LANG = stringPreferencesKey("translation_source_lang")
    }

    val preferencesFlow: Flow<ReadingPreferences> = context.readingPrefsDataStore.data.map { prefs ->
        fromPrefs(prefs)
    }

    suspend fun update(transform: (ReadingPreferences) -> ReadingPreferences) {
        context.readingPrefsDataStore.edit { prefs ->
            val updated = transform(fromPrefs(prefs))
            prefs[Keys.THEME] = updated.theme.name
            prefs[Keys.FONT_SIZE_SP] = updated.fontSizeSp.coerceIn(13, 30)
            prefs[Keys.LINE_HEIGHT] = updated.lineHeight.coerceIn(1.2f, 2.1f)
            prefs[Keys.FONT_FAMILY] = updated.fontFamily.name
            prefs[Keys.FORCE_DUAL_INNER] = updated.forceDualPageOnInner
            prefs[Keys.MARGIN_HORIZONTAL_DP] = updated.marginHorizontalDp.coerceIn(4, 48)
            prefs[Keys.MARGIN_VERTICAL_DP] = updated.marginVerticalDp.coerceIn(4, 48)
            prefs[Keys.PARAGRAPH_SPACING_DP] = updated.paragraphSpacingDp.coerceIn(2, 28)
            prefs[Keys.IMMERSIVE_MODE] = updated.immersiveMode
            prefs[Keys.PDF_FIT_MODE] = updated.pdfFitMode.name
            prefs[Keys.AUTO_CROP_PDF] = updated.autoCropPdfMargins
            prefs[Keys.ORIENTATION_LOCK] = updated.orientationLock.name
            prefs[Keys.READING_MODE] = updated.readingMode.name
            prefs[Keys.PAGE_TURN_SOUND] = updated.pageTurnSoundEnabled
            prefs[Keys.READING_RULER] = updated.readingRulerEnabled
            prefs[Keys.AUTO_JOIN_LINES] = updated.autoJoinBrokenLines
            prefs[Keys.TEXT_ALIGN] = updated.textAlignMode.name
            prefs[Keys.VOLUME_KEYS_TURN] = updated.volumeKeysTurnPage
            prefs[Keys.BRIGHTNESS_OVERRIDE] = if (updated.brightnessOverride < 0f) -1f
                else updated.brightnessOverride.coerceIn(0.02f, 1f)
            prefs[Keys.DIMMER_ALPHA] = updated.dimmerAlpha.coerceIn(0f, 0.60f)
            prefs[Keys.AUTO_OPEN_LAST_BOOK] = updated.autoOpenLastBook
            prefs[Keys.AUTO_CLOSE_BG_MINUTES] = updated.autoCloseBackgroundMinutes.coerceIn(0, 60)
            prefs[Keys.PAGE_FLIP_ANIMATION] = updated.pageFlipAnimationEnabled
            prefs[Keys.HINGE_FLEX_TURN] = updated.hingeFlexTurnEnabled
            prefs[Keys.TTS_ENGINE] = updated.ttsEngine.name
            prefs[Keys.GEMINI_API_KEYS] = updated.geminiApiKeys
                .map { it.trim() }
                .filter { it.isNotEmpty() }
                .distinct()
                .joinToString("\n")
            prefs[Keys.TTS_VOICE] = updated.ttsVoice.trim().ifEmpty { "Sulafat" }
            prefs[Keys.TTS_STYLE] = updated.ttsStyle.trim()
            prefs[Keys.TTS_SPEED] = updated.ttsSpeed.coerceIn(0.75f, 2.0f)
            prefs[Keys.TRANSLATION_ENGINE] = updated.translationEngine.name
            prefs[Keys.GOOGLE_TRANSLATE_API_KEY] = updated.googleTranslateApiKey.trim()
            prefs[Keys.TRANSLATION_DISPLAY_MODE] = updated.translationDisplayMode.name
            prefs[Keys.TRANSLATION_SOURCE_LANG] = updated.translationSourceLang.name
        }
    }

    private fun fromPrefs(prefs: Preferences): ReadingPreferences {
        val theme = prefs[Keys.THEME]?.let { name ->
            ReaderTheme.entries.firstOrNull { it.name == name }
        } ?: ReaderTheme.SEPIA
        val fontFamily = prefs[Keys.FONT_FAMILY]?.let { name ->
            ReaderFontFamily.entries.firstOrNull { it.name == name }
        } ?: ReaderFontFamily.SERIF
        val pdfFitMode = prefs[Keys.PDF_FIT_MODE]?.let { name ->
            PdfFitMode.entries.firstOrNull { it.name == name }
        } ?: PdfFitMode.FIT_PAGE
        val orientationLock = prefs[Keys.ORIENTATION_LOCK]?.let { name ->
            ScreenOrientationLock.entries.firstOrNull { it.name == name }
        } ?: ScreenOrientationLock.AUTO
        val readingMode = prefs[Keys.READING_MODE]?.let { name ->
            ReadingMode.entries.firstOrNull { it.name == name }
        } ?: ReadingMode.PAGED
        val textAlign = prefs[Keys.TEXT_ALIGN]?.let { name ->
            TextAlignMode.entries.firstOrNull { it.name == name }
        } ?: TextAlignMode.JUSTIFY
        val ttsEngine = prefs[Keys.TTS_ENGINE]?.let { name ->
            TtsEngine.entries.firstOrNull { it.name == name }
        } ?: TtsEngine.GEMINI_FLASH
        val rawKeys = prefs[Keys.GEMINI_API_KEYS].orEmpty()
        val apiKeys = rawKeys.lineSequence().map { it.trim() }.filter { it.isNotEmpty() }.distinct().toList()
        val translationEngine = prefs[Keys.TRANSLATION_ENGINE]?.let { name ->
            TranslationEngine.entries.firstOrNull { it.name == name }
        } ?: TranslationEngine.GOOGLE_CLOUD
        val translationDisplayMode = prefs[Keys.TRANSLATION_DISPLAY_MODE]?.let { name ->
            TranslationDisplayMode.entries.firstOrNull { it.name == name }
        } ?: TranslationDisplayMode.OFF
        val translationSourceLang = prefs[Keys.TRANSLATION_SOURCE_LANG]?.let { name ->
            TranslationSourceLang.entries.firstOrNull { it.name == name }
        } ?: TranslationSourceLang.AUTO

        return ReadingPreferences(
            theme = theme,
            fontSizeSp = (prefs[Keys.FONT_SIZE_SP] ?: 18).coerceIn(13, 30),
            lineHeight = (prefs[Keys.LINE_HEIGHT] ?: 1.55f).coerceIn(1.2f, 2.1f),
            fontFamily = fontFamily,
            forceDualPageOnInner = prefs[Keys.FORCE_DUAL_INNER] ?: true,
            marginHorizontalDp = (prefs[Keys.MARGIN_HORIZONTAL_DP] ?: 16).coerceIn(4, 48),
            marginVerticalDp = (prefs[Keys.MARGIN_VERTICAL_DP] ?: 14).coerceIn(4, 48),
            paragraphSpacingDp = (prefs[Keys.PARAGRAPH_SPACING_DP] ?: 12).coerceIn(2, 28),
            immersiveMode = prefs[Keys.IMMERSIVE_MODE] ?: true,
            pdfFitMode = pdfFitMode,
            autoCropPdfMargins = prefs[Keys.AUTO_CROP_PDF] ?: false,
            orientationLock = orientationLock,
            readingMode = readingMode,
            pageTurnSoundEnabled = prefs[Keys.PAGE_TURN_SOUND] ?: true,
            readingRulerEnabled = prefs[Keys.READING_RULER] ?: false,
            autoJoinBrokenLines = prefs[Keys.AUTO_JOIN_LINES] ?: true,
            textAlignMode = textAlign,
            volumeKeysTurnPage = prefs[Keys.VOLUME_KEYS_TURN] ?: false,
            brightnessOverride = prefs[Keys.BRIGHTNESS_OVERRIDE] ?: -1f,
            dimmerAlpha = (prefs[Keys.DIMMER_ALPHA] ?: 0f).coerceIn(0f, 0.60f),
            autoOpenLastBook = prefs[Keys.AUTO_OPEN_LAST_BOOK] ?: false,
            autoCloseBackgroundMinutes = prefs[Keys.AUTO_CLOSE_BG_MINUTES] ?: 10,
            pageFlipAnimationEnabled = prefs[Keys.PAGE_FLIP_ANIMATION] ?: true,
            hingeFlexTurnEnabled = prefs[Keys.HINGE_FLEX_TURN] ?: true,
            ttsEngine = ttsEngine,
            geminiApiKeys = apiKeys,
            ttsVoice = prefs[Keys.TTS_VOICE]?.takeIf { it.isNotBlank() } ?: "Sulafat",
            ttsStyle = prefs[Keys.TTS_STYLE] ?: "warm, calm audiobook narrator with gentle pacing",
            ttsSpeed = (prefs[Keys.TTS_SPEED] ?: 1.0f).coerceIn(0.75f, 2.0f),
            translationEngine = translationEngine,
            googleTranslateApiKey = prefs[Keys.GOOGLE_TRANSLATE_API_KEY].orEmpty().trim(),
            translationDisplayMode = translationDisplayMode,
            translationSourceLang = translationSourceLang
        )
    }
}
