package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.rounded.CameraAlt
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.ChecklistItemState
import com.example.data.ComparisonState
import com.example.data.InspectionPhoto
import com.example.data.ItemCondition
import com.example.data.Tenancy
import com.example.ui.components.ComparisonBadge
import com.example.ui.theme.LocalSemanticColors

private enum class CompareFilter(val label: String) {
    ALL("All Items"),
    ISSUES("Changes & Issues"),
    NEW_DAMAGE("New Damage"),
    FIXED("Fixed"),
    GOOD("Good")
}

@Composable
fun CompareTabContent(
    tenancy: Tenancy,
    photos: List<InspectionPhoto>,
    onInspectMoveOutItem: (ChecklistItemState) -> Unit,
    modifier: Modifier = Modifier
) {
    val sem = LocalSemanticColors.current
    val items = remember(tenancy.items) { tenancy.sortedItems }
    var filter by remember { mutableStateOf(CompareFilter.ALL) }

    val newDamageCount = items.count { it.compare() == ComparisonState.NEW_DAMAGE }
    val existingIssueCount = items.count { it.compare() == ComparisonState.EXISTING_ISSUE }
    val fixedCount = items.count { it.compare() == ComparisonState.RESOLVED }
    val goodCount = items.count { it.compare() == ComparisonState.GOOD_UNCHANGED }

    val filtered = remember(items, filter) {
        when (filter) {
            CompareFilter.ALL -> items
            CompareFilter.ISSUES -> items.filter {
                it.compare() == ComparisonState.NEW_DAMAGE ||
                    it.compare() == ComparisonState.EXISTING_ISSUE ||
                    it.compare() == ComparisonState.RESOLVED
            }
            CompareFilter.NEW_DAMAGE -> items.filter { it.compare() == ComparisonState.NEW_DAMAGE }
            CompareFilter.FIXED -> items.filter { it.compare() == ComparisonState.RESOLVED }
            CompareFilter.GOOD -> items.filter { it.compare() == ComparisonState.GOOD_UNCHANGED }
        }
    }

    val photoCountsByItem = remember(photos) {
        photos.groupingBy { it.itemId }.eachCount()
    }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                CompareStatTile("New Damage", newDamageCount, sem.badContainer, sem.bad, Modifier.weight(1f))
                CompareStatTile("Existing", existingIssueCount, sem.warnContainer, sem.warn, Modifier.weight(1f))
                CompareStatTile("Fixed", fixedCount, sem.infoContainer, sem.info, Modifier.weight(1f))
                CompareStatTile("Good", goodCount, sem.goodContainer, sem.good, Modifier.weight(1f))
            }
        }

        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                CompareFilter.entries.forEach { option ->
                    FilterChip(
                        selected = filter == option,
                        onClick = { filter = option },
                        label = { Text(option.label) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = MaterialTheme.colorScheme.primary,
                            selectedLabelColor = MaterialTheme.colorScheme.onPrimary
                        ),
                        modifier = Modifier.height(48.dp)
                    )
                }
            }
        }

        if (filtered.isEmpty()) {
            item {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surface,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = "No items match this comparison filter.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(24.dp)
                    )
                }
            }
        } else {
            itemsIndexed(filtered, key = { _, it -> it.id }) { idx, item ->
                val state = item.compare()
                val bg = when {
                    state == ComparisonState.NEW_DAMAGE -> sem.badContainer.copy(alpha = 0.35f)
                    idx % 2 == 1 -> sem.alternatingRow
                    else -> MaterialTheme.colorScheme.surface
                }
                val photoCount = photoCountsByItem[item.id] ?: 0

                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .clickable { onInspectMoveOutItem(item) },
                    shape = RoundedCornerShape(12.dp),
                    color = bg
                ) {
                    Column(
                        modifier = Modifier
                            .border(
                                1.dp,
                                if (state == ComparisonState.NEW_DAMAGE) sem.bad.copy(alpha = 0.35f)
                                else MaterialTheme.colorScheme.outline,
                                RoundedCornerShape(12.dp)
                            )
                            .padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = "${item.sortOrder + 1}. ${item.name}",
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                            Spacer(Modifier.width(8.dp))
                            ComparisonBadge(state = state)
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            MiniConditionPill("Move-In", item.moveInEnum)
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.ArrowForward,
                                contentDescription = "to",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(16.dp)
                            )
                            MiniConditionPill("Move-Out", item.moveOutEnum)
                            Spacer(Modifier.weight(1f))
                            if (photoCount > 0) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(
                                        Icons.Rounded.CameraAlt,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(14.dp)
                                    )
                                    Spacer(Modifier.width(3.dp))
                                    Text(
                                        text = "$photoCount",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }

                        if (item.moveInRemarks.isNotBlank() || item.moveOutRemarks.isNotBlank()) {
                            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                if (item.moveInRemarks.isNotBlank()) {
                                    Text(
                                        text = "In: ${item.moveInRemarks}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                if (item.moveOutRemarks.isNotBlank()) {
                                    Text(
                                        text = "Out: ${item.moveOutRemarks}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CompareStatTile(
    label: String,
    count: Int,
    bg: Color,
    fg: Color,
    modifier: Modifier = Modifier
) {
    Surface(
        color = bg,
        shape = RoundedCornerShape(12.dp),
        modifier = modifier
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 10.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = "$count",
                style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                color = fg
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = fg,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun MiniConditionPill(
    prefix: String,
    condition: ItemCondition
) {
    val sem = LocalSemanticColors.current
    val (bg, fg) = when (condition) {
        ItemCondition.GOOD -> sem.goodContainer to sem.good
        ItemCondition.BAD -> sem.badContainer to sem.bad
        ItemCondition.UNCHECKED -> MaterialTheme.colorScheme.surfaceVariant to MaterialTheme.colorScheme.onSurfaceVariant
    }
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(6.dp))
            .background(bg)
            .padding(horizontal = 8.dp, vertical = 4.dp)
    ) {
        Text(
            text = "$prefix: ${condition.label}",
            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
            color = fg
        )
    }
}
