package com.example.data

import android.content.Context
import com.example.R
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await

class CatalogRepository(private val db: FirebaseFirestore) {

    constructor(context: Context) : this(
        FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        )
    )

    private val auth = Firebase.auth

    private fun requireUserId(): String {
        return auth.currentUser?.uid?.takeIf { it.isNotBlank() }
            ?: throw IllegalStateException("Please sign in with Google to continue.")
    }

    fun isVerifiedAdminEmail(): Boolean {
        val user = auth.currentUser ?: return false
        return user.isEmailVerified && user.email == AppConfig.ADMIN_EMAIL
    }

    suspend fun checkIsAdmin(): Boolean {
        val user = auth.currentUser ?: return false
        if (user.isEmailVerified && user.email == AppConfig.ADMIN_EMAIL) return true
        return try {
            val snap = db.collection("admins").document(user.uid).get().await()
            snap.exists()
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            false
        }
    }

    fun observeSubjects(includeDrafts: Boolean): Flow<List<StudySubject>> = flow {
        val uid = requireUserId()
        val path = "subjects"
        val query = if (includeDrafts && isVerifiedAdminEmail()) {
            db.collection(path)
        } else {
            db.collection(path).whereEqualTo("visibility", AppConfig.VISIBILITY_PUBLISHED)
        }
        emitAll(
            query.snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        StudySubject::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE,
                    ).sortedWith(compareBy<StudySubject> { it.sortOrder }.thenBy { it.name.lowercase() })
                }
                .catch { error ->
                    val firestoreError = extractFirestoreError(error)
                    if (firestoreError == null && error is CancellationException) throw error
                    if (auth.currentUser?.uid == uid) {
                        handleFirestoreError(firestoreError ?: error, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    fun observeDocuments(includeDrafts: Boolean): Flow<List<StudyDocument>> = flow {
        val uid = requireUserId()
        val path = "documents"
        val query = if (includeDrafts && isVerifiedAdminEmail()) {
            db.collection(path)
        } else {
            db.collection(path).whereEqualTo("visibility", AppConfig.VISIBILITY_PUBLISHED)
        }
        emitAll(
            query.snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        StudyDocument::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE,
                    ).sortedByDescending { it.createdAt?.toDate()?.time ?: 0L }
                }
                .catch { error ->
                    val firestoreError = extractFirestoreError(error)
                    if (firestoreError == null && error is CancellationException) throw error
                    if (auth.currentUser?.uid == uid) {
                        handleFirestoreError(firestoreError ?: error, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    fun observeUserProfile(): Flow<UserProfile?> = flow {
        val uid = requireUserId()
        val path = "users/$uid"
        emitAll(
            db.collection("users").document(uid)
                .snapshots()
                .map { snap ->
                    if (!snap.exists()) null
                    else snap.toObject(
                        UserProfile::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE,
                    )
                }
                .catch { error ->
                    val firestoreError = extractFirestoreError(error)
                    if (firestoreError == null && error is CancellationException) throw error
                    if (auth.currentUser?.uid == uid) {
                        handleFirestoreError(firestoreError ?: error, OperationType.GET, path)
                    }
                    throw error
                }
        )
    }

    suspend fun ensureUserProfile(): Result<Unit> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Not signed in"))
        val path = "users/$uid"
        return try {
            val user = auth.currentUser ?: return Result.failure(IllegalStateException("Not signed in"))
            val docRef = db.collection("users").document(uid)
            val snapshot = docRef.get().await()
            val displayName = (user.displayName?.takeIf { it.isNotBlank() } ?: "Student").take(120)
            val photoUrl = user.photoUrl?.toString()?.take(500)?.takeIf { it.isNotBlank() }
            val userEmail = user.email.orEmpty().trim().take(160)

            if (!snapshot.exists()) {
                val payload = mapOf<String, Any?>(
                    "userId" to uid,
                    "displayName" to displayName,
                    "photoUrl" to photoUrl,
                    "email" to userEmail.takeIf { it.isNotBlank() },
                    "registrationCompleted" to false,
                    "acceptedTermsVersion" to 0L,
                    "lastOpenedDocIds" to emptyList<String>(),
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp(),
                ).filterValues { it != null }
                docRef.set(payload).await()
            } else {
                val updates = mutableMapOf<String, Any>(
                    "displayName" to displayName,
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
                if (photoUrl != null) {
                    updates["photoUrl"] = photoUrl
                }
                docRef.update(updates).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun saveStudentRegistration(
        fullName: String,
        branch: String,
        email: String,
        phoneNumber: String,
        address: String,
    ): Result<Unit> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Not signed in"))
        val path = "users/$uid"
        return try {
            val cleanName = fullName.trim().take(120)
            val cleanBranch = branch.trim().take(80)
            val cleanEmail = email.trim().take(160)
            val cleanPhone = phoneNumber.trim().take(20)
            val cleanAddress = address.trim().take(300)

            require(cleanName.isNotEmpty()) { "Full name is required." }
            require(cleanBranch.isNotEmpty()) { "Branch / department is required." }
            require(cleanEmail.contains("@") && cleanEmail.length >= 3) { "Enter a valid mail ID." }
            require(cleanPhone.count { it.isDigit() } in 7..15) { "Enter a valid phone number." }
            require(cleanAddress.length >= 3) { "Address is required." }

            val docRef = db.collection("users").document(uid)
            val snapshot = docRef.get().await()
            if (!snapshot.exists()) {
                val user = auth.currentUser
                val photoUrl = user?.photoUrl?.toString()?.take(500)?.takeIf { it.isNotBlank() }
                val payload = mapOf<String, Any?>(
                    "userId" to uid,
                    "displayName" to cleanName,
                    "photoUrl" to photoUrl,
                    "fullName" to cleanName,
                    "branch" to cleanBranch,
                    "email" to cleanEmail,
                    "phoneNumber" to cleanPhone,
                    "address" to cleanAddress,
                    "registrationCompleted" to true,
                    "acceptedTermsVersion" to 0L,
                    "lastOpenedDocIds" to emptyList<String>(),
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp(),
                ).filterValues { it != null }
                docRef.set(payload).await()
            } else {
                docRef.update(
                    mapOf(
                        "displayName" to cleanName,
                        "fullName" to cleanName,
                        "branch" to cleanBranch,
                        "email" to cleanEmail,
                        "phoneNumber" to cleanPhone,
                        "address" to cleanAddress,
                        "registrationCompleted" to true,
                        "updatedAt" to FieldValue.serverTimestamp(),
                    )
                ).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun acceptTerms(version: Long): Result<Unit> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Not signed in"))
        val path = "users/$uid"
        return try {
            val safeVersion = version.coerceIn(1L, 100_000L)
            val docRef = db.collection("users").document(uid)
            val snapshot = docRef.get().await()
            if (!snapshot.exists()) {
                val user = auth.currentUser
                val displayName = (user?.displayName?.takeIf { it.isNotBlank() } ?: "Student").take(120)
                val photoUrl = user?.photoUrl?.toString()?.take(500)?.takeIf { it.isNotBlank() }
                val payload = mapOf<String, Any?>(
                    "userId" to uid,
                    "displayName" to displayName,
                    "photoUrl" to photoUrl,
                    "acceptedTermsVersion" to safeVersion,
                    "termsAcceptedAt" to FieldValue.serverTimestamp(),
                    "lastOpenedDocIds" to emptyList<String>(),
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp(),
                ).filterValues { it != null }
                docRef.set(payload).await()
            } else {
                docRef.update(
                    mapOf(
                        "acceptedTermsVersion" to safeVersion,
                        "termsAcceptedAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp(),
                    )
                ).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    fun observePortalConfig(): Flow<PortalConfig> = flow {
        val uid = requireUserId()
        val path = "portal_config/${PortalConfig.DOC_ID}"
        emitAll(
            db.collection("portal_config").document(PortalConfig.DOC_ID)
                .snapshots()
                .map { snap ->
                    if (!snap.exists()) PortalConfig()
                    else snap.toObject(
                        PortalConfig::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE,
                    ) ?: PortalConfig()
                }
                .catch { error ->
                    val firestoreError = extractFirestoreError(error)
                    if (firestoreError == null && error is CancellationException) throw error
                    if (auth.currentUser?.uid == uid) {
                        handleFirestoreError(firestoreError ?: error, OperationType.GET, path)
                    }
                    emit(PortalConfig())
                }
        )
    }

    suspend fun savePortalConfig(
        greetingTitle: String,
        greetingMessage: String,
        showGreetingPopup: Boolean,
        termsTitle: String,
        termsContent: String,
        nextTermsVersion: Long,
    ): Result<Unit> {
        val path = "portal_config/${PortalConfig.DOC_ID}"
        return try {
            val uid = requireUserId()
            val cleanGreetingTitle = greetingTitle.trim().take(80)
            val cleanGreetingMessage = greetingMessage.trim().take(400)
            val cleanTermsTitle = termsTitle.trim().take(100)
            val cleanTermsContent = termsContent.trim().take(5000)

            require(cleanGreetingTitle.isNotEmpty()) { "Greeting title is required." }
            require(cleanGreetingMessage.isNotEmpty()) { "Greeting message is required." }
            require(cleanTermsTitle.isNotEmpty()) { "Terms title is required." }
            require(cleanTermsContent.isNotEmpty()) { "Terms & Conditions content is required." }

            val safeVersion = nextTermsVersion.coerceIn(1L, 100_000L)
            val docRef = db.collection("portal_config").document(PortalConfig.DOC_ID)
            val snapshot = docRef.get().await()
            if (!snapshot.exists()) {
                docRef.set(
                    mapOf(
                        "greetingTitle" to cleanGreetingTitle,
                        "greetingMessage" to cleanGreetingMessage,
                        "showGreetingPopup" to showGreetingPopup,
                        "termsTitle" to cleanTermsTitle,
                        "termsContent" to cleanTermsContent,
                        "termsVersion" to safeVersion,
                        "updatedByUid" to uid,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp(),
                    )
                ).await()
            } else {
                docRef.update(
                    mapOf(
                        "greetingTitle" to cleanGreetingTitle,
                        "greetingMessage" to cleanGreetingMessage,
                        "showGreetingPopup" to showGreetingPopup,
                        "termsTitle" to cleanTermsTitle,
                        "termsContent" to cleanTermsContent,
                        "termsVersion" to safeVersion,
                        "updatedByUid" to uid,
                        "updatedAt" to FieldValue.serverTimestamp(),
                    )
                ).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun recordDocumentOpened(docId: String, currentRecent: List<String>): Result<Unit> {
        val uid = auth.currentUser?.uid ?: return Result.success(Unit)
        if (docId.isBlank()) return Result.success(Unit)
        val path = "users/$uid"
        return try {
            val updated = (listOf(docId) + currentRecent.filterNot { it == docId }).take(20)
            db.collection("users").document(uid)
                .update(
                    mapOf(
                        "lastOpenedDocIds" to updated,
                        "updatedAt" to FieldValue.serverTimestamp(),
                    )
                ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun ensureSubjectExists(
        name: String,
        colorKey: String,
        description: String = "",
        sortOrder: Long = 100L,
    ): Result<StudySubject> {
        val cleanName = name.trim().take(60)
        if (cleanName.isBlank()) {
            return Result.failure(IllegalArgumentException("Subject name cannot be empty."))
        }
        val slug = StarterSubjects.slugify(cleanName)
        val path = "subjects/$slug"
        return try {
            requireUserId()
            val docRef = db.collection("subjects").document(slug)
            val existing = docRef.get().await()
            if (existing.exists()) {
                val parsed = existing.toObject(
                    StudySubject::class.java,
                    DocumentSnapshot.ServerTimestampBehavior.ESTIMATE,
                )
                if (parsed != null) return Result.success(parsed)
            }

            val payload = mapOf<String, Any?>(
                "name" to cleanName,
                "slug" to slug,
                "colorKey" to colorKey.ifBlank { "cobalt" },
                "description" to description.trim().take(200).takeIf { it.isNotEmpty() },
                "visibility" to AppConfig.VISIBILITY_PUBLISHED,
                "sortOrder" to sortOrder.coerceIn(0L, 1000L),
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp(),
            ).filterValues { it != null }

            docRef.set(payload).await()
            Result.success(
                StudySubject(
                    id = slug,
                    name = cleanName,
                    slug = slug,
                    colorKey = colorKey.ifBlank { "cobalt" },
                    description = description.trim().take(200),
                    visibility = AppConfig.VISIBILITY_PUBLISHED,
                    sortOrder = sortOrder.coerceIn(0L, 1000L),
                )
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun createDocumentRecord(doc: StudyDocument): Result<String> {
        var docPath = "documents"
        return try {
            val uid = requireUserId()
            val uploaderName = (auth.currentUser?.displayName?.takeIf { it.isNotBlank() } ?: "Admin").take(120)
            require(doc.title.trim().isNotEmpty()) { "Title is required." }
            require(doc.subjectId.isNotBlank()) { "Subject is required." }
            require(doc.driveFileId.isNotBlank()) { "Google Drive file ID is missing." }

            val docRef = db.collection("documents").document()
            docPath = docRef.path

            val payload = mapOf<String, Any?>(
                "title" to doc.title.trim().take(140),
                "description" to doc.description.trim().take(1000).takeIf { it.isNotEmpty() },
                "subjectId" to doc.subjectId.take(128),
                "subjectName" to doc.subjectName.trim().take(60),
                "fileName" to doc.fileName.trim().take(200),
                "fileExtension" to doc.fileExtension.trim().lowercase().take(20),
                "mimeType" to doc.mimeType.trim().ifBlank { "application/octet-stream" }.take(150),
                "sizeBytes" to doc.sizeBytes.coerceIn(0L, AppConfig.MAX_UPLOAD_BYTES),
                "driveFileId" to doc.driveFileId.take(128),
                "driveFolderId" to doc.driveFolderId.take(128).takeIf { it.isNotBlank() },
                "driveDownloadUrl" to doc.driveDownloadUrl.take(500),
                "driveWebViewLink" to doc.driveWebViewLink.take(500),
                "visibility" to if (doc.visibility == AppConfig.VISIBILITY_DRAFT) {
                    AppConfig.VISIBILITY_DRAFT
                } else {
                    AppConfig.VISIBILITY_PUBLISHED
                },
                "uploaderUid" to uid,
                "uploaderName" to uploaderName,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp(),
            ).filterValues { it != null }

            docRef.set(payload).await()
            Result.success(docRef.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun updateDocumentMetadata(
        docId: String,
        title: String,
        description: String,
        subjectId: String,
        subjectName: String,
        visibility: String,
    ): Result<Unit> {
        val path = "documents/$docId"
        return try {
            requireUserId()
            require(docId.isNotBlank()) { "Document ID is required." }
            require(title.trim().isNotEmpty()) { "Title cannot be empty." }

            val updates = mapOf<String, Any>(
                "title" to title.trim().take(140),
                "description" to description.trim().take(1000),
                "subjectId" to subjectId.take(128),
                "subjectName" to subjectName.trim().take(60),
                "visibility" to if (visibility == AppConfig.VISIBILITY_DRAFT) {
                    AppConfig.VISIBILITY_DRAFT
                } else {
                    AppConfig.VISIBILITY_PUBLISHED
                },
                "updatedAt" to FieldValue.serverTimestamp(),
            )
            db.collection("documents").document(docId).update(updates).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteDocumentRecord(docId: String): Result<Unit> {
        val path = "documents/$docId"
        return try {
            requireUserId()
            require(docId.isNotBlank()) { "Document ID is required." }
            db.collection("documents").document(docId).delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }
}
