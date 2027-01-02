package com.example.data.obd

import android.content.Context
import android.util.Log
import com.example.data.local.VehicleEntity
import com.example.data.model.ActionStep
import com.example.data.model.BenignInfoItem
import com.example.data.model.DiagnosticAnalysisResult
import com.example.data.model.DominoEffectItem
import com.example.data.model.DriveabilityLevel
import com.example.data.model.PreviousScanComparison
import com.example.data.model.RootCauseBlock
import org.json.JSONObject
import java.util.Locale
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

private const val HYBRID_TAG = "ToyotaHybridBattery"

enum class ToyotaHybridGeneration(
    val specId: String,
    val titleKa: String,
    val shortChipLabelKa: String,
    val chemistryLabel: String,
    val defaultBlockCount: Int,
    val maxBlockCount: Int,
    val txHeader: String,
    val rxHeader: String,
    val fanControlSupported: Boolean
) {
    GEN2_NHW20(
        specId = "prius_gen2_nhw20",
        titleKa = "Prius Gen 2 (NHW20, 2004–2009)",
        shortChipLabelKa = "Gen 2 (2004–09)",
        chemistryLabel = "NiMH • 14 ბლოკი (28 მოდული)",
        defaultBlockCount = 14,
        maxBlockCount = 14,
        txHeader = "7E3",
        rxHeader = "7EB",
        fanControlSupported = true
    ),
    GEN3_ZVW30_CT200H(
        specId = "prius_gen3_zvw30_ct200h",
        titleKa = "Prius Gen 3 (ZVW30, 2010–2015) / CT200h",
        shortChipLabelKa = "Gen 3 / CT200h",
        chemistryLabel = "NiMH • 14 ბლოკი (28 მოდული)",
        defaultBlockCount = 14,
        maxBlockCount = 14,
        txHeader = "7E2",
        rxHeader = "7EA",
        fanControlSupported = true
    ),
    GEN4_CAMRY_RAV4(
        specId = "prius_gen4_rav4_camry_hybrid",
        titleKa = "Prius Gen 4 / Camry / RAV4 Hybrid",
        shortChipLabelKa = "Gen 4 / Camry / RAV4",
        chemistryLabel = "NiMH 14–17 ბლოკი / Li-Ion",
        defaultBlockCount = 17,
        maxBlockCount = 17,
        txHeader = "7E2",
        rxHeader = "7EA",
        fanControlSupported = false
    )
}

enum class BatteryHealthGrade(val labelKa: String, val shortLabelKa: String) {
    HEALTHY("ჯანმრთელი", "კარგი"),
    FAIR("დამაკმაყოფილებელი", "საშუალო"),
    WARNING("ყურადღება", "გაფრთხილება"),
    CRITICAL("კრიტიკული", "კრიტიკული")
}

enum class TempHealthGrade(val labelKa: String) {
    OPTIMAL("ოპტიმალური"),
    WARM("თბილი"),
    HOT("ცხელი"),
    OVERHEAT("გადახურება")
}

data class FanSafetyStep(
    val tempCGe: Double,
    val minFanSpeed: Int
)

data class DeltaVoltageEfficiencyPoint(
    val deltaV: Double,
    val approxHealthPct: Int
)

data class BlockDtcMapping(
    val code: String,
    val block: Int,
    val modules: List<Int>,
    val meaning: String
)

data class HybridBatteryThresholds(
    val deltaHealthyMax: Double = 0.20,
    val deltaFairMax: Double = 0.35,
    val deltaWarningMax: Double = 0.60,
    val deltaCriticalMin: Double = 0.80,
    val deltaP0a80Typical: Double = 1.20,
    val efficiencyScale: List<DeltaVoltageEfficiencyPoint> = listOf(
        DeltaVoltageEfficiencyPoint(0.20, 100),
        DeltaVoltageEfficiencyPoint(0.45, 75),
        DeltaVoltageEfficiencyPoint(0.70, 50),
        DeltaVoltageEfficiencyPoint(0.95, 25),
        DeltaVoltageEfficiencyPoint(1.20, 0)
    ),
    val irHealthyMax: Double = 25.0,
    val irFairMax: Double = 35.0,
    val irWarningMax: Double = 50.0,
    val irCriticalMin: Double = 60.0,
    val irImbalanceDeltaWarning: Double = 8.0,
    val tempOptimalMin: Double = 15.0,
    val tempOptimalMax: Double = 35.0,
    val tempWarmWarning: Double = 40.0,
    val tempHotCritical: Double = 46.0,
    val tempOverheatDanger: Double = 52.0,
    val fanSafetyCurve: List<FanSafetyStep> = listOf(
        FanSafetyStep(36.0, 1),
        FanSafetyStep(39.0, 2),
        FanSafetyStep(42.0, 3),
        FanSafetyStep(44.0, 4),
        FanSafetyStep(46.0, 5),
        FanSafetyStep(48.0, 6)
    ),
    val socLowWarning: Double = 35.0,
    val socCriticalLow: Double = 20.0
)

data class ToyotaHybridPidSpec(
    val version: String = "1.0.0",
    val keepAliveCommand: String = "3E00",
    val keepAliveIntervalMs: Long = 2500L,
    val fanRepeatIntervalMs: Long = 1500L,
    val thresholds: HybridBatteryThresholds = HybridBatteryThresholds(),
    val blockDtcMap: Map<String, BlockDtcMapping> = defaultBlockDtcMap()
) {
    companion object {
        fun defaultBlockDtcMap(): Map<String, BlockDtcMapping> = buildMap {
            for (block in 1..17) {
                val code = "P30${10 + block}"
                put(
                    code,
                    BlockDtcMapping(
                        code = code,
                        block = block,
                        modules = listOf(block * 2 - 1, block * 2),
                        meaning = "Battery Block $block Becomes Weak"
                    )
                )
            }
        }
    }
}

data class HybridBlockReading(
    val blockNumber: Int,
    val voltageV: Double,
    val internalResistanceMohm: Double? = null,
    val isWeakestVoltage: Boolean = false,
    val isHighestVoltage: Boolean = false,
    val isVoltageWeak: Boolean = false,
    val isResistanceHigh: Boolean = false,
    val linkedDtcCode: String? = null
) {
    val modulesLabel: String
        get() = "მოდულები ${blockNumber * 2 - 1}–${blockNumber * 2}"
}

