# Safai — Apple Glass Design System & Navigation Specification

## 1. Visual Philosophy & Surface Hierarchy
Safai pairs an **Apple Glass** frosted-surface language with **Material Design 3** semantics, high-legibility typography, and zero-jank performance on low-power devices.

### Surface Levels (`ui/theme/GlassTokens.kt`)
| Level | Role | Corner Radius | Light Opacity | Dark / AMOLED Opacity | API 31+ Blur |
| :--- | :--- | :---: | :---: | :---: | :---: |
| `GlassSurfaceLevel.Chrome` | Top bars, bottom navigation bar, navigation rail, permanent drawer, floating selection bar | `26.dp` | `0.86` (Crisp) / `0.90` (Warm) | `0.84` | `22.dp` (backdrop-only) |
| `GlassSurfaceLevel.Card` | Primary dashboard, Clean Hub, Tools Hub, and tool cards | `22.dp` | `0.86` / `0.90` | `0.78` | Disabled (60fps list scroll) |
| `GlassSurfaceLevel.Pill` | Search inputs, chips, badges, segmented items, action pills | `999.dp` | `0.88` | `0.82` | Disabled |
| `GlassSurfaceLevel.Sheet` | Modal bottom sheets & confirmation dialogs | `28.dp` | `0.94` | `0.92` | `26.dp` |
| `GlassSurfaceLevel.Recessed` | Segmented control tracks & nested insets | `16.dp` | `0.80` | `0.70` | Disabled |

### Specular Rim & Hairline Borders
- Every glass surface draws a `1.dp` (`1.5.dp` when `highContrastMode = true`) perimeter border via `MaterialTheme.colorScheme.outlineVariant` / `outline`.
- `Modifier.glassSpecularRim(...)` adds a top-to-bottom vertical specular highlight stroke so cards and chrome catch ambient edge contrast without muddy drop shadows.

---

## 2. Adaptive Theme Matrix (`ui/theme/Theme.kt` & `Color.kt`)
- **Theme Modes (`ThemeMode`):** `SYSTEM`, `LIGHT`, `DARK`, `SCHEDULE` (configurable night hours + optional `autoDarkOnBatterySaver`).
- **Light Surface Styles (`LightSurfaceStyle`):**
  - `CRISP_WHITE`: Cool paper `#F8F9FB` background, `#FFFFFF` elevated cards, `#111827` primary ink.
  - `WARM_PAPER`: Warm alabaster `#FAF7F2` background, `#FFFFFDF9` cards, `#1C1917` ink.
- **Dark & AMOLED:** `DarkCanvas = #080A0E` or pure `DarkBg = #000000` (AMOLED), `DarkSurface2 = #171C25`, crisp white `#FFFFFF` primary text.
- **5 Accent Palettes (`AccentPalette`):** `TEAL` (default), `MONOCHROME`, `INDIGO`, `AMBER`, `ROSE`, plus Android 12+ `dynamicColor` opt-in.
- **Battery & Accessibility Fallbacks (`LocalIsPowerSaveMode`, `LocalReduceTransparency`, `LocalHighContrast`, `LocalReduceMotion`):**
  - When `highContrastMode = true`, `LocalReduceTransparency = true`, `LocalIsPowerSaveMode = true`, or `LocalReduceMotion = true`:
    - `useBlur` automatically switches to `false`.
    - Container opacity rises to `0.98f` for crisp foreground contrast.
    - Animated color transitions & spring press-scales collapse to `0 ms`.
  - Hardware `RenderEffect.createBlurEffect` (`glassBackdropBlur`) is restricted to dedicated chrome backdrop layers and never blurs foreground text/icons or scrolling `LazyColumn` / `LazyVerticalGrid` cards.

---

## 3. Typography & Spacing (`ui/theme/Type.kt`, `Shape.kt`, `Color.kt`)
- **Display & Headings:** Bundled `Space Grotesk` (`displayLarge` `42.sp`, `headlineLarge` `28.sp`, `headlineMedium` `24.sp`, `titleLarge` `20.sp`).
- **Body & Labels:** Bundled `Plus Jakarta Sans` (`titleMedium` `16.sp` down to `labelSmall` `11.sp`), dynamically scaled by `FontScalePreset` (`COMPACT` `0.92x`, `STANDARD` `1.0x`, `LARGE` `1.12x`).
- **Numeric Metrics:** Bundled `JetBrains Mono` (`MonoMetricStyle` with `fontFeatureSettings = "tnum"`) across storage sizes, duplicate counts, streaks, countdowns, and top-bar subtitles.
- **Spacing & Touch Targets:** `8.dp` grid (`Spacing.xs = 8.dp`, `md = 16.dp`, `xl = 24.dp`) and minimum `48.dp` touch targets (`Sizes.touch`, `minimumInteractiveComponentSize()`).

