package com.example.config

object AppConfig {
    const val APP_NAME = "TScanner"
    const val GITHUB_REPO = "owner/t-scanner"
    const val DEFAULT_AI_MODEL = "gemini-3.5-flash-lite"
    const val FALLBACK_AI_MODEL = "gemini-3.8-flash"
    const val NHTSA_BASE_URL = "https://vpic.nhtsa.dot.gov/api/"
    const val GITHUB_API_BASE_URL = "https://api.github.com/"
    const val GEMINI_API_BASE_URL = "https://generativelanguage.googleapis.com/v1beta/models/"
    const val DEFAULT_TTS_ENDPOINT_URL = "https://ekonails-app.onrender.com/tts"
    const val BACKUP_SCHEMA_VERSION = 1

    val QUICK_TESLA_CODES = listOf(
        "BMS_a079",
        "BMS_a066",
        "DI_a138",
        "DI_a175",
        "THC_a001",
        "THC_d0018",
        "VCFRONT_a192",
        "VCFRONT_a447",
        "CP_a051",
        "PCS_a016",
        "GTW_w157",
        "EPAS3S_a139"
    )
}
