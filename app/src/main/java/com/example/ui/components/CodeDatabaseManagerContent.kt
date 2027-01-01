package com.example.ui.components

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material.icons.filled.UploadFile
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.local.AppSettings
import com.example.data.local.LoadedCodeDatabaseInfo
import com.example.data.model.VehicleBrandCatalog
import com.example.data.model.VehicleBrandOption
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

@Composable
fun CodeDatabaseManagerContent(
    settings: AppSettings,
    loadedDatabases: List<LoadedCodeDatabaseInfo>,
    isBusy: Boolean,
    onSelectFolder: (Uri) -> Unit,
    onRefresh: () -> Unit,
    onImportJsonForBrand: (Uri, VehicleBrandOption) -> Unit,
    onDeleteDatabase: (LoadedCodeDatabaseInfo) -> Unit
) {
    var pendingUploadUri by remember { mutableStateOf<Uri?>(null) }
    var pendingReplaceBrand by remember { mutableStateOf<VehicleBrandOption?>(null) }
    var pendingDeleteTarget by remember { mutableStateOf<LoadedCodeDatabaseInfo?>(null) }

    val folderPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocumentTree()
    ) { treeUri ->
        if (treeUri != null) {
            onSelectFolder(treeUri)
        }
    }

    val jsonUploadLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { fileUri ->
        if (fileUri != null) {
            val replaceTarget = pendingReplaceBrand
            if (replaceTarget != null) {
                pendingReplaceBrand = null
                onImportJsonForBrand(fileUri, replaceTarget)
            } else {
                pendingUploadUri = fileUri
            }
        } else {
            pendingReplaceBrand = null
        }
    }

    val hasExternalFolder = settings.externalDbFolderUri.isNotBlank()
    val folderDisplayLabel = settings.externalDbFolderLabel.ifBlank {
        if (hasExternalFolder) "არჩეული გარე ფოლდერი" else "ფოლდერი არ არის არჩეული"
    }

    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text(
            text = "აირჩიეთ გარე ფოლდერი (მაგ: Download/TScanner_DB) და ატვირთეთ მარკების ან Generic OBD2-ის JSON კოდების ბაზები. გარე ფოლდერში შენახული ბაზები არ წაიშლება აპლიკაციის ხელახლა ინსტალაციისას და ავტომატურად იკითხება ოფლაინ რეჟიმში.",
            style = MaterialTheme.typography.bodySmall,
            color = TextSecondary
        )

        // External Folder status card
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .testTag("db_manager_folder_card"),
            shape = RoundedCornerShape(12.dp),
            color = ElevatedSurface,
            border = BorderStroke(
                1.dp,
                if (hasExternalFolder) ElectricCyan.copy(alpha = 0.45f) else BorderSubtle
            )
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(
                        imageVector = Icons.Filled.FolderOpen,
                        contentDescription = "გარე ბაზების ფოლდერი",
                        tint = if (hasExternalFolder) ElectricCyan else TextSecondary,
                        modifier = Modifier.size(22.dp)
                    )
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        Text(
                            text = "ბაზების გარე ფოლდერი",
                            style = MaterialTheme.typography.labelLarge,
                            color = TextPrimary,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = folderDisplayLabel,
                            style = MaterialTheme.typography.bodySmall,
                            color = if (hasExternalFolder) ElectricCyan else TextSecondary,
                            fontFamily = if (hasExternalFolder) FontFamily.Monospace else FontFamily.Default,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    IconButton(
                        onClick = onRefresh,
                        enabled = !isBusy,
                        modifier = Modifier.testTag("db_manager_refresh_button")
                    ) {
                        if (isBusy) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(18.dp),
                                strokeWidth = 2.dp,
                                color = ElectricCyan
                            )
                        } else {
                            Icon(
                                imageVector = Icons.Filled.Refresh,
                                contentDescription = "ბაზების განახლება",
                                tint = ElectricCyan,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        onClick = { folderPickerLauncher.launch(null) },
                        enabled = !isBusy,
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .testTag("db_manager_pick_folder_button"),
                        border = BorderStroke(1.dp, ElectricCyan.copy(alpha = 0.65f))
                    ) {
                        Icon(
                            imageVector = Icons.Filled.FolderOpen,
                            contentDescription = null,
                            tint = ElectricCyan,
                            modifier = Modifier.size(17.dp)
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = if (hasExternalFolder) "ფოლდერის შეცვლა" else "ფოლდერის არჩევა",
                            color = ElectricCyan,
                            fontSize = 12.5.sp,
                            maxLines = 1,
                            softWrap = false,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    Button(
                        onClick = {
                            pendingReplaceBrand = null
                            jsonUploadLauncher.launch(arrayOf("application/json", "text/plain", "*/*"))
                        },
                        enabled = !isBusy,
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .testTag("db_manager_upload_json_button"),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = ElectricCyan,
                            contentColor = ObsidianBackground
                        )
                    ) {
                        Icon(
                            imageVector = Icons.Filled.UploadFile,
                            contentDescription = null,
                            modifier = Modifier.size(17.dp)
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = "JSON ატვირთვა",
                            fontSize = 12.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            softWrap = false,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }

        // Loaded databases list header
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = "ჩატვირთული ოფლაინ ბაზები (${loadedDatabases.size})",
                style = MaterialTheme.typography.labelLarge,
                color = TextPrimary,
                fontWeight = FontWeight.SemiBold
            )
            val totalCodes = loadedDatabases.sumOf { it.codeCount }
            Text(
                text = "სულ $totalCodes კოდი",
                style = MaterialTheme.typography.labelSmall,
                color = ElectricCyan
            )
        }

        if (loadedDatabases.isEmpty()) {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(10.dp),
                color = ElevatedSurface,
                border = BorderStroke(1.dp, BorderSubtle)
            ) {
                Text(
                    text = "ოფლაინ ბაზები ჯერ არ არის ჩატვირთული. აირჩიეთ ფოლდერი ან ატვირთეთ JSON ფაილი.",
                    style = MaterialTheme.typography.bodySmall,
                    color = TextSecondary,
                    modifier = Modifier.padding(12.dp)
                )
            }
        } else {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                loadedDatabases.forEach { dbInfo ->
                    LoadedDatabaseRowCard(
                        info = dbInfo,
                        isBusy = isBusy,
                        onReplace = {
                            val targetBrand = VehicleBrandCatalog.findBrandOption(dbInfo.brandName)
                                ?: VehicleBrandOption(
                                    name = dbInfo.brandName,
                                    slug = dbInfo.brandSlug,
                                    isGenericObd2 = dbInfo.isGenericObd2
                                )
                            pendingReplaceBrand = targetBrand
                            jsonUploadLauncher.launch(arrayOf("application/json", "text/plain", "*/*"))
                        },
                        onDelete = {
                            pendingDeleteTarget = dbInfo
                        }
                    )
                }
            }
        }
    }

    // Brand Picker Dialog after selecting a JSON file to upload
    val uploadUri = pendingUploadUri
    if (uploadUri != null) {
        DatabaseBrandPickerDialog(
            onDismiss = { pendingUploadUri = null },
            onSelectBrand = { chosenBrand ->
                pendingUploadUri = null
                onImportJsonForBrand(uploadUri, chosenBrand)
            }
        )
    }

    // Delete Confirmation Dialog
    val deleteTarget = pendingDeleteTarget
    if (deleteTarget != null) {
        AlertDialog(
            onDismissRequest = { pendingDeleteTarget = null },
            containerColor = CardSurface,
            title = {
                Text(
                    text = "ბაზის წაშლა",
                    style = MaterialTheme.typography.titleMedium,
                    color = TextPrimary,
                    fontWeight = FontWeight.Bold
                )
            },
            text = {
                Text(
                    text = "ნამდვილად გსურთ „${deleteTarget.brandName}“ (${deleteTarget.fileName}) ბაზის წაშლა?",
                    style = MaterialTheme.typography.bodyMedium,
                    color = TextSecondary
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        val target = deleteTarget
                        pendingDeleteTarget = null
                        onDeleteDatabase(target)
                    },
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("db_manager_confirm_delete_button"),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = CriticalRed,
                        contentColor = TextPrimary
                    )
                ) {
                    Text("წაშლა")
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { pendingDeleteTarget = null },
                    modifier = Modifier.heightIn(min = 48.dp)
                ) {
                    Text("გაუქმება", color = TextSecondary)
                }
            }
        )
    }
}

