package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Air
import androidx.compose.material.icons.filled.BatteryChargingFull
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.DeviceThermostat
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.local.AppSettings
import com.example.data.local.VehicleEntity
import com.example.data.obd.BatteryHealthGrade
import com.example.data.obd.HybridBatterySnapshot
import com.example.data.obd.HybridBlockReading
import com.example.data.obd.ObdConnectionState
import com.example.data.obd.PairedBluetoothDevice
import com.example.data.obd.TempHealthGrade
import com.example.data.obd.ToyotaHybridGeneration
import com.example.ui.HybridBatteryTestUiState
import com.example.ui.components.ScannerObdStatusBar
import com.example.ui.theme.BenignGreen
import com.example.ui.theme.BenignGreenBorder
import com.example.ui.theme.BenignGreenContainer
import com.example.ui.theme.BenignGreenText
import com.example.ui.theme.BorderSubtle
import com.example.ui.theme.CardSurface
import com.example.ui.theme.CriticalRed
import com.example.ui.theme.CriticalRedBorder
import com.example.ui.theme.CriticalRedContainer
import com.example.ui.theme.CriticalRedText
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.ElectricCyanContainer
import com.example.ui.theme.ElevatedSurface
import com.example.ui.theme.MonoFontFamily
import com.example.ui.theme.ObsidianBackground
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.WarningAmber
import com.example.ui.theme.WarningAmberBorder
import com.example.ui.theme.WarningAmberContainer
import com.example.ui.theme.WarningAmberText
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt

