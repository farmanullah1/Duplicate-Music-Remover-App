package com.example.ui.theme

import android.app.Activity
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.Build
import android.os.PowerManager
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.Density
import androidx.core.view.WindowCompat
import com.example.core.Formatters
import com.example.data.settings.AccentPalette
import com.example.data.settings.AppSettings
import com.example.data.settings.CornerStylePreset
import com.example.data.settings.FontScalePreset
import com.example.data.settings.GlassSurfacePreset
import com.example.data.settings.HapticStrength
import com.example.data.settings.LightSurfaceStyle
import com.example.data.settings.ListDensityPreset
import com.example.data.settings.ThemeMode
import com.example.data.settings.isNightScheduleActive
import kotlinx.coroutines.delay
import java.util.Calendar

val LocalIsDarkTheme = staticCompositionLocalOf { true }
val LocalAccentPalette = staticCompositionLocalOf { AccentPalette.HONEY }
val LocalHighContrast = staticCompositionLocalOf { false }
val LocalFontScalePreset = staticCompositionLocalOf { FontScalePreset.STANDARD }
val LocalLightSurfaceStyle = staticCompositionLocalOf { LightSurfaceStyle.CRISP_WHITE }
val LocalHapticsEnabled = staticCompositionLocalOf { true }
val LocalIsPowerSaveMode = staticCompositionLocalOf { false }
val LocalReduceTransparency = staticCompositionLocalOf { false }
val LocalGlassSurfacePreset = staticCompositionLocalOf { GlassSurfacePreset.BALANCED }
val LocalCornerStylePreset = staticCompositionLocalOf { CornerStylePreset.STANDARD }
val LocalListDensityPreset = staticCompositionLocalOf { ListDensityPreset.COMFORTABLE }

fun resolveIsDarkTheme(
    mode: ThemeMode,
    systemDark: Boolean,
    nightScheduleActive: Boolean,
    autoDarkOnBatterySaver: Boolean,
    isPowerSaveMode: Boolean
): Boolean {
    if (autoDarkOnBatterySaver && isPowerSaveMode) return true
    return when (mode) {
        ThemeMode.DARK -> true
        ThemeMode.LIGHT -> false
        ThemeMode.SYSTEM -> systemDark
        ThemeMode.SCHEDULE -> nightScheduleActive
    }
}

