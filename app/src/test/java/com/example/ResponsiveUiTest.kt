package com.example

import android.content.Context
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assertIsDisplayed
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
import com.example.data.AppConfig
import com.example.data.AppReleaseInfo
import com.example.data.CatalogRepository
import com.example.data.DriveRepository
import com.example.data.StarterSubjects
import com.example.data.StudyDocument
import com.example.data.StudySubject
import com.example.data.SubjectCardItem
import com.example.data.UiState
import com.example.data.UpdateCheckState
import com.example.ui.screens.AuthScreen
import com.example.ui.screens.ProfileScreen
import com.example.ui.screens.SearchScreen
import com.example.ui.screens.SubjectDocumentsScreen
import com.example.ui.screens.SubjectsHomeScreen
import com.example.ui.screens.UploadScreen
import com.example.ui.screens.ViewerScreen
import com.example.ui.theme.CampusVaultTheme
import com.example.viewmodel.UploadInputMode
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
        UPLOAD_FILE,
        UPLOAD_NOTE_NEW_SUBJECT,
        VIEWER_NOTES,
        VIEWER_CODE,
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
                        )
                        TestScreen.SUBJECT_DOCS -> SubjectDocumentsScreen(
                            subject = subject,
                            documents = docs,
                            isAdmin = true,
                            onBack = {},
                            onOpenDocument = {},
                            onUploadToSubject = {},
                            onEditDocument = {},
                            onToggleVisibility = {},
                            onDeleteDocument = {},
                        )
                        TestScreen.SUBJECT_DOCS_EMPTY -> SubjectDocumentsScreen(
                            subject = subject,
                            documents = emptyList(),
                            isAdmin = true,
                            onBack = {},
                            onOpenDocument = {},
                            onUploadToSubject = {},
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
                        )
                        TestScreen.UPLOAD_FILE -> UploadScreen(
                            uiState = uploadFileVm.uiState.value,
                            viewModel = uploadFileVm,
                            availableSubjects = sampleSubjects(),
                            onDriveAuthorized = {},
                            onBack = {},
                            onCompleted = {},
                        )
                        TestScreen.UPLOAD_NOTE_NEW_SUBJECT -> UploadScreen(
                            uiState = uploadNoteVm.uiState.value,
                            viewModel = uploadNoteVm,
                            availableSubjects = sampleSubjects(),
                            onDriveAuthorized = {},
                            onBack = {},
                            onCompleted = {},
                        )
                        TestScreen.VIEWER_NOTES -> ViewerScreen(
                            document = mdDoc,
                            viewerState = ViewerContentState.NotesReady(cachedMdFile, cachedMdFile.readText()),
                            viewModel = viewerVm,
                            onBack = {},
                        )
                        TestScreen.VIEWER_CODE -> ViewerScreen(
                            document = ktDoc,
                            viewerState = ViewerContentState.CodeReady(cachedKtFile, cachedKtFile.readText(), "kt"),
                            viewModel = viewerVm,
                            onBack = {},
                        )
                        TestScreen.VIEWER_EXTERNAL -> ViewerScreen(
                            document = extDoc,
                            viewerState = ViewerContentState.ExternalReady(null, "Open in Google Drive."),
                            viewModel = viewerVm,
                            onBack = {},
                        )
                        TestScreen.VIEWER_ERROR -> ViewerScreen(
                            document = extDoc,
                            viewerState = ViewerContentState.Error(
                                "This file isn't shared for public viewing in Google Drive yet or the connection timed out."
                            ),
                            viewModel = viewerVm,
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

            // 5. ProfileScreen
            activeScreen = TestScreen.PROFILE
            composeRule.waitForIdle()
            assertWithinRootAndVisible(composeRule.onNodeWithText("Profile"), "Profile title (scale=$scale)")
            assertWithinRootAndVisible(
                composeRule.onNodeWithText("Alexandros Emmanuel Konstantinidis"),
                "Long profile name (scale=$scale)",
            )
            assertWithinRootAndVisible(
                composeRule.onNodeWithTag("profile_download_update_button"),
                "Download update button (scale=$scale)",
                lazyScrollTag = "profile_download_update_button",
                minTouchTargetDp = 48f,
            )
            assertWithinRootAndVisible(
                composeRule.onNodeWithTag("sign_out_button"),
                "Sign out button (scale=$scale)",
                lazyScrollTag = "sign_out_button",
                minTouchTargetDp = 48f,
            )

            // 6. UploadScreen (File mode)
            activeScreen = TestScreen.UPLOAD_FILE
            composeRule.waitForIdle()
            assertWithinRootAndVisible(
                composeRule.onNodeWithTag("mode_file_button"),
                "Mode file button (scale=$scale)",
                minTouchTargetDp = 48f,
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

            // 8. ViewerScreen (Notes + Info sheet)
            activeScreen = TestScreen.VIEWER_NOTES
            composeRule.waitForIdle()
            assertWithinRootAndVisible(
                composeRule.onNodeWithTag("viewer_back_button"),
                "Viewer back button (scale=$scale)",
                minTouchTargetDp = 48f,
            )
            assertWithinRootAndVisible(
                composeRule.onNodeWithTag("viewer_info_button"),
                "Viewer info button (scale=$scale)",
                minTouchTargetDp = 48f,
            )
            assertWithinRootAndVisible(
                composeRule.onNodeWithText("Coroutines & Flow Guide"),
                "Notes heading (scale=$scale)",
            )
            composeRule.onNodeWithTag("viewer_info_button").performClick()
            composeRule.waitForIdle()
            assertTrue(
                "Details bottom sheet should display uploader name (scale=$scale)",
                composeRule.onAllNodesWithText("Prof. Alexandros Konstantinidis").fetchSemanticsNodes().isNotEmpty(),
            )

            // 9. ViewerScreen (Code)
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

            // 10. ViewerScreen (External fallback)
            activeScreen = TestScreen.VIEWER_EXTERNAL
            composeRule.waitForIdle()
            assertWithinRootAndVisible(
                composeRule.onNodeWithText("lab_01_starter_archive.zip"),
                "External fallback file name (scale=$scale)",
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
}
