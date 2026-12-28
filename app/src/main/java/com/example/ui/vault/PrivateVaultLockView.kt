package com.example.ui.vault

import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.provider.Settings
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricPrompt
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Backspace
import androidx.compose.material.icons.rounded.Fingerprint
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.example.R
import com.example.core.DiagnosticsLogger
import com.example.core.SafeFileActions
import com.example.ui.components.PrimaryButton
import com.example.ui.components.SafaiCard
import com.example.ui.components.SafetyBadgeChip
import com.example.ui.theme.GlassTokens
import com.example.ui.theme.MonoMetricStyle
import com.example.ui.theme.Spacing
import com.example.ui.theme.Warning

internal tailrec fun Context.findFragmentActivity(): FragmentActivity? = when (this) {
    is FragmentActivity -> this
    is ContextWrapper -> baseContext.findFragmentActivity()
    else -> null
}

internal fun launchVaultBiometricPrompt(
    context: Context,
    onAuthenticated: () -> Unit,
    onAuthError: (String) -> Unit
) {
    val activity = context.findFragmentActivity()
    if (activity == null) {
        onAuthError("Biometric host activity unavailable")
        return
    }
    val bm = BiometricManager.from(context)
    val authenticators = BiometricManager.Authenticators.BIOMETRIC_STRONG or
        BiometricManager.Authenticators.DEVICE_CREDENTIAL
    when (bm.canAuthenticate(authenticators)) {
        BiometricManager.BIOMETRIC_SUCCESS -> {
            val executor = ContextCompat.getMainExecutor(context)
            val prompt = BiometricPrompt(
                activity,
                executor,
                object : BiometricPrompt.AuthenticationCallback() {
                    override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
                        onAuthenticated()
                    }

                    override fun onAuthenticationError(errorCode: Int, errString: CharSequence) {
                        if (errorCode != BiometricPrompt.ERROR_USER_CANCELED &&
                            errorCode != BiometricPrompt.ERROR_NEGATIVE_BUTTON
                        ) {
                            onAuthError(errString.toString())
                        }
                    }
                }
            )
            val promptInfo = BiometricPrompt.PromptInfo.Builder()
                .setTitle("Unlock Private Vault")
                .setSubtitle("Verify identity to decrypt private media")
                .setAllowedAuthenticators(authenticators)
                .build()
            prompt.authenticate(promptInfo)
        }
        BiometricManager.BIOMETRIC_ERROR_NONE_ENROLLED -> {
            onAuthError("Set up a device screen lock or fingerprint in Android Security Settings to unlock the Private Vault.")
        }
        else -> {
            onAuthError("Biometric or device credential security is not available on this device.")
        }
    }
}

