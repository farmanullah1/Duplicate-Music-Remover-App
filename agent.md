# Safai — Codebase Architecture & Engineering Guide (`agent.md`)

> **Document Purpose:** Self-contained technical reference for engineers and AI agents inspecting, debugging, improving UI/UX, or adding features to **Safai** without prior repository context. Every file path, class, function, route, dependency, and schema below was verified directly against the repository sources.

---

## 1. Project Overview

### App Identity
- **App Name:** **Safai** (`app/src/main/res/values/strings.xml`, `metadata.json`)
- **One-Line Description:** An offline-first Android storage hygiene, duplicate finder, junk cleaner, media compressor, and encrypted private vault utility built with Kotlin and Jetpack Compose.
- **Long Description:** Safai is a multi-tool Android device cleaner and storage analyzer originally evolved from an earlier "Duplicate Music Remover" project (`settings.gradle.kts`, `app/build.gradle.kts`, `DuplicateMusicRemoverUpUntilNow.md`). It indexes device storage via `FileScanner` (`MANAGE_EXTERNAL_STORAGE`) or scoped `MediaStoreScanner` (`READ_MEDIA_*`), detects exact-hash, perceptual image (`pHash`), audio-tag/spectrogram fingerprint, fuzzy filename, SimHash document, and video-keyframe duplicate groups, ranks keeper candidates with configurable rule presets, audits blurry/dark/burst/receipt photos with on-device ML Kit OCR, cleans orphaned app folders and messaging clutter, compresses images/audio/videos using Media3 `Transformer`, encrypts private files into an AndroidKeyStore-backed AES-256-GCM vault with decoy-PIN support, and exposes optional cloud-assisted cleanup insights via Firebase AI Logic (`gemini-3.8-flash`).
- **Problem It Solves & Target Users:** Helps Android users reclaim device storage safely (using a recoverable 30-day Recycle Bin, protected-folder rules, and Undo rollback logs) without uploading personal files to external storage servers.
- **Current Stage:** **Production Release Candidate (`versionCode = 2` / `versionName = "2.0"` via `BuildConfig`, Phases 0–7 completed)**. Features unified `SafeCleanupUseCase` accounting, Room `v9` migrations, hardened Private Vault, opt-in Privacy Center, modularized ViewModels/screens, screen-by-screen Apple Glass design system, 4-tab navigation, `ScanProfile` presets, hardened `JunkScanner` active-download/`.nomedia` guards, `RulePresetPreviewDialog`, Permission-Upgrade Re-Scan banner, `0` Android Lint errors, and **55** Robolectric/JVM test suites (`182` tests passing).

### Repo Layout at a Glance

```text
/
├── app/
│   ├── build.gradle.kts                    # App module Gradle config (SDK 36, minSdk 26, Room KSP, deps)
│   ├── proguard-rules.pro                  # Hardened R8/ProGuard keep rules (Room, ViewModels, Media3, Glance, ML Kit, Firebase)
│   ├── schemas/com.example.data.db.AppDatabase/ # Exported Room JSON schemas (versions 1..9)
│   └── src/
│       ├── main/
│       │   ├── AndroidManifest.xml         # Permissions, MainActivity, ShareToVaultAlias, ScanService, QS Tile, 4 Widgets
│       │   ├── java/com/example/
│       │   │   ├── SafaiApp.kt             # Application root: crash logger, DI container, Coil, WorkManager bootstrap
│       │   │   ├── MainActivity.kt         # Single-activity host, edge-to-edge, share/route intents, AppCheck init
│       │   │   ├── core/                   # Formatters, StorageAccess, SafeFileActions, ProtectedPathMatcher, DiagnosticsLogger
│       │   │   ├── data/                   # Engines (scan, junk, compress, quality, privacy, vault, ai, report), Room DB, DataStore
│       │   │   ├── di/                     # Manual DI (AppContainer / DefaultAppContainer + viewModelFactory)
│       │   │   ├── domain/                 # Domain models + 7 core UseCases (Scan, SafeCleanup, SmartClean, Trash, Keeper, Diff, Health)
│       │   │   ├── service/                # ScanService (FGS), Quick Settings TileService, 5 WorkManager workers
│       │   │   ├── ui/                     # AdaptiveScaffold (4 tabs), SafaiNavHost (19 routes), CleanHub/ToolsHub, Apple Glass UI, modular screens
│       │   │   ├── util/                   # AudioSynthesizer + PromptSynthInterpreter (Ringtone & Sound Studio)
│       │   │   └── widget/                 # Jetpack Glance home-screen widgets (4 AppWidget receivers) + WidgetRefreshWorker
│       │   └── res/                        # Bundled fonts (Space Grotesk, Plus Jakarta Sans, JetBrains Mono), adaptive icon, strings, XML
│       └── test/java/com/example/          # 55 JVM & Robolectric unit/UI test suites (182 tests)
├── gradle/libs.versions.toml               # Centralized Gradle Version Catalog
├── build.gradle.kts                        # Root Gradle plugins (AGP, Kotlin Compose, KSP, Google Services)
├── gradle.properties                       # JVM args, configuration cache, parallel build, Kotlin official code style
├── settings.gradle.kts                     # Repositories & rootProject.name ("Safai")
├── metadata.json                           # AI Studio applet metadata ("Safai")
└── DuplicateMusicRemoverUpUntilNow.md      # Historical design/progress doc from earlier project phase
```

---

## 2. Tech Stack

All versions below are sourced directly from `gradle/libs.versions.toml` and `app/build.gradle.kts`.

| Category | Technology / Library | Manifest Version / Config | Purpose |
| :--- | :--- | :--- | :--- |
| **Language & JVM** | Kotlin / Java Target | Kotlin `2.2.10`, Java `17` | Exclusively Kotlin source + Gradle Kotlin DSL |
| **Android SDK / Build** | AGP / Android SDK | AGP `9.1.1`, `compileSdk = 36` (`minorApiLevel = 1`), `minSdk = 26`, `targetSdk = 36` | Android build pipeline + KSP `2.3.6` |
| **UI Framework** | Jetpack Compose + Material 3 | Compose BOM `2024.09.00`, `material3-window-size-class:1.3.1`, `activity-compose:1.10.1` | Declarative UI, adaptive phone/tablet chrome |
| **Icons** | Material Icons | `material-icons-core`, `material-icons-extended` (via BOM) | Vector navigation, status, and tool icons |
| **Navigation** | Jetpack Navigation Compose | `navigation-compose:2.8.9` | String-route backstack management (19 routes; 4 primary hubs) |
| **State & Lifecycle** | Lifecycle ViewModel & Runtime Compose | `lifecycle-*:2.8.7`, `core-ktx:1.18.0` | `StateFlow` + `collectAsStateWithLifecycle()` |
| **Async / Concurrency** | Kotlin Coroutines | `kotlinx-coroutines-core:1.10.2`, `kotlinx-coroutines-android:1.10.2` | Dispatcher-isolated scanning, hashing, IO, and flows |
| **Local Database** | Room + Paging 3 | Room `2.7.0` (`runtime`, `ktx`, `paging`, `compiler`), Paging `3.3.6` | SQLite index (`safai_db` v9), trash/history/rules/checkpoints |
| **Preferences** | Jetpack DataStore (Preferences) | `datastore-preferences:1.1.7` | Reactive app settings (`safai_settings`) & JSON export/import |
| **Background Work** | WorkManager + Foreground Service | `work-runtime-ktx:2.10.0` | Charging/idle periodic scans, auto-clean, trash purge, alerts |
| **Media Transcode / Play** | AndroidX Media3 | `1.5.1` (`exoplayer`, `ui`, `common`, `transformer`, `effect`) | Video/audio playback + HEVC/H.264/audio compression |
| **Image Loading** | Coil + Video Decoder | `coil-compose:2.7.0`, `coil-video:2.7.0` | Async thumbnails (explicit pixel sizing + `AudioAlbumArtCache`) |
| **On-Device Vision / OCR** | Google ML Kit Text Recognition | `com.google.mlkit:text-recognition:16.0.1` | Offline screenshot OCR (OTP/receipt/ticket tagging) |
| **EXIF / Metadata** | AndroidX ExifInterface | `exifinterface:1.4.0` | Photo orientation/EXIF reading & privacy stripping |
| **Security & Biometrics** | AndroidX Biometric + AndroidKeyStore | `biometric:1.1.0` + `javax.crypto` AES-256-GCM | Vault biometric gate, KeyStore encryption, PBKDF2 PINs, `FLAG_SECURE` |
| **Home Widgets** | Jetpack Glance | `glance-appwidget:1.1.1`, `glance-material3:1.1.1` | 4 Home Screen AppWidgets + 30m refresh worker |
| **Cloud AI (Optional)** | Firebase AI Logic + App Check | Firebase BOM `34.15.0` (`firebase-ai`, `appcheck-recaptcha`, `appcheck-debug`), `google-services:4.5.0` | Opt-in Gemini `gemini-3.8-flash` advice, tag cleanup, burst pick |
| **Testing** | JUnit4 + Robolectric + Compose Test | `junit:4.13.2`, `robolectric:4.16.1`, `org.json:20231013`, `kotlinx-coroutines-test:1.10.2`, `androidx.test:core:1.6.1`, `ui-test-junit4` | Local JVM + Robolectric tests (no emulator required) |

