package com.example.ui.viewmodel

import android.content.Context
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.ChecklistItemState
import com.example.data.InspectionPhase
import com.example.data.InspectionPhoto
import com.example.data.InspectionRepository
import com.example.data.ItemCondition
import com.example.data.Tenancy
import com.example.data.TenancyStatus
import com.example.data.UiState
import com.example.data.friendlyFirestoreMessage
import com.example.util.DateUtils
import com.example.util.ImageHelper
import com.example.util.PdfReportGenerator
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.util.UUID

enum class DetailTab(val label: String) {
    MOVE_IN("Move-In"),
    MOVE_OUT("Move-Out"),
    COMPARE("Compare")
}

class TenancyDetailViewModel(
    private val tenancyId: String,
    private val repository: InspectionRepository
) : ViewModel() {

    val tenancyState: StateFlow<UiState<Tenancy>> = repository.observeTenancy(tenancyId)
        .map<Tenancy?, UiState<Tenancy>> { tenancy ->
            if (tenancy == null) UiState.Error("This inspection could not be found.")
            else UiState.Success(tenancy)
        }
        .catch { error ->
            val fsError = generateSequence(error) { it.cause }
                .filterIsInstance<FirebaseFirestoreException>()
                .firstOrNull()
            if (fsError == null && error is CancellationException) throw error
            emit(UiState.Error(friendlyFirestoreMessage(fsError ?: error)))
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000L),
            initialValue = UiState.Loading
        )

    val photosState: StateFlow<List<InspectionPhoto>> = repository.observePhotos(tenancyId)
        .catch { error ->
            val fsError = generateSequence(error) { it.cause }
                .filterIsInstance<FirebaseFirestoreException>()
                .firstOrNull()
            if (fsError == null && error is CancellationException) throw error
            emit(emptyList())
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000L),
            initialValue = emptyList()
        )

    private val _selectedTab = MutableStateFlow(DetailTab.MOVE_IN)
    val selectedTab: StateFlow<DetailTab> = _selectedTab.asStateFlow()

    private val _isBusyPhoto = MutableStateFlow(false)
    val isBusyPhoto: StateFlow<Boolean> = _isBusyPhoto.asStateFlow()

    private val _isExportingPdf = MutableStateFlow(false)
    val isExportingPdf: StateFlow<Boolean> = _isExportingPdf.asStateFlow()

    private val _messages = MutableSharedFlow<String>(extraBufferCapacity = 6)
    val messages: SharedFlow<String> = _messages.asSharedFlow()

    fun selectTab(tab: DetailTab) {
        _selectedTab.value = tab
    }

    private fun currentTenancy(): Tenancy? =
        (tenancyState.value as? UiState.Success)?.data

    fun updateUnitDetails(propertyUnit: String, tenantName: String) {
        val unit = propertyUnit.trim().take(120)
        if (unit.isEmpty()) {
            _messages.tryEmit("Property / Unit name cannot be empty.")
            return
        }
        viewModelScope.launch {
            repository.updateTenancy(
                tenancyId,
                mapOf(
                    "propertyUnit" to unit,
                    "tenantName" to tenantName.trim().take(120)
                )
            ).onSuccess {
                _messages.tryEmit("Unit details updated.")
            }.onFailure { err ->
                _messages.tryEmit(friendlyFirestoreMessage(err))
            }
        }
    }

    fun updateStatus(status: TenancyStatus) {
        viewModelScope.launch {
            repository.updateTenancy(tenancyId, mapOf("status" to status.name))
                .onFailure { err -> _messages.tryEmit(friendlyFirestoreMessage(err)) }
        }
    }

    fun setItemCondition(
        itemId: String,
        phase: InspectionPhase,
        condition: ItemCondition
    ) {
        val tenancy = currentTenancy() ?: return
        val today = DateUtils.todayIso()
        val updatedItems = tenancy.sortedItems.mapIndexed { idx, item ->
            val base = item.copy(sortOrder = idx.toLong())
            if (base.id != itemId) base
            else if (phase == InspectionPhase.MOVE_IN) {
                base.copy(
                    moveInCondition = condition.name,
                    moveInDate = if (condition != ItemCondition.UNCHECKED && base.moveInDate.isBlank()) today else base.moveInDate
                )
            } else {
                base.copy(
                    moveOutCondition = condition.name,
                    moveOutDate = if (condition != ItemCondition.UNCHECKED && base.moveOutDate.isBlank()) today else base.moveOutDate
                )
            }
        }
        persistItems(updatedItems)
    }

    fun updateItemDetails(
        itemId: String,
        phase: InspectionPhase,
        newName: String,
        condition: ItemCondition,
        date: String,
        remarks: String
    ) {
        val tenancy = currentTenancy() ?: return
        val cleanName = newName.trim().take(120)
        if (cleanName.isEmpty()) {
            _messages.tryEmit("Item name cannot be empty.")
            return
        }
        val cleanDate = date.trim().take(32)
        val cleanRemarks = remarks.trim().take(500)
        val updatedItems = tenancy.sortedItems.mapIndexed { idx, item ->
            val base = item.copy(sortOrder = idx.toLong())
            if (base.id != itemId) base
            else if (phase == InspectionPhase.MOVE_IN) {
                base.copy(
                    name = cleanName,
                    moveInCondition = condition.name,
                    moveInDate = cleanDate,
                    moveInRemarks = cleanRemarks
                )
            } else {
                base.copy(
                    name = cleanName,
                    moveOutCondition = condition.name,
                    moveOutDate = cleanDate,
                    moveOutRemarks = cleanRemarks
                )
            }
        }
        persistItems(updatedItems, successMessage = "Item saved.")
    }

    fun addCustomItem(name: String) {
        val tenancy = currentTenancy() ?: return
        val cleanName = name.trim().take(120)
        if (cleanName.isEmpty()) {
            _messages.tryEmit("Please enter an item name.")
            return
        }
        val current = tenancy.sortedItems
        if (current.size >= 100) {
            _messages.tryEmit("Maximum 100 items per inspection.")
            return
        }
        val newItem = ChecklistItemState(
            id = "custom_${UUID.randomUUID().toString().take(8)}",
            name = cleanName,
            sortOrder = current.size.toLong()
        )
        persistItems(current + newItem, successMessage = "Added \"$cleanName\".")
    }

    fun deleteItem(itemId: String) {
        val tenancy = currentTenancy() ?: return
        val updated = tenancy.sortedItems
            .filterNot { it.id == itemId }
            .mapIndexed { idx, item -> item.copy(sortOrder = idx.toLong()) }
        persistItems(updated, successMessage = "Item removed.")
    }

    fun moveItem(itemId: String, moveUp: Boolean) {
        val tenancy = currentTenancy() ?: return
        val list = tenancy.sortedItems.toMutableList()
        val idx = list.indexOfFirst { it.id == itemId }
        if (idx == -1) return
        val target = if (moveUp) idx - 1 else idx + 1
        if (target !in list.indices) return
        val temp = list[idx]
        list[idx] = list[target]
        list[target] = temp
        val reindexed = list.mapIndexed { i, it -> it.copy(sortOrder = i.toLong()) }
        persistItems(reindexed)
    }

    private fun persistItems(
        items: List<ChecklistItemState>,
        successMessage: String? = null
    ) {
        viewModelScope.launch {
            val maps = items.take(100).mapIndexed { idx, it ->
                it.copy(sortOrder = idx.toLong()).toMap()
            }
            repository.updateTenancy(tenancyId, mapOf("items" to maps))
                .onSuccess { if (successMessage != null) _messages.tryEmit(successMessage) }
                .onFailure { err -> _messages.tryEmit(friendlyFirestoreMessage(err)) }
        }
    }

    fun saveNotes(phase: InspectionPhase, notes: String) {
        val field = if (phase == InspectionPhase.MOVE_IN) "moveInNotes" else "moveOutNotes"
        viewModelScope.launch {
            repository.updateTenancy(tenancyId, mapOf(field to notes.trim().take(4000)))
                .onSuccess { _messages.tryEmit("Notes saved.") }
                .onFailure { err -> _messages.tryEmit(friendlyFirestoreMessage(err)) }
        }
    }

    fun saveSignature(
        phase: InspectionPhase,
        isInspector: Boolean,
        signerName: String,
        encodedSignature: String
    ) {
        val (nameKey, sigKey) = when {
            phase == InspectionPhase.MOVE_IN && isInspector -> "moveInInspectorName" to "moveInInspectorSig"
            phase == InspectionPhase.MOVE_IN && !isInspector -> "moveInTenantSignerName" to "moveInTenantSig"
            phase == InspectionPhase.MOVE_OUT && isInspector -> "moveOutInspectorName" to "moveOutInspectorSig"
            else -> "moveOutTenantSignerName" to "moveOutTenantSig"
        }
        viewModelScope.launch {
            repository.updateTenancy(
                tenancyId,
                mapOf(
                    nameKey to signerName.trim().take(120),
                    sigKey to encodedSignature.take(60_000)
                )
            ).onSuccess {
                _messages.tryEmit("Signature saved.")
            }.onFailure { err ->
                _messages.tryEmit(friendlyFirestoreMessage(err))
            }
        }
    }

    fun attachPhotoFromUri(
        context: Context,
        itemId: String,
        phase: InspectionPhase,
        uri: Uri,
        caption: String = ""
    ) {
        val existingForItem = photosState.value.count { it.itemId == itemId && it.phaseEnum == phase }
        if (existingForItem >= 3) {
            _messages.tryEmit("Maximum 3 photos per item for ${phase.label}.")
            return
        }
        if (_isBusyPhoto.value) return
        _isBusyPhoto.value = true
        viewModelScope.launch {
            val compressed = ImageHelper.compressUriToBase64(context, uri)
            compressed.fold(
                onSuccess = { b64 ->
                    val newTotal = (photosState.value.size + 1).toLong()
                    repository.addPhoto(
                        tenancyId = tenancyId,
                        itemId = itemId,
                        phase = phase,
                        jpegBase64 = b64,
                        caption = caption,
                        newTotalPhotoCount = newTotal
                    ).onSuccess {
                        _messages.tryEmit("Photo attached and synced.")
                    }.onFailure { err ->
                        _messages.tryEmit(friendlyFirestoreMessage(err))
                    }
                },
                onFailure = { err ->
                    _messages.tryEmit(err.localizedMessage ?: "Failed to process image.")
                }
            )
            _isBusyPhoto.value = false
        }
    }

    fun updatePhotoCaption(photoId: String, caption: String) {
        viewModelScope.launch {
            repository.updatePhotoCaption(tenancyId, photoId, caption)
                .onSuccess { _messages.tryEmit("Caption updated.") }
                .onFailure { err -> _messages.tryEmit(friendlyFirestoreMessage(err)) }
        }
    }

    fun deletePhoto(photoId: String) {
        viewModelScope.launch {
            val newTotal = (photosState.value.size - 1).coerceAtLeast(0).toLong()
            repository.deletePhoto(tenancyId, photoId, newTotal)
                .onSuccess { _messages.tryEmit("Photo removed.") }
                .onFailure { err -> _messages.tryEmit(friendlyFirestoreMessage(err)) }
        }
    }

    fun exportPdfReport(context: Context, onReadyToShare: (Uri) -> Unit) {
        val tenancy = currentTenancy() ?: return
        if (_isExportingPdf.value) return
        _isExportingPdf.value = true
        viewModelScope.launch {
            val result = PdfReportGenerator.generateTenancyReport(
                context = context,
                tenancy = tenancy,
                photos = photosState.value
            )
            _isExportingPdf.value = false
            result.fold(
                onSuccess = { uri -> onReadyToShare(uri) },
                onFailure = { err ->
                    _messages.tryEmit(err.localizedMessage ?: "Failed to generate PDF report.")
                }
            )
        }
    }
}
