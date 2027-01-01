package com.example.data.util

import com.example.data.model.DecodedVehicleDraft

object TeslaVinDecoder {

    private val VIN_REGEX = Regex("^[A-HJ-NPR-Z0-9]{17}$")
    private val TESLA_WMIS = setOf("5YJ", "7SA", "LRW", "XP7", "SFZ", "7G2")

    fun normalizeVin(raw: String): String =
        raw.uppercase().filter { it.isLetterOrDigit() }.take(17)

    fun isValidVinFormat(vin: String): Boolean = VIN_REGEX.matches(normalizeVin(vin))

    fun isTeslaWmi(vin: String): Boolean {
        val clean = normalizeVin(vin)
        return clean.length >= 3 && clean.substring(0, 3) in TESLA_WMIS
    }

    const val ONE_TIME_VEHICLE_ID = -100L
    const val ONE_TIME_VIN_MARKER = "ერთჯერადი"

    val ONE_TIME_MODELS: List<String> = listOf(
        "Model S",
        "Model 3",
        "Model X",
        "Model Y",
        "Cybertruck"
    )

    fun availableYearsForModel(model: String): List<String> {
        val minYear = when (model) {
            "Model S" -> 2012
            "Model X" -> 2015
            "Model 3" -> 2017
            "Model Y" -> 2020
            "Cybertruck" -> 2024
            else -> 2012
        }
        return (2027 downTo minYear).map { it.toString() }
    }

    fun createOneTimeVehicle(model: String, year: String): com.example.data.local.VehicleEntity =
        createOneTimeVehicle(
            brand = com.example.data.model.VehicleBrandCatalog.BRAND_TESLA,
            model = model,
            year = year
        )

    fun createOneTimeVehicle(
        brand: String,
        model: String,
        year: String
    ): com.example.data.local.VehicleEntity {
        val cleanBrand = com.example.data.model.VehicleBrandCatalog.normalizeBrandName(brand)
            .ifBlank { com.example.data.model.VehicleBrandCatalog.BRAND_TESLA }
        val cleanModel = model.trim()
        val cleanYear = year.trim()
        val yearInt = cleanYear.toIntOrNull()
        val isTesla = cleanBrand.equals(com.example.data.model.VehicleBrandCatalog.BRAND_TESLA, ignoreCase = true)

        if (isTesla) {
            val modelChar = when {
                cleanModel.contains("Cybertruck", ignoreCase = true) -> 'C'
                cleanModel.contains("Model Y", ignoreCase = true) -> 'Y'
                cleanModel.contains("Model 3", ignoreCase = true) -> '3'
                cleanModel.contains("Model X", ignoreCase = true) -> 'X'
                cleanModel.contains("Model S", ignoreCase = true) -> 'S'
                else -> 'Y'
            }
            val fullModelName = if (cleanModel.startsWith("Tesla", ignoreCase = true)) {
                cleanModel
            } else {
                "Tesla $cleanModel"
            }
            return com.example.data.local.VehicleEntity(
                id = ONE_TIME_VEHICLE_ID,
                vin = ONE_TIME_VIN_MARKER,
                customName = "$cleanModel $cleanYear".trim(),
                brand = cleanBrand,
                model = fullModelName,
                year = cleanYear,
                trim = "ერთჯერადი სესია",
                drivetrain = if (modelChar == 'C') "Dual / Tri-Motor AWD" else "RWD / AWD",
                heatPump = decodeHeatPump(modelChar, yearInt),
                hvBatteryType = "ლითიუმ-იონური (HV)",
                lvBatteryType = decodeLvBattery(modelChar, yearInt),
                factory = ""
            )
        }

        val displayModel = if (cleanModel.startsWith(cleanBrand, ignoreCase = true)) {
            cleanModel
        } else {
            "$cleanBrand $cleanModel".trim()
        }
        return com.example.data.local.VehicleEntity(
            id = ONE_TIME_VEHICLE_ID,
            vin = ONE_TIME_VIN_MARKER,
            customName = "$displayModel $cleanYear".trim(),
            brand = cleanBrand,
            model = cleanModel.ifBlank { displayModel },
            year = cleanYear,
            trim = "ერთჯერადი სესია",
            drivetrain = "სტანდარტული",
            heatPump = "სტანდარტული / OBD2",
            hvBatteryType = "სტანდარტული / ჰიბრიდი / EV",
            lvBatteryType = "12V სისტემა",
            factory = ""
        )
    }