data class HybridBatterySnapshot(
    val generation: ToyotaHybridGeneration,
    val timestamp: Long = System.currentTimeMillis(),
    val blocks: List<HybridBlockReading> = emptyList(),
    val socPercent: Double? = null,
    val hvCurrentAmps: Double? = null,
    val packVoltageV: Double? = null,
    val powerKw: Double? = null,
    val deltaVoltageV: Double? = null,
    val minBlockVoltageV: Double? = null,
    val minBlockIndex: Int? = null,
    val maxBlockVoltageV: Double? = null,
    val maxBlockIndex: Int? = null,
    val minResistanceMohm: Double? = null,
    val maxResistanceMohm: Double? = null,
    val intakeAirTempC: Double? = null,
    val temp1C: Double? = null,
    val temp2C: Double? = null,
    val temp3C: Double? = null,
    val fanSpeedMode: Int? = null,
    val fanMotorVoltageV: Double? = null,
    val chargeLimitKw: Double? = null,
    val dischargeLimitKw: Double? = null,
    val healthGrade: BatteryHealthGrade = BatteryHealthGrade.HEALTHY,
    val approxHealthPct: Int? = null,
    val maxBatteryTempC: Double? = null,
    val tempGrade: TempHealthGrade = TempHealthGrade.OPTIMAL,
    val minSafetyFanSpeed: Int = 0
) {
    val hasTelemetry: Boolean
        get() = blocks.isNotEmpty() || socPercent != null || hvCurrentAmps != null
}

data class Gen2Pid21CE(
    val socPercent: Double,
    val hvCurrentAmps: Double,
    val blockVoltages: List<Double>
)

data class Gen2Pid21CF(
    val intakeAirTempC: Double?,
    val fanMotorVoltageV: Double?,
    val inferredFanLevel: Int?,
    val chargeLimitKw: Double?,
    val dischargeLimitKw: Double?,
    val temp1C: Double?,
    val temp2C: Double?,
    val temp3C: Double?
)

data class Gen2Pid21D0(
    val minBlockVoltageV: Double?,
    val minBlockIndex: Int?,
    val maxBlockVoltageV: Double?,
    val maxBlockIndex: Int?,
    val blockResistancesMohm: List<Double>
)

data class Gen34Pid2187(
    val intakeAirTempC: Double?,
    val temp1C: Double?,
    val temp2C: Double?,
    val temp3C: Double?
)

data class Gen34Pid2198(
    val hvCurrentAmps: Double,
    val chargeLimitKw: Double?,
    val dischargeLimitKw: Double?
)

object ToyotaHybridBatteryEngine {

    const val SPEC_ASSET_PATH = "toyota_hybrid_pids.json"

    @Volatile
    private var cachedSpec: ToyotaHybridPidSpec? = null

    private val HEX_CLEAN_REGEX = Regex("""^[0-9A-F]+$""")
    private val NUMBERED_FRAME_REGEX = Regex("""^(?:([0-9A-F]{3}))?([0-9A-F]):([0-9A-F]+)$""")

    fun loadSpec(context: Context): ToyotaHybridPidSpec {
        cachedSpec?.let { return it }
        return runCatching {
            val raw = context.assets.open(SPEC_ASSET_PATH).bufferedReader(Charsets.UTF_8).use { it.readText() }
            parseSpecJson(raw).also { cachedSpec = it }
        }.getOrElse { err ->
            Log.w(HYBRID_TAG, "Falling back to default Toyota HV spec: ${err.message}")
            ToyotaHybridPidSpec()
        }
    }

