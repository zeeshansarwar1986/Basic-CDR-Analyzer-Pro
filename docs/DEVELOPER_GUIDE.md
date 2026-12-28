# Developer Guide — Basic CDR Analyzer Pro

Comprehensive architecture reference, extension guide, and advanced feature roadmap for **Basic CDR Analyzer Pro** (Android Kotlin + Jetpack Compose + Room SQLite, 100% offline).

---

## 1. Architecture Overview

```mermaid
flowchart TD
    UI["Jetpack Compose UI (Material 3)"] --> VM["MainViewModel (StateFlow)"]
    VM --> REPO["CdrRepository (Coroutines IO)"]
    REPO --> DB["Room SQLite (CdrDatabase - 9 Tables)"]
    REPO --> MEM["CsvFormatMemoryEngine & AutoColumnDetectionEngine"]
    REPO --> VAL["RecordNormalizerAndValidator"]
    REPO --> DUP["DuplicateDetectionEngine"]
    REPO --> COMP["CrossFileComparisonEngine"]
    REPO --> REP["ReportGenerator (PDF / OOXML .xlsx / CSV)"]
```

### Package Layout
| Package | Responsibility |
| :--- | :--- |
| `data/local/entity` | Room entities (6 required feature tables + 3 core tables) with FKs & indexes |
| `data/local/dao` | Reactive `Flow` and batched `suspend` DAO queries |
| `data/model` | Domain models (`CdrField`, `ColumnMappingConfig`, `QualityScoreBreakdown`, `CrossFileComparisonSummary`, etc.) |
| `data/repository` | Orchestrates streaming import (`500`-row chunks), profile updates, reprocessing, duplicate detection, and report building |
| `engine` | Pure Kotlin engines (no Android UI coupling — directly unit-testable with JUnit) |
| `report` | Native `PdfDocument` generator, pure-Kotlin OOXML `.xlsx` workbook writer, CSV validation log exporter |
| `viewmodel` | `MainViewModel` exposing immutable `StateFlow`s to Compose |
| `ui/screens` | 5 screens: `DashboardScreen`, `ImportScreen`, `ProfilesScreen`, `ComparisonScreen`, `DataQualityScreen` |
| `ui/components` | Compose Canvas visualizations (`QualityGauge`, `FileComparisonBarChart`, `TimelineActivityChart`) |

---

## 2. Database Schema (Room v1)

| Table | Primary Key | Foreign Keys | Key Purpose |
| :--- | :--- | :--- | :--- |
| `cdr_cases` | `caseId` | — | Investigation case workspace |
| `CSVFormatProfiles` | `profileId` | — | Reusable structural CSV format memory |
| `imported_files` | `fileId` | `caseId`, `profileId` | Per-file metadata, snapshots, quality score |
| `cdr_records` | `recordId` | `caseId`, `sourceFileId` | Normalized record + **immutable** `originalRawRecord` |
| `CSVColumnMappingHistory` | `historyId` | `profileId`, `fileId` | Audit trail of auto/manual mapping approvals |
| `FileComparisonResults` | `comparisonId` | `caseId` | Cached JSON snapshot of cross-file comparison |
| `DuplicateDetectionResults` | `duplicateId` | `caseId`, `recordId` | Non-destructive duplicate groups & confirmation flags |
| `DataQualityReports` | `reportId` | `fileId` (unique), `caseId` | Weighted scores, completeness/validity %, recommendations |
| `RecordValidationLogs` | `logId` | `fileId`, `recordId` | Per-row validation error/warning audit log |

All foreign keys use `CASCADE` (or `SET_NULL` for optional profile references) and query columns (`callingNumber`, `calledNumber`, `callTimestamp`, `imei`, `imsi`, `cellId`, `validationStatus`, `duplicateGroupId`, `columnHeaderSignature`) are indexed.

---

## 3. Core Engine Mechanics

