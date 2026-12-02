# SAFai — Complete Engineering, Safety, Feature Expansion & iOS-Inspired Glass UI Implementation Prompt

> **Use this document as the master implementation prompt for Safai.** It is written for an AI coding agent working directly inside the existing Android repository (for example, Google AI Studio's coding environment, Antigravity, or another repository-aware coding agent).
>
> **Primary goal:** Turn the current Safai project into a reliable, privacy-first, production-quality Android storage-management application with a polished iOS-inspired Apple glass visual identity, while preserving every existing working feature.

---

# MASTER PROMPT — READ BEFORE MODIFYING THE REPOSITORY

## 1. Your role

Act as a senior Android engineer, Kotlin/Jetpack Compose specialist, software architect, application-security engineer, QA engineer, and product/UI designer.

You are responsible for auditing, fixing, refactoring, redesigning, testing, and improving the existing **Safai** Android application. Work with the actual repository and its existing implementation. Do not treat this as a greenfield project.

Your work must be evidence-based:

- Inspect the actual source files before changing them.
- Confirm that every documented issue still exists before attempting to fix it.
- Treat the existing `agent.md` / architecture guide as useful repository documentation, not as a substitute for inspecting current code.
- If the guide and current source disagree, trust the current source, document the discrepancy, and update the project documentation where appropriate.
- Distinguish a confirmed defect from a proposed feature or an unverified concern.
- Do not invent existing classes, methods, dependencies, APIs, tests, or functionality.
- Do not claim a feature works until its implementation and relevant tests demonstrate that it works.

## 2. Product identity and goals

- Application name: **Safai**.
- Product category: Android storage hygiene, storage analysis, duplicate detection, safe cleanup, media utilities, privacy and private file storage.
- Core promise: Help users understand and safely manage storage without misleading claims, unnecessary permissions, forced accounts, or mandatory cloud services.
- Product direction: Premium, minimal, trustworthy, privacy-first, offline-first, visually refined, and easy to use.
- Visual direction: An **iOS 27-style Apple-inspired glass aesthetic** with translucent/frosted surfaces, restrained reflections, layered depth, smooth motion, refined typography, and intuitive interactions. This is a visual direction, not permission to compromise Android conventions or accessibility.
- Core functionality must remain useful without an internet connection. Cloud AI must remain optional and must never be required for core scanning, file inspection, cleanup, duplicate detection, compression, Recycle Bin, or Vault operation.

## 3. Non-negotiable rules

1. **Preserve existing functionality.** Do not remove, disable, simplify away, or replace a working feature just to make implementation easier.
2. **No destructive shortcuts.** Never use broad deletion, destructive database migration, mass file replacement, or unsafe path operations as a quick fix.
3. **No fake UI.** Every visible button, menu, icon action, tab, toggle, slider, search field, progress indicator, and setting must have a real, testable behavior. Remove no-op interactions or implement them properly.
4. **No dummy data in production.** Do not add fake scan results, fictional storage totals, artificial cleanup savings, placeholder activity history, sample contacts, or hard-coded device information. Tests may use fixtures, but fixtures must be isolated from production behavior.
5. **No misleading claims.** Never claim that Safai can clean private data/cache belonging to other applications when Android does not grant that capability. Never claim guaranteed secure erasure on flash storage. Never display estimated bytes as actual reclaimed space.
6. **No mandatory account or backend.** Do not add authentication, cloud storage, remote file upload, analytics, tracking, or a required server unless the product owner explicitly requests it.
7. **No silent cloud transmission.** Before any feature sends a file, image, extracted text, metadata, or other potentially personal information to a cloud AI service, explain exactly what is sent and obtain explicit user consent for that action.
8. **No breaking package identity.** Do not change the existing `applicationId` without an explicit product decision and a migration/upgrade strategy. Updating the Gradle root project display name is different from changing the application ID.
9. **Protect user data during database changes.** Inspect exported Room schemas and implement verified migrations. Do not use `fallbackToDestructiveMigration()` as a shortcut for production.
10. **Work in phases.** Finish and validate one coherent phase before moving to the next. Do not attempt a risky, repository-wide rewrite in one pass.
11. **Do not overwrite user work.** Inspect `git status`, preserve unrelated modifications, and make changes narrowly. Do not reset, clean, or discard existing work.
12. **Do not leave half-finished work.** If a phase cannot be completed, explain the exact blocker, files changed, remaining work, and tests not run.
13. **Use the repository's actual versions and APIs.** Do not upgrade Gradle, Kotlin, Compose, Android SDK, or libraries merely for novelty. Verify compatibility before changing dependencies.
14. **No unnecessary dependencies.** Prefer existing libraries and platform APIs. Add a dependency only when it provides a clear, justified capability.
15. **Keep the app responsive.** File I/O, hashing, thumbnail processing, OCR, transcoding, and database-heavy work must not block the main thread.

---

# PART A — REPOSITORY DISCOVERY AND BASELINE AUDIT

## 4. Inspect the project before editing

First inspect the whole project structure and identify the actual implementation of:

- `SafaiApp.kt` and `MainActivity.kt`.
- `AndroidManifest.xml`, exported components, activities, services, receivers, shortcuts, and permissions.
- `app/build.gradle.kts`, root `build.gradle.kts`, `settings.gradle.kts`, `gradle.properties`, and `gradle/libs.versions.toml`.
- `di/AppContainer.kt` and the dependency construction flow.
- `ui/nav/Routes.kt`, `SafaiNavHost.kt`, and `AdaptiveScaffold.kt`.
- `ui/theme/Color.kt`, `Theme.kt`, `Type.kt`, `Shape.kt`, and `Motion.kt`.
- All existing screens and their ViewModels.
- Domain use cases, repositories, scanners, file-operation utilities, and background workers.
- Room database entities, DAOs, database version, migrations, and exported schemas.
- DataStore preferences and JSON import/export.
- Vault cryptography, PIN management, biometric authentication, and backup archive handling.
- Diagnostics and crash handling.
- Existing test sources and fixtures.

Inspect at least the current implementations associated with these documented problem areas:

- `ui/junk/JunkViewModel.kt`.
- `data/trash/RecycleBinManager.kt`.
- `domain/usecase/TrashUseCase.kt`.
- `data/repository/CleanupHistoryRepository.kt`.
- `service/StorageAlertWorker.kt`.
- `MainActivity.kt` intent/deep-link handling.
- `ui/screens/AiMusicStudioScreen.kt`.
- `util/AudioSynthesizer.kt`.
- `data/db/AppDatabase.kt` and schema JSON files.
- `ui/settings/SettingsScreen.kt` and version display logic.
- `data/scan/FileScanner.kt` and `OrphanedFolderInspector.kt`.
- `data/vault/VaultCryptoManager.kt`, `VaultPinCrypto.kt`, and `VaultRepository.kt`.
- The release build configuration and ProGuard/R8 rules.

## 5. Establish a reproducible baseline

Before modifying application code:

- Inspect `git status` and note pre-existing changes.
- Record the current branch and latest relevant commit if Git metadata is available.
- Verify the actual app name, namespace, `applicationId`, `versionCode`, and `versionName`.
- Verify the actual Android SDK, minimum SDK, Kotlin, AGP, Compose, Room, Media3, WorkManager, ML Kit, and Firebase versions.
- Confirm the real number of routes, screens, workers, widgets, Room entities, and test files.
- Run the available baseline compilation and test commands if the environment permits.
- Record any existing build failures before making changes. Do not attribute an existing failure to your modifications.
- Inspect the actual Gradle setup. If the repository does not have a Gradle Wrapper, do not invent wrapper files or claim wrapper commands work. Use the available Gradle installation or report the environment limitation.
- Check whether Firebase configuration is present. The app must still build and its core functionality must still work when optional Firebase AI configuration is absent.

Create or update a project-local implementation tracker, for example:

- `SAFAI_IMPLEMENTATION_PLAN.md`
- `SAFAI_IMPLEMENTATION_PROGRESS.md`
- `SAFAI_KNOWN_ISSUES.md`

Do not replace or delete the existing `agent.md`. Update it only after verifying actual changes.

## 6. Baseline audit output

Produce an audit table with:

- Issue or opportunity.
- Severity: Critical / High / Medium / Low.
- Status: Confirmed / Not reproduced / Needs investigation / Proposed.
- Relevant source file(s).
- Root cause, if confirmed.
- Risk to users or the application.
- Proposed implementation.
- Test required to prove the fix.

Then proceed with the highest-priority confirmed defects. Do not stop after producing an audit document; implement the work phase by phase.

---

# PART B — CURRENT APPLICATION AND FEATURES TO PRESERVE

## 7. Existing application architecture

The documented architecture is a native Android application using Kotlin, Jetpack Compose, Material 3, MVVM, domain use cases, repositories, Room, DataStore, WorkManager, foreground scanning service, and manual dependency injection. Verify these details in the repository before relying on them.

The project guide documents the following baseline versions/configuration; verify rather than blindly changing them:

- Kotlin `2.2.10`.
- Java target `17`.
- Android Gradle Plugin `9.1.1`.
- `compileSdk = 36`, `targetSdk = 36`, `minSdk = 26`.
- Jetpack Compose + Material 3.
- Navigation Compose `2.8.9`.
- Room `2.7.0`.
- Paging `3.3.6`.
- WorkManager `2.10.0`.
- Media3 `1.5.1`.
- Coil `2.7.0`.
- ML Kit Text Recognition `16.0.1`.
- AndroidX Biometric `1.1.0`.
- Jetpack Glance `1.1.1`.
- Firebase BOM `34.15.0` for optional AI-related integrations.

Keep the existing architecture coherent. Do not introduce Hilt, Retrofit, Firestore, authentication, or another architectural framework just because a catalog entry exists. Verify whether a dependency is actually used before removing it.

## 8. Existing capabilities that must not be lost

Preserve and improve the following documented capabilities. Confirm their actual implementation and status before modifying them.

### 8.1 Home dashboard, scanner and health overview

- Storage totals, used/free space, and reclaimable-space estimates.
- Storage/health indicator and explanations.
- Full scan and incremental/delta scan.
- Foreground scan service and progress notification.
- Pause/cancel/resume where currently supported.
- Scan checkpoints and interrupted-scan recovery.
- Smart Clean entry point with a dry-run preview.
- Weekly storage growth and forecast insights.
- Customizable/reorderable home shortcuts.
- Cleanup goals, milestones and safety tour.

### 8.2 Multi-modal duplicate detection

Preserve all existing duplicate detection modes that are implemented:

- Exact hash duplicates.
- Perceptually similar images.
- Audio tag/fingerprint-based similarity.
- Similar documents.
- Similar videos/keyframes.
- Fuzzy filename and other documented matching strategies.
- Duplicate grouping, confidence/score, exclusions and false-positive handling.
- Keeper recommendation presets: Balanced, Best Quality, Newest Keeper, Space Saver (verify actual enum names).
- Batch selection and safe removal.

### 8.3 Media comparison

- Side-by-side image comparison.
- Synchronized zoom or compare curtain where implemented.
- Video comparison with appropriate player lifecycle management.
- Audio waveform/spectrogram comparison where implemented.
- Metadata inspection and editing where supported.
- AI burst keeper recommendation only when the user explicitly enables and consents to cloud processing.

### 8.4 Junk cleaner, orphaned folders and large files

- Temporary/cache-like artifact scanning within Android's actual access limits.
- Empty file/folder detection.
- Old APK/installers, downloads and screenshots inspection.
- Large file listing with paging.
- Orphaned app-folder inspection.
- Protected folders, exclusions and ignore rules.
- Safe movement to Recycle Bin for eligible personal files.

### 8.5 Photo quality audit and privacy

- Blurry/dark/corrupt photo analysis.
- Burst grouping.
- Screenshot OCR and locally indexed text search where available.
- Receipt/document/screenshot classification where supported.
- EXIF inspection and metadata removal.
- Original-file protection and rollback when possible.

### 8.6 Storage analyzer and reports

- Internal storage overview.
- Category breakdown and interactive treemap.
- Folder drill-down.
- Storage growth comparison.
- Installed-app footprint inspection only to the extent Android permission and APIs allow it.
- ZIP archive tools where implemented.
- PDF and CSV report export.

### 8.7 Media compression

- Image compression.
- Audio compression/transcoding.
- Video compression/transcoding.
- Presets and quality controls.
- Before/after preview.
- Batch operation progress.
- Safe original preservation until output validation succeeds.

### 8.8 Social and quick-folder cleaners

- WhatsApp and Telegram media inspection where files are accessible.
- Received/sent/forwarded media groupings where supported by actual metadata/path logic.
- Voice notes and status/media inspection where accessible.
- Downloads, Screenshots, Bluetooth, Recordings and other supported quick folders.
- ZIP archival where supported.

### 8.9 Private Vault

- AES-GCM encrypted local files using Android Keystore-backed key management.
- Biometric and PIN authentication.
- Decoy PIN/disguise mode if implemented.
- Media/document import and preview.
- Share-sheet import.
- Encrypted `.sfvault` export/import if supported.
- Secure temporary preview handling.

### 8.10 Rules, Recycle Bin and history

- User-defined Smart Clean rules.
- Dry-run matching preview.
- Optional scheduled automation.
- 30-day Recycle Bin behavior where configured.
- Restore and restore-conflict handling.
- Cleanup timeline, goals, streaks and rollback where supported.

### 8.11 Background capabilities and settings

- WorkManager periodic tasks.
- Storage alerts and cleanup reminders.
- Home-screen widgets.
- Quick Settings tile.
- App shortcuts.
- Settings backup/export/import.
- Theme, accent, font, accessibility and motion preferences.
- Diagnostics and crash reporting stored locally unless the user exports them.

### 8.12 AI Music Studio

- Preserve the existing functionality unless the product owner chooses to remove it.
- Correct its labeling so it accurately describes what it does.
- If it remains a deterministic offline sound/ringtone generator, rename it to something such as **Ringtone & Sound Studio** and make the prompt field either meaningfully influence generation or remove the misleading prompt control.
- If prompt-based AI generation is introduced, keep it optional, transparently cloud-based, explicitly consented to, and separate from core offline utility functions.

---

# PART C — CRITICAL BUG FIXES AND DATA RELIABILITY

## 9. Fix junk cleanup deletion and recovery inconsistencies

The documented review reports a problem in `JunkViewModel`:

- `cleanSingleCategory()` directly deletes some files instead of routing eligible personal files through the Recycle Bin.
- `cleanSelectedJunk()` does not consistently record cleanup history or weekly goal progress.
- `cleanSingleCategory()` does not consistently update cleanup records, statistics, goals, or UI state.

First verify these details in the current implementation. Then:

1. Build or consolidate a single cleanup execution pathway used by all cleaner screens.
2. Keep UI screens responsible for displaying choices and collecting user intent, not implementing their own file-deletion logic.
3. Put operation orchestration in an appropriate domain use case/service.
4. Put actual filesystem/provider operations in the data/core layer.
5. Validate every file immediately before performing an operation. A scan result may be stale.
6. Re-check exclusions, protected paths, file identity, current existence, access permissions, and file type.
7. Route eligible user files to the Recycle Bin.
8. Handle temporary files separately and state clearly when they cannot be recovered.
9. Never silently fall back from a failed trash operation to permanent deletion.
10. Record per-item outcomes, including succeeded, failed, skipped, already missing, permission denied, and unsupported.
11. Make multi-file operations resumable/idempotent so retrying does not repeat completed operations or corrupt the result.
12. Refresh the UI, indexes, storage summary and history after completion.

### 9.1 One shared cleanup operation model

Design or adapt a common operation model. Names are examples; follow repository naming conventions:

- `CleanupRequest` — user-approved set of candidates and chosen action.
- `CleanupCandidate` — file/URI identity, category, size, source, and safety metadata.
- `CleanupAction` — move to Recycle Bin, compress safely, archive, or permanently delete where explicitly allowed.
- `CleanupItemResult` — per-item outcome and error reason.
- `CleanupSummary` — actual results and byte totals.
- `CleanupOperationRecord` — durable operation/audit record.

The shared workflow should be:

1. Resolve candidates.
2. Revalidate current file identity and access.
3. Apply protected-path and exclusion checks.
4. Produce a dry-run safety preview.
5. Require explicit approval.
6. Execute the chosen action.
7. Verify each result.
8. Update the index and related records.
9. Update the Recycle Bin when applicable.
10. Update history and user goals using correct byte semantics.
11. Present actual results and failures.

### 9.2 Byte accounting — important correctness requirement

Do not treat every file moved into the Recycle Bin as reclaimed storage. Moving a file to an app-private Recycle Bin on the same storage volume generally still consumes storage.

Keep separate values for:

- `estimatedReclaimableBytes` — predicted amount before operation.
- `movedToTrashBytes` — data moved to recoverable storage, not necessarily freed.
- `compressedSavingsBytes` — verified size difference between original and replacement where applicable.
- `permanentlyDeletedBytes` — bytes removed through completed permanent deletion, subject to filesystem measurement and limitations.
- `actualAvailableSpaceDeltaBytes` — measured available-space change where a reliable measurement can be taken.

Only count actual reclaimed bytes toward a "space freed" metric when the operation has genuinely increased available space. Explain any measurement limitations. Avoid double-counting compressed or trashed files.

### 9.3 Recovery and rollback

- Keep the original path and an unambiguous destination/backup identifier.
- Handle original path occupied by a different file.
- Offer rename, choose another destination, skip, or cancel when restoring conflicts occur.
- Do not overwrite a user's current file silently.
- Verify restored file size/identity where feasible.
- Show the real recovery deadline.
- Do not promise rollback for a permanent deletion or a destructive secure-shred attempt.
- Ensure rollback records are created only when the operation is genuinely reversible.

## 10. Fix cleanup history and weekly goals across the app

Audit every operation that changes files or storage, including:

- Junk cleanup.
- Duplicate cleanup.
- Social cleaner.
- Quick-folder cleaner.
- APK/download cleanup.
- Media compression.
- EXIF metadata replacement.
- Recycle Bin empty/purge.
- Smart Clean execution.
- Any archive or shred operation.

For every operation:

- Insert a consistent history entry.
- Record actual successful item count.
- Record verified byte deltas using the byte semantics above.
- Record source screen/tool and timestamp.
- Link to Recycle Bin item IDs only when recoverability exists.
- Update goals/streaks only from qualifying completed operations.
- Ensure one operation cannot be counted twice after retry or process recreation.
- Make timeline totals reconcile with individual records.

## 11. Fix notification deep-link routing

The documented issue is:

- `StorageAlertWorker.kt` sets an extra named `launch_route` for a storage alert.
- `MainActivity` reads an extra named `route`.

Verify the current code and then:

- Use one shared extra-name constant instead of repeated raw strings.
- Support legacy extra names temporarily if existing notifications/intents may still be delivered.
- Route storage bloat alerts to Storage.
- Verify all other notification routes.
- Preserve correct back-stack behavior.
- Add tests for cold start and warm start notification taps.

## 12. Fix waveform seek and AI Music Studio mismatch

- Inspect the waveform Composable and player/controller implementation.
- If a seek callback exists, wire pointer/tap/drag gestures to it.
- Convert gesture position to a clamped playback position.
- Handle zero duration, unavailable duration, paused playback, released player, and recomposition safely.
- Update waveform/playhead state from the actual playback position.
- Add accessibility semantics/actions for seeking.
- Do not show an editable "AI Prompt" field if it has no effect.
- Either implement real prompt interpretation using the actual offline synthesizer parameters or accurately rename and describe the feature.
- Do not claim Gemini generates audio if the actual generator is deterministic local PCM synthesis.

## 13. Fix Room migrations and integrity

- Inspect every exported schema version in `app/schemas/`.
- Verify current database version and registered migration chain.
- The guide reports missing migrations `1 -> 2` and `2 -> 3`; confirm whether this is still true.
- Implement migrations that preserve old user data and produce the exact expected current schema.
- Do not guess column defaults, indices, foreign keys or table layouts.
- Add migration tests from every supported starting version.
- Test a fresh install as well as an upgrade.
- Validate foreign keys, indices, Room schema export and DAO behavior.
- Never use destructive migration as a production fix for a missing migration.
- If a legacy schema truly cannot be migrated safely, create a carefully documented recovery/export path before any reset is considered.

## 14. Fix app branding and version metadata

- Make all user-facing app name references consistently display **Safai**.
- Replace hard-coded version display with generated build metadata such as `BuildConfig.VERSION_NAME` where available and correctly configured.
- Reconcile the UI version with Gradle `versionName`.
- Update the Gradle root project display name to Safai if still outdated.
- Keep `namespace` and `applicationId` decisions separate.
- Do not change `applicationId` without explicit migration/release planning.
- Review historical documents and archive obsolete documentation instead of deleting potentially useful history.
- Update launcher label, shortcuts, Quick Settings tile labels, widget labels and metadata consistently.

## 15. Android storage access and SAF compatibility

- Audit all direct `File` access and MediaStore/SAF operations.
- Respect Android scoped storage and manufacturer-specific limitations.
- Add an optional user-selected Storage Access Framework folder grant where appropriate.
- Persist URI permissions correctly and handle revoked permissions.
- Do not claim that MANAGE_EXTERNAL_STORAGE bypasses every Android restriction.
- Do not report inaccessible `Android/data`, `Android/obb`, SD card, or USB folders as empty.
- Show one of: scanned, excluded, permission denied, inaccessible, unsupported, or not yet scanned.
- Keep media-only mode functional and explain which tools are limited.
- When access is upgraded, prompt or initiate a clearly explained full rescan.
- Never try to bypass Android security restrictions or access another app's private sandbox.

## 16. Safer permanent deletion and secure-shred messaging

- Clearly separate recoverable trash from permanent deletion.
- Require an explicit review/confirmation for irreversible actions.
- Show file count, names/locations, total size, and whether recovery is available.
- Provide a second confirmation or press-and-hold interaction for especially destructive actions.
- Never run permanent deletion from unattended scheduled Smart Clean rules.
- Do not state that overwriting a file guarantees secure erasure from flash storage. Wear leveling, copy-on-write, snapshots and controller behavior can prevent a reliable guarantee.
- Describe secure-shred functionality accurately as best-effort where appropriate.
- Ensure the UI does not label a Recycle Bin move as "freed" storage.

---

# PART D — SECURITY, PRIVACY AND TRUST

## 17. Private Vault security review

Audit the full Vault threat model and implementation, not just its UI.

Review:

- Android Keystore key creation and invalidation behavior.
- AES-GCM nonce/IV uniqueness and authentication-tag verification.
- Chunked encryption format and header parsing.
- File truncation, corruption and partial-write handling.
- PBKDF2 parameters and versioning/upgrade strategy.
- PIN comparison and timing behavior where relevant.
- Biometric prompt flow and authentication validity.
- Decoy PIN behavior and whether it leaks the existence of the real Vault.
- Backup archive encryption and key derivation.
- Import validation and path traversal protection.
- Temporary decrypted preview lifecycle.
- Screen capture, recents thumbnails and notification privacy.
- Authentication state after backgrounding, process death and device reboot.

Implement where appropriate:

- A guided initial Vault setup.
- Clear PIN and recovery warnings.
- Biometric enrollment and re-enrollment.
- Authentication before changing sensitive configuration.
- Auto-lock after configurable inactivity or backgrounding.
- Sensitive-content protection from screenshots/recents previews.
- Reliable cleanup of temporary plaintext, including failure and process-death recovery where feasible.
- Encrypted backup verification before import.
- Clear export destination and backup password guidance.
- Live security status showing which protections are actually configured.

Do not imply that biometrics can recover a lost encryption key unless the implementation actually supports that recovery. Do not invent a PIN recovery mechanism that defeats the encryption design.

## 18. Privacy Center and offline-first behavior

Create a Privacy Center accessible from Settings. It should explain:

- Which data stays on the device.
- Which permissions are granted.
- Which features use local processing.
- Which optional features use cloud AI.
- What exact information is sent to a cloud service when a user enables a specific action.
- How to disable cloud AI.
- How to export/clear diagnostics.
- How to clear local indexes or application data.

Requirements:

- Core scanning and cleaning must not require internet.
- Do not silently upload files, thumbnails, OCR text, filenames, paths, metadata or Vault contents.
- Ask for consent at the point of use for cloud AI actions involving personal data.
- Minimize the data sent to AI.
- Prefer summary data rather than files where sufficient.
- Do not send OCR-extracted OTPs, ticket details, private messages or sensitive screenshot contents to AI by default.
- Avoid logging secrets, PINs, cryptographic keys, full file contents or sensitive personal text.
- Diagnostics must be local unless users intentionally export/share them.
- Never add tracking/analytics SDKs without explicit product approval.

## 19. App permissions and user understanding

- Request permissions only when a user first attempts a feature that needs them, unless a justified onboarding flow requires earlier explanation.
- Before a permission request, explain why it is needed and what feature becomes available.
- Make media-only access a useful path, not a dead end.
- Make full access optional where possible and clearly explain its scope.
- Explain Usage Access limitations for app storage inspection.
- Explain notification permission benefits without making it mandatory for foreground usage.
- Handle denied, partially granted, permanently denied, revoked and OEM-restricted states.
- Provide direct, safe Settings navigation where Android supports it.
- Never block the entire application because an optional permission is missing.

---

# PART E — COMPLETE iOS-INSPIRED APPLE GLASS DESIGN SYSTEM

## 20. Overall art direction

Redesign the application with a premium Apple-inspired glass aesthetic. Do not merely apply alpha to existing cards. Build one coherent system covering:

- App navigation.
- Screen backgrounds.
- Top bars and bottom navigation.
- Cards and dashboard modules.
- Buttons and icon buttons.
- Sheets, dialogs and popovers.
- Inputs, search and segmented controls.
- Progress indicators and charts.
- File rows, media grids and selection states.
- Loading, empty, error and success states.
- Motion, haptics and touch feedback.

The desired feeling is:

- Minimal and calm.
- Premium and refined.
- Light, translucent and layered.
- Easy to understand at a glance.
- Consistent across every screen.
- Fast and comfortable on real Android devices.

Do not overuse glass. The most important information must remain on stable, readable surfaces. Use glass for navigation, floating controls, panels, cards and contextual surfaces where it improves hierarchy.

## 21. Glass visual language

Use:

- Frosted translucent surfaces.
- Subtle background blur where performance permits.
- Thin highlights and translucent borders.
- Layered elevations and restrained shadows.
- Soft gradient accents only for selected high-value elements.
- Controlled reflections rather than strong glossy effects.
- Large, consistent corner radii.
- Carefully balanced spacing.
- A refined icon system.

Avoid:

- Excessive blur behind long blocks of text.
- Low-contrast gray text on glass.
- Too many saturated gradients.
- Constant glow effects.
- Excessive 3D decoration.
- Tiny controls.
- Random corner radii.
- Different card styles on each screen.
- Animations that delay important actions.

### 21.1 Performance fallback

- Use real blur only where supported and performant.
- Provide a translucent solid/tinted fallback for low-end devices, battery saver, reduced motion, and high load.
- Avoid applying expensive blur across large scrolling lists.
- Do not blur file thumbnails or every row individually.
- Preserve readable contrast regardless of the background content.

## 22. Theme system

Create consistent tokens for:

- Background.
- Glass surface at multiple elevations.
- Glass border/highlight.
- Primary and secondary text.
- Muted text.
- Accent.
- Semantic success, warning, danger and information colors.
- Focus and selection.
- Scrim and modal background.
- Shadows/elevation.
- Corner radii.
- Spacing.
- Motion duration and easing.

### Light Glass theme

- Soft white or very light neutral background.
- Translucent white panels.
- Fine cool-gray borders.
- Deep, readable text.
- Restrained blue/cyan/teal accent.
- Soft shadow separation.

### Dark Glass theme

- Deep charcoal or near-black background.
- Translucent dark panels.
- Subtle lighter borders.
- High-contrast readable text.
- Restrained blue/cyan/teal accent.
- Carefully controlled highlights.

### AMOLED Black

- Keep a true/near-black option for supported displays.
- Preserve readable glass-like surfaces using subtle tonal differences rather than relying on heavy blur.

### Theme preferences

Preserve existing choices where implemented:

- System.
- Light.
- Dark.
- Scheduled theme.
- AMOLED black.
- Accent palettes.
- Dynamic color where appropriate.
- High contrast.
- Font scale.
- Reduce motion.
- Haptics.

Ensure all custom Canvas drawings and charts use theme tokens rather than hard-coded colors.

## 23. Reusable Compose design components

Build or improve a reusable component library. Suggested names are examples; adapt to the existing package structure and avoid duplicate components:

- `GlassSurface` / `GlassCard`.
- `GlassButton`.
- `GlassIconButton`.
- `GlassTopBar`.
- `GlassNavigationBar`.
- `GlassNavigationRail`.
- `GlassBottomSheet`.
- `GlassDialog`.
- `GlassSearchBar`.
- `GlassSegmentedControl`.
- `GlassProgressIndicator`.
- `GlassChip`.
- `GlassToolbar`.
- `GlassSelectionBar`.
- `GlassEmptyState`.
- `GlassErrorState`.
- `GlassSkeleton`.
- `GlassPermissionCard`.
- `GlassStatCard`.

Each component must use shared design tokens and support:

- Light/dark themes.
- Dynamic accent.
- High contrast.
- Appropriate content descriptions and semantics.
- Minimum 48dp interaction targets.
- Press/selected/disabled/loading states.
- Reduce Motion.
- Responsive sizing.

Do not create a second design system alongside the existing token system. Consolidate and document the final design system.

## 24. Typography and icons

- Use the repository's existing fonts where appropriate, including Space Grotesk, Plus Jakarta Sans and JetBrains Mono for numerical/technical values.
- Do not bundle more fonts without a clear design reason.
- Establish a consistent hierarchy for display numbers, page headings, card titles, body text, supporting labels and metadata.
- Use tabular numerals for byte sizes, percentages, counters and storage values.
- Use one cohesive icon style and consistent stroke/optical weight.
- Prefer clear vector icons over emoji in core navigation and actions.
- Use subtle custom illustrations only where they improve empty states or onboarding.
- Do not use decorative 3D icons at the expense of legibility or performance.

## 25. Motion and interaction language

Implement tasteful, predictable animation for:

- Tab selection.
- Screen transitions.
- Sheet/dialog presentation.
- Card expansion.
- Press feedback.
- File selection.
- Scan progress.
- Storage number updates.
- Cleanup completion.
- Chart changes.
- Empty-to-content transitions.

Requirements:

- Use consistent spring/easing tokens.
- Keep critical actions immediate.
- Avoid animation loops while idle.
- Avoid large-scale parallax or distracting movement.
- Respect system animation scale and Safai's Reduce Motion setting.
- Apply haptics only for meaningful interactions.
- Ensure motion works without causing state duplication or recomposition problems.

---

# PART F — NAVIGATION AND SCREEN-BY-SCREEN REDESIGN

## 26. Simplified primary navigation

The current guide documents four primary destinations (`home`, `duplicates`, `junk`, `settings`) and 17 routes. Redesign the information architecture so the features are easier to discover without removing any existing route or capability.

Recommended primary destinations:

1. **Home** — device overview, scan, Smart Clean, recent activity and shortcuts.
2. **Clean** — duplicates, junk, large files, social cleanup, quick folders, photo audit and APK/download inspection.
3. **Storage** — storage analyzer, category breakdown, folder explorer, app footprint, growth insights and reports.
4. **Tools** — compressor, Vault, Smart Rules, history, AI/ringtone studio and other utilities.

Settings should remain easily accessible from a consistent top-level profile/settings action. It may remain a route rather than a bottom-navigation tab.

Requirements:

- Keep every existing feature reachable.
- Use a floating/frosted bottom bar on compact phones.
- Use adaptive rail/drawer navigation on larger widths.
- Keep Android back behavior correct.
- Preserve deep links and notification navigation.
- Preserve route state appropriately when switching destinations.
- Add a global search action.
- Add a contextual quick-actions sheet.
- Do not overload the bottom bar with every tool.

## 27. Home dashboard redesign

Build a premium storage command center.

Recommended hierarchy:

1. Top bar with Safai identity, notification action and Settings.
2. Large storage overview glass card.
3. Primary `Scan Device` action.
4. Primary `Smart Clean` action with safe preview.
5. Storage category breakdown.
6. Quick tools.
7. Recent cleanup activity.
8. Weekly storage insight/growth card.

Storage card should show:

- Total storage.
- Used storage.
- Available storage.
- Estimated reclaimable storage, clearly labeled as estimate.
- Last scan time.
- Storage visualization.

Interactions:

- Tapping storage opens Storage Analysis.
- Tapping a category opens filtered results.
- Scan action shows current phase and progress.
- Smart Clean always shows a reviewable preview before changing files.
- Recent activity opens the relevant history detail.
- Dashboard cards can be reordered/hidden where existing customization supports it.

Do not show fake health scores. If a health score remains, document its formula and make it based on explainable indicators rather than an unexplained judgment about device condition.

## 28. Clean destination

Organize existing cleaners into clearly named sections:

- Duplicate files.
- Junk and temporary files.
- Large files.
- Photos and screenshots.
- Messaging/social media.
- Downloads and quick folders.
- APKs/installers.

Each category must show:

- What is being inspected.
- Item count.
- Estimated size.
- Access/permission limitations.
- Why the item may be safe or unsafe to remove.
- Whether it is recoverable.

Selection and deletion rules:

- Use clear keeper and selection indicators.
- Provide preview before cleanup.
- Do not preselect risky personal files without an explicit and understandable rule.
- Show the exact selected item count and estimated space impact.
- Allow individual item inspection.
- Keep Undo/Recycle Bin status visible.

## 29. Duplicate finder redesign

- Use rich visual cards for images and videos.
- Use clear file rows for documents, archives and APKs.
- Group exact duplicates separately from approximate/similar matches.
- Display a similarity score only when its calculation is meaningful.
- Explain the matching signal (exact hash, perceptual hash, audio fingerprint, text similarity, filename similarity, keyframe similarity, etc.).
- Clearly identify the recommended keeper.
- Explain why it is recommended: resolution, sharpness, duration, metadata, original path, date, or other real signals.
- Do not imply that the newest file is always the best file.
- Add filters by category, size, date and confidence.
- Add an understandable side-by-side compare flow.
- Preview how a keeper preset would change selections before applying it to existing groups.
- Preserve exclusions and false-positive controls.
- Do not auto-delete uncertain matches.

## 30. Junk and large-file redesign

- Separate true temporary/cache artifacts from user-owned files.
- Use categories with explanatory descriptions.
- Display scan status and access limitations.
- Provide searchable/paged large-file lists.
- Provide age, size, type and folder filters.
- Keep range selection predictable and accessible.
- Show full file path/location where appropriate, while keeping the layout readable.
- Add protected-folder state and explanation.
- Make recoverability obvious before execution.

## 31. Storage analyzer redesign

- Provide a clear total/used/free overview.
- Improve category charts and interactive treemap.
- Make chart segments tappable and navigable.
- Add list/treemap toggle.
- Provide folder drill-down with breadcrumb navigation.
- Show size, item count and modification date where available.
- Add largest-folder ranking.
- Add storage growth history and comparisons.
- Distinguish exact system-reported totals from indexed/estimated category totals.
- Explain unavailable application data/cache measurements.
- Do not imply that Safai can directly clear private data belonging to other apps.

## 32. Photo audit redesign

- Use a media-first gallery layout.
- Separate blurry, dark, corrupted, burst and other audit categories.
- Explain why an item was flagged.
- Avoid treating model/heuristic scores as infallible.
- Add a simple false-positive action.
- Provide full-screen image preview and metadata.
- Add OCR search with matching-text highlighting where available.
- Keep OCR index local and provide a clear index-management option.
- Show exactly which EXIF fields will be removed.
- Preserve original files until safe replacement is verified.
- Require explicit approval before any image is modified.

## 33. Media compressor redesign

- Separate Image, Video and Audio tabs.
- Show eligible media with thumbnail/preview, size, format and duration/resolution where relevant.
- Provide original vs compressed preview.
- Show expected output as an estimate and verified output after processing.
- Provide quality presets and advanced settings where supported by the encoder.
- Explain the quality/storage trade-off.
- Explain codec compatibility and hardware fallback.
- Provide progress, pause/cancel when technically supported, and failure recovery.
- Do not delete or replace the original until the output is complete, validated, readable and safely staged.
- Handle insufficient storage before starting.
- Handle unsupported codec and device capability failures gracefully.

## 34. Private Vault redesign

- Use a focused, secure, premium dark-glass interface.
- Provide Photos, Videos, Audio and Documents categories.
- Provide grid/list views, search and sorting.
- Improve secure preview and media viewer.
- Keep import, restore and export actions explicit.
- Show lock, biometric and decoy configuration status accurately.
- Provide a setup checklist and recovery warning.
- Never expose sensitive content in normal notification previews or app-switcher snapshots.

## 35. Recycle Bin and history redesign

Recycle Bin:

- Show item name/type/size/original location.
- Show deletion/trash date and days remaining.
- Show whether restoration is currently possible.
- Provide individual and batch restore.
- Handle destination collisions safely.
- Provide an irreversible empty-bin confirmation.
- Show storage used by trash separately from actual free space.

History:

- Show a unified operation timeline.
- Group by date and tool/source.
- Show operation status and actual totals.
- Link to affected items or trash batch where possible.
- Show rollback only when truly possible.
- Reconcile totals with the operation ledger.

## 36. Settings redesign

Split settings into understandable sections:

- Appearance.
- Scanning.
- Duplicate detection.
- Cleanup safety.
- Automation.
- Privacy Center.
- Private Vault.
- Notifications.
- Accessibility.
- Backup and restore.
- Diagnostics.
- About Safai.

Add:

- Search settings.
- Current permission status.
- Theme preview.
- Accent preview.
- High-contrast and font-size controls.
- Reduce Motion and haptic controls.
- AI/cloud opt-in controls.
- Local data/diagnostics management.
- App version/build information sourced from build metadata.

## 37. Onboarding redesign

- Create a welcoming, minimal first-run experience.
- Explain Safai's key capabilities without presenting every feature at once.
- Request permissions contextually.
- Explain media-only vs full storage access.
- Allow users to continue without granting optional permissions.
- State which capabilities will be unavailable until access is granted.
- Explain offline-first operation and optional cloud AI clearly.
- Do not use fake storage numbers or sample scan results as if they came from the device.

---

# PART G — NEW FEATURES TO ADD, GROUPED BY PRODUCT AREA

## 38. Feature prioritization rules

Do not add every idea at once. First fix and validate the foundation. New features must have a clear purpose, permission model, UX flow, implementation plan, data model, tests and acceptance criteria.

Use these priority groups:

- **P0:** Safety, data integrity, correctness, core reliability.
- **P1:** High-value features that strengthen storage management.
- **P2:** Useful secondary capabilities after the core product is stable.
- **Future/Optional:** Features with high complexity, additional permissions, cloud dependencies or uncertain value.

## 39. Intelligent scanning and storage insights

### P1

- Storage Timeline: daily/weekly/monthly storage changes from real snapshots.
- Storage Growth Alerts: identify unusual growth in a folder/category based on history.
- Storage Forecast: estimate when free space could run low, with a clear uncertainty label.
- Smart Folder Ranking: rank the largest folders and folders with the fastest growth.
- Scan Profiles: Quick Scan, Full Scan, Media Scan, Duplicate Scan and Deep Audit, each with honest scope information.
- Storage Cleanup Simulator: compare candidate selections and estimated results without changing files.

### P2

- Smart Storage Assistant: explain the biggest storage opportunities in plain language.
- Monthly Storage Report: export a factual PDF/CSV summary.
- External Storage Overview: distinguish internal, SD card and USB storage when access is granted.
- Incremental Scan Insights: show what changed since the previous scan.

## 40. Advanced cleanup tools

### P1

- Empty Folder Detector.
- Zero-Byte File Detector with false-positive protection.
- Unfinished Download Detector.
- Temporary Artifact Inspector.
- Duplicate Archive Finder.
- Old Installer Manager with package/version context.
- Smart Cleanup Profiles: Safe, Balanced and Advanced, each with an inspectable rule set and no hidden deletion.

### P2

- More detailed archive inventory.
- Better stale download grouping.
- Supported file-type cleanup filters.
- Dedicated temporary-artifact explanations for supported developer/media apps, only where their files are accessible and safe to identify.

## 41. Duplicate and media intelligence

### P1

- Similar Screenshot Detection.
- Improved Burst Photo Intelligence.
- Document Similarity Inspector.
- Video Similarity confidence and keyframe explanation.
- Keeper recommendation explanation and preview.

### P2 / Optional

- Motion Photo/Live Photo companion detection, preserving paired components.
- Duplicate Contact Detector, only with explicit Contacts permission and safe merge/undo flow.
- Media Quality Ranking using explainable quality signals.
- Unreferenced camera sidecar inspection, with conservative handling and no automatic deletion.

## 42. Social media and messaging cleanup

### P1

- Better WhatsApp media categories where storage access permits.
- Telegram media inspection where accessible.
- Forwarded/received/sent media grouping where the source provides reliable signals.
- Voice Note Organizer.
- Status Media Inspector where accessible.
- Per-application folder insights with clear Android access limitations.

Do not promise access to private app databases or inaccessible app sandboxes. Do not reverse-engineer protected application data or bypass platform security.

## 43. Smart automation

### P1

- Rule templates for Downloads, Screenshots, APK installers and messaging folders.
- More reliable scheduled scans.
- Low-storage alerts with configurable thresholds.
- Storage growth alerts.
- A next-scheduled-scan display.

### P2

- Natural-language Smart Rule Builder. Convert a request such as "Find downloads older than 90 days, except PDFs" into a structured rule draft, explain every filter, and show exact matches before saving.
- Smart cleanup recommendations that suggest categories but do not silently execute them.
- Monthly/weekly exportable summaries.

Automation constraints:

- Never permanently delete personal files unattended.
- Require review for newly created rules.
- Every rule must have a preview and explainable match logic.
- Keep schedule, charging and battery constraints visible.
- Allow immediate disable/cancel.

## 44. Privacy and utility features

### P1

- Privacy Dashboard.
- EXIF Privacy Inspector.
- File Metadata Inspector.
- Secure sharing flow using supported Android mechanisms.
- Better APK/package inspector.

### P2

- Local-only natural-language search across indexed metadata.
- Additional report formats only where useful.
- Encrypted user-controlled export of settings and supported local metadata.

## 45. Optional AI capabilities

AI features may include:

- Storage clutter explanations.
- Natural-language Smart Rule drafts.
- Burst-photo keeper suggestions.
- Audio tag/metadata suggestions.
- Local-index natural-language search if a suitable on-device model is available.
- Weekly summary generation.

Requirements:

- AI is optional and not required for normal app operation.
- Explain local vs cloud processing.
- Obtain consent at the point of use.
- Send the minimum possible data.
- Use strict structured output validation.
- Treat model output as an untrusted suggestion, never as permission to delete a file.
- Always show a human-reviewable result.
- Validate every suggested file/action against current app safety rules.
- Handle unavailable network, missing Firebase configuration, App Check failure, timeouts, malformed responses and quota errors.
- Do not show a non-functional prompt box or claim that an AI model performed an operation when it did not.

---

# PART H — ENGINEERING, PERFORMANCE AND CODE QUALITY

## 46. Refactor oversized screens safely

The project guide identifies several large files. Verify current size and structure before refactoring. Prioritize the largest or most difficult-to-maintain screens.

Refactor into cohesive pieces such as:

- Screen shell and toolbar.
- ViewModel/state holder.
- Feature sections.
- Reusable cards/rows.
- Dialogs/sheets.
- List/grid content.
- State-specific content.

Do not split files arbitrarily just to reduce line count. Each component should have a clear responsibility and testable inputs/outputs.

Screens noted in the guide:

- `HomeScreen.kt`.
- `SettingsScreen.kt`.
- `DuplicatesScreen.kt`.
- `PhotoAuditScreen.kt`.
- `PrivateVaultScreen.kt`.
- `JunkScreen.kt`.
- `CompareScreen.kt`.
- `StorageScreen.kt`.

Add dedicated ViewModels where state or side effects currently live directly in Composables, including the documented candidates:

- `CleanupHistoryScreen`.
- `SmartCleanRulesScreen`.
- `AiMusicStudioScreen`.

## 47. State management and lifecycle

- Keep durable UI state in ViewModels and StateFlow/appropriate observable state.
- Use lifecycle-aware collection.
- Do not keep repositories or long-running operations directly in Composable bodies.
- Avoid starting duplicate jobs during recomposition.
- Make scan and cleanup operation state survive configuration changes and, where necessary, process recreation through durable operation state.
- Handle one-time events such as navigation, snackbars and confirmations without duplicate delivery.
- Release Media3, bitmap and other expensive resources correctly.
- Handle activity recreation, process death, backgrounding and configuration changes.

## 48. Performance requirements

- Use Paging for potentially large lists.
- Avoid loading all media thumbnails at once.
- Use efficient thumbnail sizes and cache policies.
- Avoid expensive blur for every item in scrolling content.
- Perform hashing, OCR, media analysis, compression and filesystem traversal off the main thread.
- Apply backpressure and bounded concurrency for large scans.
- Avoid loading large video frames or bitmaps unnecessarily.
- Support cancellation and release resources promptly.
- Avoid repeated full directory traversal when incremental scanning can be safely used.
- Use database indices and query plans appropriate to actual search patterns.
- Measure before optimizing; do not add speculative caching that can produce stale results.
- Test low-memory and thermal-throttling behavior.

## 49. Dependency and build hygiene

- Inspect actual direct and transitive usage before removing dependencies.
- The project guide lists possible unused version-catalog entries such as Retrofit, OkHttp, Moshi, CameraX, Hilt, Firestore, Credential Manager, Accompanist and Roborazzi. Verify each first.
- Do not add libraries merely because they are already in the catalog.
- Keep dependency versions centralized.
- Avoid incompatible version upgrades.
- Review release ProGuard/R8 rules.
- Enable R8/resource shrinking only after debug and release tests pass and keep rules are validated.
- Do not store keystore files, signing passwords, Firebase secrets or private credentials in source control.
- Keep debug-only configuration separate from production.

---

# PART I — TESTING AND ACCEPTANCE CRITERIA

## 50. Testing strategy

Use the existing JUnit/Robolectric/Compose testing infrastructure where possible. Add tests for newly introduced behavior. Do not delete or weaken existing tests just to make a build pass.

### Unit tests

Test:

- Protected path matching.
- Exclusion matching.
- Duplicate grouping and thresholds.
- Keeper ranking and rule presets.
- Byte accounting.
- Cleanup candidate validation.
- Partial cleanup failure.
- Idempotent retry.
- Trash/restore conflict handling.
- History and weekly goal accounting.
- Storage growth calculations.
- File-category classification.
- Smart rule matching.
- AI response validation.
- Permission-state interpretation.
- Vault archive validation and error handling where testable.

### Database tests

- Fresh database creation.
- Every supported migration path.
- Indexes and foreign keys.
- Existing record preservation.
- DAO query correctness.
- Interrupted operation recovery metadata.

### Compose/UI tests

- Every navigation destination opens.
- All primary controls work.
- Search and filters work.
- Empty/loading/error states render.
- File selection and contextual toolbar work.
- Confirmation dialogs show correct file counts and action warnings.
- Themes and font scaling work.
- Reduce Motion is respected.
- TalkBack descriptions and interaction targets are present.

### Integration/device tests

- Full scan and incremental scan.
- Pause/cancel/resume.
- Media-only permission mode.
- Full access mode where supported.
- Permission revoked during a scan.
- File moved/renamed/deleted outside Safai.
- Recycle Bin move and restore.
- Low-storage behavior.
- Media compression success/failure/cancellation.
- Vault import/export and authentication.
- Process termination during a long operation.
- Notification taps from cold and warm app states.
- SD/USB/SAF behavior on supported devices.

## 51. Required acceptance criteria

The project is not complete until all applicable criteria are met:

1. All existing working features remain accessible and functional.
2. All documented critical bugs are verified and fixed or explicitly marked not reproducible with evidence.
3. All file-changing operations use the shared safe operation flow.
4. Personal files are not silently permanently deleted.
5. Recoverable operations can be restored without silently overwriting files.
6. Storage freed values are accurate and distinguish estimated savings from actual reclaimed space.
7. Cleanup history and goals reconcile with real successful operations.
8. Room migrations preserve user data.
9. Notification deep links open the correct screens.
10. No visible control is a no-op.
11. The app remains usable without internet and without optional permissions.
12. Cloud AI data transfer is optional and explicitly consented to.
13. Vault data stays encrypted at rest according to the implemented security design.
14. No secrets are written to logs or normal settings backups.
15. The new glass design is consistent across all main and secondary screens.
16. Light, dark and AMOLED modes remain readable and usable.
17. The UI remains usable with large fonts, high contrast, TalkBack and Reduce Motion.
18. Large scans and media operations do not block the main thread.
19. App navigation, notifications, widgets and shortcuts continue to work.
20. Debug and release builds compile successfully in the verified build environment.
21. Tests pass, or every remaining failure is documented with cause and impact.
22. There are no fake data values or misleading performance/security claims.

---

# PART J — PHASED IMPLEMENTATION PLAN

## 52. Implementation rules for every phase

For each phase:

1. Read the relevant files.
2. State the exact scope and intended changes in the progress tracker.
3. Identify potential data-loss/security/compatibility risks.
4. Implement one coherent group of changes.
5. Add or update tests.
6. Run the narrowest relevant tests first.
7. Run broader tests/build checks after the phase.
8. Inspect the diff for unrelated changes.
9. Update documentation and progress status.
10. Report completed work, tests, remaining issues and changed files.

Do not ask the user to repeat information already in this master prompt. Do not stop after generating a plan. Start implementing the highest-priority phase, but do not take an irreversible product decision or delete user data without explicit approval.

## 53. Phase 0 — Baseline and repository audit

Tasks:

- Inspect repository and Git state.
- Verify build setup and dependencies.
- Map all routes, screens, workers, widgets, repositories and DAOs.
- Review all known issues from this prompt against source.
- Run baseline build/tests where possible.
- Create an implementation tracker.

Deliverables:

- Audit table.
- Baseline build/test report.
- Confirmed issue list.
- Phase-by-phase implementation checklist.

Exit criteria:

- No major implementation assumptions remain undocumented.
- Current build failures are recorded.
- Existing user changes are protected.

## 54. Phase 1 — Critical reliability and data safety

Tasks:

- Fix junk cleaner deletion routing.
- Consolidate cleanup execution.
- Fix missing history and weekly goal accounting.
- Correct reclaimed-byte semantics.
- Fix notification deep links.
- Fix waveform seek.
- Correct misleading AI Music Studio UI/behavior.
- Inspect and repair Room migration chain.
- Fix branding/version metadata.
- Improve cleanup failure reporting and restore conflicts.

Deliverables:

- Shared cleanup pipeline.
- Correct cleanup ledger/statistics.
- Verified migration tests.
- Notification tests.
- Waveform tests.
- Updated known-issues document.

Exit criteria:

- Critical operations are safe, measurable and tested.
- No known operation silently deletes eligible personal files.

## 55. Phase 2 — Security and permissions

Tasks:

- Review Vault cryptography and lifecycle.
- Improve PIN/biometric setup and warnings.
- Improve temporary plaintext handling.
- Add privacy/AI consent controls.
- Audit diagnostics for secret leakage.
- Improve scoped-storage and SAF behavior.
- Improve permission explanations and recovery.
- Review app backup/device-transfer policy.

Deliverables:

- Security review notes.
- Permission matrix.
- Privacy Center implementation.
- Vault improvements and tests.

Exit criteria:

- Security claims accurately match implementation.
- Optional permissions and cloud AI are understandable and controllable.

## 56. Phase 3 — Architecture and performance

Tasks:

- Refactor oversized Composables.
- Add missing ViewModels.
- Centralize state and side effects.
- Improve scanner concurrency/cancellation/checkpointing.
- Optimize paging, thumbnail loading and database usage.
- Improve background worker idempotency and constraints.
- Remove genuinely unused dependencies after proof.
- Validate R8/release rules.

Deliverables:

- Smaller, maintainable feature modules/files.
- Performance measurements where practical.
- New unit/integration tests.

Exit criteria:

- No architectural regression.
- Large lists/scans behave reliably.

## 57. Phase 4 — Design system and navigation foundation

Tasks:

- Define final glass design tokens.
- Build reusable glass components.
- Implement light/dark/AMOLED styles.
- Implement responsive floating bottom navigation and larger-screen rail/drawer.
- Add global search and quick actions.
- Implement consistent typography, icons, motion and haptics.
- Ensure low-end fallback and accessibility.

Deliverables:

- Centralized design system.
- Navigation redesign.
- Reusable component library.
- Theme/accessibility test coverage.

Exit criteria:

- Primary navigation and shared components are visually and behaviorally consistent.

## 58. Phase 5 — Screen-by-screen glass redesign

Recommended order:

1. Home dashboard.
2. Clean destination and junk cleaner.
3. Duplicate finder and comparison.
4. Storage analyzer.
5. Photo audit.
6. Media compressor.
7. Private Vault.
8. Recycle Bin and history.
9. Smart Rules and automation.
10. Settings and onboarding.
11. Remaining tool screens, widgets, notifications and shortcuts.

For each screen:

- Preserve the existing business logic.
- Reuse the shared design components.
- Preserve route contracts unless a safe navigation migration is implemented.
- Implement every control.
- Add loading/empty/error states.
- Add responsive behavior and accessibility.
- Add screenshot/UI tests where practical.

Exit criteria:

- All screens use one consistent visual system.
- No feature is lost during redesign.

## 59. Phase 6 — New features

Implement only after the foundations and redesign are stable. Suggested order:

1. Storage Timeline and Growth Alerts.
2. Storage Forecast.
3. Smart Cleanup Profiles and Simulator.
4. Empty Folder/Zero-Byte/Unfinished Download inspectors.
5. Advanced duplicate and screenshot intelligence.
6. SAF-based external storage support.
7. Natural-language Smart Rule Builder.
8. Monthly storage report.
9. Optional contact duplicate detection and other permission-heavy ideas only after explicit product review.

Every new feature must include:

- User problem it solves.
- Permission requirements.
- Offline/cloud behavior.
- UI flow and empty/error states.
- Data model changes if required.
- Safety and reversibility rules.
- Unit/integration/UI tests.
- Documentation.

## 60. Phase 7 — QA and production readiness

Tasks:

- Run all unit/Robolectric tests.
- Run Compose UI/integration tests available in the repo.
- Run lint.
- Build debug and release variants.
- Verify R8/minification behavior.
- Test all navigation routes.
- Test permissions and Android versions.
- Test low-storage, low-memory and interrupted operations.
- Test Vault and backup flows.
- Review Play distribution/permission declarations against current policy.
- Verify app metadata, signing and release outputs.

Deliverables:

- Final QA report.
- Known limitations.
- Release checklist.
- Updated `agent.md` / technical documentation.

Exit criteria:

- No known critical defect remains open.
- Remaining limitations are explicit and not hidden from users.

---

# PART K — TEST COMMANDS AND DEVELOPER WORKFLOW

## 61. Build and test commands

The project guide documents these commands. Verify the current environment and Gradle installation before using them:

```bash
# Verify Gradle installation
gradle --version

# Compile debug Kotlin
gradle :app:compileDebugKotlin

# Run JVM and Robolectric tests
gradle :app:testDebugUnitTest

# Run Android lint
gradle :app:lintDebug

# Build debug APK
gradle :app:assembleDebug

# Build release APK
gradle :app:assembleRelease

# Build Android App Bundle when release configuration is ready
gradle :app:bundleRelease
```

If the environment provides a Gradle Wrapper, use the wrapper. If the repository documentation says no wrapper is present, verify current reality first. Do not claim that a command passed unless it actually ran and returned success.

## 62. Recommended development cycle

For every individual task:

1. Inspect the relevant implementation.
2. Write down current behavior and expected behavior.
3. Add or update a regression test where feasible.
4. Implement the smallest correct change.
5. Run focused tests.
6. Run compilation.
7. Inspect diff and side effects.
8. Update technical documentation.

Do not combine database migrations, file-deletion refactors, Vault crypto changes, and UI redesign into one unreviewable change set.

---

# PART L — FINAL OUTPUT REQUIREMENTS FOR THE CODING AGENT

## 63. Progress reporting

Maintain a checklist with:

- `[ ]` Not started.
- `[~]` In progress.
- `[x]` Completed and verified.
- `[!]` Blocked or requires product decision.

For every phase, report:

1. What was inspected.
2. What was changed.
3. Why the change was needed.
4. Files created/modified.
5. Tests added/updated.
6. Commands executed and their actual results.
7. Known limitations.
8. Any remaining risks.
9. Next recommended task.

Do not mark work complete merely because code was generated. Mark it complete only after relevant verification.

## 64. Final project documentation

At the end, update or create:

- `agent.md` — accurate architecture, features, routes, dependencies, data model, permissions, workflows and build instructions.
- `SAFAI_IMPLEMENTATION_PLAN.md` — completed roadmap and remaining work.
- `SAFAI_KNOWN_ISSUES.md` — unresolved defects and platform limitations.
- `SAFAI_TEST_REPORT.md` — tests executed, results and environment.
- `SAFAI_DESIGN_SYSTEM.md` — tokens, components, themes, navigation, motion and accessibility standards.

Documentation must reflect actual code, not aspirational features.

## 65. Final completion summary

When the work is complete, provide:

- Overall implementation status.
- Critical bugs fixed.
- Existing features preserved.
- New features implemented.
- Screens redesigned.
- Security/privacy changes.
- Performance/architecture changes.
- Database migration status.
- Tests and build results.
- Files changed.
- Known limitations and items requiring a future decision.
- Release readiness assessment.

Never state that Safai is production-ready if critical tests, security checks, migration checks, release builds, or permission reviews have not been completed.

---

# EXECUTION ORDER — START HERE

**Begin now. Do not rewrite the entire application in one pass.**

1. Inspect the repository and current Git status.
2. Read the existing `agent.md` and verify its claims against actual source code.
3. Run the baseline build and tests where possible.
4. Create the audit and implementation tracker.
5. Start with **Phase 1 — Critical reliability and data safety**.
6. Fix one verified issue at a time and add regression tests.
7. Continue through the phases in order, preserving all working functionality.
8. After the glass design system is established, redesign each existing screen using the shared components.
9. Add new features only after the core application is safe, stable and visually consistent.
10. Keep the documentation and progress tracker accurate throughout the work.

**The most important principle:** Safai must become safer, more reliable, easier to understand and more polished with every phase. Do not trade user data safety, privacy, compatibility, accessibility or real functionality for visual effects, feature count or speed of implementation.

# END OF MASTER PROMPT
