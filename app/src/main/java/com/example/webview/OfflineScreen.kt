package com.example.webview

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.WifiOff
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.ui.theme.CyanAccent
import com.example.ui.theme.EmeraldAccent
import com.example.ui.theme.MidnightBg
import com.example.ui.theme.MidnightBorder
import com.example.ui.theme.MidnightSurface
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary

@Composable
fun OfflineScreen(
  onRetry: () -> Unit,
  modifier: Modifier = Modifier,
) {
  Box(
    modifier = modifier.fillMaxSize().background(MidnightBg),
    contentAlignment = Alignment.Center,
  ) {
    Canvas(modifier = Modifier.fillMaxSize()) {
      drawCircle(
        brush =
          Brush.radialGradient(
            colors = listOf(CyanAccent.copy(alpha = 0.14f), Color.Transparent),
            center = Offset(size.width * 0.5f, size.height * 0.38f),
            radius = size.minDimension * 0.55f,
          ),
        center = Offset(size.width * 0.5f, size.height * 0.38f),
        radius = size.minDimension * 0.55f,
      )
      drawCircle(
        brush =
          Brush.radialGradient(
            colors = listOf(EmeraldAccent.copy(alpha = 0.08f), Color.Transparent),
            center = Offset(size.width * 0.72f, size.height * 0.62f),
            radius = size.minDimension * 0.45f,
          ),
        center = Offset(size.width * 0.72f, size.height * 0.62f),
        radius = size.minDimension * 0.45f,
      )
    }

    Column(
      modifier =
        Modifier.widthIn(max = 420.dp)
          .padding(horizontal = 24.dp)
          .clip(RoundedCornerShape(24.dp))
          .background(MidnightSurface.copy(alpha = 0.88f))
          .border(1.dp, MidnightBorder, RoundedCornerShape(24.dp))
          .padding(horizontal = 28.dp, vertical = 32.dp),
      horizontalAlignment = Alignment.CenterHorizontally,
      verticalArrangement = Arrangement.Center,
    ) {
      Box(
        modifier =
          Modifier.size(72.dp)
            .clip(CircleShape)
            .background(CyanAccent.copy(alpha = 0.12f))
            .border(1.dp, CyanAccent.copy(alpha = 0.35f), CircleShape),
        contentAlignment = Alignment.Center,
      ) {
        Icon(
          imageVector = Icons.Rounded.WifiOff,
          contentDescription = stringResource(R.string.offline_icon_desc),
          tint = CyanAccent,
          modifier = Modifier.size(34.dp),
        )
      }

      Spacer(modifier = Modifier.height(20.dp))

      Text(
        text = stringResource(R.string.offline_title),
        style = MaterialTheme.typography.headlineSmall,
        color = TextPrimary,
        textAlign = TextAlign.Center,
      )

      Spacer(modifier = Modifier.height(10.dp))

      Text(
        text = stringResource(R.string.offline_subtitle),
        style = MaterialTheme.typography.bodyMedium,
        color = TextSecondary,
        textAlign = TextAlign.Center,
      )

      Spacer(modifier = Modifier.height(28.dp))

      Button(
        onClick = onRetry,
        modifier =
          Modifier.testTag("retry_button")
            .defaultMinSize(minWidth = 160.dp, minHeight = 48.dp),
        shape = RoundedCornerShape(14.dp),
        colors =
          ButtonDefaults.buttonColors(
            containerColor = CyanAccent,
            contentColor = MidnightBg,
          ),
      ) {
        Icon(
          imageVector = Icons.Rounded.Refresh,
          contentDescription = null,
          modifier = Modifier.size(20.dp),
        )
        Spacer(modifier = Modifier.width(8.dp))
        Text(
          text = stringResource(R.string.offline_retry),
          style = MaterialTheme.typography.labelLarge,
        )
      }
    }
  }
}
