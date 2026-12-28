package com.cdr.analyzer.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.sp

// Modern Green & White Brand Palette
val NavyPrimary = Color(0xFF047857)       // Emerald Green (primary brand color)
val DeepGreen = Color(0xFF064E3B)         // Deep Forest Green
val BrightEmerald = Color(0xFF10B981)     // Vibrant Emerald accent
val TealAccent = Color(0xFF059669)        // Secondary Green
val MintContainer = Color(0xFFD1FAE5)     // Soft Mint container
val SoftMintBg = Color(0xFFF3FAF6)        // Clean White-Mint background
val SlateDark = Color(0xFF0F241C)         // High-contrast dark green-slate text
val QualityGood = Color(0xFF15803D)       // Strong green for valid/high score
val QualityWarn = Color(0xFFD97706)       // Amber for warnings
val QualityBad = Color(0xFFB91C1C)        // Crisp red for errors
val DupPurple = Color(0xFF0F766E)         // Deep teal for duplicate markers

enum class FontScaleOption(val code: String, val label: String, val scale: Float) {
    SMALL("S", "Small", 0.88f),
    NORMAL("M", "Normal", 1.00f),
    LARGE("L", "Large", 1.18f),
    EXTRA_LARGE("XL", "Extra Large", 1.36f)
}

private val LightColors = lightColorScheme(
    primary = NavyPrimary,
    onPrimary = Color.White,
    primaryContainer = MintContainer,
    onPrimaryContainer = DeepGreen,
    secondary = TealAccent,
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFECFDF5),
    onSecondaryContainer = DeepGreen,
    background = SoftMintBg,
    onBackground = SlateDark,
    surface = Color.White,
    onSurface = SlateDark,
    surfaceVariant = Color(0xFFE9F5EE),
    onSurfaceVariant = Color(0xFF335246),
    outline = Color(0xFFB7DEC8),
    error = QualityBad
)

private val DarkColors = darkColorScheme(
    primary = Color(0xFF6EE7B7),
    onPrimary = Color(0xFF022C22),
    primaryContainer = Color(0xFF065F46),
    onPrimaryContainer = Color(0xFFD1FAE5),
    secondary = Color(0xFF34D399),
    onSecondary = Color(0xFF022C22),
    background = Color(0xFF071510),
    onBackground = Color(0xFFECFDF5),
    surface = Color(0xFF0C2019),
    onSurface = Color(0xFFECFDF5),
    surfaceVariant = Color(0xFF143126),
    onSurfaceVariant = Color(0xFFA7C4B8),
    outline = Color(0xFF285543),
    error = Color(0xFFFCA5A5)
)

private val AppTypography = Typography(
    headlineSmall = TextStyle(fontSize = 22.sp, fontWeight = FontWeight.Bold, letterSpacing = (-0.3).sp),
    titleLarge = TextStyle(fontSize = 18.sp, fontWeight = FontWeight.SemiBold),
    titleMedium = TextStyle(fontSize = 15.sp, fontWeight = FontWeight.SemiBold),
    bodyMedium = TextStyle(fontSize = 13.5.sp, fontWeight = FontWeight.Normal),
    bodySmall = TextStyle(fontSize = 12.sp, fontWeight = FontWeight.Normal),
    labelMedium = TextStyle(fontSize = 12.sp, fontWeight = FontWeight.Medium)
)

@Composable
fun BasicCdrTheme(
    darkTheme: Boolean = false,
    fontScaleOption: FontScaleOption = FontScaleOption.NORMAL,
    content: @Composable () -> Unit
) {
    val baseDensity = LocalDensity.current
    val scaledDensity = Density(
        density = baseDensity.density,
        fontScale = baseDensity.fontScale * fontScaleOption.scale
    )

    CompositionLocalProvider(LocalDensity provides scaledDensity) {
        MaterialTheme(
            colorScheme = if (darkTheme) DarkColors else LightColors,
            typography = AppTypography,
            content = content
        )
    }
}
