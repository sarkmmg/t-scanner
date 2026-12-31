package com.example.data.util

import android.content.Context
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.util.Log
import com.example.config.AppConfig
import com.example.data.model.DiagnosticAnalysisResult
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.io.File
import java.util.UUID
import java.util.concurrent.TimeUnit

private const val VOICE_TAG = "VoiceService"
private val TTS_JSON_MEDIA_TYPE = "application/json; charset=utf-8".toMediaType()
const val VOICE_SERVER_UNAVAILABLE_MSG = "ხმოვანი სერვერი დროებით მიუწვდომელია"

class VoiceService(
    context: Context,
    private val client: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(35, TimeUnit.SECONDS)
        .build()
) {
    private val appContext = context.applicationContext

    private val _speakingItemId = MutableStateFlow<String?>(null)
    val speakingItemId: StateFlow<String?> = _speakingItemId.asStateFlow()

    private val _isTtsLoading = MutableStateFlow(false)
    val isTtsLoading: StateFlow<Boolean> = _isTtsLoading.asStateFlow()

    private val _isMuted = MutableStateFlow(false)
    val isMuted: StateFlow<Boolean> = _isMuted.asStateFlow()

    @Volatile
    private var mediaPlayer: MediaPlayer? = null

    @Volatile
    private var activeTempFile: File? = null

    fun toggleMuteOrStop(): Boolean {
        val isActive = _speakingItemId.value != null || _isTtsLoading.value
        if (isActive) {
            stopSpeaking()
            _isMuted.value = true
            return true
        }
        val nextMuted = !_isMuted.value
        _isMuted.value = nextMuted
        if (nextMuted) {
            stopSpeaking()
        }
        return nextMuted
    }

    suspend fun speak(
        itemId: String,
        rawText: String,
        ttsEndpointUrl: String = AppConfig.DEFAULT_TTS_ENDPOINT_URL,
        speechSpeed: Float = AppConfig.DEFAULT_TTS_SPEED,
        userInitiated: Boolean = true
    ): Result<Unit> {
        if (!userInitiated && _isMuted.value) {
            return Result.success(Unit)
        }

        val cleaned = cleanTextForSpeech(rawText)
        if (cleaned.isBlank()) {
            return Result.failure(IllegalArgumentException("წასაკითხი ქართული ტექსტი ცარიელია."))
        }

        // Toggle off if already speaking this exact item
        if (_speakingItemId.value == itemId) {
            stopSpeaking()
            return Result.success(Unit)
        }

        if (userInitiated && _isMuted.value) {
            _isMuted.value = false
        }

        stopSpeaking()
        _speakingItemId.value = itemId
        _isTtsLoading.value = true

        val endpoint = ttsEndpointUrl.trim().ifBlank { AppConfig.DEFAULT_TTS_ENDPOINT_URL }
        val clampedSpeed = speechSpeed.coerceIn(0.5f, 2.0f)
        return try {
            val audioFile = fetchAzureNeuralAudio(endpoint, cleaned)
            if (_speakingItemId.value != itemId || _isMuted.value) {
                audioFile.delete()
                if (_speakingItemId.value == itemId) {
                    stopSpeaking()
                }
                return Result.success(Unit)
            }
            playAudioFile(itemId, audioFile, clampedSpeed)
            Result.success(Unit)
        } catch (e: CancellationException) {
            stopSpeaking()
            throw e
        } catch (e: Exception) {
            Log.w(VOICE_TAG, "Azure Neural TTS unavailable: ${e.message}")
            stopSpeaking()
            Result.failure(IllegalStateException(VOICE_SERVER_UNAVAILABLE_MSG, e))
        }
    }

    fun updatePlaybackSpeed(speed: Float) {
        val clamped = speed.coerceIn(0.5f, 2.0f)
        val player = mediaPlayer ?: return
        runCatching {
            if (player.isPlaying) {
                player.playbackParams = player.playbackParams.setSpeed(clamped)
            }
        }
    }

    fun stopSpeaking() {
        _isTtsLoading.value = false
        _speakingItemId.value = null

        val player = mediaPlayer
        mediaPlayer = null
        runCatching {
            if (player != null) {
                if (player.isPlaying) player.stop()
                player.reset()
                player.release()
            }
        }

        val tempFile = activeTempFile
        activeTempFile = null
        runCatching { tempFile?.delete() }
    }

    fun release() {
        stopSpeaking()
    }

    private suspend fun fetchAzureNeuralAudio(endpointUrl: String, text: String): File =
        withContext(Dispatchers.IO) {
            val payload = JSONObject().put("text", text).toString()
            val request = Request.Builder()
                .url(endpointUrl)
                .header("Content-Type", "application/json")
                .post(payload.toRequestBody(TTS_JSON_MEDIA_TYPE))
                .build()

            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) {
                    error("TTS HTTP ${response.code}")
                }
                val bytes = response.body?.bytes()
                    ?: error("TTS სერვერმა ცარიელი აუდიო დააბრუნა")
                if (bytes.isEmpty()) {
                    error("TTS აუდიო ფაილი ცარიელია")
                }

                val dir = File(appContext.cacheDir, "tts_audio").apply { mkdirs() }
                val outFile = File(dir, "tts_${UUID.randomUUID()}.mp3")
                outFile.writeBytes(bytes)
                outFile
            }
        }

    private suspend fun playAudioFile(itemId: String, audioFile: File, speechSpeed: Float) =
        withContext(Dispatchers.Main) {
            activeTempFile = audioFile
            val player = MediaPlayer().apply {
                setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_MEDIA)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                        .build()
                )
                setDataSource(audioFile.absolutePath)
                setOnCompletionListener {
                    if (_speakingItemId.value == itemId) {
                        stopSpeaking()
                    } else {
                        runCatching { audioFile.delete() }
                    }
                }
                setOnErrorListener { _, _, _ ->
                    if (_speakingItemId.value == itemId) {
                        stopSpeaking()
                    } else {
                        runCatching { audioFile.delete() }
                    }
                    true
                }
                prepare()
                runCatching {
                    playbackParams = playbackParams.setSpeed(speechSpeed)
                }
                if (!isPlaying) {
                    start()
                }
            }
            mediaPlayer = player
            _isTtsLoading.value = false
        }

    companion object {
        private val MARKDOWN_LINK_REGEX = Regex("\\[([^]]+)]\\([^)]+\\)")
        private val TESLA_UNDERSCORE_CODE_REGEX = Regex("\\b[A-Za-z][A-Za-z0-9]*_[A-Za-z0-9_]+\\b")
        private val PAREN_LATIN_ONLY_REGEX = Regex("\\([A-Za-z0-9_\\s/.,:+-]+\\)")
        private val LATIN_WORD_OR_CODE_REGEX = Regex("[A-Za-z][A-Za-z0-9_-]*")
        private val DANGLING_SUFFIX_REGEX = Regex("(?<=^|\\s)-[ა-ჰ]{1,4}(?=\\s|[.,!?:;]|$)")
        private val MARKDOWN_SYMBOLS_REGEX = Regex("[*#`_~>|\\[\\]{}]+")
        private val EMPTY_PARENS_REGEX = Regex("\\(\\s*\\)")
        private val STRAY_HYPHEN_REGEX = Regex("(?<=^|\\s)[-–—]+(?=\\s|$)")
        private val MULTI_WHITESPACE_REGEX = Regex("\\s+")
        private val SPACE_BEFORE_PUNCT_REGEX = Regex("\\s+([.,!?:;])")
        private val MULTI_COMMA_REGEX = Regex(",\\s*,+")
        private val MULTI_DOT_REGEX = Regex("\\.{2,}")
        private val MIXED_PUNCT_REGEX = Regex("([!?])\\s*\\.")

        private val TESLA_POSSESSIVE_REGEX = Regex("(?i)\\bTesla-ს\\b")
        private val TESLA_ERGATIVE_REGEX = Regex("(?i)\\bTesla-მ\\b")
        private val TESLA_PLAIN_REGEX = Regex("(?i)\\bTesla\\b")
        private val TSCANNER_POSSESSIVE_REGEX = Regex("(?i)\\bTScanner-ის\\b")
        private val TSCANNER_PLAIN_REGEX = Regex("(?i)\\bTScanner\\b")
        private val VOLT_12_REGEX = Regex("(?i)\\b12V\\b")
        private val VOLT_16_REGEX = Regex("(?i)\\b16V\\b")

        fun cleanTextForSpeech(raw: String): String {
            return raw
                .replace(MARKDOWN_LINK_REGEX, "$1")
                .replace(TESLA_UNDERSCORE_CODE_REGEX, " ")
                .replace(PAREN_LATIN_ONLY_REGEX, " ")
                .replace(TESLA_POSSESSIVE_REGEX, "ტესლას")
                .replace(TESLA_ERGATIVE_REGEX, "ტესლამ")
                .replace(TESLA_PLAIN_REGEX, "ტესლა")
                .replace(TSCANNER_POSSESSIVE_REGEX, "ტესლა სკანერის")
                .replace(TSCANNER_PLAIN_REGEX, "ტესლა სკანერი")
                .replace(VOLT_12_REGEX, "12 ვოლტიანი")
                .replace(VOLT_16_REGEX, "16 ვოლტიანი")
                .replace(LATIN_WORD_OR_CODE_REGEX, " ")
                .replace(DANGLING_SUFFIX_REGEX, " ")
                .replace(MARKDOWN_SYMBOLS_REGEX, " ")
                .replace(EMPTY_PARENS_REGEX, " ")
                .replace("\r\n", ". ")
                .replace("\n", ". ")
                .replace("•", ", ")
                .replace(STRAY_HYPHEN_REGEX, " ")
                .replace(MULTI_WHITESPACE_REGEX, " ")
                .replace(SPACE_BEFORE_PUNCT_REGEX, "$1")
                .replace(MULTI_COMMA_REGEX, ",")
                .replace(MIXED_PUNCT_REGEX, "$1")
                .replace(MULTI_DOT_REGEX, ".")
                .replace(" ,", ",")
                .trim(' ', ',', '.', '-', ':')
                .trim()
        }

        fun buildDiagnosisSpeechText(analysis: DiagnosticAnalysisResult): String {
            return buildString {
                append(analysis.summary)
                append(". ")
                append("პირველადი მიზეზი: ")
                append(analysis.rootCause.title)
                append(". ")
                append(analysis.rootCause.explanation)
                if (analysis.rootCause.crossCorrelationReason.isNotBlank()) {
                    append(" ")
                    append(analysis.rootCause.crossCorrelationReason)
                }
                val firstStep = analysis.actionPlan.minByOrNull { it.stepNumber }
                if (firstStep != null) {
                    append(" პირველი რეკომენდაცია: ")
                    append(firstStep.title)
                    append(". ")
                    append(firstStep.detail)
                }
            }.let(::cleanTextForSpeech)
        }
    }
}
