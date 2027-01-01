package com.example.ui.navigation

import android.app.Activity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.GridView
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.auth.extractDriveTokenFromIntent
import com.example.auth.requestDriveAuthorization
import com.example.auth.signOut
import com.example.data.CatalogRepository
import com.example.data.DriveRepository
import com.example.data.StudyDocument
import com.example.data.StudySubject
import com.example.data.UiState
import com.example.data.UpdateCheckState
import com.example.data.UpdateRepository
import com.example.ui.screens.AuthScreen
import com.example.ui.screens.ProfileScreen
import com.example.ui.screens.SearchScreen
import com.example.ui.screens.SubjectDocumentsScreen
import com.example.ui.screens.SubjectsHomeScreen
import com.example.ui.screens.UploadScreen
import com.example.ui.screens.ViewerScreen
import com.example.ui.theme.CobaltContainer
import com.example.ui.theme.CobaltPrimary
import com.example.viewmodel.CatalogViewModel
import com.example.viewmodel.UploadViewModel
import com.example.viewmodel.ViewerViewModel
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import kotlinx.coroutines.launch

private enum class MainTab(
    val label: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val testTag: String,
) {
    SUBJECTS("Subjects", Icons.Rounded.GridView, Icons.Outlined.GridView, "nav_subjects"),
    SEARCH("Search", Icons.Rounded.Search, Icons.Outlined.Search, "nav_search"),
    PROFILE("Profile", Icons.Rounded.Person, Icons.Outlined.Person, "nav_profile"),
}

private sealed interface ActiveOverlay {
    data object None : ActiveOverlay
    data class SubjectDocs(val subject: StudySubject) : ActiveOverlay
    data class Viewer(val document: StudyDocument, val returnToSubject: StudySubject?) : ActiveOverlay
    data class Upload(
        val preselectedSubject: StudySubject?,
        val editingDoc: StudyDocument?,
        val returnToSubject: StudySubject?,
    ) : ActiveOverlay
}

