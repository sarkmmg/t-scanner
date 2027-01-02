package com.example.data.obd

import android.Manifest
import android.annotation.SuppressLint
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothSocket
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.util.Log
import androidx.core.content.ContextCompat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.util.UUID

private const val TAG = "ObdBluetoothManager"

data class PairedBluetoothDevice(
    val name: String,
    val address: String,
    val isLikelyObdAdapter: Boolean
)

enum class ObdConnectionStatus {
    DISCONNECTED,
    CONNECTING,
    CONNECTED,
    READING,
    CLEARING,
    ERROR
}

data class ObdConnectionState(
    val status: ObdConnectionStatus = ObdConnectionStatus.DISCONNECTED,
    val connectedDeviceName: String = "",
    val connectedDeviceAddress: String = "",
    val statusMessageKa: String = "OBD2 გათიშულია",
    val lastReadStoredCodes: List<String> = emptyList(),
    val lastReadPendingCodes: List<String> = emptyList(),
    val lastErrorKa: String? = null
) {
    val isConnected: Boolean
        get() = status == ObdConnectionStatus.CONNECTED ||
            status == ObdConnectionStatus.READING ||
            status == ObdConnectionStatus.CLEARING

    val isBusy: Boolean
        get() = status == ObdConnectionStatus.CONNECTING ||
            status == ObdConnectionStatus.READING ||
            status == ObdConnectionStatus.CLEARING
}

data class ObdDtcReadResult(
    val storedCodes: List<String>,
    val pendingCodes: List<String>,
    val rawResponses: List<String> = emptyList()
) {
    val allUniqueCodes: List<String>
        get() = (storedCodes + pendingCodes).distinct()
}

class ObdBluetoothManager(private val appContext: Context) {

    private val ioMutex = Mutex()

    private val _state = MutableStateFlow(ObdConnectionState())
    val state: StateFlow<ObdConnectionState> = _state.asStateFlow()

    @Volatile
    private var socket: BluetoothSocket? = null

    @Volatile
    private var inputStream: InputStream? = null

    @Volatile
    private var outputStream: OutputStream? = null

    @Volatile
    private var isCanIsoTpMode: Boolean = false

    @Volatile
    private var activeCanTxHeader: String? = null

    @Volatile
    private var activeCanRxFilter: String? = null

    private fun getBluetoothAdapter(): BluetoothAdapter? {
        val manager = appContext.getSystemService(BluetoothManager::class.java)
        return manager?.adapter
    }

    fun isBluetoothSupported(): Boolean = getBluetoothAdapter() != null

    fun isBluetoothEnabled(): Boolean = getBluetoothAdapter()?.isEnabled == true

    fun hasRequiredPermissions(): Boolean = hasRequiredBluetoothPermissions(appContext)

    @SuppressLint("MissingPermission")
    fun getPairedDevices(): List<PairedBluetoothDevice> {
        if (!hasRequiredPermissions()) return emptyList()
        val adapter = getBluetoothAdapter() ?: return emptyList()
        if (!adapter.isEnabled) return emptyList()

        return runCatching {
            adapter.bondedDevices.orEmpty().map { device ->
                val displayName = device.name?.trim().takeIf { !it.isNullOrBlank() } ?: "უცნობი მოწყობილობა"
                val address = device.address.orEmpty()
                PairedBluetoothDevice(
                    name = displayName,
                    address = address,
                    isLikelyObdAdapter = isLikelyObdAdapterName(displayName)
                )
            }.sortedWith(
                compareByDescending<PairedBluetoothDevice> { it.isLikelyObdAdapter }
                    .thenBy { it.name.lowercase() }
            )
        }.getOrElse { err ->
            Log.w(TAG, "Failed to query bonded Bluetooth devices: ${err.message}")
            emptyList()
        }
    }

