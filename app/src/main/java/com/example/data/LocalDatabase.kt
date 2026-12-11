package com.example.data

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

@Entity(tableName = "scan_history")
data class LocalScanEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val targetUrl: String,
    val hostname: String,
    val riskScore: Int,
    val riskLevel: String,
    val tlsGrade: String,
    val tlsProtocol: String,
    val headerScore: Int,
    val dnsScore: Int,
    val findingsCount: Int,
    val criticalCount: Int,
    val summary: String,
    val highlightsSerialized: String,
    val createdAtMillis: Long
) {
    fun toDomain(): ScanRecord = ScanRecord(
        id = id,
        targetUrl = targetUrl,
        hostname = hostname,
        riskScore = riskScore,
        riskLevel = riskLevel,
        tlsGrade = tlsGrade,
        tlsProtocol = tlsProtocol,
        headerScore = headerScore,
        dnsScore = dnsScore,
        findingsCount = findingsCount,
        criticalCount = criticalCount,
        summary = summary,
        highlights = highlightsSerialized
            .split("\n")
            .map { it.trim() }
            .filter { it.isNotEmpty() },
        createdAtMillis = createdAtMillis
    )
}

@Dao
interface ScanDao {
    @Query("SELECT * FROM scan_history ORDER BY createdAtMillis DESC")
    fun observeAllScans(): Flow<List<LocalScanEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertScan(entity: LocalScanEntity): Long

    @Query("DELETE FROM scan_history WHERE id = :id")
    suspend fun deleteScanById(id: Long)

    @Query("DELETE FROM scan_history")
    suspend fun deleteAllScans()
}

@Database(entities = [LocalScanEntity::class], version = 1, exportSchema = false)
abstract class CyberForgeDatabase : RoomDatabase() {
    abstract fun scanDao(): ScanDao

    companion object {
        @Volatile
        private var INSTANCE: CyberForgeDatabase? = null

        fun getInstance(context: Context): CyberForgeDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    CyberForgeDatabase::class.java,
                    "cyberforge_local.db"
                ).build().also { INSTANCE = it }
            }
        }
    }
}

class LocalScanRepository(private val scanDao: ScanDao) {

    fun observeScanHistory(): Flow<List<ScanRecord>> =
        scanDao.observeAllScans().map { entities -> entities.map { it.toDomain() } }

    suspend fun saveLiveScan(scan: LiveScanResult): Result<Unit> = runCatching {
        val criticalCount = scan.findings.count {
            it.severity == FindingSeverity.CRITICAL || it.severity == FindingSeverity.HIGH
        }
        val issueCount = scan.findings.count { it.severity != FindingSeverity.PASS }
        val highlights = scan.findings
            .take(8)
            .joinToString("\n") { "[${it.severity.label}] ${it.title}" }

        scanDao.insertScan(
            LocalScanEntity(
                targetUrl = scan.targetUrl.take(500),
                hostname = scan.hostname.take(253),
                riskScore = scan.riskScore,
                riskLevel = scan.riskLevel.name,
                tlsGrade = scan.tls.grade,
                tlsProtocol = scan.tls.tlsVersion,
                headerScore = scan.headerScore,
                dnsScore = scan.dns.score,
                findingsCount = issueCount,
                criticalCount = criticalCount,
                summary = scan.summary.take(1000),
                highlightsSerialized = highlights,
                createdAtMillis = System.currentTimeMillis()
            )
        )
        Unit
    }

    suspend fun deleteScan(id: Long): Result<Unit> = runCatching {
        scanDao.deleteScanById(id)
    }

    suspend fun clearAllScans(): Result<Unit> = runCatching {
        scanDao.deleteAllScans()
    }
}
