package com.example.data.util

import android.content.Context
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.os.Bundle
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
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
import java.util.Locale
import java.util.UUID
import java.util.concurrent.TimeUnit

private const val VOICE_TAG = "VoiceService"
private val TTS_JSON_MEDIA_TYPE = "application/json; charset=utf-8".toMediaType()

class VoiceService(
    private val context: Context,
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

    @Volatile
    private var mediaPlayer: MediaPlayer? = null

    @Volatile
    private var activeTempFile: File? = null

    @Volatile
    private var fallbackTts: TextToSpeech? = null

    @Volatile
    private var fallbackTtsReady: Boolean = false

    suspend fun speak(
        itemId: String,
        rawText: String,
        ttsEndpointUrl: String = AppConfig.DEFAULT_TTS_ENDPOINT_URL
    ): Result<Unit> {
        val cleaned = cleanTextForSpeech(rawText)
        if (cleaned.isBlank()) {
            return Result.failure(IllegalArgumentException("წასაკითხი ტექსტი ცარიელია."))
        }

        // Toggle off if already speaking this exact item
        if (_speakingItemId.value == itemId) {
            stopSpeaking()
            return Result.success(Unit)
        }

        stopSpeaking()
        _speakingItemId.value = itemId
        _isTtsLoading.value = true

        val endpoint = ttsEndpointUrl.trim().ifBlank { AppConfig.DEFAULT_TTS_ENDPOINT_URL }
        return try {
            val audioFile = fetchAzureNeuralAudio(endpoint, cleaned)
            if (_speakingItemId.value != itemId) {
                audioFile.delete()
                return Result.success(Unit)
            }
            playAudioFile(itemId, audioFile)
            Result.success(Unit)
        } catch (e: CancellationException) {
            stopSpeaking()
            throw e
        } catch (e: Exception) {
            Log.w(VOICE_TAG, "Azure Neural TTS failed, falling back to Android TTS: ${e.message}")
            if (_speakingItemId.value != itemId) {
                return Result.success(Unit)
            }
            _isTtsLoading.value = false
            speakWithDeviceFallback(itemId, cleaned)
            Result.success(Unit)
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

        runCatching { fallbackTts?.stop() }
    }

    fun release() {
        stopSpeaking()
        val tts = fallbackTts
        fallbackTts = null
        fallbackTtsReady = false
        runCatching { tts?.shutdown() }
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

    private suspend fun playAudioFile(itemId: String, audioFile: File) = withContext(Dispatchers.Main) {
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
            start()
        }
        mediaPlayer = player
        _isTtsLoading.value = false
    }

    private fun speakWithDeviceFallback(itemId: String, cleanedText: String) {
        val utteranceId = "tscanner_$itemId"
        val startSpeech: (TextToSpeech) -> Unit = { tts ->
            val georgian = Locale.forLanguageTag("ka-GE")
            val result = tts.setLanguage(georgian)
            if (result == TextToSpeech.LANG_MISSING_DATA || result == TextToSpeech.LANG_NOT_SUPPORTED) {
                tts.language = Locale.getDefault()
            }
            tts.setOnUtteranceProgressListener(
                object : UtteranceProgressListener() {
                    override fun onStart(utteranceId: String?) {}
                    override fun onDone(utteranceId: String?) {
                        if (_speakingItemId.value == itemId) {
                            _speakingItemId.value = null
                        }
                    }

                    @Deprecated("Deprecated in Java")
                    override fun onError(utteranceId: String?) {
                        if (_speakingItemId.value == itemId) {
                            _speakingItemId.value = null
                        }
                    }

                    override fun onError(utteranceId: String?, errorCode: Int) {
                        if (_speakingItemId.value == itemId) {
                            _speakingItemId.value = null
                        }
                    }
                }
            )
            val params = Bundle()
            val status = tts.speak(cleanedText, TextToSpeech.QUEUE_FLUSH, params, utteranceId)
            if (status != TextToSpeech.SUCCESS) {
                _speakingItemId.value = null
            }
        }

        val existing = fallbackTts
        if (existing != null && fallbackTtsReady) {
            startSpeech(existing)
        } else {
            var newTts: TextToSpeech? = null
            newTts = TextToSpeech(appContext) { initStatus ->
                if (initStatus == TextToSpeech.SUCCESS && newTts != null) {
                    fallbackTtsReady = true
                    if (_speakingItemId.value == itemId) {
                        startSpeech(newTts!!)
                    }
                } else {
                    _speakingItemId.value = null
                }
            }
            fallbackTts = newTts
        }
    }

    companion object {
        private val MARKDOWN_LINK_REGEX = Regex("\\[([^]]+)]\\([^)]+\\)")
        private val MARKDOWN_SYMBOLS_REGEX = Regex("[*#`~>]+")
        private val MULTI_WHITESPACE_REGEX = Regex("\\s+")

        fun cleanTextForSpeech(raw: String): String {
            return raw
                .replace(MARKDOWN_LINK_REGEX, "$1")
                .replace(MARKDOWN_SYMBOLS_REGEX, " ")
                .replace("\r\n", ". ")
                .replace("\n", ". ")
                .replace("•", ", ")
                .replace(MULTI_WHITESPACE_REGEX, " ")
                .replace(" .", ".")
                .replace("..", ".")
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
