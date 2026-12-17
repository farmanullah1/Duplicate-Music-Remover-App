# Safai — Codebase Architecture & Engineering Guide

> **Self-contained reference for engineers and LLM agents with zero prior context.** Every file path, class, route, database entity, preference key, and dependency version below is verified directly against the repository on disk.

---

## 1. Project Overview

- **App Name:** **Safai** (`app_name = "Safai"` in `app/src/main/res/values/strings.xml`, `rootProject.name = "Safai"` in `settings.gradle.kts`)
- **Application ID / Namespace:** `applicationId = "com.aistudio.duplicatemusic.remover"` (retained intentionally for upgrade compatibility), `namespace = "com.example"` (`app/build.gradle.kts`)
- **Version:** `versionCode = 2`, `versionName = "2.0"`
- **One-Line Description:** Privacy-first Android duplicate cleaner, storage analyzer, safe Recycle Bin, media compressor, and AES-256 Private Vault built with Kotlin, Jetpack Compose, and optional opt-in Firebase AI Logic.
- **Long Description:** Safai scans device storage (via full filesystem traversal with `MANAGE_EXTERNAL_STORAGE`, delta-sync folder stamps, and `MediaStore` / Storage Access Framework fallbacks) to detect exact SHA-256 duplicates, near-identical images (perceptual dHash/aHash), burst photo series, similar videos, acoustic/tag duplicate audio tracks, fuzzy document duplicates, junk/temporary files, orphaned app folders, social-media clutter, stale APKs, blurry/dark photos, and receipt screenshots (on-device ML Kit OCR). Nearly all destructive user cleanups stage files in a recoverable local Recycle Bin managed by `SafeCleanupUseCase`, paired with rollback-capable Cleanup History, automated Smart Rules, EXIF privacy stripping, secure file shredding, an encrypted Private Vault with PIN/decoy-PIN disguise and biometrics, an interactive offline Ringtone & Sound Studio synthesizer, four adaptive Glance home-screen widgets, a Quick Settings tile, and optional opt-in Gemini advice via `GeminiAdvisorService`.
- **Problem It Solves & Target Users:** Android users running low on storage often risk irreversible data loss when using aggressive "one-tap booster" apps or suffer visual clutter from WhatsApp/Telegram downloads, burst photos, duplicate MP3s, and leftover APK installers. Safai targets everyday Android users and power organizers who want deterministic, local-first storage hygiene with transparent accounting, recoverable staging, and strict privacy controls.
- **Current Stage:** Feature-complete v2.0 MVP-to-release candidate (Room database schema v9, 203 Kotlin source files, 55 unit/Robolectric test files, pre-release Play Store / upload-keystore configuration).

### Repository Layout at a Glance

```text
.
├── agent.md                                  # This architectural & onboarding specification
├── build.gradle.kts                          # Root Gradle plugin declarations (AGP, Kotlin Compose, KSP, Google Services)
├── settings.gradle.kts                       # Plugin repositories, dependency repos, rootProject.name = "Safai"
├── gradle.properties                         # JVM heap (-Xmx4g), parallel/caching flags, official Kotlin style, passthrough flag
├── gradlew                                   # Gradle wrapper executable (pinned to Gradle 9.3.1)
├── metadata.json                             # AI Studio platform metadata (name, description, Gemini capability flag)
├── debug.keystore.base64                     # Base64-encoded debug signing keystore (decoded to debug.keystore before build)
├── gradle/
│   ├── libs.versions.toml                    # Centralized Gradle Version Catalog (libraries + plugins)
│   └── wrapper/gradle-wrapper.properties     # Gradle 9.3.1 distribution configuration
├── app/
│   ├── build.gradle.kts                      # Android app module config (SDK 26..36, Compose, KSP Room schemas, signing, deps)
│   ├── google-services.json                  # Firebase project config (project_id: gen-lang-client-0488376575)
│   ├── proguard-rules.pro                    # R8/ProGuard keep rules (Room, ViewModels, Media3, Glance, WorkManager, ML Kit, Firebase)
│   ├── schemas/com.example.data.db.AppDatabase/ # Exported Room schema JSON snapshots (5.json, 6.json, 9.json)
│   └── src/
│       ├── main/AndroidManifest.xml          # Permissions, SafaiApp, MainActivity, ShareToVaultAlias, services, widgets
│       ├── main/java/com/example/            # 203 Kotlin source files (core, di, data, domain, service, ui, util, widget)
│       ├── main/res/                         # Adaptive icons, bundled TTF fonts, JPEGs, Glance/widget XMLs, strings.xml
│       └── test/java/com/example/            # 55 JUnit + Robolectric + Compose UI test files
└── public/                                   # Platform-managed static asset directory
```

---

## 2. Tech Stack

| Category | Technology / Library | Exact Version (`gradle/libs.versions.toml` / `app/build.gradle.kts`) | Purpose |
| :--- | :--- | :--- | :--- |
| **Language & JVM** | Kotlin / Java Compatibility | Kotlin `2.2.10` / `JavaVersion.VERSION_17` | Primary source language and JVM bytecode target |
| **Build System** | Gradle & Android Gradle Plugin | Gradle `9.3.1`, AGP `9.1.1` | Build orchestration, Compose compiler, KSP, Google Services |
| **Android SDK** | Min / Target / Compile | `minSdk = 26`, `targetSdk = 36`, `compileSdk = release(36) { minorApiLevel = 1 }` | Android 8.0+ runtime support targeting Android 16 |
| **UI Framework** | Jetpack Compose + Material 3 | Compose BOM `2024.09.00`, `material3-window-size-class:1.3.1`, `activity-compose:1.10.1` | Declarative UI, adaptive layouts (`Compact`/`Medium`/`Expanded`) |
| **Navigation** | Navigation Compose | `androidx.navigation:navigation-compose:2.8.9` | Single-Activity `NavHost` routing across 19 routes |
| **State & Concurrency** | Lifecycle, Coroutines, Flow | `lifecycle-*:2.8.7`, `kotlinx-coroutines-android:1.10.2`, `kotlinx-coroutines-core:1.10.2` | `ViewModel`, `StateFlow`, `collectAsStateWithLifecycle`, background IO |
| **Local Database** | Room + KSP + Paging 3 | `room-*:2.7.0`, `ksp:2.3.6`, `paging-*:3.3.6` | SQLite ORM (`AppDatabase` v9, 14 entities, paged search/files) |
| **Preferences** | Jetpack DataStore (Preferences) | `androidx.datastore:datastore-preferences:1.1.7` | Typed `AppSettings` storage (`safai_settings.preferences_pb`) |
| **Background Jobs** | WorkManager + Foreground Service | `androidx.work:work-runtime-ktx:2.10.0` | 6 periodic workers + `ScanService` foreground data-sync service |
| **Media & Compression** | Media3 (ExoPlayer, Transformer, Effect) | `androidx.media3:media3-*:1.5.1` | In-app audio/video playback, HEVC/H.264 video transcoding |
| **Image Loading** | Coil + Coil Video | `io.coil-kt:coil-compose:2.7.0`, `coil-video:2.7.0` | Async thumbnails, video frame extraction, RGB565 caching |
| **On-Device ML & EXIF** | ML Kit Text Recognition + ExifInterface | `com.google.mlkit:text-recognition:16.0.1`, `androidx.exifinterface:1.4.0` | Offline screenshot OCR receipt tagging & EXIF GPS stripping |
| **Security & Biometrics** | Biometric + AndroidKeyStore + PBKDF2 | `androidx.biometric:biometric:1.1.0` | Fingerprint/device-credential Vault unlock & AES-256-GCM encryption |
| **Widgets** | Jetpack Glance | `androidx.glance:glance-appwidget:1.1.1`, `glance-material3:1.1.1` | 4 Material 3 day/night home-screen widgets |
| **Cloud AI (Opt-In)** | Firebase BOM, AI Logic, App Check | `firebase-bom:34.15.0`, `google-services:4.5.0` | `Firebase.ai` Gemini advice/tagging/burst evaluation + reCAPTCHA/Debug App Check |
| **Testing** | JUnit 4, Robolectric, Compose Test, Coroutines Test | `junit:4.13.2`, `robolectric:4.16.1`, `androidx.test:core:1.6.1`, `org.json:json:20231013` | 55 local JVM/Robolectric unit & UI regression test files |
| **Styling & Assets** | Custom Apple Glass Tokens + Local TTF Fonts | Bundled in `ui/theme/` & `app/src/main/res/font/` | 5 accent palettes, 4 theme modes, API 31+ `RenderEffect` blur, Space Grotesk / Plus Jakarta Sans / JetBrains Mono |

> **Important Note on Backend / Database:** Safai uses **no cloud database** (no Firebase Firestore, Auth, or remote sync). All user state, Vault files, Recycle Bin items, scan indexes, rules, and cleanup logs remain strictly on-device. The only network feature is **strictly opt-in** `GeminiAdvisorService` (`cloudAiEnabled = false` by default).

---

## 3. Architecture

Safai follows **Clean Architecture + MVVM** with a **manual constructor-injected service locator** (`AppContainer` / `DefaultAppContainer` in `app/src/main/java/com/example/di/AppContainer.kt`) provided to Composables via `LocalAppContainer` and `viewModelFactory { ... }`.

### High-Level Module & Data-Flow Diagram

```text
+-----------------------------------------------------------------------------------+
|                                  ENTRY POINTS                                     |
|  SafaiApp (Application)  |  MainActivity / ShareToVaultAlias  |  4 Glance Widgets |
|  ScanService (FGS)       |  SafaiQuickCleanTileService (QS)   |  6 WorkManager    |
+-----------------------------------------+-----------------------------------------+
                                          |
                                          v
+-----------------------------------------------------------------------------------+
|                            UI LAYER (ui/* & widget/*)                             |
|  AdaptiveScaffold -> SafaiNavHost (19 routes) -> Feature Screens + Glass Chrome   |
|  ViewModels expose StateFlow<UiState>, StateFlow<UiError?>, PagingData flows      |
+-----------------------------------------+-----------------------------------------+
                                          |
                                          v
+-----------------------------------------------------------------------------------+
|                          DOMAIN LAYER (domain/usecase/*)                          |
|  ScanUseCase           | SmartCleanUseCase         | SafeCleanupUseCase           |
|  TrashUseCase          | RecommendKeeperUseCase    | ComputeHealthScoreUseCase    |
|  ComputeStorageDiffUseCase                                                        |
+-----------------------------------------+-----------------------------------------+
                                          |
                                          v
+-----------------------------------------------------------------------------------+
|                            DATA & CORE LAYER (data/* & core/*)                    |
|  AppDatabase (Room v9, 14 Entities, 13 DAOs)  | SettingsRepository (DataStore)    |
|  FileScanner / MediaStoreScanner / Hasher / PerceptualHash / AudioFingerprint     |
|  RecycleBinManager / FileOps / VaultRepository / VaultCryptoManager               |
|  MediaCompressor (Media3) / ExifPrivacyStripper / SecureShredder / GeminiAdvisor  |
+-----------------------------------------------------------------------------------+
```

