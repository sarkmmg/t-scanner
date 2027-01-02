package com.example.data.local

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.DocumentsContract
import android.util.Log
import com.example.data.model.VehicleBrandCatalog
import com.example.data.model.VehicleBrandOption
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import org.json.JSONTokener
import java.io.File

private const val TAG = "ExternalCodeDbMgr"
private const val INTERNAL_DB_DIR_NAME = "code_databases"

data class BundledAssetDatabaseSpec(
    val assetFileName: String,
    val brandName: String,
    val brandSlug: String,
    val isGenericObd2: Boolean = false,
    val handledByTeslaKb: Boolean = false
)

data class LoadedCodeDatabaseInfo(
    val id: String,
    val brandName: String,
    val brandSlug: String,
    val fileName: String,
    val codeCount: Int,
    val isBundled: Boolean,
    val isGenericObd2: Boolean,
    val isInExternalFolder: Boolean,
    val documentUri: String? = null,
    val internalFilePath: String? = null
)

data class ParsedExternalCodeDatabase(
    val brandName: String,
    val brandSlug: String,
    val fileName: String,
    val byCode: Map<String, TeslaAlertEntry>,
    val ecuRegistry: Map<String, EcuRegistryEntry>,
    val patterns: List<DiagnosticPatternEntry>,
    val isBundled: Boolean = false,
    val schemaVersion: String = "2.0.0"
) {
    val codeCount: Int get() = byCode.size
}

data class ExternalLookupResult(
    val matches: List<OfflineCodeMatch> = emptyList(),
    val matchedPatterns: List<DiagnosticPatternEntry> = emptyList(),
    val totalExternalCodes: Int = 0
)

class ExternalCodeDatabaseManager(private val appContext: Context) {

    private val mutex = Mutex()

    @Volatile
    private var hasScannedOnce: Boolean = false

    @Volatile
    private var loadedDatabases: List<LoadedCodeDatabaseInfo> = emptyList()

    @Volatile
    private var parsedById: Map<String, ParsedExternalCodeDatabase> = emptyMap()

    fun getLoadedDatabasesSnapshot(): List<LoadedCodeDatabaseInfo> = loadedDatabases

    fun persistFolderPermission(treeUri: Uri): String {
        val flags = Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
        runCatching {
            appContext.contentResolver.takePersistableUriPermission(treeUri, flags)
        }.onFailure { err ->
            Log.w(TAG, "Persistable URI permission warning: ${err.message}")
        }
        return extractFriendlyFolderLabel(treeUri)
    }

    suspend fun ensureLoaded(
        treeUriString: String?,
        bundledTeslaCodeCount: Int
    ): List<LoadedCodeDatabaseInfo> {
        if (hasScannedOnce) return loadedDatabases
        return scanAndLoadAll(treeUriString, bundledTeslaCodeCount)
    }

