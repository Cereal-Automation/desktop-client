package com.cereal.client.presentation.myscripts

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.TooltipArea
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.outlined.CloudOff
import androidx.compose.material.icons.outlined.Extension
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.cereal.client.presentation.error.errorView
import com.cereal.client.presentation.marketplace.NewBadge
import com.cereal.client.presentation.marketplace.RemoveScriptConfirmationDialog
import com.cereal.client.presentation.marketplace.ScriptBadge
import com.cereal.client.presentation.marketplace.ScriptDetailDialog
import com.cereal.client.presentation.marketplace.ScriptIcon
import com.cereal.client.presentation.marketplace.UpdateRequiredBadge
import com.cereal.client.presentation.marketplace.handle
import com.cereal.client.presentation.model.LoadState
import com.cereal.client.presentation.tasks.script.overview.ScriptRequest
import com.cereal.client.presentation.theme.CerealTheme
import com.cereal.client.presentation.theme.CerealTypography
import com.cereal.client.presentation.view.CerealButton
import com.cereal.client.presentation.view.CerealButtonType
import com.cereal.client.presentation.view.CerealCircularProgressIndicator
import com.cereal.client.presentation.view.CerealText
import com.cereal.client.presentation.view.CerealTextButton
import com.cereal.client.presentation.view.CerealTextField
import com.cereal.client.presentation.view.EmptyListView
import com.cereal.client.presentation.view.LoadFailedPane
import com.cereal.client.presentation.view.LoadingView
import com.cereal.client.presentation.view.chip.Pill
import com.cereal.client.presentation.view.table.PaneToolbar
import com.cereal_automation.cereal_client.generated.resources.Res
import com.cereal_automation.cereal_client.generated.resources.marketplace_remove
import com.cereal_automation.cereal_client.generated.resources.marketplace_remove_running_tasks_blocked
import com.cereal_automation.cereal_client.generated.resources.marketplace_removing
import com.cereal_automation.cereal_client.generated.resources.marketplace_retry
import com.cereal_automation.cereal_client.generated.resources.my_scripts
import com.cereal_automation.cereal_client.generated.resources.my_scripts_create_task
import com.cereal_automation.cereal_client.generated.resources.my_scripts_empty_action_browse
import com.cereal_automation.cereal_client.generated.resources.my_scripts_empty_message
import com.cereal_automation.cereal_client.generated.resources.my_scripts_empty_title
import com.cereal_automation.cereal_client.generated.resources.my_scripts_filter_all
import com.cereal_automation.cereal_client.generated.resources.my_scripts_filter_running
import com.cereal_automation.cereal_client.generated.resources.my_scripts_filter_updates
import com.cereal_automation.cereal_client.generated.resources.my_scripts_intro_hide
import com.cereal_automation.cereal_client.generated.resources.my_scripts_intro_step_pick_text
import com.cereal_automation.cereal_client.generated.resources.my_scripts_intro_step_pick_title
import com.cereal_automation.cereal_client.generated.resources.my_scripts_intro_step_run_text
import com.cereal_automation.cereal_client.generated.resources.my_scripts_intro_step_run_title
import com.cereal_automation.cereal_client.generated.resources.my_scripts_intro_step_task_text
import com.cereal_automation.cereal_client.generated.resources.my_scripts_intro_step_task_title
import com.cereal_automation.cereal_client.generated.resources.my_scripts_no_results
import com.cereal_automation.cereal_client.generated.resources.my_scripts_offline
import com.cereal_automation.cereal_client.generated.resources.my_scripts_running_tasks
import com.cereal_automation.cereal_client.generated.resources.my_scripts_search_placeholder
import com.cereal_automation.cereal_client.generated.resources.my_scripts_subtitle
import com.cereal_automation.cereal_client.generated.resources.my_scripts_unlisted_message
import com.cereal_automation.cereal_client.generated.resources.my_scripts_unlisted_title
import com.cereal_automation.cereal_client.generated.resources.my_scripts_update
import com.cereal_automation.cereal_client.generated.resources.my_scripts_update_available
import com.cereal_automation.cereal_client.generated.resources.my_scripts_updating
import com.cereal_automation.cereal_client.generated.resources.my_scripts_uses_ai_model
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource
import org.koin.core.parameter.parametersOf
import org.koin.java.KoinJavaComponent

