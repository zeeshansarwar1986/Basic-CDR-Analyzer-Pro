package com.cdr.analyzer.data.local.dao

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import com.cdr.analyzer.data.local.entity.CdrCaseEntity
import com.cdr.analyzer.data.local.entity.CdrRecordEntity
import com.cdr.analyzer.data.local.entity.CsvColumnMappingHistoryEntity
import com.cdr.analyzer.data.local.entity.CsvFormatProfileEntity
import com.cdr.analyzer.data.local.entity.DataQualityReportEntity
import com.cdr.analyzer.data.local.entity.DuplicateDetectionResultEntity
import com.cdr.analyzer.data.local.entity.FileComparisonResultEntity
import com.cdr.analyzer.data.local.entity.ImportedFileEntity
import com.cdr.analyzer.data.local.entity.RecordValidationLogEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface CdrCaseDao {
    @Query("SELECT * FROM cdr_cases ORDER BY updatedAt DESC")
    fun observeAllCases(): Flow<List<CdrCaseEntity>>

    @Query("SELECT * FROM cdr_cases ORDER BY updatedAt DESC")
    suspend fun getAllCases(): List<CdrCaseEntity>

    @Query("SELECT * FROM cdr_cases WHERE caseId = :caseId LIMIT 1")
    suspend fun getCaseById(caseId: Long): CdrCaseEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertCase(caseEntity: CdrCaseEntity): Long

    @Update
    suspend fun updateCase(caseEntity: CdrCaseEntity)

    @Delete
    suspend fun deleteCase(caseEntity: CdrCaseEntity)

    @Query("SELECT COUNT(*) FROM cdr_cases")
    fun observeCaseCount(): Flow<Int>
}

@Dao
interface CsvFormatProfileDao {
    @Query("SELECT * FROM CSVFormatProfiles ORDER BY lastUsedDate DESC, usageCount DESC")
    fun observeAllProfiles(): Flow<List<CsvFormatProfileEntity>>

    @Query("SELECT * FROM CSVFormatProfiles ORDER BY lastUsedDate DESC, usageCount DESC")
    suspend fun getAllProfiles(): List<CsvFormatProfileEntity>

    @Query("SELECT * FROM CSVFormatProfiles WHERE profileId = :profileId LIMIT 1")
    suspend fun getProfileById(profileId: Long): CsvFormatProfileEntity?

    @Query("SELECT * FROM CSVFormatProfiles WHERE columnHeaderSignature = :signature LIMIT 1")
    suspend fun getProfileBySignature(signature: String): CsvFormatProfileEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertProfile(profile: CsvFormatProfileEntity): Long

    @Update
    suspend fun updateProfile(profile: CsvFormatProfileEntity)

    @Delete
    suspend fun deleteProfile(profile: CsvFormatProfileEntity)

    @Query("DELETE FROM CSVFormatProfiles WHERE profileId = :profileId")
    suspend fun deleteProfileById(profileId: Long)

    @Query("UPDATE CSVFormatProfiles SET usageCount = usageCount + 1, lastUsedDate = :usedAt WHERE profileId = :profileId")
    suspend fun recordUsage(profileId: Long, usedAt: Long = System.currentTimeMillis())

    @Query("SELECT COUNT(*) FROM CSVFormatProfiles")
    fun observeProfileCount(): Flow<Int>
}

@Dao
interface MappingHistoryDao {
    @Query("SELECT * FROM CSVColumnMappingHistory ORDER BY changedAt DESC LIMIT :limit")
    fun observeRecentHistory(limit: Int = 50): Flow<List<CsvColumnMappingHistoryEntity>>

    @Query("SELECT * FROM CSVColumnMappingHistory WHERE profileId = :profileId ORDER BY changedAt DESC")
    suspend fun getHistoryForProfile(profileId: Long): List<CsvColumnMappingHistoryEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertHistory(entry: CsvColumnMappingHistoryEntity): Long
}

@Dao
interface ImportedFileDao {
    @Query("SELECT * FROM imported_files WHERE caseId = :caseId ORDER BY importedAt DESC")
    fun observeFilesForCase(caseId: Long): Flow<List<ImportedFileEntity>>

    @Query("SELECT * FROM imported_files WHERE caseId = :caseId ORDER BY importedAt ASC")
    suspend fun getFilesForCase(caseId: Long): List<ImportedFileEntity>

    @Query("SELECT * FROM imported_files WHERE fileId = :fileId LIMIT 1")
    suspend fun getFileById(fileId: Long): ImportedFileEntity?

    @Query("SELECT * FROM imported_files ORDER BY importedAt DESC")
    fun observeAllFiles(): Flow<List<ImportedFileEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertFile(file: ImportedFileEntity): Long

    @Update
    suspend fun updateFile(file: ImportedFileEntity)

    @Delete
    suspend fun deleteFile(file: ImportedFileEntity)

    @Query("SELECT COUNT(*) FROM imported_files")
    fun observeTotalFileCount(): Flow<Int>
}

@Dao
interface CdrRecordDao {
    @Query("SELECT * FROM cdr_records WHERE caseId = :caseId ORDER BY callTimestamp ASC, originalRowNumber ASC")
    suspend fun getRecordsForCase(caseId: Long): List<CdrRecordEntity>

    @Query("SELECT * FROM cdr_records WHERE sourceFileId = :fileId ORDER BY originalRowNumber ASC")
    suspend fun getRecordsForFile(fileId: Long): List<CdrRecordEntity>

    @Query("SELECT * FROM cdr_records WHERE sourceFileId = :fileId AND validationStatus = :status ORDER BY originalRowNumber ASC LIMIT :limit")
    suspend fun getRecordsByFileAndStatus(fileId: Long, status: String, limit: Int = 500): List<CdrRecordEntity>

