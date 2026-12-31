package com.testradar.app.ui.theme

import androidx.compose.material3.ColorScheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.ui.graphics.Color
import com.testradar.app.data.model.ColorSeed

object ColorPalettes {

    fun previewSwatch(seed: ColorSeed): Color = when (seed) {
        ColorSeed.DYNAMIC -> Color(0xFF8AB4F8)
        ColorSeed.PIXEL_BLUE -> Color(0xFF669DF6)
        ColorSeed.SAGE -> Color(0xFF81C784)
        ColorSeed.TERRACOTTA -> Color(0xFFE88B68)
        ColorSeed.LAVENDER -> Color(0xFFB39DDB)
    }

    fun schemeFor(seed: ColorSeed, darkTheme: Boolean): ColorScheme {
        return when (seed) {
            ColorSeed.PIXEL_BLUE, ColorSeed.DYNAMIC -> if (darkTheme) PixelBlueDark else PixelBlueLight
            ColorSeed.SAGE -> if (darkTheme) SageDark else SageLight
            ColorSeed.TERRACOTTA -> if (darkTheme) TerracottaDark else TerracottaLight
            ColorSeed.LAVENDER -> if (darkTheme) LavenderDark else LavenderLight
        }
    }

    private val PixelBlueDark = darkColorScheme(
        primary = Color(0xFFA8C7FA),
        onPrimary = Color(0xFF062E6F),
        primaryContainer = Color(0xFF0842A0),
        onPrimaryContainer = Color(0xFFD3E3FD),
        secondary = Color(0xFFC2E7FF),
        onSecondary = Color(0xFF003355),
        secondaryContainer = Color(0xFF004A77),
        onSecondaryContainer = Color(0xFFC2E7FF),
        tertiary = Color(0xFFFFD699),
        onTertiary = Color(0xFF472A00),
        tertiaryContainer = Color(0xFF653E00),
        onTertiaryContainer = Color(0xFFFFDDB0),
        error = Color(0xFFFFB4AB),
        onError = Color(0xFF690005),
        errorContainer = Color(0xFF93000A),
        onErrorContainer = Color(0xFFFFDAD6),
        background = Color(0xFF111318),
        onBackground = Color(0xFFE2E2E9),
        surface = Color(0xFF111318),
        onSurface = Color(0xFFE2E2E9),
        surfaceVariant = Color(0xFF44474F),
        onSurfaceVariant = Color(0xFFC4C6D0),
        outline = Color(0xFF8E9099),
        outlineVariant = Color(0xFF44474F),
        surfaceContainerLowest = Color(0xFF0C0E13),
        surfaceContainerLow = Color(0xFF191C22),
        surfaceContainer = Color(0xFF1D2026),
        surfaceContainerHigh = Color(0xFF282A31),
        surfaceContainerHighest = Color(0xFF33353C)
    )

    private val PixelBlueLight = lightColorScheme(
        primary = Color(0xFF1A56DB),
        onPrimary = Color(0xFFFFFFFF),
        primaryContainer = Color(0xFFD8E2FF),
        onPrimaryContainer = Color(0xFF001A41),
        secondary = Color(0xFF3E5F90),
        onSecondary = Color(0xFFFFFFFF),
        secondaryContainer = Color(0xFFD6E3FF),
        onSecondaryContainer = Color(0xFF001B3E),
        tertiary = Color(0xFF855300),
        onTertiary = Color(0xFFFFFFFF),
        tertiaryContainer = Color(0xFFFFDDB3),
        onTertiaryContainer = Color(0xFF2A1700),
        error = Color(0xFFBA1A1A),
        onError = Color(0xFFFFFFFF),
        errorContainer = Color(0xFFFFDAD6),
        onErrorContainer = Color(0xFF410002),
        background = Color(0xFFF8F9FF),
        onBackground = Color(0xFF191C20),
        surface = Color(0xFFF8F9FF),
        onSurface = Color(0xFF191C20),
        surfaceVariant = Color(0xFFE0E2EC),
        onSurfaceVariant = Color(0xFF44474E),
        outline = Color(0xFF74777F),
        outlineVariant = Color(0xFFC4C6D0),
        surfaceContainerLowest = Color(0xFFFFFFFF),
        surfaceContainerLow = Color(0xFFF2F3FA),
        surfaceContainer = Color(0xFFECEEF4),
        surfaceContainerHigh = Color(0xFFE6E8EE),
        surfaceContainerHighest = Color(0xFFE0E2E8)
    )