### Styling, Routing, and Persistence Notes
- **Styling:** Centralized **Apple Glass + Material 3** token layer (`ui/theme/GlassTokens.kt`, `Theme.kt`, `Color.kt`, `Type.kt`) with 5 `AccentPalette` presets (`MONOCHROME`, `TEAL`, `INDIGO`, `AMBER`, `ROSE`), 4 `ThemeMode` options (`SYSTEM`, `LIGHT`, `DARK`, `SCHEDULE`), 2 light surfaces (`CRISP_WHITE`, `WARM_PAPER`), optional AMOLED black, high-contrast mode, battery-saver transparency fallback, bundled TTF fonts (`SpaceGrotesk`, `PlusJakartaSans`, `JetBrainsMono`), and Android 12+ dynamic color toggle.
- **Dependency Injection:** Pure manual DI via `AppContainer` / `DefaultAppContainer` (`di/AppContainer.kt`) exposed through `LocalAppContainer` and inline `viewModelFactory { ... }`.
- **State / Routing:** `NavHost` (`ui/nav/SafaiNavHost.kt`) uses string route constants (`Route` sealed class in `ui/nav/Routes.kt`) across 4 primary tabs (`home`, `clean`, `storage`, `tools`) + persistent top-bar `Search` (`LocalOpenGlobalSearch`) and `Settings` (`LocalOpenSettings`).

---

## 3. Architecture

### High-Level Module & Data Flow

```text
+-----------------------------------------------------------------------------+
|                               ENTRY POINTS                                  |
|  SafaiApp (Application)  |  MainActivity (FragmentActivity)                 |
|  ScanService (FGS)       |  SafaiQuickCleanTileService  | 4 Glance Widgets  |
+-----------------------------+-----------------------------------------------+
                              |
                              v
+-----------------------------------------------------------------------------+
|                       UI & PRESENTATION LAYER (ui/)                         |
|  AdaptiveScaffold (4 tabs: Compact BottomBar / Medium Rail / Expanded Drawer)  |
|  SafaiNavHost (19 Compose Routes) -> Modular Screens + ViewModels (StateFlow)|
|  Shared Apple Glass UI (Glass*, FilePreviewSheet, Treemap, Compare Players) |
+-----------------------------+-----------------------------------------------+
                              | invokes (via LocalAppContainer / ViewModelFactory)
                              v
+-----------------------------------------------------------------------------+
|                        DOMAIN LAYER (domain/)                               |
|  UseCases: ScanUseCase, SafeCleanupUseCase, SmartCleanUseCase, TrashUseCase,|
|            RecommendKeeperUseCase, ComputeStorageDiffUseCase,               |
|            ComputeHealthScoreUseCase                                        |
|  Models:   MediaFile, MediaCategory, MatchType, JunkItem, SavingsMilestone  |
+-----------------------------+-----------------------------------------------+
                              | coordinates
                              v
+-----------------------------------------------------------------------------+
|                     DATA & ENGINE LAYER (data/ & core/)                     |
|  Scan Engines: FileScanner (delta mtime + FolderAccessStatus),              |
|                MediaStoreScanner, Hasher (mmap), PerceptualHash,            |
|                AudioFingerprint, DocumentSimilarity, VideoSimilarityMatcher |
|  Utilities:    JunkScanner, OrphanedFolderInspector, SocialMediaScanner,    |
|                QuickFolderScanner, ApkAndDownloadInspector, MediaCompressor |
|                PhotoQualityAnalyzer, BurstShotDetector, CorruptMediaDetector|
|                ScreenshotOcrIndexer (ML Kit), FolderZipArchiver,            |
|                ExifPrivacyStripper, SecureShredder, StorageReportExporter   |
|  Cloud AI:     GeminiAdvisorService (Opt-in + Consent Gated, gemini-3.8-flash)|
|  Security:     VaultRepository + VaultCryptoManager + VaultPinCrypto        |
|  Repositories: FileRepository, StatsRepository, CleanupHistoryRepository,   |
|                SmartRulesRepository, SettingsRepository                     |
+-----------------------------+-----------------------------------------------+
                              | persists / reads
                              v
+-----------------------------------------------------------------------------+
|                      STORAGE & SYSTEM APIS                                  |
|  Room DB ("safai_db" v9, 14 Entities) | DataStore ("safai_settings")        |
|  AndroidKeyStore ("safai_private_vault_aes_v1") | Local FS + MediaStore/SAF |
|  Crash Log ("filesDir/crash.log") | DiagnosticsLog ("filesDir/diagnostics") |
+-----------------------------------------------------------------------------+
```

### Architectural Patterns & Layer Boundaries
- **Pattern:** Single-activity **MVVM + Domain UseCases + Manual DI (`AppContainer`)**. All 19 screens cleanly separate state/coroutines into dedicated `ViewModel`s (including `CleanupHistoryViewModel`, `SmartRulesViewModel`, and `SoundStudioViewModel`) and modular UI sub-files (`Home*Section.kt`, `Settings*Section.kt`, `Duplicates*`, `PrivateVault*`, `PhotoAudit*`, `Junk*`, `Storage*`, `Compare*`).
- **Where Logic Lives:**
  - **UI Layer (`ui/`):** Modular Compose sections, cards, dialogs, and Apple Glass `Glass*` primitives rendering `StateFlow` state from feature `ViewModel`s.
  - **Domain Layer (`domain/`):** Multi-step orchestration (`ScanUseCase`, `SafeCleanupUseCase`, `SmartCleanUseCase`, `TrashUseCase`, keeper scoring, snapshot diffing, health scoring) and plain Kotlin domain models.
  - **Data / Engine Layer (`data/`):** File I/O, cryptographic operations, Room v9 DAOs, DataStore serialization, Media3 transcoding, OCR indexing, SAF folder helpers, and opt-in consent-gated Firebase AI calls.
  - **Core (`core/`):** Cross-cutting runtime helpers (`StorageAccess`, `PermissionHealthGuard`, `ProtectedPathMatcher`, `SafeFileActions`, `Formatters`, `DiagnosticsLogger`, `AppCheckInit`).
- **Entry Points:**
  - `SafaiApp.onCreate()` installs an uncaught exception crash logger (`filesDir/crash.log` + `safai_crash_prefs`), creates `DefaultAppContainer`, initializes `NotificationChannels`, configures Coil `ImageLoader` (`15%` memory cache, `48 MB` disk cache, `VideoFrameDecoder`), and schedules 6 periodic WorkManager tasks (gated by `WORKERS_BOOTSTRAP_VERSION = 8`).
  - `MainActivity.onCreate()` initializes AppCheck, enables edge-to-edge, reads crash recovery markers, parses incoming `ACTION_SEND`/`ACTION_SEND_MULTIPLE` share URIs (via manifest `<activity-alias android:name=".ShareToVaultAlias">`) and `"route"` string extras, and mounts `SafaiTheme` + `AdaptiveScaffold`.

---

## 4. Features (Current)

### 4.1 Home Dashboard, Live Scanner & Health Score
- **Summary:** Central command center showing device storage metrics, 0–100 health score, scan progress, Smart Clean launcher, AI Advisor, and customizable tool shortcuts.
- **User-Facing Behavior:** Choose a `ScanProfile` (`FULL`, `QUICK`, `MEDIA_ONLY`, `DUPLICATES_FAST`, `DEEP_AUDIT`) on the Home Hero, run a full or delta-sync foreground scan (`ScanService`), respond to the one-tap Permission-Upgrade Re-Scan banner when transitioning from `MEDIA_ONLY` to `FULL`, cancel/resume interrupted scans via checkpoints, view reclaimable space, inspect 7-day storage growth (`WeeklyGrowthInsightsCard`, `StorageForecastCard`), reorder/hide home tool cards (`HomeToolCustomizerSheet`), view cleanup milestone badges (`CleanupMilestoneSheet`), open an interactive safety tour (`SafetyTourSheet`), or tap "1-Tap Smart Clean" with dry-run confirmation.
- **Files:** `ui/home/HomeScreen.kt`, `ui/home/HomeViewModel.kt`, `ui/home/HomeHeroAndOverviewSection.kt`, `ui/home/HomeBanners.kt`, `ui/home/HomeDashboardCards.kt`, `ui/home/HomeToolCustomizerSheet.kt`, `service/ScanService.kt`, `data/scan/ScanProgressModels.kt`, `domain/usecase/ScanUseCase.kt`, `domain/usecase/ComputeHealthScoreUseCase.kt`, `domain/usecase/SmartCleanUseCase.kt`, `data/scan/FileScanner.kt`, `data/scan/ThermalThrottleController.kt`
- **Data / APIs:** Room (`scan_sessions`, `scanned_files`, `duplicate_groups`, `scan_checkpoints`, `folder_sync_stamps`), DataStore (`AppSettings` including `lastScanAccessMode`, `dismissedUpgradePromptScanAtMs`), `StatFs`, `BatteryManager`/`PowerManager` (thermal throttling), Android `NotificationManager`.
- **Edge Cases & Limitations:** Without `MANAGE_EXTERNAL_STORAGE`, scanning degrades to `StorageAccess.Mode.MEDIA_ONLY` (`MediaStoreScanner`), omitting arbitrary folders, documents, and APKs. `FileScanner` explicitly reports `FolderAccessStatus` (`RESTRICTED_BY_ANDROID` vs `SAF_GRANTED`) for `Android/data` and `Android/obb`.
- **Status:** ✅ Working

