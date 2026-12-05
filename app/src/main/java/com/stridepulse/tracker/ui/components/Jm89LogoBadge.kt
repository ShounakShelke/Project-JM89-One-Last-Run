package com.stridepulse.tracker.ui.components

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.stridepulse.tracker.R
import com.stridepulse.tracker.ui.theme.AmoledBlack
import com.stridepulse.tracker.ui.theme.ApriliaRed
import com.stridepulse.tracker.ui.theme.Jm89Purple
import com.stridepulse.tracker.ui.theme.SurfaceCard
import com.stridepulse.tracker.ui.theme.TextPrimary
import com.stridepulse.tracker.ui.theme.TextSecondary

@Composable
fun Jm89LogoBadge(
    modifier: Modifier = Modifier,
    subtitle: String = "ONE-LAST-RUN",
    logoSize: Dp = 36.dp,
    compact: Boolean = false
) {
    val borderBrush = Brush.linearGradient(listOf(Jm89Purple, ApriliaRed))

    Row(
        modifier = modifier
            .clip(RoundedCornerShape(14.dp))
            .background(SurfaceCard.copy(alpha = 0.92f))
            .border(1.dp, borderBrush, RoundedCornerShape(14.dp))
            .padding(horizontal = if (compact) 10.dp else 12.dp, vertical = if (compact) 6.dp else 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Image(
            painter = painterResource(id = R.drawable.jm89_logo),
            contentDescription = "Project JM89 One-Last-Run Logo",
            contentScale = ContentScale.Crop,
            modifier = Modifier
                .size(logoSize)
                .clip(CircleShape)
                .background(AmoledBlack)
                .border(1.5.dp, Jm89Purple, CircleShape)
        )
        Column {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                Text(
                    text = "JM89",
                    color = Jm89Purple,
                    fontSize = if (compact) 13.sp else 15.sp,
                    fontWeight = FontWeight.ExtraBold,
                    letterSpacing = 1.sp
                )
                Text(
                    text = "·",
                    color = ApriliaRed,
                    fontSize = if (compact) 13.sp else 15.sp,
                    fontWeight = FontWeight.Black
                )
                Text(
                    text = "APRILIA",
                    color = ApriliaRed,
                    fontSize = if (compact) 10.sp else 11.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 0.8.sp
                )
            }
            if (subtitle.isNotBlank()) {
                Text(
                    text = subtitle,
                    color = if (compact) TextSecondary else TextPrimary,
                    fontSize = if (compact) 10.sp else 11.sp,
                    fontWeight = FontWeight.SemiBold,
                    letterSpacing = 1.2.sp
                )
            }
        }
    }
}
