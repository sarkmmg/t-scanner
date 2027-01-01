package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.CompareArrows
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.Forum
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.data.local.DiagnosticScanEntity
import com.example.data.local.VisualGuideEntry
import com.example.data.model.BenignInfoItem
import com.example.data.model.DiagnosticAnalysisResult
import com.example.data.model.DiagnosticJsonCodec
import com.example.data.model.FollowUpEntry
import com.example.data.model.ScanStatus
import com.example.data.util.VoiceService
import com.example.ui.theme.BenignGreen
import com.example.ui.theme.BenignGreenBorder
import com.example.ui.theme.BenignGreenContainer
import com.example.ui.theme.BenignGreenText
import com.example.ui.theme.BorderSubtle
import com.example.ui.theme.CardSurface
import com.example.ui.theme.CriticalRed
import com.example.ui.theme.CriticalRedBorder
import com.example.ui.theme.CriticalRedContainer
import com.example.ui.theme.CriticalRedText
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.ElectricCyanContainer
import com.example.ui.theme.ElevatedSurface
import com.example.ui.theme.ObsidianBackground
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.WarningAmber
import com.example.ui.theme.WarningAmberBorder
import com.example.ui.theme.WarningAmberContainer
import com.example.ui.theme.WarningAmberText
import java.io.File