@Composable
fun SafaiTheme(
    settings: AppSettings,
    content: @Composable () -> Unit
) {
    val context = LocalContext.current
    val systemDark = isSystemInDarkTheme()

    val powerManager = remember(context) {
        context.getSystemService(Context.POWER_SERVICE) as? PowerManager
    }
    var isPowerSave by remember {
        mutableStateOf(powerManager?.isPowerSaveMode == true)
    }

    DisposableEffect(context, powerManager) {
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(ctx: Context?, intent: Intent?) {
                isPowerSave = powerManager?.isPowerSaveMode == true
            }
        }
        val filter = IntentFilter(PowerManager.ACTION_POWER_SAVE_MODE_CHANGED)
        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                context.registerReceiver(receiver, filter, Context.RECEIVER_NOT_EXPORTED)
            } else {
                context.registerReceiver(receiver, filter)
            }
        }
        isPowerSave = powerManager?.isPowerSaveMode == true
        onDispose {
            runCatching { context.unregisterReceiver(receiver) }
        }
    }

    var currentHour by remember { mutableIntStateOf(Calendar.getInstance().get(Calendar.HOUR_OF_DAY)) }
    LaunchedEffect(settings.themeMode) {
        while (settings.themeMode == ThemeMode.SCHEDULE) {
            currentHour = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
            delay(60_000L)
        }
    }

    val nightActive = isNightScheduleActive(
        hourOfDay = currentHour,
        startHour = settings.nightStartHour,
        endHour = settings.nightEndHour
    )
    val dark = resolveIsDarkTheme(
        mode = settings.themeMode,
        systemDark = systemDark,
        nightScheduleActive = nightActive,
        autoDarkOnBatterySaver = settings.autoDarkOnBatterySaver,
        isPowerSaveMode = isPowerSave
    )

    val palette = settings.accentPalette
    val highContrast = settings.highContrastMode
    val lightStyle = settings.lightSurfaceStyle
    val rawScheme = when {
        settings.dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> {
            val dyn = if (dark) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
            if (dark) {
                dyn.copy(
                    onBackground = DarkText,
                    onSurface = DarkText,
                    onSurfaceVariant = DarkTextDim,
                    onError = Color.White
                )
            } else {
                dyn
            }
        }
        dark -> buildDarkScheme(palette, settings.amoledBlack, highContrast)
        else -> buildLightScheme(palette, highContrast, lightStyle)
    }

    // Sync global byte unit formatter immediately on preference change
    Formatters.useBinaryUnits = settings.useBinaryByteUnits

    val reduce = settings.reduceMotion || rememberAnimatorScaleZero()
    val reduceTransparency = highContrast || isPowerSave
    val customHex = settings.customAccentHex
    val activeScheme = if (!settings.dynamicColor && customHex != null) {
        if (dark) {
            val primary = CustomAccentColorMath.deriveDarkPrimaryArgb(customHex)
            val secondary = CustomAccentColorMath.deriveSecondaryArgb(customHex, isDark = true)
            val container = CustomAccentColorMath.deriveDarkContainerArgb(customHex)
            val onContainer = CustomAccentColorMath.deriveDarkOnContainerArgb(customHex)
            rawScheme.copy(
                primary = CustomAccentColorMath.toColor(primary),
                onPrimary = CustomAccentColorMath.toColor(CustomAccentColorMath.bestOnColorArgb(primary)),
                primaryContainer = CustomAccentColorMath.toColor(container),
                onPrimaryContainer = CustomAccentColorMath.toColor(onContainer),
                secondary = CustomAccentColorMath.toColor(secondary),
                onSecondary = CustomAccentColorMath.toColor(CustomAccentColorMath.bestOnColorArgb(secondary)),
                inversePrimary = CustomAccentColorMath.toColor(CustomAccentColorMath.deriveLightPrimaryArgb(customHex)),
                surfaceTint = CustomAccentColorMath.toColor(primary)
            )
        } else {
            val primary = CustomAccentColorMath.deriveLightPrimaryArgb(customHex)
            val secondary = CustomAccentColorMath.deriveSecondaryArgb(customHex, isDark = false)
            val container = CustomAccentColorMath.deriveLightContainerArgb(customHex)
            val onContainer = CustomAccentColorMath.deriveLightOnContainerArgb(customHex)
            rawScheme.copy(
                primary = CustomAccentColorMath.toColor(primary),
                onPrimary = CustomAccentColorMath.toColor(CustomAccentColorMath.bestOnColorArgb(primary)),
                primaryContainer = CustomAccentColorMath.toColor(container),
                onPrimaryContainer = CustomAccentColorMath.toColor(onContainer),
                secondary = CustomAccentColorMath.toColor(secondary),
                onSecondary = CustomAccentColorMath.toColor(CustomAccentColorMath.bestOnColorArgb(secondary)),
                inversePrimary = CustomAccentColorMath.toColor(CustomAccentColorMath.deriveDarkPrimaryArgb(customHex)),
                surfaceTint = CustomAccentColorMath.toColor(primary)
            )
        }
    } else {
        rawScheme
    }

    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as? Activity)?.window
            if (window != null) {
                WindowCompat.getInsetsController(window, view).isAppearanceLightStatusBars = !dark
                WindowCompat.getInsetsController(window, view).isAppearanceLightNavigationBars = !dark
            }
        }
    }

    val baseDensity = LocalDensity.current
    val scaledDensity = remember(baseDensity, settings.fontScalePreset) {
        Density(
            density = baseDensity.density,
            fontScale = baseDensity.fontScale * settings.fontScalePreset.scale
        )
    }

    CompositionLocalProvider(
        LocalReduceMotion provides reduce,
        LocalSpacing provides Spacing,
        LocalIsDarkTheme provides dark,
        LocalAccentPalette provides palette,
        LocalHighContrast provides highContrast,
        LocalFontScalePreset provides settings.fontScalePreset,
        LocalLightSurfaceStyle provides lightStyle,
        LocalHapticsEnabled provides (settings.haptics && settings.hapticStrength != HapticStrength.OFF),
        LocalHapticStrength provides settings.hapticStrength,
        LocalIsPowerSaveMode provides isPowerSave,
        LocalReduceTransparency provides reduceTransparency,
        LocalGlassSurfacePreset provides settings.glassSurfacePreset,
        LocalCornerStylePreset provides settings.cornerStylePreset,
        LocalListDensityPreset provides settings.listDensityPreset,
        LocalDensity provides scaledDensity
    ) {
        MaterialTheme(
            colorScheme = activeScheme,
            typography = SafaiTypography,
            shapes = SafaiShapes
        ) {
            CompositionLocalProvider(LocalContentColor provides activeScheme.onBackground) {
                Surface(
                    color = activeScheme.background,
                    contentColor = activeScheme.onBackground
                ) {
                    content()
                }
            }
        }
    }
}

