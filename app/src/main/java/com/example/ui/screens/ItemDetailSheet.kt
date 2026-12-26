package com.example.ui.screens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.CalendarToday
import androidx.compose.material.icons.rounded.CameraAlt
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.ChecklistItemState
import com.example.data.InspectionPhase
import com.example.data.InspectionPhoto
import com.example.ui.components.ConditionToggleGroup
import com.example.ui.components.PhotoViewerDialog
import com.example.util.DateUtils
import com.example.util.ImageHelper

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ItemDetailSheet(
    item: ChecklistItemState,
    phase: InspectionPhase,
    itemPhotos: List<InspectionPhoto>,
    isBusyPhoto: Boolean,
    canMoveUp: Boolean,
    canMoveDown: Boolean,
    onDismiss: () -> Unit,
    onSaveDetails: (newName: String, condition: com.example.data.ItemCondition, date: String, remarks: String) -> Unit,
    onAttachPhoto: (android.net.Uri) -> Unit,
    onUpdatePhotoCaption: (photoId: String, caption: String) -> Unit,
    onDeletePhoto: (photoId: String) -> Unit,
    onMoveItem: (moveUp: Boolean) -> Unit,
    onDeleteItem: () -> Unit
) {
    val context = LocalContext.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    var name by remember(item.id) { mutableStateOf(item.name) }
    var condition by remember(item.id, phase) { mutableStateOf(item.conditionFor(phase)) }
    var date by remember(item.id, phase) { mutableStateOf(item.dateFor(phase)) }
    var remarks by remember(item.id, phase) { mutableStateOf(item.remarksFor(phase)) }
    var showDatePicker by remember { mutableStateOf(false) }
    var selectedPhoto by remember { mutableStateOf<InspectionPhoto?>(null) }
    var pendingCameraUri by remember { mutableStateOf<android.net.Uri?>(null) }

    // Zero-permission Android Photo Picker (Play Policy compliant)
    val galleryLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) onAttachPhoto(uri)
    }

    // System Camera Capture intent via FileProvider
    val cameraLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.TakePicture()
    ) { success ->
        val uri = pendingCameraUri
        if (success && uri != null) {
            onAttachPhoto(uri)
        }
        pendingCameraUri = null
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "${phase.label} • Item #${item.sortOrder + 1}",
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Row {
                    IconButton(
                        onClick = { onMoveItem(true) },
                        enabled = canMoveUp
                    ) {
                        Icon(Icons.Rounded.ArrowUpward, contentDescription = "Move item up")
                    }
                    IconButton(
                        onClick = { onMoveItem(false) },
                        enabled = canMoveDown
                    ) {
                        Icon(Icons.Rounded.ArrowDownward, contentDescription = "Move item down")
                    }
                    IconButton(
                        onClick = {
                            onDeleteItem()
                            onDismiss()
                        }
                    ) {
                        Icon(
                            Icons.Rounded.DeleteOutline,
                            contentDescription = "Delete item",
                            tint = MaterialTheme.colorScheme.error
                        )
                    }
                }
            }

            OutlinedTextField(
                value = name,
                onValueChange = { if (it.length <= 120) name = it },
                label = { Text("Item Name (editable)") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth().testTag("item_name_edit_input")
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Condition",
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface
                )
                ConditionToggleGroup(
                    selected = condition,
                    onSelect = {
                        condition = it
                        if (it != com.example.data.ItemCondition.UNCHECKED && date.isBlank()) {
                            date = DateUtils.todayIso()
                        }
                    },
                    compact = true
                )
            }

            // Date row
            OutlinedTextField(
                value = date,
                onValueChange = { if (it.length <= 32) date = it },
                label = { Text("Inspection Date") },
                placeholder = { Text("YYYY-MM-DD") },
                singleLine = true,
                trailingIcon = {
                    IconButton(onClick = { showDatePicker = true }) {
                        Icon(Icons.Rounded.CalendarToday, contentDescription = "Pick date")
                    }
                },
                modifier = Modifier.fillMaxWidth().testTag("item_date_input")
            )

            OutlinedTextField(
                value = remarks,
                onValueChange = { if (it.length <= 500) remarks = it },
                label = { Text("Remarks") },
                placeholder = { Text("Scratches, missing parts, notes…") },
                minLines = 2,
                maxLines = 4,
                modifier = Modifier.fillMaxWidth().testTag("item_remarks_input")
            )

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

            // Photos section
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Photos (${itemPhotos.size}/3)",
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface
                )
                if (isBusyPhoto) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(20.dp),
                        strokeWidth = 2.dp
                    )
                }
            }

            if (itemPhotos.isNotEmpty()) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    itemPhotos.forEach { photo ->
                        val bmp = remember(photo.jpegBase64) {
                            ImageHelper.decodeBase64ToBitmap(photo.jpegBase64)?.asImageBitmap()
                        }
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .height(88.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(10.dp))
                                .background(MaterialTheme.colorScheme.surfaceVariant)
                                .clickable { selectedPhoto = photo }
                        ) {
                            if (bmp != null) {
                                Image(
                                    bitmap = bmp,
                                    contentDescription = photo.caption.ifBlank { item.name },
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.fillMaxWidth().height(88.dp)
                                )
                            }
                        }
                    }
                    repeat((3 - itemPhotos.size).coerceAtLeast(0)) {
                        Spacer(modifier = Modifier.weight(1f))
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedButton(
                    onClick = {
                        galleryLauncher.launch(
                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                        )
                    },
                    enabled = itemPhotos.size < 3 && !isBusyPhoto,
                    modifier = Modifier.weight(1f).height(48.dp).testTag("pick_gallery_photo_btn")
                ) {
                    Icon(Icons.Rounded.PhotoLibrary, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Gallery")
                }
                OutlinedButton(
                    onClick = {
                        val uri = ImageHelper.createCameraCaptureUri(context)
                        pendingCameraUri = uri
                        cameraLauncher.launch(uri)
                    },
                    enabled = itemPhotos.size < 3 && !isBusyPhoto,
                    modifier = Modifier.weight(1f).height(48.dp).testTag("take_camera_photo_btn")
                ) {
                    Icon(Icons.Rounded.CameraAlt, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Camera")
                }
            }

            Spacer(Modifier.height(4.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedButton(
                    onClick = onDismiss,
                    modifier = Modifier.weight(1f).height(50.dp)
                ) {
                    Text("Cancel")
                }
                Button(
                    onClick = {
                        onSaveDetails(name, condition, date, remarks)
                        onDismiss()
                    },
                    modifier = Modifier.weight(1f).height(50.dp).testTag("save_item_details_btn")
                ) {
                    Text("Save Item", fontWeight = FontWeight.SemiBold)
                }
            }
        }
    }

    if (showDatePicker) {
        val pickerState = rememberDatePickerState()
        DatePickerDialog(
            onDismissRequest = { showDatePicker = false },
            confirmButton = {
                TextButton(
                    onClick = {
                        pickerState.selectedDateMillis?.let { millis ->
                            date = DateUtils.formatMillisToIso(millis)
                        }
                        showDatePicker = false
                    }
                ) { Text("OK") }
            },
            dismissButton = {
                TextButton(onClick = { showDatePicker = false }) { Text("Cancel") }
            }
        ) {
            DatePicker(state = pickerState)
        }
    }

    selectedPhoto?.let { photo ->
        PhotoViewerDialog(
            photo = photo,
            itemName = item.name,
            onDismiss = { selectedPhoto = null },
            onSaveCaption = { caption ->
                onUpdatePhotoCaption(photo.id, caption)
                selectedPhoto = null
            },
            onDelete = {
                onDeletePhoto(photo.id)
                selectedPhoto = null
            }
        )
    }
}
