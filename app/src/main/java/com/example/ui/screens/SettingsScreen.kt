package com.example.ui.screens

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.CloudDownload
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.FileUpload
import androidx.compose.material.icons.filled.InstallMobile
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.NewReleases
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.Storage
import androidx.compose.material.icons.filled.SystemUpdate
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import com.example.BuildConfig
import com.example.config.AppConfig
import com.example.data.local.AppSettings
import com.example.data.model.ApkDownloadState
import com.example.data.model.UpdateCheckResult
import com.example.ui.components.ApkDownloadProgressCard
import com.example.ui.components.LockedTextField
import com.example.ui.theme.BenignGreen
import com.example.ui.theme.BenignGreenBorder
import com.example.ui.theme.BenignGreenContainer
import com.example.ui.theme.BenignGreenText
import com.example.ui.theme.BorderSubtle
import com.example.ui.theme.CardSurface
import com.example.ui.theme.CriticalRed
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.ElectricCyanContainer
import com.example.ui.theme.ElevatedSurface
import com.example.ui.theme.ObsidianBackground
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.WarningAmberBorder
import com.example.ui.theme.WarningAmberContainer
import com.example.ui.theme.WarningAmberText
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    settings: AppSettings,
    vehicleCount: Int,
    scanCount: Int,
    updateState: UpdateCheckResult?,
    isCheckingUpdates: Boolean,
    apkDownloadState: ApkDownloadState,
    speakingItemId: String?,
    isTtsLoading: Boolean,
    onSaveApiKey: (String) -> Unit,
    onSaveGithubRepo: (String) -> Unit,
    onSaveAiModel: (String) -> Unit,
    onSaveAutoRead: (Boolean) -> Unit,
    onSaveTtsProvider: (String) -> Unit,
    onSaveTtsEndpoint: (String) -> Unit,
    onSaveTtsSpeed: (Float) -> Unit,
    onTestVoice: (String) -> Unit,
    onStopSpeaking: () -> Unit,
    onExportBackup: (Uri) -> Unit,
    onImportBackup: (Uri) -> Unit,
    onCheckUpdates: () -> Unit,
    onOpenChangelog: () -> Unit,
    onDownloadApk: () -> Unit,
    onCancelDownload: () -> Unit,
    onInstallDownloadedApk: () -> Unit
) {
    val focusManager = LocalFocusManager.current
    val keyboardController = LocalSoftwareKeyboardController.current

    var apiKeyInput by remember(settings.geminiApiKey) { mutableStateOf(settings.geminiApiKey) }
    var showApiKey by remember { mutableStateOf(false) }
    var isApiKeyEditable by remember { mutableStateOf(false) }

    var repoInput by remember(settings.githubRepo) { mutableStateOf(settings.githubRepo) }
    var isRepoEditable by remember { mutableStateOf(false) }

    var ttsUrlInput by remember(settings.ttsEndpointUrl) { mutableStateOf(settings.ttsEndpointUrl) }
    var isTtsUrlEditable by remember { mutableStateOf(false) }

    LaunchedEffect(settings.geminiApiKey) {
        apiKeyInput = settings.geminiApiKey
    }
    LaunchedEffect(settings.githubRepo) {
        repoInput = settings.githubRepo
    }
    LaunchedEffect(settings.ttsEndpointUrl) {
        ttsUrlInput = settings.ttsEndpointUrl
    }

    val exportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/json")
    ) { uri ->
        if (uri != null) onExportBackup(uri)
    }

    val importLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) onImportBackup(uri)
    }

    Box(
        modifier = Modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 680.dp),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // 1. Gemini API Key & Model Selection Card
            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(containerColor = CardSurface),
                    border = BorderStroke(1.dp, BorderSubtle)
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Key,
                                    contentDescription = "Gemini API Key",
                                    tint = ElectricCyan
                                )
                                Text(
                                    text = "Gemini API Key",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = TextPrimary,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                            Surface(
                                shape = RoundedCornerShape(20.dp),
                                color = if (settings.geminiApiKey.isNotBlank()) BenignGreenContainer else WarningAmberContainer,
                                border = BorderStroke(
                                    1.dp,
                                    if (settings.geminiApiKey.isNotBlank()) BenignGreenBorder else WarningAmberBorder
                                )
                            ) {
                                Text(
                                    text = if (settings.geminiApiKey.isNotBlank()) "შენახულია" else "ცარიელია",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (settings.geminiApiKey.isNotBlank()) BenignGreenText else WarningAmberText,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                )
                            }
                        }

                        Text(
                            text = "გასაღები ინახება მხოლოდ თქვენს მოწყობილობაში ლოკალურად და გამოიყენება VIN დაზუსტების, ფოტო-ანალიზისა და „მეორე აზრისთვის“.",
                            style = MaterialTheme.typography.bodySmall,
                            color = TextSecondary
                        )

                        LockedTextField(
                            value = apiKeyInput,
                            onValueChange = { apiKeyInput = it },
                            isEditable = isApiKeyEditable,
                            onUnlock = {
                                isRepoEditable = false
                                isTtsUrlEditable = false
                                isApiKeyEditable = true
                            },
                            onLock = {
                                isApiKeyEditable = false
                            },
                            label = "Gemini API გასაღები",
                            placeholder = "AIzaSy...",
                            testTagName = "gemini_api_key_input",
                            visualTransformation = if (showApiKey) VisualTransformation.None else PasswordVisualTransformation(),
                            trailingAction = {
                                IconButton(onClick = { showApiKey = !showApiKey }) {
                                    Icon(
                                        imageVector = if (showApiKey) Icons.Filled.VisibilityOff else Icons.Filled.Visibility,
                                        contentDescription = "გასაღების ჩვენება ან დამალვა",
                                        tint = TextSecondary
                                    )
                                }
                            }
                        )

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Button(
                                onClick = {
                                    isApiKeyEditable = false
                                    focusManager.clearFocus()
                                    keyboardController?.hide()
                                    onSaveApiKey(apiKeyInput)
                                },
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .testTag("save_api_key_button"),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = ElectricCyan,
                                    contentColor = ObsidianBackground
                                )
                            ) {
                                Icon(Icons.Filled.Save, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("შენახვა")
                            }
                            if (settings.geminiApiKey.isNotBlank()) {
                                OutlinedButton(
                                    onClick = {
                                        isApiKeyEditable = false
                                        focusManager.clearFocus()
                                        keyboardController?.hide()
                                        apiKeyInput = ""
                                        onSaveApiKey("")
                                    },
                                    modifier = Modifier.height(48.dp)
                                ) {
                                    Text("წაშლა")
                                }
                            }
                        }

                        HorizontalDivider(color = BorderSubtle)

                        Text(
                            text = "Gemini მოდელი",
                            style = MaterialTheme.typography.labelMedium,
                            color = TextSecondary
                        )

                        val autoOption = AppConfig.AI_MODEL_OPTIONS.first()
                        val isAutoSelected = settings.aiModel.equals(AppConfig.AI_MODEL_AUTO, ignoreCase = true)
                        Surface(
                            onClick = { onSaveAiModel(autoOption.id) },
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("ai_model_auto_card"),
                            shape = RoundedCornerShape(12.dp),
                            color = if (isAutoSelected) ElectricCyanContainer else ElevatedSurface,
                            border = BorderStroke(
                                width = if (isAutoSelected) 1.5.dp else 1.dp,
                                color = if (isAutoSelected) ElectricCyan else BorderSubtle
                            )
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.AutoAwesome,
                                    contentDescription = autoOption.label,
                                    tint = if (isAutoSelected) ElectricCyan else TextSecondary,
                                    modifier = Modifier.size(20.dp)
                                )
                                Column(
                                    modifier = Modifier.weight(1f),
                                    verticalArrangement = Arrangement.spacedBy(2.dp)
                                ) {
                                    Text(
                                        text = autoOption.label,
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = if (isAutoSelected) ElectricCyan else TextPrimary
                                    )
                                    Text(
                                        text = autoOption.subtitle,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = TextSecondary
                                    )
                                }
                            }
                        }

                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            AppConfig.AI_MODEL_OPTIONS.drop(1).forEach { option ->
                                FilterChip(
                                    selected = settings.aiModel.equals(option.id, ignoreCase = true),
                                    onClick = { onSaveAiModel(option.id) },
                                    modifier = Modifier.testTag("ai_model_chip_${option.id}"),
                                    label = {
                                        Text(
                                            text = option.label,
                                            style = MaterialTheme.typography.labelSmall
                                        )
                                    },
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = ElectricCyanContainer,
                                        selectedLabelColor = ElectricCyan
                                    )
                                )
                            }
                        }
                    }
                }
            }

            // 2. Voice Assistant (Azure Neural TTS) Card
            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(containerColor = CardSurface),
                    border = BorderStroke(1.dp, BorderSubtle)
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.VolumeUp,
                                contentDescription = "ხმოვანი ასისტენტი",
                                tint = ElectricCyan
                            )
                            Text(
                                text = "ხმოვანი პასუხი (Azure Neural TTS)",
                                style = MaterialTheme.typography.titleMedium,
                                color = TextPrimary,
                                fontWeight = FontWeight.Bold
                            )
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "პასუხის ავტომატურად წაკითხვა",
                                    style = MaterialTheme.typography.titleSmall,
                                    color = TextPrimary
                                )
                                Text(
                                    text = "დიაგნოზისა და „მეორე აზრის“ შედეგის ხმოვანი გახმოვანება",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = TextSecondary
                                )
                            }
                            Spacer(Modifier.width(12.dp))
                            Switch(
                                checked = settings.autoReadResponses,
                                onCheckedChange = onSaveAutoRead,
                                modifier = Modifier.testTag("auto_read_switch"),
                                colors = SwitchDefaults.colors(
                                    checkedThumbColor = ObsidianBackground,
                                    checkedTrackColor = ElectricCyan
                                )
                            )
                        }

                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(
                                text = "ხმოვანი სერვისი (TTS პროვაიდერი)",
                                style = MaterialTheme.typography.labelMedium,
                                color = TextSecondary
                            )
                            val isGiuuSelected = settings.ttsProvider.equals(AppConfig.TTS_PROVIDER_GIUU, ignoreCase = true)
                            SingleChoiceSegmentedButtonRow(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("tts_provider_switcher")
                            ) {
                                SegmentedButton(
                                    selected = !isGiuuSelected,
                                    onClick = {
                                        isTtsUrlEditable = false
                                        focusManager.clearFocus()
                                        keyboardController?.hide()
                                        onSaveTtsProvider(AppConfig.TTS_PROVIDER_EKO)
                                    },
                                    shape = SegmentedButtonDefaults.itemShape(index = 0, count = 2),
                                    modifier = Modifier
                                        .height(48.dp)
                                        .testTag("tts_provider_eko"),
                                    colors = SegmentedButtonDefaults.colors(
                                        activeContainerColor = ElectricCyanContainer,
                                        activeContentColor = ElectricCyan,
                                        inactiveContainerColor = ElevatedSurface,
                                        inactiveContentColor = TextSecondary,
                                        activeBorderColor = ElectricCyan,
                                        inactiveBorderColor = BorderSubtle
                                    )
                                ) {
                                    Text("Eko", maxLines = 1, softWrap = false)
                                }
                                SegmentedButton(
                                    selected = isGiuuSelected,
                                    onClick = {
                                        isTtsUrlEditable = false
                                        focusManager.clearFocus()
                                        keyboardController?.hide()
                                        onSaveTtsProvider(AppConfig.TTS_PROVIDER_GIUU)
                                    },
                                    shape = SegmentedButtonDefaults.itemShape(index = 1, count = 2),
                                    modifier = Modifier
                                        .height(48.dp)
                                        .testTag("tts_provider_giuu"),
                                    colors = SegmentedButtonDefaults.colors(
                                        activeContainerColor = ElectricCyanContainer,
                                        activeContentColor = ElectricCyan,
                                        inactiveContainerColor = ElevatedSurface,
                                        inactiveContentColor = TextSecondary,
                                        activeBorderColor = ElectricCyan,
                                        inactiveBorderColor = BorderSubtle
                                    )
                                ) {
                                    Text("Giuu", maxLines = 1, softWrap = false)
                                }
                            }
                        }

                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            val activeSpeedLabel = formatSpeedLabel(settings.ttsSpeechSpeed)
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "ხმის სიჩქარე",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = TextSecondary
                                )
                                Text(
                                    text = activeSpeedLabel,
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = ElectricCyan,
                                    modifier = Modifier.testTag("tts_active_speed_label")
                                )
                            }
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                AppConfig.TTS_SPEED_OPTIONS.forEach { speed ->
                                    val isSelected = kotlin.math.abs(settings.ttsSpeechSpeed - speed) < 0.01f
                                    val label = formatSpeedLabel(speed)
                                    FilterChip(
                                        selected = isSelected,
                                        onClick = { onSaveTtsSpeed(speed) },
                                        modifier = Modifier.testTag("tts_speed_$label"),
                                        label = {
                                            Text(
                                                text = label,
                                                style = MaterialTheme.typography.labelSmall,
                                                maxLines = 1,
                                                softWrap = false
                                            )
                                        },
                                        colors = FilterChipDefaults.filterChipColors(
                                            selectedContainerColor = ElectricCyanContainer,
                                            selectedLabelColor = ElectricCyan
                                        )
                                    )
                                }
                            }
                        }

                        LockedTextField(
                            value = ttsUrlInput,
                            onValueChange = { ttsUrlInput = it },
                            isEditable = isTtsUrlEditable,
                            onUnlock = {
                                isApiKeyEditable = false
                                isRepoEditable = false
                                isTtsUrlEditable = true
                            },
                            onLock = {
                                isTtsUrlEditable = false
                            },
                            label = if (settings.ttsProvider.equals(AppConfig.TTS_PROVIDER_GIUU, ignoreCase = true)) {
                                "Giuu TTS Endpoint URL (tscanner-tts)"
                            } else {
                                "Eko TTS Endpoint URL (ekonails-app)"
                            },
                            placeholder = if (settings.ttsProvider.equals(AppConfig.TTS_PROVIDER_GIUU, ignoreCase = true)) {
                                AppConfig.GIUU_TTS_ENDPOINT_URL
                            } else {
                                AppConfig.EKO_TTS_ENDPOINT_URL
                            },
                            testTagName = "tts_endpoint_input"
                        )

                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Button(
                                onClick = {
                                    isTtsUrlEditable = false
                                    focusManager.clearFocus()
                                    keyboardController?.hide()
                                    onSaveTtsEndpoint(ttsUrlInput)
                                },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(48.dp)
                                    .testTag("save_tts_endpoint_button"),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = ElevatedSurface,
                                    contentColor = ElectricCyan
                                )
                            ) {
                                Icon(Icons.Filled.Save, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(8.dp))
                                Text(
                                    text = "მისამართის შენახვა",
                                    maxLines = 1,
                                    softWrap = false
                                )
                            }

                            val isTestingVoice = speakingItemId == "settings_voice_test"
                            OutlinedButton(
                                onClick = {
                                    if (isTestingVoice) onStopSpeaking() else onTestVoice(ttsUrlInput)
                                },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(48.dp)
                                    .testTag("test_tts_button"),
                                border = BorderStroke(1.dp, ElectricCyan.copy(alpha = 0.6f))
                            ) {
                                if (isTestingVoice && isTtsLoading) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(16.dp),
                                        strokeWidth = 2.dp,
                                        color = ElectricCyan
                                    )
                                } else {
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Filled.VolumeUp,
                                        contentDescription = "ხმის ტესტი",
                                        tint = ElectricCyan,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                                Spacer(Modifier.width(8.dp))
                                Text(
                                    text = if (isTestingVoice) "გაჩერდი" else "ხმის ტესტი",
                                    color = ElectricCyan,
                                    maxLines = 1,
                                    softWrap = false
                                )
                            }
                        }
                    }
                }
            }

            // 3. GitHub Repo & Releases Updates Card
            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(containerColor = CardSurface),
                    border = BorderStroke(1.dp, BorderSubtle)
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.SystemUpdate,
                                contentDescription = "GitHub განახლებები",
                                tint = ElectricCyan
                            )
                            Text(
                                text = "GitHub Repo და განახლებები",
                                style = MaterialTheme.typography.titleMedium,
                                color = TextPrimary,
                                fontWeight = FontWeight.Bold
                            )
                        }

                        LockedTextField(
                            value = repoInput,
                            onValueChange = { repoInput = it },
                            isEditable = isRepoEditable,
                            onUnlock = {
                                isApiKeyEditable = false
                                isTtsUrlEditable = false
                                isRepoEditable = true
                            },
                            onLock = {
                                isRepoEditable = false
                            },
                            label = "GitHub Repo (sarkmmg/t-scanner)",
                            placeholder = AppConfig.GITHUB_REPO,
                            testTagName = "github_repo_input"
                        )

                        Button(
                            onClick = {
                                isRepoEditable = false
                                focusManager.clearFocus()
                                keyboardController?.hide()
                                onSaveGithubRepo(repoInput)
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("save_github_repo_button"),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = ElevatedSurface,
                                contentColor = ElectricCyan
                            )
                        ) {
                            Icon(Icons.Filled.Save, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("რეპოზიტორიის შენახვა")
                        }

                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(12.dp),
                            color = ElevatedSurface,
                            border = BorderStroke(1.dp, BorderSubtle)
                        ) {
                            Column(
                                modifier = Modifier.padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Text(
                                    text = "დაინსტალირებული ვერსია: v${BuildConfig.VERSION_NAME}",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = TextPrimary
                                )
                                val latest = updateState?.latestRelease
                                val statusText = when {
                                    updateState?.isUpdateAvailable == true && latest != null ->
                                        "ხელმისაწვდომია ახალი ვერსია: ${latest.tagName}"
                                    latest != null ->
                                        "ბოლო რელიზი: ${latest.tagName} (განახლებულია)"
                                    else ->
                                        "რელიზების შემოწმება ჯერ არ შესრულებულა"
                                }
                                Text(
                                    text = statusText,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = if (updateState?.isUpdateAvailable == true) BenignGreen else TextSecondary
                                )
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            OutlinedButton(
                                onClick = onCheckUpdates,
                                enabled = !isCheckingUpdates,
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .testTag("check_updates_button"),
                                border = BorderStroke(1.dp, ElectricCyan.copy(alpha = 0.6f))
                            ) {
                                if (isCheckingUpdates) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(16.dp),
                                        strokeWidth = 2.dp,
                                        color = ElectricCyan
                                    )
                                } else {
                                    Icon(
                                        imageVector = Icons.Filled.Refresh,
                                        contentDescription = null,
                                        tint = ElectricCyan,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                                Spacer(Modifier.width(6.dp))
                                Text("შემოწმება", color = ElectricCyan)
                            }

                            OutlinedButton(
                                onClick = onOpenChangelog,
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .testTag("open_changelog_button"),
                                border = BorderStroke(1.dp, BorderSubtle)
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.NewReleases,
                                    contentDescription = null,
                                    tint = TextPrimary,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(Modifier.width(6.dp))
                                Text("ცვლილებები", color = TextPrimary)
                            }
                        }

                        val isApkReady = !apkDownloadState.isDownloading &&
                            !apkDownloadState.downloadedApkPath.isNullOrBlank()
                        if (apkDownloadState.isDownloading || isApkReady || !apkDownloadState.errorMessage.isNullOrBlank()) {
                            ApkDownloadProgressCard(state = apkDownloadState)
                        }

                        val directApkUrl = updateState?.latestRelease?.apkDownloadUrl
                        when {
                            apkDownloadState.isDownloading -> {
                                Button(
                                    onClick = onCancelDownload,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(48.dp)
                                        .testTag("settings_apk_cancel_button"),
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = CriticalRed,
                                        contentColor = TextPrimary
                                    )
                                ) {
                                    Icon(Icons.Filled.Close, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(8.dp))
                                    Text("გადმოწერის გაუქმება")
                                }
                            }
                            isApkReady -> {
                                Button(
                                    onClick = onInstallDownloadedApk,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(48.dp)
                                        .testTag("settings_apk_install_button"),
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = BenignGreenContainer,
                                        contentColor = BenignGreenText
                                    )
                                ) {
                                    Icon(Icons.Filled.InstallMobile, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(8.dp))
                                    Text("APK-ის ინსტალაცია")
                                }
                            }
                            !directApkUrl.isNullOrBlank() -> {
                                Button(
                                    onClick = onDownloadApk,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(48.dp)
                                        .testTag("settings_apk_download_button"),
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = BenignGreenContainer,
                                        contentColor = BenignGreenText
                                    )
                                ) {
                                    Icon(Icons.Filled.CloudDownload, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(8.dp))
                                    Text("APK გადმოწერა და განახლება")
                                }
                            }
                        }
                    }
                }
            }

            // 4. Local Database JSON Export & Import Card
            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(containerColor = CardSurface),
                    border = BorderStroke(1.dp, BorderSubtle)
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Storage,
                                contentDescription = "ბაზის ექსპორტი და იმპორტი",
                                tint = ElectricCyan
                            )
                            Text(
                                text = "ბაზის ექსპორტი / იმპორტი (JSON)",
                                style = MaterialTheme.typography.titleMedium,
                                color = TextPrimary,
                                fontWeight = FontWeight.Bold
                            )
                        }

                        Text(
                            text = "შენახულია $vehicleCount მანქანა და $scanCount დიაგნოსტიკის ჩანაწერი. ყველა ისტორია ინახება ოფლაინ რეჟიმში და შეგიძლიათ გადაიტანოთ JSON ფაილით.",
                            style = MaterialTheme.typography.bodySmall,
                            color = TextSecondary
                        )

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Button(
                                onClick = {
                                    val stamp = SimpleDateFormat("yyyyMMdd_HHmm", Locale.US).format(Date())
                                    exportLauncher.launch("tscanner_backup_$stamp.json")
                                },
                                modifier = Modifier
                                    .weight(1f)
                                    .height(50.dp)
                                    .testTag("export_json_button"),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = ElectricCyan,
                                    contentColor = ObsidianBackground
                                )
                            ) {
                                Icon(Icons.Filled.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("ექსპორტი")
                            }

                            OutlinedButton(
                                onClick = {
                                    importLauncher.launch(arrayOf("application/json", "text/plain", "*/*"))
                                },
                                modifier = Modifier
                                    .weight(1f)
                                    .height(50.dp)
                                    .testTag("import_json_button"),
                                border = BorderStroke(1.dp, ElectricCyan.copy(alpha = 0.6f))
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.FileUpload,
                                    contentDescription = null,
                                    tint = ElectricCyan,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(Modifier.width(6.dp))
                                Text("იმპორტი", color = ElectricCyan)
                            }
                        }
                    }
                }
            }

            item { Spacer(Modifier.height(24.dp)) }
        }
    }
}

private fun formatSpeedLabel(speed: Float): String {
    val text = String.format(Locale.US, "%.2f", speed)
        .trimEnd('0')
        .let { if (it.endsWith(".")) "${it}0" else it }
    return "${text}x"
}