@Composable
internal fun VaultLockedView(
    context: Context,
    diagnostics: DiagnosticsLogger,
    authError: String?,
    onUnlockClick: () -> Unit,
    onShowSnackbar: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .verticalScroll(rememberScrollState())
            .padding(Spacing.xl),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        val density = LocalDensity.current
        val shieldRequest = remember(context, density.density) {
            val px = with(density) { 168.dp.roundToPx().coerceAtLeast(168) }
            ImageRequest.Builder(context)
                .data(R.drawable.img_vault_shield)
                .size(px)
                .crossfade(true)
                .build()
        }
        Surface(
            modifier = Modifier.size(168.dp),
            shape = RoundedCornerShape(32.dp),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
        ) {
            val shieldPreviewPainter = if (LocalInspectionMode.current) {
                painterResource(R.drawable.img_vault_shield)
            } else null
            AsyncImage(
                model = shieldRequest,
                contentDescription = stringResource(R.string.vault_locked_title),
                placeholder = shieldPreviewPainter,
                error = shieldPreviewPainter,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
        }
        Spacer(Modifier.height(Spacing.lg))
        SafetyBadgeChip(
            text = "AES-256-GCM Hardware Keystore",
            icon = Icons.Rounded.VerifiedUser,
            tint = MaterialTheme.colorScheme.primary
        )
        Spacer(Modifier.height(Spacing.sm))
        Text(
            text = stringResource(R.string.vault_locked_title),
            style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.Bold
        )
        Spacer(Modifier.height(Spacing.xs))
        Text(
            text = stringResource(R.string.vault_locked_desc),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.widthIn(max = 340.dp)
        )
        if (authError != null) {
            Spacer(Modifier.height(Spacing.sm))
            Surface(
                shape = RoundedCornerShape(GlassTokens.RecessedCornerRadius),
                color = MaterialTheme.colorScheme.errorContainer,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(Spacing.sm), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = authError,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onErrorContainer
                    )
                    TextButton(
                        onClick = {
                            val res = SafeFileActions.openSystemIntent(
                                context = context,
                                primaryIntent = Intent(Settings.ACTION_SECURITY_SETTINGS),
                                diagnostics = diagnostics,
                                errorMessage = "Could not open device security settings"
                            )
                            if (!res.success && res.message != null) onShowSnackbar(res.message)
                        },
                        shape = RoundedCornerShape(GlassTokens.PillCornerRadius),
                        modifier = Modifier.heightIn(min = 48.dp)
                    ) {
                        Text("Open Security Settings")
                    }
                }
            }
        }
        Spacer(Modifier.height(Spacing.lg))
        PrimaryButton(
            text = stringResource(R.string.vault_unlock_btn),
            icon = Icons.Rounded.Fingerprint,
            onClick = onUnlockClick,
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 360.dp)
                .testTag("vault_unlock_btn")
        )
        Spacer(Modifier.height(Spacing.md))
        Surface(
            shape = RoundedCornerShape(GlassTokens.RecessedCornerRadius),
            color = Warning.copy(alpha = 0.12f),
            border = BorderStroke(1.dp, Warning.copy(alpha = 0.35f)),
            modifier = Modifier
                .widthIn(max = 360.dp)
                .fillMaxWidth()
                .testTag("vault_recovery_warning")
        ) {
            Row(
                modifier = Modifier.padding(Spacing.sm),
                verticalAlignment = Alignment.Top,
                horizontalArrangement = Arrangement.spacedBy(Spacing.xs)
            ) {
                Icon(Icons.Rounded.WarningAmber, contentDescription = null, tint = Warning, modifier = Modifier.size(18.dp))
                Text(
                    text = "Keys are bound to this device's Android Keystore. Uninstalling Safai permanently erases encrypted items unless you export a passphrase-protected .safai-vault backup.",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun DisguisedCalculatorKeypad(
    modifier: Modifier = Modifier,
    onSubmitCode: (String) -> Boolean,
    onBiometricFallback: () -> Unit
) {
    var display by remember { mutableStateOf("0") }
    var rawDigits by remember { mutableStateOf("") }

    fun appendToken(token: String) {
        if (token.all { it.isDigit() }) {
            rawDigits = (rawDigits + token).takeLast(12)
        } else if (token in listOf("+", "-", "×", "÷")) {
            rawDigits = ""
        }
        display = if (display == "0" && token.all { it.isDigit() }) token else (display + token).take(20)
    }

    fun evaluateDisplay(expr: String): String {
        val cleaned = expr.replace('×', '*').replace('÷', '/')
        val ops = listOf('+', '-', '*', '/')
        val opIdx = cleaned.indexOfFirst { it in ops && cleaned.indexOf(it) > 0 }
        if (opIdx <= 0) return expr
        val op = cleaned[opIdx]
        val left = cleaned.substring(0, opIdx).toDoubleOrNull() ?: return expr
        val right = cleaned.substring(opIdx + 1).toDoubleOrNull() ?: return expr
        val res = when (op) {
            '+' -> left + right
            '-' -> left - right
            '*' -> left * right
            '/' -> if (right == 0.0) Double.NaN else left / right
            else -> return expr
        }
        if (res.isNaN() || res.isInfinite()) return "Error"
        return if (res % 1.0 == 0.0) res.toLong().toString() else "%.4f".format(res).trimEnd('0').trimEnd('.')
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .navigationBarsPadding()
            .padding(Spacing.md),
        verticalArrangement = Arrangement.Bottom,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Column(
            modifier = Modifier.widthIn(max = 420.dp).fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(Spacing.sm)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Standard",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                IconButton(
                    onClick = onBiometricFallback,
                    modifier = Modifier.size(48.dp).testTag("calc_biometric_btn")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Fingerprint,
                        contentDescription = "Biometric unlock",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            SafaiCard(tonal = true) {
                Text(
                    text = display,
                    style = MonoMetricStyle.copy(fontSize = 36.sp, fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.onSurface,
                    textAlign = TextAlign.End,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.fillMaxWidth().padding(vertical = Spacing.sm)
                )
            }

            val rows = listOf(
                listOf("C", "⌫", "÷", "×"),
                listOf("7", "8", "9", "-"),
                listOf("4", "5", "6", "+"),
                listOf("1", "2", "3", "=")
            )

            rows.forEach { row ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(Spacing.xs)
                ) {
                    row.forEach { key ->
                        val isPrimary = key == "="
                        val isOp = key in listOf("÷", "×", "-", "+", "C", "⌫")
                        if (isPrimary) {
                            Surface(
                                shape = RoundedCornerShape(GlassTokens.RecessedCornerRadius),
                                color = MaterialTheme.colorScheme.primary,
                                contentColor = MaterialTheme.colorScheme.onPrimary,
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 60.dp)
                                    .clip(RoundedCornerShape(GlassTokens.RecessedCornerRadius))
                                    .combinedClickable(
                                        onClick = {
                                            val candidate = if (rawDigits.isNotEmpty()) rawDigits else display
                                            val unlocked = onSubmitCode(candidate)
                                            if (!unlocked) {
                                                display = evaluateDisplay(display)
                                                rawDigits = ""
                                            }
                                        },
                                        onLongClick = { onBiometricFallback() }
                                    )
                                    .testTag("calc_key_=")
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Text("=", fontSize = 20.sp, fontWeight = FontWeight.SemiBold)
                                }
                            }
                        } else {
                            FilledTonalButton(
                                onClick = {
                                    when (key) {
                                        "C" -> {
                                            display = "0"
                                            rawDigits = ""
                                        }
                                        "⌫" -> {
                                            rawDigits = rawDigits.dropLast(1)
                                            display = if (display.length <= 1) "0" else display.dropLast(1)
                                        }
                                        else -> appendToken(key)
                                    }
                                },
                                shape = RoundedCornerShape(GlassTokens.RecessedCornerRadius),
                                colors = if (isOp) {
                                    ButtonDefaults.filledTonalButtonColors(
                                        containerColor = MaterialTheme.colorScheme.secondaryContainer,
                                        contentColor = MaterialTheme.colorScheme.onSecondaryContainer
                                    )
                                } else {
                                    ButtonDefaults.filledTonalButtonColors(
                                        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                                        contentColor = MaterialTheme.colorScheme.onSurface
                                    )
                                },
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 60.dp)
                                    .testTag("calc_key_$key")
                            ) {
                                if (key == "⌫") {
                                    Icon(Icons.AutoMirrored.Rounded.Backspace, contentDescription = "Backspace")
                                } else {
                                    Text(key, fontSize = 20.sp, fontWeight = FontWeight.SemiBold)
                                }
                            }
                        }
                    }
                }
            }

            Button(
                onClick = { appendToken("0") },
                shape = RoundedCornerShape(GlassTokens.RecessedCornerRadius),
                colors = ButtonDefaults.filledTonalButtonColors(
                    containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                    contentColor = MaterialTheme.colorScheme.onSurface
                ),
                modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp).testTag("calc_key_0")
            ) {
                Text("0", fontSize = 20.sp, fontWeight = FontWeight.SemiBold)
            }
        }
    }
}