### 4.2 Multi-Modal Duplicate Detection & Resolution
- **Summary:** Groups exact and near-duplicate files across images, audio, videos, documents, archives, and APKs using multi-stage filtering and Union-Find clustering.
- **User-Facing Behavior:** Filter groups by media category (`AUDIO`, `IMAGE`, `VIDEO`, `DOCUMENT`, `ARCHIVE`, `APK`, `OTHER`), search/sort, inspect group cards (`DuplicateGroupCard`), preview dry-run keeper flips (`RulePresetPreviewDialog` in `DuplicatesScreen` and `SettingsScreen`) before applying rule presets (`BALANCED`, `BEST_QUALITY`, `NEWEST_KEEPER`, `SPACE_SAVER`), batch-trash selected duplicates with undo snackbar, mark false positives as exclusions (`exclusions` table), rename or batch-edit tags (`BatchAudioMetadataEditorDialog`), or open side-by-side comparison.
- **Files:** `domain/usecase/ScanUseCase.kt`, `domain/usecase/RecommendKeeperUseCase.kt`, `data/scan/Hasher.kt`, `data/scan/PerceptualHash.kt`, `data/scan/AudioFingerprint.kt`, `data/scan/DocumentSimilarity.kt`, `data/scan/VideoSimilarityMatcher.kt`, `data/scan/UnionFind.kt`, `data/scan/Names.kt`, `ui/duplicates/DuplicatesScreen.kt`, `ui/duplicates/DuplicatesViewModel.kt`, `ui/duplicates/DuplicateGroupCard.kt`, `ui/duplicates/DuplicatesListSection.kt`
- **Data / APIs:** Room (`scanned_files`, `duplicate_groups`, `duplicate_members`, `exclusions`), `Hasher` memory-mapped (`FileChannel.map`) quick + full SHA/MD5 hashing, MediaMetadataRetriever (`VideoSimilarityMatcher`), `AudioFingerprint`.
- **Edge Cases & Limitations:** Large perceptual/name similarity comparisons scale heuristically (`ScanUseCase` runs bucketed comparisons) and depend on `ScanUseCase` having populated Room tables first.
- **Status:** ✅ Working

### 4.3 Side-by-Side Media Compare & Audio Visualizer
- **Summary:** Dedicated comparison screen for inspecting files within a duplicate group before keeping or trashing.
- **User-Facing Behavior:** Compare images using synchronized pinch-to-zoom loupe or interactive split-curtain slider (`ImageCurtainComparison`), compare two videos in lockstep with ExoPlayer (`VideoComparePlayer`), compare audio tracks with waveform/spectrogram visualizations (`AudioWaveformVisualizer`, `AudioSpectrogramVisualizer`) and `PlayerCoordinator`, inspect metadata (`MetadataEditorDialog`), lock exclusions, or ask Gemini AI (`GeminiAdvisorService.pickBestBurstKeeper`) to pick the sharpest burst shot.
- **Files:** `ui/duplicates/CompareScreen.kt`, `ui/duplicates/CompareViewModel.kt`, `ui/duplicates/CompareImageComponents.kt`, `ui/duplicates/CompareMediaComponents.kt`, `ui/duplicates/PlayerCoordinator.kt`, `ui/components/ImageCurtainComparison.kt`, `ui/components/VideoComparePlayer.kt`, `ui/components/AudioWaveformVisualizer.kt`, `ui/components/AudioSpectrogramVisualizer.kt`
- **Data / APIs:** Room (`duplicate_groups`, `duplicate_members`, `exclusions`), Media3 `ExoPlayer`, Coil, `GeminiAdvisorService` (opt-in).
- **Edge Cases & Limitations:** Depends on valid `groupId` navigation argument; cloud burst-keeper recommendations require explicit user opt-in, network, and Firebase App Check.
- **Status:** ✅ Working

### 4.4 Junk Cleaner, Orphaned App Data & Large Files
- **Summary:** Scans temporary/cache files, empty items, `.thumbnails`, old APKs, old Downloads/Screenshots, orphaned `Android/data`/`Android/media` folders, and large files.
- **User-Facing Behavior:** Scan junk categories (protected by `JunkScanner.isSafeZeroByteJunk` blocking dotfiles/`.nomedia`/`.keep`/`.gitkeep`/`/.git`/`/Android/data` and `JunkScanner.isStaleIncompleteDownload` sparing `<24h` active downloads & `~$` Office locks), toggle selections, view paged large files (`pagedLargeFiles` via Room Paging 3) with sticky folder headers and range drag-select (`RangeDragSelectable`), ignore/protect folders with undo, rename large files, clean selected categories, or clean a single category safely via `SafeCleanupUseCase` (staging user-recoverable assets in Recycle Bin and logging idempotent history + savings metrics).
- **Files:** `ui/junk/JunkScreen.kt`, `ui/junk/JunkViewModel.kt`, `ui/junk/JunkSections.kt`, `data/junk/JunkScanner.kt`, `data/junk/OrphanedFolderInspector.kt`, `domain/usecase/SafeCleanupUseCase.kt`, `ui/inspector/ApkInspectorScreen.kt`, `ui/inspector/ApkInspectorViewModel.kt`, `data/inspector/ApkAndDownloadInspector.kt`
- **Data / APIs:** File system traversal (`File.walkTopDown`), SAF persisted tree grants, `PackageManager` (`OrphanedFolderInspector`, `ApkAndDownloadInspector`), Room (`scanned_files`, `scan_sessions`, `cleanup_history`), `SafeCleanupUseCase`, `StatFs`.
- **Edge Cases & Limitations:** Android 11+ restricts direct access to `Android/data` on many devices unless granted via `ACTION_OPEN_DOCUMENT_TREE` SAF (`FolderAccessStatus.RESTRICTED_BY_ANDROID` is surfaced honestly in UI).
- **Status:** ✅ Working

### 4.5 Photo Quality Audit, Burst Picker, Exif Privacy & Screenshot OCR
- **Summary:** Identifies blurry, dark, corrupt photos, camera bursts, receipts/documents, and sensitive screenshot text using offline analyzers and ML Kit OCR.
- **User-Facing Behavior:** Audit camera roll for blurry (`sharpness`), dark (`brightness`), or corrupt media (`CorruptMediaDetector`); inspect burst groups (`BurstShotDetector`); search indexed screenshots by OCR-extracted text or auto-detected tags (OTP, receipts, tickets, QR/UPI); bulk-strip GPS/camera/timestamp EXIF metadata (`ExifPrivacyStripper`) with Recycle Bin backups; or trigger opt-in Gemini burst keeper pick (`pickBestBurstKeeper`).
- **Files:** `ui/audit/PhotoAuditScreen.kt`, `ui/audit/PhotoAuditViewModel.kt`, `ui/audit/PhotoAuditTabs.kt`, `ui/audit/PhotoAuditCards.kt`, `data/quality/PhotoQualityAnalyzer.kt`, `data/quality/BurstShotDetector.kt`, `data/quality/CorruptMediaDetector.kt`, `data/quality/ReceiptAndBlurDetector.kt`, `data/quality/ScreenshotOcrIndexer.kt`, `data/privacy/ExifPrivacyStripper.kt`
- **Data / APIs:** Room (`image_quality`, `screenshot_ocr_index`, `scanned_files`), Android `ExifInterface`, `com.google.mlkit.vision.text.TextRecognition`, optional `GeminiAdvisorService`.
- **Edge Cases & Limitations:** Running ML Kit OCR across thousands of screenshots is CPU-intensive; relies on scan-populated media paths.
- **Status:** ✅ Working

### 4.6 Storage Analyzer, App Footprint Inspector & Report Exporter
- **Summary:** Interactive storage breakdown with treemap folder drill-down, app data/cache inspector, folder growth diffs, and PDF/CSV report export.
- **User-Facing Behavior:** Inspect total/used/free storage, browse category breakdown charts (`StorageBreakdownChart`, `StorageVisualizationDashboard`), drill into folders via interactive squarified treemap (`TreemapStorageHeatmap`), compare folder growth against prior scans (`StorageGrowthDiffCard`, `ComputeStorageDiffUseCase`), inspect installed app storage/cache bloat (`AppStorageFootprintCard` when `PACKAGE_USAGE_STATS` granted), launch multi-pass `SecureShredder` or `FolderZipArchiver`, browse folders (`FileExplorerDrawer`), and export/share CSV or multi-page PDF cleanup reports (`StorageReportExporter`).
- **Files:** `ui/storage/StorageScreen.kt`, `ui/storage/StorageViewModel.kt`, `data/storage/StorageAnalyzer.kt`, `data/report/StorageReportExporter.kt`, `data/cleaner/FolderZipArchiver.kt`, `data/privacy/SecureShredder.kt`, `ui/components/TreemapStorageHeatmap.kt`, `ui/components/AppStorageFootprintCard.kt`, `ui/components/FileExplorerDrawer.kt`
- **Data / APIs:** `StorageStatsManager` (`PACKAGE_USAGE_STATS`), `StatFs`, `PdfDocument`, `FileProvider`, Room (`scan_folder_snapshots`, `cleanup_history`, `scanned_files`).
- **Edge Cases & Limitations:** Per-app cache/data totals require the user to manually grant Usage Access (`PACKAGE_USAGE_STATS`) in Android Settings.
- **Status:** ✅ Working

