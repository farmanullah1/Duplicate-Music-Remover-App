# Safai — Codebase Architecture & Engineering Guide

> **Self-contained reference for engineers and LLM agents with zero prior context.** Every file path, class, route, database entity, preference key, and dependency version below is verified directly against the repository on disk.

---

## 1. Project Overview

- **App Name:** **Safai** (`app_name = "Safai"` in `app/src/main/res/values/strings.xml`, `rootProject.name = "Safai"` in `settings.gradle.kts`)
- **Application ID / Namespace:** `applicationId = "com.aistudio.duplicatemusic.remover"` (retained intentionally for upgrade compatibility), `namespace = "com.example"` (`app/build.gradle.kts`)
- **Version:** `versionCode = 2`, `versionName = "2.0"`
- **One-Line Description:** Privacy-first Android duplicate cleaner, storage analyzer, safe Recycle Bin, media compressor, and AES-256 Private Vault built with Kotlin, Jetpack Compose, and optional opt-in Firebase AI Logic.
- **Long Description:** Safai scans device storage starting with `MediaStore` and Storage Access Framework (SAF) grants (with optional full-filesystem traversal when the user enables `MANAGE_EXTERNAL_STORAGE` and delta-sync folder stamps) to detect exact SHA-256 duplicates, near-identical images (perceptual dHash/aHash), burst photo series, similar videos, acoustic/tag duplicate audio tracks, fuzzy document duplicates, junk/temporary files, orphaned app folders, social-media clutter, stale APKs, blurry/dark photos, and receipt screenshots (on-device ML Kit OCR). All user-content cleanups—including Storage Explorer—route through `SafeCleanupUseCase` to stage files in a recoverable local Recycle Bin (using a stage-then-prompt `MediaStore.createDeleteRequest` / `RecoverableSecurityException` flow on Android 10+ when direct deletion is not permitted), paired with rollback-capable Cleanup History, automated Smart Rules, EXIF privacy stripping, secure file shredding, an encrypted Private Vault with PIN/decoy-PIN disguise and biometrics, an interactive offline Ringtone & Sound Studio synthesizer, four adaptive Glance home-screen widgets, a Quick Settings tile, and optional opt-in Gemini advice via `GeminiAdvisorService`.
- **Problem It Solves & Target Users:** Android users running low on storage often risk irreversible data loss when using aggressive "one-tap booster" apps or suffer visual clutter from WhatsApp/Telegram downloads, burst photos, duplicate MP3s, and leftover APK installers. Safai targets everyday Android users and power organizers who want deterministic, local-first storage hygiene with transparent accounting, recoverable staging, and strict privacy controls.
- **Current Stage:** Feature-complete, hardened v2.0 release candidate with Waves 1–4 strictly offline upgrades (Room database schema v9, 220 main + 2 build-type Kotlin source files, 61 unit/Robolectric test files / 247 tests, lintDebug 0 errors, R8 minification & resource shrinking enabled for release with zero missing rules and zero `DebugAppCheckProvider`, awaiting upload keystore for signed `bundleRelease`).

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
│   ├── proguard-rules.pro                    # Targeted R8/ProGuard keep rules (Room, ViewModels, Glance, WorkManager, DataStore, Coroutines)
│   ├── schemas/com.example.data.db.AppDatabase/ # Exported Room schema JSON snapshots (5.json, 6.json, 9.json)
│   └── src/
│       ├── debug/java/com/example/core/      # Debug-only AppCheckDebugInstaller (DebugAppCheckProviderFactory isolated from release)
│       ├── release/java/com/example/core/    # No-op AppCheckDebugInstaller for release builds
│       ├── main/AndroidManifest.xml          # Permissions, SafaiApp, MainActivity, ShareToVaultAlias, services, widgets, backup rules
│       ├── main/java/com/example/            # 220 Kotlin source files (core, di, data, domain, service, ui, util, widget)
│       ├── main/res/                         # Adaptive icons, bundled TTF fonts, JPEGs, Glance/widget XMLs, raw/keep.xml, strings.xml
│       └── test/java/com/example/            # 61 JUnit + Robolectric + Compose UI test files (247 passing tests)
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
| **Widgets** | Jetpack Glance | `androidx.glance:glance-appwidget:1.1.1` *(unused `glance-material3` commented out)* | 4 Material 3 day/night home-screen widgets |
| **Cloud AI (Opt-In)** | Firebase BOM, AI Logic, App Check | `firebase-bom:34.15.0`, `google-services:4.5.0` (`firebase-appcheck-debug` scoped to `debugImplementation`) | `Firebase.ai` Gemini advice/tagging/burst evaluation + reCAPTCHA (release) / Debug (debug) App Check |
| **Testing** | JUnit 4, Robolectric, Compose Test, Coroutines Test | `junit:4.13.2`, `robolectric:4.16.1`, `androidx.test:core:1.6.1`, `org.json:json:20231013` | 61 local JVM/Robolectric unit & UI regression test files (247 tests) |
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
- **Core Layer (`app/src/main/java/com/example/core/`):** `AppCheckInit` (delegates debug setup to source-set-isolated `AppCheckDebugInstaller`), `DiagnosticsLogger` (also defines `UiError`), `Formatters`, `PermissionHealthGuard`, `ProtectedPathMatcher` (strict segment/prefix boundary matching), `SafTreeWalker` (bounded, cycle-safe `DocumentsContract` tree traversal, SAF URI detection/deletion, and deepest-writable-grant restore helper), `SafeFileActions`, `StorageAccess` (including SAF grants), `StorageVolumeStats`, and `StringResolver` / `ContextStringResolver` (resource resolution for ViewModels without holding `Activity` contexts).

### Application Entry Points

1. **`SafaiApp` (`app/src/main/java/com/example/SafaiApp.kt`):** Registers a global uncaught exception crash logger (`filesDir/crash.log` + SharedPreferences crash marker), instantiates `DefaultAppContainer`, creates notification channels (`scan_progress`, `cleanup`), configures Coil (`VideoFrameDecoder`, 15% memory cache, 48 MB disk cache, RGB565), clears caches & temp vault previews on `onTrimMemory`, and schedules 6 periodic WorkManager jobs off the main thread.
2. **`MainActivity` (`app/src/main/java/com/example/MainActivity.kt`):** `FragmentActivity` (required for `BiometricPrompt`). Initializes Firebase App Check (`configureAppCheck`), enables edge-to-edge transparent bars, surfaces crash recovery banners, saves/restores pending navigation/share/auto-start flags across process death (`onSaveInstanceState`), consumes deep-link intents (`EXTRA_ROUTE = "route"` and legacy `LEGACY_EXTRA_ROUTE = "launch_route"`) as well as `ACTION_SEND` / `ACTION_SEND_MULTIPLE` share-to-vault intents, hosts the root `StartIntentSenderForResult` launcher connected to `ScopedDeleteCoordinator` (`setHostAttached`, `SendIntentException` handling, and `cancelPending()` when finishing), and mounts `AdaptiveScaffold` + `SafaiNavHost` + `QuickActionsModalSheet`.
3. **`ShareToVaultAlias` (`app/src/main/AndroidManifest.xml`):** `<activity-alias>` targeting `MainActivity` accepting shared `image/*`, `video/*`, `audio/*`, `application/pdf`, and `text/*` URIs directly into Private Vault.
4. **`ScanService` (`app/src/main/java/com/example/service/ScanService.kt`):** `foregroundServiceType="dataSync"` service running `ScanUseCase`, updating `ScanStateHolder.state`, showing throttled notification progress, and supporting notification `ACTION_CANCEL`.
5. **`SafaiQuickCleanTileService` (`app/src/main/java/com/example/service/SafaiQuickCleanTileService.kt`):** Android Quick Settings tile showing reclaimable junk or free storage and launching Smart Clean (`route = "smart_clean"`), handling `isLocked`/`isSecure` via `unlockAndRun`.
6. **Glance Home-Screen Widgets (`widget/`):** `SafaiWidgetReceiver` (`SafaiGlanceWidget`), `StorageWidgetReceiver` (`StorageWidget`), `QuickActionsWidgetReceiver` (`QuickActionsWidget`), `CleanedWidgetReceiver` (`CleanedWidget`).
7. **WorkManager Workers & Receivers (`service/` & `widget/`):** `TrashPurgeWorker` (daily), `CleanupReminderWorker` (daily, including `VISIBILITY_SECRET` Vault backup reminder ID `3003`), `WidgetRefreshWorker` (every 30 min), `StorageAlertWorker` (every 12 h), `AutoScanWorker` (every 7 days, charging+idle), `AutoCleanWorker` (every 7 days, charging+idle), `SafeRuleApprovalWorker` (one-time unique work queued by non-exported `RuleApprovalReceiver` in `RulePreviewAlerts.kt` for approved `RECYCLE_BIN` rules only).

---

## 4. Features (Current)

