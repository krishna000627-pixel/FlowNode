package com.krishna.flownode.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import com.krishna.flownode.model.NodeCategory

object FlowColors {
    val CanvasBg = Color(0xFF0E1015)
    val GridDot = Color(0xFF252A38)
    val Surface = Color(0xFF161922)
    val SurfaceElevated = Color(0xFF1E2230)
    val Border = Color(0xFF2C3245)
    val TextPrimary = Color(0xFFF3F4F6)
    val TextSecondary = Color(0xFF9CA3AF)

    val AccentCoral = Color(0xFFFF6D5A)
    val TriggerAmber = Color(0xFFF59E0B)
    val LogicViolet = Color(0xFF8B5CF6)
    val DataEmerald = Color(0xFF10B981)
    val MessagingPink = Color(0xFFEC4899)
    val DeviceCyan = Color(0xFF06B6D4)
    val AccessibilityIndigo = Color(0xFF6366F1)
    val WebBlue = Color(0xFF3B82F6)
    val ErrorRed = Color(0xFFEF4444)
    val SuccessGreen = Color(0xFF10B981)
}

fun NodeCategory.accentColor(): Color = when (this) {
    NodeCategory.TRIGGER -> FlowColors.TriggerAmber
    NodeCategory.LOGIC -> FlowColors.LogicViolet
    NodeCategory.DATA -> FlowColors.DataEmerald
    NodeCategory.MESSAGING_AI -> FlowColors.MessagingPink
    NodeCategory.DEVICE -> FlowColors.DeviceCyan
    NodeCategory.UI_ACCESSIBILITY -> FlowColors.AccessibilityIndigo
    NodeCategory.WEB_INTEGRATIONS -> FlowColors.WebBlue
}

private val DarkPalette = darkColorScheme(
    primary = FlowColors.AccentCoral,
    onPrimary = Color.White,
    secondary = FlowColors.DeviceCyan,
    onSecondary = Color.Black,
    tertiary = FlowColors.LogicViolet,
    background = FlowColors.CanvasBg,
    onBackground = FlowColors.TextPrimary,
    surface = FlowColors.Surface,
    onSurface = FlowColors.TextPrimary,
    surfaceVariant = FlowColors.SurfaceElevated,
    onSurfaceVariant = FlowColors.TextSecondary,
    outline = FlowColors.Border,
    error = FlowColors.ErrorRed
)

@Composable
fun FlowNodeTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = DarkPalette, content = content)
}