    fun parseSpecJson(rawJson: String): ToyotaHybridPidSpec {
        val root = JSONObject(rawJson)
        val version = root.optJSONObject("metadata")?.optString("version", "1.0.0") ?: "1.0.0"

        val initObj = root.optJSONObject("elm327_init")
        val keepAliveObj = initObj?.optJSONObject("keep_alive")
        val keepAliveCmd = keepAliveObj?.optString("command", "3E00") ?: "3E00"
        val keepAliveInterval = keepAliveObj?.optLong("interval_ms", 2500L) ?: 2500L

        val thresholdsObj = root.optJSONObject("thresholds")
        val dvObj = thresholdsObj?.optJSONObject("delta_voltage_v")
        val irObj = thresholdsObj?.optJSONObject("block_internal_resistance_mohm")
        val tempObj = thresholdsObj?.optJSONObject("battery_temperature_c")
        val socObj = thresholdsObj?.optJSONObject("soc_percent")

        val effScale = buildList {
            val arr = dvObj?.optJSONArray("efficiency_scale_reference")
            if (arr != null) {
                for (i in 0 until arr.length()) {
                    val item = arr.optJSONObject(i) ?: continue
                    add(
                        DeltaVoltageEfficiencyPoint(
                            deltaV = item.optDouble("delta_v", 0.2),
                            approxHealthPct = item.optInt("approx_health_pct", 100)
                        )
                    )
                }
            }
        }.ifEmpty { HybridBatteryThresholds().efficiencyScale }

        val safetyCurve = buildList {
            val arr = tempObj?.optJSONArray("recommended_fan_safety_curve")
            if (arr != null) {
                for (i in 0 until arr.length()) {
                    val item = arr.optJSONObject(i) ?: continue
                    add(
                        FanSafetyStep(
                            tempCGe = item.optDouble("temp_c_ge", 36.0),
                            minFanSpeed = item.optInt("min_fan_speed", 1)
                        )
                    )
                }
            }
        }.sortedBy { it.tempCGe }.ifEmpty { HybridBatteryThresholds().fanSafetyCurve }

        val thresholds = HybridBatteryThresholds(
            deltaHealthyMax = dvObj?.optDouble("healthy_max", 0.20) ?: 0.20,
            deltaFairMax = dvObj?.optDouble("fair_max", 0.35) ?: 0.35,
            deltaWarningMax = dvObj?.optDouble("warning_max", 0.60) ?: 0.60,
            deltaCriticalMin = dvObj?.optDouble("critical_min", 0.80) ?: 0.80,
            deltaP0a80Typical = dvObj?.optDouble("p0a80_trigger_typical", 1.20) ?: 1.20,
            efficiencyScale = effScale,
            irHealthyMax = irObj?.optDouble("nimh_healthy_max", 25.0) ?: 25.0,
            irFairMax = irObj?.optDouble("nimh_fair_max", 35.0) ?: 35.0,
            irWarningMax = irObj?.optDouble("nimh_warning_max", 50.0) ?: 50.0,
            irCriticalMin = irObj?.optDouble("nimh_critical_min", 60.0) ?: 60.0,
            irImbalanceDeltaWarning = irObj?.optDouble("imbalance_delta_warning", 8.0) ?: 8.0,
            tempOptimalMin = tempObj?.optDouble("optimal_min", 15.0) ?: 15.0,
            tempOptimalMax = tempObj?.optDouble("optimal_max", 35.0) ?: 35.0,
            tempWarmWarning = tempObj?.optDouble("warm_warning", 40.0) ?: 40.0,
            tempHotCritical = tempObj?.optDouble("hot_critical", 46.0) ?: 46.0,
            tempOverheatDanger = tempObj?.optDouble("overheat_danger", 52.0) ?: 52.0,
            fanSafetyCurve = safetyCurve,
            socLowWarning = socObj?.optDouble("low_warning", 35.0) ?: 35.0,
            socCriticalLow = socObj?.optDouble("critical_low", 20.0) ?: 20.0
        )

        var fanRepeatMs = 1500L
        val gensArr = root.optJSONArray("generations")
        if (gensArr != null) {
            for (i in 0 until gensArr.length()) {
                val g = gensArr.optJSONObject(i) ?: continue
                val fc = g.optJSONObject("fan_control")
                if (fc != null && fc.optBoolean("supported", false)) {
                    fanRepeatMs = fc.optLong("repeat_interval_ms", 1500L)
                    break
                }
            }
        }

        val dtcMap = LinkedHashMap<String, BlockDtcMapping>()
        val dtcObj = root.optJSONObject("block_dtc_map")
        if (dtcObj != null) {
            val keys = dtcObj.keys()
            while (keys.hasNext()) {
                val code = keys.next().uppercase(Locale.US)
                val entry = dtcObj.optJSONObject(code) ?: continue
                val block = entry.optInt("block", 0)
                if (block <= 0) continue
                val modsArr = entry.optJSONArray("modules")
                val mods = buildList {
                    if (modsArr != null) {
                        for (j in 0 until modsArr.length()) add(modsArr.optInt(j))
                    }
                }
                dtcMap[code] = BlockDtcMapping(
                    code = code,
                    block = block,
                    modules = mods,
                    meaning = entry.optString("meaning", "Battery Block $block Becomes Weak")
                )
            }
        }

        return ToyotaHybridPidSpec(
            version = version,
            keepAliveCommand = keepAliveCmd,
            keepAliveIntervalMs = keepAliveInterval,
            fanRepeatIntervalMs = fanRepeatMs,
            thresholds = thresholds,
            blockDtcMap = dtcMap.ifEmpty { ToyotaHybridPidSpec.defaultBlockDtcMap() }
        )
    }

    /**
     * Suggests the best Toyota / Lexus Hybrid generation profile from model & year.
     */
    fun suggestGeneration(vehicle: VehicleEntity?): ToyotaHybridGeneration {
        if (vehicle == null) return ToyotaHybridGeneration.GEN3_ZVW30_CT200H
        val modelLower = "${vehicle.model} ${vehicle.customName}".lowercase(Locale.US)
        val yearInt = Regex("""(19|20)\d{2}""").find(vehicle.year)?.value?.toIntOrNull()

        return when {
            modelLower.contains("ct200") || modelLower.contains("ct 200") || modelLower.contains("zvw30") ->
                ToyotaHybridGeneration.GEN3_ZVW30_CT200H
            modelLower.contains("nhw20") ->
                ToyotaHybridGeneration.GEN2_NHW20
            modelLower.contains("camry") || modelLower.contains("rav4") || modelLower.contains("rav 4") ||
                modelLower.contains("highlander") || modelLower.contains("zvw50") ||
                modelLower.contains("es300") || modelLower.contains("nx300") || modelLower.contains("rx450") ->
                ToyotaHybridGeneration.GEN4_CAMRY_RAV4
            yearInt != null && yearInt in 2004..2009 ->
                ToyotaHybridGeneration.GEN2_NHW20
            yearInt != null && yearInt in 2010..2015 ->
                ToyotaHybridGeneration.GEN3_ZVW30_CT200H
            yearInt != null && yearInt >= 2016 ->
                ToyotaHybridGeneration.GEN4_CAMRY_RAV4
            else ->
                ToyotaHybridGeneration.GEN3_ZVW30_CT200H
        }
    }