private val CardMinWidth = 300.dp
private const val MAX_CARD_TAGS = 3

internal const val SCRIPT_CARD_TEST_TAG = "my-scripts-card"

@Composable
fun MyScriptsScreen(
    onOpenMarketplace: () -> Unit,
    onStartNewInstance: (ScriptRequest) -> Unit = {},
) {
    val scope = rememberCoroutineScope()
    val viewModel =
        remember {
            KoinJavaComponent.get<MyScriptsViewModel>(
                MyScriptsViewModel::class.java,
                parameters = { parametersOf(scope, onStartNewInstance) },
            )
        }
    val rows = viewModel.rows.value
    val confirmTarget = viewModel.confirmRemoveTarget.value

    errorView(viewModel.errorAction)

    viewModel.selectedScript.value?.let { script ->
        ScriptDetailDialog(
            script = script,
            onDismiss = viewModel::onDismissDetail,
            onStartNewInstance = viewModel::onStartNewInstance,
            onRemoved = viewModel::onDismissDetail,
        )
    }

    viewModel.updateRequest.value?.let { request ->
        UpdateScriptDialog(
            request = request,
            onRestartTasksChange = viewModel::onRestartTasksChanged,
            onConfirm = viewModel::onUpdateConfirmed,
            onDismiss = viewModel::onUpdateDismissed,
        )
    }

    if (confirmTarget != null) {
        RemoveScriptConfirmationDialog(
            scriptName = confirmTarget.manifest.name,
            onConfirm = viewModel::onRemoveConfirmed,
            onDismiss = viewModel::onRemoveDismissed,
        )
    }

    Column(modifier = Modifier.fillMaxSize()) {
        PaneToolbar(title = stringResource(Res.string.my_scripts))
        HorizontalDivider(thickness = 1.dp, color = CerealTheme.colorScheme.border)

        when (val loadState = viewModel.loadState.value) {
            is LoadState.Loading -> {
                LoadingView()
            }

            is LoadState.Error -> {
                LoadFailedPane(message = loadState.message, onRetry = viewModel::onRetry)
            }

            is LoadState.NotLoading -> {
                if (rows.isEmpty()) {
                    EmptyListView(
                        title = stringResource(Res.string.my_scripts_empty_title),
                        message = stringResource(Res.string.my_scripts_empty_message),
                        icon = Icons.Outlined.Extension,
                    ) {
                        CerealButton(onClick = onOpenMarketplace, text = stringResource(Res.string.my_scripts_empty_action_browse))
                    }
                } else {
                    ScriptGrid(viewModel = viewModel, installedCount = rows.size)
                }
            }
        }
    }
}

@Composable
private fun ScriptGrid(
    viewModel: MyScriptsViewModel,
    installedCount: Int,
) {
    val marketplaceRows = viewModel.marketplaceRows.value
    val unlistedRows = viewModel.unlistedRows.value
    val anyListingUnknown = marketplaceRows.any { it.isListingUnknown }

    // A lazy grid sizes each card to its own content; rows of cards give the cards of a row one height.
    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val padding = CerealTheme.spacing.xxl
        val gap = CerealTheme.spacing.lg
        val columns = maxOf(1, ((maxWidth - padding * 2 + gap) / (CardMinWidth + gap)).toInt())
        LazyColumn(
            contentPadding = PaddingValues(padding),
            verticalArrangement = Arrangement.spacedBy(gap),
        ) {
            scriptGridItems(viewModel, marketplaceRows, unlistedRows, anyListingUnknown, installedCount, columns, gap)
        }
    }
}

