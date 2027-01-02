package com.example.ui.components

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bluetooth
import androidx.compose.material.icons.filled.BluetoothConnected
import androidx.compose.material.icons.filled.BluetoothDisabled
import androidx.compose.material.icons.filled.DeleteForever
import androidx.compose.material.icons.filled.LinkOff
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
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
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.local.AppSettings
import com.example.data.obd.ObdBluetoothManager
import com.example.data.obd.ObdConnectionState
import com.example.data.obd.ObdConnectionStatus
import com.example.data.obd.PairedBluetoothDevice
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

/**
 * Compact Scanner Screen OBD2 Bluetooth status pill + Read/Clear DTC actions when connected.
 */
@Composable
fun ScannerObdStatusBar(
    settings: AppSettings,
    obdState: ObdConnectionState,
    pairedDevices: List<PairedBluetoothDevice>,
    onRefreshDevices: () -> Unit,
    onConnectDevice: (PairedBluetoothDevice) -> Unit,
    onConnectSaved: () -> Unit,
    onDisconnect: () -> Unit,
    onReadDtcs: () -> Unit,
    onClearDtcs: () -> Unit,
    onPermissionMessage: (String) -> Unit,
    showDtcActions: Boolean = true
) {
    val context = LocalContext.current
    var showPickerDialog by remember { mutableStateOf(false) }
    var showClearConfirmDialog by remember { mutableStateOf(false) }
    var pendingActionAfterPerm by remember { mutableStateOf<String?>(null) }

    val btPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { grants ->
        val allGranted = grants.values.all { it }
        if (allGranted) {
            onRefreshDevices()
            val action = pendingActionAfterPerm
            pendingActionAfterPerm = null
            if (action == "connect_saved" && settings.savedObdDeviceAddress.isNotBlank()) {
                onConnectSaved()
            } else {
                showPickerDialog = true
            }
        } else {
            pendingActionAfterPerm = null
            onPermissionMessage("OBD2 ადაპტერთან დასაკავშირებლად საჭიროა Bluetooth ნებართვა.")
        }
    }

    fun handlePillTap() {
        if (obdState.isBusy) return
        if (!ObdBluetoothManager.hasRequiredBluetoothPermissions(context)) {
            pendingActionAfterPerm = if (!obdState.isConnected && settings.savedObdDeviceAddress.isNotBlank()) {
                "connect_saved"
            } else {
                "picker"
            }
            btPermissionLauncher.launch(ObdBluetoothManager.requiredBluetoothPermissions())
            return
        }
        onRefreshDevices()
        if (!obdState.isConnected && settings.savedObdDeviceAddress.isNotBlank()) {
            onConnectSaved()
        } else {
            showPickerDialog = true
        }
    }

    val dotColor = when (obdState.status) {
        ObdConnectionStatus.CONNECTED,
        ObdConnectionStatus.READING,
        ObdConnectionStatus.CLEARING -> BenignGreen
        ObdConnectionStatus.CONNECTING -> WarningAmber
        ObdConnectionStatus.ERROR -> CriticalRed
        ObdConnectionStatus.DISCONNECTED -> TextSecondary
    }

    val pillText = when {
        obdState.status == ObdConnectionStatus.CONNECTING ->
            "OBD2 უკავშირდება..."
        obdState.status == ObdConnectionStatus.READING ->
            "OBD2 კოდების წაკითხვა..."
        obdState.status == ObdConnectionStatus.CLEARING ->
            "OBD2 კოდების წაშლა..."
        obdState.isConnected -> {
            val dev = obdState.connectedDeviceName.ifBlank { "ELM327" }
            "OBD2 დაკავშირებულია • $dev"
        }
        settings.savedObdDeviceName.isNotBlank() ->
            "OBD2 გათიშულია • ${settings.savedObdDeviceName}"
        else ->
            "OBD2 გათიშულია • არჩევა"
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("scanner_obd_bar"),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Surface(
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 48.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .clickable(enabled = !obdState.isBusy, onClick = ::handlePillTap)
                    .testTag("scanner_obd_status_pill"),
                shape = RoundedCornerShape(12.dp),
                color = if (obdState.isConnected) BenignGreenContainer.copy(alpha = 0.7f) else ElevatedSurface,
                border = BorderStroke(
                    1.dp,
                    if (obdState.isConnected) BenignGreenBorder else BorderSubtle
                )
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (obdState.isBusy) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(14.dp),
                            strokeWidth = 2.dp,
                            color = ElectricCyan
                        )
                    } else {
                        Box(
                            modifier = Modifier
                                .size(9.dp)
                                .clip(CircleShape)
                                .background(dotColor)
                        )
                    }
                    Icon(
                        imageVector = if (obdState.isConnected) Icons.Filled.BluetoothConnected else Icons.Filled.Bluetooth,
                        contentDescription = "OBD2 Bluetooth სტატუსი",
                        tint = if (obdState.isConnected) BenignGreenText else ElectricCyan,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = pillText,
                        style = MaterialTheme.typography.labelMedium,
                        color = if (obdState.isConnected) BenignGreenText else TextPrimary,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            // Secondary button to open paired device picker directly (useful when a saved adapter exists)
            if (settings.savedObdDeviceAddress.isNotBlank() || obdState.isConnected) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = ElevatedSurface,
                    border = BorderStroke(1.dp, BorderSubtle)
                ) {
                    IconButton(
                        onClick = {
                            if (!ObdBluetoothManager.hasRequiredBluetoothPermissions(context)) {
                                pendingActionAfterPerm = "picker"
                                btPermissionLauncher.launch(ObdBluetoothManager.requiredBluetoothPermissions())
                            } else {
                                onRefreshDevices()
                                showPickerDialog = true
                            }
                        },
                        enabled = !obdState.isBusy,
                        modifier = Modifier.testTag("scanner_obd_picker_icon_button")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Bluetooth,
                            contentDescription = "OBD2 ადაპტერის არჩევა",
                            tint = ElectricCyan,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
            }
        }

        // Connected Action Row: Read DTCs + Clear DTCs
        AnimatedVisibility(visible = showDtcActions && obdState.isConnected) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Button(
                    onClick = onReadDtcs,
                    enabled = !obdState.isBusy,
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .testTag("scanner_obd_read_dtcs_button"),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = ElectricCyan,
                        contentColor = ObsidianBackground
                    )
                ) {
                    if (obdState.status == ObdConnectionStatus.READING) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(16.dp),
                            strokeWidth = 2.dp,
                            color = ObsidianBackground
                        )
                    } else {
                        Icon(
                            imageVector = Icons.Filled.Search,
                            contentDescription = null,
                            modifier = Modifier.size(17.dp)
                        )
                    }
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = "კოდების წაკითხვა",
                        fontSize = 12.5.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        softWrap = false,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                OutlinedButton(
                    onClick = { showClearConfirmDialog = true },
                    enabled = !obdState.isBusy,
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .testTag("scanner_obd_clear_dtcs_button"),
                    border = BorderStroke(1.dp, CriticalRedBorder)
                ) {
                    if (obdState.status == ObdConnectionStatus.CLEARING) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(16.dp),
                            strokeWidth = 2.dp,
                            color = CriticalRedText
                        )
                    } else {
                        Icon(
                            imageVector = Icons.Filled.DeleteForever,
                            contentDescription = null,
                            tint = CriticalRedText,
                            modifier = Modifier.size(17.dp)
                        )
                    }
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = "კოდების წაშლა",
                        color = CriticalRedText,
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

    if (showPickerDialog) {
        ObdDevicePickerDialog(
            obdState = obdState,
            savedAddress = settings.savedObdDeviceAddress,
            pairedDevices = pairedDevices,
            onRefresh = onRefreshDevices,
            onSelectDevice = { device ->
                showPickerDialog = false
                onConnectDevice(device)
            },
            onDisconnect = {
                showPickerDialog = false
                onDisconnect()
            },
            onDismiss = { showPickerDialog = false }
        )
    }

    if (showClearConfirmDialog) {
        AlertDialog(
            onDismissRequest = { showClearConfirmDialog = false },
            containerColor = CardSurface,
            title = {
                Text(
                    text = "OBD2 კოდების წაშლა (Mode 04)",
                    style = MaterialTheme.typography.titleMedium,
                    color = TextPrimary,
                    fontWeight = FontWeight.Bold
                )
            },
            text = {
                Text(
                    text = "ნამდვილად გსურთ მანქანის ECU-დან შენახული შეცდომის კოდების წაშლა და Check Engine-ის განულება? ეს ბრძანება გაასუფთავებს DTC მეხსიერებას.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = TextSecondary
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        showClearConfirmDialog = false
                        onClearDtcs()
                    },
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("obd_confirm_clear_dtcs_button"),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = CriticalRed,
                        contentColor = TextPrimary
                    )
                ) {
                    Text("დიახ, წაშლა")
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { showClearConfirmDialog = false },
                    modifier = Modifier.heightIn(min = 48.dp)
                ) {
                    Text("გაუქმება", color = TextSecondary)
                }
            }
        )
    }
}

