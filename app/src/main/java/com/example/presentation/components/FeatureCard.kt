package com.example.presentation.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Code
import androidx.compose.material.icons.outlined.Palette
import androidx.compose.material.icons.outlined.School
import androidx.compose.material.icons.outlined.TravelExplore
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.state.FeatureCardType
import com.example.ui.theme.ElectricBlue
import com.example.ui.theme.GoldAccent
import com.example.ui.theme.NeonCyan
import com.example.ui.theme.NeonMagenta
import com.example.ui.theme.NeonPurple
import com.example.ui.theme.RoyalViolet
import com.example.ui.theme.SurfaceDark
import com.example.ui.theme.SurfaceElevated
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary

private data class FeatureCardVisual(
  val type: FeatureCardType,
  val label: String,
  val icon: ImageVector,
  val borderColors: List<Color>,
  val iconTint: Color,
  val accentColor: Color,
  val testTag: String,
)

private val FeatureCardsConfig =
  listOf(
    FeatureCardVisual(
      type = FeatureCardType.CREATE_IMAGE,
      label = "Create Image",
      icon = Icons.Outlined.Palette,
      borderColors = listOf(NeonCyan.copy(alpha = 0.52f), ElectricBlue.copy(alpha = 0.45f)),
      iconTint = NeonCyan,
      accentColor = ElectricBlue,
      testTag = "feature_card_create_image",
    ),
    FeatureCardVisual(
      type = FeatureCardType.DEEP_RESEARCH,
      label = "Deep Research",
      icon = Icons.Outlined.TravelExplore,
      borderColors = listOf(RoyalViolet.copy(alpha = 0.55f), NeonMagenta.copy(alpha = 0.48f)),
      iconTint = NeonMagenta,
      accentColor = RoyalViolet,
      testTag = "feature_card_deep_research",
    ),
    FeatureCardVisual(
      type = FeatureCardType.LEARNING_MODE,
      label = "Learning Mode",
      icon = Icons.Outlined.School,
      borderColors = listOf(ElectricBlue.copy(alpha = 0.52f), NeonCyan.copy(alpha = 0.44f)),
      iconTint = ElectricBlue,
      accentColor = NeonCyan,
      testTag = "feature_card_learning_mode",
    ),
    FeatureCardVisual(
      type = FeatureCardType.WRITE_CODE,
      label = "Write Code",
      icon = Icons.Outlined.Code,
      borderColors = listOf(NeonPurple.copy(alpha = 0.52f), GoldAccent.copy(alpha = 0.42f)),
      iconTint = NeonPurple,
      accentColor = NeonMagenta,
      testTag = "feature_card_write_code",
    ),
  )

@Composable
fun FeatureCardsGrid(
  selectedFeature: FeatureCardType?,
  shimmerProgress: Float,
  onFeatureClick: (FeatureCardType) -> Unit,
  modifier: Modifier = Modifier,
) {
  Column(
    modifier = modifier.fillMaxWidth().testTag("feature_cards_grid"),
    verticalArrangement = Arrangement.spacedBy(10.dp),
  ) {
    Row(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
      FeatureCard(
        config = FeatureCardsConfig[0],
        isSelected = selectedFeature == FeatureCardsConfig[0].type,
        shimmerProgress = shimmerProgress,
        onClick = { onFeatureClick(FeatureCardsConfig[0].type) },
        modifier = Modifier.weight(1f),
      )
      FeatureCard(
        config = FeatureCardsConfig[1],
        isSelected = selectedFeature == FeatureCardsConfig[1].type,
        shimmerProgress = shimmerProgress,
        onClick = { onFeatureClick(FeatureCardsConfig[1].type) },
        modifier = Modifier.weight(1f),
      )
    }

    Row(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
      FeatureCard(
        config = FeatureCardsConfig[2],
        isSelected = selectedFeature == FeatureCardsConfig[2].type,
        shimmerProgress = shimmerProgress,
        onClick = { onFeatureClick(FeatureCardsConfig[2].type) },
        modifier = Modifier.weight(1f),
      )
      FeatureCard(
        config = FeatureCardsConfig[3],
        isSelected = selectedFeature == FeatureCardsConfig[3].type,
        shimmerProgress = shimmerProgress,
        onClick = { onFeatureClick(FeatureCardsConfig[3].type) },
        modifier = Modifier.weight(1f),
      )
    }
  }
}

@Composable
private fun FeatureCard(
  config: FeatureCardVisual,
  isSelected: Boolean,
  shimmerProgress: Float,
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val interactionSource = remember { MutableInteractionSource() }
  val isPressed by interactionSource.collectIsPressedAsState()

  val scale by
    animateFloatAsState(
      targetValue =
        when {
          isPressed -> 0.97f
          isSelected -> 1.015f
          else -> 1f
        },
      animationSpec = spring(dampingRatio = 0.72f, stiffness = 440f),
      label = "card_scale",
    )

  val surfaceTopColor by
    animateColorAsState(
      targetValue =
        if (isSelected) config.accentColor.copy(alpha = 0.20f)
        else SurfaceElevated.copy(alpha = 0.80f),
      label = "card_surface",
    )

  val cornerRadius = 16.dp

  Box(
    modifier =
      modifier
        .scale(scale)
        .minimumInteractiveComponentSize()
        .clip(RoundedCornerShape(cornerRadius))
        .background(
          brush =
            Brush.linearGradient(
              colors = listOf(surfaceTopColor, SurfaceDark.copy(alpha = 0.94f)),
            ),
        )
        .drawBehind {
          val radiusPx = cornerRadius.toPx()
          val sweepShift = shimmerProgress * size.width * 1.2f - size.width * 0.1f

          drawRoundRect(
            brush =
              Brush.linearGradient(
                colors =
                  if (isSelected) {
                    listOf(config.iconTint, config.accentColor)
                  } else {
                    config.borderColors
                  },
                start = Offset(sweepShift - size.width * 0.4f, 0f),
                end = Offset(sweepShift + size.width * 0.8f, size.height),
              ),
            cornerRadius = CornerRadius(radiusPx, radiusPx),
            style = Stroke(width = (if (isSelected) 1.35.dp else 0.85.dp).toPx()),
          )
        }
        .clickable(
          interactionSource = interactionSource,
          indication = ripple(color = config.iconTint),
          onClick = onClick,
        )
        .testTag(config.testTag),
  ) {
    Row(
      modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 12.dp),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Box(
        modifier =
          Modifier.size(34.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(config.accentColor.copy(alpha = 0.14f))
            .border(
              width = 0.75.dp,
              color = config.iconTint.copy(alpha = 0.30f),
              shape = RoundedCornerShape(10.dp),
            ),
        contentAlignment = Alignment.Center,
      ) {
        Icon(
          imageVector = config.icon,
          contentDescription = config.label,
          tint = config.iconTint,
          modifier = Modifier.size(18.dp),
        )
      }

      Spacer(modifier = Modifier.width(10.dp))

      Text(
        text = config.label,
        style =
          MaterialTheme.typography.titleSmall.copy(
            fontSize = 13.5.sp,
            fontWeight = FontWeight.SemiBold,
            lineHeight = 17.sp,
          ),
        color = TextPrimary,
        maxLines = 2,
        overflow = TextOverflow.Ellipsis,
        modifier = Modifier.weight(1f),
      )
    }
  }
}
