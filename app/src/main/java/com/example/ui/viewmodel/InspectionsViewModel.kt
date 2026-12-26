package com.example.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.ChecklistTemplate
import com.example.data.DefaultChecklistSeed
import com.example.data.InspectionRepository
import com.example.data.Tenancy
import com.example.data.TenancyStatus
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

enum class TenancyFilter(val label: String) {
    ALL("All"),
    MOVE_IN("Move-In"),
    OCCUPIED("Occupied"),
    COMPLETED("Completed")
}

class InspectionsViewModel(
    private val repository: InspectionRepository
) : ViewModel() {

    val tenanciesState: StateFlow<UiState<List<Tenancy>>> = repository.observeTenancies()
        .map<List<Tenancy>, UiState<List<Tenancy>>> { UiState.Success(it) }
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

    private val templateState: StateFlow<ChecklistTemplate?> = repository.observeDefaultTemplate()
        .catch { error ->
            val fsError = generateSequence(error) { it.cause }
                .filterIsInstance<FirebaseFirestoreException>()
                .firstOrNull()
            if (fsError == null && error is CancellationException) throw error
            emit(null)
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000L),
            initialValue = null
        )

    private val _searchQuery = MutableStateFlow("")
    val searchQuery: StateFlow<String> = _searchQuery.asStateFlow()

    private val _selectedFilter = MutableStateFlow(TenancyFilter.ALL)
    val selectedFilter: StateFlow<TenancyFilter> = _selectedFilter.asStateFlow()

    private val _isCreating = MutableStateFlow(false)
    val isCreating: StateFlow<Boolean> = _isCreating.asStateFlow()

    private val _messages = MutableSharedFlow<String>(extraBufferCapacity = 4)
    val messages: SharedFlow<String> = _messages.asSharedFlow()

    fun setSearchQuery(query: String) {
        _searchQuery.value = query
    }

    fun setFilter(filter: TenancyFilter) {
        _selectedFilter.value = filter
    }

    fun createTenancy(
        propertyUnit: String,
        tenantName: String,
        onCreated: (String) -> Unit
    ) {
        val unit = propertyUnit.trim()
        if (unit.isEmpty()) {
            _messages.tryEmit("Please enter a Property / Unit name.")
            return
        }
        if (_isCreating.value) return
        _isCreating.value = true
        viewModelScope.launch {
            val tplItems = templateState.value?.items?.takeIf { it.isNotEmpty() }
                ?: DefaultChecklistSeed.defaultTemplateItems()
            repository.createTenancy(unit, tenantName.trim(), tplItems)
                .onSuccess { newId ->
                    _isCreating.value = false
                    onCreated(newId)
                }
                .onFailure { err ->
                    _isCreating.value = false
                    _messages.tryEmit(friendlyFirestoreMessage(err))
                }
        }
    }

    fun deleteTenancy(tenancyId: String) {
        viewModelScope.launch {
            repository.deleteTenancy(tenancyId)
                .onSuccess { _messages.tryEmit("Inspection deleted.") }
                .onFailure { err -> _messages.tryEmit(friendlyFirestoreMessage(err)) }
        }
    }

    fun filterTenancies(
        all: List<Tenancy>,
        query: String,
        filter: TenancyFilter
    ): List<Tenancy> {
        val q = query.trim().lowercase()
        return all.filter { tenancy ->
            val matchesFilter = when (filter) {
                TenancyFilter.ALL -> true
                TenancyFilter.MOVE_IN -> tenancy.statusEnum == TenancyStatus.MOVE_IN_PROGRESS
                TenancyFilter.OCCUPIED -> tenancy.statusEnum == TenancyStatus.ACTIVE_OCCUPIED
                TenancyFilter.COMPLETED -> tenancy.statusEnum == TenancyStatus.COMPLETED
            }
            val matchesQuery = q.isEmpty() ||
                tenancy.propertyUnit.lowercase().contains(q) ||
                tenancy.tenantName.lowercase().contains(q)
            matchesFilter && matchesQuery
        }
    }
}