### A. Auto Format Memory (`CsvFormatMemoryEngine`)
1. **Header Signature**: `SHA-256(delimiterToken | columnCount | normalizedHeadersInOrder)` truncated to 24 hex chars.
2. **Fuzzy Structural Compatibility** (when signature doesn't match exactly):
   $$\text{Score} = 0.60 \times \text{Jaccard}(H_{\text{in}}, H_{\text{saved}}) + 0.30 \times \text{PositionalMatch} + 0.10 \times \text{DelimiterBonus}$$
3. **Strict Operator Rule**: `AutoColumnDetectionEngine` only assigns an operator name when an explicit operator column agrees ≥ 80% OR a distinctive header signature scores ≥ 0.70 with ≥ 0.20 lead over the second-best operator.

### B. Applicable-Field Weighted Data Quality Score (`RecordNormalizerAndValidator`)
Initial weights:
- Mandatory Field Completeness: **30%**
- Date & Time Validity: **20%**
- Phone Number Validity: **20%**
- Duration Validity: **10%**
- Event Type Validity: **10%**
- Data Consistency: **10%**

When optional columns (e.g., `Duration`, `Event Type`, `Date/Time`) are not mapped in a minimal CSV, weights are **re-normalized across applicable components only** so missing optional fields never unfairly reduce the score.

### C. Pure-Kotlin OOXML `.xlsx` Export (`ReportGenerator`)
Generates valid ZIP archives containing `[Content_Types].xml`, `_rels/.rels`, `xl/workbook.xml`, `xl/_rels/workbook.xml.rels`, and 5 worksheets (`Summary`, `Source Comparison`, `Common Contacts`, `Data Quality`, `Duplicates`) using `ZipOutputStream` — zero Apache POI bloat, 100% offline.

---

## 4. How to Add New Features (Extension Points)

### Add a New Telecom Operator Signature
Edit `OPERATOR_HEADER_SIGNATURES` in `engine/AutoColumnDetectionEngine.kt`:
```kotlin
"PTCL" to listOf("a_party", "b_party", "call_date", "call_time", "duration_sec", "exchange")
```
Add matching header synonyms inside `HEADER_ALIASES`.

### Add a New Canonical CDR Field
1. Add the enum entry to `CdrField` in `data/model/CdrModels.kt`.
2. Add aliases in `AutoColumnDetectionEngine.HEADER_ALIASES`.
3. Add the nullable column to `CdrRecordEntity` in `data/local/entity/Entities.kt` and increment Room `version` with a `Migration`.
4. Extract and validate it inside `RecordNormalizerAndValidator.normalizeAndValidate`.

### Add a New Report Sheet (Excel)
Append a new `Pair<String, List<List<String>>>` entry to `sheets` inside `ReportGenerator.generateExcelXlsxReport`.

---

## 5. Roadmap of Advanced Features to Add Next
1. **Cell Tower Geolocation & Offline Map View**: Join `cellId` + `lac` against an offline OpenCelliD SQLite database and render movement paths on OSMDroid / Mapsforge offline tiles.
2. **Call Relationship Network Graph**: Interactive force-directed Compose Canvas graph highlighting hubs, bridges, and common contacts across cases.
3. **AES-256 SQLCipher Encryption**: Encrypt `basic_cdr_analyzer_pro.db` at rest with Android Keystore + Biometric (`androidx.biometric`) app lock.
4. **Night-Time / Anomaly / Burst Detection**: Flag abnormal late-night spikes, IMEI/SIM swapping timelines, and rapid short-call bursts.
5. **Streaming Excel (`.xlsx` / `.xls`) Import**: Support direct import of operator Excel exports in addition to CSV.
6. **SHA-256 Evidence Chain-of-Custody**: Hash every imported raw file at ingest time and embed verification hashes in PDF/Excel reports.
7. **Urdu RTL PDF Export Inside App**: Bundle `NotoSansArabic` TTF in `app/src/main/assets/fonts/` for direct bilingual Urdu/English in-app PDF reports.

---

## 6. Build, Test & Verify

```bash
# Run unit tests (includes 10,000-row performance benchmark)
gradle testDebugUnitTest

# Build debug APK
gradle assembleDebug

# APK output path
app/build/outputs/apk/debug/app-debug.apk
```
