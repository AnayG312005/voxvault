package com.example.ui.theme

import android.app.Activity
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat

private val VoxLightColorScheme = lightColorScheme(
    primary = VoxRoyalBlue,
    onPrimary = Color.White,
    primaryContainer = VoxBlueSoft,
    onPrimaryContainer = VoxBlueDeep,
    secondary = VoxBlueBright,
    onSecondary = Color.White,
    secondaryContainer = SoftGlassSurface,
    onSecondaryContainer = InkNavy,
    tertiary = RetinaPurple,
    onTertiary = Color.White,
    tertiaryContainer = RetinaPurpleSoft,
    onTertiaryContainer = RetinaPurple,
    background = SkyCanvasMid,
    onBackground = InkNavy,
    surface = PearlCard,
    onSurface = InkNavy,
    surfaceVariant = SoftGlassSurface,
    onSurfaceVariant = InkSlate,
    outline = SoftGlassBorder,
    outlineVariant = Color(0xFFE2ECFC),
    error = RoseError,
    onError = Color.White,
    errorContainer = RoseErrorSoft,
    onErrorContainer = RoseError
)

val VoxShapes = Shapes(
    extraSmall = RoundedCornerShape(10.dp),
    small = RoundedCornerShape(14.dp),
    medium = RoundedCornerShape(22.dp),
    large = RoundedCornerShape(28.dp),
    extraLarge = RoundedCornerShape(36.dp)
)

@Composable
fun VoxVaultTheme(content: @Composable () -> Unit) {
    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as? Activity)?.window
            if (window != null) {
                WindowCompat.getInsetsController(window, view).apply {
                    isAppearanceLightStatusBars = true
                    isAppearanceLightNavigationBars = true
                }
            }
        }
    }

    MaterialTheme(
        colorScheme = VoxLightColorScheme,
        typography = VoxTypography,
        shapes = VoxShapes,
        content = content
    )
}