    /**
     * Reassembles ISO 15765-2 (ISO-TP) single-frame or multi-frame CAN responses from ELM327
     * with `ATH1`, `ATS0`, and `ATCAF1` active, strips the expected 2-byte positive response
     * prefix (e.g., `61CE`, `6181`, `6187`, `6195`, `6198`, `6101`, `619B`), and returns
     * unsigned payload bytes (`0..255`) at exact 0-based offsets.
     */
    fun reassembleIsoTpPayload(
        rawResponse: String,
        expectedPrefixHex: String,
        expectedRxHeader: String? = null
    ): IntArray? {
        if (rawResponse.isBlank()) return null
        val prefix = expectedPrefixHex.trim().uppercase(Locale.US).replace(" ", "")
        val rxFilter = expectedRxHeader?.trim()?.uppercase(Locale.US)?.takeIf { it.length == 3 }

        val lines = rawResponse
            .replace("\r", "\n")
            .lines()
            .map { it.trim().uppercase(Locale.US).replace(" ", "") }
            .filter { line ->
                line.isNotBlank() &&
                    !line.contains("SEARCHING") &&
                    !line.contains("NODATA") &&
                    !line.contains("STOPPED") &&
                    !line.contains("ERROR") &&
                    !line.contains("UNABLE") &&
                    !line.startsWith("AT") &&
                    line != "OK" &&
                    line != "?"
            }

        if (lines.isEmpty()) return null

        // Case A: Numbered ISO-TP lines (e.g., "022", "0:6181...", "1:..." or "7EA0:6181...")
        val numberedMatches = lines.mapNotNull { line -> NUMBERED_FRAME_REGEX.matchEntire(line) }
        if (numberedMatches.isNotEmpty()) {
            val filtered = numberedMatches.filter { match ->
                val header = match.groupValues[1]
                rxFilter == null || header.isEmpty() || header == rxFilter
            }
            val declaredLen = lines.firstOrNull { it.length == 3 && HEX_CLEAN_REGEX.matches(it) && it != rxFilter }
                ?.toIntOrNull(16)
            val combinedHex = filtered.joinToString("") { it.groupValues[3] }
            val assembledBytes = hexToUnsignedInts(combinedHex, declaredLen)
            return stripPrefixIfPresent(assembledBytes, prefix)
        }

        // Case B: Raw CAN frames with ATH1 3-char header (e.g., "7EA10226181...", "7EA21...", "7EA03610180")
        val canPayloads = mutableListOf<IntArray>()
        for (line in lines) {
            if (!HEX_CLEAN_REGEX.matches(line)) continue
            val strippedLine = if (line.length >= 5 && line.length % 2 == 1) {
                val canId = line.substring(0, 3)
                if (rxFilter != null && canId != rxFilter) continue
                line.substring(3)
            } else {
                // Even-length line with no 3-char CAN header
                line
            }
            if (strippedLine.length < 2 || strippedLine.length % 2 != 0) continue
            val frameBytes = hexToUnsignedInts(strippedLine, maxBytes = null)
            if (frameBytes.isNotEmpty()) {
                canPayloads.add(frameBytes)
            }
        }

        if (canPayloads.isEmpty()) return null

        // Check if ISO-TP First Frame (PCI high nibble == 0x1) exists
        val firstFrameIdx = canPayloads.indexOfFirst { frame ->
            frame.size >= 3 && ((frame[0] ushr 4) and 0x0F) == 0x1
        }
        if (firstFrameIdx >= 0) {
            val ff = canPayloads[firstFrameIdx]
            val totalLength = ((ff[0] and 0x0F) shl 8) or ff[1]
            val out = ArrayList<Int>(totalLength.coerceAtLeast(16))
            for (i in 2 until ff.size) {
                out.add(ff[i])
            }
            // Append consecutive frames (PCI high nibble == 0x2) in arrival order
            for (fIdx in (firstFrameIdx + 1) until canPayloads.size) {
                val cf = canPayloads[fIdx]
                if (cf.size >= 2 && ((cf[0] ushr 4) and 0x0F) == 0x2) {
                    for (i in 1 until cf.size) {
                        out.add(cf[i])
                    }
                }
            }
            val trimmed = if (totalLength in 1..out.size) {
                out.subList(0, totalLength).toIntArray()
            } else {
                out.toIntArray()
            }
            return stripPrefixIfPresent(trimmed, prefix)
        }

        // Single-frame CAN: PCI high nibble == 0x0 (length in lower nibble 1..7)
        for (frame in canPayloads) {
            val pciType = (frame[0] ushr 4) and 0x0F
            val sfLen = frame[0] and 0x0F
            if (pciType == 0x0 && sfLen in 1..7 && frame.size >= 1 + sfLen) {
                val payload = frame.copyOfRange(1, 1 + sfLen)
                val stripped = stripPrefixIfPresent(payload, prefix)
                if (stripped != null) return stripped
            }
            // Fallback: ATCAF1 already stripped PCI byte so frame starts directly with 61XX
            val direct = stripPrefixIfPresent(frame, prefix)
            if (direct != null) return direct
        }

        // Last resort: join all frame payloads sequentially and search prefix
        val concatenated = canPayloads.flatMap { it.toList() }.toIntArray()
        return stripPrefixIfPresent(concatenated, prefix)
    }

    private fun hexToUnsignedInts(hex: String, maxBytes: Int?): IntArray {
        val count = hex.length / 2
        val limit = if (maxBytes != null && maxBytes in 1..count) maxBytes else count
        val out = IntArray(limit)
        for (i in 0 until limit) {
            val byteStr = hex.substring(i * 2, i * 2 + 2)
            out[i] = (byteStr.toIntOrNull(16) ?: 0) and 0xFF
        }
        return out
    }

    private fun stripPrefixIfPresent(bytes: IntArray, expectedPrefixHex: String): IntArray? {
        if (bytes.isEmpty()) return null
        // Negative UDS response: 7F <service> <nrc>
        if (bytes.size >= 3 && bytes[0] == 0x7F) return null
        val prefixBytes = hexToUnsignedInts(expectedPrefixHex, maxBytes = null)
        if (prefixBytes.isEmpty() || bytes.size < prefixBytes.size) return null

        // Match at index 0 first, or search within first 2 bytes (defensive for odd clone formatting)
        val maxOffset = min(2, bytes.size - prefixBytes.size)
        for (offset in 0..maxOffset) {
            var matched = true
            for (k in prefixBytes.indices) {
                if (bytes[offset + k] != prefixBytes[k]) {
                    matched = false
                    break
                }
            }
            if (matched) {
                return bytes.copyOfRange(offset + prefixBytes.size, bytes.size)
            }
        }
        return null
    }

    // --- Exact PID Decoders (0-based offsets AFTER stripping 61XX prefix) ---

    fun decodeGen2_21CE(data: IntArray): Gen2Pid21CE? {
        if (data.size < 31) return null
        val soc = data[0] * 0.5
        val current = ((data[1] * 256 + data[2]) / 100.0) - 327.68
        val blocks = buildList {
            for (i in 0 until 14) {
                val hi = data[3 + 2 * i]
                val lo = data[4 + 2 * i]
                val v = ((hi * 256 + lo) / 100.0) - 327.68
                add(v)
            }
        }
        return Gen2Pid21CE(
            socPercent = soc.coerceIn(0.0, 100.0),
            hvCurrentAmps = current,
            blockVoltages = blocks
        )
    }