### Layer Responsibilities

- **UI Layer (`app/src/main/java/com/example/ui/`):** Jetpack Compose screens, split into thin screen orchestrators (`*Screen.kt`), modular UI sections/cards/dialogs, reusable `Glass*` primitives (`ui/components/`), and `ViewModel`s holding `MutableStateFlow` / `StateFlow` state.
- **Domain Layer (`app/src/main/java/com/example/domain/`):** Framework-light models (`MediaFile`, `MediaCategory`, `MatchType`, `JunkItem`, `SavingsMilestone`) and multi-repository use cases (`ScanUseCase`, `SafeCleanupUseCase`, `SmartCleanUseCase`, `TrashUseCase`, `RecommendKeeperUseCase`, `ComputeHealthScoreUseCase`, `ComputeStorageDiffUseCase`).
- **Data Layer (`app/src/main/java/com/example/data/`):** Room persistence (`db/`), DataStore preferences (`settings/`), storage scanners & perceptual/acoustic matchers (`scan/`), junk & orphan detectors (`junk/`), quality/OCR analyzers (`quality/`), encrypted Private Vault (`vault/`), Recycle Bin & MediaStore `FileOps` (`trash/`), Media3 compressor (`compress/`), smart rule evaluation (`rules/`), privacy utilities (`privacy/`), CSV/JSON report export (`report/`), and opt-in `GeminiAdvisorService` (`ai/`).
- **Core Layer (`app/src/main/java/com/example/core/`):** `AppCheckInit`, `DiagnosticsLogger` (also defines `UiError`), `Formatters`, `PermissionHealthGuard`, `ProtectedPathMatcher`, `SafeFileActions`, `StorageAccess` (including SAF grants), and `StorageVolumeStats`.

### Application Entry Points

1. **`SafaiApp` (`app/src/main/java/com/example/SafaiApp.kt`):** Registers a global uncaught exception crash logger (`filesDir/crash.log` + SharedPreferences crash marker), instantiates `DefaultAppContainer`, creates notification channels (`scan_progress`, `cleanup`), configures Coil (`VideoFrameDecoder`, 15% memory cache, 48 MB disk cache, RGB565), clears caches & temp vault previews on `onTrimMemory`, and schedules 6 periodic WorkManager jobs off the main thread.
2. **`MainActivity` (`app/src/main/java/com/example/MainActivity.kt`):** `FragmentActivity` (required for `BiometricPrompt`). Initializes Firebase App Check (`configureAppCheck`), enables edge-to-edge transparent bars, surfaces crash recovery banners, consumes deep-link intents (`EXTRA_ROUTE = "route"` and legacy `LEGACY_EXTRA_ROUTE = "launch_route"`) as well as `ACTION_SEND` / `ACTION_SEND_MULTIPLE` share-to-vault intents, and mounts `AdaptiveScaffold` + `SafaiNavHost` + `QuickActionsModalSheet`.
3. **`ShareToVaultAlias` (`app/src/main/AndroidManifest.xml`):** `<activity-alias>` targeting `MainActivity` accepting shared `image/*`, `video/*`, `audio/*`, `application/pdf`, and `text/*` URIs directly into Private Vault.
4. **`ScanService` (`app/src/main/java/com/example/service/ScanService.kt`):** `foregroundServiceType="dataSync"` service running `ScanUseCase`, updating `ScanStateHolder.state`, showing throttled notification progress, and supporting notification `ACTION_CANCEL`.
5. **`SafaiQuickCleanTileService` (`app/src/main/java/com/example/service/SafaiQuickCleanTileService.kt`):** Android Quick Settings tile showing reclaimable junk or free storage and launching Smart Clean (`route = "smart_clean"`), handling `isLocked`/`isSecure` via `unlockAndRun`.
6. **Glance Home-Screen Widgets (`widget/`):** `SafaiWidgetReceiver` (`SafaiGlanceWidget`), `StorageWidgetReceiver` (`StorageWidget`), `QuickActionsWidgetReceiver` (`QuickActionsWidget`), `CleanedWidgetReceiver` (`CleanedWidget`).
7. **WorkManager Workers (`service/` & `widget/`):** `TrashPurgeWorker` (daily), `CleanupReminderWorker` (daily), `WidgetRefreshWorker` (every 30 min), `StorageAlertWorker` (every 12 h), `AutoScanWorker` (every 7 days, charging+idle), `AutoCleanWorker` (every 7 days, charging+idle).

---

## 4. Features (Current)

| Feature | Summary | Status | Key Files |
| :--- | :--- | :--- | :--- |
| **Storage Scan & Delta Sync** | Multi-phase scan (`ENUMERATING` → `HASHING` → `MATCHING` → `SAVING` → `DONE`) with checkpointing, thermal throttling, `ScanProfile` presets (`FULL`, `QUICK`, `DUPLICATES_FAST`, `MEDIA_ONLY`, `DEEP_AUDIT`), and folder delta-sync stamps | ✅ Working | `ScanUseCase.kt`, `ScanService.kt`, `FileScanner.kt`, `MediaStoreScanner.kt`, `ThermalThrottleController.kt` |
| **Duplicate Finder & Side-by-Side Compare** | Exact SHA-256 duplicates, similar images (perceptual hash), burst groups, similar videos, acoustic/tag audio duplicates, fuzzy document matches, keeper presets, exclusions, and interactive compare curtain + audio/video players | ✅ Working | `DuplicatesScreen.kt`, `DuplicatesViewModel.kt`, `CompareScreen.kt`, `CompareViewModel.kt`, `Hasher.kt`, `PerceptualHash.kt`, `AudioFingerprint.kt`, `VideoSimilarityMatcher.kt`, `DocumentSimilarity.kt`, `RecommendKeeperUseCase.kt` |
| **Smart Clean & Simulation** | One-tap prioritized cleanup plan aggregating junk, duplicate waste, WhatsApp/Downloads bloat, and APK leftovers, with simulation preview and safe staged execution | ✅ Working | `SmartCleanUseCase.kt`, `HomeSmartCleanSheets.kt`, `HomeViewModel.kt`, `SafeCleanupUseCase.kt` |
| **Junk & Large Files Cleaner** | Detects thumbnails, temp/logs, empty files/folders, orphaned app folders, old APKs, old downloads, and old screenshots (guarding `.nomedia`/`.keep`/`.gitkeep` and <24h downloads), plus Large Files browser | ✅ Working | `JunkScreen.kt`, `JunkViewModel.kt`, `JunkScanner.kt`, `OrphanedFolderInspector.kt` |
| **Photo Audit & Receipt OCR** | Scores sharpness & brightness, flags blurry/dark shots, detects burst shots, indexes screenshot text offline via ML Kit for receipt/document tagging, and batches EXIF metadata stripping or compression | ✅ Working | `PhotoAuditScreen.kt`, `PhotoAuditViewModel.kt`, `PhotoQualityAnalyzer.kt`, `ReceiptAndBlurDetector.kt`, `BurstShotDetector.kt`, `ScreenshotOcrIndexer.kt` |
| **Storage Analyzer & Explorer** | Directory treemap/insights, storage growth diff vs prior scan snapshots, and interactive file browser with batch move, rename, ZIP archive, and trash actions | ⚠️ Partial | `StorageScreen.kt`, `StorageViewModel.kt`, `StorageExplorerTab.kt`, `StorageInsightsTab.kt`, `StorageAnalyzer.kt`, `ComputeStorageDiffUseCase.kt`, `FolderZipArchiver.kt` *(see Section 9: `StorageViewModel` bypasses `SafeCleanupUseCase` on trash)* |
| **Social Media Cleaner** | Scans WhatsApp, Telegram, and social app media/voice/sticker/sent folders for clutter & stale caches | ✅ Working | `SocialCleanerScreen.kt`, `SocialCleanerViewModel.kt`, `SocialMediaScanner.kt` |
| **Quick Folder Cleaner** | Dedicated targeted cleaner for Downloads, Screenshots, Recordings, Documents, and status/cache folders with age filters | ✅ Working | `QuickFolderCleanerScreen.kt`, `QuickFolderCleanerViewModel.kt`, `QuickFolderScanner.kt` |
| **APK & Download Inspector** | Inspects installer APKs (installed vs uninstalled, version code comparison against `PackageManager`, orphaned vs redundant) and downloaded archives | ✅ Working | `ApkInspectorScreen.kt`, `ApkInspectorViewModel.kt`, `ApkAndDownloadInspector.kt` |
| **Media Compressor & EXIF Privacy Stripper** | Compresses images (quality slider + live before/after size & curtain preview) and videos via Media3 `Transformer` (`HEVC_720P` etc.), optionally backing up originals to Recycle Bin and stripping EXIF GPS/camera tags | ✅ Working | `MediaCompressorScreen.kt`, `MediaCompressorViewModel.kt`, `MediaCompressor.kt`, `ExifPrivacyStripper.kt` |
| **Private Vault (Encrypted Safe)** | Chunked AES-256-GCM encryption (`AndroidKeyStore`), biometric + PIN + decoy-PIN disguise mode, `FLAG_SECURE`, inactivity/background auto-lock, encrypted `.safai-vault`/`.sfvault` export/import, and Share-to-Vault receiver | ✅ Working | `PrivateVaultScreen.kt`, `PrivateVaultViewModel.kt`, `VaultCryptoManager.kt`, `VaultRepository.kt`, `VaultMediaViewer.kt` |
| **Recycle Bin & Secure Shredder** | Recoverable local Trash staging (`filesDir/recycle_bin`) with `RestoreConflictPolicy` collision handling, auto-purge retention (default 30 days), and multi-pass overwrite `SecureShredder` | ✅ Working | `RecycleBinScreen.kt`, `RecycleBinViewModel.kt`, `RecycleBinManager.kt`, `TrashPurgeWorker.kt`, `SecureShredder.kt` |
| **Cleanup History & Undo Rollback** | Filterable ledger of every cleanup/purge/compression run with idempotency (`operationKey`), moved-vs-freed breakdown, and 1-tap rollback for trashed batches | ✅ Working | `CleanupHistoryScreen.kt`, `CleanupHistoryViewModel.kt`, `CleanupHistoryRepository.kt` |
| **Smart Clean Rules Engine** | User-defined rules (`sourceType`, `minAgeDays`, `minSizeMb`, `nameContains`, `actionType`) with live dry-run match counts, manual execution, and optional weekly `AutoCleanWorker` participation | ✅ Working | `SmartCleanRulesScreen.kt`, `SmartRuleBuilderSheet.kt`, `SmartRulesViewModel.kt`, `SmartRulesRepository.kt`, `AutoCleanWorker.kt` |
| **Ringtone & Sound Studio** | Deterministic offline DSP synthesizer generating stereo WAV loops/ringtones from text prompts, genre presets, BPM (60–160), and duration, featuring interactive waveform scrubbing, spectrogram visualizer, and MediaStore save/export | ✅ Working | `AiMusicStudioScreen.kt`, `SoundStudioViewModel.kt`, `SoundStudioComponents.kt`, `AudioSynthesizer.kt`, `PromptSynthInterpreter.kt`, `AudioWaveformVisualizer.kt`, `AudioSpectrogramVisualizer.kt` |
| **Opt-In Cloud AI Advisor (Gemini)** | Strictly opt-in (`cloudAiEnabled = false` default) storage clutter recommendations, batch audio tag cleanup (`suggestAudioTagsBatch`), and multimodal burst-keeper picking (`pickBestBurstKeeper`) backed by Firebase AI Logic + App Check | ✅ Working | `GeminiAdvisorService.kt`, `CloudAiConsentDialog.kt`, `AppCheckInit.kt`, `HomeViewModel.kt`, `DuplicatesViewModel.kt` |
| **Home Widgets, QS Tile & Shortcuts** | 4 Material 3 Glance home-screen widgets (day/night adaptive), Android Quick Settings Smart Clean tile, and 4 launcher shortcuts (`smart_clean`, `scan`, `quick_folders`, `private_vault`) | ✅ Working | `SafaiGlanceWidget.kt`, `Widgets.kt`, `WidgetRefreshWorker.kt`, `SafaiQuickCleanTileService.kt`, `shortcuts.xml` |
| **Onboarding, Goals, Streaks & Diagnostics** | 3-page onboarding + storage permission setup, Permission Health Guard, Safety Tour sheet, weekly savings goals & streak tracking, CSV storage report export, and Privacy Center + crash/diagnostics log viewer | ✅ Working | `OnboardingScreen.kt`, `OnboardingViewModel.kt`, `SettingsScreen.kt`, `SettingsViewModel.kt`, `DiagnosticsLogger.kt`, `StorageReportExporter.kt`, `PermissionHealthGuard.kt`, `CleanupMilestoneSheet.kt` |

