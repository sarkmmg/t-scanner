package com.example.ui.components

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Forum
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.StopCircle
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalTextToolbar
import androidx.compose.ui.platform.TextToolbar
import androidx.compose.ui.platform.TextToolbarStatus
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.data.local.TeslaAlertsKnowledgeBase
import com.example.data.local.VisualGuideEntry
import com.example.data.model.DiagnosticAnalysisResult
import com.example.ui.theme.BenignGreenBorder
import com.example.ui.theme.BenignGreenText
import com.example.ui.theme.BorderSubtle
import com.example.ui.theme.CriticalRed
import com.example.ui.theme.CriticalRedText
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.TextSecondary
import kotlinx.coroutines.delay

@Composable
fun SpeakToggleButton(
    isSpeaking: Boolean,
    isLoading: Boolean,
    testTagName: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    OutlinedButton(
        onClick = onClick,
        modifier = modifier.testTag(testTagName),
        border = BorderStroke(1.dp, if (isSpeaking) CriticalRed else ElectricCyan.copy(alpha = 0.6f)),
        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp)
    ) {
        if (isLoading) {
            CircularProgressIndicator(
                modifier = Modifier.size(16.dp),
                strokeWidth = 2.dp,
                color = ElectricCyan
            )
        } else {
            Icon(
                imageVector = if (isSpeaking) Icons.Filled.StopCircle else Icons.AutoMirrored.Filled.VolumeUp,
                contentDescription = if (isSpeaking) "გაჩერდი" else "მოსმენა",
                tint = if (isSpeaking) CriticalRed else ElectricCyan,
                modifier = Modifier.size(18.dp)
            )
        }
        Spacer(Modifier.width(6.dp))
        Text(
            text = if (isSpeaking) "გაჩერდი" else "მოსმენა",
            style = MaterialTheme.typography.labelMedium,
            color = if (isSpeaking) CriticalRedText else ElectricCyan,
            maxLines = 1,
            softWrap = false
        )
    }
}

@Composable
fun CopyTextButton(
    textToCopy: String,
    testTagName: String,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    var copied by remember(textToCopy) { mutableStateOf(false) }

    LaunchedEffect(copied) {
        if (copied) {
            delay(2000L)
            copied = false
        }
    }

    OutlinedButton(
        onClick = {
            val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
            clipboard?.setPrimaryClip(ClipData.newPlainText("TScanner", textToCopy.trim()))
            copied = true
        },
        modifier = modifier.testTag(testTagName),
        border = BorderStroke(1.dp, if (copied) BenignGreenBorder else BorderSubtle),
        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp)
    ) {
        Icon(
            imageVector = if (copied) Icons.Filled.Check else Icons.Filled.ContentCopy,
            contentDescription = if (copied) "დაკოპირდა" else "კოპირება",
            tint = if (copied) BenignGreenText else TextSecondary,
            modifier = Modifier.size(16.dp)
        )
        Spacer(Modifier.width(6.dp))
        Text(
            text = if (copied) "✓ დაკოპირდა" else "კოპირება",
            style = MaterialTheme.typography.labelMedium,
            color = if (copied) BenignGreenText else TextSecondary,
            maxLines = 1,
            softWrap = false
        )
    }
}

@Composable
fun ServiceGuideButton(
    guide: VisualGuideEntry,
    testTagName: String,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val localAssetPath = remember(guide.localAssetPath) {
        guide.localAssetPath?.takeIf { TeslaAlertsKnowledgeBase.hasLocalAsset(context, it) }
    }
    var showGuideModal by remember(guide.id, localAssetPath) { mutableStateOf(false) }

    val openDriveFallback: () -> Unit = {
        if (guide.driveUrl.isNotBlank()) {
            runCatching {
                val intent = Intent(Intent.ACTION_VIEW, Uri.parse(guide.driveUrl)).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                context.startActivity(intent)
            }
        }
    }

    OutlinedButton(
        onClick = {
            if (localAssetPath != null) {
                showGuideModal = true
            } else {
                openDriveFallback()
            }
        },
        modifier = modifier.testTag(testTagName),
        border = BorderStroke(1.dp, ElectricCyan.copy(alpha = 0.7f)),
        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp)
    ) {
        Icon(
            imageVector = if (localAssetPath != null) Icons.Filled.Image else Icons.AutoMirrored.Filled.OpenInNew,
            contentDescription = guide.titleKa.ifBlank { "სერვისის სქემის ნახვა" },
            tint = ElectricCyan,
            modifier = Modifier.size(16.dp)
        )
        Spacer(Modifier.width(6.dp))
        Text(
            text = "სერვისის სქემის ნახვა",
            style = MaterialTheme.typography.labelMedium,
            color = ElectricCyan,
            maxLines = 1,
            softWrap = false
        )
    }

    if (showGuideModal && localAssetPath != null) {
        ServiceVisualGuideModal(
            guide = guide,
            assetPath = localAssetPath,
            onDismiss = { showGuideModal = false },
            onOpenFallbackUrl = guide.driveUrl.takeIf { it.isNotBlank() }?.let { openDriveFallback }
        )
    }
}

@Composable
fun AskInChatButton(
    quoteText: String,
    testTagName: String,
    onQuoteToChat: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    OutlinedButton(
        onClick = {
            val clean = quoteText.trim().take(240)
            if (clean.isNotEmpty()) {
                onQuoteToChat(clean)
            }
        },
        modifier = modifier.testTag(testTagName),
        border = BorderStroke(1.dp, ElectricCyan.copy(alpha = 0.65f)),
        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp)
    ) {
        Icon(
            imageVector = Icons.Filled.Forum,
            contentDescription = "იკითხე ჩათში",
            tint = ElectricCyan,
            modifier = Modifier.size(16.dp)
        )
        Spacer(Modifier.width(6.dp))
        Text(
            text = "იკითხე ჩათში",
            style = MaterialTheme.typography.labelMedium,
            color = ElectricCyan,
            maxLines = 1,
            softWrap = false
        )
    }
}