| Feature | Summary | Status | Key Files |
| :--- | :--- | :--- | :--- |
| **Storage Scan & Delta Sync** | Multi-phase scan (`ENUMERATING` → `HASHING` → `MATCHING` → `SAVING` → `DONE`) with checkpointing, thermal throttling, `ScanProfile` presets (`FULL`, `QUICK`, `DUPLICATES_FAST`, `MEDIA_ONLY`, `DEEP_AUDIT`), and folder delta-sync stamps | ✅ Working | `ScanUseCase.kt`, `ScanService.kt`, `FileScanner.kt`, `MediaStoreScanner.kt`, `ThermalThrottleController.kt` |
| **Duplicate Finder & Side-by-Side Compare** | Exact SHA-256 duplicates, similar images (perceptual hash), burst groups, similar videos, acoustic/tag audio duplicates, fuzzy document matches, keeper presets, exclusions, and interactive compare curtain + audio/video players | ✅ Working | `DuplicatesScreen.kt`, `DuplicatesViewModel.kt`, `CompareScreen.kt`, `CompareViewModel.kt`, `Hasher.kt`, `PerceptualHash.kt`, `AudioFingerprint.kt`, `VideoSimilarityMatcher.kt`, `DocumentSimilarity.kt`, `RecommendKeeperUseCase.kt` |
| **Smart Clean & Simulation** | One-tap prioritized cleanup plan aggregating junk, duplicate waste, WhatsApp/Downloads bloat, and APK leftovers, with simulation preview and safe staged execution | ✅ Working | `SmartCleanUseCase.kt`, `HomeSmartCleanSheets.kt`, `HomeViewModel.kt`, `SafeCleanupUseCase.kt` |
| **Junk & Large Files Cleaner** | Detects thumbnails, temp/logs, empty files/folders, orphaned app folders, old APKs, old downloads, and old screenshots (guarding `.nomedia`/`.keep`/`.gitkeep` and <24h downloads), plus Large Files browser | ✅ Working | `JunkScreen.kt`, `JunkViewModel.kt`, `JunkScanner.kt`, `OrphanedFolderInspector.kt` |
| **Photo Audit & Receipt OCR** | Scores sharpness & brightness, flags blurry/dark shots, detects burst shots, indexes screenshot text offline via ML Kit for receipt/document tagging, and batches EXIF metadata stripping or compression | ✅ Working | `PhotoAuditScreen.kt`, `PhotoAuditViewModel.kt`, `PhotoQualityAnalyzer.kt`, `ReceiptAndBlurDetector.kt`, `BurstShotDetector.kt`, `ScreenshotOcrIndexer.kt` |
| **Storage Analyzer & Explorer** | Directory treemap/insights, storage growth diff vs prior scan snapshots, and interactive file browser with batch move, rename, ZIP archive, and safe Recycle Bin actions via `SafeCleanupUseCase` | ✅ Working | `StorageScreen.kt`, `StorageViewModel.kt`, `StorageExplorerTab.kt`, `StorageInsightsTab.kt`, `StorageAnalyzer.kt`, `ComputeStorageDiffUseCase.kt`, `FolderZipArchiver.kt`, `SafeCleanupUseCase.kt` |
| **Social Media Cleaner** | Scans WhatsApp, Telegram, and social app media/voice/sticker/sent folders for clutter & stale caches | ✅ Working | `SocialCleanerScreen.kt`, `SocialCleanerViewModel.kt`, `SocialMediaScanner.kt` |
| **Quick Folder Cleaner** | Dedicated targeted cleaner for Downloads, Screenshots, Recordings, Documents, and status/cache folders with age filters | ✅ Working | `QuickFolderCleanerScreen.kt`, `QuickFolderCleanerViewModel.kt`, `QuickFolderScanner.kt` |
| **APK & Download Inspector** | Inspects installer APKs (installed vs uninstalled, version code comparison against `PackageManager`, orphaned vs redundant) and downloaded archives | ✅ Working | `ApkInspectorScreen.kt`, `ApkInspectorViewModel.kt`, `ApkAndDownloadInspector.kt` |
| **Media Compressor & EXIF Privacy Stripper** | Compresses images (quality slider + live before/after size & curtain preview) and videos via Media3 `Transformer` (`HEVC_720P` etc.), enforcing `ProtectedPathMatcher`, backing up originals to Recycle Bin, and stripping EXIF GPS/camera tags | ✅ Working | `MediaCompressorScreen.kt`, `MediaCompressorViewModel.kt`, `MediaCompressor.kt`, `ExifPrivacyStripper.kt` |
| **Private Vault (Encrypted Safe)** | Chunked AES-256-GCM encryption (`AndroidKeyStore`), biometric + PIN + decoy-PIN disguise mode, `FLAG_SECURE`, inactivity/background auto-lock, encrypted `.safai-vault`/`.sfvault` export/import, bounded/downsampled image decoding, canonical path containment, and Share-to-Vault receiver | ✅ Working | `PrivateVaultScreen.kt`, `PrivateVaultViewModel.kt`, `VaultCryptoManager.kt`, `VaultRepository.kt`, `VaultMediaViewer.kt` |
| **Recycle Bin & Secure Shredder** | Recoverable local Trash staging (`filesDir/recycle_bin`) with stage-then-prompt scoped-storage delete consent, `RestoreConflictPolicy` collision handling, auto-purge retention (default 30 days), and guarded multi-pass `SecureShredder` | ✅ Working | `RecycleBinScreen.kt`, `RecycleBinViewModel.kt`, `RecycleBinManager.kt`, `ScopedDeleteCoordinator.kt`, `TrashPurgeWorker.kt`, `SecureShredder.kt` |
| **Cleanup History & Undo Rollback** | Filterable ledger of every cleanup/purge/compression run with idempotency (`operationKey`), moved-vs-freed breakdown, and 1-tap rollback for trashed batches | ✅ Working | `CleanupHistoryScreen.kt`, `CleanupHistoryViewModel.kt`, `CleanupHistoryRepository.kt` |
| **Smart Clean Rules Engine** | User-defined rules (`sourceType`, `minAgeDays`, `minSizeMb`, `nameContains`, `actionType`) with live dry-run match counts, confirmation dialog before permanent-delete rules, manual execution, and optional weekly `AutoCleanWorker` participation | ✅ Working | `SmartCleanRulesScreen.kt`, `SmartRuleBuilderSheet.kt`, `SmartRulesViewModel.kt`, `SmartRulesRepository.kt`, `AutoCleanWorker.kt` |
| **Ringtone & Sound Studio** | Deterministic offline DSP synthesizer generating stereo WAV loops/ringtones from text prompts, genre presets, BPM (60–160), and duration, featuring interactive waveform scrubbing, spectrogram visualizer, and MediaStore save/export | ✅ Working | `AiMusicStudioScreen.kt`, `SoundStudioViewModel.kt`, `SoundStudioComponents.kt`, `AudioSynthesizer.kt`, `PromptSynthInterpreter.kt`, `AudioWaveformVisualizer.kt`, `AudioSpectrogramVisualizer.kt` |
| **Opt-In Cloud AI Advisor (Gemini)** | Strictly opt-in (`cloudAiEnabled = false` default) storage clutter recommendations, batch audio tag cleanup (`suggestAudioTagsBatch`), and multimodal burst-keeper picking (`pickBestBurstKeeper`) backed by Firebase AI Logic + App Check | ✅ Working | `GeminiAdvisorService.kt`, `CloudAiConsentDialog.kt`, `AppCheckInit.kt`, `HomeViewModel.kt`, `DuplicatesViewModel.kt` |
| **Home Widgets, QS Tile & Shortcuts** | 4 Material 3 Glance home-screen widgets (day/night adaptive), Android Quick Settings Smart Clean tile, and 4 launcher shortcuts (`smart_clean`, `scan`, `quick_folders`, `private_vault`) | ✅ Working | `SafaiGlanceWidget.kt`, `Widgets.kt`, `WidgetRefreshWorker.kt`, `SafaiQuickCleanTileService.kt`, `shortcuts.xml` |
| **Onboarding, Goals, Streaks & Diagnostics** | 4-page onboarding with MediaStore/SAF-first permission setup (optional All Files Access), Permission Health Guard, Safety Tour sheet, weekly savings goals & streak tracking, CSV storage report export, and Privacy Center + crash/diagnostics log viewer | ✅ Working | `OnboardingScreen.kt`, `OnboardingViewModel.kt`, `SettingsScreen.kt`, `SettingsViewModel.kt`, `DiagnosticsLogger.kt`, `StorageReportExporter.kt`, `PermissionHealthGuard.kt`, `CleanupMilestoneSheet.kt` |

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
- **Data / APIs:** Room `ScanFolderSnapshotEntity`, `ScanSessionEntity`, `StorageIndexHolder`, `FileRepository`, `SafeCleanupUseCase`, `TrashUseCase`, `StringResolver`.
- **Edge cases & limitations:** `StorageViewModel.moveSelectedToTrash()`, `moveNodesToTrashWithIds()`, and `moveNodesToTrashDetailed()` route all trash deletions through `SafeCleanupUseCase.execute()` with deterministic `operationKey` idempotency, honoring `ProtectedPathMatcher`, duplicate-group last-keeper guards, `CleanupHistoryRepository` rollback entries, and `ScanSessionEntity.movedToTrashBytes`. Without All Files Access, the Dashboard tab remains accessible with a `ScopedStorageExplorerPrompt` offering SAF folder selection and optional All Files Access. Zero-moved/blocked outcomes render honest feedback via `formatStorageTrashFeedback`.
- **Status:** ✅ Working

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
- **Files / components:** `ui/vault/{PrivateVaultScreen,PrivateVaultViewModel,PrivateVaultLockView,PrivateVaultGalleryPane,PrivateVaultSheetsAndDialogs,VaultMediaViewer}.kt`, `data/vault/{VaultCryptoManager,VaultRepository}.kt`, `ui/settings/VaultPinSetupDialog.kt` (guided 2/3-step PIN setup with optional current-PIN gate, recovery acknowledgment, re-entry confirmation, and draft wiping), `service/CleanupReminderWorker.kt` (`VaultBackupReminderPolicy`).
- **Data / APIs:** `AndroidKeyStore` (`safai_private_vault_aes_v1`), PBKDF2-HMAC-SHA256 (`VaultPinCrypto`), Room `VaultItemEntity`, `BiometricManager`/`BiometricPrompt`, `WindowManager.LayoutParams.FLAG_SECURE`, `ActivityResultContracts.PickVisualMedia` & `OpenMultipleDocuments`.
- **Edge cases & limitations:** Excluded from Android backup/device transfer; forgetting the Real PIN/passphrase makes encrypted vault items or backups unrecoverable (by design). Temporary decrypted previews in `cacheDir/vault_preview_tmp` are purged on background/lock/low-memory. `VaultRepository` validates `vaultFileName` with `canonicalChildInside` on decrypt/restore/shred/export, caps in-memory `decryptToBytes` via `BoundedByteArrayOutputStream` (`DEFAULT_MAX_IN_MEMORY_BYTES = 24 MB`), and downsamples images on `Dispatchers.Default` via `decodeDownsampledBitmap` (zeroing raw byte buffers immediately in `finally`).
- **Status:** ✅ Working

