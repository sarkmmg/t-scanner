package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Dangerous
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.data.model.DriveabilityLevel
import com.example.data.model.ScanStatus
import com.example.ui.theme.BenignGreen
import com.example.ui.theme.BenignGreenBorder
import com.example.ui.theme.BenignGreenContainer
import com.example.ui.theme.BenignGreenText
import com.example.ui.theme.CriticalRed
import com.example.ui.theme.CriticalRedBorder
import com.example.ui.theme.CriticalRedContainer
import com.example.ui.theme.CriticalRedText
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.ElectricCyanContainer
import com.example.ui.theme.LogoDarkBg
import com.example.ui.theme.MonoFontFamily
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.WarningAmber
import com.example.ui.theme.WarningAmberBorder
import com.example.ui.theme.WarningAmberContainer
import com.example.ui.theme.WarningAmberText
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun TScannerLogoMark(
    modifier: Modifier = Modifier,
    size: Dp = 40.dp
) {
    Canvas(modifier = modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height
        val cornerR = w * 0.22f

        // Dark #0d1117 tile background
        drawRoundRect(
            color = LogoDarkBg,
            cornerRadius = CornerRadius(cornerR, cornerR)
        )

        val inset = w * 0.14f
        val bracketLen = w * 0.20f
        val strokeW = (w * 0.055f).coerceAtLeast(2f)

        // Cyan top-left & bottom-right scanner corners (#38bdf8)
        val cyanPath = Path().apply {
            moveTo(inset, inset + bracketLen)
            lineTo(inset, inset)
            lineTo(inset + bracketLen, inset)
            moveTo(w - inset - bracketLen, h - inset)
            lineTo(w - inset, h - inset)
            lineTo(w - inset, h - inset - bracketLen)
        }
        drawPath(
            path = cyanPath,
            color = ElectricCyan,
            style = Stroke(width = strokeW, cap = StrokeCap.Round, join = StrokeJoin.Round)
        )

        // Red top-right & bottom-left scanner corners (#ef4444)
        val redCornerPath = Path().apply {
            moveTo(w - inset - bracketLen, inset)
            lineTo(w - inset, inset)
            lineTo(w - inset, inset + bracketLen)
            moveTo(inset, h - inset - bracketLen)
            lineTo(inset, h - inset)
            lineTo(inset + bracketLen, h - inset)
        }
        drawPath(
            path = redCornerPath,
            color = CriticalRed,
            style = Stroke(width = strokeW, cap = StrokeCap.Round, join = StrokeJoin.Round)
        )

        // Red electric pulse waveform across the middle
        val pulseY = h * 0.54f
        val pulsePath = Path().apply {
            moveTo(inset * 0.9f, pulseY)
            lineTo(w * 0.28f, pulseY)
            lineTo(w * 0.34f, pulseY - h * 0.11f)
            lineTo(w * 0.40f, pulseY + h * 0.10f)
            lineTo(w * 0.45f, pulseY)
            lineTo(w * 0.58f, pulseY)
            lineTo(w * 0.64f, pulseY + h * 0.09f)
            lineTo(w * 0.70f, pulseY - h * 0.12f)
            lineTo(w * 0.76f, pulseY)
            lineTo(w - inset * 0.9f, pulseY)
        }
        drawPath(
            path = pulsePath,
            color = CriticalRed,
            style = Stroke(width = strokeW * 0.85f, cap = StrokeCap.Round, join = StrokeJoin.Round)
        )

        // Crisp white stylized "T" in center
        val tTopY = h * 0.29f
        val tStroke = (w * 0.095f).coerceAtLeast(3f)
        drawLine(
            color = TextPrimary,
            start = Offset(w * 0.27f, tTopY),
            end = Offset(w * 0.73f, tTopY),
            strokeWidth = tStroke,
            cap = StrokeCap.Round
        )
        drawLine(
            color = TextPrimary,
            start = Offset(w * 0.50f, tTopY),
            end = Offset(w * 0.50f, h * 0.75f),
            strokeWidth = tStroke,
            cap = StrokeCap.Round
        )
    }
}

@Composable
fun TeslaCodeBadge(
    code: String,
    accentColor: Color = ElectricCyan,
    containerColor: Color = ElectricCyanContainer,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(8.dp),
        color = containerColor,
        border = BorderStroke(1.dp, accentColor.copy(alpha = 0.55f))
    ) {
        Text(
            text = code,
            fontFamily = MonoFontFamily,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.Bold,
            color = accentColor,
            softWrap = true,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
        )
    }
}

@Composable
fun DriveabilityBanner(
    level: DriveabilityLevel,
    modifier: Modifier = Modifier
) {
    val (bg, border, textColor, icon) = when (level) {
        DriveabilityLevel.SAFE -> Quad(BenignGreenContainer, BenignGreenBorder, BenignGreenText, Icons.Filled.CheckCircle)
        DriveabilityLevel.CAUTION -> Quad(WarningAmberContainer, WarningAmberBorder, WarningAmberText, Icons.Filled.Warning)
        DriveabilityLevel.DO_NOT_DRIVE -> Quad(CriticalRedContainer, CriticalRedBorder, CriticalRedText, Icons.Filled.Dangerous)
    }
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(12.dp),
        color = bg,
        border = BorderStroke(1.dp, border)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = level.georgianLabel,
                tint = textColor,
                modifier = Modifier.size(18.dp)
            )
            Text(
                text = level.georgianLabel,
                style = MaterialTheme.typography.labelLarge,
                color = textColor
            )
        }
    }
}

@Composable
fun StatusPill(
    status: ScanStatus,
    modifier: Modifier = Modifier
) {
    val (bg, border, textColor) = when (status) {
        ScanStatus.OBSERVED -> Triple(ElectricCyanContainer, ElectricCyan.copy(alpha = 0.4f), ElectricCyan)
        ScanStatus.PART_REPLACED -> Triple(WarningAmberContainer, WarningAmberBorder, WarningAmberText)
        ScanStatus.RESOLVED -> Triple(BenignGreenContainer, BenignGreenBorder, BenignGreenText)
    }
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(20.dp),
        color = bg,
        border = BorderStroke(1.dp, border)
    ) {
        Box(modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)) {
            Text(
                text = status.georgianLabel,
                style = MaterialTheme.typography.labelMedium,
                color = textColor,
                maxLines = 1,
                softWrap = false
            )
        }
    }
}

fun formatGeorgianDateTime(timestampMillis: Long): String {
    val formatter = SimpleDateFormat("dd.MM.yyyy • HH:mm", Locale.getDefault())
    return formatter.format(Date(timestampMillis))
}

private data class Quad<A, B, C, D>(val first: A, val second: B, val third: C, val fourth: D)
