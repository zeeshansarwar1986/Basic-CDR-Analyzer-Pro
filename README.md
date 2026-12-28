# Basic CDR Analyzer Pro

**100% Offline Android Call Detail Record (CDR) Analysis Platform**  
Built with **Kotlin**, **Jetpack Compose (Material 3 — Green & White Theme)**, and **Room SQLite**.

---

## Direct APK Downloads (v1.3.0)
- **Main App APK (16 MB):** [`releases/BasicCDRAnalyzerPro-v1.3.0-debug.apk`](https://raw.githubusercontent.com/zeeshansarwar1986/Basic-CDR-Analyzer-Pro/main/releases/BasicCDRAnalyzerPro-v1.3.0-debug.apk) *(Includes Investigation Intelligence Suite, 2×3 Bilingual Dashboard, Cellebrite-style Network Graph, native `.xlsx` & `.csv` support!)*
- **Companion KeyGen APK (15 MB):** [`releases/CDRAnalyzerKeyGen-v1.0.0-debug.apk`](https://raw.githubusercontent.com/zeeshansarwar1986/Basic-CDR-Analyzer-Pro/main/releases/CDRAnalyzerKeyGen-v1.0.0-debug.apk)

---

## App Screenshots & Interactive Previews
- **CDR Intelligence Pro Preview (v1.3.0):** [`docs/cdr_intelligence_pro_preview.html`](docs/cdr_intelligence_pro_preview.html) *(supports `?tab=dashboard|graph|call|contacts|timeline|devices|tower|anomalies` and live `S / M / L / XL` font scaling)*
- **Core App Preview:** [`docs/app_preview.html`](docs/app_preview.html)

| Investigation Analysis Dashboard (2×3 Bilingual) | Interactive Network Graph (Cellebrite-Style) |
| :---: | :---: |
| ![Investigation Dashboard](docs/screenshots/investigation_dashboard.png) | ![Network Graph](docs/screenshots/network_graph.png) |

| Activation Gate (Device ID) | Dashboard (Green & White) | Multi-CSV Import |
| :---: | :---: | :---: |
| ![Activation Screen](docs/screenshots/activation_screen.png) | ![Home Dashboard](docs/screenshots/home_screen.png) | ![Import Screen](docs/screenshots/import_screen.png) |

| Saved CSV Profiles | Cross-File Comparison | Data Quality Score |
| :---: | :---: | :---: |
| ![Profiles Screen](docs/screenshots/profiles_screen.png) | ![Comparison Screen](docs/screenshots/compare_screen.png) | ![Data Quality Screen](docs/screenshots/quality_screen.png) |

---

## Documentation
- **Complete Urdu User Guide (PDF):** [`docs/Basic_CDR_Analyzer_Pro_User_Guide_Urdu.pdf`](docs/Basic_CDR_Analyzer_Pro_User_Guide_Urdu.pdf)
- **Urdu User Guide (HTML source):** [`docs/USER_GUIDE_URDU.html`](docs/USER_GUIDE_URDU.html)
- **Developer Guide & Advanced Roadmap:** [`docs/DEVELOPER_GUIDE.md`](docs/DEVELOPER_GUIDE.md)

---

## Core Modules

### 21. Intelligent Auto Format Memory (`CSVFormatProfiles`)
- Automatically recognizes previously imported CSV structures using normalized SHA-256 header signature, Jaccard overlap, column order, and delimiter.
- Auto-detects encoding (`UTF-8`, `UTF-16LE`, `UTF-16BE`, `ISO-8859-1`), delimiter (`,`, `;`, `\t`, `|`), date/time formats, and duration formats.
- Never guesses a telecom operator from an ambiguous CSV structure.
- Full profile CRUD (create custom, rename, edit, delete) and audit history in `CSVColumnMappingHistory`.

### 22. Multiple CSV Import & Cross-File Comparison
- Import multiple CSV files from different telecom operators and formats into a single case (`OpenMultipleDocuments`).
- Preserves original source references (`originalFilename`, `originalRowNumber`, `sourceFileId`, `caseId`, `importDate`) and immutable `originalRawRecord`.
- Unified comparison dashboard: source-wise incoming/outgoing/SMS/duration stats, common contacts, shared IMEIs/IMSIs/Cell IDs, overlapping records, and daily timeline charts.
- Non-destructive duplicate management with 3 policies: **Keep All Records**, **Mark Probable Duplicates**, **Exclude Confirmed Duplicates**.

### 23. Data Quality Score & Validation Engine
- Weighted scoring from **applicable fields only** (missing optional fields never unfairly penalize score):
  - Mandatory field completeness (30%)
  - Date & time validity (20%)
  - Phone number validity (20%)
  - Duration validity (10%)
  - Event type validity (10%)
  - Data consistency (10%)
- Separate completeness % and validity %, IMEI Luhn check, field-wise validation stats, and actionable recommendations.
- Filter records by `VALID`, `WARNING`, `INVALID`, `DUPLICATE`; export validation log CSV; correct date/time/duration formats & reprocess without altering raw rows.

---

## Room Database Schema (9 Tables)
1. `CSVFormatProfiles`
2. `CSVColumnMappingHistory`
3. `FileComparisonResults`
4. `DuplicateDetectionResults`
5. `DataQualityReports`
6. `RecordValidationLogs`
7. `cdr_cases`
8. `imported_files`
9. `cdr_records`

---

## Report Generator (Combined & Individual File Reports)
- **PDF Reports** via Android `PdfDocument`
- **Excel (`.xlsx`) Workbooks** via pure-Kotlin OOXML (`Summary`, `Source Comparison`, `Common Contacts`, `Data Quality`, `Duplicates` sheets)
- **Validation Log CSV Export**

Every PDF and Excel report includes: CSV format profile used, number of files analyzed, source-wise comparison, common contact analysis, duplicate detection summary, data quality score, validation statistics, and import warnings.

---

## Build & Tests
```bash
# Run all unit tests (including 10,000-row performance test)
gradle testDebugUnitTest

# Build debug APK
gradle assembleDebug
```

---

## اردو خلاصہ (Urdu Summary)
**Basic CDR Analyzer Pro** ایک مکمل آف لائن اینڈرائیڈ ایپلیکیشن ہے جو مختلف ٹیلی کام آپریٹرز کی متعدد CSV فائلوں کو ایک کیس میں امپورٹ کر کے آٹو فارمیٹ میموری، کراس فائل موازنہ، ڈپلیکیٹ ڈیٹیکشن، اور ڈیٹا کوالٹی اسکورنگ فراہم کرتی ہے۔ مکمل استعمال کے لیے [`docs/Basic_CDR_Analyzer_Pro_User_Guide_Urdu.pdf`](docs/Basic_CDR_Analyzer_Pro_User_Guide_Urdu.pdf) ملاحظہ کریں اور مزید جدید فیچرز شامل کرنے کے لیے [`docs/DEVELOPER_GUIDE.md`](docs/DEVELOPER_GUIDE.md) پڑھیں۔