### 4.1 Storage Scan & Delta Sync
- **Summary:** Multi-phase incremental storage indexer with resumable checkpoints and scan presets.
- **User-facing behavior:** Users can run a scan from `HomeScreen`, choose a `ScanProfile` (`FULL`, `QUICK`, `DUPLICATES_FAST`, `MEDIA_ONLY`, `DEEP_AUDIT`), monitor live phase progress/thermal throttling in-app or via foreground notification, cancel mid-scan, or re-scan after granting higher permissions.
- **Files / components:** `domain/usecase/ScanUseCase.kt`, `service/ScanService.kt`, `data/scan/{FileScanner,MediaStoreScanner,ThermalThrottleController,ScanProgressModels}.kt`, `core/{StorageAccess,PermissionHealthGuard}.kt`.
- **Data / APIs:** Reads/writes `ScannedFileEntity`, `ScanSessionEntity`, `ScanFolderSnapshotEntity`, `FolderSyncStampEntity`, `ScanCheckpointEntity`; uses `File.listFiles()`, `StorageManager`, `MediaStore`, SAF tree URIs, and `PowerManager` thermal status.
- **Edge cases & limitations:** In scoped `MEDIA_ONLY` mode (without `MANAGE_EXTERNAL_STORAGE`), non-media APKs/documents outside `MediaStore` or granted SAF trees are skipped; `Android/data` and `Android/obb` on Android 11+ are surfaced as `FolderAccessStatus.RESTRICTED_BY_ANDROID` unless SAF-granted.
- **Status:** ✅ Working

### 4.2 Duplicate Finder & Side-by-Side Compare
- **Summary:** Multi-modal clustering for exact, perceptual photo/video, acoustic audio, and fuzzy document duplicates.
- **User-facing behavior:** Users filter groups by media category, switch `DuplicateRulePreset` (`BALANCED`, `BEST_QUALITY`, `NEWEST_KEEPER`, `SPACE_SAVER`), preview audio/video/images, open `CompareScreen` for interactive image curtain sliders or A/B audio playback, toggle keepers, mark false positives ("Not Duplicates"), and batch-trash non-keepers.
- **Files / components:** `ui/duplicates/{DuplicatesScreen,DuplicatesViewModel,DuplicateGroupCard,DuplicatesListSections,DuplicatesOverlays,DuplicatesSheetsAndDialogs,CompareScreen,CompareViewModel,CompareDialogs,CompareMediaViews,PlayerCoordinator}.kt`, `data/scan/{Hasher,PerceptualHash,AudioFingerprint,VideoSimilarityMatcher,DocumentSimilarity,UnionFind,MetadataReader}.kt`, `domain/usecase/RecommendKeeperUseCase.kt`.
- **Data / APIs:** Room `DuplicateGroupEntity`, `DuplicateMemberEntity`, `ExclusionEntity`, `ScannedFileEntity`; Media3 `ExoPlayer`, `MediaMetadataRetriever`, `ExifInterface`, Coil, and `SafeCleanupUseCase`.
- **Edge cases & limitations:** `SafeCleanupUseCase` blocks deleting every member of a group (`SKIPPED_GROUP_GUARD`). Perceptual photo/video matching is skipped on `QUICK`/`DUPLICATES_FAST` profiles.
- **Status:** ✅ Working

### 4.3 Smart Clean & Simulation
- **Summary:** One-tap prioritized cleanup planner with dry-run simulation and safe execution.
- **User-facing behavior:** Users open Smart Clean from `HomeScreen`, `CleanHubScreen`, the Quick Settings tile, or low-space notifications, simulate expected reclaimed vs staged bytes by category, inspect warnings, and run staged cleanup in one action.
- **Files / components:** `domain/usecase/SmartCleanUseCase.kt`, `ui/home/{HomeSmartCleanSheets,HomeViewModel}.kt`, `domain/usecase/SafeCleanupUseCase.kt`.
- **Data / APIs:** Aggregates `DuplicateDao`, `ScannedFileDao`, `JunkScanner`, `ApkAndDownloadInspector`, `QuickFolderScanner`, `SocialMediaScanner`, `SettingsRepository`, and `CleanupHistoryRepository`.
- **Edge cases & limitations:** Ephemeral items (temp/logs, thumbnails, empty dirs) delete permanently while user content (APKs, duplicates, quick folders) stages to Recycle Bin; protected folders are excluded automatically.
- **Status:** ✅ Working

### 4.4 Junk & Large Files Cleaner
- **Summary:** Category-based junk scanner (`TEMP_LOG`, `THUMBNAILS`, `EMPTY_FILE`, `EMPTY_FOLDER`, `INCOMPLETE_DOWNLOAD`, `APP_CACHE`, `APK_INSTALLER`, `MESSAGING_MEDIA`, `SCREENSHOTS`, `OLD_DOWNLOADS`, `ORPHANED_FOLDERS`) plus a Large Files tab.
- **User-facing behavior:** Users scan and inspect junk categories individually or clean all checked items, switch to the Large Files tab above `largeFileThresholdMb`, and jump to `ApkInspector` or `QuickFolders`.
- **Files / components:** `ui/junk/{JunkScreen,JunkViewModel,JunkCategorySection,JunkLargeFilesTab}.kt`, `data/junk/{JunkScanner,OrphanedFolderInspector}.kt`.
- **Data / APIs:** Filesystem traversal, `ScannedFileDao`, `PackageManager` (for orphaned app folders), `SafeCleanupUseCase`.
- **Edge cases & limitations:** Guards `.nomedia`, `.keep`, `.gitkeep`, and `<24h` active downloads; requires `FULL` (`MANAGE_EXTERNAL_STORAGE`) access for full junk/orphan visibility.
- **Status:** ✅ Working

### 4.5 Photo Audit & Offline Receipt OCR
- **Summary:** Computer-vision photo quality scorer (blur, dark exposure, burst series) paired with on-device ML Kit screenshot OCR.
- **User-facing behavior:** Users audit blurry photos, underexposed shots, burst clusters, and OCR-tagged screenshots/receipts; compare shots, run optional Cloud AI burst-keeper evaluation, strip EXIF GPS tags, compress, move to Vault, or stage to Recycle Bin.
- **Files / components:** `ui/audit/{PhotoAuditScreen,PhotoAuditViewModel,PhotoAuditCardsAndBars,PhotoAuditDialogs}.kt`, `data/quality/{PhotoQualityAnalyzer,ReceiptAndBlurDetector,BurstShotDetector,ScreenshotOcrIndexer}.kt`, `data/storage/ImageQuality.kt`.
- **Data / APIs:** Room `ImageQualityEntity`, `ScreenshotOcrEntity`; Google ML Kit `TextRecognition` (`mlkit-text-recognition:16.0.1`), `ExifInterface`, `BitmapFactory`.
- **Edge cases & limitations:** OCR indexing runs lazily on screenshots and depends on Latin script ML Kit model availability on device.
- **Status:** ✅ Working

