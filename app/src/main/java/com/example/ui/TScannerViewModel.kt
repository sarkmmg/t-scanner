package com.example.ui

import android.Manifest
import android.app.Application
import android.content.pm.PackageManager
import android.net.Uri
import android.util.Log
import androidx.core.content.ContextCompat
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.BuildConfig
import com.example.data.TScannerRepository
import com.example.data.local.AppSettings
import com.example.data.local.DiagnosticScanEntity
import com.example.data.local.LoadedCodeDatabaseInfo
import com.example.data.local.OfflineLookupBundle
import com.example.data.local.TeslaAlertsKnowledgeBase
import com.example.data.local.VehicleEntity
import com.example.data.local.VisualGuideEntry
import com.example.data.model.ApkDownloadState
import com.example.data.model.DecodedVehicleDraft
import com.example.data.model.DiagnosticJsonCodec
import com.example.data.model.ScanStatus
import com.example.data.model.UpdateCheckResult
import com.example.data.model.VehicleBrandCatalog
import com.example.data.model.VehicleBrandOption
import com.example.data.obd.HybridBatterySnapshot
import com.example.data.obd.ObdBluetoothManager
import com.example.data.obd.ObdConnectionState
import com.example.data.obd.ObdConnectionStatus
import com.example.data.obd.PairedBluetoothDevice
import com.example.data.obd.ToyotaHybridBatteryEngine
import com.example.data.obd.ToyotaHybridGeneration
import com.example.data.util.ApkInstallLaunchResult
import com.example.data.util.ApkInstaller
import com.example.data.util.TeslaVinDecoder
import com.example.data.util.VoiceService
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.io.File

private const val TAG = "TScannerViewModel"

enum class AppTab(val label: String) {
    SCANNER("სკანერი"),
    GARAGE("გარაჟი"),
    SETTINGS("პარამეტრები")
}

data class ScannerDraftState(
    val photoPaths: List<String> = emptyList(),
    val manualCodes: String = "",
    val userNotes: String = "",
    val isAnalyzing: Boolean = false,
    val errorMessage: String? = null,
    val activeScanId: Long? = null
)

data class VehicleEditorState(
    val isOpen: Boolean = false,
    val editingVehicleId: Long = 0L,
    val draft: DecodedVehicleDraft = DecodedVehicleDraft(),
    val isDecoding: Boolean = false,
    val errorMessage: String? = null
)

data class HybridBatteryTestUiState(
    val generation: ToyotaHybridGeneration = ToyotaHybridGeneration.GEN3_ZVW30_CT200H,
    val isInitializing: Boolean = false,
    val isPolling: Boolean = false,
    val pollCount: Int = 0,
    val latestSnapshot: HybridBatterySnapshot? = null,
    val highlightedDtcBlocks: Map<Int, String> = emptyMap(),
    val requestedFanSpeed: Int = 0,
    val effectiveFanSpeed: Int = 0,
    val fanOverrideVerified: Boolean = false,
    val fanSafetyNoticeKa: String? = null,
    val lastErrorKa: String? = null,
    val isSavingSnapshot: Boolean = false,
    val lastSavedScanId: Long? = null
)

class TScannerViewModel(application: Application) : AndroidViewModel(application) {

    val repository = TScannerRepository(application)
    private val voiceService = VoiceService(application)
    val obdManager = ObdBluetoothManager(application)

    val speakingItemId: StateFlow<String?> = voiceService.speakingItemId
    val isTtsLoading: StateFlow<Boolean> = voiceService.isTtsLoading
    val isVoiceMuted: StateFlow<Boolean> = voiceService.isMuted
    val obdState: StateFlow<ObdConnectionState> = obdManager.state

    private val _pairedBluetoothDevices = MutableStateFlow<List<PairedBluetoothDevice>>(emptyList())
    val pairedBluetoothDevices: StateFlow<List<PairedBluetoothDevice>> = _pairedBluetoothDevices.asStateFlow()

