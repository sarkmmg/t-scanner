package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.BatteryChargingFull
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.DirectionsCar
import androidx.compose.material.icons.filled.DocumentScanner
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Forum
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Photo
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.InputChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.local.DiagnosticScanEntity
import com.example.data.local.VehicleEntity
import com.example.data.local.VisualGuideEntry
import com.example.data.model.DecodedVehicleDraft
import com.example.data.model.DiagnosticJsonCodec
import com.example.data.model.ScanStatus
import com.example.ui.VehicleEditorState
import com.example.ui.components.DiagnosticResultView
import com.example.ui.components.FormattedMarkdownText
import com.example.ui.components.StatusPill
import com.example.ui.components.TeslaCodeBadge
import com.example.ui.components.VehicleEditorSheetContent
import com.example.ui.components.VinCameraScannerDialog
import com.example.ui.components.formatGeorgianDateTime
import com.example.ui.theme.BenignGreen
import com.example.ui.theme.BenignGreenBorder
import com.example.ui.theme.BenignGreenContainer
import com.example.ui.theme.BenignGreenText
import com.example.ui.theme.BorderSubtle
import com.example.ui.theme.CardSurface
import com.example.ui.theme.CriticalRed
import com.example.ui.theme.CriticalRedContainer
import com.example.ui.theme.CriticalRedText
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.ElectricCyanContainer
import com.example.ui.theme.ElevatedSurface
import com.example.ui.theme.MonoFontFamily
import com.example.ui.theme.ObsidianBackground
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary

