package com.alqercity.wirelessreceive.ui.theme

import android.app.Activity
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import com.alqercity.wirelessreceive.data.DEFAULT_ACCENT_COLOR
import com.alqercity.wirelessreceive.data.ThemeMode

@Immutable
data class SemanticColors(
    val warningBg: Color,
    val warningInk: Color,
    val dangerBg: Color,
    val dangerInk: Color,
    val successBg: Color,
    val successInk: Color,
    val border: Color,
    val highlight: Color,
    val shadow: Color,
    val isDark: Boolean
)

val LocalSemanticColors = staticCompositionLocalOf {
    SemanticColors(
        warningBg = LightWarningBg,
        warningInk = LightWarningInk,
        dangerBg = LightDangerBg,
        dangerInk = LightDanger,
        successBg = LightSuccessBg,
        successInk = LightSuccess,
        border = LightBorder,
        highlight = LightHighlight,
        shadow = LightShadow,
        isDark = false
    )
}

private val WirelessShapes = Shapes(
    small = RoundedCornerShape(16.dp),
    medium = RoundedCornerShape(22.dp),
    large = RoundedCornerShape(28.dp),
    extraLarge = RoundedCornerShape(32.dp)
)

@Composable
fun WirelessReceiveTheme(
    themeMode: ThemeMode = ThemeMode.SYSTEM,
    accentColorArgb: Int = DEFAULT_ACCENT_COLOR,
    content: @Composable () -> Unit
) {
    val darkTheme = when (themeMode) {
        ThemeMode.LIGHT -> false
        ThemeMode.DARK -> true
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
    }

    val accent = Color(accentColorArgb)
    val onAccent = if (accent.luminance() > 0.42f) LightInk else LightBackground
    val accentContainer = if (darkTheme) {
        accent.copy(alpha = 0.22f)
    } else {
        accent.copy(alpha = 0.26f)
    }

    val colorScheme = if (darkTheme) {
        darkColorScheme(
            primary = accent,
            onPrimary = onAccent,
            primaryContainer = accentContainer,
            onPrimaryContainer = DarkInk,
            secondary = DarkInkMuted,
            onSecondary = DarkBackground,
            secondaryContainer = DarkSurfaceHigh,
            onSecondaryContainer = DarkInk,
            background = DarkBackground,
            onBackground = DarkInk,
            surface = DarkSurface,
            onSurface = DarkInk,
            surfaceVariant = DarkSurfaceVariant,
            onSurfaceVariant = DarkInkMuted,
            outline = DarkBorder,
            outlineVariant = DarkBorder,
            error = DarkDanger,
            onError = Color.White,
            errorContainer = DarkDangerBg,
            onErrorContainer = DarkDanger
        )
    } else {
        lightColorScheme(
            primary = accent,
            onPrimary = onAccent,
            primaryContainer = accentContainer,
            onPrimaryContainer = LightInk,
            secondary = LightInkMuted,
            onSecondary = Color.White,
            secondaryContainer = LightSurfaceHigh,
            onSecondaryContainer = LightInk,
            background = LightBackground,
            onBackground = LightInk,
            surface = LightSurface,
            onSurface = LightInk,
            surfaceVariant = LightSurfaceVariant,
            onSurfaceVariant = LightInkMuted,
            outline = LightBorder,
            outlineVariant = LightBorder,
            error = LightDanger,
            onError = Color.White,
            errorContainer = LightDangerBg,
            onErrorContainer = LightDanger
        )
    }

    val semantic = if (darkTheme) {
        SemanticColors(
            warningBg = DarkWarningBg,
            warningInk = DarkWarningInk,
            dangerBg = DarkDangerBg,
            dangerInk = DarkDanger,
            successBg = DarkSuccessBg,
            successInk = DarkSuccess,
            border = DarkBorder,
            highlight = DarkHighlight,
            shadow = DarkShadow,
            isDark = true
        )
    } else {
        SemanticColors(
            warningBg = LightWarningBg,
            warningInk = LightWarningInk,
            dangerBg = LightDangerBg,
            dangerInk = LightDanger,
            successBg = LightSuccessBg,
            successInk = LightSuccess,
            border = LightBorder,
            highlight = LightHighlight,
            shadow = LightShadow,
            isDark = false
        )
    }

    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as? Activity)?.window
            if (window != null) {
                WindowCompat.getInsetsController(window, view).apply {
                    isAppearanceLightStatusBars = !darkTheme
                    isAppearanceLightNavigationBars = !darkTheme
                }
            }
        }
    }

    CompositionLocalProvider(LocalSemanticColors provides semantic) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = WirelessTypography,
            shapes = WirelessShapes,
            content = content
        )
    }
}
