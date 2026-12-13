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
data class RelayStatusColors(
  val success: Color,
  val successContainer: Color,
  val onSuccessContainer: Color,
  val warning: Color,
  val warningContainer: Color,
  val onWarningContainer: Color,
)

val LocalRelayStatusColors =
  staticCompositionLocalOf {
    RelayStatusColors(
      success = EmeraldTertiaryLight,
      successContainer = EmeraldContainerLight,
      onSuccessContainer = OnEmeraldContainerLight,
      warning = AmberWarningLight,
      warningContainer = AmberContainerLight,
      onWarningContainer = OnAmberContainerLight,
    )
  }

private val LightColorScheme =
  lightColorScheme(
    primary = CobaltPrimaryLight,
    onPrimary = Color.White,
    primaryContainer = CobaltPrimaryContainerLight,
    onPrimaryContainer = OnCobaltPrimaryContainerLight,
    secondary = SlateSecondaryLight,
    onSecondary = Color.White,
    secondaryContainer = SlateSecondaryContainerLight,
    onSecondaryContainer = OnSlateSecondaryContainerLight,
    tertiary = EmeraldTertiaryLight,
    onTertiary = Color.White,
    tertiaryContainer = EmeraldContainerLight,
    onTertiaryContainer = OnEmeraldContainerLight,
    error = CrimsonErrorLight,
    onError = Color.White,
    errorContainer = CrimsonContainerLight,
    onErrorContainer = OnCrimsonContainerLight,
    background = SlateBackgroundLight,
    onBackground = InkPrimaryLight,
    surface = SlateSurfaceLight,
    onSurface = InkPrimaryLight,
    surfaceVariant = SlateSurfaceVariantLight,
    onSurfaceVariant = InkSecondaryLight,
    outline = SlateOutlineLight,
    outlineVariant = SlateOutlineVariantLight,
  )

private val DarkColorScheme =
  darkColorScheme(
    primary = CobaltPrimaryDark,
    onPrimary = Color(0xFF0A192F),
    primaryContainer = CobaltPrimaryContainerDark,
    onPrimaryContainer = OnCobaltPrimaryContainerDark,
    secondary = SlateSecondaryDark,
    onSecondary = Color(0xFF0F172A),
    secondaryContainer = SlateSecondaryContainerDark,
    onSecondaryContainer = OnSlateSecondaryContainerDark,
    tertiary = EmeraldTertiaryDark,
    onTertiary = Color(0xFF022C22),
    tertiaryContainer = EmeraldContainerDark,
    onTertiaryContainer = OnEmeraldContainerDark,
    error = CrimsonErrorDark,
    onError = Color(0xFF450A0A),
    errorContainer = CrimsonContainerDark,
    onErrorContainer = OnCrimsonContainerDark,
    background = SlateBackgroundDark,
    onBackground = InkPrimaryDark,
    surface = SlateSurfaceDark,
    onSurface = InkPrimaryDark,
    surfaceVariant = SlateSurfaceVariantDark,
    onSurfaceVariant = InkSecondaryDark,
    outline = SlateOutlineDark,
    outlineVariant = SlateOutlineVariantDark,
  )

val RelayHubShapes =
  Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(20.dp),
    extraLarge = RoundedCornerShape(28.dp),
  )

@Composable
fun MyApplicationTheme(
  darkTheme: Boolean = isSystemInDarkTheme(),
  content: @Composable () -> Unit,
) {
  val colorScheme = if (darkTheme) DarkColorScheme else LightColorScheme
  val statusColors =
    if (darkTheme) {
      RelayStatusColors(
        success = EmeraldTertiaryDark,
        successContainer = EmeraldContainerDark,
        onSuccessContainer = OnEmeraldContainerDark,
        warning = AmberWarningDark,
        warningContainer = AmberContainerDark,
        onWarningContainer = OnAmberContainerDark,
      )
    } else {
      RelayStatusColors(
        success = EmeraldTertiaryLight,
        successContainer = EmeraldContainerLight,
        onSuccessContainer = OnEmeraldContainerLight,
        warning = AmberWarningLight,
        warningContainer = AmberContainerLight,
        onWarningContainer = OnAmberContainerLight,
      )
    }

  CompositionLocalProvider(LocalRelayStatusColors provides statusColors) {
    MaterialTheme(
      colorScheme = colorScheme,
      typography = Typography,
      shapes = RelayHubShapes,
      content = content,
    )
  }
}