    private val SageDark = darkColorScheme(
        primary = Color(0xFFA2D399),
        onPrimary = Color(0xFF0D3811),
        primaryContainer = Color(0xFF245026),
        onPrimaryContainer = Color(0xFFBEF0B4),
        secondary = Color(0xFFBACCB3),
        onSecondary = Color(0xFF253423),
        secondaryContainer = Color(0xFF3B4B38),
        onSecondaryContainer = Color(0xFFD6E8CE),
        tertiary = Color(0xFFFFCC80),
        onTertiary = Color(0xFF492900),
        tertiaryContainer = Color(0xFF683D00),
        onTertiaryContainer = Color(0xFFFFDCBA),
        error = Color(0xFFFFB4AB),
        onError = Color(0xFF690005),
        errorContainer = Color(0xFF93000A),
        onErrorContainer = Color(0xFFFFDAD6),
        background = Color(0xFF111410),
        onBackground = Color(0xFFE1E4DC),
        surface = Color(0xFF111410),
        onSurface = Color(0xFFE1E4DC),
        surfaceVariant = Color(0xFF424940),
        onSurfaceVariant = Color(0xFFC2C9BD),
        outline = Color(0xFF8C9388),
        outlineVariant = Color(0xFF424940),
        surfaceContainerLowest = Color(0xFF0C0F0B),
        surfaceContainerLow = Color(0xFF191D18),
        surfaceContainer = Color(0xFF1D211C),
        surfaceContainerHigh = Color(0xFF272B26),
        surfaceContainerHighest = Color(0xFF323630)
    )

    private val SageLight = lightColorScheme(
        primary = Color(0xFF36693D),
        onPrimary = Color(0xFFFFFFFF),
        primaryContainer = Color(0xFFB8F1B8),
        onPrimaryContainer = Color(0xFF002108),
        secondary = Color(0xFF52634F),
        onSecondary = Color(0xFFFFFFFF),
        secondaryContainer = Color(0xFFD5E8CF),
        onSecondaryContainer = Color(0xFF101F10),
        tertiary = Color(0xFF845400),
        onTertiary = Color(0xFFFFFFFF),
        tertiaryContainer = Color(0xFFFFDDB5),
        onTertiaryContainer = Color(0xFF2A1800),
        error = Color(0xFFBA1A1A),
        onError = Color(0xFFFFFFFF),
        errorContainer = Color(0xFFFFDAD6),
        onErrorContainer = Color(0xFF410002),
        background = Color(0xFFF6FBF2),
        onBackground = Color(0xFF181D18),
        surface = Color(0xFFF6FBF2),
        onSurface = Color(0xFF181D18),
        surfaceVariant = Color(0xFFDEE5D9),
        onSurfaceVariant = Color(0xFF424940),
        outline = Color(0xFF72796F),
        outlineVariant = Color(0xFFC2C9BD),
        surfaceContainerLowest = Color(0xFFFFFFFF),
        surfaceContainerLow = Color(0xFFF0F5EC),
        surfaceContainer = Color(0xFFEBEFE7),
        surfaceContainerHigh = Color(0xFFE5EAE1),
        surfaceContainerHighest = Color(0xFFDFE4DB)
    )

    private val TerracottaDark = darkColorScheme(
        primary = Color(0xFFFFB599),
        onPrimary = Color(0xFF561F09),
        primaryContainer = Color(0xFF73351C),
        onPrimaryContainer = Color(0xFFFFDBCE),
        secondary = Color(0xFFE7BDB0),
        onSecondary = Color(0xFF442A21),
        secondaryContainer = Color(0xFF5D4036),
        onSecondaryContainer = Color(0xFFFFDBCE),
        tertiary = Color(0xFFF0C975),
        onTertiary = Color(0xFF3E2D00),
        tertiaryContainer = Color(0xFF5A4300),
        onTertiaryContainer = Color(0xFFFFDF9B),
        error = Color(0xFFFFB4AB),
        onError = Color(0xFF690005),
        errorContainer = Color(0xFF93000A),
        onErrorContainer = Color(0xFFFFDAD6),
        background = Color(0xFF181210),
        onBackground = Color(0xFFEDE0DC),
        surface = Color(0xFF181210),
        onSurface = Color(0xFFEDE0DC),
        surfaceVariant = Color(0xFF53433E),
        onSurfaceVariant = Color(0xFFD8C2BA),
        outline = Color(0xFFA08D86),
        outlineVariant = Color(0xFF53433E),
        surfaceContainerLowest = Color(0xFF120D0B),
        surfaceContainerLow = Color(0xFF211A18),
        surfaceContainer = Color(0xFF251E1B),
        surfaceContainerHigh = Color(0xFF302826),
        surfaceContainerHighest = Color(0xFF3B3330)
    )

