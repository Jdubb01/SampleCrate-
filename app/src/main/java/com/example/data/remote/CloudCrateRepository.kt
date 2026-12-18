package com.example.data.remote

import com.example.data.model.SampleAnalysisResult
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

sealed interface CloudSyncState {
    data object Loading : CloudSyncState
    data class Success(val scans: List<SampleAnalysisResult>) : CloudSyncState
    data class Error(val message: String) : CloudSyncState
}

class CloudCrateRepository(
    private val db: FirebaseFirestore
) {
    private val auth = Firebase.auth

    private fun requireUserId(): String {
        return auth.currentUser?.uid
            ?: throw IllegalStateException("User must be signed in with Google before accessing Cloud Crate.")
    }

    suspend fun syncUserProfile(): Result<Unit> {
        val current = auth.currentUser
        val uid = current?.uid ?: return Result.failure(IllegalStateException("Not signed in"))
        val docRef = db.collection("users").document(uid)
        val path = docRef.path
        return try {
            val displayName = current.displayName?.takeIf { it.isNotBlank() }?.take(120)
                ?: current.email?.substringBefore("@")?.take(120)
                ?: "Producer"
            val email = current.email?.takeIf { it.isNotBlank() }?.take(160)
            val photoUrl = current.photoUrl?.toString()?.takeIf { it.isNotBlank() }?.take(500)

            val exists = docRef.get().await().exists()
            if (!exists) {
                val payload = mapOf(
                    "uid" to uid,
                    "displayName" to displayName,
                    "email" to email,
                    "photoUrl" to photoUrl,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                ).filterValues { it != null }.mapValues { it.value!! }
                docRef.set(payload).await()
            } else {
                val updatePayload = mapOf(
                    "displayName" to displayName,
                    "email" to email,
                    "photoUrl" to photoUrl,
                    "updatedAt" to FieldValue.serverTimestamp()
                ).filterValues { it != null }.mapValues { it.value!! }
                docRef.update(updatePayload).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    fun observeUserScans(): Flow<List<SampleAnalysisResult>> = flow {
        val uid = requireUserId()
        val path = "users/$uid/scans"
        emitAll(
            db.collection("users")
                .document(uid)
                .collection("scans")
                .orderBy("timestampMs", Query.Direction.DESCENDING)
                .snapshots()
                .map { snapshot ->
                    snapshot.documents.mapNotNull { doc ->
                        runCatching {
                            doc.toObject(
                                CloudSampleScan::class.java,
                                DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                            )?.toDomain()
                        }.getOrNull()
                    }
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val exceptionToLog = firestoreError ?: (error as? Exception)
                    if (exceptionToLog != null && auth.currentUser?.uid == uid) {
                        handleFirestoreError(exceptionToLog, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    suspend fun saveScan(scan: SampleAnalysisResult): Result<Unit> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/scans/${scan.scanId}"
        return try {
            val uid = requireUserId()
            require(scan.scanId.isNotBlank()) { "Scan ID must not be blank" }
            val docRef = db.collection("users")
                .document(uid)
                .collection("scans")
                .document(scan.scanId)
            docPath = docRef.path

            val exists = docRef.get().await().exists()
            if (!exists) {
                docRef.set(CloudScanSerializer.toCreatePayload(uid, scan)).await()
            } else {
                docRef.update(CloudScanSerializer.toUpdatePayload(scan)).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docPath)
            Result.failure(e)
        }
    }

    suspend fun deleteScan(scanId: String): Result<Unit> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/scans/$scanId"
        return try {
            val uid = requireUserId()
            require(scanId.isNotBlank()) { "Scan ID must not be blank for delete" }
            val docRef = db.collection("users")
                .document(uid)
                .collection("scans")
                .document(scanId)
            docPath = docRef.path
            docRef.delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docPath)
            Result.failure(e)
        }
    }
}
