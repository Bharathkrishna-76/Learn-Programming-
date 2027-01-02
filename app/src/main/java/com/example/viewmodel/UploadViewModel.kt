package com.example.viewmodel

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import android.webkit.MimeTypeMap
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.AppConfig
import com.example.data.CatalogRepository
import com.example.data.DocumentOrdering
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

data class PendingUploadFile(
    val uri: Uri,
    val originalFileName: String,
    val customTitle: String,
    val mimeType: String,
    val sizeBytes: Long,
    val useDefaultName: Boolean = true,
) {
    val defaultTitle: String
        get() = originalFileName
            .substringBeforeLast('.')
            .replace('_', ' ')
            .replace('-', ' ')
            .trim()
            .ifBlank { originalFileName }
            .replaceFirstChar { it.uppercase() }

    val effectiveTitle: String
        get() = if (useDefaultName || customTitle.trim().isEmpty()) {
            defaultTitle
        } else {
            customTitle.trim().take(140)
        }

    val effectiveFileName: String
        get() {
            if (useDefaultName || customTitle.trim().isEmpty()) return originalFileName
            val ext = originalFileName.substringAfterLast('.', "")
            val sanitized = customTitle.trim()
                .replace(Regex("[\\\\/:*?\"<>|]"), "_")
                .take(150)
                .ifBlank { return originalFileName }
            return if (ext.isNotBlank() && !sanitized.endsWith(".$ext", ignoreCase = true)) {
                "$sanitized.$ext"
            } else {
                sanitized
            }
        }
}

