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
import androidx.compose.material.icons.filled.MicOff
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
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

@Composable
fun VoiceDictationButton(
    onTranscribedText: (String) -> Unit,
    onError: (String) -> Unit,
    testTagName: String,
    contentDescriptionText: String = "ხმოვანი შეყვანა ქართულად",
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    var isListening by remember { mutableStateOf(false) }
    var activeRecognizer by remember { mutableStateOf<SpeechRecognizer?>(null) }

    fun stopListening() {
        isListening = false
        runCatching {
            activeRecognizer?.stopListening()
            activeRecognizer?.destroy()
        }
        activeRecognizer = null
    }

    val intentFallbackLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { result ->
        isListening = false
        if (result.resultCode == Activity.RESULT_OK) {
            val matches = result.data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)
            val best = matches?.firstOrNull()?.trim().orEmpty()
            if (best.isNotEmpty()) {
                onTranscribedText(best)
            }
        }
    }

    fun buildGeorgianSpeechIntent(): Intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
        putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
        putExtra(RecognizerIntent.EXTRA_LANGUAGE, "ka-GE")
        putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, "ka-GE")
        putExtra(RecognizerIntent.EXTRA_ONLY_RETURN_LANGUAGE_PREFERENCE, false)
        putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
        putExtra(RecognizerIntent.EXTRA_PROMPT, "ისაუბრეთ ქართულად...")
    }

    fun startListening() {
        if (isListening) {
            stopListening()
            return
        }
        if (SpeechRecognizer.isRecognitionAvailable(context)) {
            val recognizer = SpeechRecognizer.createSpeechRecognizer(context)
            activeRecognizer = recognizer
            isListening = true
            recognizer.setRecognitionListener(
                object : RecognitionListener {
                    override fun onReadyForSpeech(params: Bundle?) {}
                    override fun onBeginningOfSpeech() {}
                    override fun onRmsChanged(rmsdB: Float) {}
                    override fun onBufferReceived(buffer: ByteArray?) {}
                    override fun onEndOfSpeech() {
                        isListening = false
                    }

                    override fun onError(error: Int) {
                        val msg = when (error) {
                            SpeechRecognizer.ERROR_AUDIO -> "აუდიოს ჩაწერის შეცდომა."
                            SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> "მიკროფონის ნებართვა არ არის მინიჭებული."
                            SpeechRecognizer.ERROR_NETWORK,
                            SpeechRecognizer.ERROR_NETWORK_TIMEOUT -> "ხმის ამოცნობისთვის საჭიროა ინტერნეტი."
                            SpeechRecognizer.ERROR_NO_MATCH,
                            SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> "ხმა ვერ ამოიცნო, სცადეთ ხელახლა."
                            else -> "ხმის ამოცნობა შეწყდა."
                        }
                        stopListening()
                        onError(msg)
                    }

                    override fun onResults(results: Bundle?) {
                        val matches = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                        val spoken = matches?.firstOrNull()?.trim().orEmpty()
                        stopListening()
                        if (spoken.isNotEmpty()) {
                            onTranscribedText(spoken)
                        }
                    }

                    override fun onPartialResults(partialResults: Bundle?) {}
                    override fun onEvent(eventType: Int, params: Bundle?) {}
                }
            )
            runCatching {
                recognizer.startListening(buildGeorgianSpeechIntent())
            }.onFailure {
                stopListening()
                onError("მიკროფონის ჩართვა ვერ მოხერხდა.")
            }
        } else {
            runCatching {
                isListening = true
                intentFallbackLauncher.launch(buildGeorgianSpeechIntent())
            }.onFailure {
                isListening = false
                onError("ამ მოწყობილობაზე ხმის ამოცნობა მიუწვდომელია.")
            }
        }
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            startListening()
        } else {
            onError("ხმოვანი შეყვანისთვის საჭიროა მიკროფონის ნებართვა.")
        }
    }

    DisposableEffect(Unit) {
        onDispose { stopListening() }
    }

    val bgTint by animateColorAsState(
        targetValue = if (isListening) CriticalRedContainer else Color.Transparent,
        label = "micBgTint"
    )

    IconButton(
        onClick = {
            if (isListening) {
                stopListening()
            } else {
                val granted = ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) ==
                    PackageManager.PERMISSION_GRANTED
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
                imageVector = if (isListening) Icons.Filled.MicOff else Icons.Filled.Mic,
                contentDescription = if (isListening) "ჩაწერის შეჩერება" else contentDescriptionText,
                tint = if (isListening) CriticalRed else ElectricCyan,
                modifier = Modifier.size(20.dp)
            )
        }
    }
}
