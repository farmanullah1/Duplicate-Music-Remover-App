package com.example.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.BrightnessMedium
import androidx.compose.material.icons.rounded.Camera
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.MotionPhotosOff
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.quality.PhotoQualityAnalyzer
import com.example.data.quality.PhotoQualityScore
import com.example.ui.theme.CatImage
import com.example.ui.theme.Danger
import com.example.ui.theme.GlassTokens
import com.example.ui.theme.Success
import com.example.ui.theme.Warning
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@Composable
fun PhotoQualityBadge(
    filePath: String,
    modifier: Modifier = Modifier
) {
    var quality by remember(filePath) { mutableStateOf<PhotoQualityScore?>(null) }

    LaunchedEffect(filePath) {
        withContext(Dispatchers.IO) {
            quality = PhotoQualityAnalyzer.analyzePath(filePath)
        }
    }

    quality?.let { q ->
        val badgeColor = when {
            q.isDark || q.isBlurry -> Danger
            q.score >= 80 -> Success
            q.score >= 60 -> CatImage
            else -> Warning
        }

        val badgeIcon = when {
            q.isBlurry -> Icons.Rounded.MotionPhotosOff
            q.isDark -> Icons.Rounded.BrightnessMedium
            q.score >= 80 -> Icons.Rounded.CheckCircle
            else -> Icons.Rounded.Camera
        }

        Surface(
            shape = RoundedCornerShape(GlassTokens.PillCornerRadius),
            color = badgeColor.copy(alpha = 0.15f),
            modifier = modifier
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(3.dp)
            ) {
                Icon(
                    imageVector = badgeIcon,
                    contentDescription = null,
                    tint = badgeColor,
                    modifier = Modifier.size(11.dp)
                )
                Text(
                    text = "${q.label} (${q.score})",
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold,
                    color = badgeColor,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}
