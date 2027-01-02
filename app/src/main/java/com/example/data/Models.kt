package com.example.data

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp
import java.util.Calendar

object AppConfig {
    const val ADMIN_EMAIL = "echo.cloud76@gmail.com"
    const val DRIVE_FOLDER_NAME = "CampusVault Materials"
    const val MAX_UPLOAD_BYTES = 52_428_800L // 50 MB
    const val VISIBILITY_PUBLISHED = "published"
    const val VISIBILITY_DRAFT = "draft"
}

sealed interface UiState<out T> {
    data object Loading : UiState<Nothing>
    data class Success<T>(val data: T) : UiState<T>
    data class Error(val message: String) : UiState<Nothing>
}

enum class ViewerKind {
    PDF,
    CODE,
    NOTES,
    EXTERNAL,
}

@Keep
@IgnoreExtraProperties
data class StudySubject(
    @DocumentId val id: String = "",
    val name: String = "",
    val slug: String = "",
    val colorKey: String = "cobalt",
    val description: String = "",
    val visibility: String = AppConfig.VISIBILITY_PUBLISHED,
    val sortOrder: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
)

@Keep
@IgnoreExtraProperties
data class StudyFolder(
    @DocumentId val id: String = "",
    val subjectId: String = "",
    val name: String = "",
    val slug: String = "",
    val colorKey: String = "cobalt",
    val visibility: String = AppConfig.VISIBILITY_PUBLISHED,
    val sortOrder: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
)

@Keep
@IgnoreExtraProperties
data class StudyDocument(
    @DocumentId val id: String = "",
    val title: String = "",
    val description: String = "",
    val subjectId: String = "",
    val subjectName: String = "",
    val folderId: String = "",
    val folderName: String = "",
    val fileName: String = "",
    val fileExtension: String = "",
    val mimeType: String = "application/octet-stream",
    val sizeBytes: Long = 0L,
    val driveFileId: String = "",
    val driveFolderId: String = "",
    val driveDownloadUrl: String = "",
    val driveWebViewLink: String = "",
    val visibility: String = AppConfig.VISIBILITY_PUBLISHED,
    val uploaderUid: String = "",
    val uploaderName: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
) {
    /**
     * Automatically selects the best in-app reader based on file metadata,
     * without requiring the admin to tag a file type during upload.
     */
    fun detectViewerKind(): ViewerKind {
        val ext = fileExtension.lowercase().trimStart('.')
        val mime = mimeType.lowercase()

        if (ext == "pdf" || mime == "application/pdf") {
            return ViewerKind.PDF
        }

        if (ext in CODE_EXTENSIONS ||
            mime.contains("json") ||
            mime.contains("xml") ||
            mime.contains("javascript") ||
            mime.contains("python") ||
            mime.contains("java") ||
            mime.contains("sql")
        ) {
            return ViewerKind.CODE
        }

        if (ext in NOTES_EXTENSIONS || mime == "text/markdown" || mime == "text/plain") {
            return ViewerKind.NOTES
        }

        return ViewerKind.EXTERNAL
    }

    companion object {
        val CODE_EXTENSIONS = setOf(
            "py", "java", "kt", "kts", "js", "jsx", "ts", "tsx",
            "c", "h", "cpp", "cc", "hpp", "cs", "go", "rs", "rb",
            "php", "swift", "sql", "html", "htm", "css", "scss",
            "json", "xml", "yaml", "yml", "sh", "bash", "r", "dart",
        )

        val NOTES_EXTENSIONS = setOf("md", "markdown", "txt", "csv", "log", "rst")
    }
}

@Keep
@IgnoreExtraProperties
data class UserProfile(
    @DocumentId val id: String = "",
    val userId: String = "",
    val displayName: String = "",
    val photoUrl: String = "",
    val fullName: String = "",
    val branch: String = "",
    val email: String = "",
    val phoneNumber: String = "",
    val address: String = "",
    val registrationCompleted: Boolean = false,
    val acceptedTermsVersion: Long = 0L,
    @ServerTimestamp val termsAcceptedAt: Timestamp? = null,
    val lastOpenedDocIds: List<String> = emptyList(),
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
)

