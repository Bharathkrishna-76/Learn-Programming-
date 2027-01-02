package com.example.ui.navigation

import android.app.Activity
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.view.WindowManager
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.GridView
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material.icons.rounded.WavingHand
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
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
import com.example.auth.findActivity
import com.example.auth.requestDriveAuthorization
import com.example.auth.signOut
import com.example.data.ApkDownloadState
import com.example.data.AppReleaseInfo
import com.example.data.CatalogRepository
import com.example.data.DriveRepository
import com.example.data.NetworkMonitor
import com.example.data.NetworkQuality
import com.example.data.StudyDocument
import com.example.data.StudyFolder
import com.example.data.StudySubject
import com.example.data.UiState
import com.example.data.UpdateCheckState
import com.example.data.UpdateRepository
import com.example.data.timeOfDayGreeting
import com.example.ui.components.ApkDownloadProgressIndicator
import com.example.ui.components.NetworkStatusBanner
import com.example.ui.screens.AdminFeedbackInboxScreen
import com.example.ui.screens.AdminPortalSettingsScreen
import com.example.ui.screens.AuthScreen
import com.example.ui.screens.MaintenanceScreen
import com.example.ui.screens.MoveDocumentDialog
import com.example.ui.screens.ProfileScreen
import com.example.ui.screens.SearchScreen
import com.example.ui.screens.StudentFeedbackDialog
import com.example.ui.screens.StudentRegistrationScreen
import com.example.ui.screens.SubjectDocumentsScreen
import com.example.ui.screens.SubjectsHomeScreen
import com.example.ui.screens.TermsConditionsScreen
import com.example.ui.screens.UploadScreen
import com.example.ui.screens.ViewerScreen
import com.example.ui.theme.AmberContainer
import com.example.ui.theme.CobaltContainer
import com.example.ui.theme.CobaltPrimary
import com.example.ui.theme.OnAmberContainer
import com.example.ui.theme.SuccessContainer
import com.example.ui.theme.SuccessMint
import com.example.viewmodel.CatalogViewModel
import com.example.viewmodel.UploadViewModel
import com.example.viewmodel.ViewerViewModel
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import kotlinx.coroutines.Job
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
    data class SubjectDocs(
        val subject: StudySubject,
        val activeFolder: StudyFolder? = null,
    ) : ActiveOverlay
    data class Viewer(
        val document: StudyDocument,
        val returnToSubject: StudySubject?,
        val returnToFolder: StudyFolder? = null,
    ) : ActiveOverlay
    data class Upload(
        val preselectedSubject: StudySubject?,
        val editingDoc: StudyDocument?,
        val returnToSubject: StudySubject?,
        val returnToFolder: StudyFolder? = null,
    ) : ActiveOverlay
    data object EditStudentDetails : ActiveOverlay
    data object ViewTerms : ActiveOverlay
    data object AdminCustomize : ActiveOverlay
    data object AdminFeedbackInbox : ActiveOverlay
}