@Composable
fun HybridBatteryTestScreen(
    vehicle: VehicleEntity,
    state: HybridBatteryTestUiState,
    settings: AppSettings,
    obdState: ObdConnectionState,
    pairedBluetoothDevices: List<PairedBluetoothDevice>,
    onBack: () -> Unit,
    onSelectGeneration: (ToyotaHybridGeneration) -> Unit,
    onStartPolling: () -> Unit,
    onStopPolling: () -> Unit,
    onSetFanOverride: (Int) -> Unit,
    onSaveSnapshot: () -> Unit,
    onRefreshBluetoothDevices: () -> Unit,
    onConnectObdDevice: (PairedBluetoothDevice) -> Unit,
    onConnectSavedObdAdapter: () -> Unit,
    onDisconnectObdAdapter: () -> Unit,
    onPermissionMessage: (String) -> Unit
) {
    BackHandler(onBack = onBack)

    val snapshot = state.latestSnapshot
    var selectedBlockNumber by remember(state.generation) { mutableStateOf<Int?>(null) }

    val selectedBlock = remember(snapshot, selectedBlockNumber) {
        snapshot?.blocks?.firstOrNull { it.blockNumber == selectedBlockNumber }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(ObsidianBackground)
            .testTag("hybrid_battery_test_screen")
    ) {
        // Scrollable content area
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
            contentAlignment = Alignment.TopCenter
        ) {
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .widthIn(max = 680.dp),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                // Header Row
                item {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        IconButton(
                            onClick = onBack,
                            modifier = Modifier.testTag("hybrid_test_back_button")
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                contentDescription = "უკან დაბრუნება",
                                tint = ElectricCyan
                            )
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "ჰიბრიდული ბატარეის ტესტი",
                                style = MaterialTheme.typography.titleMedium,
                                color = TextPrimary,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "${vehicle.resolvedBrand()} ${vehicle.displayModelWithoutBrand()} ${vehicle.year}".trim(),
                                style = MaterialTheme.typography.labelMedium,
                                color = ElectricCyan,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        if (state.isPolling) {
                            Surface(
                                shape = RoundedCornerShape(999.dp),
                                color = BenignGreenContainer,
                                border = BorderStroke(1.dp, BenignGreenBorder)
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(8.dp)
                                            .clip(CircleShape)
                                            .background(BenignGreen)
                                    )
                                    Text(
                                        text = if (state.isInitializing) "INIT" else "LIVE #${state.pollCount}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = BenignGreenText,
                                        fontWeight = FontWeight.Bold,
                                        fontFamily = MonoFontFamily,
                                        maxLines = 1,
                                        softWrap = false
                                    )
                                }
                            }
                        }
                    }
                }

                // Compact OBD2 Bluetooth Status & Picker Bar (no Mode 03/04 clutter)
                item {
                    ScannerObdStatusBar(
                        settings = settings,
                        obdState = obdState,
                        pairedDevices = pairedBluetoothDevices,
                        onRefreshDevices = onRefreshBluetoothDevices,
                        onConnectDevice = onConnectObdDevice,
                        onConnectSaved = onConnectSavedObdAdapter,
                        onDisconnect = onDisconnectObdAdapter,
                        onReadDtcs = {},
                        onClearDtcs = {},
                        onPermissionMessage = onPermissionMessage,
                        showDtcActions = false
                    )
                }

                // Generation Profile Selector
                item {
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        colors = CardDefaults.cardColors(containerColor = CardSurface),
                        border = BorderStroke(1.dp, BorderSubtle)
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "ჰიბრიდის თაობის პროფილი",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = TextPrimary,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Text(
                                    text = "${state.generation.txHeader}/${state.generation.rxHeader}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = ElectricCyan,
                                    fontFamily = MonoFontFamily,
                                    fontWeight = FontWeight.Bold
                                )
                            }

                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                ToyotaHybridGeneration.entries.forEach { gen ->
                                    val selected = gen == state.generation
                                    FilterChip(
                                        selected = selected,
                                        onClick = { onSelectGeneration(gen) },
                                        label = {
                                            Text(
                                                text = gen.shortChipLabelKa,
                                                maxLines = 1,
                                                softWrap = false
                                            )
                                        },
                                        modifier = Modifier
                                            .heightIn(min = 48.dp)
                                            .testTag("hybrid_gen_chip_${gen.name.lowercase()}"),
                                        colors = FilterChipDefaults.filterChipColors(
                                            selectedContainerColor = ElectricCyanContainer,
                                            selectedLabelColor = ElectricCyan,
                                            containerColor = ElevatedSurface,
                                            labelColor = TextSecondary
                                        ),
                                        border = FilterChipDefaults.filterChipBorder(
                                            enabled = true,
                                            selected = selected,
                                            borderColor = BorderSubtle,
                                            selectedBorderColor = ElectricCyan
                                        )
                                    )
                                }
                            }

                            Text(
                                text = "${state.generation.titleKa} • ${state.generation.chemistryLabel}",
                                style = MaterialTheme.typography.bodySmall,
                                color = TextSecondary
                            )
                        }
                    }
                }

                // Error Banner (if any)
                if (!state.lastErrorKa.isNullOrBlank()) {
                    item {
                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(12.dp),
                            color = CriticalRedContainer,
                            border = BorderStroke(1.dp, CriticalRedBorder)
                        ) {
                            Row(
                                modifier = Modifier.padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Warning,
                                    contentDescription = "შეცდომა",
                                    tint = CriticalRed,
                                    modifier = Modifier.size(20.dp)
                                )
                                Text(
                                    text = state.lastErrorKa,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = CriticalRedText
                                )
                            }
                        }
                    }
                }

                // Active P3011-P3027 Block DTC Alert Banner (if detected on vehicle)
                if (state.highlightedDtcBlocks.isNotEmpty()) {
                    item {
                        Surface(
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("hybrid_dtc_block_banner"),
                            shape = RoundedCornerShape(12.dp),
                            color = CriticalRedContainer.copy(alpha = 0.85f),
                            border = BorderStroke(1.dp, CriticalRedBorder)
                        ) {
                            Column(
                                modifier = Modifier.padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Text(
                                    text = "ნაპოვნია სუსტი ბლოკის DTC კოდები",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = CriticalRedText,
                                    fontWeight = FontWeight.Bold
                                )
                                val mappedText = state.highlightedDtcBlocks.entries
                                    .sortedBy { it.key }
                                    .joinToString(" • ") { (blk, code) -> "$code → ბლოკი #$blk" }
                                Text(
                                    text = "$mappedText (მონიშნულია წითლად დიაგრამაზე)",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = TextPrimary
                                )
                            }
                        }
                    }
                }

                // Top Summary 2x2 Metric Cards: ΔV, SOC %, Current & Power (kW), Pack V
                item {
                    HybridSummaryMetricsGrid(snapshot = snapshot)
                }

                // Interactive Block Bar Chart (14 or 17 blocks: Voltage + Internal Resistance)
                item {
                    HybridBlocksChartCard(
                        generation = state.generation,
                        snapshot = snapshot,
                        highlightedDtcBlocks = state.highlightedDtcBlocks,
                        selectedBlockNumber = selectedBlockNumber,
                        onSelectBlock = { blockNum ->
                            selectedBlockNumber = if (selectedBlockNumber == blockNum) null else blockNum
                        }
                    )
                }

                // Selected Block Inspector Card (when user taps a block)
                if (selectedBlock != null && snapshot != null) {
                    item {
                        SelectedBlockDetailCard(
                            block = selectedBlock,
                            maxVoltageV = snapshot.maxBlockVoltageV,
                            minResistanceMohm = snapshot.minResistanceMohm
                        )
                    }
                }

                // Temperatures & Cooling Fan Control Card
                item {
                    HybridTempsAndFanCard(
                        state = state,
                        snapshot = snapshot,
                        isObdConnected = obdState.isConnected,
                        onSetFanOverride = onSetFanOverride
                    )
                }

                // Helpful load-test tip
                item {
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(12.dp),
                        color = ElevatedSurface,
                        border = BorderStroke(1.dp, BorderSubtle)
                    ) {
                        Text(
                            text = "რჩევა: ΔV გაზომეთ როგორც მოსვენებულ მდგომარეობაში (READY, ძრავა გამორთული), ასევე დატვირთვის ქვეშ (~15–30 A განმუხტვა) სუსტი ბლოკების ზუსტად გამოსავლენად.",
                            style = MaterialTheme.typography.bodySmall,
                            color = TextSecondary,
                            modifier = Modifier.padding(12.dp)
                        )
                    }
                }
            }
        }

        // Pinned Bottom Control Bar: Start/Stop Polling + Save Snapshot to History
        Surface(
            modifier = Modifier.fillMaxWidth(),
            color = CardSurface,
            tonalElevation = 0.dp
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                HorizontalDivider(color = BorderSubtle)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Button(
                        onClick = if (state.isPolling) onStopPolling else onStartPolling,
                        modifier = Modifier
                            .weight(1.15f)
                            .heightIn(min = 50.dp)
                            .testTag("hybrid_start_stop_button"),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = if (state.isPolling) CriticalRed else ElectricCyan,
                            contentColor = if (state.isPolling) TextPrimary else ObsidianBackground
                        )
                    ) {
                        if (state.isInitializing) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(18.dp),
                                strokeWidth = 2.dp,
                                color = TextPrimary
                            )
                        } else {
                            Icon(
                                imageVector = if (state.isPolling) Icons.Filled.Stop else Icons.Filled.PlayArrow,
                                contentDescription = null,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = when {
                                state.isInitializing -> "ინიციალიზაცია..."
                                state.isPolling -> "გაჩერება"
                                else -> "ლაივ ტესტი"
                            },
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            softWrap = false,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    OutlinedButton(
                        onClick = onSaveSnapshot,
                        enabled = snapshot != null && snapshot.hasTelemetry && !state.isSavingSnapshot,
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 50.dp)
                            .testTag("hybrid_save_history_button"),
                        border = BorderStroke(
                            1.dp,
                            if (snapshot != null && snapshot.hasTelemetry) BenignGreenBorder else BorderSubtle
                        )
                    ) {
                        if (state.isSavingSnapshot) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(16.dp),
                                strokeWidth = 2.dp,
                                color = ElectricCyan
                            )
                        } else {
                            Icon(
                                imageVector = if (state.lastSavedScanId != null) Icons.Filled.CheckCircle else Icons.Filled.Save,
                                contentDescription = null,
                                tint = if (snapshot != null && snapshot.hasTelemetry) BenignGreenText else TextSecondary,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = "შენახვა ისტორიაში",
                            fontSize = 12.sp,
                            color = if (snapshot != null && snapshot.hasTelemetry) BenignGreenText else TextSecondary,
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

@Composable
private fun HybridSummaryMetricsGrid(snapshot: HybridBatterySnapshot?) {
    val (dvAccent, dvBg, dvBorder) = when (snapshot?.healthGrade) {
        BatteryHealthGrade.HEALTHY -> Triple(BenignGreenText, BenignGreenContainer, BenignGreenBorder)
        BatteryHealthGrade.FAIR -> Triple(ElectricCyan, ElectricCyanContainer, ElectricCyan.copy(alpha = 0.5f))
        BatteryHealthGrade.WARNING -> Triple(WarningAmberText, WarningAmberContainer, WarningAmberBorder)
        BatteryHealthGrade.CRITICAL -> Triple(CriticalRedText, CriticalRedContainer, CriticalRedBorder)
        null -> Triple(TextSecondary, CardSurface, BorderSubtle)
    }

    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            // Card 1: ΔV + Health Grade
            Card(
                modifier = Modifier
                    .weight(1f)
                    .testTag("hybrid_metric_delta_v"),
                colors = CardDefaults.cardColors(containerColor = dvBg),
                border = BorderStroke(1.dp, dvBorder)
            ) {
                Column(
                    modifier = Modifier.padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "ΔV ბალანსი",
                            style = MaterialTheme.typography.labelSmall,
                            color = TextSecondary
                        )
                        if (snapshot?.deltaVoltageV != null) {
                            Text(
                                text = snapshot.healthGrade.shortLabelKa,
                                style = MaterialTheme.typography.labelSmall,
                                color = dvAccent,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                    Text(
                        text = snapshot?.deltaVoltageV?.let { String.format(Locale.US, "%.2f V", it) } ?: "—",
                        style = MaterialTheme.typography.headlineSmall,
                        color = dvAccent,
                        fontWeight = FontWeight.Bold,
                        fontFamily = MonoFontFamily
                    )
                    Text(
                        text = if (snapshot?.approxHealthPct != null && snapshot.minBlockIndex != null && snapshot.maxBlockIndex != null) {
                            "~${snapshot.approxHealthPct}% • B${snapshot.minBlockIndex} ↔ B${snapshot.maxBlockIndex}"
                        } else {
                            "ნორმა: ≤ 0.20 V"
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = TextSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            // Card 2: SOC %
            Card(
                modifier = Modifier
                    .weight(1f)
                    .testTag("hybrid_metric_soc"),
                colors = CardDefaults.cardColors(containerColor = CardSurface),
                border = BorderStroke(1.dp, BorderSubtle)
            ) {
                val soc = snapshot?.socPercent
                val socColor = when {
                    soc == null -> TextSecondary
                    soc < 20.0 -> CriticalRedText
                    soc < 35.0 -> WarningAmberText
                    else -> ElectricCyan
                }
                Column(
                    modifier = Modifier.padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.BatteryChargingFull,
                            contentDescription = "SOC",
                            tint = socColor,
                            modifier = Modifier.size(15.dp)
                        )
                        Text(
                            text = "მუხტი (SOC)",
                            style = MaterialTheme.typography.labelSmall,
                            color = TextSecondary
                        )
                    }
                    Text(
                        text = soc?.let { String.format(Locale.US, "%.1f%%", it) } ?: "—",
                        style = MaterialTheme.typography.headlineSmall,
                        color = socColor,
                        fontWeight = FontWeight.Bold,
                        fontFamily = MonoFontFamily
                    )
                    LinearProgressIndicator(
                        progress = { ((soc ?: 0.0) / 100.0).toFloat().coerceIn(0f, 1f) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(6.dp)
                            .clip(RoundedCornerShape(4.dp)),
                        color = socColor,
                        trackColor = ElevatedSurface
                    )
                }
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            // Card 3: Current (A) & Power (kW)
            Card(
                modifier = Modifier
                    .weight(1f)
                    .testTag("hybrid_metric_current_power"),
                colors = CardDefaults.cardColors(containerColor = CardSurface),
                border = BorderStroke(1.dp, BorderSubtle)
            ) {
                val amps = snapshot?.hvCurrentAmps
                val kw = snapshot?.powerKw
                val isRegen = amps != null && amps < -0.5
                val isDischarging = amps != null && amps > 0.5
                val accent = when {
                    isRegen -> BenignGreenText
                    isDischarging -> WarningAmberText
                    else -> TextPrimary
                }
                Column(
                    modifier = Modifier.padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Bolt,
                            contentDescription = "დენი და სიმძლავრე",
                            tint = accent,
                            modifier = Modifier.size(15.dp)
                        )
                        Text(
                            text = "დენი / სიმძლავრე",
                            style = MaterialTheme.typography.labelSmall,
                            color = TextSecondary
                        )
                    }
                    Text(
                        text = amps?.let { String.format(Locale.US, "%+.1f A", it) } ?: "—",
                        style = MaterialTheme.typography.titleLarge,
                        color = accent,
                        fontWeight = FontWeight.Bold,
                        fontFamily = MonoFontFamily
                    )
                    Text(
                        text = buildString {
                            if (kw != null) {
                                append(String.format(Locale.US, "%+.2f kW", kw))
                                append(if (isRegen) " (დატენვა)" else if (isDischarging) " (განმუხტვა)" else "")
                            } else {
                                append("+ განმუხტვა / - დატენვა")
                            }
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = TextSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            // Card 4: Pack Voltage (V)
            Card(
                modifier = Modifier
                    .weight(1f)
                    .testTag("hybrid_metric_pack_v"),
                colors = CardDefaults.cardColors(containerColor = CardSurface),
                border = BorderStroke(1.dp, BorderSubtle)
            ) {
                Column(
                    modifier = Modifier.padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Text(
                        text = "სრული ძაბვა (Pack V)",
                        style = MaterialTheme.typography.labelSmall,
                        color = TextSecondary
                    )
                    Text(
                        text = snapshot?.packVoltageV?.let { String.format(Locale.US, "%.1f V", it) } ?: "—",
                        style = MaterialTheme.typography.titleLarge,
                        color = TextPrimary,
                        fontWeight = FontWeight.Bold,
                        fontFamily = MonoFontFamily
                    )
                    Text(
                        text = if (snapshot != null && snapshot.blocks.isNotEmpty()) {
                            "${snapshot.blocks.size} ბლოკი • min ${String.format(Locale.US, "%.2f", snapshot.minBlockVoltageV ?: 0.0)}V"
                        } else {
                            "ბლოკების ჯამი"
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = TextSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

@Composable
private fun HybridBlocksChartCard(
    generation: ToyotaHybridGeneration,
    snapshot: HybridBatterySnapshot?,
    highlightedDtcBlocks: Map<Int, String>,
    selectedBlockNumber: Int?,
    onSelectBlock: (Int) -> Unit
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("hybrid_blocks_chart_card"),
        colors = CardDefaults.cardColors(containerColor = CardSurface),
        border = BorderStroke(1.dp, BorderSubtle)
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "ბლოკების ძაბვა (V) და წინაღობა (mΩ)",
                        style = MaterialTheme.typography.titleSmall,
                        color = TextPrimary,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "დეტალებისთვის დააჭირეთ ნებისმიერ ბლოკს",
                        style = MaterialTheme.typography.labelSmall,
                        color = TextSecondary
                    )
                }
                if (snapshot != null && snapshot.maxResistanceMohm != null) {
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = ElevatedSurface,
                        border = BorderStroke(1.dp, BorderSubtle)
                    ) {
                        Text(
                            text = "IR max ${snapshot.maxResistanceMohm.roundToInt()} mΩ",
                            style = MaterialTheme.typography.labelSmall,
                            color = ElectricCyan,
                            fontFamily = MonoFontFamily,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                        )
                    }
                }
            }

            if (snapshot == null || snapshot.blocks.isEmpty()) {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(10.dp),
                    color = ElevatedSurface,
                    border = BorderStroke(1.dp, BorderSubtle)
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = "მზად არის ${generation.defaultBlockCount} ბლოკის ლაივ სკანირებისთვის",
                            style = MaterialTheme.typography.labelLarge,
                            color = ElectricCyan,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            text = "დაუკავშირდით ELM327 ადაპტერს, გადაიყვანეთ ავტომობილი READY რეჟიმში და დააჭირეთ „ლაივ ტესტი“.",
                            style = MaterialTheme.typography.bodySmall,
                            color = TextSecondary
                        )
                    }
                }
            } else {
                val maxV = (snapshot.maxBlockVoltageV ?: 16.5).coerceAtLeast(4.5)
                val minScale = ((snapshot.minBlockVoltageV ?: 13.0) - 1.5).coerceAtLeast(0.0)
                val span = (maxV - minScale).coerceAtLeast(1.0)

                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    snapshot.blocks.forEach { block ->
                        val isSelected = selectedBlockNumber == block.blockNumber
                        val dtcCode = block.linkedDtcCode ?: highlightedDtcBlocks[block.blockNumber]
                        val barColor = when {
                            dtcCode != null -> CriticalRed
                            block.isVoltageWeak && block.isWeakestVoltage -> CriticalRed
                            block.isVoltageWeak || block.isResistanceHigh -> WarningAmber
                            block.isHighestVoltage -> ElectricCyan
                            else -> BenignGreen
                        }
                        val fillFraction = ((block.voltageV - minScale) / span)
                            .toFloat()
                            .coerceIn(0.12f, 1f)

                        Surface(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .clickable { onSelectBlock(block.blockNumber) }
                                .testTag("hybrid_block_row_${block.blockNumber}"),
                            shape = RoundedCornerShape(10.dp),
                            color = when {
                                isSelected -> ElectricCyanContainer.copy(alpha = 0.7f)
                                dtcCode != null -> CriticalRedContainer.copy(alpha = 0.55f)
                                else -> ElevatedSurface
                            },
                            border = BorderStroke(
                                width = if (isSelected || dtcCode != null) 1.5.dp else 1.dp,
                                color = when {
                                    isSelected -> ElectricCyan
                                    dtcCode != null -> CriticalRedBorder
                                    else -> BorderSubtle
                                }
                            )
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 10.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                // Block index label
                                Text(
                                    text = String.format(Locale.US, "B%02d", block.blockNumber),
                                    style = MaterialTheme.typography.labelMedium,
                                    fontFamily = MonoFontFamily,
                                    fontWeight = FontWeight.Bold,
                                    color = if (dtcCode != null) CriticalRedText else TextPrimary,
                                    modifier = Modifier.width(34.dp)
                                )

                                // Horizontal Voltage Bar + optional DTC tag
                                Column(
                                    modifier = Modifier.weight(1f),
                                    verticalArrangement = Arrangement.spacedBy(3.dp)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(10.dp)
                                            .clip(RoundedCornerShape(5.dp))
                                            .background(ObsidianBackground)
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .fillMaxWidth(fillFraction)
                                                .height(10.dp)
                                                .clip(RoundedCornerShape(5.dp))
                                                .background(barColor)
                                        )
                                    }
                                    if (dtcCode != null) {
                                        Text(
                                            text = "$dtcCode • სუსტი ბლოკი",
                                            style = MaterialTheme.typography.labelSmall,
                                            fontSize = 10.sp,
                                            color = CriticalRedText,
                                            fontWeight = FontWeight.Bold,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }

                                // Voltage value
                                Text(
                                    text = String.format(Locale.US, "%.2f V", block.voltageV),
                                    style = MaterialTheme.typography.labelMedium,
                                    fontFamily = MonoFontFamily,
                                    fontWeight = FontWeight.Bold,
                                    color = if (block.isVoltageWeak || dtcCode != null) barColor else TextPrimary,
                                    modifier = Modifier.width(58.dp)
                                )

                                // Internal Resistance badge (mΩ)
                                val irText = block.internalResistanceMohm?.let { "${it.roundToInt()} mΩ" } ?: "— mΩ"
                                Surface(
                                    shape = RoundedCornerShape(6.dp),
                                    color = if (block.isResistanceHigh) WarningAmberContainer else ObsidianBackground,
                                    border = BorderStroke(
                                        1.dp,
                                        if (block.isResistanceHigh) WarningAmberBorder else BorderSubtle
                                    )
                                ) {
                                    Text(
                                        text = irText,
                                        style = MaterialTheme.typography.labelSmall,
                                        fontFamily = MonoFontFamily,
                                        fontWeight = FontWeight.SemiBold,
                                        color = if (block.isResistanceHigh) WarningAmberText else TextSecondary,
                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 3.dp)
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
private fun SelectedBlockDetailCard(
    block: HybridBlockReading,
    maxVoltageV: Double?,
    minResistanceMohm: Double?
) {
    val dropFromMax = if (maxVoltageV != null) maxVoltageV - block.voltageV else null
    val irDelta = if (minResistanceMohm != null && block.internalResistanceMohm != null) {
        block.internalResistanceMohm - minResistanceMohm
    } else null

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("hybrid_selected_block_detail"),
        colors = CardDefaults.cardColors(containerColor = ElectricCyanContainer.copy(alpha = 0.5f)),
        border = BorderStroke(1.dp, ElectricCyan)
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "ბლოკი #${block.blockNumber} (${block.modulesLabel})",
                    style = MaterialTheme.typography.titleSmall,
                    color = ElectricCyan,
                    fontWeight = FontWeight.Bold
                )
                if (block.linkedDtcCode != null) {
                    Surface(
                        shape = RoundedCornerShape(6.dp),
                        color = CriticalRedContainer,
                        border = BorderStroke(1.dp, CriticalRedBorder)
                    ) {
                        Text(
                            text = block.linkedDtcCode,
                            style = MaterialTheme.typography.labelSmall,
                            color = CriticalRedText,
                            fontFamily = MonoFontFamily,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                        )
                    }
                }
            }
            Text(
                text = buildString {
                    append("ძაბვა: ${String.format(Locale.US, "%.3f V", block.voltageV)}")
                    if (dropFromMax != null) {
                        append(" (სხვაობა მაქს-დან: -${String.format(Locale.US, "%.2f V", abs(dropFromMax))})")
                    }
                },
                style = MaterialTheme.typography.bodySmall,
                color = TextPrimary,
                fontFamily = MonoFontFamily
            )
            Text(
                text = buildString {
                    append("შიდა წინაღობა: ")
                    if (block.internalResistanceMohm != null) {
                        append("${block.internalResistanceMohm.roundToInt()} mΩ")
                        if (irDelta != null && irDelta > 0.5) {
                            append(" (+${irDelta.roundToInt()} mΩ მინიმალურთან)")
                        }
                    } else {
                        append("მიუწვდომელია")
                    }
                },
                style = MaterialTheme.typography.bodySmall,
                color = TextSecondary
            )
        }
    }
}

@Composable
private fun HybridTempsAndFanCard(
    state: HybridBatteryTestUiState,
    snapshot: HybridBatterySnapshot?,
    isObdConnected: Boolean,
    onSetFanOverride: (Int) -> Unit
) {
    val tempAccent = when (snapshot?.tempGrade) {
        TempHealthGrade.OPTIMAL -> BenignGreenText
        TempHealthGrade.WARM -> WarningAmberText
        TempHealthGrade.HOT -> WarningAmber
        TempHealthGrade.OVERHEAT -> CriticalRedText
        null -> TextSecondary
    }

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("hybrid_temps_and_fan_card"),
        colors = CardDefaults.cardColors(containerColor = CardSurface),
        border = BorderStroke(1.dp, BorderSubtle)
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = Icons.Filled.DeviceThermostat,
                        contentDescription = "ტემპერატურები",
                        tint = tempAccent,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = "ტემპერატურა და გაგრილება",
                        style = MaterialTheme.typography.titleSmall,
                        color = TextPrimary,
                        fontWeight = FontWeight.Bold
                    )
                }
                if (snapshot?.maxBatteryTempC != null) {
                    Text(
                        text = snapshot.tempGrade.labelKa,
                        style = MaterialTheme.typography.labelSmall,
                        color = tempAccent,
                        fontWeight = FontWeight.Bold
                    )
                }
            }

            // 4 Temperature Cells: Intake, T1, T2, T3
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                TempMiniTile(
                    label = "Intake",
                    tempC = snapshot?.intakeAirTempC,
                    modifier = Modifier.weight(1f)
                )
                TempMiniTile(
                    label = "Temp 1",
                    tempC = snapshot?.temp1C,
                    modifier = Modifier.weight(1f)
                )
                TempMiniTile(
                    label = "Temp 2",
                    tempC = snapshot?.temp2C,
                    modifier = Modifier.weight(1f)
                )
                TempMiniTile(
                    label = "Temp 3",
                    tempC = snapshot?.temp3C,
                    modifier = Modifier.weight(1f)
                )
            }

            HorizontalDivider(color = BorderSubtle)

            // Cooling Fan Status Row
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = Icons.Filled.Air,
                        contentDescription = "ვენტილატორის სიჩქარე",
                        tint = ElectricCyan,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = "ვენტილატორი (0–6)",
                        style = MaterialTheme.typography.labelLarge,
                        color = TextPrimary
                    )
                }
                val fanText = buildString {
                    append(snapshot?.fanSpeedMode?.let { "დონე $it / 6" } ?: "— / 6")
                    snapshot?.fanMotorVoltageV?.let {
                        append(" (${String.format(Locale.US, "%.1fV", it)})")
                    }
                }
                Text(
                    text = fanText,
                    style = MaterialTheme.typography.labelLarge,
                    color = ElectricCyan,
                    fontFamily = MonoFontFamily,
                    fontWeight = FontWeight.Bold
                )
            }

            // Optional Fan Override Controls (Gen 2 & Gen 3 only)
            if (state.generation.fanControlSupported) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "ხელით მართვა (308106XX)",
                            style = MaterialTheme.typography.labelMedium,
                            color = TextSecondary
                        )
                        if (state.requestedFanSpeed > 0) {
                            Text(
                                text = if (state.fanOverrideVerified) {
                                    "აქტიურია • დონე ${state.effectiveFanSpeed} (70 81)"
                                } else {
                                    "იგზავნება • დონე ${state.effectiveFanSpeed}"
                                },
                                style = MaterialTheme.typography.labelSmall,
                                color = if (state.fanOverrideVerified) BenignGreenText else WarningAmberText,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        val options = listOf(0 to "Auto", 1 to "1", 2 to "2", 3 to "3", 4 to "4", 5 to "5", 6 to "6")
                        options.forEach { (level, label) ->
                            val isSelected = state.requestedFanSpeed == level
                            Surface(
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .widthIn(min = 48.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .clickable(enabled = isObdConnected) { onSetFanOverride(level) }
                                    .testTag("hybrid_fan_override_$level"),
                                shape = RoundedCornerShape(10.dp),
                                color = if (isSelected) ElectricCyanContainer else ElevatedSurface,
                                border = BorderStroke(
                                    1.dp,
                                    if (isSelected) ElectricCyan else BorderSubtle
                                )
                            ) {
                                Box(
                                    contentAlignment = Alignment.Center,
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)
                                ) {
                                    Text(
                                        text = label,
                                        style = MaterialTheme.typography.labelMedium,
                                        color = if (isSelected) ElectricCyan else if (isObdConnected) TextPrimary else TextSecondary,
                                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                        maxLines = 1,
                                        softWrap = false
                                    )
                                }
                            }
                        }
                    }

                    if (!state.fanSafetyNoticeKa.isNullOrBlank()) {
                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(8.dp),
                            color = WarningAmberContainer,
                            border = BorderStroke(1.dp, WarningAmberBorder)
                        ) {
                            Text(
                                text = state.fanSafetyNoticeKa,
                                style = MaterialTheme.typography.bodySmall,
                                color = WarningAmberText,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                            )
                        }
                    }

                    Text(
                        text = "უსაფრთხოება: ბრძანება იგზავნება ყოველ 1.5 წმ-ში; შეწყვეტისას ECU ~2 წმ-ში უბრუნდება Auto-ს. სისტემა არ დაუშვებს ტემპერატურის უსაფრთხოების მრუდზე დაბალ სიჩქარეს.",
                        style = MaterialTheme.typography.labelSmall,
                        color = TextSecondary
                    )
                }
            } else {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(8.dp),
                    color = ElevatedSurface,
                    border = BorderStroke(1.dp, BorderSubtle)
                ) {
                    Text(
                        text = "Gen 4 / TNGA თაობაზე ვენტილატორის სიჩქარე მხოლოდ წაკითხვის რეჟიმშია (უსაფრთხოების მიზნით).",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary,
                        modifier = Modifier.padding(10.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun TempMiniTile(
    label: String,
    tempC: Double?,
    modifier: Modifier = Modifier
) {
    val color = when {
        tempC == null -> TextSecondary
        tempC >= 52.0 -> CriticalRedText
        tempC >= 46.0 -> WarningAmber
        tempC >= 40.0 -> WarningAmberText
        else -> BenignGreenText
    }
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(10.dp),
        color = ElevatedSurface,
        border = BorderStroke(1.dp, BorderSubtle)
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                fontSize = 10.sp,
                color = TextSecondary,
                maxLines = 1,
                softWrap = false
            )
            Text(
                text = tempC?.let { String.format(Locale.US, "%.1f°", it) } ?: "—",
                style = MaterialTheme.typography.labelLarge,
                fontFamily = MonoFontFamily,
                fontWeight = FontWeight.Bold,
                color = color,
                maxLines = 1,
                softWrap = false
            )
        }
    }
}