### 4.6 Storage Analyzer & File Explorer
- **Summary:** Interactive storage treemap/insights, snapshot growth diffs, and full-filesystem file manager.
- **User-facing behavior:** Users analyze folder/category footprints, inspect byte changes since prior scans (`ComputeStorageDiffUseCase`), drill down through directories via breadcrumb navigation, batch-rename/move files, archive folders to ZIP, or move items to Recycle Bin with undo snackbars.
- **Files / components:** `ui/storage/{StorageScreen,StorageViewModel,StorageExplorerTab,StorageInsightsTab}.kt`, `data/storage/StorageAnalyzer.kt`, `data/cleaner/FolderZipArchiver.kt`, `domain/usecase/ComputeStorageDiffUseCase.kt`, `ui/components/FileExplorerDrawer.kt`.
- **Data / APIs:** Room `ScanFolderSnapshotEntity`, `ScanSessionEntity`, `StorageIndexHolder`, `FileRepository`, `RecycleBinManager`, `TrashUseCase`.
- **Edge cases & limitations:** `StorageViewModel.moveSelectedToTrash()` and `moveNodesToTrashWithIds()` call `recycleBinManager.moveToTrash()` directly rather than `SafeCleanupUseCase`, bypassing `ProtectedPathMatcher`, `CleanupHistoryRepository` entries, and `ScanSessionEntity.movedToTrashBytes` tracking.
- **Status:** ⚠️ Partial

### 4.7 Social Media Cleaner
- **Summary:** Targeted clutter scanner for WhatsApp, Telegram, and other messaging media/voice/sticker folders.
- **User-facing behavior:** Users scan social app directories grouped by media type, preview files, and safely move redundant social forwards or voice notes to the Recycle Bin.
- **Files / components:** `ui/social/{SocialCleanerScreen,SocialCleanerViewModel,SocialCleanerComponents}.kt`, `data/social/SocialMediaScanner.kt`.
- **Data / APIs:** Filesystem paths under `WhatsApp/`, `Android/media/com.whatsapp/`, `Telegram/`, `SafeCleanupUseCase`.
- **Edge cases & limitations:** Scoped storage without `MANAGE_EXTERNAL_STORAGE` restricts access to `Android/media/` and hidden WhatsApp `.Statuses`/Sent folders on Android 11+.
- **Status:** ✅ Working

### 4.8 Quick Folder Cleaner
- **Summary:** Age-based cleaner for Downloads, Screenshots, Documents, and Recordings.
- **User-facing behavior:** Users filter files in high-churn public folders by age (`oldDownloadsDays`, `screenshotsDays`), preview items, or archive/trash stale clutter.
- **Files / components:** `ui/folders/{QuickFolderCleanerScreen,QuickFolderCleanerViewModel,QuickFolderCleanerComponents}.kt`, `data/cleaner/QuickFolderScanner.kt`.
- **Data / APIs:** Public directories (`Environment.DIRECTORY_DOWNLOADS`, `DCIM/Screenshots`, `Documents`, `Recordings`), `SafeCleanupUseCase`, `SettingsRepository`.
- **Edge cases & limitations:** Respects `ProtectedPathMatcher` and skips active recent files (`<24h` downloads).
- **Status:** ✅ Working

### 4.9 APK & Download Inspector
- **Summary:** Installer APK analyzer comparing package versions against installed apps.
- **User-facing behavior:** Users view APK installers classified as already installed (same/older version), upgradeable, or uninstalled leftovers, plus large archive downloads, and move unwanted APKs to Recycle Bin.
- **Files / components:** `ui/inspector/{ApkInspectorScreen,ApkInspectorViewModel,ApkInspectorComponents}.kt`, `data/inspector/ApkAndDownloadInspector.kt`.
- **Data / APIs:** `PackageManager.getPackageArchiveInfo()`, `ScannedFileDao`, `SafeCleanupUseCase`.
- **Edge cases & limitations:** Requires file read access to inspect APK headers cleanly; malformed or partial `.apk` downloads report unknown package metadata.
- **Status:** ✅ Working

### 4.10 Media Compressor & EXIF Privacy Stripper
- **Summary:** Batch image optimizer (with live preview) and Media3 video transcoder + GPS/EXIF scrubber.
- **User-facing behavior:** Users select photos or videos, tune JPEG quality or `VideoCompressionPreset` (`HEVC_720P` etc.), inspect side-by-side compressed size & visual quality preview before compressing, optionally back up originals to Recycle Bin, and strip EXIF location/device metadata.
- **Files / components:** `ui/compress/{MediaCompressorScreen,MediaCompressorViewModel,MediaCompressorComponents}.kt`, `data/compress/MediaCompressor.kt`, `data/privacy/ExifPrivacyStripper.kt`.
- **Data / APIs:** `BitmapFactory`/JPEG compression, `androidx.media3.transformer.Transformer`, `ExifInterface`, `RecycleBinManager`, `SafeCleanupUseCase`.
- **Edge cases & limitations:** Verifies `RecycleBinManager.moveToTrash()` succeeds before overwriting an original file; Media3 hardware codec support varies by device chipset.
- **Status:** ✅ Working

### 4.11 Private Vault (Encrypted Safe)
- **Summary:** AndroidKeyStore AES-256-GCM encrypted media/document safe with biometrics, PIN, Decoy PIN, and `.sfvault` backup/restore.
- **User-facing behavior:** Users unlock via `BiometricPrompt` or PIN (a configured Decoy PIN opens an empty vault view), import files via picker/scanner or Android Share sheet (`ShareToVaultAlias`), view encrypted photos/videos/docs inside `VaultMediaViewer`, export/import password-encrypted `.safai-vault`/`.sfvault` backups, or restore files back to storage.
- **Files / components:** `ui/vault/{PrivateVaultScreen,PrivateVaultViewModel,PrivateVaultLockView,PrivateVaultGalleryPane,PrivateVaultSheetsAndDialogs,VaultMediaViewer}.kt`, `data/vault/{VaultCryptoManager,VaultRepository}.kt`, `ui/settings/SettingsDialogs.kt`.
- **Data / APIs:** `AndroidKeyStore` (`safai_private_vault_aes_v1`), PBKDF2-HMAC-SHA256 (`VaultPinCrypto`), Room `VaultItemEntity`, `BiometricManager`/`BiometricPrompt`, `WindowManager.LayoutParams.FLAG_SECURE`, `ActivityResultContracts.PickVisualMedia` & `OpenMultipleDocuments`.
- **Edge cases & limitations:** Excluded from Android backup/device transfer; forgetting the Real PIN/passphrase makes encrypted vault items or backups unrecoverable (by design). Temporary decrypted previews in `cacheDir/vault_preview_tmp` are purged on background/lock/low-memory.
- **Status:** ✅ Working

### 4.12 Recycle Bin & Secure Shredder
- **Summary:** Soft-delete staging area with collision-aware restore and multi-pass permanent shredding.
- **User-facing behavior:** Users inspect staged trashed items, restore individual/all files using explicit `RestoreConflictPolicy` handling (`KEEP_BOTH_RENAME`, `SKIP`, `OVERWRITE`, `FAIL_ON_CONFLICT`), permanently purge or securely shred items, or empty Trash.
- **Files / components:** `ui/recyclebin/{RecycleBinScreen,RecycleBinViewModel}.kt`, `data/trash/{RecycleBinManager,FileOps}.kt`, `data/privacy/SecureShredder.kt`, `service/TrashPurgeWorker.kt`.
- **Data / APIs:** Room `RecycleBinEntity`, `filesDir/recycle_bin/`, `MediaStore` rescanning, `SafeCleanupUseCase`.
- **Edge cases & limitations:** Moving items to Recycle Bin occupies the same internal volume until permanently purged (`TrashPurgeWorker` runs daily using `trashRetentionDays = 30`). Flash-storage wear leveling limits forensic guarantees of multi-pass file shredding on SSD/UFS.
- **Status:** ✅ Working

### 4.13 Cleanup History & Undo Rollback
- **Summary:** Idempotent activity ledger tracking staged vs permanently freed bytes with rollback support.
- **User-facing behavior:** Users browse historical cleanups filtered by tool source, inspect item counts and reclaimed/staged byte breakdowns, and tap Undo/Rollback on Trash-backed operations.
- **Files / components:** `ui/history/{CleanupHistoryScreen,CleanupHistoryViewModel,CleanupHistoryComponents}.kt`, `data/repository/CleanupHistoryRepository.kt`, `ui/components/CleanupTimelineCard.kt`.
- **Data / APIs:** Room `CleanupHistoryEntity` (unique `operationKey`), `TrashUseCase.restore()`.
- **Edge cases & limitations:** Permanent deletions (`DELETE_PERMANENT`) and purged Trash items cannot be rolled back once purged from `filesDir/recycle_bin`.
- **Status:** ✅ Working

### 4.14 Smart Clean Rules Engine
- **Summary:** User-authored cleanup automation rules with live dry-run simulation and weekly worker integration.
- **User-facing behavior:** Users create rules in `SmartRuleBuilderSheet` matching source folder/category, minimum age (days), minimum size (MB), and filename substring, choose `MOVE_TO_TRASH` / `DELETE_PERMANENT` / `MOVE_TO_VAULT`, preview matching counts/bytes, execute manually, or toggle weekly `includeInAutoClean`.
- **Files / components:** `ui/rules/{SmartCleanRulesScreen,SmartRuleBuilderSheet,SmartRulesViewModel}.kt`, `data/rules/SmartRulesRepository.kt`, `service/AutoCleanWorker.kt`.
- **Data / APIs:** Room `SmartRuleEntity`, `ScannedFileDao`, `QuickFolderScanner`, `SocialMediaScanner`, `SafeCleanupUseCase`, `VaultRepository`.
- **Edge cases & limitations:** Weekly auto-execution runs only when `autoCleanWeekly = true` and `WorkManager` device-idle + charging constraints are met.
- **Status:** ✅ Working