    @SuppressLint("MissingPermission")
    suspend fun connect(
        address: String,
        fallbackName: String = "",
        silentOnFailure: Boolean = false
    ): Result<PairedBluetoothDevice> = ioMutex.withLock {
        withContext(Dispatchers.IO) {
            val cleanAddress = address.trim()
            if (cleanAddress.isBlank()) {
                val msg = "OBD2 ადაპტერის MAC მისამართი ცარიელია."
                if (!silentOnFailure) {
                    _state.value = ObdConnectionState(
                        status = ObdConnectionStatus.ERROR,
                        statusMessageKa = "კავშირის შეცდომა",
                        lastErrorKa = msg
                    )
                }
                return@withContext Result.failure(IllegalArgumentException(msg))
            }

            if (!hasRequiredPermissions()) {
                val msg = "Bluetooth-თან დასაკავშირებლად საჭიროა ნებართვა."
                if (!silentOnFailure) {
                    _state.value = ObdConnectionState(
                        status = ObdConnectionStatus.ERROR,
                        statusMessageKa = "ნებართვა საჭიროა",
                        lastErrorKa = msg
                    )
                }
                return@withContext Result.failure(SecurityException(msg))
            }

            val adapter = getBluetoothAdapter()
            if (adapter == null) {
                val msg = "ამ მოწყობილობას Bluetooth მხარდაჭერა არ აქვს."
                if (!silentOnFailure) {
                    _state.value = ObdConnectionState(
                        status = ObdConnectionStatus.ERROR,
                        statusMessageKa = "Bluetooth მიუწვდომელია",
                        lastErrorKa = msg
                    )
                }
                return@withContext Result.failure(IllegalStateException(msg))
            }

            if (!adapter.isEnabled) {
                val msg = "ჩართეთ Bluetooth და სცადეთ ხელახლა."
                if (!silentOnFailure) {
                    _state.value = ObdConnectionState(
                        status = ObdConnectionStatus.DISCONNECTED,
                        statusMessageKa = "Bluetooth გამორთულია",
                        lastErrorKa = msg
                    )
                }
                return@withContext Result.failure(IllegalStateException(msg))
            }

            // Already connected to the exact same adapter
            if (socket?.isConnected == true &&
                _state.value.connectedDeviceAddress.equals(cleanAddress, ignoreCase = true)
            ) {
                val resolvedName = _state.value.connectedDeviceName.ifBlank { fallbackName.ifBlank { cleanAddress } }
                return@withContext Result.success(
                    PairedBluetoothDevice(
                        name = resolvedName,
                        address = cleanAddress,
                        isLikelyObdAdapter = isLikelyObdAdapterName(resolvedName)
                    )
                )
            }

            closeSocketQuietly()

            val btDevice: BluetoothDevice = runCatching {
                adapter.getRemoteDevice(cleanAddress)
            }.getOrElse {
                val msg = "არასწორი Bluetooth მისამართი: $cleanAddress"
                if (!silentOnFailure) {
                    _state.value = ObdConnectionState(
                        status = ObdConnectionStatus.ERROR,
                        statusMessageKa = "არასწორი მოწყობილობა",
                        lastErrorKa = msg
                    )
                }
                return@withContext Result.failure(IllegalArgumentException(msg))
            }

            val deviceName = btDevice.name?.trim().takeIf { !it.isNullOrBlank() }
                ?: fallbackName.trim().ifBlank { cleanAddress }

            _state.value = ObdConnectionState(
                status = ObdConnectionStatus.CONNECTING,
                connectedDeviceName = deviceName,
                connectedDeviceAddress = cleanAddress,
                statusMessageKa = "უკავშირდება $deviceName..."
            )

            runCatching {
                adapter.cancelDiscovery()
            }

            val connectAttempt = runCatching {
                withTimeout(CONNECT_TIMEOUT_MS) {
                    val connectedSocket = openRfcommSocket(btDevice)
                    socket = connectedSocket
                    inputStream = connectedSocket.inputStream
                    outputStream = connectedSocket.outputStream

                    // Initialize ELM327 right away to verify live SPP channel
                    initializeElm327Locked()
                }
            }

            connectAttempt.fold(
                onSuccess = {
                    val paired = PairedBluetoothDevice(
                        name = deviceName,
                        address = cleanAddress,
                        isLikelyObdAdapter = isLikelyObdAdapterName(deviceName)
                    )
                    _state.value = ObdConnectionState(
                        status = ObdConnectionStatus.CONNECTED,
                        connectedDeviceName = deviceName,
                        connectedDeviceAddress = cleanAddress,
                        statusMessageKa = "OBD2 დაკავშირებულია ($deviceName)",
                        lastErrorKa = null
                    )
                    Result.success(paired)
                },
                onFailure = { err ->
                    closeSocketQuietly()
                    val msg = mapBluetoothErrorKa(err, deviceName)
                    _state.value = if (silentOnFailure) {
                        ObdConnectionState(
                            status = ObdConnectionStatus.DISCONNECTED,
                            statusMessageKa = "OBD2 გათიშულია"
                        )
                    } else {
                        ObdConnectionState(
                            status = ObdConnectionStatus.ERROR,
                            statusMessageKa = "OBD2 გათიშულია",
                            lastErrorKa = msg
                        )
                    }
                    Result.failure(IOException(msg, err))
                }
            )
        }
    }

