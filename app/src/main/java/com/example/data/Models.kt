package com.example.data

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

enum class InspectionPhase(val label: String) {
    MOVE_IN("Move-In"),
    MOVE_OUT("Move-Out");

    companion object {
        fun safeValueOf(raw: String?): InspectionPhase =
            entries.firstOrNull { it.name == raw } ?: MOVE_IN
    }
}

enum class ItemCondition(val label: String) {
    UNCHECKED("Pending"),
    GOOD("Good"),
    BAD("Bad");

    companion object {
        fun safeValueOf(raw: String?): ItemCondition =
            entries.firstOrNull { it.name == raw } ?: UNCHECKED
    }
}

enum class TenancyStatus(val label: String) {
    MOVE_IN_PROGRESS("Move-In"),
    ACTIVE_OCCUPIED("Occupied"),
    COMPLETED("Completed");

    companion object {
        fun safeValueOf(raw: String?): TenancyStatus =
            entries.firstOrNull { it.name == raw } ?: MOVE_IN_PROGRESS
    }
}

enum class ComparisonState(val label: String) {
    NEW_DAMAGE("New Damage"),
    EXISTING_ISSUE("Existing Issue"),
    RESOLVED("Fixed"),
    GOOD_UNCHANGED("Good"),
    PENDING("Pending")
}

sealed interface UiState<out T> {
    data object Loading : UiState<Nothing>
    data class Success<T>(val data: T) : UiState<T>
    data class Error(val message: String) : UiState<Nothing>
}

@Keep
@IgnoreExtraProperties
data class TemplateItem(
    val id: String = "",
    val name: String = "",
    val sortOrder: Long = 0L
) {
    fun toMap(): Map<String, Any> = mapOf(
        "id" to id,
        "name" to name.trim().take(120),
        "sortOrder" to sortOrder
    )
}

@Keep
@IgnoreExtraProperties
data class ChecklistTemplate(
    @DocumentId val id: String = "",
    val userId: String = "",
    val title: String = "Standard Unit Checklist",
    val items: List<TemplateItem> = emptyList(),
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class ChecklistItemState(
    val id: String = "",
    val name: String = "",
    val sortOrder: Long = 0L,
    val moveInCondition: String = ItemCondition.UNCHECKED.name,
    val moveInDate: String = "",
    val moveInRemarks: String = "",
    val moveOutCondition: String = ItemCondition.UNCHECKED.name,
    val moveOutDate: String = "",
    val moveOutRemarks: String = ""
) {
    val moveInEnum: ItemCondition get() = ItemCondition.safeValueOf(moveInCondition)
    val moveOutEnum: ItemCondition get() = ItemCondition.safeValueOf(moveOutCondition)

    fun conditionFor(phase: InspectionPhase): ItemCondition =
        if (phase == InspectionPhase.MOVE_IN) moveInEnum else moveOutEnum

    fun dateFor(phase: InspectionPhase): String =
        if (phase == InspectionPhase.MOVE_IN) moveInDate else moveOutDate

    fun remarksFor(phase: InspectionPhase): String =
        if (phase == InspectionPhase.MOVE_IN) moveInRemarks else moveOutRemarks

    fun compare(): ComparisonState {
        val mi = moveInEnum
        val mo = moveOutEnum
        return when {
            mi == ItemCondition.GOOD && mo == ItemCondition.BAD -> ComparisonState.NEW_DAMAGE
            mi == ItemCondition.BAD && mo == ItemCondition.GOOD -> ComparisonState.RESOLVED
            mi == ItemCondition.BAD && mo == ItemCondition.BAD -> ComparisonState.EXISTING_ISSUE
            mi == ItemCondition.GOOD && mo == ItemCondition.GOOD -> ComparisonState.GOOD_UNCHANGED
            mi == ItemCondition.UNCHECKED && mo == ItemCondition.BAD -> ComparisonState.NEW_DAMAGE
            else -> ComparisonState.PENDING
        }
    }

    fun toMap(): Map<String, Any> = mapOf(
        "id" to id,
        "name" to name.trim().take(120),
        "sortOrder" to sortOrder,
        "moveInCondition" to ItemCondition.safeValueOf(moveInCondition).name,
        "moveInDate" to moveInDate.take(32),
        "moveInRemarks" to moveInRemarks.take(500),
        "moveOutCondition" to ItemCondition.safeValueOf(moveOutCondition).name,
        "moveOutDate" to moveOutDate.take(32),
        "moveOutRemarks" to moveOutRemarks.take(500)
    )
}

@Keep
@IgnoreExtraProperties
data class Tenancy(
    @DocumentId val id: String = "",
    val userId: String = "",
    val propertyUnit: String = "",
    val tenantName: String = "",
    val status: String = TenancyStatus.MOVE_IN_PROGRESS.name,
    val items: List<ChecklistItemState> = emptyList(),
    val moveInNotes: String = "",
    val moveOutNotes: String = "",
    val moveInInspectorName: String = "",
    val moveInTenantSignerName: String = "",
    val moveInInspectorSig: String = "",
    val moveInTenantSig: String = "",
    val moveOutInspectorName: String = "",
    val moveOutTenantSignerName: String = "",
    val moveOutInspectorSig: String = "",
    val moveOutTenantSig: String = "",
    val photoCount: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    val statusEnum: TenancyStatus get() = TenancyStatus.safeValueOf(status)

    val sortedItems: List<ChecklistItemState>
        get() = items.sortedBy { it.sortOrder }

    fun checkedCount(phase: InspectionPhase): Int =
        items.count { it.conditionFor(phase) != ItemCondition.UNCHECKED }

    fun badCount(phase: InspectionPhase): Int =
        items.count { it.conditionFor(phase) == ItemCondition.BAD }

    fun newDamageCount(): Int =
        items.count { it.compare() == ComparisonState.NEW_DAMAGE }
}

@Keep
@IgnoreExtraProperties
data class InspectionPhoto(
    @DocumentId val id: String = "",
    val userId: String = "",
    val tenancyId: String = "",
    val itemId: String = "",
    val phase: String = InspectionPhase.MOVE_IN.name,
    val jpegBase64: String = "",
    val caption: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null
) {
    val phaseEnum: InspectionPhase get() = InspectionPhase.safeValueOf(phase)
}

object DefaultChecklistSeed {
    const val TEMPLATE_ID = "default"
    const val TEMPLATE_TITLE = "Standard Unit Checklist"

    private val names = listOf(
        "Washing machine",
        "Fridge",
        "Stove with tube",
        "Cot",
        "Bed",
        "Cupboard",
        "Dining table",
        "Chairs",
        "Dressing table",
        "AC",
        "Exhaust fan",
        "Closet & fan",
        "Wash basin",
        "Taps - kitchen / bathroom",
        "Lights",
        "Plug points",
        "Switches",
        "Kitchen cabinets",
        "Walls",
        "Floors",
        "Sofa",
        "Door key & lock mechanism",
        "Shattaf",
        "Shower",
        "Bathroom mirror",
        "Curtain"
    )

    fun defaultTemplateItems(): List<TemplateItem> = names.mapIndexed { index, label ->
        TemplateItem(
            id = "item_${index + 1}",
            name = label,
            sortOrder = index.toLong()
        )
    }

    fun toChecklistStates(templateItems: List<TemplateItem>): List<ChecklistItemState> =
        templateItems.sortedBy { it.sortOrder }.mapIndexed { index, item ->
            ChecklistItemState(
                id = item.id.ifBlank { "item_${index + 1}" },
                name = item.name,
                sortOrder = index.toLong()
            )
        }
}
