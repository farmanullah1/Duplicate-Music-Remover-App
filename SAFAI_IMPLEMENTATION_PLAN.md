# Safai — Master Implementation Plan (Phases 0–7 Complete)

**Status:** Phases 0 through 7 completed and verified (`55` suites / `182` tests passing, `0` lint errors, Release Kotlin/DEX verified). See `SAFAI_IMPLEMENTATION_PROGRESS.md` and `SAFAI_TEST_REPORT.md` for full verification details.

---

## Confirmed Product Decisions
1. **Ringtone & Sound Studio:** Keep and reposition `AiMusicStudioScreen` as **Ringtone & Sound Studio** (preserving route `ai_music_studio`), make its prompt field deterministically drive `AudioSynthesizer` parameters (tempo, genre/chord voicing, scale, harmonic brightness, rhythm texture), and wire real pointer tap/drag seeking onto `InteractiveSynthWaveform`.
2. **Primary Navigation (`[Home, Clean, Storage, Tools]`):** Reorganize primary navigation to **Home**, **Clean**, **Storage**, and **Tools**, moving **Settings** and **Global Search** into persistent top-bar actions (and Quick Actions sheet) while preserving all 17+ routes, deep links, widgets, shortcuts, and Quick Settings tile.
3. **App Identity & Versioning:** Preserve `applicationId = "com.aistudio.duplicatemusic.remover"` for seamless user upgrades, update `rootProject.name` in `settings.gradle.kts` to `"Safai"`, and source all UI version strings dynamically from `BuildConfig.VERSION_NAME` / `BuildConfig.VERSION_CODE`.
4. **Offline-First + Optional Consent-Gated Cloud AI:** Core scanning, cleaning, Vault, compression, OCR, and Sound Studio run 100% offline without `google-services.json` or internet. Cloud AI features require explicit user opt-in and point-of-use disclosure.

---

## Phase Breakdown

### Phase 0 — Baseline & Repository Audit
- Verify environment (`gradle --version`, Git state, `google-services.json` presence, SDK/dependency versions).
- Map all routes, entities, DAOs, ViewModels, cleaners, workers, widgets, and tests.
- Run baseline `:app:compileDebugKotlin` and `:app:testDebugUnitTest`.
- Publish `SAFAI_KNOWN_ISSUES.md`, `SAFAI_IMPLEMENTATION_PLAN.md`, and `SAFAI_IMPLEMENTATION_PROGRESS.md`.

### Phase 1 — Critical Reliability & Data Safety
1. **Shared Cleanup Execution Pipeline (`SafeCleanupUseCase`):**
   - Pre-validate file existence, current length, `lastModified`, protected paths, duplicate-group keeper invariants.
   - Distinguish `CleanupAction`: `MOVE_TO_TRASH`, `DELETE_TEMPORARY_NON_RECOVERABLE`, `DELETE_PERMANENT`, `SAFE_ARCHIVE`, `SAFE_COMPRESS`.
   - Produce distinct byte accounting: `movedToTrashBytes`, `permanentlyDeletedBytes`, `compressedSavingsBytes`, `actualAvailableSpaceDeltaBytes`, per-item `CleanupItemOutcome`, and deterministic `operationKey` idempotency.
   - Never silently fall back from failed Recycle Bin move to permanent deletion; never double-count Trash moves as freed disk space or weekly goal progress.
2. **Route All Cleaners Through Unified Pipeline + Reconciled History & Goals:**
   - Update `JunkViewModel` (`cleanSingleCategory`, `cleanSelectedJunk`, `trashLargeFilesWithIds`), `DuplicatesViewModel`, `SocialCleanerViewModel`, `QuickFolderCleanerViewModel`, `ApkInspectorViewModel`, `PhotoAuditViewModel`, `MediaCompressor` + `MediaCompressorViewModel`, `ExifPrivacyStripper`, `FolderZipArchiver`, `SecureShredder`, `SmartCleanUseCase`, `SmartRulesRepository`, and `RecycleBinViewModel`.
   - Handle `RecycleBinManager.restore()` destination conflicts safely with explicit `RestoreConflictPolicy` & byte verification.
3. **Room Database Integrity & Migrations (`v8 -> v9` + Legacy `v1..v8` Repair):**
   - Add `MIGRATION_1_2`, `MIGRATION_2_3` (covering legacy tables), `MIGRATION_8_9` (adds `movedToTrashBytes`, `actionType`, `operationKey` to `cleanup_history`, and `movedToTrashBytes` to `scan_sessions`), export `9.json`, and register all migrations in `DefaultAppContainer`.
   - Write automated Robolectric Room migration + DAO integrity tests covering fresh v9 and upgrades from legacy schemas (`5->9`, `6->9`, `8->9`, legacy `1->9`).
4. **Notification Deep-Link Fix:**
   - Standardize `MainActivity.EXTRA_ROUTE = "route"` with `"launch_route"` legacy fallback; fix `StorageAlertWorker` bloat alert (`"storage"`) and low-space alert (`"smart_clean"`).
   - Add cold-start & warm-start (`onNewIntent`) Robolectric tests.