@Suppress("LongParameterList")
private fun LazyListScope.scriptGridItems(
    viewModel: MyScriptsViewModel,
    marketplaceRows: List<MyScriptsViewModel.InstalledScriptRow>,
    unlistedRows: List<MyScriptsViewModel.InstalledScriptRow>,
    anyListingUnknown: Boolean,
    installedCount: Int,
    columns: Int,
    gap: Dp,
) {
    fullWidth("header") {
        GridHeader(
            installedCount = installedCount,
            query = viewModel.searchQuery.value,
            onQueryChange = viewModel::onSearchQueryChanged,
            filter = viewModel.filter.value,
            counts = viewModel.filterCounts.value,
            onFilterChange = viewModel::onFilterChanged,
        )
    }
    viewModel.updateNotice.value?.let { notice ->
        fullWidth("update-notice") { UpdateNoticeStrip(notice = notice, onClose = viewModel::onDismissUpdateNotice) }
    }
    if (viewModel.showIntro.value) {
        fullWidth("intro") { IntroStrip(onHide = viewModel::onDismissIntro) }
    }
    if (anyListingUnknown) {
        fullWidth("offline") { OfflineNotice() }
    }
    items(marketplaceRows.chunked(columns), key = { cards -> "cards:${cards.first().key}" }) { cards ->
        Row(
            modifier = Modifier.fillMaxWidth().height(IntrinsicSize.Max),
            horizontalArrangement = Arrangement.spacedBy(gap),
        ) {
            cards.forEach { row ->
                Box(modifier = Modifier.weight(1f).fillMaxHeight()) {
                    ScriptCard(
                        row = row,
                        onOpen = { viewModel.onRowClicked(row) },
                        onCreateTask = { viewModel.onCreateTask(row) },
                        onUpdate = { viewModel.onUpdateClicked(row) },
                    )
                }
            }
            // Keep the cards of a short last row as wide as the others.
            repeat(columns - cards.size) { Spacer(modifier = Modifier.weight(1f)) }
        }
    }
    if (marketplaceRows.isEmpty() && unlistedRows.isEmpty()) {
        fullWidth("no-results") { NoResults() }
    }
    if (unlistedRows.isNotEmpty()) {
        fullWidth("unlisted") {
            UnlistedGroup(
                rows = unlistedRows,
                expanded = viewModel.isUnlistedGroupExpanded.value,
                onToggle = viewModel::onToggleUnlistedGroup,
                onCreateTask = viewModel::onCreateTask,
                onRemove = { viewModel.onRemoveClicked(it.scriptPackage) },
            )
        }
    }
}

private val MyScriptsViewModel.InstalledScriptRow.key: String
    get() = "${scriptPackage.manifest.packageName}:${variantId.orEmpty()}"

private fun LazyListScope.fullWidth(
    key: String,
    content: @Composable () -> Unit,
) = item(key = key) { content() }

@Composable
private fun GridHeader(
    installedCount: Int,
    query: String,
    onQueryChange: (String) -> Unit,
    filter: MyScriptsViewModel.Filter,
    counts: Map<MyScriptsViewModel.Filter, Int>,
    onFilterChange: (MyScriptsViewModel.Filter) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(CerealTheme.spacing.md)) {
        CerealText(
            text = pluralStringResource(Res.plurals.my_scripts_subtitle, installedCount, installedCount),
            style = MaterialTheme.typography.bodyMedium,
            color = CerealTheme.colorScheme.contentSecondary,
        )
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(CerealTheme.spacing.md),
        ) {
            CerealTextField(
                value = query,
                onValueChange = onQueryChange,
                modifier = Modifier.widthIn(max = 360.dp).weight(1f, fill = false),
                placeholder = stringResource(Res.string.my_scripts_search_placeholder),
                leadingIcon = {
                    Icon(
                        imageVector = Icons.Default.Search,
                        contentDescription = null,
                        tint = CerealTheme.colorScheme.contentTertiary,
                        modifier = Modifier.size(14.dp),
                    )
                },
            )
            MyScriptsViewModel.Filter.entries.forEach { option ->
                FilterPill(
                    label = stringResource(option.label),
                    count = counts[option] ?: 0,
                    selected = option == filter,
                    onClick = { onFilterChange(option) },
                )
            }
        }
    }
}

private val MyScriptsViewModel.Filter.label: StringResource
    get() =
        when (this) {
            MyScriptsViewModel.Filter.ALL -> Res.string.my_scripts_filter_all
            MyScriptsViewModel.Filter.UPDATES -> Res.string.my_scripts_filter_updates
            MyScriptsViewModel.Filter.RUNNING -> Res.string.my_scripts_filter_running
        }

