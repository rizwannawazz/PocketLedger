package com.example.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

@Immutable
data class LedgerColors(
    val inflow: Color,
    val inflowContainer: Color,
    val lent: Color,
    val lentContainer: Color,
    val heroStart: Color,
    val heroEnd: Color,
    val goldAccent: Color,
    val cardBorder: Color
)

val LocalLedgerColors = staticCompositionLocalOf {
    LedgerColors(
        inflow = InflowEmeraldLight,
        inflowContainer = InflowEmeraldContainerLight,
        lent = LentAmberLight,
        lentContainer = LentAmberContainerLight,
        heroStart = HeroEmeraldStart,
        heroEnd = HeroEmeraldEnd,
        goldAccent = GoldAccent,
        cardBorder = OutlineLight
    )
}

private val LightColorScheme = lightColorScheme(
    primary = EmeraldPrimaryLight,
    onPrimary = OnEmeraldPrimaryLight,
    primaryContainer = EmeraldContainerLight,
    onPrimaryContainer = OnEmeraldContainerLight,
    secondary = SlateSecondaryLight,
    onSecondary = OnSlateSecondaryLight,
    secondaryContainer = SlateContainerLight,
    onSecondaryContainer = OnSlateContainerLight,
    tertiary = AmberTertiaryLight,
    onTertiary = OnAmberTertiaryLight,
    tertiaryContainer = AmberContainerLight,
    onTertiaryContainer = OnAmberContainerLight,
    background = AlabasterBackgroundLight,
    onBackground = OnSurfaceLight,
    surface = PureSurfaceLight,
    onSurface = OnSurfaceLight,
    surfaceVariant = SurfaceVariantLight,
    onSurfaceVariant = OnSurfaceVariantLight,
    surfaceContainerLowest = PureSurfaceLight,
    surfaceContainerLow = Color(0xFFFBFDFB),
    surfaceContainer = SurfaceVariantLight,
    outline = OutlineLight,
    outlineVariant = OutlineLight,
    error = ErrorLight,
    onError = OnErrorLight,
    errorContainer = ErrorContainerLight,
    onErrorContainer = OnErrorContainerLight
)

private val DarkColorScheme = darkColorScheme(
    primary = EmeraldPrimaryDark,
    onPrimary = OnEmeraldPrimaryDark,
    primaryContainer = EmeraldContainerDark,
    onPrimaryContainer = OnEmeraldContainerDark,
    secondary = SlateSecondaryDark,
    onSecondary = OnSlateSecondaryDark,
    secondaryContainer = SlateContainerDark,
    onSecondaryContainer = OnSlateContainerDark,
    tertiary = AmberTertiaryDark,
    onTertiary = OnAmberTertiaryDark,
    tertiaryContainer = AmberContainerDark,
    onTertiaryContainer = OnAmberContainerDark,
    background = ObsidianBackgroundDark,
    onBackground = OnSurfaceDark,
    surface = CharcoalSurfaceDark,
    onSurface = OnSurfaceDark,
    surfaceVariant = SurfaceVariantDark,
    onSurfaceVariant = OnSurfaceVariantDark,
    surfaceContainerLowest = ObsidianBackgroundDark,
    surfaceContainerLow = CharcoalSurfaceDark,
    surfaceContainer = SurfaceVariantDark,
    outline = OutlineDark,
    outlineVariant = OutlineDark,
    error = ErrorDark,
    onError = OnErrorDark,
    errorContainer = ErrorContainerDark,
    onErrorContainer = OnErrorContainerDark
)

val AppShapes = Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(22.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

@Composable
fun PocketLedgerTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit
) {
    val colorScheme = if (darkTheme) DarkColorScheme else LightColorScheme
    val ledgerColors = if (darkTheme) {
        LedgerColors(
            inflow = InflowEmeraldDark,
            inflowContainer = InflowEmeraldContainerDark,
            lent = LentAmberDark,
            lentContainer = LentAmberContainerDark,
            heroStart = HeroEmeraldStart,
            heroEnd = HeroEmeraldEnd,
            goldAccent = GoldAccent,
            cardBorder = OutlineDark
        )
    } else {
        LedgerColors(
            inflow = InflowEmeraldLight,
            inflowContainer = InflowEmeraldContainerLight,
            lent = LentAmberLight,
            lentContainer = LentAmberContainerLight,
            heroStart = HeroEmeraldStart,
            heroEnd = HeroEmeraldEnd,
            goldAccent = GoldAccent,
            cardBorder = OutlineLight
        )
    }

    CompositionLocalProvider(LocalLedgerColors provides ledgerColors) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = Typography,
            shapes = AppShapes,
            content = content
        )
    }
}