@Composable
private fun LoadedDatabaseRowCard(
    info: LoadedCodeDatabaseInfo,
    isBusy: Boolean,
    onReplace: () -> Unit,
    onDelete: () -> Unit
) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("db_item_${info.brandSlug}_${if (info.isBundled) "bundled" else "ext"}"),
        shape = RoundedCornerShape(12.dp),
        color = ElevatedSurface,
        border = BorderStroke(
            1.dp,
            if (info.isGenericObd2) ElectricCyan.copy(alpha = 0.45f) else BorderSubtle
        )
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = Icons.Filled.CheckCircle,
                    contentDescription = "ოფლაინ აქტიურია",
                    tint = BenignGreenText,
                    modifier = Modifier.size(18.dp)
                )
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Text(
                        text = info.brandName,
                        style = MaterialTheme.typography.titleSmall,
                        color = TextPrimary,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = info.fileName,
                        style = MaterialTheme.typography.labelSmall,
                        color = TextSecondary,
                        fontFamily = FontFamily.Monospace,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = BenignGreenContainer,
                    border = BorderStroke(1.dp, BenignGreenBorder)
                ) {
                    Text(
                        text = "${info.codeCount} კოდი",
                        style = MaterialTheme.typography.labelSmall,
                        color = BenignGreenText,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        softWrap = false,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                val badgeText = when {
                    info.isBundled -> "ჩაშენებული • ოფლაინ"
                    info.isInExternalFolder -> "გარე ფოლდერი • ოფლაინ"
                    else -> "შიდა მეხსიერება • ოფლაინ"
                }
                val badgeContainer = when {
                    info.isBundled -> ElectricCyanContainer
                    info.isInExternalFolder -> BenignGreenContainer
                    else -> WarningAmberContainer
                }
                val badgeBorder = when {
                    info.isBundled -> ElectricCyan.copy(alpha = 0.45f)
                    info.isInExternalFolder -> BenignGreenBorder
                    else -> WarningAmberBorder
                }
                val badgeColor = when {
                    info.isBundled -> ElectricCyan
                    info.isInExternalFolder -> BenignGreenText
                    else -> WarningAmberText
                }

                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = badgeContainer,
                    border = BorderStroke(1.dp, badgeBorder)
                ) {
                    Text(
                        text = badgeText,
                        style = MaterialTheme.typography.labelSmall,
                        fontSize = 11.sp,
                        color = badgeColor,
                        maxLines = 1,
                        softWrap = false,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                    )
                }

                if (!info.isBundled) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        IconButton(
                            onClick = onReplace,
                            enabled = !isBusy,
                            modifier = Modifier.testTag("db_replace_${info.brandSlug}")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.SwapHoriz,
                                contentDescription = "${info.brandName} ბაზის შეცვლა",
                                tint = ElectricCyan,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                        IconButton(
                            onClick = onDelete,
                            enabled = !isBusy,
                            modifier = Modifier.testTag("db_delete_${info.brandSlug}")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Delete,
                                contentDescription = "${info.brandName} ბაზის წაშლა",
                                tint = CriticalRed,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun DatabaseBrandPickerDialog(
    onDismiss: () -> Unit,
    onSelectBrand: (VehicleBrandOption) -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = CardSurface,
        title = {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = "აირჩიეთ ბაზის მარკა",
                    style = MaterialTheme.typography.titleMedium,
                    color = TextPrimary,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = "ფაილი ავტომატურად გადაერქმევა არჩეული მარკის სტანდარტული სახელით და შეინახება ფოლდერში.",
                    style = MaterialTheme.typography.bodySmall,
                    color = TextSecondary
                )
            }
        },
        text = {
            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 380.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                item {
                    Text(
                        text = "უნივერსალური ბაზა",
                        style = MaterialTheme.typography.labelSmall,
                        color = ElectricCyan,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(top = 2.dp, bottom = 2.dp)
                    )
                }
                item {
                    BrandPickerRow(
                        option = VehicleBrandCatalog.GENERIC_OBD2_OPTION,
                        highlighted = true,
                        onClick = { onSelectBrand(VehicleBrandCatalog.GENERIC_OBD2_OPTION) }
                    )
                }

                item {
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = "პოპულარული მარკები",
                        style = MaterialTheme.typography.labelSmall,
                        color = ElectricCyan,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(top = 2.dp, bottom = 2.dp)
                    )
                }
                items(VehicleBrandCatalog.POPULAR_BRANDS, key = { it.slug }) { brand ->
                    BrandPickerRow(
                        option = brand,
                        highlighted = true,
                        onClick = { onSelectBrand(brand) }
                    )
                }

                item {
                    HorizontalDivider(
                        color = BorderSubtle,
                        modifier = Modifier.padding(vertical = 6.dp)
                    )
                    Text(
                        text = "სხვა მარკები",
                        style = MaterialTheme.typography.labelSmall,
                        color = TextSecondary,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.padding(bottom = 2.dp)
                    )
                }
                items(VehicleBrandCatalog.OTHER_BRANDS, key = { it.slug }) { brand ->
                    BrandPickerRow(
                        option = brand,
                        highlighted = false,
                        onClick = { onSelectBrand(brand) }
                    )
                }
            }
        },
        confirmButton = {},
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier.heightIn(min = 48.dp)
            ) {
                Text("გაუქმება", color = TextSecondary)
            }
        }
    )
}

@Composable
private fun BrandPickerRow(
    option: VehicleBrandOption,
    highlighted: Boolean,
    onClick: () -> Unit
) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 52.dp)
            .clickable(onClick = onClick)
            .testTag("db_brand_option_${option.slug}"),
        shape = RoundedCornerShape(10.dp),
        color = if (highlighted) ElectricCyanContainer.copy(alpha = 0.45f) else ElevatedSurface,
        border = BorderStroke(
            1.dp,
            if (highlighted) ElectricCyan.copy(alpha = 0.45f) else BorderSubtle
        )
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Text(
                    text = option.name,
                    style = MaterialTheme.typography.bodyMedium,
                    color = TextPrimary,
                    fontWeight = if (highlighted) FontWeight.Bold else FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = option.canonicalDbFileName,
                    style = MaterialTheme.typography.labelSmall,
                    color = if (highlighted) ElectricCyan else TextSecondary,
                    fontFamily = FontFamily.Monospace,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}
