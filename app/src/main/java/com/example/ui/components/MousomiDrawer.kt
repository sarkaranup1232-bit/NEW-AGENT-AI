package com.example.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CenterFocusStrong
import androidx.compose.material.icons.outlined.ChatBubbleOutline
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.MiscellaneousServices
import androidx.compose.material.icons.outlined.Security
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.TravelExplore
import androidx.compose.material.icons.rounded.AddComment
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.MotionPhotosPause
import androidx.compose.material.icons.rounded.StopCircle
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalDrawerSheet
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.BuildConfig
import com.example.data.local.ConversationEntity
import com.example.ui.navigation.MousomiRoutes
import com.example.ui.theme.AmoledBackground
import com.example.ui.theme.DividerSubtle
import com.example.ui.theme.ElectricBlue
import com.example.ui.theme.NeonCyan
import com.example.ui.theme.NeonMagenta
import com.example.ui.theme.RoyalViolet
import com.example.ui.theme.SurfaceDark
import com.example.ui.theme.SurfaceElevated
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary

@Composable
fun MousomiDrawerContent(
  currentRoute: String?,
  conversations: List<ConversationEntity>,
  activeConversationId: Long?,
  isReducedMotion: Boolean,
  onNavigateHome: () -> Unit,
  onNewSession: () -> Unit,
  onSelectConversation: (Long) -> Unit,
  onDeleteConversation: (Long) -> Unit,
  onOpenSearch: () -> Unit,
  onOpenLens: () -> Unit,
  onOpenLive: () -> Unit,
  onOpenCompactOverlay: () -> Unit = {},
  onGlobalStopAll: () -> Unit = {},
  onOpenSettings: () -> Unit,
  onOpenPermissions: () -> Unit,
  onOpenServices: () -> Unit,
  onToggleReducedMotion: (Boolean) -> Unit,
  modifier: Modifier = Modifier,
) {
  ModalDrawerSheet(
    drawerContainerColor = SurfaceDark,
    drawerContentColor = TextPrimary,
    modifier =
      modifier
        .width(304.dp)
        .fillMaxHeight()
        .border(
          width = 1.dp,
          brush = Brush.verticalGradient(listOf(ElectricBlue.copy(alpha = 0.55f), RoyalViolet.copy(alpha = 0.45f))),
          shape = RoundedCornerShape(topEnd = 24.dp, bottomEnd = 24.dp),
        ),
  ) {
    Column(
      modifier =
        Modifier.fillMaxHeight()
          .fillMaxWidth()
          .windowInsetsPadding(WindowInsets.statusBars)
          .windowInsetsPadding(WindowInsets.navigationBars)
          .padding(horizontal = 18.dp, vertical = 14.dp),
    ) {
      Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.padding(vertical = 6.dp),
      ) {
        Box(
          modifier =
            Modifier.size(40.dp)
              .clip(CircleShape)
              .background(AmoledBackground)
              .border(
                width = 1.5.dp,
                brush = Brush.linearGradient(listOf(NeonCyan, NeonMagenta)),
                shape = CircleShape,
              ),
          contentAlignment = Alignment.Center,
        ) {
          MousomiSparkleLogo(
            breatheScale = 1f,
            orbitPhase = 0f,
            modifier = Modifier.size(28.dp),
          )
        }
        Spacer(modifier = Modifier.width(12.dp))
        Column {
          Text(
            text = "MOUSOMI AI",
            style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
            color = TextPrimary,
          )
          Text(
            text = "Smart Multimodal Assistant",
            style = MaterialTheme.typography.labelSmall,
            color = NeonCyan,
          )
        }
      }

      Spacer(modifier = Modifier.height(12.dp))

      Row(
        modifier =
          Modifier.fillMaxWidth()
            .minimumInteractiveComponentSize()
            .clip(RoundedCornerShape(16.dp))
            .background(
              brush = Brush.horizontalGradient(listOf(ElectricBlue.copy(alpha = 0.25f), RoyalViolet.copy(alpha = 0.25f))),
            )
            .border(
              width = 1.dp,
              brush = Brush.horizontalGradient(listOf(NeonCyan.copy(alpha = 0.6f), NeonMagenta.copy(alpha = 0.6f))),
              shape = RoundedCornerShape(16.dp),
            )
            .clickable(onClick = onNewSession)
            .padding(horizontal = 14.dp, vertical = 11.dp)
            .testTag("drawer_new_session"),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Icon(
          imageVector = Icons.Rounded.AddComment,
          contentDescription = null,
          tint = NeonCyan,
          modifier = Modifier.size(20.dp),
        )
        Spacer(modifier = Modifier.width(12.dp))
        Text(
          text = "New Chat",
          style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
          color = TextPrimary,
        )
      }

      Spacer(modifier = Modifier.height(12.dp))
      HorizontalDivider(color = DividerSubtle)
      Spacer(modifier = Modifier.height(8.dp))

      DrawerNavItem(
        label = "Assistant Home",
        icon = Icons.Outlined.Home,
        selected = currentRoute == MousomiRoutes.HOME,
        onClick = onNavigateHome,
      )
      DrawerNavItem(
        label = "AI Web Search",
        icon = Icons.Outlined.TravelExplore,
        selected = currentRoute == MousomiRoutes.SEARCH,
        onClick = onOpenSearch,
      )
      DrawerNavItem(
        label = "Visual Lens",
        icon = Icons.Outlined.CenterFocusStrong,
        selected = currentRoute == MousomiRoutes.LENS,
        onClick = onOpenLens,
      )
      DrawerNavItem(
        label = "Live Voice Assistant",
        icon = Icons.Rounded.GraphicEq,
        selected = currentRoute == MousomiRoutes.LIVE_ASSISTANT,
        onClick = onOpenLive,
      )
      DrawerNavItem(
        label = "Compact Assistant Sheet",
        icon = Icons.Rounded.AutoAwesome,
        selected = false,
        onClick = onOpenCompactOverlay,
        testTag = "drawer_compact_overlay",
      )
      DrawerNavItem(
        label = "Settings & API Keys",
        icon = Icons.Outlined.Settings,
        selected = currentRoute == MousomiRoutes.SETTINGS,
        onClick = onOpenSettings,
      )
      DrawerNavItem(
        label = "Permissions",
        icon = Icons.Outlined.Security,
        selected = currentRoute == MousomiRoutes.PERMISSION_MANAGER,
        onClick = onOpenPermissions,
      )
      DrawerNavItem(
        label = "Services",
        icon = Icons.Outlined.MiscellaneousServices,
        selected = currentRoute == MousomiRoutes.SERVICE_MANAGEMENT,
        onClick = onOpenServices,
      )
      DrawerNavItem(
        label = "Global Stop All",
        icon = Icons.Rounded.StopCircle,
        selected = false,
        onClick = onGlobalStopAll,
        testTag = "drawer_global_stop",
      )

      Spacer(modifier = Modifier.height(8.dp))
      HorizontalDivider(color = DividerSubtle)
      Spacer(modifier = Modifier.height(8.dp))

      Text(
        text = "RECENT CHATS",
        style = MaterialTheme.typography.labelSmall,
        color = TextMuted,
        modifier = Modifier.padding(horizontal = 6.dp, vertical = 4.dp),
      )

      LazyColumn(
        modifier = Modifier.weight(1f).fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(4.dp),
      ) {
        if (conversations.isEmpty()) {
          item {
            Text(
              text = "Your saved conversations will appear here",
              style = MaterialTheme.typography.bodySmall,
              color = TextMuted,
              modifier = Modifier.padding(horizontal = 8.dp, vertical = 8.dp),
            )
          }
        } else {
          items(items = conversations, key = { it.id }) { conv ->
            val selected = conv.id == activeConversationId
            Row(
              modifier =
                Modifier.fillMaxWidth()
                  .clip(RoundedCornerShape(12.dp))
                  .background(if (selected) SurfaceElevated else Color.Transparent)
                  .clickable { onSelectConversation(conv.id) }
                  .padding(start = 10.dp, end = 4.dp, top = 6.dp, bottom = 6.dp),
              verticalAlignment = Alignment.CenterVertically,
            ) {
              Icon(
                imageVector = Icons.Outlined.ChatBubbleOutline,
                contentDescription = null,
                tint = if (selected) NeonCyan else TextSecondary,
                modifier = Modifier.size(16.dp),
              )
              Spacer(modifier = Modifier.width(8.dp))
              Text(
                text = conv.title,
                style = MaterialTheme.typography.bodySmall,
                color = if (selected) NeonCyan else TextPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
              )
              IconButton(
                onClick = { onDeleteConversation(conv.id) },
                modifier = Modifier.size(30.dp),
              ) {
                Icon(
                  imageVector = Icons.Outlined.DeleteOutline,
                  contentDescription = "Delete chat",
                  tint = TextMuted,
                  modifier = Modifier.size(16.dp),
                )
              }
            }
          }
        }
      }

      Spacer(modifier = Modifier.height(8.dp))

      Row(
        modifier =
          Modifier.fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(SurfaceElevated.copy(alpha = 0.65f))
            .clickable { onToggleReducedMotion(!isReducedMotion) }
            .padding(horizontal = 14.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
      ) {
        Row(
          verticalAlignment = Alignment.CenterVertically,
          modifier = Modifier.weight(1f),
        ) {
          Icon(
            imageVector = Icons.Rounded.MotionPhotosPause,
            contentDescription = null,
            tint = if (isReducedMotion) NeonCyan else TextSecondary,
            modifier = Modifier.size(19.dp),
          )
          Spacer(modifier = Modifier.width(10.dp))
          Text(
            text = "Reduced Motion",
            style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold),
            color = TextPrimary,
          )
        }
        Switch(
          checked = isReducedMotion,
          onCheckedChange = onToggleReducedMotion,
          colors =
            SwitchDefaults.colors(
              checkedThumbColor = AmoledBackground,
              checkedTrackColor = NeonCyan,
              uncheckedThumbColor = TextSecondary,
              uncheckedTrackColor = SurfaceDark,
            ),
          modifier = Modifier.testTag("drawer_reduced_motion_switch"),
        )
      }

      Spacer(modifier = Modifier.height(6.dp))

      Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
      ) {
        Text(
          text = "Hello, Anup!",
          style = MaterialTheme.typography.labelMedium,
          color = TextSecondary,
        )
        Text(
          text = "v${BuildConfig.VERSION_NAME}",
          style = MaterialTheme.typography.labelMedium,
          color = TextMuted,
        )
      }
    }
  }
}

@Composable
private fun DrawerNavItem(
  label: String,
  icon: ImageVector,
  selected: Boolean,
  onClick: () -> Unit,
  testTag: String? = null,
) {
  Row(
    modifier =
      Modifier.fillMaxWidth()
        .padding(vertical = 1.dp)
        .minimumInteractiveComponentSize()
        .clip(RoundedCornerShape(12.dp))
        .background(if (selected) SurfaceElevated else Color.Transparent)
        .clickable(onClick = onClick)
        .padding(horizontal = 12.dp, vertical = 8.dp)
        .then(if (testTag != null) Modifier.testTag(testTag) else Modifier),
    verticalAlignment = Alignment.CenterVertically,
  ) {
    Icon(
      imageVector = icon,
      contentDescription = null,
      tint = if (selected) NeonCyan else TextSecondary,
      modifier = Modifier.size(19.dp),
    )
    Spacer(modifier = Modifier.width(12.dp))
    Text(
      text = label,
      style = MaterialTheme.typography.bodyMedium.copy(
        fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
      ),
      color = if (selected) NeonCyan else TextPrimary,
    )
  }
}
