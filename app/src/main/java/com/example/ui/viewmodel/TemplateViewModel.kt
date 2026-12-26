package com.example.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.ChecklistTemplate
import com.example.data.DefaultChecklistSeed
import com.example.data.InspectionRepository
import com.example.data.TemplateItem
import com.example.data.UiState
import com.example.data.friendlyFirestoreMessage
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

class TemplateViewModel(
    private val repository: InspectionRepository
) : ViewModel() {

    private var remoteExists = false

    val templateState: StateFlow<UiState<ChecklistTemplate>> = repository.observeDefaultTemplate()
        .map<ChecklistTemplate?, UiState<ChecklistTemplate>> { tpl ->
            if (tpl == null) {
                remoteExists = false
                UiState.Success(
                    ChecklistTemplate(
                        id = DefaultChecklistSeed.TEMPLATE_ID,
                        title = DefaultChecklistSeed.TEMPLATE_TITLE,
                        items = DefaultChecklistSeed.defaultTemplateItems()
                    )
                )
            } else {
                remoteExists = true
                UiState.Success(tpl.copy(items = tpl.items.sortedBy { it.sortOrder }))
            }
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

    private val _isSaving = MutableStateFlow(false)
    val isSaving: StateFlow<Boolean> = _isSaving.asStateFlow()

    private val _messages = MutableSharedFlow<String>(extraBufferCapacity = 4)
    val messages: SharedFlow<String> = _messages.asSharedFlow()

    private fun currentTemplate(): ChecklistTemplate =
        (templateState.value as? UiState.Success)?.data ?: ChecklistTemplate(
            id = DefaultChecklistSeed.TEMPLATE_ID,
            title = DefaultChecklistSeed.TEMPLATE_TITLE,
            items = DefaultChecklistSeed.defaultTemplateItems()
        )

    fun addItem(name: String) {
        val clean = name.trim().take(120)
        if (clean.isEmpty()) {
            _messages.tryEmit("Please enter an item name.")
            return
        }
        val tpl = currentTemplate()
        if (tpl.items.size >= 100) {
            _messages.tryEmit("Maximum 100 items allowed.")
            return
        }
        val newItem = TemplateItem(
            id = "tpl_${UUID.randomUUID().toString().take(8)}",
            name = clean,
            sortOrder = tpl.items.size.toLong()
        )
        saveItems(tpl.title, tpl.items + newItem, "Added \"$clean\" to default checklist.")
    }

    fun renameItem(itemId: String, newName: String) {
        val clean = newName.trim().take(120)
        if (clean.isEmpty()) {
            _messages.tryEmit("Item name cannot be empty.")
            return
        }
        val tpl = currentTemplate()
        val updated = tpl.items.map { if (it.id == itemId) it.copy(name = clean) else it }
        saveItems(tpl.title, updated, "Item renamed.")
    }

    fun deleteItem(itemId: String) {
        val tpl = currentTemplate()
        val updated = tpl.items.filterNot { it.id == itemId }
        saveItems(tpl.title, updated, "Item removed from default checklist.")
    }

    fun moveItem(itemId: String, moveUp: Boolean) {
        val tpl = currentTemplate()
        val list = tpl.items.sortedBy { it.sortOrder }.toMutableList()
        val idx = list.indexOfFirst { it.id == itemId }
        if (idx == -1) return
        val target = if (moveUp) idx - 1 else idx + 1
        if (target !in list.indices) return
        val tmp = list[idx]
        list[idx] = list[target]
        list[target] = tmp
        saveItems(tpl.title, list, null)
    }

    fun resetToDefaultPdfItems() {
        val tpl = currentTemplate()
        saveItems(
            tpl.title,
            DefaultChecklistSeed.defaultTemplateItems(),
            "Reset to the 26 original checklist items (Cot & Shattaf)."
        )
    }

    private fun saveItems(title: String, items: List<TemplateItem>, message: String?) {
        if (_isSaving.value) return
        _isSaving.value = true
        viewModelScope.launch {
            repository.saveDefaultTemplate(title, items, existsAlready = remoteExists)
                .onSuccess {
                    remoteExists = true
                    if (message != null) _messages.tryEmit(message)
                }
                .onFailure { err ->
                    _messages.tryEmit(friendlyFirestoreMessage(err))
                }
            _isSaving.value = false
        }
    }
}
