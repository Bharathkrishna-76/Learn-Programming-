package com.example.viewmodel

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import android.webkit.MimeTypeMap
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.AppConfig
import com.example.data.CatalogRepository
import com.example.data.DriveRepository
import com.example.data.StarterSubjects
import com.example.data.StudyDocument
import com.example.data.StudyFolder
import com.example.data.StudySubject
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

enum class UploadInputMode {
    FILE,
    QUICK_NOTE,
}

data class UploadUiState(
    val editingDoc: StudyDocument? = null,
    val inputMode: UploadInputMode = UploadInputMode.FILE,
    val selectedFileUri: Uri? = null,
    val selectedFileName: String = "",
    val selectedFileMimeType: String = "",
    val selectedFileSize: Long = 0L,
    val quickNoteBody: String = "",
    val title: String = "",
    val description: String = "",
    val selectedSubject: StudySubject = StarterSubjects.defaults.first(),
    val creatingNewSubject: Boolean = false,
    val newSubjectName: String = "",
    val newSubjectColorKey: String = "cobalt",
    val selectedFolder: StudyFolder? = null,
    val creatingNewFolder: Boolean = false,
    val newFolderName: String = "",
    val newFolderColorKey: String = "teal",
    val published: Boolean = true,
    val uploading: Boolean = false,
    val progressStep: String = "",
    val progressFraction: Float = 0f,
    val errorMessage: String? = null,
    val completedSuccess: Boolean = false,
)

