package com.example.ui.theme

import android.provider.Settings
import androidx.compose.animation.core.*
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ripple
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext

import android.view.HapticFeedbackConstants
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalView
import com.example.data.settings.HapticStrength

object Motion {
    const val Short = 150
    const val Medium = 300
    const val Long = 500
    val Emphasized = CubicBezierEasing(0.2f, 0f, 0f, 1f)
    fun <T> spring() = spring<T>(dampingRatio = 0.8f, stiffness = Spring.StiffnessMediumLow)
    fun <T> springBouncy() = spring<T>(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMediumLow)
    fun <T> springSnappy() = spring<T>(dampingRatio = 0.85f, stiffness = Spring.StiffnessMedium)
}

val LocalReduceMotion = staticCompositionLocalOf { false }
val LocalSpacing = staticCompositionLocalOf { Spacing }
val LocalHapticStrength = staticCompositionLocalOf { HapticStrength.MEDIUM }

/** Scales animation duration by user's animation speed multiplier (2.0x = half duration, 0.5x = double). */
fun scaledDurationMs(baseMs: Int, speedScale: Float, reduceMotion: Boolean): Int {
    if (reduceMotion || speedScale <= 0f || baseMs <= 0) return 0
    return (baseMs / speedScale.coerceIn(0.25f, 3.0f)).toInt().coerceAtLeast(16)
}

@Composable
fun rememberScaledDuration(baseMs: Int): Int {
    val reduce = LocalReduceMotion.current
    val speed = LocalAnimationSpeedScale.current
    return remember(baseMs, speed, reduce) { scaledDurationMs(baseMs, speed, reduce) }
}

class SafaiHaptics(
    private val enabled: Boolean,
    private val composeHaptics: androidx.compose.ui.hapticfeedback.HapticFeedback,
    private val view: android.view.View,
    private val strength: HapticStrength = HapticStrength.MEDIUM
) {
    private val active: Boolean
        get() = enabled && strength != HapticStrength.OFF

    fun tap() {
        if (!active) return
        when (strength) {
            HapticStrength.OFF -> Unit
            HapticStrength.LIGHT -> composeHaptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
            HapticStrength.MEDIUM -> if (!view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)) {
                composeHaptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
            }
            HapticStrength.STRONG -> if (!view.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY)) {
                composeHaptics.performHapticFeedback(HapticFeedbackType.LongPress)
            }
        }
    }

    fun snap() {
        if (!active) return
        val constant = if (strength == HapticStrength.STRONG) {
            HapticFeedbackConstants.VIRTUAL_KEY
        } else {
            HapticFeedbackConstants.CLOCK_TICK
        }
        if (!view.performHapticFeedback(constant)) {
            composeHaptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        }
    }

    fun confirm() {
        if (!active) return
        val ok = when {
            strength == HapticStrength.LIGHT -> view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
            strength == HapticStrength.STRONG -> view.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
            android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.R ->
                view.performHapticFeedback(HapticFeedbackConstants.CONFIRM)
            else -> view.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY)
        }
        if (!ok) composeHaptics.performHapticFeedback(HapticFeedbackType.LongPress)
    }

    fun warning() {
        if (!active) return
        val ok = if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.R && strength != HapticStrength.STRONG) {
            view.performHapticFeedback(HapticFeedbackConstants.REJECT)
        } else {
            view.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
        }
        if (!ok) composeHaptics.performHapticFeedback(HapticFeedbackType.LongPress)
    }

    fun celebrate() {
        if (!active) return
        val ok = if (strength == HapticStrength.STRONG) {
            view.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
        } else if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.R) {
            view.performHapticFeedback(HapticFeedbackConstants.CONFIRM)
        } else {
            view.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY)
        }
        if (!ok) composeHaptics.performHapticFeedback(HapticFeedbackType.LongPress)
    }
}

@Composable
fun rememberSafaiHaptics(): SafaiHaptics {
    val enabled = LocalHapticsEnabled.current
    val strength = LocalHapticStrength.current
    val haptic = LocalHapticFeedback.current
    val view = LocalView.current
    return remember(enabled, strength, haptic, view) {
        SafaiHaptics(enabled = enabled, composeHaptics = haptic, view = view, strength = strength)
    }
}

@Composable
fun rememberAnimatorScaleZero(): Boolean {
    val c = LocalContext.current
    return remember {
        Settings.Global.getFloat(c.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f
    }
}

/** Press-down scale feedback (0.97) + ripple with double-tap protection. */
fun Modifier.pressScaleClickable(onClick: () -> Unit): Modifier = pressScaleClickable(debounceMs = 300L, onClick = onClick)

fun Modifier.pressScaleClickable(debounceMs: Long = 300L, onClick: () -> Unit): Modifier = composed {
    val reduce = LocalReduceMotion.current
    val src = remember { MutableInteractionSource() }
    val pressed by src.collectIsPressedAsState()
    var lastClickTime by remember { mutableLongStateOf(0L) }
    val s by animateFloatAsState(
        targetValue = if (pressed && !reduce) 0.97f else 1f,
        animationSpec = spring(0.6f, 800f),
        label = "press"
    )
    this.graphicsLayer {
        scaleX = s
        scaleY = s
    }.clickable(
        interactionSource = src,
        indication = ripple(),
        onClick = {
            val now = System.currentTimeMillis()
            if (now - lastClickTime >= debounceMs) {
                lastClickTime = now
                onClick()
            }
        }
    )
}

fun Modifier.shimmer(): Modifier = composed {
    val reduce = LocalReduceMotion.current || LocalIsPowerSaveMode.current
    val base = MaterialTheme.colorScheme.surfaceContainerHigh
    if (reduce) {
        return@composed background(base)
    }
    val t = rememberInfiniteTransition(label = "shimmer")
    val x by t.animateFloat(
        initialValue = -1f,
        targetValue = 2f,
        animationSpec = infiniteRepeatable(tween(1200, easing = LinearEasing)),
        label = "x"
    )
    val hi = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.65f)
    drawWithCache {
        val w = size.width
        val brush = Brush.linearGradient(
            listOf(base, hi, base),
            Offset(w * x, 0f),
            Offset(w * (x + 0.6f), size.height)
        )
        onDrawBehind { drawRect(brush) }
    }
}
