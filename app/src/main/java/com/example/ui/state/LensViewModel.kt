package com.example.ui.state

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.model.LensMode
import com.example.data.repository.AssistantRepository
import com.example.data.repository.LensAnalysisResult
import java.io.File
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class LensUiState(
  val selectedMode: LensMode = LensMode.SEARCH,
  val isAnalyzing: Boolean = false,
  val capturedImagePath: String? = null,
  val result: LensAnalysisResult? = null,
  val errorMessage: String? = null,
  val isFlashOn: Boolean = false,
  val useFrontCamera: Boolean = false,
)

class LensViewModel(application: Application) : AndroidViewModel(application) {
  private val repository = AssistantRepository.getInstance(application)
  private var analysisJob: Job? = null

  private val _uiState = MutableStateFlow(LensUiState())
  val uiState: StateFlow<LensUiState> = _uiState.asStateFlow()

  fun selectMode(mode: LensMode) {
    _uiState.update { it.copy(selectedMode = mode) }
    val path = _uiState.value.capturedImagePath
    if (path != null && !_uiState.value.isAnalyzing) {
      val file = File(path)
      if (file.exists()) {
        analyzeBytes(file.readBytes(), path)
      }
    }
  }

  fun toggleFlash() {
    _uiState.update { it.copy(isFlashOn = !it.isFlashOn) }
  }

  fun flipCamera() {
    _uiState.update { it.copy(useFrontCamera = !it.useFrontCamera) }
  }

  fun analyzeCapturedJpeg(jpegBytes: ByteArray) {
    viewModelScope.launch {
      val saved = repository.attachmentStorage.saveJpegBytes(jpegBytes, prefix = "lens")
      if (saved == null) {
        _uiState.update { it.copy(errorMessage = "Could not process captured image.") }
        return@launch
      }
      val bytes = repository.attachmentStorage.readAttachmentBytes(saved) ?: jpegBytes
      analyzeBytes(bytes, saved.localFilePath)
    }
  }

  fun analyzeGalleryUri(uri: Uri) {
    viewModelScope.launch {
      val imported = repository.attachmentStorage.importUri(uri)
      if (imported == null) {
        _uiState.update { it.copy(errorMessage = "Could not read selected image.") }
        return@launch
      }
      val bytes = repository.attachmentStorage.readAttachmentBytes(imported)
      if (bytes == null) {
        _uiState.update { it.copy(errorMessage = "Selected image is too large or unreadable.") }
        return@launch
      }
      analyzeBytes(bytes, imported.localFilePath)
    }
  }

  fun clearCapturedResult() {
    analysisJob?.cancel()
    _uiState.update {
      it.copy(
        isAnalyzing = false,
        capturedImagePath = null,
        result = null,
        errorMessage = null,
      )
    }
  }

  private fun analyzeBytes(jpegBytes: ByteArray, localPath: String) {
    analysisJob?.cancel()
    analysisJob =
      viewModelScope.launch {
        _uiState.update {
          it.copy(
            isAnalyzing = true,
            capturedImagePath = localPath,
            result = null,
            errorMessage = null,
          )
        }
        val mode = _uiState.value.selectedMode
        val analysis = repository.analyzeVisualWithLens(jpegBytes, mode)
        _uiState.update {
          it.copy(
            isAnalyzing = false,
            result = if (analysis.errorMessage == null) analysis else null,
            errorMessage = analysis.errorMessage,
          )
        }
      }
  }
}