    suspend fun readDtcs(): Result<ObdDtcReadResult> = ioMutex.withLock {
        withContext(Dispatchers.IO) {
            if (socket?.isConnected != true || inputStream == null || outputStream == null) {
                val msg = "OBD2 ადაპტერი არ არის დაკავშირებული."
                _state.value = _state.value.copy(
                    status = ObdConnectionStatus.DISCONNECTED,
                    statusMessageKa = "OBD2 გათიშულია",
                    lastErrorKa = msg
                )
                return@withContext Result.failure(IllegalStateException(msg))
            }

            val prevName = _state.value.connectedDeviceName
            val prevAddr = _state.value.connectedDeviceAddress
            _state.value = _state.value.copy(
                status = ObdConnectionStatus.READING,
                statusMessageKa = "იკითხება OBD2 კოდები...",
                lastErrorKa = null
            )

            runCatching {
                initializeElm327Locked()

                val rawStored = sendCommandLocked("03", COMMAND_TIMEOUT_MS)
                checkForCriticalObdError(rawStored)

                val rawPending = runCatching {
                    sendCommandLocked("07", COMMAND_TIMEOUT_MS)
                }.getOrDefault("")

                val storedCodes = parseDtcResponse(rawStored, expectedResponseByte = "43")
                val pendingCodes = parseDtcResponse(rawPending, expectedResponseByte = "47")
                    .filterNot { it in storedCodes }

                ObdDtcReadResult(
                    storedCodes = storedCodes,
                    pendingCodes = pendingCodes,
                    rawResponses = listOf(rawStored, rawPending).filter { it.isNotBlank() }
                )
            }.fold(
                onSuccess = { result ->
                    val count = result.allUniqueCodes.size
                    _state.value = ObdConnectionState(
                        status = ObdConnectionStatus.CONNECTED,
                        connectedDeviceName = prevName,
                        connectedDeviceAddress = prevAddr,
                        statusMessageKa = if (count > 0) {
                            "წაკითხულია $count კოდი ($prevName)"
                        } else {
                            "შეცდომები არ მოიძებნა ($prevName)"
                        },
                        lastReadStoredCodes = result.storedCodes,
                        lastReadPendingCodes = result.pendingCodes,
                        lastErrorKa = null
                    )
                    Result.success(result)
                },
                onFailure = { err ->
                    val stillConnected = socket?.isConnected == true
                    val msg = err.localizedMessage?.takeIf { it.isNotBlank() }
                        ?: "OBD2 კოდების წაკითხვა ვერ მოხერხდა."
                    if (!stillConnected) {
                        closeSocketQuietly()
                    }
                    _state.value = _state.value.copy(
                        status = if (stillConnected) ObdConnectionStatus.CONNECTED else ObdConnectionStatus.ERROR,
                        statusMessageKa = if (stillConnected) "OBD2 დაკავშირებულია ($prevName)" else "კავშირი გაწყდა",
                        lastErrorKa = msg
                    )
                    Result.failure(IOException(msg, err))
                }
            )
        }
    }

