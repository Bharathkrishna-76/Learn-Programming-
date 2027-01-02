package com.example.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.AppConfig
import com.example.data.CatalogRepository
import com.example.data.DriveRepository
import com.example.data.PortalConfig
import com.example.data.StarterSubjects
import com.example.data.StudyDocument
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

    private val _homeSearchQuery = MutableStateFlow("")
    val homeSearchQuery: StateFlow<String> = _homeSearchQuery.asStateFlow()

    private val _allSearchQuery = MutableStateFlow("")
    val allSearchQuery: StateFlow<String> = _allSearchQuery.asStateFlow()

    private val _messages = MutableSharedFlow<String>(extraBufferCapacity = 4)
    val messages = _messages.asSharedFlow()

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
        )
        result.onSuccess {
            _messages.tryEmit("Portal greeting & Terms updated")
        }
        return result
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

    fun deleteDocument(doc: StudyDocument, driveAccessToken: String? = null) {
        viewModelScope.launch {
            val result = catalogRepository.deleteDocumentRecord(doc.id)
            result.onSuccess {
                if (!driveAccessToken.isNullOrBlank() && doc.driveFileId.isNotBlank()) {
                    driveRepository.trashFileBestEffort(driveAccessToken, doc.driveFileId)
                }
                _messages.tryEmit("Removed \"${doc.title}\" from portal")
            }.onFailure { e ->
                _messages.tryEmit(e.localizedMessage ?: "Could not delete document.")
            }
        }
    }
}