    suspend fun scanAndLoadAll(
        treeUriString: String?,
        bundledTeslaCodeCount: Int
    ): List<LoadedCodeDatabaseInfo> = mutex.withLock {
        withContext(Dispatchers.IO) {
            val newParsed = LinkedHashMap<String, ParsedExternalCodeDatabase>()
            val newInfos = mutableListOf<LoadedCodeDatabaseInfo>()
            val seenCanonicalNames = HashSet<String>()

            // 1. External SAF folder JSONs (highest precedence — survive uninstall/reinstall)
            val cleanTreeUri = treeUriString?.trim().orEmpty()
            if (cleanTreeUri.isNotBlank()) {
                val treeUri = runCatching { Uri.parse(cleanTreeUri) }.getOrNull()
                if (treeUri != null) {
                    val safDocs = listJsonDocumentsInTree(treeUri)
                    safDocs.forEach { doc ->
                        val rawJson = readTextFromUri(doc.documentUri) ?: return@forEach
                        val (resolvedBrandName, resolvedBrandSlug) = resolveBrandForFileName(doc.displayName)
                        val parsed = runCatching {
                            parseExternalJson(
                                rawJson = rawJson,
                                brandName = resolvedBrandName,
                                brandSlug = resolvedBrandSlug,
                                fileName = doc.displayName,
                                isBundled = false
                            )
                        }.onFailure { err ->
                            Log.w(TAG, "Skipping unreadable SAF JSON ${doc.displayName}: ${err.message}")
                        }.getOrNull() ?: return@forEach

                        if (parsed.codeCount == 0) return@forEach
                        val id = "saf_${doc.displayName.lowercase()}"
                        seenCanonicalNames.add(doc.displayName.lowercase())
                        newParsed[id] = parsed
                        newInfos.add(
                            LoadedCodeDatabaseInfo(
                                id = id,
                                brandName = parsed.brandName,
                                brandSlug = parsed.brandSlug,
                                fileName = doc.displayName,
                                codeCount = parsed.codeCount,
                                isBundled = false,
                                isGenericObd2 = parsed.brandSlug == VehicleBrandCatalog.GENERIC_OBD2_OPTION.slug,
                                isInExternalFolder = true,
                                documentUri = doc.documentUri.toString()
                            )
                        )
                    }
                }
            }

            // 2. Local imported fallback JSONs not already shadowed by the SAF folder
            val internalDir = getInternalDbDir()
            internalDir.listFiles { file ->
                file.isFile && file.name.endsWith(".json", ignoreCase = true)
            }?.sortedBy { it.name.lowercase() }?.forEach { file ->
                if (file.name.lowercase() in seenCanonicalNames) return@forEach
                val rawJson = runCatching { file.readText(Charsets.UTF_8) }.getOrNull() ?: return@forEach
                val (resolvedBrandName, resolvedBrandSlug) = resolveBrandForFileName(file.name)
                val parsed = runCatching {
                    parseExternalJson(
                        rawJson = rawJson,
                        brandName = resolvedBrandName,
                        brandSlug = resolvedBrandSlug,
                        fileName = file.name,
                        isBundled = false
                    )
                }.onFailure { err ->
                    Log.w(TAG, "Skipping unreadable internal JSON ${file.name}: ${err.message}")
                }.getOrNull() ?: return@forEach

                if (parsed.codeCount == 0) return@forEach
                val id = "local_${file.name.lowercase()}"
                seenCanonicalNames.add(file.name.lowercase())
                newParsed[id] = parsed
                newInfos.add(
                    LoadedCodeDatabaseInfo(
                        id = id,
                        brandName = parsed.brandName,
                        brandSlug = parsed.brandSlug,
                        fileName = file.name,
                        codeCount = parsed.codeCount,
                        isBundled = false,
                        isGenericObd2 = parsed.brandSlug == VehicleBrandCatalog.GENERIC_OBD2_OPTION.slug,
                        isInExternalFolder = false,
                        internalFilePath = file.absolutePath
                    )
                )
            }

            // 3. All 5 bundled offline databases in app/src/main/assets/
            //    (generic_obd2_ka.json, tesla_master_alerts_ka.json, bmw_alerts_ka.json,
            //     mercedes_alerts_ka.json, toyota_alerts_ka.json)
            val handledAssetFiles = HashSet<String>()
            BUNDLED_ASSET_DATABASES.forEach { spec ->
                val lowerName = spec.assetFileName.lowercase()
                handledAssetFiles.add(lowerName)
                if (spec.handledByTeslaKb) {
                    if (bundledTeslaCodeCount > 0) {
                        newInfos.add(
                            LoadedCodeDatabaseInfo(
                                id = "bundled_tesla",
                                brandName = spec.brandName,
                                brandSlug = spec.brandSlug,
                                fileName = spec.assetFileName,
                                codeCount = bundledTeslaCodeCount,
                                isBundled = true,
                                isGenericObd2 = false,
                                isInExternalFolder = false
                            )
                        )
                    }
                    return@forEach
                }

                // Skip bundled copy only if user explicitly overrode the exact same filename externally
                if (lowerName in seenCanonicalNames) return@forEach

                val rawJson = readTextFromAsset(spec.assetFileName) ?: return@forEach
                val parsed = runCatching {
                    parseExternalJson(
                        rawJson = rawJson,
                        brandName = spec.brandName,
                        brandSlug = spec.brandSlug,
                        fileName = spec.assetFileName,
                        isBundled = true
                    )
                }.onFailure { err ->
                    Log.w(TAG, "Skipping unreadable bundled asset ${spec.assetFileName}: ${err.message}")
                }.getOrNull() ?: return@forEach

                if (parsed.codeCount == 0) return@forEach
                val id = "bundled_${spec.brandSlug}"
                seenCanonicalNames.add(lowerName)
                newParsed[id] = parsed
                newInfos.add(
                    LoadedCodeDatabaseInfo(
                        id = id,
                        brandName = spec.brandName,
                        brandSlug = spec.brandSlug,
                        fileName = spec.assetFileName,
                        codeCount = parsed.codeCount,
                        isBundled = true,
                        isGenericObd2 = spec.isGenericObd2,
                        isInExternalFolder = false
                    )
                )
            }

            // 4. Auto-discover any additional bundled *_alerts_ka.json / *obd2*.json placed in assets/
            val rootAssets = runCatching { appContext.assets.list("")?.toList().orEmpty() }.getOrDefault(emptyList())
            rootAssets.filter { assetName ->
                val lower = assetName.lowercase()
                lower.endsWith(".json") &&
                    lower !in handledAssetFiles &&
                    lower !in seenCanonicalNames &&
                    (lower.contains("_alerts") || lower.contains("obd2"))
            }.sorted().forEach { assetName ->
                val rawJson = readTextFromAsset(assetName) ?: return@forEach
                val (resolvedBrandName, resolvedBrandSlug) = resolveBrandForFileName(assetName)
                val parsed = runCatching {
                    parseExternalJson(
                        rawJson = rawJson,
                        brandName = resolvedBrandName,
                        brandSlug = resolvedBrandSlug,
                        fileName = assetName,
                        isBundled = true
                    )
                }.getOrNull() ?: return@forEach
                if (parsed.codeCount == 0) return@forEach
                val id = "bundled_${assetName.lowercase()}"
                newParsed[id] = parsed
                newInfos.add(
                    LoadedCodeDatabaseInfo(
                        id = id,
                        brandName = parsed.brandName,
                        brandSlug = parsed.brandSlug,
                        fileName = assetName,
                        codeCount = parsed.codeCount,
                        isBundled = true,
                        isGenericObd2 = parsed.brandSlug == VehicleBrandCatalog.GENERIC_OBD2_OPTION.slug,
                        isInExternalFolder = false
                    )
                )
            }

            val sortedInfos = newInfos.sortedWith(
                compareBy<LoadedCodeDatabaseInfo>(
                    { !it.isGenericObd2 },
                    { brandDisplayRank(it.brandSlug) },
                    { it.isBundled },
                    { it.brandName.lowercase() }
                )
            )
            parsedById = newParsed
            loadedDatabases = sortedInfos
            hasScannedOnce = true
            sortedInfos
        }
    }

