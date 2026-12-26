package com.example.data

import android.content.Context
import com.example.R
import com.example.ui.i18n.AppLanguageManager
import com.google.firebase.Firebase
import com.google.firebase.Timestamp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.AggregateSource
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.Source
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
import java.util.Locale

class BulletinRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth
) {
    constructor(context: Context) : this(
        FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        )
    )

    private fun requireUserId(): String {
        val uid = auth.currentUser?.uid
        if (uid.isNullOrBlank()) {
            throw IllegalStateException(
                AppLanguageManager.tr(
                    "Pengguna mesti log masuk dengan Google sebelum mengakses data.",
                    "You must sign in with Google before accessing this data."
                )
            )
        }
        return uid
    }

    private fun isBootstrappedAdminEmail(email: String?, emailVerified: Boolean): Boolean {
        return emailVerified && email?.equals(BOOTSTRAPPED_ADMIN_EMAIL, ignoreCase = true) == true
    }

    // --- REAL-TIME STREAMS (snapshots() with ESTIMATE) ---

    fun observeAdminAccess(uid: String?, email: String?, emailVerified: Boolean): Flow<Boolean> {
        if (uid.isNullOrBlank()) return flowOf(false)
        if (isBootstrappedAdminEmail(email, emailVerified)) return flowOf(true)
        val path = "admins/$uid"
        return db.collection("admins").document(uid)
            .snapshots()
            .map { it.exists() }
            .catch { error ->
                val firestoreError = unwrapFirestoreException(error)
                if (firestoreError == null && error is CancellationException) throw error
                if (auth.currentUser?.uid == uid) {
                    handleFirestoreError(firestoreError ?: error, OperationType.GET, path)
                }
                emit(false)
            }
    }

    fun observeUserBookmarks(uid: String?): Flow<List<UserBookmark>> = flow {
        if (uid.isNullOrBlank()) {
            emit(emptyList())
            return@flow
        }
        val path = "users/$uid/bookmarks"
        emitAll(
            db.collection("users").document(uid).collection("bookmarks")
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(UserBookmark::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedByDescending { it.createdAt ?: Timestamp(0, 0) }
                }
                .catch { error ->
                    logStreamErrorIfActive(uid, error, OperationType.LIST, path)
                    throw error
                }
        )
    }

    fun observeLikedDiscussionPostIds(uid: String?): Flow<Set<String>> = flow {
        if (uid.isNullOrBlank()) {
            emit(emptySet())
            return@flow
        }
        val path = "users/$uid/liked_discussions"
        emitAll(
            db.collection("users").document(uid).collection("liked_discussions")
                .snapshots()
                .map { snapshot ->
                    snapshot.documents.map { it.id }.toSet()
                }
                .catch { error ->
                    logStreamErrorIfActive(uid, error, OperationType.LIST, path)
                    throw error
                }
        )
    }

    fun observeLikedDiscussionReplyKeys(uid: String?): Flow<Set<String>> = flow {
        if (uid.isNullOrBlank()) {
            emit(emptySet())
            return@flow
        }
        val path = "users/$uid/liked_discussion_replies"
        emitAll(
            db.collection("users").document(uid).collection("liked_discussion_replies")
                .snapshots()
                .map { snapshot ->
                    snapshot.documents.map { it.id }.toSet()
                }
                .catch { error ->
                    logStreamErrorIfActive(uid, error, OperationType.LIST, path)
                    throw error
                }
        )
    }

    fun observeUserProfile(uid: String?): Flow<UserProfile?> = flow {
        if (uid.isNullOrBlank()) {
            emit(null)
            return@flow
        }
        val path = "users/$uid"
        emitAll(
            db.collection("users").document(uid)
                .snapshots()
                .map { snapshot ->
                    if (snapshot.exists()) {
                        snapshot.toObject(UserProfile::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    } else null
                }
                .catch { error ->
                    logStreamErrorIfActive(uid, error, OperationType.GET, path)
                    throw error
                }
        )
    }

    fun observeAdminMembers(uid: String?, isBootstrappedAdmin: Boolean): Flow<List<AdminMember>> = flow {
        if (uid.isNullOrBlank()) {
            emit(emptyList())
            return@flow
        }
        val path = "admins"
        val query = if (isBootstrappedAdmin) {
            db.collection("admins")
        } else {
            db.collection("admins").whereEqualTo("addedBy", uid)
        }
        emitAll(
            query.snapshots()
                .map { snapshot ->
                    snapshot.toObjects(AdminMember::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedByDescending { it.createdAt ?: Timestamp(0, 0) }
                }
                .catch { error ->
                    logStreamErrorIfActive(uid, error, OperationType.LIST, path)
                    throw error
                }
        )
    }

    suspend fun fetchRegisteredUsersOnce(): Result<List<UserProfile>> {
        val path = "users"
        return try {
            requireUserId()
            val snapshot = try {
                db.collection("users").get(Source.SERVER).await()
            } catch (serverErr: Exception) {
                if (serverErr is CancellationException) throw serverErr
                db.collection("users").get(Source.DEFAULT).await()
            }
            val users = snapshot.toObjects(UserProfile::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                .sortedWith(
                    compareByDescending<UserProfile> {
                        (it.lastLoginAt ?: it.updatedAt ?: it.createdAt ?: Timestamp(0, 0)).seconds
                    }.thenBy { it.displayName.lowercase() }
                )
            Result.success(users)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.LIST, path)
            Result.failure(e)
        }
    }

    // --- USER BOOKMARKS & PROFILE ---

    suspend fun toggleBookmark(
        itemId: String,
        itemType: String,
        title: String,
        currentlyBookmarked: Boolean
    ): Result<Unit> {
        var docPath = "users/bookmarks"
        return try {
            val uid = requireUserId()
            require(itemId.isNotBlank()) { AppLanguageManager.tr("ID item tidak sah.", "Invalid item ID.") }
            val bookmarkDocId = "${itemType.lowercase()}_$itemId"
            val docRef = db.collection("users").document(uid).collection("bookmarks").document(bookmarkDocId)
            docPath = docRef.path
            if (currentlyBookmarked) {
                docRef.delete().await()
            } else {
                val payload = mapOf(
                    "itemId" to itemId,
                    "itemType" to itemType,
                    "title" to title.trim().take(160).ifBlank {
                        AppLanguageManager.tr("Item Tersimpan", "Saved Item")
                    },
                    "createdAt" to FieldValue.serverTimestamp()
                )
                docRef.set(payload).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docPath)
            Result.failure(e)
        }
    }

    // --- BIBLE BOOKMARKS, HIGHLIGHTS & NOTES AUTO-SYNC (/users/{uid}/bible_*) ---

    fun observeBibleBookmarks(uid: String?): Flow<List<SavedBibleVerse>> = flow {
        if (uid.isNullOrBlank()) {
            emit(emptyList())
            return@flow
        }
        val path = "users/$uid/bible_bookmarks"
        emitAll(
            db.collection("users").document(uid).collection("bible_bookmarks")
                .snapshots()
                .map { snapshot ->
                    snapshot.documents.mapNotNull { doc ->
                        parseBibleBookmarkDoc(doc)
                    }.sortedByDescending { it.savedAtMillis }
                }
                .catch { error ->
                    logStreamErrorIfActive(uid, error, OperationType.LIST, path)
                    throw error
                }
        )
    }

    fun observeBibleHighlights(uid: String?): Flow<List<BibleVerseHighlight>> = flow {
        if (uid.isNullOrBlank()) {
            emit(emptyList())
            return@flow
        }
        val path = "users/$uid/bible_highlights"
        emitAll(
            db.collection("users").document(uid).collection("bible_highlights")
                .snapshots()
                .map { snapshot ->
                    snapshot.documents.mapNotNull { doc ->
                        parseBibleHighlightDoc(doc)
                    }.sortedByDescending { it.updatedAtMillis }
                }
                .catch { error ->
                    logStreamErrorIfActive(uid, error, OperationType.LIST, path)
                    throw error
                }
        )
    }

    fun observeBibleNotes(uid: String?): Flow<List<BibleVerseNote>> = flow {
        if (uid.isNullOrBlank()) {
            emit(emptyList())
            return@flow
        }
        val path = "users/$uid/bible_notes"
        emitAll(
            db.collection("users").document(uid).collection("bible_notes")
                .snapshots()
                .map { snapshot ->
                    snapshot.documents.mapNotNull { doc ->
                        parseBibleNoteDoc(doc)
                    }.sortedByDescending { it.updatedAtMillis }
                }
                .catch { error ->
                    logStreamErrorIfActive(uid, error, OperationType.LIST, path)
                    throw error
                }
        )
    }

    suspend fun fetchBibleBookmarksOnce(uid: String): Result<List<SavedBibleVerse>> {
        val path = "users/$uid/bible_bookmarks"
        return try {
            require(uid.isNotBlank())
            val snapshot = db.collection("users").document(uid).collection("bible_bookmarks")
                .get(Source.DEFAULT).await()
            val items = snapshot.documents.mapNotNull { parseBibleBookmarkDoc(it) }
                .sortedByDescending { it.savedAtMillis }
            Result.success(items)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.LIST, path)
            Result.failure(e)
        }
    }

    suspend fun fetchBibleHighlightsOnce(uid: String): Result<List<BibleVerseHighlight>> {
        val path = "users/$uid/bible_highlights"
        return try {
            require(uid.isNotBlank())
            val snapshot = db.collection("users").document(uid).collection("bible_highlights")
                .get(Source.DEFAULT).await()
            val items = snapshot.documents.mapNotNull { parseBibleHighlightDoc(it) }
                .sortedByDescending { it.updatedAtMillis }
            Result.success(items)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.LIST, path)
            Result.failure(e)
        }
    }

    suspend fun fetchBibleNotesOnce(uid: String): Result<List<BibleVerseNote>> {
        val path = "users/$uid/bible_notes"
        return try {
            require(uid.isNotBlank())
            val snapshot = db.collection("users").document(uid).collection("bible_notes")
                .get(Source.DEFAULT).await()
            val items = snapshot.documents.mapNotNull { parseBibleNoteDoc(it) }
                .sortedByDescending { it.updatedAtMillis }
            Result.success(items)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.LIST, path)
            Result.failure(e)
        }
    }

    suspend fun upsertBibleBookmarks(items: List<SavedBibleVerse>): Result<Unit> {
        if (items.isEmpty()) return Result.success(Unit)
        var path = "users/bible_bookmarks"
        return try {
            val uid = requireUserId()
            val col = db.collection("users").document(uid).collection("bible_bookmarks")
            path = col.path
            items.chunked(BIBLE_SYNC_BATCH_LIMIT).forEach { chunk ->
                val batch = db.batch()
                var count = 0
                chunk.forEach { item ->
                    val payload = toBibleBookmarkPayload(item) ?: return@forEach
                    val docId = BibleVerseRepository.sanitizeBibleDocId(item.id)
                    batch.set(col.document(docId), payload)
                    count++
                }
                if (count > 0) batch.commit().await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteBibleBookmarks(ids: List<String>): Result<Unit> {
        if (ids.isEmpty()) return Result.success(Unit)
        var path = "users/bible_bookmarks"
        return try {
            val uid = requireUserId()
            val col = db.collection("users").document(uid).collection("bible_bookmarks")
            path = col.path
            ids.distinct().chunked(BIBLE_SYNC_BATCH_LIMIT).forEach { chunk ->
                val batch = db.batch()
                chunk.forEach { rawId ->
                    val docId = BibleVerseRepository.sanitizeBibleDocId(rawId)
                    batch.delete(col.document(docId))
                }
                batch.commit().await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    suspend fun upsertBibleHighlights(items: List<BibleVerseHighlight>): Result<Unit> {
        if (items.isEmpty()) return Result.success(Unit)
        var path = "users/bible_highlights"
        return try {
            val uid = requireUserId()
            val col = db.collection("users").document(uid).collection("bible_highlights")
            path = col.path
            items.chunked(BIBLE_SYNC_BATCH_LIMIT).forEach { chunk ->
                val batch = db.batch()
                var count = 0
                chunk.forEach { item ->
                    val payload = toBibleHighlightPayload(item) ?: return@forEach
                    val docId = BibleVerseRepository.sanitizeBibleDocId(item.id)
                    batch.set(col.document(docId), payload)
                    count++
                }
                if (count > 0) batch.commit().await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteBibleHighlights(ids: List<String>): Result<Unit> {
        if (ids.isEmpty()) return Result.success(Unit)
        var path = "users/bible_highlights"
        return try {
            val uid = requireUserId()
            val col = db.collection("users").document(uid).collection("bible_highlights")
            path = col.path
            ids.distinct().chunked(BIBLE_SYNC_BATCH_LIMIT).forEach { chunk ->
                val batch = db.batch()
                chunk.forEach { rawId ->
                    val docId = BibleVerseRepository.sanitizeBibleDocId(rawId)
                    batch.delete(col.document(docId))
                }
                batch.commit().await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    suspend fun upsertBibleNotes(items: List<BibleVerseNote>): Result<Unit> {
        if (items.isEmpty()) return Result.success(Unit)
        var path = "users/bible_notes"
        return try {
            val uid = requireUserId()
            val col = db.collection("users").document(uid).collection("bible_notes")
            path = col.path
            items.chunked(BIBLE_SYNC_BATCH_LIMIT).forEach { chunk ->
                val batch = db.batch()
                var count = 0
                chunk.forEach { item ->
                    val payload = toBibleNotePayload(item) ?: return@forEach
                    val docId = BibleVerseRepository.sanitizeBibleDocId(item.id)
                    batch.set(col.document(docId), payload)
                    count++
                }
                if (count > 0) batch.commit().await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteBibleNotes(ids: List<String>): Result<Unit> {
        if (ids.isEmpty()) return Result.success(Unit)
        var path = "users/bible_notes"
        return try {
            val uid = requireUserId()
            val col = db.collection("users").document(uid).collection("bible_notes")
            path = col.path
            ids.distinct().chunked(BIBLE_SYNC_BATCH_LIMIT).forEach { chunk ->
                val batch = db.batch()
                chunk.forEach { rawId ->
                    val docId = BibleVerseRepository.sanitizeBibleDocId(rawId)
                    batch.delete(col.document(docId))
                }
                batch.commit().await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    private fun parseBibleBookmarkDoc(doc: DocumentSnapshot): SavedBibleVerse? {
        val data = doc.data ?: return null
        val usfmBook = (data["usfmBook"] as? String)?.trim()?.uppercase().orEmpty()
        val translationCode = (data["translationCode"] as? String)?.trim()?.uppercase()
            ?.takeIf { it.isNotBlank() } ?: BibleTranslation.DEFAULT.code
        val chapter = (data["chapter"] as? Number)?.toInt() ?: return null
        val verseNumber = (data["verseNumber"] as? Number)?.toInt() ?: return null
        val reference = (data["reference"] as? String)?.trim().orEmpty()
        val text = (data["text"] as? String)?.trim().orEmpty()
        val savedAtMillis = (data["savedAtMillis"] as? Number)?.toLong() ?: 0L
        if (usfmBook.length !in 2..10 || chapter !in 1..200 || verseNumber !in 1..200 ||
            reference.isBlank() || text.isBlank()
        ) {
            return null
        }
        return SavedBibleVerse(
            id = BibleVerseRepository.buildVerseId(translationCode, usfmBook, chapter, verseNumber),
            usfmBook = usfmBook,
            chapter = chapter,
            verseNumber = verseNumber,
            reference = reference,
            text = text,
            translationCode = translationCode,
            savedAtMillis = savedAtMillis
        )
    }

    private fun parseBibleHighlightDoc(doc: DocumentSnapshot): BibleVerseHighlight? {
        val data = doc.data ?: return null
        val usfmBook = (data["usfmBook"] as? String)?.trim()?.uppercase().orEmpty()
        val translationCode = (data["translationCode"] as? String)?.trim()?.uppercase()
            ?.takeIf { it.isNotBlank() } ?: BibleTranslation.DEFAULT.code
        val chapter = (data["chapter"] as? Number)?.toInt() ?: return null
        val verseNumber = (data["verseNumber"] as? Number)?.toInt() ?: return null
        val reference = (data["reference"] as? String)?.trim().orEmpty()
        val text = (data["text"] as? String)?.trim().orEmpty()
        val rawColorCode = (data["colorCode"] as? String)?.trim().orEmpty()
        val normalizedColor = BibleHighlightColor.normalizeColorCode(rawColorCode)
        val updatedAtMillis = (data["updatedAtMillis"] as? Number)?.toLong() ?: 0L
        if (usfmBook.length !in 2..10 || chapter !in 1..200 || verseNumber !in 1..200 ||
            reference.isBlank() || text.isBlank() || normalizedColor == null
        ) {
            return null
        }
        return BibleVerseHighlight(
            id = BibleVerseRepository.buildVerseId(translationCode, usfmBook, chapter, verseNumber),
            usfmBook = usfmBook,
            chapter = chapter,
            verseNumber = verseNumber,
            reference = reference,
            text = text,
            translationCode = translationCode,
            colorCode = normalizedColor,
            updatedAtMillis = updatedAtMillis
        )
    }

    private fun parseBibleNoteDoc(doc: DocumentSnapshot): BibleVerseNote? {
        val data = doc.data ?: return null
        val usfmBook = (data["usfmBook"] as? String)?.trim()?.uppercase().orEmpty()
        val translationCode = (data["translationCode"] as? String)?.trim()?.uppercase()
            ?.takeIf { it.isNotBlank() } ?: BibleTranslation.DEFAULT.code
        val chapter = (data["chapter"] as? Number)?.toInt() ?: return null
        val verseNumber = (data["verseNumber"] as? Number)?.toInt() ?: return null
        val reference = (data["reference"] as? String)?.trim().orEmpty()
        val text = (data["text"] as? String)?.trim().orEmpty()
        val noteText = (data["noteText"] as? String)?.trim().orEmpty()
        val updatedAtMillis = (data["updatedAtMillis"] as? Number)?.toLong() ?: 0L
        if (usfmBook.length !in 2..10 || chapter !in 1..200 || verseNumber !in 1..200 ||
            reference.isBlank() || text.isBlank() || noteText.isBlank()
        ) {
            return null
        }
        return BibleVerseNote(
            id = BibleVerseRepository.buildVerseId(translationCode, usfmBook, chapter, verseNumber),
            usfmBook = usfmBook,
            chapter = chapter,
            verseNumber = verseNumber,
            reference = reference,
            text = text,
            translationCode = translationCode,
            noteText = noteText.take(BibleVerseRepository.MAX_NOTE_TEXT_CHARS),
            updatedAtMillis = updatedAtMillis
        )
    }

    private fun toBibleBookmarkPayload(item: SavedBibleVerse): Map<String, Any>? {
        val usfmBook = item.usfmBook.trim().uppercase()
        val translationCode = item.translationCode.trim().uppercase().ifBlank { BibleTranslation.DEFAULT.code }
        val reference = item.reference.trim().take(120)
        val text = item.text.trim().take(4000)
        if (!usfmBook.matches(BIBLE_ALPHA_NUM_REGEX) || usfmBook.length !in 2..10) return null
        if (!translationCode.matches(BIBLE_ALPHA_NUM_REGEX) || translationCode.length !in 1..16) return null
        if (reference.isBlank() || text.isBlank()) return null
        return mapOf(
            "usfmBook" to usfmBook,
            "chapter" to item.chapter.coerceIn(1, 200),
            "verseNumber" to item.verseNumber.coerceIn(1, 200),
            "reference" to reference,
            "text" to text,
            "translationCode" to translationCode,
            "savedAtMillis" to item.savedAtMillis.coerceIn(0L, 9_999_999_999_999L),
            "updatedAt" to FieldValue.serverTimestamp()
        )
    }

    private fun toBibleHighlightPayload(item: BibleVerseHighlight): Map<String, Any>? {
        val validColor = BibleHighlightColor.normalizeColorCode(item.colorCode) ?: return null
        val usfmBook = item.usfmBook.trim().uppercase()
        val translationCode = item.translationCode.trim().uppercase().ifBlank { BibleTranslation.DEFAULT.code }
        val reference = item.reference.trim().take(120)
        val text = item.text.trim().take(4000)
        if (!usfmBook.matches(BIBLE_ALPHA_NUM_REGEX) || usfmBook.length !in 2..10) return null
        if (!translationCode.matches(BIBLE_ALPHA_NUM_REGEX) || translationCode.length !in 1..16) return null
        if (reference.isBlank() || text.isBlank()) return null
        return mapOf(
            "usfmBook" to usfmBook,
            "chapter" to item.chapter.coerceIn(1, 200),
            "verseNumber" to item.verseNumber.coerceIn(1, 200),
            "reference" to reference,
            "text" to text,
            "translationCode" to translationCode,
            "colorCode" to validColor,
            "updatedAtMillis" to item.updatedAtMillis.coerceIn(0L, 9_999_999_999_999L),
            "updatedAt" to FieldValue.serverTimestamp()
        )
    }

    private fun toBibleNotePayload(item: BibleVerseNote): Map<String, Any>? {
        val usfmBook = item.usfmBook.trim().uppercase()
        val translationCode = item.translationCode.trim().uppercase().ifBlank { BibleTranslation.DEFAULT.code }
        val reference = item.reference.trim().take(120)
        val text = item.text.trim().take(4000)
        val noteText = item.noteText.trim().take(BibleVerseRepository.MAX_NOTE_TEXT_CHARS)
        if (!usfmBook.matches(BIBLE_ALPHA_NUM_REGEX) || usfmBook.length !in 2..10) return null
        if (!translationCode.matches(BIBLE_ALPHA_NUM_REGEX) || translationCode.length !in 1..16) return null
        if (reference.isBlank() || text.isBlank() || noteText.isBlank()) return null
        return mapOf(
            "usfmBook" to usfmBook,
            "chapter" to item.chapter.coerceIn(1, 200),
            "verseNumber" to item.verseNumber.coerceIn(1, 200),
            "reference" to reference,
            "text" to text,
            "translationCode" to translationCode,
            "noteText" to noteText,
            "updatedAtMillis" to item.updatedAtMillis.coerceIn(0L, 9_999_999_999_999L),
            "updatedAt" to FieldValue.serverTimestamp()
        )
    }

    suspend fun recordSignedInUser(
        googleDisplayName: String?,
        googleEmail: String?
    ): Result<Unit> {
        var docPath = "users"
        return try {
            val uid = requireUserId()
            val cleanEmail = googleEmail?.trim().orEmpty().take(160)
            val fallbackName = googleDisplayName?.trim()?.takeIf { it.isNotBlank() }
                ?: cleanEmail.substringBefore("@").takeIf { it.isNotBlank() }
                ?: "ALKITAB by raxx User"
            val cleanName = fallbackName.take(80)
            val docRef = db.collection("users").document(uid)
            docPath = docRef.path
            val snap = docRef.get().await()
            if (!snap.exists()) {
                docRef.set(
                    mapOf(
                        "displayName" to cleanName,
                        "email" to cleanEmail,
                        "fellowshipGroup" to FellowshipGroup.UMUM.code,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp(),
                        "lastLoginAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            } else {
                val updates = mutableMapOf<String, Any>(
                    "updatedAt" to FieldValue.serverTimestamp(),
                    "lastLoginAt" to FieldValue.serverTimestamp()
                )
                if (cleanEmail.isNotBlank()) {
                    updates["email"] = cleanEmail
                }
                docRef.update(updates).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docPath)
            Result.failure(e)
        }
    }

    suspend fun saveUserProfile(
        displayName: String,
        fellowshipGroup: FellowshipGroup,
        existingProfile: UserProfile?,
        userEmail: String? = null
    ): Result<Unit> {
        var docPath = "users"
        return try {
            val uid = requireUserId()
            val cleanName = displayName.trim().ifBlank { "ALKITAB by raxx User" }.take(80)
            val cleanEmail = userEmail?.trim().orEmpty().take(160)
            val docRef = db.collection("users").document(uid)
            docPath = docRef.path
            val exists = existingProfile != null || docRef.get().await().exists()
            if (!exists) {
                docRef.set(
                    mapOf(
                        "displayName" to cleanName,
                        "email" to cleanEmail,
                        "fellowshipGroup" to fellowshipGroup.code,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp(),
                        "lastLoginAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            } else {
                val updates = mutableMapOf<String, Any>(
                    "displayName" to cleanName,
                    "fellowshipGroup" to fellowshipGroup.code,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                if (cleanEmail.isNotBlank()) {
                    updates["email"] = cleanEmail
                }
                docRef.update(updates).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docPath)
            Result.failure(e)
        }
    }

    suspend fun updateUserProfilePhoto(
        photoBase64: String?,
        existingProfile: UserProfile?,
        defaultDisplayName: String? = null,
        userEmail: String? = null
    ): Result<Unit> {
        var docPath = "users"
        return try {
            val uid = requireUserId()
            val cleanBase64 = photoBase64?.trim()?.takeIf { it.isNotBlank() }
            if (cleanBase64 != null) {
                require(cleanBase64.length <= 160_000) {
                    AppLanguageManager.tr(
                        "Saiz gambar profil terlalu besar. Sila pilih foto lain.",
                        "Profile photo is too large. Please choose another image."
                    )
                }
            }
            val cleanEmail = userEmail?.trim().orEmpty().take(160)
            val fallbackName = existingProfile?.displayName?.trim()?.takeIf { it.isNotBlank() }
                ?: defaultDisplayName?.trim()?.takeIf { it.isNotBlank() }
                ?: cleanEmail.substringBefore("@").takeIf { it.isNotBlank() }
                ?: "ALKITAB by raxx User"
            val docRef = db.collection("users").document(uid)
            docPath = docRef.path
            val exists = existingProfile != null || docRef.get().await().exists()
            if (!exists) {
                val payload = mutableMapOf<String, Any?>(
                    "displayName" to fallbackName.take(80),
                    "email" to cleanEmail,
                    "fellowshipGroup" to (existingProfile?.resolvedGroup() ?: FellowshipGroup.UMUM).code,
                    "photoBase64" to cleanBase64,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp(),
                    "lastLoginAt" to FieldValue.serverTimestamp()
                ).filterValues { it != null }
                docRef.set(payload).await()
            } else {
                val updates = mapOf<String, Any?>(
                    "photoBase64" to cleanBase64,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                docRef.update(updates).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docPath)
            Result.failure(e)
        }
    }

    // --- APP VERSION CONFIG (/app_config/version) ---

    fun observeAppVersionConfig(uid: String?): Flow<AppVersionConfig?> =
        db.collection("app_config").document("version")
            .snapshots()
            .map { snapshot ->
                if (!snapshot.exists()) null
                else snapshot.toObject(AppVersionConfig::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
            }
            .catch { error ->
                logStreamErrorIfActive(uid, error, OperationType.GET, "app_config/version")
                emit(null)
            }

    // --- WEB APP CONFIG (/app_config/web) ---

    fun observeWebAppConfig(uid: String?): Flow<WebAppConfig?> =
        db.collection("app_config").document("web")
            .snapshots()
            .map { snapshot ->
                if (!snapshot.exists()) null
                else snapshot.toObject(WebAppConfig::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
            }
            .catch { error ->
                logStreamErrorIfActive(uid, error, OperationType.GET, "app_config/web")
                emit(null)
            }

    suspend fun saveWebAppConfig(rawUrl: String): Result<Unit> {
        val uid = auth.currentUser?.uid
            ?: return Result.failure(IllegalStateException("Sila log masuk sebagai admin terlebih dahulu."))
        val trimmed = rawUrl.trim()
        if (trimmed.isNotEmpty() && !trimmed.startsWith("https://", ignoreCase = true)) {
            return Result.failure(IllegalArgumentException("URL mesti bermula dengan https://"))
        }
        if (trimmed.length > 500) {
            return Result.failure(IllegalArgumentException("URL terlalu panjang (maksimum 500 aksara)."))
        }
        val docPath = "app_config/web"
        return try {
            val payload = hashMapOf<String, Any>(
                "webAppUrl" to trimmed,
                "updatedBy" to uid,
                "updatedAt" to FieldValue.serverTimestamp()
            )
            db.collection("app_config").document("web").set(payload).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docPath)
            Result.failure(e)
        }
    }

    // --- CUSTOM BIBLE TRANSLATIONS (/bible_translations/{translationId}) ---

    fun observeCustomBibleTranslations(uid: String?): Flow<List<CustomBibleTranslation>> =
        db.collection(COLLECTION_BIBLE_TRANSLATIONS)
            .snapshots()
            .map { snapshot ->
                snapshot.toObjects(
                    CustomBibleTranslation::class.java,
                    DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                )
                    .filter { it.cleanCode.isNotBlank() && isValidTranslationCode(it.cleanCode) }
                    .sortedBy { it.displayName.lowercase(Locale.ROOT) }
            }
            .catch { error ->
                logStreamErrorIfActive(uid, error, OperationType.LIST, COLLECTION_BIBLE_TRANSLATIONS)
                emit(emptyList())
            }

    suspend fun saveCustomBibleTranslation(item: CustomBibleTranslation): Result<Unit> {
        val uid = auth.currentUser?.uid
            ?: return Result.failure(IllegalStateException("Sila log masuk sebagai admin terlebih dahulu."))
        val cleanCode = sanitizeTranslationCode(item.code)
        if (!isValidTranslationCode(cleanCode)) {
            return Result.failure(IllegalArgumentException("Kod terjemahan mesti 2–12 huruf/angka."))
        }
        val cleanFormat = item.fileFormat.trim().uppercase(Locale.ROOT)
        if (cleanFormat !in setOf("USFM", "SFM", "PDB", "EPUB", "PDF", "USFX", "YES")) {
            return Result.failure(IllegalArgumentException("Format fail tidak disokong: $cleanFormat"))
        }
        val cleanDisplayName = item.displayName.trim().take(100).ifBlank { cleanCode }
        val cleanLanguage = item.languageLabel.trim().take(60).ifBlank { "Custom" }
        val cleanFileName = item.fileName.trim().take(180).ifBlank { "$cleanCode.${cleanFormat.lowercase(Locale.ROOT)}" }
        val cleanUploaderName = item.uploaderName.trim().take(100).ifBlank { "Admin" }
        val docPath = "$COLLECTION_BIBLE_TRANSLATIONS/$cleanCode"
        return try {
            val payload = hashMapOf<String, Any>(
                "code" to cleanCode,
                "displayName" to cleanDisplayName,
                "languageLabel" to cleanLanguage,
                "fileFormat" to cleanFormat,
                "fileName" to cleanFileName,
                "fileSizeBytes" to item.fileSizeBytes.coerceAtLeast(1L),
                "driveFileId" to item.driveFileId.trim().take(128),
                "downloadUrl" to item.downloadUrl.trim().take(500),
                "bookCount" to item.bookCount.coerceIn(1, 150),
                "chapterCount" to item.chapterCount.coerceIn(1, 5000),
                "uploadedBy" to uid,
                "uploaderName" to cleanUploaderName,
                "updatedAt" to FieldValue.serverTimestamp()
            )
            db.collection(COLLECTION_BIBLE_TRANSLATIONS).document(cleanCode).set(payload).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docPath)
            Result.failure(e)
        }
    }

    suspend fun deleteCustomBibleTranslation(code: String): Result<Unit> {
        val cleanCode = sanitizeTranslationCode(code)
        if (!isValidTranslationCode(cleanCode)) {
            return Result.failure(IllegalArgumentException("Kod terjemahan tidak sah."))
        }
        val docPath = "$COLLECTION_BIBLE_TRANSLATIONS/$cleanCode"
        return try {
            db.collection(COLLECTION_BIBLE_TRANSLATIONS).document(cleanCode).delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docPath)
            Result.failure(e)
        }
    }

    // --- PERBINCANGAN KOMUNITI ALA REDDIT (DISCUSSIONS & MULTI-LAYER REPLIES) ---

    fun observeDiscussions(uid: String?, isAdmin: Boolean, isBootstrappedAdmin: Boolean): Flow<List<DiscussionPost>> = flow {
        val path = COLLECTION_DISCUSSIONS
        val sourceFlow: Flow<List<DiscussionPost>> = when {
            !uid.isNullOrBlank() && isAdmin && isBootstrappedAdmin -> {
                db.collection(COLLECTION_DISCUSSIONS).snapshots().map { snapshot ->
                    snapshot.toObjects(
                        DiscussionPost::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    )
                }
            }
            !uid.isNullOrBlank() -> {
                val publishedFlow = db.collection(COLLECTION_DISCUSSIONS)
                    .whereEqualTo("published", true)
                    .snapshots()
                    .map { snapshot ->
                        snapshot.toObjects(
                            DiscussionPost::class.java,
                            DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                        )
                    }
                val ownFlow = db.collection(COLLECTION_DISCUSSIONS)
                    .whereEqualTo("authorId", uid)
                    .snapshots()
                    .map { snapshot ->
                        snapshot.toObjects(
                            DiscussionPost::class.java,
                            DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                        )
                    }
                combine(publishedFlow, ownFlow) { pub, own ->
                    (pub + own).associateBy { it.id }.values.toList()
                }
            }
            else -> {
                db.collection(COLLECTION_DISCUSSIONS)
                    .whereEqualTo("published", true)
                    .snapshots()
                    .map { snapshot ->
                        snapshot.toObjects(
                            DiscussionPost::class.java,
                            DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                        )
                    }
            }
        }
        emitAll(
            sourceFlow
                .map { list ->
                    list.sortedByDescending { it.createdAt ?: it.updatedAt ?: Timestamp(0, 0) }
                }
                .catch { error ->
                    logStreamErrorIfActive(uid, error, OperationType.LIST, path)
                    throw error
                }
        )
    }

    suspend fun getDiscussionReplyCount(discussionId: String): Int? {
        val cleanId = discussionId.trim()
        if (cleanId.isBlank()) return null
        return try {
            db.collection(COLLECTION_DISCUSSIONS)
                .document(cleanId)
                .collection("replies")
                .count()
                .get(AggregateSource.SERVER)
                .await()
                .count
                .toInt()
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            null
        }
    }

    private val allowedDiscussionFileMimes = setOf(
        "application/pdf",
        "application/vnd.openxmlformats-officedocument.wordprocessingml.document",
        "application/vnd.openxmlformats-officedocument.presentationml.presentation",
        "text/plain"
    )

    private suspend fun writeDiscussionFileChunks(
        chunksCollection: com.google.firebase.firestore.CollectionReference,
        authorId: String,
        chunks: List<String>
    ) {
        if (chunks.isEmpty()) return
        // Commit small batches (~6 chunks x 650 KB ≈ 3.9 MB) to stay safely under Firestore's 10 MiB WriteBatch HTTP limit
        chunks.chunked(DISCUSSION_CHUNK_WRITE_BATCH_DOCS).forEachIndexed { batchIdx, group ->
            val batch = db.batch()
            group.forEachIndexed { offset, chunkData ->
                val chunkIndex = batchIdx * DISCUSSION_CHUNK_WRITE_BATCH_DOCS + offset
                val docRef = chunksCollection.document(chunkIndex.toString())
                batch.set(
                    docRef,
                    mapOf(
                        "index" to chunkIndex,
                        "data" to chunkData,
                        "authorId" to authorId,
                        "createdAt" to FieldValue.serverTimestamp()
                    )
                )
            }
            batch.commit().await()
        }
    }

    private suspend fun deleteDocRefsInBatches(
        refs: List<com.google.firebase.firestore.DocumentReference>
    ) {
        if (refs.isEmpty()) return
        refs.chunked(450).forEach { group ->
            val batch = db.batch()
            group.forEach { batch.delete(it) }
            batch.commit().await()
        }
    }

    private suspend fun clearStaleDiscussionFileChunks(
        chunksCollection: com.google.firebase.firestore.CollectionReference,
        keepCount: Int = 0
    ) {
        val docs = runCatching { chunksCollection.get().await().documents }.getOrDefault(emptyList())
        if (docs.isEmpty()) return
        val toDelete = docs.mapNotNull { doc ->
            val idx = doc.getLong("index")?.toInt() ?: doc.id.toIntOrNull()
            if (keepCount <= 0 || idx == null || idx >= keepCount) doc.reference else null
        }
        deleteDocRefsInBatches(toDelete)
    }

    suspend fun loadDiscussionFileBase64(
        discussionId: String,
        replyId: String? = null
    ): Result<String> {
        val cleanDiscussionId = discussionId.trim()
        val cleanReplyId = replyId?.trim()?.takeIf { it.isNotBlank() }
        val chunksPath = if (cleanReplyId == null) {
            "$COLLECTION_DISCUSSIONS/$cleanDiscussionId/file_chunks"
        } else {
            "$COLLECTION_DISCUSSIONS/$cleanDiscussionId/replies/$cleanReplyId/file_chunks"
        }
        return try {
            require(cleanDiscussionId.isNotBlank()) {
                AppLanguageManager.tr("ID perbincangan tidak sah.", "Invalid discussion ID.")
            }
            val discussionRef = db.collection(COLLECTION_DISCUSSIONS).document(cleanDiscussionId)
            val chunksCollection = if (cleanReplyId == null) {
                discussionRef.collection("file_chunks")
            } else {
                discussionRef.collection("replies").document(cleanReplyId).collection("file_chunks")
            }
            val snapshots = chunksCollection.get().await().documents
            if (snapshots.isEmpty()) {
                return Result.failure(
                    IllegalStateException(
                        AppLanguageManager.tr(
                            "Kandungan fail lampiran tidak dijumpai.",
                            "Attached file content not found."
                        )
                    )
                )
            }
            val ordered = snapshots
                .mapNotNull { doc ->
                    val idx = doc.getLong("index")?.toInt() ?: doc.id.toIntOrNull() ?: return@mapNotNull null
                    val data = doc.getString("data") ?: return@mapNotNull null
                    idx to data
                }
                .sortedBy { it.first }
            val combined = buildString {
                ordered.forEach { append(it.second) }
            }
            if (combined.isBlank()) {
                return Result.failure(
                    IllegalStateException(
                        AppLanguageManager.tr("Fail lampiran kosong.", "Attached file is empty.")
                    )
                )
            }
            Result.success(combined)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.LIST, chunksPath)
            Result.failure(e)
        }
    }

    suspend fun createDiscussionPost(
        title: String,
        content: String,
        authorName: String,
        imageBase64: String?,
        fileName: String? = null,
        fileMimeType: String? = null,
        fileSizeBytes: Long? = null,
        fileBase64: String? = null
    ): Result<String> {
        var docPath = COLLECTION_DISCUSSIONS
        return try {
            val uid = requireUserId()
            val cleanTitle = title.trim()
            val cleanContent = content.trim()
            val cleanAuthor = authorName.trim().ifBlank { "ALKITAB by raxx User" }.take(80)
            val cleanBase64 = imageBase64?.takeIf { it.isNotBlank() }
            val cleanFileBase64 = fileBase64?.takeIf { it.isNotBlank() }
            val cleanFileName = if (cleanFileBase64 != null) fileName?.trim()?.take(180)?.takeIf { it.isNotBlank() } else null
            val cleanFileMime = if (cleanFileBase64 != null) fileMimeType?.trim()?.takeIf { it in allowedDiscussionFileMimes } else null
            val cleanFileSize = if (cleanFileBase64 != null) fileSizeBytes?.takeIf { it > 0L } else null

            require(cleanTitle.length >= 3) {
                AppLanguageManager.tr(
                    "Tajuk perbincangan mestilah sekurang-kurangnya 3 aksara.",
                    "Discussion title must be at least 3 characters."
                )
            }
            if (cleanFileBase64 != null) {
                require(cleanFileName != null && cleanFileMime != null) {
                    AppLanguageManager.tr(
                        "Hanya fail PDF, DOCX, PPTX, atau TXT dibenarkan.",
                        "Only PDF, DOCX, PPTX, or TXT files are allowed."
                    )
                }
            }
            require(cleanContent.isNotEmpty() || cleanBase64 != null || cleanFileBase64 != null) {
                AppLanguageManager.tr(
                    "Sila masukkan mesej, pautan, gambar, atau fail PDF/DOCX/PPTX/TXT.",
                    "Please enter text, a link, an image, or a PDF/DOCX/PPTX/TXT file."
                )
            }

            val baseInlineBytes = cleanTitle.toByteArray(Charsets.UTF_8).size +
                cleanContent.toByteArray(Charsets.UTF_8).size +
                (cleanBase64?.length ?: 0)
            val shouldChunkFile = cleanFileBase64 != null &&
                (baseInlineBytes + cleanFileBase64.length) > DISCUSSION_INLINE_PAYLOAD_LIMIT
            val fileChunks = if (shouldChunkFile && cleanFileBase64 != null) {
                cleanFileBase64.chunked(DISCUSSION_FILE_CHUNK_SIZE)
            } else {
                emptyList()
            }
            val inlineFileBase64 = if (shouldChunkFile) null else cleanFileBase64
            require(baseInlineBytes + (inlineFileBase64?.length ?: 0) <= DISCUSSION_MAX_SINGLE_DOC_BYTES) {
                AppLanguageManager.tr(
                    "Teks dan gambar terlalu besar untuk satu mesej. Sila pendekkan teks atau gunakan gambar lebih kecil.",
                    "Text and image are too large for a single post. Please shorten the text or use a smaller image."
                )
            }

            val docRef = db.collection(COLLECTION_DISCUSSIONS).document()
            docPath = docRef.path
            val payload = mapOf<String, Any?>(
                "title" to cleanTitle,
                "content" to cleanContent,
                "authorId" to uid,
                "authorName" to cleanAuthor,
                "imageBase64" to cleanBase64,
                "fileName" to cleanFileName,
                "fileMimeType" to cleanFileMime,
                "fileSizeBytes" to cleanFileSize,
                "fileBase64" to inlineFileBase64,
                "fileChunkCount" to fileChunks.size,
                "likesCount" to 0L,
                "edited" to false,
                "published" to true,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            ).filterValues { it != null }

            docRef.set(payload).await()
            if (fileChunks.isNotEmpty()) {
                try {
                    writeDiscussionFileChunks(docRef.collection("file_chunks"), uid, fileChunks)
                } catch (chunkErr: Exception) {
                    runCatching {
                        clearStaleDiscussionFileChunks(docRef.collection("file_chunks"), 0)
                        docRef.delete().await()
                    }
                    throw chunkErr
                }
            }
            Result.success(docRef.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun updateDiscussionPost(
        discussionId: String,
        title: String,
        content: String,
        imageBase64: String?,
        fileName: String? = null,
        fileMimeType: String? = null,
        fileSizeBytes: Long? = null,
        fileBase64: String? = null,
        existingFileChunkCount: Int = 0
    ): Result<Unit> {
        val cleanId = discussionId.trim()
        val docPath = "$COLLECTION_DISCUSSIONS/$cleanId"
        return try {
            val uid = requireUserId()
            require(cleanId.isNotBlank()) {
                AppLanguageManager.tr("ID perbincangan tidak sah.", "Invalid discussion ID.")
            }
            val cleanTitle = title.trim()
            val cleanContent = content.trim()
            val cleanBase64 = imageBase64?.takeIf { it.isNotBlank() }
            val cleanFileBase64 = fileBase64?.takeIf { it.isNotBlank() }
            val keepingExistingChunks = cleanFileBase64 == null &&
                existingFileChunkCount > 0 &&
                !fileName.isNullOrBlank() &&
                fileMimeType?.trim() in allowedDiscussionFileMimes
            val hasFile = cleanFileBase64 != null || keepingExistingChunks
            val cleanFileName = if (hasFile) fileName?.trim()?.take(180)?.takeIf { it.isNotBlank() } else null
            val cleanFileMime = if (hasFile) fileMimeType?.trim()?.takeIf { it in allowedDiscussionFileMimes } else null
            val cleanFileSize = if (hasFile) fileSizeBytes?.takeIf { it > 0L } else null

            require(cleanTitle.length >= 3) {
                AppLanguageManager.tr(
                    "Tajuk perbincangan mestilah sekurang-kurangnya 3 aksara.",
                    "Discussion title must be at least 3 characters."
                )
            }
            if (hasFile) {
                require(cleanFileName != null && cleanFileMime != null) {
                    AppLanguageManager.tr(
                        "Hanya fail PDF, DOCX, PPTX, atau TXT dibenarkan.",
                        "Only PDF, DOCX, PPTX, or TXT files are allowed."
                    )
                }
            }
            require(cleanContent.isNotEmpty() || cleanBase64 != null || hasFile) {
                AppLanguageManager.tr(
                    "Perbincangan mesti mempunyai teks, gambar, atau fail.",
                    "Discussion must contain text, an image, or a file."
                )
            }

            val baseInlineBytes = cleanTitle.toByteArray(Charsets.UTF_8).size +
                cleanContent.toByteArray(Charsets.UTF_8).size +
                (cleanBase64?.length ?: 0)
            val shouldChunkNewFile = cleanFileBase64 != null &&
                (baseInlineBytes + cleanFileBase64.length) > DISCUSSION_INLINE_PAYLOAD_LIMIT
            require(baseInlineBytes + (if (cleanFileBase64 != null && !shouldChunkNewFile) cleanFileBase64.length else 0) <= DISCUSSION_MAX_SINGLE_DOC_BYTES) {
                AppLanguageManager.tr(
                    "Teks dan gambar terlalu besar untuk satu mesej. Sila pendekkan teks atau gunakan gambar lebih kecil.",
                    "Text and image are too large for a single post. Please shorten the text or use a smaller image."
                )
            }

            val docRef = db.collection(COLLECTION_DISCUSSIONS).document(cleanId)
            val chunksCollection = docRef.collection("file_chunks")

            val (inlineFileBase64, newChunkCount) = when {
                cleanFileBase64 != null -> {
                    if (shouldChunkNewFile) {
                        val fileChunks = cleanFileBase64.chunked(DISCUSSION_FILE_CHUNK_SIZE)
                        writeDiscussionFileChunks(chunksCollection, uid, fileChunks)
                        clearStaleDiscussionFileChunks(chunksCollection, fileChunks.size)
                        null to fileChunks.size
                    } else {
                        clearStaleDiscussionFileChunks(chunksCollection, 0)
                        cleanFileBase64 to 0
                    }
                }
                keepingExistingChunks -> null to existingFileChunkCount
                else -> {
                    clearStaleDiscussionFileChunks(chunksCollection, 0)
                    null to 0
                }
            }

            docRef.update(
                mapOf(
                    "title" to cleanTitle,
                    "content" to cleanContent,
                    "imageBase64" to cleanBase64,
                    "fileName" to cleanFileName,
                    "fileMimeType" to cleanFileMime,
                    "fileSizeBytes" to cleanFileSize,
                    "fileBase64" to inlineFileBase64,
                    "fileChunkCount" to newChunkCount,
                    "edited" to true,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun deleteDiscussionPost(discussionId: String): Result<Unit> {
        val cleanId = discussionId.trim()
        val docPath = "$COLLECTION_DISCUSSIONS/$cleanId"
        return try {
            requireUserId()
            require(cleanId.isNotBlank()) {
                AppLanguageManager.tr("ID perbincangan tidak sah.", "Invalid discussion ID.")
            }
            val discussionRef = db.collection(COLLECTION_DISCUSSIONS).document(cleanId)
            val replyDocs = runCatching {
                discussionRef.collection("replies").get().await().documents
            }.getOrDefault(emptyList())
            val postChunkDocs = runCatching {
                discussionRef.collection("file_chunks").get().await().documents
            }.getOrDefault(emptyList())
            val replyChunkDocs = buildList {
                replyDocs.forEach { replyDoc ->
                    val chunkCount = replyDoc.getLong("fileChunkCount") ?: 0L
                    if (chunkCount > 0L) {
                        val chunks = runCatching {
                            replyDoc.reference.collection("file_chunks").get().await().documents
                        }.getOrDefault(emptyList())
                        addAll(chunks)
                    }
                }
            }

            val subRefs = buildList {
                addAll(replyChunkDocs.map { it.reference })
                addAll(replyDocs.map { it.reference })
                addAll(postChunkDocs.map { it.reference })
            }

            // Delete parent discussion + first chunk of subdocs together so !existsAfter(discussion) covers all batches
            val firstGroup = subRefs.take(450)
            val firstBatch = db.batch()
            firstBatch.delete(discussionRef)
            firstGroup.forEach { firstBatch.delete(it) }
            firstBatch.commit().await()

            if (subRefs.size > 450) {
                deleteDocRefsInBatches(subRefs.drop(450))
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docPath)
            Result.failure(e)
        }
    }

    fun observeDiscussionReplies(discussionId: String, uid: String?): Flow<List<DiscussionReply>> = flow {
        val cleanId = discussionId.trim()
        if (cleanId.isBlank()) {
            emit(emptyList())
            return@flow
        }
        val path = "$COLLECTION_DISCUSSIONS/$cleanId/replies"
        emitAll(
            db.collection(COLLECTION_DISCUSSIONS)
                .document(cleanId)
                .collection("replies")
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        DiscussionReply::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ).sortedWith(
                        compareBy<DiscussionReply> { (it.createdAt ?: it.updatedAt)?.seconds ?: Long.MAX_VALUE }
                            .thenBy { (it.createdAt ?: it.updatedAt)?.nanoseconds ?: Int.MAX_VALUE }
                    )
                }
                .catch { error ->
                    logStreamErrorIfActive(uid, error, OperationType.LIST, path)
                    throw error
                }
        )
    }

    suspend fun createDiscussionReply(
        discussionId: String,
        authorName: String,
        text: String,
        imageBase64: String? = null,
        fileName: String? = null,
        fileMimeType: String? = null,
        fileSizeBytes: Long? = null,
        fileBase64: String? = null,
        parentReplyId: String? = null,
        replyToAuthorName: String? = null
    ): Result<Unit> {
        val cleanDiscussionId = discussionId.trim()
        var docPath = "$COLLECTION_DISCUSSIONS/$cleanDiscussionId/replies"
        return try {
            val uid = requireUserId()
            require(cleanDiscussionId.isNotBlank()) {
                AppLanguageManager.tr("ID perbincangan tidak sah.", "Invalid discussion ID.")
            }
            val cleanText = text.trim()
            val cleanAuthor = authorName.trim().ifBlank { "ALKITAB by raxx User" }.take(80)
            val cleanBase64 = imageBase64?.takeIf { it.isNotBlank() }
            val cleanFileBase64 = fileBase64?.takeIf { it.isNotBlank() }
            val cleanFileName = if (cleanFileBase64 != null) fileName?.trim()?.take(180)?.takeIf { it.isNotBlank() } else null
            val cleanFileMime = if (cleanFileBase64 != null) fileMimeType?.trim()?.takeIf { it in allowedDiscussionFileMimes } else null
            val cleanFileSize = if (cleanFileBase64 != null) fileSizeBytes?.takeIf { it > 0L } else null
            val cleanParentId = parentReplyId?.trim()?.takeIf { it.isNotBlank() }
            val cleanReplyTo = replyToAuthorName?.trim()?.takeIf { it.isNotBlank() }?.take(80)

            if (cleanFileBase64 != null) {
                require(cleanFileName != null && cleanFileMime != null) {
                    AppLanguageManager.tr(
                        "Hanya fail PDF, DOCX, PPTX, atau TXT dibenarkan.",
                        "Only PDF, DOCX, PPTX, or TXT files are allowed."
                    )
                }
            }
            require(cleanText.isNotEmpty() || cleanBase64 != null || cleanFileBase64 != null) {
                AppLanguageManager.tr(
                    "Sila tulis balasan atau lampirkan gambar / fail PDF, DOCX, PPTX, TXT.",
                    "Please enter a reply or attach an image / PDF, DOCX, PPTX, TXT file."
                )
            }

            val baseInlineBytes = cleanText.toByteArray(Charsets.UTF_8).size +
                (cleanBase64?.length ?: 0)
            val shouldChunkFile = cleanFileBase64 != null &&
                (baseInlineBytes + cleanFileBase64.length) > DISCUSSION_INLINE_PAYLOAD_LIMIT
            val fileChunks = if (shouldChunkFile && cleanFileBase64 != null) {
                cleanFileBase64.chunked(DISCUSSION_FILE_CHUNK_SIZE)
            } else {
                emptyList()
            }
            val inlineFileBase64 = if (shouldChunkFile) null else cleanFileBase64
            require(baseInlineBytes + (inlineFileBase64?.length ?: 0) <= DISCUSSION_MAX_SINGLE_DOC_BYTES) {
                AppLanguageManager.tr(
                    "Teks dan gambar terlalu besar untuk satu balasan. Sila pendekkan teks atau gunakan gambar lebih kecil.",
                    "Text and image are too large for a single reply. Please shorten the text or use a smaller image."
                )
            }

            val docRef = db.collection(COLLECTION_DISCUSSIONS)
                .document(cleanDiscussionId)
                .collection("replies")
                .document()
            docPath = docRef.path

            val payload = mapOf<String, Any?>(
                "discussionId" to cleanDiscussionId,
                "authorId" to uid,
                "authorName" to cleanAuthor,
                "text" to cleanText,
                "imageBase64" to cleanBase64,
                "fileName" to cleanFileName,
                "fileMimeType" to cleanFileMime,
                "fileSizeBytes" to cleanFileSize,
                "fileBase64" to inlineFileBase64,
                "fileChunkCount" to fileChunks.size,
                "parentReplyId" to cleanParentId,
                "replyToAuthorName" to cleanReplyTo,
                "likesCount" to 0L,
                "edited" to false,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            ).filterValues { it != null }

            docRef.set(payload).await()
            if (fileChunks.isNotEmpty()) {
                try {
                    writeDiscussionFileChunks(docRef.collection("file_chunks"), uid, fileChunks)
                } catch (chunkErr: Exception) {
                    runCatching {
                        clearStaleDiscussionFileChunks(docRef.collection("file_chunks"), 0)
                        docRef.delete().await()
                    }
                    throw chunkErr
                }
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun updateDiscussionReply(
        discussionId: String,
        replyId: String,
        text: String,
        imageBase64: String?,
        fileName: String? = null,
        fileMimeType: String? = null,
        fileSizeBytes: Long? = null,
        fileBase64: String? = null,
        existingFileChunkCount: Int = 0
    ): Result<Unit> {
        val cleanDiscussionId = discussionId.trim()
        val cleanReplyId = replyId.trim()
        val docPath = "$COLLECTION_DISCUSSIONS/$cleanDiscussionId/replies/$cleanReplyId"
        return try {
            val uid = requireUserId()
            require(cleanDiscussionId.isNotBlank() && cleanReplyId.isNotBlank()) {
                AppLanguageManager.tr("ID balasan tidak sah.", "Invalid reply ID.")
            }
            val cleanText = text.trim()
            val cleanBase64 = imageBase64?.takeIf { it.isNotBlank() }
            val cleanFileBase64 = fileBase64?.takeIf { it.isNotBlank() }
            val keepingExistingChunks = cleanFileBase64 == null &&
                existingFileChunkCount > 0 &&
                !fileName.isNullOrBlank() &&
                fileMimeType?.trim() in allowedDiscussionFileMimes
            val hasFile = cleanFileBase64 != null || keepingExistingChunks
            val cleanFileName = if (hasFile) fileName?.trim()?.take(180)?.takeIf { it.isNotBlank() } else null
            val cleanFileMime = if (hasFile) fileMimeType?.trim()?.takeIf { it in allowedDiscussionFileMimes } else null
            val cleanFileSize = if (hasFile) fileSizeBytes?.takeIf { it > 0L } else null

            if (hasFile) {
                require(cleanFileName != null && cleanFileMime != null) {
                    AppLanguageManager.tr(
                        "Hanya fail PDF, DOCX, PPTX, atau TXT dibenarkan.",
                        "Only PDF, DOCX, PPTX, or TXT files are allowed."
                    )
                }
            }
            require(cleanText.isNotEmpty() || cleanBase64 != null || hasFile) {
                AppLanguageManager.tr(
                    "Balasan mesti mempunyai teks, gambar, atau fail.",
                    "Reply must contain text, an image, or a file."
                )
            }

            val baseInlineBytes = cleanText.toByteArray(Charsets.UTF_8).size +
                (cleanBase64?.length ?: 0)
            val shouldChunkNewFile = cleanFileBase64 != null &&
                (baseInlineBytes + cleanFileBase64.length) > DISCUSSION_INLINE_PAYLOAD_LIMIT
            require(baseInlineBytes + (if (cleanFileBase64 != null && !shouldChunkNewFile) cleanFileBase64.length else 0) <= DISCUSSION_MAX_SINGLE_DOC_BYTES) {
                AppLanguageManager.tr(
                    "Teks dan gambar terlalu besar untuk satu balasan. Sila pendekkan teks atau gunakan gambar lebih kecil.",
                    "Text and image are too large for a single reply. Please shorten the text or use a smaller image."
                )
            }

            val replyRef = db.collection(COLLECTION_DISCUSSIONS)
                .document(cleanDiscussionId)
                .collection("replies")
                .document(cleanReplyId)
            val chunksCollection = replyRef.collection("file_chunks")

            val (inlineFileBase64, newChunkCount) = when {
                cleanFileBase64 != null -> {
                    if (shouldChunkNewFile) {
                        val fileChunks = cleanFileBase64.chunked(DISCUSSION_FILE_CHUNK_SIZE)
                        writeDiscussionFileChunks(chunksCollection, uid, fileChunks)
                        clearStaleDiscussionFileChunks(chunksCollection, fileChunks.size)
                        null to fileChunks.size
                    } else {
                        clearStaleDiscussionFileChunks(chunksCollection, 0)
                        cleanFileBase64 to 0
                    }
                }
                keepingExistingChunks -> null to existingFileChunkCount
                else -> {
                    clearStaleDiscussionFileChunks(chunksCollection, 0)
                    null to 0
                }
            }

            replyRef.update(
                mapOf(
                    "text" to cleanText,
                    "imageBase64" to cleanBase64,
                    "fileName" to cleanFileName,
                    "fileMimeType" to cleanFileMime,
                    "fileSizeBytes" to cleanFileSize,
                    "fileBase64" to inlineFileBase64,
                    "fileChunkCount" to newChunkCount,
                    "edited" to true,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun deleteDiscussionReply(discussionId: String, replyId: String): Result<Unit> {
        val cleanDiscussionId = discussionId.trim()
        val cleanReplyId = replyId.trim()
        val docPath = "$COLLECTION_DISCUSSIONS/$cleanDiscussionId/replies/$cleanReplyId"
        return try {
            requireUserId()
            require(cleanDiscussionId.isNotBlank() && cleanReplyId.isNotBlank()) {
                AppLanguageManager.tr("ID balasan tidak sah.", "Invalid reply ID.")
            }
            val replyRef = db.collection(COLLECTION_DISCUSSIONS)
                .document(cleanDiscussionId)
                .collection("replies")
                .document(cleanReplyId)
            val chunkDocs = runCatching {
                replyRef.collection("file_chunks").get().await().documents
            }.getOrDefault(emptyList())
            val firstBatch = db.batch()
            firstBatch.delete(replyRef)
            chunkDocs.take(450).forEach { firstBatch.delete(it.reference) }
            firstBatch.commit().await()
            if (chunkDocs.size > 450) {
                deleteDocRefsInBatches(chunkDocs.drop(450).map { it.reference })
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docPath)
            Result.failure(e)
        }
    }

    suspend fun toggleDiscussionPostLike(discussionId: String, currentlyLiked: Boolean): Result<Unit> {
        val cleanId = discussionId.trim()
        val docPath = "$COLLECTION_DISCUSSIONS/$cleanId"
        return try {
            val uid = requireUserId()
            require(cleanId.isNotBlank()) {
                AppLanguageManager.tr("ID perbincangan tidak sah.", "Invalid discussion ID.")
            }
            val postRef = db.collection(COLLECTION_DISCUSSIONS).document(cleanId)
            val likeRef = db.collection("users").document(uid).collection("liked_discussions").document(cleanId)
            val batch = db.batch()
            if (currentlyLiked) {
                batch.delete(likeRef)
                batch.update(
                    postRef,
                    mapOf(
                        "likesCount" to FieldValue.increment(-1L),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            } else {
                batch.set(
                    likeRef,
                    mapOf(
                        "discussionId" to cleanId,
                        "createdAt" to FieldValue.serverTimestamp()
                    )
                )
                batch.update(
                    postRef,
                    mapOf(
                        "likesCount" to FieldValue.increment(1L),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            }
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docPath)
            Result.failure(e)
        }
    }

    suspend fun toggleDiscussionReplyLike(
        discussionId: String,
        replyId: String,
        currentlyLiked: Boolean
    ): Result<Unit> {
        val cleanDiscussionId = discussionId.trim()
        val cleanReplyId = replyId.trim()
        val docPath = "$COLLECTION_DISCUSSIONS/$cleanDiscussionId/replies/$cleanReplyId"
        return try {
            val uid = requireUserId()
            require(cleanDiscussionId.isNotBlank() && cleanReplyId.isNotBlank()) {
                AppLanguageManager.tr("ID balasan tidak sah.", "Invalid reply ID.")
            }
            val compositeId = "${cleanDiscussionId}__${cleanReplyId}"
            val replyRef = db.collection(COLLECTION_DISCUSSIONS)
                .document(cleanDiscussionId)
                .collection("replies")
                .document(cleanReplyId)
            val likeRef = db.collection("users")
                .document(uid)
                .collection("liked_discussion_replies")
                .document(compositeId)
            val batch = db.batch()
            if (currentlyLiked) {
                batch.delete(likeRef)
                batch.update(
                    replyRef,
                    mapOf(
                        "likesCount" to FieldValue.increment(-1L),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            } else {
                batch.set(
                    likeRef,
                    mapOf(
                        "discussionId" to cleanDiscussionId,
                        "replyId" to cleanReplyId,
                        "createdAt" to FieldValue.serverTimestamp()
                    )
                )
                batch.update(
                    replyRef,
                    mapOf(
                        "likesCount" to FieldValue.increment(1L),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            }
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docPath)
            Result.failure(e)
        }
    }

    private fun unwrapFirestoreException(error: Throwable): FirebaseFirestoreException? =
        generateSequence(error) { it.cause }
            .filterIsInstance<FirebaseFirestoreException>()
            .firstOrNull()

    private fun logStreamErrorIfActive(
        uid: String?,
        error: Throwable,
        op: OperationType,
        path: String
    ) {
        val firestoreError = unwrapFirestoreException(error)
        if (firestoreError == null && error is CancellationException) throw error
        val exceptionToLog = firestoreError ?: (error as? Exception)
        if (exceptionToLog != null && (uid == null || auth.currentUser?.uid == uid)) {
            handleFirestoreError(exceptionToLog, op, path)
        }
    }

    companion object {
        const val BOOTSTRAPPED_ADMIN_EMAIL = "raxx3004@gmail.com"
        const val COLLECTION_DISCUSSIONS = "discussions"
        const val COLLECTION_BIBLE_TRANSLATIONS = "bible_translations"
        private const val DISCUSSION_FILE_CHUNK_SIZE = 650_000
        private const val DISCUSSION_INLINE_PAYLOAD_LIMIT = 700_000
        private const val DISCUSSION_MAX_SINGLE_DOC_BYTES = 920_000
        private const val DISCUSSION_CHUNK_WRITE_BATCH_DOCS = 6
        private const val BIBLE_SYNC_BATCH_LIMIT = 400
        private val BIBLE_ALPHA_NUM_REGEX = Regex("^[A-Z0-9]+$")
    }
}
