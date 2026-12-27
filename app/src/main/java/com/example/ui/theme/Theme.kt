package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp

val NexVoltLightColorScheme = lightColorScheme(
    primary = DeepEmerald,
    onPrimary = SurfaceWhite,
    primaryContainer = ElectricGreenSoft,
    onPrimaryContainer = ForestDeep,
    secondary = ForestCanopy,
    onSecondary = OnDarkPrimary,
    secondaryContainer = SurfaceSubtle,
    onSecondaryContainer = InkCharcoal,
    tertiary = RouteFastBlue,
    onTertiary = SurfaceWhite,
    background = MistBackground,
    onBackground = InkCharcoal,
    surface = SurfaceWhite,
    onSurface = InkCharcoal,
    surfaceVariant = SurfaceSubtle,
    onSurfaceVariant = InkMuted,
    outline = OutlineSage,
    outlineVariant = SurfaceSubtle,
    error = AlertCoral,
    onError = SurfaceWhite,
    errorContainer = AlertCoralSoft,
    onErrorContainer = AlertCoral,
)

val NexVoltDarkCockpitColorScheme = darkColorScheme(
    primary = ElectricGreen,
    onPrimary = OnElectric,
    primaryContainer = ForestElevated,
    onPrimaryContainer = ElectricGreen,
    secondary = OnDarkPrimary,
    onSecondary = ForestDeep,
    secondaryContainer = ForestCanopy,
    onSecondaryContainer = OnDarkPrimary,
    tertiary = RouteFastBlue,
    onTertiary = SurfaceWhite,
    background = ForestDeep,
    onBackground = OnDarkPrimary,
    surface = ForestCanopy,
    onSurface = OnDarkPrimary,
    surfaceVariant = ForestElevated,
    onSurfaceVariant = OnDarkMuted,
    outline = ForestBorder,
    outlineVariant = ForestElevated,
    error = AlertCoral,
    onError = SurfaceWhite,
    errorContainer = Color(0xFF4A1B1B),
    onErrorContainer = AlertCoralSoft,
)

private fun Color(value: Long) = androidx.compose.ui.graphics.Color(value)

val NexVoltShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(22.dp),
    extraLarge = RoundedCornerShape(28.dp),
)

@Composable
fun NexVoltTheme(
    darkCockpit: Boolean = false,
    content: @Composable () -> Unit,
) {
    MaterialTheme(
        colorScheme = if (darkCockpit) NexVoltDarkCockpitColorScheme else NexVoltLightColorScheme,
        typography = NexVoltTypography,
        shapes = NexVoltShapes,
        content = content,
    )
}
