package com.example.data

import android.content.Context
import android.net.Uri
import com.example.BuildConfig
import com.example.data.local.AppSettings
import com.example.data.local.DiagnosticScanEntity
import com.example.data.local.ExternalCodeDatabaseManager
import com.example.data.local.LoadedCodeDatabaseInfo
import com.example.data.local.OfflineCodeMatch
import com.example.data.local.OfflineLookupBundle
import com.example.data.local.PreferencesRepository
import com.example.data.local.TScannerDao
import com.example.data.local.TScannerDatabase
import com.example.data.local.TeslaAlertsKnowledgeBase
import com.example.data.local.VehicleEntity
import com.example.data.model.DecodedVehicleDraft
import com.example.data.model.DiagnosticJsonCodec
import com.example.data.model.FollowUpEntry
import com.example.data.model.ScanStatus
import com.example.data.model.UpdateCheckResult
import com.example.data.model.VehicleBrandCatalog
import com.example.data.model.VehicleBrandOption
import com.example.data.remote.GeminiRestService
import com.example.data.remote.GitHubReleasesService
import com.example.data.remote.NhtsaService
import com.example.data.util.BackupManager
import com.example.data.util.ChangelogParser
import com.example.data.util.ImageStorageHelper
import com.example.data.util.ImportSummary
import com.example.data.util.TeslaVinDecoder
import kotlinx.coroutines.flow.Flow
import java.io.File
import java.util.UUID

class TScannerRepository(context: Context) {

    private val appContext = context.applicationContext
    private val dao: TScannerDao = TScannerDatabase.getInstance(appContext).tScannerDao()
    val preferences = PreferencesRepository(appContext)
    private val nhtsaService = NhtsaService()
    private val geminiService = GeminiRestService()
    private val gitHubService = GitHubReleasesService()
    val imageHelper = ImageStorageHelper(appContext)
    val alertsKnowledgeBase = TeslaAlertsKnowledgeBase(appContext)
    val externalDbManager = ExternalCodeDatabaseManager(appContext)
    private val backupManager = BackupManager(appContext, dao)

    val vehiclesFlow: Flow<List<VehicleEntity>> = dao.observeAllVehicles()
    val allScansFlow: Flow<List<DiagnosticScanEntity>> = dao.observeAllScans()
    val settingsFlow: Flow<AppSettings> = preferences.settingsFlow

    suspend fun scanAndLoadCodeDatabases(): List<LoadedCodeDatabaseInfo> {
        val settings = preferences.getSettingsSnapshot()
        val teslaCount = alertsKnowledgeBase.totalCodesCount()
        return externalDbManager.scanAndLoadAll(
            treeUriString = settings.externalDbFolderUri,
            bundledTeslaCodeCount = teslaCount
        )
    }

    suspend fun selectExternalDbFolder(treeUri: Uri): Pair<String, List<LoadedCodeDatabaseInfo>> {
        val label = externalDbManager.persistFolderPermission(treeUri)
        preferences.saveExternalDbFolder(treeUri.toString(), label)
        val list = scanAndLoadCodeDatabases()
        return label to list
    }

    suspend fun importExternalCodeDatabase(
        sourceUri: Uri,
        brandOption: VehicleBrandOption
    ): Pair<LoadedCodeDatabaseInfo, List<LoadedCodeDatabaseInfo>> {
        val settings = preferences.getSettingsSnapshot()
        val teslaCount = alertsKnowledgeBase.totalCodesCount()
        val imported = externalDbManager.importJsonFile(
            sourceUri = sourceUri,
            brandOption = brandOption,
            treeUriString = settings.externalDbFolderUri,
            bundledTeslaCodeCount = teslaCount
        )
        return imported to externalDbManager.getLoadedDatabasesSnapshot()
    }

    suspend fun deleteExternalCodeDatabase(info: LoadedCodeDatabaseInfo): List<LoadedCodeDatabaseInfo> {
        val settings = preferences.getSettingsSnapshot()
        val teslaCount = alertsKnowledgeBase.totalCodesCount()
        return externalDbManager.deleteDatabase(
            info = info,
            treeUriString = settings.externalDbFolderUri,
            bundledTeslaCodeCount = teslaCount
        )
    }

