package com.example.ui.state

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.model.SearchResearchBundle
import com.example.data.remote.SearchCategory
import com.example.data.repository.AssistantRepository
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class SearchUiState(
  val queryInput: String = "",
  val activeQuery: String = "",
  val selectedCategory: SearchCategory = SearchCategory.AI_MODE,
  val isLoading: Boolean = false,
  val resultBundle: SearchResearchBundle? = null,
)

class SearchViewModel(application: Application) : AndroidViewModel(application) {
  private val repository = AssistantRepository.getInstance(application)
  private var searchJob: Job? = null

  private val _uiState = MutableStateFlow(SearchUiState())
  val uiState: StateFlow<SearchUiState> = _uiState.asStateFlow()

  fun updateQueryInput(value: String) {
    _uiState.update { it.copy(queryInput = value) }
  }

  fun selectCategory(category: SearchCategory) {
    val active = _uiState.value.activeQuery.ifBlank { _uiState.value.queryInput.trim() }
    _uiState.update { it.copy(selectedCategory = category) }
    if (active.isNotBlank()) {
      executeSearch(active, category)
    }
  }

  fun executeSearch(
    query: String = _uiState.value.queryInput,
    category: SearchCategory = _uiState.value.selectedCategory,
  ) {
    val trimmed = query.trim()
    if (trimmed.isEmpty()) return

    searchJob?.cancel()
    searchJob =
      viewModelScope.launch {
        _uiState.update {
          it.copy(
            queryInput = trimmed,
            activeQuery = trimmed,
            selectedCategory = category,
            isLoading = true,
          )
        }
        val bundle = repository.runSearchResearch(trimmed, category)
        _uiState.update {
          it.copy(
            isLoading = false,
            resultBundle = bundle,
          )
        }
      }
  }
}
