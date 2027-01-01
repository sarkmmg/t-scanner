package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AddCircleOutline
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DirectionsCar
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.QrCodeScanner
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuAnchorType
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.local.VehicleEntity
import com.example.data.util.TeslaVinDecoder
import com.example.ui.theme.BorderSubtle
import com.example.ui.theme.CardSurface
import com.example.ui.theme.CriticalRedBorder
import com.example.ui.theme.CriticalRedContainer
import com.example.ui.theme.CriticalRedText
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.ElectricCyanContainer
import com.example.ui.theme.ElevatedSurface
import com.example.ui.theme.ObsidianBackground
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.WarningAmber
import com.example.ui.theme.WarningAmberBorder
import com.example.ui.theme.WarningAmberContainer
import com.example.ui.theme.WarningAmberText

private enum class VehicleSelectorMode(
    val shortLabel: String,
    val icon: ImageVector
) {
    GARAGE("გარაჟი", Icons.Filled.DirectionsCar),
    VIN("VIN-ით", Icons.Filled.QrCodeScanner),
    ONE_TIME("ერთჯერადი", Icons.Filled.Bolt)
}

@Composable
fun ScannerVehicleSelectorBar(
    activeVehicle: VehicleEntity?,
    isOneTimeSession: Boolean,
    onOpenSelector: () -> Unit,
    onClearSession: () -> Unit,
    modifier: Modifier = Modifier
) {
    val borderColor = when {
        activeVehicle == null -> ElectricCyan.copy(alpha = 0.55f)
        isOneTimeSession -> WarningAmberBorder
        else -> ElectricCyan.copy(alpha = 0.45f)
    }

    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        color = CardSurface,
        border = BorderStroke(1.dp, borderColor)
    ) {
        if (activeVehicle == null) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 52.dp)
                    .clickable(onClick = onOpenSelector)
                    .padding(horizontal = 12.dp, vertical = 10.dp)
                    .testTag("vehicle_selector_empty_bar"),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(34.dp)
                        .clip(CircleShape)
                        .background(ElectricCyanContainer),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Filled.DirectionsCar,
                        contentDescription = "მანქანის არჩევა",
                        tint = ElectricCyan,
                        modifier = Modifier.size(19.dp)
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "მანქანის არჩევა / დამატება",
                        style = MaterialTheme.typography.titleSmall,
                        color = TextPrimary,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "გარაჟი • VIN სკანირება • ერთჯერადი სესია",
                        style = MaterialTheme.typography.labelSmall,
                        color = TextSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Icon(
                    imageVector = Icons.Filled.AddCircleOutline,
                    contentDescription = "მანქანის არჩევის გახსნა",
                    tint = ElectricCyan,
                    modifier = Modifier.size(22.dp)
                )
            }
        } else {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 10.dp, vertical = 6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag(
                            if (isOneTimeSession) "vehicle_selector_onetime_bar"
                            else "vehicle_selector_active_bar"
                        ),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(10.dp))
                            .clickable(onClick = onOpenSelector)
                            .padding(horizontal = 4.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(32.dp)
                                .clip(CircleShape)
                                .background(
                                    if (isOneTimeSession) WarningAmberContainer else ElectricCyanContainer
                                ),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = if (isOneTimeSession) Icons.Filled.Bolt else Icons.Filled.DirectionsCar,
                                contentDescription = "აქტიური მანქანა",
                                tint = if (isOneTimeSession) WarningAmber else ElectricCyan,
                                modifier = Modifier.size(18.dp)
                            )
                        }

                        Column(modifier = Modifier.weight(1f)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Text(
                                    text = activeVehicle.customName,
                                    style = MaterialTheme.typography.titleSmall,
                                    color = TextPrimary,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f, fill = false)
                                )
                                if (isOneTimeSession) {
                                    Surface(
                                        shape = RoundedCornerShape(6.dp),
                                        color = WarningAmberContainer,
                                        border = BorderStroke(1.dp, WarningAmberBorder)
                                    ) {
                                        Text(
                                            text = "ერთჯერადი",
                                            style = MaterialTheme.typography.labelSmall,
                                            fontSize = 10.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = WarningAmberText,
                                            maxLines = 1,
                                            softWrap = false,
                                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                        )
                                    }
                                }
                            }
                            Text(
                                text = if (isOneTimeSession) {
                                    "${activeVehicle.resolvedBrand()} • გარაჟში არ ინახება"
                                } else {
                                    val brand = activeVehicle.resolvedBrand()
                                    val cleanModel = activeVehicle.displayModelWithoutBrand()
                                    "$brand $cleanModel ${activeVehicle.year} • ${activeVehicle.vin.takeLast(6)}"
                                },
                                style = MaterialTheme.typography.labelSmall,
                                color = TextSecondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }

                        Icon(
                            imageVector = Icons.Filled.KeyboardArrowDown,
                            contentDescription = "მანქანის შეცვლა",
                            tint = TextSecondary,
                            modifier = Modifier.size(18.dp)
                        )
                    }

                    IconButton(
                        onClick = onOpenSelector,
                        modifier = Modifier.testTag("switch_vehicle_button")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.SwapHoriz,
                            contentDescription = "მანქანის შეცვლა ან დამატება",
                            tint = ElectricCyan,
                            modifier = Modifier.size(20.dp)
                        )
                    }

                    if (!isOneTimeSession) {
                        IconButton(
                            onClick = onClearSession,
                            modifier = Modifier.testTag("clear_vehicle_session_button")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Close,
                                contentDescription = "მანქანის გასუფთავება",
                                tint = TextSecondary,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }

                if (isOneTimeSession) {
                    OutlinedButton(
                        onClick = onClearSession,
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 42.dp)
                            .testTag("close_onetime_session_button"),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                        border = BorderStroke(1.dp, WarningAmberBorder),
                        colors = ButtonDefaults.outlinedButtonColors(
                            containerColor = WarningAmberContainer.copy(alpha = 0.35f),
                            contentColor = WarningAmberText
                        )
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Close,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = "სესიის დახურვა / გასუფთავება",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            softWrap = false,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun VehicleSelectorBottomSheet(
    vehicles: List<VehicleEntity>,
    activeVehicle: VehicleEntity?,
    isOneTimeSession: Boolean,
    onSelectGarageVehicle: (Long) -> Unit,
    onQuickAddVehicleByVin: (rawVin: String, customName: String, onComplete: (Boolean, String?) -> Unit) -> Unit,
    onStartOneTimeSession: (brand: String, model: String, year: String) -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var selectedMode by remember {
        mutableStateOf(
            when {
                isOneTimeSession -> VehicleSelectorMode.ONE_TIME
                vehicles.isNotEmpty() -> VehicleSelectorMode.GARAGE
                else -> VehicleSelectorMode.VIN
            }
        )
    }

    // Mode 2 (VIN) local state
    var vinInput by remember { mutableStateOf("") }
    var vinCustomName by remember { mutableStateOf("") }
    var isSavingVin by remember { mutableStateOf(false) }
    var vinError by remember { mutableStateOf<String?>(null) }
    var showVinCameraScanner by remember { mutableStateOf(false) }

    // Mode 3 (One-Time Multi-Brand) local state
    var selectedBrand by remember {
        mutableStateOf(
            if (isOneTimeSession && activeVehicle != null) {
                activeVehicle.resolvedBrand()
            } else {
                ""
            }
        )
    }
    var selectedModel by remember {
        mutableStateOf(
            if (isOneTimeSession && activeVehicle != null) {
                activeVehicle.displayModelWithoutBrand()
            } else {
                ""
            }
        )
    }
    var selectedYear by remember {
        mutableStateOf(
            if (isOneTimeSession && activeVehicle != null) activeVehicle.year else ""
        )
    }
    var brandDropdownExpanded by remember { mutableStateOf(false) }
    var modelDropdownExpanded by remember { mutableStateOf(false) }
    var yearDropdownExpanded by remember { mutableStateOf(false) }

    fun submitVin(rawVin: String) {
        val clean = TeslaVinDecoder.normalizeVin(rawVin)
        vinInput = clean
        if (!TeslaVinDecoder.isValidVinFormat(clean)) {
            vinError = "შეიყვანეთ სწორი 17-სიმბოლოიანი VIN კოდი (I, O, Q ასოების გარეშე)."
            return
        }
        isSavingVin = true
        vinError = null
        onQuickAddVehicleByVin(clean, vinCustomName.trim()) { success, err ->
            isSavingVin = false
            if (success) {
                onDismiss()
            } else {
                vinError = err ?: "VIN-ის გაშიფვრა ვერ მოხერხდა."
            }
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = CardSurface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Text(
                text = "მანქანის არჩევა / დამატება",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = TextPrimary
            )

            // 3-Mode Selector Bar
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(12.dp),
                color = ElevatedSurface,
                border = BorderStroke(1.dp, BorderSubtle)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(4.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    VehicleSelectorMode.entries.forEach { mode ->
                        val active = mode == selectedMode
                        val activeTint = if (mode == VehicleSelectorMode.ONE_TIME) WarningAmber else ElectricCyan
                        val activeBg = if (mode == VehicleSelectorMode.ONE_TIME) {
                            WarningAmberContainer
                        } else {
                            ElectricCyanContainer
                        }
                        Surface(
                            onClick = { selectedMode = mode },
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("selector_mode_${mode.name.lowercase()}"),
                            shape = RoundedCornerShape(9.dp),
                            color = if (active) activeBg else Color.Transparent,
                            border = if (active) BorderStroke(1.dp, activeTint.copy(alpha = 0.6f)) else null
                        ) {
                            Column(
                                modifier = Modifier.padding(horizontal = 4.dp, vertical = 6.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(2.dp, Alignment.CenterVertically)
                            ) {
                                Icon(
                                    imageVector = mode.icon,
                                    contentDescription = mode.shortLabel,
                                    tint = if (active) activeTint else TextSecondary,
                                    modifier = Modifier.size(18.dp)
                                )
                                Text(
                                    text = mode.shortLabel,
                                    fontSize = 11.sp,
                                    fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
                                    color = if (active) activeTint else TextSecondary,
                                    maxLines = 1,
                                    softWrap = false
                                )
                            }
                        }
                    }
                }
            }

            HorizontalDivider(color = BorderSubtle)

            when (selectedMode) {
                VehicleSelectorMode.GARAGE -> {
                    if (vehicles.isEmpty()) {
                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(12.dp),
                            color = ElevatedSurface,
                            border = BorderStroke(1.dp, BorderSubtle)
                        ) {
                            Column(
                                modifier = Modifier.padding(16.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                Text(
                                    text = "გარაჟი ჯერ ცარიელია",
                                    style = MaterialTheme.typography.titleSmall,
                                    color = TextPrimary,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Text(
                                    text = "დაამატეთ ავტომობილი VIN კოდით გარაჟში, ან გახსენით ერთჯერადი სესია ბრენდით, მოდელით და წლით.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = TextSecondary
                                )
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Button(
                                        onClick = { selectedMode = VehicleSelectorMode.VIN },
                                        modifier = Modifier.weight(1f),
                                        colors = ButtonDefaults.buttonColors(
                                            containerColor = ElectricCyan,
                                            contentColor = ObsidianBackground
                                        )
                                    ) {
                                        Text("VIN-ით", maxLines = 1, softWrap = false)
                                    }
                                    OutlinedButton(
                                        onClick = { selectedMode = VehicleSelectorMode.ONE_TIME },
                                        modifier = Modifier.weight(1f),
                                        border = BorderStroke(1.dp, WarningAmberBorder)
                                    ) {
                                        Text("ერთჯერადი", color = WarningAmberText, maxLines = 1, softWrap = false)
                                    }
                                }
                            }
                        }
                    } else {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text(
                                text = "აირჩიეთ შენახული მანქანა გარაჟიდან:",
                                style = MaterialTheme.typography.bodySmall,
                                color = TextSecondary
                            )
                            vehicles.forEach { vehicle ->
                                val isSelected = !isOneTimeSession && vehicle.id == activeVehicle?.id
                                val brand = vehicle.resolvedBrand()
                                val cleanModel = vehicle.displayModelWithoutBrand()
                                Surface(
                                    onClick = {
                                        onSelectGarageVehicle(vehicle.id)
                                        onDismiss()
                                    },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("selector_garage_vehicle_${vehicle.id}"),
                                    shape = RoundedCornerShape(12.dp),
                                    color = if (isSelected) ElectricCyanContainer else ElevatedSurface,
                                    border = BorderStroke(
                                        width = if (isSelected) 1.5.dp else 1.dp,
                                        color = if (isSelected) ElectricCyan else BorderSubtle
                                    )
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(12.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                                    ) {
                                        Column(
                                            modifier = Modifier.weight(1f),
                                            verticalArrangement = Arrangement.spacedBy(4.dp)
                                        ) {
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                                            ) {
                                                Surface(
                                                    shape = RoundedCornerShape(6.dp),
                                                    color = if (isSelected) ObsidianBackground.copy(alpha = 0.5f) else ElectricCyanContainer
                                                ) {
                                                    Text(
                                                        text = brand,
                                                        style = MaterialTheme.typography.labelSmall,
                                                        fontSize = 10.sp,
                                                        fontWeight = FontWeight.Bold,
                                                        color = ElectricCyan,
                                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                                    )
                                                }
                                                Text(
                                                    text = vehicle.customName,
                                                    style = MaterialTheme.typography.titleSmall,
                                                    color = if (isSelected) ElectricCyan else TextPrimary,
                                                    fontWeight = FontWeight.Bold,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                            }
                                            Text(
                                                text = "$cleanModel ${vehicle.year} • VIN ...${vehicle.vin.takeLast(6)}",
                                                style = MaterialTheme.typography.bodySmall,
                                                color = TextSecondary,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                        if (isSelected) {
                                            Icon(
                                                imageVector = Icons.Filled.CheckCircle,
                                                contentDescription = "არჩეულია",
                                                tint = ElectricCyan,
                                                modifier = Modifier.size(22.dp)
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                VehicleSelectorMode.VIN -> {
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Text(
                            text = "შეიყვანეთ ან კამერით დაასკანერეთ ნებისმიერი ბრენდის VIN კოდი — პროფილი ავტომატურად გაიშიფრება და მუდმივად შეინახება გარაჟში.",
                            style = MaterialTheme.typography.bodySmall,
                            color = TextSecondary
                        )

                        OutlinedTextField(
                            value = vinInput,
                            onValueChange = { raw ->
                                vinInput = TeslaVinDecoder.normalizeVin(raw)
                                vinError = null
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("selector_vin_input"),
                            label = { Text("VIN კოდი (17 სიმბოლო)") },
                            placeholder = { Text("მაგ. WBA..., WDD..., 5YJ...") },
                            supportingText = { Text("${vinInput.length} / 17 სიმბოლო") },
                            singleLine = true,
                            enabled = !isSavingVin,
                            trailingIcon = {
                                IconButton(
                                    onClick = { showVinCameraScanner = true },
                                    enabled = !isSavingVin,
                                    modifier = Modifier.testTag("selector_vin_camera_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.QrCodeScanner,
                                        contentDescription = "VIN კოდის კამერით სკანირება",
                                        tint = ElectricCyan
                                    )
                                }
                            }
                        )

                        val localPreview = remember(vinInput) {
                            if (TeslaVinDecoder.isValidVinFormat(vinInput)) {
                                TeslaVinDecoder.decodeLocally(vinInput)
                            } else {
                                null
                            }
                        }

                        if (localPreview != null) {
                            Surface(
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(10.dp),
                                color = ElectricCyanContainer.copy(alpha = 0.5f),
                                border = BorderStroke(1.dp, ElectricCyan.copy(alpha = 0.5f))
                            ) {
                                Column(
                                    modifier = Modifier.padding(10.dp),
                                    verticalArrangement = Arrangement.spacedBy(2.dp)
                                ) {
                                    Text(
                                        text = "${localPreview.brand.ifBlank { "ავტომობილი" }} • ${localPreview.model} ${localPreview.year}".trim(),
                                        style = MaterialTheme.typography.titleSmall,
                                        color = ElectricCyan,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Text(
                                        text = "${localPreview.trim} • ${localPreview.lvBatteryType}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = TextPrimary
                                    )
                                }
                            }
                        }

                        OutlinedTextField(
                            value = vinCustomName,
                            onValueChange = { vinCustomName = it },
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("selector_vin_custom_name"),
                            label = { Text("სახელი გარაჟში (არასავალდებულო)") },
                            placeholder = { Text("მაგ. ჩემი BMW X5 ან Model Y") },
                            singleLine = true,
                            enabled = !isSavingVin
                        )

                        if (vinError != null) {
                            Surface(
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(10.dp),
                                color = CriticalRedContainer,
                                border = BorderStroke(1.dp, CriticalRedBorder)
                            ) {
                                Text(
                                    text = vinError.orEmpty(),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = CriticalRedText,
                                    modifier = Modifier.padding(10.dp)
                                )
                            }
                        }

                        Button(
                            onClick = { submitVin(vinInput) },
                            enabled = !isSavingVin && vinInput.length == 17,
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .testTag("selector_vin_save_button"),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = ElectricCyan,
                                contentColor = ObsidianBackground
                            )
                        ) {
                            if (isSavingVin) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(18.dp),
                                    strokeWidth = 2.dp,
                                    color = ObsidianBackground
                                )
                                Spacer(Modifier.width(8.dp))
                                Text("იშიფრება და ინახება...", maxLines = 1, softWrap = false)
                            } else {
                                Text(
                                    text = "გაშიფვრა და გარაჟში შენახვა",
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    softWrap = false
                                )
                            }
                        }
                    }
                }

                VehicleSelectorMode.ONE_TIME -> {
                    val suggestedModels = remember(selectedBrand) {
                        com.example.data.model.VehicleBrandCatalog.popularModelsForBrand(selectedBrand)
                    }
                    val availableYears = remember(selectedBrand, selectedModel) {
                        com.example.data.model.VehicleBrandCatalog.availableYearsForBrandAndModel(
                            selectedBrand,
                            selectedModel
                        )
                    }

                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(10.dp),
                            color = WarningAmberContainer.copy(alpha = 0.45f),
                            border = BorderStroke(1.dp, WarningAmberBorder)
                        ) {
                            Text(
                                text = "ერთჯერადი მანქანა გარაჟში არ ინახება. სესიის დახურვისას ან სხვა მანქანაზე გადასვლისას დროებითი მონაცემები ავტომატურად გასუფთავდება.",
                                style = MaterialTheme.typography.bodySmall,
                                color = WarningAmberText,
                                modifier = Modifier.padding(10.dp)
                            )
                        }

                        // 1. Brand Dropdown (Popular: Tesla, BMW, Mercedes-Benz highlighted at top)
                        ExposedDropdownMenuBox(
                            expanded = brandDropdownExpanded,
                            onExpandedChange = { brandDropdownExpanded = !brandDropdownExpanded },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            OutlinedTextField(
                                value = selectedBrand,
                                onValueChange = {},
                                readOnly = true,
                                label = { Text("ბრენდი *") },
                                placeholder = { Text("აირჩიეთ ბრენდი (Tesla, BMW, Mercedes-Benz...)") },
                                trailingIcon = {
                                    ExposedDropdownMenuDefaults.TrailingIcon(expanded = brandDropdownExpanded)
                                },
                                modifier = Modifier
                                    .menuAnchor(ExposedDropdownMenuAnchorType.PrimaryNotEditable)
                                    .fillMaxWidth()
                                    .testTag("onetime_brand_dropdown"),
                                singleLine = true
                            )
                            ExposedDropdownMenu(
                                expanded = brandDropdownExpanded,
                                onDismissRequest = { brandDropdownExpanded = false },
                                containerColor = ElevatedSurface
                            ) {
                                com.example.data.model.VehicleBrandCatalog.POPULAR_BRANDS.forEach { option ->
                                    DropdownMenuItem(
                                        text = {
                                            Text(
                                                text = option.name,
                                                color = ElectricCyan,
                                                fontWeight = FontWeight.Bold
                                            )
                                        },
                                        onClick = {
                                            if (selectedBrand != option.name) {
                                                selectedBrand = option.name
                                                selectedModel = ""
                                                selectedYear = ""
                                            }
                                            brandDropdownExpanded = false
                                        },
                                        modifier = Modifier.testTag("onetime_brand_option_${option.slug}")
                                    )
                                }
                                HorizontalDivider(color = BorderSubtle)
                                com.example.data.model.VehicleBrandCatalog.OTHER_BRANDS.forEach { option ->
                                    DropdownMenuItem(
                                        text = { Text(option.name, color = TextPrimary) },
                                        onClick = {
                                            if (selectedBrand != option.name) {
                                                selectedBrand = option.name
                                                selectedModel = ""
                                                selectedYear = ""
                                            }
                                            brandDropdownExpanded = false
                                        },
                                        modifier = Modifier.testTag("onetime_brand_option_${option.slug}")
                                    )
                                }
                            }
                        }

                        // 2. Model Selector (dropdown suggestions + editable custom model text)
                        ExposedDropdownMenuBox(
                            expanded = modelDropdownExpanded,
                            onExpandedChange = { modelDropdownExpanded = !modelDropdownExpanded },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            OutlinedTextField(
                                value = selectedModel,
                                onValueChange = { selectedModel = it },
                                label = { Text("მოდელი *") },
                                placeholder = {
                                    Text(
                                        if (selectedBrand.isBlank()) "აირჩიეთ ან ჩაწერეთ მოდელი"
                                        else "მაგ. ${suggestedModels.firstOrNull().orEmpty()}"
                                    )
                                },
                                trailingIcon = {
                                    ExposedDropdownMenuDefaults.TrailingIcon(expanded = modelDropdownExpanded)
                                },
                                modifier = Modifier
                                    .menuAnchor(ExposedDropdownMenuAnchorType.PrimaryEditable)
                                    .fillMaxWidth()
                                    .testTag("onetime_model_dropdown"),
                                singleLine = true
                            )
                            if (suggestedModels.isNotEmpty()) {
                                ExposedDropdownMenu(
                                    expanded = modelDropdownExpanded,
                                    onDismissRequest = { modelDropdownExpanded = false },
                                    containerColor = ElevatedSurface
                                ) {
                                    suggestedModels.forEach { modelOption ->
                                        DropdownMenuItem(
                                            text = { Text(modelOption, color = TextPrimary) },
                                            onClick = {
                                                selectedModel = modelOption
                                                val validYears = com.example.data.model.VehicleBrandCatalog
                                                    .availableYearsForBrandAndModel(selectedBrand, modelOption)
                                                if (selectedYear !in validYears) {
                                                    selectedYear = ""
                                                }
                                                modelDropdownExpanded = false
                                            },
                                            modifier = Modifier.testTag("onetime_model_option_$modelOption")
                                        )
                                    }
                                }
                            }
                        }

                        // 3. Year Dropdown (Required)
                        ExposedDropdownMenuBox(
                            expanded = yearDropdownExpanded,
                            onExpandedChange = { yearDropdownExpanded = !yearDropdownExpanded },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            OutlinedTextField(
                                value = selectedYear,
                                onValueChange = {},
                                readOnly = true,
                                label = { Text("გამოშვების წელი *") },
                                placeholder = { Text("აირჩიეთ წელი") },
                                trailingIcon = {
                                    ExposedDropdownMenuDefaults.TrailingIcon(expanded = yearDropdownExpanded)
                                },
                                modifier = Modifier
                                    .menuAnchor(ExposedDropdownMenuAnchorType.PrimaryNotEditable)
                                    .fillMaxWidth()
                                    .testTag("onetime_year_dropdown"),
                                singleLine = true
                            )
                            ExposedDropdownMenu(
                                expanded = yearDropdownExpanded,
                                onDismissRequest = { yearDropdownExpanded = false },
                                containerColor = ElevatedSurface
                            ) {
                                availableYears.forEach { yearOption ->
                                    DropdownMenuItem(
                                        text = { Text(yearOption, color = TextPrimary) },
                                        onClick = {
                                            selectedYear = yearOption
                                            yearDropdownExpanded = false
                                        },
                                        modifier = Modifier.testTag("onetime_year_option_$yearOption")
                                    )
                                }
                            }
                        }

                        val canStartOneTime = selectedBrand.isNotBlank() &&
                            selectedModel.isNotBlank() &&
                            selectedYear.isNotBlank()

                        if (canStartOneTime) {
                            val previewVehicle = remember(selectedBrand, selectedModel, selectedYear) {
                                TeslaVinDecoder.createOneTimeVehicle(selectedBrand, selectedModel, selectedYear)
                            }
                            Surface(
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(10.dp),
                                color = ElevatedSurface,
                                border = BorderStroke(1.dp, BorderSubtle)
                            ) {
                                Column(
                                    modifier = Modifier.padding(10.dp),
                                    verticalArrangement = Arrangement.spacedBy(2.dp)
                                ) {
                                    Text(
                                        text = "${previewVehicle.resolvedBrand()} ${previewVehicle.displayModelWithoutBrand()} ${previewVehicle.year}",
                                        style = MaterialTheme.typography.titleSmall,
                                        color = WarningAmberText,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Text(
                                        text = "${previewVehicle.lvBatteryType} • ${previewVehicle.heatPump}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = TextSecondary
                                    )
                                }
                            }
                        } else {
                            Text(
                                text = "VIN-ის გარეშე დიაგნოსტიკისთვის ბრენდის, მოდელის და წლის არჩევა სავალდებულოა.",
                                style = MaterialTheme.typography.labelSmall,
                                color = TextSecondary
                            )
                        }

                        Button(
                            onClick = {
                                onStartOneTimeSession(selectedBrand, selectedModel.trim(), selectedYear)
                                onDismiss()
                            },
                            enabled = canStartOneTime,
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .testTag("start_onetime_session_button"),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = WarningAmber,
                                contentColor = ObsidianBackground
                            )
                        ) {
                            Icon(Icons.Filled.Bolt, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text = "ერთჯერადი სესიის დაწყება",
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                softWrap = false
                            )
                        }
                    }
                }
            }
        }
    }

    if (showVinCameraScanner) {
        VinCameraScannerDialog(
            onVinDetected = { scannedVin ->
                showVinCameraScanner = false
                submitVin(scannedVin)
            },
            onDismiss = { showVinCameraScanner = false }
        )
    }
}