    suspend fun lookupOfflineDiagnostics(
        rawText: String,
        vehicle: VehicleEntity?
    ): OfflineLookupBundle {
        val extracted = TeslaAlertsKnowledgeBase.extractDiagnosticCodes(rawText)
        return lookupOfflineDiagnosticsInternal(
            rawText = rawText,
            codes = extracted,
            vehicle = vehicle
        )
    }

    suspend fun lookupOfflineDiagnosticsForCodes(
        codes: Collection<String>,
        vehicle: VehicleEntity?,
        extraRawText: String = ""
    ): OfflineLookupBundle {
        return lookupOfflineDiagnosticsInternal(
            rawText = extraRawText,
            codes = codes,
            vehicle = vehicle
        )
    }

    private suspend fun lookupOfflineDiagnosticsInternal(
        rawText: String,
        codes: Collection<String>,
        vehicle: VehicleEntity?
    ): OfflineLookupBundle {
        val settings = preferences.getSettingsSnapshot()
        val teslaCodeCount = alertsKnowledgeBase.totalCodesCount()
        externalDbManager.ensureLoaded(
            treeUriString = settings.externalDbFolderUri,
            bundledTeslaCodeCount = teslaCodeCount
        )

        val includeBundledTesla = vehicle == null || vehicle.isTesla()
        val teslaBundle = if (includeBundledTesla) {
            alertsKnowledgeBase.lookupCodes(codes, vehicle)
        } else {
            val platformKey = TeslaAlertsKnowledgeBase.resolveVehiclePlatformKey(vehicle)
            OfflineLookupBundle(
                platformKey = platformKey,
                platformLabelKa = TeslaAlertsKnowledgeBase.resolvePlatformLabelKa(platformKey),
                voltageArchitecture = TeslaAlertsKnowledgeBase.resolveVoltageArchitecture(vehicle),
                totalCodesInDb = 0
            )
        }

        val externalResult = externalDbManager.lookupExternal(
            rawText = rawText,
            explicitCodes = codes,
            vehicle = vehicle
        )

        val seenCodes = LinkedHashSet<String>()
        val mergedMatches = mutableListOf<OfflineCodeMatch>()

        // Combine Tesla bundled KB (when Tesla or unselected) + Generic OBD2 + brand bundled/external DBs
        val orderedLists = if (includeBundledTesla) {
            listOf(teslaBundle.matches, externalResult.matches)
        } else {
            listOf(externalResult.matches)
        }

        orderedLists.forEach { list ->
            list.forEach { match ->
                val key = match.entry.code.uppercase()
                if (seenCodes.add(key)) {
                    mergedMatches.add(match)
                }
            }
        }

        val mergedPatterns = (teslaBundle.matchedPatterns + externalResult.matchedPatterns)
            .distinctBy { it.patternId.ifBlank { it.titleKa } }

        return teslaBundle.copy(
            matches = mergedMatches,
            matchedPatterns = mergedPatterns,
            totalCodesInDb = teslaBundle.totalCodesInDb + externalResult.totalExternalCodes
        )
    }

    suspend fun decodeVinProfile(rawVin: String): DecodedVehicleDraft {
        val vin = TeslaVinDecoder.normalizeVin(rawVin)
        val nhtsaResult = nhtsaService.decodeVin(vin)
        val settings = preferences.getSettingsSnapshot()

        if (settings.geminiApiKey.isNotBlank() && TeslaVinDecoder.isValidVinFormat(vin)) {
            return runCatching {
                geminiService.enrichTeslaProfileFromVin(
                    apiKey = settings.geminiApiKey,
                    preferredModel = settings.aiModel,
                    vin = vin,
                    baseDraft = nhtsaResult.draft,
                    nhtsaSummary = nhtsaResult.rawSummary
                )
            }.getOrElse {
                nhtsaResult.draft.copy(
                    sourceNote = "${nhtsaResult.draft.sourceNote} (AI დაზუსტება გამოტოვებულია)"
                )
            }
        }
        return nhtsaResult.draft
    }