@Composable
private fun FilterPill(
    label: String,
    count: Int,
    selected: Boolean,
    onClick: () -> Unit,
) {
    Pill(
        text = "$label  $count",
        contentColor = if (selected) MaterialTheme.colorScheme.surface else MaterialTheme.colorScheme.onSurface,
        backgroundColor = if (selected) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.surface,
        borderColor = if (selected) MaterialTheme.colorScheme.onSurface else CerealTheme.colorScheme.borderDark,
        onClick = onClick,
        // One of a set: say which is picked, as color alone shows it.
        modifier = Modifier.pointerHoverIcon(PointerIcon.Hand).semantics { this.selected = selected },
        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
        textStyle = CerealTypography.controlLabel,
    )
}

@Composable
private fun IntroStrip(onHide: () -> Unit) {
    Surface(
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, CerealTheme.colorScheme.border),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(CerealTheme.spacing.lg),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(CerealTheme.spacing.lg),
        ) {
            IntroStep(1, Res.string.my_scripts_intro_step_pick_title, Res.string.my_scripts_intro_step_pick_text, Modifier.weight(1f))
            IntroStep(2, Res.string.my_scripts_intro_step_task_title, Res.string.my_scripts_intro_step_task_text, Modifier.weight(1f))
            IntroStep(3, Res.string.my_scripts_intro_step_run_title, Res.string.my_scripts_intro_step_run_text, Modifier.weight(1f))
            IconButton(onClick = onHide) {
                Icon(
                    imageVector = Icons.Filled.Close,
                    contentDescription = stringResource(Res.string.my_scripts_intro_hide),
                    tint = CerealTheme.colorScheme.contentSecondary,
                    modifier = Modifier.size(18.dp),
                )
            }
        }
    }
}

@Composable
private fun IntroStep(
    number: Int,
    title: StringResource,
    text: StringResource,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(CerealTheme.spacing.md),
    ) {
        Box(
            modifier =
                Modifier
                    .size(32.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.surfaceVariant),
            contentAlignment = Alignment.Center,
        ) {
            CerealText(
                text = number.toString(),
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurface,
            )
        }
        Column {
            CerealText(
                text = stringResource(title),
                style = CerealTypography.rowTitle,
                color = MaterialTheme.colorScheme.onSurface,
            )
            CerealText(
                text = stringResource(text),
                style = MaterialTheme.typography.bodySmall,
                color = CerealTheme.colorScheme.contentSecondary,
            )
        }
    }
}

