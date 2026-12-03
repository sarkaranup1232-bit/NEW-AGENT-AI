package com.example.presentation.home

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AttachFile
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.TravelExplore
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.example.data.model.AttachmentItem
import com.example.presentation.components.CompactSourceCard
import com.example.presentation.components.StackedFaviconsHeader
import com.example.ui.components.MousomiSparkleLogo
import com.example.ui.state.ChatMessageUi
import com.example.ui.theme.ElectricBlue
import com.example.ui.theme.GoogleRed
import com.example.ui.theme.NeonCyan
import com.example.ui.theme.NeonMagenta
import com.example.ui.theme.RoyalViolet
import com.example.ui.theme.SurfaceDark
import com.example.ui.theme.SurfaceElevated
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import java.io.File

@Composable
fun ConversationThread(
  messages: List<ChatMessageUi>,
  isSending: Boolean,
  onRetryLastTurn: () -> Unit,
  onSearchQueryClick: (String) -> Unit,
  onCopiedNotice: (String) -> Unit,
  modifier: Modifier = Modifier,
) {
  val listState = rememberLazyListState()

  LaunchedEffect(messages.size, messages.lastOrNull()?.content?.length) {
    if (messages.isNotEmpty()) {
      listState.animateScrollToItem(messages.lastIndex)
    }
  }

  LazyColumn(
    state = listState,
    modifier = modifier.fillMaxSize().testTag("conversation_thread"),
    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
    verticalArrangement = Arrangement.spacedBy(14.dp),
  ) {
    items(items = messages, key = { it.id }) { msg ->
      if (msg.isUser) {
        UserMessageBubble(message = msg)
      } else {
        val lastUserQuery =
          messages.takeWhile { it.id != msg.id }.lastOrNull { it.isUser }?.content.orEmpty()
        val isStreamingThis = isSending && msg.id == messages.lastOrNull()?.id
        AssistantMessageBlock(
          message = msg,
          isStreaming = isStreamingThis,
          userQueryForSearch = lastUserQuery,
          onRetry = onRetryLastTurn,
          onSearchInAiMode = onSearchQueryClick,
          onCopiedNotice = onCopiedNotice,
        )
      }
    }
  }
}

@Composable
private fun UserMessageBubble(message: ChatMessageUi) {
  Column(
    modifier = Modifier.fillMaxWidth(),
    horizontalAlignment = Alignment.End,
  ) {
    if (message.attachments.isNotEmpty()) {
      Row(
        modifier = Modifier.padding(bottom = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        message.attachments.forEach { att ->
          AttachmentThumbnailBadge(attachment = att)
        }
      }
    }

    Surface(
      shape = RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp, bottomStart = 20.dp, bottomEnd = 6.dp),
      color = SurfaceElevated.copy(alpha = 0.92f),
      border =
        BorderStroke(
          0.9.dp,
          Brush.horizontalGradient(
            listOf(ElectricBlue.copy(alpha = 0.45f), RoyalViolet.copy(alpha = 0.45f)),
          ),
        ),
      modifier = Modifier.widthIn(max = 310.dp),
    ) {
      Text(
        text = message.content,
        style = MaterialTheme.typography.bodyLarge.copy(fontSize = 15.sp, lineHeight = 21.sp),
        color = TextPrimary,
        modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
      )
    }
  }
}

