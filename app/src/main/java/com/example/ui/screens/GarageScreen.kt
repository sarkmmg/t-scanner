package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.DirectionsCar
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.QrCodeScanner
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.InputChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.local.DiagnosticScanEntity
import com.example.data.local.VehicleEntity
import com.example.data.model.DecodedVehicleDraft
import com.example.data.util.TeslaVinDecoder
import com.example.ui.VehicleEditorState
import com.example.ui.components.TeslaCodeBadge
import com.example.ui.components.VinCameraScannerDialog
import com.example.ui.theme.BorderSubtle
import com.example.ui.theme.CardSurface
import com.example.ui.theme.CriticalRed
import com.example.ui.theme.CriticalRedBorder
import com.example.ui.theme.CriticalRedContainer
import com.example.ui.theme.CriticalRedText
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.ElectricCyanContainer
import com.example.ui.theme.ElevatedSurface
import com.example.ui.theme.ObsidianBackground
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun GarageScreen(
    vehicles: List<VehicleEntity>,
    activeVehicleId: Long?,
    allScans: List<DiagnosticScanEntity>,
    editorState: VehicleEditorState,
    onSelectActiveVehicle: (Long) -> Unit,
    onOpenAddVehicle: () -> Unit,
    onOpenEditVehicle: (VehicleEntity) -> Unit,
    onCloseEditor: () -> Unit,
    onUpdateDraft: ((DecodedVehicleDraft) -> DecodedVehicleDraft) -> Unit,
    onDecodeVin: (String?) -> Unit,
    onSaveVehicle: () -> Unit,
    onDeleteVehicle: (Long) -> Unit,
    onUnignoreCode: (Long, String) -> Unit
) {
    var pendingDeleteVehicle by remember { mutableStateOf<VehicleEntity?>(null) }
    var showVinCameraScanner by remember { mutableStateOf(false) }

    Box(
        modifier = Modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter
    ) {
        if (vehicles.isEmpty()) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .widthIn(max = 520.dp)
                    .padding(24.dp),
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Icon(
                    imageVector = Icons.Filled.DirectionsCar,
                    contentDescription = "გარაჟი",
                    tint = ElectricCyan,
                    modifier = Modifier.size(56.dp)
                )
                Spacer(Modifier.height(14.dp))
                Text(
                    text = "თქვენი Tesla გარაჟი ცარიელია",
                    style = MaterialTheme.typography.titleLarge,
                    color = TextPrimary
                )
                Spacer(Modifier.height(8.dp))
                Text(
                    text = "დაამატეთ ერთი ან რამდენიმე Tesla VIN კოდით (ხელით ან კამერით). აპლიკაცია ავტომატურად გაშიფრავს მოდელს, სითბურ ტუმბოს და 12V/16V ბატარეის ტიპს.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = TextSecondary
                )
                Spacer(Modifier.height(20.dp))
                Button(
                    onClick = onOpenAddVehicle,
                    modifier = Modifier
                        .height(50.dp)
                        .testTag("garage_empty_add_button"),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = ElectricCyan,
                        contentColor = ObsidianBackground
                    )
                ) {
                    Icon(Icons.Filled.Add, contentDescription = null)
                    Spacer(Modifier.width(8.dp))
                    Text("Tesla-ს დამატება")
                }
            }
        } else {
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .widthIn(max = 680.dp),
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 14.dp, bottom = 92.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                items(vehicles, key = { it.id }) { vehicle ->
                    val isSelected = vehicle.id == activeVehicleId
                    val scanCount = allScans.count { it.vehicleId == vehicle.id }
                    VehicleProfileCard(
                        vehicle = vehicle,
                        isSelected = isSelected,
                        scanCount = scanCount,
                        onSelect = { onSelectActiveVehicle(vehicle.id) },
                        onEdit = { onOpenEditVehicle(vehicle) },
                        onDelete = { pendingDeleteVehicle = vehicle },
                        onUnignoreCode = { code -> onUnignoreCode(vehicle.id, code) }
                    )
                }
            }
        }

        FloatingActionButton(
            onClick = onOpenAddVehicle,
            containerColor = ElectricCyan,
            contentColor = ObsidianBackground,
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(18.dp)
                .testTag("garage_add_fab")
        ) {
            Icon(Icons.Filled.Add, contentDescription = "Tesla-ს დამატება")
        }
    }

    if (editorState.isOpen) {
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ModalBottomSheet(
            onDismissRequest = onCloseEditor,
            sheetState = sheetState,
            containerColor = CardSurface
        ) {
            VehicleEditorSheetContent(
                state = editorState,
                onUpdateDraft = onUpdateDraft,
                onOpenVinCamera = { showVinCameraScanner = true },
                onDecodeVin = { onDecodeVin(null) },
                onSave = onSaveVehicle,
                onCancel = onCloseEditor
            )
        }
    }

    if (showVinCameraScanner) {
        VinCameraScannerDialog(
            onVinDetected = { scannedVin ->
                showVinCameraScanner = false
                onUpdateDraft { it.copy(vin = scannedVin) }
                onDecodeVin(scannedVin)
            },
            onDismiss = { showVinCameraScanner = false }
        )
    }

    pendingDeleteVehicle?.let { vehicle ->
        AlertDialog(
            onDismissRequest = { pendingDeleteVehicle = null },
            containerColor = CardSurface,
            title = { Text("წავშალოთ ${vehicle.customName}?", color = TextPrimary) },
            text = {
                Text(
                    text = "ავტომობილთან ერთად წაიშლება ამ VIN-ის ქვეშ შენახული ყველა დიაგნოსტიკის ისტორიაც.",
                    color = TextSecondary
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        onDeleteVehicle(vehicle.id)
                        pendingDeleteVehicle = null
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = CriticalRed,
                        contentColor = TextPrimary
                    )
                ) {
                    Text("წაშლა")
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingDeleteVehicle = null }) {
                    Text("გაუქმება", color = TextSecondary)
                }
            }
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun VehicleProfileCard(
    vehicle: VehicleEntity,
    isSelected: Boolean,
    scanCount: Int,
    onSelect: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
    onUnignoreCode: (String) -> Unit
) {
    val ignoredCodes = remember(vehicle.ignoredCodesJson) { vehicle.ignoredCodes() }

    Card(
        onClick = onSelect,
        modifier = Modifier
            .fillMaxWidth()
            .testTag("vehicle_card_${vehicle.vin}"),
        colors = CardDefaults.cardColors(containerColor = CardSurface),
        border = BorderStroke(
            width = if (isSelected) 1.5.dp else 1.dp,
            color = if (isSelected) ElectricCyan else BorderSubtle
        )
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    modifier = Modifier.weight(1f),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (isSelected) {
                        Icon(
                            imageVector = Icons.Filled.CheckCircle,
                            contentDescription = "აქტიური მანქანა",
                            tint = ElectricCyan,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                    Column {
                        Text(
                            text = vehicle.customName,
                            style = MaterialTheme.typography.titleMedium,
                            color = TextPrimary,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "${vehicle.model} • ${vehicle.year} • სკანირება: $scanCount",
                            style = MaterialTheme.typography.bodySmall,
                            color = TextSecondary
                        )
                    }
                }
                Row {
                    IconButton(onClick = onEdit, modifier = Modifier.testTag("edit_vehicle_${vehicle.vin}")) {
                        Icon(
                            imageVector = Icons.Filled.Edit,
                            contentDescription = "რედაქტირება",
                            tint = ElectricCyan,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                    IconButton(onClick = onDelete, modifier = Modifier.testTag("delete_vehicle_${vehicle.vin}")) {
                        Icon(
                            imageVector = Icons.Filled.DeleteOutline,
                            contentDescription = "წაშლა",
                            tint = CriticalRed,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
            }

            TeslaCodeBadge(code = vehicle.vin)

            HorizontalDivider(color = BorderSubtle)

            SpecRow("კომპლექტაცია", vehicle.trim)
            SpecRow("ამძრავი", vehicle.drivetrain)
            SpecRow("სითბური ტუმბო", vehicle.heatPump)
            SpecRow("HV ბატარეა", vehicle.hvBatteryType)
            SpecRow("12V / 16V აკუმულატორი", vehicle.lvBatteryType)
            if (vehicle.factory.isNotBlank()) {
                SpecRow("ქარხანა", vehicle.factory)
            }

            if (ignoredCodes.isNotEmpty()) {
                HorizontalDivider(color = BorderSubtle)
                Text(
                    text = "იგნორირებული კოდები (${ignoredCodes.size})",
                    style = MaterialTheme.typography.labelMedium,
                    color = TextSecondary
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    ignoredCodes.forEach { code ->
                        InputChip(
                            selected = false,
                            onClick = { onUnignoreCode(code) },
                            label = { Text(code, style = MaterialTheme.typography.labelSmall) },
                            trailingIcon = {
                                Icon(
                                    imageVector = Icons.Filled.Close,
                                    contentDescription = "იგნორის მოხსნა",
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SpecRow(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.Top
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            color = TextSecondary,
            modifier = Modifier.weight(0.45f)
        )
        Text(
            text = value.ifBlank { "—" },
            style = MaterialTheme.typography.bodySmall,
            color = TextPrimary,
            fontWeight = FontWeight.Medium,
            modifier = Modifier.weight(0.55f)
        )
    }
}

@Composable
private fun VehicleEditorSheetContent(
    state: VehicleEditorState,
    onUpdateDraft: ((DecodedVehicleDraft) -> DecodedVehicleDraft) -> Unit,
    onOpenVinCamera: () -> Unit,
    onDecodeVin: () -> Unit,
    onSave: () -> Unit,
    onCancel: () -> Unit
) {
    val draft = state.draft
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text(
            text = if (state.editingVehicleId > 0L) "Tesla-ს რედაქტირება" else "ახალი Tesla-ს დამატება",
            style = MaterialTheme.typography.titleLarge,
            color = TextPrimary
        )

        OutlinedTextField(
            value = draft.vin,
            onValueChange = { raw ->
                onUpdateDraft { it.copy(vin = TeslaVinDecoder.normalizeVin(raw)) }
            },
            modifier = Modifier
                .fillMaxWidth()
                .testTag("vin_input"),
            label = { Text("VIN კოდი (17 სიმბოლო)") },
            placeholder = { Text("მაგ. 5YJYGDEE9MF123456") },
            supportingText = { Text("${draft.vin.length} / 17 სიმბოლო") },
            singleLine = true,
            trailingIcon = {
                IconButton(
                    onClick = onOpenVinCamera,
                    modifier = Modifier.testTag("open_vin_camera_button")
                ) {
                    Icon(
                        imageVector = Icons.Filled.QrCodeScanner,
                        contentDescription = "VIN კოდის კამერით სკანირება",
                        tint = ElectricCyan
                    )
                }
            }
        )

        Button(
            onClick = onDecodeVin,
            enabled = !state.isDecoding && draft.vin.length == 17,
            modifier = Modifier
                .fillMaxWidth()
                .height(48.dp)
                .testTag("decode_vin_button"),
            colors = ButtonDefaults.buttonColors(
                containerColor = ElectricCyanContainer,
                contentColor = ElectricCyan
            )
        ) {
            if (state.isDecoding) {
                CircularProgressIndicator(
                    modifier = Modifier.size(18.dp),
                    strokeWidth = 2.dp,
                    color = ElectricCyan
                )
                Spacer(Modifier.width(8.dp))
                Text("იშიფრება (NHTSA + AI)...")
            } else {
                Icon(Icons.Filled.Search, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text("VIN-ით ავტომატური გაშიფვრა")
            }
        }

        if (draft.sourceNote.isNotBlank()) {
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = ElevatedSurface,
                border = BorderStroke(1.dp, BorderSubtle)
            ) {
                Text(
                    text = "წყარო: ${draft.sourceNote}",
                    style = MaterialTheme.typography.bodySmall,
                    color = ElectricCyan,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                )
            }
        }

        if (state.errorMessage != null) {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(10.dp),
                color = CriticalRedContainer,
                border = BorderStroke(1.dp, CriticalRedBorder)
            ) {
                Text(
                    text = state.errorMessage,
                    style = MaterialTheme.typography.bodySmall,
                    color = CriticalRedText,
                    modifier = Modifier.padding(12.dp)
                )
            }
        }

        OutlinedTextField(
            value = draft.customName,
            onValueChange = { v -> onUpdateDraft { it.copy(customName = v) } },
            modifier = Modifier
                .fillMaxWidth()
                .testTag("vehicle_custom_name_input"),
            label = { Text("მორგებული სახელი") },
            placeholder = { Text("მაგ. ჩემი Model Y") },
            singleLine = true
        )

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            OutlinedTextField(
                value = draft.model,
                onValueChange = { v -> onUpdateDraft { it.copy(model = v) } },
                modifier = Modifier.weight(1.4f),
                label = { Text("მოდელი") },
                singleLine = true
            )
            OutlinedTextField(
                value = draft.year,
                onValueChange = { v -> onUpdateDraft { it.copy(year = v) } },
                modifier = Modifier.weight(0.8f),
                label = { Text("წელი") },
                singleLine = true
            )
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            OutlinedTextField(
                value = draft.trim,
                onValueChange = { v -> onUpdateDraft { it.copy(trim = v) } },
                modifier = Modifier.weight(1f),
                label = { Text("კომპლექტაცია") },
                singleLine = true
            )
            OutlinedTextField(
                value = draft.drivetrain,
                onValueChange = { v -> onUpdateDraft { it.copy(drivetrain = v) } },
                modifier = Modifier.weight(1f),
                label = { Text("ამძრავი") },
                singleLine = true
            )
        }

        OutlinedTextField(
            value = draft.heatPump,
            onValueChange = { v -> onUpdateDraft { it.copy(heatPump = v) } },
            modifier = Modifier.fillMaxWidth(),
            label = { Text("სითბური ტუმბო (Heat Pump)") },
            singleLine = true
        )

        OutlinedTextField(
            value = draft.hvBatteryType,
            onValueChange = { v -> onUpdateDraft { it.copy(hvBatteryType = v) } },
            modifier = Modifier.fillMaxWidth(),
            label = { Text("მთავარი ბატარეის ტიპი") },
            singleLine = true
        )

        OutlinedTextField(
            value = draft.lvBatteryType,
            onValueChange = { v -> onUpdateDraft { it.copy(lvBatteryType = v) } },
            modifier = Modifier.fillMaxWidth(),
            label = { Text("12V / 16V აკუმულატორი") },
            singleLine = true
        )

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            OutlinedButton(
                onClick = onCancel,
                modifier = Modifier
                    .weight(1f)
                    .height(50.dp)
            ) {
                Text("გაუქმება")
            }
            Button(
                onClick = onSave,
                modifier = Modifier
                    .weight(1f)
                    .height(50.dp)
                    .testTag("save_vehicle_button"),
                colors = ButtonDefaults.buttonColors(
                    containerColor = ElectricCyan,
                    contentColor = ObsidianBackground
                )
            ) {
                Text("შენახვა")
            }
        }

        Spacer(Modifier.height(24.dp))
    }
}
