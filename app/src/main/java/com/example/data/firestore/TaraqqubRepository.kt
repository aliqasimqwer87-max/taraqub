package com.example.data.firestore

import android.content.Context
import com.example.R
import com.example.data.model.MatchedWinner
import com.example.data.model.QueueItem
import com.example.data.model.QueueItemStatus
import com.example.data.model.RoundHistory
import com.example.data.model.RoundMode
import com.example.data.model.UserProfile
import com.example.domain.ArabicNormalizer
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await

/**
 * Per-user authenticated Firestore repository targeting the provisioned named database ID.
 * All writes return Result<T>, omit @DocumentId keys, use server timestamps, and never swallow CancellationException.
 */
class TaraqqubRepository(private val db: FirebaseFirestore) {

    constructor(context: Context) : this(
        FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        )
    )

    private val auth = Firebase.auth

    private fun requireUserId(): String =
        auth.currentUser?.uid?.takeIf { it.isNotBlank() }
            ?: throw IllegalStateException("يجب تسجيل الدخول بحساب Google أولاً")

    private fun userDoc(uid: String) = db.collection("users").document(uid)
    private fun queueCollection(uid: String) = userDoc(uid).collection("answer_queue")
    private fun roundsCollection(uid: String) = userDoc(uid).collection("rounds")

    fun observeProfile(): Flow<UserProfile?> = flow {
        val uid = requireUserId()
        val path = "users/$uid"
        emitAll(
            userDoc(uid).snapshots()
                .map { snapshot ->
                    snapshot.toObject(UserProfile::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }
                .catch { error -> logFlowError(error, OperationType.GET, path, uid); throw error }
        )
    }

    fun observeQueue(): Flow<List<QueueItem>> = flow {
        val uid = requireUserId()
        val path = "users/$uid/answer_queue"
        emitAll(
            queueCollection(uid)
                .orderBy("orderIndex", Query.Direction.ASCENDING)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(QueueItem::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }
                .catch { error -> logFlowError(error, OperationType.LIST, path, uid); throw error }
        )
    }

    fun observeRounds(): Flow<List<RoundHistory>> = flow {
        val uid = requireUserId()
        val path = "users/$uid/rounds"
        emitAll(
            roundsCollection(uid)
                .orderBy("createdAt", Query.Direction.DESCENDING)
                .limit(50)
                .snapshots()
                .map { snapshot ->
                    val cutoffMs = System.currentTimeMillis() - ROUND_TTL_MS
                    snapshot.toObjects(RoundHistory::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .filter { round ->
                            val tsMs = round.createdAt?.toDate()?.time ?: System.currentTimeMillis()
                            tsMs >= cutoffMs
                        }
                }
                .catch { error -> logFlowError(error, OperationType.LIST, path, uid); throw error }
        )
    }

    suspend fun ensureProfileExists(
        displayName: String,
        email: String,
        initialTiktokUsername: String
    ): Result<Unit> {
        var path = "users/${auth.currentUser?.uid ?: "unauthenticated"}"
        return try {
            val uid = requireUserId()
            val ref = userDoc(uid)
            path = ref.path
            val existing = ref.get().await()
            if (!existing.exists()) {
                val cleanName = ArabicNormalizer.sanitizeDisplayText(displayName, 80).ifBlank { "مضيف ترقب" }
                val cleanEmail = ArabicNormalizer.validateAndNormalizeGmail(email)
                    .getOrDefault(email.trim().lowercase().take(120))
                val cleanTiktok = ArabicNormalizer.sanitizeTikTokUsername(initialTiktokUsername).take(40)
                val payload = mapOf(
                    "userId" to uid,
                    "displayName" to cleanName,
                    "email" to cleanEmail,
                    "tiktokUsername" to cleanTiktok,
                    "developerTiktokUrl" to UserProfile.DEFAULT_DEV_TIKTOK_URL,
                    "wssBridgeUrl" to "",
                    "showAvatars" to true,
                    "autoAdvanceQueue" to false,
                    "smartArabicMatch" to true,
                    "privacyMaskInQueue" to true,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                ref.set(payload).await()
            } else {
                val updates = mutableMapOf<String, Any>()
                if (initialTiktokUsername.isNotBlank()) {
                    updates["tiktokUsername"] = ArabicNormalizer.sanitizeTikTokUsername(initialTiktokUsername).take(40)
                }
                val existingDevUrl = existing.getString("developerTiktokUrl").orEmpty().trim().trimEnd('/')
                if (existingDevUrl.isEmpty() || existingDevUrl == "https://www.tiktok.com") {
                    updates["developerTiktokUrl"] = UserProfile.DEFAULT_DEV_TIKTOK_URL
                }
                if (updates.isNotEmpty()) {
                    updates["updatedAt"] = FieldValue.serverTimestamp()
                    ref.update(updates).await()
                }
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun updateProfileSettings(updates: Map<String, Any>): Result<Unit> {
        var path = "users/${auth.currentUser?.uid ?: "unauthenticated"}"
        return try {
            val uid = requireUserId()
            val ref = userDoc(uid)
            path = ref.path
            val allowedKeys = setOf(
                "displayName", "email", "tiktokUsername", "developerTiktokUrl",
                "wssBridgeUrl", "showAvatars", "autoAdvanceQueue",
                "smartArabicMatch", "privacyMaskInQueue"
            )
            val safeUpdates = updates.filterKeys { it in allowedKeys }.toMutableMap()
            safeUpdates["updatedAt"] = FieldValue.serverTimestamp()
            ref.update(safeUpdates).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun addQueueItem(
        orderIndex: Int,
        promptLabel: String,
        answers: List<String>,
        smartArabic: Boolean
    ): Result<String> {
        var path = "users/${auth.currentUser?.uid ?: "unauthenticated"}/answer_queue"
        return try {
            val uid = requireUserId()
            require(orderIndex in 0..39) { "الحد الأقصى للطابور هو 40 إجابة" }
            val cleanAnswers = answers.map { it.trim() }.filter { it.isNotEmpty() }.distinct().take(10)
            require(cleanAnswers.isNotEmpty()) { "أدخل كلمة أو إجابة واحدة على الأقل" }
            val normalized = cleanAnswers.map { ArabicNormalizer.normalize(it, smartArabic).ifEmpty { it.lowercase() } }

            val docRef = queueCollection(uid).document()
            path = docRef.path
            val payload = mapOf(
                "userId" to uid,
                "orderIndex" to orderIndex.toLong(),
                "promptLabel" to promptLabel.trim().take(100),
                "answers" to cleanAnswers,
                "normalizedAnswers" to normalized,
                "status" to QueueItemStatus.WAITING.name,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            docRef.set(payload).await()
            Result.success(docRef.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    /**
     * Atomically distributes up to 40 answer entries across numbered questions (السؤال 1 .. السؤال 40)
     * in a single Firestore batch write complying with existing security rules.
     */
    suspend fun addBulkQueueItems(
        entries: List<List<String>>,
        replaceExisting: Boolean,
        smartArabic: Boolean
    ): Result<Int> {
        var path = "users/${auth.currentUser?.uid ?: "unauthenticated"}/answer_queue"
        return try {
            val uid = requireUserId()
            require(entries.isNotEmpty()) { "أدخل كلمة واحدة على الأقل" }

            val existingSnap = queueCollection(uid).get().await()
            val batch = db.batch()
            val occupied = mutableSetOf<Int>()

            if (replaceExisting) {
                existingSnap.documents.forEach { batch.delete(it.reference) }
            } else {
                existingSnap.documents.forEach { doc ->
                    val idx = doc.getLong("orderIndex")?.toInt()
                    if (idx != null && idx in 0..39) occupied.add(idx)
                }
            }

            val freeSlots = (0..39).filter { it !in occupied }
            var createdCount = 0

            for (entry in entries) {
                if (createdCount >= freeSlots.size) break
                val cleanAnswers = entry
                    .map { it.trim() }
                    .filter { it.isNotEmpty() }
                    .distinct()
                    .take(10)
                if (cleanAnswers.isEmpty()) continue

                val slot = freeSlots[createdCount]
                val normalized = cleanAnswers.map {
                    ArabicNormalizer.normalize(it, smartArabic).ifEmpty { it.lowercase() }
                }
                val docRef = queueCollection(uid).document()
                path = docRef.path
                val payload = mapOf(
                    "userId" to uid,
                    "orderIndex" to slot.toLong(),
                    "promptLabel" to "السؤال ${slot + 1}",
                    "answers" to cleanAnswers,
                    "normalizedAnswers" to normalized,
                    "status" to QueueItemStatus.WAITING.name,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                batch.set(docRef, payload)
                createdCount++
            }

            require(createdCount > 0) { "الطابور ممتلئ (40 سؤالاً) — اختر استبدال الطابور" }
            batch.commit().await()
            Result.success(createdCount)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun updateQueueItem(
        itemId: String,
        promptLabel: String? = null,
        answers: List<String>? = null,
        orderIndex: Int? = null,
        status: QueueItemStatus? = null,
        smartArabic: Boolean = true
    ): Result<Unit> {
        var path = "users/${auth.currentUser?.uid ?: "unauthenticated"}/answer_queue/$itemId"
        return try {
            val uid = requireUserId()
            require(itemId.isNotBlank()) { "معرف الإجابة غير صالح" }
            val docRef = queueCollection(uid).document(itemId)
            path = docRef.path
            val updates = mutableMapOf<String, Any>("updatedAt" to FieldValue.serverTimestamp())
            if (promptLabel != null) updates["promptLabel"] = promptLabel.trim().take(100)
            if (orderIndex != null) {
                require(orderIndex in 0..39) { "الترتيب خارج النطاق المسموح (0..39)" }
                updates["orderIndex"] = orderIndex.toLong()
            }
            if (status != null) updates["status"] = status.name
            if (answers != null) {
                val cleanAnswers = answers.map { it.trim() }.filter { it.isNotEmpty() }.distinct().take(10)
                require(cleanAnswers.isNotEmpty()) { "أدخل كلمة واحدة على الأقل" }
                updates["answers"] = cleanAnswers
                updates["normalizedAnswers"] = cleanAnswers.map {
                    ArabicNormalizer.normalize(it, smartArabic).ifEmpty { it.lowercase() }
                }
            }
            docRef.update(updates).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun swapQueueOrder(
        first: QueueItem,
        second: QueueItem,
        firstNewIndex: Int = second.orderIndex.toInt().coerceIn(0, 39),
        secondNewIndex: Int = first.orderIndex.toInt().coerceIn(0, 39)
    ): Result<Unit> {
        var path = "users/${auth.currentUser?.uid ?: "unauthenticated"}/answer_queue"
        return try {
            val uid = requireUserId()
            val batch = db.batch()
            val firstRef = queueCollection(uid).document(first.id)
            val secondRef = queueCollection(uid).document(second.id)
            batch.update(
                firstRef,
                mapOf("orderIndex" to firstNewIndex.toLong(), "updatedAt" to FieldValue.serverTimestamp())
            )
            batch.update(
                secondRef,
                mapOf("orderIndex" to secondNewIndex.toLong(), "updatedAt" to FieldValue.serverTimestamp())
            )
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteQueueItem(itemId: String): Result<Unit> {
        var path = "users/${auth.currentUser?.uid ?: "unauthenticated"}/answer_queue/$itemId"
        return try {
            val uid = requireUserId()
            val docRef = queueCollection(uid).document(itemId)
            path = docRef.path
            docRef.delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    suspend fun saveCompletedRound(
        promptLabel: String,
        revealedAnswer: String,
        tiktokUsername: String,
        totalParticipants: Int,
        winners: List<MatchedWinner>,
        mode: RoundMode
    ): Result<Unit> {
        var path = "users/${auth.currentUser?.uid ?: "unauthenticated"}/rounds"
        return try {
            val uid = requireUserId()
            val docRef = roundsCollection(uid).document()
            path = docRef.path
            val winnerMaps = winners.take(10).map { w ->
                mapOf(
                    "rank" to w.rank.toLong(),
                    "username" to w.uniqueUsername.take(40),
                    "comment" to "",
                    "deltaMs" to w.deltaFromStartMs
                )
            }
            val payload = mapOf(
                "userId" to uid,
                "promptLabel" to promptLabel.trim().take(100),
                "revealedAnswer" to "—",
                "tiktokUsername" to ArabicNormalizer.sanitizeTikTokUsername(tiktokUsername).take(40),
                "totalParticipants" to totalParticipants.coerceIn(0, 1_000_000).toLong(),
                "topWinners" to winnerMaps,
                "mode" to mode.name,
                "createdAt" to FieldValue.serverTimestamp()
            )
            docRef.set(payload).await()
            pruneExpiredRounds()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    /**
     * Deletes round history entries older than 30 minutes (ROUND_TTL_MS) from Firestore.
     */
    suspend fun pruneExpiredRounds(): Result<Int> {
        var path = "users/${auth.currentUser?.uid ?: "unauthenticated"}/rounds"
        return try {
            val uid = requireUserId()
            val cutoffTimestamp = com.google.firebase.Timestamp(
                java.util.Date(System.currentTimeMillis() - ROUND_TTL_MS)
            )
            val expiredSnap = roundsCollection(uid)
                .whereLessThan("createdAt", cutoffTimestamp)
                .get()
                .await()
            if (expiredSnap.isEmpty) return Result.success(0)
            expiredSnap.documents.chunked(400).forEach { chunk ->
                val batch = db.batch()
                chunk.forEach { batch.delete(it.reference) }
                batch.commit().await()
            }
            Result.success(expiredSnap.size())
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteRound(roundId: String): Result<Unit> {
        var path = "users/${auth.currentUser?.uid ?: "unauthenticated"}/rounds/$roundId"
        return try {
            val uid = requireUserId()
            val docRef = roundsCollection(uid).document(roundId)
            path = docRef.path
            docRef.delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    companion object {
        const val ROUND_TTL_MS: Long = 30L * 60L * 1000L
    }

    /**
     * Permanently deletes the authenticated user's queue items, round history, and profile document
     * (required for Google Play user data deletion compliance).
     */
    suspend fun deleteAllUserData(): Result<Unit> {
        var path = "users/${auth.currentUser?.uid ?: "unauthenticated"}"
        return try {
            val uid = requireUserId()
            val queueSnap = queueCollection(uid).get().await()
            val roundsSnap = roundsCollection(uid).get().await()
            val docsToDelete = queueSnap.documents + roundsSnap.documents
            docsToDelete.chunked(400).forEach { chunk ->
                val batch = db.batch()
                chunk.forEach { batch.delete(it.reference) }
                batch.commit().await()
            }
            path = userDoc(uid).path
            userDoc(uid).delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    private fun logFlowError(error: Throwable, op: OperationType, path: String, uid: String) {
        val firestoreError = generateSequence(error) { it.cause }
            .filterIsInstance<FirebaseFirestoreException>()
            .firstOrNull()
        if (firestoreError == null && error is CancellationException) throw error
        val target = firestoreError ?: (error as? Exception)
        if (target != null && auth.currentUser?.uid == uid) {
            handleFirestoreError(target, op, path)
        }
    }
}
