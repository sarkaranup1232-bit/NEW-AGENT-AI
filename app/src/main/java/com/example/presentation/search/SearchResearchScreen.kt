package com.example.presentation.search

import android.Manifest
import android.app.Activity
import android.content.pm.PackageManager
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.outlined.CenterFocusStrong
import androidx.compose.material.icons.outlined.TravelExplore
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.HorizontalDivider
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.data.remote.SearchCategory
import com.example.presentation.components.CompactSourceCard
import com.example.presentation.components.DetailedSourceCard
import com.example.presentation.components.StackedFaviconsHeader
import com.example.security.PermissionManager
import com.example.services.audio.VoiceInputHelper
import com.example.ui.components.MousomiSparkleLogo
import com.example.ui.state.SearchViewModel
import com.example.ui.theme.AmoledBackground
import com.example.ui.theme.DividerSubtle
import com.example.ui.theme.ElectricBlue
import com.example.ui.theme.NeonCyan
import com.example.ui.theme.NeonMagenta
import com.example.ui.theme.RoyalViolet
import com.example.ui.theme.SurfaceDark
import com.example.ui.theme.SurfaceElevated
import com.example.ui.theme.SurfaceInput
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary

@Composable
fun SearchResearchScreen(
  initialQuery: String,
  permissionManager: PermissionManager,
  onOpenLens: () -> Unit,
  onBack: () -> Unit,
  modifier: Modifier = Modifier,
  searchViewModel: SearchViewModel = viewModel(),
) {
  BackHandler(onBack = onBack)

  val context = LocalContext.current
  val uiState by searchViewModel.uiState.collectAsStateWithLifecycle()
  var isMicListening by remember { mutableStateOf(false) }
  var voiceNotice by remember { mutableStateOf<String?>(null) }

  LaunchedEffect(initialQuery) {
    if (initialQuery.isNotBlank() && uiState.activeQuery.isBlank()) {
      searchViewModel.executeSearch(initialQuery)
    }
  }

  val voiceHelper =
    remember(context) {
      VoiceInputHelper(
        context = context,
        onReadyForSpeech = { isMicListening = true },
        onPartialResult = { partial -> searchViewModel.updateQueryInput(partial) },
        onFinalResult = { text ->
          isMicListening = false
          searchViewModel.executeSearch(text)
        },
        onError = { err ->
          isMicListening = false
          voiceNotice = err
        },
      )
    }

  DisposableEffect(voiceHelper) {
    onDispose { voiceHelper.stop() }
  }

  val micPermissionLauncher =
    rememberLauncherForActivityResult(
      contract = ActivityResultContracts.RequestPermission(),
    ) { granted ->
      permissionManager.markRequested(Manifest.permission.RECORD_AUDIO, context as? Activity)
      if (granted) {
        voiceHelper.startListening()
      } else {
        voiceNotice = "Microphone permission required for voice search"
      }
    }

  Box(
    modifier =
      modifier
        .fillMaxSize()
        .background(AmoledBackground)
        .windowInsetsPadding(WindowInsets.statusBars)
        .windowInsetsPadding(WindowInsets.navigationBars)
        .imePadding()
        .testTag("search_research_screen"),
    contentAlignment = Alignment.TopCenter,
  ) {
    Column(
      modifier = Modifier.fillMaxSize().widthIn(max = 600.dp),
    ) {
      // Top Header
      Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        IconButton(
          onClick = onBack,
          modifier = Modifier.minimumInteractiveComponentSize().testTag("search_back_button"),
        ) {
          Icon(
            imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
            contentDescription = "Back",
            tint = TextPrimary,
          )
        }
        MousomiSparkleLogo(breatheScale = 1f, orbitPhase = 0f, modifier = Modifier.size(26.dp))
        Spacer(modifier = Modifier.width(8.dp))
        Column(modifier = Modifier.weight(1f)) {
          Text(
            text = "AI Web Search",
            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
            color = TextPrimary,
          )
          Text(
            text = "Live citations, summaries & media links",
            style = MaterialTheme.typography.labelSmall,
            color = TextSecondary,
          )
        }
      }

      // Category filter tabs (AI Mode, Web, Images, Videos, Apps)
      LazyRow(
        modifier = Modifier.fillMaxWidth(),
        contentPadding = PaddingValues(horizontal = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        items(SearchCategory.entries) { category ->
          val selected = uiState.selectedCategory == category
          Surface(
            shape = RoundedCornerShape(50),
            color = if (selected) ElectricBlue.copy(alpha = 0.22f) else SurfaceDark,
            border =
              BorderStroke(
                0.9.dp,
                if (selected) NeonCyan else Color.White.copy(alpha = 0.12f),
              ),
            modifier =
              Modifier.clip(RoundedCornerShape(50))
                .clickable { searchViewModel.selectCategory(category) }
                .testTag("search_tab_${category.name.lowercase()}"),
          ) {
            Text(
              text = category.label,
              style =
                MaterialTheme.typography.labelLarge.copy(
                  fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                ),
              color = if (selected) NeonCyan else TextSecondary,
              modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
            )
          }
        }
      }

      Spacer(modifier = Modifier.height(8.dp))
      HorizontalDivider(color = DividerSubtle)

      // Results Content Area
      LazyColumn(
        modifier = Modifier.weight(1f).fillMaxWidth(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
      ) {
        if (uiState.activeQuery.isNotBlank()) {
          item {
            Text(
              text = uiState.activeQuery,
              style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.SemiBold),
              color = TextPrimary,
              modifier = Modifier.testTag("search_active_query_title"),
            )
          }
        }

        if (uiState.isLoading) {
          item {
            Surface(
              shape = RoundedCornerShape(18.dp),
              color = SurfaceDark,
              border = BorderStroke(0.85.dp, ElectricBlue.copy(alpha = 0.4f)),
              modifier = Modifier.fillMaxWidth().testTag("search_loading_card"),
            ) {
              Column(modifier = Modifier.padding(16.dp)) {
                Text(
                  text = "Searching live web sources…",
                  style = MaterialTheme.typography.titleSmall,
                  color = NeonCyan,
                )
                Spacer(modifier = Modifier.height(10.dp))
                LinearProgressIndicator(
                  modifier = Modifier.fillMaxWidth().height(4.dp).clip(RoundedCornerShape(50)),
                  color = NeonCyan,
                  trackColor = SurfaceElevated,
                )
              }
            }
          }
        } else {
          val bundle = uiState.resultBundle
          if (bundle == null) {
            item {
              SearchEmptyStateCard(
                onSuggestionClick = { suggestion -> searchViewModel.executeSearch(suggestion) },
              )
            }
          } else {
            if (bundle.citations.isNotEmpty()) {
              item {
                val siteCount = bundle.citations.distinctBy { it.domain }.size
                StackedFaviconsHeader(
                  citations = bundle.citations,
                  labelText = "$siteCount sites (${bundle.citations.size} results)",
                  modifier = Modifier.testTag("search_sites_header"),
                )
              }

              item {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                  items(items = bundle.citations.take(6), key = { "top_${it.url}" }) { item ->
                    CompactSourceCard(citation = item)
                  }
                }
              }
            }

            if (bundle.aiSummary.isNotBlank()) {
              item {
                Surface(
                  shape = RoundedCornerShape(20.dp),
                  color = SurfaceDark.copy(alpha = 0.94f),
                  border =
                    BorderStroke(
                      0.95.dp,
                      Brush.horizontalGradient(
                        listOf(ElectricBlue.copy(alpha = 0.55f), NeonMagenta.copy(alpha = 0.45f)),
                      ),
                    ),
                  modifier = Modifier.fillMaxWidth().testTag("search_ai_summary_card"),
                ) {
                  Column(modifier = Modifier.padding(16.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                      Icon(
                        imageVector = Icons.Rounded.AutoAwesome,
                        contentDescription = null,
                        tint = NeonCyan,
                        modifier = Modifier.size(18.dp),
                      )
                      Spacer(modifier = Modifier.width(7.dp))
                      Text(
                        text = "AI Summary",
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                        color = NeonCyan,
                      )
                      bundle.providerUsed?.let { provider ->
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                          text = "• $provider",
                          style = MaterialTheme.typography.labelSmall,
                          color = TextMuted,
                        )
                      }
                    }
                    Spacer(modifier = Modifier.height(10.dp))
                    Text(
                      text = bundle.aiSummary,
                      style = MaterialTheme.typography.bodyLarge.copy(fontSize = 15.sp, lineHeight = 22.sp),
                      color = TextPrimary,
                    )
                  }
                }
              }
            }

            if (bundle.citations.isNotEmpty()) {
              item {
                Text(
                  text = "Verified Sources",
                  style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                  color = TextSecondary,
                )
              }
              items(items = bundle.citations, key = { "detail_${it.url}" }) { citation ->
                DetailedSourceCard(citation = citation)
              }
            }

            if (bundle.errorMessage != null) {
              item {
                Surface(
                  shape = RoundedCornerShape(18.dp),
                  color = SurfaceElevated,
                  border = BorderStroke(0.9.dp, RoyalViolet.copy(alpha = 0.5f)),
                  modifier = Modifier.fillMaxWidth().testTag("search_error_card"),
                ) {
                  Column(
                    modifier = Modifier.padding(16.dp),
                    horizontalAlignment = Alignment.Start,
                  ) {
                    Text(
                      text = bundle.errorMessage,
                      style = MaterialTheme.typography.bodyMedium,
                      color = TextSecondary,
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    Surface(
                      shape = RoundedCornerShape(50),
                      color = SurfaceDark,
                      border = BorderStroke(0.9.dp, NeonCyan.copy(alpha = 0.6f)),
                      modifier =
                        Modifier.clip(RoundedCornerShape(50))
                          .clickable { searchViewModel.executeSearch() },
                    ) {
                      Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                      ) {
                        Icon(
                          imageVector = Icons.Rounded.Refresh,
                          contentDescription = null,
                          tint = NeonCyan,
                          modifier = Modifier.size(16.dp),
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Retry", style = MaterialTheme.typography.labelLarge, color = NeonCyan)
                      }
                    }
                  }
                }
              }
            }
          }
        }
      }

      voiceNotice?.let { msg ->
        Text(
          text = msg,
          style = MaterialTheme.typography.labelMedium,
          color = NeonCyan,
          modifier = Modifier.padding(horizontal = 18.dp, vertical = 4.dp),
        )
      }

      // Bottom "Ask anything" search pill (Mic + Visual Lens + Send)
      Row(
        modifier =
          Modifier.fillMaxWidth()
            .padding(horizontal = 14.dp, vertical = 8.dp)
            .height(54.dp)
            .clip(RoundedCornerShape(50))
            .background(SurfaceInput)
            .border(
              width = 1.dp,
              brush = Brush.horizontalGradient(listOf(NeonCyan.copy(alpha = 0.55f), RoyalViolet.copy(alpha = 0.55f))),
              shape = RoundedCornerShape(50),
            )
            .padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
          if (uiState.queryInput.isEmpty()) {
            Text(
              text = "Ask anything",
              style = MaterialTheme.typography.bodyLarge.copy(fontSize = 15.sp),
              color = TextMuted,
            )
          }
          BasicTextField(
            value = uiState.queryInput,
            onValueChange = searchViewModel::updateQueryInput,
            singleLine = true,
            textStyle = MaterialTheme.typography.bodyLarge.copy(fontSize = 15.sp, color = TextPrimary),
            cursorBrush = SolidColor(NeonCyan),
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
            keyboardActions = KeyboardActions(onSearch = { searchViewModel.executeSearch() }),
            modifier = Modifier.fillMaxWidth().testTag("search_query_input"),
          )
        }

        if (uiState.queryInput.isNotBlank()) {
          IconButton(
            onClick = { searchViewModel.executeSearch() },
            modifier = Modifier.size(38.dp).testTag("search_submit_button"),
          ) {
            Icon(
              imageVector = Icons.AutoMirrored.Rounded.Send,
              contentDescription = "Run Search",
              tint = NeonCyan,
              modifier = Modifier.size(19.dp),
            )
          }
        }

        IconButton(
          onClick = {
            if (isMicListening) {
              voiceHelper.stop()
              isMicListening = false
            } else {
              val granted =
                ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) ==
                  PackageManager.PERMISSION_GRANTED
              if (granted) {
                voiceHelper.startListening()
              } else {
                micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
              }
            }
          },
          modifier = Modifier.size(38.dp).testTag("search_mic_button"),
        ) {
          Icon(
            imageVector = Icons.Rounded.Mic,
            contentDescription = "Voice search",
            tint = if (isMicListening) NeonCyan else TextSecondary,
            modifier = Modifier.size(20.dp),
          )
        }

        IconButton(
          onClick = onOpenLens,
          modifier = Modifier.size(38.dp).testTag("search_lens_button"),
        ) {
          Icon(
            imageVector = Icons.Outlined.CenterFocusStrong,
            contentDescription = "Open Visual Lens",
            tint = TextSecondary,
            modifier = Modifier.size(20.dp),
          )
        }
      }
    }
  }
}

