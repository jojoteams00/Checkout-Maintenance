package com.example.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material.icons.rounded.TaskAlt
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.ComparisonState
import com.example.data.ItemCondition
import com.example.data.TenancyStatus
import com.example.ui.theme.LocalSemanticColors

@Composable
fun TenancyStatusChip(
    status: TenancyStatus,
    modifier: Modifier = Modifier
) {
    val sem = LocalSemanticColors.current
    val (bg, fg) = when (status) {
        TenancyStatus.MOVE_IN_PROGRESS -> sem.infoContainer to sem.info
        TenancyStatus.ACTIVE_OCCUPIED -> sem.warnContainer to sem.warn
        TenancyStatus.COMPLETED -> sem.goodContainer to sem.good
    }
    Surface(
        color = bg,
        shape = RoundedCornerShape(8.dp),
        modifier = modifier
    ) {
        Text(
            text = status.label,
            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
            color = fg,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
        )
    }
}

@Composable
fun ComparisonBadge(
    state: ComparisonState,
    modifier: Modifier = Modifier
) {
    val sem = LocalSemanticColors.current
    val (bg, fg, icon) = when (state) {
        ComparisonState.NEW_DAMAGE -> Triple(sem.badContainer, sem.bad, Icons.Rounded.ErrorOutline)
        ComparisonState.EXISTING_ISSUE -> Triple(sem.warnContainer, sem.warn, Icons.Rounded.WarningAmber)
        ComparisonState.RESOLVED -> Triple(sem.infoContainer, sem.info, Icons.Rounded.TaskAlt)
        ComparisonState.GOOD_UNCHANGED -> Triple(sem.goodContainer, sem.good, Icons.Rounded.Check)
        ComparisonState.PENDING -> Triple(MaterialTheme.colorScheme.surfaceVariant, MaterialTheme.colorScheme.onSurfaceVariant, Icons.Rounded.Remove)
    }
    Surface(
        color = bg,
        shape = RoundedCornerShape(8.dp),
        modifier = modifier
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = fg,
                modifier = Modifier.size(13.dp)
            )
            Spacer(modifier = Modifier.width(4.dp))
            Text(
                text = state.label,
                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                color = fg
            )
        }
    }
}

@Composable
fun ConditionToggleGroup(
    selected: ItemCondition,
    onSelect: (ItemCondition) -> Unit,
    modifier: Modifier = Modifier,
    compact: Boolean = true
) {
    val sem = LocalSemanticColors.current
    Row(
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        ConditionPill(
            label = "Good",
            isSelected = selected == ItemCondition.GOOD,
            activeBg = sem.goodContainer,
            activeFg = sem.good,
            icon = Icons.Rounded.Check,
            onClick = {
                onSelect(if (selected == ItemCondition.GOOD && compact) ItemCondition.UNCHECKED else ItemCondition.GOOD)
            },
            testTag = "condition_good_btn"
        )
        ConditionPill(
            label = "Bad",
            isSelected = selected == ItemCondition.BAD,
            activeBg = sem.badContainer,
            activeFg = sem.bad,
            icon = Icons.Rounded.Close,
            onClick = {
                onSelect(if (selected == ItemCondition.BAD && compact) ItemCondition.UNCHECKED else ItemCondition.BAD)
            },
            testTag = "condition_bad_btn"
        )
    }
}

@Composable
private fun ConditionPill(
    label: String,
    isSelected: Boolean,
    activeBg: Color,
    activeFg: Color,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    onClick: () -> Unit,
    testTag: String
) {
    val bg by animateColorAsState(
        targetValue = if (isSelected) activeBg else MaterialTheme.colorScheme.surface,
        animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
        label = "pill_bg"
    )
    val fg by animateColorAsState(
        targetValue = if (isSelected) activeFg else MaterialTheme.colorScheme.onSurfaceVariant,
        animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
        label = "pill_fg"
    )
    val borderColor by animateColorAsState(
        targetValue = if (isSelected) activeFg.copy(alpha = 0.45f) else MaterialTheme.colorScheme.outline,
        animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
        label = "pill_border"
    )

    Surface(
        onClick = onClick,
        color = bg,
        shape = RoundedCornerShape(10.dp),
        border = BorderStroke(1.dp, borderColor),
        modifier = Modifier
            .defaultMinSize(minWidth = 64.dp, minHeight = 48.dp)
            .testTag(testTag)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = fg,
                modifier = Modifier.size(16.dp)
            )
            Spacer(modifier = Modifier.width(4.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge.copy(
                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium
                ),
                color = fg
            )
        }
    }
}