### 4.7 Media Compressor (Image, Audio, Video Transcoding)
- **Summary:** Shrinks oversized videos, images, and audio tracks via Media3 `Transformer` and bitmap re-encoding while safely backing up originals to Recycle Bin.
- **User-Facing Behavior:** Browse eligible compressible media (`>1 MB` images, `>3 MB` or `>=256 kbps` audio, `>15 MB` videos), preview side-by-side JPEG/WebP quality compression (`CompressionPreviewResult`), choose video presets (`HEVC_1080P`, `HEVC_720P`, `H264_BALANCED`), run batch or single-file compression with live progress, and preserve originals in Recycle Bin.
- **Files:** `ui/compress/MediaCompressorScreen.kt`, `ui/compress/MediaCompressorViewModel.kt`, `data/compress/MediaCompressor.kt`
- **Data / APIs:** Media3 `Transformer` (`androidx.media3:media3-transformer`, `media3-effect`), `BitmapFactory` / `Bitmap.compress`, `RecycleBinManager`, `MediaScannerConnection`.
- **Edge Cases & Limitations:** Requires device hardware/software codec support for HEVC; batch video transcoding takes noticeable time/battery on long 4K clips.
- **Status:** ✅ Working

### 4.8 Social Media & Quick Folder Cleaners
- **Summary:** Specialized cleaners for WhatsApp/Telegram/messaging caches, forwarded memes/status videos, voice notes, and quick folders (Downloads, Screenshots, Bluetooth, Recordings).
- **User-Facing Behavior:** Inspect WhatsApp/social received vs sent images, videos, documents, voice notes (`Audio` memos), forwarded meme clusters, and hidden `.Statuses` clips; inspect quick folders by age/size (`QuickFolderScanner`), move clutter to Recycle Bin, or zip-archive stale Downloads (`FolderZipArchiver`).
- **Files:** `ui/social/SocialCleanerScreen.kt`, `ui/social/SocialCleanerViewModel.kt`, `data/social/SocialMediaScanner.kt`, `ui/folders/QuickFolderCleanerScreen.kt`, `ui/folders/QuickFolderCleanerViewModel.kt`, `data/cleaner/QuickFolderScanner.kt`
- **Data / APIs:** Direct `File` traversal over standard WhatsApp (`Android/media/com.whatsapp/WhatsApp` and legacy `WhatsApp/`), Telegram, Downloads, Screenshots, Recordings paths; `TrashUseCase`, `FolderZipArchiver`.
- **Edge Cases & Limitations:** Depends on `MANAGE_EXTERNAL_STORAGE` for full folder visibility across `Android/media/` and non-media documents.
- **Status:** ✅ Working

### 4.9 Encrypted Private Vault (Disguise & `.sfvault` Backup)
- **Summary:** Stores sensitive photos, videos, audio, PDFs, and text files inside an AES-256-GCM encrypted private container with Biometric + PIN/Decoy-PIN protection.
- **User-Facing Behavior:** Receive files via Android Share sheet (`ShareToVaultAlias`) or import from device storage/SAF picker, authenticate via BiometricPrompt or PIN keypad (with optional Calculator/Security disguise mode + separate Decoy PIN that opens an empty decoy view), preview media in secure temporary cache purged on backgrounding (`SafaiApp.onTrimMemory`), restore files out to storage, or export/import password-encrypted `.sfvault` backup archives (`VaultPinCrypto`).
- **Files:** `ui/vault/PrivateVaultScreen.kt`, `ui/vault/PrivateVaultViewModel.kt`, `ui/vault/VaultMediaViewer.kt`, `data/vault/VaultRepository.kt`, `data/vault/VaultCryptoManager.kt`, `data/vault/VaultPinCrypto.kt`
- **Data / APIs:** `AndroidKeyStore` (`safai_private_vault_aes_v1` 256-bit GCM master key), PBKDF2-HMAC-SHA256 (`60k` iters PIN hash / `80k` iters archive key derivation), `BiometricPrompt` (requires `MainActivity : FragmentActivity`), Room (`vault_items`), `filesDir/private_vault/`, `cacheDir/vault_preview_tmp/`.
- **Edge Cases & Limitations:** Forgetting both PIN and biometrics has no recovery mechanism (by zero-knowledge design). `PrivateVaultScreen` enforces `FLAG_SECURE`, inactivity/background (`ON_STOP`) auto-lock, and PIN/disguise verification when configured.
- **Status:** ✅ Working

### 4.10 Smart Clean Rules Engine & Simulator
- **Summary:** User-defined automated cleanup rules with live match preview and scheduled auto-clean opt-in.
- **User-Facing Behavior:** Create, toggle, edit, and delete rules targeting sources (Downloads, Screenshots, WhatsApp, APKs, etc.) filtered by minimum age (days), minimum size (MB), and filename substring, choosing actions (Trash, Vault, Compress), previewing exact matching files & bytes before running (`SmartCleanRulesScreen`), or opting a rule into weekly Auto-Clean (`includeInAutoClean`).
- **Files:** `ui/rules/SmartCleanRulesScreen.kt`, `ui/rules/SmartRulesViewModel.kt`, `data/rules/SmartRulesRepository.kt`, `service/AutoCleanWorker.kt`
- **Data / APIs:** Room (`smart_rules`, `scanned_files`), `QuickFolderScanner`, `SocialMediaScanner`, `SafeCleanupUseCase`, `VaultRepository`, `CleanupHistoryRepository`.
- **Edge Cases & Limitations:** Rule simulation evaluates disk/cache matches asynchronously on `ioDispatcher` inside `SmartRulesViewModel`.
- **Status:** ✅ Working

### 4.11 Recycle Bin & Cleanup Activity History (With Rollback)
- **Summary:** 30-day safe staging trash bin plus searchable audit timeline with monthly streak heatmap and one-tap batch rollback.
- **User-Facing Behavior:** Browse trashed files by category/date, inspect preview (`FilePreviewSheet`), restore individual or batch items to original paths with explicit `RestoreConflictPolicy`, export trash contents as ZIP, empty trash, purge expired items automatically via `TrashPurgeWorker`, or inspect `CleanupHistoryScreen` (streaks heatmap, timeline grouped by tool source, and one-tap rollback of Recycle Bin batches).
- **Files:** `ui/recyclebin/RecycleBinScreen.kt`, `ui/recyclebin/RecycleBinViewModel.kt`, `data/trash/RecycleBinManager.kt`, `domain/usecase/TrashUseCase.kt`, `ui/history/CleanupHistoryScreen.kt`, `ui/history/CleanupHistoryViewModel.kt`, `data/repository/CleanupHistoryRepository.kt`, `ui/components/CleanupTimelineCard.kt`, `service/TrashPurgeWorker.kt`
- **Data / APIs:** Room (`recycle_bin`, `cleanup_history`), `FileOps` (move + `MediaScannerConnection` rescan), `WorkManager`.
- **Edge Cases & Limitations:** Rollback is only possible for operations that moved files to Recycle Bin (`trashIdsCsv` non-empty); permanently shredded (`SecureShredder`) or directly deleted temp/cache items cannot be rolled back.
- **Status:** ✅ Working

### 4.12 Cloud AI Advisor (Opt-In) & Ringtone & Sound Studio
- **Summary:** Consent-gated Gemini (`gemini-3.8-flash`) advisor/tagger/burst-picker plus an offline prompt-driven procedural WAV Ringtone & Sound Studio.
- **User-Facing Behavior:** Explicitly opt into Cloud AI via Settings Privacy Center or `CloudAiConsentDialog` before calling `GeminiAdvisorService` (`analyzeStorageClutter`, `suggestAudioTagsBatch`, `pickBestBurstKeeper`); or use **Ringtone & Sound Studio** (`AiMusicStudioScreen` + `SoundStudioViewModel`) where `PromptSynthInterpreter` maps natural cues (mood, tempo, scale, harmonic brightness, rhythm texture) into `AudioSynthesizer` WAV synthesis with interactive pointer tap/drag waveform seeking.
- **Files:** `data/ai/GeminiAdvisorService.kt`, `core/AppCheckInit.kt`, `ui/screens/AiMusicStudioScreen.kt`, `ui/screens/SoundStudioViewModel.kt`, `ui/screens/SoundStudioComponents.kt`, `util/AudioSynthesizer.kt`
- **Data / APIs:** Opt-in Firebase AI (`Firebase.ai.generativeModel("gemini-3.8-flash")` with JSON `Schema`) + `FirebaseAppCheck`; offline PCM WAV writer (`AudioSynthesizer`) + Android `MediaPlayer`.
- **Edge Cases & Limitations:** Cloud AI stays disabled (`100%` offline) unless opted in and `app/google-services.json` is supplied; Ringtone & Sound Studio executes deterministically offline.
- **Status:** ✅ Working

