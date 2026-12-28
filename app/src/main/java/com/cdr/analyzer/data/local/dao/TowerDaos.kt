package com.cdr.analyzer.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import com.cdr.analyzer.data.local.entity.MapFilterHistoryEntity
import com.cdr.analyzer.data.local.entity.PhoneTowerEventEntity
import com.cdr.analyzer.data.local.entity.TowerActivityEntity
import com.cdr.analyzer.data.local.entity.TowerCoordinateEntity
import com.cdr.analyzer.data.local.entity.TowerDataSourceEntity
import com.cdr.analyzer.data.local.entity.TowerImportHistoryEntity
import com.cdr.analyzer.data.local.entity.TowerReferenceEntity
import com.cdr.analyzer.data.local.entity.TowerVerificationLogEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface TowerReferenceDao {
    @Query("SELECT * FROM TowerReference ORDER BY lastUpdated DESC")
    fun observeAllTowers(): Flow<List<TowerReferenceEntity>>

    @Query("SELECT * FROM TowerReference")
    suspend fun getAllTowers(): List<TowerReferenceEntity>

    @Query("SELECT * FROM TowerReference WHERE cellId = :cellId")
    suspend fun findByCellId(cellId: String): List<TowerReferenceEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertTower(tower: TowerReferenceEntity): Long

    @Update
    suspend fun updateTower(tower: TowerReferenceEntity)

    @Query("SELECT COUNT(*) FROM TowerReference")
    fun observeCount(): Flow<Int>
}

@Dao
interface TowerCoordinateDao {
    @Query("SELECT * FROM TowerCoordinates")
    suspend fun getAllCoordinates(): List<TowerCoordinateEntity>

    @Query("SELECT * FROM TowerCoordinates WHERE towerId = :towerId LIMIT 1")
    suspend fun getForTower(towerId: Long): TowerCoordinateEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertOrUpdate(coord: TowerCoordinateEntity): Long
}

@Dao
interface TowerActivityDao {
    @Query("SELECT * FROM TowerActivity WHERE caseId = :caseId ORDER BY totalRecords DESC")
    fun observeForCase(caseId: Long): Flow<List<TowerActivityEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(items: List<TowerActivityEntity>)

    @Query("DELETE FROM TowerActivity WHERE caseId = :caseId")
    suspend fun deleteForCase(caseId: Long)
}

@Dao
interface TowerDataSourceDao {
    @Query("SELECT * FROM TowerDataSources ORDER BY createdAt DESC")
    fun observeAll(): Flow<List<TowerDataSourceEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(source: TowerDataSourceEntity): Long
}

@Dao
interface TowerImportHistoryDao {
    @Query("SELECT * FROM TowerImportHistory ORDER BY importedAt DESC LIMIT 30")
    fun observeRecent(): Flow<List<TowerImportHistoryEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(entry: TowerImportHistoryEntity): Long
}

@Dao
interface TowerVerificationLogDao {
    @Query("SELECT * FROM TowerVerificationLogs ORDER BY loggedAt DESC LIMIT 100")
    fun observeRecent(): Flow<List<TowerVerificationLogEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(entry: TowerVerificationLogEntity): Long
}

@Dao
interface PhoneTowerEventDao {
    @Query("SELECT * FROM PhoneTowerEvents WHERE caseId = :caseId ORDER BY eventTimestamp ASC")
    suspend fun getForCase(caseId: Long): List<PhoneTowerEventEntity>

    @Query("SELECT * FROM PhoneTowerEvents WHERE caseId = :caseId AND phoneNumber = :phone ORDER BY eventTimestamp ASC")
    suspend fun getForPhone(caseId: Long, phone: String): List<PhoneTowerEventEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(items: List<PhoneTowerEventEntity>)

    @Query("DELETE FROM PhoneTowerEvents WHERE caseId = :caseId")
    suspend fun deleteForCase(caseId: Long)
}

@Dao
interface MapFilterHistoryDao {
    @Query("SELECT * FROM MapFilterHistory WHERE caseId = :caseId ORDER BY appliedAt DESC LIMIT 20")
    fun observeForCase(caseId: Long): Flow<List<MapFilterHistoryEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(entry: MapFilterHistoryEntity): Long
}
