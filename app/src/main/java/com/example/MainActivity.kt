package com.example

import android.graphics.Color as AndroidColor
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.VolumeOff
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.DirectionsCar
import androidx.compose.material.icons.filled.DocumentScanner
import androidx.compose.material.icons.filled.NewReleases
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.StopCircle
import androidx.compose.material.icons.outlined.DirectionsCar
import androidx.compose.material.icons.outlined.DocumentScanner
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.ui.AppTab
import com.example.ui.TScannerViewModel
import com.example.ui.components.PermissionsOnboardingDialog
import com.example.ui.components.TScannerLogoMark
import com.example.ui.components.WhatsNewDialog
import com.example.ui.screens.GarageScreen
import com.example.ui.screens.HybridBatteryTestScreen
import com.example.ui.screens.ScannerScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.theme.BorderSubtle
import com.example.ui.theme.CardSurface
import com.example.ui.theme.CriticalRed
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.ElectricCyanContainer
import com.example.ui.theme.ObsidianBackground
import com.example.ui.theme.TScannerTheme
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(AndroidColor.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(AndroidColor.TRANSPARENT)
        )
        setContent {
            TScannerTheme {
                TScannerRootApp()
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TScannerRootApp(
    viewModel: TScannerViewModel = viewModel()
) {
    val selectedTab by viewModel.selectedTab.collectAsStateWithLifecycle()
    val vehicles by viewModel.vehicles.collectAsStateWithLifecycle()
    val activeVehicle by viewModel.activeVehicle.collectAsStateWithLifecycle()
    val isOneTimeSession by viewModel.isOneTimeSession.collectAsStateWithLifecycle()
    val allScans by viewModel.allScans.collectAsStateWithLifecycle()
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val scannerDraft by viewModel.scannerDraft.collectAsStateWithLifecycle()
    val activeScan by viewModel.activeScannerScan.collectAsStateWithLifecycle()
    val vehicleEditor by viewModel.vehicleEditor.collectAsStateWithLifecycle()
    val selectedGarageVehicleId by viewModel.selectedGarageVehicleId.collectAsStateWithLifecycle()
    val selectedHistoryScanId by viewModel.selectedHistoryScanId.collectAsStateWithLifecycle()
    val isAskingFollowUp by viewModel.isAskingFollowUp.collectAsStateWithLifecycle()
    val updateState by viewModel.updateState.collectAsStateWithLifecycle()
    val isCheckingUpdates by viewModel.isCheckingUpdates.collectAsStateWithLifecycle()
    val apkDownloadState by viewModel.apkDownloadState.collectAsStateWithLifecycle()
    val showWhatsNew by viewModel.showWhatsNewDialog.collectAsStateWithLifecycle()
    val showPermissionsDialog by viewModel.showPermissionsDialog.collectAsStateWithLifecycle()
    val speakingItemId by viewModel.speakingItemId.collectAsStateWithLifecycle()
    val isTtsLoading by viewModel.isTtsLoading.collectAsStateWithLifecycle()
    val isVoiceMuted by viewModel.isVoiceMuted.collectAsStateWithLifecycle()
    val snackbarMessage by viewModel.snackbarMessage.collectAsStateWithLifecycle()
    val offlineLookup by viewModel.offlineLookup.collectAsStateWithLifecycle()
    val isAlertsDbLoaded by viewModel.isAlertsDbLoaded.collectAsStateWithLifecycle()
    val loadedCodeDatabases by viewModel.loadedCodeDatabases.collectAsStateWithLifecycle()
    val isManagingDatabases by viewModel.isManagingDatabases.collectAsStateWithLifecycle()
    val obdState by viewModel.obdState.collectAsStateWithLifecycle()
    val pairedBluetoothDevices by viewModel.pairedBluetoothDevices.collectAsStateWithLifecycle()
    val hybridTestVehicle by viewModel.hybridTestVehicle.collectAsStateWithLifecycle()
    val hybridTestState by viewModel.hybridTestState.collectAsStateWithLifecycle()

    val resolveVisualGuide = remember(isAlertsDbLoaded, activeVehicle) {
        { codes: List<String> -> viewModel.resolveVisualGuideForCodes(codes, activeVehicle) }
    }
    val resolveVisualGuideForVehicle = remember(isAlertsDbLoaded) {
        { codes: List<String>, vehicle: com.example.data.local.VehicleEntity? ->
            viewModel.resolveVisualGuideForCodes(codes, vehicle)
        }
    }
    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(snackbarMessage) {
        val msg = snackbarMessage
        if (!msg.isNullOrBlank()) {
            snackbarHostState.showSnackbar(msg)
            viewModel.consumeSnackbar()
        }
    }

    val activeGarageVehicle = remember(activeVehicle, isOneTimeSession) {
        if (isOneTimeSession) null else activeVehicle?.takeIf { it.id > 0L }
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useRail = maxWidth >= 700.dp

        Scaffold(
            modifier = Modifier.fillMaxSize(),
            containerColor = ObsidianBackground,
            contentWindowInsets = WindowInsets.safeDrawing,
            snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
            topBar = {
                Column {
                    TopAppBar(
                        colors = TopAppBarDefaults.topAppBarColors(
                            containerColor = CardSurface,
                            titleContentColor = TextPrimary
                        ),
                        title = {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                TScannerLogoMark(size = 34.dp)
                                Column {
                                    Text(
                                        text = "TScanner",
                                        style = MaterialTheme.typography.titleLarge,
                                        fontWeight = FontWeight.Bold,
                                        color = TextPrimary
                                    )
                                    Text(
                                        text = "AI ავტო დიაგნოსტიკა",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = ElectricCyan
                                    )
                                }
                            }
                        },
                        actions = {
                            val isVoiceActive = speakingItemId != null || isTtsLoading
                            IconButton(
                                onClick = { viewModel.toggleGlobalMuteOrStop() },
                                modifier = Modifier.testTag("global_mute_stop_button")
                            ) {
                                Icon(
                                    imageVector = when {
                                        isVoiceActive -> Icons.Filled.StopCircle
                                        isVoiceMuted -> Icons.AutoMirrored.Filled.VolumeOff
                                        else -> Icons.AutoMirrored.Filled.VolumeUp
                                    },
                                    contentDescription = when {
                                        isVoiceActive -> "ხმის გაჩერება"
                                        isVoiceMuted -> "ხმა გამორთულია — ჩართვა"
                                        else -> "ხმის გათიშვა"
                                    },
                                    tint = when {
                                        isVoiceActive -> CriticalRed
                                        isVoiceMuted -> TextSecondary
                                        else -> ElectricCyan
                                    }
                                )
                            }
                            IconButton(
                                onClick = { viewModel.openWhatsNewDialog() },
                                modifier = Modifier.testTag("top_whats_new_button")
                            ) {
                                BadgedBox(
                                    badge = {
                                        if (updateState?.isUpdateAvailable == true) {
                                            Badge(containerColor = CriticalRed)
                                        }
                                    }
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.NewReleases,
                                        contentDescription = "რა განახლდა",
                                        tint = ElectricCyan
                                    )
                                }
                            }
                        }
                    )
                    HorizontalDivider(color = BorderSubtle)
                }
            },
            bottomBar = {
                if (!useRail) {
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        color = CardSurface,
                        tonalElevation = 0.dp
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .navigationBarsPadding()
                        ) {
                            HorizontalDivider(color = BorderSubtle)
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 62.dp)
                                    .padding(horizontal = 8.dp, vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                AppTab.entries.forEach { tab ->
                                    val selected = tab == selectedTab
                                    Column(
                                        modifier = Modifier
                                            .weight(1f)
                                            .heightIn(min = 52.dp)
                                            .clip(RoundedCornerShape(12.dp))
                                            .clickable { viewModel.selectTab(tab) }
                                            .padding(horizontal = 4.dp, vertical = 4.dp)
                                            .testTag("nav_tab_${tab.name.lowercase()}"),
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        verticalArrangement = Arrangement.spacedBy(3.dp, Alignment.CenterVertically)
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .width(56.dp)
                                                .height(28.dp)
                                                .clip(RoundedCornerShape(14.dp))
                                                .background(if (selected) ElectricCyanContainer else Color.Transparent),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Icon(
                                                imageVector = tabIcon(tab, selected),
                                                contentDescription = tab.label,
                                                tint = if (selected) ElectricCyan else TextSecondary,
                                                modifier = Modifier.size(21.dp)
                                            )
                                        }
                                        Text(
                                            text = tab.label,
                                            fontSize = 11.5.sp,
                                            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                                            color = if (selected) ElectricCyan else TextSecondary,
                                            maxLines = 1,
                                            softWrap = false,
                                            overflow = TextOverflow.Clip
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                if (useRail) {
                    NavigationRail(
                        containerColor = CardSurface,
                        modifier = Modifier.fillMaxHeight()
                    ) {
                        AppTab.entries.forEach { tab ->
                            val selected = tab == selectedTab
                            NavigationRailItem(
                                selected = selected,
                                onClick = { viewModel.selectTab(tab) },
                                modifier = Modifier.testTag("rail_tab_${tab.name.lowercase()}"),
                                icon = {
                                    Icon(
                                        imageVector = tabIcon(tab, selected),
                                        contentDescription = tab.label
                                    )
                                },
                                label = { Text(tab.label) },
                                colors = NavigationRailItemDefaults.colors(
                                    selectedIconColor = ElectricCyan,
                                    selectedTextColor = ElectricCyan,
                                    indicatorColor = ElectricCyanContainer,
                                    unselectedIconColor = TextSecondary,
                                    unselectedTextColor = TextSecondary
                                )
                            )
                        }
                    }
                    VerticalDivider(color = BorderSubtle)
                }

                Box(modifier = Modifier.weight(1f)) {
                    val activeHybridVehicle = hybridTestVehicle
                    if (activeHybridVehicle != null) {
                        HybridBatteryTestScreen(
                            vehicle = activeHybridVehicle,
                            state = hybridTestState,
                            settings = settings,
                            obdState = obdState,
                            pairedBluetoothDevices = pairedBluetoothDevices,
                            onBack = viewModel::closeHybridBatteryTest,
                            onSelectGeneration = viewModel::selectHybridGeneration,
                            onStartPolling = viewModel::startHybridLivePolling,
                            onStopPolling = viewModel::stopHybridLivePolling,
                            onSetFanOverride = viewModel::setHybridFanOverride,
                            onSaveSnapshot = viewModel::saveHybridSnapshotToHistory,
                            onRefreshBluetoothDevices = viewModel::refreshPairedBluetoothDevices,
                            onConnectObdDevice = viewModel::connectToObdDevice,
                            onConnectSavedObdAdapter = viewModel::connectToSavedObdAdapter,
                            onDisconnectObdAdapter = viewModel::disconnectObdAdapter,
                            onPermissionMessage = viewModel::postMessage
                        )
                    } else when (selectedTab) {
                        AppTab.SCANNER -> ScannerScreen(
                            vehicles = vehicles,
                            activeVehicle = activeVehicle,
                            isOneTimeSession = isOneTimeSession,
                            draft = scannerDraft,
                            activeScan = activeScan,
                            settings = settings,
                            isAskingFollowUp = isAskingFollowUp,
                            speakingItemId = speakingItemId,
                            isTtsLoading = isTtsLoading,
                            createCameraUri = { viewModel.repository.imageHelper.createCameraCaptureUri() },
                            onSelectVehicle = viewModel::selectActiveVehicle,
                            onQuickAddVehicleByVin = viewModel::quickAddVehicleByVin,
                            onStartOneTimeSession = { brand, model, year ->
                                viewModel.startOneTimeSession(brand, model, year)
                            },
                            onClearVehicleSession = viewModel::clearActiveVehicleSession,
                            onOpenSettings = { viewModel.selectTab(AppTab.SETTINGS) },
                            onAddPhotos = viewModel::addPhotoUris,
                            onRemovePhoto = viewModel::removeDraftPhoto,
                            onUpdateManualCodes = viewModel::updateManualCodes,
                            onAppendQuickCode = viewModel::appendQuickCode,
                            onUpdateUserNotes = viewModel::updateUserNotes,
                            onAppendSpokenNote = viewModel::appendSpokenNote,
                            onRunAnalysis = viewModel::runDiagnosticAnalysis,
                            onClearDraft = viewModel::clearScannerDraft,
                            onUpdateStatus = viewModel::updateScanStatus,
                            onIgnoreCode = viewModel::ignoreBenignCode,
                            onAskFollowUp = viewModel::askSecondOpinion,
                            onSpeakText = { itemId, text -> viewModel.speakText(itemId, text) },
                            onStopSpeaking = viewModel::stopSpeaking,
                            onVoiceError = viewModel::postMessage,
                            offlineLookup = offlineLookup,
                            resolveVisualGuide = resolveVisualGuide,
                            obdState = obdState,
                            pairedBluetoothDevices = pairedBluetoothDevices,
                            onRefreshBluetoothDevices = viewModel::refreshPairedBluetoothDevices,
                            onConnectObdDevice = viewModel::connectToObdDevice,
                            onConnectSavedObdAdapter = viewModel::connectToSavedObdAdapter,
                            onDisconnectObdAdapter = viewModel::disconnectObdAdapter,
                            onReadObdDtcs = viewModel::readObdDtcCodes,
                            onClearObdDtcs = viewModel::clearObdDtcCodes,
                            onOpenHybridBatteryTest = viewModel::openHybridBatteryTest
                        )

                        AppTab.GARAGE -> GarageScreen(
                            vehicles = vehicles,
                            activeVehicleId = activeGarageVehicle?.id,
                            selectedVehicleId = selectedGarageVehicleId,
                            selectedScanId = selectedHistoryScanId,
                            allScans = allScans,
                            editorState = vehicleEditor,
                            isAskingFollowUp = isAskingFollowUp,
                            speakingItemId = speakingItemId,
                            isTtsLoading = isTtsLoading,
                            onOpenVehicleDetail = viewModel::openGarageVehicleDetail,
                            onCloseVehicleDetail = viewModel::closeGarageVehicleDetail,
                            onSelectForScanner = viewModel::selectVehicleAndOpenScanner,
                            onOpenScan = viewModel::openHistoryScan,
                            onCloseScan = viewModel::closeHistoryScan,
                            onUpdateScanStatus = viewModel::updateScanStatus,
                            onIgnoreCode = viewModel::ignoreBenignCode,
                            onAskFollowUp = viewModel::askSecondOpinion,
                            onSpeakText = { itemId, text -> viewModel.speakText(itemId, text) },
                            onStopSpeaking = viewModel::stopSpeaking,
                            onVoiceError = viewModel::postMessage,
                            onDeleteScan = viewModel::deleteScan,
                            onOpenAddVehicle = { viewModel.openAddVehicleSheet() },
                            onOpenEditVehicle = viewModel::openEditVehicleSheet,
                            onCloseEditor = viewModel::closeVehicleEditor,
                            onUpdateDraft = viewModel::updateVehicleDraft,
                            onDecodeVin = viewModel::decodeCurrentVin,
                            onSaveVehicle = viewModel::saveVehicleFromEditor,
                            onDeleteVehicle = viewModel::deleteVehicle,
                            onUnignoreCode = viewModel::unignoreBenignCode,
                            resolveVisualGuideForVehicle = resolveVisualGuideForVehicle,
                            onOpenHybridBatteryTest = viewModel::openHybridBatteryTest
                        )

                        AppTab.SETTINGS -> SettingsScreen(
                            settings = settings,
                            vehicleCount = vehicles.size,
                            scanCount = allScans.size,
                            loadedCodeDatabases = loadedCodeDatabases,
                            isManagingDatabases = isManagingDatabases,
                            obdState = obdState,
                            pairedBluetoothDevices = pairedBluetoothDevices,
                            updateState = updateState,
                            isCheckingUpdates = isCheckingUpdates,
                            apkDownloadState = apkDownloadState,
                            speakingItemId = speakingItemId,
                            isTtsLoading = isTtsLoading,
                            onSaveApiKey = viewModel::saveGeminiApiKey,
                            onSaveGithubRepo = viewModel::saveGithubRepo,
                            onSaveAiModel = viewModel::saveAiModel,
                            onSaveAutoRead = viewModel::saveAutoReadResponses,
                            onSaveTtsProvider = viewModel::saveTtsProvider,
                            onSaveTtsEndpoint = viewModel::saveTtsEndpointUrl,
                            onSaveTtsSpeed = viewModel::saveTtsSpeechSpeed,
                            onTestVoice = viewModel::testVoiceOutput,
                            onStopSpeaking = viewModel::stopSpeaking,
                            onSelectExternalDbFolder = viewModel::selectExternalDbFolder,
                            onRefreshExternalDatabases = viewModel::refreshExternalDatabases,
                            onImportExternalCodeDatabase = viewModel::importExternalCodeDatabase,
                            onDeleteExternalCodeDatabase = viewModel::deleteExternalCodeDatabase,
                            onRefreshBluetoothDevices = viewModel::refreshPairedBluetoothDevices,
                            onConnectObdDevice = viewModel::connectToObdDevice,
                            onConnectSavedObdAdapter = viewModel::connectToSavedObdAdapter,
                            onDisconnectObdAdapter = viewModel::disconnectObdAdapter,
                            onForgetSavedObdAdapter = viewModel::forgetSavedObdAdapter,
                            onSaveObdAutoConnect = viewModel::saveObdAutoConnect,
                            onPostMessage = viewModel::postMessage,
                            onExportBackup = viewModel::exportDatabaseToUri,
                            onImportBackup = viewModel::importDatabaseFromUri,
                            onCheckUpdates = viewModel::checkGitHubUpdatesManually,
                            onOpenChangelog = viewModel::openWhatsNewDialog,
                            onDownloadApk = viewModel::downloadAndInstallLatestApk,
                            onCancelDownload = viewModel::cancelApkDownload,
                            onInstallDownloadedApk = { viewModel.installDownloadedApk() }
                        )
                    }
                }
            }
        }
    }

    if (showPermissionsDialog) {
        PermissionsOnboardingDialog(
            onPermissionsHandled = viewModel::onPermissionsDialogHandled,
            onDismissLater = viewModel::dismissPermissionsDialog
        )
    }

    if (showWhatsNew) {
        WhatsNewDialog(
            updateState = updateState,
            apkDownloadState = apkDownloadState,
            onDownloadApk = viewModel::downloadAndInstallLatestApk,
            onCancelDownload = viewModel::cancelApkDownload,
            onInstallDownloadedApk = { viewModel.installDownloadedApk() },
            onDismiss = viewModel::dismissWhatsNewDialog
        )
    }
}

private fun tabIcon(tab: AppTab, selected: Boolean) = when (tab) {
    AppTab.SCANNER -> if (selected) Icons.Filled.DocumentScanner else Icons.Outlined.DocumentScanner
    AppTab.GARAGE -> if (selected) Icons.Filled.DirectionsCar else Icons.Outlined.DirectionsCar
    AppTab.SETTINGS -> if (selected) Icons.Filled.Settings else Icons.Outlined.Settings
}
