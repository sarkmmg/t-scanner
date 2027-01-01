package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.FormatQuote
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.Tag
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.SuggestionChip
import androidx.compose.material3.SuggestionChipDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.config.AppConfig
import com.example.ui.theme.BorderSubtle
import com.example.ui.theme.CardSurface
import com.example.ui.theme.CriticalRed
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.ElectricCyanContainer
import com.example.ui.theme.ElevatedSurface
import com.example.ui.theme.MonoFontFamily
import com.example.ui.theme.ObsidianBackground
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import java.io.File

private val COMPOSER_QUICK_CODES = (
    listOf("GTW_w072", "BMS_a064", "VCFRONT_a192", "BMS_a079", "DI_a138", "THC_a001", "CP_a051", "APP_w048") +
        AppConfig.QUICK_TESLA_CODES
    ).distinct()

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun UnifiedScannerComposer(
    inputText: String,
    photoPaths: List<String>,
    quotedText: String?,
    isFollowUpMode: Boolean,
    isBusy: Boolean,
    canSubmit: Boolean,
    onInputTextChange: (String) -> Unit,
    onAppendQuickCode: (String) -> Unit,
    onAppendSpokenText: (String) -> Unit,
    onCameraClick: () -> Unit,
    onGalleryClick: () -> Unit,
    onRemovePhoto: (String) -> Unit,
    onClearQuote: () -> Unit,
    onSubmit: () -> Unit,
    onVoiceError: (String) -> Unit,
    modifier: Modifier = Modifier,
    quickCodes: List<String> = COMPOSER_QUICK_CODES
) {
    val focusManager = LocalFocusManager.current
    val keyboardController = LocalSoftwareKeyboardController.current

    var showAttachSheet by remember { mutableStateOf(false) }
    var dictationState by remember { mutableStateOf(VoiceDictationState()) }
    var lockedAfterDictation by remember { mutableStateOf(false) }

    LaunchedEffect(inputText) {
        if (inputText.isBlank()) {
            lockedAfterDictation = false
        }
    }

    val isReadOnly = dictationState.isActive || lockedAfterDictation

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .testTag("unified_scanner_composer"),
        color = CardSurface,
        tonalElevation = 4.dp
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            HorizontalDivider(color = BorderSubtle)

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                // 1. Live Dictation Visualizer (Sound Wave when listening / Bouncing Dots when transcribing)
                AnimatedVisibility(visible = dictationState.isActive) {
                    DictationStatusBanner(state = dictationState)
                }

                // 2. Read-only Lock Notice after Dictation with optional ✏️ Edit unlock button
                AnimatedVisibility(visible = lockedAfterDictation && !dictationState.isActive && inputText.isNotBlank()) {
                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("composer_dictation_locked_bar"),
                        shape = RoundedCornerShape(10.dp),
                        color = ElevatedSurface,
                        border = BorderStroke(1.dp, ElectricCyan.copy(alpha = 0.4f))
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 10.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Lock,
                                    contentDescription = "ხმოვანი ტექსტი მზადაა",
                                    tint = ElectricCyan,
                                    modifier = Modifier.size(15.dp)
                                )
                                Text(
                                    text = "ხმოვანი ტექსტი მზადაა",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = TextSecondary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            TextButton(
                                onClick = { lockedAfterDictation = false },
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                                modifier = Modifier.testTag("composer_unlock_edit_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Edit,
                                    contentDescription = "რედაქტირება",
                                    tint = ElectricCyan,
                                    modifier = Modifier.size(15.dp)
                                )
                                Spacer(Modifier.width(4.dp))
                                Text(
                                    text = "რედაქტირება",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = ElectricCyan,
                                    maxLines = 1,
                                    softWrap = false
                                )
                            }
                        }
                    }
                }

                // 3. Quoted Selection Chip ("იკითხე ჩათში")
                AnimatedVisibility(visible = !quotedText.isNullOrBlank()) {
                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("composer_quote_banner"),
                        shape = RoundedCornerShape(10.dp),
                        color = ElectricCyanContainer,
                        border = BorderStroke(1.dp, ElectricCyan.copy(alpha = 0.55f))
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(start = 10.dp, end = 2.dp, top = 2.dp, bottom = 2.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.FormatQuote,
                                contentDescription = "ციტატა ჩათში",
                                tint = ElectricCyan,
                                modifier = Modifier.size(18.dp)
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "იკითხე ჩათში",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = ElectricCyan,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1
                                )
                                Text(
                                    text = quotedText.orEmpty(),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = TextPrimary,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            IconButton(
                                onClick = onClearQuote,
                                modifier = Modifier.testTag("clear_composer_quote_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Close,
                                    contentDescription = "ციტატის წაშლა",
                                    tint = TextSecondary,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }
                }

                // 4. Compact Selected Photo Thumbnails Row directly above composer
                AnimatedVisibility(visible = photoPaths.isNotEmpty()) {
                    LazyRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("composer_photo_thumbnails")
                    ) {
                        items(photoPaths, key = { it }) { path ->
                            Box(modifier = Modifier.size(62.dp)) {
                                AsyncImage(
                                    model = File(path),
                                    contentDescription = "არჩეული დიაგნოსტიკის ფოტო",
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .clip(RoundedCornerShape(10.dp))
                                )
                                Box(
                                    modifier = Modifier
                                        .align(Alignment.TopEnd)
                                        .padding(2.dp)
                                        .size(22.dp)
                                        .clip(CircleShape)
                                        .background(ObsidianBackground.copy(alpha = 0.88f))
                                        .clickable { onRemovePhoto(path) }
                                        .testTag("remove_photo_button"),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.Close,
                                        contentDescription = "ფოტოს წაშლა",
                                        tint = CriticalRed,
                                        modifier = Modifier.size(14.dp)
                                    )
                                }
                            }
                        }
                    }
                }

                // 5. Main Unified Pill Bar: [+]  [Auto-growing TextArea]  [Mic] [Send/Analyze]
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(24.dp),
                    color = ElevatedSurface,
                    border = BorderStroke(
                        width = 1.dp,
                        color = if (dictationState.isListening) {
                            CriticalRed
                        } else if (!quotedText.isNullOrBlank()) {
                            ElectricCyan
                        } else {
                            BorderSubtle
                        }
                    )
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 4.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.Bottom
                    ) {
                        // Left '+' Attachment & Quick Codes Menu Button
                        IconButton(
                            onClick = {
                                focusManager.clearFocus()
                                keyboardController?.hide()
                                showAttachSheet = true
                            },
                            modifier = Modifier.testTag("composer_plus_button")
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(34.dp)
                                    .clip(CircleShape)
                                    .background(ElectricCyanContainer),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Add,
                                    contentDescription = "ფოტოს ან სწრაფი კოდის დამატება",
                                    tint = ElectricCyan,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }

                        // Center Auto-Growing Unified TextArea (zero floating-label overlap!)
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 44.dp, max = 120.dp)
                                .padding(horizontal = 4.dp, vertical = 10.dp),
                            contentAlignment = Alignment.CenterStart
                        ) {
                            if (inputText.isEmpty()) {
                                Text(
                                    text = if (isFollowUpMode) {
                                        "დასვი კითხვა..."
                                    } else {
                                        "ჩაწერე კოდი ან კითხვა..."
                                    },
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = TextSecondary,
                                    maxLines = 1,
                                    softWrap = false,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            BasicTextField(
                                value = inputText,
                                onValueChange = { if (!isReadOnly) onInputTextChange(it) },
                                readOnly = isReadOnly,
                                textStyle = MaterialTheme.typography.bodyMedium.copy(color = TextPrimary),
                                cursorBrush = SolidColor(ElectricCyan),
                                maxLines = 4,
                                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("unified_composer_input")
                            )
                        }

                        // Right Microphone Button with Live State
                        VoiceDictationButton(
                            onTranscribedText = { spoken ->
                                onAppendSpokenText(spoken)
                                lockedAfterDictation = true
                                focusManager.clearFocus()
                                keyboardController?.hide()
                            },
                            onError = onVoiceError,
                            testTagName = "composer_mic_button",
                            contentDescriptionText = "ხმოვანი შეყვანა",
                            onStateChanged = { state ->
                                dictationState = state
                                if (state.isListening) {
                                    focusManager.clearFocus()
                                    keyboardController?.hide()
                                }
                            }
                        )

                        // Primary Send / Analyze Button (always immediately active when content is ready, even while voice-locked)
                        val hasReadyContent = inputText.isNotBlank() ||
                            photoPaths.isNotEmpty() ||
                            !quotedText.isNullOrBlank()
                        val submitActive = (canSubmit || hasReadyContent) && !isBusy && !dictationState.isListening
                        IconButton(
                            onClick = {
                                if (submitActive) {
                                    lockedAfterDictation = false
                                    dictationState = VoiceDictationState()
                                    focusManager.clearFocus()
                                    keyboardController?.hide()
                                    onSubmit()
                                }
                            },
                            enabled = submitActive,
                            modifier = Modifier.testTag("analyze_button")
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(38.dp)
                                    .clip(CircleShape)
                                    .background(
                                        if (submitActive) ElectricCyan else BorderSubtle.copy(alpha = 0.7f)
                                    ),
                                contentAlignment = Alignment.Center
                            ) {
                                if (isBusy) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(18.dp),
                                        strokeWidth = 2.dp,
                                        color = ObsidianBackground
                                    )
                                } else {
                                    Icon(
                                        imageVector = if (inputText.isNotBlank() || isFollowUpMode) {
                                            Icons.AutoMirrored.Filled.Send
                                        } else {
                                            Icons.Filled.AutoAwesome
                                        },
                                        contentDescription = if (isFollowUpMode) "გაგზავნა" else "გაგზავნა / ანალიზი",
                                        tint = if (submitActive) ObsidianBackground else TextSecondary,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    // '+' Compact Action Sheet (Camera / Gallery / Quick Codes)
    if (showAttachSheet) {
        ModalBottomSheet(
            onDismissRequest = { showAttachSheet = false },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
            containerColor = CardSurface
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp)
                    .padding(bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    text = "დამატება სკანირებაში",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = TextPrimary
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Surface(
                        onClick = {
                            showAttachSheet = false
                            onCameraClick()
                        },
                        modifier = Modifier
                            .weight(1f)
                            .height(68.dp)
                            .testTag("camera_capture_button"),
                        shape = RoundedCornerShape(14.dp),
                        color = ElevatedSurface,
                        border = BorderStroke(1.dp, ElectricCyan.copy(alpha = 0.5f))
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(8.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center
                        ) {
                            Icon(
                                imageVector = Icons.Filled.CameraAlt,
                                contentDescription = "კამერა",
                                tint = ElectricCyan,
                                modifier = Modifier.size(22.dp)
                            )
                            Spacer(Modifier.height(4.dp))
                            Text(
                                text = "კამერა",
                                style = MaterialTheme.typography.labelMedium,
                                color = TextPrimary,
                                maxLines = 1,
                                softWrap = false
                            )
                        }
                    }

                    Surface(
                        onClick = {
                            showAttachSheet = false
                            onGalleryClick()
                        },
                        modifier = Modifier
                            .weight(1f)
                            .height(68.dp)
                            .testTag("gallery_multi_pick_button"),
                        shape = RoundedCornerShape(14.dp),
                        color = ElevatedSurface,
                        border = BorderStroke(1.dp, ElectricCyan.copy(alpha = 0.5f))
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(8.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center
                        ) {
                            Icon(
                                imageVector = Icons.Filled.PhotoLibrary,
                                contentDescription = "გალერეიდან ატვირთვა",
                                tint = ElectricCyan,
                                modifier = Modifier.size(22.dp)
                            )
                            Spacer(Modifier.height(4.dp))
                            Text(
                                text = "გალერეიდან",
                                style = MaterialTheme.typography.labelMedium,
                                color = TextPrimary,
                                maxLines = 1,
                                softWrap = false
                            )
                        }
                    }
                }

                HorizontalDivider(color = BorderSubtle)

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = Icons.Filled.Tag,
                        contentDescription = "სწრაფი კოდების დამატება",
                        tint = ElectricCyan,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = "სწრაფი კოდების დამატება",
                        style = MaterialTheme.typography.titleSmall,
                        color = TextPrimary,
                        fontWeight = FontWeight.SemiBold
                    )
                }

                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    quickCodes.forEach { code ->
                        SuggestionChip(
                            onClick = {
                                lockedAfterDictation = false
                                onAppendQuickCode(code)
                            },
                            label = {
                                Text(
                                    text = "+ $code",
                                    fontFamily = MonoFontFamily,
                                    style = MaterialTheme.typography.labelSmall,
                                    maxLines = 1,
                                    softWrap = false
                                )
                            },
                            colors = SuggestionChipDefaults.suggestionChipColors(
                                containerColor = ElevatedSurface,
                                labelColor = ElectricCyan
                            ),
                            border = BorderStroke(1.dp, BorderSubtle),
                            modifier = Modifier.testTag("quick_code_chip_$code")
                        )
                    }
                }
            }
        }
    }
}