@Composable
private fun OfflineNotice() {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(CerealTheme.spacing.sm),
    ) {
        Icon(
            imageVector = Icons.Outlined.CloudOff,
            contentDescription = null,
            tint = CerealTheme.colorScheme.warning,
            modifier = Modifier.size(16.dp),
        )
        CerealText(
            text = stringResource(Res.string.my_scripts_offline),
            style = MaterialTheme.typography.bodySmall,
            color = CerealTheme.colorScheme.contentSecondary,
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ScriptCard(
    row: MyScriptsViewModel.InstalledScriptRow,
    onOpen: () -> Unit,
    onCreateTask: () -> Unit,
    onUpdate: () -> Unit,
) {
    val listing = row.listing
    val interactionSource = remember { MutableInteractionSource() }
    val isHovered by interactionSource.collectIsHoveredAsState()

    Card(
        modifier =
            Modifier
                .fillMaxWidth()
                .fillMaxHeight()
                .testTag(SCRIPT_CARD_TEST_TAG)
                // Clip first, so the press and hover highlight keeps the card's round corners.
                .clip(MaterialTheme.shapes.large)
                .hoverable(interactionSource)
                .then(
                    if (row.isClickable) {
                        Modifier.pointerHoverIcon(PointerIcon.Hand).clickable(role = Role.Button, onClick = onOpen)
                    } else {
                        Modifier
                    },
                ),
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border =
            BorderStroke(
                1.dp,
                if (isHovered && row.isClickable) CerealTheme.colorScheme.borderDark else CerealTheme.colorScheme.border,
            ),
    ) {
        Column(
            modifier = Modifier.fillMaxSize().padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(CerealTheme.spacing.md),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(CerealTheme.spacing.md),
            ) {
                if (listing != null) {
                    ScriptIcon(script = listing.copy(title = row.name), size = 44.dp)
                } else {
                    ScriptIcon(title = row.name, colorKey = row.scriptPackage.manifest.packageName, size = 44.dp)
                }
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    CerealText(
                        text = row.name,
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    listing?.developer?.let { dev ->
                        CerealText(
                            text = dev.handle,
                            style = MaterialTheme.typography.bodySmall,
                            color = CerealTheme.colorScheme.contentTertiary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
                Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(CerealTheme.spacing.xs)) {
                    StatusChip(row.status)
                    if (row.hasRunningTasks && row.status != MyScriptsViewModel.InstalledScriptStatus.RUNNING_TASKS) {
                        StatusChip(MyScriptsViewModel.InstalledScriptStatus.RUNNING_TASKS)
                    }
                    if (row.status == null && listing?.isNew == true) NewBadge()
                }
            }

            val description = listing?.shortDescription
            if (description == null && row.isListingLoading) {
                DescriptionPlaceholder()
            } else {
                CerealText(
                    text = description.orEmpty(),
                    style = MaterialTheme.typography.bodyMedium,
                    color = CerealTheme.colorScheme.contentSecondary,
                    minLines = 2,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }

            val tags = listing?.tags.orEmpty().take(MAX_CARD_TAGS)
            if (tags.isNotEmpty()) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(CerealTheme.spacing.xs),
                    verticalArrangement = Arrangement.spacedBy(CerealTheme.spacing.xs),
                ) {
                    tags.forEach { tag ->
                        Pill(
                            text = tag,
                            contentColor = CerealTheme.colorScheme.contentSecondary,
                            backgroundColor = CerealTheme.colorScheme.surfaceRaised,
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 3.dp),
                        )
                    }
                }
            }

            Spacer(Modifier.weight(1f))
            HorizontalDivider(thickness = 1.dp, color = CerealTheme.colorScheme.divider)

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(CerealTheme.spacing.sm),
            ) {
                Box(modifier = Modifier.weight(1f)) {
                    if (row.usesAiModel) AiModelHint()
                }
                if (row.isUpdating) {
                    CerealButton(
                        onClick = {},
                        text = stringResource(Res.string.my_scripts_updating),
                        type = CerealButtonType.Neutral,
                        enabled = false,
                    )
                } else if (row.updateRelease != null) {
                    CerealButton(
                        onClick = onUpdate,
                        text = stringResource(Res.string.my_scripts_update),
                        type = CerealButtonType.Neutral,
                    )
                }
                CerealButton(
                    onClick = onCreateTask,
                    text = stringResource(Res.string.my_scripts_create_task),
                    type = CerealButtonType.Primary,
                )
            }
        }
    }
}

