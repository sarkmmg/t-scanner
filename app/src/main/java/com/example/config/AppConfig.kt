package com.example.config

data class AiModelOption(
    val id: String,
    val label: String,
    val subtitle: String = ""
)

object AppConfig {
    const val APP_NAME = "TScanner"
    const val GITHUB_REPO = "sarkmmg/t-scanner"

    const val AI_MODEL_AUTO = "auto"
    const val DEFAULT_AI_MODEL = AI_MODEL_AUTO
    const val FALLBACK_AI_MODEL = "gemini-3.8-flash"

    // Ordered from largest/newest down: Neon -> Helium -> 3.8 Flash -> 3.5 Flash Lite -> rest
    val SORTED_GEMINI_MODELS = listOf(
        "gemini-4-neon",
        "gemini-4-helium",
        "gemini-3.8-flash",
        "gemini-3.5-flash-lite",
        "gemini-3-flash-preview",
        "gemini-2.5-flash"
    )

    val AI_MODEL_OPTIONS = listOf(
        AiModelOption(
            id = AI_MODEL_AUTO,
            label = "Auto (Fallback)",
            subtitle = "ავტომატურად ცდის: Neon → Helium → 3.8 Flash → 3.5 Flash-Lite"
        ),
        AiModelOption(id = "gemini-4-neon", label = "Gemini 4 Neon"),
        AiModelOption(id = "gemini-4-helium", label = "Gemini 4 Helium"),
        AiModelOption(id = "gemini-3.8-flash", label = "Gemini 3.8 Flash"),
        AiModelOption(id = "gemini-3.5-flash-lite", label = "Gemini 3.5 Flash-Lite"),
        AiModelOption(id = "gemini-3-flash-preview", label = "Gemini 3 Flash Preview"),
        AiModelOption(id = "gemini-2.5-flash", label = "Gemini 2.5 Flash")
    )

    const val NHTSA_BASE_URL = "https://vpic.nhtsa.dot.gov/api/"
    const val GITHUB_API_BASE_URL = "https://api.github.com/"
    const val GEMINI_API_BASE_URL = "https://generativelanguage.googleapis.com/v1beta/models/"
    const val TTS_PROVIDER_EKO = "eko"
    const val TTS_PROVIDER_GIUU = "giuu"
    const val EKO_TTS_ENDPOINT_URL = "https://ekonails-app.onrender.com/tts"
    const val GIUU_TTS_ENDPOINT_URL = "https://tscanner-tts.sarkmmg.workers.dev/"
    const val DEFAULT_TTS_ENDPOINT_URL = EKO_TTS_ENDPOINT_URL
    const val DEFAULT_TTS_SPEED = 1.25f
    val TTS_SPEED_OPTIONS = listOf(0.75f, 1.0f, 1.15f, 1.25f, 1.5f, 1.75f)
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