    fun decodeGen2_21CF(data: IntArray): Gen2Pid21CF? {
        if (data.size < 3) return null
        val intake = decodeToyota16BitTempC(data[0], data[1]).takeIf { it in -40.0..100.0 }
        val fanV = (data[2] * 0.2) - 25.6
        val inferredFan = when {
            fanV < 0.5 -> 0
            fanV < 3.5 -> 1
            fanV < 5.5 -> 2
            fanV < 7.5 -> 3
            fanV < 9.5 -> 4
            fanV < 11.2 -> 5
            else -> 6
        }
        val chargeLimit = data.getOrNull(4)?.let { (it - 64).toDouble() }
        val dischargeLimit = data.getOrNull(5)?.let { (it - 64).toDouble() }
        val t1 = if (data.size >= 8) decodeToyota16BitTempC(data[6], data[7]).takeIf { it in -40.0..100.0 } else null
        val t2 = if (data.size >= 10) decodeToyota16BitTempC(data[8], data[9]).takeIf { it in -40.0..100.0 } else null
        val t3 = if (data.size >= 12) decodeToyota16BitTempC(data[10], data[11]).takeIf { it in -40.0..100.0 } else null
        return Gen2Pid21CF(
            intakeAirTempC = intake,
            fanMotorVoltageV = fanV,
            inferredFanLevel = inferredFan,
            chargeLimitKw = chargeLimit,
            dischargeLimitKw = dischargeLimit,
            temp1C = t1,
            temp2C = t2,
            temp3C = t3
        )
    }

    fun decodeGen2_21D0(data: IntArray): Gen2Pid21D0? {
        if (data.size < 16) return null
        val minV = ((data[9] * 256 + data[10]) / 100.0) - 327.68
        val minIdx = (data[11] + 1).takeIf { it in 1..14 }
        val maxV = ((data[12] * 256 + data[13]) / 100.0) - 327.68
        val maxIdx = (data[14] + 1).takeIf { it in 1..14 }
        val resistances = buildList {
            for (i in 0 until 14) {
                val idx = 15 + i
                if (idx < data.size) add(data[idx].toDouble())
            }
        }
        return Gen2Pid21D0(
            minBlockVoltageV = minV.takeIf { it in 2.0..25.0 },
            minBlockIndex = minIdx,
            maxBlockVoltageV = maxV.takeIf { it in 2.0..25.0 },
            maxBlockIndex = maxIdx,
            blockResistancesMohm = resistances
        )
    }

    fun decodeGen34_2181(data: IntArray, maxBlocks: Int = 14): List<Double> {
        val availablePairs = min(maxBlocks, data.size / 2)
        if (availablePairs <= 0) return emptyList()
        val rawVoltages = buildList {
            for (i in 0 until availablePairs) {
                val v = ((data[2 * i] * 256 + data[2 * i + 1]) * 79.99) / 65535.0
                add(v)
            }
        }
        // On Gen 4 14-block trims, bytes 28..33 may hold aux 12V or status rather than V15..V17.
        // Keep blocks 15..17 only if all 3 are plausible block voltages near the pack median.
        if (maxBlocks > 14 && rawVoltages.size > 14) {
            val base14 = rawVoltages.take(14)
            val medianBase = base14.sorted()[base14.size / 2]
            val extra = rawVoltages.drop(14)
            val extraPlausible = extra.all { it in 2.0..25.0 && abs(it - medianBase) <= 4.5 }
            if (!extraPlausible) {
                return base14
            }
        }
        return rawVoltages
    }

    /**
     * Exact Gen 3 / Gen 4 temperature formula:
     * `((256 * A + B) * 255.9) / 65535.0 - 50.0` (STRICTLY -50.0, NEVER -40.0!).
     */
    fun decodeToyota16BitTempC(highByte: Int, lowByte: Int): Double =
        (((highByte and 0xFF) * 256 + (lowByte and 0xFF)) * 255.9) / 65535.0 - 50.0

    fun decodeGen34_2187(data: IntArray): Gen34Pid2187? {
        if (data.size < 2) return null
        val intake = decodeToyota16BitTempC(data[0], data[1])
        val t1 = if (data.size >= 4) decodeToyota16BitTempC(data[2], data[3]) else null
        val t2 = if (data.size >= 6) decodeToyota16BitTempC(data[4], data[5]) else null
        val t3 = if (data.size >= 8) decodeToyota16BitTempC(data[6], data[7]) else null
        return Gen34Pid2187(
            intakeAirTempC = intake,
            temp1C = t1,
            temp2C = t2,
            temp3C = t3
        )
    }

    fun decodeGen34_2195(data: IntArray, maxBlocks: Int = 17): List<Double> {
        val count = min(maxBlocks, data.size)
        return List(count) { i -> data[i].toDouble() }
    }

    fun decodeGen34_2198(data: IntArray): Gen34Pid2198? {
        if (data.size < 2) return null
        val current = ((data[0] * 256 + data[1]) - 32768.0) / 100.0
        val chargeLimit = data.getOrNull(2)?.let { (it * 0.5) - 64.0 }
        val dischargeLimit = data.getOrNull(3)?.let { (it * 0.5) - 64.0 }
        return Gen34Pid2198(
            hvCurrentAmps = current,
            chargeLimitKw = chargeLimit,
            dischargeLimitKw = dischargeLimit
        )
    }

    fun decodeGen34_2101(data: IntArray): Double? {
        if (data.isEmpty()) return null
        return ((data[0] / 255.0) * 100.0).coerceIn(0.0, 100.0)
    }

    fun decodeGen34_219B(data: IntArray): Int? {
        if (data.isEmpty()) return null
        return data[0].coerceIn(0, 6)
    }

    // --- Health Computation, Thresholds, DTC Block Mapping & Fan Safety Curve ---

    fun resolveHighlightedDtcBlocks(
        codes: Collection<String>,
        spec: ToyotaHybridPidSpec = ToyotaHybridPidSpec()
    ): Map<Int, String> {
        val result = LinkedHashMap<Int, String>()
        codes.forEach { raw ->
            val normalized = raw.trim().uppercase(Locale.US)
            val mapping = spec.blockDtcMap[normalized]
            if (mapping != null) {
                result[mapping.block] = mapping.code
            }
        }
        return result
    }

    fun classifyDeltaVoltage(
        deltaV: Double,
        thresholds: HybridBatteryThresholds = HybridBatteryThresholds()
    ): BatteryHealthGrade = when {
        deltaV <= thresholds.deltaHealthyMax -> BatteryHealthGrade.HEALTHY
        deltaV <= thresholds.deltaFairMax -> BatteryHealthGrade.FAIR
        deltaV <= thresholds.deltaWarningMax -> BatteryHealthGrade.WARNING
        else -> BatteryHealthGrade.CRITICAL
    }