    @Query("SELECT * FROM cdr_records WHERE caseId = :caseId AND validationStatus = :status ORDER BY sourceFileId ASC, originalRowNumber ASC LIMIT :limit")
    suspend fun getRecordsByCaseAndStatus(caseId: Long, status: String, limit: Int = 500): List<CdrRecordEntity>

    @Query("SELECT * FROM cdr_records WHERE sourceFileId = :fileId ORDER BY originalRowNumber ASC LIMIT :limit")
    suspend fun getRecordsPreviewForFile(fileId: Long, limit: Int = 500): List<CdrRecordEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertRecords(records: List<CdrRecordEntity>): List<Long>

    @Query("DELETE FROM cdr_records WHERE sourceFileId = :fileId")
    suspend fun deleteRecordsForFile(fileId: Long)

    @Query("UPDATE cdr_records SET validationStatus = :status, duplicateGroupId = :groupId WHERE recordId = :recordId")
    suspend fun updateValidationAndDuplicate(recordId: Long, status: String, groupId: String?)

    @Query("UPDATE cdr_records SET isConfirmedDuplicate = :confirmed, isExcludedFromAnalysis = :excluded WHERE recordId = :recordId")
    suspend fun updateDuplicateFlags(recordId: Long, confirmed: Boolean, excluded: Boolean)

    @Query("UPDATE cdr_records SET isExcludedFromAnalysis = 0 WHERE caseId = :caseId")
    suspend fun clearAnalysisExclusionsForCase(caseId: Long)

    @Query("UPDATE cdr_records SET isExcludedFromAnalysis = CASE WHEN isConfirmedDuplicate = 1 THEN 1 ELSE 0 END WHERE caseId = :caseId")
    suspend fun excludeConfirmedDuplicatesForCase(caseId: Long)

    @Query("SELECT COUNT(*) FROM cdr_records")
    fun observeTotalRecordCount(): Flow<Int>

    @Query("SELECT COUNT(*) FROM cdr_records WHERE duplicateGroupId IS NOT NULL")
    fun observeTotalDuplicateRecordCount(): Flow<Int>
}

@Dao
interface FileComparisonDao {
    @Query("SELECT * FROM FileComparisonResults WHERE caseId = :caseId ORDER BY computedAt DESC LIMIT 1")
    fun observeLatestForCase(caseId: Long): Flow<FileComparisonResultEntity?>

    @Query("SELECT * FROM FileComparisonResults WHERE caseId = :caseId ORDER BY computedAt DESC LIMIT 1")
    suspend fun getLatestForCase(caseId: Long): FileComparisonResultEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertResult(result: FileComparisonResultEntity): Long

    @Query("DELETE FROM FileComparisonResults WHERE caseId = :caseId")
    suspend fun deleteForCase(caseId: Long)
}

@Dao
interface DuplicateDetectionDao {
    @Query("SELECT * FROM DuplicateDetectionResults WHERE caseId = :caseId ORDER BY duplicateGroupId ASC, detectedAt DESC")
    fun observeForCase(caseId: Long): Flow<List<DuplicateDetectionResultEntity>>

    @Query("SELECT * FROM DuplicateDetectionResults WHERE caseId = :caseId ORDER BY duplicateGroupId ASC")
    suspend fun getForCase(caseId: Long): List<DuplicateDetectionResultEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(items: List<DuplicateDetectionResultEntity>)

    @Query("DELETE FROM DuplicateDetectionResults WHERE caseId = :caseId")
    suspend fun deleteForCase(caseId: Long)

    @Query("UPDATE DuplicateDetectionResults SET isConfirmed = :confirmed, handlingAction = :action WHERE duplicateGroupId = :groupId")
    suspend fun updateGroupConfirmation(groupId: String, confirmed: Boolean, action: String)

    @Query("UPDATE DuplicateDetectionResults SET handlingAction = :action WHERE caseId = :caseId")
    suspend fun updateAllActionsForCase(caseId: Long, action: String)
}

@Dao
interface DataQualityReportDao {
    @Query("SELECT * FROM DataQualityReports WHERE fileId = :fileId LIMIT 1")
    suspend fun getReportForFile(fileId: Long): DataQualityReportEntity?

    @Query("SELECT * FROM DataQualityReports WHERE caseId = :caseId ORDER BY generatedAt DESC")
    fun observeReportsForCase(caseId: Long): Flow<List<DataQualityReportEntity>>

    @Query("SELECT * FROM DataQualityReports WHERE caseId = :caseId ORDER BY generatedAt DESC")
    suspend fun getReportsForCase(caseId: Long): List<DataQualityReportEntity>

    @Query("SELECT AVG(overallScore) FROM DataQualityReports")
    fun observeAverageQualityScore(): Flow<Double?>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertReport(report: DataQualityReportEntity): Long

    @Query("DELETE FROM DataQualityReports WHERE fileId = :fileId")
    suspend fun deleteForFile(fileId: Long)
}

@Dao
interface RecordValidationLogDao {
    @Query("SELECT * FROM RecordValidationLogs WHERE fileId = :fileId ORDER BY originalRowNumber ASC LIMIT :limit")
    suspend fun getLogsForFile(fileId: Long, limit: Int = 500): List<RecordValidationLogEntity>

    @Query("SELECT * FROM RecordValidationLogs WHERE fileId = :fileId AND severity = :severity ORDER BY originalRowNumber ASC LIMIT :limit")
    suspend fun getLogsForFileBySeverity(fileId: Long, severity: String, limit: Int = 500): List<RecordValidationLogEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertLogs(logs: List<RecordValidationLogEntity>)

    @Query("DELETE FROM RecordValidationLogs WHERE fileId = :fileId")
    suspend fun deleteForFile(fileId: Long)
}