    suspend fun importJsonFile(
        sourceUri: Uri,
        brandOption: VehicleBrandOption,
        treeUriString: String?,
        bundledTeslaCodeCount: Int
    ): LoadedCodeDatabaseInfo = withContext(Dispatchers.IO) {
        val rawJson = readTextFromUri(sourceUri)
            ?: throw IllegalStateException("არჩეული JSON ფაილის წაკითხვა ვერ მოხერხდა.")

        val canonicalName = brandOption.canonicalDbFileName
        val parsed = runCatching {
            parseExternalJson(
                rawJson = rawJson,
                brandName = brandOption.name,
                brandSlug = brandOption.slug,
                fileName = canonicalName,
                isBundled = false
            )
        }.getOrElse { err ->
            throw IllegalArgumentException("JSON ფაილის ფორმატი არასწორია: ${err.localizedMessage ?: "უცნობი შეცდომა"}")
        }

        if (parsed.codeCount == 0) {
            throw IllegalArgumentException("არჩეულ JSON ფაილში შეცდომის კოდები ვერ მოიძებნა.")
        }

        val cleanTreeUri = treeUriString?.trim().orEmpty()
        var savedInExternal = false
        var savedDocUri: String? = null
        var savedInternalPath: String? = null

        if (cleanTreeUri.isNotBlank()) {
            val treeUri = runCatching { Uri.parse(cleanTreeUri) }.getOrNull()
            if (treeUri != null) {
                val docUri = writeJsonToSafFolder(treeUri, canonicalName, rawJson)
                if (docUri != null) {
                    savedInExternal = true
                    savedDocUri = docUri.toString()
                }
            }
        }

        if (!savedInExternal) {
            val outFile = File(getInternalDbDir(), canonicalName)
            outFile.writeText(rawJson, Charsets.UTF_8)
            savedInternalPath = outFile.absolutePath
        } else {
            // Remove any older internal shadow file with the same name
            File(getInternalDbDir(), canonicalName).takeIf { it.exists() }?.delete()
        }

        val refreshed = scanAndLoadAll(treeUriString, bundledTeslaCodeCount)
        refreshed.firstOrNull {
            !it.isBundled && it.fileName.equals(canonicalName, ignoreCase = true)
        } ?: LoadedCodeDatabaseInfo(
            id = if (savedInExternal) "saf_${canonicalName.lowercase()}" else "local_${canonicalName.lowercase()}",
            brandName = brandOption.name,
            brandSlug = brandOption.slug,
            fileName = canonicalName,
            codeCount = parsed.codeCount,
            isBundled = false,
            isGenericObd2 = brandOption.isGenericObd2,
            isInExternalFolder = savedInExternal,
            documentUri = savedDocUri,
            internalFilePath = savedInternalPath
        )
    }

    suspend fun deleteDatabase(
        info: LoadedCodeDatabaseInfo,
        treeUriString: String?,
        bundledTeslaCodeCount: Int
    ): List<LoadedCodeDatabaseInfo> = withContext(Dispatchers.IO) {
        if (info.isBundled) return@withContext loadedDatabases

        info.documentUri?.takeIf { it.isNotBlank() }?.let { rawDocUri ->
            runCatching {
                DocumentsContract.deleteDocument(appContext.contentResolver, Uri.parse(rawDocUri))
            }.onFailure { err ->
                Log.w(TAG, "Failed to delete SAF document ${info.fileName}: ${err.message}")
            }
        }

        info.internalFilePath?.takeIf { it.isNotBlank() }?.let { path ->
            runCatching { File(path).delete() }
        }

        scanAndLoadAll(treeUriString, bundledTeslaCodeCount)
    }

    fun lookupExternal(
        rawText: String,
        explicitCodes: Collection<String>,
        vehicle: VehicleEntity?
    ): ExternalLookupResult = lookupFromParsedDatabases(
        allParsed = parsedById.values.toList(),
        rawText = rawText,
        explicitCodes = explicitCodes,
        vehicle = vehicle
    )

    private fun getInternalDbDir(): File {
        val dir = File(appContext.filesDir, INTERNAL_DB_DIR_NAME)
        if (!dir.exists()) dir.mkdirs()
        return dir
    }

    private fun readTextFromAsset(assetFileName: String): String? {
        return runCatching {
            appContext.assets.open(assetFileName).bufferedReader(Charsets.UTF_8).use { it.readText() }
        }.getOrNull()
    }

    private data class SafChildDoc(
        val documentId: String,
        val displayName: String,
        val documentUri: Uri
    )