    fun estimateHealthPercent(
        deltaV: Double,
        thresholds: HybridBatteryThresholds = HybridBatteryThresholds()
    ): Int {
        val points = thresholds.efficiencyScale.sortedBy { it.deltaV }
        if (points.isEmpty()) return 100
        if (deltaV <= points.first().deltaV) return points.first().approxHealthPct
        if (deltaV >= points.last().deltaV) return points.last().approxHealthPct

        for (i in 0 until points.lastIndex) {
            val p0 = points[i]
            val p1 = points[i + 1]
            if (deltaV in p0.deltaV..p1.deltaV) {
                val span = (p1.deltaV - p0.deltaV).coerceAtLeast(0.0001)
                val t = (deltaV - p0.deltaV) / span
                val pct = p0.approxHealthPct + t * (p1.approxHealthPct - p0.approxHealthPct)
                return pct.roundToInt().coerceIn(0, 100)
            }
        }
        return 0
    }

    fun classifyBatteryTemp(
        tempC: Double,
        thresholds: HybridBatteryThresholds = HybridBatteryThresholds()
    ): TempHealthGrade = when {
        tempC >= thresholds.tempOverheatDanger -> TempHealthGrade.OVERHEAT
        tempC >= thresholds.tempHotCritical -> TempHealthGrade.HOT
        tempC >= thresholds.tempWarmWarning -> TempHealthGrade.WARM
        else -> TempHealthGrade.OPTIMAL
    }

    /**
     * Returns the minimum safe cooling fan speed (0..6) required by the spec's
     * `recommended_fan_safety_curve` for the given maximum battery temperature.
     */
    fun minRequiredFanSpeedForTemp(
        maxBatteryTempC: Double?,
        thresholds: HybridBatteryThresholds = HybridBatteryThresholds()
    ): Int {
        if (maxBatteryTempC == null) return 0
        var minSpeed = 0
        for (step in thresholds.fanSafetyCurve.sortedBy { it.tempCGe }) {
            if (maxBatteryTempC >= step.tempCGe) {
                minSpeed = max(minSpeed, step.minFanSpeed)
            }
        }
        return minSpeed.coerceIn(0, 6)
    }

    /**
     * Enforces the safety curve so active fan override NEVER commands a speed lower than
     * what the battery temperature safety curve mandates (while allowing 0 = Auto to hand back
     * control to the Toyota HV ECU).
     */
    fun enforceFanSafetySpeed(
        requestedSpeed: Int,
        maxBatteryTempC: Double?,
        thresholds: HybridBatteryThresholds = HybridBatteryThresholds()
    ): Int {
        val clamped = requestedSpeed.coerceIn(0, 6)
        if (clamped == 0) return 0 // Auto returns full control to Toyota ECU
        val minSafe = minRequiredFanSpeedForTemp(maxBatteryTempC, thresholds)
        return max(clamped, minSafe).coerceIn(1, 6)
    }

    fun buildFanOverrideCommand(speedLevel: Int): String =
        String.format(Locale.US, "308106%02X", speedLevel.coerceIn(0, 6))

    fun isPositiveFanControlResponse(rawResponse: String): Boolean {
        val compact = rawResponse.uppercase(Locale.US).replace(" ", "").replace("\r", "").replace("\n", "")
        return compact.contains("7081")
    }

    fun buildSnapshot(
        generation: ToyotaHybridGeneration,
        blockVoltages: List<Double>,
        blockResistancesMohm: List<Double> = emptyList(),
        socPercent: Double? = null,
        hvCurrentAmps: Double? = null,
        intakeAirTempC: Double? = null,
        temp1C: Double? = null,
        temp2C: Double? = null,
        temp3C: Double? = null,
        fanSpeedMode: Int? = null,
        fanMotorVoltageV: Double? = null,
        chargeLimitKw: Double? = null,
        dischargeLimitKw: Double? = null,
        dtcHighlightedBlocks: Map<Int, String> = emptyMap(),
        spec: ToyotaHybridPidSpec = ToyotaHybridPidSpec(),
        timestamp: Long = System.currentTimeMillis()
    ): HybridBatterySnapshot {
        val thresholds = spec.thresholds

        val minV = blockVoltages.minOrNull()
        val maxV = blockVoltages.maxOrNull()
        val deltaV = if (minV != null && maxV != null) max(0.0, maxV - minV) else null
        val packV = blockVoltages.takeIf { it.isNotEmpty() }?.sum()
        val powerKw = if (packV != null && hvCurrentAmps != null) (packV * hvCurrentAmps) / 1000.0 else null

        val minIdx = if (minV != null) blockVoltages.indexOfFirst { it == minV } + 1 else null
        val maxIdx = if (maxV != null) blockVoltages.indexOfFirst { it == maxV } + 1 else null

        val validResistances = blockResistancesMohm.take(blockVoltages.size.coerceAtLeast(blockResistancesMohm.size))
            .filter { it > 0.0 }
        val minIr = validResistances.minOrNull()
        val maxIr = validResistances.maxOrNull()

        val blockCount = max(blockVoltages.size, blockResistancesMohm.size)
        val readings = List(blockCount) { idx ->
            val blockNum = idx + 1
            val v = blockVoltages.getOrNull(idx) ?: 0.0
            val ir = blockResistancesMohm.getOrNull(idx)
            val diffFromMax = if (maxV != null && v > 0.0) maxV - v else 0.0
            val isWeakestV = minIdx == blockNum && deltaV != null && deltaV > 0.05
            val isHighestV = maxIdx == blockNum && deltaV != null && deltaV > 0.05
            val isVoltageWeak = deltaV != null && deltaV > thresholds.deltaHealthyMax &&
                diffFromMax >= (deltaV * 0.65).coerceAtLeast(thresholds.deltaHealthyMax)
            val isResistanceHigh = ir != null && (
                ir >= thresholds.irFairMax ||
                    (minIr != null && (ir - minIr) >= thresholds.irImbalanceDeltaWarning)
                )
            HybridBlockReading(
                blockNumber = blockNum,
                voltageV = v,
                internalResistanceMohm = ir,
                isWeakestVoltage = isWeakestV,
                isHighestVoltage = isHighestV,
                isVoltageWeak = isVoltageWeak,
                isResistanceHigh = isResistanceHigh,
                linkedDtcCode = dtcHighlightedBlocks[blockNum]
            )
        }

        // Combine deltaV grade + internal resistance grade for overall pack health
        val dvGrade = deltaV?.let { classifyDeltaVoltage(it, thresholds) } ?: BatteryHealthGrade.HEALTHY
        val irGrade = when {
            maxIr == null -> BatteryHealthGrade.HEALTHY
            maxIr >= thresholds.irCriticalMin -> BatteryHealthGrade.CRITICAL
            maxIr >= thresholds.irWarningMax -> BatteryHealthGrade.WARNING
            maxIr >= thresholds.irFairMax || (minIr != null && (maxIr - minIr) >= thresholds.irImbalanceDeltaWarning) ->
                BatteryHealthGrade.FAIR
            else -> BatteryHealthGrade.HEALTHY
        }
        val overallGrade = if (irGrade.ordinal > dvGrade.ordinal) irGrade else dvGrade
        val approxPct = deltaV?.let { estimateHealthPercent(it, thresholds) }

        val batteryTemps = listOfNotNull(temp1C, temp2C, temp3C)
        val maxBattTemp = batteryTemps.maxOrNull() ?: intakeAirTempC
        val tempGrade = maxBattTemp?.let { classifyBatteryTemp(it, thresholds) } ?: TempHealthGrade.OPTIMAL
        val minSafetyFan = minRequiredFanSpeedForTemp(maxBattTemp, thresholds)

        return HybridBatterySnapshot(
            generation = generation,
            timestamp = timestamp,
            blocks = readings,
            socPercent = socPercent,
            hvCurrentAmps = hvCurrentAmps,
            packVoltageV = packV,
            powerKw = powerKw,
            deltaVoltageV = deltaV,
            minBlockVoltageV = minV,
            minBlockIndex = minIdx,
            maxBlockVoltageV = maxV,
            maxBlockIndex = maxIdx,
            minResistanceMohm = minIr,
            maxResistanceMohm = maxIr,
            intakeAirTempC = intakeAirTempC,
            temp1C = temp1C,
            temp2C = temp2C,
            temp3C = temp3C,
            fanSpeedMode = fanSpeedMode,
            fanMotorVoltageV = fanMotorVoltageV,
            chargeLimitKw = chargeLimitKw,
            dischargeLimitKw = dischargeLimitKw,
            healthGrade = overallGrade,
            approxHealthPct = approxPct,
            maxBatteryTempC = maxBattTemp,
            tempGrade = tempGrade,
            minSafetyFanSpeed = minSafetyFan
        )
    }