class UploadViewModel(
    private val catalogRepository: CatalogRepository,
    private val driveRepository: DriveRepository,
) : ViewModel() {

    private val _uiState = MutableStateFlow(UploadUiState())
    val uiState: StateFlow<UploadUiState> = _uiState.asStateFlow()

    fun initForNew(
        preselectedSubject: StudySubject?,
        preselectedFolder: StudyFolder? = null,
    ) {
        val chosenSubject = preselectedSubject ?: StarterSubjects.defaults.first()
        _uiState.value = UploadUiState(
            selectedSubject = chosenSubject,
            selectedFolder = preselectedFolder,
            newFolderColorKey = chosenSubject.colorKey,
        )
    }

    fun initForEdit(
        doc: StudyDocument,
        availableSubjects: List<StudySubject>,
        availableFolders: List<StudyFolder> = emptyList(),
    ) {
        val matchingSubject = availableSubjects.firstOrNull { it.id == doc.subjectId }
            ?: StudySubject(
                id = doc.subjectId,
                name = doc.subjectName,
                slug = StarterSubjects.slugify(doc.subjectName),
                colorKey = "cobalt",
            )
        val matchingFolder = if (doc.folderId.isNotBlank()) {
            availableFolders.firstOrNull { it.id == doc.folderId }
                ?: StudyFolder(
                    id = doc.folderId,
                    subjectId = doc.subjectId,
                    name = doc.folderName.ifBlank { doc.folderId },
                    slug = StarterSubjects.slugify(doc.folderName.ifBlank { doc.folderId }),
                    colorKey = matchingSubject.colorKey,
                )
        } else {
            null
        }
        _uiState.value = UploadUiState(
            editingDoc = doc,
            title = doc.title,
            description = doc.description,
            selectedSubject = matchingSubject,
            selectedFolder = matchingFolder,
            newFolderColorKey = matchingSubject.colorKey,
            published = doc.visibility == AppConfig.VISIBILITY_PUBLISHED,
        )
    }

    fun setInputMode(mode: UploadInputMode) {
        _uiState.update { it.copy(inputMode = mode, errorMessage = null) }
    }

    fun onFilePicked(context: Context, uri: Uri) {
        viewModelScope.launch(Dispatchers.IO) {
            var displayName = "document"
            var sizeBytes = 0L
            context.contentResolver.query(uri, null, null, null, null)?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val nameIdx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    val sizeIdx = cursor.getColumnIndex(OpenableColumns.SIZE)
                    if (nameIdx >= 0) {
                        displayName = cursor.getString(nameIdx).orEmpty().ifBlank { "document" }
                    }
                    if (sizeIdx >= 0 && !cursor.isNull(sizeIdx)) {
                        sizeBytes = cursor.getLong(sizeIdx)
                    }
                }
            }
            val resolverMime = context.contentResolver.getType(uri).orEmpty()
            val extension = displayName.substringAfterLast('.', "").lowercase()
            val inferredMime = resolverMime.ifBlank {
                MimeTypeMap.getSingleton().getMimeTypeFromExtension(extension)
                    ?: inferCodeMimeType(extension)
            }
            val suggestedTitle = displayName
                .substringBeforeLast('.')
                .replace('_', ' ')
                .replace('-', ' ')
                .trim()
                .replaceFirstChar { it.uppercase() }

            _uiState.update { state ->
                state.copy(
                    selectedFileUri = uri,
                    selectedFileName = displayName,
                    selectedFileMimeType = inferredMime,
                    selectedFileSize = sizeBytes,
                    title = state.title.ifBlank { suggestedTitle },
                    errorMessage = null,
                )
            }
        }
    }

    fun updateQuickNoteBody(text: String) {
        _uiState.update { it.copy(quickNoteBody = text, errorMessage = null) }
    }

    fun updateTitle(text: String) {
        _uiState.update { it.copy(title = text.take(140), errorMessage = null) }
    }

    fun updateDescription(text: String) {
        _uiState.update { it.copy(description = text.take(1000), errorMessage = null) }
    }

    fun selectSubject(subject: StudySubject) {
        _uiState.update {
            val clearFolder = if (it.selectedFolder?.subjectId == subject.id) it.selectedFolder else null
            it.copy(
                selectedSubject = subject,
                creatingNewSubject = false,
                selectedFolder = clearFolder,
                newFolderColorKey = subject.colorKey,
                errorMessage = null,
            )
        }
    }

    fun setCreatingNewSubject(creating: Boolean) {
        _uiState.update {
            it.copy(
                creatingNewSubject = creating,
                selectedFolder = if (creating) null else it.selectedFolder,
                errorMessage = null,
            )
        }
    }

    fun updateNewSubjectName(name: String) {
        _uiState.update { it.copy(newSubjectName = name.take(60), errorMessage = null) }
    }

    fun updateNewSubjectColor(colorKey: String) {
        _uiState.update { it.copy(newSubjectColorKey = colorKey) }
    }

    fun selectFolder(folder: StudyFolder?) {
        _uiState.update {
            it.copy(
                selectedFolder = folder,
                creatingNewFolder = false,
                errorMessage = null,
            )
        }
    }

    fun setCreatingNewFolder(creating: Boolean) {
        _uiState.update {
            it.copy(
                creatingNewFolder = creating,
                selectedFolder = if (creating) null else it.selectedFolder,
                errorMessage = null,
            )
        }
    }

    fun updateNewFolderName(name: String) {
        _uiState.update { it.copy(newFolderName = name.take(60), errorMessage = null) }
    }

    fun updateNewFolderColor(colorKey: String) {
        _uiState.update { it.copy(newFolderColorKey = colorKey) }
    }

    fun setPublished(published: Boolean) {
        _uiState.update { it.copy(published = published) }
    }

    fun clearError() {
        _uiState.update { it.copy(errorMessage = null) }
    }

    fun validateBeforeUpload(): String? {
        val state = _uiState.value
        if (state.title.trim().isEmpty()) return "Please enter a title."
        if (state.creatingNewSubject && state.newSubjectName.trim().isEmpty()) {
            return "Please enter a name for the new subject."
        }
        if (state.creatingNewFolder && state.newFolderName.trim().isEmpty()) {
            return "Please enter a name for the new folder card."
        }
        if (state.editingDoc == null) {
            if (state.inputMode == UploadInputMode.FILE) {
                if (state.selectedFileUri == null) return "Please choose a document file to upload."
                if (state.selectedFileSize > AppConfig.MAX_UPLOAD_BYTES) {
                    return "File exceeds the 50 MB upload limit."
                }
            } else {
                if (state.quickNoteBody.trim().isEmpty()) return "Please write some note content first."
            }
        }
        return null
    }

    fun saveMetadataEdit() {
        val state = _uiState.value
        val editing = state.editingDoc ?: return
        val error = validateBeforeUpload()
        if (error != null) {
            _uiState.update { it.copy(errorMessage = error) }
            return
        }

        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    uploading = true,
                    progressStep = "Saving changes…",
                    progressFraction = 0.5f,
                    errorMessage = null,
                )
            }
            try {
                val targetSubject = resolveTargetSubject(state).getOrElse { e ->
                    _uiState.update { it.copy(uploading = false, errorMessage = e.localizedMessage) }
                    return@launch
                }
                val targetFolder = resolveTargetFolder(state, targetSubject).getOrElse { e ->
                    _uiState.update { it.copy(uploading = false, errorMessage = e.localizedMessage) }
                    return@launch
                }
                val result = catalogRepository.updateDocumentMetadata(
                    docId = editing.id,
                    title = state.title,
                    description = state.description,
                    subjectId = targetSubject.id,
                    subjectName = targetSubject.name,
                    folderId = targetFolder?.id.orEmpty(),
                    folderName = targetFolder?.name.orEmpty(),
                    visibility = if (state.published) AppConfig.VISIBILITY_PUBLISHED else AppConfig.VISIBILITY_DRAFT,
                )
                result.onSuccess {
                    _uiState.update {
                        it.copy(uploading = false, progressFraction = 1f, completedSuccess = true)
                    }
                }.onFailure { e ->
                    _uiState.update {
                        it.copy(uploading = false, errorMessage = e.localizedMessage ?: "Failed to update document.")
                    }
                }
            } catch (e: CancellationException) {
                throw e
            }
        }
    }

    fun uploadToDriveAndPublish(context: Context, accessToken: String) {
        val state = _uiState.value
        val validationError = validateBeforeUpload()
        if (validationError != null) {
            _uiState.update { it.copy(errorMessage = validationError) }
            return
        }

        viewModelScope.launch {
            try {
                _uiState.update {
                    it.copy(
                        uploading = true,
                        progressStep = "Reading file…",
                        progressFraction = 0.12f,
                        errorMessage = null,
                    )
                }

                // 1. Resolve raw bytes, file name, MIME type automatically
                val filePayload = prepareUploadPayload(context, state).getOrElse { e ->
                    _uiState.update {
                        it.copy(uploading = false, errorMessage = e.localizedMessage ?: "Could not read file.")
                    }
                    return@launch
                }

                // 2. Find or create CampusVault Materials folder in Google Drive
                _uiState.update {
                    it.copy(
                        progressStep = "Preparing Drive folder…",
                        progressFraction = 0.28f,
                    )
                }
                val folderId = driveRepository.findOrCreateFolder(accessToken).getOrElse { e ->
                    _uiState.update {
                        it.copy(uploading = false, errorMessage = e.localizedMessage ?: "Could not access Google Drive folder.")
                    }
                    return@launch
                }

                // 3. Multipart upload to Google Drive
                _uiState.update {
                    it.copy(
                        progressStep = "Uploading to Google Drive…",
                        progressFraction = 0.56f,
                    )
                }
                val uploadResult = driveRepository.uploadFileMultipart(
                    accessToken = accessToken,
                    folderId = folderId,
                    fileName = filePayload.fileName,
                    mimeType = filePayload.mimeType,
                    bytes = filePayload.bytes,
                ).getOrElse { e ->
                    _uiState.update {
                        it.copy(uploading = false, errorMessage = e.localizedMessage ?: "Drive upload failed.")
                    }
                    return@launch
                }

                // 4. Enable anyone-with-link reader access so students can study in-app
                _uiState.update {
                    it.copy(
                        progressStep = "Enabling student access…",
                        progressFraction = 0.78f,
                    )
                }
                val permResult = driveRepository.setAnyoneReaderPermission(accessToken, uploadResult.fileId)
                if (permResult.isFailure) {
                    _uiState.update {
                        it.copy(
                            uploading = false,
                            errorMessage = permResult.exceptionOrNull()?.localizedMessage
                                ?: "File uploaded, but failed to enable student link sharing.",
                        )
                    }
                    return@launch
                }

                // 5. Ensure subject card exists in Firestore (auto-creates custom subjects)
                _uiState.update {
                    it.copy(
                        progressStep = "Publishing to catalog…",
                        progressFraction = 0.90f,
                    )
                }
                val targetSubject = resolveTargetSubject(state).getOrElse { e ->
                    _uiState.update {
                        it.copy(uploading = false, errorMessage = e.localizedMessage ?: "Could not save subject.")
                    }
                    return@launch
                }

                val targetFolder = resolveTargetFolder(state, targetSubject).getOrElse { e ->
                    _uiState.update {
                        it.copy(uploading = false, errorMessage = e.localizedMessage ?: "Could not save folder card.")
                    }
                    return@launch
                }

                // 6. Save catalog document entry in Firestore
                val doc = StudyDocument(
                    title = state.title.trim(),
                    description = state.description.trim(),
                    subjectId = targetSubject.id,
                    subjectName = targetSubject.name,
                    folderId = targetFolder?.id.orEmpty(),
                    folderName = targetFolder?.name.orEmpty(),
                    fileName = uploadResult.fileName,
                    fileExtension = filePayload.extension,
                    mimeType = uploadResult.mimeType,
                    sizeBytes = uploadResult.sizeBytes,
                    driveFileId = uploadResult.fileId,
                    driveFolderId = uploadResult.folderId,
                    driveDownloadUrl = uploadResult.downloadUrl,
                    driveWebViewLink = uploadResult.webViewLink,
                    visibility = if (state.published) AppConfig.VISIBILITY_PUBLISHED else AppConfig.VISIBILITY_DRAFT,
                )

                val createResult = catalogRepository.createDocumentRecord(doc)
                createResult.onSuccess {
                    _uiState.update {
                        it.copy(
                            uploading = false,
                            progressStep = "Published!",
                            progressFraction = 1f,
                            completedSuccess = true,
                        )
                    }
                }.onFailure { e ->
                    _uiState.update {
                        it.copy(uploading = false, errorMessage = e.localizedMessage ?: "Could not publish to catalog.")
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(uploading = false, errorMessage = e.localizedMessage ?: "Upload failed.")
                }
            }
        }
    }

    private suspend fun resolveTargetSubject(state: UploadUiState): Result<StudySubject> {
        return if (state.creatingNewSubject) {
            catalogRepository.ensureSubjectExists(
                name = state.newSubjectName.trim(),
                colorKey = state.newSubjectColorKey,
                description = "Custom study subject",
                sortOrder = 50L,
            )
        } else {
            catalogRepository.ensureSubjectExists(
                name = state.selectedSubject.name,
                colorKey = state.selectedSubject.colorKey,
                description = state.selectedSubject.description,
                sortOrder = state.selectedSubject.sortOrder,
            )
        }
    }

    private suspend fun resolveTargetFolder(
        state: UploadUiState,
        subject: StudySubject,
    ): Result<StudyFolder?> {
        return when {
            state.creatingNewFolder -> {
                catalogRepository.ensureFolderExists(
                    subjectId = subject.id,
                    name = state.newFolderName.trim(),
                    colorKey = state.newFolderColorKey,
                    sortOrder = 0L,
                ).map { it }
            }
            state.selectedFolder != null && state.selectedFolder.subjectId == subject.id -> {
                Result.success(state.selectedFolder)
            }
            else -> Result.success(null)
        }
    }

    private data class UploadPayload(
        val fileName: String,
        val extension: String,
        val mimeType: String,
        val bytes: ByteArray,
    )

    private suspend fun prepareUploadPayload(
        context: Context,
        state: UploadUiState,
    ): Result<UploadPayload> = withContext(Dispatchers.IO) {
        try {
            if (state.inputMode == UploadInputMode.QUICK_NOTE) {
                val safeBase = StarterSubjects.slugify(state.title).take(60)
                val fileName = "$safeBase.md"
                val bytes = state.quickNoteBody.toByteArray(Charsets.UTF_8)
                Result.success(UploadPayload(fileName, "md", "text/markdown", bytes))
            } else {
                val uri = state.selectedFileUri ?: return@withContext Result.failure(
                    IllegalStateException("No file selected.")
                )
                val bytes = context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
                    ?: return@withContext Result.failure(IllegalStateException("Could not open selected file."))
                if (bytes.size.toLong() > AppConfig.MAX_UPLOAD_BYTES) {
                    return@withContext Result.failure(IllegalArgumentException("File exceeds the 50 MB limit."))
                }
                val fileName = state.selectedFileName.ifBlank { "document" }
                val ext = fileName.substringAfterLast('.', "").lowercase()
                val mime = state.selectedFileMimeType.ifBlank { inferCodeMimeType(ext) }
                Result.success(UploadPayload(fileName, ext, mime, bytes))
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    private fun inferCodeMimeType(ext: String): String = when (ext) {
        "pdf" -> "application/pdf"
        "py" -> "text/x-python"
        "java" -> "text/x-java-source"
        "kt", "kts" -> "text/plain"
        "js", "jsx", "ts", "tsx" -> "application/javascript"
        "json" -> "application/json"
        "xml" -> "application/xml"
        "html", "htm" -> "text/html"
        "css", "scss" -> "text/css"
        "sql" -> "application/sql"
        "md", "markdown" -> "text/markdown"
        "txt", "log", "c", "h", "cpp", "cc", "hpp", "cs", "go", "rs", "rb", "php", "swift", "sh", "yaml", "yml", "csv" -> "text/plain"
        else -> "application/octet-stream"
    }
}
