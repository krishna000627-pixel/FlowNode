package com.krishna.flownode.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.krishna.flownode.ui.theme.FlowColors

@Composable
fun FlowToggle(
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    activeLabel: String = "ON",
    inactiveLabel: String = "OFF",
    modifier: Modifier = Modifier
) {
    val trackBg by animateColorAsState(
        targetValue = if (checked) FlowColors.SuccessGreen.copy(alpha = 0.20f) else FlowColors.SurfaceElevated,
        label = "trackBg"
    )
    val borderColor by animateColorAsState(
        targetValue = if (checked) FlowColors.SuccessGreen else FlowColors.Border,
        label = "borderColor"
    )
    val thumbColor by animateColorAsState(
        targetValue = if (checked) FlowColors.SuccessGreen else FlowColors.TextSecondary,
        label = "thumbColor"
    )
    val thumbOffset by animateDpAsState(
        targetValue = if (checked) 24.dp else 0.dp,
        animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
        label = "thumbOffset"
    )

    Row(
        modifier = modifier
            .clip(RoundedCornerShape(999.dp))
            .background(trackBg)
            .border(1.dp, borderColor, RoundedCornerShape(999.dp))
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null
            ) { onCheckedChange(!checked) }
            .padding(horizontal = 8.dp, vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(7.dp)
    ) {
        Text(
            text = if (checked) activeLabel else inactiveLabel,
            fontSize = 10.sp,
            fontWeight = FontWeight.Bold,
            color = if (checked) FlowColors.SuccessGreen else FlowColors.TextSecondary
        )
        Box(
            modifier = Modifier
                .width(44.dp)
                .height(22.dp)
                .clip(CircleShape)
                .background(FlowColors.CanvasBg.copy(alpha = 0.7f))
                .padding(3.dp),
            contentAlignment = Alignment.CenterStart
        ) {
            Box(
                modifier = Modifier
                    .offset(x = thumbOffset)
                    .size(16.dp)
                    .clip(CircleShape)
                    .background(thumbColor)
            )
        }
    }
}
