package com.example.data.local

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.config.AppConfig
import com.example.data.model.DiagnosticJsonCodec
import com.example.data.model.GitHubReleaseInfo
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.tScannerDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "tscanner_preferences"
)

data class AppSettings(
    val geminiApiKey: String = "",
    val githubRepo: String = AppConfig.GITHUB_REPO,
    val aiModel: String = AppConfig.DEFAULT_AI_MODEL,
    val activeVehicleId: Long = -1L,
    val lastSeenVersion: String = "",
    val autoReadResponses: Boolean = false,
    val ttsProvider: String = AppConfig.TTS_PROVIDER_EKO,
    val ekoTtsUrl: String = AppConfig.EKO_TTS_ENDPOINT_URL,
    val giuuTtsUrl: String = AppConfig.GIUU_TTS_ENDPOINT_URL,
    val ttsEndpointUrl: String = AppConfig.DEFAULT_TTS_ENDPOINT_URL,
    val ttsSpeechSpeed: Float = AppConfig.DEFAULT_TTS_SPEED,
    val permissionsPrompted: Boolean = false,
    val externalDbFolderUri: String = "",
    val externalDbFolderLabel: String = "",
    val savedObdDeviceName: String = "",
    val savedObdDeviceAddress: String = "",
    val obdAutoConnect: Boolean = true
)

class PreferencesRepository(private val context: Context) {

    private object Keys {
        val GEMINI_API_KEY = stringPreferencesKey("tscanner_gemini_api_key")
        val GITHUB_REPO = stringPreferencesKey("tscanner_github_repo")
        val AI_MODEL = stringPreferencesKey("tscanner_ai_model")
        val ACTIVE_VEHICLE_ID = longPreferencesKey("tscanner_active_vehicle_id")
        val CACHED_RELEASES = stringPreferencesKey("tscanner_cached_releases_v1")
        val LAST_SEEN_VERSION = stringPreferencesKey("tscanner_last_seen_version")
        val AUTO_READ_RESPONSES = booleanPreferencesKey("tscanner_auto_read_responses")
        val TTS_PROVIDER = stringPreferencesKey("tscanner_tts_provider")
        val EKO_TTS_URL = stringPreferencesKey("tscanner_tts_url_eko")
        val GIUU_TTS_URL = stringPreferencesKey("tscanner_tts_url_giuu")
        val TTS_ENDPOINT_URL = stringPreferencesKey("tscanner_tts_endpoint_url")
        val TTS_SPEECH_SPEED = floatPreferencesKey("tscanner_tts_speech_speed")
        val PERMISSIONS_PROMPTED = booleanPreferencesKey("tscanner_permissions_prompted")
        val EXTERNAL_DB_FOLDER_URI = stringPreferencesKey("tscanner_external_db_folder_uri")
        val EXTERNAL_DB_FOLDER_LABEL = stringPreferencesKey("tscanner_external_db_folder_label")
        val SAVED_OBD_DEVICE_NAME = stringPreferencesKey("tscanner_saved_obd_device_name")
        val SAVED_OBD_DEVICE_ADDRESS = stringPreferencesKey("tscanner_saved_obd_device_address")
        val OBD_AUTO_CONNECT = booleanPreferencesKey("tscanner_obd_auto_connect")
    }

