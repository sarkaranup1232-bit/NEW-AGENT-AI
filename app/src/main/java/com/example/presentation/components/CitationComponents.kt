package com.example.presentation.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.outlined.Language
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Shop
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.example.data.model.SourceOriginType
import com.example.data.model.WebCitation
import com.example.ui.theme.ElectricBlue
import com.example.ui.theme.GoogleBlue
import com.example.ui.theme.GoogleGreen
import com.example.ui.theme.GoogleRed
import com.example.ui.theme.NeonCyan
import com.example.ui.theme.SurfaceDark
import com.example.ui.theme.SurfaceElevated
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary

@Composable
fun SiteFaviconAvatar(
  citation: WebCitation,
  modifier: Modifier = Modifier,
) {
  Box(
    modifier =
      modifier
        .size(22.dp)
        .clip(CircleShape)
        .background(SurfaceElevated)
        .border(0.75.dp, Color.White.copy(alpha = 0.16f), CircleShape),
    contentAlignment = Alignment.Center,
  ) {
    when {
      citation.sourceType == SourceOriginType.YOUTUBE -> {
        Box(
          modifier = Modifier.size(22.dp).background(GoogleRed.copy(alpha = 0.22f)),
          contentAlignment = Alignment.Center,
        ) {
          Icon(
            imageVector = Icons.Rounded.PlayArrow,
            contentDescription = "YouTube",
            tint = GoogleRed,
            modifier = Modifier.size(14.dp),
          )
        }
      }
      citation.sourceType == SourceOriginType.PLAY_STORE -> {
        Box(
          modifier = Modifier.size(22.dp).background(GoogleGreen.copy(alpha = 0.20f)),
          contentAlignment = Alignment.Center,
        ) {
          Icon(
            imageVector = Icons.Rounded.Shop,
            contentDescription = "Google Play",
            tint = GoogleGreen,
            modifier = Modifier.size(13.dp),
          )
        }
      }
      !citation.faviconUrl.isNullOrBlank() -> {
        AsyncImage(
          model = citation.faviconUrl,
          contentDescription = citation.domain,
          contentScale = ContentScale.Crop,
          modifier = Modifier.size(18.dp).clip(CircleShape),
        )
      }
      else -> {
        Icon(
          imageVector = Icons.Outlined.Language,
          contentDescription = citation.domain,
          tint = NeonCyan,
          modifier = Modifier.size(14.dp),
        )
      }
    }
  }
}

@Composable
fun StackedFaviconsHeader(
  citations: List<WebCitation>,
  labelText: String,
  modifier: Modifier = Modifier,
) {
  val uniqueDomains = citations.distinctBy { it.domain }.take(4)
  Row(
    modifier = modifier,
    verticalAlignment = Alignment.CenterVertically,
  ) {
    if (uniqueDomains.isNotEmpty()) {
      Box(modifier = Modifier.width((20 + (uniqueDomains.size - 1) * 14).dp).height(24.dp)) {
        uniqueDomains.forEachIndexed { index, item ->
          SiteFaviconAvatar(
            citation = item,
            modifier = Modifier.offset(x = (index * 14).dp),
          )
        }
      }
      Spacer(modifier = Modifier.width(8.dp))
    }
    Text(
      text = labelText,
      style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Medium),
      color = TextSecondary,
    )
  }
}