enum class DiagnosticTab(
    val label: String,
    val icon: ImageVector,
    val testTagName: String
) {
    ROOT_CAUSE("მიზეზი", Icons.Filled.ErrorOutline, "diag_tab_root_cause"),
    DOMINO("თანმდევი", Icons.Filled.Link, "diag_tab_domino"),
    INFO("ინფო", Icons.Filled.Info, "diag_tab_info"),
    PLAN("გეგმა", Icons.Filled.Build, "diag_tab_plan"),
    COMPARE("შედარება", Icons.AutoMirrored.Filled.CompareArrows, "diag_tab_compare")
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DiagnosticResultView(
    scan: DiagnosticScanEntity,
    ignoredCodes: List<String>,
    isAskingFollowUp: Boolean,
    speakingItemId: String?,
    isTtsLoading: Boolean,
    onUpdateStatus: (ScanStatus) -> Unit,
    onIgnoreCode: (String) -> Unit,
    onAskFollowUp: (String) -> Unit,
    onSpeakText: (String, String) -> Unit,
    onStopSpeaking: () -> Unit,
    onVoiceError: (String) -> Unit,
    modifier: Modifier = Modifier,
    resolveVisualGuide: (List<String>) -> VisualGuideEntry? = { null },
    onQuoteToChat: ((String) -> Unit)? = null,
    useExternalComposer: Boolean = false
) {
    val analysis = remember(scan.analysisJson) {
        runCatching { DiagnosticJsonCodec.decodeAnalysis(scan.analysisJson) }.getOrNull()
    }

    if (analysis == null) {
        Card(
            modifier = modifier.fillMaxWidth(),
            colors = CardDefaults.cardColors(containerColor = CriticalRedContainer),
            border = BorderStroke(1.dp, CriticalRedBorder)
        ) {
            Text(
                text = "ანალიზის მონაცემების წაკითხვა ვერ მოხერხდა.",
                color = CriticalRedText,
                modifier = Modifier.padding(16.dp)
            )
        }
        return
    }

    val ignoredSet = remember(ignoredCodes) { ignoredCodes.map { it.uppercase() }.toSet() }
    val visibleBenign = remember(analysis.benignInfo, ignoredSet) {
        analysis.benignInfo.filterNot { it.code.uppercase() in ignoredSet }
    }
    val photoPaths = remember(scan.photoPathsJson) { scan.photoPaths() }
    val followUps = remember(scan.followUpsJson) { scan.followUps() }
    val currentStatus = scan.scanStatus()

    var selectedTab by remember(scan.id) { mutableStateOf(DiagnosticTab.ROOT_CAUSE) }
    var internalFollowUpQuestion by remember(scan.id) { mutableStateOf("") }

    val handleQuote: (String) -> Unit = { snippet ->
        if (onQuoteToChat != null) {
            onQuoteToChat(snippet)
        } else {
            val clean = snippet.trim()
            internalFollowUpQuestion = if (internalFollowUpQuestion.isBlank()) {
                "ამის შესახებ ამიხსენი: „$clean“"
            } else {
                "${internalFollowUpQuestion.trim()}\n„$clean“"
            }
        }
    }

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Compact Summary + Driveability + Status Selector Card
        Card(
            modifier = Modifier.fillMaxWidth(),
            colors = CardDefaults.cardColors(containerColor = CardSurface),
            border = BorderStroke(1.dp, BorderSubtle)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = formatGeorgianDateTime(scan.timestamp),
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    Spacer(Modifier.width(8.dp))
                    StatusPill(status = currentStatus)
                }

                DriveabilityBanner(
                    level = analysis.driveability,
                    modifier = Modifier.fillMaxWidth()
                )

                QuoteableSelectionContainer(onQuoteSelectedText = handleQuote) {
                    FormattedMarkdownText(
                        text = analysis.summary,
                        style = MaterialTheme.typography.bodyMedium,
                        color = TextPrimary,
                        modifier = Modifier.fillMaxWidth()
                    )
                }

                if (photoPaths.isNotEmpty()) {
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(photoPaths) { path ->
                            val file = File(path)
                            if (file.exists()) {
                                AsyncImage(
                                    model = file,
                                    contentDescription = "სკანირების ფოტო",
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier
                                        .size(64.dp)
                                        .clip(RoundedCornerShape(10.dp))
                                )
                            }
                        }
                    }
                }

                val diagItemId = "scan_${scan.id}"
                val isSpeakingDiag = speakingItemId == diagItemId
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    SpeakToggleButton(
                        isSpeaking = isSpeakingDiag,
                        isLoading = isSpeakingDiag && isTtsLoading,
                        testTagName = "speak_diagnosis_button",
                        onClick = {
                            if (isSpeakingDiag) {
                                onStopSpeaking()
                            } else {
                                onSpeakText(diagItemId, VoiceService.buildDiagnosisSpeechText(analysis))
                            }
                        }
                    )
                    CopyTextButton(
                        textToCopy = buildFullSummaryCopyText(analysis),
                        testTagName = "copy_summary_button"
                    )
                    AskInChatButton(
                        quoteText = analysis.summary,
                        testTagName = "quote_summary_button",
                        onQuoteToChat = handleQuote
                    )
                }

                HorizontalDivider(color = BorderSubtle)

                LazyRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(ScanStatus.entries) { status ->
                        val selected = status == currentStatus
                        FilterChip(
                            selected = selected,
                            onClick = { onUpdateStatus(status) },
                            label = {
                                Text(
                                    text = status.georgianLabel,
                                    maxLines = 1,
                                    softWrap = false
                                )
                            },
                            modifier = Modifier.testTag("status_chip_${status.storageKey.lowercase()}"),
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = ElectricCyanContainer,
                                selectedLabelColor = ElectricCyan
                            )
                        )
                    }
                }
            }
        }

        // Color-Coded Horizontal Diagnostic Tabs (Eliminates Huge Vertical Scroll)
        DiagnosticTabBar(
            selectedTab = selectedTab,
            dominoCount = analysis.dominoEffects.size,
            benignCount = visibleBenign.size,
            planCount = analysis.actionPlan.size,
            onSelectTab = { selectedTab = it }
        )

        // Render ONLY the selected tab's content card
        when (selectedTab) {
            DiagnosticTab.ROOT_CAUSE -> RootCauseTabCard(
                scanId = scan.id,
                analysis = analysis,
                speakingItemId = speakingItemId,
                isTtsLoading = isTtsLoading,
                resolveVisualGuide = resolveVisualGuide,
                onSpeakText = onSpeakText,
                onStopSpeaking = onStopSpeaking,
                onQuoteToChat = handleQuote
            )

            DiagnosticTab.DOMINO -> DominoTabCard(
                scanId = scan.id,
                analysis = analysis,
                speakingItemId = speakingItemId,
                isTtsLoading = isTtsLoading,
                resolveVisualGuide = resolveVisualGuide,
                onSpeakText = onSpeakText,
                onStopSpeaking = onStopSpeaking,
                onQuoteToChat = handleQuote
            )

            DiagnosticTab.INFO -> BenignTabCard(
                scanId = scan.id,
                visibleBenign = visibleBenign,
                speakingItemId = speakingItemId,
                isTtsLoading = isTtsLoading,
                resolveVisualGuide = resolveVisualGuide,
                onIgnoreCode = onIgnoreCode,
                onSpeakText = onSpeakText,
                onStopSpeaking = onStopSpeaking,
                onQuoteToChat = handleQuote
            )

            DiagnosticTab.PLAN -> ActionPlanTabCard(
                scanId = scan.id,
                analysis = analysis,
                speakingItemId = speakingItemId,
                isTtsLoading = isTtsLoading,
                onSpeakText = onSpeakText,
                onStopSpeaking = onStopSpeaking,
                onQuoteToChat = handleQuote
            )

            DiagnosticTab.COMPARE -> ComparisonTabCard(
                scanId = scan.id,
                analysis = analysis,
                speakingItemId = speakingItemId,
                isTtsLoading = isTtsLoading,
                onSpeakText = onSpeakText,
                onStopSpeaking = onStopSpeaking,
                onQuoteToChat = handleQuote
            )
        }

        // Follow-up Conversation ("მეორე აზრი") — thread always visible; embedded input shown only when no pinned external composer
        SecondOpinionSection(
            detectedCodes = analysis.detectedCodes,
            followUps = followUps,
            isLoading = isAskingFollowUp,
            speakingItemId = speakingItemId,
            isTtsLoading = isTtsLoading,
            useExternalComposer = useExternalComposer,
            questionText = internalFollowUpQuestion,
            onQuestionTextChange = { internalFollowUpQuestion = it },
            onQuoteCodeChip = handleQuote,
            onAsk = { q ->
                onAskFollowUp(q)
                internalFollowUpQuestion = ""
            },
            onSpeakText = onSpeakText,
            onStopSpeaking = onStopSpeaking,
            onVoiceError = onVoiceError
        )
    }
}

