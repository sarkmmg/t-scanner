package com.example.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.DirectionsCar
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.example.data.local.AppSettings
import com.example.data.local.DiagnosticScanEntity
import com.example.data.local.OfflineLookupBundle
import com.example.data.local.TeslaAlertsKnowledgeBase
import com.example.data.local.VehicleEntity
import com.example.data.local.VisualGuideEntry
import com.example.data.model.ScanStatus
import com.example.ui.ScannerDraftState
import com.example.ui.components.DiagnosticResultView
import com.example.ui.components.OfflineKnowledgeResultsSection
import com.example.ui.components.TeslaCodeBadge
import com.example.ui.components.UnifiedScannerComposer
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
import com.example.ui.theme.WarningAmber
import com.example.ui.theme.WarningAmberBorder
import com.example.ui.theme.WarningAmberContainer
import com.example.ui.theme.WarningAmberText
import java.io.File

@Composable
fun ScannerScreen(
    vehicles: List<VehicleEntity>,
    activeVehicle: VehicleEntity?,
    draft: ScannerDraftState,
    activeScan: DiagnosticScanEntity?,
    settings: AppSettings,
    isAskingFollowUp: Boolean,
    speakingItemId: String?,
    isTtsLoading: Boolean,
    createCameraUri: () -> Pair<Uri, File>,
    onSelectVehicle: (Long) -> Unit,
    onOpenAddVehicle: () -> Unit,
    onOpenSettings: () -> Unit,
    onAddPhotos: (List<Uri>) -> Unit,
    onRemovePhoto: (String) -> Unit,
    onUpdateManualCodes: (String) -> Unit,
    onAppendQuickCode: (String) -> Unit,
    onUpdateUserNotes: (String) -> Unit,
    onAppendSpokenNote: (String) -> Unit,
    onRunAnalysis: () -> Unit,
    onClearDraft: () -> Unit,
    onUpdateStatus: (Long, ScanStatus) -> Unit,
    onIgnoreCode: (Long, String) -> Unit,
    onAskFollowUp: (Long, String) -> Unit,
    onSpeakText: (String, String) -> Unit,
    onStopSpeaking: () -> Unit,
    onVoiceError: (String) -> Unit,
    offlineLookup: OfflineLookupBundle = OfflineLookupBundle(),
    resolveVisualGuide: (List<String>) -> VisualGuideEntry? = { null }
) {
    val context = LocalContext.current
    var showVehiclePicker by remember { mutableStateOf(false) }
    var pendingCameraUri by remember { mutableStateOf<Uri?>(null) }
    var quotedText by remember(activeScan?.id) { mutableStateOf<String?>(null) }

    val takePictureLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.TakePicture()
    ) { success ->
        val uri = pendingCameraUri
        if (success && uri != null) {
            onAddPhotos(listOf(uri))
        }
        pendingCameraUri = null
    }

    val cameraPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            val (uri, _) = createCameraUri()
            pendingCameraUri = uri
            takePictureLauncher.launch(uri)
        }
    }

    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickMultipleVisualMedia(maxItems = 8)
    ) { uris ->
        if (uris.isNotEmpty()) {
            onAddPhotos(uris)
        }
    }

    fun launchCameraCapture() {
        val granted = ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) ==
            PackageManager.PERMISSION_GRANTED
        if (granted) {
            val (uri, _) = createCameraUri()
            pendingCameraUri = uri
            takePictureLauncher.launch(uri)
        } else {
            cameraPermissionLauncher.launch(Manifest.permission.CAMERA)
        }
    }

    val unifiedInputText = draft.userNotes.ifEmpty { draft.manualCodes }
    val hasExtractedCodes = remember(unifiedInputText) {
        TeslaAlertsKnowledgeBase.extractTeslaCodes(unifiedInputText).isNotEmpty()
    }
    val isFollowUpMode = activeScan != null &&
        draft.photoPaths.isEmpty() &&
        (!quotedText.isNullOrBlank() || (unifiedInputText.isNotBlank() && !hasExtractedCodes))
    val isBusy = draft.isAnalyzing || isAskingFollowUp
    val canSubmit = activeVehicle != null && (
        unifiedInputText.isNotBlank() ||
            draft.photoPaths.isNotEmpty() ||
            (!quotedText.isNullOrBlank() && activeScan != null)
        )

    fun handleUnifiedSubmit() {
        val currentScan = activeScan
        if (isFollowUpMode && currentScan != null) {
            val quotePart = quotedText?.trim().orEmpty()
            val typedPart = unifiedInputText.trim()
            val finalQuestion = when {
                quotePart.isNotBlank() && typedPart.isNotBlank() ->
                    "ციტატა: „$quotePart“\nკითხვა: $typedPart"
                quotePart.isNotBlank() ->
                    "ამის შესახებ დეტალურად ამიხსენი: „$quotePart“"
                else -> typedPart
            }
            if (finalQuestion.isNotBlank()) {
                onAskFollowUp(currentScan.id, finalQuestion)
                quotedText = null
                onUpdateUserNotes("")
            }
        } else {
            quotedText = null
            onRunAnalysis()
        }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        // Scrollable Feed Area (Vehicle Banner, Alerts, Offline Cards, Tabbed Diagnostic Results)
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
                // Active Tesla Vehicle Banner
                item {
                    ActiveVehicleBanner(
                        vehicle = activeVehicle,
                        hasMultipleVehicles = vehicles.size > 1,
                        onSwitchClick = { showVehiclePicker = true },
                        onAddClick = onOpenAddVehicle
                    )
                }

                // Missing Gemini API Key notice
                if (settings.geminiApiKey.isBlank()) {
                    item {
                        Card(
                            modifier = Modifier.fillMaxWidth(),
                            colors = CardDefaults.cardColors(containerColor = WarningAmberContainer),
                            border = BorderStroke(1.dp, WarningAmberBorder)
                        ) {
                            Column(
                                modifier = Modifier.padding(14.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.Key,
                                        contentDescription = "Gemini API Key",
                                        tint = WarningAmber,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Text(
                                        text = "Gemini API გასაღები არ არის შეყვანილი",
                                        style = MaterialTheme.typography.titleSmall,
                                        color = WarningAmberText
                                    )
                                }
                                Text(
                                    text = "ოფლაინ კოდების ძებნა უკვე მუშაობს, ხოლო AI ფოტო-ანალიზისთვის შეიყვანეთ API გასაღები პარამეტრებში.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = TextSecondary
                                )
                                OutlinedButton(
                                    onClick = onOpenSettings,
                                    border = BorderStroke(1.dp, WarningAmber),
                                    modifier = Modifier.testTag("go_to_settings_api_key_button")
                                ) {
                                    Text("პარამეტრებში გადასვლა", color = WarningAmberText, maxLines = 1, softWrap = false)
                                }
                            }
                        }
                    }
                }

                // Draft Error Message Banner (if any)
                if (draft.errorMessage != null) {
                    item {
                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(12.dp),
                            color = CriticalRedContainer,
                            border = BorderStroke(1.dp, CriticalRedBorder)
                        ) {
                            Text(
                                text = draft.errorMessage,
                                style = MaterialTheme.typography.bodySmall,
                                color = CriticalRedText,
                                modifier = Modifier.padding(12.dp)
                            )
                        }
                    }
                }

                // Instant Offline Tesla Alerts Lookup (Works 100% Offline)
                if (!offlineLookup.isEmpty) {
                    item {
                        OfflineKnowledgeResultsSection(
                            bundle = offlineLookup,
                            speakingItemId = speakingItemId,
                            isTtsLoading = isTtsLoading,
                            onSpeakText = onSpeakText,
                            onStopSpeaking = onStopSpeaking,
                            onQuoteToChat = { snippet -> quotedText = snippet }
                        )
                    }
                }

                // Active Diagnostic Result with Color-Coded Tabs
                if (activeScan != null && activeVehicle != null) {
                    item {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "დიაგნოსტიკის შედეგი",
                                style = MaterialTheme.typography.titleMedium,
                                color = ElectricCyan,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            TextButton(
                                onClick = {
                                    quotedText = null
                                    onClearDraft()
                                },
                                modifier = Modifier.testTag("new_scan_reset_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Refresh,
                                    contentDescription = "ახალი სკანირება",
                                    tint = TextSecondary,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(Modifier.width(4.dp))
                                Text(
                                    text = "ახალი",
                                    color = TextSecondary,
                                    maxLines = 1,
                                    softWrap = false
                                )
                            }
                        }
                    }
                    item {
                        DiagnosticResultView(
                            scan = activeScan,
                            ignoredCodes = activeVehicle.ignoredCodes(),
                            isAskingFollowUp = isAskingFollowUp,
                            speakingItemId = speakingItemId,
                            isTtsLoading = isTtsLoading,
                            onUpdateStatus = { status -> onUpdateStatus(activeScan.id, status) },
                            onIgnoreCode = { code -> onIgnoreCode(activeVehicle.id, code) },
                            onAskFollowUp = { q -> onAskFollowUp(activeScan.id, q) },
                            onSpeakText = onSpeakText,
                            onStopSpeaking = onStopSpeaking,
                            onVoiceError = onVoiceError,
                            resolveVisualGuide = resolveVisualGuide,
                            onQuoteToChat = { snippet -> quotedText = snippet },
                            useExternalComposer = true
                        )
                    }
                } else if (offlineLookup.isEmpty && draft.photoPaths.isEmpty()) {
                    // Clean minimal prompt hint when ready for first scan
                    item {
                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(16.dp),
                            color = CardSurface,
                            border = BorderStroke(1.dp, BorderSubtle)
                        ) {
                            Column(
                                modifier = Modifier.padding(18.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.AutoAwesome,
                                    contentDescription = "TScanner AI",
                                    tint = ElectricCyan,
                                    modifier = Modifier.size(28.dp)
                                )
                                Text(
                                    text = "მზადაა Tesla დიაგნოსტიკისთვის",
                                    style = MaterialTheme.typography.titleSmall,
                                    color = TextPrimary,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = "დააჭირე „+“ ღილაკს ფოტოს, სქრინშოტების ან სწრაფი კოდების დასამატებლად, ან ჩაწერე კოდი (მაგ. GTW_w072) ქვედა ველში — ოფლაინ ბაზა მყისიერად გიპასუხებს.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = TextSecondary
                                )
                            }
                        }
                    }
                }

                item { Spacer(Modifier.height(12.dp)) }
            }
        }

        // Pinned Unified ChatGPT/Gemini-Style Bottom Composer
        Box(
            modifier = Modifier.fillMaxWidth(),
            contentAlignment = Alignment.Center
        ) {
            UnifiedScannerComposer(
                inputText = unifiedInputText,
                photoPaths = draft.photoPaths,
                quotedText = quotedText,
                isFollowUpMode = isFollowUpMode,
                isBusy = isBusy,
                canSubmit = canSubmit,
                onInputTextChange = { text ->
                    onUpdateUserNotes(text)
                    if (text.isEmpty() && draft.manualCodes.isNotEmpty()) {
                        onUpdateManualCodes("")
                    }
                },
                onAppendQuickCode = onAppendQuickCode,
                onAppendSpokenText = onAppendSpokenNote,
                onCameraClick = { launchCameraCapture() },
                onGalleryClick = {
                    photoPickerLauncher.launch(
                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                    )
                },
                onRemovePhoto = onRemovePhoto,
                onClearQuote = { quotedText = null },
                onSubmit = { handleUnifiedSubmit() },
                onVoiceError = onVoiceError,
                modifier = Modifier.widthIn(max = 680.dp)
            )
        }
    }

    if (showVehiclePicker && vehicles.isNotEmpty()) {
        AlertDialog(
            onDismissRequest = { showVehiclePicker = false },
            containerColor = CardSurface,
            title = { Text("აირჩიეთ Tesla", color = TextPrimary) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    vehicles.forEach { v ->
                        val isSelected = v.id == activeVehicle?.id
                        Surface(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    onSelectVehicle(v.id)
                                    showVehiclePicker = false
                                },
                            shape = RoundedCornerShape(12.dp),
                            color = if (isSelected) ElectricCyanContainer else ElevatedSurface,
                            border = BorderStroke(1.dp, if (isSelected) ElectricCyan else BorderSubtle)
                        ) {
                            Column(modifier = Modifier.padding(12.dp)) {
                                Text(
                                    text = v.customName,
                                    style = MaterialTheme.typography.titleSmall,
                                    color = if (isSelected) ElectricCyan else TextPrimary
                                )
                                Text(
                                    text = "${v.model} ${v.year} • ${v.vin}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = TextSecondary
                                )
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showVehiclePicker = false }) {
                    Text("დახურვა", color = ElectricCyan)
                }
            }
        )
    }
}