    private fun listJsonDocumentsInTree(treeUri: Uri): List<SafChildDoc> {
        val result = mutableListOf<SafChildDoc>()
        val treeDocId = runCatching { DocumentsContract.getTreeDocumentId(treeUri) }.getOrNull()
            ?: return emptyList()
        val childrenUri = DocumentsContract.buildChildDocumentsUriUsingTree(treeUri, treeDocId)
        val projection = arrayOf(
            DocumentsContract.Document.COLUMN_DOCUMENT_ID,
            DocumentsContract.Document.COLUMN_DISPLAY_NAME,
            DocumentsContract.Document.COLUMN_MIME_TYPE
        )
        runCatching {
            appContext.contentResolver.query(childrenUri, projection, null, null, null)?.use { cursor ->
                val idCol = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_DOCUMENT_ID)
                val nameCol = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_DISPLAY_NAME)
                val mimeCol = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_MIME_TYPE)
                while (cursor.moveToNext()) {
                    val docId = if (idCol >= 0) cursor.getString(idCol).orEmpty() else continue
                    val displayName = if (nameCol >= 0) cursor.getString(nameCol).orEmpty() else continue
                    val mime = if (mimeCol >= 0) cursor.getString(mimeCol).orEmpty() else ""
                    if (mime == DocumentsContract.Document.MIME_TYPE_DIR) continue
                    if (!displayName.endsWith(".json", ignoreCase = true)) continue
                    val docUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, docId)
                    result.add(SafChildDoc(docId, displayName, docUri))
                }
            }
        }.onFailure { err ->
            Log.w(TAG, "Failed to list SAF tree documents: ${err.message}")
        }
        return result.sortedBy { it.displayName.lowercase() }
    }

    private fun writeJsonToSafFolder(treeUri: Uri, canonicalFileName: String, content: String): Uri? {
        return runCatching {
            val existing = listJsonDocumentsInTree(treeUri)
                .firstOrNull { it.displayName.equals(canonicalFileName, ignoreCase = true) }

            val targetDocUri = if (existing != null) {
                val deleted = runCatching {
                    DocumentsContract.deleteDocument(appContext.contentResolver, existing.documentUri)
                }.getOrDefault(false)
                if (deleted) {
                    val treeDocId = DocumentsContract.getTreeDocumentId(treeUri)
                    val parentDocUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, treeDocId)
                    DocumentsContract.createDocument(
                        appContext.contentResolver,
                        parentDocUri,
                        "application/json",
                        canonicalFileName
                    )
                } else {
                    existing.documentUri
                }
            } else {
                val treeDocId = DocumentsContract.getTreeDocumentId(treeUri)
                val parentDocUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, treeDocId)
                DocumentsContract.createDocument(
                    appContext.contentResolver,
                    parentDocUri,
                    "application/json",
                    canonicalFileName
                )
            } ?: return null

            appContext.contentResolver.openOutputStream(targetDocUri, "wt")?.use { out ->
                out.write(content.toByteArray(Charsets.UTF_8))
                out.flush()
            } ?: return null

            targetDocUri
        }.onFailure { err ->
            Log.e(TAG, "Failed writing $canonicalFileName to SAF folder", err)
        }.getOrNull()
    }

    private fun readTextFromUri(uri: Uri): String? {
        return runCatching {
            appContext.contentResolver.openInputStream(uri)?.bufferedReader(Charsets.UTF_8)?.use {
                it.readText()
            }
        }.onFailure { err ->
            Log.w(TAG, "Failed reading URI $uri: ${err.message}")
        }.getOrNull()
    }

    companion object {
        private val TOKEN_SPLIT_REGEX = Regex("""[\s,;:|/\\()\[\]{}<>"']+""")
        private val METADATA_KEYS = setOf(
            "version", "schema", "schema_version", "brand", "make", "metadata", "meta",
            "updated_at", "created_at", "total_codes", "language", "source", "ecu_registry",
            "diagnostic_patterns", "visual_guides", "model_year_index", "description", "title"
        )

        val BUNDLED_ASSET_DATABASES: List<BundledAssetDatabaseSpec> = listOf(
            BundledAssetDatabaseSpec(
                assetFileName = "generic_obd2_ka.json",
                brandName = VehicleBrandCatalog.BRAND_GENERIC_OBD2,
                brandSlug = VehicleBrandCatalog.GENERIC_OBD2_OPTION.slug,
                isGenericObd2 = true
            ),
            BundledAssetDatabaseSpec(
                assetFileName = "tesla_master_alerts_ka.json",
                brandName = VehicleBrandCatalog.BRAND_TESLA,
                brandSlug = "tesla",
                handledByTeslaKb = true
            ),
            BundledAssetDatabaseSpec(
                assetFileName = "bmw_alerts_ka.json",
                brandName = VehicleBrandCatalog.BRAND_BMW,
                brandSlug = "bmw"
            ),
            BundledAssetDatabaseSpec(
                assetFileName = "mercedes_alerts_ka.json",
                brandName = VehicleBrandCatalog.BRAND_MERCEDES,
                brandSlug = "mercedes"
            ),
            BundledAssetDatabaseSpec(
                assetFileName = "toyota_alerts_ka.json",
                brandName = "Toyota / Lexus",
                brandSlug = "toyota"
            ),
            BundledAssetDatabaseSpec(
                assetFileName = "hyundai_kia_alerts_ka.json",
                brandName = "Hyundai / Kia / Genesis",
                brandSlug = "hyundai_kia"
            )
        )

        private val HYUNDAI_GROUP_SLUGS = setOf("hyundai", "kia", "genesis", "hyundai_kia")
        private val TOYOTA_GROUP_SLUGS = setOf("toyota", "lexus")

        fun matchesBrandForLookup(dbBrandSlug: String, vehicleBrandSlug: String): Boolean {
            val dbSlug = dbBrandSlug.trim().lowercase()
            val vehSlug = vehicleBrandSlug.trim().lowercase()
            if (dbSlug == VehicleBrandCatalog.GENERIC_OBD2_OPTION.slug) return true
            if (dbSlug == vehSlug) return true
            // Toyota and Lexus share toyota_alerts_ka.json diagnostics & DTCs
            if (vehSlug in TOYOTA_GROUP_SLUGS && dbSlug in TOYOTA_GROUP_SLUGS) {
                return true
            }
            // Hyundai, Kia, and Genesis share hyundai_kia_alerts_ka.json diagnostics & DTCs
            if (vehSlug in HYUNDAI_GROUP_SLUGS && dbSlug in HYUNDAI_GROUP_SLUGS) {
                return true
            }
            return false
        }

        private fun brandDisplayRank(brandSlug: String): Int = when (brandSlug.lowercase()) {
            VehicleBrandCatalog.GENERIC_OBD2_OPTION.slug -> 0
            "tesla" -> 1
            "bmw" -> 2
            "mercedes" -> 3
            "toyota" -> 4
            "hyundai_kia", "hyundai", "kia", "genesis" -> 5
            else -> 10
        }

        private fun resolveBrandForFileName(fileName: String): Pair<String, String> {
            val inferred = VehicleBrandCatalog.inferBrandFromFileName(fileName)
            if (inferred != null) {
                val label = if (inferred.slug == "toyota") "Toyota / Lexus" else inferred.name
                return label to inferred.slug
            }
            val fallbackSlug = fileName.lowercase()
                .removeSuffix(".json")
                .removeSuffix("_alerts_ka")
                .removeSuffix("_ka")
                .replace(Regex("[^a-z0-9]+"), "_")
                .trim('_')
                .ifBlank { "custom" }
            val fallbackName = fallbackSlug.replace("_", " ").replaceFirstChar { it.uppercase() }
            return fallbackName to fallbackSlug
        }

        fun lookupFromParsedDatabases(
            allParsed: List<ParsedExternalCodeDatabase>,
            rawText: String,
            explicitCodes: Collection<String>,
            vehicle: VehicleEntity?
        ): ExternalLookupResult {
            if (allParsed.isEmpty()) return ExternalLookupResult()

            val vehicleBrandSlug = vehicle?.let { VehicleBrandCatalog.brandSlugFor(it.resolvedBrand()) }
            val genericSlug = VehicleBrandCatalog.GENERIC_OBD2_OPTION.slug

            val relevantDbs = if (vehicleBrandSlug == null) {
                allParsed.sortedWith(
                    compareBy<ParsedExternalCodeDatabase>(
                        { it.isBundled },
                        { !it.brandSlug.equals(genericSlug, ignoreCase = true) },
                        { brandDisplayRank(it.brandSlug) }
                    )
                )
            } else {
                allParsed.filter { db ->
                    matchesBrandForLookup(db.brandSlug, vehicleBrandSlug)
                }.sortedWith(
                    compareBy<ParsedExternalCodeDatabase>(
                        // 1. Exact vehicle brand first, then shared sibling (e.g. Toyota for Lexus), then Generic OBD2
                        { db ->
                            when {
                                db.brandSlug.equals(vehicleBrandSlug, ignoreCase = true) -> 0
                                !db.brandSlug.equals(genericSlug, ignoreCase = true) -> 1
                                else -> 2
                            }
                        },
                        // 2. External SAF/local override before bundled asset
                        { it.isBundled }
                    )
                )
            }

            val totalRelevantCodes = relevantDbs.sumOf { it.codeCount }
            if (relevantDbs.isEmpty()) return ExternalLookupResult()

            val candidateCodes = LinkedHashSet<String>()
            explicitCodes.forEach { code ->
                val clean = code.trim()
                if (clean.isNotBlank()) candidateCodes.add(clean)
            }
            TeslaAlertsKnowledgeBase.extractDiagnosticCodes(rawText).forEach { candidateCodes.add(it) }

            // Also match manufacturer-specific tokens (e.g. BMW hex 2A87, Mercedes 2244) present directly in active DBs
            val rawTokens = TOKEN_SPLIT_REGEX.split(rawText)
                .map { it.trim() }
                .filter { it.length in 3..24 }
            rawTokens.forEach { token ->
                val upper = token.uppercase()
                if (relevantDbs.any { db -> db.byCode.containsKey(upper) }) {
                    candidateCodes.add(token)
                }
            }

            if (candidateCodes.isEmpty()) {
                return ExternalLookupResult(totalExternalCodes = totalRelevantCodes)
            }

            val seenCodes = LinkedHashSet<String>()
            val matches = mutableListOf<OfflineCodeMatch>()
            val normalizedQueryCodes = LinkedHashSet<String>()

            candidateCodes.forEach { rawCode ->
                val upper = rawCode.trim().uppercase()
                val shortUpper = TeslaAlertsKnowledgeBase.normalizeShortCode(upper)
                normalizedQueryCodes.add(upper)
                normalizedQueryCodes.add(shortUpper)

                for (db in relevantDbs) {
                    val entry = db.byCode[upper] ?: db.byCode[shortUpper] ?: continue
                    val dedupeKey = entry.code.uppercase()
                    if (!seenCodes.add(dedupeKey)) break
                    normalizedQueryCodes.add(dedupeKey)
                    entry.fullId?.uppercase()?.let { normalizedQueryCodes.add(it) }

                    val ecuInfo = db.ecuRegistry[entry.ecu.uppercase()]
                    val effectiveTitle = entry.touchscreenMessageKa?.takeIf { it.isNotBlank() }
                        ?: entry.touchscreenMessage?.takeIf { it.isNotBlank() }
                        ?: entry.fullId?.takeIf { it.isNotBlank() }
                        ?: entry.code

                    matches.add(
                        OfflineCodeMatch(
                            inputCode = rawCode,
                            entry = entry,
                            ecuInfo = ecuInfo,
                            matchedPlatformKey = null,
                            matchedVariant = null,
                            visualGuide = null,
                            effectiveTitleKa = effectiveTitle,
                            effectiveSeverity = inferSeverity(entry)
                        )
                    )
                    break
                }
            }

            val matchedPatterns = relevantDbs.flatMap { db ->
                db.patterns.filter { pattern ->
                    pattern.relatedCodes.any { rel ->
                        val relUpper = rel.uppercase()
                        val relShort = TeslaAlertsKnowledgeBase.normalizeShortCode(rel)
                        relUpper in normalizedQueryCodes || relShort in normalizedQueryCodes
                    }
                }
            }.distinctBy { it.patternId.ifBlank { it.titleKa } }

            return ExternalLookupResult(
                matches = matches,
                matchedPatterns = matchedPatterns,
                totalExternalCodes = totalRelevantCodes
            )
        }

        fun extractFriendlyFolderLabel(treeUri: Uri): String {
            val treeDocId = runCatching { DocumentsContract.getTreeDocumentId(treeUri) }.getOrNull()
            if (!treeDocId.isNullOrBlank()) {
                val cleaned = treeDocId.substringAfter(":", treeDocId).trim('/')
                if (cleaned.isNotBlank()) return cleaned
            }
            return treeUri.lastPathSegment?.substringAfter(":")?.trim('/')?.ifBlank { treeUri.toString() }
                ?: treeUri.toString()
        }

        fun parseExternalJson(
            rawJson: String,
            brandName: String,
            brandSlug: String,
            fileName: String,
            isBundled: Boolean = false
        ): ParsedExternalCodeDatabase {
            val trimmed = rawJson.trim()
            if (trimmed.isEmpty()) {
                return ParsedExternalCodeDatabase(
                    brandName = brandName,
                    brandSlug = brandSlug,
                    fileName = fileName,
                    byCode = emptyMap(),
                    ecuRegistry = emptyMap(),
                    patterns = emptyList(),
                    isBundled = isBundled
                )
            }

            val parsedRoot = JSONTokener(trimmed).nextValue()
            val byCode = LinkedHashMap<String, TeslaAlertEntry>()
            val ecuRegistry = LinkedHashMap<String, EcuRegistryEntry>()
            val patterns = mutableListOf<DiagnosticPatternEntry>()
            var schemaVersion = "2.0.0"

            when (parsedRoot) {
                is JSONArray -> {
                    parseCodesArray(parsedRoot, brandName, byCode)
                }
                is JSONObject -> {
                    val metaObj = parsedRoot.optJSONObject("metadata")
                    if (metaObj != null) {
                        metaObj.optString("schema_version").trim().takeIf { it.isNotBlank() }?.let {
                            schemaVersion = it
                        }
                    }
                    parseEcuRegistry(parsedRoot.optJSONObject("ecu_registry"), ecuRegistry)
                    parsePatterns(parsedRoot.optJSONArray("diagnostic_patterns"), patterns)

                    val codesValue = parsedRoot.opt("codes")
                        ?: parsedRoot.opt("alerts")
                        ?: parsedRoot.opt("dtc_codes")
                        ?: parsedRoot.opt("faults")

                    when (codesValue) {
                        is JSONArray -> parseCodesArray(codesValue, brandName, byCode)
                        is JSONObject -> parseCodesMapObject(codesValue, brandName, byCode)
                        else -> parseCodesMapObject(parsedRoot, brandName, byCode, skipMetadataKeys = true)
                    }
                }
                else -> throw IllegalArgumentException("JSON უნდა იყოს ობიექტი ან მასივი.")
            }

            return ParsedExternalCodeDatabase(
                brandName = brandName,
                brandSlug = brandSlug,
                fileName = fileName,
                byCode = byCode,
                ecuRegistry = ecuRegistry,
                patterns = patterns,
                isBundled = isBundled,
                schemaVersion = schemaVersion
            )
        }

        private fun parseCodesArray(
            array: JSONArray,
            brandName: String,
            dest: MutableMap<String, TeslaAlertEntry>
        ) {
            for (i in 0 until array.length()) {
                val obj = array.optJSONObject(i) ?: continue
                val code = firstNonBlank(
                    obj.optString("code"),
                    obj.optString("dtc"),
                    obj.optString("id"),
                    obj.optString("alert_code")
                )
                if (code.isBlank()) continue
                val entry = buildEntryFromObject(code, obj, brandName)
                dest[code.uppercase()] = entry
                entry.fullId?.trim()?.takeIf { it.isNotBlank() }?.let { full ->
                    dest.putIfAbsent(full.uppercase(), entry)
                }
            }
        }

        private fun parseCodesMapObject(
            obj: JSONObject,
            brandName: String,
            dest: MutableMap<String, TeslaAlertEntry>,
            skipMetadataKeys: Boolean = false
        ) {
            val keys = obj.keys()
            while (keys.hasNext()) {
                val key = keys.next().trim()
                if (key.isBlank()) continue
                if (skipMetadataKeys && key.lowercase() in METADATA_KEYS) continue
                val value = obj.opt(key) ?: continue
                when (value) {
                    is JSONObject -> {
                        val code = firstNonBlank(value.optString("code"), key)
                        val entry = buildEntryFromObject(code, value, brandName)
                        dest[code.uppercase()] = entry
                        dest.putIfAbsent(key.uppercase(), entry)
                    }
                    is String -> {
                        val desc = value.trim()
                        if (desc.isNotBlank()) {
                            dest[key.uppercase()] = TeslaAlertEntry(
                                code = key,
                                fullId = null,
                                ecu = inferEcuFromCode(key, brandName),
                                source = brandName,
                                isUniversalAllModels = true,
                                platforms = emptyList(),
                                modelsYears = emptyList(),
                                rawSeverity = null,
                                touchscreenMessage = null,
                                touchscreenMessageKa = desc.take(96),
                                descriptionKa = desc,
                                fixStepsKa = "",
                                potentialImpactKa = null,
                                diagnosticNotesKa = null,
                                setConditionKa = null,
                                clearConditionKa = null,
                                signalsToCheck = emptyList(),
                                visualGuideUrl = null,
                                modelSpecificDifferences = emptyList()
                            )
                        }
                    }
                }
            }
        }

        private fun buildEntryFromObject(
            code: String,
            obj: JSONObject,
            brandName: String
        ): TeslaAlertEntry {
            val ecu = firstNonBlank(
                obj.optString("ecu"),
                obj.optString("system"),
                obj.optString("module"),
                obj.optString("category"),
                inferEcuFromCode(code, brandName)
            )
            val titleKa = firstNonBlank(
                obj.optString("touchscreen_message_ka"),
                obj.optString("title_ka"),
                obj.optString("title"),
                obj.optString("name_ka"),
                obj.optString("name"),
                obj.optString("short_description_ka"),
                obj.optString("short_description")
            ).takeIf { it.isNotBlank() }

            val titleEn = firstNonBlank(
                obj.optString("touchscreen_message"),
                obj.optString("title_en"),
                obj.optString("name_en")
            ).takeIf { it.isNotBlank() }

            val descriptionKa = firstStringOrJoinedArray(
                obj,
                "description_ka",
                "description",
                "meaning_ka",
                "meaning",
                "causes_ka",
                "causes"
            ).ifBlank { titleKa ?: titleEn.orEmpty() }

            val fixStepsKa = firstStringOrJoinedArray(
                obj,
                "fix_steps_ka",
                "fix_steps",
                "fix_ka",
                "fix",
                "solution_ka",
                "solution",
                "remedy_ka",
                "remedy",
                "possible_fixes",
                "fix_steps_list",
                "recommended_steps_ka"
            )

            val diffs = mutableListOf<ModelSpecificVariant>()
            val diffArr = obj.optJSONArray("model_specific_differences")
            if (diffArr != null) {
                for (j in 0 until diffArr.length()) {
                    val dObj = diffArr.optJSONObject(j) ?: continue
                    diffs.add(
                        ModelSpecificVariant(
                            platforms = toStringList(dObj.optJSONArray("platforms")),
                            modelsYears = toStringList(dObj.optJSONArray("models_years")),
                            touchscreenMessage = firstNonBlank(
                                dObj.optString("touchscreen_message_ka"),
                                dObj.optString("touchscreen_message")
                            ).takeIf { it.isNotBlank() },
                            whatItMeansEn = firstNonBlank(
                                dObj.optString("what_it_means_ka"),
                                dObj.optString("what_it_means_en"),
                                dObj.optString("description_ka")
                            ).takeIf { it.isNotBlank() },
                            fixStepsEn = firstStringOrJoinedArray(
                                dObj,
                                "fix_steps_ka",
                                "fix_steps_en",
                                "fix_steps"
                            ).takeIf { it.isNotBlank() }
                        )
                    )
                }
            }

            return TeslaAlertEntry(
                code = code,
                fullId = obj.optString("full_id").trim().takeIf { it.isNotBlank() && !it.equals("null", true) },
                ecu = ecu,
                source = firstNonBlank(obj.optString("source"), brandName),
                isUniversalAllModels = obj.optBoolean("is_universal_all_models", true),
                platforms = toStringList(obj.optJSONArray("platforms")),
                modelsYears = toStringList(obj.optJSONArray("models_years")),
                rawSeverity = obj.optString("severity").trim().takeIf { it.isNotBlank() && !it.equals("null", true) },
                touchscreenMessage = titleEn,
                touchscreenMessageKa = titleKa,
                descriptionKa = descriptionKa,
                fixStepsKa = fixStepsKa,
                potentialImpactKa = firstStringOrJoinedArray(
                    obj,
                    "potential_impact_ka",
                    "impact_ka",
                    "impact",
                    "symptoms_ka",
                    "symptoms"
                ).takeIf { it.isNotBlank() },
                diagnosticNotesKa = firstStringOrJoinedArray(
                    obj,
                    "diagnostic_notes_ka",
                    "notes_ka",
                    "notes"
                ).takeIf { it.isNotBlank() },
                setConditionKa = obj.optString("set_condition_ka").trim().takeIf { it.isNotBlank() && !it.equals("null", true) },
                clearConditionKa = obj.optString("clear_condition_ka").trim().takeIf { it.isNotBlank() && !it.equals("null", true) },
                signalsToCheck = toStringList(obj.optJSONArray("signals_to_check")),
                visualGuideUrl = null,
                modelSpecificDifferences = diffs
            )
        }

        private fun parseEcuRegistry(
            ecuObj: JSONObject?,
            dest: MutableMap<String, EcuRegistryEntry>
        ) {
            if (ecuObj == null) return
            val keys = ecuObj.keys()
            while (keys.hasNext()) {
                val key = keys.next()
                val item = ecuObj.optJSONObject(key) ?: continue
                dest[key.uppercase()] = EcuRegistryEntry(
                    ecuCode = key,
                    nameEn = item.optString("name_en"),
                    nameKa = item.optString("name_ka"),
                    platforms = toStringList(item.optJSONArray("platforms"))
                )
            }
        }

        private fun parsePatterns(
            arr: JSONArray?,
            dest: MutableList<DiagnosticPatternEntry>
        ) {
            if (arr == null) return
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                val relatedCodes = toStringList(
                    obj.optJSONArray("related_codes")
                        ?: obj.optJSONArray("codes")
                        ?: obj.optJSONArray("trigger_codes")
                )
                val recommendedSteps = extractListOrSplitString(
                    obj,
                    "recommended_steps_ka",
                    "steps_ka",
                    "fix_steps_ka",
                    "recommended_steps"
                )
                val titleKa = firstNonBlank(
                    obj.optString("title_ka"),
                    obj.optString("title"),
                    obj.optString("name_ka")
                )
                val analysisKa = firstStringOrJoinedArray(
                    obj,
                    "analysis_ka",
                    "analysis",
                    "description_ka",
                    "root_cause_ka",
                    "explanation_ka"
                )
                if (titleKa.isBlank() && analysisKa.isBlank()) continue
                dest.add(
                    DiagnosticPatternEntry(
                        patternId = firstNonBlank(obj.optString("pattern_id"), obj.optString("id")).ifBlank { "pattern_$i" },
                        titleKa = titleKa,
                        relatedCodes = relatedCodes,
                        analysisKa = analysisKa,
                        recommendedStepsKa = recommendedSteps
                    )
                )
            }
        }

        private fun inferEcuFromCode(code: String, brandName: String): String {
            val upper = code.trim().uppercase()
            return when {
                upper.contains("_") -> upper.substringBefore("_")
                upper.startsWith("P") && upper.length >= 4 -> "OBD2 Powertrain"
                upper.startsWith("B") && upper.length >= 4 -> "OBD2 Body"
                upper.startsWith("C") && upper.length >= 4 -> "OBD2 Chassis"
                upper.startsWith("U") && upper.length >= 4 -> "OBD2 Network / CAN"
                else -> brandName
            }
        }

        private fun inferSeverity(entry: TeslaAlertEntry): TeslaAlertSeverity {
            when (entry.rawSeverity?.trim()?.lowercase()) {
                "stop_immediately", "danger", "urgent" -> return TeslaAlertSeverity.STOP_IMMEDIATELY
                "critical", "high", "severe" -> return TeslaAlertSeverity.CRITICAL
                "warning", "medium", "moderate" -> return TeslaAlertSeverity.WARNING
                "info", "low" -> return TeslaAlertSeverity.INFO
            }
            val lower = "${entry.touchscreenMessageKa.orEmpty()} ${entry.descriptionKa}".lowercase()
            return when {
                lower.contains("სასწრაფოდ გაჩერდით") || lower.contains("stop immediately") ||
                    lower.contains("overheat") || lower.contains("გადახურ") -> TeslaAlertSeverity.STOP_IMMEDIATELY
                lower.contains("misfire") || lower.contains("კრიტიკ") || lower.contains("ბრეიკ") ||
                    lower.contains("მუხრუჭ") || lower.contains("airbag") || lower.contains("წნევ") -> TeslaAlertSeverity.CRITICAL
                lower.contains("info") || lower.contains("საინფორმაციო") -> TeslaAlertSeverity.INFO
                else -> TeslaAlertSeverity.WARNING
            }
        }

        private fun firstNonBlank(vararg values: String?): String {
            for (v in values) {
                val clean = v?.trim().orEmpty()
                if (clean.isNotEmpty() && !clean.equals("null", ignoreCase = true)) {
                    return clean
                }
            }
            return ""
        }

        private fun firstStringOrJoinedArray(obj: JSONObject, vararg keys: String): String {
            for (key in keys) {
                if (!obj.has(key) || obj.isNull(key)) continue
                val value = obj.opt(key) ?: continue
                when (value) {
                    is JSONArray -> {
                        val joined = toStringList(value).joinToString("\n")
                        if (joined.isNotBlank()) return joined
                    }
                    is String -> {
                        val clean = value.trim()
                        if (clean.isNotEmpty() && !clean.equals("null", ignoreCase = true)) return clean
                    }
                }
            }
            return ""
        }

        private fun extractListOrSplitString(obj: JSONObject, vararg keys: String): List<String> {
            for (key in keys) {
                if (!obj.has(key) || obj.isNull(key)) continue
                val value = obj.opt(key) ?: continue
                when (value) {
                    is JSONArray -> {
                        val list = toStringList(value)
                        if (list.isNotEmpty()) return list
                    }
                    is String -> {
                        val lines = value.lines().map { it.trim() }.filter { it.isNotEmpty() }
                        if (lines.isNotEmpty()) return lines
                    }
                }
            }
            return emptyList()
        }

        private fun toStringList(arr: JSONArray?): List<String> {
            if (arr == null) return emptyList()
            val list = ArrayList<String>(arr.length())
            for (i in 0 until arr.length()) {
                val v = arr.optString(i).trim()
                if (v.isNotEmpty() && !v.equals("null", ignoreCase = true)) list.add(v)
            }
            return list
        }
    }
}