    suspend fun clearDtcs(): Result<String> = ioMutex.withLock {
        withContext(Dispatchers.IO) {
            if (socket?.isConnected != true || inputStream == null || outputStream == null) {
                val msg = "OBD2 ადაპტერი არ არის დაკავშირებული."
                return@withContext Result.failure(IllegalStateException(msg))
            }

            val prevName = _state.value.connectedDeviceName
            val prevAddr = _state.value.connectedDeviceAddress
            _state.value = _state.value.copy(
                status = ObdConnectionStatus.CLEARING,
                statusMessageKa = "იშლება შეცდომის კოდები...",
                lastErrorKa = null
            )

            runCatching {
                if (isCanIsoTpMode) {
                    initializeElm327Locked()
                }
                val raw = sendCommandLocked("04", COMMAND_TIMEOUT_MS)
                checkForCriticalObdError(raw)
                val upper = raw.uppercase().replace(" ", "")
                if (upper.contains("ERROR") || upper.contains("?")) {
                    throw IOException("ადაპტერმა უარყო წაშლის ბრძანება ($raw). დარწმუნდით, რომ ზამოკი ჩართულია.")
                }
                raw
            }.fold(
                onSuccess = {
                    _state.value = ObdConnectionState(
                        status = ObdConnectionStatus.CONNECTED,
                        connectedDeviceName = prevName,
                        connectedDeviceAddress = prevAddr,
                        statusMessageKa = "კოდები წაიშალა ($prevName)",
                        lastReadStoredCodes = emptyList(),
                        lastReadPendingCodes = emptyList(),
                        lastErrorKa = null
                    )
                    Result.success("OBD2 შეცდომის კოდები წარმატებით წაიშალა (Mode 04).")
                },
                onFailure = { err ->
                    val stillConnected = socket?.isConnected == true
                    val msg = err.localizedMessage?.takeIf { it.isNotBlank() }
                        ?: "კოდების წაშლა ვერ მოხერხდა."
                    if (!stillConnected) closeSocketQuietly()
                    _state.value = _state.value.copy(
                        status = if (stillConnected) ObdConnectionStatus.CONNECTED else ObdConnectionStatus.ERROR,
                        statusMessageKa = if (stillConnected) "OBD2 დაკავშირებულია ($prevName)" else "კავშირი გაწყდა",
                        lastErrorKa = msg
                    )
                    Result.failure(IOException(msg, err))
                }
            )
        }
    }

    suspend fun disconnect() = ioMutex.withLock {
        withContext(Dispatchers.IO) {
            closeSocketQuietly()
            _state.value = ObdConnectionState(
                status = ObdConnectionStatus.DISCONNECTED,
                statusMessageKa = "OBD2 გათიშულია"
            )
        }
    }

    fun release() {
        closeSocketQuietly()
    }

    @SuppressLint("MissingPermission")
    private fun openRfcommSocket(device: BluetoothDevice): BluetoothSocket {
        return try {
            val secure = device.createRfcommSocketToServiceRecord(SPP_UUID)
            secure.connect()
            secure
        } catch (primaryErr: Exception) {
            Log.w(TAG, "Secure RFCOMM connect failed, trying insecure fallback: ${primaryErr.message}")
            val insecure = device.createInsecureRfcommSocketToServiceRecord(SPP_UUID)
            insecure.connect()
            insecure
        }
    }

    /**
     * Initializes ELM327 specifically for Toyota / Lexus ISO 15765-4 CAN (11-bit, 500 kbit/s)
     * with ISO-TP multi-frame auto-formatting (`ATCAF1`) and CAN response headers (`ATH1`).
     * All AT commands execute strictly sequentially under [ioMutex].
     */
    suspend fun initializeCanIsoTpSession(): Result<Unit> = ioMutex.withLock {
        withContext(Dispatchers.IO) {
            if (socket?.isConnected != true || inputStream == null || outputStream == null) {
                val msg = "OBD2 ადაპტერი არ არის დაკავშირებული."
                return@withContext Result.failure(IllegalStateException(msg))
            }

            runCatching {
                sendCommandLocked("ATZ", ATZ_TIMEOUT_MS)
                delay(250L)
                sendCommandLocked("ATE0", INIT_CMD_TIMEOUT_MS)
                sendCommandLocked("ATL0", INIT_CMD_TIMEOUT_MS)
                sendCommandLocked("ATS0", INIT_CMD_TIMEOUT_MS)
                sendCommandLocked("ATH1", INIT_CMD_TIMEOUT_MS)
                sendCommandLocked("ATCAF1", INIT_CMD_TIMEOUT_MS)
                sendCommandLocked("ATAT1", INIT_CMD_TIMEOUT_MS)
                sendCommandLocked("ATSP6", INIT_CMD_TIMEOUT_MS)
                isCanIsoTpMode = true
                activeCanTxHeader = null
                activeCanRxFilter = null
            }.onFailure { err ->
                if (socket?.isConnected != true) {
                    closeSocketQuietly()
                    _state.value = _state.value.copy(
                        status = ObdConnectionStatus.ERROR,
                        statusMessageKa = "კავშირი გაწყდა",
                        lastErrorKa = err.localizedMessage ?: "CAN ინიციალიზაცია ვერ მოხერხდა"
                    )
                }
            }
        }
    }