    private val TerracottaLight = lightColorScheme(
        primary = Color(0xFF904B30),
        onPrimary = Color(0xFFFFFFFF),
        primaryContainer = Color(0xFFFFDBCE),
        onPrimaryContainer = Color(0xFF370E00),
        secondary = Color(0xFF77574C),
        onSecondary = Color(0xFFFFFFFF),
        secondaryContainer = Color(0xFFFFDBCE),
        onSecondaryContainer = Color(0xFF2C160E),
        tertiary = Color(0xFF735B0E),
        onTertiary = Color(0xFFFFFFFF),
        tertiaryContainer = Color(0xFFFFE087),
        onTertiaryContainer = Color(0xFF241A00),
        error = Color(0xFFBA1A1A),
        onError = Color(0xFFFFFFFF),
        errorContainer = Color(0xFFFFDAD6),
        onErrorContainer = Color(0xFF410002),
        background = Color(0xFFFFF8F6),
        onBackground = Color(0xFF231917),
        surface = Color(0xFFFFF8F6),
        onSurface = Color(0xFF231917),
        surfaceVariant = Color(0xFFF5DDD5),
        onSurfaceVariant = Color(0xFF53433E),
        outline = Color(0xFF85736D),
        outlineVariant = Color(0xFFD8C2BA),
        surfaceContainerLowest = Color(0xFFFFFFFF),
        surfaceContainerLow = Color(0xFFFFF1EC),
        surfaceContainer = Color(0xFFFCEAE4),
        surfaceContainerHigh = Color(0xFFF6E4DF),
        surfaceContainerHighest = Color(0xFFF0DFD9)
    )

    private val LavenderDark = darkColorScheme(
        primary = Color(0xFFCFBCFF),
        onPrimary = Color(0xFF381E72),
        primaryContainer = Color(0xFF4F378A),
        onPrimaryContainer = Color(0xFFE9DDFF),
        secondary = Color(0xFFCBC2DB),
        onSecondary = Color(0xFF332D41),
        secondaryContainer = Color(0xFF4A4458),
        onSecondaryContainer = Color(0xFFE8DEF8),
        tertiary = Color(0xFFFFCC80),
        onTertiary = Color(0xFF4A2800),
        tertiaryContainer = Color(0xFF693C00),
        onTertiaryContainer = Color(0xFFFFDCBA),
        error = Color(0xFFFFB4AB),
        onError = Color(0xFF690005),
        errorContainer = Color(0xFF93000A),
        onErrorContainer = Color(0xFFFFDAD6),
        background = Color(0xFF141218),
        onBackground = Color(0xFFE6E0E9),
        surface = Color(0xFF141218),
        onSurface = Color(0xFFE6E0E9),
        surfaceVariant = Color(0xFF49454E),
        onSurfaceVariant = Color(0xFFCAC4CF),
        outline = Color(0xFF948F99),
        outlineVariant = Color(0xFF49454E),
        surfaceContainerLowest = Color(0xFF0F0D13),
        surfaceContainerLow = Color(0xFF1D1B20),
        surfaceContainer = Color(0xFF211F26),
        surfaceContainerHigh = Color(0xFF2B2930),
        surfaceContainerHighest = Color(0xFF36343B)
    )

    private val LavenderLight = lightColorScheme(
        primary = Color(0xFF6750A4),
        onPrimary = Color(0xFFFFFFFF),
        primaryContainer = Color(0xFFE9DDFF),
        onPrimaryContainer = Color(0xFF22005D),
        secondary = Color(0xFF625B71),
        onSecondary = Color(0xFFFFFFFF),
        secondaryContainer = Color(0xFFE8DEF8),
        onSecondaryContainer = Color(0xFF1E192B),
        tertiary = Color(0xFF845400),
        onTertiary = Color(0xFFFFFFFF),
        tertiaryContainer = Color(0xFFFFDDB5),
        onTertiaryContainer = Color(0xFF2A1800),
        error = Color(0xFFBA1A1A),
        onError = Color(0xFFFFFFFF),
        errorContainer = Color(0xFFFFDAD6),
        onErrorContainer = Color(0xFF410002),
        background = Color(0xFFFDF8FF),
        onBackground = Color(0xFF1D1B20),
        surface = Color(0xFFFDF8FF),
        onSurface = Color(0xFF1D1B20),
        surfaceVariant = Color(0xFFE7E0EB),
        onSurfaceVariant = Color(0xFF49454E),
        outline = Color(0xFF7A757F),
        outlineVariant = Color(0xFFCAC4CF),
        surfaceContainerLowest = Color(0xFFFFFFFF),
        surfaceContainerLow = Color(0xFFF7F2FA),
        surfaceContainer = Color(0xFFF2ECF4),
        surfaceContainerHigh = Color(0xFFECE6EE),
        surfaceContainerHighest = Color(0xFFE6E0E9)
    )
}