@Composable
fun CampusVaultApp() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val lifecycleOwner = LocalLifecycleOwner.current
    val updateRepository = remember(context) { UpdateRepository(context) }
    val configuredRepo = remember(updateRepository) { updateRepository.getConfiguredRepo() }

    var currentUser by remember { mutableStateOf(Firebase.auth.currentUser) }
    var updateState by remember { mutableStateOf<UpdateCheckState>(UpdateCheckState.Idle) }
    var dismissedUpdateTag by remember { mutableStateOf<String?>(null) }
    var lastCheckMs by remember { mutableLongStateOf(0L) }

    fun triggerUpdateCheck(silentIfUpToDate: Boolean) {
        if (configuredRepo.isBlank()) {
            if (!silentIfUpToDate) {
                updateState = UpdateCheckState.Error("Auto-updates activate automatically in GitHub Actions APK builds.")
            }
            return
        }
        if (updateState is UpdateCheckState.Checking) return
        lastCheckMs = System.currentTimeMillis()
        scope.launch {
            updateState = UpdateCheckState.Checking
            val result = updateRepository.checkLatestRelease(configuredRepo)
            result.onSuccess { info ->
                updateState = if (info.isNewerThanInstalled) {
                    UpdateCheckState.UpdateAvailable(info)
                } else {
                    UpdateCheckState.UpToDate(updateRepository.currentVersionName())
                }
            }.onFailure { e ->
                updateState = if (silentIfUpToDate) {
                    UpdateCheckState.Idle
                } else {
                    UpdateCheckState.Error(e.localizedMessage ?: "Failed to check updates.")
                }
            }
        }
    }

    DisposableEffect(Unit) {
        val listener = FirebaseAuth.AuthStateListener { auth ->
            currentUser = auth.currentUser
        }
        Firebase.auth.addAuthStateListener(listener)
        onDispose { Firebase.auth.removeAuthStateListener(listener) }
    }

    DisposableEffect(lifecycleOwner, configuredRepo) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME && configuredRepo.isNotBlank()) {
                val now = System.currentTimeMillis()
                if (now - lastCheckMs > 60_000L) {
                    triggerUpdateCheck(silentIfUpToDate = true)
                }
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val user = currentUser
    if (user == null) {
        AuthScreen(onAuthSuccess = { currentUser = Firebase.auth.currentUser })
    } else {
        key(user.uid) {
            AuthenticatedShell(
                uid = user.uid,
                displayName = user.displayName.orEmpty(),
                email = user.email.orEmpty(),
                photoUrl = user.photoUrl?.toString(),
                currentVersion = updateRepository.currentVersionName(),
                configuredGithubRepo = configuredRepo,
                updateState = updateState,
                onCheckForUpdates = { triggerUpdateCheck(silentIfUpToDate = false) },
                onDownloadUpdate = { url -> UpdateRepository.openReleaseDownload(context, url) },
            )
        }
    }

    val availableUpdate = (updateState as? UpdateCheckState.UpdateAvailable)?.release
    if (availableUpdate != null && dismissedUpdateTag != availableUpdate.tagName) {
        AlertDialog(
            onDismissRequest = { dismissedUpdateTag = availableUpdate.tagName },
            icon = {
                Icon(
                    imageVector = Icons.Rounded.SystemUpdate,
                    contentDescription = null,
                    tint = CobaltPrimary,
                )
            },
            title = { Text("Update available (${availableUpdate.tagName})") },
            text = {
                Column(
                    modifier = Modifier.verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(
                        text = "A new version of CampusVault is ready (installed: v${updateRepository.currentVersionName()}).",
                        style = MaterialTheme.typography.bodyMedium,
                    )
                    val notes = availableUpdate.releaseNotes.trim().take(360)
                    if (notes.isNotBlank()) {
                        Text(
                            text = notes,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        dismissedUpdateTag = availableUpdate.tagName
                        UpdateRepository.openReleaseDownload(context, availableUpdate.apkDownloadUrl)
                    },
                    modifier = Modifier.testTag("dialog_download_update_button"),
                ) {
                    Text("Update")
                }
            },
            dismissButton = {
                TextButton(onClick = { dismissedUpdateTag = availableUpdate.tagName }) {
                    Text("Later")
                }
            },
        )
    }
}

@Composable
private fun AuthenticatedShell(
    uid: String,
    displayName: String,
    email: String,
    photoUrl: String?,
    currentVersion: String,
    configuredGithubRepo: String,
    updateState: UpdateCheckState,
    onCheckForUpdates: () -> Unit,
    onDownloadUpdate: (String) -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }
    val credentialManager = remember(context) { CredentialManager.create(context) }

    val catalogRepository = remember(context) { CatalogRepository(context) }
    val driveRepository = remember { DriveRepository() }

    val catalogViewModel: CatalogViewModel = viewModel(
        key = "catalog_$uid",
        factory = viewModelFactory {
            initializer { CatalogViewModel(catalogRepository, driveRepository) }
        },
    )
    val uploadViewModel: UploadViewModel = viewModel(
        key = "upload_$uid",
        factory = viewModelFactory {
            initializer { UploadViewModel(catalogRepository, driveRepository) }
        },
    )
    val viewerViewModel: ViewerViewModel = viewModel(
        key = "viewer_$uid",
        factory = viewModelFactory {
            initializer { ViewerViewModel(driveRepository) }
        },
    )

    val isAdmin by catalogViewModel.isAdmin.collectAsStateWithLifecycle()
    val driveConnected by catalogViewModel.driveConnected.collectAsStateWithLifecycle()
    val homeSearch by catalogViewModel.homeSearchQuery.collectAsStateWithLifecycle()
    val allSearch by catalogViewModel.allSearchQuery.collectAsStateWithLifecycle()
    val subjectCardsState by catalogViewModel.subjectCardsState.collectAsStateWithLifecycle()
    val documentsState by catalogViewModel.documentsState.collectAsStateWithLifecycle()
    val uploadUiState by uploadViewModel.uiState.collectAsStateWithLifecycle()
    val viewerState by viewerViewModel.state.collectAsStateWithLifecycle()

    var currentTab by remember { mutableStateOf(MainTab.SUBJECTS) }
    var overlay by remember { mutableStateOf<ActiveOverlay>(ActiveOverlay.None) }
    var docPendingDelete by remember { mutableStateOf<StudyDocument?>(null) }

    val allSubjects = remember(subjectCardsState) {
        (subjectCardsState as? UiState.Success)?.data?.map { it.subject }.orEmpty()
    }
    val allDocs = remember(documentsState) {
        (documentsState as? UiState.Success)?.data.orEmpty()
    }

    val driveAuthLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartIntentSenderForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            extractDriveTokenFromIntent(context, result.data)
                .onSuccess {
                    catalogViewModel.markDriveConnected(true)
                    scope.launch { snackbarHostState.showSnackbar("Google Drive connected") }
                }
                .onFailure { e ->
                    scope.launch { snackbarHostState.showSnackbar(e.localizedMessage ?: "Drive connection failed") }
                }
        }
    }

    LaunchedEffect(catalogViewModel) {
        catalogViewModel.messages.collect { message ->
            snackbarHostState.showSnackbar(message)
        }
    }

    when (val active = overlay) {
        is ActiveOverlay.SubjectDocs -> {
            val subjectDocs = remember(allDocs, active.subject.id) {
                allDocs.filter { it.subjectId == active.subject.id }
            }
            SubjectDocumentsScreen(
                subject = active.subject,
                documents = subjectDocs,
                isAdmin = isAdmin,
                onBack = { overlay = ActiveOverlay.None },
                onOpenDocument = { doc ->
                    catalogViewModel.recordDocumentOpened(doc.id)
                    overlay = ActiveOverlay.Viewer(doc, returnToSubject = active.subject)
                },
                onUploadToSubject = { subject ->
                    uploadViewModel.initForNew(subject)
                    overlay = ActiveOverlay.Upload(subject, editingDoc = null, returnToSubject = active.subject)
                },
                onEditDocument = { doc ->
                    uploadViewModel.initForEdit(doc, allSubjects)
                    overlay = ActiveOverlay.Upload(active.subject, editingDoc = doc, returnToSubject = active.subject)
                },
                onToggleVisibility = catalogViewModel::toggleVisibility,
                onDeleteDocument = { docPendingDelete = it },
            )
        }
        is ActiveOverlay.Viewer -> {
            ViewerScreen(
                document = active.document,
                viewerState = viewerState,
                viewModel = viewerViewModel,
                onBack = {
                    val backSubject = active.returnToSubject
                    overlay = if (backSubject != null) ActiveOverlay.SubjectDocs(backSubject) else ActiveOverlay.None
                },
            )
        }
        is ActiveOverlay.Upload -> {
            UploadScreen(
                uiState = uploadUiState,
                viewModel = uploadViewModel,
                availableSubjects = allSubjects,
                onDriveAuthorized = { catalogViewModel.markDriveConnected(true) },
                onBack = {
                    val backSubject = active.returnToSubject
                    overlay = if (backSubject != null) ActiveOverlay.SubjectDocs(backSubject) else ActiveOverlay.None
                },
                onCompleted = { msg ->
                    val backSubject = active.returnToSubject
                    overlay = if (backSubject != null) ActiveOverlay.SubjectDocs(backSubject) else ActiveOverlay.None
                    scope.launch { snackbarHostState.showSnackbar(msg) }
                },
            )
        }
        ActiveOverlay.None -> {
            BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
                val useRail = maxWidth >= 600.dp

                Scaffold(
                    containerColor = MaterialTheme.colorScheme.background,
                    contentWindowInsets = WindowInsets.safeDrawing,
                    snackbarHost = { SnackbarHost(snackbarHostState) },
                    bottomBar = {
                        if (!useRail) {
                            NavigationBar(
                                containerColor = MaterialTheme.colorScheme.surface,
                                windowInsets = WindowInsets.navigationBars,
                            ) {
                                MainTab.entries.forEach { tab ->
                                    val selected = currentTab == tab
                                    NavigationBarItem(
                                        selected = selected,
                                        onClick = { currentTab = tab },
                                        icon = {
                                            Icon(
                                                imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                                contentDescription = tab.label,
                                            )
                                        },
                                        label = {
                                            Text(
                                                text = tab.label,
                                                maxLines = 1,
                                                softWrap = false,
                                                overflow = TextOverflow.Ellipsis,
                                            )
                                        },
                                        colors = NavigationBarItemDefaults.colors(
                                            selectedIconColor = CobaltPrimary,
                                            selectedTextColor = CobaltPrimary,
                                            indicatorColor = CobaltContainer,
                                        ),
                                        modifier = Modifier.testTag(tab.testTag),
                                    )
                                }
                            }
                        }
                    },
                ) { innerPadding ->
                    Row(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(innerPadding)
                            .imePadding(),
                    ) {
                        if (useRail) {
                            NavigationRail(
                                containerColor = MaterialTheme.colorScheme.surface,
                                modifier = Modifier.fillMaxHeight(),
                            ) {
                                MainTab.entries.forEach { tab ->
                                    val selected = currentTab == tab
                                    NavigationRailItem(
                                        selected = selected,
                                        onClick = { currentTab = tab },
                                        icon = {
                                            Icon(
                                                imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                                contentDescription = tab.label,
                                            )
                                        },
                                        label = {
                                            Text(
                                                text = tab.label,
                                                maxLines = 1,
                                                softWrap = false,
                                                overflow = TextOverflow.Ellipsis,
                                            )
                                        },
                                        modifier = Modifier.testTag(tab.testTag),
                                    )
                                }
                            }
                        }

                        when (currentTab) {
                            MainTab.SUBJECTS -> {
                                SubjectsHomeScreen(
                                    displayName = displayName,
                                    isAdmin = isAdmin,
                                    searchQuery = homeSearch,
                                    onSearchChange = catalogViewModel::updateHomeSearch,
                                    subjectCardsState = subjectCardsState,
                                    onSubjectClick = { subject ->
                                        overlay = ActiveOverlay.SubjectDocs(subject)
                                    },
                                    onUploadClick = {
                                        uploadViewModel.initForNew(null)
                                        overlay = ActiveOverlay.Upload(null, editingDoc = null, returnToSubject = null)
                                    },
                                    onRetry = { catalogViewModel.updateHomeSearch(homeSearch) },
                                    modifier = Modifier.weight(1f),
                                )
                            }
                            MainTab.SEARCH -> {
                                SearchScreen(
                                    query = allSearch,
                                    onQueryChange = catalogViewModel::updateAllSearch,
                                    documentsState = documentsState,
                                    subjects = allSubjects,
                                    isAdmin = isAdmin,
                                    onOpenDocument = { doc ->
                                        catalogViewModel.recordDocumentOpened(doc.id)
                                        overlay = ActiveOverlay.Viewer(doc, returnToSubject = null)
                                    },
                                    onEditDocument = { doc ->
                                        uploadViewModel.initForEdit(doc, allSubjects)
                                        overlay = ActiveOverlay.Upload(null, editingDoc = doc, returnToSubject = null)
                                    },
                                    onToggleVisibility = catalogViewModel::toggleVisibility,
                                    onDeleteDocument = { docPendingDelete = it },
                                    modifier = Modifier.weight(1f),
                                )
                            }
                            MainTab.PROFILE -> {
                                ProfileScreen(
                                    displayName = displayName,
                                    email = email,
                                    photoUrl = photoUrl,
                                    isAdmin = isAdmin,
                                    driveConnected = driveConnected,
                                    subjectCount = allSubjects.size,
                                    documentCount = allDocs.size,
                                    currentVersion = currentVersion,
                                    configuredGithubRepo = configuredGithubRepo,
                                    updateState = updateState,
                                    onCheckForUpdates = onCheckForUpdates,
                                    onDownloadUpdate = onDownloadUpdate,
                                    onConnectDrive = {
                                        requestDriveAuthorization(
                                            context = context,
                                            onTokenReady = {
                                                catalogViewModel.markDriveConnected(true)
                                                scope.launch { snackbarHostState.showSnackbar("Google Drive connected") }
                                            },
                                            onResolutionNeeded = { intentSender ->
                                                driveAuthLauncher.launch(intentSender)
                                            },
                                            onError = { msg ->
                                                scope.launch { snackbarHostState.showSnackbar(msg) }
                                            },
                                        )
                                    },
                                    onSignOut = {
                                        signOut(credentialManager, scope)
                                    },
                                    modifier = Modifier.weight(1f),
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    val pendingDelete = docPendingDelete
    if (pendingDelete != null) {
        AlertDialog(
            onDismissRequest = { docPendingDelete = null },
            title = { Text("Delete material?") },
            text = {
                Text("Remove \"${pendingDelete.title}\" from CampusVault? Students will no longer see it.")
            },
            confirmButton = {
                Button(
                    onClick = {
                        val doc = pendingDelete
                        docPendingDelete = null
                        catalogViewModel.deleteDocument(doc)
                    },
                ) {
                    Text("Delete")
                }
            },
            dismissButton = {
                TextButton(onClick = { docPendingDelete = null }) {
                    Text("Cancel")
                }
            },
        )
    }
}