### 4.13 Background Automation, Home Screen Widgets & Quick Settings Tile
- **Summary:** Periodic charging/idle WorkManager maintenance, storage bloat alerts, 4 Jetpack Glance Home widgets, App Shortcuts, and a Quick Settings tile.
- **User-Facing Behavior:** Pin 4 home widgets (`StorageWidget`, `SafaiWidget`, `QuickActionsWidget`, `CleanedWidget`) themed with current accent/dark settings and showing weekly goal/streak & low-space badges; add the Android Quick Settings "Smart Clean" tile (`SafaiQuickCleanTileService`); receive low-space (`<threshold%`) alerts deep-linking to `"smart_clean"` and bloat-spike notifications deep-linking directly to `"storage"` (`MainActivity.EXTRA_ROUTE = "route"` with `"launch_route"` fallback).
- **Files:** `service/AutoScanWorker.kt`, `service/AutoCleanWorker.kt`, `service/TrashPurgeWorker.kt`, `service/CleanupReminderWorker.kt`, `service/StorageAlertWorker.kt`, `service/SafaiQuickCleanTileService.kt`, `widget/SafaiGlanceWidget.kt`, `widget/Widgets.kt`, `widget/WidgetRefreshWorker.kt`, `app/src/main/res/xml/shortcuts.xml`
- **Data / APIs:** WorkManager (`6` unique periodic jobs in `SafaiApp`), Glance `GlanceAppWidget`, Android `TileService`, `StatFs`, `NotificationManager`.
- **Edge Cases & Limitations:** Notification deep links rely on `POST_NOTIFICATIONS` grant on Android 13+.
- **Status:** ✅ Working

### 4.14 Settings, Customization, Diagnostics & Onboarding
- **Summary:** Comprehensive preference suite covering scan filters, duplicate presets, theme/accessibility, exclusions/protected paths, Privacy Center, JSON config backup, and diagnostics.
- **User-Facing Behavior:** Step through 1st-run `OnboardingScreen`, tune scan/cleaning thresholds, configure Privacy Center (`cloudAiEnabled`, OCR index clear, diagnostics export), manage excluded/priority/protected folders and persisted SAF tree grants, toggle theme/palette/AMOLED/night schedule/font scale/high contrast/reduce motion/haptics, export/import `AppSettings` JSON or duplicate-group CSV reports, and inspect/export `DiagnosticsLogger` logs and `filesDir/crash.log`.
- **Files:** `ui/onboarding/OnboardingScreen.kt`, `ui/onboarding/OnboardingViewModel.kt`, `ui/settings/SettingsScreen.kt`, `ui/settings/SettingsViewModel.kt`, `ui/settings/SettingsPrivacySection.kt`, `ui/settings/SettingsAppearanceSection.kt`, `ui/settings/SettingsScanRulesSection.kt`, `ui/settings/SettingsBackupDiagnosticsSection.kt`, `data/settings/SettingsRepository.kt`, `core/DiagnosticsLogger.kt`, `core/PermissionHealthGuard.kt`
- **Data / APIs:** DataStore (`safai_settings`), `FileProvider`, Room (`exclusions`, `duplicate_groups`, `screenshot_ocr_index`).
- **Edge Cases & Limitations:** Vault PIN hashes/salts and secrets are intentionally omitted from `SettingsRepository.encode` JSON backup and `DiagnosticsLogger`.
- **Status:** ✅ Working

---

## 5. UI / UX

### Screen-by-Screen Inventory (19 Routes)

| Route Path (`Routes.kt`) | Screen Composable | ViewModel / Controller | Role & Primary Interactions |
| :--- | :--- | :--- | :--- |
| `onboarding` | `OnboardingScreen` | `OnboardingViewModel` | First-run welcome, `MANAGE_EXTERNAL_STORAGE` / scoped media grant flow |
| `home` | `HomeScreen` | `HomeViewModel` | Dashboard hero ring, live scan progress, Smart Clean, Global Search, AI Advisor, growth cards, customizable tools |
| `clean` | `CleanHubScreen` | Live `StatsRepository` + `ScanStateHolder` | Primary Clean tab hub: Smart Clean hero, Duplicates, Photo Audit, Junk, Quick Folders, Social Cleaner, APK Inspector |
| `tools` | `ToolsHubScreen` | Live `StatsRepository` + Vault/Rule DAOs | Primary Tools tab hub: Privacy Center status, Private Vault, Compressor, Sound Studio, Recycle Bin, Smart Rules, History |
| `duplicates` (`?category={category}`) | `DuplicatesScreen` | `DuplicatesViewModel` | Filterable duplicate groups, rule selector, batch select/trash, audio/metadata batch editor |
| `compare/{groupId}` | `CompareScreen` | `CompareViewModel` | Photo pinch-zoom/curtain compare, dual ExoPlayer video compare, audio waveform/spectrogram, AI burst pick |
| `junk` | `JunkScreen` | `JunkViewModel` | Junk categories scan, paged large files with sticky folder headers & drag-select, ignore folder |
| `storage` | `StorageScreen` | `StorageViewModel` | Primary Storage tab: interactive treemap drill-down, app footprint inspector, storage diffs, ZIP archiver, shredder, PDF/CSV export |
| `settings` | `SettingsScreen` | `SettingsViewModel` | Top-bar Settings: Privacy Center, scan/cleaning rules, theme/accent/schedule/accessibility, SAF grants, JSON/CSV backup, diagnostics |
| `recycle_bin` | `RecycleBinScreen` | `RecycleBinViewModel` | Recoverable 30-day trash list, preview, conflict-safe restore, ZIP export, empty bin, link to history |
| `compressor` | `MediaCompressorScreen` | `MediaCompressorViewModel` | Image/Audio/Video compression list, quality slider preview, HEVC/H.264 presets |
| `ai_music_studio` | `AiMusicStudioScreen` | `SoundStudioViewModel` | **Ringtone & Sound Studio**: `PromptSynthInterpreter`-driven synth + interactive seekable waveform |
| `social_cleaner` | `SocialCleanerScreen` | `SocialCleanerViewModel` | WhatsApp/Telegram clutter, voice notes organizer, meme/status clusters |
| `photo_audit` | `PhotoAuditScreen` | `PhotoAuditViewModel` | Blurry/dark/corrupt/burst photo tabs, ML Kit OCR screenshot search, bulk EXIF stripper |
| `private_vault` | `PrivateVaultScreen` | `PrivateVaultViewModel` | `FLAG_SECURE` + auto-lock + Disguise/PIN/Biometric gate, encrypted media grid, share-intent import, `.sfvault` export/import |
| `apk_inspector` | `ApkInspectorScreen` | `ApkInspectorViewModel` | Installed vs obsolete/duplicate APKs and stale installer cleanup |
| `quick_folders` | `QuickFolderCleanerScreen` | `QuickFolderCleanerViewModel` | Downloads, Screenshots, Recordings, Bluetooth folder age/size cleanup & ZIP archive |
| `cleanup_history` | `CleanupHistoryScreen` | `CleanupHistoryViewModel` | Monthly streak heatmap, grouped cleanup timeline, idempotent Recycle Bin batch rollback |
| `smart_rules` | `SmartCleanRulesScreen` | `SmartRulesViewModel` | Custom rule CRUD, live dry-run match preview, execute or schedule in Auto-Clean |

### Design System, Colors, Typography & Spacing
- **Design System:** **Apple Glass + Material 3** token layer (`ui/theme/GlassTokens.kt`, `Color.kt`, `Theme.kt`, `Type.kt`, `Shape.kt`, `Motion.kt`) paired with reusable `Glass*` primitives (`GlassComponents.kt`, `GlassNavigation.kt`, `GlassOverlays.kt`, `GlassFeedback.kt`, `SafaiScreenChrome.kt`, `CommonComponents.kt`, `TwoPaneSplitLayout`, `QuickActionsModalSheet`). See `SAFAI_DESIGN_SYSTEM.md`.
- **Color Palette (`ui/theme/Color.kt`, `data/settings/SettingsRepository.kt`):**
  - **Accents (`AccentPalette`, Dark Primary / Light Primary):**
    - `TEAL` (Default): `#2DD4BF` / `#0F766E` (Secondary: `#818CF8` / `#4338CA`)
    - `MONOCHROME`: `#F8FAFC` / `#111827` (Secondary: `#CBD5E1` / `#475569`)
    - `INDIGO`: `#818CF8` / `#4338CA` (Secondary: `#38BDF8` / `#0369A1`)
    - `AMBER`: `#FBBF24` / `#B45309` (Secondary: `#2DD4BF` / `#0F766E`)
    - `ROSE`: `#FB7185` / `#BE123C` (Secondary: `#A78BFA` / `#6D28D9`)
  - **Surfaces:**
    - Dark / AMOLED: `DarkBg = #000000`, `DarkCanvas = #080A0E`, `DarkSurface = #101319`, `DarkSurface2 = #171C25`, `DarkSurface3 = #202734`, `DarkOutline = #333D4D`, `DarkText = #FFFFFF`, `DarkTextDim = #CBD5E1`.
    - Crisp Light: `LightBg = #F8F9FB`, `LightSurface = #FFFFFF`, `LightSurface2 = #F1F3F6`, `LightSurface3 = #E7EAEF`, `LightOutline = #DFE3EA`, `LightText = #111827`, `LightTextDim = #4B5563`.
    - Warm Paper Light: `WarmPaperBg = #FAF7F2`, `WarmPaperSurface = #FFFFFDF9`, `WarmPaperSurface2 = #F3EDE2`, `WarmPaperSurface3 = #E9E0D1`, `WarmPaperOutline = #E0D6C6`, `WarmPaperText = #1C1917`, `WarmPaperTextDim = #57534E`.
  - **Semantic & Media Categories:** `Success = #22C55E`, `Warning = #F59E0B`, `Danger = #EF4444`, `Gold400 = #F5C451`, `CatAudio = #8B7CF6`, `CatImage = #0EA5E9`, `CatVideo = #F43F5E`, `CatDocument = #F59E0B`, `CatArchive = #F97316`, `CatApk = #10B981`, `CatOther = #94A3B8`.