    suspend fun saveVehicle(draft: DecodedVehicleDraft, existingId: Long = 0L): Long {
        val vin = TeslaVinDecoder.normalizeVin(draft.vin)
        require(vin.length == 17) { "VIN კოდი უნდა შედგებოდეს ზუსტად 17 სიმბოლოსგან." }

        val existingByVin = dao.getVehicleByVin(vin)
        val now = System.currentTimeMillis()
        val resolvedBrand = VehicleBrandCatalog.inferBrand(
            explicitBrand = draft.brand,
            model = draft.model,
            vin = vin
        )
        val cleanModel = draft.model.trim().ifBlank { resolvedBrand }
        val cleanYear = draft.year.trim().ifBlank { "უცნობი" }
        val defaultName = if (cleanModel.startsWith(resolvedBrand, ignoreCase = true)) {
            "$cleanModel $cleanYear".trim()
        } else {
            "$resolvedBrand $cleanModel $cleanYear".trim()
        }

        val entity = VehicleEntity(
            id = if (existingId > 0L) existingId else (existingByVin?.id ?: 0L),
            vin = vin,
            brand = resolvedBrand,
            customName = draft.customName.trim().ifBlank { defaultName },
            model = cleanModel,
            year = cleanYear,
            trim = draft.trim.trim().ifBlank { "Standard" },
            drivetrain = draft.drivetrain.trim().ifBlank { "AWD" },
            heatPump = draft.heatPump.trim().ifBlank { "დაუზუსტებელი" },
            hvBatteryType = draft.hvBatteryType.trim().ifBlank {
                if (resolvedBrand.equals(VehicleBrandCatalog.BRAND_TESLA, ignoreCase = true)) "ლითიუმ-იონური" else "დაუზუსტებელი"
            },
            lvBatteryType = draft.lvBatteryType.trim().ifBlank {
                if (resolvedBrand.equals(VehicleBrandCatalog.BRAND_TESLA, ignoreCase = true)) "12V / 16V" else "12V"
            },
            factory = draft.factory.trim(),
            ignoredCodesJson = existingByVin?.ignoredCodesJson ?: "[]",
            createdAt = existingByVin?.createdAt ?: now,
            updatedAt = now
        )

        val savedId = if (entity.id > 0L) {
            dao.updateVehicle(entity)
            entity.id
        } else {
            dao.insertVehicle(entity)
        }
        preferences.setActiveVehicleId(savedId)
        return savedId
    }

    suspend fun deleteVehicle(vehicleId: Long) {
        dao.deleteVehicleById(vehicleId)
    }

    suspend fun addIgnoredCode(vehicleId: Long, code: String) {
        val vehicle = dao.getVehicleById(vehicleId) ?: return
        val normalized = code.trim()
        if (normalized.isBlank()) return
        val current = vehicle.ignoredCodes().toMutableList()
        if (current.none { it.equals(normalized, ignoreCase = true) }) {
            current.add(normalized)
            dao.updateIgnoredCodes(vehicleId, DiagnosticJsonCodec.encodeStringList(current))
        }
    }

    suspend fun removeIgnoredCode(vehicleId: Long, code: String) {
        val vehicle = dao.getVehicleById(vehicleId) ?: return
        val updated = vehicle.ignoredCodes().filterNot { it.equals(code.trim(), ignoreCase = true) }
        dao.updateIgnoredCodes(vehicleId, DiagnosticJsonCodec.encodeStringList(updated))
    }

    suspend fun runMultimodalDiagnostic(
        vehicle: VehicleEntity,
        photoPaths: List<String>,
        manualCodes: String,
        userNotes: String
    ): DiagnosticScanEntity {
        val settings = preferences.getSettingsSnapshot()
        require(settings.geminiApiKey.isNotBlank()) {
            "AI დიაგნოსტიკისთვის შეიყვანეთ Gemini API გასაღები პარამეტრებში."
        }
        require(photoPaths.isNotEmpty() || manualCodes.isNotBlank() || userNotes.isNotBlank()) {
            "ატვირთეთ მინიმუმ ერთი ფოტო ან ჩაწერეთ შეცდომის კოდი / შენიშვნა."
        }

        val isOneTimeSession = vehicle.id <= 0L
        val previousScan = if (isOneTimeSession) null else dao.getLatestScanForVehicle(vehicle.id)
        val photoFiles = photoPaths.map { File(it) }.filter { it.exists() }
        val ignoredCodes = vehicle.ignoredCodes()
        val offlineBundle = lookupOfflineDiagnostics(
            rawText = "$manualCodes $userNotes",
            vehicle = vehicle
        )
        val compactKnowledgeContext = TeslaAlertsKnowledgeBase.buildCompactGeminiContext(
            bundle = offlineBundle,
            vehicle = vehicle
        )

        val result = geminiService.analyzeDiagnostics(
            apiKey = settings.geminiApiKey,
            preferredModel = settings.aiModel,
            vehicle = vehicle,
            photoFiles = photoFiles,
            manualCodes = manualCodes.trim(),
            userNotes = userNotes.trim(),
            previousScan = previousScan,
            ignoredCodes = ignoredCodes,
            offlineKnowledgeContext = compactKnowledgeContext
        )

        val now = System.currentTimeMillis()
        val scanEntity = DiagnosticScanEntity(
            id = if (isOneTimeSession) -now else 0L,
            vehicleId = vehicle.id,
            vin = vehicle.vin,
            timestamp = now,
            manualCodes = manualCodes.trim(),
            userNotes = userNotes.trim(),
            photoPathsJson = DiagnosticJsonCodec.encodeStringList(photoPaths),
            analysisJson = DiagnosticJsonCodec.encodeAnalysis(result),
            status = ScanStatus.OBSERVED.storageKey,
            followUpsJson = "[]"
        )

        if (isOneTimeSession) {
            return scanEntity
        }

        val insertedId = dao.insertScan(scanEntity)
        return scanEntity.copy(id = insertedId)
    }