### 4.15 Ringtone & Sound Studio
- **Summary:** Deterministic offline PCM DSP audio/ringtone synthesizer with waveform scrub & spectrogram display.
- **User-facing behavior:** Users type a descriptive prompt or pick genre presets (`Lo-Fi Chill`, `Cyberpunk Synthwave`, `Acoustic Sunrise`, `Deep Ambient`, `8-Bit Chiptune`, `Jazz Cafe`), adjust BPM (60–160) and duration, generate a stereo WAV track, scrub playback interactively on `AudioWaveformVisualizer`, inspect frequency energy in `AudioSpectrogramVisualizer`, and save to device `MediaStore` Music/Ringtones.
- **Files / components:** `ui/screens/{AiMusicStudioScreen,SoundStudioViewModel,SoundStudioComponents}.kt`, `util/{AudioSynthesizer,PromptSynthInterpreter}.kt`, `ui/components/{AudioWaveformVisualizer,AudioSpectrogramVisualizer}.kt`.
- **Data / APIs:** Pure local Kotlin DSP (`PromptSynthInterpreter` keyword/BPM parser → PCM WAV writer), `ExoPlayer`, `MediaStore.Audio.Media`.
- **Edge cases & limitations:** Despite the legacy route `"ai_music_studio"`, synthesis is 100% deterministic local DSP (no AI/LLM or network calls).
- **Status:** ✅ Working

### 4.16 Opt-In Cloud AI Advisor (Gemini)
- **Summary:** Strictly gated Firebase AI Logic assistant for clutter triage, audio tag normalization, and burst-photo selection.
- **User-facing behavior:** Disabled by default (`cloudAiEnabled = false`). When users explicitly opt in via `CloudAiConsentDialog` or Settings Privacy Center, they can request prioritized cleanup plans (`analyzeStorageClutter`), batch normalize messy MP3/audio tags (`suggestAudioTagsBatch`), or compare up to 5 burst photos (`pickBestBurstKeeper`) in `PhotoAudit`.
- **Files / components:** `data/ai/GeminiAdvisorService.kt`, `core/AppCheckInit.kt`, `ui/components/CloudAiConsentDialog.kt`, `ui/home/HomeViewModel.kt`, `ui/duplicates/DuplicatesViewModel.kt`, `ui/audit/PhotoAuditViewModel.kt`.
- **Data / APIs:** `Firebase.ai.generativeModel` (`gemini-4-hydrogen` primary / `gemini-3.5-flash-lite` fallback) with `Schema` structured JSON output, Firebase App Check (`DebugAppCheckProviderFactory` / `RecaptchaAppCheckProviderFactory`), `app/google-services.json`, `recaptcha_site_key`.
- **Edge cases & limitations:** Throws `CloudAiConsentRequiredException` if unconsented; gracefully surfaces offline/timeout errors directing users back to offline tools.
- **Status:** ✅ Working

### 4.17 Home Widgets, Quick Settings Tile & Launcher Shortcuts
- **Summary:** Four day/night adaptive Glance widgets, a Quick Settings shade tile, and four static app shortcuts.
- **User-facing behavior:** Users place storage gauge, freed-savings, quick-actions, or combined Safai widgets on their launcher, tap the Quick Settings "Smart Clean" tile (`SafaiQuickCleanTileService`) from the Android notification shade, or long-press the app icon for shortcuts (`smart_clean`, `scan`, `quick_folders`, `private_vault`).
- **Files / components:** `widget/{SafaiGlanceWidget,Widgets,WidgetRefreshWorker}.kt`, `service/SafaiQuickCleanTileService.kt`, `app/src/main/res/xml/{shortcuts,safai_widget_info,storage_widget_info,quick_actions_widget_info,cleaned_widget_info}.xml`.
- **Data / APIs:** `androidx.glance`, `DayNightColorProvider`, `StatsRepository`, `StorageVolumeStats`, `WorkManager` (30-minute refresh + reactive refresh on settings/cleanup changes).
- **Edge cases & limitations:** Glance widgets follow **system** light/dark mode (`UI_MODE_NIGHT_MASK`) paired with the user's `AccentPalette`, rather than the in-app `ThemeMode` schedule override.
- **Status:** ✅ Working

### 4.18 Onboarding, Weekly Goals, Milestones & Privacy/Diagnostics Center
- **Summary:** First-run setup, Permission Health Guard, Safety Tour, weekly savings goals/streaks, CSV export, and crash/diagnostic logging.
- **User-facing behavior:** New users complete 3 onboarding pages + storage permissions; ongoing users track weekly freed-bytes targets (`storageSavingsGoalBytes`), unlock `SavingsMilestone` badges, view Safety Tour explanations, export CSV storage reports (`StorageReportExporter`), inspect `crash.log` / `diagnostics.log`, and manage Cloud AI / SAF grants in Privacy Center.
- **Files / components:** `ui/onboarding/{OnboardingScreen,OnboardingPages,OnboardingViewModel}.kt`, `ui/settings/{SettingsScreen,SettingsViewModel,SettingsPrivacySection,SettingsAppearanceAndAboutSection,SettingsCleaningSections,SettingsDialogs}.kt`, `core/{DiagnosticsLogger,PermissionHealthGuard}.kt`, `data/report/StorageReportExporter.kt`, `ui/components/{HealthScoreCard,CleanupMilestoneSheet,SafetyTourSheet}.kt`.
- **Data / APIs:** `SettingsRepository` DataStore, `filesDir/diagnostics.log`, `filesDir/crash.log`, `ACTION_CREATE_DOCUMENT` (`text/csv`).
- **Edge cases & limitations:** Crash banner surfaces on next cold launch when `SafaiApp`'s uncaught exception handler records `last_run_crashed`.
- **Status:** ✅ Working

---

## 5. UI / UX

### Screen-by-Screen Inventory (19 Routes)

| Route (`Routes.kt`) | Screen Composable & ViewModel | Purpose & Primary Actions |
| :--- | :--- | :--- |
| `onboarding` | `OnboardingScreen` / `OnboardingViewModel` | First-launch walkthrough (3 pages), permission setup, triggers initial scan |
| `home` | `HomeScreen` / `HomeViewModel` | Hero storage/health card, scan profile & live progress, Global Search + OCR screenshot results, customizable Quick Tools grid, Smart Clean & AI Advisor sheets, permission/crash/bloat alerts |
| `clean` | `CleanHubScreen` (reads `StatsRepository` & `ScanStateHolder`) | Consolidated cleaning hub linking to Smart Clean, Duplicates, Photo Audit, Junk, Quick Folders, Social Cleaner, APK Inspector |
| `storage` | `StorageScreen` / `StorageViewModel` | Two tabs: Storage Insights (category breakdown, growth diff, treemap/bars) and File Explorer (drill-down, select, move, rename, ZIP archive, trash) |
| `tools` | `ToolsHubScreen` (reads `StatsRepository`, `VaultDao`, `SmartRuleDao`) | Utility hub linking to Private Vault, Compressor, Ringtone & Sound Studio, Recycle Bin, Smart Rules, Cleanup History, Settings |
| `duplicates` (`duplicates?category={category}`) | `DuplicatesScreen` / `DuplicatesViewModel` | Category-filterable duplicate groups, batch selection, rule presets, preview/play, exclusion & move-to-trash |
| `compare/{groupId}` | `CompareScreen` / `CompareViewModel` | Side-by-side image curtain slider, audio waveform/A-B player, metadata & keeper toggle per group |
| `junk` | `JunkScreen` / `JunkViewModel` | Junk categories (`TEMP_LOG`, `THUMBNAILS`, `EMPTY_FILE`, `EMPTY_FOLDER`, `INCOMPLETE_DOWNLOAD`, `APP_CACHE`, `APK_INSTALLER`, `MESSAGING_MEDIA`, `SCREENSHOTS`, `OLD_DOWNLOADS`, `ORPHANED_FOLDERS`) + Large Files tab |
| `photo_audit` | `PhotoAuditScreen` / `PhotoAuditViewModel` | Blurry/dark/burst photo review, OCR receipt tagging, batch EXIF strip / compress / trash / vault move |
| `social_cleaner` | `SocialCleanerScreen` / `SocialCleanerViewModel` | WhatsApp/Telegram/social clutter cleanup by media subfolder |
| `quick_folders` | `QuickFolderCleanerScreen` / `QuickFolderCleanerViewModel` | Age-filtered cleanup for Downloads, Screenshots, Documents, Recordings |
| `apk_inspector` | `ApkInspectorScreen` / `ApkInspectorViewModel` | APK status classification (installed/older/uninstalled) & safe removal |
| `compressor` | `MediaCompressorScreen` / `MediaCompressorViewModel` | Image quality & Media3 video preset (`HEVC_720P` etc.) batch compressor with live before/after preview & EXIF strip |
| `private_vault` | `PrivateVaultScreen` / `PrivateVaultViewModel` | PIN / Decoy PIN / Biometric lock gate, encrypted gallery, media viewer, import/restore/export/backup |
| `recycle_bin` | `RecycleBinScreen` / `RecycleBinViewModel` | Staged items list, restore with conflict policy (`RestoreConflictPolicy`), permanent purge, empty trash |
| `cleanup_history` | `CleanupHistoryScreen` / `CleanupHistoryViewModel` | Chronological cleanup timeline, tool filters, undo/rollback for Trash actions |
| `smart_rules` | `SmartCleanRulesScreen` / `SmartRulesViewModel` | Custom rule list, `SmartRuleBuilderSheet`, dry-run preview, manual & auto-clean rule toggles |
| `ai_music_studio` | `AiMusicStudioScreen` / `SoundStudioViewModel` | Prompt-driven offline WAV synthesizer (genre, BPM, duration), live waveform scrub & spectrogram |
| `settings` | `SettingsScreen` / `SettingsViewModel` | Scanning, Matching, Cleaning, Protected/Priority/Excluded folders, Vault Disguise PINs, Privacy Center & Cloud AI toggle, Appearance, Diagnostics & CSV Export |

### Design System & Visual Tokens ("Apple Glass")

