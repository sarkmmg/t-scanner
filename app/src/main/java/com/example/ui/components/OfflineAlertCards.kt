package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.Hub
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.OfflineBolt
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.local.DiagnosticPatternEntry
import com.example.data.local.OfflineCodeMatch
import com.example.data.local.OfflineLookupBundle
import com.example.data.local.TeslaAlertSeverity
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
import com.example.ui.theme.MonoFontFamily
import com.example.ui.theme.ObsidianBackground
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.WarningAmber
import com.example.ui.theme.WarningAmberBorder
import com.example.ui.theme.WarningAmberContainer
import com.example.ui.theme.WarningAmberText

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun OfflineKnowledgeResultsSection(
    bundle: OfflineLookupBundle,
    speakingItemId: String?,
    isTtsLoading: Boolean,
    onSpeakText: (String, String) -> Unit,
    onStopSpeaking: () -> Unit,
    modifier: Modifier = Modifier,
    onQuoteToChat: ((String) -> Unit)? = null
) {
    if (bundle.isEmpty) return

    Column(
        modifier = modifier
            .fillMaxWidth()
            .testTag("offline_knowledge_section"),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Section Header
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(14.dp),
            color = ElevatedSurface,
            border = BorderStroke(1.dp, ElectricCyan.copy(alpha = 0.45f))
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Filled.OfflineBolt,
                        contentDescription = "ოფლაინ ცოდნის ბაზა",
                        tint = ElectricCyan,
                        modifier = Modifier.size(20.dp)
                    )
                    Text(
                        text = "ოფლაინ ბაზის მყისიერი პასუხი (${bundle.matches.size})",
                        style = MaterialTheme.typography.titleSmall,
                        color = ElectricCyan,
                        fontWeight = FontWeight.Bold
                    )
                }

                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = ElectricCyanContainer
                    ) {
                        Text(
                            text = "ოფლაინ • ${bundle.totalCodesInDb} კოდი",
                            style = MaterialTheme.typography.labelSmall,
                            color = ElectricCyan,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                        )
                    }
                    if (!bundle.platformLabelKa.isNullOrBlank()) {
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = ObsidianBackground.copy(alpha = 0.7f)
                        ) {
                            Text(
                                text = "${bundle.platformLabelKa} • ${bundle.voltageArchitecture}",
                                style = MaterialTheme.typography.labelSmall,
                                color = TextSecondary,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                            )
                        }
                    }
                }
            }
        }

        // Matching Cross-Correlation Diagnostic Patterns
        bundle.matchedPatterns.forEach { pattern ->
            OfflinePatternCard(
                pattern = pattern,
                speakingItemId = speakingItemId,
                isTtsLoading = isTtsLoading,
                onSpeakText = onSpeakText,
                onStopSpeaking = onStopSpeaking,
                onQuoteToChat = onQuoteToChat
            )
        }

        // Instant Offline Code Cards
        bundle.matches.forEach { match ->
            OfflineCodeMatchCard(
                match = match,
                platformLabelKa = bundle.platformLabelKa,
                speakingItemId = speakingItemId,
                isTtsLoading = isTtsLoading,
                onSpeakText = onSpeakText,
                onStopSpeaking = onStopSpeaking,
                onQuoteToChat = onQuoteToChat
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun OfflinePatternCard(
    pattern: DiagnosticPatternEntry,
    speakingItemId: String?,
    isTtsLoading: Boolean,
    onSpeakText: (String, String) -> Unit,
    onStopSpeaking: () -> Unit,
    onQuoteToChat: ((String) -> Unit)? = null
) {
    val itemId = "offline_pattern_${pattern.patternId}"
    val isSpeaking = speakingItemId == itemId
    val fullText = remember(pattern) {
        buildString {
            appendLine(pattern.titleKa)
            appendLine(pattern.analysisKa)
            if (pattern.recommendedStepsKa.isNotEmpty()) {
                appendLine("რეკომენდებული ნაბიჯები:")
                pattern.recommendedStepsKa.forEach { appendLine(it) }
            }
        }.trim()
    }

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("offline_pattern_card_${pattern.patternId}"),
        colors = CardDefaults.cardColors(containerColor = CardSurface),
        border = BorderStroke(1.5.dp, ElectricCyan)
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
                    imageVector = Icons.Filled.Hub,
                    contentDescription = "ჯვარედინი დიაგნოსტიკური პატერნი",
                    tint = ElectricCyan,
                    modifier = Modifier.size(20.dp)
                )
                Text(
                    text = "დადასტურებული ჯვარედინი პატერნი",
                    style = MaterialTheme.typography.labelLarge,
                    color = ElectricCyan,
                    fontWeight = FontWeight.Bold
                )
            }

            Text(
                text = pattern.titleKa,
                style = MaterialTheme.typography.titleMedium,
                color = TextPrimary,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.fillMaxWidth()
            )

            if (pattern.relatedCodes.isNotEmpty()) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    pattern.relatedCodes.forEach { code ->
                        TeslaCodeBadge(
                            code = code,
                            accentColor = ElectricCyan,
                            containerColor = ElectricCyanContainer
                        )
                    }
                }
            }

            Text(
                text = pattern.analysisKa,
                style = MaterialTheme.typography.bodyMedium,
                color = TextPrimary,
                modifier = Modifier.fillMaxWidth()
            )

            if (pattern.recommendedStepsKa.isNotEmpty()) {
                HorizontalDivider(color = BorderSubtle)
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = "რეკომენდებული ნაბიჯები:",
                        style = MaterialTheme.typography.labelLarge,
                        color = ElectricCyan
                    )
                    pattern.recommendedStepsKa.forEach { step ->
                        Text(
                            text = step,
                            style = MaterialTheme.typography.bodyMedium,
                            color = TextSecondary,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
            }

            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                if (onQuoteToChat != null) {
                    AskInChatButton(
                        quoteText = "${pattern.titleKa}: ${pattern.analysisKa}",
                        testTagName = "quote_offline_pattern_${pattern.patternId}",
                        onQuoteToChat = onQuoteToChat
                    )
                }
                SpeakToggleButton(
                    isSpeaking = isSpeaking,
                    isLoading = isSpeaking && isTtsLoading,
                    testTagName = "speak_offline_pattern_${pattern.patternId}",
                    onClick = {
                        if (isSpeaking) onStopSpeaking() else onSpeakText(itemId, fullText)
                    }
                )
                CopyTextButton(
                    textToCopy = fullText,
                    testTagName = "copy_offline_pattern_${pattern.patternId}"
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun OfflineCodeMatchCard(
    match: OfflineCodeMatch,
    platformLabelKa: String?,
    speakingItemId: String?,
    isTtsLoading: Boolean,
    onSpeakText: (String, String) -> Unit,
    onStopSpeaking: () -> Unit,
    onQuoteToChat: ((String) -> Unit)? = null
) {
    val entry = match.entry
    val (containerColor, borderColor, accentColor, accentTextColor, severityIcon) = when (match.effectiveSeverity) {
        TeslaAlertSeverity.STOP_IMMEDIATELY,
        TeslaAlertSeverity.CRITICAL -> Quintuple(
            CriticalRedContainer,
            CriticalRedBorder,
            CriticalRed,
            CriticalRedText,
            Icons.Filled.ErrorOutline
        )
        TeslaAlertSeverity.WARNING -> Quintuple(
            WarningAmberContainer,
            WarningAmberBorder,
            WarningAmber,
            WarningAmberText,
            Icons.Filled.WarningAmber
        )
        TeslaAlertSeverity.INFO -> Quintuple(
            BenignGreenContainer,
            BenignGreenBorder,
            BenignGreen,
            BenignGreenText,
            Icons.Filled.Info
        )
    }

    val itemId = "offline_code_${entry.code}"
    val isSpeaking = speakingItemId == itemId
    val copyAndSpeechText = remember(match) {
        buildString {
            appendLine("${entry.fullId ?: entry.code} — ${match.effectiveTitleKa}")
            match.ecuInfo?.nameKa?.takeIf { it.isNotBlank() }?.let {
                appendLine("ბლოკი (ECU): ${entry.ecu} — $it")
            }
            if (entry.descriptionKa.isNotBlank()) {
                appendLine(entry.descriptionKa)
            }
            if (!entry.potentialImpactKa.isNullOrBlank()) {
                appendLine("გავლენა: ${entry.potentialImpactKa}")
            }
            if (entry.fixStepsKa.isNotBlank()) {
                appendLine("გამოსწორება: ${entry.fixStepsKa}")
            }
        }.trim()
    }

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("offline_code_card_${entry.code}"),
        colors = CardDefaults.cardColors(containerColor = containerColor),
        border = BorderStroke(1.2.dp, borderColor)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            // Badges Row (Code + Severity + ECU + Platform Match)
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                TeslaCodeBadge(
                    code = entry.fullId?.takeIf { it.isNotBlank() } ?: entry.code,
                    accentColor = accentTextColor,
                    containerColor = ObsidianBackground.copy(alpha = 0.7f)
                )

                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = ObsidianBackground.copy(alpha = 0.65f),
                    border = BorderStroke(1.dp, borderColor)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(
                            imageVector = severityIcon,
                            contentDescription = match.effectiveSeverity.georgianLabel,
                            tint = accentColor,
                            modifier = Modifier.size(14.dp)
                        )
                        Text(
                            text = match.effectiveSeverity.georgianLabel,
                            style = MaterialTheme.typography.labelSmall,
                            color = accentTextColor,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }

                if (match.ecuInfo != null && match.ecuInfo.nameKa.isNotBlank()) {
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = ObsidianBackground.copy(alpha = 0.55f)
                    ) {
                        Text(
                            text = "${entry.ecu}: ${match.ecuInfo.nameKa}",
                            style = MaterialTheme.typography.labelSmall,
                            color = TextPrimary,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                        )
                    }
                } else if (entry.source.isNotBlank()) {
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = ObsidianBackground.copy(alpha = 0.55f)
                    ) {
                        Text(
                            text = entry.source,
                            style = MaterialTheme.typography.labelSmall,
                            color = TextPrimary,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                        )
                    }
                }

                if (match.matchedPlatformKey != null && !platformLabelKa.isNullOrBlank()) {
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = ElectricCyanContainer
                    ) {
                        Text(
                            text = "მოდელი: $platformLabelKa",
                            style = MaterialTheme.typography.labelSmall,
                            color = ElectricCyan,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                        )
                    }
                }
            }

            // Full-width Georgian Title
            Text(
                text = match.effectiveTitleKa,
                style = MaterialTheme.typography.titleMedium,
                color = TextPrimary,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.fillMaxWidth()
            )

            // Georgian Description
            if (entry.descriptionKa.isNotBlank()) {
                Text(
                    text = entry.descriptionKa,
                    style = MaterialTheme.typography.bodyMedium,
                    color = TextPrimary,
                    modifier = Modifier.fillMaxWidth()
                )
            }

            // Potential Impact (if provided)
            if (!entry.potentialImpactKa.isNullOrBlank()) {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(10.dp),
                    color = ObsidianBackground.copy(alpha = 0.5f),
                    border = BorderStroke(1.dp, borderColor)
                ) {
                    Column(
                        modifier = Modifier.padding(10.dp),
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        Text(
                            text = "შესაძლო გავლენა:",
                            style = MaterialTheme.typography.labelMedium,
                            color = accentTextColor
                        )
                        Text(
                            text = entry.potentialImpactKa,
                            style = MaterialTheme.typography.bodySmall,
                            color = TextPrimary
                        )
                    }
                }
            }

            // Model-specific note if variant matched active vehicle
            match.matchedVariant?.touchscreenMessage?.takeIf {
                it.isNotBlank() && !it.equals(entry.touchscreenMessage, ignoreCase = true)
            }?.let { variantMsg ->
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(10.dp),
                    color = ElectricCyanContainer.copy(alpha = 0.6f)
                ) {
                    Text(
                        text = "ამ მოდელის ეკრანის შეტყობინება: $variantMsg",
                        style = MaterialTheme.typography.bodySmall,
                        color = ElectricCyan,
                        modifier = Modifier.padding(10.dp)
                    )
                }
            }

            // Fix Steps
            if (entry.fixStepsKa.isNotBlank()) {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(10.dp),
                    color = ObsidianBackground.copy(alpha = 0.55f),
                    border = BorderStroke(1.dp, BorderSubtle)
                ) {
                    Column(
                        modifier = Modifier.padding(10.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Build,
                                contentDescription = "გამოსწორების ნაბიჯები",
                                tint = ElectricCyan,
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = "გამოსწორების ნაბიჯები",
                                style = MaterialTheme.typography.labelLarge,
                                color = ElectricCyan
                            )
                        }
                        Text(
                            text = entry.fixStepsKa,
                            style = MaterialTheme.typography.bodyMedium,
                            color = TextPrimary,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
            }

            // Service Mode Signals to Check
            if (entry.signalsToCheck.isNotEmpty()) {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        text = "შესამოწმებელი სიგნალები (Service Mode):",
                        style = MaterialTheme.typography.labelSmall,
                        color = TextSecondary
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        entry.signalsToCheck.forEach { signal ->
                            Surface(
                                shape = RoundedCornerShape(6.dp),
                                color = ObsidianBackground.copy(alpha = 0.7f),
                                border = BorderStroke(1.dp, BorderSubtle)
                            ) {
                                Text(
                                    text = signal,
                                    style = MaterialTheme.typography.labelSmall,
                                    fontFamily = MonoFontFamily,
                                    color = ElectricCyan,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                )
                            }
                        }
                    }
                }
            }

            // Action Buttons: Service Guide + Ask in Chat + Listen + Copy
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                match.visualGuide?.let { guide ->
                    ServiceGuideButton(
                        guide = guide,
                        testTagName = "offline_service_guide_${entry.code}"
                    )
                }
                if (onQuoteToChat != null) {
                    AskInChatButton(
                        quoteText = "${entry.fullId ?: entry.code} — ${match.effectiveTitleKa}",
                        testTagName = "quote_offline_code_${entry.code}",
                        onQuoteToChat = onQuoteToChat
                    )
                }
                SpeakToggleButton(
                    isSpeaking = isSpeaking,
                    isLoading = isSpeaking && isTtsLoading,
                    testTagName = "speak_offline_code_${entry.code}",
                    onClick = {
                        if (isSpeaking) onStopSpeaking() else onSpeakText(itemId, copyAndSpeechText)
                    }
                )
                CopyTextButton(
                    textToCopy = copyAndSpeechText,
                    testTagName = "copy_offline_code_${entry.code}"
                )
            }
        }
    }
}

private data class Quintuple<A, B, C, D, E>(
    val first: A,
    val second: B,
    val third: C,
    val fourth: D,
    val fifth: E
)
