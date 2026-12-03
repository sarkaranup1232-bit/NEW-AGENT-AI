package com.example.ui.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.Menu
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.model.AiModelOption
import com.example.ui.theme.ElectricBlue
import com.example.ui.theme.NeonCyan
import com.example.ui.theme.NeonMagenta
import com.example.ui.theme.RoyalViolet
import com.example.ui.theme.SurfaceDark
import com.example.ui.theme.SurfaceElevated
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary

@Composable
fun MousomiTopBar(
  selectedModel: AiModelOption,
  isModelMenuExpanded: Boolean,
  onOpenMenu: () -> Unit,
  onToggleModelMenu: (Boolean) -> Unit,
  onSelectModel: (AiModelOption) -> Unit,
  onOpenSettings: () -> Unit,
  selectedModelLabel: String = selectedModel.displayName,
  modifier: Modifier = Modifier,
) {
  val chevronRotation by
    animateFloatAsState(
      targetValue = if (isModelMenuExpanded) 180f else 0f,
      label = "model_chevron_rotation",
    )

  val pillInteraction = remember { MutableInteractionSource() }
  val isPillPressed by pillInteraction.collectIsPressedAsState()
  val pillScale by
    animateFloatAsState(
      targetValue = if (isPillPressed) 0.97f else 1f,
      animationSpec = spring(dampingRatio = 0.72f, stiffness = 460f),
      label = "model_pill_scale",
    )

  Box(
    modifier = modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp),
  ) {
    // Hamburger menu on the left
    IconButton(
      onClick = onOpenMenu,
      modifier =
        Modifier.align(Alignment.CenterStart)
          .minimumInteractiveComponentSize()
          .testTag("menu_button"),
    ) {
      Icon(
        imageVector = Icons.Rounded.Menu,
        contentDescription = stringResource(R.string.cd_open_menu),
        tint = TextPrimary.copy(alpha = 0.92f),
        modifier = Modifier.size(24.dp),
      )
    }

    // Center Gemini Live API Model Selector pill
    Box(
      modifier = Modifier.align(Alignment.Center),
      contentAlignment = Alignment.Center,
    ) {
      val borderBrush =
        Brush.horizontalGradient(
          colors =
            listOf(
              NeonCyan.copy(alpha = 0.55f),
              ElectricBlue.copy(alpha = 0.50f),
              RoyalViolet.copy(alpha = 0.55f),
              NeonMagenta.copy(alpha = 0.48f),
            ),
        )
      Surface(
        shape = RoundedCornerShape(50),
        color = SurfaceDark.copy(alpha = 0.88f),
        border = BorderStroke(0.95.dp, borderBrush),
        modifier =
          Modifier.scale(pillScale)
            .minimumInteractiveComponentSize()
            .clip(RoundedCornerShape(50))
            .clickable(
              interactionSource = pillInteraction,
              indication = null,
              onClick = { onToggleModelMenu(!isModelMenuExpanded) },
            )
            .testTag("model_selector_button"),
      ) {
        Row(
          modifier = Modifier.height(38.dp).padding(horizontal = 15.dp),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.Center,
        ) {
          Box(
            modifier =
              Modifier.size(6.dp)
                .clip(CircleShape)
                .background(
                  Brush.linearGradient(listOf(NeonCyan, ElectricBlue)),
                ),
          )
          Spacer(modifier = Modifier.width(8.dp))
          Text(
            text = selectedModelLabel,
            style =
              MaterialTheme.typography.titleSmall.copy(
                fontSize = 13.5.sp,
                fontWeight = FontWeight.SemiBold,
                letterSpacing = 0.15.sp,
              ),
            color = TextPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
          Spacer(modifier = Modifier.width(4.dp))
          Icon(
            imageVector = Icons.Rounded.KeyboardArrowDown,
            contentDescription = stringResource(R.string.cd_select_model),
            tint = TextSecondary,
            modifier = Modifier.size(17.dp).rotate(chevronRotation),
          )
        }
      }

      DropdownMenu(
        expanded = isModelMenuExpanded,
        onDismissRequest = { onToggleModelMenu(false) },
        modifier =
          Modifier.background(SurfaceElevated)
            .border(
              width = 0.9.dp,
              brush =
                Brush.linearGradient(
                  listOf(NeonCyan.copy(alpha = 0.40f), RoyalViolet.copy(alpha = 0.45f)),
                ),
              shape = RoundedCornerShape(14.dp),
            ),
      ) {
        AiModelOption.entries.forEach { option ->
          val isSelected = option == selectedModel
          DropdownMenuItem(
            text = {
              Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth(),
              ) {
                Column {
                  Text(
                    text = option.displayName,
                    style =
                      MaterialTheme.typography.bodyMedium.copy(
                        fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal,
                      ),
                    color = if (isSelected) NeonCyan else TextPrimary,
                  )
                  Spacer(modifier = Modifier.height(1.dp))
                  Text(
                    text = option.tag,
                    style = MaterialTheme.typography.labelSmall,
                    color = TextSecondary.copy(alpha = 0.78f),
                  )
                }
                if (isSelected) {
                  Spacer(modifier = Modifier.width(12.dp))
                  Box(
                    modifier =
                      Modifier.size(20.dp)
                        .clip(CircleShape)
                        .background(NeonCyan.copy(alpha = 0.16f)),
                    contentAlignment = Alignment.Center,
                  ) {
                    Icon(
                      imageVector = Icons.Rounded.Check,
                      contentDescription = null,
                      tint = NeonCyan,
                      modifier = Modifier.size(13.dp),
                    )
                  }
                }
              }
            },
            onClick = { onSelectModel(option) },
            modifier = Modifier.testTag("model_option_${option.name.lowercase()}"),
          )
        }
      }
    }

    // Settings gear icon on the right
    IconButton(
      onClick = onOpenSettings,
      modifier =
        Modifier.align(Alignment.CenterEnd)
          .minimumInteractiveComponentSize()
          .testTag("settings_button"),
    ) {
      Icon(
        imageVector = Icons.Outlined.Settings,
        contentDescription = stringResource(R.string.cd_open_settings),
        tint = TextPrimary.copy(alpha = 0.92f),
        modifier = Modifier.size(23.dp),
      )
    }
  }
}