- **Component Library (`ui/components/`):** `GlassSurface`, `GlassCard`, `GlassButton` (`GlassButtonTone`), `GlassTopBar`, `GlassNavigationBar`, `GlassNavigationRail`, `GlassNavigationDrawerSheet`, `QuickActionsModalSheet`, `SafaiScreenScaffold`, `TwoPaneSplitLayout`, `FilterBars`, `ImageCurtainComparison`, `AudioWaveformVisualizer`, `AudioSpectrogramVisualizer`, `HealthScoreCard`, `ErrorBanner`, `EmptyState`, `SafetyTourSheet`, `CloudAiConsentDialog`.
- **Blur & Specular Rim Rules (`GlassTokens.kt`):**
  - `GlassSurfaceLevel`: `Chrome` (26dp radius, 22dp blur), `Card` (22dp radius, no blur), `TonalCard` (22dp radius, no blur), `Pill` (999dp), `Sheet` (28dp radius, 26dp blur), `Recessed` (16dp radius).
  - Hardware `RenderEffect` blur (`Modifier.glassBackdropBlur`) is restricted strictly to `Chrome` and `Sheet` backdrop layers on Android 12+ (API 31+) and automatically disabled when `highContrastMode`, `reduceTransparency`, `reduceMotion`, or `isPowerSaveMode` is active.
  - Every glass card/container receives a subtle vertical `glassSpecularRim` border highlight.

### Color Palette (`ui/theme/Color.kt`, `Theme.kt`, `SettingsRepository.kt`)

| Token / Surface Group | Hex Values | Usage |
| :--- | :--- | :--- |
| **Brand & Semantic** | `Teal400 #2DD4BF`, `Teal600 #0D9488`, `Teal900 #0B3B36`, `Violet400 #8B7CF6`, `Violet600 #4F46E5`, `Gold400 #F5C451`, `Gold700 #B7791F`, `Success #22C55E`, `Warning #F59E0B`, `Danger #EF4444` | Status indicators, streaks/goals, destructive warnings |
| **Dark / AMOLED Surfaces** | `DarkBg #000000`, `DarkCanvas #080A0E`, `DarkSurface #101319`, `DarkSurface2 #171C25`, `DarkSurface3 #202734`, `DarkOutline #333D4D`, `DarkText #FFFFFF`, `DarkTextDim #CBD5E1` | OLED pure-black or slate dark canvas |
| **Crisp White Light Surfaces** | `LightBg #F8F9FB`, `LightSurface #FFFFFF`, `LightSurface2 #F1F3F6`, `LightSurface3 #E7EAEF`, `LightOutline #DFE3EA`, `LightText #111827`, `LightTextDim #4B5563` | Default high-contrast light mode |
| **Warm Paper Light Surfaces** | `WarmPaperBg #FAF7F2`, `WarmPaperSurface #FFFFFDF9`, `WarmPaperSurface2 #F3EDE2`, `WarmPaperSurface3 #E9E0D1`, `WarmPaperOutline #E0D6C6`, `WarmPaperText #1C1917`, `WarmPaperTextDim #57534E` | Soft paper light theme option |
| **Category Colors** | `CatAudio #8B7CF6`, `CatImage #0EA5E9`, `CatVideo #F43F5E`, `CatDocument #F59E0B`, `CatArchive #F97316`, `CatApk #10B981`, `CatOther #94A3B8`, `CatSystem #64748B` | Charts, storage bars, category chips |
| **Accent Palettes (`AccentPalette`)** | `MONOCHROME` (Dark `#F8FAFC`, Light `#111827`), `TEAL` (`#2DD4BF` / `#0F766E`), `INDIGO` (`#818CF8` / `#4338CA`), `AMBER` (`#FBBF24` / `#B45309`), `ROSE` (`#FB7185` / `#BE123C`) | User-selectable palette + optional Material You `dynamicColor` (API 31+) |

### Typography, Shapes & Spacing (`Type.kt`, `Shape.kt`, `Color.kt`)

- **Bundled Font Families (`app/src/main/res/font/`):** `SpaceGroteskFamily` (`space_grotesk.ttf`) for `displayLarge` (42sp, `tnum`), `headlineLarge` (28sp), `headlineMedium` (24sp, `tnum`), `titleLarge` (20sp); `PlusJakartaFamily` (`plus_jakarta_sans.ttf`) for `titleMedium`/`Small`, `bodyLarge`/`Medium`/`Small`, `labelLarge`/`Medium`/`Small`; `JetBrainsMonoFamily` (`jetbrains_mono.ttf`) for `MonoMetricStyle` (12sp, `tnum`).
- **Font Scale Presets:** `COMPACT (0.92f)`, `STANDARD (1.0f)`, `LARGE (1.12f)` applied via `LocalDensity`.
- **Shapes (`SafaiShapes`):** `extraSmall = 8.dp`, `small = 12.dp`, `medium = 16.dp`, `large = 24.dp`, `extraLarge = 32.dp`.
- **Spacing Scale (`Spacing`):** `xxs = 4.dp`, `xs = 8.dp`, `sm = 12.dp`, `md = 16.dp`, `lg = 20.dp`, `xl = 24.dp`, `xxl = 32.dp`, `xxxl = 48.dp`.
- **Sizing (`Sizes`):** `touch = 48.dp`, `bottomBar = 68.dp`, `railWidth = 88.dp`, `drawerWidth = 280.dp`, `maxContent = 1040.dp`, `maxContentNarrow = 720.dp`.

### Navigation, Responsiveness, Accessibility & Motion

- **Adaptive Navigation Model (`AdaptiveScaffold.kt`):** Evaluates `WindowWidthSizeClass`:
  - `Compact`: Floating bottom `GlassNavigationBar` on top-level tabs (`home`, `clean`, `storage`, `tools`) + `SafaiTopBar` consolidating global Search & Settings into overflow menu on compact screens.
  - `Medium`: Permanent `GlassNavigationRail` (88dp) + divider + main pane.
  - `Expanded`: `PermanentNavigationDrawer` (`GlassNavigationDrawerSheet`, 280dp) + `TwoPaneSplitLayout` on wide screens (e.g., Settings, Private Vault, Home).
- **Accessibility:** Enforces 48dp touch targets (`Modifier.minimumInteractiveComponentSize()`), semantic roles (`Role.Tab`, `selected`), `testTag` identifiers across interactive controls, `highContrastMode` (opaque glass surfaces, 1.5dp outlines, higher-contrast text), `FontScalePreset`, and system animator scale / `reduceMotion` checks (`rememberAnimatorScaleZero()`).
- **Motion & Haptics (`Motion.kt`):** `Motion.Short = 150ms`, `Medium = 300ms`, `Long = 500ms`, `Emphasized` cubic bezier (`0.2f, 0f, 0f, 1f`), `pressScaleClickable` (0.97f scale + 300ms double-tap debounce), `Modifier.shimmer()` (auto-disabled under `reduceMotion` or power-save mode), and `SafaiHaptics` (`tap`, `snap`, `confirm`, `warning`, `celebrate`).

---

## 6. Data & State

### Room Database (`AppDatabase` v9, `"safai_db"`, `Data` Layer)

Located in `app/src/main/java/com/example/data/db/Entities.kt`, `Daos.kt`, and `AppDatabase.kt`. All migrations `MIGRATION_1_2` through `MIGRATION_8_9` are registered in `DefaultAppContainer`.

| Table / Entity | Primary Key | Key Columns & Types | Purpose |
| :--- | :--- | :--- | :--- |
| `scanned_files` (`ScannedFileEntity`) | `path: String` | `name: String`, `sizeBytes: Long`, `modifiedMs: Long`, `category: String`, `mime: String?`, `extension: String`, `durationMs: Long?`, `bitrateKbps: Int?`, `width/height: Int?`, `quickHash/fullHash: String?`, `pHash/docSimHash: Long?`, `uri: String?`, `lastSeenScanId: Long`, `videoFrameHash: String?`, `burstGroupKey: String?` | Indexed catalog of scanned media/docs/APKs (`category`, `sizeBytes`, `fullHash` indices) |
| `duplicate_groups` (`DuplicateGroupEntity`) | `id: Long` (auto) | `category: String`, `matchType: String`, `score: Float`, `reclaimableBytes: Long`, `scanId: Long`, `resolved: Boolean` | Detected duplicate clusters |
| `duplicate_members` (`DuplicateMemberEntity`) | `(groupId, path)` | `groupId: Long` (FK CASCADE), `path: String`, `recommendedKeep: Boolean`, `reason: String?` | Files belonging to each duplicate group + keeper flag |
| `exclusions` (`ExclusionEntity`) | `(hashA, hashB)` | `hashA: String`, `hashB: String`, `createdAt: Long` | User-marked "Not Duplicates" pair suppressions |
| `recycle_bin` (`RecycleBinEntity`) | `id: Long` (auto) | `originalPath: String`, `trashPath: String`, `name: String`, `sizeBytes: Long`, `category: String`, `mime: String?`, `deletedAt: Long` | Staged recoverable deleted files |
| `scan_sessions` (`ScanSessionEntity`) | `id: Long` (auto) | `startedAt: Long`, `finishedAt: Long?`, `filesScanned: Int`, `groupsFound: Int`, `reclaimableBytes: Long`, `unreadableFiles: Int`, `junkBytes: Long`, `freedBytes: Long`, `healthScore: Int?`, `freeBytesSnapshot: Long?`, `movedToTrashBytes: Long` | Historical scan telemetry & cleanup ledger |
| `image_quality` (`ImageQualityEntity`) | `path: String` | `sizeBytes: Long`, `modifiedMs: Long`, `sharpness: Float`, `brightness: Float` | Cached blur & exposure scores |
| `vault_items` (`VaultItemEntity`) | `id: Long` (auto) | `displayName: String`, `originalPath: String`, `vaultFileName: String`, `sizeBytes: Long`, `category: String`, `mime: String?`, `addedAt: Long` | Metadata for encrypted Private Vault blobs |
| `scan_folder_snapshots` (`ScanFolderSnapshotEntity`) | `id: Long` (auto) | `scanId: Long`, `folderPath: String`, `category: String`, `fileCount: Int`, `totalBytes: Long`, `capturedAt: Long` | Per-folder size snapshots for storage diff/bloat detection |
| `cleanup_history` (`CleanupHistoryEntity`) | `id: Long` (auto) | `timestampMs: Long`, `toolSource: String`, `summaryTitle: String`, `itemCount: Int`, `bytesFreed: Long`, `trashIdsCsv: String`, `sampleNames: String`, `rolledBack: Boolean`, `movedToTrashBytes: Long`, `actionType: String`, `operationKey: String?` (unique) | Activity timeline & idempotency/rollback log |
| `screenshot_ocr_index` (`ScreenshotOcrEntity`) | `path: String` | `fileName: String`, `extractedText: String`, `detectedTagsCsv: String`, `fileModifiedMs: Long`, `indexedAt: Long` | Offline ML Kit OCR searchable text & tags |
| `folder_sync_stamps` (`FolderSyncStampEntity`) | `folderPath: String` | `folderModifiedMs: Long`, `fileCount: Int`, `lastSyncedScanId: Long`, `updatedAtMs: Long` | Delta-sync mtime/count cache |
| `scan_checkpoints` (`ScanCheckpointEntity`) | `id: Int` (= 1) | `scanId: Long`, `accessMode: String`, `phase: String`, `totalCandidates: Int`, `processedCount: Int`, `lastProcessedPath: String`, `updatedAtMs: Long`, `isCompleted: Boolean` | Resumable scan progress state |
| `smart_rules` (`SmartRuleEntity`) | `id: Long` (auto) | `name: String`, `sourceType: String`, `minAgeDays: Int`, `minSizeMb: Int`, `nameContains: String`, `actionType: String`, `enabled: Boolean`, `includeInAutoClean: Boolean`, `lastMatchCount: Int`, `lastMatchedBytes: Long`, `createdAtMs: Long` | User-defined automated cleanup rules |

