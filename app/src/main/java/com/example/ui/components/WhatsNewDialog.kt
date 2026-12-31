package com.example.ui.components

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AddCircleOutline
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.BuildCircle
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.NewReleases
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.model.GitHubReleaseInfo
import com.example.data.model.UpdateCheckResult
import com.example.ui.theme.BenignGreen
import com.example.ui.theme.BenignGreenText
import com.example.ui.theme.BorderSubtle
import com.example.ui.theme.CardSurface
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.ElevatedSurface
import com.example.ui.theme.MonoFontFamily
import com.example.ui.theme.ObsidianBackground
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.WarningAmber
import com.example.ui.theme.WarningAmberText

@Composable
fun WhatsNewDialog(
    updateState: UpdateCheckResult?,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val releases = updateState?.recentReleases.orEmpty()
    val latest = updateState?.latestRelease

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = CardSurface,
        titleContentColor = TextPrimary,
        textContentColor = TextPrimary,
        title = {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Icon(
                    imageVector = Icons.Filled.NewReleases,
                    contentDescription = "რა განახლდა",
                    tint = ElectricCyan,
                    modifier = Modifier.size(24.dp)
                )
                Column {
                    Text(
                        text = "რა განახლდა",
                        style = MaterialTheme.typography.titleLarge
                    )
                    Text(
                        text = "მიმდინარე ვერსია: v${updateState?.currentVersion ?: "1.0"}",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary
                    )
                }
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 420.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                if (releases.isEmpty()) {
                    Text(
                        text = "რელიზების ისტორია ჯერ არ არის ჩატვირთული. შეამოწმეთ GitHub რეპოზიტორია პარამეტრებში და დააჭირეთ „განახლების შემოწმება“.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = TextSecondary
                    )
                } else {
                    if (updateState?.fromCache == true) {
                        Text(
                            text = "ნაჩვენებია ოფლაინ კეშში შენახული ვერსიების ისტორია.",
                            style = MaterialTheme.typography.bodySmall,
                            color = WarningAmberText
                        )
                    }
                    releases.take(5).forEachIndexed { idx, release ->
                        ReleaseChangelogBlock(release = release)
                        if (idx < releases.take(5).lastIndex) {
                            HorizontalDivider(color = BorderSubtle)
                        }
                    }
                }
            }
        },
        confirmButton = {
            val downloadUrl = latest?.apkDownloadUrl ?: latest?.htmlUrl
            if (updateState?.isUpdateAvailable == true && !downloadUrl.isNullOrBlank()) {
                Button(
                    onClick = {
                        runCatching {
                            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(downloadUrl)))
                        }
                        onDismiss()
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = ElectricCyan,
                        contentColor = ObsidianBackground
                    ),
                    modifier = Modifier.testTag("download_apk_release_button")
                ) {
                    Icon(
                        imageVector = Icons.Filled.Download,
                        contentDescription = "APK გადმოწერა",
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(6.dp))
                    Text("APK გადმოწერა")
                }
            } else {
                Button(
                    onClick = onDismiss,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = ElectricCyan,
                        contentColor = ObsidianBackground
                    ),
                    modifier = Modifier.testTag("close_whats_new_button")
                ) {
                    Text("გასაგებია")
                }
            }
        },
        dismissButton = {
            if (updateState?.isUpdateAvailable == true) {
                TextButton(onClick = onDismiss) {
                    Text("მოგვიანებით", color = TextSecondary)
                }
            }
        }
    )
}

@Composable
private fun ReleaseChangelogBlock(release: GitHubReleaseInfo) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            TeslaCodeBadge(code = release.tagName.ifBlank { "v${release.version}" })
            if (release.publishedAt.isNotBlank()) {
                Text(
                    text = release.publishedAt,
                    style = MaterialTheme.typography.bodySmall,
                    color = TextSecondary
                )
            }
        }

        if (release.changelog.added.isNotEmpty()) {
            ChangelogCategorySection(
                title = "დაემატა",
                items = release.changelog.added,
                color = BenignGreenText,
                icon = Icons.Filled.AddCircleOutline,
                iconTint = BenignGreen
            )
        }
        if (release.changelog.changed.isNotEmpty()) {
            ChangelogCategorySection(
                title = "ცვლილებები",
                items = release.changelog.changed,
                color = ElectricCyan,
                icon = Icons.Filled.AutoAwesome,
                iconTint = ElectricCyan
            )
        }
        if (release.changelog.fixed.isNotEmpty()) {
            ChangelogCategorySection(
                title = "გასწორდა",
                items = release.changelog.fixed,
                color = WarningAmberText,
                icon = Icons.Filled.BuildCircle,
                iconTint = WarningAmber
            )
        }

        if (!release.sha256Checksum.isNullOrBlank()) {
            Surface(
                shape = RoundedCornerShape(8.dp),
                color = ElevatedSurface,
                border = BorderStroke(1.dp, BorderSubtle)
            ) {
                Text(
                    text = "SHA-256: ${release.sha256Checksum.take(18)}...",
                    fontFamily = MonoFontFamily,
                    style = MaterialTheme.typography.labelSmall,
                    color = TextSecondary,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                )
            }
        }
    }
}

@Composable
private fun ChangelogCategorySection(
    title: String,
    items: List<String>,
    color: Color,
    icon: ImageVector,
    iconTint: Color
) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = title,
                tint = iconTint,
                modifier = Modifier.size(16.dp)
            )
            Text(
                text = title,
                style = MaterialTheme.typography.labelLarge,
                color = color,
                fontWeight = FontWeight.SemiBold
            )
        }
        items.forEach { line ->
            Text(
                text = "• $line",
                style = MaterialTheme.typography.bodySmall,
                color = TextPrimary
            )
        }
    }
}
