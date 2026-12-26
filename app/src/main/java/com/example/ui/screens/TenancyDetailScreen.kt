package com.example.ui.screens

import android.content.Intent
import androidx.activity.compose.BackHandler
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CameraAlt
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.PictureAsPdf
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SecondaryTabRow
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.ChecklistItemState
import com.example.data.InspectionPhase
import com.example.data.InspectionPhoto
import com.example.data.ItemCondition
import com.example.data.Tenancy
import com.example.data.TenancyStatus
import com.example.data.UiState
import com.example.ui.components.ConditionToggleGroup
import com.example.ui.components.SignaturePadDialog
import com.example.ui.components.SignaturePreviewBox
import com.example.ui.theme.LocalSemanticColors
import com.example.ui.viewmodel.DetailTab
import com.example.ui.viewmodel.TenancyDetailViewModel

private data class ActiveSignatureRequest(
    val phase: InspectionPhase,
    val isInspector: Boolean,
    val title: String,
    val initialName: String,
    val initialSig: String
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TenancyDetailScreen(
    viewModel: TenancyDetailViewModel,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    BackHandler(onBack = onBack)

    val context = LocalContext.current
    val tenancyState by viewModel.tenancyState.collectAsStateWithLifecycle()
    val photos by viewModel.photosState.collectAsStateWithLifecycle()
    val selectedTab by viewModel.selectedTab.collectAsStateWithLifecycle()
    val isBusyPhoto by viewModel.isBusyPhoto.collectAsStateWithLifecycle()
    val isExportingPdf by viewModel.isExportingPdf.collectAsStateWithLifecycle()

    val snackbarHostState = remember { SnackbarHostState() }
    var editingUnit by remember { mutableStateOf(false) }
    var showAddItemDialog by remember { mutableStateOf(false) }
    var sheetItemId by remember { mutableStateOf<String?>(null) }
    var sheetPhase by remember { mutableStateOf(InspectionPhase.MOVE_IN) }
    var activeSignature by remember { mutableStateOf<ActiveSignatureRequest?>(null) }

    val sem = LocalSemanticColors.current

    LaunchedEffect(Unit) {
        viewModel.messages.collect { msg ->
            snackbarHostState.showSnackbar(msg)
        }
    }

    val loadedTenancy = (tenancyState as? UiState.Success)?.data

    Scaffold(
        modifier = modifier.fillMaxSize(),
        snackbarHost = { SnackbarHost(snackbarHostState) },
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = sem.banner,
                    titleContentColor = sem.onBanner,
                    navigationIconContentColor = sem.onBanner,
                    actionIconContentColor = sem.onBanner
                ),
                navigationIcon = {
                    IconButton(onClick = onBack, modifier = Modifier.testTag("detail_back_btn")) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
                    }
                },
                title = {
                    Column {
                        Text(
                            text = loadedTenancy?.propertyUnit ?: "Inspection",
                            style = MaterialTheme.typography.titleMedium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        if (loadedTenancy != null) {
                            Text(
                                text = loadedTenancy.tenantName.ifBlank { "No tenant name" },
                                style = MaterialTheme.typography.bodySmall,
                                color = sem.onBanner.copy(alpha = 0.78f),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                },
                actions = {
                    if (loadedTenancy != null) {
                        IconButton(
                            onClick = { editingUnit = true },
                            modifier = Modifier.testTag("edit_unit_details_btn")
                        ) {
                            Icon(Icons.Rounded.Edit, contentDescription = "Edit unit details")
                        }
                        IconButton(
                            onClick = {
                                viewModel.exportPdfReport(context) { pdfUri ->
                                    val shareIntent = Intent(Intent.ACTION_SEND).apply {
                                        type = "application/pdf"
                                        putExtra(Intent.EXTRA_STREAM, pdfUri)
                                        putExtra(Intent.EXTRA_SUBJECT, "UnitCheck Report - ${loadedTenancy.propertyUnit}")
                                        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                    }
                                    context.startActivity(Intent.createChooser(shareIntent, "Share Inspection PDF"))
                                }
                            },
                            enabled = !isExportingPdf,
                            modifier = Modifier.testTag("export_pdf_btn")
                        ) {
                            if (isExportingPdf) {
                                CircularProgressIndicator(
                                    color = sem.onBanner,
                                    strokeWidth = 2.dp,
                                    modifier = Modifier.size(20.dp)
                                )
                            } else {
                                Icon(Icons.Rounded.PictureAsPdf, contentDescription = "Export PDF")
                            }
                        }
                    }
                }
            )
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentAlignment = Alignment.TopCenter
        ) {
            when (val current = tenancyState) {
                is UiState.Loading -> {
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator()
                    }
                }
                is UiState.Error -> {
                    Box(Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(current.message, color = MaterialTheme.colorScheme.error)
                            Spacer(Modifier.height(12.dp))
                            OutlinedButton(onClick = onBack) { Text("Back to Inspections") }
                        }
                    }
                }
                is UiState.Success -> {
                    val tenancy = current.data
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .widthIn(max = 820.dp)
                    ) {
                        SecondaryTabRow(
                            selectedTabIndex = selectedTab.ordinal,
                            containerColor = MaterialTheme.colorScheme.surface
                        ) {
                            DetailTab.entries.forEach { tab ->
                                val badgeSuffix = when (tab) {
                                    DetailTab.MOVE_IN -> " (${tenancy.checkedCount(InspectionPhase.MOVE_IN)}/${tenancy.items.size})"
                                    DetailTab.MOVE_OUT -> " (${tenancy.checkedCount(InspectionPhase.MOVE_OUT)}/${tenancy.items.size})"
                                    DetailTab.COMPARE -> {
                                        val dmg = tenancy.newDamageCount()
                                        if (dmg > 0) " ($dmg!)" else ""
                                    }
                                }
                                Tab(
                                    selected = selectedTab == tab,
                                    onClick = { viewModel.selectTab(tab) },
                                    text = {
                                        Text(
                                            text = tab.label + badgeSuffix,
                                            style = MaterialTheme.typography.labelLarge,
                                            maxLines = 1
                                        )
                                    },
                                    modifier = Modifier.testTag("detail_tab_${tab.name.lowercase()}")
                                )
                            }
                        }

                        when (selectedTab) {
                            DetailTab.MOVE_IN -> PhaseChecklistContent(
                                tenancy = tenancy,
                                phase = InspectionPhase.MOVE_IN,
                                photos = photos,
                                onStatusChange = viewModel::updateStatus,
                                onToggleCondition = { itemId, cond ->
                                    viewModel.setItemCondition(itemId, InspectionPhase.MOVE_IN, cond)
                                },
                                onOpenItem = { item ->
                                    sheetPhase = InspectionPhase.MOVE_IN
                                    sheetItemId = item.id
                                },
                                onAddCustomItem = { showAddItemDialog = true },
                                onSaveNotes = { notes -> viewModel.saveNotes(InspectionPhase.MOVE_IN, notes) },
                                onRequestSignature = { isInspector ->
                                    activeSignature = ActiveSignatureRequest(
                                        phase = InspectionPhase.MOVE_IN,
                                        isInspector = isInspector,
                                        title = if (isInspector) "Move-in inspection by" else "Move-in tenant signature",
                                        initialName = if (isInspector) tenancy.moveInInspectorName else tenancy.moveInTenantSignerName,
                                        initialSig = if (isInspector) tenancy.moveInInspectorSig else tenancy.moveInTenantSig
                                    )
                                }
                            )
                            DetailTab.MOVE_OUT -> PhaseChecklistContent(
                                tenancy = tenancy,
                                phase = InspectionPhase.MOVE_OUT,
                                photos = photos,
                                onStatusChange = viewModel::updateStatus,
                                onToggleCondition = { itemId, cond ->
                                    viewModel.setItemCondition(itemId, InspectionPhase.MOVE_OUT, cond)
                                },
                                onOpenItem = { item ->
                                    sheetPhase = InspectionPhase.MOVE_OUT
                                    sheetItemId = item.id
                                },
                                onAddCustomItem = { showAddItemDialog = true },
                                onSaveNotes = { notes -> viewModel.saveNotes(InspectionPhase.MOVE_OUT, notes) },
                                onRequestSignature = { isInspector ->
                                    activeSignature = ActiveSignatureRequest(
                                        phase = InspectionPhase.MOVE_OUT,
                                        isInspector = isInspector,
                                        title = if (isInspector) "Move-out inspection by" else "Move-out tenant signature",
                                        initialName = if (isInspector) tenancy.moveOutInspectorName else tenancy.moveOutTenantSignerName,
                                        initialSig = if (isInspector) tenancy.moveOutInspectorSig else tenancy.moveOutTenantSig
                                    )
                                }
                            )
                            DetailTab.COMPARE -> CompareTabContent(
                                tenancy = tenancy,
                                photos = photos,
                                onInspectMoveOutItem = { item ->
                                    sheetPhase = InspectionPhase.MOVE_OUT
                                    sheetItemId = item.id
                                }
                            )
                        }
                    }
                }
            }
        }
    }

    // Item detail modal sheet
    val currentTenancy = loadedTenancy
    val sheetItem = remember(sheetItemId, currentTenancy) {
        currentTenancy?.sortedItems?.firstOrNull { it.id == sheetItemId }
    }
    if (currentTenancy != null && sheetItem != null) {
        val sorted = currentTenancy.sortedItems
        val idx = sorted.indexOfFirst { it.id == sheetItem.id }
        val itemPhotos = photos.filter { it.itemId == sheetItem.id && it.phaseEnum == sheetPhase }

        ItemDetailSheet(
            item = sheetItem,
            phase = sheetPhase,
            itemPhotos = itemPhotos,
            isBusyPhoto = isBusyPhoto,
            canMoveUp = idx > 0,
            canMoveDown = idx in 0 until sorted.lastIndex,
            onDismiss = { sheetItemId = null },
            onSaveDetails = { newName, cond, date, remarks ->
                viewModel.updateItemDetails(sheetItem.id, sheetPhase, newName, cond, date, remarks)
            },
            onAttachPhoto = { uri ->
                viewModel.attachPhotoFromUri(context, sheetItem.id, sheetPhase, uri)
            },
            onUpdatePhotoCaption = viewModel::updatePhotoCaption,
            onDeletePhoto = viewModel::deletePhoto,
            onMoveItem = { up -> viewModel.moveItem(sheetItem.id, up) },
            onDeleteItem = { viewModel.deleteItem(sheetItem.id) }
        )
    }

    // Signature modal
    activeSignature?.let { req ->
        SignaturePadDialog(
            title = req.title,
            initialName = req.initialName,
            initialEncodedSignature = req.initialSig,
            onDismiss = { activeSignature = null },
            onSave = { name, sig ->
                viewModel.saveSignature(req.phase, req.isInspector, name, sig)
                activeSignature = null
            }
        )
    }

    // Edit unit & tenant dialog
    if (editingUnit && currentTenancy != null) {
        var unit by remember(currentTenancy.id) { mutableStateOf(currentTenancy.propertyUnit) }
        var tenant by remember(currentTenancy.id) { mutableStateOf(currentTenancy.tenantName) }
        AlertDialog(
            onDismissRequest = { editingUnit = false },
            title = { Text("Edit Unit Details") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    OutlinedTextField(
                        value = unit,
                        onValueChange = { if (it.length <= 120) unit = it },
                        label = { Text("Property / Unit *") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = tenant,
                        onValueChange = { if (it.length <= 120) tenant = it },
                        label = { Text("Tenant Name") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.updateUnitDetails(unit, tenant)
                        editingUnit = false
                    },
                    enabled = unit.isNotBlank(),
                    modifier = Modifier.height(48.dp)
                ) { Text("Save") }
            },
            dismissButton = {
                TextButton(
                    onClick = { editingUnit = false },
                    modifier = Modifier.height(48.dp)
                ) { Text("Cancel") }
            }
        )
    }

    // Add custom item dialog
    if (showAddItemDialog) {
        var itemName by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showAddItemDialog = false },
            title = { Text("Add Custom Item") },
            text = {
                OutlinedTextField(
                    value = itemName,
                    onValueChange = { if (it.length <= 120) itemName = it },
                    label = { Text("Item Name") },
                    placeholder = { Text("e.g., Geyser, Balcony rail") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("add_custom_item_input")
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.addCustomItem(itemName)
                        showAddItemDialog = false
                    },
                    enabled = itemName.isNotBlank(),
                    modifier = Modifier.height(48.dp).testTag("confirm_add_custom_item_btn")
                ) { Text("Add") }
            },
            dismissButton = {
                TextButton(
                    onClick = { showAddItemDialog = false },
                    modifier = Modifier.height(48.dp)
                ) { Text("Cancel") }
            }
        )
    }
}

