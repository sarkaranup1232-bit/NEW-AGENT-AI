package com.example.presentation.lens

import android.Manifest
import android.app.Activity
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.core.ImageProxy
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CenterFocusStrong
import androidx.compose.material.icons.outlined.PhotoLibrary
import androidx.compose.material.icons.outlined.TravelExplore
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Cameraswitch
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.FlashOff
import androidx.compose.material.icons.rounded.FlashOn
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import coil.compose.AsyncImage
import com.example.data.local.AttachmentStorage
import com.example.data.model.LensMode
import com.example.presentation.components.DetailedSourceCard
import com.example.security.PermissionManager
import com.example.ui.state.LensViewModel
import com.example.ui.theme.AmoledBackground
import com.example.ui.theme.ElectricBlue
import com.example.ui.theme.GoogleRed
import com.example.ui.theme.NeonCyan
import com.example.ui.theme.NeonMagenta
import com.example.ui.theme.RoyalViolet
import com.example.ui.theme.SurfaceDark
import com.example.ui.theme.SurfaceElevated
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import java.io.ByteArrayOutputStream
import java.io.File

@Composable
fun LensScreen(
  permissionManager: PermissionManager,
  onOpenSearchWithQuery: (String) -> Unit,
  onBack: () -> Unit,
  modifier: Modifier = Modifier,
  lensViewModel: LensViewModel = viewModel(),
) {
  BackHandler {
    if (lensViewModel.uiState.value.capturedImagePath != null) {
      lensViewModel.clearCapturedResult()
    } else {
      onBack()
    }
  }

  val context = LocalContext.current
  val lifecycleOwner = LocalLifecycleOwner.current
  val uiState by lensViewModel.uiState.collectAsStateWithLifecycle()

  var hasCameraPermission by remember {
    mutableStateOf(
      ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) ==
        PackageManager.PERMISSION_GRANTED,
    )
  }

  val cameraPermissionLauncher =
    rememberLauncherForActivityResult(
      contract = ActivityResultContracts.RequestPermission(),
    ) { granted ->
      hasCameraPermission = granted
      permissionManager.markRequested(Manifest.permission.CAMERA, context as? Activity)
    }

  val galleryPickerLauncher =
    rememberLauncherForActivityResult(
      contract = ActivityResultContracts.PickVisualMedia(),
    ) { uri ->
      if (uri != null) {
        lensViewModel.analyzeGalleryUri(uri)
      }
    }

  LaunchedEffect(Unit) {
    if (!hasCameraPermission) {
      cameraPermissionLauncher.launch(Manifest.permission.CAMERA)
    }
  }

  var imageCapture by remember { mutableStateOf<ImageCapture?>(null) }

  Box(
    modifier =
      modifier
        .fillMaxSize()
        .background(AmoledBackground)
        .windowInsetsPadding(WindowInsets.statusBars)
        .windowInsetsPadding(WindowInsets.navigationBars)
        .testTag("lens_screen"),
    contentAlignment = Alignment.TopCenter,
  ) {
    Column(
      modifier = Modifier.fillMaxSize().widthIn(max = 600.dp),
    ) {
      // Camera / Captured Image Viewport
      Box(
        modifier = Modifier.weight(if (uiState.capturedImagePath != null) 0.44f else 1f).fillMaxWidth(),
      ) {
        if (uiState.capturedImagePath != null) {
          AsyncImage(
            model = File(uiState.capturedImagePath!!),
            contentDescription = "Captured visual search target",
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize(),
          )
        } else if (hasCameraPermission) {
          CameraXPreviewContainer(
            useFrontCamera = uiState.useFrontCamera,
            flashOn = uiState.isFlashOn,
            lifecycleOwner = lifecycleOwner,
            onImageCaptureReady = { capture -> imageCapture = capture },
            modifier = Modifier.fillMaxSize(),
          )
        } else {
          // Graceful permission denied or robolectric fallback view
          Column(
            modifier =
              Modifier.fillMaxSize()
                .background(SurfaceDark)
                .padding(24.dp),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally,
          ) {
            Box(
              modifier = Modifier.size(64.dp).clip(CircleShape).background(SurfaceElevated),
              contentAlignment = Alignment.Center,
            ) {
              Icon(
                imageVector = Icons.Outlined.CenterFocusStrong,
                contentDescription = null,
                tint = NeonCyan,
                modifier = Modifier.size(30.dp),
              )
            }
            Spacer(modifier = Modifier.height(14.dp))
            Text(
              text = "Camera access enables live visual search",
              style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
              color = TextPrimary,
              textAlign = TextAlign.Center,
            )
            Spacer(modifier = Modifier.height(6.dp))
            Text(
              text = "Grant Camera permission or pick any image from your Gallery to identify, translate, or extract text.",
              style = MaterialTheme.typography.bodySmall,
              color = TextSecondary,
              textAlign = TextAlign.Center,
            )
            Spacer(modifier = Modifier.height(16.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
              Button(
                onClick = { cameraPermissionLauncher.launch(Manifest.permission.CAMERA) },
                colors = ButtonDefaults.buttonColors(containerColor = ElectricBlue),
                modifier = Modifier.testTag("lens_grant_camera_button"),
              ) {
                Text("Allow Camera", color = TextPrimary)
              }
              Button(
                onClick = {
                  galleryPickerLauncher.launch(
                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly),
                  )
                },
                colors = ButtonDefaults.buttonColors(containerColor = SurfaceElevated),
                modifier = Modifier.testTag("lens_pick_gallery_fallback"),
              ) {
                Text("Gallery", color = NeonCyan)
              }
            }
          }
        }

        // Corner Viewfinder Reticle Brackets when camera or captured preview is visible
        if (hasCameraPermission || uiState.capturedImagePath != null) {
          LensReticleOverlay(modifier = Modifier.fillMaxSize().padding(34.dp))
        }

        // Top Overlay Toolbar (Close | Flash & Gallery)
        Row(
          modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.SpaceBetween,
        ) {
          Surface(
            shape = CircleShape,
            color = AmoledBackground.copy(alpha = 0.68f),
            border = BorderStroke(0.8.dp, Color.White.copy(alpha = 0.16f)),
          ) {
            IconButton(
              onClick = {
                if (uiState.capturedImagePath != null) {
                  lensViewModel.clearCapturedResult()
                } else {
                  onBack()
                }
              },
              modifier = Modifier.minimumInteractiveComponentSize().testTag("lens_close_button"),
            ) {
              Icon(
                imageVector = Icons.Rounded.Close,
                contentDescription = if (uiState.capturedImagePath != null) "Retake" else "Close Lens",
                tint = TextPrimary,
              )
            }
          }

          Surface(
            shape = RoundedCornerShape(50),
            color = AmoledBackground.copy(alpha = 0.72f),
            border = BorderStroke(0.8.dp, NeonCyan.copy(alpha = 0.4f)),
          ) {
            Row(
              modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
              verticalAlignment = Alignment.CenterVertically,
            ) {
              Icon(
                imageVector = Icons.Rounded.AutoAwesome,
                contentDescription = null,
                tint = NeonCyan,
                modifier = Modifier.size(15.dp),
              )
              Spacer(modifier = Modifier.width(6.dp))
              Text(
                text = "MOUSOMI Lens",
                style = MaterialTheme.typography.labelLarge,
                color = TextPrimary,
              )
            }
          }

          Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (uiState.capturedImagePath == null && hasCameraPermission) {
              Surface(
                shape = CircleShape,
                color = AmoledBackground.copy(alpha = 0.68f),
                border = BorderStroke(0.8.dp, Color.White.copy(alpha = 0.16f)),
              ) {
                IconButton(
                  onClick = lensViewModel::toggleFlash,
                  modifier = Modifier.size(42.dp).testTag("lens_flash_button"),
                ) {
                  Icon(
                    imageVector = if (uiState.isFlashOn) Icons.Rounded.FlashOn else Icons.Rounded.FlashOff,
                    contentDescription = "Toggle flash",
                    tint = if (uiState.isFlashOn) NeonCyan else TextPrimary,
                    modifier = Modifier.size(20.dp),
                  )
                }
              }
            }
            Surface(
              shape = CircleShape,
              color = AmoledBackground.copy(alpha = 0.68f),
              border = BorderStroke(0.8.dp, Color.White.copy(alpha = 0.16f)),
            ) {
              IconButton(
                onClick = {
                  galleryPickerLauncher.launch(
                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly),
                  )
                },
                modifier = Modifier.size(42.dp).testTag("lens_top_gallery_button"),
              ) {
                Icon(
                  imageVector = Icons.Outlined.PhotoLibrary,
                  contentDescription = "Pick photo from gallery",
                  tint = TextPrimary,
                  modifier = Modifier.size(20.dp),
                )
              }
            }
          }
        }

        // Live Shutter & Mode Controls at bottom of camera preview when not showing results
        if (uiState.capturedImagePath == null) {
          Column(
            modifier = Modifier.align(Alignment.BottomCenter).fillMaxWidth().padding(bottom = 14.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
          ) {
            LensModeSelectorRow(
              selectedMode = uiState.selectedMode,
              onSelectMode = lensViewModel::selectMode,
            )
            Spacer(modifier = Modifier.height(14.dp))
            Row(
              modifier = Modifier.fillMaxWidth().padding(horizontal = 32.dp),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.SpaceBetween,
            ) {
              Surface(
                shape = CircleShape,
                color = SurfaceDark.copy(alpha = 0.86f),
                border = BorderStroke(1.dp, Color.White.copy(alpha = 0.2f)),
                modifier =
                  Modifier.size(48.dp)
                    .clip(CircleShape)
                    .clickable {
                      galleryPickerLauncher.launch(
                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly),
                      )
                    },
              ) {
                Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize()) {
                  Icon(
                    imageVector = Icons.Outlined.PhotoLibrary,
                    contentDescription = "Gallery",
                    tint = TextPrimary,
                    modifier = Modifier.size(22.dp),
                  )
                }
              }

              // Primary Lens Shutter Button
              Surface(
                shape = CircleShape,
                color = Color.White,
                border =
                  BorderStroke(
                    3.dp,
                    Brush.linearGradient(listOf(NeonCyan, ElectricBlue, NeonMagenta)),
                  ),
                modifier =
                  Modifier.size(68.dp)
                    .clip(CircleShape)
                    .clickable(enabled = hasCameraPermission && imageCapture != null) {
                      val capture = imageCapture ?: return@clickable
                      capture.flashMode =
                        if (uiState.isFlashOn) ImageCapture.FLASH_MODE_ON else ImageCapture.FLASH_MODE_OFF
                      capture.takePicture(
                        ContextCompat.getMainExecutor(context),
                        object : ImageCapture.OnImageCapturedCallback() {
                          override fun onCaptureSuccess(image: ImageProxy) {
                            val bytes = imageProxyToRotatedJpeg(image)
                            image.close()
                            if (bytes != null) {
                              lensViewModel.analyzeCapturedJpeg(bytes)
                            }
                          }

                          override fun onError(exception: ImageCaptureException) {
                            // Handled gracefully
                          }
                        },
                      )
                    }
                    .testTag("lens_shutter_button"),
              ) {
                Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize()) {
                  Icon(
                    imageVector = Icons.Rounded.Search,
                    contentDescription = "Capture and Search",
                    tint = AmoledBackground,
                    modifier = Modifier.size(28.dp),
                  )
                }
              }

              Surface(
                shape = CircleShape,
                color = SurfaceDark.copy(alpha = 0.86f),
                border = BorderStroke(1.dp, Color.White.copy(alpha = 0.2f)),
                modifier =
                  Modifier.size(48.dp)
                    .clip(CircleShape)
                    .clickable { lensViewModel.flipCamera() }
                    .testTag("lens_flip_button"),
              ) {
                Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize()) {
                  Icon(
                    imageVector = Icons.Rounded.Cameraswitch,
                    contentDescription = "Switch camera",
                    tint = TextPrimary,
                    modifier = Modifier.size(22.dp),
                  )
                }
              }
            }
          }
        }
      }

      // Bottom Results Panel after capture/gallery selection
      if (uiState.capturedImagePath != null) {
        Surface(
          shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
          color = SurfaceDark,
          border = BorderStroke(1.dp, Brush.horizontalGradient(listOf(NeonCyan.copy(alpha = 0.4f), RoyalViolet.copy(alpha = 0.4f)))),
          modifier = Modifier.weight(0.56f).fillMaxWidth().testTag("lens_results_sheet"),
        ) {
          Column(modifier = Modifier.fillMaxSize()) {
            Spacer(modifier = Modifier.height(10.dp))
            LensModeSelectorRow(
              selectedMode = uiState.selectedMode,
              onSelectMode = lensViewModel::selectMode,
            )
            Spacer(modifier = Modifier.height(8.dp))

            LazyColumn(
              modifier = Modifier.weight(1f).fillMaxWidth(),
              contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
              verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
              if (uiState.isAnalyzing) {
                item {
                  Column {
                    Text(
                      text = "Analyzing visual (${uiState.selectedMode.label})…",
                      style = MaterialTheme.typography.titleSmall,
                      color = NeonCyan,
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    LinearProgressIndicator(
                      modifier = Modifier.fillMaxWidth().height(4.dp).clip(RoundedCornerShape(50)),
                      color = NeonCyan,
                      trackColor = SurfaceElevated,
                    )
                  }
                }
              } else if (uiState.errorMessage != null) {
                item {
                  Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = SurfaceElevated,
                    border = BorderStroke(0.9.dp, GoogleRed.copy(alpha = 0.55f)),
                    modifier = Modifier.fillMaxWidth(),
                  ) {
                    Text(
                      text = uiState.errorMessage!!,
                      style = MaterialTheme.typography.bodyMedium,
                      color = TextSecondary,
                      modifier = Modifier.padding(14.dp),
                    )
                  }
                }
              } else {
                val res = uiState.result
                if (res != null) {
                  item {
                    Surface(
                      shape = RoundedCornerShape(18.dp),
                      color = SurfaceElevated.copy(alpha = 0.90f),
                      border = BorderStroke(0.85.dp, ElectricBlue.copy(alpha = 0.45f)),
                      modifier = Modifier.fillMaxWidth(),
                    ) {
                      Column(modifier = Modifier.padding(14.dp)) {
                        Row(
                          modifier = Modifier.fillMaxWidth(),
                          horizontalArrangement = Arrangement.SpaceBetween,
                          verticalAlignment = Alignment.CenterVertically,
                        ) {
                          Text(
                            text = res.detectedSubjectQuery.ifBlank { "Visual Analysis" },
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                            color = NeonCyan,
                          )
                          Text(
                            text = res.providerUsed,
                            style = MaterialTheme.typography.labelSmall,
                            color = TextSecondary,
                          )
                        }
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                          text = res.answerText,
                          style = MaterialTheme.typography.bodyMedium.copy(lineHeight = 21.sp),
                          color = TextPrimary,
                        )
                        if (res.detectedSubjectQuery.isNotBlank()) {
                          Spacer(modifier = Modifier.height(10.dp))
                          Surface(
                            shape = RoundedCornerShape(50),
                            color = SurfaceDark,
                            border = BorderStroke(0.9.dp, NeonCyan.copy(alpha = 0.55f)),
                            modifier =
                              Modifier.clip(RoundedCornerShape(50))
                                .clickable { onOpenSearchWithQuery(res.detectedSubjectQuery) },
                          ) {
                            Row(
                              modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                              verticalAlignment = Alignment.CenterVertically,
                            ) {
                              Icon(
                                imageVector = Icons.Outlined.TravelExplore,
                                contentDescription = null,
                                tint = NeonCyan,
                                modifier = Modifier.size(16.dp),
                              )
                              Spacer(modifier = Modifier.width(6.dp))
                              Text(
                                text = "Explore in AI Search",
                                style = MaterialTheme.typography.labelMedium,
                                color = NeonCyan,
                              )
                            }
                          }
                        }
                      }
                    }
                  }

                  if (res.citations.isNotEmpty()) {
                    item {
                      Text(
                        text = "Related Web Sources",
                        style = MaterialTheme.typography.titleSmall,
                        color = TextSecondary,
                      )
                    }
                    items(items = res.citations, key = { it.url }) { citation ->
                      DetailedSourceCard(citation = citation)
                    }
                  }
                }
              }
            }
          }
        }
      }
    }
  }
}