fun buildDarkScheme(
    palette: AccentPalette,
    amoledBlack: Boolean,
    highContrast: Boolean
): ColorScheme {
    val bg = if (amoledBlack) DarkBg else DarkCanvas
    val primary = Color(palette.darkPrimaryHex)
    val secondary = Color(palette.darkSecondaryHex)
    val primaryContainer = when (palette) {
        AccentPalette.HONEY -> Color(0xFF3A2E10)
        AccentPalette.MONOCHROME -> Color(0xFF27303F)
        AccentPalette.TEAL -> Color(0xFF0A3A35)
        AccentPalette.INDIGO -> Color(0xFF282669)
        AccentPalette.AMBER -> Color(0xFF472C05)
        AccentPalette.ROSE -> Color(0xFF521325)
    }
    val onPrimaryContainer = when (palette) {
        AccentPalette.HONEY -> Color(0xFFFDF0C4)
        AccentPalette.MONOCHROME -> Color(0xFFFFFFFF)
        AccentPalette.TEAL -> Color(0xFFB9F5EC)
        AccentPalette.INDIGO -> Color(0xFFE0E7FF)
        AccentPalette.AMBER -> Color(0xFFFEF3C7)
        AccentPalette.ROSE -> Color(0xFFFFE4E6)
    }
    val onPrimary = when (palette) {
        AccentPalette.HONEY -> HoneyEspresso
        AccentPalette.MONOCHROME -> Color(0xFF0B0F14)
        AccentPalette.INDIGO, AccentPalette.ROSE -> Color(0xFF0F172A)
        AccentPalette.AMBER -> Color(0xFF1C1003)
        AccentPalette.TEAL -> Color(0xFF05201D)
    }

    val cardBase = if (amoledBlack) Color(0xFF0C0C0E) else DarkSurface2
    val cardHigh = if (amoledBlack) Color(0xFF151518) else DarkSurface3
    val outlineColor = if (highContrast) Color(0xFF78736A) else DarkOutline
    val outlineVariantColor = if (highContrast) Color(0xFF57534E) else DarkOutline.copy(alpha = if (amoledBlack) 0.90f else 0.78f)
    val textDim = if (highContrast) Color(0xFFF5F3EE) else DarkTextDim

    return darkColorScheme(
        primary = primary,
        onPrimary = onPrimary,
        primaryContainer = primaryContainer,
        onPrimaryContainer = onPrimaryContainer,
        secondary = secondary,
        onSecondary = if (palette == AccentPalette.HONEY) Color(0xFF1C1914) else Color(0xFF0F172A),
        secondaryContainer = DarkSurface3,
        onSecondaryContainer = DarkText,
        tertiary = Gold400,
        onTertiary = Color(0xFF1C1003),
        tertiaryContainer = Color(0xFF3F2B08),
        onTertiaryContainer = Color(0xFFFEF3C7),
        error = Danger,
        onError = Color.White,
        errorContainer = Color(0xFF5C1111),
        onErrorContainer = Color(0xFFFEE2E2),
        background = bg,
        onBackground = DarkText,
        surface = DarkSurface,
        onSurface = DarkText,
        surfaceVariant = cardBase,
        onSurfaceVariant = textDim,
        surfaceContainerLowest = bg,
        surfaceContainerLow = DarkSurface,
        surfaceContainer = cardBase,
        surfaceContainerHigh = cardHigh,
        surfaceContainerHighest = Color(0xFF283242),
        inverseSurface = Color(0xFFF1F5F9),
        inverseOnSurface = Color(0xFF0F172A),
        inversePrimary = Color(palette.lightPrimaryHex),
        surfaceTint = primary,
        scrim = Color.Black,
        outline = outlineColor,
        outlineVariant = outlineVariantColor
    )
}

