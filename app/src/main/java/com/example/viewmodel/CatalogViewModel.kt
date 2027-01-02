package com.example.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.BuildConfig
import com.example.data.AppConfig
import com.example.data.CatalogRepository
import com.example.data.DriveRepository
import com.example.data.FeedbackMessage
import com.example.data.FileClipboardAction
import com.example.data.FileClipboardItem
import com.example.data.PortalConfig
import com.example.data.StarterSubjects
import com.example.data.StudyDocument
import com.example.data.StudyFolder
import com.example.data.StudySubject
import com.example.data.SubjectCardItem
import com.example.data.UiState
import com.example.data.UserProfile
import com.example.data.extractFirestoreError
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class CatalogViewModel(
    private val catalogRepository: CatalogRepository,
    private val driveRepository: DriveRepository,
) : ViewModel() {

    private val _isAdmin = MutableStateFlow(catalogRepository.isVerifiedAdminEmail())
    val isAdmin: StateFlow<Boolean> = _isAdmin.asStateFlow()

    private val _driveConnected = MutableStateFlow(false)
    val driveConnected: StateFlow<Boolean> = _driveConnected.asStateFlow()

    private val _userProfile = MutableStateFlow<UserProfile?>(null)
    val userProfile: StateFlow<UserProfile?> = _userProfile.asStateFlow()

    private val _userProfileLoaded = MutableStateFlow(false)
    val userProfileLoaded: StateFlow<Boolean> = _userProfileLoaded.asStateFlow()

    val portalConfig: StateFlow<PortalConfig> = catalogRepository.observePortalConfig()
        .catch { error ->
            val firestoreError = extractFirestoreError(error)
            if (firestoreError == null && error is CancellationException) throw error
            emit(PortalConfig())
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000L),
            initialValue = PortalConfig(),
        )

    val feedbackMessages: StateFlow<List<FeedbackMessage>> = catalogRepository.observeFeedbackMessages()
        .catch { error ->
            val firestoreError = extractFirestoreError(error)
            if (firestoreError == null && error is CancellationException) throw error
            emit(emptyList())
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000L),
            initialValue = emptyList(),
        )

    private val _homeSearchQuery = MutableStateFlow("")
    val homeSearchQuery: StateFlow<String> = _homeSearchQuery.asStateFlow()

    private val _allSearchQuery = MutableStateFlow("")
    val allSearchQuery: StateFlow<String> = _allSearchQuery.asStateFlow()

    private val _messages = MutableSharedFlow<String>(extraBufferCapacity = 4)
    val messages = _messages.asSharedFlow()

    private val _fileClipboard = MutableStateFlow<FileClipboardItem?>(null)
    val fileClipboard: StateFlow<FileClipboardItem?> = _fileClipboard.asStateFlow()

    private val _organizingLabel = MutableStateFlow<String?>(null)
    val organizingLabel: StateFlow<String?> = _organizingLabel.asStateFlow()

    val documentsState: StateFlow<UiState<List<StudyDocument>>> =
        catalogRepository.observeDocuments(includeDrafts = catalogRepository.isVerifiedAdminEmail())
            .map<List<StudyDocument>, UiState<List<StudyDocument>>> { UiState.Success(it) }
            .catch { error ->
                val firestoreError = extractFirestoreError(error)
                if (firestoreError == null && error is CancellationException) throw error
                emit(UiState.Error((firestoreError ?: error).localizedMessage ?: "Failed to load materials."))
            }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(5000L),
                initialValue = UiState.Loading,
            )

    private val subjectsFlow = catalogRepository.observeSubjects(
        includeDrafts = catalogRepository.isVerifiedAdminEmail()
    )
        .map<List<StudySubject>, UiState<List<StudySubject>>> { UiState.Success(it) }
        .catch { error ->
            val firestoreError = extractFirestoreError(error)
            if (firestoreError == null && error is CancellationException) throw error
            emit(UiState.Error((firestoreError ?: error).localizedMessage ?: "Failed to load subjects."))
        }

    private val rawFoldersFlow = catalogRepository.observeFolders(
        includeDrafts = catalogRepository.isVerifiedAdminEmail()
    )
        .catch { error ->
            val firestoreError = extractFirestoreError(error)
            if (firestoreError == null && error is CancellationException) throw error
            emit(emptyList())
        }

    val foldersState: StateFlow<List<StudyFolder>> = combine(
        rawFoldersFlow,
        documentsState,
    ) { remoteFolders, docsState ->
        val docs = (docsState as? UiState.Success)?.data.orEmpty()
        val merged = linkedMapOf<String, StudyFolder>()
        remoteFolders.forEach { folder ->
            merged[folder.id] = folder
        }
        docs.forEach { doc ->
            if (doc.folderId.isNotBlank() && !merged.containsKey(doc.folderId)) {
                merged[doc.folderId] = StudyFolder(
                    id = doc.folderId,
                    subjectId = doc.subjectId,
                    name = doc.folderName.ifBlank { doc.folderId },
                    slug = StarterSubjects.slugify(doc.folderName.ifBlank { doc.folderId }),
                    colorKey = "cobalt",
                    visibility = AppConfig.VISIBILITY_PUBLISHED,
                    sortOrder = 50L,
                )
            }
        }
        merged.values.sortedWith(compareBy<StudyFolder> { it.sortOrder }.thenBy { it.name.lowercase() })
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000L),
        initialValue = emptyList(),
    )

    val subjectCardsState: StateFlow<UiState<List<SubjectCardItem>>> = combine(
        subjectsFlow,
        documentsState,
        _homeSearchQuery,
    ) { remoteSubjectsState, docsState, query ->
        val remoteSubjects = (remoteSubjectsState as? UiState.Success)?.data.orEmpty()
        val docs = (docsState as? UiState.Success)?.data.orEmpty()

        // Merge curated starter subject cards with custom subjects from Firestore
        val mergedMap = linkedMapOf<String, StudySubject>()
        StarterSubjects.defaults.forEach { starter ->
            mergedMap[starter.id] = starter
        }
        remoteSubjects.forEach { remote ->
            mergedMap[remote.id] = remote
        }

        // Also surface any subject referenced by a document even if its subject doc wasn't created
        docs.forEach { doc ->
            if (doc.subjectId.isNotBlank() && !mergedMap.containsKey(doc.subjectId)) {
                mergedMap[doc.subjectId] = StudySubject(
                    id = doc.subjectId,
                    name = doc.subjectName.ifBlank { doc.subjectId },
                    slug = StarterSubjects.slugify(doc.subjectId),
                    colorKey = "indigo",
                    description = "Study materials",
                    visibility = AppConfig.VISIBILITY_PUBLISHED,
                    sortOrder = 200L,
                )
            }
        }

        val countBySubject = docs.groupingBy { it.subjectId }.eachCount()
        val trimmed = query.trim().lowercase()

        val cards = mergedMap.values
            .sortedWith(compareBy<StudySubject> { it.sortOrder }.thenBy { it.name.lowercase() })
            .map { subject ->
                SubjectCardItem(
                    subject = subject,
                    documentCount = countBySubject[subject.id] ?: 0,
                )
            }
            .filter { item ->
                if (trimmed.isEmpty()) true
                else {
                    item.subject.name.lowercase().contains(trimmed) ||
                        item.subject.description.lowercase().contains(trimmed) ||
                        docs.any {
                            it.subjectId == item.subject.id &&
                                (it.title.lowercase().contains(trimmed) ||
                                    it.description.lowercase().contains(trimmed) ||
                                    it.fileName.lowercase().contains(trimmed))
                        }
                }
            }

        when {
            docsState is UiState.Error && remoteSubjectsState is UiState.Error ->
                UiState.Error(docsState.message)
            docsState is UiState.Loading && remoteSubjects.isEmpty() ->
                UiState.Success(cards) // Show vibrant starter cards immediately while syncing
            else -> UiState.Success(cards)
        }
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000L),
        initialValue = UiState.Success(
            StarterSubjects.defaults.map { SubjectCardItem(it, 0) }
        ),
    )

    init {
        viewModelScope.launch {
            catalogRepository.ensureUserProfile()
            _isAdmin.value = catalogRepository.checkIsAdmin()
        }
        viewModelScope.launch {
            catalogRepository.observeUserProfile()
                .catch { error ->
                    val firestoreError = extractFirestoreError(error)
                    if (firestoreError == null && error is CancellationException) throw error
                    _userProfileLoaded.value = true
                }
                .collect { profile ->
                    _userProfile.value = profile
                    _userProfileLoaded.value = true
                }
        }
    }

    suspend fun saveStudentRegistration(
        fullName: String,
        branch: String,
        email: String,
        phoneNumber: String,
        address: String,
    ): Result<Unit> {
        val result = catalogRepository.saveStudentRegistration(
            fullName = fullName,
            branch = branch,
            email = email,
            phoneNumber = phoneNumber,
            address = address,
        )
        result.onSuccess {
            _messages.tryEmit("Student registration saved")
        }
        return result
    }

    suspend fun acceptTerms(version: Long): Result<Unit> {
        return catalogRepository.acceptTerms(version)
    }

    suspend fun savePortalConfig(
        greetingTitle: String,
        greetingMessage: String,
        showGreetingPopup: Boolean,
        termsTitle: String,
        termsContent: String,
        requireReacceptance: Boolean,
        maintenanceMode: Boolean,
        maintenanceMessage: String,
    ): Result<Unit> {
        val current = portalConfig.value
        val nextVersion = if (requireReacceptance) {
            (current.termsVersion + 1L).coerceAtLeast(1L)
        } else {
            current.termsVersion.coerceAtLeast(1L)
        }
        val result = catalogRepository.savePortalConfig(
            greetingTitle = greetingTitle,
            greetingMessage = greetingMessage,
            showGreetingPopup = showGreetingPopup,
            termsTitle = termsTitle,
            termsContent = termsContent,
            nextTermsVersion = nextVersion,
            maintenanceMode = maintenanceMode,
            maintenanceMessage = maintenanceMessage,
        )
        result.onSuccess {
            _messages.tryEmit(
                if (maintenanceMode) "Maintenance mode enabled across all versions"
                else "Portal settings updated"
            )
        }
        return result
    }

    suspend fun submitFeedbackMessage(
        category: String,
        message: String,
        fallbackName: String,
        fallbackEmail: String,
    ): Result<Unit> {
        val profile = _userProfile.value
        val senderName = profile?.fullName?.ifBlank { profile.displayName }.orEmpty().ifBlank { fallbackName }
        val senderEmail = profile?.email.orEmpty().ifBlank { fallbackEmail }
        val branch = profile?.branch.orEmpty()
        val result = catalogRepository.submitFeedbackMessage(
            category = category,
            message = message,
            senderName = senderName,
            senderEmail = senderEmail,
            branch = branch,
            appVersion = BuildConfig.VERSION_NAME,
        )
        result.onSuccess {
            _messages.tryEmit("Message sent to Admin")
        }
        return result
    }

    fun markFeedbackReviewed(messageId: String) {
        viewModelScope.launch {
            catalogRepository.markFeedbackReviewed(messageId)
                .onSuccess { _messages.tryEmit("Marked as reviewed") }
                .onFailure { e -> _messages.tryEmit(e.localizedMessage ?: "Failed to update status") }
        }
    }

    fun deleteFeedbackMessage(messageId: String) {
        viewModelScope.launch {
            catalogRepository.deleteFeedbackMessage(messageId)
                .onSuccess { _messages.tryEmit("Message removed") }
                .onFailure { e -> _messages.tryEmit(e.localizedMessage ?: "Failed to delete message") }
        }
    }

    fun updateHomeSearch(query: String) {
        _homeSearchQuery.value = query
    }

    fun updateAllSearch(query: String) {
        _allSearchQuery.value = query
    }

    fun markDriveConnected(connected: Boolean) {
        _driveConnected.value = connected
    }

    fun recordDocumentOpened(docId: String) {
        val currentRecent = _userProfile.value?.lastOpenedDocIds.orEmpty()
        viewModelScope.launch {
            catalogRepository.recordDocumentOpened(docId, currentRecent)
        }
    }

    fun createFolder(subjectId: String, name: String, colorKey: String) {
        viewModelScope.launch {
            val result = catalogRepository.ensureFolderExists(
                subjectId = subjectId,
                name = name,
                colorKey = colorKey,
            )
            result.onSuccess { folder ->
                _messages.tryEmit("Folder \"${folder.name}\" ready")
            }.onFailure { e ->
                _messages.tryEmit(e.localizedMessage ?: "Could not create folder.")
            }
        }
    }

    fun toggleVisibility(doc: StudyDocument) {
        val newVisibility = if (doc.visibility == AppConfig.VISIBILITY_PUBLISHED) {
            AppConfig.VISIBILITY_DRAFT
        } else {
            AppConfig.VISIBILITY_PUBLISHED
        }
        viewModelScope.launch {
            val result = catalogRepository.updateDocumentMetadata(
                docId = doc.id,
                title = doc.title,
                description = doc.description,
                subjectId = doc.subjectId,
                subjectName = doc.subjectName,
                folderId = doc.folderId,
                folderName = doc.folderName,
                visibility = newVisibility,
            )
            result.onSuccess {
                val label = if (newVisibility == AppConfig.VISIBILITY_PUBLISHED) "Published" else "Moved to drafts"
                _messages.tryEmit(label)
            }.onFailure { e ->
                _messages.tryEmit(e.localizedMessage ?: "Could not update visibility.")
            }
        }
    }

    fun copyToClipboard(doc: StudyDocument) {
        _fileClipboard.value = FileClipboardItem(doc, FileClipboardAction.COPY)
        _messages.tryEmit("Copied \"${doc.title}\" — open any folder and tap Paste")
    }

    fun cutToClipboard(doc: StudyDocument) {
        _fileClipboard.value = FileClipboardItem(doc, FileClipboardAction.CUT)
        _messages.tryEmit("Cut \"${doc.title}\" — open destination and tap Paste")
    }

    fun clearClipboard() {
        _fileClipboard.value = null
    }

    fun pasteClipboardHere(
        targetSubject: StudySubject,
        targetFolder: StudyFolder?,
        driveAccessToken: String?,
    ) {
        val clip = _fileClipboard.value ?: return
        when (clip.action) {
            FileClipboardAction.COPY -> copyDocument(clip.document, targetSubject, targetFolder, driveAccessToken)
            FileClipboardAction.CUT -> moveDocument(clip.document, targetSubject, targetFolder, driveAccessToken)
        }
    }

    fun moveDocument(
        doc: StudyDocument,
        targetSubject: StudySubject,
        targetFolder: StudyFolder?,
        driveAccessToken: String? = null,
    ) {
        val targetFolderId = targetFolder?.id.orEmpty()
        val targetFolderName = targetFolder?.name.orEmpty()
        if (doc.subjectId == targetSubject.id && doc.folderId == targetFolderId) {
            if (_fileClipboard.value?.document?.id == doc.id) {
                _fileClipboard.value = null
            }
            _messages.tryEmit("\"${doc.title}\" is already in this folder")
            return
        }

        val destinationLabel = if (targetFolder != null) {
            "${targetSubject.name} / ${targetFolder.name}"
        } else {
            targetSubject.name
        }

        viewModelScope.launch {
            _organizingLabel.value = "Moving \"${doc.title}\" to $destinationLabel…"
            try {
                val ensuredSubject = catalogRepository.ensureSubjectExists(
                    name = targetSubject.name,
                    colorKey = targetSubject.colorKey,
                    description = targetSubject.description,
                    sortOrder = targetSubject.sortOrder,
                ).getOrElse { e ->
                    _messages.tryEmit(e.localizedMessage ?: "Could not prepare target subject.")
                    return@launch
                }

                val ensuredFolder = if (targetFolder != null) {
                    catalogRepository.ensureFolderExists(
                        subjectId = ensuredSubject.id,
                        name = targetFolder.name,
                        colorKey = targetFolder.colorKey,
                        sortOrder = targetFolder.sortOrder,
                    ).getOrElse { e ->
                        _messages.tryEmit(e.localizedMessage ?: "Could not prepare target folder.")
                        return@launch
                    }
                } else {
                    null
                }

                var updatedDriveFolderId: String? = null
                var driveSyncNote = ""
                if (!driveAccessToken.isNullOrBlank() && doc.driveFileId.isNotBlank()) {
                    val destFolderRes = driveRepository.resolveDriveDirectory(
                        accessToken = driveAccessToken,
                        subjectName = ensuredSubject.name,
                        folderName = ensuredFolder?.name.orEmpty(),
                    )
                    destFolderRes.onSuccess { newDriveFolderId ->
                        val moveRes = driveRepository.moveFile(
                            accessToken = driveAccessToken,
                            fileId = doc.driveFileId,
                            newParentFolderId = newDriveFolderId,
                        )
                        if (moveRes.isSuccess) {
                            updatedDriveFolderId = newDriveFolderId
                        } else {
                            driveSyncNote = " (Drive sync skipped)"
                        }
                    }.onFailure {
                        driveSyncNote = " (Drive sync skipped)"
                    }
                } else if (doc.driveFileId.isNotBlank()) {
                    driveSyncNote = " (Connect Drive to sync folders)"
                }

                catalogRepository.updateDocumentMetadata(
                    docId = doc.id,
                    title = doc.title,
                    description = doc.description,
                    subjectId = ensuredSubject.id,
                    subjectName = ensuredSubject.name,
                    folderId = ensuredFolder?.id.orEmpty(),
                    folderName = ensuredFolder?.name.orEmpty(),
                    visibility = doc.visibility,
                    driveFolderId = updatedDriveFolderId,
                ).onSuccess {
                    if (_fileClipboard.value?.document?.id == doc.id &&
                        _fileClipboard.value?.action == FileClipboardAction.CUT
                    ) {
                        _fileClipboard.value = null
                    }
                    _messages.tryEmit("Moved \"${doc.title}\" to $destinationLabel$driveSyncNote")
                }.onFailure { e ->
                    _messages.tryEmit(e.localizedMessage ?: "Could not move document.")
                }
            } finally {
                _organizingLabel.value = null
            }
        }
    }

    fun copyDocument(
        doc: StudyDocument,
        targetSubject: StudySubject,
        targetFolder: StudyFolder?,
        driveAccessToken: String?,
    ) {
        if (driveAccessToken.isNullOrBlank()) {
            _messages.tryEmit("Google Drive permission is required to duplicate files.")
            return
        }
        val targetFolderId = targetFolder?.id.orEmpty()
        val sameLocation = doc.subjectId == targetSubject.id && doc.folderId == targetFolderId
        val newTitle = if (sameLocation) "Copy of ${doc.title}".take(140) else doc.title
        val newFileName = if (sameLocation) "Copy of ${doc.fileName}".take(200) else doc.fileName
        val destinationLabel = if (targetFolder != null) {
            "${targetSubject.name} / ${targetFolder.name}"
        } else {
            targetSubject.name
        }

        viewModelScope.launch {
            _organizingLabel.value = "Copying \"${doc.title}\" to $destinationLabel…"
            try {
                val ensuredSubject = catalogRepository.ensureSubjectExists(
                    name = targetSubject.name,
                    colorKey = targetSubject.colorKey,
                    description = targetSubject.description,
                    sortOrder = targetSubject.sortOrder,
                ).getOrElse { e ->
                    _messages.tryEmit(e.localizedMessage ?: "Could not prepare target subject.")
                    return@launch
                }

                val ensuredFolder = if (targetFolder != null) {
                    catalogRepository.ensureFolderExists(
                        subjectId = ensuredSubject.id,
                        name = targetFolder.name,
                        colorKey = targetFolder.colorKey,
                        sortOrder = targetFolder.sortOrder,
                    ).getOrElse { e ->
                        _messages.tryEmit(e.localizedMessage ?: "Could not prepare target folder.")
                        return@launch
                    }
                } else {
                    null
                }

                val destDriveFolderId = driveRepository.resolveDriveDirectory(
                    accessToken = driveAccessToken,
                    subjectName = ensuredSubject.name,
                    folderName = ensuredFolder?.name.orEmpty(),
                ).getOrElse { e ->
                    _messages.tryEmit(e.localizedMessage ?: "Could not access Drive folder.")
                    return@launch
                }

                val copied = driveRepository.copyFile(
                    accessToken = driveAccessToken,
                    sourceFileId = doc.driveFileId,
                    targetParentFolderId = destDriveFolderId,
                    newName = newFileName,
                ).getOrElse { e ->
                    _messages.tryEmit(e.localizedMessage ?: "Could not copy file in Drive.")
                    return@launch
                }

                val permRes = driveRepository.setAnyoneReaderPermission(driveAccessToken, copied.fileId)
                if (permRes.isFailure) {
                    _messages.tryEmit("Copied in Drive, but failed to enable student access.")
                    return@launch
                }

                val newDoc = doc.copy(
                    id = "",
                    title = newTitle,
                    subjectId = ensuredSubject.id,
                    subjectName = ensuredSubject.name,
                    folderId = ensuredFolder?.id.orEmpty(),
                    folderName = ensuredFolder?.name.orEmpty(),
                    fileName = copied.fileName,
                    sizeBytes = if (copied.sizeBytes > 0L) copied.sizeBytes else doc.sizeBytes,
                    driveFileId = copied.fileId,
                    driveFolderId = copied.folderId,
                    driveDownloadUrl = copied.downloadUrl,
                    driveWebViewLink = copied.webViewLink,
                    createdAt = null,
                    updatedAt = null,
                )

                catalogRepository.createDocumentRecord(newDoc)
                    .onSuccess {
                        _messages.tryEmit("Copied \"$newTitle\" to $destinationLabel")
                    }
                    .onFailure { e ->
                        _messages.tryEmit(e.localizedMessage ?: "Could not publish copied document.")
                    }
            } finally {
                _organizingLabel.value = null
            }
        }
    }

    fun deleteDocument(doc: StudyDocument, driveAccessToken: String? = null) {
        viewModelScope.launch {
            val result = catalogRepository.deleteDocumentRecord(doc.id)
            result.onSuccess {
                if (_fileClipboard.value?.document?.id == doc.id) {
                    _fileClipboard.value = null
                }
                val driveNote = if (!driveAccessToken.isNullOrBlank() && doc.driveFileId.isNotBlank()) {
                    val trashed = driveRepository.trashFileBestEffort(driveAccessToken, doc.driveFileId)
                    if (trashed.isSuccess) " & Google Drive" else ""
                } else {
                    ""
                }
                _messages.tryEmit("Removed \"${doc.title}\" from portal$driveNote")
            }.onFailure { e ->
                _messages.tryEmit(e.localizedMessage ?: "Could not delete document.")
            }
        }
    }
}