@Composable
private fun AssistantMessageBlock(
  message: ChatMessageUi,
  isStreaming: Boolean,
  userQueryForSearch: String,
  onRetry: () -> Unit,
  onSearchInAiMode: (String) -> Unit,
  onCopiedNotice: (String) -> Unit,
) {
  val clipboard = LocalClipboardManager.current

  Column(
    modifier =
      Modifier.fillMaxWidth()
        .clip(RoundedCornerShape(20.dp))
        .background(SurfaceDark.copy(alpha = 0.72f))
        .border(
          width = 0.85.dp,
          color =
            if (message.isError) GoogleRed.copy(alpha = 0.55f)
            else Color.White.copy(alpha = 0.09f),
          shape = RoundedCornerShape(20.dp),
        )
        .padding(14.dp),
  ) {
    Row(
      modifier = Modifier.fillMaxWidth(),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.SpaceBetween,
    ) {
      Row(verticalAlignment = Alignment.CenterVertically) {
        MousomiSparkleLogo(
          breatheScale = 1f,
          orbitPhase = 0f,
          modifier = Modifier.size(22.dp),
        )
        Spacer(modifier = Modifier.width(8.dp))
        Text(
          text = "MOUSOMI AI",
          style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
          color = TextPrimary,
        )
        if (message.providerLabel.isNotBlank()) {
          Spacer(modifier = Modifier.width(8.dp))
          Box(
            modifier =
              Modifier.clip(RoundedCornerShape(50))
                .background(SurfaceElevated)
                .padding(horizontal = 8.dp, vertical = 2.dp),
          ) {
            Text(
              text = message.providerLabel,
              style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
              color = NeonCyan,
            )
          }
        }
      }

      if (message.content.isNotBlank() && !isStreaming) {
        Row(verticalAlignment = Alignment.CenterVertically) {
          IconButton(
            onClick = {
              clipboard.setText(AnnotatedString(message.content))
              onCopiedNotice("Response copied")
            },
            modifier = Modifier.size(32.dp),
          ) {
            Icon(
              imageVector = Icons.Outlined.ContentCopy,
              contentDescription = "Copy response",
              tint = TextSecondary,
              modifier = Modifier.size(16.dp),
            )
          }
        }
      }
    }

    Spacer(modifier = Modifier.height(8.dp))

    if (isStreaming && message.content.isBlank()) {
      LinearProgressIndicator(
        modifier = Modifier.fillMaxWidth().height(3.dp).clip(RoundedCornerShape(50)),
        color = NeonCyan,
        trackColor = SurfaceElevated,
      )
      Spacer(modifier = Modifier.height(6.dp))
      Text(
        text = "Thinking…",
        style = MaterialTheme.typography.bodySmall,
        color = TextMuted,
      )
    } else if (message.isError) {
      Row(verticalAlignment = Alignment.Top) {
        Icon(
          imageVector = Icons.Rounded.ErrorOutline,
          contentDescription = null,
          tint = GoogleRed,
          modifier = Modifier.size(18.dp).padding(top = 2.dp),
        )
        Spacer(modifier = Modifier.width(8.dp))
        Text(
          text = message.content,
          style = MaterialTheme.typography.bodyMedium,
          color = TextSecondary,
          modifier = Modifier.weight(1f),
        )
      }
      Spacer(modifier = Modifier.height(10.dp))
      Surface(
        shape = RoundedCornerShape(50),
        color = SurfaceElevated,
        border = BorderStroke(0.9.dp, NeonCyan.copy(alpha = 0.5f)),
        modifier =
          Modifier.clip(RoundedCornerShape(50))
            .clickable(onClick = onRetry)
            .testTag("retry_message_button"),
      ) {
        Row(
          modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Icon(
            imageVector = Icons.Rounded.Refresh,
            contentDescription = null,
            tint = NeonCyan,
            modifier = Modifier.size(15.dp),
          )
          Spacer(modifier = Modifier.width(6.dp))
          Text("Retry", style = MaterialTheme.typography.labelMedium, color = NeonCyan)
        }
      }
    } else {
      SelectionContainer {
        Text(
          text = message.content,
          style =
            MaterialTheme.typography.bodyLarge.copy(
              fontSize = 15.sp,
              lineHeight = 22.sp,
            ),
          color = TextPrimary,
        )
      }
      if (isStreaming) {
        Spacer(modifier = Modifier.height(6.dp))
        LinearProgressIndicator(
          modifier = Modifier.fillMaxWidth(0.45f).height(2.dp).clip(RoundedCornerShape(50)),
          color = NeonMagenta,
          trackColor = Color.Transparent,
        )
      }
    }

    if (message.citations.isNotEmpty()) {
      Spacer(modifier = Modifier.height(12.dp))
      StackedFaviconsHeader(
        citations = message.citations,
        labelText = "${message.citations.size} verified sources",
      )
      Spacer(modifier = Modifier.height(8.dp))
      LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        items(items = message.citations, key = { it.url }) { citation ->
          CompactSourceCard(citation = citation)
        }
      }
    }

    if (userQueryForSearch.isNotBlank() && !isStreaming) {
      Spacer(modifier = Modifier.height(10.dp))
      Surface(
        shape = RoundedCornerShape(50),
        color = SurfaceElevated.copy(alpha = 0.72f),
        border = BorderStroke(0.75.dp, ElectricBlue.copy(alpha = 0.4f)),
        modifier =
          Modifier.clip(RoundedCornerShape(50))
            .clickable { onSearchInAiMode(userQueryForSearch) },
      ) {
        Row(
          modifier = Modifier.padding(horizontal = 11.dp, vertical = 6.dp),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Icon(
            imageVector = Icons.Outlined.TravelExplore,
            contentDescription = null,
            tint = NeonCyan,
            modifier = Modifier.size(15.dp),
          )
          Spacer(modifier = Modifier.width(6.dp))
          Text(
            text = "Explore in AI Search Mode",
            style = MaterialTheme.typography.labelSmall,
            color = TextPrimary,
          )
        }
      }
    }
  }
}

@Composable
private fun AttachmentThumbnailBadge(attachment: AttachmentItem) {
  if (attachment.isImage) {
    AsyncImage(
      model = File(attachment.localFilePath),
      contentDescription = attachment.displayName,
      contentScale = ContentScale.Crop,
      modifier =
        Modifier.size(64.dp)
          .clip(RoundedCornerShape(12.dp))
          .border(1.dp, NeonCyan.copy(alpha = 0.45f), RoundedCornerShape(12.dp)),
    )
  } else {
    Surface(
      shape = RoundedCornerShape(12.dp),
      color = SurfaceElevated,
      border = BorderStroke(0.8.dp, Color.White.copy(alpha = 0.14f)),
    ) {
      Row(
        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Icon(
          imageVector = Icons.Outlined.AttachFile,
          contentDescription = null,
          tint = NeonCyan,
          modifier = Modifier.size(15.dp),
        )
        Spacer(modifier = Modifier.width(5.dp))
        Text(
          text = attachment.displayName.take(18),
          style = MaterialTheme.typography.labelSmall,
          color = TextPrimary,
        )
      }
    }
  }
}