- **Typography (`ui/theme/Type.kt`):**
  - Bundled fonts in `app/src/main/res/font/`: `SpaceGroteskFamily` (`displayLarge` 42sp, `headlineLarge` 28sp, `headlineMedium` 24sp, `titleLarge` 20sp), `PlusJakartaFamily` (`titleMedium` 16sp through `labelSmall` 11sp), `JetBrainsMonoFamily` (`MonoMetricStyle` 12sp Medium with `fontFeatureSettings = "tnum"`).
  - Supports user `FontScalePreset` (`COMPACT` 0.92×, `STANDARD` 1.0×, `LARGE` 1.12×) multiplied into `LocalDensity.fontScale`.
- **Shapes & Spacing (`Shape.kt`, `Color.kt`, `GlassTokens.kt`):**
  - `SafaiShapes`: `extraSmall = 8.dp`, `small = 12.dp`, `medium = 16.dp`, `large = 24.dp`, `extraLarge = 32.dp`; Apple Glass corners `Chrome = 26.dp`, `Card = 22.dp`, `Sheet = 28.dp`, `Pill = 999.dp`.
  - `Spacing`: `xxs=4.dp`, `xs=8.dp`, `sm=12.dp`, `md=16.dp`, `lg=20.dp`, `xl=24.dp`, `xxl=32.dp`, `xxxl=48.dp`.
  - `Sizes`: `touch=48.dp`, `thumb=56.dp`, `thumbLg=72.dp`, `bottomBar=68.dp`, `railWidth=88.dp`, `drawerWidth=280.dp`, `maxContent=1040.dp`, `maxContentNarrow=720.dp`.

### Navigation, Responsiveness, Accessibility & Motion
- **Navigation Model:** 4 top-level tabs (`home`, `clean`, `storage`, `tools`) in `AdaptiveScaffold.kt` + persistent top-bar **Global Search** (`LocalOpenGlobalSearch`) and **Settings** (`LocalOpenSettings`) actions, `QuickActionsModalSheet` (`LocalOpenQuickActions`), and hub cards for all 19 routes.
- **Responsiveness (`WindowWidthSizeClass`):**
  - `Compact`: Frosted bottom `GlassNavigationBar` (only shown on the 4 top-level destinations, respecting `WindowInsets.navigationBars`).
  - `Medium`: `88.dp` `GlassNavigationRail` + vertical divider.
  - `Expanded`: `280.dp` `GlassNavigationDrawerSheet` + `TwoPaneSplitLayout` (`ui/components/AdaptivePaneLayout.kt`).
- **Accessibility:** Minimum `48.dp` touch target (`Sizes.touch`, `minimumInteractiveComponentSize()`), high-contrast / `LocalReduceTransparency` / `LocalIsPowerSaveMode` fallbacks (`useBlur = false`, `alpha >= 0.98f`), `ReduceMotion` (`settings.reduceMotion` OR system `ANIMATOR_DURATION_SCALE == 0f`), and `SafaiHaptics`.
- **Animations & Look/Feel:** Frosted Apple Glass chrome with API 31+ backdrop-only `RenderEffect` blur (`22.dp` chrome / `26.dp` sheet), specular `1.dp` vertical highlight rims, `260ms` animated theme transitions, spring transitions, `0.97f` tactile press scale, and tabular numerals (`tnum`).

---

## 6. Data & State

### Room Database Schema (`safai_db`, Version `9`, `exportSchema = true`)
Defined in `app/src/main/java/com/example/data/db/Entities.kt` & `AppDatabase.kt` (14 tables, 13 DAOs in `Daos.kt`, full migrations `1_2`..`8_9`):

| Table Name (`@Entity`) | Primary Key | Key Columns & Types | Purpose |
| :--- | :--- | :--- | :--- |
| `scanned_files` | `path: String` | `name`, `sizeBytes: Long`, `modifiedMs: Long`, `category`, `mime?`, `extension`, `durationMs?`, `bitrateKbps?`, `sampleRateHz?`, `title?`, `artist?`, `album?`, `width?`, `height?`, `quickHash?`, `fullHash?`, `pHash: Long?`, `docSimHash: Long?`, `videoFrameHash?`, `burstGroupKey?`, `uri?`, `lastSeenScanId: Long` | Central file catalog & fingerprint cache (`Indices`: `category`, `sizeBytes`, `fullHash`) |
| `duplicate_groups` | `id: Long` (auto) | `category`, `matchType`, `score: Float`, `reclaimableBytes: Long`, `scanId: Long`, `resolved: Boolean` | Detected duplicate clusters |
| `duplicate_members` | `(groupId, path)` | `groupId: Long` (FK CASCADE `duplicate_groups.id`), `path: String`, `recommendedKeep: Boolean`, `reason: String?` | Cluster membership & keeper recommendation |
| `exclusions` | `(hashA, hashB)` | `hashA: String`, `hashB: String`, `createdAt: Long` | User-ignored non-duplicate pairs |
| `recycle_bin` | `id: Long` (auto) | `originalPath`, `trashPath`, `name`, `sizeBytes: Long`, `category`, `mime?`, `deletedAt: Long` | Recoverable 30-day trash registry |
| `scan_sessions` | `id: Long` (auto) | `startedAt`, `finishedAt?`, `filesScanned`, `groupsFound`, `reclaimableBytes`, `unreadableFiles`, `junkBytes`, `freedBytes`, `movedToTrashBytes`, `healthScore?`, `freeBytesSnapshot?` | Scan telemetry, distinct freed vs trashed counters & health score |
| `image_quality` | `path: String` | `sizeBytes: Long`, `modifiedMs: Long`, `sharpness: Float`, `brightness: Float` | Cached blur & exposure scores |
| `vault_items` | `id: Long` (auto) | `displayName`, `originalPath`, `vaultFileName`, `sizeBytes: Long`, `category`, `mime?`, `addedAt: Long` | Encrypted Private Vault manifest |
| `scan_folder_snapshots` | `id: Long` (auto) | `scanId: Long`, `folderPath`, `category`, `fileCount: Int`, `totalBytes: Long`, `capturedAt: Long` | Folder size snapshots for bloat-spike & growth diffs |
| `cleanup_history` | `id: Long` (auto) | `timestampMs`, `toolSource`, `summaryTitle`, `itemCount`, `bytesFreed`, `movedToTrashBytes`, `actionType`, `operationKey?` (unique), `trashIdsCsv`, `sampleNames`, `rolledBack: Boolean` | Idempotent audit trail + batch Recycle Bin rollback IDs |
| `screenshot_ocr_index` | `path: String` | `fileName`, `extractedText`, `detectedTagsCsv`, `fileModifiedMs: Long`, `indexedAt: Long` | ML Kit OCR full-text index & receipt/OTP tags |
| `folder_sync_stamps` | `folderPath: String` | `folderModifiedMs: Long`, `fileCount: Int`, `lastSyncedScanId: Long`, `updatedAtMs: Long` | Delta-sync mtime cache skipping unchanged directories |
| `scan_checkpoints` | `id: Int = 1` | `scanId: Long`, `accessMode`, `phase`, `totalCandidates`, `processedCount`, `lastProcessedPath`, `updatedAtMs`, `isCompleted: Boolean` | Single-row resume checkpoint for interrupted scans |
| `smart_rules` | `id: Long` (auto) | `name`, `sourceType`, `minAgeDays`, `minSizeMb`, `nameContains`, `actionType`, `enabled`, `includeInAutoClean`, `lastMatchCount`, `lastMatchedBytes`, `createdAtMs` | User-authored automated cleanup rules |