@Composable
private fun LensModeSelectorRow(
  selectedMode: LensMode,
  onSelectMode: (LensMode) -> Unit,
) {
  Row(
    modifier = Modifier.fillMaxWidth(),
    horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
  ) {
    LensMode.entries.forEach { mode ->
      val selected = selectedMode == mode
      Surface(
        shape = RoundedCornerShape(50),
        color = if (selected) ElectricBlue.copy(alpha = 0.30f) else AmoledBackground.copy(alpha = 0.72f),
        border = BorderStroke(0.9.dp, if (selected) NeonCyan else Color.White.copy(alpha = 0.22f)),
        modifier =
          Modifier.clip(RoundedCornerShape(50))
            .clickable { onSelectMode(mode) }
            .testTag("lens_mode_${mode.name.lowercase()}"),
      ) {
        Text(
          text = mode.label,
          style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
          color = if (selected) NeonCyan else TextPrimary,
          modifier = Modifier.padding(horizontal = 14.dp, vertical = 7.dp),
        )
      }
    }
  }
}

@Composable
private fun LensReticleOverlay(modifier: Modifier = Modifier) {
  Canvas(modifier = modifier) {
    val len = 28.dp.toPx()
    val strokeW = 3.dp.toPx()
    val w = size.width
    val h = size.height
    val color = Color.White.copy(alpha = 0.85f)

    val corners =
      listOf(
        // Top-left
        Path().apply {
          moveTo(0f, len)
          lineTo(0f, 0f)
          lineTo(len, 0f)
        },
        // Top-right
        Path().apply {
          moveTo(w - len, 0f)
          lineTo(w, 0f)
          lineTo(w, len)
        },
        // Bottom-left
        Path().apply {
          moveTo(0f, h - len)
          lineTo(0f, h)
          lineTo(len, h)
        },
        // Bottom-right
        Path().apply {
          moveTo(w - len, h)
          lineTo(w, h)
          lineTo(w, h - len)
        },
      )
    corners.forEach { path ->
      drawPath(path = path, color = color, style = Stroke(width = strokeW, cap = StrokeCap.Round))
    }
  }
}

