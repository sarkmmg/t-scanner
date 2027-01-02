package com.example.data.model

data class VehicleBrandOption(
    val name: String,
    val slug: String,
    val isPopular: Boolean = false,
    val isGenericObd2: Boolean = false
) {
    val canonicalDbFileName: String
        get() = if (isGenericObd2) "generic_obd2_ka.json" else "${slug}_alerts_ka.json"
}

object VehicleBrandCatalog {

    const val BRAND_TESLA = "Tesla"
    const val BRAND_BMW = "BMW"
    const val BRAND_MERCEDES = "Mercedes-Benz"
    const val BRAND_GENERIC_OBD2 = "Generic OBD2"

    val POPULAR_BRANDS: List<VehicleBrandOption> = listOf(
        VehicleBrandOption(BRAND_TESLA, "tesla", isPopular = true),
        VehicleBrandOption(BRAND_BMW, "bmw", isPopular = true),
        VehicleBrandOption(BRAND_MERCEDES, "mercedes", isPopular = true)
    )

    val OTHER_BRANDS: List<VehicleBrandOption> = listOf(
        VehicleBrandOption("Toyota", "toyota"),
        VehicleBrandOption("Lexus", "lexus"),
        VehicleBrandOption("Audi", "audi"),
        VehicleBrandOption("Volkswagen", "volkswagen"),
        VehicleBrandOption("Ford", "ford"),
        VehicleBrandOption("Hyundai", "hyundai"),
        VehicleBrandOption("Kia", "kia"),
        VehicleBrandOption("Genesis", "genesis"),
        VehicleBrandOption("Porsche", "porsche"),
        VehicleBrandOption("Honda", "honda"),
        VehicleBrandOption("Nissan", "nissan"),
        VehicleBrandOption("Mazda", "mazda"),
        VehicleBrandOption("Subaru", "subaru"),
        VehicleBrandOption("Volvo", "volvo"),
        VehicleBrandOption("Chevrolet", "chevrolet"),
        VehicleBrandOption("Jeep", "jeep"),
        VehicleBrandOption("Land Rover", "land_rover"),
        VehicleBrandOption("Rivian", "rivian"),
        VehicleBrandOption("BYD", "byd")
    )

    val ALL_VEHICLE_BRANDS: List<VehicleBrandOption> = POPULAR_BRANDS + OTHER_BRANDS

    val GENERIC_OBD2_OPTION = VehicleBrandOption(
        name = BRAND_GENERIC_OBD2,
        slug = "generic_obd2",
        isPopular = true,
        isGenericObd2 = true
    )

    val ALL_DATABASE_BRANDS: List<VehicleBrandOption> =
        listOf(GENERIC_OBD2_OPTION) + POPULAR_BRANDS + OTHER_BRANDS

    fun findBrandOption(rawBrand: String?): VehicleBrandOption? {
        val clean = rawBrand?.trim().orEmpty()
        if (clean.isBlank()) return null
        val lower = clean.lowercase()
        return ALL_DATABASE_BRANDS.firstOrNull { opt ->
            opt.name.equals(clean, ignoreCase = true) ||
                opt.slug.equals(lower, ignoreCase = true) ||
                (opt.slug == "mercedes" && (lower.contains("mercedes") || lower == "mb")) ||
                (opt.slug == "volkswagen" && lower == "vw") ||
                (opt.isGenericObd2 && (lower.contains("obd") || lower.contains("generic")))
        }
    }

    fun normalizeBrandName(rawBrand: String?): String {
        val clean = rawBrand?.trim().orEmpty()
        if (clean.isBlank()) return ""
        return findBrandOption(clean)?.name ?: clean
    }

    fun canonicalDbFileNameForBrand(brand: String): String {
        val matched = findBrandOption(brand)
        if (matched != null) return matched.canonicalDbFileName
        val slug = brand.trim().lowercase()
            .replace(Regex("[^a-z0-9]+"), "_")
            .trim('_')
            .ifBlank { "custom" }
        return "${slug}_alerts_ka.json"
    }

    fun brandSlugFor(brand: String): String {
        val matched = findBrandOption(brand)
        if (matched != null) return matched.slug
        return brand.trim().lowercase()
            .replace(Regex("[^a-z0-9]+"), "_")
            .trim('_')
            .ifBlank { "custom" }
    }

    fun inferBrandFromFileName(fileName: String): VehicleBrandOption? {
        val lower = fileName.lowercase().removeSuffix(".json")
        if (lower.contains("obd2") || lower.contains("generic")) return GENERIC_OBD2_OPTION
        if (lower.contains("hyundai_kia") || (lower.contains("hyundai") && lower.contains("kia"))) {
            return VehicleBrandOption("Hyundai / Kia / Genesis", "hyundai_kia")
        }
        return ALL_VEHICLE_BRANDS.firstOrNull { opt ->
            lower == "${opt.slug}_alerts_ka" ||
                lower.startsWith("${opt.slug}_") ||
                lower.contains(opt.slug)
        }
    }

