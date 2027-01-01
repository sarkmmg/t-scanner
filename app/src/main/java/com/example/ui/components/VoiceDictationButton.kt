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
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.example.ui.theme.CriticalRed
import com.example.ui.theme.CriticalRedBorder
import com.example.ui.theme.CriticalRedContainer
import com.example.ui.theme.CriticalRedText
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.ElectricCyanContainer
import com.example.ui.theme.TextSecondary
import kotlinx.coroutines.delay
import java.util.Locale
import kotlin.math.PI
import kotlin.math.sin

private const val SPEECH_ERR_LANGUAGE_NOT_SUPPORTED = 12
private const val SPEECH_ERR_LANGUAGE_UNAVAILABLE = 13

enum class DictationPhase {
    IDLE,
    LISTENING,
    TRANSCRIBING
}

data class VoiceDictationState(
    val phase: DictationPhase = DictationPhase.IDLE,
    val rmsNormalized: Float = 0f,
    val partialPreview: String = ""
) {
    val isListening: Boolean get() = phase == DictationPhase.LISTENING
    val isTranscribing: Boolean get() = phase == DictationPhase.TRANSCRIBING
    val isActive: Boolean get() = phase != DictationPhase.IDLE
}

@Composable
fun VoiceDictationButton(
    onTranscribedText: (String) -> Unit,
    onError: (String) -> Unit,
    testTagName: String,
    contentDescriptionText: String = "ხმოვანი შეყვანა ქართულად",
    modifier: Modifier = Modifier,
    onStateChanged: (VoiceDictationState) -> Unit = {}
) {
    val context = LocalContext.current
    val latestOnTranscribed by rememberUpdatedState(onTranscribedText)
    val latestOnError by rememberUpdatedState(onError)
    val latestOnStateChanged by rememberUpdatedState(onStateChanged)

    var phase by remember { mutableStateOf(DictationPhase.IDLE) }
    var rmsNormalized by remember { mutableFloatStateOf(0.15f) }
    var activeRecognizer by remember { mutableStateOf<SpeechRecognizer?>(null) }
    var latestPartialText by remember { mutableStateOf("") }
    var retriedWithFallbackLocale by remember { mutableStateOf(false) }

    LaunchedEffect(phase, rmsNormalized, latestPartialText) {
        latestOnStateChanged(
            VoiceDictationState(
                phase = phase,
                rmsNormalized = rmsNormalized,
                partialPreview = latestPartialText
            )
        )
    }

    fun releaseRecognizer(cancelActive: Boolean) {
        val recognizer = activeRecognizer
        activeRecognizer = null
        phase = DictationPhase.IDLE
        rmsNormalized = 0.15f
        latestOnStateChanged(
            VoiceDictationState(
                phase = DictationPhase.IDLE,
                rmsNormalized = 0.15f,
                partialPreview = ""
            )
        )
        if (recognizer != null) {
            runCatching {
                if (cancelActive) recognizer.cancel() else recognizer.stopListening()
            }
            runCatching { recognizer.destroy() }
        }
    }

    LaunchedEffect(phase) {
        if (phase == DictationPhase.TRANSCRIBING) {
            delay(4500L)
            if (phase == DictationPhase.TRANSCRIBING) {
                val partial = latestPartialText.trim()
                latestPartialText = ""
                releaseRecognizer(cancelActive = true)
                if (partial.isNotEmpty()) {
                    latestOnTranscribed(partial)
                }
            }
        }
    }

    fun stopListeningAndProcess() {
        val recognizer = activeRecognizer
        val partial = latestPartialText.trim()
        if (phase == DictationPhase.TRANSCRIBING) {
            latestPartialText = ""
            releaseRecognizer(cancelActive = true)
            if (partial.isNotEmpty()) {
                latestOnTranscribed(partial)
            }
            return
        }
        if (recognizer != null && partial.isEmpty()) {
            phase = DictationPhase.TRANSCRIBING
            runCatching { recognizer.stopListening() }.onFailure {
                releaseRecognizer(cancelActive = true)
            }
            return
        }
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
        phase = DictationPhase.IDLE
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
            phase = DictationPhase.LISTENING
            intentFallbackLauncher.launch(intent)
        }.onFailure {
            phase = DictationPhase.IDLE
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
        phase = DictationPhase.LISTENING

        recognizer.setRecognitionListener(
            object : RecognitionListener {
                override fun onReadyForSpeech(params: Bundle?) {
                    phase = DictationPhase.LISTENING
                }

                override fun onBeginningOfSpeech() {
                    phase = DictationPhase.LISTENING
                }

                override fun onRmsChanged(rmsdB: Float) {
                    if (phase == DictationPhase.LISTENING) {
                        rmsNormalized = ((rmsdB + 2f) / 12f).coerceIn(0.12f, 1f)
                    }
                }

                override fun onBufferReceived(buffer: ByteArray?) {}

                override fun onEndOfSpeech() {
                    if (activeRecognizer !== recognizer) return
                    phase = DictationPhase.TRANSCRIBING
                }

                override fun onPartialResults(partialResults: Bundle?) {
                    if (activeRecognizer !== recognizer) return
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
                    if (activeRecognizer !== recognizer) return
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
                    if (activeRecognizer !== recognizer) return
                    val partial = latestPartialText.trim()
                    latestPartialText = ""

                    if (!retriedWithFallbackLocale &&
                        (error == SPEECH_ERR_LANGUAGE_NOT_SUPPORTED || error == SPEECH_ERR_LANGUAGE_UNAVAILABLE)
                    ) {
                        val fallbackLocale = Locale.getDefault().toLanguageTag().ifBlank { "en-US" }
                        startNativeRecognizer(languageTag = fallbackLocale, isFallbackAttempt = true)
                        return
                    }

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
        if (phase != DictationPhase.IDLE) {
            stopListeningAndProcess()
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

    val isActive = phase != DictationPhase.IDLE
    val bgTint by animateColorAsState(
        targetValue = when (phase) {
            DictationPhase.LISTENING -> CriticalRedContainer
            DictationPhase.TRANSCRIBING -> ElectricCyanContainer
            DictationPhase.IDLE -> Color.Transparent
        },
        label = "micBgTint"
    )

    IconButton(
        onClick = {
            if (isActive) {
                stopListeningAndProcess()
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
                .size(36.dp)
                .clip(CircleShape)
                .background(bgTint),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = if (isActive) Icons.Filled.Stop else Icons.Filled.Mic,
                contentDescription = if (isActive) "ჩაწერის შეჩერება" else contentDescriptionText,
                tint = when (phase) {
                    DictationPhase.LISTENING -> CriticalRed
                    DictationPhase.TRANSCRIBING -> ElectricCyan
                    DictationPhase.IDLE -> ElectricCyan
                },
                modifier = Modifier.size(20.dp)
            )
        }
    }
}

@Composable
fun DictationStatusBanner(
    state: VoiceDictationState,
    modifier: Modifier = Modifier
) {
    when (state.phase) {
        DictationPhase.IDLE -> Unit
        DictationPhase.LISTENING -> {
            SoundWaveVisualizer(
                rmsNormalized = state.rmsNormalized,
                partialPreview = state.partialPreview,
                modifier = modifier
            )
        }
        DictationPhase.TRANSCRIBING -> {
            TranscribingDotsIndicator(modifier = modifier)
        }
    }
}

@Composable
fun SoundWaveVisualizer(
    rmsNormalized: Float,
    partialPreview: String = "",
    modifier: Modifier = Modifier
) {
    val infiniteTransition = rememberInfiniteTransition(label = "soundWave")
    val wavePhase by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = (2f * PI).toFloat(),
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 850, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "wavePhase"
    )

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .testTag("mic_sound_wave_visualizer"),
        shape = RoundedCornerShape(12.dp),
        color = CriticalRedContainer,
        border = BorderStroke(1.dp, CriticalRedBorder)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(3.dp),
                    modifier = Modifier.height(22.dp)
                ) {
                    val barCount = 9
                    for (i in 0 until barCount) {
                        val wave = (sin(wavePhase + i * 0.75f) + 1f) / 2f
                        val energy = (0.35f + rmsNormalized * 0.65f)
                        val heightDp = (5f + wave * 16f * energy).coerceIn(4f, 22f)
                        Box(
                            modifier = Modifier
                                .width(3.dp)
                                .height(heightDp.dp)
                                .clip(RoundedCornerShape(2.dp))
                                .background(if (i % 2 == 0) CriticalRed else ElectricCyan)
                        )
                    }
                }
                Text(
                    text = "მოსმენა მიმდინარეობს...",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = CriticalRedText,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            if (partialPreview.isNotBlank()) {
                Text(
                    text = partialPreview,
                    style = MaterialTheme.typography.bodySmall,
                    color = TextSecondary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
fun TranscribingDotsIndicator(
    modifier: Modifier = Modifier
) {
    val infiniteTransition = rememberInfiniteTransition(label = "transcribingDots")
    val dotPhase by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = (2f * PI).toFloat(),
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 900, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "dotPhase"
    )

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .testTag("mic_transcribing_dots"),
        shape = RoundedCornerShape(12.dp),
        color = ElectricCyanContainer,
        border = BorderStroke(1.dp, ElectricCyan.copy(alpha = 0.55f))
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp),
                modifier = Modifier.height(18.dp)
            ) {
                for (i in 0 until 6) {
                    val bounce = sin(dotPhase - i * 0.55f)
                    val yOffset = (-4f * bounce.coerceAtLeast(0f))
                    Box(
                        modifier = Modifier
                            .offset(y = yOffset.dp)
                            .size(6.dp)
                            .clip(CircleShape)
                            .background(ElectricCyan)
                    )
                }
            }
            Text(
                text = "ტექსტად გარდაქმნა......",
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.SemiBold,
                color = ElectricCyan,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}
