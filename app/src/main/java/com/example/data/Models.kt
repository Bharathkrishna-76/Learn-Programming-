package com.example.data

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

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
data class StudyDocument(
    @DocumentId val id: String = "",
    val title: String = "",
    val description: String = "",
    val subjectId: String = "",
    val subjectName: String = "",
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
    val lastOpenedDocIds: List<String> = emptyList(),
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
)

data class SubjectCardItem(
    val subject: StudySubject,
    val documentCount: Int,
)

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
}