---

## 4. Reusable `Glass*` Component Library (`ui/components/`)
| File | Components | Role |
| :--- | :--- | :--- |
| `GlassComponents.kt` | `GlassSurface`, `GlassCard`, `GlassButton`, `GlassIconButton`, `GlassSearchBar`, `GlassSegmentedControl`, `GlassProgressIndicator`, `GlassChip`, `GlassStatCard` | Core frosted containers, tactile `0.97f` press-scale buttons, pills, progress bars, stat tiles |
| `GlassNavigation.kt` | `GlassTopBar`, `GlassNavigationBar`, `GlassNavigationRail`, `GlassNavigationDrawerSheet`, `GlassSelectionBar`, `LocalOpenGlobalSearch`, `LocalOpenSettings` | Adaptive phone/tablet/desktop chrome + persistent top-bar Search/Settings/QuickActions |
| `GlassOverlays.kt` | `GlassBottomSheet`, `GlassDialog` | Consistent rounded frosted modal sheets and dialogs |
| `GlassFeedback.kt` | `GlassEmptyState`, `GlassErrorState`, `GlassSkeleton`, `GlassPermissionCard` | Empty views, dismissible/retryable error banners, shimmer placeholders, permission prompts |

Legacy wrappers (`SafaiCard`, `SafaiTopBar`, `SafaiScreenScaffold`, `SelectionBottomBar`, `EmptyState`, `PermissionCard`, `ErrorBanner`) delegate directly to these `Glass*` primitives so every screen inherits the unified look and accessibility guarantees.

---

## 5. Four-Tab Navigation Architecture (`ui/nav/`)
- **Top-Level Destinations (`TOP_LEVEL_DESTINATIONS`):**
  1. **Home (`home`)** — `HomeScreen`: Storage Health ring, quick scan controls, Smart Clean trigger, weekly growth insights, inline Global Search.
  2. **Clean (`clean`)** — `CleanHubScreen`: Hero Smart Clean launcher + live cards for Duplicates Finder, Smart Photo Audit, Junk & Temp Cleaner, Quick Folder Cleaner, WhatsApp & Social, and APK & Downloads Inspector.
  3. **Storage (`storage`)** — `StorageScreen`: Interactive squarified treemap drill-down, folder explorer, growth diffs, app footprint bloat inspector, ZIP archiver, shredder, and PDF/CSV reports.
  4. **Tools (`tools`)** — `ToolsHubScreen`: Privacy Center summary + Private Vault, Media Compressor, Ringtone & Sound Studio, Recycle Bin, Smart Clean Rules, and Cleanup History & Reports.
- **Persistent Top-Bar Utility Actions:**
  - **Global Search (`top_bar_search_btn`)**: Triggers `LocalOpenGlobalSearch`, navigating to Home and focusing `home_global_search`.
  - **Settings (`top_bar_settings_btn`)**: Triggers `LocalOpenSettings` (`Route.Settings.path`), automatically suppressed on `SettingsScreen` where back navigation is provided instead.
  - **Quick Actions Hub (`top_bar_quick_actions`)**: Opens `QuickActionsModalSheet` for 1-tap theme/accent switching and direct jumping across all 17+ destinations.
- **Adaptive Breakpoints (`WindowWidthSizeClass`):**
  - `Compact`: Frosted bottom `GlassNavigationBar` respecting `WindowInsets.navigationBars`.
  - `Medium`: `88.dp` frosted `GlassNavigationRail` respecting status & navigation bar insets.
  - `Expanded`: `280.dp` frosted `GlassNavigationDrawerSheet` paired with `TwoPaneSplitLayout`.

---

## 6. Screen-by-Screen Coverage (Phases 5–7 Complete)
- All primary hubs (`HomeScreen`, `CleanHubScreen`, `StorageScreen`, `ToolsHubScreen`), secondary screens (`DuplicatesScreen`, `CompareScreen`, `JunkScreen`, `PhotoAuditScreen`, `PrivateVaultScreen`, `RecycleBinScreen`, `SmartCleanRulesScreen`, `MediaCompressorScreen`, `SocialCleanerScreen`, `ApkInspectorScreen`, `QuickFolderCleanerScreen`, `CleanupHistoryScreen`, `AiMusicStudioScreen`, `SettingsScreen`, `OnboardingScreen`), shared sheets/dialogs (`RulePresetPreviewDialog`, `CloudAiConsentDialog`, `QuickAppearanceSheet`, `CleanupMilestoneSheet`, `FilePreviewSheet`, `FileExplorerDrawer`), and Glance widgets are aligned with Apple Glass tokens, `GlassDialog` / `GlassBottomSheet`, `GlassProgressIndicator`, and `GlassSegmentedControl`.
