package com.example.ui.components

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
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.InstallMobile
import androidx.compose.material.icons.filled.NewReleases
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.model.ApkDownloadState
import com.example.data.model.GitHubReleaseInfo
import com.example.data.model.UpdateCheckResult
import com.example.data.util.ApkInstaller
import com.example.ui.theme.BenignGreen
import com.example.ui.theme.BenignGreenContainer
import com.example.ui.theme.BenignGreenText
import com.example.ui.theme.BorderSubtle
import com.example.ui.theme.CardSurface
import com.example.ui.theme.CriticalRed
import com.example.ui.theme.CriticalRedText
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
    apkDownloadState: ApkDownloadState,
    onDownloadApk: () -> Unit,
    onCancelDownload: () -> Unit,
    onInstallDownloadedApk: () -> Unit,
    onDismiss: () -> Unit
) {
    val releases = updateState?.recentReleases.orEmpty()
    val latest = updateState?.latestRelease
    val hasDirectApk = !latest?.apkDownloadUrl.isNullOrBlank()
    val isApkReady = !apkDownloadState.isDownloading && !apkDownloadState.downloadedApkPath.isNullOrBlank()

    AlertDialog(
        onDismissRequest = {
            if (!apkDownloadState.isDownloading) onDismiss()
        },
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
                        text = "მიმდინარე ვერსია: v${updateState?.currentVersion ?: com.example.BuildConfig.VERSION_NAME}",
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
                if (apkDownloadState.isDownloading || isApkReady || !apkDownloadState.errorMessage.isNullOrBlank()) {
                    ApkDownloadProgressCard(state = apkDownloadState)
                }

                if (releases.isEmpty()) {
                    Text(
                        text = "რელიზების ისტორია ჯერ არ არის ჩატვირთული. შეამოწმეთ GitHub რეპოზიტორია პარამეტრებში და დააჭირეთ „შემოწმება“.",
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
            when {
                apkDownloadState.isDownloading -> {
                    Button(
                        onClick = onCancelDownload,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = CriticalRed,
                            contentColor = TextPrimary
                        ),
                        modifier = Modifier.testTag("cancel_apk_download_button")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Close,
                            contentDescription = "გაუქმება",
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.width(6.dp))
                        Text("გაუქმება")
                    }
                }
                isApkReady -> {
                    Button(
                        onClick = onInstallDownloadedApk,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = BenignGreenContainer,
                            contentColor = BenignGreenText
                        ),
                        modifier = Modifier.testTag("install_downloaded_apk_button")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.InstallMobile,
                            contentDescription = "ინსტალაცია",
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.width(6.dp))
                        Text("ინსტალაცია")
                    }
                }
                updateState?.isUpdateAvailable == true && hasDirectApk -> {
                    Button(
                        onClick = onDownloadApk,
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
                }
                else -> {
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
            }
        },
        dismissButton = {
            if (!apkDownloadState.isDownloading && (updateState?.isUpdateAvailable == true || isApkReady)) {
                TextButton(onClick = onDismiss) {
                    Text("მოგვიანებით", color = TextSecondary)
                }
            }
        }
    )
}

@Composable
fun ApkDownloadProgressCard(
    state: ApkDownloadState,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier
            .fillMaxWidth()
            .testTag("apk_download_progress_card"),
        shape = RoundedCornerShape(12.dp),
        color = ElevatedSurface,
        border = BorderStroke(
            1.dp,
            when {
                !state.errorMessage.isNullOrBlank() -> CriticalRed
                !state.isDownloading && !state.downloadedApkPath.isNullOrBlank() -> BenignGreen
                else -> ElectricCyan.copy(alpha = 0.6f)
            }
        )
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            val statusTitle = when {
                state.isDownloading -> "მიმდინარეობს APK განახლების გადმოწერა..."
                !state.errorMessage.isNullOrBlank() -> "გადმოწერის შეცდომა"
                !state.downloadedApkPath.isNullOrBlank() -> "APK გადმოწერილია და მზადაა ინსტალაციისთვის"
                else -> ""
            }
            if (statusTitle.isNotBlank()) {
                Text(
                    text = statusTitle,
                    style = MaterialTheme.typography.labelLarge,
                    color = when {
                        !state.errorMessage.isNullOrBlank() -> CriticalRedText
                        !state.isDownloading && !state.downloadedApkPath.isNullOrBlank() -> BenignGreenText
                        else -> ElectricCyan
                    },
                    fontWeight = FontWeight.SemiBold
                )
            }

            if (state.isDownloading) {
                if (state.totalBytes > 0L) {
                    LinearProgressIndicator(
                        progress = { state.progressFraction },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(8.dp)
                            .testTag("apk_download_linear_progress"),
                        color = ElectricCyan,
                        trackColor = ObsidianBackground
                    )
                } else {
                    LinearProgressIndicator(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(8.dp)
                            .testTag("apk_download_linear_progress"),
                        color = ElectricCyan,
                        trackColor = ObsidianBackground
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "${state.progressPercent}%",
                        fontFamily = MonoFontFamily,
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        color = ElectricCyan,
                        modifier = Modifier.testTag("apk_download_percent_text")
                    )
                    Text(
                        text = ApkInstaller.formatProgressMb(state.downloadedBytes, state.totalBytes),
                        fontFamily = MonoFontFamily,
                        style = MaterialTheme.typography.labelSmall,
                        color = TextSecondary,
                        modifier = Modifier.testTag("apk_download_mb_text")
                    )
                }
            } else if (!state.downloadedApkPath.isNullOrBlank() && state.errorMessage.isNullOrBlank()) {
                LinearProgressIndicator(
                    progress = { 1f },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(8.dp),
                    color = BenignGreen,
                    trackColor = ObsidianBackground
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "100%",
                        fontFamily = MonoFontFamily,
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        color = BenignGreenText
                    )
                    Text(
                        text = ApkInstaller.formatProgressMb(state.downloadedBytes, state.totalBytes),
                        fontFamily = MonoFontFamily,
                        style = MaterialTheme.typography.labelSmall,
                        color = TextSecondary
                    )
                }
            }

            if (!state.errorMessage.isNullOrBlank()) {
                Text(
                    text = state.errorMessage,
                    style = MaterialTheme.typography.bodySmall,
                    color = CriticalRedText
                )
            }
        }
    }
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
