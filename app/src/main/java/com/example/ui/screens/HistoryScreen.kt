package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Forum
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Photo
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.local.DiagnosticScanEntity
import com.example.data.local.VehicleEntity
import com.example.data.local.VisualGuideEntry
import com.example.data.model.DiagnosticJsonCodec
import com.example.data.model.ScanStatus
import com.example.ui.components.DiagnosticResultView
import com.example.ui.components.FormattedMarkdownText
import com.example.ui.components.StatusPill
import com.example.ui.components.TeslaCodeBadge
import com.example.ui.components.formatGeorgianDateTime
import com.example.ui.theme.BorderSubtle
import com.example.ui.theme.CardSurface
import com.example.ui.theme.CriticalRed
import com.example.ui.theme.CriticalRedContainer
import com.example.ui.theme.CriticalRedText
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.ElectricCyanContainer
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun HistoryScreen(
    vehicles: List<VehicleEntity>,
    activeVehicle: VehicleEntity?,
    allScans: List<DiagnosticScanEntity>,
    selectedScanId: Long?,
    isAskingFollowUp: Boolean,
    speakingItemId: String?,
    isTtsLoading: Boolean,
    onOpenScan: (Long) -> Unit,
    onCloseScan: () -> Unit,
    onUpdateStatus: (Long, ScanStatus) -> Unit,
    onIgnoreCode: (Long, String) -> Unit,
    onAskFollowUp: (Long, String) -> Unit,
    onSpeakText: (String, String) -> Unit,
    onStopSpeaking: () -> Unit,
    onVoiceError: (String) -> Unit,
    onDeleteScan: (Long) -> Unit,
    resolveVisualGuide: (List<String>) -> VisualGuideEntry? = { null }
) {
    val selectedScan = remember(allScans, selectedScanId) {
        allScans.firstOrNull { it.id == selectedScanId }
    }

    if (selectedScan != null) {
        BackHandler(onBack = onCloseScan)
        val scanVehicle = vehicles.firstOrNull { it.id == selectedScan.vehicleId }
        ScanDetailSubscreen(
            scan = selectedScan,
            vehicle = scanVehicle,
            isAskingFollowUp = isAskingFollowUp,
            speakingItemId = speakingItemId,
            isTtsLoading = isTtsLoading,
            onBack = onCloseScan,
            onUpdateStatus = { status -> onUpdateStatus(selectedScan.id, status) },
            onIgnoreCode = { code ->
                if (scanVehicle != null) onIgnoreCode(scanVehicle.id, code)
            },
            onAskFollowUp = { q -> onAskFollowUp(selectedScan.id, q) },
            onSpeakText = onSpeakText,
            onStopSpeaking = onStopSpeaking,
            onVoiceError = onVoiceError,
            onDelete = { onDeleteScan(selectedScan.id) },
            resolveVisualGuide = resolveVisualGuide
        )
        return
    }

    var filterByActiveVehicle by remember { mutableStateOf(true) }
    val filteredScans = remember(allScans, activeVehicle, filterByActiveVehicle) {
        if (filterByActiveVehicle && activeVehicle != null) {
            allScans.filter { it.vehicleId == activeVehicle.id }
        } else {
            allScans
        }
    }

    Box(
        modifier = Modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 680.dp),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            if (activeVehicle != null) {
                item {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState())
                            .testTag("history_filter_chips_row"),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        FilterChip(
                            selected = filterByActiveVehicle,
                            onClick = { filterByActiveVehicle = true },
                            label = {
                                Text(
                                    text = activeVehicle.customName,
                                    maxLines = 1,
                                    softWrap = false,
                                    overflow = TextOverflow.Ellipsis
                                )
                            },
                            modifier = Modifier.testTag("history_filter_active_vehicle"),
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = ElectricCyanContainer,
                                selectedLabelColor = ElectricCyan
                            )
                        )
                        FilterChip(
                            selected = !filterByActiveVehicle,
                            onClick = { filterByActiveVehicle = false },
                            label = {
                                Text(
                                    text = "ყველა მანქანა (${allScans.size})",
                                    maxLines = 1,
                                    softWrap = false
                                )
                            },
                            modifier = Modifier.testTag("history_filter_all_vehicles"),
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = ElectricCyanContainer,
                                selectedLabelColor = ElectricCyan
                            )
                        )
                    }
                }
            }

            if (filteredScans.isEmpty()) {
                item {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 48.dp, horizontal = 16.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.History,
                            contentDescription = "ისტორია ცარიელია",
                            tint = TextSecondary,
                            modifier = Modifier.size(48.dp)
                        )
                        Text(
                            text = "დიაგნოსტიკის ისტორია ცარიელია",
                            style = MaterialTheme.typography.titleMedium,
                            color = TextPrimary
                        )
                        Text(
                            text = "ყველა ჩატარებული სკანირება ინახება ლოკალურად და ხელმისაწვდომია ინტერნეტის გარეშეც.",
                            style = MaterialTheme.typography.bodySmall,
                            color = TextSecondary
                        )
                    }
                }
            } else {
                items(filteredScans, key = { it.id }) { scan ->
                    val vehicle = vehicles.firstOrNull { it.id == scan.vehicleId }
                    val analysis = remember(scan.analysisJson) {
                        runCatching { DiagnosticJsonCodec.decodeAnalysis(scan.analysisJson) }.getOrNull()
                    }
                    val photoCount = remember(scan.photoPathsJson) { scan.photoPaths().size }
                    val followUpCount = remember(scan.followUpsJson) { scan.followUps().size }

                    Card(
                        onClick = { onOpenScan(scan.id) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("history_scan_card_${scan.id}"),
                        colors = CardDefaults.cardColors(containerColor = CardSurface),
                        border = BorderStroke(1.dp, BorderSubtle)
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Column(
                                modifier = Modifier.fillMaxWidth(),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = vehicle?.customName ?: scan.vin,
                                        style = MaterialTheme.typography.titleSmall,
                                        color = TextPrimary,
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f)
                                    )
                                    StatusPill(status = scan.scanStatus())
                                }
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(5.dp)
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
                            }

                            if (analysis != null) {
                                if (analysis.rootCause.primaryCodes.isNotEmpty()) {
                                    FlowRow(
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                        verticalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        analysis.rootCause.primaryCodes.take(3).forEach { code ->
                                            TeslaCodeBadge(
                                                code = code,
                                                accentColor = CriticalRedText,
                                                containerColor = CriticalRedContainer
                                            )
                                        }
                                    }
                                }
                                FormattedMarkdownText(
                                    text = analysis.rootCause.title,
                                    style = MaterialTheme.typography.titleSmall,
                                    color = TextPrimary,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                                FormattedMarkdownText(
                                    text = analysis.summary,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = TextSecondary,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }

                            Row(
                                horizontalArrangement = Arrangement.spacedBy(14.dp),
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
                                            modifier = Modifier.size(16.dp)
                                        )
                                        Text(
                                            text = "$photoCount ფოტო",
                                            style = MaterialTheme.typography.bodySmall,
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
                                            contentDescription = "მეორე აზრი",
                                            tint = ElectricCyan,
                                            modifier = Modifier.size(16.dp)
                                        )
                                        Text(
                                            text = "$followUpCount კითხვა",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = ElectricCyan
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
}

@Composable
private fun ScanDetailSubscreen(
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
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = scan.vin,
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
