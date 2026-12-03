package com.example.presentation.components

import android.graphics.BitmapFactory
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.CropFree
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.example.domain.tools.ToolGateway
import com.example.ui.theme.AmoledBackground
import com.example.ui.theme.ElectricBlue
import com.example.ui.theme.NeonCyan
import com.example.ui.theme.NeonMagenta
import com.example.ui.theme.SurfaceDark
import com.example.ui.theme.SurfaceElevated
import com.example.ui.theme.SurfaceInput
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import kotlin.math.abs

/**
 * Interactive drag-to-crop selector for shared screen frames.
 * Crops only the selected rectangular region via [ToolGateway.cropNormalizedRegion]
 * before passing to Slot 1 multimodal understanding.
 */
@Composable
fun ScreenRegionSelectorOverlay(
  frameJpegBytes: ByteArray?,
  onConfirmRegion: (croppedBytes: ByteArray, userNote: String) -> Unit,
  onCancel: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val bitmap =
    remember(frameJpegBytes) {
      frameJpegBytes?.let { bytes ->
        runCatching { BitmapFactory.decodeByteArray(bytes, 0, bytes.size) }.getOrNull()
      }
    }

  var leftNorm by remember { mutableFloatStateOf(0.14f) }
  var topNorm by remember { mutableFloatStateOf(0.22f) }
  var rightNorm by remember { mutableFloatStateOf(0.86f) }
  var bottomNorm by remember { mutableFloatStateOf(0.64f) }
  var canvasSize by remember { mutableStateOf(IntSize(1, 1)) }
  var dragAnchor by remember { mutableStateOf(Offset.Zero) }
  var noteText by remember { mutableStateOf("") }

  Surface(
    color = AmoledBackground.copy(alpha = 0.96f),
    modifier =
      modifier
        .fillMaxSize()
        .windowInsetsPadding(WindowInsets.statusBars)
        .windowInsetsPadding(WindowInsets.navigationBars)
        .testTag("screen_region_selector_overlay"),
  ) {
    Column(modifier = Modifier.fillMaxSize().padding(14.dp)) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
      ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
          Icon(
            imageVector = Icons.Rounded.CropFree,
            contentDescription = null,
            tint = NeonCyan,
            modifier = Modifier.size(20.dp),
          )
          Spacer(modifier = Modifier.width(8.dp))
          Column {
            Text(
              text = "Select Screen Region",
              style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
              color = TextPrimary,
            )
            Text(
              text = "Drag on the preview to crop the exact area for MOUSOMI AI",
              style = MaterialTheme.typography.labelSmall,
              color = TextSecondary,
            )
          }
        }
        IconButton(
          onClick = onCancel,
          modifier = Modifier.minimumInteractiveComponentSize().testTag("region_selector_cancel_top"),
        ) {
          Icon(imageVector = Icons.Rounded.Close, contentDescription = "Close region selector", tint = TextPrimary)
        }
      }

      Spacer(modifier = Modifier.height(10.dp))

      Box(
        modifier =
          Modifier.weight(1f)
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .background(SurfaceDark)
            .onSizeChanged { canvasSize = it }
            .pointerInput(Unit) {
              detectDragGestures(
                onDragStart = { start ->
                  dragAnchor = start
                  val w = canvasSize.width.coerceAtLeast(1).toFloat()
                  val h = canvasSize.height.coerceAtLeast(1).toFloat()
                  val nx = (start.x / w).coerceIn(0f, 1f)
                  val ny = (start.y / h).coerceIn(0f, 1f)
                  leftNorm = nx
                  rightNorm = (nx + 0.08f).coerceAtMost(1f)
                  topNorm = ny
                  bottomNorm = (ny + 0.08f).coerceAtMost(1f)
                },
                onDrag = { change, _ ->
                  change.consume()
                  val w = canvasSize.width.coerceAtLeast(1).toFloat()
                  val h = canvasSize.height.coerceAtLeast(1).toFloat()
                  val sx = (dragAnchor.x / w).coerceIn(0f, 1f)
                  val sy = (dragAnchor.y / h).coerceIn(0f, 1f)
                  val ex = (change.position.x / w).coerceIn(0f, 1f)
                  val ey = (change.position.y / h).coerceIn(0f, 1f)
                  if (abs(ex - sx) > 0.03f && abs(ey - sy) > 0.03f) {
                    leftNorm = minOf(sx, ex)
                    rightNorm = maxOf(sx, ex)
                    topNorm = minOf(sy, ey)
                    bottomNorm = maxOf(sy, ey)
                  }
                },
              )
            },
      ) {
        if (bitmap != null) {
          Image(
            bitmap = bitmap.asImageBitmap(),
            contentDescription = "Captured screen frame",
            contentScale = ContentScale.Fit,
            modifier = Modifier.fillMaxSize(),
          )
        } else {
          Column(
            modifier = Modifier.fillMaxSize(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
          ) {
            Text(
              text = "Screen share frame preview",
              style = MaterialTheme.typography.titleSmall,
              color = TextSecondary,
            )
            Text(
              text = "Start Screen Share to capture live screen pixels.",
              style = MaterialTheme.typography.bodySmall,
              color = TextMuted,
            )
          }
        }

        Canvas(modifier = Modifier.fillMaxSize()) {
          val l = leftNorm * size.width
          val t = topNorm * size.height
          val r = rightNorm * size.width
          val b = bottomNorm * size.height
          val w = (r - l).coerceAtLeast(24f)
          val h = (b - t).coerceAtLeast(24f)

          // Dim exterior bands
          drawRect(color = Color.Black.copy(alpha = 0.50f), topLeft = Offset.Zero, size = Size(size.width, t))
          drawRect(color = Color.Black.copy(alpha = 0.50f), topLeft = Offset(0f, b), size = Size(size.width, (size.height - b).coerceAtLeast(0f)))
          drawRect(color = Color.Black.copy(alpha = 0.50f), topLeft = Offset(0f, t), size = Size(l, h))
          drawRect(color = Color.Black.copy(alpha = 0.50f), topLeft = Offset(r, t), size = Size((size.width - r).coerceAtLeast(0f), h))

          drawRect(
            brush = Brush.linearGradient(listOf(NeonCyan, ElectricBlue, NeonMagenta)),
            topLeft = Offset(l, t),
            size = Size(w, h),
            style = Stroke(width = 2.4.dp.toPx()),
          )
        }
      }

      Spacer(modifier = Modifier.height(10.dp))

      OutlinedTextField(
        value = noteText,
        onValueChange = { noteText = it },
        singleLine = true,
        placeholder = { Text("Optional question about selected area…", color = TextMuted) },
        colors =
          OutlinedTextFieldDefaults.colors(
            focusedBorderColor = NeonCyan,
            unfocusedBorderColor = Color.White.copy(alpha = 0.16f),
            focusedTextColor = TextPrimary,
            unfocusedTextColor = TextPrimary,
            focusedContainerColor = SurfaceInput,
            unfocusedContainerColor = SurfaceInput,
          ),
        shape = RoundedCornerShape(14.dp),
        modifier = Modifier.fillMaxWidth().testTag("region_selector_note_input"),
      )

      Spacer(modifier = Modifier.height(10.dp))

      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        OutlinedButton(
          onClick = onCancel,
          shape = RoundedCornerShape(50),
          border = BorderStroke(1.dp, TextMuted.copy(alpha = 0.5f)),
          modifier = Modifier.weight(1f).height(48.dp).testTag("region_selector_cancel"),
        ) {
          Text("Cancel", color = TextPrimary)
        }
        Button(
          onClick = {
            val cropped =
              frameJpegBytes?.let { bytes ->
                ToolGateway.cropNormalizedRegion(bytes, leftNorm, topNorm, rightNorm, bottomNorm)
              }
            if (cropped != null) {
              onConfirmRegion(cropped, noteText)
            } else {
              onCancel()
            }
          },
          enabled = frameJpegBytes != null,
          shape = RoundedCornerShape(50),
          colors = ButtonDefaults.buttonColors(containerColor = ElectricBlue, contentColor = TextPrimary),
          modifier = Modifier.weight(1f).height(48.dp).testTag("region_selector_analyze"),
        ) {
          Text("Analyze Region", fontWeight = FontWeight.SemiBold)
        }
      }
    }
  }
}
