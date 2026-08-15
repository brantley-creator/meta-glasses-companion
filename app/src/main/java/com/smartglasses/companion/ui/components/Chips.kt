package com.smartglasses.companion.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.smartglasses.companion.ui.theme.Accent
import com.smartglasses.companion.ui.theme.Error
import com.smartglasses.companion.ui.theme.Success
import com.smartglasses.companion.ui.theme.SurfaceElevated
import com.smartglasses.companion.ui.theme.TextSecondary
import com.smartglasses.companion.ui.theme.Warning

@Composable
fun StatusChip(label: String, status: String, modifier: Modifier = Modifier) {
    val color =
        when (status) {
            "connected" -> Success
            "connecting" -> Warning
            "error" -> Error
            else -> TextSecondary
        }
    Row(
        modifier =
            modifier
                .clip(RoundedCornerShape(20.dp))
                .background(SurfaceElevated)
                .padding(horizontal = 12.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier =
                Modifier
                    .size(8.dp)
                    .clip(CircleShape)
                    .background(color),
        )
        Text(
            text = "$label · $status",
            color = TextSecondary,
            fontSize = 12.sp,
            modifier = Modifier.padding(start = 8.dp),
        )
    }
}

@Composable
fun MicSourceChip(label: String, routed: Boolean, modifier: Modifier = Modifier) {
    val color = if (routed) Accent else Error
    Row(
        modifier =
            modifier
                .clip(RoundedCornerShape(20.dp))
                .background(SurfaceElevated)
                .padding(horizontal = 12.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier =
                Modifier
                    .size(8.dp)
                    .clip(CircleShape)
                    .background(color),
        )
        Text(
            text = label,
            color = color,
            fontSize = 12.sp,
            modifier = Modifier.padding(start = 8.dp),
        )
    }
}