@Keep
@IgnoreExtraProperties
data class PortalConfig(
    val greetingTitle: String = "Welcome to CampusVault",
    val greetingMessage: String = "Your study notes, guides, and PDFs are ready to read safely inside the app.",
    val showGreetingPopup: Boolean = true,
    val termsTitle: String = "CampusVault Terms & Conditions",
    val termsContent: String = DEFAULT_TERMS_CONTENT,
    val termsVersion: Long = 1L,
    val maintenanceMode: Boolean = false,
    val maintenanceMessage: String = DEFAULT_MAINTENANCE_MESSAGE,
    val updatedByUid: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
) {
    companion object {
        const val DOC_ID = "default"
        const val DEFAULT_MAINTENANCE_MESSAGE =
            "CampusVault is currently undergoing scheduled maintenance. Please check back shortly."
        const val DEFAULT_TERMS_CONTENT =
            "1. Academic Use Only: All lecture notes, PDFs, code guides, and handouts in CampusVault are provided strictly for personal academic study.\n\n" +
                "2. No Downloads or Redistribution: Study documents open exclusively inside the secure in-app reader. Downloading, copying, sharing external links, or redistributing materials is prohibited.\n\n" +
                "3. Screen Capture Protection: Screenshots and screen recording are disabled inside CampusVault to protect instructor intellectual property.\n\n" +
                "4. Accurate Student Registration: Students must provide valid Name, Branch, Mail ID, Phone Number, and Address details for portal access."
    }
}

@Keep
@IgnoreExtraProperties
data class FeedbackMessage(
    @DocumentId val id: String = "",
    val userId: String = "",
    val senderName: String = "",
    val senderEmail: String = "",
    val branch: String = "",
    val category: String = "bug",
    val message: String = "",
    val appVersion: String = "",
    val status: String = "open",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
)

fun timeOfDayGreeting(hourOfDay: Int = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)): String {
    return when (hourOfDay) {
        in 5..11 -> "Good morning"
        in 12..16 -> "Good afternoon"
        in 17..21 -> "Good evening"
        else -> "Welcome back"
    }
}

data class SubjectCardItem(
    val subject: StudySubject,
    val documentCount: Int,
)

data class FolderCardItem(
    val folder: StudyFolder,
    val documentCount: Int,
)

enum class FileClipboardAction {
    COPY,
    CUT,
}

data class FileClipboardItem(
    val documents: List<StudyDocument>,
    val action: FileClipboardAction,
) {
    constructor(document: StudyDocument, action: FileClipboardAction) : this(listOf(document), action)

    val document: StudyDocument
        get() = documents.first()

    val count: Int
        get() = documents.size
}

/**
 * Curated starter subject cards shown immediately on launch so the vertical
 * subject grid looks vibrant and ready even before the first upload.
 */
object StarterSubjects {
    val defaults: List<StudySubject> = listOf(
        StudySubject(
            id = "python",
            name = "Python",
            slug = "python",
            colorKey = "teal",
            description = "Syntax, scripting & automation",
            visibility = AppConfig.VISIBILITY_PUBLISHED,
            sortOrder = 0L,
        ),
        StudySubject(
            id = "java",
            name = "Java",
            slug = "java",
            colorKey = "coral",
            description = "OOP, collections & backend",
            visibility = AppConfig.VISIBILITY_PUBLISHED,
            sortOrder = 1L,
        ),
        StudySubject(
            id = "javascript",
            name = "JavaScript",
            slug = "javascript",
            colorKey = "amber",
            description = "ES6+, DOM & async patterns",
            visibility = AppConfig.VISIBILITY_PUBLISHED,
            sortOrder = 2L,
        ),
        StudySubject(
            id = "sql",
            name = "SQL & Databases",
            slug = "sql",
            colorKey = "sky",
            description = "Queries, joins & indexing",
            visibility = AppConfig.VISIBILITY_PUBLISHED,
            sortOrder = 3L,
        ),
        StudySubject(
            id = "data-science",
            name = "Data Science",
            slug = "data-science",
            colorKey = "violet",
            description = "Analysis, charts & ML basics",
            visibility = AppConfig.VISIBILITY_PUBLISHED,
            sortOrder = 4L,
        ),
        StudySubject(
            id = "algorithms",
            name = "DSA & Algorithms",
            slug = "algorithms",
            colorKey = "magenta",
            description = "Trees, graphs & complexity",
            visibility = AppConfig.VISIBILITY_PUBLISHED,
            sortOrder = 5L,
        ),
        StudySubject(
            id = "web-dev",
            name = "Web Development",
            slug = "web-dev",
            colorKey = "emerald",
            description = "HTML, CSS & responsive UI",
            visibility = AppConfig.VISIBILITY_PUBLISHED,
            sortOrder = 6L,
        ),
        StudySubject(
            id = "general",
            name = "General Notes",
            slug = "general",
            colorKey = "cobalt",
            description = "Guides, handouts & prep",
            visibility = AppConfig.VISIBILITY_PUBLISHED,
            sortOrder = 7L,
        ),
    )

