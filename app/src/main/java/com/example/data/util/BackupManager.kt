package com.example.data.util

import android.content.Context
import android.net.Uri
import com.example.config.AppConfig
import com.example.data.local.DiagnosticScanEntity
import com.example.data.local.TScannerDao
import com.example.data.local.VehicleEntity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

data class ImportSummary(
    val vehiclesImported: Int,
    val scansImported: Int
)

class BackupManager(
    private val context: Context,
    private val dao: TScannerDao
) {

    suspend fun exportJsonString(): String = withContext(Dispatchers.IO) {
        val vehicles = dao.getAllVehiclesSnapshot()
        val scans = dao.getAllScansSnapshot()

        val root = JSONObject().apply {
            put("app", AppConfig.APP_NAME)
            put("schemaVersion", AppConfig.BACKUP_SCHEMA_VERSION)
            put("exportedAt", System.currentTimeMillis())
        }

        val vehiclesArr = JSONArray()
        vehicles.forEach { v ->
            vehiclesArr.put(
                JSONObject().apply {
                    put("vin", v.vin)
                    put("customName", v.customName)
                    put("brand", v.resolvedBrand())
                    put("model", v.model)
                    put("year", v.year)
                    put("trim", v.trim)
                    put("drivetrain", v.drivetrain)
                    put("heatPump", v.heatPump)
                    put("hvBatteryType", v.hvBatteryType)
                    put("lvBatteryType", v.lvBatteryType)
                    put("factory", v.factory)
                    put("ignoredCodesJson", v.ignoredCodesJson)
                    put("createdAt", v.createdAt)
                    put("updatedAt", v.updatedAt)
                }
            )
        }
        root.put("vehicles", vehiclesArr)

        val scansArr = JSONArray()
        scans.forEach { s ->
            scansArr.put(
                JSONObject().apply {
                    put("vin", s.vin)
                    put("timestamp", s.timestamp)
                    put("manualCodes", s.manualCodes)
                    put("userNotes", s.userNotes)
                    put("photoPathsJson", s.photoPathsJson)
                    put("analysisJson", s.analysisJson)
                    put("status", s.status)
                    put("followUpsJson", s.followUpsJson)
                }
            )
        }
        root.put("scans", scansArr)
        root.toString(2)
    }

    suspend fun exportToUri(uri: Uri): Int = withContext(Dispatchers.IO) {
        val json = exportJsonString()
        context.contentResolver.openOutputStream(uri)?.use { stream ->
            stream.write(json.toByteArray(Charsets.UTF_8))
        } ?: throw IllegalStateException("ფაილის ჩაწერა ვერ მოხერხდა.")
        json.length
    }

    suspend fun importFromUri(uri: Uri): ImportSummary = withContext(Dispatchers.IO) {
        val raw = context.contentResolver.openInputStream(uri)?.use { stream ->
            stream.readBytes().toString(Charsets.UTF_8)
        } ?: throw IllegalStateException("ფაილის წაკითხვა ვერ მოხერხდა.")
        importFromJsonString(raw)
    }

    suspend fun importFromJsonString(rawJson: String): ImportSummary = withContext(Dispatchers.IO) {
        val root = JSONObject(rawJson)
        val vehiclesArr = root.optJSONArray("vehicles") ?: JSONArray()
        val scansArr = root.optJSONArray("scans") ?: JSONArray()

        val vinToId = mutableMapOf<String, Long>()
        var vehiclesImported = 0

        for (i in 0 until vehiclesArr.length()) {
            val obj = vehiclesArr.optJSONObject(i) ?: continue
            val vin = TeslaVinDecoder.normalizeVin(obj.optString("vin", ""))
            if (vin.isBlank()) continue

            val existing = dao.getVehicleByVin(vin)
            val rawModel = obj.optString("model", "")
            val rawBrand = obj.optString("brand", "")
            val resolvedBrand = com.example.data.model.VehicleBrandCatalog.inferBrand(rawBrand, rawModel, vin)
            val entity = VehicleEntity(
                id = existing?.id ?: 0L,
                vin = vin,
                customName = obj.optString("customName", rawModel.ifBlank { resolvedBrand.ifBlank { "ავტომობილი" } }),
                brand = resolvedBrand,
                model = rawModel.ifBlank { resolvedBrand.ifBlank { "უცნობი მოდელი" } },
                year = obj.optString("year", ""),
                trim = obj.optString("trim", ""),
                drivetrain = obj.optString("drivetrain", ""),
                heatPump = obj.optString("heatPump", ""),
                hvBatteryType = obj.optString("hvBatteryType", ""),
                lvBatteryType = obj.optString("lvBatteryType", ""),
                factory = obj.optString("factory", ""),
                ignoredCodesJson = obj.optString("ignoredCodesJson", "[]"),
                createdAt = obj.optLong("createdAt", System.currentTimeMillis()),
                updatedAt = obj.optLong("updatedAt", System.currentTimeMillis())
            )
            val id = if (existing != null) {
                dao.updateVehicle(entity)
                existing.id
            } else {
                dao.insertVehicle(entity)
            }
            vinToId[vin] = id
            vehiclesImported++
        }

        val existingScans = dao.getAllScansSnapshot()
        val existingKeys = existingScans.map { "${it.vin}_${it.timestamp}" }.toMutableSet()
        var scansImported = 0

        for (i in 0 until scansArr.length()) {
            val obj = scansArr.optJSONObject(i) ?: continue
            val vin = TeslaVinDecoder.normalizeVin(obj.optString("vin", ""))
            val timestamp = obj.optLong("timestamp", System.currentTimeMillis())
            val key = "${vin}_$timestamp"
            if (key in existingKeys) continue

            val vehicleId = vinToId[vin] ?: dao.getVehicleByVin(vin)?.id ?: continue
            val analysisJson = obj.optString("analysisJson", "")
            if (analysisJson.isBlank()) continue

            dao.insertScan(
                DiagnosticScanEntity(
                    vehicleId = vehicleId,
                    vin = vin,
                    timestamp = timestamp,
                    manualCodes = obj.optString("manualCodes", ""),
                    userNotes = obj.optString("userNotes", ""),
                    photoPathsJson = obj.optString("photoPathsJson", "[]"),
                    analysisJson = analysisJson,
                    status = obj.optString("status", "OBSERVED"),
                    followUpsJson = obj.optString("followUpsJson", "[]")
                )
            )
            existingKeys.add(key)
            scansImported++
        }

        ImportSummary(vehiclesImported = vehiclesImported, scansImported = scansImported)
    }
}
