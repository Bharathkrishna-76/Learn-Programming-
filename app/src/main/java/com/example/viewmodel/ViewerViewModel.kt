package com.example.viewmodel

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.DriveRepository
import com.example.data.StudyDocument
import com.example.data.ViewerKind
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

sealed interface ViewerContentState {
    data object Loading : ViewerContentState
    data class PdfReady(val file: File) : ViewerContentState
    data class CodeReady(val file: File, val content: String, val language: String) : ViewerContentState
    data class NotesReady(val file: File, val content: String) : ViewerContentState
    data class ExternalReady(val file: File?, val reason: String) : ViewerContentState
    data class Error(val message: String) : ViewerContentState
}

class ViewerViewModel(
    private val driveRepository: DriveRepository,
) : ViewModel() {

    private val _state = MutableStateFlow<ViewerContentState>(ViewerContentState.Loading)
    val state: StateFlow<ViewerContentState> = _state.asStateFlow()

    fun loadDocument(
        context: Context,
        document: StudyDocument,
        forceRefresh: Boolean = false,
    ) {
        val kind = document.detectViewerKind()
        if (kind == ViewerKind.EXTERNAL) {
            _state.value = ViewerContentState.ExternalReady(
                file = null,
                reason = "This file opens best in Google Drive or a compatible viewer app.",
            )
            return
        }

        viewModelScope.launch {
            _state.value = ViewerContentState.Loading
            try {
                val file = driveRepository.downloadToCache(
                    context = context,
                    document = document,
                    forceRefresh = forceRefresh,
                ).getOrElse { e ->
                    _state.value = ViewerContentState.Error(
                        e.localizedMessage ?: "Could not load this document from Google Drive."
                    )
                    return@launch
                }

                when (kind) {
                    ViewerKind.PDF -> {
                        _state.value = ViewerContentState.PdfReady(file)
                    }
                    ViewerKind.CODE -> {
                        val text = readTextSafely(file)
                        if (text == null) {
                            _state.value = ViewerContentState.ExternalReady(
                                file = file,
                                reason = "This file is too large for inline viewing. Open it externally to read.",
                            )
                        } else {
                            _state.value = ViewerContentState.CodeReady(
                                file = file,
                                content = text,
                                language = document.fileExtension.lowercase().ifBlank { "txt" },
                            )
                        }
                    }
                    ViewerKind.NOTES -> {
                        val text = readTextSafely(file)
                        if (text == null) {
                            _state.value = ViewerContentState.ExternalReady(
                                file = file,
                                reason = "This note is too large for inline viewing. Open it externally to read.",
                            )
                        } else {
                            _state.value = ViewerContentState.NotesReady(file = file, content = text)
                        }
                    }
                    ViewerKind.EXTERNAL -> {
                        _state.value = ViewerContentState.ExternalReady(
                            file = file,
                            reason = "Open this file in Google Drive or an external app.",
                        )
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _state.value = ViewerContentState.Error(
                    e.localizedMessage ?: "Failed to open document."
                )
            }
        }
    }

    private suspend fun readTextSafely(file: File): String? = withContext(Dispatchers.IO) {
        if (file.length() > 2_000_000L) return@withContext null
        try {
            file.readText(Charsets.UTF_8)
        } catch (_: Exception) {
            null
        }
    }
}
