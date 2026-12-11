package com.cotx.app.ui.theme

import android.app.Activity
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat

private val DarkColorScheme = darkColorScheme(
    primary = PrimaryPurple,
    secondary = SecondaryOrange,
    tertiary = AccentTeal,
    background = BackgroundDark,
    surface = SurfaceDark,
    surfaceVariant = SurfaceVariantDark,
    outlineVariant = OutlineDark,
    onPrimary = Color.White,
    onSecondary = Color.White,
    onBackground = TextPrimaryDark,
    onSurface = TextPrimaryDark,
    onSurfaceVariant = TextSecondaryDark
)

private val LightColorScheme = lightColorScheme(
    primary = PrimaryPurple,
    secondary = SecondaryOrange,
    tertiary = AccentTeal,
    background = BackgroundLight,
    surface = SurfaceLight,
    surfaceVariant = SurfaceVariantLight,
    outlineVariant = OutlineLight,
    onPrimary = Color.White,
    onSecondary = Color.White,
    onBackground = TextPrimaryLight,
    onSurface = TextPrimaryLight,
    onSurfaceVariant = TextSecondaryLight
)

/**
 * Vurgu rengini yazıda kullanmak için okunur tonuna çevirir. Açık temada turuncu (#FA8231, 2.5:1) ve
 * turkuaz (#00D2D3, 1.9:1) beyaz/açık zeminde okunmaz; koyu tonları kullanılır. Koyu temada renk aynen kalır.
 */
@Composable
@ReadOnlyComposable
fun readableText(accent: Color): Color {
    // Koyu temada mor yazı koyu zeminde zayıf kalır (~3:1); açık mor kullanılır. Diğer vurgular zaten açık.
    if (MaterialTheme.colorScheme.background.luminance() < 0.5f) return if (accent == PrimaryPurple) PrimaryPurpleLight else accent
    return when (accent) {
        SecondaryOrange -> WarningTextLight
        AccentTeal -> SuccessTextLight
        PrimaryPurple -> PrimaryTextLight
        TagMatematik -> Color(0xFF1D4ED8)
        TagFizik -> Color(0xFF6D28D9)
        TagKimya -> Color(0xFFBE185D)
        TagBiyoloji -> Color(0xFF047857)
        TagTurkce -> Color(0xFFB45309)
        else -> accent
    }
}

@Composable
fun CotxTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit
) {
    val colorScheme = if (darkTheme) DarkColorScheme else LightColorScheme
    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as Activity).window
            window.statusBarColor = colorScheme.background.toArgb()
            WindowCompat.getInsetsController(window, view).isAppearanceLightStatusBars = !darkTheme
        }
    }

    MaterialTheme(
        colorScheme = colorScheme,
        typography = Typography,
        shapes = AppShapes,
        content = content
    )
}