    val vehicles: StateFlow<List<VehicleEntity>> = repository.vehiclesFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val allScans: StateFlow<List<DiagnosticScanEntity>> = repository.allScansFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val settings: StateFlow<AppSettings> = repository.settingsFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), AppSettings())

    private val _oneTimeVehicle = MutableStateFlow<VehicleEntity?>(null)
    val oneTimeVehicle: StateFlow<VehicleEntity?> = _oneTimeVehicle.asStateFlow()

    val isOneTimeSession: StateFlow<Boolean> = _oneTimeVehicle
        .map { it != null }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), false)

    private val _ephemeralScan = MutableStateFlow<DiagnosticScanEntity?>(null)

    val activeVehicle: StateFlow<VehicleEntity?> = combine(
        vehicles,
        settings,
        _oneTimeVehicle
    ) { list, prefs, oneTime ->
        when {
            oneTime != null -> oneTime
            prefs.activeVehicleId == NO_VEHICLE_SELECTED_ID -> null
            else -> list.firstOrNull { it.id == prefs.activeVehicleId } ?: list.firstOrNull()
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    private val _selectedTab = MutableStateFlow(AppTab.SCANNER)
    val selectedTab: StateFlow<AppTab> = _selectedTab.asStateFlow()

    private val _scannerDraft = MutableStateFlow(ScannerDraftState())
    val scannerDraft: StateFlow<ScannerDraftState> = _scannerDraft.asStateFlow()

    val activeScannerScan: StateFlow<DiagnosticScanEntity?> = combine(
        allScans,
        _scannerDraft,
        _ephemeralScan
    ) { scans, draft, ephemeral ->
        val scanId = draft.activeScanId ?: return@combine null
        if (scanId < 0L) {
            ephemeral?.takeIf { it.id == scanId }
        } else {
            scans.firstOrNull { it.id == scanId }
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    private val _vehicleEditor = MutableStateFlow(VehicleEditorState())
    val vehicleEditor: StateFlow<VehicleEditorState> = _vehicleEditor.asStateFlow()

    private val _selectedGarageVehicleId = MutableStateFlow<Long?>(null)
    val selectedGarageVehicleId: StateFlow<Long?> = _selectedGarageVehicleId.asStateFlow()

    private val _selectedHistoryScanId = MutableStateFlow<Long?>(null)
    val selectedHistoryScanId: StateFlow<Long?> = _selectedHistoryScanId.asStateFlow()

    private val _isAskingFollowUp = MutableStateFlow(false)
    val isAskingFollowUp: StateFlow<Boolean> = _isAskingFollowUp.asStateFlow()

    private val _updateState = MutableStateFlow<UpdateCheckResult?>(null)
    val updateState: StateFlow<UpdateCheckResult?> = _updateState.asStateFlow()

    private val _isCheckingUpdates = MutableStateFlow(false)
    val isCheckingUpdates: StateFlow<Boolean> = _isCheckingUpdates.asStateFlow()

    private val _apkDownloadState = MutableStateFlow(ApkDownloadState())
    val apkDownloadState: StateFlow<ApkDownloadState> = _apkDownloadState.asStateFlow()

    private var apkDownloadJob: Job? = null

    private val _showWhatsNewDialog = MutableStateFlow(false)
    val showWhatsNewDialog: StateFlow<Boolean> = _showWhatsNewDialog.asStateFlow()

    private val _showPermissionsDialog = MutableStateFlow(false)
    val showPermissionsDialog: StateFlow<Boolean> = _showPermissionsDialog.asStateFlow()

    private val _snackbarMessage = MutableStateFlow<String?>(null)
    val snackbarMessage: StateFlow<String?> = _snackbarMessage.asStateFlow()

    private val _isAlertsDbLoaded = MutableStateFlow(false)
    val isAlertsDbLoaded: StateFlow<Boolean> = _isAlertsDbLoaded.asStateFlow()

    private val _loadedCodeDatabases = MutableStateFlow<List<LoadedCodeDatabaseInfo>>(emptyList())
    val loadedCodeDatabases: StateFlow<List<LoadedCodeDatabaseInfo>> = _loadedCodeDatabases.asStateFlow()

    private val _isManagingDatabases = MutableStateFlow(false)
    val isManagingDatabases: StateFlow<Boolean> = _isManagingDatabases.asStateFlow()

    private val _offlineLookup = MutableStateFlow(OfflineLookupBundle())
    val offlineLookup: StateFlow<OfflineLookupBundle> = _offlineLookup.asStateFlow()

    private val _hybridTestVehicle = MutableStateFlow<VehicleEntity?>(null)
    val hybridTestVehicle: StateFlow<VehicleEntity?> = _hybridTestVehicle.asStateFlow()

    private val _hybridTestState = MutableStateFlow(HybridBatteryTestUiState())
    val hybridTestState: StateFlow<HybridBatteryTestUiState> = _hybridTestState.asStateFlow()

    private var hybridPollingJob: Job? = null
    private var hybridKeepAliveJob: Job? = null
    private var hybridFanControlJob: Job? = null

    init {
        viewModelScope.launch {
            val loaded = repository.alertsKnowledgeBase.ensureLoaded()
            _isAlertsDbLoaded.value = loaded
            _loadedCodeDatabases.value = repository.scanAndLoadCodeDatabases()
        }

        viewModelScope.launch {
            combine(
                _scannerDraft
                    .map { "${it.manualCodes} ${it.userNotes}" }
                    .distinctUntilChanged(),
                activeVehicle,
                _isAlertsDbLoaded,
                _loadedCodeDatabases
            ) { rawInput, vehicle, _, _ ->
                rawInput to vehicle
            }.collectLatest { (rawInput, vehicle) ->
                _offlineLookup.value = repository.lookupOfflineDiagnostics(
                    rawText = rawInput,
                    vehicle = vehicle
                )
            }
        }

        viewModelScope.launch {
            val prefs = repository.preferences.getSettingsSnapshot()
            val appCtx = getApplication<Application>()
            val hasCamera = ContextCompat.checkSelfPermission(appCtx, Manifest.permission.CAMERA) ==
                PackageManager.PERMISSION_GRANTED
            val hasMic = ContextCompat.checkSelfPermission(appCtx, Manifest.permission.RECORD_AUDIO) ==
                PackageManager.PERMISSION_GRANTED
            if (!prefs.permissionsPrompted && (!hasCamera || !hasMic)) {
                _showPermissionsDialog.value = true
            }

            val cached = repository.preferences.getCachedReleases()
            if (cached.isNotEmpty()) {
                val latestCached = cached.firstOrNull()
                _updateState.value = UpdateCheckResult(
                    currentVersion = BuildConfig.VERSION_NAME,
                    latestRelease = latestCached,
                    recentReleases = cached,
                    isUpdateAvailable = latestCached != null &&
                        com.example.data.util.ChangelogParser.isNewerVersion(
                            latestCached.tagName,
                            BuildConfig.VERSION_NAME
                        ),
                    fromCache = true
                )
            }
            checkUpdatesSilently()

            if (obdManager.hasRequiredPermissions()) {
                _pairedBluetoothDevices.value = obdManager.getPairedDevices()
                if (prefs.obdAutoConnect &&
                    prefs.savedObdDeviceAddress.isNotBlank() &&
                    obdManager.isBluetoothEnabled()
                ) {
                    obdManager.connect(
                        address = prefs.savedObdDeviceAddress,
                        fallbackName = prefs.savedObdDeviceName,
                        silentOnFailure = true
                    )
                }
            }
        }
    }

    fun resolveVisualGuideForCodes(
        codes: List<String>,
        vehicle: VehicleEntity? = activeVehicle.value
    ): VisualGuideEntry? {
        if (vehicle != null && !vehicle.isTesla()) return null
        return repository.alertsKnowledgeBase.resolveVisualGuideCached(codes)
    }

    override fun onCleared() {
        stopHybridJobsInternal()
        voiceService.release()
        obdManager.release()
        super.onCleared()
    }

    fun selectTab(tab: AppTab) {
        if (_hybridTestVehicle.value != null) {
            closeHybridBatteryTest()
        }
        _selectedTab.value = tab
        if (tab == AppTab.SETTINGS && obdManager.hasRequiredPermissions()) {
            _pairedBluetoothDevices.value = obdManager.getPairedDevices()
        } else if (tab == AppTab.SCANNER) {
            trySilentObdAutoConnect()
        }
    }

    fun openGarageVehicleDetail(vehicleId: Long) {
        _selectedHistoryScanId.value = null
        _selectedGarageVehicleId.value = vehicleId
    }

    fun closeGarageVehicleDetail() {
        _selectedHistoryScanId.value = null
        _selectedGarageVehicleId.value = null
    }

    fun selectVehicleAndOpenScanner(vehicleId: Long) {
        selectActiveVehicle(vehicleId)
        _selectedTab.value = AppTab.SCANNER
        postMessage("ავტომობილი არჩეულია სკანირებისთვის")
    }

    fun consumeSnackbar() {
        _snackbarMessage.value = null
    }

    fun postMessage(message: String) {
        _snackbarMessage.value = message
    }

    fun selectActiveVehicle(vehicleId: Long) {
        clearDraftAndEphemeralInternal()
        _oneTimeVehicle.value = null
        viewModelScope.launch {
            repository.preferences.setActiveVehicleId(vehicleId)
        }
    }

    fun startOneTimeSession(brand: String, model: String, year: String) {
        val cleanBrand = VehicleBrandCatalog.normalizeBrandName(brand)
        val cleanModel = model.trim()
        val cleanYear = year.trim()
        if (cleanBrand.isBlank() || cleanModel.isBlank() || cleanYear.isBlank()) {
            postMessage("აირჩიეთ ბრენდი, მოდელი და გამოშვების წელი")
            return
        }
        clearDraftAndEphemeralInternal()
        _oneTimeVehicle.value = TeslaVinDecoder.createOneTimeVehicle(cleanBrand, cleanModel, cleanYear)
        postMessage("ერთჯერადი სესია გაიხსნა: $cleanBrand $cleanModel $cleanYear (გარაჟში არ ინახება)")
    }

    fun startOneTimeSession(model: String, year: String) {
        startOneTimeSession(VehicleBrandCatalog.BRAND_TESLA, model, year)
    }

    fun clearActiveVehicleSession() {
        val wasOneTime = _oneTimeVehicle.value != null
        clearDraftAndEphemeralInternal()
        _oneTimeVehicle.value = null
        if (!wasOneTime) {
            viewModelScope.launch {
                repository.preferences.setActiveVehicleId(NO_VEHICLE_SELECTED_ID)
            }
            postMessage("მანქანის არჩევა გასუფთავდა")
        } else {
            viewModelScope.launch {
                repository.preferences.setActiveVehicleId(NO_VEHICLE_SELECTED_ID)
            }
            postMessage("ერთჯერადი სესია დაიხურა და გასუფთავდა")
        }
    }

    fun quickAddVehicleByVin(
        rawVin: String,
        customName: String = "",
        onComplete: (Boolean, String?) -> Unit
    ) {
        val cleanVin = TeslaVinDecoder.normalizeVin(rawVin)
        if (!TeslaVinDecoder.isValidVinFormat(cleanVin)) {
            onComplete(false, "შეიყვანეთ სწორი 17-სიმბოლოიანი VIN კოდი (I, O, Q ასოების გარეშე).")
            return
        }
        viewModelScope.launch {
            try {
                val decoded = runCatching {
                    repository.decodeVinProfile(cleanVin)
                }.getOrElse {
                    TeslaVinDecoder.decodeLocally(cleanVin)
                }
                val finalDraft = decoded.copy(
                    vin = cleanVin,
                    customName = customName.trim().ifBlank { decoded.customName }
                )
                clearDraftAndEphemeralInternal()
                _oneTimeVehicle.value = null
                repository.saveVehicle(finalDraft, existingId = 0L)
                postMessage("${finalDraft.customName} გაიშიფრა და შეინახა გარაჟში")
                onComplete(true, null)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Quick VIN add failed", e)
                onComplete(false, e.localizedMessage ?: "VIN კოდის გაშიფვრა და შენახვა ვერ მოხერხდა.")
            }
        }
    }

    private fun clearDraftAndEphemeralInternal() {
        val current = _scannerDraft.value
        if (current.activeScanId == null || current.activeScanId < 0L) {
            current.photoPaths.forEach { repository.imageHelper.deletePhotoFile(it) }
        }
        _ephemeralScan.value?.photoPaths()?.forEach { repository.imageHelper.deletePhotoFile(it) }
        _ephemeralScan.value = null
        _scannerDraft.value = ScannerDraftState()
    }

    // --- Vehicle Editor & VIN Decoding ---

    fun openAddVehicleSheet(prefillVin: String = "") {
        _vehicleEditor.value = VehicleEditorState(
            isOpen = true,
            editingVehicleId = 0L,
            draft = DecodedVehicleDraft(vin = TeslaVinDecoder.normalizeVin(prefillVin))
        )
    }

    fun openEditVehicleSheet(vehicle: VehicleEntity) {
        _vehicleEditor.value = VehicleEditorState(
            isOpen = true,
            editingVehicleId = vehicle.id,
            draft = DecodedVehicleDraft(
                vin = vehicle.vin,
                brand = vehicle.resolvedBrand(),
                customName = vehicle.customName,
                model = vehicle.model,
                year = vehicle.year,
                trim = vehicle.trim,
                drivetrain = vehicle.drivetrain,
                heatPump = vehicle.heatPump,
                hvBatteryType = vehicle.hvBatteryType,
                lvBatteryType = vehicle.lvBatteryType,
                factory = vehicle.factory
            )
        )
    }

    fun closeVehicleEditor() {
        _vehicleEditor.update { it.copy(isOpen = false, errorMessage = null) }
    }

    fun updateVehicleDraft(transform: (DecodedVehicleDraft) -> DecodedVehicleDraft) {
        _vehicleEditor.update { state ->
            state.copy(draft = transform(state.draft), errorMessage = null)
        }
    }

    fun decodeCurrentVin(explicitVin: String? = null) {
        val rawVin = explicitVin ?: _vehicleEditor.value.draft.vin
        val cleanVin = TeslaVinDecoder.normalizeVin(rawVin)
        if (!TeslaVinDecoder.isValidVinFormat(cleanVin)) {
            _vehicleEditor.update {
                it.copy(
                    draft = it.draft.copy(vin = cleanVin),
                    errorMessage = "შეიყვანეთ სწორი 17-სიმბოლოიანი VIN კოდი (I, O, Q ასოების გარეშე)."
                )
            }
            return
        }

        viewModelScope.launch {
            _vehicleEditor.update {
                it.copy(
                    draft = it.draft.copy(vin = cleanVin),
                    isDecoding = true,
                    errorMessage = null
                )
            }
            try {
                val decoded = repository.decodeVinProfile(cleanVin)
                val currentName = _vehicleEditor.value.draft.customName.trim()
                _vehicleEditor.update {
                    it.copy(
                        draft = decoded.copy(
                            customName = currentName.ifBlank { decoded.customName }
                        ),
                        isDecoding = false
                    )
                }
                postMessage("VIN პროფილი წარმატებით გაიშიფრა (${decoded.model})")
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "VIN decode failed", e)
                _vehicleEditor.update {
                    it.copy(
                        isDecoding = false,
                        errorMessage = e.localizedMessage ?: "VIN კოდის გაშიფვრა ვერ მოხერხდა."
                    )
                }
            }
        }
    }

    fun saveVehicleFromEditor() {
        val state = _vehicleEditor.value
        val cleanVin = TeslaVinDecoder.normalizeVin(state.draft.vin)
        if (!TeslaVinDecoder.isValidVinFormat(cleanVin)) {
            _vehicleEditor.update {
                it.copy(errorMessage = "VIN კოდი უნდა შედგებოდეს 17 სიმბოლოსგან.")
            }
            return
        }

        viewModelScope.launch {
            try {
                val draftToSave = if (state.draft.model.isBlank()) {
                    val fallback = TeslaVinDecoder.decodeLocally(cleanVin)
                    fallback.copy(
                        customName = state.draft.customName.ifBlank { fallback.customName }
                    )
                } else {
                    state.draft.copy(vin = cleanVin)
                }
                clearDraftAndEphemeralInternal()
                _oneTimeVehicle.value = null
                repository.saveVehicle(draftToSave, existingId = state.editingVehicleId)
                _vehicleEditor.value = VehicleEditorState()
                postMessage("ავტომობილი შენახულია გარაჟში")
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Save vehicle failed", e)
                _vehicleEditor.update {
                    it.copy(errorMessage = e.localizedMessage ?: "შენახვა ვერ მოხერხდა.")
                }
            }
        }
    }

    fun deleteVehicle(vehicleId: Long) {
        viewModelScope.launch {
            repository.deleteVehicle(vehicleId)
            if (_selectedGarageVehicleId.value == vehicleId) {
                _selectedGarageVehicleId.value = null
                _selectedHistoryScanId.value = null
            }
            postMessage("ავტომობილი წაიშალა გარაჟიდან")
        }
    }

    fun ignoreBenignCode(vehicleId: Long, code: String) {
        viewModelScope.launch {
            repository.addIgnoredCode(vehicleId, code)
            postMessage("$code დაემატა იგნორირებულ კოდებში")
        }
    }

    fun unignoreBenignCode(vehicleId: Long, code: String) {
        viewModelScope.launch {
            repository.removeIgnoredCode(vehicleId, code)
            postMessage("$code წაიშალა იგნორირებული სიიდან")
        }
    }

    // --- Scanner Draft & Multimodal Analysis ---

    fun addPhotoUris(uris: List<Uri>) {
        if (uris.isEmpty()) return
        viewModelScope.launch {
            val savedPaths = mutableListOf<String>()
            for (uri in uris) {
                val path = repository.imageHelper.persistOptimizedPhoto(uri)
                if (path != null) savedPaths.add(path)
            }
            if (savedPaths.isNotEmpty()) {
                _scannerDraft.update { state ->
                    state.copy(
                        photoPaths = (state.photoPaths + savedPaths).distinct().take(10),
                        errorMessage = null
                    )
                }
            } else {
                postMessage("ფოტოს დამუშავება ვერ მოხერხდა")
            }
        }
    }

    fun removeDraftPhoto(path: String) {
        repository.imageHelper.deletePhotoFile(path)
        _scannerDraft.update { state ->
            state.copy(photoPaths = state.photoPaths.filterNot { it == path })
        }
    }

    fun updateUnifiedInput(text: String) {
        val extractedCodes = TeslaAlertsKnowledgeBase
            .extractDiagnosticCodes(text)
            .joinToString(", ")
        _scannerDraft.update {
            it.copy(
                manualCodes = extractedCodes,
                userNotes = text,
                errorMessage = null
            )
        }
    }

    fun updateManualCodes(text: String) {
        updateUnifiedInput(text)
    }

    fun appendQuickCode(code: String) {
        _scannerDraft.update { state ->
            val current = state.userNotes.trim()
            val updatedText = when {
                current.isEmpty() -> code
                current.contains(code, ignoreCase = true) -> current
                else -> "$current, $code"
            }
            val extractedCodes = TeslaAlertsKnowledgeBase
                .extractDiagnosticCodes(updatedText)
                .joinToString(", ")
            state.copy(
                manualCodes = extractedCodes,
                userNotes = updatedText,
                errorMessage = null
            )
        }
    }

    fun updateUserNotes(notes: String) {
        updateUnifiedInput(notes)
    }

    fun appendSpokenNote(spoken: String) {
        val clean = spoken.trim()
        if (clean.isEmpty()) return
        _scannerDraft.update { state ->
            val current = state.userNotes.trim()
            val updatedText = if (current.isEmpty()) clean else "$current $clean"
            val extractedCodes = TeslaAlertsKnowledgeBase
                .extractDiagnosticCodes(updatedText)
                .joinToString(", ")
            state.copy(
                manualCodes = extractedCodes,
                userNotes = updatedText,
                errorMessage = null
            )
        }
    }

    fun clearScannerDraft() {
        clearDraftAndEphemeralInternal()
    }

    fun runDiagnosticAnalysis() {
        val vehicle = activeVehicle.value
        if (vehicle == null) {
            _scannerDraft.update {
                it.copy(errorMessage = "სკანირებამდე აირჩიეთ მანქანა ან გახსენით ერთჯერადი სესია ზედა პანელიდან.")
            }
            return
        }

        val draft = _scannerDraft.value
        if (draft.isAnalyzing) return

        viewModelScope.launch {
            _scannerDraft.update { it.copy(isAnalyzing = true, errorMessage = null) }
            try {
                val savedScan = repository.runMultimodalDiagnostic(
                    vehicle = vehicle,
                    photoPaths = draft.photoPaths,
                    manualCodes = draft.manualCodes,
                    userNotes = draft.userNotes
                )
                if (savedScan.id < 0L) {
                    _ephemeralScan.value = savedScan
                    _scannerDraft.value = ScannerDraftState(activeScanId = savedScan.id)
                    postMessage("ერთჯერადი AI დიაგნოსტიკა დასრულდა (გარაჟში არ ინახება)")
                } else {
                    _ephemeralScan.value = null
                    _scannerDraft.value = ScannerDraftState(activeScanId = savedScan.id)
                    postMessage("AI დიაგნოსტიკა დასრულდა და შეინახა ისტორიაში")
                }
                val prefs = repository.preferences.getSettingsSnapshot()
                if (prefs.autoReadResponses && !voiceService.isMuted.value) {
                    val parsed = runCatching { DiagnosticJsonCodec.decodeAnalysis(savedScan.analysisJson) }.getOrNull()
                    if (parsed != null) {
                        speakText(
                            itemId = "scan_${savedScan.id}",
                            text = VoiceService.buildDiagnosisSpeechText(parsed),
                            userInitiated = false
                        )
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Diagnostic analysis failed", e)
                _scannerDraft.update {
                    it.copy(
                        isAnalyzing = false,
                        errorMessage = e.localizedMessage ?: "ანალიზის შესრულება ვერ მოხერხდა."
                    )
                }
            }
        }
    }

    // --- History, Statuses & Second Opinion ---

    fun openHistoryScan(scanId: Long) {
        _selectedHistoryScanId.value = scanId
    }

    fun closeHistoryScan() {
        _selectedHistoryScanId.value = null
    }

    fun updateScanStatus(scanId: Long, status: ScanStatus) {
        if (scanId < 0L) {
            _ephemeralScan.update { scan ->
                if (scan?.id == scanId) scan.copy(status = status.storageKey) else scan
            }
            postMessage("სტატუსი განახლდა: ${status.georgianLabel}")
            return
        }
        viewModelScope.launch {
            repository.updateScanStatus(scanId, status)
            postMessage("სტატუსი განახლდა: ${status.georgianLabel}")
        }
    }

    fun deleteScan(scanId: Long) {
        viewModelScope.launch {
            repository.deleteScan(scanId)
            if (_selectedHistoryScanId.value == scanId) {
                _selectedHistoryScanId.value = null
            }
            if (_scannerDraft.value.activeScanId == scanId) {
                _scannerDraft.update { it.copy(activeScanId = null) }
            }
            postMessage("სკანირება წაიშალა")
        }
    }

    fun askSecondOpinion(scanId: Long, question: String) {
        if (question.isBlank() || _isAskingFollowUp.value) return
        viewModelScope.launch {
            _isAskingFollowUp.value = true
            try {
                val entry = if (scanId < 0L) {
                    val epScan = _ephemeralScan.value
                        ?: throw IllegalStateException("სესიის დიაგნოსტიკა ვერ მოიძებნა.")
                    val epVehicle = _oneTimeVehicle.value
                        ?: throw IllegalStateException("ერთჯერადი მანქანის სესია აქტიური არ არის.")
                    val (updatedScan, followUp) = repository.askSecondOpinionEphemeral(
                        vehicle = epVehicle,
                        scan = epScan,
                        question = question
                    )
                    _ephemeralScan.value = updatedScan
                    followUp
                } else {
                    repository.askSecondOpinion(scanId, question)
                }
                val prefs = repository.preferences.getSettingsSnapshot()
                if (prefs.autoReadResponses && !voiceService.isMuted.value) {
                    speakText(
                        itemId = "followup_${entry.id}",
                        text = entry.answer,
                        userInitiated = false
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Second opinion failed", e)
                postMessage(e.localizedMessage ?: "„მეორე აზრის“ მიღება ვერ მოხერხდა")
            } finally {
                _isAskingFollowUp.value = false
            }
        }
    }

    // --- Settings, Backups & GitHub Releases ---

    fun saveGeminiApiKey(key: String) {
        viewModelScope.launch {
            repository.preferences.saveGeminiApiKey(key)
            postMessage(if (key.isBlank()) "Gemini API გასაღები წაიშალა" else "Gemini API გასაღები შენახულია")
        }
    }

    fun saveGithubRepo(repo: String) {
        viewModelScope.launch {
            repository.preferences.saveGithubRepo(repo)
            postMessage("GitHub რეპოზიტორია შენახულია")
        }
    }

    fun saveAiModel(model: String) {
        viewModelScope.launch {
            repository.preferences.saveAiModel(model)
            val label = com.example.config.AppConfig.AI_MODEL_OPTIONS
                .firstOrNull { it.id.equals(model, ignoreCase = true) }?.label ?: model
            postMessage("AI მოდელი განახლდა: $label")
        }
    }

    fun exportDatabaseToUri(uri: Uri) {
        viewModelScope.launch {
            try {
                val bytes = repository.exportBackupToUri(uri)
                postMessage("ბაზა ექსპორტირებულია JSON ფორმატში ($bytes ბაიტი)")
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Export failed", e)
                postMessage(e.localizedMessage ?: "ექსპორტი ვერ მოხერხდა")
            }
        }
    }

    fun importDatabaseFromUri(uri: Uri) {
        viewModelScope.launch {
            try {
                val summary = repository.importBackupFromUri(uri)
                postMessage("იმპორტირებულია: ${summary.vehiclesImported} მანქანა, ${summary.scansImported} სკანირება")
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Import failed", e)
                postMessage(e.localizedMessage ?: "JSON იმპორტი ვერ მოხერხდა")
            }
        }
    }

    // --- External Code Database Manager (SAF) ---

    fun selectExternalDbFolder(treeUri: Uri) {
        viewModelScope.launch {
            _isManagingDatabases.value = true
            try {
                val (label, list) = repository.selectExternalDbFolder(treeUri)
                _loadedCodeDatabases.value = list
                val externalCount = list.count { !it.isBundled }
                postMessage(
                    if (externalCount > 0) {
                        "ფოლდერი არჩეულია ($label) — აღდგა $externalCount გარე ბაზა"
                    } else {
                        "ფოლდერი არჩეულია: $label"
                    }
                )
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Select SAF folder failed", e)
                postMessage(e.localizedMessage ?: "ფოლდერის არჩევა ვერ მოხერხდა")
            } finally {
                _isManagingDatabases.value = false
            }
        }
    }

    fun refreshExternalDatabases() {
        viewModelScope.launch {
            _isManagingDatabases.value = true
            try {
                val list = repository.scanAndLoadCodeDatabases()
                _loadedCodeDatabases.value = list
                postMessage("კოდების ბაზები განახლდა (${list.size} ბაზა)")
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Refresh external DBs failed", e)
                postMessage(e.localizedMessage ?: "ბაზების წაკითხვა ვერ მოხერხდა")
            } finally {
                _isManagingDatabases.value = false
            }
        }
    }

    fun importExternalCodeDatabase(sourceUri: Uri, brandOption: VehicleBrandOption) {
        viewModelScope.launch {
            _isManagingDatabases.value = true
            try {
                val (imported, list) = repository.importExternalCodeDatabase(sourceUri, brandOption)
                _loadedCodeDatabases.value = list
                postMessage(
                    "${imported.brandName} ბაზა ჩაიტვირთა (${imported.fileName} • ${imported.codeCount} კოდი)"
                )
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Import external code DB failed", e)
                postMessage(e.localizedMessage ?: "კოდების ბაზის იმპორტი ვერ მოხერხდა")
            } finally {
                _isManagingDatabases.value = false
            }
        }
    }

    fun deleteExternalCodeDatabase(info: LoadedCodeDatabaseInfo) {
        if (info.isBundled) return
        viewModelScope.launch {
            _isManagingDatabases.value = true
            try {
                val list = repository.deleteExternalCodeDatabase(info)
                _loadedCodeDatabases.value = list
                postMessage("ბაზა წაიშალა: ${info.fileName}")
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Delete external code DB failed", e)
                postMessage(e.localizedMessage ?: "ბაზის წაშლა ვერ მოხერხდა")
            } finally {
                _isManagingDatabases.value = false
            }
        }
    }

    private suspend fun checkUpdatesSilently() {
        val result = repository.checkGitHubUpdates()
        _updateState.value = result
        val latest = result.latestRelease ?: return
        val lastSeen = repository.preferences.getSettingsSnapshot().lastSeenVersion
        if (lastSeen.isBlank()) {
            if (result.isUpdateAvailable) {
                _showWhatsNewDialog.value = true
            } else {
                repository.preferences.markVersionSeen(
                    latest.version.ifBlank { BuildConfig.VERSION_NAME }
                )
            }
        } else if (latest.version.isNotBlank() && lastSeen != latest.version) {
            _showWhatsNewDialog.value = true
        }
    }

    fun checkGitHubUpdatesManually() {
        if (_isCheckingUpdates.value) return
        viewModelScope.launch {
            _isCheckingUpdates.value = true
            try {
                val result = repository.checkGitHubUpdates()
                _updateState.value = result
                when {
                    result.isUpdateAvailable && result.latestRelease != null -> {
                        postMessage("ხელმისაწვდომია ახალი ვერსია: ${result.latestRelease.tagName}")
                        _showWhatsNewDialog.value = true
                    }
                    result.fromCache && result.errorMessage != null -> {
                        postMessage("ოფლაინ კეში: ${result.errorMessage}")
                    }
                    else -> {
                        postMessage("თქვენ იყენებთ უახლეს ვერსიას (v${result.currentVersion})")
                    }
                }
            } finally {
                _isCheckingUpdates.value = false
            }
        }
    }

    fun openWhatsNewDialog() {
        _showWhatsNewDialog.value = true
    }

    fun dismissWhatsNewDialog() {
        _showWhatsNewDialog.value = false
        val latestVer = _updateState.value?.latestRelease?.version ?: BuildConfig.VERSION_NAME
        viewModelScope.launch {
            repository.preferences.markVersionSeen(latestVer)
        }
    }

    fun downloadAndInstallLatestApk() {
        if (_apkDownloadState.value.isDownloading) return
        val apkUrl = _updateState.value?.latestRelease?.apkDownloadUrl
        if (apkUrl.isNullOrBlank()) {
            val msg = "ამ რელიზში APK ფაილი არ მოიძებნა."
            _apkDownloadState.value = ApkDownloadState(errorMessage = msg)
            postMessage(msg)
            return
        }

        apkDownloadJob?.cancel()
        apkDownloadJob = viewModelScope.launch {
            _apkDownloadState.value = ApkDownloadState(
                isDownloading = true,
                downloadedBytes = 0L,
                totalBytes = -1L,
                progressPercent = 0
            )
            try {
                val apkFile = repository.downloadLatestApk(apkUrl) { downloaded, total, percent ->
                    _apkDownloadState.update {
                        it.copy(
                            isDownloading = true,
                            downloadedBytes = downloaded,
                            totalBytes = total,
                            progressPercent = percent,
                            errorMessage = null
                        )
                    }
                }
                _apkDownloadState.update {
                    it.copy(
                        isDownloading = false,
                        progressPercent = 100,
                        downloadedApkPath = apkFile.absolutePath,
                        errorMessage = null
                    )
                }
                installDownloadedApk(apkFile)
            } catch (e: CancellationException) {
                _apkDownloadState.value = ApkDownloadState()
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "APK download failed", e)
                val msg = e.localizedMessage ?: "APK გადმოწერა ვერ მოხერხდა."
                _apkDownloadState.update {
                    it.copy(
                        isDownloading = false,
                        errorMessage = msg
                    )
                }
                postMessage(msg)
            }
        }
    }

    fun cancelApkDownload() {
        apkDownloadJob?.cancel()
        apkDownloadJob = null
        _apkDownloadState.value = ApkDownloadState()
        postMessage("APK გადმოწერა გაუქმდა")
    }

    fun installDownloadedApk(explicitFile: File? = null) {
        val targetFile = explicitFile
            ?: _apkDownloadState.value.downloadedApkPath?.let(::File)
            ?: ApkInstaller.getTargetApkFile(getApplication())

        when (val result = ApkInstaller.launchInstaller(getApplication(), targetFile)) {
            ApkInstallLaunchResult.LaunchedInstaller -> {
                postMessage("ინსტალატორი გაიშვა")
            }
            ApkInstallLaunchResult.RequestedUnknownSourcesPermission -> {
                postMessage("დაუშვით TScanner-იდან აპების დაყენება და შემდეგ დააჭირეთ „ინსტალაცია“")
            }
            is ApkInstallLaunchResult.Failed -> {
                _apkDownloadState.update { it.copy(errorMessage = result.message) }
                postMessage(result.message)
            }
        }
    }

    // --- Voice (Azure Neural TTS) & Initial Permissions ---

    fun speakText(itemId: String, text: String, userInitiated: Boolean = true) {
        viewModelScope.launch {
            val prefs = repository.preferences.getSettingsSnapshot()
            val result = voiceService.speak(
                itemId = itemId,
                rawText = text,
                ttsEndpointUrl = prefs.ttsEndpointUrl,
                speechSpeed = prefs.ttsSpeechSpeed,
                userInitiated = userInitiated
            )
            result.onFailure { err ->
                postMessage(err.localizedMessage ?: "ხმოვანი სერვერი დროებით მიუწვდომელია")
            }
        }
    }

    fun stopSpeaking() {
        voiceService.stopSpeaking()
    }

    fun toggleGlobalMuteOrStop() {
        val wasActive = voiceService.speakingItemId.value != null || voiceService.isTtsLoading.value
        val nowMuted = voiceService.toggleMuteOrStop()
        postMessage(
            when {
                wasActive -> "ხმა გაჩერდა და დაიხშო"
                nowMuted -> "ხმა გამორთულია"
                else -> "ხმა ჩართულია"
            }
        )
    }

    fun saveAutoReadResponses(enabled: Boolean) {
        viewModelScope.launch {
            repository.preferences.saveAutoReadResponses(enabled)
            postMessage(if (enabled) "პასუხების ავტომატური წაკითხვა ჩართულია" else "ავტომატური წაკითხვა გამორთულია")
        }
    }

    fun saveTtsProvider(provider: String) {
        voiceService.stopSpeaking()
        viewModelScope.launch {
            repository.preferences.saveTtsProvider(provider)
            val label = if (provider.equals(com.example.config.AppConfig.TTS_PROVIDER_GIUU, ignoreCase = true)) {
                "Giuu (tscanner-tts)"
            } else {
                "Eko (EkoNails)"
            }
            postMessage("ხმოვანი სერვისი არჩეულია: $label")
        }
    }

    fun saveTtsEndpointUrl(url: String) {
        viewModelScope.launch {
            repository.preferences.saveTtsEndpointUrl(url)
            postMessage("TTS სერვერის მისამართი შენახულია")
        }
    }

    fun saveTtsSpeechSpeed(speed: Float) {
        val clamped = speed.coerceIn(0.5f, 2.0f)
        voiceService.updatePlaybackSpeed(clamped)
        viewModelScope.launch {
            repository.preferences.saveTtsSpeechSpeed(clamped)
            val formatted = "${clamped.toString().trimEnd('0').trimEnd('.')}x"
            postMessage("ხმის სიჩქარე: $formatted")
        }
    }

    fun testVoiceOutput(customUrl: String) {
        viewModelScope.launch {
            repository.preferences.saveTtsEndpointUrl(customUrl)
            val prefs = repository.preferences.getSettingsSnapshot()
            val result = voiceService.speak(
                itemId = "settings_voice_test",
                rawText = "გამარჯობა! ტესლა სკანერის ქართული ხმოვანი ასისტენტი გამართულად მუშაობს.",
                ttsEndpointUrl = customUrl,
                speechSpeed = prefs.ttsSpeechSpeed,
                userInitiated = true
            )
            result.onFailure { err ->
                postMessage(err.localizedMessage ?: "ხმოვანი სერვერი დროებით მიუწვდომელია")
            }
        }
    }

    fun onPermissionsDialogHandled(cameraGranted: Boolean, audioGranted: Boolean) {
        _showPermissionsDialog.value = false
        viewModelScope.launch {
            repository.preferences.markPermissionsPrompted()
            val msg = when {
                cameraGranted && audioGranted -> "კამერისა და მიკროფონის ნებართვები მინიჭებულია"
                cameraGranted -> "კამერის ნებართვა მინიჭებულია"
                audioGranted -> "მიკროფონის ნებართვა მინიჭებულია"
                else -> "ნებართვების მიცემა შეგიძლიათ ნებისმიერ დროს გამოყენებისას"
            }
            postMessage(msg)
        }
    }

    fun dismissPermissionsDialog() {
        _showPermissionsDialog.value = false
        viewModelScope.launch {
            repository.preferences.markPermissionsPrompted()
        }
    }

    // --- ELM327 Bluetooth OBD-II Integration ---

    fun refreshPairedBluetoothDevices() {
        if (!obdManager.hasRequiredPermissions()) {
            _pairedBluetoothDevices.value = emptyList()
            return
        }
        _pairedBluetoothDevices.value = obdManager.getPairedDevices()
    }

    private fun trySilentObdAutoConnect() {
        val currentStatus = obdState.value.status
        if (currentStatus == ObdConnectionStatus.CONNECTED ||
            currentStatus == ObdConnectionStatus.CONNECTING ||
            currentStatus == ObdConnectionStatus.READING ||
            currentStatus == ObdConnectionStatus.CLEARING
        ) {
            return
        }
        viewModelScope.launch {
            val prefs = repository.preferences.getSettingsSnapshot()
            if (prefs.obdAutoConnect &&
                prefs.savedObdDeviceAddress.isNotBlank() &&
                obdManager.hasRequiredPermissions() &&
                obdManager.isBluetoothEnabled()
            ) {
                obdManager.connect(
                    address = prefs.savedObdDeviceAddress,
                    fallbackName = prefs.savedObdDeviceName,
                    silentOnFailure = true
                )
            }
        }
    }

    fun connectToObdDevice(device: PairedBluetoothDevice) {
        viewModelScope.launch {
            val result = obdManager.connect(
                address = device.address,
                fallbackName = device.name,
                silentOnFailure = false
            )
            result.onSuccess { connected ->
                repository.preferences.saveObdAdapter(connected.name, connected.address)
                _pairedBluetoothDevices.value = obdManager.getPairedDevices()
                postMessage("OBD2 ადაპტერი დაკავშირდა და შეინახა: ${connected.name}")
            }.onFailure { err ->
                postMessage(err.localizedMessage ?: "OBD2 ადაპტერთან დაკავშირება ვერ მოხერხდა")
            }
        }
    }

    fun connectToSavedObdAdapter() {
        viewModelScope.launch {
            val prefs = repository.preferences.getSettingsSnapshot()
            if (prefs.savedObdDeviceAddress.isBlank()) {
                postMessage("შენახული OBD2 ადაპტერი არ მოიძებნა — აირჩიეთ მოწყობილობა")
                return@launch
            }
            val result = obdManager.connect(
                address = prefs.savedObdDeviceAddress,
                fallbackName = prefs.savedObdDeviceName,
                silentOnFailure = false
            )
            result.onSuccess { connected ->
                repository.preferences.saveObdAdapter(connected.name, connected.address)
                postMessage("OBD2 დაკავშირებულია: ${connected.name}")
            }.onFailure { err ->
                postMessage(err.localizedMessage ?: "OBD2 ადაპტერთან დაკავშირება ვერ მოხერხდა")
            }
        }
    }

    fun disconnectObdAdapter() {
        viewModelScope.launch {
            obdManager.disconnect()
            postMessage("OBD2 ადაპტერი გათიშულია")
        }
    }

    fun forgetSavedObdAdapter() {
        viewModelScope.launch {
            obdManager.disconnect()
            repository.preferences.clearObdAdapter()
            postMessage("შენახული OBD2 ადაპტერი წაიშალა")
        }
    }

    fun saveObdAutoConnect(enabled: Boolean) {
        viewModelScope.launch {
            repository.preferences.saveObdAutoConnect(enabled)
            postMessage(
                if (enabled) "OBD2 ავტომატური დაკავშირება ჩართულია"
                else "OBD2 ავტომატური დაკავშირება გამორთულია"
            )
        }
    }

    fun readObdDtcCodes() {
        viewModelScope.launch {
            val result = obdManager.readDtcs()
            result.onSuccess { readResult ->
                val allCodes = readResult.allUniqueCodes
                if (allCodes.isEmpty()) {
                    postMessage("OBD2 სკანირება დასრულდა: შეცდომის კოდები არ მოიძებნა (0 კოდი)")
                    return@onSuccess
                }

                val joinedCodes = allCodes.joinToString(", ")
                val pendingSuffix = if (readResult.pendingCodes.isNotEmpty()) {
                    " (მომლოდინე: ${readResult.pendingCodes.joinToString(", ")})"
                } else {
                    ""
                }

                // Populate scanner draft so instant offline JSON lookup runs automatically
                _scannerDraft.update { current ->
                    current.copy(
                        manualCodes = joinedCodes,
                        errorMessage = null
                    )
                }

                // Run offline lookup immediately so instant cards appear before/without AI
                val currentVehicle = activeVehicle.value
                _offlineLookup.value = repository.lookupOfflineDiagnosticsForCodes(
                    codes = allCodes,
                    vehicle = currentVehicle,
                    extraRawText = joinedCodes
                )

                postMessage("OBD2-დან წაკითხულია ${allCodes.size} კოდი: $joinedCodes$pendingSuffix")

                // If vehicle & Gemini API key are configured, launch grounded AI analysis automatically
                val prefs = repository.preferences.getSettingsSnapshot()
                if (currentVehicle != null && prefs.geminiApiKey.isNotBlank()) {
                    runDiagnosticAnalysis()
                }
            }.onFailure { err ->
                postMessage(err.localizedMessage ?: "OBD2 კოდების წაკითხვა ვერ მოხერხდა")
            }
        }
    }

    fun clearObdDtcCodes() {
        viewModelScope.launch {
            val result = obdManager.clearDtcs()
            result.onSuccess { msg ->
                postMessage(msg)
            }.onFailure { err ->
                postMessage(err.localizedMessage ?: "OBD2 კოდების წაშლა ვერ მოხერხდა")
            }
        }
    }

    // --- Toyota / Lexus Hybrid HV Battery Diagnostics ---

    fun openHybridBatteryTest(vehicle: VehicleEntity) {
        stopHybridJobsInternal()
        val spec = ToyotaHybridBatteryEngine.loadSpec(getApplication())
        val suggested = ToyotaHybridBatteryEngine.suggestGeneration(vehicle)
        val dtcBlocks = collectHighlightedHybridDtcBlocks(vehicle, spec)
        _hybridTestState.value = HybridBatteryTestUiState(
            generation = suggested,
            highlightedDtcBlocks = dtcBlocks
        )
        _hybridTestVehicle.value = vehicle
        refreshPairedBluetoothDevices()
        trySilentObdAutoConnect()
    }

    fun closeHybridBatteryTest() {
        stopHybridLivePolling()
        _hybridTestVehicle.value = null
    }

    fun selectHybridGeneration(generation: ToyotaHybridGeneration) {
        val wasPolling = _hybridTestState.value.isPolling
        stopHybridJobsInternal()
        _hybridTestState.update { state ->
            state.copy(
                generation = generation,
                isInitializing = false,
                isPolling = false,
                pollCount = 0,
                latestSnapshot = null,
                requestedFanSpeed = 0,
                effectiveFanSpeed = 0,
                fanOverrideVerified = false,
                fanSafetyNoticeKa = null,
                lastErrorKa = null
            )
        }
        if (wasPolling && obdState.value.isConnected) {
            startHybridLivePolling()
        }
    }

    fun startHybridLivePolling() {
        if (!obdState.value.isConnected) {
            val msg = "ჯერ დაუკავშირდით ELM327 OBD2 ადაპტერს Bluetooth-ით."
            _hybridTestState.update { it.copy(lastErrorKa = msg) }
            postMessage(msg)
            return
        }

        stopHybridJobsInternal()
        val spec = ToyotaHybridBatteryEngine.loadSpec(getApplication())
        val vehicle = _hybridTestVehicle.value
        val dtcBlocks = collectHighlightedHybridDtcBlocks(vehicle, spec)
        val generation = _hybridTestState.value.generation

        _hybridTestState.update {
            it.copy(
                isInitializing = true,
                isPolling = true,
                highlightedDtcBlocks = dtcBlocks,
                lastErrorKa = null,
                lastSavedScanId = null
            )
        }

        hybridPollingJob = viewModelScope.launch {
            val initResult = obdManager.initializeCanIsoTpSession()
            if (initResult.isFailure) {
                val errMsg = initResult.exceptionOrNull()?.localizedMessage
                    ?: "CAN ISO-TP ინიციალიზაცია ვერ მოხერხდა (ATSP6)."
                _hybridTestState.update {
                    it.copy(isInitializing = false, isPolling = false, lastErrorKa = errMsg)
                }
                postMessage(errMsg)
                return@launch
            }

            _hybridTestState.update { it.copy(isInitializing = false) }

            // Start 2500ms UDS TesterPresent keep-alive (3E00) serialized through obdManager's Mutex
            hybridKeepAliveJob = viewModelScope.launch {
                while (isActive) {
                    delay(spec.keepAliveIntervalMs)
                    if (!obdState.value.isConnected) break
                    obdManager.sendKeepAlive(generation.txHeader, generation.rxHeader)
                }
            }

            var emptyCycles = 0
            while (isActive && obdState.value.isConnected) {
                val prev = _hybridTestState.value.latestSnapshot
                val currentDtcBlocks = _hybridTestState.value.highlightedDtcBlocks
                val polled = pollHybridCycle(
                    generation = generation,
                    previous = prev,
                    dtcBlocks = currentDtcBlocks,
                    spec = spec
                )

                if (polled != null && polled.hasTelemetry) {
                    emptyCycles = 0
                    _hybridTestState.update { state ->
                        state.copy(
                            pollCount = state.pollCount + 1,
                            latestSnapshot = polled,
                            lastErrorKa = null
                        )
                    }
                } else {
                    emptyCycles++
                    if (emptyCycles >= 3) {
                        _hybridTestState.update { state ->
                            state.copy(
                                lastErrorKa = "HV ECU-დან მონაცემი არ მოვიდა (${generation.txHeader}/${generation.rxHeader}). დარწმუნდით, რომ ავტომობილი READY რეჟიმშია და არჩეულია სწორი თაობა."
                            )
                        }
                    }
                }

                delay(850L)
            }

            stopHybridJobsInternal()
            _hybridTestState.update { it.copy(isInitializing = false, isPolling = false) }
        }
    }

    fun stopHybridLivePolling() {
        val gen = _hybridTestState.value.generation
        val hadFanOverride = _hybridTestState.value.requestedFanSpeed > 0
        stopHybridJobsInternal()
        _hybridTestState.update {
            it.copy(
                isInitializing = false,
                isPolling = false,
                requestedFanSpeed = 0,
                effectiveFanSpeed = 0,
                fanOverrideVerified = false,
                fanSafetyNoticeKa = null
            )
        }
        if (hadFanOverride && gen.fanControlSupported && obdState.value.isConnected) {
            viewModelScope.launch {
                obdManager.executeCanCommand(
                    txHeader = gen.txHeader,
                    rxFilter = gen.rxHeader,
                    requestHex = ToyotaHybridBatteryEngine.buildFanOverrideCommand(0)
                )
            }
        }
    }

    fun setHybridFanOverride(requestedLevel: Int) {
        val state = _hybridTestState.value
        val gen = state.generation
        if (!gen.fanControlSupported) {
            postMessage("ამ თაობაზე (Gen 4 / TNGA) ვენტილატორის ხელით მართვა მხოლოდ წაკითხვის რეჟიმშია.")
            return
        }
        if (!obdState.value.isConnected) {
            postMessage("ვენტილატორის სამართავად ჯერ დაუკავშირდით OBD2 ადაპტერს.")
            return
        }

        hybridFanControlJob?.cancel()
        hybridFanControlJob = null

        val clamped = requestedLevel.coerceIn(0, 6)
        if (clamped == 0) {
            _hybridTestState.update {
                it.copy(
                    requestedFanSpeed = 0,
                    effectiveFanSpeed = 0,
                    fanOverrideVerified = false,
                    fanSafetyNoticeKa = null
                )
            }
            viewModelScope.launch {
                obdManager.executeCanCommand(
                    txHeader = gen.txHeader,
                    rxFilter = gen.rxHeader,
                    requestHex = ToyotaHybridBatteryEngine.buildFanOverrideCommand(0)
                )
            }
            return
        }

        val spec = ToyotaHybridBatteryEngine.loadSpec(getApplication())
        val initialMaxTemp = state.latestSnapshot?.maxBatteryTempC
        val initialEffective = ToyotaHybridBatteryEngine.enforceFanSafetySpeed(
            requestedSpeed = clamped,
            maxBatteryTempC = initialMaxTemp,
            thresholds = spec.thresholds
        )
        val initialNotice = if (initialEffective > clamped) {
            "უსაფრთხოების მრუდი: ბატარეის ტემპერატურის გამო სიჩქარე აწეულია დონეზე $initialEffective."
        } else {
            null
        }

        _hybridTestState.update {
            it.copy(
                requestedFanSpeed = clamped,
                effectiveFanSpeed = initialEffective,
                fanSafetyNoticeKa = initialNotice
            )
        }

        hybridFanControlJob = viewModelScope.launch {
            while (isActive && obdState.value.isConnected) {
                val maxTemp = _hybridTestState.value.latestSnapshot?.maxBatteryTempC
                val effective = ToyotaHybridBatteryEngine.enforceFanSafetySpeed(
                    requestedSpeed = clamped,
                    maxBatteryTempC = maxTemp,
                    thresholds = spec.thresholds
                )
                val notice = if (effective > clamped) {
                    "უსაფრთხოების მრუდი: ბატარეის ტემპერატურის გამო სიჩქარე აწეულია დონეზე $effective."
                } else {
                    null
                }
                val cmd = ToyotaHybridBatteryEngine.buildFanOverrideCommand(effective)
                val res = obdManager.executeCanCommand(
                    txHeader = gen.txHeader,
                    rxFilter = gen.rxHeader,
                    requestHex = cmd,
                    timeoutMs = 2_500L
                )
                val verified = res.getOrNull()?.let {
                    ToyotaHybridBatteryEngine.isPositiveFanControlResponse(it)
                } == true

                _hybridTestState.update {
                    it.copy(
                        effectiveFanSpeed = effective,
                        fanOverrideVerified = verified,
                        fanSafetyNoticeKa = notice
                    )
                }
                delay(spec.fanRepeatIntervalMs)
            }
        }
    }

    fun saveHybridSnapshotToHistory() {
        val vehicle = _hybridTestVehicle.value
        val snapshot = _hybridTestState.value.latestSnapshot
        if (vehicle == null || snapshot == null || !snapshot.hasTelemetry) {
            postMessage("შესანახად ჯერ დაიწყეთ ტესტი და მიიღეთ ბატარეის ჩვენებები.")
            return
        }
        if (_hybridTestState.value.isSavingSnapshot) return

        viewModelScope.launch {
            _hybridTestState.update { it.copy(isSavingSnapshot = true) }
            try {
                val saved = repository.saveHybridBatterySnapshot(vehicle, snapshot)
                if (saved.id < 0L) {
                    _ephemeralScan.value = saved
                    _scannerDraft.update { it.copy(activeScanId = saved.id) }
                    postMessage("HV ბატარეის შედეგი ჩაიწერა მიმდინარე ერთჯერად სესიაში (მუდმივი შენახვისთვის დაამატეთ მანქანა გარაჟში VIN-ით)")
                } else {
                    _scannerDraft.update { it.copy(activeScanId = saved.id) }
                    postMessage("ჰიბრიდული ბატარეის ტესტი შეინახა გარაჟის ისტორიაში")
                }
                _hybridTestState.update {
                    it.copy(isSavingSnapshot = false, lastSavedScanId = saved.id)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Save hybrid snapshot failed", e)
                _hybridTestState.update { it.copy(isSavingSnapshot = false) }
                postMessage(e.localizedMessage ?: "ისტორიაში შენახვა ვერ მოხერხდა")
            }
        }
    }

    private suspend fun pollHybridCycle(
        generation: ToyotaHybridGeneration,
        previous: HybridBatterySnapshot?,
        dtcBlocks: Map<Int, String>,
        spec: com.example.data.obd.ToyotaHybridPidSpec
    ): HybridBatterySnapshot? {
        return when (generation) {
            ToyotaHybridGeneration.GEN2_NHW20 -> {
                var voltages = previous?.blocks?.map { it.voltageV }.orEmpty()
                var resistances = previous?.blocks?.mapNotNull { it.internalResistanceMohm }.orEmpty()
                var soc = previous?.socPercent
                var current = previous?.hvCurrentAmps
                var intake = previous?.intakeAirTempC
                var t1 = previous?.temp1C
                var t2 = previous?.temp2C
                var t3 = previous?.temp3C
                var fanLevel = previous?.fanSpeedMode
                var fanVolts = previous?.fanMotorVoltageV
                var chargeLim = previous?.chargeLimitKw
                var dischargeLim = previous?.dischargeLimitKw
                var anyFresh = false

                obdManager.executeCanCommand("7E3", "7EB", "21CE").getOrNull()?.let { raw ->
                    ToyotaHybridBatteryEngine.reassembleIsoTpPayload(raw, "61CE", "7EB")
                        ?.let { ToyotaHybridBatteryEngine.decodeGen2_21CE(it) }
                        ?.let { decoded ->
                            anyFresh = true
                            soc = decoded.socPercent
                            current = decoded.hvCurrentAmps
                            voltages = decoded.blockVoltages
                        }
                }

                obdManager.executeCanCommand("7E3", "7EB", "21CF").getOrNull()?.let { raw ->
                    ToyotaHybridBatteryEngine.reassembleIsoTpPayload(raw, "61CF", "7EB")
                        ?.let { ToyotaHybridBatteryEngine.decodeGen2_21CF(it) }
                        ?.let { decoded ->
                            anyFresh = true
                            decoded.intakeAirTempC?.let { intake = it }
                            decoded.fanMotorVoltageV?.let { fanVolts = it }
                            decoded.inferredFanLevel?.let { fanLevel = it }
                            decoded.chargeLimitKw?.let { chargeLim = it }
                            decoded.dischargeLimitKw?.let { dischargeLim = it }
                            decoded.temp1C?.let { t1 = it }
                            decoded.temp2C?.let { t2 = it }
                            decoded.temp3C?.let { t3 = it }
                        }
                }

                obdManager.executeCanCommand("7E3", "7EB", "21D0").getOrNull()?.let { raw ->
                    ToyotaHybridBatteryEngine.reassembleIsoTpPayload(raw, "61D0", "7EB")
                        ?.let { ToyotaHybridBatteryEngine.decodeGen2_21D0(it) }
                        ?.let { decoded ->
                            anyFresh = true
                            if (decoded.blockResistancesMohm.isNotEmpty()) {
                                resistances = decoded.blockResistancesMohm
                            }
                        }
                }

                if (!anyFresh) return null
                ToyotaHybridBatteryEngine.buildSnapshot(
                    generation = generation,
                    blockVoltages = voltages,
                    blockResistancesMohm = resistances,
                    socPercent = soc,
                    hvCurrentAmps = current,
                    intakeAirTempC = intake,
                    temp1C = t1,
                    temp2C = t2,
                    temp3C = t3,
                    fanSpeedMode = fanLevel,
                    fanMotorVoltageV = fanVolts,
                    chargeLimitKw = chargeLim,
                    dischargeLimitKw = dischargeLim,
                    dtcHighlightedBlocks = dtcBlocks,
                    spec = spec
                )
            }

            ToyotaHybridGeneration.GEN3_ZVW30_CT200H,
            ToyotaHybridGeneration.GEN4_CAMRY_RAV4 -> {
                var voltages = previous?.blocks?.map { it.voltageV }.orEmpty()
                var resistances = previous?.blocks?.mapNotNull { it.internalResistanceMohm }.orEmpty()
                var soc = previous?.socPercent
                var current = previous?.hvCurrentAmps
                var intake = previous?.intakeAirTempC
                var t1 = previous?.temp1C
                var t2 = previous?.temp2C
                var t3 = previous?.temp3C
                var fanLevel = previous?.fanSpeedMode
                var chargeLim = previous?.chargeLimitKw
                var dischargeLim = previous?.dischargeLimitKw
                var anyFresh = false

                obdManager.executeCanCommand("7E2", "7EA", "2181").getOrNull()?.let { raw ->
                    ToyotaHybridBatteryEngine.reassembleIsoTpPayload(raw, "6181", "7EA")
                        ?.let { ToyotaHybridBatteryEngine.decodeGen34_2181(it, generation.maxBlockCount) }
                        ?.takeIf { it.isNotEmpty() }
                        ?.let { decoded ->
                            anyFresh = true
                            voltages = decoded
                        }
                }

                obdManager.executeCanCommand("7E2", "7EA", "2187").getOrNull()?.let { raw ->
                    ToyotaHybridBatteryEngine.reassembleIsoTpPayload(raw, "6187", "7EA")
                        ?.let { ToyotaHybridBatteryEngine.decodeGen34_2187(it) }
                        ?.let { decoded ->
                            anyFresh = true
                            decoded.intakeAirTempC?.let { intake = it }
                            decoded.temp1C?.let { t1 = it }
                            decoded.temp2C?.let { t2 = it }
                            decoded.temp3C?.let { t3 = it }
                        }
                }

                obdManager.executeCanCommand("7E2", "7EA", "2195").getOrNull()?.let { raw ->
                    ToyotaHybridBatteryEngine.reassembleIsoTpPayload(raw, "6195", "7EA")
                        ?.let { ToyotaHybridBatteryEngine.decodeGen34_2195(it, voltages.size.coerceAtLeast(generation.defaultBlockCount)) }
                        ?.takeIf { it.isNotEmpty() }
                        ?.let { decoded ->
                            anyFresh = true
                            resistances = decoded
                        }
                }

                // Some RAV4 Hybrid Gen 4 calibrations report internal resistances on 7E3 Mode 21D0
                if (generation == ToyotaHybridGeneration.GEN4_CAMRY_RAV4 && resistances.isEmpty()) {
                    obdManager.executeCanCommand("7E3", "7EB", "21D0").getOrNull()?.let { raw ->
                        ToyotaHybridBatteryEngine.reassembleIsoTpPayload(raw, "61D0", "7EB")
                            ?.let { ToyotaHybridBatteryEngine.decodeGen2_21D0(it) }
                            ?.takeIf { it.blockResistancesMohm.isNotEmpty() }
                            ?.let { decoded ->
                                anyFresh = true
                                resistances = decoded.blockResistancesMohm
                            }
                    }
                }

                obdManager.executeCanCommand("7E2", "7EA", "2198").getOrNull()?.let { raw ->
                    ToyotaHybridBatteryEngine.reassembleIsoTpPayload(raw, "6198", "7EA")
                        ?.let { ToyotaHybridBatteryEngine.decodeGen34_2198(it) }
                        ?.let { decoded ->
                            anyFresh = true
                            current = decoded.hvCurrentAmps
                            decoded.chargeLimitKw?.let { chargeLim = it }
                            decoded.dischargeLimitKw?.let { dischargeLim = it }
                        }
                }

                obdManager.executeCanCommand("7E2", "7EA", "2101").getOrNull()?.let { raw ->
                    ToyotaHybridBatteryEngine.reassembleIsoTpPayload(raw, "6101", "7EA")
                        ?.let { ToyotaHybridBatteryEngine.decodeGen34_2101(it) }
                        ?.let { decoded ->
                            anyFresh = true
                            soc = decoded
                        }
                }

                obdManager.executeCanCommand("7E2", "7EA", "219B").getOrNull()?.let { raw ->
                    ToyotaHybridBatteryEngine.reassembleIsoTpPayload(raw, "619B", "7EA")
                        ?.let { ToyotaHybridBatteryEngine.decodeGen34_219B(it) }
                        ?.let { decoded ->
                            anyFresh = true
                            fanLevel = decoded
                        }
                }

                if (!anyFresh) return null
                ToyotaHybridBatteryEngine.buildSnapshot(
                    generation = generation,
                    blockVoltages = voltages,
                    blockResistancesMohm = resistances,
                    socPercent = soc,
                    hvCurrentAmps = current,
                    intakeAirTempC = intake,
                    temp1C = t1,
                    temp2C = t2,
                    temp3C = t3,
                    fanSpeedMode = fanLevel,
                    chargeLimitKw = chargeLim,
                    dischargeLimitKw = dischargeLim,
                    dtcHighlightedBlocks = dtcBlocks,
                    spec = spec
                )
            }
        }
    }

    private fun collectHighlightedHybridDtcBlocks(
        vehicle: VehicleEntity?,
        spec: com.example.data.obd.ToyotaHybridPidSpec
    ): Map<Int, String> {
        val codes = LinkedHashSet<String>()
        codes.addAll(obdState.value.lastReadStoredCodes)
        codes.addAll(obdState.value.lastReadPendingCodes)
        val draft = _scannerDraft.value
        codes.addAll(TeslaAlertsKnowledgeBase.extractDiagnosticCodes("${draft.manualCodes} ${draft.userNotes}"))
        if (vehicle != null && vehicle.id > 0L) {
            allScans.value
                .firstOrNull { it.vehicleId == vehicle.id }
                ?.let { latest ->
                    codes.addAll(TeslaAlertsKnowledgeBase.extractDiagnosticCodes(latest.manualCodes))
                    runCatching { DiagnosticJsonCodec.decodeAnalysis(latest.analysisJson).detectedCodes }
                        .getOrDefault(emptyList())
                        .forEach { codes.add(it) }
                }
        }
        return ToyotaHybridBatteryEngine.resolveHighlightedDtcBlocks(codes, spec)
    }

    private fun stopHybridJobsInternal() {
        hybridPollingJob?.cancel()
        hybridPollingJob = null
        hybridKeepAliveJob?.cancel()
        hybridKeepAliveJob = null
        hybridFanControlJob?.cancel()
        hybridFanControlJob = null
    }

    companion object {
        const val NO_VEHICLE_SELECTED_ID = 0L
    }
}