@Composable
private fun PhaseChecklistContent(
    tenancy: Tenancy,
    phase: InspectionPhase,
    photos: List<InspectionPhoto>,
    onStatusChange: (TenancyStatus) -> Unit,
    onToggleCondition: (itemId: String, ItemCondition) -> Unit,
    onOpenItem: (ChecklistItemState) -> Unit,
    onAddCustomItem: () -> Unit,
    onSaveNotes: (String) -> Unit,
    onRequestSignature: (isInspector: Boolean) -> Unit
) {
    val sem = LocalSemanticColors.current
    val items = remember(tenancy.items) { tenancy.sortedItems }
    val photoCounts = remember(photos, phase) {
        photos.filter { it.phaseEnum == phase }.groupingBy { it.itemId }.eachCount()
    }

    val initialNotes = if (phase == InspectionPhase.MOVE_IN) tenancy.moveInNotes else tenancy.moveOutNotes
    var notesDraft by remember(tenancy.id, phase, initialNotes) { mutableStateOf(initialNotes) }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        // Lifecycle status chips
        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Status:",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                TenancyStatus.entries.forEach { statusOption ->
                    FilterChip(
                        selected = tenancy.statusEnum == statusOption,
                        onClick = { onStatusChange(statusOption) },
                        label = { Text(statusOption.label) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = MaterialTheme.colorScheme.primary,
                            selectedLabelColor = MaterialTheme.colorScheme.onPrimary
                        ),
                        modifier = Modifier.height(48.dp)
                    )
                }
            }
        }

        // Checklist rows
        itemsIndexed(items, key = { _, it -> "${phase.name}_${it.id}" }) { idx, item ->
            val cond = item.conditionFor(phase)
            val date = item.dateFor(phase)
            val remarks = item.remarksFor(phase)
            val photoCount = photoCounts[item.id] ?: 0
            val rowBg = if (idx % 2 == 1) sem.alternatingRow else MaterialTheme.colorScheme.surface

            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .clickable { onOpenItem(item) }
                    .testTag("checklist_row_${item.id}"),
                shape = RoundedCornerShape(12.dp),
                color = rowBg
            ) {
                Column(
                    modifier = Modifier
                        .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(12.dp))
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                            Text(
                                text = "${idx + 1}. ${item.name}",
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                            val metaParts = buildList {
                                if (date.isNotBlank()) add(date)
                                if (phase == InspectionPhase.MOVE_OUT && item.moveInEnum != ItemCondition.UNCHECKED) {
                                    add("In: ${item.moveInEnum.label}")
                                }
                            }
                            if (metaParts.isNotEmpty() || photoCount > 0) {
                                Spacer(Modifier.height(2.dp))
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    if (metaParts.isNotEmpty()) {
                                        Text(
                                            text = metaParts.joinToString(" · "),
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    if (photoCount > 0) {
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            Icon(
                                                Icons.Rounded.CameraAlt,
                                                contentDescription = null,
                                                tint = MaterialTheme.colorScheme.primary,
                                                modifier = Modifier.size(13.dp)
                                            )
                                            Spacer(Modifier.width(2.dp))
                                            Text(
                                                text = "$photoCount",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.primary
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        ConditionToggleGroup(
                            selected = cond,
                            onSelect = { newCond -> onToggleCondition(item.id, newCond) },
                            compact = true
                        )
                    }

                    if (remarks.isNotBlank()) {
                        Text(
                            text = remarks,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }

        // Add custom item button
        item {
            OutlinedButton(
                onClick = onAddCustomItem,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .testTag("add_custom_item_btn")
            ) {
                Icon(Icons.Rounded.Add, contentDescription = null)
                Spacer(Modifier.width(6.dp))
                Text("Add Custom Item")
            }
        }

        // NOTES section
        item {
            Spacer(Modifier.height(8.dp))
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            Spacer(Modifier.height(8.dp))
            Text(
                text = "${phase.label} Notes",
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                color = MaterialTheme.colorScheme.onBackground
            )
            Spacer(Modifier.height(6.dp))
            OutlinedTextField(
                value = notesDraft,
                onValueChange = { if (it.length <= 4000) notesDraft = it },
                placeholder = { Text("Add overall observations, meter readings, key count…") },
                minLines = 3,
                maxLines = 6,
                modifier = Modifier.fillMaxWidth().testTag("phase_notes_input")
            )
            Spacer(Modifier.height(8.dp))
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                Button(
                    onClick = { onSaveNotes(notesDraft) },
                    modifier = Modifier.height(48.dp).testTag("save_notes_btn")
                ) {
                    Icon(Icons.Rounded.Save, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Save Notes")
                }
            }
        }

        // Sign-off section
        item {
            Spacer(Modifier.height(8.dp))
            Text(
                text = "${phase.label} Sign-Off",
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                color = MaterialTheme.colorScheme.onBackground
            )
            Spacer(Modifier.height(8.dp))
            val inspectorName = if (phase == InspectionPhase.MOVE_IN) tenancy.moveInInspectorName else tenancy.moveOutInspectorName
            val inspectorSig = if (phase == InspectionPhase.MOVE_IN) tenancy.moveInInspectorSig else tenancy.moveOutInspectorSig
            val tenantName = if (phase == InspectionPhase.MOVE_IN) tenancy.moveInTenantSignerName else tenancy.moveOutTenantSignerName
            val tenantSig = if (phase == InspectionPhase.MOVE_IN) tenancy.moveInTenantSig else tenancy.moveOutTenantSig

            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                SignaturePreviewBox(
                    label = if (phase == InspectionPhase.MOVE_IN) "Move-in inspection by" else "Move-out inspection by",
                    signerName = inspectorName,
                    encodedSignature = inspectorSig,
                    onClick = { onRequestSignature(true) }
                )
                SignaturePreviewBox(
                    label = "Tenant signature",
                    signerName = tenantName,
                    encodedSignature = tenantSig,
                    onClick = { onRequestSignature(false) }
                )
            }
            Spacer(Modifier.height(24.dp))
        }
    }
}