@Composable
private fun DiagnosticTabBar(
    selectedTab: DiagnosticTab,
    dominoCount: Int,
    benignCount: Int,
    planCount: Int,
    onSelectTab: (DiagnosticTab) -> Unit
) {
    LazyRow(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("diagnostic_tabs_row"),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        items(DiagnosticTab.entries) { tab ->
            val isSelected = tab == selectedTab
            val (dotColor, activeBg, activeBorder, activeText) = when (tab) {
                DiagnosticTab.ROOT_CAUSE -> TabColors(CriticalRed, CriticalRedContainer, CriticalRed, CriticalRedText)
                DiagnosticTab.DOMINO -> TabColors(WarningAmber, WarningAmberContainer, WarningAmber, WarningAmberText)
                DiagnosticTab.INFO -> TabColors(BenignGreen, BenignGreenContainer, BenignGreen, BenignGreenText)
                DiagnosticTab.PLAN -> TabColors(ElectricCyan, ElectricCyanContainer, ElectricCyan, ElectricCyan)
                DiagnosticTab.COMPARE -> TabColors(ElectricCyan, ElectricCyanContainer, ElectricCyan, ElectricCyan)
            }
            val countSuffix = when (tab) {
                DiagnosticTab.DOMINO -> if (dominoCount > 0) " ($dominoCount)" else ""
                DiagnosticTab.INFO -> if (benignCount > 0) " ($benignCount)" else ""
                DiagnosticTab.PLAN -> if (planCount > 0) " ($planCount)" else ""
                else -> ""
            }

            Surface(
                onClick = { onSelectTab(tab) },
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag(tab.testTagName),
                shape = RoundedCornerShape(14.dp),
                color = if (isSelected) activeBg else CardSurface,
                border = BorderStroke(
                    width = if (isSelected) 1.5.dp else 1.dp,
                    color = if (isSelected) activeBorder else BorderSubtle
                )
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(8.dp)
                            .clip(CircleShape)
                            .background(dotColor)
                    )
                    Icon(
                        imageVector = tab.icon,
                        contentDescription = tab.label,
                        tint = if (isSelected) activeText else TextSecondary,
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        text = "${tab.label}$countSuffix",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                        color = if (isSelected) activeText else TextPrimary,
                        maxLines = 1,
                        softWrap = false
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun RootCauseTabCard(
    scanId: Long,
    analysis: DiagnosticAnalysisResult,
    speakingItemId: String?,
    isTtsLoading: Boolean,
    resolveVisualGuide: (List<String>) -> VisualGuideEntry?,
    onSpeakText: (String, String) -> Unit,
    onStopSpeaking: () -> Unit,
    onQuoteToChat: (String) -> Unit
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("root_cause_card"),
        colors = CardDefaults.cardColors(containerColor = CriticalRedContainer),
        border = BorderStroke(1.5.dp, CriticalRed)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = Icons.Filled.ErrorOutline,
                    contentDescription = "პირველადი მიზეზი",
                    tint = CriticalRed,
                    modifier = Modifier.size(22.dp)
                )
                Text(
                    text = "პირველადი მიზეზი (Root Cause)",
                    style = MaterialTheme.typography.titleMedium,
                    color = CriticalRedText,
                    fontWeight = FontWeight.Bold
                )
            }

            if (analysis.rootCause.primaryCodes.isNotEmpty()) {
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    analysis.rootCause.primaryCodes.forEach { code ->
                        TeslaCodeBadge(
                            code = code,
                            accentColor = CriticalRedText,
                            containerColor = ObsidianBackground.copy(alpha = 0.65f)
                        )
                    }
                }
            }

            QuoteableSelectionContainer(onQuoteSelectedText = onQuoteToChat) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    FormattedMarkdownText(
                        text = analysis.rootCause.title,
                        style = MaterialTheme.typography.titleMedium,
                        color = TextPrimary,
                        codeColor = CriticalRedText,
                        codeBackground = ObsidianBackground.copy(alpha = 0.65f),
                        modifier = Modifier.fillMaxWidth()
                    )

                    FlowRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = ObsidianBackground.copy(alpha = 0.55f)
                        ) {
                            Text(
                                text = "სისტემა: ${analysis.rootCause.affectedSystem}",
                                style = MaterialTheme.typography.labelMedium,
                                color = CriticalRedText,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                            )
                        }
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = ObsidianBackground.copy(alpha = 0.55f)
                        ) {
                            Text(
                                text = "სანდოობა: ${analysis.rootCause.confidence}",
                                style = MaterialTheme.typography.labelMedium,
                                color = TextSecondary,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                            )
                        }
                    }

                    FormattedMarkdownText(
                        text = analysis.rootCause.explanation,
                        style = MaterialTheme.typography.bodyMedium,
                        color = TextPrimary,
                        codeColor = CriticalRedText,
                        codeBackground = ObsidianBackground.copy(alpha = 0.65f),
                        modifier = Modifier.fillMaxWidth()
                    )

                    if (analysis.rootCause.crossCorrelationReason.isNotBlank()) {
                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(10.dp),
                            color = ObsidianBackground.copy(alpha = 0.55f),
                            border = BorderStroke(1.dp, CriticalRedBorder)
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Text(
                                    text = "ჯვარედინი კავშირი:",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = CriticalRedText
                                )
                                FormattedMarkdownText(
                                    text = analysis.rootCause.crossCorrelationReason,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = TextPrimary,
                                    codeColor = CriticalRedText,
                                    codeBackground = ObsidianBackground.copy(alpha = 0.65f),
                                    modifier = Modifier.fillMaxWidth()
                                )
                            }
                        }
                    }
                }
            }

            val rootCauseItemId = "scan_${scanId}_root"
            val isSpeakingRoot = speakingItemId == rootCauseItemId
            val rootCauseText = remember(analysis) { buildRootCauseCopyText(analysis) }
            val rootVisualGuide = remember(analysis.rootCause.primaryCodes, analysis.detectedCodes, resolveVisualGuide) {
                resolveVisualGuide(analysis.rootCause.primaryCodes.ifEmpty { analysis.detectedCodes })
            }
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                rootVisualGuide?.let { guide ->
                    ServiceGuideButton(
                        guide = guide,
                        testTagName = "service_guide_root_cause_button"
                    )
                }
                AskInChatButton(
                    quoteText = "${analysis.rootCause.primaryCodes.joinToString(", ")} — ${analysis.rootCause.title}",
                    testTagName = "quote_root_cause_button",
                    onQuoteToChat = onQuoteToChat
                )
                SpeakToggleButton(
                    isSpeaking = isSpeakingRoot,
                    isLoading = isSpeakingRoot && isTtsLoading,
                    testTagName = "speak_root_cause_button",
                    onClick = {
                        if (isSpeakingRoot) onStopSpeaking() else onSpeakText(rootCauseItemId, rootCauseText)
                    }
                )
                CopyTextButton(
                    textToCopy = rootCauseText,
                    testTagName = "copy_root_cause_button"
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun DominoTabCard(
    scanId: Long,
    analysis: DiagnosticAnalysisResult,
    speakingItemId: String?,
    isTtsLoading: Boolean,
    resolveVisualGuide: (List<String>) -> VisualGuideEntry?,
    onSpeakText: (String, String) -> Unit,
    onStopSpeaking: () -> Unit,
    onQuoteToChat: (String) -> Unit
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("domino_effects_card"),
        colors = CardDefaults.cardColors(containerColor = WarningAmberContainer),
        border = BorderStroke(1.5.dp, WarningAmber)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = Icons.Filled.Link,
                    contentDescription = "თანმდევი შეცდომები",
                    tint = WarningAmber,
                    modifier = Modifier.size(22.dp)
                )
                Text(
                    text = "თანმდევი შეცდომები (Domino Effect)",
                    style = MaterialTheme.typography.titleMedium,
                    color = WarningAmberText,
                    fontWeight = FontWeight.Bold
                )
            }

            if (analysis.dominoEffects.isEmpty()) {
                Text(
                    text = "დამატებითი თანმდევი კოდები არ გამოვლინდა.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = TextSecondary
                )
            } else {
                analysis.dominoEffects.forEach { item ->
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(10.dp),
                        color = ObsidianBackground.copy(alpha = 0.55f),
                        border = BorderStroke(1.dp, WarningAmberBorder)
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            TeslaCodeBadge(
                                code = item.code,
                                accentColor = WarningAmberText,
                                containerColor = WarningAmberContainer,
                                modifier = Modifier.wrapContentWidth()
                            )
                            QuoteableSelectionContainer(onQuoteSelectedText = onQuoteToChat) {
                                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    FormattedMarkdownText(
                                        text = item.title,
                                        style = MaterialTheme.typography.titleSmall,
                                        color = TextPrimary,
                                        codeColor = WarningAmberText,
                                        codeBackground = WarningAmberContainer,
                                        modifier = Modifier.fillMaxWidth()
                                    )
                                    FormattedMarkdownText(
                                        text = item.linkedExplanation,
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = TextSecondary,
                                        codeColor = WarningAmberText,
                                        codeBackground = WarningAmberContainer,
                                        modifier = Modifier.fillMaxWidth()
                                    )
                                }
                            }
                            val itemGuide = remember(item.code, resolveVisualGuide) {
                                resolveVisualGuide(listOf(item.code))
                            }
                            FlowRow(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                itemGuide?.let { guide ->
                                    ServiceGuideButton(
                                        guide = guide,
                                        testTagName = "service_guide_domino_${item.code}"
                                    )
                                }
                                AskInChatButton(
                                    quoteText = "${item.code} — ${item.title}",
                                    testTagName = "quote_domino_${item.code}",
                                    onQuoteToChat = onQuoteToChat
                                )
                            }
                        }
                    }
                }

                val dominoItemId = "scan_${scanId}_domino"
                val isSpeakingDomino = speakingItemId == dominoItemId
                val dominoText = remember(analysis) { buildDominoCopyText(analysis) }
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    SpeakToggleButton(
                        isSpeaking = isSpeakingDomino,
                        isLoading = isSpeakingDomino && isTtsLoading,
                        testTagName = "speak_domino_button",
                        onClick = {
                            if (isSpeakingDomino) onStopSpeaking() else onSpeakText(dominoItemId, dominoText)
                        }
                    )
                    CopyTextButton(
                        textToCopy = dominoText,
                        testTagName = "copy_domino_button"
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun BenignTabCard(
    scanId: Long,
    visibleBenign: List<BenignInfoItem>,
    speakingItemId: String?,
    isTtsLoading: Boolean,
    resolveVisualGuide: (List<String>) -> VisualGuideEntry?,
    onIgnoreCode: (String) -> Unit,
    onSpeakText: (String, String) -> Unit,
    onStopSpeaking: () -> Unit,
    onQuoteToChat: (String) -> Unit
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("benign_info_card"),
        colors = CardDefaults.cardColors(containerColor = BenignGreenContainer),
        border = BorderStroke(1.5.dp, BenignGreen)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = Icons.Filled.Info,
                    contentDescription = "უვნებელი საინფორმაციო",
                    tint = BenignGreen,
                    modifier = Modifier.size(22.dp)
                )
                Text(
                    text = "უვნებელი / საინფორმაციო",
                    style = MaterialTheme.typography.titleMedium,
                    color = BenignGreenText,
                    fontWeight = FontWeight.Bold
                )
            }

            if (visibleBenign.isEmpty()) {
                Text(
                    text = "უვნებელი საინფორმაციო კოდები არ არის ან უკვე იგნორირებულია.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = TextSecondary
                )
            } else {
                visibleBenign.forEach { item ->
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(10.dp),
                        color = ObsidianBackground.copy(alpha = 0.55f),
                        border = BorderStroke(1.dp, BenignGreenBorder)
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            TeslaCodeBadge(
                                code = item.code,
                                accentColor = BenignGreenText,
                                containerColor = BenignGreenContainer,
                                modifier = Modifier.wrapContentWidth()
                            )
                            QuoteableSelectionContainer(onQuoteSelectedText = onQuoteToChat) {
                                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    FormattedMarkdownText(
                                        text = item.title,
                                        style = MaterialTheme.typography.titleSmall,
                                        color = TextPrimary,
                                        codeColor = BenignGreenText,
                                        codeBackground = BenignGreenContainer,
                                        modifier = Modifier.fillMaxWidth()
                                    )
                                    FormattedMarkdownText(
                                        text = item.explanation,
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = TextSecondary,
                                        codeColor = BenignGreenText,
                                        codeBackground = BenignGreenContainer,
                                        modifier = Modifier.fillMaxWidth()
                                    )
                                }
                            }
                            val benignGuide = remember(item.code, resolveVisualGuide) {
                                resolveVisualGuide(listOf(item.code))
                            }
                            FlowRow(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                benignGuide?.let { guide ->
                                    ServiceGuideButton(
                                        guide = guide,
                                        testTagName = "service_guide_benign_${item.code}"
                                    )
                                }
                                AskInChatButton(
                                    quoteText = "${item.code} — ${item.title}",
                                    testTagName = "quote_benign_${item.code}",
                                    onQuoteToChat = onQuoteToChat
                                )
                                OutlinedButton(
                                    onClick = { onIgnoreCode(item.code) },
                                    border = BorderStroke(1.dp, BenignGreenBorder),
                                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                                    modifier = Modifier.testTag("ignore_code_${item.code}")
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.VisibilityOff,
                                        contentDescription = "იგნორი",
                                        tint = BenignGreenText,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Spacer(Modifier.width(6.dp))
                                    Text(
                                        text = "იგნორი",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = BenignGreenText,
                                        maxLines = 1,
                                        softWrap = false
                                    )
                                }
                            }
                        }
                    }
                }

                val benignItemId = "scan_${scanId}_benign"
                val isSpeakingBenign = speakingItemId == benignItemId
                val benignText = remember(visibleBenign) { buildBenignCopyText(visibleBenign) }
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    SpeakToggleButton(
                        isSpeaking = isSpeakingBenign,
                        isLoading = isSpeakingBenign && isTtsLoading,
                        testTagName = "speak_benign_button",
                        onClick = {
                            if (isSpeakingBenign) onStopSpeaking() else onSpeakText(benignItemId, benignText)
                        }
                    )
                    CopyTextButton(
                        textToCopy = benignText,
                        testTagName = "copy_benign_button"
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ActionPlanTabCard(
    scanId: Long,
    analysis: DiagnosticAnalysisResult,
    speakingItemId: String?,
    isTtsLoading: Boolean,
    onSpeakText: (String, String) -> Unit,
    onStopSpeaking: () -> Unit,
    onQuoteToChat: (String) -> Unit
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("action_plan_card"),
        colors = CardDefaults.cardColors(containerColor = CardSurface),
        border = BorderStroke(1.dp, ElectricCyan.copy(alpha = 0.45f))
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = Icons.Filled.Build,
                    contentDescription = "მოქმედების გეგმა",
                    tint = ElectricCyan,
                    modifier = Modifier.size(22.dp)
                )
                Text(
                    text = "მოქმედების გეგმა",
                    style = MaterialTheme.typography.titleMedium,
                    color = ElectricCyan,
                    fontWeight = FontWeight.Bold
                )
            }

            QuoteableSelectionContainer(onQuoteSelectedText = onQuoteToChat) {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    analysis.actionPlan.sortedBy { it.stepNumber }.forEach { step ->
                        val (priorityBg, priorityColor) = when {
                            step.priority.contains("სასწრაფო") -> CriticalRedContainer to CriticalRedText
                            step.priority.contains("მაღალი") -> WarningAmberContainer to WarningAmberText
                            else -> ElectricCyanContainer to ElectricCyan
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            verticalAlignment = Alignment.Top
                        ) {
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = ElectricCyanContainer,
                                modifier = Modifier.size(30.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Text(
                                        text = step.stepNumber.toString(),
                                        style = MaterialTheme.typography.labelLarge,
                                        color = ElectricCyan
                                    )
                                }
                            }
                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                if (step.priority.isNotBlank()) {
                                    Surface(
                                        shape = RoundedCornerShape(6.dp),
                                        color = priorityBg,
                                        modifier = Modifier.wrapContentWidth()
                                    ) {
                                        Text(
                                            text = step.priority,
                                            style = MaterialTheme.typography.labelSmall,
                                            fontWeight = FontWeight.SemiBold,
                                            color = priorityColor,
                                            maxLines = 1,
                                            softWrap = false,
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                                        )
                                    }
                                }
                                FormattedMarkdownText(
                                    text = step.title,
                                    style = MaterialTheme.typography.titleSmall,
                                    color = TextPrimary,
                                    modifier = Modifier.fillMaxWidth()
                                )
                                FormattedMarkdownText(
                                    text = step.detail,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = TextSecondary,
                                    modifier = Modifier.fillMaxWidth()
                                )
                            }
                        }
                    }
                }
            }

            if (analysis.actionPlan.isNotEmpty()) {
                val actionPlanItemId = "scan_${scanId}_plan"
                val isSpeakingPlan = speakingItemId == actionPlanItemId
                val actionPlanText = remember(analysis) { buildActionPlanCopyText(analysis) }
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    AskInChatButton(
                        quoteText = analysis.actionPlan.first().title,
                        testTagName = "quote_action_plan_button",
                        onQuoteToChat = onQuoteToChat
                    )
                    SpeakToggleButton(
                        isSpeaking = isSpeakingPlan,
                        isLoading = isSpeakingPlan && isTtsLoading,
                        testTagName = "speak_action_plan_button",
                        onClick = {
                            if (isSpeakingPlan) onStopSpeaking() else onSpeakText(actionPlanItemId, actionPlanText)
                        }
                    )
                    CopyTextButton(
                        textToCopy = actionPlanText,
                        testTagName = "copy_action_plan_button"
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ComparisonTabCard(
    scanId: Long,
    analysis: DiagnosticAnalysisResult,
    speakingItemId: String?,
    isTtsLoading: Boolean,
    onSpeakText: (String, String) -> Unit,
    onStopSpeaking: () -> Unit,
    onQuoteToChat: (String) -> Unit
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("previous_comparison_card"),
        colors = CardDefaults.cardColors(containerColor = CardSurface),
        border = BorderStroke(1.dp, BorderSubtle)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.CompareArrows,
                    contentDescription = "შედარება წინა სკანირებასთან",
                    tint = ElectricCyan,
                    modifier = Modifier.size(22.dp)
                )
                Text(
                    text = "შედარება წინა სკანირებასთან",
                    style = MaterialTheme.typography.titleMedium,
                    color = TextPrimary,
                    fontWeight = FontWeight.Bold
                )
            }

            if (!analysis.previousComparison.hasPreviousScan) {
                Text(
                    text = "ეს ამ ავტომობილის საწყისი სკანირებაა. მომდევნო სკანირებაზე ავტომატურად შედარდება რომელი კოდი გაქრა, დარჩა ან ახალი გაჩნდა.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = TextSecondary
                )
            } else {
                QuoteableSelectionContainer(onQuoteSelectedText = onQuoteToChat) {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        if (analysis.previousComparison.summary.isNotBlank()) {
                            FormattedMarkdownText(
                                text = analysis.previousComparison.summary,
                                style = MaterialTheme.typography.bodyMedium,
                                color = TextPrimary,
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                        ComparisonRow(
                            label = "გაქრა",
                            codes = analysis.previousComparison.resolvedCodes,
                            accent = BenignGreenText,
                            container = BenignGreenContainer
                        )
                        ComparisonRow(
                            label = "დარჩა",
                            codes = analysis.previousComparison.persistingCodes,
                            accent = WarningAmberText,
                            container = WarningAmberContainer
                        )
                        ComparisonRow(
                            label = "ახალი გაჩნდა",
                            codes = analysis.previousComparison.newCodes,
                            accent = CriticalRedText,
                            container = CriticalRedContainer
                        )
                    }
                }
                val comparisonItemId = "scan_${scanId}_comparison"
                val isSpeakingComparison = speakingItemId == comparisonItemId
                val comparisonText = remember(analysis) { buildComparisonCopyText(analysis) }
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    SpeakToggleButton(
                        isSpeaking = isSpeakingComparison,
                        isLoading = isSpeakingComparison && isTtsLoading,
                        testTagName = "speak_comparison_button",
                        onClick = {
                            if (isSpeakingComparison) onStopSpeaking() else onSpeakText(comparisonItemId, comparisonText)
                        }
                    )
                    CopyTextButton(
                        textToCopy = comparisonText,
                        testTagName = "copy_comparison_button"
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ComparisonRow(
    label: String,
    codes: List<String>,
    accent: Color,
    container: Color
) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(
            text = "$label (${codes.size})",
            style = MaterialTheme.typography.labelMedium,
            color = accent
        )
        if (codes.isEmpty()) {
            Text(
                text = "—",
                style = MaterialTheme.typography.bodySmall,
                color = TextSecondary
            )
        } else {
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                codes.forEach { code ->
                    TeslaCodeBadge(code = code, accentColor = accent, containerColor = container)
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SecondOpinionSection(
    detectedCodes: List<String>,
    followUps: List<FollowUpEntry>,
    isLoading: Boolean,
    speakingItemId: String?,
    isTtsLoading: Boolean,
    useExternalComposer: Boolean,
    questionText: String,
    onQuestionTextChange: (String) -> Unit,
    onQuoteCodeChip: (String) -> Unit,
    onAsk: (String) -> Unit,
    onSpeakText: (String, String) -> Unit,
    onStopSpeaking: () -> Unit,
    onVoiceError: (String) -> Unit
) {
    if (useExternalComposer && followUps.isEmpty() && detectedCodes.isEmpty()) return

    val focusManager = LocalFocusManager.current
    val keyboardController = LocalSoftwareKeyboardController.current
    var dictationState by remember { mutableStateOf(VoiceDictationState()) }
    var lockedAfterDictation by remember { mutableStateOf(false) }
    androidx.compose.runtime.LaunchedEffect(questionText) {
        if (questionText.isBlank()) {
            lockedAfterDictation = false
        }
    }
    val isReadOnly = dictationState.isActive || lockedAfterDictation

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("second_opinion_card"),
        colors = CardDefaults.cardColors(containerColor = CardSurface),
        border = BorderStroke(1.dp, ElectricCyan.copy(alpha = 0.4f))
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = Icons.Filled.Forum,
                    contentDescription = "მეორე აზრი",
                    tint = ElectricCyan,
                    modifier = Modifier.size(20.dp)
                )
                Text(
                    text = "მეორე აზრი (AI ჩათი)",
                    style = MaterialTheme.typography.titleSmall,
                    color = TextPrimary,
                    fontWeight = FontWeight.Bold
                )
            }

            if (detectedCodes.isNotEmpty()) {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(detectedCodes.take(6)) { code ->
                        FilterChip(
                            selected = false,
                            onClick = {
                                if (useExternalComposer) {
                                    onQuoteCodeChip("რას ნიშნავს ზუსტად $code და როგორ შევამოწმო?")
                                } else {
                                    lockedAfterDictation = false
                                    onQuestionTextChange("რას ნიშნავს ზუსტად $code და როგორ შევამოწმო სახლის პირობებში?")
                                }
                            },
                            label = {
                                Text(
                                    text = code,
                                    style = MaterialTheme.typography.labelSmall,
                                    maxLines = 1,
                                    softWrap = false
                                )
                            }
                        )
                    }
                }
            }

            followUps.forEach { entry ->
                val itemId = "followup_${entry.id}"
                val isSpeakingThis = speakingItemId == itemId
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp),
                    color = ElevatedSurface,
                    border = BorderStroke(1.dp, BorderSubtle)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = "კითხვა: ${entry.question}",
                            style = MaterialTheme.typography.labelLarge,
                            color = ElectricCyan,
                            modifier = Modifier.fillMaxWidth()
                        )
                        QuoteableSelectionContainer(onQuoteSelectedText = onQuoteCodeChip) {
                            FormattedMarkdownText(
                                text = entry.answer,
                                style = MaterialTheme.typography.bodyMedium,
                                color = TextPrimary,
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                        FlowRow(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            SpeakToggleButton(
                                isSpeaking = isSpeakingThis,
                                isLoading = isSpeakingThis && isTtsLoading,
                                testTagName = "speak_followup_${entry.id}",
                                onClick = {
                                    if (isSpeakingThis) onStopSpeaking() else onSpeakText(itemId, entry.answer)
                                }
                            )
                            CopyTextButton(
                                textToCopy = entry.answer,
                                testTagName = "copy_followup_${entry.id}"
                            )
                        }
                    }
                }
            }

            if (!useExternalComposer) {
                AnimatedVisibility(visible = dictationState.isActive) {
                    DictationStatusBanner(state = dictationState)
                }

                AnimatedVisibility(visible = lockedAfterDictation && !dictationState.isActive && questionText.isNotBlank()) {
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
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
                            TextButton(onClick = { lockedAfterDictation = false }) {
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

                // Clean borderless input surface — ZERO overlapping floating label bug!
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(16.dp),
                    color = ElevatedSurface,
                    border = BorderStroke(
                        1.dp,
                        if (dictationState.isListening) CriticalRed else BorderSubtle
                    )
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 8.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.Bottom
                    ) {
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp, max = 120.dp)
                                .padding(horizontal = 6.dp, vertical = 12.dp),
                            contentAlignment = Alignment.CenterStart
                        ) {
                            if (questionText.isEmpty()) {
                                Text(
                                    text = "დასვი დამატებითი კითხვა...",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = TextSecondary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            BasicTextField(
                                value = questionText,
                                onValueChange = { if (!isReadOnly) onQuestionTextChange(it) },
                                readOnly = isReadOnly,
                                textStyle = MaterialTheme.typography.bodyMedium.copy(color = TextPrimary),
                                cursorBrush = SolidColor(ElectricCyan),
                                maxLines = 4,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("second_opinion_input")
                            )
                        }
                        VoiceDictationButton(
                            onTranscribedText = { spoken ->
                                val next = if (questionText.isBlank()) spoken else "${questionText.trim()} $spoken"
                                onQuestionTextChange(next)
                                lockedAfterDictation = true
                                focusManager.clearFocus()
                                keyboardController?.hide()
                            },
                            onError = onVoiceError,
                            testTagName = "second_opinion_mic_button",
                            contentDescriptionText = "კითხვის ხმოვანი ჩაწერა",
                            onStateChanged = { dictationState = it }
                        )
                    }
                }

                Button(
                    onClick = {
                        val trimmed = questionText.trim()
                        if (trimmed.isNotEmpty()) {
                            lockedAfterDictation = false
                            dictationState = VoiceDictationState()
                            focusManager.clearFocus()
                            keyboardController?.hide()
                            onAsk(trimmed)
                        }
                    },
                    enabled = !isLoading && !dictationState.isListening && questionText.isNotBlank(),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("second_opinion_send_button"),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = ElectricCyan,
                        contentColor = ObsidianBackground
                    )
                ) {
                    if (isLoading) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(18.dp),
                            strokeWidth = 2.dp,
                            color = ObsidianBackground
                        )
                        Spacer(Modifier.width(8.dp))
                        Text("AI პასუხს ამზადებს...", maxLines = 1, softWrap = false)
                    } else {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.Send,
                            contentDescription = "გაგზავნა",
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.width(8.dp))
                        Text("კითხვის გაგზავნა", maxLines = 1, softWrap = false)
                    }
                }
            }
        }
    }
}

private data class TabColors(
    val dot: Color,
    val bg: Color,
    val border: Color,
    val text: Color
)