@Composable
fun CampusVaultApp() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val lifecycleOwner = LocalLifecycleOwner.current
    val updateRepository = remember(context) { UpdateRepository(context) }
    val networkMonitor = remember(context) { NetworkMonitor(context) }
    var configuredRepo by remember(updateRepository) {
        mutableStateOf(updateRepository.getConfiguredRepo())
    }

    val networkQuality by networkMonitor.observeNetworkQuality()
        .collectAsStateWithLifecycle(initialValue = NetworkQuality.ONLINE)

    var currentUser by remember { mutableStateOf(Firebase.auth.currentUser) }
    var isVerifiedAdmin by remember { mutableStateOf(false) }
    var updateState by remember { mutableStateOf<UpdateCheckState>(UpdateCheckState.Idle) }
    var latestKnownRelease by remember { mutableStateOf<AppReleaseInfo?>(null) }
    var apkDownloadState by remember(updateRepository) {
        mutableStateOf<ApkDownloadState>(
            updateRepository.getReadyToInstallUpdate() ?: ApkDownloadState.Idle
        )
    }
    var downloadJob by remember { mutableStateOf<Job?>(null) }
    var updateCheckJob by remember { mutableStateOf<Job?>(null) }
    var dismissedUpdateTag by remember { mutableStateOf<String?>(null) }
    var lastCheckMs by remember { mutableLongStateOf(0L) }

    val activity = remember(context) { context.findActivity() }
    LaunchedEffect(currentUser?.uid, isVerifiedAdmin, activity) {
        val window = activity?.window ?: return@LaunchedEffect
        if (currentUser != null && isVerifiedAdmin) {
            window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
        } else {
            window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
        }
    }

    fun triggerUpdateCheck(
        silentIfUpToDate: Boolean,
        includeDemo: Boolean = isVerifiedAdmin,
        force: Boolean = false,
    ) {
        if (configuredRepo.isBlank()) {
            if (!silentIfUpToDate) {
                updateState = UpdateCheckState.Error("Auto-updates activate automatically in GitHub Actions APK builds.")
            }
            return
        }
        if (!force && updateCheckJob?.isActive == true) return
        if (force) {
            updateCheckJob?.cancel()
        }
        lastCheckMs = System.currentTimeMillis()
        updateCheckJob = scope.launch {
            updateState = UpdateCheckState.Checking
            val result = updateRepository.checkLatestRelease(
                repoSlug = configuredRepo,
                includeDemo = includeDemo,
            )
            result.onSuccess { info ->
                val prodInfo = if (!info.isDemo && (info.apkDownloadUrl.isNotBlank() || info.htmlUrl.isNotBlank())) {
                    info
                } else {
                    updateRepository.latestProductionRelease
                }
                if (prodInfo != null) {
                    latestKnownRelease = prodInfo
                }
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

    LaunchedEffect(currentUser?.uid, isVerifiedAdmin, configuredRepo) {
        if (downloadJob?.isActive != true) {
            apkDownloadState = updateRepository.getReadyToInstallUpdate(includeDemo = isVerifiedAdmin)
                ?: ApkDownloadState.Idle
        }
        if (currentUser != null && configuredRepo.isNotBlank() && isVerifiedAdmin) {
            triggerUpdateCheck(silentIfUpToDate = true, includeDemo = true, force = true)
        }
    }

    fun startInAppApkDownload(url: String, tagName: String) {
        if (downloadJob?.isActive == true) return
        downloadJob = scope.launch {
            updateRepository.downloadApk(url, tagName).collect { state ->
                apkDownloadState = state
            }
        }
    }

    DisposableEffect(Unit) {
        val listener = FirebaseAuth.AuthStateListener { auth ->
            currentUser = auth.currentUser
            if (auth.currentUser == null) {
                isVerifiedAdmin = false
            }
        }
        Firebase.auth.addAuthStateListener(listener)
        onDispose { Firebase.auth.removeAuthStateListener(listener) }
    }

    DisposableEffect(lifecycleOwner, configuredRepo, isVerifiedAdmin) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME && configuredRepo.isNotBlank()) {
                val now = System.currentTimeMillis()
                if (now - lastCheckMs > 60_000L) {
                    triggerUpdateCheck(silentIfUpToDate = true, includeDemo = isVerifiedAdmin)
                }
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val user = currentUser
    var suppressUpdateDialog by remember { mutableStateOf(false) }

    Box(modifier = Modifier.fillMaxSize()) {
        if (user == null) {
            suppressUpdateDialog = false
            isVerifiedAdmin = false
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
                    latestKnownRelease = latestKnownRelease,
                    apkDownloadState = apkDownloadState,
                    onCheckForUpdates = { triggerUpdateCheck(silentIfUpToDate = false) },
                    onSaveGithubRepo = { rawSlug ->
                        val normalized = UpdateRepository.normalizeRepoSlug(rawSlug)
                        updateRepository.setConfiguredRepo(normalized)
                        configuredRepo = normalized
                        latestKnownRelease = null
                        updateState = UpdateCheckState.Idle
                    },
                    onDownloadUpdate = { url ->
                        val tag = (updateState as? UpdateCheckState.UpdateAvailable)?.release?.tagName
                            ?: "latest"
                        startInAppApkDownload(url, tag)
                    },
                    onInstallDownloadedApk = { apkFile ->
                        UpdateRepository.launchApkInstaller(context, apkFile)
                            .onFailure { err ->
                                Toast.makeText(
                                    context,
                                    err.localizedMessage ?: "Unable to open installer.",
                                    Toast.LENGTH_LONG,
                                ).show()
                            }
                    },
                    onInstallLater = {
                        val tag = (apkDownloadState as? ApkDownloadState.ReadyToInstall)?.tagName
                        if (tag != null) dismissedUpdateTag = tag
                    },
                    onSuppressUpdateDialog = { suppressUpdateDialog = it },
                    onAdminResolved = { admin -> isVerifiedAdmin = admin },
                )
            }
        }

        if (networkQuality != NetworkQuality.ONLINE) {
            NetworkStatusBanner(
                quality = networkQuality,
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .windowInsetsPadding(WindowInsets.statusBars)
                    .padding(top = 4.dp),
            )
        }
    }

    val availableUpdate = (updateState as? UpdateCheckState.UpdateAvailable)?.release
    if (!suppressUpdateDialog && availableUpdate != null && dismissedUpdateTag != availableUpdate.tagName) {
        val dlState = apkDownloadState
        AlertDialog(
            onDismissRequest = { dismissedUpdateTag = availableUpdate.tagName },
            icon = {
                Icon(
                    imageVector = Icons.Rounded.SystemUpdate,
                    contentDescription = null,
                    tint = CobaltPrimary,
                )
            },
            title = {
                Text(
                    if (availableUpdate.isDemo) {
                        "Demo update ready (${availableUpdate.tagName})"
                    } else {
                        "Update available (${availableUpdate.tagName})"
                    }
                )
            },
            text = {
                Column(
                    modifier = Modifier.verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    if (availableUpdate.isDemo) {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = AmberContainer,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text(
                                text = "ADMIN DEMO PREVIEW · Students will not see this update until you promote it to Production.",
                                style = MaterialTheme.typography.labelSmall,
                                color = OnAmberContainer,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(10.dp),
                            )
                        }
                    }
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

                    when (dlState) {
                        is ApkDownloadState.Downloading -> {
                            ApkDownloadProgressIndicator(
                                tagName = dlState.tagName,
                                progressFraction = dlState.progressFraction,
                                downloadedBytes = dlState.downloadedBytes,
                                totalBytes = dlState.totalBytes,
                            )
                        }
                        is ApkDownloadState.ReadyToInstall -> {
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = SuccessContainer,
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Text(
                                    text = "Update ${dlState.tagName} downloaded! Tap Install Now to upgrade.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = SuccessMint,
                                    fontWeight = FontWeight.SemiBold,
                                    modifier = Modifier.padding(12.dp),
                                )
                            }
                        }
                        is ApkDownloadState.Error -> {
                            Text(
                                text = dlState.message,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.error,
                            )
                        }
                        ApkDownloadState.Idle -> Unit
                    }
                }
            },
            confirmButton = {
                when (dlState) {
                    is ApkDownloadState.Downloading -> {
                        Button(
                            onClick = {},
                            enabled = false,
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("dialog_download_update_button"),
                        ) {
                            Text("Downloading…")
                        }
                    }
                    is ApkDownloadState.ReadyToInstall -> {
                        Button(
                            onClick = {
                                UpdateRepository.launchApkInstaller(context, dlState.apkFile)
                                    .onFailure { err ->
                                        Toast.makeText(
                                            context,
                                            err.localizedMessage ?: "Allow installing updates and retry.",
                                            Toast.LENGTH_LONG,
                                        ).show()
                                    }
                            },
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("dialog_install_update_button"),
                        ) {
                            Text("Install Now")
                        }
                    }
                    else -> {
                        Button(
                            onClick = {
                                startInAppApkDownload(
                                    availableUpdate.apkDownloadUrl,
                                    availableUpdate.tagName,
                                )
                            },
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("dialog_download_update_button"),
                        ) {
                            Text("Download Update")
                        }
                    }
                }
            },
            dismissButton = {
                TextButton(
                    onClick = {
                        dismissedUpdateTag = availableUpdate.tagName
                        if (dlState is ApkDownloadState.ReadyToInstall) {
                            Toast.makeText(
                                context,
                                "Update saved! Tap Install Now anytime in Profile → App Updates.",
                                Toast.LENGTH_LONG,
                            ).show()
                        }
                    },
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag(
                            if (dlState is ApkDownloadState.ReadyToInstall) {
                                "dialog_install_later_button"
                            } else {
                                "dialog_dismiss_update_button"
                            }
                        ),
                ) {
                    Text(
                        when (dlState) {
                            is ApkDownloadState.Downloading -> "Hide"
                            is ApkDownloadState.ReadyToInstall -> "Install Later"
                            else -> "Later"
                        }
                    )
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
    latestKnownRelease: AppReleaseInfo?,
    apkDownloadState: ApkDownloadState,
    onCheckForUpdates: () -> Unit,
    onSaveGithubRepo: (String) -> Unit,
    onDownloadUpdate: (String) -> Unit,
    onInstallDownloadedApk: (java.io.File) -> Unit,
    onInstallLater: () -> Unit,
    onSuppressUpdateDialog: (Boolean) -> Unit,
    onAdminResolved: (Boolean) -> Unit,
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
    val userProfile by catalogViewModel.userProfile.collectAsStateWithLifecycle()
    val userProfileLoaded by catalogViewModel.userProfileLoaded.collectAsStateWithLifecycle()
    val portalConfig by catalogViewModel.portalConfig.collectAsStateWithLifecycle()
    val feedbackMessages by catalogViewModel.feedbackMessages.collectAsStateWithLifecycle()
    val homeSearch by catalogViewModel.homeSearchQuery.collectAsStateWithLifecycle()
    val allSearch by catalogViewModel.allSearchQuery.collectAsStateWithLifecycle()
    val subjectCardsState by catalogViewModel.subjectCardsState.collectAsStateWithLifecycle()
    val allFolders by catalogViewModel.foldersState.collectAsStateWithLifecycle()
    val documentsState by catalogViewModel.documentsState.collectAsStateWithLifecycle()
    val uploadUiState by uploadViewModel.uiState.collectAsStateWithLifecycle()
    val viewerState by viewerViewModel.state.collectAsStateWithLifecycle()
    val fileClipboard by catalogViewModel.fileClipboard.collectAsStateWithLifecycle()
    val organizingLabel by catalogViewModel.organizingLabel.collectAsStateWithLifecycle()

    LaunchedEffect(isAdmin) {
        onAdminResolved(isAdmin)
    }

    var currentTab by remember { mutableStateOf(MainTab.SUBJECTS) }
    var overlay by remember { mutableStateOf<ActiveOverlay>(ActiveOverlay.None) }
    var docsPendingDelete by remember { mutableStateOf<List<StudyDocument>>(emptyList()) }
    var docsPendingGlobalMove by remember { mutableStateOf<List<StudyDocument>>(emptyList()) }
    var pendingDriveAction by remember { mutableStateOf<((String?) -> Unit)?>(null) }
    var greetingPopupDismissed by remember(uid) { mutableStateOf(false) }
    var showFeedbackDialog by remember(uid) { mutableStateOf(false) }
    var showRepoConfigDialog by remember(uid) { mutableStateOf(false) }
    var repoSlugInput by remember(configuredGithubRepo) { mutableStateOf(configuredGithubRepo) }

    val shareLinks = remember(configuredGithubRepo, currentVersion, latestKnownRelease) {
        UpdateRepository.buildShareLinksForRepo(
            repoSlug = configuredGithubRepo,
            currentVersion = currentVersion,
            latestRelease = latestKnownRelease,
        )
    }

    fun handleShareInvite() {
        UpdateRepository.shareInvite(context, shareLinks)
    }

    fun handleCopyInviteLink() {
        val targetUrl = shareLinks.primaryShareUrl
        if (targetUrl.isBlank()) {
            scope.launch {
                snackbarHostState.showSnackbar("Link a GitHub repository first to generate invite URLs.")
            }
            return
        }
        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
        clipboard?.setPrimaryClip(ClipData.newPlainText("CampusVault Invite Link", targetUrl))
        scope.launch {
            snackbarHostState.showSnackbar("Synced download link copied! Always points to latest release.")
        }
    }

    fun handleOpenDownloadPage() {
        val targetUrl = shareLinks.pagesUrl.ifBlank { shareLinks.releasePageUrl }
        if (targetUrl.isBlank()) return
        try {
            val viewIntent = Intent(Intent.ACTION_VIEW, Uri.parse(targetUrl)).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(viewIntent)
        } catch (e: Exception) {
            scope.launch {
                snackbarHostState.showSnackbar(e.localizedMessage ?: "No browser available to open link.")
            }
        }
    }

    val inMaintenance = !isAdmin && portalConfig.maintenanceMode

    val onboardingCompleted = isAdmin || (
        userProfileLoaded &&
            userProfile?.registrationCompleted == true &&
            (userProfile?.acceptedTermsVersion ?: 0L) >= portalConfig.termsVersion
        )
    val shouldShowGreetingDialog = !inMaintenance &&
        onboardingCompleted &&
        overlay == ActiveOverlay.None &&
        portalConfig.showGreetingPopup &&
        !greetingPopupDismissed &&
        portalConfig.greetingMessage.isNotBlank()

    LaunchedEffect(inMaintenance, onboardingCompleted, shouldShowGreetingDialog) {
        onSuppressUpdateDialog(inMaintenance || !onboardingCompleted || shouldShowGreetingDialog)
    }

    val allSubjects = remember(subjectCardsState) {
        (subjectCardsState as? UiState.Success)?.data?.map { it.subject }.orEmpty()
    }
    val allDocs = remember(documentsState) {
        (documentsState as? UiState.Success)?.data.orEmpty()
    }

    val driveAuthLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartIntentSenderForResult()
    ) { result ->
        val deferred = pendingDriveAction
        pendingDriveAction = null
        if (result.resultCode == Activity.RESULT_OK) {
            extractDriveTokenFromIntent(context, result.data)
                .onSuccess { token ->
                    catalogViewModel.markDriveConnected(true)
                    if (deferred != null) {
                        deferred(token)
                    } else {
                        scope.launch { snackbarHostState.showSnackbar("Google Drive connected") }
                    }
                }
                .onFailure { e ->
                    if (deferred != null) {
                        deferred(null)
                    } else {
                        scope.launch { snackbarHostState.showSnackbar(e.localizedMessage ?: "Drive connection failed") }
                    }
                }
        } else {
            deferred?.invoke(null)
        }
    }

    fun runWithDriveToken(action: (String?) -> Unit) {
        requestDriveAuthorization(
            context = context,
            onTokenReady = { token ->
                catalogViewModel.markDriveConnected(true)
                action(token)
            },
            onResolutionNeeded = { intentSender ->
                pendingDriveAction = action
                driveAuthLauncher.launch(intentSender)
            },
            onError = {
                action(null)
            },
        )
    }

    LaunchedEffect(catalogViewModel) {
        catalogViewModel.messages.collect { message ->
            snackbarHostState.showSnackbar(message)
        }
    }

    if (inMaintenance) {
        MaintenanceScreen(
            message = portalConfig.maintenanceMessage,
            onSignOut = { signOut(credentialManager, scope) },
        )
        return
    }

    if (!isAdmin && !userProfileLoaded) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.safeDrawing),
            contentAlignment = Alignment.Center,
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                CircularProgressIndicator(modifier = Modifier.size(36.dp))
                Text(
                    text = "Loading your campus profile…",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        return
    }

    if (!isAdmin && userProfile?.registrationCompleted != true) {
        StudentRegistrationScreen(
            initialFullName = userProfile?.fullName?.ifBlank { displayName } ?: displayName,
            initialBranch = userProfile?.branch.orEmpty(),
            initialEmail = userProfile?.email?.ifBlank { email } ?: email,
            initialPhoneNumber = userProfile?.phoneNumber.orEmpty(),
            initialAddress = userProfile?.address.orEmpty(),
            isEditingExisting = false,
            onSaveRegistration = catalogViewModel::saveStudentRegistration,
            onSignOut = { signOut(credentialManager, scope) },
        )
        return
    }

    if (!isAdmin && (userProfile?.acceptedTermsVersion ?: 0L) < portalConfig.termsVersion) {
        TermsConditionsScreen(
            portalConfig = portalConfig,
            requireAcceptance = true,
            onAcceptTerms = catalogViewModel::acceptTerms,
            onDeclineSignOut = { signOut(credentialManager, scope) },
        )
        return
    }

    when (val active = overlay) {
        is ActiveOverlay.SubjectDocs -> {
            val subjectDocs = remember(allDocs, active.subject.id) {
                allDocs.filter { it.subjectId == active.subject.id }
            }
            val subjectFolders = remember(allFolders, active.subject.id) {
                allFolders.filter { it.subjectId == active.subject.id }
            }
            SubjectDocumentsScreen(
                subject = active.subject,
                documents = subjectDocs,
                folders = subjectFolders,
                initialFolder = active.activeFolder,
                onActiveFolderChange = { folder ->
                    overlay = active.copy(activeFolder = folder)
                },
                isAdmin = isAdmin,
                onBack = { overlay = ActiveOverlay.None },
                onOpenDocument = { doc ->
                    catalogViewModel.recordDocumentOpened(doc.id)
                    overlay = ActiveOverlay.Viewer(
                        document = doc,
                        returnToSubject = active.subject,
                        returnToFolder = active.activeFolder,
                    )
                },
                onUploadToSubject = { subject, folder ->
                    uploadViewModel.initForNew(subject, folder)
                    overlay = ActiveOverlay.Upload(
                        preselectedSubject = subject,
                        editingDoc = null,
                        returnToSubject = active.subject,
                        returnToFolder = folder ?: active.activeFolder,
                    )
                },
                onEditDocument = { doc ->
                    uploadViewModel.initForEdit(doc, allSubjects, allFolders)
                    overlay = ActiveOverlay.Upload(
                        preselectedSubject = active.subject,
                        editingDoc = doc,
                        returnToSubject = active.subject,
                        returnToFolder = active.activeFolder,
                    )
                },
                onToggleVisibility = catalogViewModel::toggleVisibility,
                onDeleteDocument = { docsPendingDelete = listOf(it) },
                onCreateFolder = catalogViewModel::createFolder,
                clipboardItem = fileClipboard,
                organizingLabel = organizingLabel,
                allSubjects = allSubjects,
                allFolders = allFolders,
                onCopyDocument = { doc -> catalogViewModel.copyToClipboard(doc) },
                onCutDocument = { doc -> catalogViewModel.cutToClipboard(doc) },
                onCopyDocuments = { docs -> catalogViewModel.copyToClipboard(docs) },
                onCutDocuments = { docs -> catalogViewModel.cutToClipboard(docs) },
                onClearClipboard = catalogViewModel::clearClipboard,
                onPasteClipboard = { destSubject, destFolder ->
                    runWithDriveToken { token ->
                        catalogViewModel.pasteClipboardHere(destSubject, destFolder, token)
                    }
                },
                onMoveDocument = { doc, destSubject, destFolder ->
                    runWithDriveToken { token ->
                        catalogViewModel.moveDocument(doc, destSubject, destFolder, token)
                    }
                },
                onMoveDocuments = { docs, destSubject, destFolder ->
                    runWithDriveToken { token ->
                        catalogViewModel.moveDocuments(docs, destSubject, destFolder, token)
                    }
                },
                onSetVisibilityBulk = catalogViewModel::setDocumentsVisibility,
                onDeleteDocuments = { docs -> docsPendingDelete = docs },
            )
        }
        is ActiveOverlay.Viewer -> {
            ViewerScreen(
                document = active.document,
                viewerState = viewerState,
                viewModel = viewerViewModel,
                isAdmin = isAdmin,
                onBack = {
                    val backSubject = active.returnToSubject
                    overlay = if (backSubject != null) {
                        ActiveOverlay.SubjectDocs(backSubject, activeFolder = active.returnToFolder)
                    } else {
                        ActiveOverlay.None
                    }
                },
            )
        }
        is ActiveOverlay.Upload -> {
            UploadScreen(
                uiState = uploadUiState,
                viewModel = uploadViewModel,
                availableSubjects = allSubjects,
                availableFolders = allFolders,
                onDriveAuthorized = { catalogViewModel.markDriveConnected(true) },
                onBack = {
                    val backSubject = active.returnToSubject
                    overlay = if (backSubject != null) {
                        ActiveOverlay.SubjectDocs(backSubject, activeFolder = active.returnToFolder)
                    } else {
                        ActiveOverlay.None
                    }
                },
                onCompleted = { msg ->
                    val backSubject = active.returnToSubject
                    overlay = if (backSubject != null) {
                        ActiveOverlay.SubjectDocs(backSubject, activeFolder = active.returnToFolder)
                    } else {
                        ActiveOverlay.None
                    }
                    scope.launch { snackbarHostState.showSnackbar(msg) }
                },
            )
        }
        ActiveOverlay.EditStudentDetails -> {
            StudentRegistrationScreen(
                initialFullName = userProfile?.fullName?.ifBlank { displayName } ?: displayName,
                initialBranch = userProfile?.branch.orEmpty(),
                initialEmail = userProfile?.email?.ifBlank { email } ?: email,
                initialPhoneNumber = userProfile?.phoneNumber.orEmpty(),
                initialAddress = userProfile?.address.orEmpty(),
                isEditingExisting = true,
                onSaveRegistration = catalogViewModel::saveStudentRegistration,
                onBack = { overlay = ActiveOverlay.None },
            )
        }
        ActiveOverlay.ViewTerms -> {
            TermsConditionsScreen(
                portalConfig = portalConfig,
                requireAcceptance = false,
                onAcceptTerms = catalogViewModel::acceptTerms,
                onBack = { overlay = ActiveOverlay.None },
            )
        }
        ActiveOverlay.AdminCustomize -> {
            AdminPortalSettingsScreen(
                currentConfig = portalConfig,
                onSaveConfig = catalogViewModel::savePortalConfig,
                onBack = { overlay = ActiveOverlay.None },
            )
        }
        ActiveOverlay.AdminFeedbackInbox -> {
            AdminFeedbackInboxScreen(
                messages = feedbackMessages,
                onMarkReviewed = catalogViewModel::markFeedbackReviewed,
                onDeleteMessage = catalogViewModel::deleteFeedbackMessage,
                onBack = { overlay = ActiveOverlay.None },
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
                            .consumeWindowInsets(innerPadding)
                            .imePadding(),
                    ) {
                        if (useRail) {
                            NavigationRail(
                                containerColor = MaterialTheme.colorScheme.surface,
                                windowInsets = WindowInsets(0, 0, 0, 0),
                                modifier = Modifier
                                    .fillMaxHeight()
                                    .verticalScroll(rememberScrollState()),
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
                                    displayName = userProfile?.fullName?.ifBlank { displayName } ?: displayName,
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
                                    portalConfig = portalConfig,
                                    onFeedbackClick = { showFeedbackDialog = true },
                                    onShareInviteClick = { handleShareInvite() },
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
                                        uploadViewModel.initForEdit(doc, allSubjects, allFolders)
                                        overlay = ActiveOverlay.Upload(null, editingDoc = doc, returnToSubject = null)
                                    },
                                    onToggleVisibility = catalogViewModel::toggleVisibility,
                                    onDeleteDocument = { docsPendingDelete = listOf(it) },
                                    onCopyDocument = { doc -> catalogViewModel.copyToClipboard(doc) },
                                    onCutDocument = { doc -> catalogViewModel.cutToClipboard(doc) },
                                    onRequestMove = { docsPendingGlobalMove = listOf(it) },
                                    onCopyDocuments = { docs -> catalogViewModel.copyToClipboard(docs) },
                                    onCutDocuments = { docs -> catalogViewModel.cutToClipboard(docs) },
                                    onRequestMoveBulk = { docs -> docsPendingGlobalMove = docs },
                                    onSetVisibilityBulk = catalogViewModel::setDocumentsVisibility,
                                    onDeleteDocuments = { docs -> docsPendingDelete = docs },
                                    modifier = Modifier.weight(1f),
                                )
                            }
                            MainTab.PROFILE -> {
                                ProfileScreen(
                                    displayName = userProfile?.fullName?.ifBlank { displayName } ?: displayName,
                                    email = email,
                                    photoUrl = photoUrl,
                                    isAdmin = isAdmin,
                                    driveConnected = driveConnected,
                                    subjectCount = allSubjects.size,
                                    documentCount = allDocs.size,
                                    currentVersion = currentVersion,
                                    configuredGithubRepo = configuredGithubRepo,
                                    updateState = updateState,
                                    apkDownloadState = apkDownloadState,
                                    onCheckForUpdates = onCheckForUpdates,
                                    onDownloadUpdate = onDownloadUpdate,
                                    onInstallDownloadedApk = onInstallDownloadedApk,
                                    onInstallLater = {
                                        onInstallLater()
                                        scope.launch {
                                            snackbarHostState.showSnackbar(
                                                "Update saved! Tap Install Now whenever you are ready."
                                            )
                                        }
                                    },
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
                                    userProfile = userProfile,
                                    portalConfig = portalConfig,
                                    onEditStudentDetails = { overlay = ActiveOverlay.EditStudentDetails },
                                    onOpenTerms = { overlay = ActiveOverlay.ViewTerms },
                                    onOpenAdminCustomize = { overlay = ActiveOverlay.AdminCustomize },
                                    onOpenFeedback = { showFeedbackDialog = true },
                                    openFeedbackCount = feedbackMessages.count { it.status == "open" },
                                    onOpenFeedbackInbox = { overlay = ActiveOverlay.AdminFeedbackInbox },
                                    syncedVersionLabel = shareLinks.latestVersionLabel,
                                    onShareInvite = { handleShareInvite() },
                                    onCopyInviteLink = { handleCopyInviteLink() },
                                    onOpenDownloadPage = { handleOpenDownloadPage() },
                                    onConfigureGithubRepo = {
                                        repoSlugInput = configuredGithubRepo
                                        showRepoConfigDialog = true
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

    if (showRepoConfigDialog && isAdmin) {
        val validSlug = UpdateRepository.isValidRepoSlug(repoSlugInput)
        AlertDialog(
            onDismissRequest = { showRepoConfigDialog = false },
            title = { Text("Link GitHub Repository") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = "Enter owner/repo (for example: yourname/CampusVault). GitHub Actions APK builds fill this in automatically.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    OutlinedTextField(
                        value = repoSlugInput,
                        onValueChange = { repoSlugInput = it.trim() },
                        label = { Text("GitHub repository") },
                        placeholder = { Text("owner/repository") },
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("repo_slug_input"),
                    )
                    if (repoSlugInput.isNotBlank() && validSlug) {
                        val previewPages = UpdateRepository.pagesUrlForRepo(repoSlugInput)
                        Text(
                            text = "Pages: $previewPages",
                            style = MaterialTheme.typography.bodySmall,
                            color = CobaltPrimary,
                        )
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val cleaned = UpdateRepository.normalizeRepoSlug(repoSlugInput)
                        onSaveGithubRepo(cleaned)
                        showRepoConfigDialog = false
                        scope.launch {
                            snackbarHostState.showSnackbar("Synced with $cleaned")
                        }
                    },
                    enabled = validSlug,
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("save_repo_slug_button"),
                ) {
                    Text("Save & Sync")
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { showRepoConfigDialog = false },
                    modifier = Modifier.heightIn(min = 48.dp),
                ) {
                    Text("Cancel")
                }
            },
        )
    }

    if (showFeedbackDialog && !isAdmin) {
        StudentFeedbackDialog(
            recentMessages = feedbackMessages,
            onDismiss = { showFeedbackDialog = false },
            onSubmit = { category, msg ->
                catalogViewModel.submitFeedbackMessage(
                    category = category,
                    message = msg,
                    fallbackName = displayName,
                    fallbackEmail = email,
                )
            },
        )
    }

    if (shouldShowGreetingDialog) {
        val greetingName = (userProfile?.fullName?.ifBlank { displayName } ?: displayName)
            .trim()
            .substringBefore(" ")
            .ifBlank { "there" }
        val greetingPrefix = remember { timeOfDayGreeting() }

        AlertDialog(
            onDismissRequest = { greetingPopupDismissed = true },
            icon = {
                Icon(
                    imageVector = Icons.Rounded.WavingHand,
                    contentDescription = null,
                    tint = CobaltPrimary,
                )
            },
            title = {
                Text("$greetingPrefix, $greetingName!")
            },
            text = {
                Column(
                    modifier = Modifier.verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    if (portalConfig.greetingTitle.isNotBlank()) {
                        Text(
                            text = portalConfig.greetingTitle,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                    }
                    Text(
                        text = portalConfig.greetingMessage,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = { greetingPopupDismissed = true },
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("dismiss_opening_greeting_button"),
                ) {
                    Text("Start Studying")
                }
            },
        )
    }

    if (docsPendingGlobalMove.isNotEmpty()) {
        val globalMoveDocs = docsPendingGlobalMove
        MoveDocumentDialog(
            documents = globalMoveDocs,
            subjects = allSubjects,
            folders = allFolders,
            onDismiss = { docsPendingGlobalMove = emptyList() },
            onConfirmMove = { destSubject, destFolder ->
                docsPendingGlobalMove = emptyList()
                runWithDriveToken { token ->
                    catalogViewModel.moveDocuments(globalMoveDocs, destSubject, destFolder, token)
                }
            },
        )
    }

    if (docsPendingDelete.isNotEmpty()) {
        val pendingDeleteList = docsPendingDelete
        val count = pendingDeleteList.size
        AlertDialog(
            onDismissRequest = { docsPendingDelete = emptyList() },
            title = {
                Text(if (count == 1) "Delete material?" else "Delete $count materials?")
            },
            text = {
                Text(
                    if (count == 1) {
                        "Remove \"${pendingDeleteList.first().title}\" from CampusVault? If Google Drive is connected, the Drive file will be moved to trash."
                    } else {
                        "Remove $count selected materials from CampusVault? If Google Drive is connected, their Drive files will be moved to trash."
                    }
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        docsPendingDelete = emptyList()
                        if (pendingDeleteList.any { it.driveFileId.isNotBlank() }) {
                            runWithDriveToken { token ->
                                catalogViewModel.deleteDocuments(pendingDeleteList, token)
                            }
                        } else {
                            catalogViewModel.deleteDocuments(pendingDeleteList, null)
                        }
                    },
                    modifier = Modifier.heightIn(min = 48.dp),
                ) {
                    Text(if (count == 1) "Delete" else "Delete $count")
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { docsPendingDelete = emptyList() },
                    modifier = Modifier.heightIn(min = 48.dp),
                ) {
                    Text("Cancel")
                }
            },
        )
    }
}
