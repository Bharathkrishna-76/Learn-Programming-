package com.example

import android.content.Context
import android.view.WindowManager
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.unit.Density
import androidx.test.core.app.ApplicationProvider
import com.example.data.ApkDownloadState
import com.example.data.AppConfig
import com.example.data.AppReleaseInfo
import com.example.data.CatalogRepository
import com.example.data.DriveRepository
import com.example.data.FeedbackMessage
import com.example.data.FileClipboardAction
import com.example.data.FileClipboardItem
import com.example.data.NetworkQuality
import com.example.data.PortalConfig
import com.example.data.StarterSubjects
import com.example.data.StudyDocument
import com.example.data.StudyFolder
import com.example.data.StudySubject
import com.example.data.SubjectCardItem
import com.example.data.UiState
import com.example.data.UpdateCheckState
import com.example.data.UserProfile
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
import com.example.ui.theme.CampusVaultTheme
import com.example.viewmodel.PendingUploadFile
import com.example.viewmodel.UploadInputMode
import com.example.viewmodel.UploadUiState
import com.example.viewmodel.UploadViewModel
import com.example.viewmodel.ViewerContentState
import com.example.viewmodel.ViewerViewModel
import com.google.firebase.FirebaseApp
import com.google.firebase.firestore.FirebaseFirestore
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ResponsiveUiTest {

    @get:Rule
    val composeRule = createComposeRule()

    private lateinit var context: Context

    private enum class TestScreen {
        HOME,
        SUBJECT_DOCS,
        SUBJECT_DOCS_EMPTY,
        SEARCH,
        PROFILE,
        PROFILE_STUDENT,
        STUDENT_REG,
        TERMS_GATE,
        ADMIN_CUSTOMIZE,
        ADMIN_INBOX,
        MAINTENANCE,
        NETWORK_LOW,
        UPLOAD_FILE,
        UPLOAD_NOTE_NEW_SUBJECT,
        VIEWER_NOTES,
        VIEWER_CODE,
        VIEWER_CODE_STUDENT,
        VIEWER_EXTERNAL,
        VIEWER_ERROR,
        AUTH,
    }

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        if (FirebaseApp.getApps(context).isEmpty()) {
            FirebaseApp.initializeApp(context)
        }
    }

    private fun sampleSubjects(): List<StudySubject> = StarterSubjects.defaults

    private fun sampleCards(): List<SubjectCardItem> = sampleSubjects().mapIndexed { idx, subject ->
        SubjectCardItem(
            subject = if (idx == 0) {
                subject.copy(
                    name = "Data Structures & Algorithms",
                    description = "Comprehensive lecture notes, problem sets & recursion walkthroughs",
                )
            } else {
                subject
            },
            documentCount = (idx + 1) * 4,
        )
    }

    private fun sampleDocuments(): List<StudyDocument> = listOf(
        StudyDocument(
            id = "doc_1",
            title = "Lecture 04: Dynamic Programming & Memoization Patterns",
            description = "Step-by-step walkthrough with complexity analysis and practice exercises.",
            subjectId = "python",
            subjectName = "Python",
            fileName = "dp_patterns_lecture_04.pdf",
            fileExtension = "pdf",
            mimeType = "application/pdf",
            sizeBytes = 2_450_000L,
            driveFileId = "drive_pdf_1",
            driveWebViewLink = "https://drive.google.com/file/d/drive_pdf_1/view",
            visibility = AppConfig.VISIBILITY_PUBLISHED,
            uploaderName = "Prof. Alexandros Konstantinidis",
        ),
        StudyDocument(
            id = "doc_2",
            title = "Quick Reference: Async Coroutines & Flow Operators",
            description = "Draft snippet library for structured concurrency.",
            subjectId = "kotlin",
            subjectName = "Kotlin",
            fileName = "coroutines_guide.md",
            fileExtension = "md",
            mimeType = "text/markdown",
            sizeBytes = 14_200L,
            driveFileId = "drive_md_2",
            driveWebViewLink = "https://drive.google.com/file/d/drive_md_2/view",
            visibility = AppConfig.VISIBILITY_DRAFT,
            uploaderName = "Prof. Alexandros Konstantinidis",
        ),
    )

    private fun assertWithinRootAndVisible(
        node: SemanticsNodeInteraction,
        label: String,
        scrollIntoView: Boolean = false,
        lazyScrollTag: String? = null,
        minTouchTargetDp: Float? = null,
    ): Rect {
        if (lazyScrollTag != null) {
            composeRule.onNode(hasScrollAction()).performScrollToNode(hasTestTag(lazyScrollTag))
            composeRule.waitForIdle()
        }
        if (scrollIntoView) {
            node.performScrollTo()
            composeRule.waitForIdle()
        }
        node.assertIsDisplayed()
        val rootBounds = composeRule.onRoot().fetchSemanticsNode().boundsInRoot
        val bounds = node.fetchSemanticsNode().boundsInRoot
        assertTrue(
            "$label collapsed horizontally: width=${bounds.width}",
            bounds.width > 1f,
        )
        assertTrue(
            "$label collapsed vertically: height=${bounds.height}",
            bounds.height > 1f,
        )
        assertTrue(
            "$label overflowed left edge: left=${bounds.left}, rootLeft=${rootBounds.left}",
            bounds.left >= rootBounds.left - 1.5f,
        )
        assertTrue(
            "$label overflowed right edge: right=${bounds.right}, rootRight=${rootBounds.right}",
            bounds.right <= rootBounds.right + 1.5f,
        )
        if (minTouchTargetDp != null) {
            val minPx = minTouchTargetDp * composeRule.density.density - 1.5f
            val touchBounds = node.fetchSemanticsNode().touchBoundsInRoot
            assertTrue(
                "$label touch target width too small: ${touchBounds.width}px < ${minPx}px",
                touchBounds.width >= minPx,
            )
            assertTrue(
                "$label touch target height too small: ${touchBounds.height}px < ${minPx}px",
                touchBounds.height >= minPx,
            )
        }
        return bounds
    }

    private fun runFullSuite(
        initialFontScale: Float = 1f,
        secondaryFontScale: Float? = null,
        expectSingleColumnOnLargeFont: Boolean = false,
        expectFourColumnsOnDefaultFont: Boolean = false,
    ) {
        val db = FirebaseFirestore.getInstance(context.getString(R.string.firestore_database_id))
        val uploadFileVm = UploadViewModel(CatalogRepository(db), DriveRepository()).apply {
            initForNew(sampleSubjects().first())
        }
        val uploadNoteVm = UploadViewModel(CatalogRepository(db), DriveRepository()).apply {
            initForNew(sampleSubjects().first())
            setInputMode(UploadInputMode.QUICK_NOTE)
            setCreatingNewSubject(true)
        }
        val viewerVm = ViewerViewModel(DriveRepository())

        val cacheDir = File(context.cacheDir, "study_docs").apply { mkdirs() }
        val mdDoc = sampleDocuments()[1].copy(
            id = "viewer_doc_md",
            title = "Comprehensive Kotlin Coroutines & Flow Reference",
            fileName = "coroutines_guide.md",
            fileExtension = "md",
            driveFileId = "cached_md_test",
        )
        val cachedMdFile = File(cacheDir, "${mdDoc.driveFileId}_${mdDoc.fileName}").apply {
            writeText(
                """
                # Coroutines & Flow Guide

                ## Structured Concurrency
                - Always launch coroutines within a lifecycle-aware scope such as `viewModelScope`.
                - Use `Dispatchers.IO` for blocking disk or network calls.

                ```kotlin
                suspend fun fetchCatalog(): List<String> = listOf("Python", "Kotlin")
                ```
                """.trimIndent()
            )
        }

        val ktDoc = sampleDocuments()[1].copy(
            id = "viewer_doc_kt",
            title = "Coroutine Dispatcher Helper",
            fileName = "DispatcherHelper.kt",
            fileExtension = "kt",
            mimeType = "text/x-kotlin",
            driveFileId = "cached_kt_test",
        )
        val cachedKtFile = File(cacheDir, "${ktDoc.driveFileId}_${ktDoc.fileName}").apply {
            writeText("package com.example\n\nfun greet(name: String) = \"Hello, \$name!\"")
        }

        val extDoc = sampleDocuments()[0].copy(
            id = "viewer_doc_zip",
            title = "Starter Lab Exercises Archive",
            fileName = "lab_01_starter_archive.zip",
            fileExtension = "zip",
            mimeType = "application/zip",
            driveFileId = "ext_zip_1",
        )

        val updateInfo = AppReleaseInfo(
            tagName = "v2.4.0",
            title = "CampusVault v2.4.0",
            releaseNotes = "Improved PDF zoom responsiveness, adaptive tablet rail navigation, and smaller APK bundle size.",
            apkDownloadUrl = "https://github.com/example/repo/releases/download/v2.4.0/app.apk",
            htmlUrl = "https://github.com/example/repo/releases/tag/v2.4.0",
            isNewerThanInstalled = true,
        )

        val cards = sampleCards()
        val docs = sampleDocuments()
        val subject = sampleSubjects().first().copy(
            name = "Computer Systems & Architecture",
            description = "Memory hierarchy, pipelining, assembly labs & study guides",
        )

        val sampleFolders = listOf(
            StudyFolder(
                id = "fld_1",
                subjectId = "python",
                name = "Algorithms & Recursion",
                slug = "algorithms-recursion",
                colorKey = "teal",
            )
        )
        val sampleFeedback = listOf(
            FeedbackMessage(
                id = "msg_1",
                userId = "student_1",
                senderName = "Aarav Sharma",
                senderEmail = "aarav.sharma@college.edu",
                branch = "CSE",
                category = "bug",
                message = "Please add dark mode highlight for Python tuple notes.",
                status = "open",
                appVersion = "2.3.1",
            )
        )
        val samplePortalConfig = PortalConfig(
            greetingTitle = "Midterm Prep Week",
            greetingMessage = "Welcome! All updated lecture PDFs and study guides are live inside the secure reader.",
            showGreetingPopup = true,
            termsTitle = "CampusVault Student Terms",
            termsContent = PortalConfig.DEFAULT_TERMS_CONTENT,
            termsVersion = 2L,
            maintenanceMode = false,
            maintenanceMessage = "Scheduled upgrade in progress. Back shortly!",
        )
        val sampleStudentProfile = UserProfile(
            id = "student_1",
            userId = "student_1",
            displayName = "Aarav Sharma",
            fullName = "Aarav Sharma",
            branch = "CSE",
            email = "aarav.sharma@college.edu",
            phoneNumber = "9876543210",
            address = "Block B Hostel, Room 214, Bengaluru",
            registrationCompleted = true,
            acceptedTermsVersion = 2L,
        )

        var activeScreen by mutableStateOf(TestScreen.HOME)
        var currentFontScale by mutableFloatStateOf(initialFontScale)

        composeRule.setContent {
            val baseDensity = LocalDensity.current
            CompositionLocalProvider(
                LocalDensity provides Density(
                    density = baseDensity.density,
                    fontScale = currentFontScale,
                )
            ) {
                CampusVaultTheme {
                    when (activeScreen) {
                        TestScreen.HOME -> SubjectsHomeScreen(
                            displayName = "Dr. Bharath Krishna Subramanian",
                            isAdmin = true,
                            searchQuery = "",
                            onSearchChange = {},
                            subjectCardsState = UiState.Success(cards),
                            onSubjectClick = {},
                            onUploadClick = {},
                            onRetry = {},
                            portalConfig = samplePortalConfig,
                        )
                        TestScreen.SUBJECT_DOCS -> SubjectDocumentsScreen(
                            subject = subject,
                            documents = docs,
                            folders = sampleFolders,
                            isAdmin = true,
                            onBack = {},
                            onOpenDocument = {},
                            onUploadToSubject = { _, _ -> },
                            onEditDocument = {},
                            onToggleVisibility = {},
                            onDeleteDocument = {},
                            onCreateFolder = { _, _, _ -> },
                        )
                        TestScreen.SUBJECT_DOCS_EMPTY -> SubjectDocumentsScreen(
                            subject = subject,
                            documents = emptyList(),
                            folders = emptyList(),
                            isAdmin = true,
                            onBack = {},
                            onOpenDocument = {},
                            onUploadToSubject = { _, _ -> },
                            onEditDocument = {},
                            onToggleVisibility = {},
                            onDeleteDocument = {},
                        )
                        TestScreen.SEARCH -> SearchScreen(
                            query = "",
                            onQueryChange = {},
                            documentsState = UiState.Success(docs),
                            subjects = sampleSubjects(),
                            isAdmin = true,
                            onOpenDocument = {},
                            onEditDocument = {},
                            onToggleVisibility = {},
                            onDeleteDocument = {},
                        )
                        TestScreen.PROFILE -> ProfileScreen(
                            displayName = "Alexandros Emmanuel Konstantinidis",
                            email = "alexandros.konstantinidis@university.edu",
                            photoUrl = null,
                            isAdmin = true,
                            driveConnected = true,
                            subjectCount = 8,
                            documentCount = 42,
                            currentVersion = "2.3.1",
                            configuredGithubRepo = "Bharathkrishna/Learn-Programming-",
                            updateState = UpdateCheckState.UpdateAvailable(updateInfo),
                            onCheckForUpdates = {},
                            onDownloadUpdate = {},
                            onConnectDrive = {},
                            onSignOut = {},
                            portalConfig = samplePortalConfig,
                            apkDownloadState = ApkDownloadState.Downloading(
                                tagName = "v2.4.0",
                                progressFraction = 0.62f,
                                downloadedBytes = 6_200_000L,
                                totalBytes = 10_000_000L,
                            ),
                            openFeedbackCount = 1,
                        )
                        TestScreen.PROFILE_STUDENT -> ProfileScreen(
                            displayName = "Aarav Sharma",
                            email = "aarav.sharma@college.edu",
                            photoUrl = null,
                            isAdmin = false,
                            driveConnected = false,
                            subjectCount = 8,
                            documentCount = 42,
                            currentVersion = "2.3.1",
                            configuredGithubRepo = "Bharathkrishna/Learn-Programming-",
                            updateState = UpdateCheckState.Idle,
                            onCheckForUpdates = {},
                            onDownloadUpdate = {},
                            onConnectDrive = {},
                            onSignOut = {},
                            userProfile = sampleStudentProfile,
                            portalConfig = samplePortalConfig,
                        )
                        TestScreen.STUDENT_REG -> StudentRegistrationScreen(
                            initialFullName = "Aarav Sharma",
                            initialBranch = "CSE",
                            initialEmail = "aarav.sharma@college.edu",
                            initialPhoneNumber = "9876543210",
                            initialAddress = "Hostel Block B",
                            isEditingExisting = false,
                            onSaveRegistration = { _, _, _, _, _ -> Result.success(Unit) },
                            onSignOut = {},
                        )
                        TestScreen.TERMS_GATE -> TermsConditionsScreen(
                            portalConfig = samplePortalConfig,
                            requireAcceptance = true,
                            onAcceptTerms = { Result.success(Unit) },
                            onDeclineSignOut = {},
                        )
                        TestScreen.ADMIN_CUSTOMIZE -> AdminPortalSettingsScreen(
                            currentConfig = samplePortalConfig,
                            onSaveConfig = { _, _, _, _, _, _, _, _ -> Result.success(Unit) },
                            onBack = {},
                        )
                        TestScreen.ADMIN_INBOX -> AdminFeedbackInboxScreen(
                            messages = sampleFeedback,
                            onMarkReviewed = {},
                            onDeleteMessage = {},
                            onBack = {},
                        )
                        TestScreen.MAINTENANCE -> MaintenanceScreen(
                            message = "Scheduled upgrade in progress. Back shortly!",
                            onSignOut = {},
                        )
                        TestScreen.NETWORK_LOW -> NetworkStatusBanner(
                            quality = NetworkQuality.LOW,
                        )
                        TestScreen.UPLOAD_FILE -> UploadScreen(
                            uiState = uploadFileVm.uiState.value,
                            viewModel = uploadFileVm,
                            availableSubjects = sampleSubjects(),
                            availableFolders = sampleFolders,
                            onDriveAuthorized = {},
                            onBack = {},
                            onCompleted = {},
                        )
                        TestScreen.UPLOAD_NOTE_NEW_SUBJECT -> UploadScreen(
                            uiState = uploadNoteVm.uiState.value,
                            viewModel = uploadNoteVm,
                            availableSubjects = sampleSubjects(),
                            availableFolders = sampleFolders,
                            onDriveAuthorized = {},
                            onBack = {},
                            onCompleted = {},
                        )
                        TestScreen.VIEWER_NOTES -> ViewerScreen(
                            document = mdDoc,
                            viewerState = ViewerContentState.NotesReady(cachedMdFile, cachedMdFile.readText()),
                            viewModel = viewerVm,
                            isAdmin = false,
                            onBack = {},
                        )
                        TestScreen.VIEWER_CODE -> ViewerScreen(
                            document = ktDoc,
                            viewerState = ViewerContentState.CodeReady(cachedKtFile, cachedKtFile.readText(), "kt"),
                            viewModel = viewerVm,
                            isAdmin = true,
                            onBack = {},
                        )
                        TestScreen.VIEWER_CODE_STUDENT -> ViewerScreen(
                            document = ktDoc,
                            viewerState = ViewerContentState.CodeReady(cachedKtFile, cachedKtFile.readText(), "kt"),
                            viewModel = viewerVm,
                            isAdmin = false,
                            onBack = {},
                        )
                        TestScreen.VIEWER_EXTERNAL -> ViewerScreen(
                            document = extDoc,
                            viewerState = ViewerContentState.ExternalReady(null, "Open in Google Drive."),
                            viewModel = viewerVm,
                            isAdmin = false,
                            onBack = {},
                        )
                        TestScreen.VIEWER_ERROR -> ViewerScreen(
                            document = extDoc,
                            viewerState = ViewerContentState.Error(
                                "This file isn't shared for public viewing in Google Drive yet or the connection timed out."
                            ),
                            viewModel = viewerVm,
                            isAdmin = false,
                            onBack = {},
                        )
                        TestScreen.AUTH -> AuthScreen(onAuthSuccess = {})
                    }
                }
            }
        }
        composeRule.waitForIdle()

        fun assertAllScreensForScale(scale: Float) {
            currentFontScale = scale

            // 1. SubjectsHomeScreen
            activeScreen = TestScreen.HOME
            composeRule.waitForIdle()
            assertWithinRootAndVisible(composeRule.onNodeWithText("Pick a subject"), "Home headline (scale=$scale)")
            assertWithinRootAndVisible(
                composeRule.onNodeWithTag("opening_greeting_card"),
                "Opening greeting banner (scale=$scale)",
            )
            assertWithinRootAndVisible(composeRule.onNodeWithTag("home_search_input"), "Home search field (scale=$scale)")
            assertWithinRootAndVisible(
                composeRule.onNodeWithTag("admin_upload_fab"),
                "Admin upload FAB (scale=$scale)",
                minTouchTargetDp = 48f,
            )
            val card1 = assertWithinRootAndVisible(
                composeRule.onNodeWithTag("subject_card_python"),
                "Python subject card (scale=$scale)",
            )
            val card2 = assertWithinRootAndVisible(
                composeRule.onNodeWithTag("subject_card_java"),
                "Java subject card (scale=$scale)",
            )
            if (expectSingleColumnOnLargeFont && scale >= 1.6f) {
                assertTrue(
                    "Expected 1-column stack at narrow width + high fontScale, got card1=$card1, card2=$card2",
                    card2.top >= card1.bottom - 1f,
                )
            }
            if (expectFourColumnsOnDefaultFont && scale == 1f) {
                val card4 = assertWithinRootAndVisible(
                    composeRule.onNodeWithTag("subject_card_sql"),
                    "SQL subject card (scale=$scale)",
                )
                assertTrue(
                    "Expected 4 cards in first row on tablet, got card1.top=${card1.top}, card4.top=${card4.top}",
                    kotlin.math.abs(card4.top - card1.top) < 5f,
                )
            }

            // 2. SubjectDocumentsScreen (with docs)
            activeScreen = TestScreen.SUBJECT_DOCS
            composeRule.waitForIdle()
            assertWithinRootAndVisible(
                composeRule.onNodeWithTag("subject_back_button"),
                "Subject back button (scale=$scale)",
                minTouchTargetDp = 48f,
            )
            assertWithinRootAndVisible(
                composeRule.onNodeWithText("Computer Systems & Architecture"),
                "Subject banner title (scale=$scale)",
            )
            assertWithinRootAndVisible(
                composeRule.onNodeWithTag("subject_search_input"),
                "Subject docs search (scale=$scale)",
            )
            assertWithinRootAndVisible(
                composeRule.onNodeWithTag("folder_card_fld_1"),
                "Folder card fld_1 (scale=$scale)",
                lazyScrollTag = "folder_card_fld_1",
            )
            assertWithinRootAndVisible(
                composeRule.onNodeWithTag("document_card_doc_1"),
                "Document card doc_1 (scale=$scale)",
                lazyScrollTag = "document_card_doc_1",
            )
            assertWithinRootAndVisible(
                composeRule.onNodeWithTag("subject_upload_fab"),
                "Subject upload FAB (scale=$scale)",
                minTouchTargetDp = 48f,
            )

            // 3. SubjectDocumentsScreen (empty state)
            activeScreen = TestScreen.SUBJECT_DOCS_EMPTY
            composeRule.waitForIdle()
            assertWithinRootAndVisible(
                composeRule.onNodeWithTag("empty_subject_upload_button"),
                "Empty state upload button (scale=$scale)",
                lazyScrollTag = "empty_subject_upload_button",
                minTouchTargetDp = 48f,
            )

            // 4. SearchScreen
            activeScreen = TestScreen.SEARCH
            composeRule.waitForIdle()
            assertWithinRootAndVisible(composeRule.onNodeWithText("Search materials"), "Search title (scale=$scale)")
            assertWithinRootAndVisible(composeRule.onNodeWithTag("all_search_input"), "Search input (scale=$scale)")
            assertWithinRootAndVisible(
                composeRule.onNodeWithTag("document_card_doc_1"),
                "Search result doc_1 (scale=$scale)",
                lazyScrollTag = "document_card_doc_1",
            )

            // 5. ProfileScreen (Admin + Animated APK download progress + Feedback inbox button)
            activeScreen = TestScreen.PROFILE
            composeRule.waitForIdle()
            assertWithinRootAndVisible(composeRule.onNodeWithText("Profile"), "Profile title (scale=$scale)")
            assertWithinRootAndVisible(
                composeRule.onNodeWithText("Alexandros Emmanuel Konstantinidis"),
                "Long profile name (scale=$scale)",
            )
            assertWithinRootAndVisible(
                composeRule.onNodeWithTag("admin_customize_portal_button"),
                "Admin customize greeting & terms button (scale=$scale)",
                lazyScrollTag = "admin_customize_portal_button",
                minTouchTargetDp = 48f,
            )
            assertWithinRootAndVisible(
                composeRule.onNodeWithTag("admin_feedback_inbox_button"),
                "Admin feedback inbox button (scale=$scale)",
                lazyScrollTag = "admin_feedback_inbox_button",
                minTouchTargetDp = 48f,
            )
            assertWithinRootAndVisible(
                composeRule.onNodeWithTag("view_terms_button"),
                "Read Terms button (scale=$scale)",
                lazyScrollTag = "view_terms_button",
                minTouchTargetDp = 48f,
            )
            assertWithinRootAndVisible(
                composeRule.onNodeWithTag("apk_download_progress"),
                "Animated APK download progress (scale=$scale)",
                lazyScrollTag = "apk_download_progress",
            )
            assertWithinRootAndVisible(
                composeRule.onNodeWithTag("sign_out_button"),
                "Sign out button (scale=$scale)",
                lazyScrollTag = "sign_out_button",
                minTouchTargetDp = 48f,
            )

            // 5b. ProfileScreen (Student + Feedback button)
            activeScreen = TestScreen.PROFILE_STUDENT
            composeRule.waitForIdle()
            assertWithinRootAndVisible(
                composeRule.onNodeWithTag("student_details_card"),
                "Student details card (scale=$scale)",
                lazyScrollTag = "student_details_card",
            )
            assertWithinRootAndVisible(
                composeRule.onNodeWithTag("edit_student_details_button"),
                "Edit student details button (scale=$scale)",
                lazyScrollTag = "edit_student_details_button",
                minTouchTargetDp = 48f,
            )
            assertWithinRootAndVisible(
                composeRule.onNodeWithTag("student_feedback_button"),
                "Student feedback button (scale=$scale)",
                lazyScrollTag = "student_feedback_button",
                minTouchTargetDp = 48f,
            )

            // 5c. StudentRegistrationScreen
            activeScreen = TestScreen.STUDENT_REG
            composeRule.waitForIdle()
            assertWithinRootAndVisible(
                composeRule.onNodeWithTag("reg_name_input"),
                "Student name input (scale=$scale)",
                scrollIntoView = true,
            )
            assertWithinRootAndVisible(
                composeRule.onNodeWithTag("reg_branch_input"),
                "Student branch input (scale=$scale)",
                scrollIntoView = true,
            )
            assertWithinRootAndVisible(
                composeRule.onNodeWithTag("reg_email_input"),
                "Student mail input (scale=$scale)",
                scrollIntoView = true,
            )
            assertWithinRootAndVisible(
                composeRule.onNodeWithTag("reg_phone_input"),
                "Student phone input (scale=$scale)",
                scrollIntoView = true,
            )
            assertWithinRootAndVisible(
                composeRule.onNodeWithTag("reg_address_input"),
                "Student address input (scale=$scale)",
                scrollIntoView = true,
            )
            assertWithinRootAndVisible(
                composeRule.onNodeWithTag("reg_submit_button"),
                "Registration submit button (scale=$scale)",
                scrollIntoView = true,
                minTouchTargetDp = 48f,
            )

            // 5d. TermsConditionsScreen (Acceptance Gate)
            activeScreen = TestScreen.TERMS_GATE
            composeRule.waitForIdle()
            val hasOuterTermsScroll = composeRule.onAllNodesWithTag("terms_outer_scroll")
                .fetchSemanticsNodes().isNotEmpty()
            if (hasOuterTermsScroll) {
                composeRule.onNodeWithTag("terms_accept_button").performScrollTo()
                composeRule.waitForIdle()
            }
            composeRule.onNodeWithTag("terms_accept_button").assertIsNotEnabled()
            if (hasOuterTermsScroll) {
                composeRule.onNodeWithTag("terms_agree_checkbox").performScrollTo()
                composeRule.waitForIdle()
            }
            composeRule.onNodeWithTag("terms_agree_checkbox").performClick()
            composeRule.waitForIdle()
            if (hasOuterTermsScroll) {
                composeRule.onNodeWithTag("terms_accept_button").performScrollTo()
                composeRule.waitForIdle()
            }
            composeRule.onNodeWithTag("terms_accept_button").assertIsEnabled()
            assertWithinRootAndVisible(
                composeRule.onNodeWithTag("terms_accept_button"),
                "Terms accept button (scale=$scale)",
                scrollIntoView = hasOuterTermsScroll,
                minTouchTargetDp = 48f,
            )
            assertWithinRootAndVisible(
                composeRule.onNodeWithTag("terms_decline_button"),
                "Terms decline button (scale=$scale)",
                scrollIntoView = hasOuterTermsScroll,
                minTouchTargetDp = 48f,
            )

            // 5e. AdminPortalSettingsScreen (+ maintenance switch & message)
            activeScreen = TestScreen.ADMIN_CUSTOMIZE
            composeRule.waitForIdle()
            assertWithinRootAndVisible(
                composeRule.onNodeWithTag("admin_portal_back_button"),
                "Admin portal back button (scale=$scale)",
                minTouchTargetDp = 48f,
            )
            assertWithinRootAndVisible(
                composeRule.onNodeWithTag("admin_maintenance_switch"),
                "Admin maintenance switch (scale=$scale)",
                scrollIntoView = true,
            )
            assertWithinRootAndVisible(
                composeRule.onNodeWithTag("admin_maintenance_message_input"),
                "Admin maintenance message input (scale=$scale)",
                scrollIntoView = true,
            )
            assertWithinRootAndVisible(
                composeRule.onNodeWithTag("admin_greeting_title_input"),
                "Admin greeting title input (scale=$scale)",
                scrollIntoView = true,
            )
            assertWithinRootAndVisible(
                composeRule.onNodeWithTag("admin_terms_content_input"),
                "Admin terms content input (scale=$scale)",
                scrollIntoView = true,
            )
            assertWithinRootAndVisible(
                composeRule.onNodeWithTag("admin_save_portal_button"),
                "Admin save portal button (scale=$scale)",
                scrollIntoView = true,
                minTouchTargetDp = 48f,
            )

            // 5f. AdminFeedbackInboxScreen
            activeScreen = TestScreen.ADMIN_INBOX
            composeRule.waitForIdle()
            assertWithinRootAndVisible(
                composeRule.onNodeWithTag("admin_inbox_back_button"),
                "Admin inbox back button (scale=$scale)",
                minTouchTargetDp = 48f,
            )
            assertWithinRootAndVisible(
                composeRule.onNodeWithTag("feedback_item_msg_1"),
                "Feedback item msg_1 (scale=$scale)",
                lazyScrollTag = "feedback_item_msg_1",
            )

            // 5g. MaintenanceScreen
            activeScreen = TestScreen.MAINTENANCE
            composeRule.waitForIdle()
            assertWithinRootAndVisible(
                composeRule.onNodeWithTag("maintenance_custom_message"),
                "Maintenance message card (scale=$scale)",
                scrollIntoView = true,
            )
            assertWithinRootAndVisible(
                composeRule.onNodeWithTag("maintenance_sign_out_button"),
                "Maintenance sign out button (scale=$scale)",
                scrollIntoView = true,
                minTouchTargetDp = 48f,
            )

            // 5h. NetworkStatusBanner
            activeScreen = TestScreen.NETWORK_LOW
            composeRule.waitForIdle()
            assertWithinRootAndVisible(
                composeRule.onNodeWithTag("network_low_banner"),
                "Low internet animated banner (scale=$scale)",
            )

            // 6. UploadScreen (File mode + Folder dropdown)
            activeScreen = TestScreen.UPLOAD_FILE
            composeRule.waitForIdle()
            assertWithinRootAndVisible(
                composeRule.onNodeWithTag("mode_file_button"),
                "Mode file button (scale=$scale)",
                minTouchTargetDp = 48f,
            )
            assertWithinRootAndVisible(
                composeRule.onNodeWithTag("mode_note_button"),
                "Mode note button (scale=$scale)",
                minTouchTargetDp = 48f,
            )
            assertWithinRootAndVisible(
                composeRule.onNodeWithTag("folder_dropdown"),
                "Folder dropdown field (scale=$scale)",
                scrollIntoView = true,
            )
            assertWithinRootAndVisible(
                composeRule.onNodeWithTag("pick_file_surface"),
                "File picker surface (scale=$scale)",
                scrollIntoView = true,
            )
            assertWithinRootAndVisible(
                composeRule.onNodeWithTag("submit_upload_button"),
                "Submit upload button (scale=$scale)",
                scrollIntoView = true,
                minTouchTargetDp = 48f,
            )

            // 7. UploadScreen (Quick Note + Create New Subject)
            activeScreen = TestScreen.UPLOAD_NOTE_NEW_SUBJECT
            composeRule.waitForIdle()
            assertWithinRootAndVisible(
                composeRule.onNodeWithTag("quick_note_input"),
                "Quick note input (scale=$scale)",
                scrollIntoView = true,
            )
            assertWithinRootAndVisible(
                composeRule.onNodeWithTag("toggle_new_subject_button"),
                "Toggle new subject pill (scale=$scale)",
                scrollIntoView = true,
                minTouchTargetDp = 48f,
            )
            assertWithinRootAndVisible(
                composeRule.onNodeWithTag("new_subject_name_input"),
                "New subject name input (scale=$scale)",
                scrollIntoView = true,
            )
            assertWithinRootAndVisible(
                composeRule.onNodeWithTag("submit_upload_button"),
                "Note submit button (scale=$scale)",
                scrollIntoView = true,
                minTouchTargetDp = 48f,
            )

            // 8. ViewerScreen (In-app only: no Info "i", no Reload, no Drive top button)
            activeScreen = TestScreen.VIEWER_NOTES
            composeRule.waitForIdle()
            assertWithinRootAndVisible(
                composeRule.onNodeWithTag("viewer_back_button"),
                "Viewer back button (scale=$scale)",
                minTouchTargetDp = 48f,
            )
            composeRule.onNodeWithTag("viewer_external_button").assertDoesNotExist()
            composeRule.onNodeWithTag("viewer_info_button").assertDoesNotExist()
            composeRule.onNodeWithTag("viewer_refresh_button").assertDoesNotExist()
            assertWithinRootAndVisible(
                composeRule.onNodeWithText("Coroutines & Flow Guide"),
                "Notes heading (scale=$scale)",
            )

            // 9. ViewerScreen (Code - Admin allows copy)
            activeScreen = TestScreen.VIEWER_CODE
            composeRule.waitForIdle()
            assertWithinRootAndVisible(
                composeRule.onNodeWithTag("code_wrap_toggle"),
                "Code wrap toggle (scale=$scale)",
                minTouchTargetDp = 48f,
            )
            assertWithinRootAndVisible(
                composeRule.onNodeWithTag("code_copy_button"),
                "Code copy button (scale=$scale)",
                minTouchTargetDp = 48f,
            )

            // 9b. ViewerScreen (Code - Student hides copy & Drive button)
            activeScreen = TestScreen.VIEWER_CODE_STUDENT
            composeRule.waitForIdle()
            composeRule.onNodeWithTag("code_copy_button").assertDoesNotExist()
            composeRule.onNodeWithTag("viewer_external_button").assertDoesNotExist()

            // 10. ViewerScreen (Strict in-app only message when external/unsupported)
            activeScreen = TestScreen.VIEWER_EXTERNAL
            composeRule.waitForIdle()
            assertWithinRootAndVisible(
                composeRule.onNodeWithText("lab_01_starter_archive.zip"),
                "External fallback file name (scale=$scale)",
            )
            assertTrue(
                "Strict in-app fallback should disable external browser previews",
                composeRule.onAllNodesWithText(
                    "Documents open strictly inside the CampusVault in-app preview. This file type cannot be rendered inline and external browser previews are disabled."
                ).fetchSemanticsNodes().isNotEmpty(),
            )

            // 11. ViewerScreen (Error state FlowRow buttons)
            activeScreen = TestScreen.VIEWER_ERROR
            composeRule.waitForIdle()
            assertWithinRootAndVisible(
                composeRule.onNodeWithTag("viewer_retry_button"),
                "Viewer retry button (scale=$scale)",
                scrollIntoView = true,
                minTouchTargetDp = 48f,
            )

            // 12. AuthScreen
            activeScreen = TestScreen.AUTH
            composeRule.waitForIdle()
            assertWithinRootAndVisible(
                composeRule.onNodeWithText("Every subject.\nOne vibrant study hub."),
                "Auth headline (scale=$scale)",
                scrollIntoView = true,
            )
            assertWithinRootAndVisible(
                composeRule.onNodeWithTag("google_sign_in_button"),
                "Google Sign-In button (scale=$scale)",
                scrollIntoView = true,
                minTouchTargetDp = 48f,
            )
        }

        assertAllScreensForScale(initialFontScale)
        if (secondaryFontScale != null) {
            assertAllScreensForScale(secondaryFontScale)
        }
    }

    @Test
    @Config(sdk = [36], qualifiers = "w320dp-h568dp-mdpi")
    fun width320dp_mdpi_defaultAndLargeFont180_allScreensFitCleanly() {
        runFullSuite(
            initialFontScale = 1.0f,
            secondaryFontScale = 1.8f,
            expectSingleColumnOnLargeFont = true,
        )
    }

    @Test
    @Config(sdk = [36], qualifiers = "w360dp-h780dp-xhdpi")
    fun width360dp_xhdpi_defaultAndLargeFont180_allScreensFitCleanly() {
        runFullSuite(
            initialFontScale = 1.0f,
            secondaryFontScale = 1.8f,
        )
    }

    @Test
    @Config(sdk = [36], qualifiers = "w393dp-h851dp-xxhdpi")
    fun width393dp_xxhdpi_allScreensFitCleanly() {
        runFullSuite(initialFontScale = 1.0f)
    }

    @Test
    @Config(sdk = [36], qualifiers = "w432dp-h960dp-xxxhdpi")
    fun width432dp_xxxhdpi_defaultAndLargeFont180_allScreensFitCleanly() {
        runFullSuite(
            initialFontScale = 1.0f,
            secondaryFontScale = 1.8f,
        )
    }

    @Test
    @Config(sdk = [36], qualifiers = "w640dp-h360dp-land-xhdpi")
    fun landscapeShortHeight360dp_allScreensAccessible() {
        runFullSuite(
            initialFontScale = 1.0f,
            secondaryFontScale = 1.5f,
        )
    }

    @Test
    @Config(sdk = [36], qualifiers = "w840dp-h900dp-xhdpi")
    fun tabletExpanded840dp_fourColumnGridAndCenteredContainers() {
        runFullSuite(
            initialFontScale = 1.0f,
            expectFourColumnsOnDefaultFont = true,
        )
    }

    @Test
    @Config(sdk = [36], qualifiers = "w320dp-h568dp-mdpi")
    fun studentFeedbackDialog_320dp_rendersAndHasAccessibleSendButton() {
        val sampleFeedback = listOf(
            FeedbackMessage(
                id = "msg_1",
                userId = "student_1",
                senderName = "Aarav Sharma",
                senderEmail = "aarav.sharma@college.edu",
                branch = "CSE",
                category = "bug",
                message = "Please add dark mode highlight for Python tuple notes.",
                status = "open",
                appVersion = "2.3.1",
            )
        )
        composeRule.setContent {
            CampusVaultTheme {
                StudentFeedbackDialog(
                    recentMessages = sampleFeedback,
                    onDismiss = {},
                    onSubmit = { _, _ -> Result.success(Unit) },
                )
            }
        }
        composeRule.onNodeWithTag("feedback_message_input").assertIsDisplayed()
        composeRule.onNodeWithTag("feedback_send_button").assertIsDisplayed()
    }

    @Test
    @Config(sdk = [36], qualifiers = "w320dp-h568dp-mdpi")
    fun profileScreen_readyToInstall_showsInstallNowAndInstallLater() {
        val sampleApk = File(context.cacheDir, "updates/sample_v2_4_0.apk").apply {
            parentFile?.mkdirs()
            writeText("apk")
        }
        val release = AppReleaseInfo(
            tagName = "v2.4.0",
            title = "CampusVault v2.4.0",
            releaseNotes = "In-app update.",
            apkDownloadUrl = "https://github.com/example/repo/releases/download/v2.4.0/app.apk",
            htmlUrl = "https://github.com/example/repo/releases/tag/v2.4.0",
            isNewerThanInstalled = true,
        )
        composeRule.setContent {
            CampusVaultTheme {
                ProfileScreen(
                    displayName = "Aarav Sharma",
                    email = "aarav.sharma@college.edu",
                    photoUrl = null,
                    isAdmin = false,
                    driveConnected = false,
                    subjectCount = 8,
                    documentCount = 12,
                    currentVersion = "2.3.1",
                    configuredGithubRepo = "Bharathkrishna/Learn-Programming-",
                    updateState = UpdateCheckState.UpdateAvailable(release),
                    apkDownloadState = ApkDownloadState.ReadyToInstall(sampleApk, "v2.4.0"),
                    onCheckForUpdates = {},
                    onDownloadUpdate = {},
                    onConnectDrive = {},
                    onSignOut = {},
                )
            }
        }
        assertWithinRootAndVisible(
            composeRule.onNodeWithTag("profile_install_apk_button"),
            "Install Now button",
            lazyScrollTag = "profile_install_apk_button",
            minTouchTargetDp = 48f,
        )
        assertWithinRootAndVisible(
            composeRule.onNodeWithTag("profile_install_later_button"),
            "Install Later button",
            lazyScrollTag = "profile_install_later_button",
            minTouchTargetDp = 48f,
        )
    }

    @Test
    @Config(sdk = [36], qualifiers = "w320dp-h568dp-mdpi")
    fun subjectDocumentsScreen_withClipboardBar_320dp_fitsCleanly() {
        val docs = sampleDocuments()
        val subject = sampleSubjects().first()
        val folders = listOf(
            StudyFolder(
                id = "python__60-days-python",
                subjectId = subject.id,
                name = "60 Days Python Learning Plan",
                slug = "60-days-python",
                colorKey = "teal",
            )
        )
        composeRule.setContent {
            CampusVaultTheme {
                SubjectDocumentsScreen(
                    subject = subject,
                    documents = docs,
                    folders = folders,
                    isAdmin = true,
                    clipboardItem = FileClipboardItem(docs.first(), FileClipboardAction.CUT),
                    allSubjects = sampleSubjects(),
                    allFolders = folders,
                    onBack = {},
                    onOpenDocument = {},
                    onUploadToSubject = { _, _ -> },
                    onEditDocument = {},
                    onToggleVisibility = {},
                    onDeleteDocument = {},
                )
            }
        }
        assertWithinRootAndVisible(
            composeRule.onNodeWithTag("clipboard_bar"),
            "Clipboard bar",
        )
        assertWithinRootAndVisible(
            composeRule.onNodeWithTag("clipboard_paste_button"),
            "Clipboard paste button",
            minTouchTargetDp = 48f,
        )
        assertWithinRootAndVisible(
            composeRule.onNodeWithTag("clipboard_cancel_button"),
            "Clipboard cancel button",
            minTouchTargetDp = 48f,
        )
    }

    @Test
    @Config(sdk = [36], qualifiers = "w320dp-h568dp-mdpi")
    fun moveDocumentDialog_320dp_rendersAndConfirmAccessible() {
        val subjects = sampleSubjects()
        val folders = listOf(
            StudyFolder(
                id = "python__60-days",
                subjectId = "python",
                name = "60 Days Python Learning Plan",
                slug = "60-days",
                colorKey = "teal",
            )
        )
        composeRule.setContent {
            CampusVaultTheme {
                MoveDocumentDialog(
                    document = sampleDocuments().first(),
                    subjects = subjects,
                    folders = folders,
                    onDismiss = {},
                    onConfirmMove = { _, _ -> },
                )
            }
        }
        composeRule.onNodeWithTag("move_subject_dropdown").assertIsDisplayed()
        composeRule.onNodeWithTag("move_folder_dropdown").assertIsDisplayed()
        composeRule.onNodeWithTag("confirm_move_document_button").assertIsDisplayed()
    }

    @Test
    @Config(sdk = [36], qualifiers = "w320dp-h568dp-mdpi")
    fun uploadScreen_multiFileQueue_defaultAndRename_320dp_fitsCleanly() {
        val db = FirebaseFirestore.getInstance(context.getString(R.string.firestore_database_id))
        val vm = UploadViewModel(CatalogRepository(db), DriveRepository())
        val queued = listOf(
            PendingUploadFile(
                uri = android.net.Uri.parse("content://test/day01.pdf"),
                originalFileName = "Day01_Introduction_to_Python.pdf",
                customTitle = "Day01 Introduction to Python",
                mimeType = "application/pdf",
                sizeBytes = 105_700L,
                useDefaultName = true,
            ),
            PendingUploadFile(
                uri = android.net.Uri.parse("content://test/day02.pdf"),
                originalFileName = "Day02_Variables.pdf",
                customTitle = "Variables & Data Types",
                mimeType = "application/pdf",
                sizeBytes = 240_000L,
                useDefaultName = false,
            ),
        )
        val uiState = UploadUiState(
            inputMode = UploadInputMode.FILE,
            selectedFiles = queued,
            selectedFileUri = queued.first().uri,
            selectedFileName = queued.first().originalFileName,
            selectedFileMimeType = queued.first().mimeType,
            selectedFileSize = queued.first().sizeBytes,
            selectedSubject = sampleSubjects().first(),
        )
        composeRule.setContent {
            CampusVaultTheme {
                UploadScreen(
                    uiState = uiState,
                    viewModel = vm,
                    availableSubjects = sampleSubjects(),
                    onDriveAuthorized = {},
                    onBack = {},
                    onCompleted = {},
                )
            }
        }
        assertWithinRootAndVisible(
            composeRule.onNodeWithTag("queued_file_card_0"),
            "Queued file card 0",
            scrollIntoView = true,
        )
        assertWithinRootAndVisible(
            composeRule.onNodeWithTag("file_default_name_chip_0"),
            "Default name chip 0",
            scrollIntoView = true,
            minTouchTargetDp = 48f,
        )
        assertWithinRootAndVisible(
            composeRule.onNodeWithTag("file_rename_input_1"),
            "Custom rename input 1",
            scrollIntoView = true,
        )
        assertWithinRootAndVisible(
            composeRule.onNodeWithTag("submit_upload_button"),
            "Multi-file upload button",
            scrollIntoView = true,
            minTouchTargetDp = 48f,
        )
    }

    @Test
    @Config(sdk = [36], qualifiers = "w320dp-h568dp-mdpi")
    fun subjectDocumentsScreen_multiSelectMode_320dp_showsFloatingActionBar() {
        val docs = sampleDocuments()
        val subject = sampleSubjects().first()
        composeRule.setContent {
            CampusVaultTheme {
                SubjectDocumentsScreen(
                    subject = subject,
                    documents = docs,
                    folders = emptyList(),
                    isAdmin = true,
                    onBack = {},
                    onOpenDocument = {},
                    onUploadToSubject = { _, _ -> },
                    onEditDocument = {},
                    onToggleVisibility = {},
                    onDeleteDocument = {},
                    onCopyDocuments = {},
                    onCutDocuments = {},
                    onMoveDocuments = { _, _, _ -> },
                    onSetVisibilityBulk = { _, _ -> },
                    onDeleteDocuments = {},
                )
            }
        }
        assertWithinRootAndVisible(
            composeRule.onNodeWithTag("toggle_multi_select_button"),
            "Select toggle button",
            lazyScrollTag = "toggle_multi_select_button",
            minTouchTargetDp = 48f,
        )
        composeRule.onNodeWithTag("toggle_multi_select_button").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("document_card_doc_1").performClick()
        composeRule.waitForIdle()
        assertWithinRootAndVisible(
            composeRule.onNodeWithTag("multi_select_action_bar"),
            "Floating multi-select action bar",
        )
        assertWithinRootAndVisible(
            composeRule.onNodeWithTag("multi_select_all_button"),
            "Multi-select All button",
            minTouchTargetDp = 48f,
        )
        assertWithinRootAndVisible(
            composeRule.onNodeWithTag("multi_select_close_button"),
            "Multi-select Close button",
            minTouchTargetDp = 48f,
        )
        listOf(
            "multi_copy_button",
            "multi_cut_button",
            "multi_move_button",
            "multi_visibility_button",
            "multi_delete_button",
        ).forEach { tag ->
            composeRule.onNodeWithTag(tag).performScrollTo()
            composeRule.waitForIdle()
            assertWithinRootAndVisible(
                composeRule.onNodeWithTag(tag),
                "Action button $tag",
                minTouchTargetDp = 48f,
            )
        }
    }

    @Test
    @Config(sdk = [36], qualifiers = "w320dp-h568dp-mdpi")
    fun shareInvite_adminAndStudent_320dp_allControlsAccessible() {
        composeRule.setContent {
            CampusVaultTheme {
                ProfileScreen(
                    displayName = "Aarav Sharma",
                    email = "aarav.sharma@college.edu",
                    photoUrl = null,
                    isAdmin = false,
                    driveConnected = false,
                    subjectCount = 6,
                    documentCount = 18,
                    currentVersion = "1.0.5",
                    configuredGithubRepo = "Bharathkrishna/Learn-Programming-",
                    syncedVersionLabel = "v1.0.6",
                    updateState = UpdateCheckState.Idle,
                    onCheckForUpdates = {},
                    onDownloadUpdate = {},
                    onConnectDrive = {},
                    onSignOut = {},
                    onShareInvite = {},
                    onCopyInviteLink = {},
                    onOpenDownloadPage = {},
                )
            }
        }
        assertWithinRootAndVisible(
            composeRule.onNodeWithTag("share_invite_button"),
            "Share App & Invite button",
            lazyScrollTag = "share_invite_button",
            minTouchTargetDp = 48f,
        )
        assertWithinRootAndVisible(
            composeRule.onNodeWithTag("copy_invite_link_button"),
            "Copy Download Link button",
            lazyScrollTag = "copy_invite_link_button",
            minTouchTargetDp = 48f,
        )
        assertWithinRootAndVisible(
            composeRule.onNodeWithTag("open_download_page_button"),
            "Open Download Page button",
            lazyScrollTag = "open_download_page_button",
            minTouchTargetDp = 48f,
        )

        val links = com.example.data.UpdateRepository.buildShareLinksForRepo(
            repoSlug = "https://github.com/Bharathkrishna/Learn-Programming-.git",
            currentVersion = "1.0.5",
            latestRelease = AppReleaseInfo(
                tagName = "v1.0.6",
                title = "CampusVault v1.0.6",
                releaseNotes = "New features",
                apkDownloadUrl = "https://github.com/Bharathkrishna/Learn-Programming-/releases/download/v1.0.6/app.apk",
                htmlUrl = "https://github.com/Bharathkrishna/Learn-Programming-/releases/tag/v1.0.6",
                isNewerThanInstalled = true,
            ),
        )
        org.junit.Assert.assertEquals(
            "https://bharathkrishna.github.io/Learn-Programming-/",
            links.pagesUrl,
        )
        org.junit.Assert.assertEquals(
            "https://bharathkrishna.github.io/Learn-Programming-/download.html",
            links.downloadPageUrl,
        )
        assertTrue(links.inviteMessage.contains(links.pagesUrl))
        assertTrue(links.inviteMessage.contains(links.downloadPageUrl))
        org.junit.Assert.assertEquals(
            "https://octocat.github.io/",
            com.example.data.UpdateRepository.pagesUrlForRepo("octocat/octocat.github.io"),
        )
    }

    @Test
    @Config(sdk = [36], qualifiers = "w320dp-h568dp-mdpi")
    fun subjectsHomeScreen_shareInviteIcon_320dp_largeFont_fitsCleanly() {
        composeRule.setContent {
            val baseDensity = LocalDensity.current
            CompositionLocalProvider(
                LocalDensity provides Density(density = baseDensity.density, fontScale = 1.8f)
            ) {
                CampusVaultTheme {
                    SubjectsHomeScreen(
                        displayName = "Aarav Sharma",
                        isAdmin = false,
                        searchQuery = "",
                        onSearchChange = {},
                        subjectCardsState = UiState.Success(sampleCards()),
                        onSubjectClick = {},
                        onUploadClick = {},
                        onRetry = {},
                        onFeedbackClick = {},
                        onShareInviteClick = {},
                    )
                }
            }
        }
        assertWithinRootAndVisible(
            composeRule.onNodeWithTag("home_share_invite_button"),
            "Home Share & Invite button",
            minTouchTargetDp = 48f,
        )
        assertWithinRootAndVisible(
            composeRule.onNodeWithTag("home_feedback_button"),
            "Home Feedback button",
            minTouchTargetDp = 48f,
        )
        assertWithinRootAndVisible(
            composeRule.onNodeWithText("Pick a subject"),
            "Home headline at 1.8x fontScale",
        )
    }

    @Test
    @Config(sdk = [36], qualifiers = "w320dp-h568dp-mdpi")
    fun demoRelease_versionComparisonAndAdminLabel_worksCorrectly() {
        val repo = com.example.data.UpdateRepository
        // Newer demo > older demo
        assertTrue(repo.isReleaseNewerThanInstalled("v1.0.6-demo", remoteIsDemo = true, localVersion = "1.0.5-demo"))
        // Newer demo > older production
        assertTrue(repo.isReleaseNewerThanInstalled("v1.0.6-demo", remoteIsDemo = true, localVersion = "1.0.5"))
        // Same base version production > demo (lets admin promote cleanly)
        assertTrue(repo.isReleaseNewerThanInstalled("v1.0.5", remoteIsDemo = false, localVersion = "1.0.5-demo"))
        // Same base version demo NOT > production
        org.junit.Assert.assertFalse(repo.isReleaseNewerThanInstalled("v1.0.5-demo", remoteIsDemo = true, localVersion = "1.0.5"))
        // Identical demo tag NOT newer
        org.junit.Assert.assertFalse(repo.isReleaseNewerThanInstalled("v1.0.5-demo", remoteIsDemo = true, localVersion = "1.0.5-demo"))

        val demoRelease = AppReleaseInfo(
            tagName = "v1.0.6-demo",
            title = "CampusVault v1.0.6-demo (Demo)",
            releaseNotes = "Admin preview build",
            apkDownloadUrl = "https://github.com/example/repo/releases/download/v1.0.6-demo/app.apk",
            htmlUrl = "https://github.com/example/repo/releases/tag/v1.0.6-demo",
            isNewerThanInstalled = true,
            isDemo = true,
        )
        composeRule.setContent {
            CampusVaultTheme {
                ProfileScreen(
                    displayName = "Admin User",
                    email = "echo.cloud76@gmail.com",
                    photoUrl = null,
                    isAdmin = true,
                    driveConnected = true,
                    subjectCount = 6,
                    documentCount = 12,
                    currentVersion = "1.0.5",
                    configuredGithubRepo = "owner/repo",
                    updateState = UpdateCheckState.UpdateAvailable(demoRelease),
                    onCheckForUpdates = {},
                    onDownloadUpdate = {},
                    onConnectDrive = {},
                    onSignOut = {},
                )
            }
        }
        assertWithinRootAndVisible(
            composeRule.onNodeWithTag("profile_download_update_button"),
            "Download Demo button",
            lazyScrollTag = "profile_download_update_button",
            minTouchTargetDp = 48f,
        )
        assertWithinRootAndVisible(
            composeRule.onNodeWithText("Download Demo (v1.0.6-demo)"),
            "Download Demo label",
            lazyScrollTag = "profile_download_update_button",
        )
    }

    @Test
    @Config(sdk = [36])
    fun documentOrdering_sortsBySerialNumberThenFifo() {
        val t1 = com.google.firebase.Timestamp(1_700_000_010L, 0)
        val t2 = com.google.firebase.Timestamp(1_700_000_020L, 0)
        val t3 = com.google.firebase.Timestamp(1_700_000_030L, 0)

        val docs = listOf(
            StudyDocument(id = "d_extra2", title = "Quick Cheat Sheet", fileName = "sheet.pdf", createdAt = t3),
            StudyDocument(id = "d_10", title = "Day 10 Functions", fileName = "day10.pdf", createdAt = t1),
            StudyDocument(id = "d_pending", title = "Bonus Reference", fileName = "bonus.pdf", createdAt = null),
            StudyDocument(id = "d_1_10", title = "Lecture 1.10 Advanced", fileName = "l1_10.pdf", createdAt = t1),
            StudyDocument(id = "d_2", title = "Day 2 Variables", fileName = "day2.pdf", createdAt = t3),
            StudyDocument(id = "d_extra1", title = "Course Syllabus", fileName = "syllabus.pdf", createdAt = t1),
            StudyDocument(id = "d_1_2", title = "Lecture 1.2 Loops", fileName = "l1_2.pdf", createdAt = t2),
            StudyDocument(id = "d_1", title = "Day 01 Introduction", fileName = "day01.pdf", createdAt = t2),
        )

        val sortedIds = com.example.data.DocumentOrdering.sortDocuments(docs).map { it.id }
        org.junit.Assert.assertEquals(
            listOf("d_1", "d_1_2", "d_1_10", "d_2", "d_10", "d_extra1", "d_extra2", "d_pending"),
            sortedIds,
        )

        val picked = listOf("Day10_OOP.pdf", "Day02_Types.pdf", "Day01_Intro.pdf", "Extra_Z.pdf", "Extra_A.pdf")
        val sortedPicked = com.example.data.DocumentOrdering.sortBySerialLabel(picked) { it }
        org.junit.Assert.assertEquals(
            listOf("Day01_Intro.pdf", "Day02_Types.pdf", "Day10_OOP.pdf", "Extra_Z.pdf", "Extra_A.pdf"),
            sortedPicked,
        )
    }

    @Test
    @Config(sdk = [36])
    fun mainActivity_enablesFlagSecureToDisableScreenshots() {
        val controller = Robolectric.buildActivity(MainActivity::class.java).setup()
        val activity = controller.get()
        val flags = activity.window.attributes.flags
        assertTrue(
            "Expected FLAG_SECURE to be set on MainActivity window",
            (flags and WindowManager.LayoutParams.FLAG_SECURE) != 0,
        )
    }
}
