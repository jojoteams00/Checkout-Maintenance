package com.example.data

import android.content.Context
import com.example.R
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

class InspectionRepository(private val db: FirebaseFirestore) {

    constructor(context: Context) : this(
        FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        )
    )

    private val auth = Firebase.auth

    private fun requireUserId(): String {
        val uid = auth.currentUser?.uid
        check(!uid.isNullOrBlank()) { "User must be signed in with Google before accessing Firestore." }
        return uid
    }

    private fun tenanciesCollection(uid: String) =
        db.collection("users").document(uid).collection("tenancies")

    private fun templatesCollection(uid: String) =
        db.collection("users").document(uid).collection("templates")

    private fun photosCollection(uid: String, tenancyId: String) =
        tenanciesCollection(uid).document(tenancyId).collection("photos")

    private fun Throwable.unwrapAndLogIfNeeded(uid: String, op: OperationType, path: String) {
        val firestoreError = generateSequence(this) { it.cause }
            .filterIsInstance<FirebaseFirestoreException>()
            .firstOrNull()
        if (firestoreError == null && this is CancellationException) throw this
        val err = firestoreError ?: (this as? Exception)
        if (err != null && auth.currentUser?.uid == uid) {
            handleFirestoreError(err, op, path)
        }
    }

    // --- Template Operations ---

    fun observeDefaultTemplate(): Flow<ChecklistTemplate?> = flow {
        val uid = requireUserId()
        val docRef = templatesCollection(uid).document(DefaultChecklistSeed.TEMPLATE_ID)
        emitAll(
            docRef.snapshots()
                .map { snapshot ->
                    if (!snapshot.exists()) null
                    else snapshot.toObject(
                        ChecklistTemplate::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    )
                }
                .catch { error ->
                    error.unwrapAndLogIfNeeded(uid, OperationType.GET, docRef.path)
                    throw error
                }
        )
    }

    suspend fun saveDefaultTemplate(
        title: String,
        items: List<TemplateItem>,
        existsAlready: Boolean
    ): Result<Unit> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/templates/${DefaultChecklistSeed.TEMPLATE_ID}"
        return try {
            val uid = requireUserId()
            val cleanTitle = title.trim().ifBlank { DefaultChecklistSeed.TEMPLATE_TITLE }.take(100)
            val cleanItems = items.take(100).mapIndexed { idx, item ->
                item.copy(
                    id = item.id.ifBlank { "item_${idx + 1}" },
                    name = item.name.trim().ifBlank { "Item ${idx + 1}" }.take(120),
                    sortOrder = idx.toLong()
                ).toMap()
            }
            val docRef = templatesCollection(uid).document(DefaultChecklistSeed.TEMPLATE_ID)
            docPath = docRef.path

            if (existsAlready) {
                docRef.update(
                    mapOf(
                        "title" to cleanTitle,
                        "items" to cleanItems,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            } else {
                docRef.set(
                    mapOf(
                        "userId" to uid,
                        "title" to cleanTitle,
                        "items" to cleanItems,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docPath)
            Result.failure(e)
        }
    }

    // --- Tenancy Operations ---

    fun observeTenancies(): Flow<List<Tenancy>> = flow {
        val uid = requireUserId()
        val path = "users/$uid/tenancies"
        emitAll(
            tenanciesCollection(uid)
                .orderBy("updatedAt", Query.Direction.DESCENDING)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        Tenancy::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    )
                }
                .catch { error ->
                    error.unwrapAndLogIfNeeded(uid, OperationType.LIST, path)
                    throw error
                }
        )
    }

    fun observeTenancy(tenancyId: String): Flow<Tenancy?> = flow {
        val uid = requireUserId()
        require(tenancyId.isNotBlank()) { "Tenancy ID cannot be blank" }
        val docRef = tenanciesCollection(uid).document(tenancyId)
        emitAll(
            docRef.snapshots()
                .map { snapshot ->
                    if (!snapshot.exists()) null
                    else snapshot.toObject(
                        Tenancy::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    )
                }
                .catch { error ->
                    error.unwrapAndLogIfNeeded(uid, OperationType.GET, docRef.path)
                    throw error
                }
        )
    }

    suspend fun createTenancy(
        propertyUnit: String,
        tenantName: String,
        templateItems: List<TemplateItem>
    ): Result<String> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/tenancies"
        return try {
            val uid = requireUserId()
            val unit = propertyUnit.trim().take(120)
            require(unit.isNotEmpty()) { "Property / Unit is required." }
            val tenant = tenantName.trim().take(120)
            val sourceItems = if (templateItems.isNotEmpty()) {
                templateItems
            } else {
                DefaultChecklistSeed.defaultTemplateItems()
            }
            val itemMaps = DefaultChecklistSeed.toChecklistStates(sourceItems)
                .take(100)
                .map { it.toMap() }

            val docRef = tenanciesCollection(uid).document()
            docPath = docRef.path
            val payload = mapOf(
                "userId" to uid,
                "propertyUnit" to unit,
                "tenantName" to tenant,
                "status" to TenancyStatus.MOVE_IN_PROGRESS.name,
                "items" to itemMaps,
                "moveInNotes" to "",
                "moveOutNotes" to "",
                "moveInInspectorName" to "",
                "moveInTenantSignerName" to tenant,
                "moveInInspectorSig" to "",
                "moveInTenantSig" to "",
                "moveOutInspectorName" to "",
                "moveOutTenantSignerName" to tenant,
                "moveOutInspectorSig" to "",
                "moveOutTenantSig" to "",
                "photoCount" to 0L,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            docRef.set(payload).await()
            Result.success(docRef.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun updateTenancy(
        tenancyId: String,
        fields: Map<String, Any>
    ): Result<Unit> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/tenancies/$tenancyId"
        return try {
            val uid = requireUserId()
            require(tenancyId.isNotBlank()) { "Tenancy ID cannot be blank" }
            val docRef = tenanciesCollection(uid).document(tenancyId)
            docPath = docRef.path
            val updateMap = fields.toMutableMap()
            updateMap["updatedAt"] = FieldValue.serverTimestamp()
            docRef.update(updateMap).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun deleteTenancy(tenancyId: String): Result<Unit> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/tenancies/$tenancyId"
        return try {
            val uid = requireUserId()
            require(tenancyId.isNotBlank()) { "Tenancy ID cannot be blank" }
            val photosSnap = photosCollection(uid, tenancyId).get().await()
            val docRef = tenanciesCollection(uid).document(tenancyId)
            docPath = docRef.path
            val batch = db.batch()
            photosSnap.documents.forEach { batch.delete(it.reference) }
            batch.delete(docRef)
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docPath)
            Result.failure(e)
        }
    }

    // --- Photo Operations ---

    fun observePhotos(tenancyId: String): Flow<List<InspectionPhoto>> = flow {
        val uid = requireUserId()
        require(tenancyId.isNotBlank()) { "Tenancy ID cannot be blank" }
        val colRef = photosCollection(uid, tenancyId)
        emitAll(
            colRef.snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        InspectionPhoto::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ).sortedBy { it.createdAt?.seconds ?: 0L }
                }
                .catch { error ->
                    error.unwrapAndLogIfNeeded(uid, OperationType.LIST, colRef.path)
                    throw error
                }
        )
    }

    suspend fun addPhoto(
        tenancyId: String,
        itemId: String,
        phase: InspectionPhase,
        jpegBase64: String,
        caption: String,
        newTotalPhotoCount: Long
    ): Result<String> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/tenancies/$tenancyId/photos"
        return try {
            val uid = requireUserId()
            require(tenancyId.isNotBlank() && itemId.isNotBlank()) { "Invalid tenancy or item ID" }
            require(jpegBase64.length in 10..350_000) { "Photo is too large to sync. Try another image." }

            val photoRef = photosCollection(uid, tenancyId).document()
            val tenancyRef = tenanciesCollection(uid).document(tenancyId)
            docPath = photoRef.path

            val payload = mapOf(
                "userId" to uid,
                "tenancyId" to tenancyId,
                "itemId" to itemId.take(128),
                "phase" to phase.name,
                "jpegBase64" to jpegBase64,
                "caption" to caption.trim().take(200),
                "createdAt" to FieldValue.serverTimestamp()
            )
            val batch = db.batch()
            batch.set(photoRef, payload)
            batch.update(
                tenancyRef,
                mapOf(
                    "photoCount" to newTotalPhotoCount.coerceIn(0L, 600L),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            batch.commit().await()
            Result.success(photoRef.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun updatePhotoCaption(
        tenancyId: String,
        photoId: String,
        caption: String
    ): Result<Unit> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/tenancies/$tenancyId/photos/$photoId"
        return try {
            val uid = requireUserId()
            val docRef = photosCollection(uid, tenancyId).document(photoId)
            docPath = docRef.path
            docRef.update(mapOf("caption" to caption.trim().take(200))).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun deletePhoto(
        tenancyId: String,
        photoId: String,
        newTotalPhotoCount: Long
    ): Result<Unit> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/tenancies/$tenancyId/photos/$photoId"
        return try {
            val uid = requireUserId()
            val photoRef = photosCollection(uid, tenancyId).document(photoId)
            val tenancyRef = tenanciesCollection(uid).document(tenancyId)
            docPath = photoRef.path
            val batch = db.batch()
            batch.delete(photoRef)
            batch.update(
                tenancyRef,
                mapOf(
                    "photoCount" to newTotalPhotoCount.coerceIn(0L, 600L),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docPath)
            Result.failure(e)
        }
    }
}
