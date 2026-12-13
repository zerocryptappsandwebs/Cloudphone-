package com.example.ui.components

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.Drawable
import androidx.core.graphics.createBitmap
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

@Composable
fun AppIconImage(
  drawable: Drawable?,
  fallbackLabel: String,
  accentColor: Color,
  size: Dp = 48.dp,
  showCloneBadge: Boolean = false,
  modifier: Modifier = Modifier,
) {
  val bitmap =
    remember(drawable) {
      drawable?.let { draw ->
        if (draw is BitmapDrawable && draw.bitmap != null) {
          draw.bitmap.asImageBitmap()
        } else {
          val w = draw.intrinsicWidth.coerceAtLeast(96)
          val h = draw.intrinsicHeight.coerceAtLeast(96)
          val bmp = createBitmap(w, h)
          val canvas = Canvas(bmp)
          draw.setBounds(0, 0, w, h)
          draw.draw(canvas)
          bmp.asImageBitmap()
        }
      }
    }

  Box(modifier = modifier.size(size)) {
    if (bitmap != null) {
      Image(
        bitmap = bitmap,
        contentDescription = "$fallbackLabel app icon",
        contentScale = ContentScale.Crop,
        modifier = Modifier.fillMaxSize().clip(RoundedCornerShape(14.dp)),
      )
    } else {
      val initial = fallbackLabel.trim().firstOrNull()?.uppercaseChar()?.toString() ?: "T"
      Box(
        contentAlignment = Alignment.Center,
        modifier =
          Modifier.fillMaxSize()
            .clip(RoundedCornerShape(14.dp))
            .background(accentColor.copy(alpha = 0.18f))
            .border(1.dp, accentColor.copy(alpha = 0.5f), RoundedCornerShape(14.dp)),
      ) {
        Text(
          text = initial,
          style = MaterialTheme.typography.titleLarge,
          fontWeight = FontWeight.Bold,
          color = accentColor,
        )
      }
    }

    if (showCloneBadge) {
      Box(
        contentAlignment = Alignment.Center,
        modifier =
          Modifier.align(Alignment.BottomEnd)
            .size(18.dp)
            .clip(CircleShape)
            .background(MaterialTheme.colorScheme.surface)
            .padding(2.dp)
            .clip(CircleShape)
            .background(accentColor),
      ) {
        Text(
          text = "2×",
          style = MaterialTheme.typography.labelSmall,
          color = Color(0xFF06131F),
          fontWeight = FontWeight.ExtraBold,
        )
      }
    }
  }
}