    /**
     * Converts a live [HybridBatterySnapshot] into a rich Georgian [DiagnosticAnalysisResult]
     * so saving to the vehicle's Garage History works 100% offline and can also be analyzed
     * further by Gemini Follow-Up Chat ("მეორე აზრი").
     */
    fun buildSnapshotDiagnosticResult(
        snapshot: HybridBatterySnapshot,
        vehicle: VehicleEntity
    ): DiagnosticAnalysisResult {
        val dvStr = snapshot.deltaVoltageV?.let { String.format(Locale.US, "%.2f V", it) } ?: "—"
        val socStr = snapshot.socPercent?.let { String.format(Locale.US, "%.1f%%", it) } ?: "—"
        val packStr = snapshot.packVoltageV?.let { String.format(Locale.US, "%.1f V", it) } ?: "—"
        val curStr = snapshot.hvCurrentAmps?.let { String.format(Locale.US, "%+.1f A", it) } ?: "—"
        val kwStr = snapshot.powerKw?.let { String.format(Locale.US, "%+.2f kW", it) } ?: "—"
        val tempStr = snapshot.maxBatteryTempC?.let { String.format(Locale.US, "%.1f °C", it) } ?: "—"

        val weakBlocks = snapshot.blocks.filter { it.isVoltageWeak || it.isResistanceHigh || it.linkedDtcCode != null }
        val inferredDtcCodes = buildList {
            if ((snapshot.deltaVoltageV ?: 0.0) >= 0.80) add("P0A80")
            snapshot.blocks.forEach { b ->
                if (b.linkedDtcCode != null) {
                    add(b.linkedDtcCode)
                } else if (b.isVoltageWeak && (snapshot.deltaVoltageV ?: 0.0) >= 0.60 && b.blockNumber in 1..17) {
                    add("P30${10 + b.blockNumber}")
                }
            }
        }.distinct()

        val driveability = when {
            snapshot.healthGrade == BatteryHealthGrade.CRITICAL || snapshot.tempGrade == TempHealthGrade.OVERHEAT ->
                DriveabilityLevel.DO_NOT_DRIVE
            snapshot.healthGrade == BatteryHealthGrade.WARNING || snapshot.tempGrade == TempHealthGrade.HOT ->
                DriveabilityLevel.CAUTION
            else ->
                DriveabilityLevel.SAFE
        }

        val blockBreakdown = snapshot.blocks.joinToString(", ") { b ->
            val irPart = b.internalResistanceMohm?.let { " / ${it.roundToInt()} mΩ" } ?: ""
            "B%02d: %.2fV%s".format(Locale.US, b.blockNumber, b.voltageV, irPart)
        }

        val summary = buildString {
            append("ჰიბრიდული HV ბატარეის ტესტი (${snapshot.generation.shortChipLabelKa}): ")
            append("მდგომარეობა — ${snapshot.healthGrade.labelKa}")
            snapshot.approxHealthPct?.let { append(" (~$it%)") }
            append(". ΔV = $dvStr, SOC = $socStr, Pack = $packStr, დენი = $curStr ($kwStr), მაქს. ტემპერატურა = $tempStr.")
        }

        val rootTitle = when (snapshot.healthGrade) {
            BatteryHealthGrade.HEALTHY -> "ჰიბრიდული HV ბატარეა ნორმაშია (ΔV $dvStr)"
            BatteryHealthGrade.FAIR -> "HV ბატარეაში მსუბუქი დისბალანსი / ცვეთა (ΔV $dvStr)"
            BatteryHealthGrade.WARNING -> "სუსტი HV ბლოკის ნიშნები — რეკომენდებულია ბალანსირება (ΔV $dvStr)"
            BatteryHealthGrade.CRITICAL -> "კრიტიკული HV ბლოკების დისბალანსი — P0A80 რისკი (ΔV $dvStr)"
        }

        val explanation = buildString {
            appendLine("ავტომობილი: ${vehicle.customName} (${snapshot.generation.titleKa})")
            appendLine("• ΔV (მაქს - მინ): $dvStr (მინ ბლოკი #${snapshot.minBlockIndex ?: "-"}: ${snapshot.minBlockVoltageV?.let { String.format(Locale.US, "%.2fV", it) } ?: "-"}, მაქს ბლოკი #${snapshot.maxBlockIndex ?: "-"}: ${snapshot.maxBlockVoltageV?.let { String.format(Locale.US, "%.2fV", it) } ?: "-"})")
            appendLine("• Pack ძაბვა: $packStr | SOC: $socStr | დენი: $curStr | სიმძლავრე: $kwStr")
            if (snapshot.minResistanceMohm != null && snapshot.maxResistanceMohm != null) {
                appendLine("• შიდა წინაღობა (IR): ${snapshot.minResistanceMohm.roundToInt()}–${snapshot.maxResistanceMohm.roundToInt()} mΩ")
            }
            appendLine("• ტემპერატურები: Intake=${snapshot.intakeAirTempC?.let { String.format(Locale.US, "%.1f°C", it) } ?: "-"}, T1=${snapshot.temp1C?.let { String.format(Locale.US, "%.1f°C", it) } ?: "-"}, T2=${snapshot.temp2C?.let { String.format(Locale.US, "%.1f°C", it) } ?: "-"}, T3=${snapshot.temp3C?.let { String.format(Locale.US, "%.1f°C", it) } ?: "-"} | ვენტილატორი: ${snapshot.fanSpeedMode ?: "-"}/6")
            if (blockBreakdown.isNotBlank()) {
                append("• ბლოკების ჩვენებები: $blockBreakdown")
            }
        }

        val dominoItems = weakBlocks.map { b ->
            val codeTag = b.linkedDtcCode ?: "B%02d".format(Locale.US, b.blockNumber)
            val reasonParts = buildList {
                if (b.isVoltageWeak) add("ძაბვის ვარდნა (${String.format(Locale.US, "%.2f V", b.voltageV)})")
                if (b.isResistanceHigh && b.internalResistanceMohm != null) add("მაღალი წინაღობა (${b.internalResistanceMohm.roundToInt()} mΩ)")
                if (b.linkedDtcCode != null) add("აქტიური DTC ${b.linkedDtcCode}")
            }.joinToString(" + ")
            DominoEffectItem(
                code = codeTag,
                title = "ბლოკი #${b.blockNumber} (${b.modulesLabel})",
                linkedExplanation = reasonParts.ifBlank { "შესამოწმებელი ბლოკი" }
            )
        }

        val actionSteps = buildList {
            if (snapshot.healthGrade == BatteryHealthGrade.CRITICAL || snapshot.healthGrade == BatteryHealthGrade.WARNING) {
                val weakNums = weakBlocks.map { "#${it.blockNumber}" }.joinToString(", ").ifBlank { "#${snapshot.minBlockIndex ?: 1}" }
                add(
                    ActionStep(
                        stepNumber = 1,
                        title = "დატვირთვის ტესტი და სუსტი ბლოკების ($weakNums) შემოწმება",
                        detail = "გადაამოწმეთ ΔV საშუალო დატვირთვის ქვეშ (15–30 A განმუხტვა). თუ ΔV აჭარბებს 0.8V-ს, შეამოწმეთ სუსტი ბლოკების მოდულები და შინების (busbars) კოროზია.",
                        priority = "მაღალი"
                    )
                )
            } else {
                add(
                    ActionStep(
                        stepNumber = 1,
                        title = "პროფილაქტიკური დაკვირვება",
                        detail = "ბლოკების ძაბვის სხვაობა ($dvStr) დამაკმაყოფილებელ დიაპაზონშია. შეინახეთ ჩანაწერი მომავალი შედარებისთვის.",
                        priority = "დაბალი"
                    )
                )
            }
            if (snapshot.tempGrade != TempHealthGrade.OPTIMAL) {
                add(
                    ActionStep(
                        stepNumber = 2,
                        title = "გაგრილების ფილტრისა და ვენტილატორის გაწმენდა",
                        detail = "ბატარეის ტემპერატურამ მიაღწია $tempStr-ს. გაწმინდეთ უკანა სავარძლის გვერდითა ჰაერის შემწოვი ბადე და შეამოწმეთ HV ვენტილატორის მუშაობა.",
                        priority = if (snapshot.tempGrade == TempHealthGrade.OVERHEAT) "სასწრაფო" else "მაღალი"
                    )
                )
            }
        }

        val benignInfo = listOf(
            BenignInfoItem(
                code = "HV_TEST",
                title = "პროტოკოლი: ${snapshot.generation.txHeader}/${snapshot.generation.rxHeader}",
                explanation = "ჩაწერილია ${snapshot.blocks.size} ბლოკის რეალური OBD2 CAN (ISO-TP) მონაცემი."
            )
        )

        return DiagnosticAnalysisResult(
            summary = summary,
            driveability = driveability,
            detectedCodes = inferredDtcCodes,
            rootCause = RootCauseBlock(
                primaryCodes = inferredDtcCodes.ifEmpty { listOf("HV_PACK") },
                title = rootTitle,
                affectedSystem = "Toyota / Lexus HV ბატარეის სისტემა",
                explanation = explanation,
                crossCorrelationReason = "მონაცემები გათვლილია რეალური ISO-TP ბლოკების ძაბვისა (ΔV) და შიდა წინაღობის (mΩ) მიხედვით.",
                confidence = "მაღალი"
            ),
            dominoEffects = dominoItems,
            benignInfo = benignInfo,
            actionPlan = actionSteps,
            previousComparison = PreviousScanComparison(
                hasPreviousScan = false,
                resolvedCodes = emptyList(),
                persistingCodes = emptyList(),
                newCodes = emptyList(),
                summary = ""
            )
        )
    }
}