fun buildLightScheme(
    palette: AccentPalette,
    highContrast: Boolean,
    lightSurfaceStyle: LightSurfaceStyle = LightSurfaceStyle.CRISP_WHITE
): ColorScheme {
    val primary = Color(palette.lightPrimaryHex)
    val secondary = Color(palette.lightSecondaryHex)
    val primaryContainer = when (palette) {
        AccentPalette.HONEY -> HoneyButter
        AccentPalette.MONOCHROME -> Color(0xFFE2E8F0)
        AccentPalette.TEAL -> Color(0xFFCCFBF1)
        AccentPalette.INDIGO -> Color(0xFFE0E7FF)
        AccentPalette.AMBER -> Color(0xFFFEF3C7)
        AccentPalette.ROSE -> Color(0xFFFFE4E6)
    }
    val onPrimaryContainer = when (palette) {
        AccentPalette.HONEY -> Color(0xFF2E2104)
        AccentPalette.MONOCHROME -> Color(0xFF0F172A)
        AccentPalette.TEAL -> Color(0xFF134E4A)
        AccentPalette.INDIGO -> Color(0xFF312E81)
        AccentPalette.AMBER -> Color(0xFF78350F)
        AccentPalette.ROSE -> Color(0xFF881337)
    }

    val warm = lightSurfaceStyle == LightSurfaceStyle.WARM_PAPER
    val bg = if (warm) WarmPaperBg else LightBg
    val surf = if (warm) WarmPaperSurface else LightSurface
    val surf2 = if (warm) WarmPaperSurface2 else LightSurface2
    val surf3 = if (warm) WarmPaperSurface3 else LightSurface3
    val ink = if (warm) WarmPaperText else LightText
    val baseDim = if (warm) WarmPaperTextDim else LightTextDim
    val baseOutline = if (warm) WarmPaperOutline else LightOutline

    val outlineColor = if (highContrast) Color(0xFF64748B) else baseOutline
    val outlineVariantColor = if (highContrast) Color(0xFF94A3B8) else baseOutline.copy(alpha = 0.85f)
    val textDim = if (highContrast) ink.copy(alpha = 0.88f) else baseDim

    return lightColorScheme(
        primary = primary,
        onPrimary = Color.White,
        primaryContainer = primaryContainer,
        onPrimaryContainer = onPrimaryContainer,
        secondary = secondary,
        onSecondary = Color.White,
        secondaryContainer = surf3,
        onSecondaryContainer = ink,
        tertiary = Gold700,
        onTertiary = Color.White,
        tertiaryContainer = Color(0xFFFEF3C7),
        onTertiaryContainer = Color(0xFF78350F),
        error = Danger,
        onError = Color.White,
        errorContainer = Color(0xFFFEE2E2),
        onErrorContainer = Color(0xFF7F1D1D),
        background = bg,
        onBackground = ink,
        surface = surf,
        onSurface = ink,
        surfaceVariant = surf2,
        onSurfaceVariant = textDim,
        surfaceContainerLowest = surf,
        surfaceContainerLow = surf,
        surfaceContainer = surf,
        surfaceContainerHigh = surf2,
        surfaceContainerHighest = surf3,
        inverseSurface = Color(0xFF1E293B),
        inverseOnSurface = Color(0xFFF8FAFC),
        inversePrimary = Color(palette.darkPrimaryHex),
        surfaceTint = primary,
        scrim = Color.Black,
        outline = outlineColor,
        outlineVariant = outlineVariantColor
    )
}
