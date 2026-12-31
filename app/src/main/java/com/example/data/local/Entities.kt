package com.example.data.local

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import com.example.data.model.DiagnosticJsonCodec
import com.example.data.model.FollowUpEntry
import com.example.data.model.ScanStatus

@Entity(
    tableName = "vehicles",
    indices = [Index(value = ["vin"], unique = true)]
)
data class VehicleEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val vin: String,
    val customName: String,
    val model: String,
    val year: String,
    val trim: String,
    val drivetrain: String,
    val heatPump: String,
    val hvBatteryType: String,
    val lvBatteryType: String,
    val factory: String = "",
    val ignoredCodesJson: String = "[]",
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis()
) {
    fun ignoredCodes(): List<String> = DiagnosticJsonCodec.decodeStringList(ignoredCodesJson)
}

@Entity(
    tableName = "diagnostic_scans",
    foreignKeys = [
        ForeignKey(
            entity = VehicleEntity::class,
            parentColumns = ["id"],
            childColumns = ["vehicleId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index(value = ["vehicleId"]), Index(value = ["vin"])]
)
data class DiagnosticScanEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val vehicleId: Long,
    val vin: String,
    val timestamp: Long = System.currentTimeMillis(),
    val manualCodes: String = "",
    val userNotes: String = "",
    val photoPathsJson: String = "[]",
    val analysisJson: String,
    val status: String = ScanStatus.OBSERVED.storageKey,
    val followUpsJson: String = "[]"
) {
    fun photoPaths(): List<String> = DiagnosticJsonCodec.decodeStringList(photoPathsJson)
    fun scanStatus(): ScanStatus = ScanStatus.fromKey(status)
    fun followUps(): List<FollowUpEntry> = DiagnosticJsonCodec.decodeFollowUps(followUpsJson)
}