### 4.12 Recycle Bin & Secure Shredder
- **Summary:** Soft-delete staging area with stage-then-prompt scoped-storage deletion, collision-aware restore, and guarded multi-pass shredding.
- **User-facing behavior:** Users inspect staged trashed items, restore individual/all files using explicit `RestoreConflictPolicy` handling (`KEEP_BOTH_RENAME`, `SKIP`, `OVERWRITE`, `FAIL_ON_CONFLICT`), permanently purge or securely shred items, or empty Trash.
- **Files / components:** `ui/recyclebin/{RecycleBinScreen,RecycleBinViewModel}.kt`, `data/trash/{RecycleBinManager,ScopedDeleteCoordinator,FileOps}.kt`, `data/privacy/SecureShredder.kt`, `service/TrashPurgeWorker.kt`.
- **Data / APIs:** Room `RecycleBinEntity`, `filesDir/recycle_bin/`, `MediaStore` (`createDeleteRequest` on API 30+, `RecoverableSecurityException` on API 29, MediaStore restore fallback on API 29+), `SafeCleanupUseCase`.
- **Edge cases & limitations:** Moving items to Recycle Bin occupies the same internal volume until permanently purged (`TrashPurgeWorker` runs daily using `trashRetentionDays = 30`). On Android 10+ without direct write access, `RecycleBinManager` stages a verified copy in `filesDir/recycle_bin` and returns `TrashOutcome.RequiresUserConsent`; `SafeCleanupUseCase` batches these via `ScopedDeleteCoordinator` (hosted by `MainActivity`'s `StartIntentSenderForResult` launcher, or returning `false` immediately when headless such as WorkManager). Approving commits the DB row; cancelling discards the staged copy so no silent duplicates or inflated counters occur. `SecureShredder` enforces both `ProtectedPathMatcher` and duplicate-group last-keeper guards before wiping. Flash-storage wear leveling limits forensic guarantees of multi-pass file shredding on SSD/UFS.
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
- **User-facing behavior:** Users create rules in `SmartRuleBuilderSheet` matching source folder/category, minimum age (days), minimum size (MB), and filename substring, choose `RECYCLE_BIN` / `DELETE_PERMANENT` / `PRIVATE_VAULT`, inspect matched files in the rule preview sheet, execute manually (with a mandatory confirmation dialog before executing `DELETE_PERMANENT` rules), or toggle weekly `includeInAutoClean`. By default (`autoCleanRequireRuleApproval = true`, mirrored in Settings), scheduled weekly runs generate a dry-run preview digest notification (`RulePreviewAlerts`) rather than deleting silently; tapping Approve invokes non-exported `RuleApprovalReceiver` → `SafeRuleApprovalWorker` to move **only** `RECYCLE_BIN` matches via deterministic `operationKey` (`auto_rule_digest:<digestId>:<ruleId>`), while `DELETE_PERMANENT` rules always require explicit in-app confirmation.
- **Files / components:** `ui/rules/{SmartCleanRulesScreen,SmartRuleBuilderSheet,SmartRuleDigestComponents,SmartRulesViewModel}.kt`, `data/rules/SmartRulesRepository.kt`, `service/{AutoCleanWorker,RulePreviewAlerts}.kt`.
- **Data / APIs:** Room `SmartRuleEntity`, `ScannedFileDao`, `QuickFolderScanner`, `SocialMediaScanner`, `SafeCleanupUseCase`, `VaultRepository`.
- **Edge cases & limitations:** Weekly auto-execution runs only when `autoCleanWeekly = true` and `WorkManager` device-idle + charging constraints are met. Permanent-only digests omit the direct notification approval action.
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
- **User-facing behavior:** New users complete 4 onboarding pages (`rememberPagerState(pageCount = { 4 })`) + tiered permission setup starting with (1) Media access (`MediaStore`), (2) Storage Access Framework (`OpenDocumentTree`) folder grants, and (3) optional All Files Access; ongoing users track weekly freed-bytes targets (`storageSavingsGoalBytes`), unlock `SavingsMilestone` badges, view Safety Tour explanations, export CSV storage reports (`StorageReportExporter`), inspect `crash.log` / `diagnostics.log`, and manage Cloud AI / SAF grants in Privacy Center.
- **Files / components:** `ui/onboarding/{OnboardingScreen,OnboardingPages,OnboardingViewModel}.kt`, `ui/settings/{SettingsScreen,SettingsViewModel,SettingsPrivacySection,SettingsAppearanceAndAboutSection,SettingsCleaningSections,SettingsDialogs}.kt`, `core/{DiagnosticsLogger,PermissionHealthGuard}.kt`, `data/report/StorageReportExporter.kt`, `ui/components/{HealthScoreCard,CleanupMilestoneSheet,SafetyTourSheet}.kt`.
- **Data / APIs:** `SettingsRepository` DataStore, `filesDir/diagnostics.log`, `filesDir/crash.log`, `ACTION_CREATE_DOCUMENT` (`text/csv`).
- **Edge cases & limitations:** Crash banner surfaces on next cold launch when `SafaiApp`'s uncaught exception handler records `last_run_crashed`.
- **Status:** ✅ Working

---

## 5. UI / UX

### Screen-by-Screen Inventory (19 Routes)

| Route (`Routes.kt`) | Screen Composable & ViewModel | Purpose & Primary Actions |
| :--- | :--- | :--- |
| `onboarding` | `OnboardingScreen` / `OnboardingViewModel` | First-launch walkthrough (4 pages), MediaStore/SAF-first permission setup (optional All Files Access), triggers initial scan |
| `home` | `HomeScreen` / `HomeViewModel` | Hero storage/health card, scan profile & live progress, Global Search + OCR screenshot results, customizable Quick Tools grid, Smart Clean & AI Advisor sheets, permission/crash/bloat alerts |
| `clean` | `CleanHubScreen` / `CleanHubViewModel` | Consolidated cleaning hub backed by `@Immutable CleanHubUiState` linking to Smart Clean, Duplicates, Photo Audit, Junk, Quick Folders, Social Cleaner, APK Inspector |
| `storage` | `StorageScreen` / `StorageViewModel` | Two tabs: Storage Insights (category breakdown, growth diff, treemap/bars) and File Explorer (drill-down, select, move, rename, ZIP archive, safe trash via `SafeCleanupUseCase`) |
| `tools` | `ToolsHubScreen` / `ToolsHubViewModel` | Utility hub backed by `@Immutable ToolsHubUiState` (via `SmartRulesRepository.enabledCount` & `VaultRepository.count`, no direct DAO access) linking to Private Vault, Compressor, Ringtone & Sound Studio, Recycle Bin, Smart Rules, Cleanup History, Settings |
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

Located in `app/src/main/java/com/example/data/db/Entities.kt`, `Daos.kt`, and `AppDatabase.kt`. All migrations `MIGRATION_1_2` through `MIGRATION_8_9` are registered in `DefaultAppContainer` with **no** `fallbackToDestructiveMigration` anywhere in `app/src`. KSP schema exports are committed at `app/schemas/com.example.data.db.AppDatabase/{5,6,9}.json` (earlier snapshots `1–4`, `7`, and `8` were not exported historically and are not fabricated; `RoomMigrationAllVersionsTest` verifies every upgrade path `1..8 → 9` against Room's generated `onValidateSchema()` with seeded rows preserved).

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

- **DataStore (`SettingsRepository.kt`):** Persists `AppSettings` (`safai_settings.preferences_pb`) covering Scan toggles/thresholds, Auto-Scan/Auto-Clean toggles, weekly rule preview approval & digest fields (`autoCleanRequireRuleApproval = true`, `pendingRuleDigest*`), Goals & Weekly Streaks (`storageSavingsGoalBytes`, `weeklyGoalProgressBytes`, `cleanupStreakWeeks`), Cleaning/Trash retention (`trashRetentionDays = 30`), Folder sets (`excludedFolders`, `priorityFolders`, `protectedFolders`), Vault Disguise PIN hashes/salts (`vaultPinHash`, `vaultDecoyPinHash`), Vault backup reminder state (`lastVaultBackupAtMs`, `lastVaultItemAddedAtMs`, `vaultBackupReminderDays = 30`, `vaultBackupBannerDismissedAtMs`, `lastVaultBackupReminderNotifiedAtMs`), Appearance (`ThemeMode`, `LightSurfaceStyle`, `AccentPalette`, `amoledBlack`, `dynamicColor`, `FontScalePreset`, `highContrastMode`, `reduceMotion`), Home Tool ordering, and Cloud AI opt-in (`cloudAiEnabled = false`, `cloudAiConsentGrantedAtMs`). JSON export/import (`encode`/`decode`) includes `autoCleanRequireRuleApproval` and `vaultBackupReminderDays` while excluding private timestamps and pending digest metadata.
- **App-Private Directories:** `filesDir/private_vault/` (encrypted `.enc` items), `filesDir/recycle_bin/` (staged trashed files), `filesDir/diagnostics.log`, `filesDir/crash.log`, `cacheDir/vault_preview_tmp/`, `cacheDir/image_cache/`. All sensitive stores are excluded from Android cloud backup & device transfer in `app/src/main/res/xml/backup_rules.xml` and `data_extraction_rules.xml` (and `android:allowBackup="false"` in `AndroidManifest.xml`).

### External APIs & System Services

- **Cloud AI (`GeminiAdvisorService.kt`):** Uses `Firebase.ai.generativeModel(...)` (`firebase-ai`, configured via `app/google-services.json` and `recaptcha_site_key` in `app/src/main/res/values/firebase_applet_config.xml`) with `DebugAppCheckProviderFactory` (debug) / `RecaptchaAppCheckProviderFactory` (release).
- **Android Platform APIs:** `MediaStore` (`ContentResolver` queries & `createDeleteRequest`/`createTrashRequest` fallbacks in `FileOps.kt`), `StorageManager` / `StorageStatsManager` (per-app footprint in `AppStorageFootprintCard.kt`), `DocumentsContract` / SAF tree URIs, `StatFs`, `PowerManager` (thermal & battery-saver listeners), `PackageManager` (`ApkAndDownloadInspector`), `BiometricPrompt`, `MediaExtractor`/`MediaMetadataRetriever`/`Media3 Transformer`.

### Permissions Model & Play Store Declarations (`app/src/main/AndroidManifest.xml`)

Safai starts with **MediaStore** and **Storage Access Framework (SAF)** grants, keeping `MANAGE_EXTERNAL_STORAGE` and `PACKAGE_USAGE_STATS` strictly optional. `android:allowBackup="false"`, `android:fullBackupContent="@xml/backup_rules"`, and `android:dataExtractionRules="@xml/data_extraction_rules"` (`tools:targetApi="33"`) are all attached on `<application>` in `AndroidManifest.xml`.

| Permission | Scope / Tier | Play Console Declaration & User-Facing Justification |
| :--- | :--- | :--- |
| `READ_MEDIA_AUDIO`, `READ_MEDIA_IMAGES`, `READ_MEDIA_VIDEO` | Runtime (API 33+) | **Photo and Video Permissions Declaration:** Core duplicate detection, photo quality audit, and media compression across the user's on-device gallery and audio library (not one-time selection). |
| `READ_MEDIA_VISUAL_USER_SELECTED` | Runtime (API 34+) | Supports Android 14+ partial "Select photos and videos" consent without blocking app entry. |
| `READ_EXTERNAL_STORAGE` (`maxSdkVersion="32"`), `WRITE_EXTERNAL_STORAGE` (`maxSdkVersion="29"`) | Runtime (legacy API ≤ 32 / ≤ 29) | Media/file scanning and Recycle Bin staging on older Android releases prior to granular media permissions. |
| `MANAGE_EXTERNAL_STORAGE` | Optional special access (API 30+, `ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION`) | **All Files Access Declaration (File Management):** Optional power-user upgrade enabling full-device Storage Explorer browsing, APK installer inspection, WhatsApp/Telegram clutter detection, orphaned app folder detection, and document/junk cleanup outside `MediaStore`. The app remains usable in `MediaStore` + SAF mode without it, with a stage-then-prompt `MediaStore.createDeleteRequest` flow for external media deletion. |
| `PACKAGE_USAGE_STATS` | Optional special access (`ACTION_USAGE_ACCESS_SETTINGS`) | **App Usage Access Declaration:** Optional permission solely powering `StorageStatsManager` per-app storage/cache footprint cards (`AppStorageFootprintCard`). Never transmitted off-device. |
| `POST_NOTIFICATIONS` | Runtime (API 33+) | Displays foreground scan progress (`ScanService`), low-storage alerts, and opt-in weekly cleanup reminder notifications. |
| `FOREGROUND_SERVICE`, `FOREGROUND_SERVICE_DATA_SYNC` | Install-time (FGS type declared) | **Foreground Service Permissions Declaration (`dataSync`):** Runs user-initiated multi-phase storage hashing/indexing in `ScanService` with a visible cancelable progress notification so large libraries finish reliably without being killed. |
| `USE_BIOMETRIC` | Install-time | Optional fingerprint/face/device-credential unlock for the on-device AES-256-GCM Private Vault via `BiometricPrompt`. |
| `INTERNET`, `ACCESS_NETWORK_STATE`, `VIBRATE` | Install-time | Network is used **only** when the user explicitly opts into Cloud AI (`cloudAiEnabled = false` by default) via Firebase AI Logic + App Check. `VIBRATE` drives subtle UI haptics. |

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

# Compile Kotlin & verify R8 minification/shrinking without upload keystore
./gradlew :app:compileReleaseKotlin :app:minifyReleaseWithR8

# Run Android Lint on debug variant
./gradlew :app:lintDebug
```

### Run & Test Commands

- **Unit & Robolectric JVM Tests (59 test files, 233 tests):**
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

- **R8 & Resource Shrinking (`app/build.gradle.kts`, `app/proguard-rules.pro`, `app/src/main/res/raw/keep.xml`):** `isMinifyEnabled = true` and `isShrinkResources = true` are enabled for `release`. `keep.xml` preserves `@string/recaptcha_site_key`, `@xml/backup_rules`, and `@xml/data_extraction_rules`. `proguard-rules.pro` keeps only targeted entry points (`SourceFile,LineNumberTable`, `ViewModel.<init>`, `RoomDatabase` / `AppDatabase_Impl` / `@Entity` / `@Dao`, coroutines `ServiceLoader` names, DataStore `Serializer`, `GlanceAppWidgetReceiver` / `GlanceAppWidget`, and `ListenableWorker`) while Media3, ML Kit, and Firebase AI Logic rely on their bundled consumer ProGuard rules.
- **Signing Configuration (`app/build.gradle.kts`):** `release` signing config reads `KEYSTORE_PATH` (default `${rootDir}/my-upload-key.jks`), `STORE_PASSWORD`, `keyAlias = "upload"`, and `KEY_PASSWORD` from environment variables (do **not** commit upload keystores or write secrets into `local.properties`).
- **Release Bundle Command:**
```bash
KEYSTORE_PATH=/path/to/my-upload-key.jks STORE_PASSWORD=... KEY_PASSWORD=... ./gradlew :app:bundleRelease
```
- **Deployment Target & Play Store Notes:** Google Play / Android App Bundle (`com.aistudio.duplicatemusic.remover`, `minSdk 26`, `targetSdk 36`). Complete the Play Console declarations tabulated under **Permissions Model & Play Store Declarations** above before publishing.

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
- **Secrets & Sensitive Configuration Audit:** Repository scan found **no** hardcoded API keys, unrestricted Gemini keys, Firebase service-account JSONs, private keys, release/upload keystores, `.env*` files, or `local.properties`. Only debug-only `debug.keystore.base64` (decoded to `debug.keystore` at build time), standard Firebase Android client metadata (`app/google-services.json`, `oauth_client: []`), and the public App Check site key (`app/src/main/res/values/firebase_applet_config.xml`) are present. `firebase-appcheck-debug` is scoped strictly to `debugImplementation` and `AppCheckDebugInstaller` is split across `src/debug/` and `src/release/` without logging debug tokens.
- **Hardening Items Resolved (v2.0 Pass):**
  - `StorageViewModel` trash operations now route through `SafeCleanupUseCase.execute()` with deterministic `operationKey` idempotency, `ProtectedPathMatcher`, `CleanupHistoryRepository` rollback, and `ScanSessionEntity.movedToTrashBytes` updates.
  - Release `isMinifyEnabled = true` and `isShrinkResources = true` enabled with targeted `proguard-rules.pro` and `res/raw/keep.xml`; unused `libs.glance.material3` commented out.
  - `AndroidManifest.xml` attaches `fullBackupContent="@xml/backup_rules"` and `dataExtractionRules="@xml/data_extraction_rules"` alongside `allowBackup="false"`.
  - Stage-then-prompt scoped-storage deletion added (`ScopedDeleteCoordinator`, `RecycleBinManager`, `MainActivity`) plus `ProtectedPathMatcher` & duplicate-group last-keeper guards across `SafeCleanupUseCase`, `TrashUseCase`, `SecureShredder`, and `MediaCompressor`.
  - `SmartCleanRulesScreen` requires an explicit confirmation dialog before running `DELETE_PERMANENT` rules.
  - `CleanHubViewModel` and `ToolsHubViewModel` expose `@Immutable` snapshots (removing direct DAO reads from `ToolsHubScreen`).
  - `VaultRepository` enforces `canonicalChildInside` on decrypt/restore/shred/export and bounded/downsampled image decoding (`DEFAULT_MAX_IN_MEMORY_BYTES = 24 MB`, raw bytes zeroed in `finally`).
  - Extracted inline strings in `CleanHubScreen`, `ToolsHubScreen`, `SettingsScreen` snackbars, `SafaiQuickCleanTileService`, and ViewModel error/status messages (via `StringResolver`) into `app/src/main/res/values/strings.xml` (681 lines).
  - `RoomMigrationAllVersionsTest` verifies `MIGRATION_1_2`..`MIGRATION_8_9` from every version `1..8 → 9`.
  - Follow-up hardening pass: replaced recursive directory deletion in `SafeCleanupUseCase` (`DELETE_PERMANENT`) with per-child protected-folder and duplicate-keeper checks plus empty-protected-subfolder preservation across both `MOVE_TO_TRASH` and `DELETE_PERMANENT`; enforced `ProtectedPathMatcher` and implicit duplicate-keeper guards in `TrashUseCase.trashFromGroups` / `deletePermanently`, `SmartRulesRepository` (`PRIVATE_VAULT`), and `DuplicatesViewModel.isPathProtected`; fixed `FolderZipArchiver` cooperative cancellation and net-savings accounting when originals fail or are protected; guarded `FileRepository.renameFile` and `StorageViewModel.renameNode` fallback against path traversal (`isValidSingleFileName` + canonical parent check), verified `delete()` after copy fallback in `moveFiles` / `undoMove`, and added CSV formula escaping (`FileRepository.csvCell`, reused by `StorageReportExporter`); eliminated `Context` leak warnings (`applicationContext` normalization) across `CompareViewModel`, `HomeViewModel`, `SettingsViewModel`, and `SoundStudioViewModel`; ensured remaining `catch` blocks rethrow `CancellationException`; and resolved actionable lint warnings (`DefaultLocale`, obsolete `SDK_INT >= O` checks, annotated `ApplySharedPref`/`DiscouragedApi`, `AndroidManifest.xml` `tools:targetApi="33"`, and `tools:targetApi="s"` on widget XML metadata).
  - Pass 3 audit & hardening (`ProductionHardeningPass3Test`, 10 tests): restricted `MainActivity` share intents (`ACTION_SEND` / `ACTION_SEND_MULTIPLE` and restored state) and `VaultRepository.importFromUri` to `content://` URIs only, and widened the `scopedDeleteLauncher.launch` catch block so failed launches always release pending requests; prevented zero-byte or premature-delete data loss in `MediaCompressor` (checking `bitmap.compress` return value and `compressedSize <= 0L`, recycling bitmaps in `finally`, rethrowing `CancellationException` in `previewCompressedImage`, and verifying copied output via `promoteCompressedOutput` before deleting or replacing originals); enforced canonical `fileOps.trashDir` containment in `RecycleBinManager` (`discardStaged`, `restore`, `purgeDetailed`, `exportToZip`), sanitized display/entry names on staging/restore/ZIP/MediaStore paths, added `ensureActive()` in `exportToZip`, and deleted leaked `IS_PENDING` MediaStore rows when `openOutputStream` returns `null`; cleaned up partial decrypted files on `VaultRepository.restoreItem` failure, added `ensureActive()` and `Throwable` cleanup in vault archive loops; bounded encrypted chunk allocations, made archive refill iterative, synchronized `getOrCreateKey()`, guarded `verifyPin` against malformed hex, and zeroed transient buffers in `VaultCryptoManager` (no format changes); added shared `ProtectedPathMatcher.deleteTreeRespectingProtected` (preserving nested/empty protected dirs and skipping symlinked directories) for `SmartCleanUseCase` and `JunkViewModel` fallback paths, validated `JunkViewModel.renameLargeFile` fallback names, and rethrew `CancellationException` in `SmartCleanUseCase`; wired `SettingsRepository` into `ExifPrivacyStripper` in `AppContainer` with `ensureActive()` and guaranteed `tempBackup` cleanup; made `SettingsRepository.update` atomic inside `DataStore.edit` (via extracted `mapPreferences`); and removed duplicate progress increments in `TrashUseCase.trashFromGroups`.
  - **Wave 1 Strictly Offline Upgrades (`Wave1UpgradeRegressionTest`, 8 tests; zero Room schema changes, zero new Gradle dependencies/permissions):**
    1. *Smart Clean drill-down & scheduled rule preview alerts:* Plan/simulation rows navigate directly to target screens (including `duplicates?matchType=EXACT_CONTENT` with a dismissible chip); added `SmartRuleDigestComponents.kt`, rule match inspector, `autoCleanRequireRuleApproval = true` default (mirrored in Settings), dry-run weekly digests (`SmartRulesRepository.buildAutoCleanDigest`), and `RulePreviewAlerts.kt` (non-exported `RuleApprovalReceiver` + `SafeRuleApprovalWorker`) executing **only** `RECYCLE_BIN` rules idempotently via `auto_rule_digest:<digestId>:<ruleId>` while keeping `DELETE_PERMANENT` strictly in-app confirmed.
    2. *SAF folder support in Junk Scanner & Quick Folders:* Added shared bounded `SafTreeWalker.kt` (`DEFAULT_MAX_DEPTH = 8`, `DEFAULT_MAX_ENTRIES = 5_000`, cycle guard, `Android/data`/`obb`/`sandbox` & `ProtectedPathMatcher` filtering, read-only `canDelete` flags, non-truncated empty-dir detection, deepest-writable-grant restore); routed SAF deletions through `DocumentsContract.deleteDocument` (skipping `MediaStore.createDeleteRequest` and guarding `content://` directory URIs in `SafeCleanupUseCase`); added `OpenDocumentTree` "Add Folder" controls, `SAF`/`Read-only` badges, and `QuickFolderSource.GRANTED`.
    3. *Encrypted `.safai-vault` backup reminders & guided PIN confirmation:* Recorded `lastVaultBackupAtMs` / `lastVaultItemAddedAtMs` (never in decoy mode), added decoy-hidden in-vault reminder banner with 7-day snooze, Settings cadence chips (`Off / 14d / 30d / 60d / 90d`), periodic `VISIBILITY_SECRET` notification in `CleanupReminderWorker` (`VaultBackupReminderPolicy`, ID `3003`, discreet copy when disguised, zero counts), and extracted `VaultPinSetupDialog.kt` (optional current-PIN gate, Step 1 create + visibility toggles + required recovery/backup acknowledgment, Step 2 re-entry confirmation for real + optional decoy PIN, draft wipe on dismiss/success, `VaultPinValidator`).
- **Remaining Known Issues & Tech Debt:**
  1. **Missing historical Room schema JSONs (`1–4`, `7`, `8`):** `app/schemas/com.example.data.db.AppDatabase/` contains authentic KSP exports for `5.json`, `6.json`, and `9.json` only. Earlier/intermediate snapshots are intentionally not fabricated; migration upgrades from `1..8 → 9` are instead exercised programmatically in `RoomMigrationAllVersionsTest`.
  2. **Release upload keystore not present in workspace:** `KEYSTORE_PATH`, `STORE_PASSWORD`, and `KEY_PASSWORD` are unset and `my-upload-key.jks` is absent, so `:app:bundleRelease` must be executed with signing credentials in CI or the release environment.
  3. **Remaining inline English literals in secondary feature screens:** Named hub screens, `SettingsScreen` snackbars, `SafaiQuickCleanTileService`, and core ViewModel messages are extracted into `strings.xml`; secondary screens (e.g., `SmartCleanRulesScreen` static labels, `CompareScreen`, `AiMusicStudioScreen`) still contain inline English strings.
  4. **Legacy `applicationId` & route naming vs UI copy:** `applicationId` is `com.aistudio.duplicatemusic.remover` (kept for upgrade continuity) and the Sound Studio route is `"ai_music_studio"` (`AiMusicStudioScreen.kt`), even though the screen is branded "Ringtone & Sound Studio" and performs offline DSP synthesis.
  5. **Runtime verification status on physical hardware / emulator:** Live UI flows on a physical device or Android emulator (e.g., `MediaStore.createDeleteRequest` system sheet, SAF tree grants, Media3 hardware codecs, `MANAGE_EXTERNAL_STORAGE` settings, `BiometricPrompt`, release R8 APK/AAB smoke test, and Quick Settings tile) are `⚠️ UNCLEAR — verify` until exercised on device.
- **Performance Concerns:**
  - `FileScanner.enumerateDelta()` (now wrapped in `withContext(Dispatchers.IO)`) and `StorageAnalyzer.build()` (with cooperative `ensureActive()` checks) perform recursive `java.io.File` walks; very deep or FUSE-mounted SD cards can take noticeable time on initial full scans before `folder_sync_stamps` populate.
  - `SafaiTheme` registers a `BroadcastReceiver` for `ACTION_POWER_SAVE_MODE_CHANGED` and runs a 60-second `LaunchedEffect` loop when `ThemeMode.SCHEDULE` is active.

---

## 10. Open Areas for Improvement

### 🚀 Queued Upgrade Roadmap (Strictly Offline)
- **Wave 1 (Completed):** Smart Clean category drill-down & scheduled rule preview alerts; SAF folder support in Junk Scanner & Quick Folders; encrypted `.safai-vault` backup reminders & guided Calculator Vault PIN confirmation.
- **Wave 6 (Completed — Focused Customization Pack, 287 Kotlin files, 255 passing unit tests):**
  - **Glass Look, Custom Accent & Density Studio:** Added `GlassSurfacePreset` (`FROSTED`, `BALANCED`, `SOLID`), `CornerStylePreset` (`SHARP`, `STANDARD`, `SOFT`), `ListDensityPreset` (`COMPACT`, `COMFORTABLE`, `SPACIOUS`), and HSV `CustomAccentPickerDialog` (`customAccentHex`) with live dark/light contrast readout; bumped Settings chip touch targets to `48.dp` and laid out accent swatches in a 2×3 grid.
  - **Custom Start Tab & Home Dashboard Card Order:** Added cold-launch `startTabRoute` (`home`, `clean_hub`, `storage`, `duplicates`) in `MainActivity` and reorderable/toggleable Home cards (`alerts`, `hero`, `quick_tools`, `categories`, `insights`) in `SettingsLayoutCard` + `HomeScreen` (with guard against hiding all cards and one-tap Reset).
  - **Quiet Hours, Per-Alert Toggles & Vault Auto-Lock Timer:** Added overnight-aware `quietHoursEnabled`/`quietStartHour`/`quietEndHour` and independent alert switches in `SettingsQuietHoursAndAlertsCard` wired into `StorageAlertWorker` and `CleanupReminderWorker`, plus selectable `vaultAutoLockSeconds` (`0`, `30`, `120`, `300`, `-1`) in `VaultDisguiseCard` and `PrivateVaultScreen`.
  - **JSON Setup Backup/Restore, Byte Units & Haptics:** Added secret-free versioned JSON export/import (`SettingsBackupJsonCodec`, SAF `CreateDocument`/`OpenDocument`), decimal vs binary byte units (`Formatters.useBinaryUnits`), and `HapticStrength` (`OFF`, `LIGHT`, `MEDIUM`, `STRONG`) in `SettingsUnitsHapticsBackupCard`; verified with `Wave6CustomizationTest`, `testDebugUnitTest` (255 passed), `lintDebug` (0 errors), `assembleDebug`, `compileReleaseKotlin`, and `minifyReleaseWithR8` (0 missing rules, 0 `DebugAppCheckProvider`).
- **Wave 7 (Completed — Targeted Graphics Refresh, 289 Kotlin files, 257 passing unit tests):**
  - **Glassmorphic Artwork & Adaptive Launcher Icon:** Generated 5 bundled glassmorphic assets (`ic_safai_launcher_art`, `img_empty_duplicates`, `img_empty_junk`, `img_empty_recycle`, `img_empty_history`). Updated `ic_launcher_foreground.xml` (66dp safe zone) + solid `#061822` `ic_launcher_background.xml` (sampled corner pixel match), regenerated square & circular PNG mipmaps across `mdpi`–`xxxhdpi`, and added layered `widget_bg_dark.xml` / `widget_bg_light.xml` Glance widget backgrounds.
  - **Apple Glass Lighting & Ambient Backdrops:** Added static, GPU-friendly `AmbientGlowBackdrop` in `SafaiScreenScaffold` (disabled automatically under High Contrast, Reduce Transparency, Solid Glass, or Power Saver) and subtle top-edge inner sheen inside `glassSpecularRim`.
  - **Animated Hero Radar, Health Gauge & Empty Halos:** Replaced the running scan spinner in `HomeScanHeroCard` with battery-safe `ScanRadarGraphic`, added animated outer segment sweep + radial tick marks + luminous tip indicator in `StorageHealthRingCard`, added soft radial halo frames in `GlassEmptyState`, and swapped `img_empty_clean` for unique illustrations across Duplicates, Junk, Quick Folders, Recycle Bin, History, and APK Inspector. Verified with `Wave7GraphicsAssetsTest`, `testDebugUnitTest` (257 passed), `lintDebug` (0 errors), `compile_applet`, `compileReleaseKotlin`, and `minifyReleaseWithR8` (0 missing rules, 0 `DebugAppCheckProvider`).
- **Wave 8 (Completed — Secondary Screens & Data-Viz Visual Polish, 289 Kotlin files, 257 passing unit tests):**
  - **Treemap Mosaic & Storage Forecast Chart:** Upgraded `TreemapStorageHeatmap` to rounded glassmorphic tiles with vertical gradient sheen, top specular highlights, and rounded strokes (preserving `layoutItems` hit-testing). Upgraded `StorageForecastCard` with a battery-safe left-to-right animated reveal (respecting `LocalReduceMotion` and `LocalIsPowerSaveMode`), soft gradient area fill under the forecast segment, and glowing outer halos on the Today and +30d markers.
  - **Health Score Gauge & Sparkline:** Upgraded `HealthScoreCard` with 16 inner radial dial ticks, soft arc halo, luminous tip dot, power-save animation gating, smooth cubic Bézier sparkline curves, and a selection halo ring.
  - **Hub Specular Frames & Social Cleaner Illustration:** Added `glassSpecularRim` highlights to the `CleanHubScreen` hero banner and `ToolsHubScreen` privacy thumbnail frames, and swapped the final `img_empty_clean` reference on `SocialCleanerScreen` to `img_empty_junk`. Verified with `compile_applet`, `testDebugUnitTest`, `lintDebug` (0 errors), `compileReleaseKotlin`, and `minifyReleaseWithR8` (`MISSING_RULES_ABSENT`, `DEBUG_APPCHECK_COUNT=0`).
- **Wave 9 (Completed — Secondary Screen Localization & Accessibility):**
  - Extracted inline copy to `res/values/strings.xml` across `SmartCleanRulesScreen`, `SmartRuleBuilderSheet`, `AiMusicStudioScreen`, `SoundStudioComponents`, and `CompareScreen`. Raised remaining chip touch targets to `48.dp` min height, added `glassSpecularRim` to Sound Studio artwork, and added a glowing vertical playhead dot on `InteractiveSynthWaveform`.
- **Wave 10 (Completed — Full Quality, Speed & Experience Improvement Wave, 264 passing unit tests):**
  - **Accessibility, Localization & Contrast:** Raised remaining chip/pill touch targets to `48.dp` min across `FilterBars`, `SafaiListErgonomics`, `StorageBreakdownChart`, `TreemapStorageHeatmap`, `SettingsDialogs`, and `SettingsCleaningSections`. Extracted remaining strings in `StorageInsightsTab`, `StorageGrowthDiffCard`, `StorageVisualizationDashboard`, and `TreemapStorageHeatmap`. Hardened `CustomAccentColorMath` (`deriveLightPrimaryArgb` / `deriveDarkPrimaryArgb`) to mathematically guarantee `>= 4.5:1` WCAG AA contrast for every user-picked HSV accent color (catching and fixing a cyan mid-luminance gap `#22E5E5`).
  - **Unified Undo Recovery Summaries:** Added `CleanupSummaryFormatter` clearly distinguishing Recycle Bin staged items, permanently freed items, skipped protected items, duplicate keepers preserved, and failures; wired into `StorageScreen`, `StorageInsightsTab`, and `SmartCleanRulesScreen`.
  - **Sound Studio Custom Naming, Ringtone Export & Share (Zero New Permissions):** Added `AudioSynthesizer.SoundExportTarget` (`RINGTONES`, `NOTIFICATIONS`, `MUSIC`) with `sanitizeTitleForFileName` and `exportToCollection` (using `MediaStore` `IS_RINGTONE`/`IS_NOTIFICATION`/`IS_MUSIC` flags — no `WRITE_SETTINGS`), custom track title input, destination selector chips, and system Share WAV button via `FileProvider` in `SoundStudioComponents` / `AiMusicStudioScreen`.
  - **Deeper Storage Insights & Tablet Split-Pane Layouts:** Added fastest-growing folder callout and category delta chips (large-font-safe `FlowRow`, synced with decimal/binary `Formatters`) inside `StorageGrowthDiffCard`. Added `TwoPaneSplitLayout` master-detail views on `SmartCleanRulesScreen` (reusing extracted `RuleMatchedFilesContent`) and `StorageTreemapTabContent` (inline Node Inspector side pane).
  - **Expanded Test Suite & Full Verification:** Extended `ThemeContrastTest` (covering `highContrast = true` and custom HSV accents) and added `Wave10SafetyAndPolishTest` (formatter accounting, export filename sanitization & target exclusivity, canonical `..` traversal protection, binary/decimal units, Vault PIN salting). Verified with `compile_applet`, `testDebugUnitTest` (264 passed), `lintDebug` (0 errors), `compileReleaseKotlin`, and `minifyReleaseWithR8` (`MISSING_RULES_ABSENT`, `DEBUG_APPCHECK_COUNT=0`).
- **Wave 11 (Completed — Workflow, Search, Localization, AI Studio & Ringtone Polish, 270 passing unit tests):**
  - **Pinned Folders, Scan Presets & Sort Memory (DataStore JSON, zero Room migration):** Added `UserWorkflowModels.kt` (`FolderColorTag`, `PinnedFolder`, `ScanPreset`, `ScreenSortMemory`) with malformed-JSON-resilient `org.json` codecs and backup round-tripping in `SettingsRepository`. Wired `EXTRA_SCAN_PRESET_ID` into `ScanService`, preset chips and `+ Preset` dialog into `HomeScanHeroCard`/`HomeScreen`, pinned folder color-tag chips (`FlowRow` swatches with `48.dp` touch targets) into `StorageExplorerTab`, and persisted sort/view memory across `StorageViewModel` and `DuplicatesViewModel`.
  - **Offline Natural-Language File Search:** Added `NaturalFileQueryParser` (supporting size, age, category, extension, folder keyword, and free-text filters with chip labels) wired into `StorageExplorerTab` and `DuplicatesViewModel`.
  - **Sound Studio Opt-In AI Mood Presets & Direct Ringtone Setter:** Added consented `GeminiAdvisorService.suggestSynthPreset` (`AiSynthPreset` schema, gated by `CloudAiConsentDialog` when `!settings.cloudAiEnabled`) and optional `WRITE_SETTINGS`-gated direct `RingtoneManager.setActualDefaultRingtoneUri` flow with `Settings.System.canWrite` explanation dialog in `SoundStudioViewModel`, `SoundStudioComponents`, and `AiMusicStudioScreen`.
  - **Hindi & Spanish Localization, Language Picker & Vault Backup Health:** Added `res/values-hi/strings.xml` and `res/values-es/strings.xml` (exact key/placeholder parity; `lint { disable += "MissingTranslation" }`), zero-dependency `AppLocaleHelper` (API 33+ `LocaleManager` / API 26–32 `SharedPreferences` + `MainActivity.attachBaseContext`), instant `App Language` chips in `SettingsAppearanceAndAboutSection`, and backup health badge in `VaultDisguiseCard`.
  - **Stability Fix & Verification:** Wrapped deferred `getSharedPreferences` bootstrap lookup in `SafaiApp.kt` with `runCatching` to eliminate a Robolectric teardown NPE race, and added `Wave11UpgradesTest` (6 tests). Verified with `compile_applet`, `testDebugUnitTest` (270 passed), `lintDebug` (0 errors), `compileReleaseKotlin`, and `minifyReleaseWithR8` (`MISSING_RULES_ABSENT`, `DEBUG_APPCHECK_COUNT=0`).
- **Wave 12 (Completed — Rapid Triage, Vault Workspace, Full-Date Forecast & Batch Compression Queue, 275 passing unit tests):**
  - **Duplicates Swipe-to-Triage Deck:** Added `DuplicatesTriageDeck.kt` (`DuplicateDeckDecision`, drag/spring physics, keep/trash stamp overlays, haptics, undo, `48.dp` accessible action controls) with a List/Deck toggle in `DuplicatesScreen.kt` (alongside the existing `PhotoAuditScreen` swipe deck).
  - **Private Vault Folders, Live Search & AES-256-GCM Encrypted Notes:** Added `VaultWorkspaceStore.kt` (`VaultFolder`, `VaultNote`, `VaultWorkspaceData`) encrypted atomically inside `filesDir/private_vault/vault_workspace.enc` via `VaultCryptoManager` (zero Room migration, zero plaintext on disk). Wired live search, folder chips, notes-only view, folder move controls, and editor/confirm dialogs across `VaultRepository`, `PrivateVaultViewModel`, `VaultFoldersAndNotesComponents`, `PrivateVaultGalleryPane`, and `PrivateVaultScreen`.
  - **Storage Full-Date Forecast & Category Trend Chart:** Extracted `StorageForecastEngine.kt` using real `StorageGrowthDiff` byte velocity, confidence levels (`ESTIMATE_SINGLE_SCAN`, `MEASURED_SHORT_SPAN`, `MEASURED_HIGH`), projected full calendar date (`projectedFullDateMs`), and top category trends (with `categoryTotals` single-scan fallback). Upgraded `StorageForecastCard.kt` (retaining `StorageForecast` / `StorageForecastCalculator` aliases) and updated `StorageInsightsTab.kt` (mapping `CategoryTotal` to `.bytes`).
  - **Batch Compression Queue & Reusable Presets:** Added `CompressionPreset` (`BUILT_IN_PRESETS`, DataStore JSON codec + settings backup round-trip) in `UserWorkflowModels.kt`/`SettingsRepository.kt`, plus `MediaCompressorPresetsAndQueue.kt` (`SavedCompressionPresetsRow`, `SaveCompressionPresetDialog`, `CompressionQueueStatusCard` with retry-failed support) wired into `MediaCompressorViewModel`, `MediaCompressorComponents`, and `MediaCompressorScreen`.
  - **Localization & Verification:** Added all Wave 12 string resources (plus expanded core Hindi/Spanish labels) across `values`, `values-hi`, and `values-es` with exact placeholder parity. Added `Wave12UpgradesTest.kt` (5 tests including encrypted-at-rest verification) and updated `StorageForecastTest.kt` import. Verified with `compile_applet`, `testDebugUnitTest` (275/275 passed across 66 suites), and `compileReleaseKotlin` (fixed AutoMirrored icon deprecations in `DuplicatesScreen` and `VaultFoldersAndNotesComponents`).
- **Wave 13 (Completed — Recycle Bin Expiry Controls, History Timeline Analytics, Corrupt Media Detector, Safe Folder Organizer & Widget Polish, 279 passing unit tests):**
  - **Recycle Bin Search, Sort & Expiry Alerts:** Added `RecycleBinSort` (`EXPIRING_SOON`, `NEWEST`, `LARGEST`, `NAME`), pure helpers `computeRecycleDaysLeft(...)` / `filterAndSortRecycleItems(...)`, urgent expiring-soon banner/toggle (`<= 3` days left), live search bar, horizontal `48.dp` sort chips, and warning row highlights in `RecycleBinViewModel.kt` and `RecycleBinScreen.kt`.
  - **Cleanup History Timeline Chart & Impact Breakdown:** Added `CleanupHistoryAnalytics.kt` (`buildWeeklyTimeline`, `buildToolBreakdown`, `filterEntries`, animated `CleanupImpactTimelineCard` respecting `LocalReduceMotion` / `LocalIsPowerSaveMode` with `Motion.Long` and TalkBack description) and live search bar in `CleanupHistoryScreen.kt` (keeping entries above the fold on compact screens and analytics inline on wide split screens).
  - **Corrupt Media & Broken File Detector:** Added strictly offline read-only directory scanner (`CorruptIssueType`, `CorruptMediaFinding`, `scanDirectories`, `inspectFile(File, ...)`) in `CorruptMediaDetector.kt` while preserving the existing `CorruptReason` / `CorruptFinding` / `inspectFile(MediaFile, Context?)` API for `ScanUseCase` and `PhotoAuditViewModel`. Added `CorruptMediaScreen.kt` (`CorruptMediaViewModel`, issue filter chips, Select All, reversible Trash cleanup with undo snackbar) and wired `Route.CorruptMedia` in `Routes.kt`, `SafaiNavHost.kt`, and `ToolsHubScreen.kt`.
  - **Safe Folder Organizer with Dry-Run Preview & Undo:** Added `SafeFolderOrganizer.kt` (`OrganizeRule`, collision-safe `_1`/`_2` dry-run planning, copy-verify-delete fallback, reverse-order batch undo cleaning only newly created empty dirs) and `SafeFolderOrganizerScreen.kt` (target folder chips, rule chips, dry-run preview list, Apply Plan, persistent Undo banner) wired via `Route.FolderOrganizer` in `Routes.kt`, `SafaiNavHost.kt`, and `ToolsHubScreen.kt`.
  - **Home Screen Glance Widget Quick-Clean Polish:** Updated `SafaiGlanceWidget.kt` with live `WidgetData.stats`, storage usage `LinearProgressIndicator`, reclaimable summary line, and 3 quick-action pills (`Scan`, `Duplicates`, `Junk`). Updated `Widgets.kt` (`StorageWidget` pending Recycle Bin status and `44.dp` tiles in `QuickActionsWidget`).
  - **Localization & Verification:** Added Wave 13 `R.string.*` keys with exact placeholder parity across `values`, `values-hi`, and `values-es`, added `Wave13UpgradesTest.kt` (4 tests), cleared AutoMirrored icon deprecation warnings in `SafeFolderOrganizerScreen.kt` and `ToolsHubScreen.kt`, and verified with `compile_applet` and `testDebugUnitTest` (279/279 passed across 67 suites, 0 failures, 0 errors).
- **Wave 14 (Completed — Tools Hub Discovery, APK Risk Inspector, Batch EXIF Privacy Cleaner, Social Age/Voice Review & Persistent Organizer Undo, 284 passing unit tests):**
  - **Tools Hub Search, Categories, Collapsible Groups & Pinned Favorites:** Added `favoriteToolIds` to `AppSettings` (`SettingsRepository.kt` DataStore + JSON backup codec + `toggleFavoriteTool`). Upgraded `ToolsHubViewModel.kt` and `ToolsHubScreen.kt` with `ToolsHubCategory` (`ALL`, `PRIVACY`, `CLEANUP`, `ORGANIZE`, `MEDIA`), `filterToolsHubItems(...)`, live search bar, `48.dp` category chips, collapsible section headers, star pin/unpin controls, and Pinned Favorites section.
  - **APK Inspector Version, Signature & Permission Risk Upgrades:** Added `ApkInstallRelation`, `ApkRiskLevel`, installed-version comparison, SHA-256 short signing fingerprint (`computeShortSha256`), and sensitive permission risk classifier (`classifyApkRisk`, `countSensitivePermissions`) in `ApkAndDownloadInspector.kt`. Added `ALREADY_INSTALLED` and `HIGH_RISK` filter chips and badges across `ApkInspectorViewModel.kt`, `ApkInspectorScreen.kt`, and `ApkInspectorComponents.kt`.
  - **Batch EXIF Privacy Cleaner Screen:** Added `ExifPrivacyCleanerScreen.kt` (`ExifPrivacyCleanerViewModel`, `buildExifExposureReport`, `filterExifItems`, GPS/Camera/Timestamp exposure summary, backup-in-Trash switch, batch strip with undo) reusing `ExifPrivacyStripper` and routed via `Route.ExifCleaner` in `Routes.kt` and `SafaiNavHost.kt`.
  - **Social Cleaner Age Grouping & Voice-Note Review:** Added `SocialAgeFilter`, `SocialAgeGroup`, `classifySocialAgeGroup`, and `filterSocialItemsByAge` in `SocialCleanerViewModel.kt`. Wired age filter bar in `SocialCleanerScreen.kt` and age-bucket section headers (`Today`, `This Week`, `This Month`, `Older`) with voice-note playback review hint in `SocialCleanerComponents.kt`.
  - **Persistent Folder Organizer History & Multi-Step Undo:** Added atomic JSON store `OrganizerBatchHistoryStore.kt` (`filesDir/folder_organizer_history.json`, max 20 batches, malformed-JSON resilient) wired into `SafeFolderOrganizerScreen.kt` with history toggle button and per-batch undo cards across app restarts (zero Room migrations).
  - **Localization & Verification:** Added all Wave 14 `R.string.*` keys with exact placeholder parity across `values`, `values-hi`, and `values-es`, added `Wave14UpgradesTest.kt` (5 tests), and verified with `:app:testDebugUnitTest` (284/284 passed across 68 suites, 0 failures, 0 errors).
- **Wave 15 (Completed — Junk Safety Presets & Breakdown, Privacy Health Checklist, Tablet Two-Pane Tool Layouts & Core HI/ES Expansion, 287 passing unit tests):**
  - **Junk Cleaner Smart Safety Presets & Breakdown Bar:** Added `JunkSelectionPreset` (`ULTRA_SAFE`, `STANDARD`, `ALL`, `NONE`), shared `JUNK_RECYCLE_BIN_KINDS` / `JUNK_ULTRA_SAFE_KINDS`, `selectKindsForPreset(...)`, `computeJunkSelectionBreakdown(...)`, and `applySelectionPreset(...)` in `JunkViewModel.kt`. Wired `48.dp` preset chips and a live Recycle Bin vs Permanent breakdown bar in `JunkCategorySection.kt` and `JunkScreen.kt`.
  - **Settings Offline Privacy & Safety Health Checklist Card:** Added `PrivacyCheckId`, `PrivacyHealthChecklist`, `evaluatePrivacyHealth(...)` (Offline mode, Recycle Bin >= 14d retention, Vault auto-lock timer, Protected Folders guard, Batch Delete confirmation), and `PrivacyHealthChecklistCard` in `SettingsPrivacySection.kt`, rendered in both wide and compact layouts of `SettingsScreen.kt`.
  - **Tablet / Foldable Two-Pane Split Layouts:** Upgraded `CorruptMediaScreen.kt` (results state) and `ExifPrivacyCleanerScreen.kt` (exposed items state) to use `TwoPaneSplitLayout` (summary/report, filters, and action controls in `primaryPane`, scrollable item list in `secondaryPane`, preserving stacked layout on compact screens).
  - **Hindi & Spanish Localization Expansion:** Added 183 keys each (Wave 15 + full `clean_*`, `tools_*`, `widget_*`, `onboarding_*`, `preview_*`, and `studio_*` groups) bringing `values-hi/strings.xml` and `values-es/strings.xml` to **454** translated strings each (out of **1,496** English keys) with zero placeholder mismatches.
  - **Verification:** Added `Wave15UpgradesTest.kt` (3 tests verifying Junk presets/breakdown, Privacy Health scoring, and EN/HI/ES XML format-placeholder parity). Verified with `compile_applet` and `:app:testDebugUnitTest` (287/287 passed across 69 suites, 0 failures, 0 errors).
- **Wave 16 (Completed — Interactive Privacy Score Fixes, Quick Folder Search/Sort, Tablet Organizer Layout & Junk/Vault/Cache HI/ES Expansion, 289 passing unit tests):**
  - **One-Tap Privacy Score Quick Fixes:** Added `applyPrivacyHealthFix(settings, checkId)` and inline `48.dp` **Fix** / **Add** action buttons (`privacy_fix_*`) inside `PrivacyHealthChecklistCard` (`SettingsPrivacySection.kt`), wired in `SettingsScreen.kt` to disable Cloud AI, raise Recycle Bin retention to 30+ days, enable 120s Vault auto-lock, open the Protected Folders picker, or enable batch-delete confirmation.
  - **Quick Folder Cleaner Search & Sort:** Added `QuickFolderSort` (`LARGEST`, `OLDEST`, `NEWEST`, `NAME`), pure helper `filterAndSortQuickFolderItems(...)`, `searchQuery`, and `sort` in `QuickFolderCleanerViewModel.kt`, plus live search input (`quick_folders_search_input`) and `48.dp` sort chips (`quick_folders_sort_*`) in `QuickFolderCleanerScreen.kt`.
  - **Tablet / Foldable Polish:** Upgraded `SafeFolderOrganizerScreen.kt` to `TwoPaneSplitLayout` (`primaryPane`: undo banner, persistent history card, target/rule chips; `secondaryPane`: dry-run preview list & Apply button) and added `verticalScroll` to the `primaryPane` of `CorruptMediaScreen.kt`, `ExifPrivacyCleanerScreen.kt`, and `QuickFolderCleanerScreen.kt` for short landscape windows.
  - **Hindi & Spanish Localization Expansion:** Added 134 keys each (Wave 16 + full `junk_*`, `vault_*`, and `cache_*` groups) bringing `values-hi/strings.xml` and `values-es/strings.xml` to **588** translated strings each (out of **1,504** English keys) with zero placeholder mismatches.
  - **Verification:** Added `Wave16UpgradesTest.kt` (2 tests). Verified with `compile_applet` and `:app:testDebugUnitTest` (289/289 passed across 70 suites, 0 failures, 0 errors).
- **Wave 17 (Completed — Minimal Glassmorphic Artworks, Decluttered Home/Hub UX, Crisp Blur Fix & Chart Performance, 294 passing unit tests):**
  - **Minimal 16:9 Glassmorphic Artworks:** Added `img_clean_hero_minimal.jpg` and `img_tools_hero_minimal.jpg` in `res/drawable/` with negative space for crisp overlaid typography. Added optional `contentPadding` support to `SafaiCard` forwarding to `GlassCard`.
  - **Decluttered Home, Clean & Tools Hubs:** Upgraded `HomeScanHeroCard` (`ScanState.Idle`) with full-bleed `img_hero_scan`, at-a-glance storage free summary + slim `6.dp` progress bar, and collapsible scan profile/preset options behind a single `48.dp` pill toggle (`home_scan_options_toggle`). Calmed `home_smart_clean_card` (`HomeHeroAndOverviewSection.kt`) and the Sound Studio card (`HomeToolsAndCategoriesSection.kt`) to minimal tonal cards showcasing specular-rimmed artwork. Upgraded `CleanHubScreen` and `ToolsHubScreen` headers to full-bleed `img_clean_hero_minimal` and `img_tools_hero_minimal` banners with smooth gradient scrims. Added `LocalInspectionMode`-safe placeholders and specular rim polish to `OnboardingPages.kt`.
  - **Visual Clarity & Rendering Performance:** Fixed `GlassSurface` (`GlassComponents.kt`) so `glassBackdropBlur` no longer blurs foreground text/icons when `allowBlur = true` (e.g. `GlassSelectionBar`). Removed redundant offscreen GPU `RenderEffect` blur passes on flat solid-tinted chrome backdrop boxes in `GlassTopBar` and `GlassNavigationBar` (`GlassNavigation.kt`). Memoized `computeStorageHealth` and arc `segments` in `StorageHealthRingCard.kt` and memoized `ComputeHealthScoreUseCase.compute` + normalized sparkline points in `HealthScoreCard.kt`.
  - **Localization & Verification:** Added 5 new keys (`home_scan_options_*`, `home_scan_storage_*`) with exact EN/HI/ES parity (`1,509` EN / `593` HI / `593` ES, zero mismatches). Added `Wave17VisualAndPerfTest.kt` (5 tests). Verified with `compile_applet` and `:app:testDebugUnitTest` (294/294 passed across 71 suites, 0 failures, 0 errors, 0 skipped).
- **Wave 18 (Completed — Soft Honey Liquid Glass Theme, Floating Capsule Nav, Ambient Glow, Minimal Home Defaults, Lean Assets & Warm Widgets, 298 passing unit tests):**
  - **Soft Honey Default Palette & Pure White / Deep Obsidian Surfaces:** Added `AccentPalette.HONEY` (`#F1CA62` dark / `#8A6300` light text-safe ochre / `#FBEBB5` soft butter container / warm neutral stone secondary) as the new default across `SettingsRepository.kt`, `Theme.kt`, and `Color.kt`. Updated `LightBg`/`LightSurface` to pure `#FFFFFF` with warm neutral steps (`#F3EFE7`/`#EAE4D9`) and `DarkCanvas` to deep obsidian `#0D0D0F` (`amoledBlack = false` default, AMOLED toggle retained). Added `primaryButtonContentColorFor(palette, dark)` so `PrimaryButton` and `GlassButton(Primary)` render crisp warm espresso ink over soft honey fills.
  - **Apple-Inspired Liquid Glass & Floating Capsule Navigation:** Upgraded `GlassTokens.kt` corner geometry (`32/26/20/999.dp`), aligned `Shape.kt`, refined optical top sheen + translucent glass alphas, and added static `Modifier.liquidAmbientBackdrop()` (ultra-soft honey radial pools over pure white/deep obsidian, auto-flattened in High Contrast and Power Save modes). Wired `liquidAmbientBackdrop()` into `AdaptiveScaffold.kt` with transparent `Scaffold` containers. Transformed `GlassNavigationBar` (`GlassNavigation.kt`) into a detached floating translucent pill capsule (`glass_floating_nav_capsule`) clearing `WindowInsets.navigationBars`.
  - **Minimal Home Defaults & Refreshed Artwork:** Added `CustomizationDefaults.DEFAULT_HIDDEN_HOME_CARDS` (`CARD_CATEGORIES`, `CARD_INSIGHTS`) as the fresh-install and layout-reset default (`SettingsRepository.kt`, `SettingsScreen.kt`). Regenerated 4 cohesive honey-minimal 16:9 artworks (`img_hero_scan`, `img_clean_hero_minimal`, `img_tools_hero_minimal`, `img_smart_clean_banner`).
  - **Glance Widget Theme & Image Size Optimization:** Updated `widget_bg_light.xml` (pure white + soft honey sheen), `widget_bg_dark.xml` (deep obsidian + honey rim), and `SafaiGlanceWidget.kt` (`HoneyOchre` / `HoneySoft`). Removed unused `img_empty_clean.jpg` and resized/compressed all 13 bundled `img_*.jpg` assets via ImageMagick (`6,394 KB` → `264 KB`).
  - **Verification:** Added `Wave18HoneyLiquidTest.kt` (4 tests). Verified with `compile_applet` and `:app:testDebugUnitTest` (298/298 passed across 72 suites, 0 failures, 0 errors, 0 skipped, including WCAG AA contrast checks for `HONEY`).
- **Wave 2 & Wave 3 (Completed):** `DocumentDiffEngine`, `CompareDocumentDiffCard`, `AppCacheWatcher` (`PACKAGE_USAGE_STATS`), `DuplicatesInlineComparePane`, and secondary-screen `strings.xml` extraction are implemented on disk.

### ✨ Additional Backlog Ideas
- Expand `values-hi` and `values-es` translations from the current 593 keys each toward full parity with all 1,509 English keys (`dup_*`, `home_*`, `settings_*`, `rules_*`, `photo_*`, `custom_*`, `storage_*`, etc.).

### 🐛 Release Verification & Quality
13. **Exercise Signed R8 Release AAB on Physical Device:** Once upload keystore credentials are supplied, build `:app:bundleRelease` and smoke-test Media3 transcoding, Glance widgets, ML Kit OCR, WorkManager, `BiometricPrompt`, `MediaStore.createDeleteRequest`, and opt-in Firebase AI Logic on Android 10, 13, and 15/16.
14. **Preserve Future Room Schema Exports:** Keep committing KSP-generated `<N>.json` under `app/schemas/com.example.data.db.AppDatabase/` on every schema bump past v9 and extend `RoomMigrationAllVersionsTest`.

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
| Safe deletion, Recycle Bin, scoped delete consent, protected paths & history | `domain/usecase/SafeCleanupUseCase.kt`, `data/trash/{RecycleBinManager,ScopedDeleteCoordinator}.kt`, `core/ProtectedPathMatcher.kt`, `data/repository/CleanupHistoryRepository.kt` |
| Smart Clean planner & custom automated rules | `domain/usecase/SmartCleanUseCase.kt`, `data/rules/SmartRulesRepository.kt`, `ui/rules/*`, `service/AutoCleanWorker.kt` |
| Private Vault encryption, PIN/decoy crypto & lock UI | `data/vault/{VaultCryptoManager,VaultRepository}.kt`, `ui/vault/*` |
| Opt-in Gemini AI prompts, schemas, fallback & App Check | `data/ai/GeminiAdvisorService.kt`, `core/AppCheckInit.kt`, `src/{debug,release}/java/com/example/core/AppCheckDebugInstaller.kt`, `ui/components/CloudAiConsentDialog.kt` |
| Photo blur/brightness audit & offline ML Kit receipt OCR | `data/quality/{PhotoQualityAnalyzer,ReceiptAndBlurDetector,BurstShotDetector,ScreenshotOcrIndexer}.kt`, `ui/audit/*` |
| Image/Video compression & EXIF stripping | `data/compress/MediaCompressor.kt`, `data/privacy/ExifPrivacyStripper.kt`, `ui/compress/*` |
| Offline Ringtone & Sound Studio DSP synthesizer | `util/{AudioSynthesizer,PromptSynthInterpreter}.kt`, `ui/screens/{AiMusicStudioScreen,SoundStudioViewModel,SoundStudioComponents}.kt` |
| Home-screen Glance widgets & Quick Settings tile | `widget/{SafaiGlanceWidget,Widgets,WidgetRefreshWorker}.kt`, `service/SafaiQuickCleanTileService.kt` |
| ProGuard / R8 release rules & resource keep list | `app/proguard-rules.pro`, `app/src/main/res/raw/keep.xml` |

---

## How to Use This Document

Read sections 1–6 for context, then jump to section 10 to pick an improvement area.