    /**
     * Executes one full CAN command exchange (`ATSH` -> `ATCRA` -> request -> read until `>`)
     * sequentially under [ioMutex]. Avoids redundant header/filter AT writes when consecutive
     * commands target the same ECU.
     */
    suspend fun executeCanCommand(
        txHeader: String,
        rxFilter: String,
        requestHex: String,
        timeoutMs: Long = CAN_COMMAND_TIMEOUT_MS
    ): Result<String> = ioMutex.withLock {
        withContext(Dispatchers.IO) {
            if (socket?.isConnected != true || inputStream == null || outputStream == null) {
                return@withContext Result.failure(IllegalStateException("OBD2 ადაპტერი არ არის დაკავშირებული."))
            }

            val cleanTx = txHeader.trim().uppercase()
            val cleanRx = rxFilter.trim().uppercase()
            val cleanReq = requestHex.trim().uppercase()

            runCatching {
                if (!isCanIsoTpMode) {
                    sendCommandLocked("ATE0", INIT_CMD_TIMEOUT_MS)
                    sendCommandLocked("ATL0", INIT_CMD_TIMEOUT_MS)
                    sendCommandLocked("ATS0", INIT_CMD_TIMEOUT_MS)
                    sendCommandLocked("ATH1", INIT_CMD_TIMEOUT_MS)
                    sendCommandLocked("ATCAF1", INIT_CMD_TIMEOUT_MS)
                    sendCommandLocked("ATAT1", INIT_CMD_TIMEOUT_MS)
                    sendCommandLocked("ATSP6", INIT_CMD_TIMEOUT_MS)
                    isCanIsoTpMode = true
                    activeCanTxHeader = null
                    activeCanRxFilter = null
                }

                if (activeCanTxHeader != cleanTx) {
                    sendCommandLocked("ATSH$cleanTx", INIT_CMD_TIMEOUT_MS)
                    activeCanTxHeader = cleanTx
                }
                if (activeCanRxFilter != cleanRx) {
                    sendCommandLocked("ATCRA$cleanRx", INIT_CMD_TIMEOUT_MS)
                    activeCanRxFilter = cleanRx
                }

                val raw = sendCommandLocked(cleanReq, timeoutMs)
                checkForCriticalObdError(raw)
                raw
            }.onFailure { err ->
                if (socket?.isConnected != true) {
                    closeSocketQuietly()
                    _state.value = _state.value.copy(
                        status = ObdConnectionStatus.ERROR,
                        statusMessageKa = "კავშირი გაწყდა",
                        lastErrorKa = err.localizedMessage ?: "CAN მოთხოვნა ვერ შესრულდა"
                    )
                }
            }
        }
    }

    /**
     * Sends UDS TesterPresent (`3E00`) to keep the Toyota / Lexus HV diagnostic session active.
     */
    suspend fun sendKeepAlive(txHeader: String, rxFilter: String): Result<String> =
        executeCanCommand(
            txHeader = txHeader,
            rxFilter = rxFilter,
            requestHex = "3E00",
            timeoutMs = INIT_CMD_TIMEOUT_MS
        )

    private suspend fun initializeElm327Locked() {
        // Standard ELM327 initialization sequence: Reset, Echo Off, Linefeeds Off, Spaces Off, Headers Off, Auto Protocol
        sendCommandLocked("ATZ", ATZ_TIMEOUT_MS)
        delay(250L)
        sendCommandLocked("ATE0", INIT_CMD_TIMEOUT_MS)
        sendCommandLocked("ATL0", INIT_CMD_TIMEOUT_MS)
        sendCommandLocked("ATS0", INIT_CMD_TIMEOUT_MS)
        sendCommandLocked("ATH0", INIT_CMD_TIMEOUT_MS)
        sendCommandLocked("ATSP0", INIT_CMD_TIMEOUT_MS)
        isCanIsoTpMode = false
        activeCanTxHeader = null
        activeCanRxFilter = null
    }

    private suspend fun sendCommandLocked(command: String, timeoutMs: Long): String {
        val out = outputStream ?: throw IOException("OBD2 არხი დახურულია.")
        val inp = inputStream ?: throw IOException("OBD2 არხი დახურულია.")

        // Drain any leftover bytes in the buffer before sending
        while (inp.available() > 0) {
            inp.read()
        }

        val payload = "${command.trim()}\r".toByteArray(Charsets.US_ASCII)
        out.write(payload)
        out.flush()

        return withTimeout(timeoutMs) {
            val sb = StringBuilder()
            val buf = ByteArray(256)
            while (true) {
                if (inp.available() > 0) {
                    val read = inp.read(buf)
                    if (read == -1) throw IOException("OBD2 კავშირი გაწყდა.")
                    val chunk = String(buf, 0, read, Charsets.US_ASCII)
                    sb.append(chunk)
                    if (sb.indexOf('>') >= 0) break
                } else {
                    delay(25L)
                }
            }
            sb.toString()
                .replace("\r", "\n")
                .replace(">", "")
                .trim()
        }
    }