@Composable
private fun SearchEmptyStateCard(
  onSuggestionClick: (String) -> Unit,
) {
  Surface(
    shape = RoundedCornerShape(22.dp),
    color = SurfaceDark.copy(alpha = 0.92f),
    border =
      BorderStroke(
        0.9.dp,
        Brush.linearGradient(listOf(ElectricBlue.copy(alpha = 0.45f), RoyalViolet.copy(alpha = 0.45f))),
      ),
    modifier = Modifier.fillMaxWidth().testTag("search_empty_card"),
  ) {
    Column(
      modifier = Modifier.fillMaxWidth().padding(20.dp),
      horizontalAlignment = Alignment.CenterHorizontally,
    ) {
      Box(
        modifier =
          Modifier.size(50.dp)
            .clip(CircleShape)
            .background(SurfaceElevated),
        contentAlignment = Alignment.Center,
      ) {
        Icon(
          imageVector = Icons.Outlined.TravelExplore,
          contentDescription = null,
          tint = NeonCyan,
          modifier = Modifier.size(25.dp),
        )
      }
      Spacer(modifier = Modifier.height(12.dp))
      Text(
        text = "Search live sources with AI Mode",
        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
        color = TextPrimary,
        textAlign = TextAlign.Center,
      )
      Spacer(modifier = Modifier.height(6.dp))
      Text(
        text = "Queries retrieve real web citations, site favicons, summaries, YouTube videos, and Play Store app links.",
        style = MaterialTheme.typography.bodySmall,
        color = TextSecondary,
        textAlign = TextAlign.Center,
      )
      Spacer(modifier = Modifier.height(16.dp))

      val starterQueries =
        listOf(
          "How do migrating birds navigate?",
          "James Webb Space Telescope discoveries",
          "Kotlin Jetpack Compose best practices",
        )
      Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        starterQueries.forEach { q ->
          Surface(
            shape = RoundedCornerShape(14.dp),
            color = SurfaceElevated.copy(alpha = 0.85f),
            border = BorderStroke(0.75.dp, Color.White.copy(alpha = 0.09f)),
            modifier =
              Modifier.fillMaxWidth()
                .clip(RoundedCornerShape(14.dp))
                .clickable { onSuggestionClick(q) },
          ) {
            Text(
              text = q,
              style = MaterialTheme.typography.bodyMedium,
              color = TextPrimary,
              modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
            )
          }
        }
      }
    }
  }
}