@Composable
private fun CameraXPreviewContainer(
  useFrontCamera: Boolean,
  flashOn: Boolean,
  lifecycleOwner: androidx.lifecycle.LifecycleOwner,
  onImageCaptureReady: (ImageCapture) -> Unit,
  modifier: Modifier = Modifier,
) {
  val context = LocalContext.current
  val previewView = remember { PreviewView(context) }

  DisposableEffect(useFrontCamera, lifecycleOwner) {
    val providerFuture = ProcessCameraProvider.getInstance(context)
    var boundProvider: ProcessCameraProvider? = null
    val listener = Runnable {
      runCatching {
        val cameraProvider = providerFuture.get()
        boundProvider = cameraProvider
        val preview =
          Preview.Builder().build().also {
            it.surfaceProvider = previewView.surfaceProvider
          }
        val capture =
          ImageCapture.Builder()
            .setCaptureMode(ImageCapture.CAPTURE_MODE_MINIMIZE_LATENCY)
            .setFlashMode(if (flashOn) ImageCapture.FLASH_MODE_ON else ImageCapture.FLASH_MODE_OFF)
            .build()
        val selector =
          if (useFrontCamera) CameraSelector.DEFAULT_FRONT_CAMERA else CameraSelector.DEFAULT_BACK_CAMERA
        cameraProvider.unbindAll()
        cameraProvider.bindToLifecycle(lifecycleOwner, selector, preview, capture)
        onImageCaptureReady(capture)
      }
    }
    providerFuture.addListener(listener, ContextCompat.getMainExecutor(context))
    onDispose {
      runCatching { boundProvider?.unbindAll() }
    }
  }

  AndroidView(
    factory = { previewView },
    modifier = modifier,
  )
}

private fun imageProxyToRotatedJpeg(image: ImageProxy): ByteArray? {
  return runCatching {
    val buffer = image.planes[0].buffer
    val raw = ByteArray(buffer.remaining())
    buffer.get(raw)
    val rotation = image.imageInfo.rotationDegrees
    if (rotation == 0) {
      AttachmentStorage.downscaleJpegBytes(raw)
    } else {
      val bmp = BitmapFactory.decodeByteArray(raw, 0, raw.size) ?: return@runCatching raw
      val matrix = Matrix().apply { postRotate(rotation.toFloat()) }
      val rotated = Bitmap.createBitmap(bmp, 0, 0, bmp.width, bmp.height, matrix, true)
      if (rotated !== bmp) bmp.recycle()
      AttachmentStorage.compressBitmap(rotated)
    }
  }.getOrNull()
}