    private fun checkForCriticalObdError(rawResponse: String) {
        val upper = rawResponse.uppercase()
        when {
            upper.contains("UNABLE TO CONNECT") -> {
                throw IOException("მანქანის ECU-სთან დაკავშირება ვერ მოხერხდა (UNABLE TO CONNECT). დარწმუნდით, რომ ზამოკი ჩართულია.")
            }
            upper.contains("BUS INIT") && upper.contains("ERROR") -> {
                throw IOException("ავტომობილის პროტოკოლთან კავშირის შეცდომა (BUS INIT ERROR). შეამოწმეთ ზამოკი და OBD2 შტეკერი.")
            }
            upper.contains("CAN ERROR") -> {
                throw IOException("CAN ქსელის შეცდომა (CAN ERROR). გამორთეთ და თავიდან შეაერთეთ ადაპტერი.")
            }
        }
    }

    private fun mapBluetoothErrorKa(err: Throwable, deviceName: String): String {
        val raw = err.message.orEmpty().lowercase()
        return when {
            err is kotlinx.coroutines.TimeoutCancellationException ->
                "კავშირის დრო ამოიწურა ($deviceName). შეამოწმეთ, ჩართულია თუ არა ადაპტერი და ზამოკი."
            raw.contains("permission") || err is SecurityException ->
                "Bluetooth ნებართვა არ არის მინიჭებული."
            raw.contains("read failed") || raw.contains("socket might closed") || raw.contains("connection refused") ->
                "„$deviceName“-თან დაკავშირება ვერ მოხერხდა. შეამოწმეთ, ჩართულია თუ არა OBD2 ადაპტერი მანქანაში."
            else ->
                "OBD2 კავშირის შეცდომა ($deviceName): ${err.localizedMessage ?: "უცნობი შეცდომა"}"
        }
    }

    private fun closeSocketQuietly() {
        runCatching { inputStream?.close() }
        runCatching { outputStream?.close() }
        runCatching { socket?.close() }
        inputStream = null
        outputStream = null
        socket = null
        isCanIsoTpMode = false
        activeCanTxHeader = null
        activeCanRxFilter = null
    }

    companion object {
        private val SPP_UUID: UUID = UUID.fromString("00001101-0000-1000-8000-00805F9B34FB")
        private const val CONNECT_TIMEOUT_MS = 10_000L
        private const val ATZ_TIMEOUT_MS = 4_500L
        private const val INIT_CMD_TIMEOUT_MS = 2_500L
        private const val CAN_COMMAND_TIMEOUT_MS = 4_500L
        private const val COMMAND_TIMEOUT_MS = 8_000L

        private val LIKELY_OBD_KEYWORDS = listOf(
            "OBD", "ELM", "V-LINK", "VLINK", "KONNWEI", "VEEPEAK",
            "CARISTA", "BAFX", "SCANTOOL", "NEXAS", "ANCEL", "AUTEL",
            "VGATE", "ICAR", "MUCAR", "THINKDIAG", "DIAG"
        )

        private val DTC_PREFIXES = charArrayOf('P', 'C', 'B', 'U')
        private val ISO_TP_LINE_REGEX = Regex("""^[0-9A-F]:(.*)$""")
        private val HEX_ONLY_REGEX = Regex("""^[0-9A-F]+$""")

        fun requiredBluetoothPermissions(): Array<String> =
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                arrayOf(
                    Manifest.permission.BLUETOOTH_CONNECT,
                    Manifest.permission.BLUETOOTH_SCAN
                )
            } else {
                arrayOf(Manifest.permission.ACCESS_FINE_LOCATION)
            }

        fun hasRequiredBluetoothPermissions(context: Context): Boolean =
            requiredBluetoothPermissions().all { perm ->
                ContextCompat.checkSelfPermission(context, perm) == PackageManager.PERMISSION_GRANTED
            }