@Composable
fun QuoteableSelectionContainer(
    onQuoteSelectedText: (String) -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit
) {
    val context = LocalContext.current
    val baseToolbar = LocalTextToolbar.current
    var pendingCopyAction by remember { mutableStateOf<(() -> Unit)?>(null) }

    val customToolbar = remember(baseToolbar) {
        object : TextToolbar {
            override val status: TextToolbarStatus
                get() = baseToolbar.status

            override fun showMenu(
                rect: Rect,
                onCopyRequested: (() -> Unit)?,
                onPasteRequested: (() -> Unit)?,
                onCutRequested: (() -> Unit)?,
                onSelectAllRequested: (() -> Unit)?
            ) {
                pendingCopyAction = onCopyRequested
                baseToolbar.showMenu(
                    rect = rect,
                    onCopyRequested = onCopyRequested,
                    onPasteRequested = onPasteRequested,
                    onCutRequested = onCutRequested,
                    onSelectAllRequested = onSelectAllRequested
                )
            }

            override fun hide() {
                pendingCopyAction = null
                baseToolbar.hide()
            }
        }
    }

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        if (pendingCopyAction != null) {
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("selection_ask_in_chat_bar"),
                shape = RoundedCornerShape(10.dp),
                color = com.example.ui.theme.ElectricCyanContainer,
                border = BorderStroke(1.dp, ElectricCyan)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 10.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = "მონიშნული ტექსტი",
                        style = MaterialTheme.typography.labelMedium,
                        color = ElectricCyan,
                        maxLines = 1
                    )
                    OutlinedButton(
                        onClick = {
                            pendingCopyAction?.invoke()
                            val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                            val selected = clipboard?.primaryClip?.getItemAt(0)?.coerceToText(context)?.toString()?.trim().orEmpty()
                            baseToolbar.hide()
                            pendingCopyAction = null
                            if (selected.isNotEmpty()) {
                                onQuoteSelectedText(selected.take(260))
                            }
                        },
                        border = BorderStroke(1.dp, ElectricCyan),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                        modifier = Modifier.testTag("selection_quote_button")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Forum,
                            contentDescription = "იკითხე ჩათში",
                            tint = ElectricCyan,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = "იკითხე ჩათში",
                            style = MaterialTheme.typography.labelMedium,
                            color = ElectricCyan,
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                }
            }
        }

        CompositionLocalProvider(LocalTextToolbar provides customToolbar) {
            SelectionContainer {
                Box(modifier = Modifier.fillMaxWidth()) {
                    content()
                }
            }
        }
    }
}

fun buildFullSummaryCopyText(analysis: DiagnosticAnalysisResult): String = buildString {
    appendLine("შეფასება: ${analysis.driveability.georgianLabel}")
    appendLine(analysis.summary)
    if (analysis.detectedCodes.isNotEmpty()) {
        appendLine("კოდები: ${analysis.detectedCodes.joinToString(", ")}")
    }
}.trim()

fun buildRootCauseCopyText(analysis: DiagnosticAnalysisResult): String = buildString {
    appendLine("პირველადი მიზეზი: ${analysis.rootCause.title}")
    if (analysis.rootCause.primaryCodes.isNotEmpty()) {
        appendLine("კოდები: ${analysis.rootCause.primaryCodes.joinToString(", ")}")
    }
    appendLine("სისტემა: ${analysis.rootCause.affectedSystem} | სანდოობა: ${analysis.rootCause.confidence}")
    appendLine(analysis.rootCause.explanation)
    if (analysis.rootCause.crossCorrelationReason.isNotBlank()) {
        appendLine("ჯვარედინი კავშირი: ${analysis.rootCause.crossCorrelationReason}")
    }
}.trim()

fun buildDominoCopyText(analysis: DiagnosticAnalysisResult): String = buildString {
    appendLine("თანმდევი შეცდომები:")
    analysis.dominoEffects.forEach { item ->
        appendLine("• ${item.code} — ${item.title}")
        appendLine("  ${item.linkedExplanation}")
    }
}.trim()

fun buildBenignCopyText(items: List<com.example.data.model.BenignInfoItem>): String = buildString {
    appendLine("უვნებელი / საინფორმაციო კოდები:")
    items.forEach { item ->
        appendLine("• ${item.code} — ${item.title}")
        appendLine("  ${item.explanation}")
    }
}.trim()

fun buildActionPlanCopyText(analysis: DiagnosticAnalysisResult): String = buildString {
    appendLine("მოქმედების გეგმა:")
    analysis.actionPlan.sortedBy { it.stepNumber }.forEach { step ->
        appendLine("${step.stepNumber}. [${step.priority}] ${step.title}")
        appendLine("   ${step.detail}")
    }
}.trim()

fun buildComparisonCopyText(analysis: DiagnosticAnalysisResult): String = buildString {
    val cmp = analysis.previousComparison
    appendLine("შედარება წინა სკანირებასთან:")
    if (cmp.summary.isNotBlank()) appendLine(cmp.summary)
    if (cmp.resolvedCodes.isNotEmpty()) appendLine("გაქრა: ${cmp.resolvedCodes.joinToString(", ")}")
    if (cmp.persistingCodes.isNotEmpty()) appendLine("დარჩა: ${cmp.persistingCodes.joinToString(", ")}")
    if (cmp.newCodes.isNotEmpty()) appendLine("ახალი გაჩნდა: ${cmp.newCodes.joinToString(", ")}")
}.trim()