### Other Local Storage & Caches
- **DataStore (`safai_settings` via `SettingsRepository.kt`):** ~60 keys covering scan scope, duplicate similarity/presets, Smart Clean auto-rules (`autoScanWeekly`, `autoCleanWeekly`, etc.), weekly goals & streaks, Vault PIN/decoy PBKDF2 hashes & salts, theme/accent/font/accessibility flags, delta-sync watermark, bloat spike thresholds, and customizable Home tool order.
- **File System Directories:**
  - `filesDir/private_vault/*.enc` — Chunked `256 KB` AES-256-GCM encrypted vault blobs (`"SAFV"` magic header).
  - `cacheDir/vault_preview_tmp/` — Temporary decrypted preview files purged in `SafaiApp.onTrimMemory`.
  - `filesDir/recycle_bin/` (or external files fallback) — Staged Recycle Bin files managed by `RecycleBinManager`.
  - `filesDir/crash.log` & `filesDir/diagnostics*` — Local crash stack traces (capped at `200 KB`) and rolling structured warnings/errors (`DiagnosticsLogger`).
  - `cacheDir/image_cache/` — Coil `48 MB` disk cache (`15%` heap memory cache).
- **SharedPreferences:** `safai_crash_prefs`, `safai_bootstrap_prefs` (`workers_version`), `safai_alerts` (`last_bloat_spike`).

### Cloud AI & System Service Calls
- **Firebase AI Logic (`data/ai/GeminiAdvisorService.kt`):** Only cloud network integration; calls `Firebase.ai.generativeModel("gemini-3.8-flash")` with structured JSON `Schema` for:
  1. `analyzeStorageClutter(ClutterSummarySnapshot)` -> `AiCleanupAdvice` (`45s` timeout)
  2. `suggestAudioTagsBatch(List<MediaFile>)` -> `List<SuggestedAudioTag>` (`45s` timeout, max 25 tracks)
  3. `pickBestBurstKeeper(List<MediaFile>)` -> `BurstKeeperRecommendation` (`60s` timeout, max 5 downscaled 768px bitmaps)
- **App Check (`core/AppCheckInit.kt`):** Configures Play Integrity / ReCAPTCHA or Debug provider on startup.

### State Management & Permissions Model
- **State Management:** ViewModels expose `StateFlow` (UI state + `settingsRepository.flow` via `stateIn(WhileSubscribed(5000))`). Long-running background scan progress lives in singleton `ScanStateHolder.state` (`MutableStateFlow<ScanState>`).
- **Permissions (`AndroidManifest.xml`, `core/StorageAccess.kt`, `core/PermissionHealthGuard.kt`):**
  - **Full Access Mode:** `MANAGE_EXTERNAL_STORAGE` (All Files Access, granted via system settings) enables `FileScanner` across all folders, APKs, documents, archives, and direct moves.
  - **Media-Only Fallback Mode:** `READ_MEDIA_AUDIO`, `READ_MEDIA_IMAGES`, `READ_MEDIA_VIDEO`, `READ_MEDIA_VISUAL_USER_SELECTED` (or `READ_EXTERNAL_STORAGE` <= API 32) enables `MediaStoreScanner` with limited cleanup capabilities (`SafeFileActions`).
  - **Optional / Feature Permissions:** `POST_NOTIFICATIONS` (scan FGS, alerts, reminders), `PACKAGE_USAGE_STATS` (app cache/data footprint in `StorageStatsManager`), `USE_BIOMETRIC` (vault unlock), `FOREGROUND_SERVICE_DATA_SYNC`, `VIBRATE`.

---

## 7. How to Run / Build / Test / Deploy

### Prerequisites
- **Android SDK:** Compile SDK `36` (`36.1` minor release supported), Build Tools compatible with AGP `9.1.1`, `minSdk 26`.
- **JDK:** Java `17` (`JavaVersion.VERSION_17` in `app/build.gradle.kts`, Foojay toolchain resolver `1.0.0` in `settings.gradle.kts`).
- **Environment:** `ANDROID_SDK_ROOT` configured (do **not** add a `local.properties` file in this workspace). Use system `gradle` CLI (`./gradlew` wrapper is not present/supported in this repo).
- **Optional Firebase AI Setup:** A valid `app/google-services.json` is required for `Firebase.ai` calls to succeed at runtime (`com.google.gms.google-services` is configured with `googleServices.missing.passthrough=true` in `gradle.properties`, so builds succeed even without one, though cloud AI calls will fail at runtime).

### Install / Sync Steps
No separate package install step is needed; Gradle resolves dependencies from `google()` and `mavenCentral()` on first build:

```bash
gradle --version
```

### Build Commands
```bash
# Compile debug APK (uses bundled debug.keystore)
gradle :app:assembleDebug

# Compile debug Android Kotlin compilation check
gradle :app:compileDebugKotlin

# Compile release APK (requires KEYSTORE_PATH, STORE_PASSWORD, KEY_PASSWORD env vars or root my-upload-key.jks)
gradle :app:assembleRelease
```

### Dev Server / Running the App
- Native Android app — there is no web dev server. Install `:app:assembleDebug` output (`app/build/outputs/apk/debug/app-debug.apk`) onto an Android 8.0+ (`API 26+`) device or emulator.

### Test Commands
All `55` test suites (`182` tests) under `app/src/test/java/com/example/` run locally on the JVM using JUnit4 + Robolectric (`isIncludeAndroidResources = true`, no emulator required):

```bash
# Run full JVM + Robolectric unit/UI test suite
gradle :app:testDebugUnitTest

# Run Android Lint & Release Kotlin/DEX checks
gradle :app:lintDebug :app:lintVitalRelease :app:compileReleaseKotlin :app:dexBuilderRelease
```

### Deployment Process
- Release signing in `app/build.gradle.kts` reads `KEYSTORE_PATH` (fallback `${rootDir}/my-upload-key.jks`), `STORE_PASSWORD`, and `KEY_PASSWORD` environment variables with `keyAlias = "upload"`.
- Note: `isMinifyEnabled = false` and `isCrunchPngs = false` are currently set in `buildTypes.release`. Before Play Store AAB distribution (`gradle :app:bundleRelease`), provide release signing credentials, verify `proguard-rules.pro`, and evaluate enabling R8 shrinking.
- Google Play policy note: `MANAGE_EXTERNAL_STORAGE` and `PACKAGE_USAGE_STATS` require Play Console declaration forms for public distribution.

---

## 8. Conventions & Code Style

- **Package Namespace vs `applicationId`:** Source files live under `package com.example.*` (`namespace = "com.example"`), while `applicationId` is `"com.aistudio.duplicatemusic.remover"` in `app/build.gradle.kts`. Keep `namespace` unchanged.
- **Formatting & Kotlin Style:** `gradle.properties` sets `kotlin.code.style=official`, `android.useAndroidX=true`, and `android.nonTransitiveRClass=true`. Standard 4-space indentation.
- **Naming Conventions:**
  - Feature packages grouped by domain under `ui/<feature>/` pairing `<Feature>Screen.kt` + `<Feature>ViewModel.kt` plus modular sub-files (`Home*Section.kt`, `Settings*Section.kt`, etc.).
  - Data engines grouped by capability under `data/<capability>/` (`scan`, `junk`, `compress`, `quality`, `privacy`, `vault`, `ai`, `report`, `social`, `rules`, `inspector`, `cleaner`, `storage`, `trash`, `repository`, `settings`, `db`).
  - Room tables use `snake_case`, suffixed with `Entity`/`Dao`.
  - Compose interactive components carry `Modifier.testTag("<snake_case_tag>")` (verified by Robolectric UI tests).
- **UI & Theme Rules:** Always consume colors via `MaterialTheme.colorScheme` and `GlassTokens`, spacing via `Spacing.*` / `Sizes.*`, typography via `SafaiTypography` / `MonoMetricStyle`, and haptics/motion via `rememberSafaiHaptics()` and `LocalReduceMotion.current` / `LocalReduceTransparency.current`.
- **Navigation Backhandling:** All secondary screens call `onNavigateBack` wired to `navController.popBackStack()` with fallback to `Route.Home.path` (or `Route.Duplicates.path` for `CompareScreen`).
- **Commit / Branch Conventions:** `⚠️ UNCLEAR — verify` (no git commit guidelines or `.git` hook templates are present in workspace).

---

## 9. Known Issues, TODOs & Tech Debt

### Resolved in Phases 1–7
- **Phases 1–4:** Standardized `MainActivity.EXTRA_ROUTE = "route"` deep links; unified cleanup accounting & rollback via `SafeCleanupUseCase` + `RestoreConflictPolicy`; upgraded Room to `v9` (`MIGRATION_1_2`, `MIGRATION_2_3`, `MIGRATION_8_9`, `schemas/9.json`); wired **Ringtone & Sound Studio** (`PromptSynthInterpreter` + `SoundStudioViewModel` + pointer waveform seeking); hardened Private Vault (`FLAG_SECURE`, auto-lock, `.sfvault` path sanitization); gated Cloud AI behind opt-in + Privacy Center; added `FolderAccessStatus` + persisted SAF grants; modularized 8 monolithic screens; added Apple Glass `Glass*` UI system & 4-tab `[Home, Clean, Storage, Tools]` navigation.
- **Phase 5:** Completed screen-by-screen Apple Glass adoption (`GlassDialog`, `GlassBottomSheet`, `GlassProgressIndicator`, `GlassSegmentedControl`) across all 19 routes, sheets, dialogs, and Glance widgets, plus Vault `"PIN Disguise"` safety badge.
- **Phase 6:** Added 5 `ScanProfile` scan modes (`FULL`, `QUICK`, `MEDIA_ONLY`, `DUPLICATES_FAST`, `DEEP_AUDIT`), `.nomedia`/`.keep`/`.gitkeep`/`<24h` active-download safety guards in `JunkScanner`, `RulePresetPreviewDialog` keeper-flip dry-run preview before applying duplicate rule presets, and `PermissionUpgradeBannerCard` when transitioning from `MEDIA_ONLY` to `FULL` storage access.
- **Phase 7:** Added `Phase7QaAndPolicyTest` (19-route completeness, `shortcuts.xml`, manifest receivers/services, Play Policy branding checks) and fixed all Android Lint errors (`NewApi` cutout mode, `StartActivityAndCollapseDeprecated` pre-API 34 helper, `LocalActivity`) achieving `0` lint errors and `55` suites / `182` passing tests.