        fun isLikelyObdAdapterName(name: String): Boolean {
            val upper = name.trim().uppercase()
            if (upper.isBlank()) return false
            return LIKELY_OBD_KEYWORDS.any { keyword -> upper.contains(keyword) }
        }

        /**
         * Parses raw ELM327 responses for Mode 03 (expectedResponseByte = "43") or
         * Mode 07 (expectedResponseByte = "47") across both CAN ISO 15765-4
         * (single-frame and multi-frame `0:`/`1:` ISO-TP) and legacy K-Line / J1850 frames.
         */
        fun parseDtcResponse(rawResponse: String, expectedResponseByte: String = "43"): List<String> {
            if (rawResponse.isBlank()) return emptyList()
            val expected = expectedResponseByte.trim().uppercase()
            val lines = rawResponse
                .replace("\r", "\n")
                .lines()
                .map { it.trim().uppercase() }
                .filter { line ->
                    line.isNotBlank() &&
                        !line.contains("SEARCHING") &&
                        !line.contains("NO DATA") &&
                        !line.contains("STOPPED") &&
                        !line.contains("OK") &&
                        !line.startsWith("AT") &&
                        line != "03" &&
                        line != "07"
                }

            if (lines.isEmpty()) return emptyList()

            val results = LinkedHashSet<String>()

            // Detect multi-frame ISO-TP CAN response (e.g. "00A", "0:430401710300", "1:4120C1000000")
            val isoTpPayloads = lines.mapNotNull { line ->
                val compact = line.replace(" ", "")
                ISO_TP_LINE_REGEX.matchEntire(compact)?.groupValues?.get(1)
            }

            if (isoTpPayloads.isNotEmpty()) {
                val joined = isoTpPayloads.joinToString("")
                parseHexPayload(joined, expected, isCanFrame = true, dest = results)
                return results.toList()
            }

            // Single-frame CAN or multi-ECU legacy lines
            var sawCanLengthHeader = false
            lines.forEach { line ->
                val compact = line.replace(" ", "")
                if (!HEX_ONLY_REGEX.matches(compact)) return@forEach
                // 3-char hex line (e.g. "00A") is an ISO-TP total byte count header
                if (compact.length == 3) {
                    sawCanLengthHeader = true
                    return@forEach
                }
                parseHexPayload(compact, expected, isCanFrame = sawCanLengthHeader, dest = results)
            }

            return results.toList()
        }

        private fun parseHexPayload(
            compactHex: String,
            expectedResponseByte: String,
            isCanFrame: Boolean,
            dest: MutableSet<String>
        ) {
            val headerIdx = compactHex.indexOf(expectedResponseByte)
            if (headerIdx < 0) return

            val afterHeader = compactHex.substring(headerIdx + expectedResponseByte.length)
            if (afterHeader.length < 4) return

            val bytes = afterHeader.chunked(2)
                .filter { it.length == 2 }
                .mapNotNull { it.toIntOrNull(16) }

            if (bytes.isEmpty()) return

            // In CAN (ISO 15765-4), the byte immediately after 43/47 is the DTC count byte.
            // Detect via explicit CAN frame flag OR odd number of payload bytes (1 count byte + 2*N DTC bytes).
            val hasCountByte = isCanFrame || (bytes.size % 2 == 1)
            val startIndex = if (hasCountByte) 1 else 0
            val maxPairs = if (hasCountByte) bytes[0].coerceAtLeast(0) else Int.MAX_VALUE

            var parsedPairs = 0
            var i = startIndex
            while (i + 1 < bytes.size && parsedPairs < maxPairs) {
                val high = bytes[i]
                val low = bytes[i + 1]
                val dtc = decodeHexPairToDtc(high, low)
                if (dtc != null) {
                    dest.add(dtc)
                    parsedPairs++
                } else if (high == 0 && low == 0) {
                    // 0000 padding
                }
                i += 2
            }
        }

        fun decodeHexPairToDtc(highByte: Int, lowByte: Int): String? {
            if (highByte == 0 && lowByte == 0) return null
            val prefixIndex = (highByte shr 6) and 0x03
            val prefix = DTC_PREFIXES[prefixIndex]
            val d1 = (highByte shr 4) and 0x03
            val d2 = highByte and 0x0F
            val d3 = (lowByte shr 4) and 0x0F
            val d4 = lowByte and 0x0F
            return String.format(
                java.util.Locale.US,
                "%c%d%X%X%X",
                prefix,
                d1,
                d2,
                d3,
                d4
            )
        }
    }
}