/**
 * Settings Accordion body for managing the ELM327 Bluetooth OBD2 adapter,
 * persistent saved device, auto-connect toggle, and paired devices list.
 */
@Composable
fun ObdAdapterSettingsContent(
    settings: AppSettings,
    obdState: ObdConnectionState,
    pairedDevices: List<PairedBluetoothDevice>,
    onRefreshDevices: () -> Unit,
    onConnectDevice: (PairedBluetoothDevice) -> Unit,
    onConnectSaved: () -> Unit,
    onDisconnect: () -> Unit,
    onForgetSaved: () -> Unit,
    onToggleAutoConnect: (Boolean) -> Unit,
    onPermissionMessage: (String) -> Unit
) {
    val context = LocalContext.current
    var hasPermission by remember {
        mutableStateOf(ObdBluetoothManager.hasRequiredBluetoothPermissions(context))
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { grants ->
        val granted = grants.values.all { it }
        hasPermission = granted
        if (granted) {
            onRefreshDevices()
        } else {
            onPermissionMessage("Bluetooth ნებართვა უარყოფილია — დაწყვილებული მოწყობილობების ნახვა შეუძლებელია.")
        }
    }

    val hasSavedAdapter = settings.savedObdDeviceAddress.isNotBlank()

    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text(
            text = "დაუკავშირეთ ELM327 Bluetooth (SPP) OBD2 ადაპტერი. ერთხელ წარმატებით დაკავშირების შემდეგ მოწყობილობა შეინახება და ავტომატურად დაუკავშირდება ხელახლა არჩევის გარეშე.",
            style = MaterialTheme.typography.bodySmall,
            color = TextSecondary
        )

        // Saved / Active Adapter Status Card
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .testTag("settings_obd_saved_card"),
            shape = RoundedCornerShape(12.dp),
            color = ElevatedSurface,
            border = BorderStroke(
                1.dp,
                if (obdState.isConnected) BenignGreenBorder else BorderSubtle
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
                        imageVector = if (obdState.isConnected) Icons.Filled.BluetoothConnected else Icons.Filled.Bluetooth,
                        contentDescription = "შენახული OBD2 ადაპტერი",
                        tint = if (obdState.isConnected) BenignGreenText else ElectricCyan,
                        modifier = Modifier.size(22.dp)
                    )
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        Text(
                            text = when {
                                obdState.isConnected -> obdState.connectedDeviceName.ifBlank { "ELM327 OBD2" }
                                hasSavedAdapter -> settings.savedObdDeviceName.ifBlank { "შენახული ადაპტერი" }
                                else -> "ადაპტერი არ არის შენახული"
                            },
                            style = MaterialTheme.typography.titleSmall,
                            color = TextPrimary,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = when {
                                obdState.isConnected -> "${obdState.statusMessageKa} • ${obdState.connectedDeviceAddress}"
                                hasSavedAdapter -> "შენახული MAC: ${settings.savedObdDeviceAddress}"
                                else -> "აირჩიეთ დაწყვილებული ELM327 / OBDII მოწყობილობა ქვემოთ"
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = if (obdState.isConnected) BenignGreenText else TextSecondary,
                            fontFamily = if (hasSavedAdapter || obdState.isConnected) FontFamily.Monospace else FontFamily.Default,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                if (!obdState.lastErrorKa.isNullOrBlank()) {
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(8.dp),
                        color = CriticalRedContainer,
                        border = BorderStroke(1.dp, CriticalRedBorder)
                    ) {
                        Text(
                            text = obdState.lastErrorKa,
                            style = MaterialTheme.typography.bodySmall,
                            color = CriticalRedText,
                            modifier = Modifier.padding(8.dp)
                        )
                    }
                }

                if (hasSavedAdapter || obdState.isConnected) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        if (obdState.isConnected) {
                            OutlinedButton(
                                onClick = onDisconnect,
                                enabled = !obdState.isBusy,
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 48.dp)
                                    .testTag("settings_obd_disconnect_button"),
                                border = BorderStroke(1.dp, WarningAmberBorder)
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.LinkOff,
                                    contentDescription = null,
                                    tint = WarningAmberText,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(Modifier.width(6.dp))
                                Text("გათიშვა", color = WarningAmberText, fontSize = 12.5.sp, maxLines = 1, softWrap = false)
                            }
                        } else {
                            Button(
                                onClick = {
                                    if (!ObdBluetoothManager.hasRequiredBluetoothPermissions(context)) {
                                        permissionLauncher.launch(ObdBluetoothManager.requiredBluetoothPermissions())
                                    } else {
                                        onConnectSaved()
                                    }
                                },
                                enabled = !obdState.isBusy,
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 48.dp)
                                    .testTag("settings_obd_connect_saved_button"),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = ElectricCyan,
                                    contentColor = ObsidianBackground
                                )
                            ) {
                                if (obdState.status == ObdConnectionStatus.CONNECTING) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(15.dp),
                                        strokeWidth = 2.dp,
                                        color = ObsidianBackground
                                    )
                                } else {
                                    Icon(Icons.Filled.BluetoothConnected, contentDescription = null, modifier = Modifier.size(16.dp))
                                }
                                Spacer(Modifier.width(6.dp))
                                Text("შეერთება", fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, softWrap = false)
                            }
                        }

                        if (hasSavedAdapter) {
                            OutlinedButton(
                                onClick = onForgetSaved,
                                enabled = !obdState.isBusy,
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 48.dp)
                                    .testTag("settings_obd_forget_button"),
                                border = BorderStroke(1.dp, CriticalRedBorder)
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.BluetoothDisabled,
                                    contentDescription = null,
                                    tint = CriticalRedText,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(Modifier.width(6.dp))
                                Text("დავიწყება", color = CriticalRedText, fontSize = 12.5.sp, maxLines = 1, softWrap = false)
                            }
                        }
                    }
                }
            }
        }

        // Auto-Connect Toggle
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(10.dp),
            color = ElevatedSurface,
            border = BorderStroke(1.dp, BorderSubtle)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(
                    modifier = Modifier.weight(1f).padding(end = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Text(
                        text = "ავტომატური დაკავშირება",
                        style = MaterialTheme.typography.bodyMedium,
                        color = TextPrimary,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        text = "აპის ან სკანერის გახსნისას ავტომატურად დაუკავშირდეს შენახულ ადაპტერს",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary
                    )
                }
                Switch(
                    checked = settings.obdAutoConnect,
                    onCheckedChange = onToggleAutoConnect,
                    modifier = Modifier.testTag("settings_obd_autoconnect_switch"),
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = ObsidianBackground,
                        checkedTrackColor = ElectricCyan
                    )
                )
            }
        }

        // Permission or Paired Devices Section
        if (!hasPermission) {
            Button(
                onClick = {
                    permissionLauncher.launch(ObdBluetoothManager.requiredBluetoothPermissions())
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .testTag("settings_obd_request_permission_button"),
                colors = ButtonDefaults.buttonColors(
                    containerColor = ElectricCyan,
                    contentColor = ObsidianBackground
                )
            ) {
                Icon(Icons.Filled.Bluetooth, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text("Bluetooth ნებართვის მიცემა", fontWeight = FontWeight.Bold)
            }
        } else {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "დაწყვილებული მოწყობილობები (${pairedDevices.size})",
                    style = MaterialTheme.typography.labelLarge,
                    color = TextPrimary,
                    fontWeight = FontWeight.SemiBold
                )
                IconButton(
                    onClick = onRefreshDevices,
                    enabled = !obdState.isBusy,
                    modifier = Modifier.testTag("settings_obd_refresh_devices_button")
                ) {
                    Icon(
                        imageVector = Icons.Filled.Refresh,
                        contentDescription = "მოწყობილობების განახლება",
                        tint = ElectricCyan,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }

            if (pairedDevices.isEmpty()) {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(10.dp),
                    color = ElevatedSurface,
                    border = BorderStroke(1.dp, BorderSubtle)
                ) {
                    Text(
                        text = "დაწყვილებული Bluetooth მოწყობილობები ვერ მოიძებნა. ჯერ ჩართეთ Bluetooth და დააწყვილეთ ELM327 / OBDII ადაპტერი ტელეფონის სისტემურ პარამეტრებში (PIN: 1234 ან 0000).",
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
                    pairedDevices.forEach { device ->
                        val isCurrentlyConnected = obdState.isConnected &&
                            obdState.connectedDeviceAddress.equals(device.address, ignoreCase = true)
                        val isSaved = settings.savedObdDeviceAddress.equals(device.address, ignoreCase = true)
                        PairedObdDeviceRow(
                            device = device,
                            isConnected = isCurrentlyConnected,
                            isSaved = isSaved,
                            isBusy = obdState.isBusy,
                            onClick = { onConnectDevice(device) }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ObdDevicePickerDialog(
    obdState: ObdConnectionState,
    savedAddress: String,
    pairedDevices: List<PairedBluetoothDevice>,
    onRefresh: () -> Unit,
    onSelectDevice: (PairedBluetoothDevice) -> Unit,
    onDisconnect: () -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = CardSurface,
        title = {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "OBD2 ადაპტერის არჩევა",
                    style = MaterialTheme.typography.titleMedium,
                    color = TextPrimary,
                    fontWeight = FontWeight.Bold
                )
                IconButton(onClick = onRefresh) {
                    Icon(
                        imageVector = Icons.Filled.Refresh,
                        contentDescription = "სიის განახლება",
                        tint = ElectricCyan
                    )
                }
            }
        },
        text = {
            if (pairedDevices.isEmpty()) {
                Text(
                    text = "დაწყვილებული Bluetooth მოწყობილობები არ ჩანს. ჩართეთ Bluetooth და დააწყვილეთ ELM327 / OBDII ადაპტერი Android-ის Bluetooth პარამეტრებში.",
                    style = MaterialTheme.typography.bodySmall,
                    color = TextSecondary
                )
            } else {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 340.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(pairedDevices, key = { it.address }) { device ->
                        val isConnected = obdState.isConnected &&
                            obdState.connectedDeviceAddress.equals(device.address, ignoreCase = true)
                        val isSaved = savedAddress.equals(device.address, ignoreCase = true)
                        PairedObdDeviceRow(
                            device = device,
                            isConnected = isConnected,
                            isSaved = isSaved,
                            isBusy = obdState.isBusy,
                            onClick = { onSelectDevice(device) }
                        )
                    }
                }
            }
        },
        confirmButton = {
            if (obdState.isConnected) {
                TextButton(
                    onClick = onDisconnect,
                    modifier = Modifier.heightIn(min = 48.dp)
                ) {
                    Text("გათიშვა", color = WarningAmberText)
                }
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier.heightIn(min = 48.dp)
            ) {
                Text("დახურვა", color = TextSecondary)
            }
        }
    )
}

@Composable
private fun PairedObdDeviceRow(
    device: PairedBluetoothDevice,
    isConnected: Boolean,
    isSaved: Boolean,
    isBusy: Boolean,
    onClick: () -> Unit
) {
    val borderColor = when {
        isConnected -> BenignGreenBorder
        device.isLikelyObdAdapter -> ElectricCyan.copy(alpha = 0.55f)
        else -> BorderSubtle
    }
    val containerColor = when {
        isConnected -> BenignGreenContainer.copy(alpha = 0.55f)
        device.isLikelyObdAdapter -> ElectricCyanContainer.copy(alpha = 0.35f)
        else -> ElevatedSurface
    }

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .clip(RoundedCornerShape(10.dp))
            .clickable(enabled = !isBusy, onClick = onClick)
            .testTag("obd_device_row_${device.address}"),
        shape = RoundedCornerShape(10.dp),
        color = containerColor,
        border = BorderStroke(1.dp, borderColor)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Icon(
                imageVector = if (isConnected) Icons.Filled.BluetoothConnected else Icons.Filled.Bluetooth,
                contentDescription = device.name,
                tint = when {
                    isConnected -> BenignGreenText
                    device.isLikelyObdAdapter -> ElectricCyan
                    else -> TextSecondary
                },
                modifier = Modifier.size(20.dp)
            )
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Text(
                    text = device.name,
                    style = MaterialTheme.typography.bodyMedium,
                    color = TextPrimary,
                    fontWeight = if (device.isLikelyObdAdapter || isConnected) FontWeight.Bold else FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = device.address,
                    style = MaterialTheme.typography.labelSmall,
                    color = TextSecondary,
                    fontFamily = FontFamily.Monospace,
                    maxLines = 1
                )
            }

            when {
                isConnected -> {
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = BenignGreenContainer,
                        border = BorderStroke(1.dp, BenignGreenBorder)
                    ) {
                        Text(
                            text = "აქტიური",
                            style = MaterialTheme.typography.labelSmall,
                            color = BenignGreenText,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                        )
                    }
                }
                device.isLikelyObdAdapter -> {
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = ElectricCyanContainer,
                        border = BorderStroke(1.dp, ElectricCyan.copy(alpha = 0.5f))
                    ) {
                        Text(
                            text = if (isSaved) "OBD2 • შენახული" else "OBD2",
                            style = MaterialTheme.typography.labelSmall,
                            color = ElectricCyan,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                        )
                    }
                }
                isSaved -> {
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = WarningAmberContainer,
                        border = BorderStroke(1.dp, WarningAmberBorder)
                    ) {
                        Text(
                            text = "შენახული",
                            style = MaterialTheme.typography.labelSmall,
                            color = WarningAmberText,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                        )
                    }
                }
            }
        }
    }
}
