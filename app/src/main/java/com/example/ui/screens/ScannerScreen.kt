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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AutoFixHigh
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DirectionsCar
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SuggestionChip
import androidx.compose.material3.SuggestionChipDefaults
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import coil.compose.AsyncImage
import com.example.config.AppConfig
import com.example.data.local.AppSettings
import com.example.data.local.DiagnosticScanEntity
import com.example.data.local.OfflineLookupBundle
import com.example.data.local.VehicleEntity
import com.example.data.local.VisualGuideEntry
import com.example.data.model.ScanStatus
import com.example.ui.ScannerDraftState
import com.example.ui.components.DiagnosticResultView
import com.example.ui.components.LockedTextField
import com.example.ui.components.OfflineKnowledgeResultsSection
import com.example.ui.components.TeslaCodeBadge
import com.example.ui.components.VoiceDictationButton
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
import java.io.File

@OptIn(ExperimentalLayoutApi::class)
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
    val focusManager = LocalFocusManager.current
    val keyboardController = LocalSoftwareKeyboardController.current
    var showVehiclePicker by remember { mutableStateOf(false) }
    var pendingCameraUri by remember { mutableStateOf<Uri?>(null) }
    var isManualCodesEditable by remember { mutableStateOf(false) }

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

    Box(
        modifier = Modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 680.dp),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Active Tesla Vehicle Card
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
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Key,
                                    contentDescription = "Gemini API Key",
                                    tint = WarningAmber,
                                    modifier = Modifier.size(20.dp)
                                )
                                Text(
                                    text = "Gemini API გასაღები არ არის შეყვანილი",
                                    style = MaterialTheme.typography.titleSmall,
                                    color = WarningAmberText
                                )
                            }
                            Text(
                                text = "მულტიმოდალური ფოტო-ანალიზისა და Root Cause დიაგნოსტიკისთვის შეიყვანეთ თქვენი Gemini API გასაღები პარამეტრებში.",
                                style = MaterialTheme.typography.bodySmall,
                                color = TextSecondary
                            )
                            OutlinedButton(
                                onClick = onOpenSettings,
                                border = BorderStroke(1.dp, WarningAmber),
                                modifier = Modifier.testTag("go_to_settings_api_key_button")
                            ) {
                                Text("პარამეტრებში გადასვლა", color = WarningAmberText)
                            }
                        }
                    }
                }
            }

            // Multimodal Input Card
            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(containerColor = CardSurface),
                    border = BorderStroke(1.dp, BorderSubtle)
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "მულტიმოდალური სკანირება",
                                style = MaterialTheme.typography.titleMedium,
                                color = TextPrimary,
                                fontWeight = FontWeight.Bold
                            )
                            if (draft.photoPaths.isNotEmpty() || draft.manualCodes.isNotBlank() || draft.userNotes.isNotBlank()) {
                                TextButton(onClick = onClearDraft) {
                                    Icon(
                                        imageVector = Icons.Filled.Refresh,
                                        contentDescription = "გასუფთავება",
                                        tint = TextSecondary,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Spacer(Modifier.width(4.dp))
                                    Text("გასუფთავება", color = TextSecondary)
                                }
                            }
                        }

                        // Camera + Multi-Photo Gallery Buttons
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            OutlinedButton(
                                onClick = { launchCameraCapture() },
                                modifier = Modifier
                                    .weight(1f)
                                    .height(52.dp)
                                    .testTag("camera_capture_button"),
                                border = BorderStroke(1.dp, ElectricCyan.copy(alpha = 0.6f)),
                                colors = ButtonDefaults.outlinedButtonColors(contentColor = ElectricCyan)
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.CameraAlt,
                                    contentDescription = "კამერით გადაღება",
                                    modifier = Modifier.size(20.dp)
                                )
                                Spacer(Modifier.width(8.dp))
                                Text("კამერა", maxLines = 1)
                            }

                            OutlinedButton(
                                onClick = {
                                    photoPickerLauncher.launch(
                                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                    )
                                },
                                modifier = Modifier
                                    .weight(1f)
                                    .height(52.dp)
                                    .testTag("gallery_multi_pick_button"),
                                border = BorderStroke(1.dp, ElectricCyan.copy(alpha = 0.6f)),
                                colors = ButtonDefaults.outlinedButtonColors(contentColor = ElectricCyan)
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.PhotoLibrary,
                                    contentDescription = "გალერეიდან ატვირთვა",
                                    modifier = Modifier.size(20.dp)
                                )
                                Spacer(Modifier.width(8.dp))
                                Text("სქრინშოტები", maxLines = 1)
                            }
                        }

                        // Photo Thumbnails Carousel
                        if (draft.photoPaths.isNotEmpty()) {
                            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Text(
                                    text = "ატვირთული ფოტოები (${draft.photoPaths.size})",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = ElectricCyan
                                )
                                LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                    items(draft.photoPaths, key = { it }) { path ->
                                        Box(modifier = Modifier.size(96.dp)) {
                                            AsyncImage(
                                                model = File(path),
                                                contentDescription = "არჩეული დიაგნოსტიკის ფოტო",
                                                contentScale = ContentScale.Crop,
                                                modifier = Modifier
                                                    .fillMaxSize()
                                                    .clip(RoundedCornerShape(12.dp))
                                            )
                                            IconButton(
                                                onClick = { onRemovePhoto(path) },
                                                modifier = Modifier
                                                    .align(Alignment.TopEnd)
                                                    .testTag("remove_photo_button")
                                            ) {
                                                Box(
                                                    modifier = Modifier
                                                        .size(26.dp)
                                                        .clip(CircleShape)
                                                        .background(ObsidianBackground.copy(alpha = 0.85f)),
                                                    contentAlignment = Alignment.Center
                                                ) {
                                                    Icon(
                                                        imageVector = Icons.Filled.Close,
                                                        contentDescription = "ფოტოს წაშლა",
                                                        tint = CriticalRed,
                                                        modifier = Modifier.size(16.dp)
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        // Manual Fault Codes Input (read-only by default; double-tap or long-press to edit)
                        LockedTextField(
                            value = draft.manualCodes,
                            onValueChange = onUpdateManualCodes,
                            isEditable = isManualCodesEditable,
                            onUnlock = { isManualCodesEditable = true },
                            onLock = { isManualCodesEditable = false },
                            label = "შეცდომის კოდები (ხელით შეყვანა)",
                            placeholder = "მაგ. BMS_a079, DI_a138, THC_a001",
                            testTagName = "manual_codes_input",
                            singleLine = false,
                            maxLines = 3
                        )

                        // Quick Tesla Code Suggestion Chips
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            items(AppConfig.QUICK_TESLA_CODES) { code ->
                                SuggestionChip(
                                    onClick = { onAppendQuickCode(code) },
                                    label = {
                                        Text(
                                            text = "+ $code",
                                            fontFamily = MonoFontFamily,
                                            style = MaterialTheme.typography.labelSmall
                                        )
                                    },
                                    colors = SuggestionChipDefaults.suggestionChipColors(
                                        containerColor = ElevatedSurface,
                                        labelColor = ElectricCyan
                                    ),
                                    border = BorderStroke(1.dp, BorderSubtle)
                                )
                            }
                        }

                        // User Notes Input with Georgian Voice Dictation
                        OutlinedTextField(
                            value = draft.userNotes,
                            onValueChange = onUpdateUserNotes,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("user_notes_input"),
                            label = { Text("მომხმარებლის შენიშვნა / სიმპტომი") },
                            placeholder = { Text("მაგ. გატესტვისას უცნაური ხმა ჰქონდა...") },
                            minLines = 2,
                            maxLines = 4,
                            trailingIcon = {
                                VoiceDictationButton(
                                    onTranscribedText = onAppendSpokenNote,
                                    onError = onVoiceError,
                                    testTagName = "scanner_notes_mic_button",
                                    contentDescriptionText = "შენიშვნის ხმოვანი ჩაწერა"
                                )
                            }
                        )

                        if (draft.errorMessage != null) {
                            Surface(
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(10.dp),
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

                        // Primary Analyze CTA Button
                        Button(
                            onClick = {
                                isManualCodesEditable = false
                                focusManager.clearFocus()
                                keyboardController?.hide()
                                onRunAnalysis()
                            },
                            enabled = !draft.isAnalyzing && activeVehicle != null,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(54.dp)
                                .testTag("analyze_button"),
                            shape = RoundedCornerShape(14.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = ElectricCyan,
                                contentColor = ObsidianBackground
                            )
                        ) {
                            if (draft.isAnalyzing) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(20.dp),
                                    strokeWidth = 2.5.dp,
                                    color = ObsidianBackground
                                )
                                Spacer(Modifier.width(10.dp))
                                Text(
                                    text = "Gemini AI აანალიზებს...",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold
                                )
                            } else {
                                Icon(
                                    imageVector = Icons.Filled.AutoFixHigh,
                                    contentDescription = "გაანალიზე",
                                    modifier = Modifier.size(20.dp)
                                )
                                Spacer(Modifier.width(8.dp))
                                Text(
                                    text = "გაანალიზე",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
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
                        onStopSpeaking = onStopSpeaking
                    )
                }
            }

            // Live Diagnostic Result Section
            if (activeScan != null && activeVehicle != null) {
                item {
                    Text(
                        text = "ბოლო ანალიზის შედეგი",
                        style = MaterialTheme.typography.titleMedium,
                        color = ElectricCyan,
                        fontWeight = FontWeight.Bold
                    )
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
                        resolveVisualGuide = resolveVisualGuide
                    )
                }
            }

            item { Spacer(Modifier.height(24.dp)) }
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
                .padding(16.dp)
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
                        Text("Tesla-ს დამატება VIN-ით")
                    }
                }
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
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
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "${vehicle.model} ${vehicle.year} • ${vehicle.trim}",
                                style = MaterialTheme.typography.bodySmall,
                                color = TextSecondary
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
                            color = TextSecondary
                        )
                    }
                }
            }
        }
    }
}
