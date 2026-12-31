package com.example.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface TScannerDao {
    @Query("SELECT * FROM vehicles ORDER BY updatedAt DESC")
    fun observeAllVehicles(): Flow<List<VehicleEntity>>

    @Query("SELECT * FROM vehicles ORDER BY updatedAt DESC")
    suspend fun getAllVehiclesSnapshot(): List<VehicleEntity>

    @Query("SELECT * FROM vehicles WHERE id = :id LIMIT 1")
    suspend fun getVehicleById(id: Long): VehicleEntity?

    @Query("SELECT * FROM vehicles WHERE vin = :vin LIMIT 1")
    suspend fun getVehicleByVin(vin: String): VehicleEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertVehicle(vehicle: VehicleEntity): Long

    @Update
    suspend fun updateVehicle(vehicle: VehicleEntity)

    @Query("UPDATE vehicles SET ignoredCodesJson = :ignoredCodesJson, updatedAt = :updatedAt WHERE id = :vehicleId")
    suspend fun updateIgnoredCodes(vehicleId: Long, ignoredCodesJson: String, updatedAt: Long = System.currentTimeMillis())

    @Query("DELETE FROM vehicles WHERE id = :vehicleId")
    suspend fun deleteVehicleById(vehicleId: Long)

    @Query("SELECT * FROM diagnostic_scans ORDER BY timestamp DESC")
    fun observeAllScans(): Flow<List<DiagnosticScanEntity>>

    @Query("SELECT * FROM diagnostic_scans ORDER BY timestamp DESC")
    suspend fun getAllScansSnapshot(): List<DiagnosticScanEntity>

    @Query("SELECT * FROM diagnostic_scans WHERE vehicleId = :vehicleId ORDER BY timestamp DESC")
    fun observeScansForVehicle(vehicleId: Long): Flow<List<DiagnosticScanEntity>>

    @Query("SELECT * FROM diagnostic_scans WHERE vehicleId = :vehicleId ORDER BY timestamp DESC LIMIT 1")
    suspend fun getLatestScanForVehicle(vehicleId: Long): DiagnosticScanEntity?

    @Query("SELECT * FROM diagnostic_scans WHERE id = :scanId LIMIT 1")
    suspend fun getScanById(scanId: Long): DiagnosticScanEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertScan(scan: DiagnosticScanEntity): Long

    @Query("UPDATE diagnostic_scans SET status = :status WHERE id = :scanId")
    suspend fun updateScanStatus(scanId: Long, status: String)

    @Query("UPDATE diagnostic_scans SET followUpsJson = :followUpsJson WHERE id = :scanId")
    suspend fun updateScanFollowUps(scanId: Long, followUpsJson: String)

    @Query("DELETE FROM diagnostic_scans WHERE id = :scanId")
    suspend fun deleteScanById(scanId: Long)
}