    fun extractVinFromText(text: String): String? {
        val candidates = Regex("[A-HJ-NPR-Z0-9]{17}")
            .findAll(text.uppercase().replace("O", "0").replace("I", "1").replace("Q", "0"))
            .map { it.value }
            .toList()
        return candidates.firstOrNull { isTeslaWmi(it) } ?: candidates.firstOrNull()
    }

    fun decodeLocally(rawVin: String): DecodedVehicleDraft {
        val vin = normalizeVin(rawVin)
        if (vin.length < 11) {
            return DecodedVehicleDraft(vin = vin, sourceNote = "არასრული VIN კოდი")
        }

        val wmi = vin.substring(0, 3)
        val modelChar = vin[3]
        val batteryChar = vin[6]
        val motorChar = vin[7]
        val yearChar = vin[9]
        val plantChar = vin[10]

        val yearInt = decodeModelYear(yearChar)
        val yearStr = yearInt?.toString() ?: "უცნობი"
        val detectedBrand = com.example.data.model.VehicleBrandCatalog.detectBrandFromVin(vin).orEmpty()

        if (wmi !in TESLA_WMIS) {
            return DecodedVehicleDraft(
                vin = vin,
                customName = listOf(detectedBrand.ifBlank { "ავტომობილი" }, yearInt?.toString().orEmpty())
                    .filter { it.isNotBlank() }
                    .joinToString(" "),
                brand = detectedBrand,
                model = detectedBrand,
                year = yearStr,
                trim = "",
                drivetrain = "",
                heatPump = "",
                hvBatteryType = "",
                lvBatteryType = "12V",
                factory = "",
                sourceNote = "ლოკალური VIN დეკოდერი"
            )
        }

        val model = when (modelChar) {
            'S' -> "Tesla Model S"
            '3' -> "Tesla Model 3"
            'X' -> "Tesla Model X"
            'Y' -> "Tesla Model Y"
            'C' -> "Tesla Cybertruck"
            'R' -> "Tesla Roadster"
            else -> "Tesla"
        }

        val factory = when {
            wmi == "LRW" || plantChar == 'C' -> "Gigafactory Shanghai (ჩინეთი)"
            wmi == "XP7" || plantChar == 'B' -> "Gigafactory Berlin (გერმანია)"
            plantChar == 'A' -> "Gigafactory Texas (აშშ)"
            plantChar == 'F' -> "Fremont Factory (აშშ)"
            plantChar == 'N' -> "Gigafactory Nevada (აშშ)"
            else -> "Tesla Factory"
        }

        val (drivetrain, trim) = decodeDriveAndTrim(modelChar, motorChar, yearInt)
        val heatPump = decodeHeatPump(modelChar, yearInt)
        val hvBattery = decodeHvBattery(modelChar, batteryChar, wmi, trim, yearInt)
        val lvBattery = decodeLvBattery(modelChar, yearInt)

        return DecodedVehicleDraft(
            vin = vin,
            customName = "$model ${yearInt ?: ""}".trim(),
            brand = com.example.data.model.VehicleBrandCatalog.BRAND_TESLA,
            model = model,
            year = yearStr,
            trim = trim,
            drivetrain = drivetrain,
            heatPump = heatPump,
            hvBatteryType = hvBattery,
            lvBatteryType = lvBattery,
            factory = factory,
            sourceNote = "ლოკალური Tesla VIN დეკოდერი"
        )
    }

