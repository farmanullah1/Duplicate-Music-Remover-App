<div align="center">

<img src="docs/screenshots/app_icon.png" alt="Safai App Icon" width="124" height="124" />

# Safai

**Privacy-first Android duplicate cleaner, storage analyzer, recoverable Recycle Bin, media compressor, and AES-256-GCM Private Vault — crafted with Apple Liquid Glass styling.**

[![Version](https://img.shields.io/badge/version-2.0%20(code%202)-F1CA62?style=flat-square&labelColor=1E1708)](app/build.gradle.kts)
[![Kotlin](https://img.shields.io/badge/Kotlin-2.2.10-7F52FF?style=flat-square&logo=kotlin&logoColor=white)](gradle/libs.versions.toml)
[![Jetpack Compose](https://img.shields.io/badge/Jetpack%20Compose-BOM%202024.09.00-4285F4?style=flat-square&logo=jetpackcompose&logoColor=white)](gradle/libs.versions.toml)
[![Android SDK](https://img.shields.io/badge/Android%20SDK-26%E2%80%9336-3DDC84?style=flat-square&logo=android&logoColor=white)](app/build.gradle.kts)
[![Room](https://img.shields.io/badge/Room-v9%20(14%20entities)-8A6300?style=flat-square&labelColor=1E1708)](app/src/main/java/com/example/data/db/AppDatabase.kt)
[![Offline First](https://img.shields.io/badge/Storage-100%25%20On--Device-2DD4BF?style=flat-square&labelColor=0B1416)](#-security-privacy--permissions)
[![Languages](https://img.shields.io/badge/Locales-EN%20%7C%20HI%20%7C%20ES%20(1748%20keys)-EAB308?style=flat-square&labelColor=1E1708)](app/src/main/res)

**Quick Links:** [Screenshots](#-screenshots) • [Wave 20–22](#-wave-2022-highlights) • [Features](#-features-deep-dive) • [Liquid Glass UI](#-design-system--apple-liquid-glass) • [Architecture](#-architecture) • [Routes](#-navigation-routes-22-destinations) • [Database](#-database-schema-room-v9) • [Tech Stack](#-tech-stack) • [Build & Test](#-build-run--test)

</div>

---

## ✨ Overview

**Safai** (`com.aistudio.duplicatemusic.remover`) solves everyday Android storage bloat **without risky "one-tap booster" black boxes or irreversible deletes**. Built on a **100% local-first** architecture, Safai combines deterministic SHA-256 content hashing, perceptual image/video similarity, acoustic audio fingerprinting, fuzzy document matching, offline ML Kit screenshot OCR, and Media3 video transcoding with a recoverable Recycle Bin and hardware-backed AES-256-GCM Private Vault.

Every destructive operation—including file deletions inside the interactive Storage Explorer—routes through `SafeCleanupUseCase`, honoring protected folder guards, duplicate-group last-keeper protection, `operationKey` idempotency, rollback-capable Cleanup History, and Android 10+ scoped-storage consent dialogs.

- **Zero Cloud Database:** No accounts, no Firebase Firestore, no remote file uploads.
- **Strictly Opt-In Cloud AI:** `GeminiAdvisorService` (`Firebase.ai` + App Check) is disabled by default (`cloudAiEnabled = false`) and requires explicit consent via `CloudAiConsentDialog`.
- **Sunlit Honey Liquid Glass:** Warm pearl-ivory light mode (`#FFFFFF` + soft honey glow) and deep obsidian dark mode with translucent specular glass cards, floating capsule navigation, and 6 switchable accent palettes.
- **Adaptive Everywhere:** Built with Material 3 `WindowWidthSizeClass` (`Compact` capsule bar, `Medium` navigation rail, `Expanded` permanent navigation drawer).

---

## 📸 Screenshots

> All **21 screenshots** below are **rendered directly from Safai's actual Jetpack Compose UI & Glance widget renderers** (Honey Liquid Glass default theme).

### Core Hubs — Light Mode vs. Dark Mode

#### Home Dashboard & Live Scan Hero
| Light Mode (Pure White + Honey Glass) | Dark Mode (Deep Obsidian + Honey Glass) |
| :---: | :---: |
| <img src="docs/screenshots/01_home_light.png" alt="Home Dashboard Light Mode" width="290" /> | <img src="docs/screenshots/02_home_dark.png" alt="Home Dashboard Dark Mode" width="290" /> |
| *Segmented category storage bar, live metric pills (dup sets, reclaimable bytes, indexed files), Smart Clean banner with inline honey pill, Health Score trend chart, and milestone progress.* | *Deep obsidian backdrop with warm espresso-gold translucent hero scrim, crisp specular glass rims, and active floating capsule navigation bar.* |

#### Clean Hub — Smart Clean & Specialized Triage
| Light Mode | Dark Mode |
| :---: | :---: |
| <img src="docs/screenshots/03_clean_hub_light.png" alt="Clean Hub Light Mode" width="290" /> | <img src="docs/screenshots/04_clean_hub_dark.png" alt="Clean Hub Dark Mode" width="290" /> |
| *1-tap Smart Clean hero card showing scanned count, duplicate sets, and APKs, paired with color-coded cleaner cards for Duplicates, Photo Audit, Junk, Quick Folders, and WhatsApp/Social.* | *High-contrast obsidian styling with glowing translucent amber-glass stacked layers and unified honey pill CTA.* |

#### Storage Analytics & Interactive Treemap
| Breakdown Donut & Growth Diff (Light) | Interactive Treemap Heatmap & Forecast (Dark) |
| :---: | :---: |
| <img src="docs/screenshots/05_storage_dashboard_light.png" alt="Storage Breakdown Light Mode" width="290" /> | <img src="docs/screenshots/06_storage_treemap_dark.png" alt="Storage Treemap Dark Mode" width="290" /> |
| *Proportional category donut chart with exact byte/percentage tiles, horizontal stacked bar, and scan-over-scan growth delta spotlighting the fastest-growing folder.* | *Squarified interactive directory treemap (tap to drill down, long-press to archive/recycle) paired with projected days-until-full Storage Forecast.* |

#### Tools Hub — Privacy, Media, Automation & Utilities
| Light Mode | Dark Mode |
| :---: | :---: |
| <img src="docs/screenshots/07_tools_hub_light.png" alt="Tools Hub Light Mode" width="290" /> | <img src="docs/screenshots/08_tools_hub_dark.png" alt="Tools Hub Dark Mode" width="290" /> |
| *Privacy Center hero banner with live tool/pinned/rule pills, instant tool search, category filter chips, pinned favorites, and frosted-shield artwork thumbnails.* | *Specular rim highlights around tool thumbnails, colored metric dot indicators, and smooth accordion category headers.* |

---

### Feature Deep-Dive Screens

| Duplicates Finder | Cleanup History & Rollback | Onboarding (Step 1 of 4) |
| :---: | :---: | :---: |
| <img src="docs/screenshots/09_duplicates_light.png" alt="Duplicates Finder" width="250" /> | <img src="docs/screenshots/12_cleanup_history_light.png" alt="Cleanup History" width="250" /> | <img src="docs/screenshots/10_onboarding_welcome.png" alt="Onboarding Welcome" width="250" /> |
| *Multi-modal clusters (Similar Photo, Exact Byte Match, Audio) with smart keeper badges, `Why Keep?` reasoning, fidelity variance detection, audio waveforms, and 1-tap `Compare`.* | *Idempotent cleanup ledger displaying net reclaimed bytes, staged Trash vs. direct purge badges, tool filters, instant search, and 1-tap `Undo Run` rollback.* | *Minimal 4-page walkthrough introducing offline duplicate detection, 30-day safe Recycle Bin, and biometric Private Vault before tiered MediaStore/SAF permissions.* |

| Private Vault (Biometric Lock) | Smart Rule Builder | Ringtone & Sound Studio |
| :---: | :---: | :---: |
| <img src="docs/screenshots/11_private_vault_lock_dark.png" alt="Private Vault Lock Screen" width="250" /> | <img src="docs/screenshots/13_smart_rule_builder_dark.png" alt="Smart Rule Builder" width="250" /> | <img src="docs/screenshots/14_sound_studio_light.png" alt="Sound Studio" width="250" /> |
| *AES-256-GCM hardware keystore shield, `FLAG_SECURE` screen protection, biometric/PIN/Decoy-PIN unlock, and clear backup-key reminder.* | *Custom automation builder filtering by folder source, min age, min size, and keyword with live dry-run match counts (`12 file(s) · 1.42 GB`) and safe Recycle Bin defaults.* | *100% offline PCM DSP synthesizer with genre prompts, BPM/key synthesis, interactive waveform scrubber, export destination picker, WAV save & share.* |

---

### Customization & Multi-Palette Theming

| Quick Tools Grid & Pro Tips (Honey Light) | Multi-Palette Showcase (Teal Dark Mode) |
| :---: | :---: |
| <img src="docs/screenshots/15_home_tools_grid_light.png" alt="Customizable Quick Tools Grid" width="290" /> | <img src="docs/screenshots/16_theme_teal_dark.png" alt="Teal Accent Palette Dark Mode" width="290" /> |
| *User-reorderable and hideable 2-column tool grid displaying live metrics (`28 sets · 6.42 GB`, `4820 photos indexed`, `14 installers found`, `6297 files mapped`) plus dismissible contextual Pro Tips.* | *One of 6 built-in accent palettes (`Honey`, `Mono`, `Teal`, `Indigo`, `Amber`, `Rose`) dynamically re-theming gradients, specular highlights, pills, buttons, and Glance home widgets.* |

---

### Wave 20–22 Highlights

| Duplicates Quick Filters | Compressor Target-Size Goals | Smart Rules Countdown & Guard |
| :---: | :---: | :---: |
| <img src="docs/screenshots/17_duplicates_quick_filters.png" alt="Duplicates Source and Size Quick Filters" width="250" /> | <img src="docs/screenshots/18_media_compressor_goals.png" alt="Media Compressor Target-Size Goals and Live Estimate" width="250" /> | <img src="docs/screenshots/19_smart_rules_guard.png" alt="Smart Rules Next-Run Countdown and Charging-Only Guard" width="250" /> |
| *One-tap source-app (`WhatsApp`, `Telegram`, `Downloads`, `Camera`) and size (`> 1 MB`, `> 10 MB`, `> 100 MB`) quick filters combined with existing match-type sorting.* | *Goal-oriented presets (`WhatsApp · 16 MB`, `Email · 10 MB`, `Compact · 50%`) paired with an animated live Before/After size estimate card.* | *Live next-run countdown badge (`Runs in ~5d 0h`) and persistent Charging-Only Guard toggle that reschedules WorkManager jobs immediately.* |

| Private Vault Encrypted Grid View | 2×2 Storage Health Gauge Widget |
| :---: | :---: |
| <img src="docs/screenshots/20_vault_grid_view.png" alt="Private Vault 3-Column Encrypted Grid View" width="290" /> | <img src="docs/screenshots/21_health_gauge_widget.png" alt="Storage Health Gauge Glance Widget" width="160" /> |
| *Chunked 3-column encrypted thumbnail grid inside the vault gallery with persistent List/Grid toggle, selection ring, and scrim filename captions.* | *Adaptive 2×2 Jetpack Glance widget featuring a high-contrast rendered storage health gauge arc (`0–100`) synced with Safai's active accent palette.* |

- **Smart Clean v2 & Storage Insights:** Upgraded Smart Clean summary flow, Treemap Quick-Clean action bar, Storage Explorer quick filters + batch summary pill, and History clickable weekly bars with best-session badge and 6-week cumulative sparkline.
- **5 Glance Home Widgets & Dynamic Shortcuts:** Refreshed existing 4 launcher widgets, added the 2×2 `HealthGaugeWidget`, and wired `DynamicShortcutsManager` for live contextual app shortcuts.
- **100% EN / HI / ES String Parity:** Expanded localization to **1,748 keys** across English, Hindi, and Spanish with zero missing translations and zero format-specifier mismatches (verified by unit tests).

---

## 🎨 Bundled Liquid Glass Artwork Gallery

All **13 bundled `img_*.jpg` illustrations** share a cohesive sunlit pearl-ivory, frosted milk-glass, champagne-gold, and glowing honey-butter aesthetic, compressed and stripped for a tiny **~284 KB total footprint**:

| Welcome | Privacy | Vault Shield | Sound Studio | Photo Audit |
| :---: | :---: | :---: | :---: | :---: |
| <img src="app/src/main/res/drawable/img_onboarding_welcome.jpg" width="130" /> | <img src="app/src/main/res/drawable/img_onboarding_privacy.jpg" width="130" /> | <img src="app/src/main/res/drawable/img_vault_shield.jpg" width="130" /> | <img src="app/src/main/res/drawable/img_sound_studio.jpg" width="130" /> | <img src="app/src/main/res/drawable/img_photo_audit.jpg" width="130" /> |

| Scan Hero | Smart Clean | Clean Hub | Tools Hub | Empty States |
| :---: | :---: | :---: | :---: | :---: |
| <img src="app/src/main/res/drawable/img_hero_scan.jpg" width="130" /> | <img src="app/src/main/res/drawable/img_smart_clean_banner.jpg" width="130" /> | <img src="app/src/main/res/drawable/img_clean_hero_minimal.jpg" width="130" /> | <img src="app/src/main/res/drawable/img_tools_hero_minimal.jpg" width="130" /> | <img src="app/src/main/res/drawable/img_empty_duplicates.jpg" width="60" /> <img src="app/src/main/res/drawable/img_empty_history.jpg" width="60" /><br/><img src="app/src/main/res/drawable/img_empty_junk.jpg" width="60" /> <img src="app/src/main/res/drawable/img_empty_recycle.jpg" width="60" /> |

---

## 🚀 Features Deep Dive

| # | Feature | Capabilities & Highlights | Key Source Files |
| :-: | :--- | :--- | :--- |
| 1 | **Storage Scan & Delta Sync** | Multi-phase foreground scan (`ENUMERATING` → `HASHING` → `MATCHING` → `SAVING` → `DONE`) with resumable Room checkpoints, `ThermalThrottleController`, folder delta-sync stamps, and 5 `ScanProfile` presets (`FULL`, `QUICK`, `DUPLICATES_FAST`, `MEDIA_ONLY`, `DEEP_AUDIT`). Supports `MediaStore`, SAF folder trees, and optional full-filesystem mode. | `ScanUseCase.kt`, `ScanService.kt`, `FileScanner.kt`, `MediaStoreScanner.kt` |
| 2 | **Duplicate Finder & Side-by-Side Compare** | Exact SHA-256 content hashing, perceptual image hashing (dHash/aHash), burst photo series, similar video frame matching, acoustic/tag audio duplicate clustering, and fuzzy document SimHash. Includes 4 keeper presets (`BALANCED`, `BEST_QUALITY`, `NEWEST_KEEPER`, `SPACE_SAVER`), interactive curtain slider, A/B audio/video playback, "Not Duplicates" exclusions, and batch cleanup. | `DuplicatesScreen.kt`, `CompareScreen.kt`, `Hasher.kt`, `PerceptualHash.kt`, `AudioFingerprint.kt`, `VideoSimilarityMatcher.kt`, `DocumentSimilarity.kt` |
| 3 | **Smart Clean & Dry-Run Simulation** | Aggregates duplicate waste, temporary/junk caches, WhatsApp/Downloads bloat, and stale APKs into a single prioritized plan with simulation preview separating Recycle Bin-staged bytes from ephemeral cache purges. | `SmartCleanUseCase.kt`, `HomeSmartCleanSheets.kt`, `SafeCleanupUseCase.kt` |
| 4 | **Junk & Large Files Cleaner** | Categorized cleanup for `TEMP_LOG`, `THUMBNAILS`, `EMPTY_FILE`, `EMPTY_FOLDER`, `INCOMPLETE_DOWNLOAD`, `APP_CACHE`, `APK_INSTALLER`, `MESSAGING_MEDIA`, `SCREENSHOTS`, `OLD_DOWNLOADS`, and `ORPHANED_FOLDERS` (protects `.nomedia`, `.keep`, `.gitkeep`, and downloads `<24h` old), plus a Large Files browser. | `JunkScreen.kt`, `JunkScanner.kt`, `OrphanedFolderInspector.kt` |
| 5 | **Photo Audit & Offline Receipt OCR** | Scores sharpness and brightness locally to flag blurry/underexposed shots, detects burst clusters, runs on-device ML Kit Latin OCR to tag receipts/documents inside screenshots, and supports batch EXIF stripping, compression, Vault import, or Recycle Bin staging. | `PhotoAuditScreen.kt`, `PhotoQualityAnalyzer.kt`, `BurstShotDetector.kt`, `ScreenshotOcrIndexer.kt` |
| 6 | **Storage Analyzer, Treemap & Explorer** | Category donut visualization, interactive drill-down treemap heatmap, scan-over-scan growth diff (`ComputeStorageDiffUseCase`), days-until-full storage forecast, breadcrumb file manager, batch rename/move, ZIP archiving (`FolderZipArchiver`), and safe Recycle Bin deletes. | `StorageScreen.kt`, `StorageInsightsTab.kt`, `StorageExplorerTab.kt`, `TreemapStorageHeatmap.kt` |
| 7 | **Social Media Cleaner** | Dedicated scanner targeting WhatsApp, `Android/media/com.whatsapp/`, Telegram, and social media folders for redundant forwards, statuses, voice notes, stickers, and caches. | `SocialCleanerScreen.kt`, `SocialMediaScanner.kt` |
| 8 | **Quick Folder Cleaner** | Age-filtered targeted cleaner for high-churn public directories (`Downloads`, `Screenshots`, `Documents`, `Recordings`) respecting protected paths and recent active files. | `QuickFolderCleanerScreen.kt`, `QuickFolderScanner.kt` |
| 9 | **APK & Corrupt Media Inspector** | Compares installer `.apk` archives against installed `PackageManager` versions (already installed, older, upgradeable, or leftover) and detects malformed/corrupt media files. | `ApkInspectorScreen.kt`, `ApkAndDownloadInspector.kt`, `CorruptMediaScreen.kt` |
| 10 | **Media Compressor & EXIF Privacy Stripper** | Batch JPEG optimizer with live before/after size & visual curtain preview, Media3 `Transformer` video transcoding (`HEVC_720P` presets), mandatory Recycle Bin backup before overwrite, and GPS/camera EXIF tag scrubber. | `MediaCompressorScreen.kt`, `MediaCompressor.kt`, `ExifPrivacyStripper.kt`, `ExifPrivacyCleanerScreen.kt` |
| 11 | **Safe Folder Organizer** | Automated folder tidying and categorization rules moving loose media/documents cleanly without overwriting existing files. | `SafeFolderOrganizerScreen.kt` |
| 12 | **Private Vault (Encrypted Safe)** | Chunked AES-256-GCM encryption via `AndroidKeyStore`, `BiometricPrompt` + PBKDF2-HMAC-SHA256 PIN + **Decoy PIN** (shows an empty vault), `FLAG_SECURE`, auto-lock, encrypted `.safai-vault`/`.sfvault` export/import, bounded/downsampled image decoding, canonical path validation, and Android Share-sheet target (`ShareToVaultAlias`). | `PrivateVaultScreen.kt`, `PrivateVaultLockView.kt`, `VaultCryptoManager.kt`, `VaultRepository.kt`, `VaultMediaViewer.kt` |
| 13 | **Recycle Bin & Secure Shredder** | Local Trash staging (`filesDir/recycle_bin`) with Android 10+ stage-then-prompt scoped-storage delete consent (`ScopedDeleteCoordinator`), collision-safe `RestoreConflictPolicy`, 30-day auto-purge (`TrashPurgeWorker`), and guarded multi-pass `SecureShredder`. | `RecycleBinScreen.kt`, `RecycleBinManager.kt`, `ScopedDeleteCoordinator.kt`, `SecureShredder.kt` |
| 14 | **Cleanup History & Undo Rollback** | Filterable ledger with unique `operationKey` idempotency, moved-to-Trash vs. permanently freed accounting, search, CSV/PDF export, and 1-tap `Undo Run` rollback for Trash-backed batches. | `CleanupHistoryScreen.kt`, `CleanupHistoryRepository.kt` |
| 15 | **Smart Clean Rules Engine** | User-authored automation rules (`sourceType`, `minAgeDays`, `minSizeMb`, `nameContains`, `actionType`) with live dry-run match counts, mandatory confirmation for permanent-delete rules, and weekly approval-digest notifications (`RulePreviewAlerts` → `RuleApprovalReceiver` → `SafeRuleApprovalWorker`). | `SmartCleanRulesScreen.kt`, `SmartRuleBuilderSheet.kt`, `SmartRulesRepository.kt`, `AutoCleanWorker.kt` |
| 16 | **Ringtone & Sound Studio** | Deterministic **100% offline** PCM DSP synthesizer generating stereo WAV tracks/ringtones from text prompts, 6 genre presets, BPM (60–160), and duration—featuring waveform scrubbing, spectrogram visualizer, MediaStore export, and share sheet. | `AiMusicStudioScreen.kt`, `SoundStudioComponents.kt`, `AudioSynthesizer.kt`, `PromptSynthInterpreter.kt` |
| 17 | **Opt-In Cloud AI Advisor (Gemini)** | Disabled by default. After explicit consent, offers prioritized storage clutter triage (`analyzeStorageClutter`), batch audio tag cleanup (`suggestAudioTagsBatch`), and multimodal burst-photo picking (`pickBestBurstKeeper`) via `Firebase.ai` + App Check. | `GeminiAdvisorService.kt`, `CloudAiConsentDialog.kt`, `AppCheckInit.kt` |
| 18 | **Widgets, QS Tile, Shortcuts & Goals** | 5 adaptive Material 3 Glance widgets (including the 2×2 Storage Health Gauge), Android Quick Settings "Smart Clean" tile, static + dynamic app launcher shortcuts (`DynamicShortcutsManager`), weekly savings goals & streaks, `SavingsMilestone` badges, Safety Tour, CSV report export, and crash/diagnostic log viewer. | `SafaiGlanceWidget.kt`, `Widgets.kt`, `HealthGaugeWidget.kt`, `DynamicShortcutsManager.kt`, `SafaiQuickCleanTileService.kt`, `SettingsScreen.kt` |

---

## 💎 Design System & Apple Liquid Glass

Safai's UI system lives in `app/src/main/java/com/example/ui/theme/` and `app/src/main/java/com/example/ui/components/`:

- **Surface Geometry:** Soft pill capsules (`PillCornerRadius`) and smooth generous card corners with translucent specular rim borders (`Modifier.glassSpecularRim(...)`) and subtle inner upper-edge caustic sheen.
- **Background Optics:** `Modifier.liquidAmbientBackdrop()` paints pure white (`#FFFFFF`) in Light Mode or deep obsidian in Dark Mode layered with an ultra-soft honey ambient glow so frosted glass cards read clearly without clutter.
- **Floating Chrome:** `GlassNavigationBar` wraps top-level destinations (`Home`, `Clean`, `Storage`, `Tools`) inside a floating translucent capsule with animated active tab pill, hairline border, and crisp `16 × 2.5 dp` indicator bar.
- **Typography:** Bundled local `.ttf` fonts (Space Grotesk / Plus Jakarta Sans / JetBrains Mono via `MonoMetricStyle`) with `FontScalePreset` (`Compact 0.92×`, `Standard 1.0×`, `Large 1.12×`).
- **Accessibility:** Enforced `48.dp` minimum touch targets, semantic labels/roles, TalkBack `contentDescription` coverage, and `LocalReduceMotion` support.
- **Theme Modes:** `SYSTEM`, `LIGHT`, `DARK`, and time-based `SCHEDULE` (`isNightScheduleActive`), plus `CRISP_WHITE` / `WARM_PAPER` light surface options.

### Built-In Accent Palettes (`AccentPalette`)

| Palette | Default | Light Primary | Dark Primary | Light Secondary | Dark Secondary |
| :--- | :-: | :---: | :---: | :---: | :---: |
| **Honey** | ⭐ Default | `#8A6300` | `#F1CA62` | `#685F52` | `#C4B7A4` |
| **Mono** | — | `#111827` | `#F8FAFC` | `#475569` | `#CBD5E1` |
| **Teal** | — | `#0F766E` | `#2DD4BF` | `#4338CA` | `#818CF8` |
| **Indigo** | — | `#4338CA` | `#818CF8` | `#0369A1` | `#38BDF8` |
| **Amber** | — | `#B45309` | `#FBBF24` | `#0F766E` | `#2DD4BF` |
| **Rose** | — | `#BE123C` | `#FB7185` | `#6D28D9` | `#A78BFA` |

---

## 🏗️ Architecture

Safai follows **Clean Architecture + MVVM** with a **manual constructor-injected service locator** (`AppContainer` / `DefaultAppContainer` in `di/AppContainer.kt`) exposed via `LocalAppContainer` and `viewModelFactory { ... }`.

```text
┌───────────────────────────────────────────────────────────────────────────────────┐
│                                   ENTRY POINTS                                    │
│  SafaiApp (Application)  •  MainActivity / ShareToVaultAlias  •  5 Glance Widgets │
│  ScanService (FGS)       •  SafaiQuickCleanTileService (QS)   •  6+1 WorkManager  │
└─────────────────────────────────────────┬─────────────────────────────────────────┘
                                          ▼
┌───────────────────────────────────────────────────────────────────────────────────┐
│                             UI LAYER (ui/* & widget/*)                            │
│  AdaptiveScaffold → SafaiNavHost (22 routes) → Feature Screens + Liquid Glass UI  │
│  ViewModels expose StateFlow<UiState>, StateFlow<UiError?>, PagingData flows      │
└─────────────────────────────────────────┬─────────────────────────────────────────┘
                                          ▼
┌───────────────────────────────────────────────────────────────────────────────────┐
│                           DOMAIN LAYER (domain/usecase/*)                         │
│  ScanUseCase • SmartCleanUseCase • SafeCleanupUseCase • TrashUseCase              │
│  RecommendKeeperUseCase • ComputeHealthScoreUseCase • ComputeStorageDiffUseCase   │
└─────────────────────────────────────────┬─────────────────────────────────────────┘
                                          ▼
┌───────────────────────────────────────────────────────────────────────────────────┐
│                            DATA & CORE LAYER (data/* & core/*)                    │
│  AppDatabase (Room v9, 14 Entities, 13 DAOs) • SettingsRepository (DataStore)     │
│  FileScanner • MediaStoreScanner • Hasher • PerceptualHash • AudioFingerprint     │
│  RecycleBinManager • FileOps • VaultCryptoManager • MediaCompressor • ML Kit OCR  │
│  ExifPrivacyStripper • SecureShredder • GeminiAdvisorService (opt-in only)        │
└───────────────────────────────────────────────────────────────────────────────────┘
```

### Repository Layout

```text
.
├── README.md                                  # This documentation
├── agent.md                                   # Deep engineering & architecture reference
├── docs/screenshots/                          # 21 real Compose/widget screenshots + app_icon.png
├── app/
│   ├── build.gradle.kts                       # SDK 26–36, Compose, KSP Room, R8 release config
│   ├── proguard-rules.pro                     # Targeted R8/ProGuard keep rules
│   ├── schemas/com.example.data.db.AppDatabase/ # Exported Room schema JSON snapshots
│   └── src/
│       ├── debug/java/com/example/core/       # Debug App Check provider isolation
│       ├── release/java/com/example/core/     # Release no-op debug installer
│       ├── main/
│       │   ├── AndroidManifest.xml            # Permissions, services, widgets, ShareToVaultAlias
│       │   ├── java/com/example/              # 241 Kotlin source files
│       │   │   ├── core/                      # Formatters, Diagnostics, ProtectedPathMatcher, SAF
│       │   │   ├── data/                      # 17 modules (ai, db, scan, trash, vault, rules, ...)
│       │   │   ├── di/                        # Manual AppContainer service locator
│       │   │   ├── domain/                    # Models & 7 multi-repository use cases
│       │   │   ├── service/                   # ScanService, QS tile, 6 WorkManager workers
│       │   │   ├── ui/                        # 22 packages (screens, glass chrome, theme)
│       │   │   ├── util/                      # Offline DSP AudioSynthesizer & prompt parser
│       │   │   └── widget/                    # 5 Jetpack Glance home widgets + refresh worker
│       │   └── res/                           # Adaptive icons, 13 img_*.jpg, TTF fonts, EN/HI/ES (1,748 keys)
│       └── test/java/com/example/             # 74+ JUnit + Robolectric + Compose UI test suites
└── gradle/libs.versions.toml                  # Centralized Gradle Version Catalog
```

---

## 🧭 Navigation Routes (22 Destinations)

Defined in `app/src/main/java/com/example/ui/nav/Routes.kt`:

| Route Path | Screen / Destination | Access | Purpose |
| :--- | :--- | :--- | :--- |
| `onboarding` | `OnboardingScreen` | First launch | 4-page walkthrough & tiered permissions |
| `home` | `HomeScreen` | Top-level tab | Hero scan card, Smart Clean, Health Score, Quick Tools |
| `clean` | `CleanHubScreen` | Top-level tab | Smart Clean & specialized triage hub |
| `storage` | `StorageScreen` | Top-level tab | Donut breakdown, Treemap, Forecast, File Explorer |
| `tools` | `ToolsHubScreen` | Top-level tab | Privacy, media, automation & utilities hub |
| `duplicates` | `DuplicatesScreen` | Sub-route | Multi-modal duplicate finder & batch actions |
| `compare/{groupId}` | `CompareScreen` | Sub-route | Side-by-side image curtain / A-B audio compare |
| `junk` | `JunkScreen` | Sub-route | Junk categories, orphans & large files |
| `photo_audit` | `PhotoAuditScreen` | Sub-route | Blurry/dark shots, bursts & ML Kit receipt OCR |
| `social_cleaner` | `SocialCleanerScreen` | Sub-route | WhatsApp, Telegram & social clutter |
| `quick_folders` | `QuickFolderCleanerScreen` | Sub-route | Age-based Downloads/Screenshots/Recordings cleaner |
| `apk_inspector` | `ApkInspectorScreen` | Sub-route | APK version vs. installed app inspector |
| `corrupt_media` | `CorruptMediaScreen` | Sub-route | Broken/unreadable media file scanner |
| `folder_organizer` | `SafeFolderOrganizerScreen` | Sub-route | Safe folder sorting & organization |
| `compressor` | `MediaCompressorScreen` | Sub-route | Image optimizer & Media3 video transcoder |
| `exif_cleaner` | `ExifPrivacyCleanerScreen` | Sub-route | Batch EXIF GPS & camera metadata scrubber |
| `private_vault` | `PrivateVaultScreen` | Sub-route | AES-256-GCM encrypted safe & viewer |
| `recycle_bin` | `RecycleBinScreen` | Sub-route | Recoverable local Trash & secure shredder |
| `cleanup_history` | `CleanupHistoryScreen` | Sub-route | Idempotent cleanup log & undo rollback |
| `smart_rules` | `SmartCleanRulesScreen` | Sub-route | Automated rules, dry-run preview & digests |
| `ai_music_studio` | `AiMusicStudioScreen` | Sub-route | Offline PCM DSP ringtone & loop synthesizer |
| `settings` | `SettingsScreen` | Sub-route | Scanning, goals, theme, Privacy Center & diagnostics |

---

## 🗄️ Database Schema (Room v9)

`AppDatabase` (`app/src/main/java/com/example/data/db/AppDatabase.kt`) manages **14 entities** and **13 DAOs** with full explicit migrations (`MIGRATION_1_2` through `MIGRATION_8_9`) and exported JSON schema snapshots in `app/schemas/`:

| Entity Table | Purpose |
| :--- | :--- |
| `scanned_files` | Indexed file metadata, SHA-256 hashes, perceptual/video/doc SimHash, burst keys |
| `duplicate_groups` | Clustered duplicate groups with match type, similarity score, and reclaimable bytes |
| `duplicate_members` | Files belonging to each group with keeper recommendation flags |
| `exclusions` | User-marked "Not Duplicates" pairs and ignored paths |
| `recycle_bin` | Staged Trash items with original paths, timestamps, and restore metadata |
| `scan_sessions` | Scan history, reclaimed/moved-to-Trash accounting, health scores & free-space snapshots |
| `image_quality` | Cached photo sharpness and brightness analysis scores |
| `vault_items` | Metadata pointers for AES-256-GCM encrypted Private Vault payloads |
| `scan_folder_snapshots` | Historical folder-level byte/count snapshots powering growth diffs |
| `cleanup_history` | Idempotent (`operationKey` unique index) audit log with rollback Trash IDs |
| `screenshot_ocr_index` | Cached offline ML Kit OCR text & receipt/document tags |
| `folder_sync_stamps` | Folder mtime & count stamps for incremental delta scanning |
| `scan_checkpoints` | Single-row checkpoint allowing interrupted scans to resume |
| `smart_rules` | User-authored automation rules with weekly auto-clean opt-in & last match stats |

Preferences live separately in **Jetpack DataStore** (`safai_settings.preferences_pb`) via `SettingsRepository`.

---

## 🔒 Security, Privacy & Permissions

- **Zero Cloud Storage:** `android:allowBackup="false"` with explicit `backup_rules.xml` & `data_extraction_rules.xml`. Private Vault keys and encrypted payloads never leave the device unless the user exports a passphrase-protected `.safai-vault` backup.
- **Vault Hardening:** `AndroidKeyStore` AES-256-GCM chunked encryption, PBKDF2-HMAC-SHA256 PIN hashing with Decoy PIN support, `FLAG_SECURE`, canonical child-path validation (`canonicalChildInside`), bounded 24 MB decrypt buffers, zeroed raw byte arrays, and temporary preview wiping on background/lock/low-memory.
- **Deletion Safety:** `ProtectedPathMatcher` blocks sensitive system/user directories; `SafeCleanupUseCase` blocks deleting every copy in a duplicate group (`SKIPPED_GROUP_GUARD`); `ScopedDeleteCoordinator` stages before requesting Android 10+ `MediaStore.createDeleteRequest` / `RecoverableSecurityException` approval.

| Permission | Scope | Purpose |
| :--- | :--- | :--- |
| `READ_MEDIA_IMAGES` / `VIDEO` / `AUDIO` / `VISUAL_USER_SELECTED` | Runtime (API 33+) | Primary `MediaStore` scanning & duplicate detection |
| `READ_EXTERNAL_STORAGE` / `WRITE_EXTERNAL_STORAGE` | Legacy (≤32 / ≤29) | Backwards compatibility for Android 8–12 |
| `MANAGE_EXTERNAL_STORAGE` | Optional user grant | Full-filesystem junk, orphan folder, APK & non-media scanning |
| `PACKAGE_USAGE_STATS` | Optional user grant | Per-app data/cache footprint via `StorageStatsManager` |
| `WRITE_SETTINGS` | Optional user grant | Direct Set as Ringtone / Notification from Sound Studio |
| `POST_NOTIFICATIONS` / `FOREGROUND_SERVICE_DATA_SYNC` | Runtime / Normal | Progress notifications during long scans & digests |
| `USE_BIOMETRIC` / `VIBRATE` | Normal | Fingerprint/device-credential Vault unlock & haptics |
| `INTERNET` / `ACCESS_NETWORK_STATE` | Normal | Used **only** for strictly opt-in `GeminiAdvisorService` + App Check |

---

## ⚙️ Background Workers, Widgets & System Integrations

- **Foreground Service:** `ScanService` (`foregroundServiceType="dataSync"`) with throttled notification progress and cancel action.
- **WorkManager Jobs:**
  - `TrashPurgeWorker` (daily) — auto-purges expired Recycle Bin items (`trashRetentionDays = 30`).
  - `CleanupReminderWorker` (daily) — gentle cleanup & Vault backup reminders.
  - `WidgetRefreshWorker` (every 30 min) — updates all Glance widgets.
  - `StorageAlertWorker` (every 12 h) — alerts on low free storage thresholds.
  - `AutoScanWorker` (every 7 days, charging + idle) — keeps scan index fresh.
  - `AutoCleanWorker` (every 7 days, charging + idle) — sends dry-run rule approval digests by default (`autoCleanRequireRuleApproval = true`); approves only safe `RECYCLE_BIN` rules via non-exported `RuleApprovalReceiver` → `SafeRuleApprovalWorker`.
- **Glance Home Widgets (5):** `SafaiGlanceWidget`, `StorageWidget`, `QuickActionsWidget`, `CleanedWidget`, and 2×2 `HealthGaugeWidget` (day/night adaptive + accent-matched).
- **Quick Settings Tile:** `SafaiQuickCleanTileService` launches Smart Clean directly from the notification shade.
- **Launcher Shortcuts:** 4 static (`smart_clean`, `scan`, `quick_folders`, `private_vault`) + dynamic contextual shortcuts via `DynamicShortcutsManager`.
- **Share Target:** `ShareToVaultAlias` accepts `image/*`, `video/*`, `audio/*`, `application/pdf`, and `text/*` straight into the Private Vault.

---

## 🌐 Localization

All user-facing UI strings are localized with **100% key and format-specifier parity (1,748 keys)** across **3 language packs** in `app/src/main/res/`:
- **English** (`values/strings.xml`) — default (1,748 keys)
- **Hindi** (`values-hi/strings.xml`) — complete (1,748 keys)
- **Spanish** (`values-es/strings.xml`) — complete (1,748 keys)

Parity is automatically verified by `Wave22CoreUpgradesTest.stringsXml_enHiEs_haveFullKeyAndFormatParity`.

---

## 🧰 Tech Stack

| Category | Library / Technology | Version |
| :--- | :--- | :--- |
| **Language & JVM** | Kotlin / Java Target | `2.2.10` / `Java 17` |
| **Build & Tooling** | Gradle / AGP / KSP / Google Services | `9.3.1` / `9.1.1` / `2.3.6` / `4.5.0` |
| **UI & Navigation** | Compose BOM / Material 3 WSC / Navigation Compose | `2024.09.00` / `1.3.1` / `2.8.9` |
| **Architecture & Async** | Lifecycle / Coroutines / Flow | `2.8.7` / `1.10.2` |
| **Database & Paging** | Room (runtime, ktx, paging) / Paging 3 | `2.7.0` / `3.3.6` |
| **Settings & Jobs** | DataStore Preferences / WorkManager | `1.1.7` / `2.10.0` |
| **Media & Images** | Media3 (ExoPlayer, Transformer, Effect) / Coil + Coil Video | `1.5.1` / `2.7.0` |
| **On-Device ML & EXIF** | ML Kit Text Recognition / AndroidX ExifInterface | `16.0.1` / `1.4.0` |
| **Security & Widgets** | AndroidX Biometric / Jetpack Glance | `1.1.0` / `1.1.1` |
| **Opt-In Cloud AI** | Firebase BOM (`firebase-ai`, App Check reCAPTCHA / debug) | `34.15.0` |
| **Testing** | JUnit 4 / Robolectric / Compose UI Test / Coroutines Test | `4.13.2` / `4.16.1` / BOM / `1.10.2` |

---

## 🛠️ Build, Run & Test

### Prerequisites
- JDK 17+
- Android SDK Platform 36 (`compileSdk = 36.1`, `minSdk = 26`, `targetSdk = 36`)
- Do **not** commit API keys or create a manual `local.properties` when running in cloud build environments.

### Common Gradle Commands

```bash
# Compile debug APK
./gradlew :app:assembleDebug

# Run all local JVM / Robolectric / Compose UI test suites
./gradlew :app:testDebugUnitTest

# Build R8-minified release APK/AAB (requires keystore env vars)
KEYSTORE_PATH=/path/to/my-upload-key.jks \
STORE_PASSWORD=*** \
KEY_PASSWORD=*** \
./gradlew :app:bundleRelease
```

### Release Notes & Hardening
- Release builds enable `isMinifyEnabled = true` and `isShrinkResources = true` with targeted keep rules in `app/proguard-rules.pro`.
- `DebugAppCheckProviderFactory` is source-set-isolated under `app/src/debug/` and replaced with a no-op stub under `app/src/release/`.
- All `docs/screenshots/*.png` assets were captured natively from Safai's Jetpack Compose screens via Robolectric `@GraphicsMode(NATIVE)`.

---

## ℹ️ Known Limitations

- **Scoped Storage (Android 11+):** Without optional All Files Access (`MANAGE_EXTERNAL_STORAGE`), non-media files outside `MediaStore` or granted SAF trees (and restricted `Android/data` / `Android/obb`) cannot be scanned.
- **Glance Widgets Theme:** Launcher widgets follow system light/dark mode paired with Safai's chosen `AccentPalette`, rather than the in-app schedule override.
- **Solid-State Shredding:** Multi-pass overwriting in `SecureShredder` reduces recovery risk but cannot defeat hardware wear-leveling on modern UFS/SSD flash storage.
- **Private Vault Key Recovery:** Encryption keys are bound to `AndroidKeyStore`. Uninstalling Safai without exporting a passphrase-protected `.safai-vault` backup permanently erases Vault items by design.
- **Legacy Route Name:** `ai_music_studio` hosts the **Ringtone & Sound Studio**, which runs 100% deterministic offline PCM DSP synthesis with zero cloud/AI calls.

---

<div align="center">
  <sub>Built with ❤️ using Kotlin, Jetpack Compose, Material 3 &amp; Honey Liquid Glass. • See <a href="agent.md"><code>agent.md</code></a> for internal engineering documentation.</sub>
</div>
