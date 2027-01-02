package com.example.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.BatteryChargingFull
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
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
import com.example.data.obd.ObdConnectionState
import com.example.data.obd.PairedBluetoothDevice
import com.example.ui.ScannerDraftState
import com.example.ui.components.DiagnosticResultView
import com.example.ui.components.OfflineKnowledgeResultsSection
import com.example.ui.components.ScannerObdStatusBar
import com.example.ui.components.ScannerVehicleSelectorBar
import com.example.ui.components.UnifiedScannerComposer
import com.example.ui.components.VehicleSelectorBottomSheet
import com.example.ui.theme.BenignGreen
import com.example.ui.theme.BenignGreenBorder
import com.example.ui.theme.BenignGreenContainer
import com.example.ui.theme.BenignGreenText
import com.example.ui.theme.BorderSubtle
import com.example.ui.theme.CardSurface
import com.example.ui.theme.CriticalRedBorder
import com.example.ui.theme.CriticalRedContainer
import com.example.ui.theme.CriticalRedText
import com.example.ui.theme.ElectricCyan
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
    isOneTimeSession: Boolean,
    draft: ScannerDraftState,
    activeScan: DiagnosticScanEntity?,
    settings: AppSettings,
    isAskingFollowUp: Boolean,
    speakingItemId: String?,
    isTtsLoading: Boolean,
    createCameraUri: () -> Pair<Uri, File>,
    onSelectVehicle: (Long) -> Unit,
    onQuickAddVehicleByVin: (rawVin: String, customName: String, onComplete: (Boolean, String?) -> Unit) -> Unit,
    onStartOneTimeSession: (brand: String, model: String, year: String) -> Unit,
    onClearVehicleSession: () -> Unit,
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
    resolveVisualGuide: (List<String>) -> VisualGuideEntry? = { null },
    obdState: ObdConnectionState = ObdConnectionState(),
    pairedBluetoothDevices: List<PairedBluetoothDevice> = emptyList(),
    onRefreshBluetoothDevices: () -> Unit = {},
    onConnectObdDevice: (PairedBluetoothDevice) -> Unit = {},
    onConnectSavedObdAdapter: () -> Unit = {},
    onDisconnectObdAdapter: () -> Unit = {},
    onReadObdDtcs: () -> Unit = {},
    onClearObdDtcs: () -> Unit = {},
    onOpenHybridBatteryTest: (VehicleEntity) -> Unit = {}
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
        TeslaAlertsKnowledgeBase.extractDiagnosticCodes(unifiedInputText).isNotEmpty()
    }
    val isFollowUpMode = activeScan != null &&
        draft.photoPaths.isEmpty() &&
        (!quotedText.isNullOrBlank() || (unifiedInputText.isNotBlank() && !hasExtractedCodes))
    val isBusy = draft.isAnalyzing || isAskingFollowUp
    val canSubmit = unifiedInputText.isNotBlank() ||
        draft.photoPaths.isNotEmpty() ||
        (!quotedText.isNullOrBlank() && activeScan != null)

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
        } else if (activeVehicle == null) {
            showVehiclePicker = true
            onVoiceError("ანალიზის დასაწყებად აირჩიეთ მანქანა ან გახსენით ერთჯერადი სესია.")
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
                // Compact Vehicle Selector / Quick Add Bar
                item {
                    ScannerVehicleSelectorBar(
                        activeVehicle = activeVehicle,
                        isOneTimeSession = isOneTimeSession,
                        onOpenSelector = { showVehiclePicker = true },
                        onClearSession = {
                            quotedText = null
                            onClearVehicleSession()
                        }
                    )
                }

                // Compact ELM327 Bluetooth OBD2 Status Pill + Read/Clear DTCs
                item {
                    ScannerObdStatusBar(
                        settings = settings,
                        obdState = obdState,
                        pairedDevices = pairedBluetoothDevices,
                        onRefreshDevices = onRefreshBluetoothDevices,
                        onConnectDevice = onConnectObdDevice,
                        onConnectSaved = onConnectSavedObdAdapter,
                        onDisconnect = onDisconnectObdAdapter,
                        onReadDtcs = onReadObdDtcs,
                        onClearDtcs = onClearObdDtcs,
                        onPermissionMessage = onVoiceError
                    )
                }

                // Toyota / Lexus Hybrid HV Battery Diagnostics Entry Point
                if (activeVehicle != null && activeVehicle.isToyotaOrLexus()) {
                    item {
                        Button(
                            onClick = { onOpenHybridBatteryTest(activeVehicle) },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(50.dp)
                                .testTag("scanner_hybrid_battery_test_button"),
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
                            onIgnoreCode = { code ->
                                if (activeVehicle.id > 0L) onIgnoreCode(activeVehicle.id, code)
                            },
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
                                    text = "მზადაა AI ავტო დიაგნოსტიკისთვის",
                                    style = MaterialTheme.typography.titleSmall,
                                    color = TextPrimary,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = "დააჭირე „+“ ღილაკს ფოტოს, სქრინშოტების ან სწრაფი კოდების დასამატებლად, ან ჩაწერე კოდი (მაგ. P0300, U0100, GTW_w072) ქვედა ველში — ოფლაინ ბაზები მყისიერად გიპასუხებს.",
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
        val quickCodes = remember(activeVehicle) {
            when {
                activeVehicle == null -> listOf(
                    "P0300", "P0420", "U0100", "C0035",
                    "GTW_w072", "BMS_a064", "VCFRONT_a192", "BMS_a079"
                )
                activeVehicle.isTesla() -> listOf(
                    "GTW_w072", "BMS_a064", "VCFRONT_a192", "BMS_a079",
                    "DI_a138", "THC_a001", "CP_a051", "APP_w048"
                )
                else -> com.example.data.model.VehicleBrandCatalog.QUICK_OBD2_CODES
            }
        }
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
                quickCodes = quickCodes,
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

    if (showVehiclePicker) {
        VehicleSelectorBottomSheet(
            vehicles = vehicles,
            activeVehicle = activeVehicle,
            isOneTimeSession = isOneTimeSession,
            onSelectGarageVehicle = { vehicleId ->
                quotedText = null
                onSelectVehicle(vehicleId)
            },
            onQuickAddVehicleByVin = { rawVin, customName, onComplete ->
                onQuickAddVehicleByVin(rawVin, customName) { ok, err ->
                    if (ok) quotedText = null
                    onComplete(ok, err)
                }
            },
            onStartOneTimeSession = { brand, model, year ->
                quotedText = null
                onStartOneTimeSession(brand, model, year)
            },
            onDismiss = { showVehiclePicker = false }
        )
    }
}
