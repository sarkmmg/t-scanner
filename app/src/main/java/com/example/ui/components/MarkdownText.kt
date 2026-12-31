package com.example.ui.components

import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.sp
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.ElectricCyanContainer
import com.example.ui.theme.MonoFontFamily
import com.example.ui.theme.TextPrimary

private val MD_LINK_REGEX = Regex("\\[([^]]+)]\\([^)]+\\)")
private val MD_HEADING_REGEX = Regex("^#{1,6}\\s+(.+)$")
private val MD_BULLET_REGEX = Regex("^\\s*[-*•]\\s+(.+)$")

// Matches in priority order:
// 1) **`code`**  (bold-wrapped inline code)
// 2) `**code**`  (inline code wrapped around bold markers)
// 3) `code`      (inline code pill)
// 4) **bold**    (bold span, which may itself contain inline code)
// 5) __bold__    (underscore bold span)
// 6) *italic*    (single-asterisk italic without leading/trailing space)
private val INLINE_TOKEN_REGEX = Regex(
    "\\*\\*`([^`]+)`\\*\\*|`\\*\\*([^*`]+)\\*\\*`|`([^`]+)`|\\*\\*(.+?)\\*\\*|__(.+?)__|(?<!\\*)\\*(?!\\s)([^*\\n]+?)(?<!\\s)\\*(?!\\*)"
)

@Composable
fun FormattedMarkdownText(
    text: String,
    modifier: Modifier = Modifier,
    color: Color = TextPrimary,
    style: TextStyle = LocalTextStyle.current,
    codeColor: Color = ElectricCyan,
    codeBackground: Color = ElectricCyanContainer.copy(alpha = 0.7f),
    boldColor: Color = TextPrimary,
    maxLines: Int = Int.MAX_VALUE,
    overflow: TextOverflow = TextOverflow.Clip
) {
    val annotated = remember(text, codeColor, codeBackground, boldColor) {
        parseFormattedMarkdown(
            raw = text,
            codeColor = codeColor,
            codeBackground = codeBackground,
            boldColor = boldColor
        )
    }
    Text(
        text = annotated,
        modifier = modifier,
        color = color,
        style = style,
        maxLines = maxLines,
        overflow = overflow
    )
}

fun parseFormattedMarkdown(
    raw: String,
    codeColor: Color = ElectricCyan,
    codeBackground: Color = ElectricCyanContainer.copy(alpha = 0.7f),
    boldColor: Color = TextPrimary
): AnnotatedString {
    val normalized = raw
        .replace("\r\n", "\n")
        .replace(MD_LINK_REGEX, "$1")

    return buildAnnotatedString {
        val lines = normalized.lines()
        lines.forEachIndexed { lineIndex, rawLine ->
            val headingMatch = MD_HEADING_REGEX.matchEntire(rawLine.trim())
            val bulletMatch = MD_BULLET_REGEX.matchEntire(rawLine)

            when {
                headingMatch != null -> {
                    val headingText = headingMatch.groupValues[1].trim()
                    pushStyle(SpanStyle(fontWeight = FontWeight.Bold, color = boldColor))
                    appendInlineMarkdown(headingText, codeColor, codeBackground, boldColor, parentBold = true)
                    pop()
                }
                bulletMatch != null -> {
                    append("• ")
                    appendInlineMarkdown(bulletMatch.groupValues[1].trim(), codeColor, codeBackground, boldColor, parentBold = false)
                }
                else -> {
                    appendInlineMarkdown(rawLine, codeColor, codeBackground, boldColor, parentBold = false)
                }
            }

            if (lineIndex < lines.lastIndex) {
                append("\n")
            }
        }
    }
}

private fun AnnotatedString.Builder.appendInlineMarkdown(
    text: String,
    codeColor: Color,
    codeBackground: Color,
    boldColor: Color,
    parentBold: Boolean
) {
    var cursor = 0
    for (match in INLINE_TOKEN_REGEX.findAll(text)) {
        if (match.range.first > cursor) {
            append(sanitizeStrayMarkdown(text.substring(cursor, match.range.first)))
        }

        val boldCodeA = match.groups[1]?.value
        val boldCodeB = match.groups[2]?.value
        val plainCode = match.groups[3]?.value
        val boldText = match.groups[4]?.value ?: match.groups[5]?.value
        val italicText = match.groups[6]?.value

        when {
            boldCodeA != null || boldCodeB != null -> {
                val code = (boldCodeA ?: boldCodeB).orEmpty().trim()
                appendCodePill(code, codeColor, codeBackground, bold = true)
            }
            plainCode != null -> {
                appendCodePill(plainCode.trim(), codeColor, codeBackground, bold = parentBold)
            }
            boldText != null -> {
                pushStyle(SpanStyle(fontWeight = FontWeight.Bold, color = boldColor))
                appendInlineMarkdown(boldText, codeColor, codeBackground, boldColor, parentBold = true)
                pop()
            }
            italicText != null -> {
                pushStyle(SpanStyle(fontStyle = FontStyle.Italic))
                append(sanitizeStrayMarkdown(italicText))
                pop()
            }
        }

        cursor = match.range.last + 1
    }

    if (cursor < text.length) {
        append(sanitizeStrayMarkdown(text.substring(cursor)))
    }
}

private fun AnnotatedString.Builder.appendCodePill(
    code: String,
    codeColor: Color,
    codeBackground: Color,
    bold: Boolean
) {
    if (code.isEmpty()) return
    pushStyle(
        SpanStyle(
            fontFamily = MonoFontFamily,
            fontWeight = if (bold) FontWeight.SemiBold else FontWeight.Medium,
            color = codeColor,
            background = codeBackground,
            letterSpacing = 0.2.sp
        )
    )
    append(" $code ")
    pop()
}

private fun sanitizeStrayMarkdown(fragment: String): String =
    fragment
        .replace("**", "")
        .replace("`", "")

fun stripMarkdownToPlainText(raw: String): String =
    parseFormattedMarkdown(raw).text
        .replace(Regex("[ \t]{2,}"), " ")
        .trim()
