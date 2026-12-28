package com.cdr.analyzer.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import com.cdr.analyzer.data.local.dao.CdrCaseDao
import com.cdr.analyzer.data.local.dao.CdrRecordDao
import com.cdr.analyzer.data.local.dao.CsvFormatProfileDao
import com.cdr.analyzer.data.local.dao.DataQualityReportDao
import com.cdr.analyzer.data.local.dao.DuplicateDetectionDao
import com.cdr.analyzer.data.local.dao.FileComparisonDao
import com.cdr.analyzer.data.local.dao.ImportedFileDao
import com.cdr.analyzer.data.local.dao.MappingHistoryDao
import com.cdr.analyzer.data.local.dao.RecordValidationLogDao
import com.cdr.analyzer.data.local.entity.CdrCaseEntity
import com.cdr.analyzer.data.local.entity.CdrRecordEntity
import com.cdr.analyzer.data.local.entity.CsvColumnMappingHistoryEntity
import com.cdr.analyzer.data.local.entity.CsvFormatProfileEntity
import com.cdr.analyzer.data.local.entity.DataQualityReportEntity
import com.cdr.analyzer.data.local.entity.DuplicateDetectionResultEntity
import com.cdr.analyzer.data.local.entity.FileComparisonResultEntity
import com.cdr.analyzer.data.local.entity.ImportedFileEntity
import com.cdr.analyzer.data.local.entity.RecordValidationLogEntity

@Database(
    entities = [
        CdrCaseEntity::class,
        CsvFormatProfileEntity::class,
        ImportedFileEntity::class,
        CdrRecordEntity::class,
        CsvColumnMappingHistoryEntity::class,
        FileComparisonResultEntity::class,
        DuplicateDetectionResultEntity::class,
        DataQualityReportEntity::class,
        RecordValidationLogEntity::class
    ],
    version = 1,
    exportSchema = true
)
abstract class CdrDatabase : RoomDatabase() {
    abstract fun caseDao(): CdrCaseDao
    abstract fun profileDao(): CsvFormatProfileDao
    abstract fun mappingHistoryDao(): MappingHistoryDao
    abstract fun importedFileDao(): ImportedFileDao
    abstract fun recordDao(): CdrRecordDao
    abstract fun fileComparisonDao(): FileComparisonDao
    abstract fun duplicateDao(): DuplicateDetectionDao
    abstract fun qualityReportDao(): DataQualityReportDao
    abstract fun validationLogDao(): RecordValidationLogDao

    companion object {
        @Volatile
        private var INSTANCE: CdrDatabase? = null

        fun getInstance(context: Context): CdrDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    CdrDatabase::class.java,
                    "basic_cdr_analyzer_pro.db"
                ).build().also { INSTANCE = it }
            }
        }
    }
}