    suspend fun saveHybridBatterySnapshot(
        vehicle: VehicleEntity,
        snapshot: com.example.data.obd.HybridBatterySnapshot
    ): DiagnosticScanEntity {
        val analysis = com.example.data.obd.ToyotaHybridBatteryEngine.buildSnapshotDiagnosticResult(
            snapshot = snapshot,
            vehicle = vehicle
        )
        val isOneTimeSession = vehicle.id <= 0L
        val now = snapshot.timestamp
        val notesSummary = buildString {
            append("HV ბატარეის ტესტი (${snapshot.generation.shortChipLabelKa})")
            snapshot.deltaVoltageV?.let { append(" • ΔV=${String.format(java.util.Locale.US, "%.2fV", it)}") }
            snapshot.socPercent?.let { append(" • SOC=${String.format(java.util.Locale.US, "%.0f%%", it)}") }
            snapshot.packVoltageV?.let { append(" • Pack=${String.format(java.util.Locale.US, "%.1fV", it)}") }
            snapshot.maxBatteryTempC?.let { append(" • Tmax=${String.format(java.util.Locale.US, "%.1f°C", it)}") }
        }
        val scanEntity = DiagnosticScanEntity(
            id = if (isOneTimeSession) -now else 0L,
            vehicleId = vehicle.id,
            vin = vehicle.vin,
            timestamp = now,
            manualCodes = analysis.detectedCodes.joinToString(", "),
            userNotes = notesSummary,
            photoPathsJson = "[]",
            analysisJson = DiagnosticJsonCodec.encodeAnalysis(analysis),
            status = ScanStatus.OBSERVED.storageKey,
            followUpsJson = "[]"
        )

        if (isOneTimeSession) {
            return scanEntity
        }

        val insertedId = dao.insertScan(scanEntity)
        return scanEntity.copy(id = insertedId)
    }

    suspend fun updateScanStatus(scanId: Long, status: ScanStatus) {
        dao.updateScanStatus(scanId, status.storageKey)
    }

    suspend fun deleteScan(scanId: Long) {
        val scan = dao.getScanById(scanId)
        scan?.photoPaths()?.forEach { imageHelper.deletePhotoFile(it) }
        dao.deleteScanById(scanId)
    }

    suspend fun askSecondOpinion(scanId: Long, question: String): FollowUpEntry {
        val settings = preferences.getSettingsSnapshot()
        require(settings.geminiApiKey.isNotBlank()) {
            "„მეორე აზრის“ მისაღებად შეიყვანეთ Gemini API გასაღები პარამეტრებში."
        }
        val scan = dao.getScanById(scanId) ?: throw IllegalStateException("სკანირება ვერ მოიძებნა.")
        val vehicle = dao.getVehicleById(scan.vehicleId) ?: throw IllegalStateException("ავტომობილი ვერ მოიძებნა.")
        val (updatedScan, entry) = runSecondOpinionForEntities(
            apiKey = settings.geminiApiKey,
            preferredModel = settings.aiModel,
            vehicle = vehicle,
            scan = scan,
            question = question
        )
        dao.updateScanFollowUps(scanId, updatedScan.followUpsJson)
        return entry
    }