    fun detectBrandFromVin(rawVin: String): String? {
        val vin = rawVin.uppercase().filter { it.isLetterOrDigit() }
        if (vin.length < 3) return null
        val wmi = vin.substring(0, 3)
        return when {
            wmi in setOf("5YJ", "7SA", "LRW", "XP7", "SFZ", "7G2") -> BRAND_TESLA
            wmi in setOf("WBA", "WBS", "WBY", "WBM", "4US", "5UX", "5YM", "3MW") -> BRAND_BMW
            wmi in setOf("WDB", "WDD", "WDC", "WDF", "W1K", "W1N", "W1V", "4JG", "55S", "WD3") -> BRAND_MERCEDES
            wmi in setOf("JTD", "JTE", "JT2", "JTN", "JTK", "4T1", "4T3", "5TD", "5TF", "2T1", "2T3", "SB1") -> "Toyota"
            wmi in setOf("JTH", "JTJ", "2T2", "58A") -> "Lexus"
            wmi in setOf("WAU", "WA1", "WU1", "TRU") -> "Audi"
            wmi in setOf("WVW", "WV1", "WV2", "3VW", "1VW", "WVG") -> "Volkswagen"
            wmi in setOf("1FA", "1FB", "1FC", "1FD", "1FM", "1FT", "2FM", "3FA", "WF0") -> "Ford"
            wmi in setOf("KMH", "KM8", "5NP", "5NM", "TMA") -> "Hyundai"
            wmi in setOf("KNA", "KND", "5XY", "3KP", "U5Y") -> "Kia"
            wmi in setOf("KMT", "KMU") -> "Genesis"
            wmi in setOf("WP0", "WP1") -> "Porsche"
            wmi in setOf("JHM", "1HG", "2HG", "5J6", "SHH") -> "Honda"
            wmi in setOf("JN1", "JN8", "1N4", "1N6", "5N1", "SJN") -> "Nissan"
            wmi in setOf("JM1", "JM3", "3MZ", "7MM") -> "Mazda"
            wmi in setOf("JF1", "JF2", "4S3", "4S4") -> "Subaru"
            wmi in setOf("YV1", "YV4", "7JR") -> "Volvo"
            wmi in setOf("1G1", "1GC", "1GN", "2G1", "3G1") -> "Chevrolet"
            wmi in setOf("1C4", "1J4") -> "Jeep"
            wmi in setOf("SAL") -> "Land Rover"
            wmi in setOf("7PD", "7FC") -> "Rivian"
            wmi in setOf("LGX", "LC0") -> "BYD"
            else -> null
        }
    }

    fun inferBrand(explicitBrand: String, model: String, vin: String): String {
        val cleanExplicit = normalizeBrandName(explicitBrand)
        if (cleanExplicit.isNotBlank()) return cleanExplicit

        val modelLower = model.lowercase()
        ALL_VEHICLE_BRANDS.firstOrNull { opt ->
            modelLower.contains(opt.name.lowercase()) ||
                (opt.slug == "mercedes" && modelLower.contains("mercedes")) ||
                (opt.slug == "volkswagen" && (modelLower.contains("vw ") || modelLower == "vw"))
        }?.let { return it.name }

        detectBrandFromVin(vin)?.let { return it }

        if (modelLower.contains("model s") ||
            modelLower.contains("model 3") ||
            modelLower.contains("model x") ||
            modelLower.contains("model y") ||
            modelLower.contains("cybertruck")
        ) {
            return BRAND_TESLA
        }

        return ""
    }

    fun popularModelsForBrand(brand: String): List<String> = when (normalizeBrandName(brand)) {
        BRAND_TESLA -> listOf("Model S", "Model 3", "Model X", "Model Y", "Cybertruck")
        BRAND_BMW -> listOf("3 Series", "5 Series", "7 Series", "X3", "X5", "X6", "i4", "iX", "i3", "M3 / M4")
        BRAND_MERCEDES -> listOf("C-Class", "E-Class", "S-Class", "GLC", "GLE", "GLS", "EQE", "EQS", "Sprinter")
        "Toyota" -> listOf("Camry", "Corolla", "Prius", "RAV4", "Highlander", "Land Cruiser", "bZ4X")
        "Lexus" -> listOf("ES", "IS", "RX", "NX", "GX", "LX", "UX")
        "Audi" -> listOf("A4", "A6", "Q5", "Q7", "Q8", "e-tron")
        "Volkswagen" -> listOf("Golf", "Passat", "Tiguan", "Touareg", "ID.4", "Jetta")
        "Ford" -> listOf("Focus", "Fusion", "Mustang", "Mach-E", "Explorer", "F-150", "Escape")
        "Hyundai" -> listOf("Elantra", "Sonata", "Tucson", "Santa Fe", "IONIQ 5", "IONIQ 6", "Kona")
        "Kia" -> listOf("K5", "Sportage", "Sorento", "EV6", "Niro")
        "Genesis" -> listOf("G70", "G80", "G90", "GV60", "GV70", "GV80")
        "Porsche" -> listOf("Cayenne", "Macan", "Panamera", "911", "Taycan")
        "Honda" -> listOf("Civic", "Accord", "CR-V", "Pilot", "HR-V")
        "Nissan" -> listOf("Altima", "Rogue", "Sentra", "Leaf", "Pathfinder")
        "Mazda" -> listOf("Mazda3", "Mazda6", "CX-5", "CX-9", "CX-30")
        "Subaru" -> listOf("Outback", "Forester", "Crosstrek", "Impreza", "WRX")
        "Volvo" -> listOf("XC60", "XC90", "XC40", "S60", "EX30")
        else -> emptyList()
    }

    fun availableYearsForBrandAndModel(brand: String, model: String): List<String> {
        val normBrand = normalizeBrandName(brand)
        val minYear = if (normBrand == BRAND_TESLA) {
            when (model) {
                "Model S" -> 2012
                "Model X" -> 2015
                "Model 3" -> 2017
                "Model Y" -> 2020
                "Cybertruck" -> 2024
                else -> 2012
            }
        } else {
            1996
        }
        return (2027 downTo minYear).map { it.toString() }
    }

    val QUICK_OBD2_CODES: List<String> = listOf(
        "P0300", "P0420", "P0171", "P0128", "U0100", "C0035", "B0001", "P0562"
    )
}
