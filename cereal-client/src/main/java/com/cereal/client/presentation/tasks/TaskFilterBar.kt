package com.cereal.client.presentation.tasks

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.cereal.client.domain.model.task.TaskSetupSort
import com.cereal.client.presentation.theme.CerealTheme
import com.cereal.client.presentation.theme.CerealTypography
import com.cereal.client.presentation.theme.tabularNumbers
import com.cereal.client.presentation.view.CerealText
import com.cereal.client.presentation.view.HorizontalDivider
import com.cereal.client.presentation.view.StatusDot
import com.cereal_automation.cereal_client.generated.resources.Res
import com.cereal_automation.cereal_client.generated.resources.filter_all_groups
import com.cereal_automation.cereal_client.generated.resources.sort_by
import org.jetbrains.compose.resources.stringResource

/**
 * The status chips across every task setup, with more than one group the group filter, and the sort dropdown. They wrap
 * onto more lines when they don't fit, e.g. with many groups or beside the inspector.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun TaskFilterBar(
    chips: List<TaskFilterChip>,
    groupFilter: GroupFilterState?,
    sort: TaskSetupSort,
    onStatusFilterSelected: (TaskFilter) -> Unit,
    onGroupFilterSelected: (String?) -> Unit,
    onSortSelected: (TaskSetupSort) -> Unit,
) {
    Column(Modifier.fillMaxWidth()) {
        FlowRow(
            modifier = Modifier.fillMaxWidth().padding(horizontal = PanePadding, vertical = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Segments {
                chips.forEach { chip ->
                    Segment(selected = chip.active, onClick = { onStatusFilterSelected(chip.filter) }) {
                        chip.filter.dotColor()?.let { StatusDot(color = it) }
                        SegmentLabel(stringResource(chip.filter.labelRes()), chip.active)
                        CerealText(
                            text = chip.count.toString(),
                            style =
                                MaterialTheme.typography.bodySmall
                                    .copy(fontWeight = FontWeight.SemiBold)
                                    .tabularNumbers(),
                            color = if (chip.active) CerealTheme.colorScheme.contentSecondary else CerealTheme.colorScheme.contentTertiary,
                        )
                    }
                }
            }
            Spacer(Modifier.weight(1f))
            groupFilter?.let { filter ->
                Segments {
                    Segment(selected = filter.selectedGroupId == null, onClick = { onGroupFilterSelected(null) }) {
                        SegmentLabel(stringResource(Res.string.filter_all_groups), filter.selectedGroupId == null)
                    }
                    filter.groups.forEach { group ->
                        Segment(selected = filter.selectedGroupId == group.id, onClick = { onGroupFilterSelected(group.id) }) {
                            SegmentLabel(group.name, filter.selectedGroupId == group.id)
                        }
                    }
                }
            }
            SortMenu(sort, onSortSelected)
        }
        HorizontalDivider()
    }
}

/** "Sort: Newest first ▾", opening a menu of every sort. */
@Composable
private fun SortMenu(
    sort: TaskSetupSort,
    onSortSelected: (TaskSetupSort) -> Unit,
) {
    var expanded by remember { mutableStateOf(false) }
    Box {
        Segments {
            Segment(selected = null, onClick = { expanded = true }) {
                SegmentLabel(stringResource(Res.string.sort_by, stringResource(sort.labelRes())), selected = false)
                Icon(Icons.Default.ArrowDropDown, contentDescription = null, modifier = Modifier.size(16.dp), tint = CerealTheme.colorScheme.contentTertiary)
            }
        }
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            TaskSetupSort.entries.forEach { option ->
                DropdownMenuItem(
                    text = { CerealText(stringResource(option.labelRes())) },
                    onClick = {
                        expanded = false
                        onSortSelected(option)
                    },
                )
            }
        }
    }
}

@Composable
private fun TaskFilter.dotColor(): Color? =
    when (this) {
        TaskFilter.ALL -> null
        TaskFilter.RUNNING -> CerealTheme.colorScheme.warning
        TaskFilter.ERROR -> MaterialTheme.colorScheme.error
        TaskFilter.SUCCESS -> CerealTheme.colorScheme.success
        TaskFilter.IDLE -> CerealTheme.colorScheme.contentSecondary
    }

/** A segmented control's container (the same look as the log level filter). */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Segments(content: @Composable RowScope.() -> Unit) {
    FlowRow(
        modifier =
            Modifier
                .clip(MaterialTheme.shapes.small)
                .background(MaterialTheme.colorScheme.surface)
                .border(1.dp, CerealTheme.colorScheme.border, MaterialTheme.shapes.small)
                .padding(2.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        content = { content() },
    )
}

/** One option of a segmented control; [selected] is null for a plain button. */
@Composable
private fun Segment(
    selected: Boolean?,
    onClick: () -> Unit,
    content: @Composable RowScope.() -> Unit,
) {
    Row(
        modifier =
            Modifier
                .clip(MaterialTheme.shapes.extraSmall)
                .background(if (selected == true) CerealTheme.colorScheme.border else Color.Transparent)
                .then(
                    if (selected == null) {
                        Modifier.clickable(role = Role.Button, onClick = onClick)
                    } else {
                        Modifier.selectable(selected = selected, role = Role.RadioButton, onClick = onClick)
                    },
                ).padding(horizontal = 10.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        content = content,
    )
}

@Composable
private fun SegmentLabel(
    text: String,
    selected: Boolean,
) {
    CerealText(
        text = text,
        style = CerealTypography.controlLabel.copy(fontWeight = FontWeight.Medium),
        color = if (selected) Color.White else CerealTheme.colorScheme.contentTertiary,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
    )
}