### Preferences & File Storage

- **DataStore (`SettingsRepository.kt`):** Persists `AppSettings` (`safai_settings.preferences_pb`) covering Scan toggles/thresholds, Auto-Scan/Auto-Clean toggles, Goals & Weekly Streaks (`storageSavingsGoalBytes`, `weeklyGoalProgressBytes`, `cleanupStreakWeeks`), Cleaning/Trash retention (`trashRetentionDays = 30`), Folder sets (`excludedFolders`, `priorityFolders`, `protectedFolders`), Vault Disguise PIN hashes/salts (`vaultPinHash`, `vaultDecoyPinHash`), Appearance (`ThemeMode`, `LightSurfaceStyle`, `AccentPalette`, `amoledBlack`, `dynamicColor`, `FontScalePreset`, `highContrastMode`, `reduceMotion`), Home Tool ordering, and Cloud AI opt-in (`cloudAiEnabled = false`, `cloudAiConsentGrantedAtMs`).
- **App-Private Directories:** `filesDir/private_vault/` (encrypted `.enc` items), `filesDir/recycle_bin/` (staged trashed files), `filesDir/diagnostics.log`, `filesDir/crash.log`, `cacheDir/vault_preview_tmp/`, `cacheDir/image_cache/`. All sensitive stores are excluded from Android cloud backup & device transfer in `app/src/main/res/xml/backup_rules.xml` and `data_extraction_rules.xml` (and `android:allowBackup="false"` in `AndroidManifest.xml`).

### External APIs & System Services

- **Cloud AI (`GeminiAdvisorService.kt`):** Uses `Firebase.ai.generativeModel(...)` (`firebase-ai`, configured via `app/google-services.json` and `recaptcha_site_key` in `app/src/main/res/values/firebase_applet_config.xml`) with `DebugAppCheckProviderFactory` (debug) / `RecaptchaAppCheckProviderFactory` (release).
- **Android Platform APIs:** `MediaStore` (`ContentResolver` queries & `createDeleteRequest`/`createTrashRequest` fallbacks in `FileOps.kt`), `StorageManager` / `StorageStatsManager` (per-app footprint in `AppStorageFootprintCard.kt`), `DocumentsContract` / SAF tree URIs, `StatFs`, `PowerManager` (thermal & battery-saver listeners), `PackageManager` (`ApkAndDownloadInspector`), `BiometricPrompt`, `MediaExtractor`/`MediaMetadataRetriever`/`Media3 Transformer`.

### Permissions Model (`app/src/main/AndroidManifest.xml`)

- **Storage:** `READ_MEDIA_AUDIO`, `READ_MEDIA_IMAGES`, `READ_MEDIA_VIDEO`, `READ_MEDIA_VISUAL_USER_SELECTED`, `READ_EXTERNAL_STORAGE` (`maxSdkVersion="32"`), `WRITE_EXTERNAL_STORAGE` (`maxSdkVersion="29"`), `MANAGE_EXTERNAL_STORAGE` (requested via system settings for full non-media/junk/document cleanup).
- **System / Security / Background:** `POST_NOTIFICATIONS`, `FOREGROUND_SERVICE`, `FOREGROUND_SERVICE_DATA_SYNC`, `VIBRATE`, `USE_BIOMETRIC`, `INTERNET`, `ACCESS_NETWORK_STATE`, `PACKAGE_USAGE_STATS` (optional; enables accurate per-app cache/data metrics).

---

## 7. How to Run / Build / Test / Deploy

### Prerequisites

- **JDK:** Java 17 (`sourceCompatibility = JavaVersion.VERSION_17`)
- **Android SDK:** Compile SDK 36 (minor API level 1), Build Tools compatible with AGP `9.1.1` (`ANDROID_SDK_ROOT` configured in environment; **do not** create `local.properties` in this container environment)
- **Gradle:** Wrapper included (`./gradlew`, pinned to Gradle `9.3.1`)

### Install / Sync Dependencies

```bash
./gradlew --version
```
*(Dependencies resolve automatically via `google()` and `mavenCentral()` configured in `settings.gradle.kts` during any Gradle build/test command.)*

### Build Commands

```bash
# Compile & package debug APK (signed with ./debug.keystore)
./gradlew :app:assembleDebug

# Compile Kotlin & verify release build without upload keystore
./gradlew :app:compileReleaseKotlin

# Run Android Lint on debug variant
./gradlew :app:lintDebug
```

### Run & Test Commands

- **Unit & Robolectric JVM Tests (55 test files, 201 tests):**
```bash
./gradlew :app:testDebugUnitTest
```
- **Deploying / Running on Device (standard local environment):**
```bash
./gradlew :app:installDebug
# Or install the output APK at app/build/outputs/apk/debug/app-debug.apk via Android Studio / adb
```
*(Note: In the cloud container environment, there is no ADB or direct emulator CLI access; users preview the APK via the Streaming Android Emulator.)*

### Release Build & Deployment Process

- **Signing Configuration (`app/build.gradle.kts`):** `release` signing config reads `KEYSTORE_PATH` (default `${rootDir}/my-upload-key.jks`), `STORE_PASSWORD`, `keyAlias = "upload"`, and `KEY_PASSWORD` from environment variables.
- **Release Bundle Command:**
```bash
KEYSTORE_PATH=/path/to/my-upload-key.jks STORE_PASSWORD=... KEY_PASSWORD=... ./gradlew :app:bundleRelease
```
- **Deployment Target & Play Store Notes:** Google Play / Android App Bundle (`com.aistudio.duplicatemusic.remover`, `minSdk 26`, `targetSdk 36`). Google Play distribution requires Play Console policy declarations for `MANAGE_EXTERNAL_STORAGE` and `PACKAGE_USAGE_STATS`. Note that `isMinifyEnabled` is currently `false` for `release` (`app/proguard-rules.pro` keeps `com.example.data.db.**`; verify R8 shrinking if enabled before shipping — see Section 9).

---

## 8. Conventions & Code Style

- **Kotlin Official Formatting (`gradle.properties`):** `kotlin.code.style=official`, `android.nonTransitiveRClass=true`, KSP Room schema export enabled to `app/schemas/`.
- **Package Structure:** Feature-based packages under `ui/` (`audit`, `clean`, `compress`, `duplicates`, `folders`, `history`, `home`, `inspector`, `junk`, `nav`, `onboarding`, `recyclebin`, `rules`, `screens`, `settings`, `social`, `storage`, `theme`, `tools`, `vault`), clean layer separation across `core/`, `data/`, `domain/`, `service/`, `util/`, `widget/`.
- **Naming Conventions:**
  - `*Screen.kt` + `*ViewModel.kt` + modular `*Components.kt` / `*Dialogs.kt` / `*Sheets*.kt` per feature (`ui/<feature>/`).
  - `Route` sealed class in `ui/nav/Routes.kt`; lowercase `snake_case` route strings (`photo_audit`, `private_vault`) and `testTag` modifiers (`clean_hub_duplicates_card`, `top_bar_back`).
  - Drawable resources prefixed by category (`ic_` for vector icons, `img_` for bundled JPEGs, `widget_` for Glance backgrounds).
  - ViewModels expose immutable `StateFlow`s (`uiState`, `errorState: StateFlow<UiError?>`) and never hold `Activity` references.
- **UI & Theme Rules:** Always consume `MaterialTheme.colorScheme`, `Spacing`, `Sizes`, `SafaiTypography`, and `GlassTokens.resolveStyle(...)`; use `Icons.AutoMirrored` for directional icons; enforce `48.dp` minimum touch targets.
- **Git / Commit / Branch Conventions:** `⚠️ UNCLEAR — verify` (no `.git` directory or commit history exists in this workspace).

---

## 9. Known Issues, TODOs & Tech Debt

