package com.cdr.analyzer.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import com.cdr.analyzer.data.local.dao.CdrCaseDao
import com.cdr.analyzer.data.local.dao.CdrRecordDao
import com.cdr.analyzer.data.local.dao.CsvFormatProfileDao
import com.cdr.analyzer.data.local.dao.DataQualityReportDao
import com.cdr.analyzer.data.local.dao.DuplicateDetectionDao
import com.cdr.analyzer.data.local.dao.FileComparisonDao
import com.cdr.analyzer.data.local.dao.ImportedFileDao
import com.cdr.analyzer.data.local.dao.MapFilterHistoryDao
import com.cdr.analyzer.data.local.dao.MappingHistoryDao
import com.cdr.analyzer.data.local.dao.PhoneTowerEventDao
import com.cdr.analyzer.data.local.dao.RecordValidationLogDao
import com.cdr.analyzer.data.local.dao.TowerActivityDao
import com.cdr.analyzer.data.local.dao.TowerCoordinateDao
import com.cdr.analyzer.data.local.dao.TowerDataSourceDao
import com.cdr.analyzer.data.local.dao.TowerImportHistoryDao
import com.cdr.analyzer.data.local.dao.TowerReferenceDao
import com.cdr.analyzer.data.local.dao.TowerVerificationLogDao
import com.cdr.analyzer.data.local.entity.CdrCaseEntity
import com.cdr.analyzer.data.local.entity.CdrRecordEntity
import com.cdr.analyzer.data.local.entity.CsvColumnMappingHistoryEntity
import com.cdr.analyzer.data.local.entity.CsvFormatProfileEntity
import com.cdr.analyzer.data.local.entity.DataQualityReportEntity
import com.cdr.analyzer.data.local.entity.DuplicateDetectionResultEntity
import com.cdr.analyzer.data.local.entity.FileComparisonResultEntity
import com.cdr.analyzer.data.local.entity.ImportedFileEntity
import com.cdr.analyzer.data.local.entity.MapFilterHistoryEntity
import com.cdr.analyzer.data.local.entity.PhoneTowerEventEntity
import com.cdr.analyzer.data.local.entity.RecordValidationLogEntity
import com.cdr.analyzer.data.local.entity.TowerActivityEntity
import com.cdr.analyzer.data.local.entity.TowerCoordinateEntity
import com.cdr.analyzer.data.local.entity.TowerDataSourceEntity
import com.cdr.analyzer.data.local.entity.TowerImportHistoryEntity
import com.cdr.analyzer.data.local.entity.TowerReferenceEntity
import com.cdr.analyzer.data.local.entity.TowerVerificationLogEntity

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
        RecordValidationLogEntity::class,
        // 8 Tower Intelligence tables
        TowerReferenceEntity::class,
        TowerCoordinateEntity::class,
        TowerActivityEntity::class,
        TowerDataSourceEntity::class,
        TowerImportHistoryEntity::class,
        TowerVerificationLogEntity::class,
        PhoneTowerEventEntity::class,
        MapFilterHistoryEntity::class
    ],
    version = 2,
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

    // Tower Intelligence DAOs
    abstract fun towerReferenceDao(): TowerReferenceDao
    abstract fun towerCoordinateDao(): TowerCoordinateDao
    abstract fun towerActivityDao(): TowerActivityDao
    abstract fun towerDataSourceDao(): TowerDataSourceDao
    abstract fun towerImportHistoryDao(): TowerImportHistoryDao
    abstract fun towerVerificationLogDao(): TowerVerificationLogDao
    abstract fun phoneTowerEventDao(): PhoneTowerEventDao
    abstract fun mapFilterHistoryDao(): MapFilterHistoryDao

    companion object {
        @Volatile
        private var INSTANCE: CdrDatabase? = null

        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("""
                    CREATE TABLE IF NOT EXISTS `TowerReference` (
                        `towerId` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `mcc` TEXT, `mnc` TEXT, `lac` TEXT, `tac` TEXT,
                        `cellId` TEXT NOT NULL, `cgi` TEXT, `ecgi` TEXT,
                        `eNodeBId` TEXT, `gNodeBId` TEXT, `operatorName` TEXT,
                        `networkTechnology` TEXT, `locationName` TEXT,
                        `coordinateSource` TEXT NOT NULL, `verificationStatus` TEXT NOT NULL,
                        `lastUpdated` INTEGER NOT NULL
                    )
                """.trimIndent())
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_TowerReference_mcc_mnc_lac_cellId` ON `TowerReference` (`mcc`, `mnc`, `lac`, `cellId`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_TowerReference_mcc_mnc_tac_cellId` ON `TowerReference` (`mcc`, `mnc`, `tac`, `cellId`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_TowerReference_cgi` ON `TowerReference` (`cgi`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_TowerReference_ecgi` ON `TowerReference` (`ecgi`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_TowerReference_operatorName` ON `TowerReference` (`operatorName`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_TowerReference_verificationStatus` ON `TowerReference` (`verificationStatus`)")

                db.execSQL("""
                    CREATE TABLE IF NOT EXISTS `TowerCoordinates` (
                        `coordId` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `towerId` INTEGER NOT NULL, `latitude` REAL NOT NULL, `longitude` REAL NOT NULL,
                        `coordinateSource` TEXT NOT NULL, `verificationStatus` TEXT NOT NULL, `updatedAt` INTEGER NOT NULL
                    )
                """.trimIndent())
                db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_TowerCoordinates_towerId` ON `TowerCoordinates` (`towerId`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_TowerCoordinates_verificationStatus` ON `TowerCoordinates` (`verificationStatus`)")

                db.execSQL("""
                    CREATE TABLE IF NOT EXISTS `TowerActivity` (
                        `activityId` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `caseId` INTEGER NOT NULL, `towerId` INTEGER, `cellId` TEXT NOT NULL,
                        `totalRecords` INTEGER NOT NULL, `incomingCalls` INTEGER NOT NULL, `outgoingCalls` INTEGER NOT NULL,
                        `smsEvents` INTEGER NOT NULL, `totalDurationSeconds` INTEGER NOT NULL, `uniqueContacts` INTEGER NOT NULL,
                        `firstActivity` INTEGER, `lastActivity` INTEGER, `computedAt` INTEGER NOT NULL
                    )
                """.trimIndent())
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_TowerActivity_caseId` ON `TowerActivity` (`caseId`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_TowerActivity_towerId` ON `TowerActivity` (`towerId`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_TowerActivity_cellId` ON `TowerActivity` (`cellId`)")

                db.execSQL("""
                    CREATE TABLE IF NOT EXISTS `TowerDataSources` (
                        `sourceId` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `sourceName` TEXT NOT NULL, `providerType` TEXT NOT NULL,
                        `isVerifiedSource` INTEGER NOT NULL, `notes` TEXT NOT NULL, `createdAt` INTEGER NOT NULL
                    )
                """.trimIndent())

                db.execSQL("""
                    CREATE TABLE IF NOT EXISTS `TowerImportHistory` (
                        `importId` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `fileName` TEXT NOT NULL, `sourceName` TEXT NOT NULL, `totalRows` INTEGER NOT NULL,
                        `insertedCount` INTEGER NOT NULL, `updatedCount` INTEGER NOT NULL,
                        `skippedVerifiedOverwriteCount` INTEGER NOT NULL, `duplicateCount` INTEGER NOT NULL,
                        `invalidCount` INTEGER NOT NULL, `importedAt` INTEGER NOT NULL
                    )
                """.trimIndent())
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_TowerImportHistory_importedAt` ON `TowerImportHistory` (`importedAt`)")

                db.execSQL("""
                    CREATE TABLE IF NOT EXISTS `TowerVerificationLogs` (
                        `logId` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `towerId` INTEGER NOT NULL, `previousStatus` TEXT NOT NULL,
                        `newStatus` TEXT NOT NULL, `reason` TEXT NOT NULL, `loggedAt` INTEGER NOT NULL
                    )
                """.trimIndent())
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_TowerVerificationLogs_towerId` ON `TowerVerificationLogs` (`towerId`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_TowerVerificationLogs_loggedAt` ON `TowerVerificationLogs` (`loggedAt`)")

                db.execSQL("""
                    CREATE TABLE IF NOT EXISTS `PhoneTowerEvents` (
                        `eventId` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `caseId` INTEGER NOT NULL, `recordId` INTEGER NOT NULL, `towerId` INTEGER,
                        `phoneNumber` TEXT NOT NULL, `cellId` TEXT NOT NULL, `lac` TEXT, `tac` TEXT,
                        `direction` TEXT, `durationSeconds` INTEGER NOT NULL, `eventTimestamp` INTEGER,
                        `sourceFileName` TEXT NOT NULL, `originalRowNumber` INTEGER NOT NULL
                    )
                """.trimIndent())
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_PhoneTowerEvents_caseId` ON `PhoneTowerEvents` (`caseId`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_PhoneTowerEvents_phoneNumber` ON `PhoneTowerEvents` (`phoneNumber`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_PhoneTowerEvents_eventTimestamp` ON `PhoneTowerEvents` (`eventTimestamp`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_PhoneTowerEvents_cellId` ON `PhoneTowerEvents` (`cellId`)")

                db.execSQL("""
                    CREATE TABLE IF NOT EXISTS `MapFilterHistory` (
                        `filterId` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `caseId` INTEGER NOT NULL, `filterSummary` TEXT NOT NULL,
                        `filterJson` TEXT NOT NULL, `appliedAt` INTEGER NOT NULL
                    )
                """.trimIndent())
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_MapFilterHistory_appliedAt` ON `MapFilterHistory` (`appliedAt`)")
            }
        }

        fun getInstance(context: Context): CdrDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    CdrDatabase::class.java,
                    "basic_cdr_analyzer_pro.db"
                ).addMigrations(MIGRATION_1_2)
                    .build().also { INSTANCE = it }
            }
        }
    }
}