    val settingsFlow: Flow<AppSettings> = context.tScannerDataStore.data.map { prefs ->
        val provider = normalizeTtsProvider(prefs[Keys.TTS_PROVIDER])
        val legacyUrl = prefs[Keys.TTS_ENDPOINT_URL]?.takeIf { it.isNotBlank() }
        val ekoUrl = prefs[Keys.EKO_TTS_URL]?.takeIf { it.isNotBlank() }
            ?: legacyUrl?.takeIf { !it.contains("tscanner-tts", ignoreCase = true) }
            ?: AppConfig.EKO_TTS_ENDPOINT_URL
        val giuuUrl = prefs[Keys.GIUU_TTS_URL]
            ?.takeIf { it.isNotBlank() && !it.equals("https://tscanner-tts.onrender.com/tts", ignoreCase = true) }
            ?: legacyUrl?.takeIf {
                it.contains("tscanner-tts", ignoreCase = true) &&
                    !it.equals("https://tscanner-tts.onrender.com/tts", ignoreCase = true)
            }
            ?: AppConfig.GIUU_TTS_ENDPOINT_URL
        val activeTtsUrl = if (provider == AppConfig.TTS_PROVIDER_GIUU) giuuUrl else ekoUrl
        val speechSpeed = (prefs[Keys.TTS_SPEECH_SPEED] ?: AppConfig.DEFAULT_TTS_SPEED).coerceIn(0.5f, 2.0f)

        AppSettings(
            geminiApiKey = prefs[Keys.GEMINI_API_KEY].orEmpty(),
            githubRepo = prefs[Keys.GITHUB_REPO]
                ?.takeIf { it.isNotBlank() && !it.equals("owner/t-scanner", ignoreCase = true) }
                ?: AppConfig.GITHUB_REPO,
            aiModel = prefs[Keys.AI_MODEL]?.takeIf { it.isNotBlank() } ?: AppConfig.DEFAULT_AI_MODEL,
            activeVehicleId = prefs[Keys.ACTIVE_VEHICLE_ID] ?: -1L,
            lastSeenVersion = prefs[Keys.LAST_SEEN_VERSION].orEmpty(),
            autoReadResponses = prefs[Keys.AUTO_READ_RESPONSES] ?: false,
            ttsProvider = provider,
            ekoTtsUrl = ekoUrl,
            giuuTtsUrl = giuuUrl,
            ttsEndpointUrl = activeTtsUrl,
            ttsSpeechSpeed = speechSpeed,
            permissionsPrompted = prefs[Keys.PERMISSIONS_PROMPTED] ?: false,
            externalDbFolderUri = prefs[Keys.EXTERNAL_DB_FOLDER_URI].orEmpty(),
            externalDbFolderLabel = prefs[Keys.EXTERNAL_DB_FOLDER_LABEL].orEmpty(),
            savedObdDeviceName = prefs[Keys.SAVED_OBD_DEVICE_NAME].orEmpty(),
            savedObdDeviceAddress = prefs[Keys.SAVED_OBD_DEVICE_ADDRESS].orEmpty(),
            obdAutoConnect = prefs[Keys.OBD_AUTO_CONNECT] ?: true
        )
    }

    suspend fun getSettingsSnapshot(): AppSettings = settingsFlow.first()

    suspend fun saveGeminiApiKey(apiKey: String) {
        context.tScannerDataStore.edit { prefs ->
            prefs[Keys.GEMINI_API_KEY] = apiKey.trim()
        }
    }

    suspend fun saveGithubRepo(repo: String) {
        context.tScannerDataStore.edit { prefs ->
            val sanitized = repo.trim().removePrefix("https://github.com/").trim('/')
            prefs[Keys.GITHUB_REPO] = sanitized.ifBlank { AppConfig.GITHUB_REPO }
        }
    }

    suspend fun saveAiModel(model: String) {
        context.tScannerDataStore.edit { prefs ->
            prefs[Keys.AI_MODEL] = model.trim().ifBlank { AppConfig.DEFAULT_AI_MODEL }
        }
    }

    suspend fun saveAutoReadResponses(enabled: Boolean) {
        context.tScannerDataStore.edit { prefs ->
            prefs[Keys.AUTO_READ_RESPONSES] = enabled
        }
    }

    suspend fun saveTtsProvider(provider: String) {
        val normalized = normalizeTtsProvider(provider)
        context.tScannerDataStore.edit { prefs ->
            prefs[Keys.TTS_PROVIDER] = normalized
            val activeUrl = if (normalized == AppConfig.TTS_PROVIDER_GIUU) {
                prefs[Keys.GIUU_TTS_URL]?.takeIf { it.isNotBlank() } ?: AppConfig.GIUU_TTS_ENDPOINT_URL
            } else {
                prefs[Keys.EKO_TTS_URL]?.takeIf { it.isNotBlank() } ?: AppConfig.EKO_TTS_ENDPOINT_URL
            }
            prefs[Keys.TTS_ENDPOINT_URL] = activeUrl
        }
    }