data class UploadUiState(
    val editingDoc: StudyDocument? = null,
    val inputMode: UploadInputMode = UploadInputMode.FILE,
    val selectedFileUri: Uri? = null,
    val selectedFileName: String = "",
    val selectedFileMimeType: String = "",
    val selectedFileSize: Long = 0L,
    val selectedFiles: List<PendingUploadFile> = emptyList(),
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
    val completedCount: Int = 0,
    val completedSummary: String = "",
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
        onFilesPicked(context, listOf(uri))
    }

    fun onFilesPicked(context: Context, uris: List<Uri>) {
        if (uris.isEmpty()) return
        viewModelScope.launch(Dispatchers.IO) {
            val resolved = DocumentOrdering.sortBySerialLabel(
                uris.map { uri -> resolvePendingFile(context, uri) }
            ) { pending -> pending.effectiveTitle.ifBlank { pending.originalFileName } }
            _uiState.update { state ->
                val existingByUri = state.selectedFiles.associateBy { it.uri.toString() }
                val merged = state.selectedFiles.toMutableList()
                resolved.forEach { pending ->
                    if (!existingByUri.containsKey(pending.uri.toString())) {
                        merged.add(pending)
                    }
                }
                val first = merged.firstOrNull()
                val syncedTitle = when {
                    merged.size == 1 && first != null -> first.effectiveTitle
                    merged.size > 1 -> state.title
                    else -> state.title
                }
                state.copy(
                    selectedFiles = merged,
                    selectedFileUri = first?.uri,
                    selectedFileName = first?.originalFileName.orEmpty(),
                    selectedFileMimeType = first?.mimeType.orEmpty(),
                    selectedFileSize = first?.sizeBytes ?: 0L,
                    title = if (state.title.isBlank() && first != null) first.defaultTitle else syncedTitle,
                    errorMessage = null,
                )
            }
        }
    }

    fun removeSelectedFile(uri: Uri) {
        _uiState.update { state ->
            val updated = state.selectedFiles.filterNot { it.uri == uri }
            val first = updated.firstOrNull()
            state.copy(
                selectedFiles = updated,
                selectedFileUri = first?.uri,
                selectedFileName = first?.originalFileName.orEmpty(),
                selectedFileMimeType = first?.mimeType.orEmpty(),
                selectedFileSize = first?.sizeBytes ?: 0L,
                title = when {
                    updated.size == 1 && first != null -> first.effectiveTitle
                    updated.isEmpty() -> ""
                    else -> state.title
                },
                errorMessage = null,
            )
        }
    }

    fun clearSelectedFiles() {
        _uiState.update { state ->
            state.copy(
                selectedFiles = emptyList(),
                selectedFileUri = null,
                selectedFileName = "",
                selectedFileMimeType = "",
                selectedFileSize = 0L,
                errorMessage = null,
            )
        }
    }

    fun updateFileTitle(uri: Uri, newTitle: String) {
        val clipped = newTitle.take(140)
        _uiState.update { state ->
            val updated = state.selectedFiles.map { item ->
                if (item.uri == uri) {
                    item.copy(customTitle = clipped, useDefaultName = false)
                } else {
                    item
                }
            }
            val singleTitle = if (updated.size == 1) clipped else state.title
            state.copy(selectedFiles = updated, title = singleTitle, errorMessage = null)
        }
    }

    fun toggleFileUseDefaultName(uri: Uri, useDefault: Boolean) {
        _uiState.update { state ->
            val updated = state.selectedFiles.map { item ->
                if (item.uri == uri) {
                    item.copy(
                        useDefaultName = useDefault,
                        customTitle = if (useDefault) item.defaultTitle else item.customTitle.ifBlank { item.defaultTitle },
                    )
                } else {
                    item
                }
            }
            val singleTitle = if (updated.size == 1) updated.first().effectiveTitle else state.title
            state.copy(selectedFiles = updated, title = singleTitle, errorMessage = null)
        }
    }

    private fun resolvePendingFile(context: Context, uri: Uri): PendingUploadFile {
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
        val defaultTitle = displayName
            .substringBeforeLast('.')
            .replace('_', ' ')
            .replace('-', ' ')
            .trim()
            .ifBlank { displayName }
            .replaceFirstChar { it.uppercase() }

        return PendingUploadFile(
            uri = uri,
            originalFileName = displayName,
            customTitle = defaultTitle,
            mimeType = inferredMime,
            sizeBytes = sizeBytes,
            useDefaultName = true,
        )
    }

    fun updateQuickNoteBody(text: String) {
        _uiState.update { it.copy(quickNoteBody = text, errorMessage = null) }
    }

    fun updateTitle(text: String) {
        val clipped = text.take(140)
        _uiState.update { state ->
            val updatedFiles = if (state.selectedFiles.size == 1) {
                state.selectedFiles.map { it.copy(customTitle = clipped, useDefaultName = false) }
            } else {
                state.selectedFiles
            }
            state.copy(title = clipped, selectedFiles = updatedFiles, errorMessage = null)
        }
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
        if (state.creatingNewSubject && state.newSubjectName.trim().isEmpty()) {
            return "Please enter a name for the new subject."
        }
        if (state.creatingNewFolder && state.newFolderName.trim().isEmpty()) {
            return "Please enter a name for the new folder card."
        }
        if (state.editingDoc != null) {
            if (state.title.trim().isEmpty()) return "Please enter a title."
            return null
        }
        if (state.inputMode == UploadInputMode.FILE) {
            val files = state.selectedFiles
            if (files.isEmpty()) return "Please choose at least one document file to upload."
            files.forEach { file ->
                if (file.sizeBytes > AppConfig.MAX_UPLOAD_BYTES) {
                    return "\"${file.originalFileName}\" exceeds the 50 MB upload limit."
                }
                if (!file.useDefaultName && file.customTitle.trim().isEmpty()) {
                    return "Enter a name for \"${file.originalFileName}\" or switch back to Default."
                }
            }
        } else {
            if (state.title.trim().isEmpty()) return "Please enter a title."
            if (state.quickNoteBody.trim().isEmpty()) return "Please write some note content first."
        }
        return null
    }

    fun saveMetadataEdit(driveAccessToken: String? = null) {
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
                    progressFraction = 0.35f,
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

                val targetFolderId = targetFolder?.id.orEmpty()
                val targetFolderName = targetFolder?.name.orEmpty()
                val locationChanged = editing.subjectId != targetSubject.id || editing.folderId != targetFolderId
                val titleChanged = editing.title.trim() != state.title.trim()

                val syncedFileName = if (titleChanged && editing.fileName.isNotBlank()) {
                    buildRenamedFileName(editing.fileName, state.title.trim())
                } else {
                    editing.fileName
                }

                var updatedDriveFolderId: String? = null
                var driveSyncNote = ""
                if (!driveAccessToken.isNullOrBlank() && editing.driveFileId.isNotBlank() && (locationChanged || titleChanged)) {
                    _uiState.update {
                        it.copy(progressStep = "Syncing with Google Drive…", progressFraction = 0.68f)
                    }
                    if (locationChanged) {
                        val destFolderRes = driveRepository.resolveDriveDirectory(
                            accessToken = driveAccessToken,
                            subjectName = targetSubject.name,
                            folderName = targetFolderName,
                        )
                        destFolderRes.onSuccess { newDriveFolderId ->
                            val moveRes = driveRepository.moveFile(
                                accessToken = driveAccessToken,
                                fileId = editing.driveFileId,
                                newParentFolderId = newDriveFolderId,
                                newName = if (titleChanged) syncedFileName else null,
                            )
                            if (moveRes.isSuccess) {
                                updatedDriveFolderId = newDriveFolderId
                            } else {
                                driveSyncNote = " (Drive sync skipped)"
                            }
                        }.onFailure {
                            driveSyncNote = " (Drive sync skipped)"
                        }
                    } else if (titleChanged) {
                        val renameRes = driveRepository.renameFile(
                            accessToken = driveAccessToken,
                            fileId = editing.driveFileId,
                            newName = syncedFileName,
                        )
                        if (renameRes.isFailure) {
                            driveSyncNote = " (Drive rename skipped)"
                        }
                    }
                }

                val result = catalogRepository.updateDocumentMetadata(
                    docId = editing.id,
                    title = state.title,
                    description = state.description,
                    subjectId = targetSubject.id,
                    subjectName = targetSubject.name,
                    folderId = targetFolderId,
                    folderName = targetFolderName,
                    visibility = if (state.published) AppConfig.VISIBILITY_PUBLISHED else AppConfig.VISIBILITY_DRAFT,
                    fileName = if (titleChanged) syncedFileName else null,
                    driveFolderId = updatedDriveFolderId,
                )
                result.onSuccess {
                    _uiState.update {
                        it.copy(
                            uploading = false,
                            progressFraction = 1f,
                            completedSuccess = true,
                            completedCount = 1,
                            completedSummary = "Updated \"${state.title.trim()}\"$driveSyncNote",
                        )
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
                // 1. Ensure target subject and folder exist in Firestore first so Drive mirrors exact names
                _uiState.update {
                    it.copy(
                        uploading = true,
                        progressStep = "Preparing destination…",
                        progressFraction = 0.08f,
                        errorMessage = null,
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

                // 2. Mirror exact folder hierarchy in Google Drive: CampusVault Materials / <Subject> / [Folder]
                val drivePathLabel = if (targetFolder != null) {
                    "${targetSubject.name} / ${targetFolder.name}"
                } else {
                    targetSubject.name
                }
                _uiState.update {
                    it.copy(
                        progressStep = "Syncing Drive folder ($drivePathLabel)…",
                        progressFraction = 0.16f,
                    )
                }
                val driveFolderId = driveRepository.resolveDriveDirectory(
                    accessToken = accessToken,
                    subjectName = targetSubject.name,
                    folderName = targetFolder?.name.orEmpty(),
                ).getOrElse { e ->
                    _uiState.update {
                        it.copy(uploading = false, errorMessage = e.localizedMessage ?: "Could not access Google Drive folder.")
                    }
                    return@launch
                }

                // 3. Build queue (either 1 quick note OR 1..N selected files)
                val jobs: List<UploadJob> = if (state.inputMode == UploadInputMode.QUICK_NOTE) {
                    listOf(
                        UploadJob.NoteJob(
                            title = state.title.trim(),
                            body = state.quickNoteBody,
                        )
                    )
                } else {
                    state.selectedFiles.map { pending ->
                        UploadJob.FileJob(pending)
                    }
                }

                val total = jobs.size
                var successCount = 0
                var lastUploadedTitle = ""

                jobs.forEachIndexed { index, job ->
                    val displayTitle = when (job) {
                        is UploadJob.FileJob -> job.file.effectiveTitle
                        is UploadJob.NoteJob -> job.title
                    }
                    val counterPrefix = if (total > 1) "${index + 1}/$total · " else ""
                    val baseProgress = 0.18f + (index.toFloat() / total) * 0.78f
                    val stepSpan = 0.78f / total

                    _uiState.update {
                        it.copy(
                            progressStep = "${counterPrefix}Reading \"$displayTitle\"…",
                            progressFraction = baseProgress,
                        )
                    }

                    val payload = prepareJobPayload(context, job).getOrElse { e ->
                        _uiState.update {
                            it.copy(
                                uploading = false,
                                errorMessage = if (successCount > 0) {
                                    "Uploaded $successCount of $total. Failed on \"$displayTitle\": ${e.localizedMessage}"
                                } else {
                                    e.localizedMessage ?: "Could not read file."
                                },
                            )
                        }
                        return@launch
                    }

                    _uiState.update {
                        it.copy(
                            progressStep = "${counterPrefix}Uploading \"$displayTitle\" to Drive…",
                            progressFraction = baseProgress + stepSpan * 0.35f,
                        )
                    }

                    val uploadResult = driveRepository.uploadFileMultipart(
                        accessToken = accessToken,
                        folderId = driveFolderId,
                        fileName = payload.fileName,
                        mimeType = payload.mimeType,
                        bytes = payload.bytes,
                    ).getOrElse { e ->
                        _uiState.update {
                            it.copy(
                                uploading = false,
                                errorMessage = if (successCount > 0) {
                                    "Uploaded $successCount of $total. Failed on \"$displayTitle\": ${e.localizedMessage}"
                                } else {
                                    e.localizedMessage ?: "Drive upload failed."
                                },
                            )
                        }
                        return@launch
                    }

                    _uiState.update {
                        it.copy(
                            progressStep = "${counterPrefix}Enabling student access…",
                            progressFraction = baseProgress + stepSpan * 0.70f,
                        )
                    }
                    val permResult = driveRepository.setAnyoneReaderPermission(accessToken, uploadResult.fileId)
                    if (permResult.isFailure) {
                        _uiState.update {
                            it.copy(
                                uploading = false,
                                errorMessage = permResult.exceptionOrNull()?.localizedMessage
                                    ?: "Uploaded \"$displayTitle\", but failed to enable student link sharing.",
                            )
                        }
                        return@launch
                    }

                    _uiState.update {
                        it.copy(
                            progressStep = "${counterPrefix}Publishing \"$displayTitle\"…",
                            progressFraction = baseProgress + stepSpan * 0.90f,
                        )
                    }
                    val doc = StudyDocument(
                        title = displayTitle,
                        description = state.description.trim(),
                        subjectId = targetSubject.id,
                        subjectName = targetSubject.name,
                        folderId = targetFolder?.id.orEmpty(),
                        folderName = targetFolder?.name.orEmpty(),
                        fileName = uploadResult.fileName,
                        fileExtension = payload.extension,
                        mimeType = uploadResult.mimeType,
                        sizeBytes = uploadResult.sizeBytes,
                        driveFileId = uploadResult.fileId,
                        driveFolderId = uploadResult.folderId,
                        driveDownloadUrl = uploadResult.downloadUrl,
                        driveWebViewLink = uploadResult.webViewLink,
                        visibility = if (state.published) AppConfig.VISIBILITY_PUBLISHED else AppConfig.VISIBILITY_DRAFT,
                    )

                    val createResult = catalogRepository.createDocumentRecord(doc)
                    if (createResult.isFailure) {
                        _uiState.update {
                            it.copy(
                                uploading = false,
                                errorMessage = createResult.exceptionOrNull()?.localizedMessage
                                    ?: "Could not publish \"$displayTitle\" to catalog.",
                            )
                        }
                        return@launch
                    }
                    successCount++
                    lastUploadedTitle = displayTitle
                }

                val summary = if (successCount == 1) {
                    "Uploaded \"$lastUploadedTitle\" to Drive ($drivePathLabel)"
                } else {
                    "Uploaded $successCount files to Drive ($drivePathLabel)"
                }
                _uiState.update {
                    it.copy(
                        uploading = false,
                        progressStep = "Published!",
                        progressFraction = 1f,
                        completedSuccess = true,
                        completedCount = successCount,
                        completedSummary = summary,
                    )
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

    private sealed interface UploadJob {
        data class FileJob(val file: PendingUploadFile) : UploadJob
        data class NoteJob(val title: String, val body: String) : UploadJob
    }

    private fun buildRenamedFileName(existingFileName: String, newTitle: String): String {
        val ext = existingFileName.substringAfterLast('.', "")
        val sanitized = newTitle
            .replace(Regex("[\\\\/:*?\"<>|]"), "_")
            .take(150)
            .ifBlank { return existingFileName }
        return if (ext.isNotBlank() && !sanitized.endsWith(".$ext", ignoreCase = true)) {
            "$sanitized.$ext"
        } else {
            sanitized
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

    private suspend fun prepareJobPayload(
        context: Context,
        job: UploadJob,
    ): Result<UploadPayload> = withContext(Dispatchers.IO) {
        try {
            when (job) {
                is UploadJob.NoteJob -> {
                    val safeBase = StarterSubjects.slugify(job.title).take(60)
                    val fileName = "$safeBase.md"
                    val bytes = job.body.toByteArray(Charsets.UTF_8)
                    Result.success(UploadPayload(fileName, "md", "text/markdown", bytes))
                }
                is UploadJob.FileJob -> {
                    val bytes = context.contentResolver.openInputStream(job.file.uri)?.use { it.readBytes() }
                        ?: return@withContext Result.failure(
                            IllegalStateException("Could not open \"${job.file.originalFileName}\".")
                        )
                    if (bytes.size.toLong() > AppConfig.MAX_UPLOAD_BYTES) {
                        return@withContext Result.failure(
                            IllegalArgumentException("\"${job.file.originalFileName}\" exceeds the 50 MB limit.")
                        )
                    }
                    val fileName = job.file.effectiveFileName.ifBlank { "document" }
                    val ext = job.file.originalFileName.substringAfterLast('.', "").lowercase()
                    val mime = job.file.mimeType.ifBlank { inferCodeMimeType(ext) }
                    Result.success(UploadPayload(fileName, ext, mime, bytes))
                }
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