### Remaining Environment / Distribution Notes
1. **Release Signing Keystore & R8 Flag (`app/build.gradle.kts`):** `isMinifyEnabled = false` remains configurable and `my-upload-key.jks` is provided via CI/environment variables (`KEYSTORE_PATH`, `STORE_PASSWORD`, `KEY_PASSWORD`) at distribution time.
2. **Optional Cloud AI Config:** `app/google-services.json` is omitted for 100% offline default operation; add it only when deploying opt-in Gemini features.
3. **`data_extraction_rules.xml` Explicit Rules:** `android:allowBackup="false"` keeps backups disabled safely until encrypted cloud settings transfer is desired.
4. **Legacy File Note:** `DuplicateMusicRemoverUpUntilNow.md` remains in repo root for historical context.

---

## 10. Open Areas for Improvement (Post-v2.0 Backlog)

### 🚀 New Feature Ideas
1. **Gemini-Guided Rule Builder in `SmartCleanRulesScreen`:** Use opt-in `GeminiAdvisorService` to convert natural-language intents (e.g., *"Archive downloads older than 60 days over 20MB except PDFs"*) into structured `SmartRuleEntity` drafts with live dry-run preview.
2. **Live Photo (`MVIMG`) & Companion Sidecar Sweeper:** Extend `ScanUseCase` to pair Motion Photos and unreferenced `.dng`/`.aae`/`.tmp` camera artifacts safely.
3. **Scheduled Monthly Storage Digest Export:** Automatically surface `StorageReportExporter` summary sheets when a monthly cleanup milestone completes so users can share/save PDF reports in one tap.
4. **Encrypted Cross-Device Settings Sync:** Add explicit opt-in backup rules in `data_extraction_rules.xml` excluding Vault secrets and raw file manifests.

### ✨ Existing-Feature Enhancements
5. **Direct SAF Tree Browsing Inside `OrphanedFolderInspector` & `StorageScreen`:** Deepen DocumentFile traversal for persisted `ACTION_OPEN_DOCUMENT_TREE` grants so users can inspect and trash orphaned files directly inside granted `Android/data` subtrees.
6. **Ringtone & Sound Studio Preset Packs & Fade Curves:** Add export fade-in/fade-out envelope controls and custom ringtone length presets (`15s` notification, `30s` ringtone, `60s` alarm) in `AudioSynthesizer` + `SoundStudioViewModel`.
7. **Automated Storage Snapshot Comparison Alerts:** Trigger opt-in weekly digest notifications summarizing top growing folders via `ComputeStorageDiffUseCase`.

### 🎨 UI & UX Polish Opportunities
8. **Dynamic Accent & High-Contrast Canvas Audits:** Continuously verify custom `Canvas` charts (`StorageHealthRingCard`, `TreemapStorageHeatmap`, `AudioSpectrogramVisualizer`) across new OEM dark/dynamic palettes.
9. **2-Step Hold-to-Confirm on Permanent `SecureShredder`:** Add an explicit press-and-hold confirmation affordance whenever invoking non-recoverable deletion from `StorageScreen` or `RecycleBinScreen`.

### ⚡ Performance & Release QA Wins
10. **Enable R8 Code & Resource Shrinking (`isMinifyEnabled = true`, `isShrinkResources = true`):** Exercise signed release APK/AAB packaging once upload keystore credentials are supplied in CI and verify `proguard-rules.pro` against runtime reflection paths.
11. **Screenshot OCR & Video Keyframe Incremental Throttling:** Tune batch ML Kit OCR and `VideoSimilarityMatcher` frame decoding budgets dynamically across device thermal tiers (`ThermalThrottleController`).

---

## 11. Quick-Reference Cheat Sheet

| If you want to change… | Look at… |
| :--- | :--- |
| **App name, strings, shortcuts, tile label** | `app/src/main/res/values/strings.xml`, `metadata.json`, `app/src/main/res/xml/shortcuts.xml` |
| **Permissions, exported components, share targets** | `app/src/main/AndroidManifest.xml`, `app/src/main/java/com/example/core/StorageAccess.kt` |
| **Dependencies, SDK versions, build types** | `gradle/libs.versions.toml`, `app/build.gradle.kts`, `gradle.properties` |
| **Dependency Injection graph** | `app/src/main/java/com/example/di/AppContainer.kt` |
| **App startup, crash handler, Coil, WorkManager schedule** | `app/src/main/java/com/example/SafaiApp.kt` |
| **Intent routing, bottom/rail/drawer chrome** | `app/src/main/java/com/example/MainActivity.kt`, `ui/nav/Routes.kt`, `ui/nav/AdaptiveScaffold.kt`, `ui/nav/SafaiNavHost.kt` |
| **Colors, accents, fonts, spacing, shapes, haptics** | `ui/theme/Color.kt`, `ui/theme/Theme.kt`, `ui/theme/Type.kt`, `ui/theme/Shape.kt`, `ui/theme/Motion.kt` |
| **Room tables, DAOs, migrations** | `data/db/AppDatabase.kt`, `data/db/Entities.kt`, `data/db/Daos.kt`, `app/schemas/` |
| **Settings keys, defaults, JSON backup** | `data/settings/SettingsRepository.kt`, `ui/settings/SettingsScreen.kt`, `ui/settings/SettingsViewModel.kt` |
| **File scanning, delta-sync, checkpoints, hashing, thermal throttle** | `domain/usecase/ScanUseCase.kt`, `data/scan/FileScanner.kt`, `data/scan/Hasher.kt`, `data/scan/ThermalThrottleController.kt`, `service/ScanService.kt` |
| **Duplicate matching & keeper scoring** | `domain/usecase/RecommendKeeperUseCase.kt`, `data/scan/PerceptualHash.kt`, `AudioFingerprint.kt`, `DocumentSimilarity.kt`, `VideoSimilarityMatcher.kt` |
| **Duplicate review & media compare** | `ui/duplicates/DuplicatesScreen.kt`, `ui/duplicates/CompareScreen.kt`, `ui/duplicates/PlayerCoordinator.kt` |
| **Junk, large files, APKs, orphaned app folders** | `data/junk/JunkScanner.kt`, `OrphanedFolderInspector.kt`, `data/inspector/ApkAndDownloadInspector.kt`, `ui/junk/JunkViewModel.kt` |
| **Photo blur/dark/burst, OCR receipts, EXIF strip** | `data/quality/PhotoQualityAnalyzer.kt`, `BurstShotDetector.kt`, `ScreenshotOcrIndexer.kt`, `data/privacy/ExifPrivacyStripper.kt` |
| **Media compression (images, audio, HEVC/H.264)** | `data/compress/MediaCompressor.kt`, `ui/compress/MediaCompressorViewModel.kt` |
| **Private Vault encryption, PINs, `.sfvault` backup** | `data/vault/VaultCryptoManager.kt`, `VaultPinCrypto.kt`, `VaultRepository.kt`, `ui/vault/PrivateVaultScreen.kt` |
| **Recycle Bin, rollback history, shredder, Smart Clean** | `data/trash/RecycleBinManager.kt`, `domain/usecase/TrashUseCase.kt`, `SmartCleanUseCase.kt`, `data/repository/CleanupHistoryRepository.kt`, `data/privacy/SecureShredder.kt` |
| **Gemini AI features (`gemini-3.8-flash`) & AppCheck** | `data/ai/GeminiAdvisorService.kt`, `core/AppCheckInit.kt` |
| **Storage treemap, app footprint, PDF/CSV reports** | `ui/storage/StorageScreen.kt`, `ui/components/TreemapStorageHeatmap.kt`, `data/report/StorageReportExporter.kt` |
| **Home screen widgets & Quick Settings tile** | `widget/SafaiGlanceWidget.kt`, `widget/Widgets.kt`, `widget/WidgetRefreshWorker.kt`, `service/SafaiQuickCleanTileService.kt` |
| **Unit & Robolectric tests** | `app/src/test/java/com/example/*Test.kt` |

---

## How to Use This Document

Read sections 1–6 for context, then jump to section 10 to pick an improvement area. When modifying code, verify behavior against the exact files listed in Section 11 and run `gradle :app:testDebugUnitTest` plus `gradle :app:compileDebugKotlin` to catch regressions early without requiring an Android emulator.
