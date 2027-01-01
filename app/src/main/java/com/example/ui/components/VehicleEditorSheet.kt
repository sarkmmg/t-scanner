package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.material.icons.filled.QrCodeScanner
import androidx.compose.material.icons.filled.Search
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
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.model.DecodedVehicleDraft
import com.example.data.model.VehicleBrandCatalog
import com.example.data.util.TeslaVinDecoder
import com.example.ui.VehicleEditorState
import com.example.ui.theme.BorderSubtle
import com.example.ui.theme.CriticalRedBorder
import com.example.ui.theme.CriticalRedContainer
import com.example.ui.theme.CriticalRedText
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.ElectricCyanContainer
import com.example.ui.theme.ElevatedSurface
import com.example.ui.theme.ObsidianBackground
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun VehicleEditorSheetContent(
    state: VehicleEditorState,
    onUpdateDraft: ((DecodedVehicleDraft) -> DecodedVehicleDraft) -> Unit,
    onOpenVinCamera: () -> Unit,
    onDecodeVin: () -> Unit,
    onSave: () -> Unit,
    onCancel: () -> Unit
) {
    val draft = state.draft
    val resolvedBrand = remember(draft.brand, draft.model, draft.vin) {
        if (draft.brand.isNotBlank()) draft.brand
        else VehicleBrandCatalog.inferBrand(draft.brand, draft.model, draft.vin)
    }
    val isTesla = resolvedBrand.equals(VehicleBrandCatalog.BRAND_TESLA, ignoreCase = true)
    var brandDropdownExpanded by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text(
            text = if (state.editingVehicleId > 0L) "ავტომობილის რედაქტირება" else "ახალი ავტომობილის დამატება",
            style = MaterialTheme.typography.titleLarge,
            color = TextPrimary
        )

        OutlinedTextField(
            value = draft.vin,
            onValueChange = { raw ->
                val normalized = TeslaVinDecoder.normalizeVin(raw)
                val detectedBrand = VehicleBrandCatalog.detectBrandFromVin(normalized)
                onUpdateDraft {
                    it.copy(
                        vin = normalized,
                        brand = detectedBrand ?: it.brand
                    )
                }
            },
            modifier = Modifier
                .fillMaxWidth()
                .testTag("vin_input"),
            label = { Text("VIN კოდი (17 სიმბოლო)") },
            placeholder = { Text("მაგ. WBA..., WDD..., 5YJ...") },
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

        // Multi-Brand Selector Dropdown (Tesla, BMW, Mercedes-Benz highlighted at top)
        ExposedDropdownMenuBox(
            expanded = brandDropdownExpanded,
            onExpandedChange = { brandDropdownExpanded = !brandDropdownExpanded },
            modifier = Modifier.fillMaxWidth()
        ) {
            OutlinedTextField(
                value = draft.brand.ifBlank { resolvedBrand },
                onValueChange = {},
                readOnly = true,
                label = { Text("ბრენდი") },
                trailingIcon = {
                    ExposedDropdownMenuDefaults.TrailingIcon(expanded = brandDropdownExpanded)
                },
                modifier = Modifier
                    .menuAnchor(ExposedDropdownMenuAnchorType.PrimaryNotEditable)
                    .fillMaxWidth()
                    .testTag("vehicle_brand_dropdown"),
                singleLine = true
            )
            ExposedDropdownMenu(
                expanded = brandDropdownExpanded,
                onDismissRequest = { brandDropdownExpanded = false },
                containerColor = ElevatedSurface
            ) {
                VehicleBrandCatalog.POPULAR_BRANDS.forEach { option ->
                    DropdownMenuItem(
                        text = {
                            Text(
                                text = option.name,
                                color = ElectricCyan,
                                fontWeight = FontWeight.SemiBold
                            )
                        },
                        onClick = {
                            onUpdateDraft { it.copy(brand = option.name) }
                            brandDropdownExpanded = false
                        }
                    )
                }
                HorizontalDivider(color = BorderSubtle)
                VehicleBrandCatalog.OTHER_BRANDS.forEach { option ->
                    DropdownMenuItem(
                        text = { Text(option.name, color = TextPrimary) },
                        onClick = {
                            onUpdateDraft { it.copy(brand = option.name) }
                            brandDropdownExpanded = false
                        }
                    )
                }
            }
        }

        OutlinedTextField(
            value = draft.customName,
            onValueChange = { v -> onUpdateDraft { it.copy(customName = v) } },
            modifier = Modifier
                .fillMaxWidth()
                .testTag("vehicle_custom_name_input"),
            label = { Text("მორგებული სახელი") },
            placeholder = { Text("მაგ. ჩემი BMW X5 ან Model Y") },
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
            label = { Text(if (isTesla) "სითბური ტუმბო (Heat Pump)" else "საწვავი / თერმული სისტემა") },
            singleLine = true
        )

        OutlinedTextField(
            value = draft.hvBatteryType,
            onValueChange = { v -> onUpdateDraft { it.copy(hvBatteryType = v) } },
            modifier = Modifier.fillMaxWidth(),
            label = { Text(if (isTesla) "მთავარი HV ბატარეა" else "ძრავა / აგრეგატი") },
            singleLine = true
        )

        OutlinedTextField(
            value = draft.lvBatteryType,
            onValueChange = { v -> onUpdateDraft { it.copy(lvBatteryType = v) } },
            modifier = Modifier.fillMaxWidth(),
            label = { Text(if (isTesla) "12V / 16V აკუმულატორი" else "ელექტრო სისტემა (12V / 48V)") },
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