- **`TODO` / `FIXME` / `HACK` Scan:** `grep -rnIE "TODO|FIXME|HACK|XXX" app/src build.gradle.kts app/build.gradle.kts` returned **0 matches** across all source and Gradle files.
- **Known Bugs & Configuration Defects:**
  1. **Release minification disabled (`app/build.gradle.kts`):** `isMinifyEnabled` is `false` for the `release` build type. `app/proguard-rules.pro` keeps `com.example.data.db.**` (matching `Entities.kt`, `Daos.kt`, and `AppDatabase.kt`), ViewModels, domain models, Media3, Glance, WorkManager, ML Kit, and Firebase AI Logic; enabling R8 shrinking still requires verifying a full release build.
  2. **`StorageViewModel` bypasses `SafeCleanupUseCase` (`app/src/main/java/com/example/ui/storage/StorageViewModel.kt` L220–353):** `moveSelectedToTrash()` and `moveNodesToTrashWithIds()` call `recycleBinManager.moveToTrash()` directly instead of `SafeCleanupUseCase.execute()`. As a result, deletions from Storage Explorer skip `ProtectedPathMatcher` guards, `CleanupHistoryRepository` entries, deterministic `operationKey` idempotency, and `ScanSessionEntity.movedToTrashBytes` updates.
  3. **Hardcoded English strings remain in several Compose UI files:** Although `app/src/main/res/values/strings.xml` contains 525 lines of string resources, many hub cards, labels, snackbars, and dialog strings in files like `CleanHubScreen.kt`, `ToolsHubScreen.kt`, `SettingsScreen.kt`, and `SafaiQuickCleanTileService.kt` still use inline Kotlin string literals.
  4. **Legacy `applicationId` & route naming vs UI copy:** `applicationId` is `com.aistudio.duplicatemusic.remover` (kept for upgrade continuity) and the Sound Studio route is `"ai_music_studio"` (`AiMusicStudioScreen.kt`), even though the screen is branded "Ringtone & Sound Studio" and performs offline DSP synthesis.
  5. **Runtime verification status on physical hardware / emulator:** Debug compilation and JVM/Robolectric tests pass (`./gradlew :app:testDebugUnitTest` — 55 suites, 201 tests, 0 failures, 0 errors, 0 skipped, including `CrashFixesAndUiPolishRegressionTest.kt`). Live UI flows on a physical device or Android emulator (e.g., Media3 hardware codecs, `MANAGE_EXTERNAL_STORAGE` system settings, biometric prompt, and Quick Settings tile) are `⚠️ UNCLEAR — verify` until exercised on device.
- **Performance Concerns:**
  - `FileScanner.enumerateDelta()` and `StorageAnalyzer.build()` perform recursive `java.io.File` walks; very deep or FUSE-mounted SD cards can take noticeable time on initial full scans before `folder_sync_stamps` populate.
  - `SafaiTheme` registers a `BroadcastReceiver` for `ACTION_POWER_SAVE_MODE_CHANGED` and runs a 60-second `LaunchedEffect` loop when `ThemeMode.SCHEDULE` is active.

---

## 10. Open Areas for Improvement

### 🚀 New Feature Ideas (Grounded in Existing App)
1. **Scheduled Custom Smart Rules Notifications & Dry-Run Digest:** Surface a preview notification showing exactly what `AutoCleanWorker` + user `SmartRuleEntity` rules will stage before auto-running, with an "Approve & Run" action.
2. **Encrypted Vault Cloud/SAF Auto-Backup Reminder:** Add periodic reminders or 1-tap SAF export (`VaultPinCrypto` `.sfvault`) so users don't permanently lose Vault files on factory reset (currently Vault is excluded from backups).
3. **App Cache & Leftover APK Auto-Watcher (`StorageStatsManager`):** Extend `ApkAndDownloadInspector` and `AppStorageFootprintCard` to highlight apps with oversized caches when `PACKAGE_USAGE_STATS` is granted and deep-link directly to their App Info storage settings.
4. **Ringtone & Notification Assignment Integration:** Extend `AiMusicStudioScreen` beyond saving WAV files to `MediaStore` by adding an in-app "Set as Ringtone / Notification / Alarm" flow (`RingtoneManager` + `WRITE_SETTINGS` check).

### ✨ Existing-Feature Enhancements
5. **Unify `StorageViewModel` onto `SafeCleanupUseCase`:** Route `StorageViewModel.moveSelectedToTrash()` and `moveNodesToTrashWithIds()` through `SafeCleanupUseCase.execute()` so Explorer deletions respect `ProtectedPathMatcher`, record `CleanupHistoryEntity` rollback entries, and update `StatsRepository`.
6. **Upgrade `AiMusicStudioScreen` with Optional Opt-In Gemini Lyrics/Chord Presets:** Allow consented Cloud AI users (`cloudAiEnabled`) to convert natural-language mood descriptions into structured `SynthParameters` chords/timings while preserving offline `PromptSynthInterpreter` as the zero-network fallback.
7. **Support SAF Tree URIs in `JunkScanner` & `QuickFolderScanner`:** Currently SAF grants enrich `FileScanner` folder status; extending scanners to inspect granted `DocumentFile` trees lets scoped-storage users clean Downloads/SD volumes without `MANAGE_EXTERNAL_STORAGE`.
8. **Side-by-Side Video & Document Diff in `CompareScreen`:** Enhance `CompareViewModel`/`CompareMediaViews` so `CompareScreen` also previews text diffs for fuzzy `DocumentSimilarity` matches alongside photos and audio tracks.

### 🎨 UI Polish Opportunities
9. **Complete `strings.xml` Localization Extraction:** Move remaining hardcoded literals in `CleanHubScreen.kt`, `ToolsHubScreen.kt`, `SettingsScreen.kt`, `SafaiQuickCleanTileService.kt`, and ViewModel error/snackbar messages into `res/values/strings.xml` for full multi-language readiness.
10. **True Multi-Pane Master-Detail for `DuplicatesScreen` & `StorageScreen`:** On `WindowWidthSizeClass.Expanded`, render `DuplicatesScreen` + `CompareScreen` side-by-side in `TwoPaneSplitLayout` instead of pushing a separate route.
11. **Dynamic Color Contrast Audit on Light `GlassCard`s:** Verify WCAG AA contrast across all 5 `AccentPalette`s + `WarmPaper` + `dynamicColor` when `GlassTokens` applies semi-transparent surfaces over `heroBrushFor`.

### 🧭 UX Flow Improvements
12. **Guided Recovery Tour for Decoy PIN & Non-Recoverable Vault Warning:** Add an explicit test-your-PIN confirmation step when setting up `vaultPinHash` and `vaultDecoyPinHash` in `SettingsDialogs.kt` so users don't lock themselves out.
13. **In-Place Smart Clean Category Drill-Down:** Let users tap any category row inside `HomeSmartCleanSheets` to jump directly into pre-filtered `DuplicatesScreen`, `JunkScreen`, or `ApkInspectorScreen` before committing.

### 🐛 Likely Bug Fixes
14. **Enable & Verify Release Shrinking (R8):** `app/proguard-rules.pro` already keeps `com.example.data.db.**`; enable `isMinifyEnabled = true` and `isShrinkResources = true` in the `release` build type and verify `:app:assembleRelease` / `:app:bundleRelease` across Room, Media3, Glance, and Firebase AI Logic reflection paths.
15. **Verify `Room` Schema JSON Completeness:** `app/schemas/com.example.data.db.AppDatabase/` currently has `5.json`, `6.json`, and `9.json`; generate or audit `1.json..4.json`, `7.json`, `8.json` and run `MigrationTest` suites if available.

### ⚡ Performance & Code-Quality Wins
16. **Share `CleanHubScreen` / `ToolsHubScreen` Metrics via Dedicated Hub ViewModels or Immutable Snapshot Models:** Prevent repeated `statsRepository.stats` + `smartRuleDao` recalculations inside Composables during tab switches.

---

## 11. Quick-Reference Cheat Sheet

| If you want to change… | Look at… |
| :--- | :--- |
| App name, package ID, SDK versions, signing, or dependencies | `app/build.gradle.kts`, `gradle/libs.versions.toml`, `settings.gradle.kts`, `app/src/main/res/values/strings.xml`, `metadata.json` |
| Dependency injection graph (`AppContainer`) | `app/src/main/java/com/example/di/AppContainer.kt` |
| Navigation routes & bottom bar / rail / drawer chrome | `app/src/main/java/com/example/ui/nav/Routes.kt`, `SafaiNavHost.kt`, `AdaptiveScaffold.kt`, `ui/components/GlassNavigation.kt` |
| Apple Glass tokens, colors, fonts, shapes, motion & haptics | `app/src/main/java/com/example/ui/theme/{Color,Type,Shape,GlassTokens,Motion,Theme}.kt` |
| Room database entities, DAOs, and migrations | `app/src/main/java/com/example/data/db/{Entities,Daos,AppDatabase}.kt` |
| DataStore settings keys, defaults & JSON export/import | `app/src/main/java/com/example/data/settings/SettingsRepository.kt` |
| File scanning, hashing, perceptual/acoustic/video matching | `app/src/main/java/com/example/domain/usecase/ScanUseCase.kt`, `data/scan/*`, `service/ScanService.kt` |
| Safe deletion, Recycle Bin, protected paths & Cleanup History | `app/src/main/java/com/example/domain/usecase/SafeCleanupUseCase.kt`, `data/trash/RecycleBinManager.kt`, `core/ProtectedPathMatcher.kt`, `data/repository/CleanupHistoryRepository.kt` |
| Smart Clean planner & custom automated rules | `domain/usecase/SmartCleanUseCase.kt`, `data/rules/SmartRulesRepository.kt`, `ui/rules/*`, `service/AutoCleanWorker.kt` |
| Private Vault encryption, PIN/decoy crypto & lock UI | `data/vault/{VaultCryptoManager,VaultRepository}.kt`, `ui/vault/*` |
| Opt-in Gemini AI prompts, schemas, fallback & App Check | `data/ai/GeminiAdvisorService.kt`, `core/AppCheckInit.kt`, `ui/components/CloudAiConsentDialog.kt` |
| Photo blur/brightness audit & offline ML Kit receipt OCR | `data/quality/{PhotoQualityAnalyzer,ReceiptAndBlurDetector,BurstShotDetector,ScreenshotOcrIndexer}.kt`, `ui/audit/*` |
| Image/Video compression & EXIF stripping | `data/compress/MediaCompressor.kt`, `data/privacy/ExifPrivacyStripper.kt`, `ui/compress/*` |
| Offline Ringtone & Sound Studio DSP synthesizer | `util/{AudioSynthesizer,PromptSynthInterpreter}.kt`, `ui/screens/{AiMusicStudioScreen,SoundStudioViewModel,SoundStudioComponents}.kt` |
| Home-screen Glance widgets & Quick Settings tile | `widget/{SafaiGlanceWidget,Widgets,WidgetRefreshWorker}.kt`, `service/SafaiQuickCleanTileService.kt` |
| ProGuard / R8 release rules | `app/proguard-rules.pro` |

---

## How to Use This Document

Read sections 1–6 for context, then jump to section 10 to pick an improvement area.