    fun slugify(name: String): String {
        val cleaned = name.lowercase()
            .replace(Regex("[^a-z0-9]+"), "-")
            .trim('-')
            .take(56)
        return cleaned.ifBlank { "subject-${System.currentTimeMillis()}" }
    }

    fun folderDocId(subjectId: String, folderName: String): String {
        val folderSlug = slugify(folderName).take(56)
        val combined = "${subjectId.take(60)}__${folderSlug}"
        return combined.take(128)
    }
}

object DocumentOrdering {
    private val NUMBER_REGEX = Regex("\\d+")
    private val TOKEN_REGEX = Regex("\\d+|\\D+")

    fun extractSerialNumbers(text: String): List<Long> {
        if (text.isBlank()) return emptyList()
        return NUMBER_REGEX.findAll(text)
            .mapNotNull { it.value.trimStart('0').ifEmpty { "0" }.toLongOrNull() }
            .toList()
    }

    fun compareSerialNumbers(a: List<Long>, b: List<Long>): Int {
        if (a.isEmpty() && b.isEmpty()) return 0
        if (a.isNotEmpty() && b.isEmpty()) return -1
        if (a.isEmpty() && b.isNotEmpty()) return 1
        val minSize = minOf(a.size, b.size)
        for (i in 0 until minSize) {
            val cmp = a[i].compareTo(b[i])
            if (cmp != 0) return cmp
        }
        return a.size.compareTo(b.size)
    }

    fun compareNaturalText(a: String, b: String): Int {
        val ta = TOKEN_REGEX.findAll(a.lowercase()).map { it.value }.toList()
        val tb = TOKEN_REGEX.findAll(b.lowercase()).map { it.value }.toList()
        val minSize = minOf(ta.size, tb.size)
        for (i in 0 until minSize) {
            val sa = ta[i]
            val sb = tb[i]
            val na = sa.toLongOrNull()
            val nb = sb.toLongOrNull()
            val cmp = if (na != null && nb != null) {
                na.compareTo(nb)
            } else {
                sa.compareTo(sb)
            }
            if (cmp != 0) return cmp
        }
        return ta.size.compareTo(tb.size)
    }

    val documentComparator: Comparator<StudyDocument> = Comparator { a, b ->
        val serialA = extractSerialNumbers(a.title).ifEmpty { extractSerialNumbers(a.fileName) }
        val serialB = extractSerialNumbers(b.title).ifEmpty { extractSerialNumbers(b.fileName) }
        val serialCmp = compareSerialNumbers(serialA, serialB)
        if (serialCmp != 0) return@Comparator serialCmp

        // FIFO: earliest uploaded first; pending serverTimestamp (0L) goes to the end
        val timeA = a.createdAt?.toDate()?.time?.takeIf { it > 0L } ?: Long.MAX_VALUE
        val timeB = b.createdAt?.toDate()?.time?.takeIf { it > 0L } ?: Long.MAX_VALUE
        val timeCmp = timeA.compareTo(timeB)
        if (timeCmp != 0) return@Comparator timeCmp

        val titleCmp = compareNaturalText(a.title, b.title)
        if (titleCmp != 0) return@Comparator titleCmp

        a.id.compareTo(b.id)
    }

    fun sortDocuments(documents: List<StudyDocument>): List<StudyDocument> {
        return documents.sortedWith(documentComparator)
    }

    fun <T> sortBySerialLabel(items: List<T>, labelSelector: (T) -> String): List<T> {
        return items.withIndex()
            .sortedWith { left, right ->
                val serialCmp = compareSerialNumbers(
                    extractSerialNumbers(labelSelector(left.value)),
                    extractSerialNumbers(labelSelector(right.value)),
                )
                if (serialCmp != 0) serialCmp else left.index.compareTo(right.index)
            }
            .map { it.value }
    }
}
