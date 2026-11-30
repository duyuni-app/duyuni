package com.duyuni.app.ui.theme

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.collectAsState
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import com.duyuni.app.util.AppThemeManager

import androidx.compose.runtime.remember
import com.duyuni.app.util.AppFontSize
import com.duyuni.app.util.AppFontSizeManager

/**
 * Maximum allowable combined font scale factor (in-app scale * system font scale).
 *
 * Devices with extreme system accessibility font scaling (up to 2.0x) combined with the
 * largest in-app font setting (1.15x) can produce effective font scaling up to ~2.3x, which
 * breaks compact UI components (such as chips, badges, and top app bars). Capping the
 * effective combined scale at 1.5x preserves accessibility readability while preventing
 * catastrophic layout clipping.
 */
const val MAX_COMBINED_FONT_SCALE = 1.5f

private val DarkColorScheme = darkColorScheme(
    primary = DarkPrimary,
    onPrimary = DarkOnPrimary,
    primaryContainer = DarkPrimaryContainer,
    onPrimaryContainer = DarkOnPrimaryContainer,
    secondary = DarkSecondary,
    onSecondary = DarkOnSecondary,
    secondaryContainer = DarkSecondaryContainer,
    onSecondaryContainer = DarkOnSecondaryContainer,
    tertiary = DarkTertiary,
    onTertiary = DarkOnTertiary,
    tertiaryContainer = DarkTertiaryContainer,
    onTertiaryContainer = DarkOnTertiaryContainer,
    background = DarkBackground,
    onBackground = DarkOnBackground,
    surface = DarkSurface,
    onSurface = DarkOnSurface,
    surfaceVariant = DarkSurfaceVariant,
    onSurfaceVariant = DarkOnSurfaceVariant,
    outline = DarkOutline
)

private val LightColorScheme = lightColorScheme(
    primary = PurplePrimary,
    onPrimary = PurpleOnPrimary,
    primaryContainer = PurplePrimaryContainer,
    onPrimaryContainer = PurpleOnPrimaryContainer,
    secondary = SkySecondary,
    onSecondary = SkyOnSecondary,
    secondaryContainer = SkySecondaryContainer,
    onSecondaryContainer = SkyOnSecondaryContainer,
    tertiary = VioletTertiary,
    onTertiary = VioletOnTertiary,
    tertiaryContainer = VioletTertiaryContainer,
    onTertiaryContainer = VioletOnTertiaryContainer,
    background = LightBackground,
    onBackground = LightOnBackground,
    surface = LightSurface,
    onSurface = LightOnSurface,
    surfaceVariant = LightSurfaceVariant,
    onSurfaceVariant = LightOnSurfaceVariant,
    outline = LightOutline
)

@Composable
fun DainTheme(
    darkTheme: Boolean = AppThemeManager.isDarkMode.collectAsState().value,
    fontSize: AppFontSize = AppFontSizeManager.fontSize.collectAsState().value,
    dynamicColor: Boolean = false, // Use our curated financial palette
    content: @Composable () -> Unit
) {
    val colorScheme = when {
        dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> {
            val context = LocalContext.current
            if (darkTheme) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        }
        darkTheme -> DarkColorScheme
        else -> LightColorScheme
    }

    val inAppScale = fontSize.scaleFactor
    val typography = remember(fontSize) {
        getAppTypography(inAppScale)
    }

    val currentDensity = LocalDensity.current
    val clampedSystemFontScale = minOf(currentDensity.fontScale, MAX_COMBINED_FONT_SCALE / inAppScale)
    val clampedDensity = remember(currentDensity.density, clampedSystemFontScale) {
        Density(
            density = currentDensity.density,
            fontScale = clampedSystemFontScale
        )
    }

    CompositionLocalProvider(LocalDensity provides clampedDensity) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = typography,
            content = content
        )
    }
}