@Composable
private fun AiModelHint() {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(CerealTheme.spacing.xs),
    ) {
        Icon(
            imageVector = Icons.Filled.AutoAwesome,
            contentDescription = null,
            tint = CerealTheme.colorScheme.contentTertiary,
            modifier = Modifier.size(14.dp),
        )
        CerealText(
            text = stringResource(Res.string.my_scripts_uses_ai_model),
            style = MaterialTheme.typography.bodySmall,
            color = CerealTheme.colorScheme.contentTertiary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun NoResults() {
    Box(
        modifier =
            Modifier
                .fillMaxWidth()
                .border(1.dp, CerealTheme.colorScheme.borderDark, MaterialTheme.shapes.large)
                .padding(40.dp),
        contentAlignment = Alignment.Center,
    ) {
        CerealText(
            text = stringResource(Res.string.my_scripts_no_results),
            style = MaterialTheme.typography.bodyMedium,
            color = CerealTheme.colorScheme.contentSecondary,
            textAlign = TextAlign.Center,
        )
    }
}

@Composable
private fun UnlistedGroup(
    rows: List<MyScriptsViewModel.InstalledScriptRow>,
    expanded: Boolean,
    onToggle: () -> Unit,
    onCreateTask: (MyScriptsViewModel.InstalledScriptRow) -> Unit,
    onRemove: (MyScriptsViewModel.InstalledScriptRow) -> Unit,
) {
    Surface(
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, CerealTheme.colorScheme.border),
    ) {
        Column {
            Row(
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .pointerHoverIcon(PointerIcon.Hand)
                        .clickable(role = Role.Button, onClick = onToggle)
                        .padding(horizontal = 18.dp, vertical = CerealTheme.spacing.lg),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(CerealTheme.spacing.md),
            ) {
                Icon(
                    imageVector = Icons.Filled.ExpandMore,
                    contentDescription = null,
                    tint = CerealTheme.colorScheme.contentSecondary,
                    modifier = Modifier.size(18.dp).rotate(if (expanded) 0f else -90f),
                )
                CerealText(
                    text = "${stringResource(Res.string.my_scripts_unlisted_title)} (${rows.size})",
                    style = CerealTypography.rowTitle,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                CerealText(
                    modifier = Modifier.weight(1f),
                    text = stringResource(Res.string.my_scripts_unlisted_message),
                    style = MaterialTheme.typography.bodySmall,
                    color = CerealTheme.colorScheme.contentTertiary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            if (expanded) {
                rows.forEach { row ->
                    HorizontalDivider(thickness = 1.dp, color = CerealTheme.colorScheme.divider)
                    UnlistedScriptRow(row = row, onCreateTask = { onCreateTask(row) }, onRemove = { onRemove(row) })
                }
            }
        }
    }
}

@Composable
private fun UnlistedScriptRow(
    row: MyScriptsViewModel.InstalledScriptRow,
    onCreateTask: () -> Unit,
    onRemove: () -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = CerealTheme.spacing.md),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(CerealTheme.spacing.md),
    ) {
        ScriptIcon(title = row.name, colorKey = row.scriptPackage.manifest.packageName, size = 36.dp)
        CerealText(
            modifier = Modifier.weight(1f),
            text = row.name,
            style = CerealTypography.rowTitle,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        StatusChip(row.status)
        when {
            !row.canUninstall -> {}

            row.isRemoving -> {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(CerealTheme.spacing.sm),
                ) {
                    CerealCircularProgressIndicator(
                        modifier = Modifier.size(16.dp),
                        strokeWidth = 2.dp,
                        color = MaterialTheme.colorScheme.primary,
                    )
                    CerealText(
                        text = stringResource(Res.string.marketplace_removing),
                        style = MaterialTheme.typography.bodySmall,
                        color = CerealTheme.colorScheme.contentSecondary,
                    )
                }
            }

            else -> {
                RemoveButton(hasRunningTasks = row.hasRunningTasks, onRemove = onRemove)
            }
        }
        CerealButton(
            onClick = onCreateTask,
            text = stringResource(Res.string.my_scripts_create_task),
            type = CerealButtonType.Neutral,
        )
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun RemoveButton(
    hasRunningTasks: Boolean,
    onRemove: () -> Unit,
) {
    val button = @Composable {
        CerealTextButton(onClick = onRemove, enabled = !hasRunningTasks, type = CerealButtonType.Neutral) {
            CerealText(text = stringResource(Res.string.marketplace_remove))
        }
    }
    if (!hasRunningTasks) {
        button()
        return
    }
    TooltipArea(
        tooltip = {
            Surface(modifier = Modifier.shadow(4.dp), shape = MaterialTheme.shapes.extraSmall) {
                CerealText(
                    text = stringResource(Res.string.marketplace_remove_running_tasks_blocked),
                    modifier = Modifier.padding(CerealTheme.spacing.sm),
                    style = MaterialTheme.typography.bodySmall,
                )
            }
        },
        delayMillis = 0,
    ) {
        button()
    }
}

@Composable
private fun StatusChip(status: MyScriptsViewModel.InstalledScriptStatus?) {
    when (status) {
        MyScriptsViewModel.InstalledScriptStatus.CLIENT_UPDATE_REQUIRED -> {
            UpdateRequiredBadge()
        }

        MyScriptsViewModel.InstalledScriptStatus.UPDATE_AVAILABLE -> {
            ScriptBadge(
                text = stringResource(Res.string.my_scripts_update_available),
                accent = CerealTheme.colorScheme.info,
            )
        }

        MyScriptsViewModel.InstalledScriptStatus.RUNNING_TASKS -> {
            ScriptBadge(
                text = stringResource(Res.string.my_scripts_running_tasks),
                accent = CerealTheme.colorScheme.warning,
            )
        }

        null -> {}
    }
}

@Composable
private fun DescriptionPlaceholder() {
    Box(
        modifier =
            Modifier
                .padding(vertical = CerealTheme.spacing.xxs)
                .fillMaxWidth(0.46f)
                .height(10.dp)
                .clip(MaterialTheme.shapes.extraSmall)
                .background(CerealTheme.colorScheme.border),
    )
}
