package com.zailinn.c001apk.wear

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import androidx.wear.compose.material3.ColorScheme
import androidx.wear.compose.material3.MaterialTheme

data class WearAccentPalette(
    val name: String,
    val primary: Color,
    val primaryDim: Color,
    val onPrimary: Color,
    val primaryContainer: Color,
    val onPrimaryContainer: Color,
    val secondary: Color,
    val secondaryContainer: Color,
    val onSecondaryContainer: Color,
    val tertiary: Color,
)

val wearAccents = listOf(
    WearAccentPalette(
        name = "酷安绿",
        primary = Color(0xFF4BE396),
        primaryDim = Color(0xFF2EC27E),
        onPrimary = Color(0xFF002112),
        primaryContainer = Color(0xFF0F3826),
        onPrimaryContainer = Color(0xFFB5F7D2),
        secondary = Color(0xFF7AD7F0),
        secondaryContainer = Color(0xFF14313A),
        onSecondaryContainer = Color(0xFFC7F0FB),
        tertiary = Color(0xFFFFD166),
    ),
    WearAccentPalette(
        name = "极客蓝",
        primary = Color(0xFF82B1FF),
        primaryDim = Color(0xFF5390F5),
        onPrimary = Color(0xFF001D47),
        primaryContainer = Color(0xFF152E56),
        onPrimaryContainer = Color(0xFFD2E4FF),
        secondary = Color(0xFF7DE2D1),
        secondaryContainer = Color(0xFF123532),
        onSecondaryContainer = Color(0xFFC8F7EE),
        tertiary = Color(0xFFFFC170),
    ),
    WearAccentPalette(
        name = "琥珀橙",
        primary = Color(0xFFFFB566),
        primaryDim = Color(0xFFF59E42),
        onPrimary = Color(0xFF331800),
        primaryContainer = Color(0xFF4A2506),
        onPrimaryContainer = Color(0xFFFFDCBA),
        secondary = Color(0xFF91D5FF),
        secondaryContainer = Color(0xFF143045),
        onSecondaryContainer = Color(0xFFD1ECFF),
        tertiary = Color(0xFF80E6A8),
    ),
    WearAccentPalette(
        name = "星云紫",
        primary = Color(0xFFCBB2FF),
        primaryDim = Color(0xFFA78BFA),
        onPrimary = Color(0xFF24005A),
        primaryContainer = Color(0xFF341F5E),
        onPrimaryContainer = Color(0xFFE7DCFF),
        secondary = Color(0xFFFFB1D0),
        secondaryContainer = Color(0xFF471B30),
        onSecondaryContainer = Color(0xFFFFD8E8),
        tertiary = Color(0xFF7CE8C4),
    ),
)

val LocalWearSettings = compositionLocalOf { WearSettings() }

@Composable
fun WearC001apkTheme(
    settings: WearSettings,
    content: @Composable () -> Unit,
) {
    val palette = wearAccents.getOrElse(settings.accentIndex) { wearAccents.first() }
    val colorScheme = remember(palette) {
        ColorScheme(
            primary = palette.primary,
            primaryDim = palette.primaryDim,
            primaryContainer = palette.primaryContainer,
            onPrimary = palette.onPrimary,
            onPrimaryContainer = palette.onPrimaryContainer,
            secondary = palette.secondary,
            secondaryDim = palette.secondary.copy(alpha = 0.85f),
            secondaryContainer = palette.secondaryContainer,
            onSecondary = Color(0xFF001F29),
            onSecondaryContainer = palette.onSecondaryContainer,
            tertiary = palette.tertiary,
            tertiaryDim = palette.tertiary.copy(alpha = 0.85f),
            tertiaryContainer = Color(0xFF3B2F0E),
            onTertiary = Color(0xFF261A00),
            onTertiaryContainer = Color(0xFFFFEAB0),
            surfaceContainerLow = Color(0xFF111513),
            surfaceContainer = Color(0xFF181D1A),
            surfaceContainerHigh = Color(0xFF222925),
            onSurface = Color(0xFFF1F6F3),
            onSurfaceVariant = Color(0xFFB4C3BA),
            outline = Color(0xFF6B7B72),
            outlineVariant = Color(0xFF34413A),
            background = Color.Black,
            onBackground = Color(0xFFF1F6F3),
            error = Color(0xFFFF6B6B),
            onError = Color(0xFF3D0005),
            errorContainer = Color(0xFF4D1419),
            onErrorContainer = Color(0xFFFFD2D2),
        )
    }
    val density = LocalDensity.current
    val scaled = remember(density, settings.fontScale) {
        Density(density.density, density.fontScale * settings.fontScale.coerceIn(0.85f, 1.2f))
    }
    CompositionLocalProvider(
        LocalWearSettings provides settings,
        LocalDensity provides scaled,
    ) {
        MaterialTheme(
            colorScheme = colorScheme,
            content = content,
        )
    }
}