    private fun decodeModelYear(char: Char): Int? = when (char) {
        'C' -> 2012
        'D' -> 2013
        'E' -> 2014
        'F' -> 2015
        'G' -> 2016
        'H' -> 2017
        'J' -> 2018
        'K' -> 2019
        'L' -> 2020
        'M' -> 2021
        'N' -> 2022
        'P' -> 2023
        'R' -> 2024
        'S' -> 2025
        'T' -> 2026
        'V' -> 2027
        else -> null
    }

    private fun decodeDriveAndTrim(modelChar: Char, motorChar: Char, year: Int?): Pair<String, String> {
        return when (modelChar) {
            '3', 'Y' -> when (motorChar) {
                'A', 'R', 'S', 'J' -> "RWD (უკანა წამყვანი)" to "Standard Range / RWD"
                'B', 'E', 'D', 'K' -> "Dual Motor AWD" to "Long Range"
                'C', 'F', 'L', 'T' -> "Dual Motor AWD" to "Performance"
                else -> "Dual Motor AWD" to "Long Range"
            }
            'S', 'X' -> when (motorChar) {
                '1', '3' -> "RWD (უკანა წამყვანი)" to "Standard Range"
                '2', '4', '5', 'A', 'E' -> "Dual Motor AWD" to "Long Range"
                '6', 'F' -> "Tri-Motor AWD" to "Plaid"
                'B', 'C', 'D', 'P' -> "Dual Motor AWD" to "Performance"
                else -> if ((year ?: 2020) >= 2021) "Dual Motor AWD" to "Long Range" else "AWD" to "Long Range"
            }
            'C' -> when (motorChar) {
                'E' -> "Tri-Motor AWD" to "Cyberbeast"
                'D' -> "Dual Motor AWD" to "All-Wheel Drive"
                else -> "Dual Motor AWD" to "Foundation / AWD"
            }
            else -> "AWD" to "Standard"
        }
    }

    private fun decodeHeatPump(modelChar: Char, year: Int?): String {
        val y = year ?: return "დაუზუსტებელი"
        return when (modelChar) {
            'Y' -> "დიახ (Octovalve სითბური ტუმბო)"
            '3' -> if (y >= 2021) "დიახ (Octovalve სითბური ტუმბო)" else "არა (PTC ელექტრო გამათბობელი)"
            'S', 'X' -> if (y >= 2021) "დიახ (Refresh სითბური ტუმბო)" else "არა (PTC გამათბობელი)"
            'C' -> "დიახ (სითბური ტუმბო)"
            else -> "დაუზუსტებელი"
        }
    }

    private fun decodeHvBattery(
        modelChar: Char,
        batteryChar: Char,
        wmi: String,
        trim: String,
        year: Int?
    ): String {
        if (batteryChar == 'F') return "LFP (ლითიუმ-რკინა-ფოსფატი)"
        val y = year ?: 2021
        return when {
            (modelChar == '3' || modelChar == 'Y') && trim.contains("Standard") && (y >= 2022 || wmi == "LRW") ->
                "LFP (ლითიუმ-რკინა-ფოსფატი)"
            wmi == "LRW" || wmi == "XP7" -> "NMC / LFP (ლითიუმ-იონური)"
            else -> "NCA / NMC (ლითიუმ-იონური)"
        }
    }

    private fun decodeLvBattery(modelChar: Char, year: Int?): String {
        val y = year ?: return "12V / 16V დაუზუსტებელი"
        return when (modelChar) {
            'S', 'X' -> if (y >= 2021) "16V Li-Ion (ლითიუმ-იონური)" else "12V ტყვია-მჟავა (Lead-Acid)"
            '3', 'Y' -> if (y >= 2022) "16V Li-Ion (ლითიუმ-იონური)" else "12V ტყვია-მჟავა (Lead-Acid)"
            'C' -> "48V არქიტექტურა"
            else -> "12V / 16V"
        }
    }
}
