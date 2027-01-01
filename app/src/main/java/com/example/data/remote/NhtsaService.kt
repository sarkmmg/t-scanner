package com.example.data.remote

import com.example.config.AppConfig
import com.example.data.model.DecodedVehicleDraft
import com.example.data.util.TeslaVinDecoder
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.util.concurrent.TimeUnit

data class NhtsaDecodeResult(
    val draft: DecodedVehicleDraft,
    val rawSummary: String,
    val nhtsaSucceeded: Boolean
)

class NhtsaService(
    private val client: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(12, TimeUnit.SECONDS)
        .readTimeout(15, TimeUnit.SECONDS)
        .build()
) {
    suspend fun decodeVin(rawVin: String): NhtsaDecodeResult = withContext(Dispatchers.IO) {
        val vin = TeslaVinDecoder.normalizeVin(rawVin)
        val localDraft = TeslaVinDecoder.decodeLocally(vin)

        if (!TeslaVinDecoder.isValidVinFormat(vin)) {
            return@withContext NhtsaDecodeResult(
                draft = localDraft,
                rawSummary = "",
                nhtsaSucceeded = false
            )
        }

        val url = "${AppConfig.NHTSA_BASE_URL}vehicles/DecodeVinValuesExtended/$vin?format=json"
        val request = Request.Builder()
            .url(url)
            .header("Accept", "application/json")
            .get()
            .build()

        runCatching {
            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) {
                    error("NHTSA HTTP ${response.code}")
                }
                val body = response.body?.string().orEmpty()
                val root = JSONObject(body)
                val results = root.optJSONArray("Results")
                val row = results?.optJSONObject(0) ?: error("Empty NHTSA result")

                val make = row.optClean("Make")
                val modelRaw = row.optClean("Model")
                val modelYear = row.optClean("ModelYear")
                val trim = row.optClean("Trim").ifBlank { row.optClean("Series") }
                val driveType = row.optClean("DriveType")
                val batteryInfo = row.optClean("BatteryInfo")
                val batteryType = row.optClean("BatteryType")
                val fuelType = row.optClean("FuelTypePrimary")
                val displacement = row.optClean("DisplacementL")
                val engineCylinders = row.optClean("EngineCylinders")
                val plantCity = row.optClean("PlantCity")
                val plantCountry = row.optClean("PlantCountry")
                val bodyClass = row.optClean("BodyClass")

                val normalizedBrand = com.example.data.model.VehicleBrandCatalog.normalizeBrandName(
                    make.ifBlank { localDraft.brand }
                )
                val isTesla = normalizedBrand.equals(
                    com.example.data.model.VehicleBrandCatalog.BRAND_TESLA,
                    ignoreCase = true
                )

                val resolvedModel = when {
                    isTesla && modelRaw.isNotBlank() ->
                        if (modelRaw.startsWith("Tesla", ignoreCase = true)) modelRaw else "Tesla $modelRaw"
                    modelRaw.isNotBlank() -> modelRaw
                    else -> localDraft.model
                }

                val resolvedYear = modelYear.ifBlank { localDraft.year }

                val resolvedDrivetrain = when {
                    driveType.contains("AWD", ignoreCase = true) ||
                        driveType.contains("All-Wheel", ignoreCase = true) ->
                        if (isTesla && localDraft.drivetrain.contains("Tri-Motor")) localDraft.drivetrain else "AWD"
                    driveType.contains("RWD", ignoreCase = true) ||
                        driveType.contains("Rear", ignoreCase = true) -> "RWD (უკანა წამყვანი)"
                    driveType.contains("FWD", ignoreCase = true) ||
                        driveType.contains("Front", ignoreCase = true) -> "FWD (წინა წამყვანი)"
                    driveType.isNotBlank() -> driveType
                    else -> localDraft.drivetrain
                }

                val resolvedTrim = trim.ifBlank { localDraft.trim }
                val engineSummary = buildList {
                    if (displacement.isNotBlank()) add("${displacement}L")
                    if (engineCylinders.isNotBlank()) add("${engineCylinders}-cyl")
                    if (fuelType.isNotBlank()) add(fuelType)
                }.joinToString(" ")

                val resolvedHvBattery = listOf(batteryType, batteryInfo)
                    .filter { it.isNotBlank() }
                    .joinToString(" / ")
                    .ifBlank { if (isTesla) localDraft.hvBatteryType else engineSummary }

                val resolvedFactory = listOf(plantCity, plantCountry)
                    .filter { it.isNotBlank() }
                    .joinToString(", ")
                    .ifBlank { localDraft.factory }

                val displayTitle = if (resolvedModel.startsWith(normalizedBrand, ignoreCase = true) || normalizedBrand.isBlank()) {
                    "$resolvedModel $resolvedYear".trim()
                } else {
                    "$normalizedBrand $resolvedModel $resolvedYear".trim()
                }

                val rawSummary = buildString {
                    append("NHTSA vPIC: ")
                    append("Make=$make, Model=$modelRaw, Year=$modelYear, Trim=$trim, ")
                    append("DriveType=$driveType, BodyClass=$bodyClass, Fuel=$fuelType, ")
                    append("Engine=$engineSummary, BatteryType=$batteryType, BatteryInfo=$batteryInfo, ")
                    append("Plant=$plantCity/$plantCountry")
                }

                NhtsaDecodeResult(
                    draft = localDraft.copy(
                        customName = displayTitle,
                        brand = normalizedBrand,
                        model = resolvedModel,
                        year = resolvedYear,
                        trim = resolvedTrim,
                        drivetrain = resolvedDrivetrain,
                        hvBatteryType = resolvedHvBattery,
                        factory = resolvedFactory,
                        sourceNote = "NHTSA vPIC API + VIN დეკოდერი"
                    ),
                    rawSummary = rawSummary,
                    nhtsaSucceeded = true
                )
            }
        }.getOrElse {
            NhtsaDecodeResult(
                draft = localDraft.copy(
                    sourceNote = "ოფლაინ VIN დეკოდერი (NHTSA მიუწვდომელია)"
                ),
                rawSummary = "",
                nhtsaSucceeded = false
            )
        }
    }

    private fun JSONObject.optClean(key: String): String {
        val value = optString(key, "").trim()
        return if (value.equals("null", ignoreCase = true) || value.equals("Not Applicable", ignoreCase = true)) {
            ""
        } else {
            value
        }
    }
}