    suspend fun saveTtsEndpointUrl(url: String) {
        context.tScannerDataStore.edit { prefs ->
            val provider = normalizeTtsProvider(prefs[Keys.TTS_PROVIDER])
            val fallback = if (provider == AppConfig.TTS_PROVIDER_GIUU) {
                AppConfig.GIUU_TTS_ENDPOINT_URL
            } else {
                AppConfig.EKO_TTS_ENDPOINT_URL
            }
            val resolved = url.trim().ifBlank { fallback }
            if (provider == AppConfig.TTS_PROVIDER_GIUU) {
                prefs[Keys.GIUU_TTS_URL] = resolved
            } else {
                prefs[Keys.EKO_TTS_URL] = resolved
            }
            prefs[Keys.TTS_ENDPOINT_URL] = resolved
        }
    }

    suspend fun saveTtsSpeechSpeed(speed: Float) {
        context.tScannerDataStore.edit { prefs ->
            prefs[Keys.TTS_SPEECH_SPEED] = speed.coerceIn(0.5f, 2.0f)
        }
    }

    suspend fun markPermissionsPrompted() {
        context.tScannerDataStore.edit { prefs ->
            prefs[Keys.PERMISSIONS_PROMPTED] = true
        }
    }

    suspend fun saveExternalDbFolder(uri: String, label: String) {
        context.tScannerDataStore.edit { prefs ->
            prefs[Keys.EXTERNAL_DB_FOLDER_URI] = uri.trim()
            prefs[Keys.EXTERNAL_DB_FOLDER_LABEL] = label.trim()
        }
    }

    suspend fun clearExternalDbFolder() {
        context.tScannerDataStore.edit { prefs ->
            prefs[Keys.EXTERNAL_DB_FOLDER_URI] = ""
            prefs[Keys.EXTERNAL_DB_FOLDER_LABEL] = ""
        }
    }

    suspend fun saveObdAdapter(name: String, address: String) {
        context.tScannerDataStore.edit { prefs ->
            prefs[Keys.SAVED_OBD_DEVICE_NAME] = name.trim()
            prefs[Keys.SAVED_OBD_DEVICE_ADDRESS] = address.trim()
        }
    }

    suspend fun clearObdAdapter() {
        context.tScannerDataStore.edit { prefs ->
            prefs[Keys.SAVED_OBD_DEVICE_NAME] = ""
            prefs[Keys.SAVED_OBD_DEVICE_ADDRESS] = ""
        }
    }

    suspend fun saveObdAutoConnect(enabled: Boolean) {
        context.tScannerDataStore.edit { prefs ->
            prefs[Keys.OBD_AUTO_CONNECT] = enabled
        }
    }

    suspend fun setActiveVehicleId(vehicleId: Long) {
        context.tScannerDataStore.edit { prefs ->
            prefs[Keys.ACTIVE_VEHICLE_ID] = vehicleId
        }
    }

    suspend fun saveCachedReleases(releases: List<GitHubReleaseInfo>) {
        context.tScannerDataStore.edit { prefs ->
            prefs[Keys.CACHED_RELEASES] = DiagnosticJsonCodec.encodeReleases(releases)
        }
    }

    suspend fun getCachedReleases(): List<GitHubReleaseInfo> {
        val raw = context.tScannerDataStore.data.first()[Keys.CACHED_RELEASES].orEmpty()
        return if (raw.isBlank()) emptyList() else DiagnosticJsonCodec.decodeReleases(raw)
    }

    suspend fun markVersionSeen(version: String) {
        context.tScannerDataStore.edit { prefs ->
            prefs[Keys.LAST_SEEN_VERSION] = version
        }
    }

    companion object {
        fun normalizeTtsProvider(raw: String?): String =
            if (raw.equals(AppConfig.TTS_PROVIDER_GIUU, ignoreCase = true)) {
                AppConfig.TTS_PROVIDER_GIUU
            } else {
                AppConfig.TTS_PROVIDER_EKO
            }
    }
}
