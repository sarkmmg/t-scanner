package com.example.ui.components

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.example.ui.theme.CriticalRed
import com.example.ui.theme.CriticalRedContainer
import com.example.ui.theme.ElectricCyan
import java.util.Locale

private const val SPEECH_ERR_LANGUAGE_NOT_SUPPORTED = 12
private const val SPEECH_ERR_LANGUAGE_UNAVAILABLE = 13

@Composable
fun VoiceDictationButton(
    onTranscribedText: (String) -> Unit,
    onError: (String) -> Unit,
    testTagName: String,
    contentDescriptionText: String = "ხმოვანი შეყვანა ქართულად",
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val latestOnTranscribed by rememberUpdatedState(onTranscribedText)
    val latestOnError by rememberUpdatedState(onError)

    var isListening by remember { mutableStateOf(false) }
    var activeRecognizer by remember { mutableStateOf<SpeechRecognizer?>(null) }
    var latestPartialText by remember { mutableStateOf("") }
    var retriedWithFallbackLocale by remember { mutableStateOf(false) }

    fun releaseRecognizer(cancelActive: Boolean) {
        val recognizer = activeRecognizer
        activeRecognizer = null
        isListening = false
        if (recognizer != null) {
            runCatching {
                if (cancelActive) recognizer.cancel() else recognizer.stopListening()
            }
            runCatching { recognizer.destroy() }
        }
    }

    fun stopAndCommitIfAvailable() {
        val partial = latestPartialText.trim()
        latestPartialText = ""
        releaseRecognizer(cancelActive = false)
        if (partial.isNotEmpty()) {
            latestOnTranscribed(partial)
        }
    }

    fun buildSpeechIntent(languageTag: String?): Intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
        putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
        putExtra(RecognizerIntent.EXTRA_CALLING_PACKAGE, context.packageName)
        if (!languageTag.isNullOrBlank()) {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, languageTag)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, languageTag)
        }
        putExtra(RecognizerIntent.EXTRA_ONLY_RETURN_LANGUAGE_PREFERENCE, false)
        putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
        putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 3)
        putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_COMPLETE_SILENCE_LENGTH_MILLIS, 2000L)
        putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_POSSIBLY_COMPLETE_SILENCE_LENGTH_MILLIS, 1500L)
        putExtra(RecognizerIntent.EXTRA_PROMPT, "ისაუბრეთ ქართულად...")
    }

    val intentFallbackLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { result ->
        isListening = false
        if (result.resultCode == Activity.RESULT_OK) {
            val matches = result.data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)
            val best = matches?.firstOrNull()?.trim().orEmpty()
            if (best.isNotEmpty()) {
                latestOnTranscribed(best)
            } else {
                latestOnError("ხმა ვერ ამოიცნო, სცადეთ ხელახლა.")
            }
        }
    }

    fun launchActivityFallback(languageTag: String?) {
        val intent = buildSpeechIntent(languageTag)
        runCatching {
            isListening = true
            intentFallbackLauncher.launch(intent)
        }.onFailure {
            isListening = false
            latestOnError("ამ მოწყობილობაზე ხმის ამოცნობის სერვისი არ არის ხელმისაწვდომი.")
        }
    }

    fun startNativeRecognizer(languageTag: String?, isFallbackAttempt: Boolean) {
        releaseRecognizer(cancelActive = true)
        latestPartialText = ""
        retriedWithFallbackLocale = isFallbackAttempt

        if (!SpeechRecognizer.isRecognitionAvailable(context)) {
            launchActivityFallback(languageTag)
            return
        }

        val recognizer = runCatching {
            SpeechRecognizer.createSpeechRecognizer(context)
        }.getOrNull()

        if (recognizer == null) {
            launchActivityFallback(languageTag)
            return
        }

        activeRecognizer = recognizer
        isListening = true

        recognizer.setRecognitionListener(
            object : RecognitionListener {
                override fun onReadyForSpeech(params: Bundle?) {
                    isListening = true
                }

                override fun onBeginningOfSpeech() {}
                override fun onRmsChanged(rmsdB: Float) {}
                override fun onBufferReceived(buffer: ByteArray?) {}

                override fun onEndOfSpeech() {
                    isListening = false
                }

                override fun onPartialResults(partialResults: Bundle?) {
                    val partial = partialResults
                        ?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                        ?.firstOrNull()
                        ?.trim()
                        .orEmpty()
                    if (partial.isNotEmpty()) {
                        latestPartialText = partial
                    }
                }

                override fun onResults(results: Bundle?) {
                    val matches = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                    val spoken = matches?.firstOrNull()?.trim().orEmpty()
                        .ifEmpty { latestPartialText.trim() }
                    latestPartialText = ""
                    releaseRecognizer(cancelActive = false)
                    if (spoken.isNotEmpty()) {
                        latestOnTranscribed(spoken)
                    } else {
                        latestOnError("ხმა ვერ ამოიცნო, სცადეთ ხელახლა.")
                    }
                }

                override fun onError(error: Int) {
                    val partial = latestPartialText.trim()
                    latestPartialText = ""

                    // If Georgian language pack isn't available on this device, retry once with system locale
                    if (!retriedWithFallbackLocale &&
                        (error == SPEECH_ERR_LANGUAGE_NOT_SUPPORTED || error == SPEECH_ERR_LANGUAGE_UNAVAILABLE)
                    ) {
                        val fallbackLocale = Locale.getDefault().toLanguageTag().ifBlank { "en-US" }
                        startNativeRecognizer(languageTag = fallbackLocale, isFallbackAttempt = true)
                        return
                    }

                    // If partial text was already captured before silence timeout, use it instead of failing
                    if (partial.isNotEmpty() &&
                        (error == SpeechRecognizer.ERROR_NO_MATCH || error == SpeechRecognizer.ERROR_SPEECH_TIMEOUT)
                    ) {
                        releaseRecognizer(cancelActive = false)
                        latestOnTranscribed(partial)
                        return
                    }

                    releaseRecognizer(cancelActive = true)

                    val msg = when (error) {
                        SpeechRecognizer.ERROR_AUDIO ->
                            "მიკროფონიდან ხმის ჩაწერის შეცდომა. შეამოწმეთ მიკროფონი."
                        SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS ->
                            "მიკროფონის ნებართვა უარყოფილია. ჩართეთ ნებართვა პარამეტრებიდან."
                        SpeechRecognizer.ERROR_NETWORK,
                        SpeechRecognizer.ERROR_NETWORK_TIMEOUT ->
                            "ხმის ამოცნობისთვის საჭიროა ინტერნეტთან კავშირი."
                        SpeechRecognizer.ERROR_NO_MATCH,
                        SpeechRecognizer.ERROR_SPEECH_TIMEOUT ->
                            "ხმა ვერ დაფიქსირდა, სცადეთ ხელახლა საუბარი."
                        SpeechRecognizer.ERROR_RECOGNIZER_BUSY ->
                            "ხმის ამომცნობი დაკავებულია, სცადეთ რამდენიმე წამში."
                        SpeechRecognizer.ERROR_SERVER ->
                            "ხმის ამოცნობის სერვერი დროებით მიუწვდომელია."
                        SPEECH_ERR_LANGUAGE_NOT_SUPPORTED,
                        SPEECH_ERR_LANGUAGE_UNAVAILABLE ->
                            "ქართული ხმის ამოცნობის პაკეტი არ არის ჩამოტვირთული ამ მოწყობილობაზე."
                        SpeechRecognizer.ERROR_CLIENT -> {
                            launchActivityFallback(languageTag)
                            return
                        }
                        else -> "ხმის ამოცნობა შეწყდა, სცადეთ ხელახლა."
                    }
                    latestOnError(msg)
                }

                override fun onEvent(eventType: Int, params: Bundle?) {}
            }
        )

        runCatching {
            recognizer.startListening(buildSpeechIntent(languageTag))
        }.onFailure {
            releaseRecognizer(cancelActive = true)
            launchActivityFallback(languageTag)
        }
    }

    fun startListening() {
        if (isListening) {
            stopAndCommitIfAvailable()
            return
        }
        startNativeRecognizer(languageTag = "ka-GE", isFallbackAttempt = false)
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            startListening()
        } else {
            latestOnError("მიკროფონის ნებართვა უარყოფილია — ხმოვანი შეყვანისთვის დაუშვით მიკროფონი.")
        }
    }

    DisposableEffect(Unit) {
        onDispose { releaseRecognizer(cancelActive = true) }
    }

    val bgTint by animateColorAsState(
        targetValue = if (isListening) CriticalRedContainer else Color.Transparent,
        label = "micBgTint"
    )

    IconButton(
        onClick = {
            if (isListening) {
                stopAndCommitIfAvailable()
            } else {
                val granted = ContextCompat.checkSelfPermission(
                    context,
                    Manifest.permission.RECORD_AUDIO
                ) == PackageManager.PERMISSION_GRANTED
                if (granted) {
                    startListening()
                } else {
                    permissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                }
            }
        },
        modifier = modifier.testTag(testTagName)
    ) {
        Box(
            modifier = Modifier
                .size(34.dp)
                .clip(CircleShape)
                .background(bgTint),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = if (isListening) Icons.Filled.Stop else Icons.Filled.Mic,
                contentDescription = if (isListening) "ჩაწერის შეჩერება" else contentDescriptionText,
                tint = if (isListening) CriticalRed else ElectricCyan,
                modifier = Modifier.size(20.dp)
            )
        }
    }
}