    suspend fun askSecondOpinionEphemeral(
        vehicle: VehicleEntity,
        scan: DiagnosticScanEntity,
        question: String
    ): Pair<DiagnosticScanEntity, FollowUpEntry> {
        val settings = preferences.getSettingsSnapshot()
        require(settings.geminiApiKey.isNotBlank()) {
            "„მეორე აზრის“ მისაღებად შეიყვანეთ Gemini API გასაღები პარამეტრებში."
        }
        return runSecondOpinionForEntities(
            apiKey = settings.geminiApiKey,
            preferredModel = settings.aiModel,
            vehicle = vehicle,
            scan = scan,
            question = question
        )
    }

    private suspend fun runSecondOpinionForEntities(
        apiKey: String,
        preferredModel: String,
        vehicle: VehicleEntity,
        scan: DiagnosticScanEntity,
        question: String
    ): Pair<DiagnosticScanEntity, FollowUpEntry> {
        val existing = scan.followUps()
        val parsedScanCodes = runCatching {
            DiagnosticJsonCodec.decodeAnalysis(scan.analysisJson).detectedCodes
        }.getOrDefault(emptyList())
        val rawCombined = "${scan.manualCodes} $question"
        val extractedFromText = TeslaAlertsKnowledgeBase.extractDiagnosticCodes(rawCombined)
        val offlineBundle = lookupOfflineDiagnosticsForCodes(
            codes = (parsedScanCodes + extractedFromText).distinct(),
            vehicle = vehicle,
            extraRawText = rawCombined
        )
        val compactKnowledgeContext = TeslaAlertsKnowledgeBase.buildCompactGeminiContext(
            bundle = offlineBundle,
            vehicle = vehicle
        )

        val answer = geminiService.askSecondOpinion(
            apiKey = apiKey,
            preferredModel = preferredModel,
            vehicle = vehicle,
            scan = scan,
            existingFollowUps = existing,
            userQuestion = question.trim(),
            offlineKnowledgeContext = compactKnowledgeContext
        )

        val entry = FollowUpEntry(
            id = UUID.randomUUID().toString(),
            question = question.trim(),
            answer = answer,
            timestamp = System.currentTimeMillis()
        )
        val updated = existing + entry
        val updatedScan = scan.copy(followUpsJson = DiagnosticJsonCodec.encodeFollowUps(updated))
        return updatedScan to entry
    }

    suspend fun checkGitHubUpdates(): UpdateCheckResult {
        val settings = preferences.getSettingsSnapshot()
        val currentVersion = BuildConfig.VERSION_NAME
        return runCatching {
            val releases = gitHubService.fetchRecentReleases(settings.githubRepo)
            if (releases.isNotEmpty()) {
                preferences.saveCachedReleases(releases)
            }
            val latest = releases.firstOrNull()
            val updateAvailable = latest != null && ChangelogParser.isNewerVersion(latest.tagName, currentVersion)
            UpdateCheckResult(
                currentVersion = currentVersion,
                latestRelease = latest,
                recentReleases = releases,
                isUpdateAvailable = updateAvailable,
                fromCache = false
            )
        }.getOrElse { error ->
            val cached = preferences.getCachedReleases()
            val latest = cached.firstOrNull()
            val updateAvailable = latest != null && ChangelogParser.isNewerVersion(latest.tagName, currentVersion)
            UpdateCheckResult(
                currentVersion = currentVersion,
                latestRelease = latest,
                recentReleases = cached,
                isUpdateAvailable = updateAvailable,
                fromCache = true,
                errorMessage = error.localizedMessage ?: "განახლებების შემოწმება ვერ მოხერხდა"
            )
        }
    }

    suspend fun downloadLatestApk(
        apkUrl: String,
        onProgress: (downloadedBytes: Long, totalBytes: Long, percent: Int) -> Unit
    ): File {
        val targetFile = com.example.data.util.ApkInstaller.getTargetApkFile(appContext)
        return gitHubService.downloadApk(
            apkUrl = apkUrl,
            targetFile = targetFile,
            onProgress = onProgress
        )
    }

    suspend fun exportBackupToUri(uri: Uri): Int = backupManager.exportToUri(uri)

    suspend fun importBackupFromUri(uri: Uri): ImportSummary = backupManager.importFromUri(uri)
}