@Composable
private fun ActiveVehicleBanner(
    vehicle: VehicleEntity?,
    hasMultipleVehicles: Boolean,
    onSwitchClick: () -> Unit,
    onAddClick: () -> Unit
) {
    val gradient = Brush.linearGradient(
        colors = listOf(ElectricCyanContainer.copy(alpha = 0.7f), CardSurface)
    )
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(1.dp, if (vehicle != null) ElectricCyan.copy(alpha = 0.5f) else CriticalRed.copy(alpha = 0.5f)),
        color = CardSurface
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .background(gradient)
                .padding(14.dp)
        ) {
            if (vehicle == null) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.DirectionsCar,
                            contentDescription = "Tesla",
                            tint = CriticalRed
                        )
                        Text(
                            text = "გარაჟი ცარიელია",
                            style = MaterialTheme.typography.titleMedium,
                            color = TextPrimary
                        )
                    }
                    Text(
                        text = "დაამატეთ თქვენი Tesla VIN კოდით, რომ AI სკანერმა გაითვალისწინოს სითბური ტუმბო, ბატარეისა და 12V/16V არქიტექტურა.",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary
                    )
                    Button(
                        onClick = onAddClick,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = ElectricCyan,
                            contentColor = ObsidianBackground
                        ),
                        modifier = Modifier.testTag("empty_scanner_add_tesla_button")
                    ) {
                        Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Tesla-ს დამატება VIN-ით", maxLines = 1, softWrap = false)
                    }
                }
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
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
                                text = "${vehicle.model} ${vehicle.year} • ${vehicle.trim}",
                                style = MaterialTheme.typography.bodySmall,
                                color = TextSecondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        if (hasMultipleVehicles) {
                            IconButton(
                                onClick = onSwitchClick,
                                modifier = Modifier.testTag("switch_vehicle_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.SwapHoriz,
                                    contentDescription = "მანქანის შეცვლა",
                                    tint = ElectricCyan
                                )
                            }
                        }
                    }

                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        TeslaCodeBadge(code = vehicle.vin)
                        Text(
                            text = vehicle.drivetrain,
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
}
