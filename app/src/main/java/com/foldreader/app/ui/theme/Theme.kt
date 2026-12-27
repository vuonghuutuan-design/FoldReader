package com.foldreader.app.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import com.foldreader.app.domain.model.ReaderTheme

private val LightColors = lightColorScheme(
    primary = Color(0xFF7B542E),
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFF3E4D2),
    onPrimaryContainer = Color(0xFF3A240E),
    background = Color(0xFFFAF8F5),
    onBackground = Color(0xFF1C1B1A),
    surface = Color(0xFFFFFFFF),
    onSurface = Color(0xFF1C1B1A),
    surfaceVariant = Color(0xFFEEE8DE),
    onSurfaceVariant = Color(0xFF5D554B),
    outline = Color(0xFFCFC6B8)
)

private val EinkColors = lightColorScheme(
    primary = Color(0xFF4F4F48),
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFE3E3DA),
    onPrimaryContainer = Color(0xFF262622),
    background = Color(0xFFF1F1EC),
    onBackground = Color(0xFF2B2B28),
    surface = Color(0xFFE8E8E1),
    onSurface = Color(0xFF2B2B28),
    surfaceVariant = Color(0xFFDDDDD5),
    onSurfaceVariant = Color(0xFF5A5A53),
    outline = Color(0xFFBDBDB3)
)

private val SepiaColors = lightColorScheme(
    primary = Color(0xFF7A4B22),
    onPrimary = Color(0xFFFFF8EC),
    primaryContainer = Color(0xFFE9DBBF),
    onPrimaryContainer = Color(0xFF33210F),
    background = Color(0xFFF4ECD8),
    onBackground = Color(0xFF3E2F1C),
    surface = Color(0xFFECE2CA),
    onSurface = Color(0xFF3E2F1C),
    surfaceVariant = Color(0xFFE2D6B8),
    onSurfaceVariant = Color(0xFF69563E),
    outline = Color(0xFFCBBC9B)
)

private val MintColors = lightColorScheme(
    primary = Color(0xFF3D6B42),
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFC7DFC3),
    onPrimaryContainer = Color(0xFF1B331E),
    background = Color(0xFFDCEAD8),
    onBackground = Color(0xFF223322),
    surface = Color(0xFFD1E2CD),
    onSurface = Color(0xFF223322),
    surfaceVariant = Color(0xFFC2D6BC),
    onSurfaceVariant = Color(0xFF435943),
    outline = Color(0xFFA6BEA0)
)

private val TwilightColors = darkColorScheme(
    primary = Color(0xFF8AB4F8),
    onPrimary = Color(0xFF132238),
    primaryContainer = Color(0xFF313946),
    onPrimaryContainer = Color(0xFFDDE6F5),
    background = Color(0xFF252930),
    onBackground = Color(0xFFD6D9DF),
    surface = Color(0xFF2D323B),
    onSurface = Color(0xFFD6D9DF),
    surfaceVariant = Color(0xFF383E49),
    onSurfaceVariant = Color(0xFF9EA6B2),
    outline = Color(0xFF4E5664)
)

private val AmoledDarkColors = darkColorScheme(
    primary = Color(0xFFD4AC7E),
    onPrimary = Color(0xFF1C1308),
    primaryContainer = Color(0xFF2B2116),
    onPrimaryContainer = Color(0xFFF1DEC4),
    background = Color(0xFF000000),
    onBackground = Color(0xFFD8D4CC),
    surface = Color(0xFF0C0C0C),
    onSurface = Color(0xFFD8D4CC),
    surfaceVariant = Color(0xFF1A1A1A),
    onSurfaceVariant = Color(0xFF9C968C),
    outline = Color(0xFF2E2C28)
)

private val WarmNightColors = darkColorScheme(
    primary = Color(0xFFDAA972),
    onPrimary = Color(0xFF22160A),
    primaryContainer = Color(0xFF35281C),
    onPrimaryContainer = Color(0xFFF2DEC3),
    background = Color(0xFF19130E),
    onBackground = Color(0xFFDFC9AC),
    surface = Color(0xFF231A13),
    onSurface = Color(0xFFDFC9AC),
    surfaceVariant = Color(0xFF2F241B),
    onSurfaceVariant = Color(0xFFA68F74),
    outline = Color(0xFF473729)
)

@Composable
fun FoldReaderTheme(
    readerTheme: ReaderTheme = ReaderTheme.SEPIA,
    content: @Composable () -> Unit
) {
    val colors = when (readerTheme) {
        ReaderTheme.LIGHT -> LightColors
        ReaderTheme.EINK -> EinkColors
        ReaderTheme.SEPIA -> SepiaColors
        ReaderTheme.MINT -> MintColors
        ReaderTheme.TWILIGHT -> TwilightColors
        ReaderTheme.AMOLED_DARK -> AmoledDarkColors
        ReaderTheme.WARM_NIGHT -> WarmNightColors
    }

    MaterialTheme(
        colorScheme = colors,
        typography = Typography(),
        content = content
    )
}