private enum class VehicleDetailTab {
    INFO,
    HISTORY
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GarageScreen(
    vehicles: List<VehicleEntity>,
    activeVehicleId: Long?,
    selectedVehicleId: Long?,
    selectedScanId: Long?,
    allScans: List<DiagnosticScanEntity>,
    editorState: VehicleEditorState,
    isAskingFollowUp: Boolean,
    speakingItemId: String?,
    isTtsLoading: Boolean,
    onOpenVehicleDetail: (Long) -> Unit,
    onCloseVehicleDetail: () -> Unit,
    onSelectForScanner: (Long) -> Unit,
    onOpenScan: (Long) -> Unit,
    onCloseScan: () -> Unit,
    onUpdateScanStatus: (Long, ScanStatus) -> Unit,
    onIgnoreCode: (Long, String) -> Unit,
    onAskFollowUp: (Long, String) -> Unit,
    onSpeakText: (String, String) -> Unit,
    onStopSpeaking: () -> Unit,
    onVoiceError: (String) -> Unit,
    onDeleteScan: (Long) -> Unit,
    onOpenAddVehicle: () -> Unit,
    onOpenEditVehicle: (VehicleEntity) -> Unit,
    onCloseEditor: () -> Unit,
    onUpdateDraft: ((DecodedVehicleDraft) -> DecodedVehicleDraft) -> Unit,
    onDecodeVin: (String?) -> Unit,
    onSaveVehicle: () -> Unit,
    onDeleteVehicle: (Long) -> Unit,
    onUnignoreCode: (Long, String) -> Unit,
    resolveVisualGuideForVehicle: (List<String>, VehicleEntity?) -> VisualGuideEntry? = { _, _ -> null },
    onOpenHybridBatteryTest: (VehicleEntity) -> Unit = {}
) {
    var pendingDeleteVehicle by remember { mutableStateOf<VehicleEntity?>(null) }
    var showVinCameraScanner by remember { mutableStateOf(false) }

    val selectedVehicle = remember(vehicles, selectedVehicleId) {
        vehicles.firstOrNull { it.id == selectedVehicleId }
    }
    val selectedScan = remember(allScans, selectedScanId) {
        allScans.firstOrNull { it.id == selectedScanId }
    }

    // Level 3: Full Scan Detail Subscreen
    if (selectedScan != null) {
        BackHandler(onBack = onCloseScan)
        val scanVehicle = selectedVehicle ?: vehicles.firstOrNull { it.id == selectedScan.vehicleId }
        GarageScanDetailSubscreen(
            scan = selectedScan,
            vehicle = scanVehicle,
            isAskingFollowUp = isAskingFollowUp,
            speakingItemId = speakingItemId,
            isTtsLoading = isTtsLoading,
            onBack = onCloseScan,
            onUpdateStatus = { status -> onUpdateScanStatus(selectedScan.id, status) },
            onIgnoreCode = { code ->
                if (scanVehicle != null) onIgnoreCode(scanVehicle.id, code)
            },
            onAskFollowUp = { q -> onAskFollowUp(selectedScan.id, q) },
            onSpeakText = onSpeakText,
            onStopSpeaking = onStopSpeaking,
            onVoiceError = onVoiceError,
            onDelete = { onDeleteScan(selectedScan.id) },
            resolveVisualGuide = { codes -> resolveVisualGuideForVehicle(codes, scanVehicle) }
        )
    } else if (selectedVehicle != null) {
        // Level 2: Vehicle Detail with 2 Tabs (Info | History)
        BackHandler(onBack = onCloseVehicleDetail)
        val vehicleScans = remember(allScans, selectedVehicle.id) {
            allScans.filter { it.vehicleId == selectedVehicle.id }
        }
        VehicleDetailSubscreen(
            vehicle = selectedVehicle,
            isActiveInScanner = selectedVehicle.id == activeVehicleId,
            vehicleScans = vehicleScans,
            onBack = onCloseVehicleDetail,
            onSelectForScanner = { onSelectForScanner(selectedVehicle.id) },
            onEdit = { onOpenEditVehicle(selectedVehicle) },
            onDelete = { pendingDeleteVehicle = selectedVehicle },
            onUnignoreCode = { code -> onUnignoreCode(selectedVehicle.id, code) },
            onOpenScan = onOpenScan,
            onOpenHybridBatteryTest = { onOpenHybridBatteryTest(selectedVehicle) }
        )
    } else {
        // Level 1: Compact Vehicle Cards List (fast & tidy for 10-20+ vehicles)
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
                        text = "თქვენი გარაჟი ცარიელია",
                        style = MaterialTheme.typography.titleLarge,
                        color = TextPrimary
                    )
                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = "დაამატეთ ნებისმიერი ბრენდის ავტომობილი (Tesla, BMW, Mercedes-Benz, Toyota და სხვ.) VIN კოდით. თითოეულ მანქანას აქვს საკუთარი სპეციფიკაცია და სკანირებების ისტორია.",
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
                        Text("ავტომობილის დამატება")
                    }
                }
            } else {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxSize()
                        .widthIn(max = 680.dp)
                        .testTag("garage_vehicle_list"),
                    contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 92.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    item {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 2.dp, vertical = 2.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "შენახული ავტომობილები (${vehicles.size})",
                                style = MaterialTheme.typography.labelLarge,
                                color = TextSecondary
                            )
                            Text(
                                text = "სულ ${allScans.size} სკანირება",
                                style = MaterialTheme.typography.labelMedium,
                                color = ElectricCyan
                            )
                        }
                    }

                    items(vehicles, key = { it.id }) { vehicle ->
                        val isSelected = vehicle.id == activeVehicleId
                        val scanCount = remember(allScans, vehicle.id) {
                            allScans.count { it.vehicleId == vehicle.id }
                        }
                        CompactGarageVehicleCard(
                            vehicle = vehicle,
                            isActiveInScanner = isSelected,
                            scanCount = scanCount,
                            onClick = { onOpenVehicleDetail(vehicle.id) }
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
                Icon(Icons.Filled.Add, contentDescription = "ავტომობილის დამატება")
            }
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

@Composable
private fun CompactGarageVehicleCard(
    vehicle: VehicleEntity,
    isActiveInScanner: Boolean,
    scanCount: Int,
    onClick: () -> Unit
) {
    val brand = remember(vehicle.brand, vehicle.model, vehicle.vin) { vehicle.resolvedBrand() }
    val cleanModel = remember(vehicle.brand, vehicle.model, vehicle.vin) { vehicle.displayModelWithoutBrand() }

    Card(
        onClick = onClick,
        modifier = Modifier
            .fillMaxWidth()
            .testTag("vehicle_card_${vehicle.vin}"),
        colors = CardDefaults.cardColors(containerColor = CardSurface),
        border = BorderStroke(
            width = if (isActiveInScanner) 1.5.dp else 1.dp,
            color = if (isActiveInScanner) ElectricCyan else BorderSubtle
        )
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 68.dp)
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(CircleShape)
                    .background(if (isActiveInScanner) ElectricCyanContainer else ElevatedSurface),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = if (isActiveInScanner) Icons.Filled.CheckCircle else Icons.Filled.DirectionsCar,
                    contentDescription = brand,
                    tint = if (isActiveInScanner) ElectricCyan else TextSecondary,
                    modifier = Modifier.size(20.dp)
                )
            }

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(3.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Surface(
                        shape = RoundedCornerShape(6.dp),
                        color = ElectricCyanContainer
                    ) {
                        Text(
                            text = brand,
                            style = MaterialTheme.typography.labelSmall,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            color = ElectricCyan,
                            maxLines = 1,
                            softWrap = false,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                        )
                    }
                    Text(
                        text = "$cleanModel ${vehicle.year}".trim(),
                        style = MaterialTheme.typography.titleSmall,
                        color = TextPrimary,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (vehicle.customName.isNotBlank() &&
                        !vehicle.customName.equals("$brand $cleanModel ${vehicle.year}".trim(), ignoreCase = true)
                    ) {
                        Text(
                            text = vehicle.customName,
                            style = MaterialTheme.typography.bodySmall,
                            color = TextSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false)
                        )
                    }
                    Text(
                        text = "VIN ...${vehicle.vin.takeLast(6)}",
                        style = MaterialTheme.typography.labelSmall,
                        fontFamily = MonoFontFamily,
                        color = TextSecondary,
                        maxLines = 1,
                        softWrap = false
                    )
                }
            }

            Surface(
                shape = RoundedCornerShape(10.dp),
                color = ElevatedSurface,
                border = BorderStroke(1.dp, BorderSubtle)
            ) {
                Text(
                    text = "$scanCount სკან.",
                    style = MaterialTheme.typography.labelSmall,
                    fontSize = 11.sp,
                    color = if (scanCount > 0) ElectricCyan else TextSecondary,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    softWrap = false,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                )
            }

            Icon(
                imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                contentDescription = "დეტალების გახსნა",
                tint = TextSecondary,
                modifier = Modifier.size(20.dp)
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
private fun VehicleDetailSubscreen(
    vehicle: VehicleEntity,
    isActiveInScanner: Boolean,
    vehicleScans: List<DiagnosticScanEntity>,
    onBack: () -> Unit,
    onSelectForScanner: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
    onUnignoreCode: (String) -> Unit,
    onOpenScan: (Long) -> Unit,
    onOpenHybridBatteryTest: () -> Unit = {}
) {
    var activeTab by remember(vehicle.id) { mutableStateOf(VehicleDetailTab.INFO) }
    val brand = remember(vehicle.brand, vehicle.model, vehicle.vin) { vehicle.resolvedBrand() }
    val cleanModel = remember(vehicle.brand, vehicle.model, vehicle.vin) { vehicle.displayModelWithoutBrand() }
    val ignoredCodes = remember(vehicle.ignoredCodesJson) { vehicle.ignoredCodes() }

    Box(
        modifier = Modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 680.dp)
                .testTag("garage_vehicle_detail"),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Top Header with Back Button
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier.testTag("garage_detail_back_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "უკან გარაჟში",
                            tint = ElectricCyan
                        )
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = vehicle.customName,
                            style = MaterialTheme.typography.titleMedium,
                            color = TextPrimary,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "$brand • $cleanModel ${vehicle.year}",
                            style = MaterialTheme.typography.labelMedium,
                            color = ElectricCyan,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    IconButton(
                        onClick = onEdit,
                        modifier = Modifier.testTag("edit_vehicle_${vehicle.vin}")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Edit,
                            contentDescription = "რედაქტირება",
                            tint = ElectricCyan
                        )
                    }
                    IconButton(
                        onClick = onDelete,
                        modifier = Modifier.testTag("delete_vehicle_${vehicle.vin}")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.DeleteOutline,
                            contentDescription = "წაშლა",
                            tint = CriticalRed
                        )
                    }
                }
            }

            // 2 Tabs: ინფორმაცია | ისტორია
            item {
                SingleChoiceSegmentedButtonRow(
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("vehicle_detail_tabs")
                ) {
                    SegmentedButton(
                        selected = activeTab == VehicleDetailTab.INFO,
                        onClick = { activeTab = VehicleDetailTab.INFO },
                        shape = SegmentedButtonDefaults.itemShape(index = 0, count = 2),
                        modifier = Modifier
                            .height(48.dp)
                            .testTag("vehicle_tab_info"),
                        icon = {
                            Icon(
                                imageVector = Icons.Filled.Info,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                        },
                        colors = SegmentedButtonDefaults.colors(
                            activeContainerColor = ElectricCyanContainer,
                            activeContentColor = ElectricCyan,
                            inactiveContainerColor = CardSurface,
                            inactiveContentColor = TextSecondary,
                            activeBorderColor = ElectricCyan,
                            inactiveBorderColor = BorderSubtle
                        )
                    ) {
                        Text("ინფორმაცია", maxLines = 1, softWrap = false)
                    }

                    SegmentedButton(
                        selected = activeTab == VehicleDetailTab.HISTORY,
                        onClick = { activeTab = VehicleDetailTab.HISTORY },
                        shape = SegmentedButtonDefaults.itemShape(index = 1, count = 2),
                        modifier = Modifier
                            .height(48.dp)
                            .testTag("vehicle_tab_history"),
                        icon = {
                            Icon(
                                imageVector = Icons.Filled.History,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                        },
                        colors = SegmentedButtonDefaults.colors(
                            activeContainerColor = ElectricCyanContainer,
                            activeContentColor = ElectricCyan,
                            inactiveContainerColor = CardSurface,
                            inactiveContentColor = TextSecondary,
                            activeBorderColor = ElectricCyan,
                            inactiveBorderColor = BorderSubtle
                        )
                    ) {
                        Text("ისტორია (${vehicleScans.size})", maxLines = 1, softWrap = false)
                    }
                }
            }

            if (activeTab == VehicleDetailTab.INFO) {
                // Primary CTA: Select for Scanner
                item {
                    Button(
                        onClick = onSelectForScanner,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(50.dp)
                            .testTag("select_for_scanner_button"),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = ElectricCyan,
                            contentColor = ObsidianBackground
                        )
                    ) {
                        Icon(
                            imageVector = if (isActiveInScanner) Icons.Filled.CheckCircle else Icons.Filled.DocumentScanner,
                            contentDescription = null,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = if (isActiveInScanner) "არჩეულია — გადასვლა სკანერში" else "არჩევა სკანირებისთვის",
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                }

                // Toyota / Lexus Hybrid HV Battery Diagnostics Entry Point
                if (vehicle.isToyotaOrLexus()) {
                    item {
                        Button(
                            onClick = onOpenHybridBatteryTest,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(50.dp)
                                .testTag("garage_hybrid_battery_test_button"),
                            shape = RoundedCornerShape(12.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = BenignGreenContainer,
                                contentColor = BenignGreenText
                            ),
                            border = BorderStroke(1.dp, BenignGreenBorder)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.BatteryChargingFull,
                                contentDescription = "ჰიბრიდული ბატარეის ტესტი",
                                tint = BenignGreen,
                                modifier = Modifier.size(20.dp)
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = "ჰიბრიდული ბატარეის ტესტი",
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                softWrap = false
                            )
                        }
                    }
                }

                // Full Vehicle Specifications Card
                item {
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        colors = CardDefaults.cardColors(containerColor = CardSurface),
                        border = BorderStroke(1.dp, BorderSubtle)
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Text(
                                text = "სრული მახასიათებლები",
                                style = MaterialTheme.typography.titleSmall,
                                color = ElectricCyan,
                                fontWeight = FontWeight.Bold
                            )
                            TeslaCodeBadge(code = vehicle.vin)
                            HorizontalDivider(color = BorderSubtle)
                            SpecRow("ბრენდი", brand)
                            SpecRow("მოდელი", cleanModel)
                            SpecRow("გამოშვების წელი", vehicle.year)
                            SpecRow("კომპლექტაცია", vehicle.trim)
                            SpecRow("ამძრავი", vehicle.drivetrain)
                            if (vehicle.isTesla()) {
                                SpecRow("სითბური ტუმბო", vehicle.heatPump)
                                SpecRow("HV ბატარეა", vehicle.hvBatteryType)
                                SpecRow("12V / 16V აკუმულატორი", vehicle.lvBatteryType)
                            } else {
                                SpecRow("ძრავა / აგრეგატი", vehicle.hvBatteryType)
                                SpecRow("საწვავი / სისტემა", vehicle.heatPump)
                                SpecRow("ელექტრო არქიტექტურა", vehicle.lvBatteryType)
                            }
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

                // Edit & Delete Action Row
                item {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        OutlinedButton(
                            onClick = onEdit,
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp),
                            border = BorderStroke(1.dp, ElectricCyan.copy(alpha = 0.6f))
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Edit,
                                contentDescription = null,
                                tint = ElectricCyan,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(Modifier.width(6.dp))
                            Text("რედაქტირება", color = ElectricCyan, maxLines = 1, softWrap = false)
                        }
                        OutlinedButton(
                            onClick = onDelete,
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp),
                            border = BorderStroke(1.dp, CriticalRed.copy(alpha = 0.6f))
                        ) {
                            Icon(
                                imageVector = Icons.Filled.DeleteOutline,
                                contentDescription = null,
                                tint = CriticalRed,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(Modifier.width(6.dp))
                            Text("წაშლა", color = CriticalRed, maxLines = 1, softWrap = false)
                        }
                    }
                }
            } else {
                // Vehicle-specific History Tab
                if (vehicleScans.isEmpty()) {
                    item {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 40.dp, horizontal = 16.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.History,
                                contentDescription = "ისტორია ცარიელია",
                                tint = TextSecondary,
                                modifier = Modifier.size(44.dp)
                            )
                            Text(
                                text = "ამ ავტომობილის ისტორია ცარიელია",
                                style = MaterialTheme.typography.titleMedium,
                                color = TextPrimary
                            )
                            Text(
                                text = "აირჩიეთ ეს მანქანა სკანერში და გაუშვით პირველი დიაგნოსტიკა.",
                                style = MaterialTheme.typography.bodySmall,
                                color = TextSecondary
                            )
                            Spacer(Modifier.height(4.dp))
                            Button(
                                onClick = onSelectForScanner,
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = ElectricCyan,
                                    contentColor = ObsidianBackground
                                )
                            ) {
                                Text("სკანირების დაწყება")
                            }
                        }
                    }
                } else {
                    items(vehicleScans, key = { it.id }) { scan ->
                        CompactVehicleHistoryScanCard(
                            scan = scan,
                            onClick = { onOpenScan(scan.id) }
                        )
                    }
                }
            }

            item { Spacer(Modifier.height(20.dp)) }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CompactVehicleHistoryScanCard(
    scan: DiagnosticScanEntity,
    onClick: () -> Unit
) {
    val analysis = remember(scan.analysisJson) {
        runCatching { DiagnosticJsonCodec.decodeAnalysis(scan.analysisJson) }.getOrNull()
    }
    val photoCount = remember(scan.photoPathsJson) { scan.photoPaths().size }
    val followUpCount = remember(scan.followUpsJson) { scan.followUps().size }
    val mainCodes = remember(analysis, scan.manualCodes) {
        val primary = analysis?.rootCause?.primaryCodes.orEmpty()
        when {
            primary.isNotEmpty() -> primary.take(3)
            analysis?.detectedCodes?.isNotEmpty() == true -> analysis.detectedCodes.take(3)
            else -> scan.manualCodes.split(",", " ").map { it.trim() }.filter { it.isNotBlank() }.take(3)
        }
    }

    Card(
        onClick = onClick,
        modifier = Modifier
            .fillMaxWidth()
            .testTag("history_scan_card_${scan.id}"),
        colors = CardDefaults.cardColors(containerColor = CardSurface),
        border = BorderStroke(1.dp, BorderSubtle)
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            // Full date + time on its own row + Status pill (zero truncation!)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        imageVector = Icons.Filled.Schedule,
                        contentDescription = "თარიღი და დრო",
                        tint = TextSecondary,
                        modifier = Modifier.size(14.dp)
                    )
                    Text(
                        text = formatGeorgianDateTime(scan.timestamp),
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary,
                        maxLines = 1,
                        softWrap = false,
                        modifier = Modifier.testTag("history_scan_timestamp_${scan.id}")
                    )
                }
                Spacer(Modifier.width(8.dp))
                StatusPill(status = scan.scanStatus())
            }

            if (mainCodes.isNotEmpty()) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    mainCodes.forEach { code ->
                        TeslaCodeBadge(
                            code = code,
                            accentColor = CriticalRedText,
                            containerColor = CriticalRedContainer
                        )
                    }
                }
            }

            if (analysis != null) {
                FormattedMarkdownText(
                    text = analysis.rootCause.title.ifBlank { analysis.summary },
                    style = MaterialTheme.typography.titleSmall,
                    color = TextPrimary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }

            if (photoCount > 0 || followUpCount > 0) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (photoCount > 0) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Photo,
                                contentDescription = "ფოტოები",
                                tint = TextSecondary,
                                modifier = Modifier.size(15.dp)
                            )
                            Text(
                                text = "$photoCount ფოტო",
                                style = MaterialTheme.typography.labelSmall,
                                color = TextSecondary
                            )
                        }
                    }
                    if (followUpCount > 0) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Forum,
                                contentDescription = "კითხვები",
                                tint = ElectricCyan,
                                modifier = Modifier.size(15.dp)
                            )
                            Text(
                                text = "$followUpCount კითხვა",
                                style = MaterialTheme.typography.labelSmall,
                                color = ElectricCyan
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun GarageScanDetailSubscreen(
    scan: DiagnosticScanEntity,
    vehicle: VehicleEntity?,
    isAskingFollowUp: Boolean,
    speakingItemId: String?,
    isTtsLoading: Boolean,
    onBack: () -> Unit,
    onUpdateStatus: (ScanStatus) -> Unit,
    onIgnoreCode: (String) -> Unit,
    onAskFollowUp: (String) -> Unit,
    onSpeakText: (String, String) -> Unit,
    onStopSpeaking: () -> Unit,
    onVoiceError: (String) -> Unit,
    onDelete: () -> Unit,
    resolveVisualGuide: (List<String>) -> VisualGuideEntry? = { null }
) {
    Box(
        modifier = Modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 680.dp),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        IconButton(
                            onClick = onBack,
                            modifier = Modifier.testTag("history_detail_back_button")
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                contentDescription = "უკან დაბრუნება",
                                tint = ElectricCyan
                            )
                        }
                        Column {
                            Text(
                                text = vehicle?.customName ?: scan.vin,
                                style = MaterialTheme.typography.titleMedium,
                                color = TextPrimary,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = formatGeorgianDateTime(scan.timestamp),
                                style = MaterialTheme.typography.labelSmall,
                                color = TextSecondary
                            )
                        }
                    }
                    IconButton(
                        onClick = onDelete,
                        modifier = Modifier.testTag("delete_scan_detail_button")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.DeleteOutline,
                            contentDescription = "სკანირების წაშლა",
                            tint = CriticalRed
                        )
                    }
                }
            }

            if (scan.manualCodes.isNotBlank() || scan.userNotes.isNotBlank()) {
                item {
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        colors = CardDefaults.cardColors(containerColor = CardSurface),
                        border = BorderStroke(1.dp, BorderSubtle)
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            if (scan.manualCodes.isNotBlank()) {
                                Text(
                                    text = "შეყვანილი კოდები: ${scan.manualCodes}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = ElectricCyan
                                )
                            }
                            if (scan.userNotes.isNotBlank()) {
                                Text(
                                    text = "შენიშვნა: ${scan.userNotes}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = TextSecondary
                                )
                            }
                        }
                    }
                }
            }

            item {
                DiagnosticResultView(
                    scan = scan,
                    ignoredCodes = vehicle?.ignoredCodes().orEmpty(),
                    isAskingFollowUp = isAskingFollowUp,
                    speakingItemId = speakingItemId,
                    isTtsLoading = isTtsLoading,
                    onUpdateStatus = onUpdateStatus,
                    onIgnoreCode = onIgnoreCode,
                    onAskFollowUp = onAskFollowUp,
                    onSpeakText = onSpeakText,
                    onStopSpeaking = onStopSpeaking,
                    onVoiceError = onVoiceError,
                    resolveVisualGuide = resolveVisualGuide
                )
            }

            item { Spacer(Modifier.height(24.dp)) }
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