5. **Ringtone & Sound Studio & Waveform Seek Fix:**
   - Add `PromptSynthInterpreter` parsing prompt mood/tempo/style/key/texture cues into `AudioSynthesizer` synthesis parameters with live UI indicator.
   - Wire `pointerInput` tap & horizontal drag scrubbing + Seek accessibility semantics onto `InteractiveSynthWaveform`.
   - Rename user-facing copy to **Ringtone & Sound Studio**; add unit & Compose UI tests.
6. **Branding & BuildConfig Version Metadata:**
   - Rename `rootProject.name = "Safai"` in `settings.gradle.kts`.
   - Replace hardcoded `"Safai v4.0"` in `SettingsScreen.kt` with `BuildConfig.VERSION_NAME` (+ build code).

### Phase 2 — Security, Privacy & Android Storage Access
1. **Private Vault Security Hardening:**
   - Enforce `WindowManager.LayoutParams.FLAG_SECURE` while `PrivateVaultScreen` or Vault PIN prompt is displayed.
   - Add configurable inactivity & lifecycle (`ON_STOP`) auto-lock + deterministic temp-preview cleanup.
   - Validate & sanitize `.sfvault` backup archive entry `displayName`/`originalPath` against path traversal and enforce PIN re-auth before sensitive Vault settings changes.
   - Surface live security checklist & clear non-recoverable key/PIN + decoy notices.
2. **Privacy Center & Cloud AI Consent Gating:**
   - Add `cloudAiEnabled` / `cloudAiDisclosureAccepted` settings + point-of-use consent dialog before `GeminiAdvisorService` calls (`analyzeStorageClutter`, `pickBestBurstKeeper`, `suggestAudioTagsBatch`).
   - Build Settings **Privacy Center** showing live permissions, on-device vs cloud AI processing breakdown, local-only mode toggle, diagnostics export/clear, and OCR index clear.
   - Audit `DiagnosticsLogger` & backup serialization (`backup_rules.xml`, `data_extraction_rules.xml`) so secrets/PINs/Vault keys are never backed up or logged.
3. **Scoped Storage, SAF & Honest Folder Status:**
   - Model `FolderAccessStatus` (`SCANNED`, `EXCLUDED`, `PERMISSION_DENIED`, `RESTRICTED_BY_ANDROID`, `UNSUPPORTED`, `SAF_GRANTED`) in `FileScanner` / `OrphanedFolderInspector` / `StorageScreen` so `Android/data` and `Android/obb` never masquerade as empty.
   - Add persisted `ACTION_OPEN_DOCUMENT_TREE` SAF folder grant helpers + accurate best-effort wipe messaging in `SecureShredder` UI.

### Phase 3 — Architecture Modularization & Performance
1. **Dedicated ViewModels:** Extract state/IO out of `CleanupHistoryScreen`, `SmartCleanRulesScreen`, and `AiMusicStudioScreen` (`SoundStudioViewModel`).
2. **Decompose 8 Monolithic Screens:** Split `HomeScreen`, `SettingsScreen`, `DuplicatesScreen`, `PhotoAuditScreen`, `PrivateVaultScreen`, `JunkScreen`, `CompareScreen`, `StorageScreen` into cohesive, testable section/card/dialog modules under `ui/<feature>/`.
3. **Performance & Dependency Hygiene:** Audit scanner/hasher concurrency & Coil thumbnail sizing, check unused catalog entries in `gradle/libs.versions.toml` cleanly, review `proguard-rules.pro` and test `:app:assembleRelease`.

### Phase 4 — Apple Glass Design System & Four-Tab Navigation Foundation
1. **Consolidated Apple Glass Token System (`ui/theme/`):** Support Light (`Crisp White` / `Warm Paper`), Dark, AMOLED Black, 5 accent palettes, Dynamic Color, High Contrast, and tabular `JetBrains Mono` typography tokens.
2. **Unified Reusable `Glass*` Component Library (`ui/components/`):** `GlassSurface`, `GlassCard`, `GlassButton`, `GlassIconButton`, `GlassTopBar`, `GlassNavigationBar`, `GlassNavigationRail`, `GlassBottomSheet`, `GlassDialog`, `GlassSearchBar`, `GlassSegmentedControl`, `GlassProgressIndicator`, `GlassChip`, `GlassSelectionBar`, `GlassEmptyState`, `GlassErrorState`, `GlassSkeleton`, `GlassPermissionCard`, `GlassStatCard` with API 31+ `RenderEffect` blur on chrome & translucent solid fallback for battery saver / Reduce Motion / scrolling lists.
3. **Four-Tab Navigation Architecture:** Migrate bottom bar / adaptive rail / drawer to **`Home`**, **`Clean`** (`CleanHubScreen`), **`Storage`**, and **`Tools`** (`ToolsHubScreen`) with persistent top-bar **Settings** and **Global Search**, keeping all 17+ routes, back-stack handling, widgets, notifications, and QS tile intact.

*(Subsequent phases—**Phase 5** Screen-by-Screen Glass Redesign, **Phase 6** P1/P2 Feature Expansions, **Phase 7** Final Release QA—follow directly after Phase 4 exits cleanly.)*