@Composable
fun CompactSourceCard(
  citation: WebCitation,
  modifier: Modifier = Modifier,
) {
  val uriHandler = LocalUriHandler.current
  Surface(
    shape = RoundedCornerShape(16.dp),
    color = SurfaceElevated.copy(alpha = 0.90f),
    border = BorderStroke(0.85.dp, Color.White.copy(alpha = 0.12f)),
    modifier =
      modifier
        .width(228.dp)
        .clip(RoundedCornerShape(16.dp))
        .clickable {
          runCatching { uriHandler.openUri(citation.url) }
        },
  ) {
    Row(
      modifier = Modifier.fillMaxWidth().padding(11.dp),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Column(modifier = Modifier.weight(1f)) {
        Text(
          text = citation.title,
          style =
            MaterialTheme.typography.bodyMedium.copy(
              fontSize = 13.sp,
              fontWeight = FontWeight.Medium,
              lineHeight = 17.sp,
            ),
          color = TextPrimary,
          maxLines = 2,
          overflow = TextOverflow.Ellipsis,
        )
        Spacer(modifier = Modifier.height(8.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
          SiteFaviconAvatar(citation = citation, modifier = Modifier.size(18.dp))
          Spacer(modifier = Modifier.width(6.dp))
          Text(
            text = citation.domain,
            style = MaterialTheme.typography.labelSmall,
            color = TextMuted,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
        }
      }
      if (!citation.thumbnailUrl.isNullOrBlank()) {
        Spacer(modifier = Modifier.width(8.dp))
        AsyncImage(
          model = citation.thumbnailUrl,
          contentDescription = citation.title,
          contentScale = ContentScale.Crop,
          modifier =
            Modifier.size(56.dp)
              .clip(RoundedCornerShape(10.dp))
              .background(SurfaceDark),
        )
      }
    }
  }
}

@Composable
fun DetailedSourceCard(
  citation: WebCitation,
  modifier: Modifier = Modifier,
) {
  val uriHandler = LocalUriHandler.current
  Surface(
    shape = RoundedCornerShape(18.dp),
    color = SurfaceDark.copy(alpha = 0.94f),
    border = BorderStroke(0.85.dp, Color.White.copy(alpha = 0.11f)),
    modifier =
      modifier
        .fillMaxWidth()
        .clip(RoundedCornerShape(18.dp))
        .clickable {
          runCatching { uriHandler.openUri(citation.url) }
        },
  ) {
    Row(
      modifier = Modifier.fillMaxWidth().padding(13.dp),
      verticalAlignment = Alignment.Top,
    ) {
      Column(modifier = Modifier.weight(1f)) {
        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
          SiteFaviconAvatar(citation = citation, modifier = Modifier.size(20.dp))
          Text(
            text = citation.domain,
            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Medium),
            color = TextSecondary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
          if (citation.sourceType != SourceOriginType.WEB) {
            Box(
              modifier =
                Modifier.clip(RoundedCornerShape(50))
                  .background(
                    when (citation.sourceType) {
                      SourceOriginType.GOOGLE_SEARCH -> GoogleBlue.copy(alpha = 0.16f)
                      SourceOriginType.YOUTUBE -> GoogleRed.copy(alpha = 0.18f)
                      SourceOriginType.PLAY_STORE -> GoogleGreen.copy(alpha = 0.18f)
                      else -> ElectricBlue.copy(alpha = 0.15f)
                    },
                  )
                  .padding(horizontal = 7.dp, vertical = 2.dp),
            ) {
              Text(
                text = citation.sourceType.badgeLabel,
                style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                color = TextPrimary,
              )
            }
          }
        }

        Spacer(modifier = Modifier.height(6.dp))

        Text(
          text = citation.title,
          style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold, lineHeight = 19.sp),
          color = TextPrimary,
          maxLines = 2,
          overflow = TextOverflow.Ellipsis,
        )

        if (citation.snippet.isNotBlank()) {
          Spacer(modifier = Modifier.height(4.dp))
          Text(
            text = citation.snippet,
            style = MaterialTheme.typography.bodySmall.copy(lineHeight = 17.sp),
            color = TextSecondary,
            maxLines = 3,
            overflow = TextOverflow.Ellipsis,
          )
        }

        Spacer(modifier = Modifier.height(6.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
          Icon(
            imageVector = Icons.AutoMirrored.Rounded.OpenInNew,
            contentDescription = null,
            tint = NeonCyan,
            modifier = Modifier.size(13.dp),
          )
          Spacer(modifier = Modifier.width(4.dp))
          Text(
            text = "Open source",
            style = MaterialTheme.typography.labelSmall,
            color = NeonCyan,
          )
        }
      }

      if (!citation.thumbnailUrl.isNullOrBlank()) {
        Spacer(modifier = Modifier.width(12.dp))
        AsyncImage(
          model = citation.thumbnailUrl,
          contentDescription = citation.title,
          contentScale = ContentScale.Crop,
          modifier =
            Modifier.size(80.dp)
              .clip(RoundedCornerShape(12.dp))
              .background(SurfaceElevated),
        )
      }
    }
  }
}
