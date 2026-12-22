package com.example.ui.settings

import android.content.Context
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Calculate
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.ui.components.GlassDialog
import com.example.ui.theme.Danger
import com.example.ui.theme.GlassTokens
import com.example.ui.theme.LocalReduceMotion
import com.example.ui.theme.MonoMetricStyle
import com.example.ui.theme.Motion
import com.example.ui.theme.Spacing
import com.example.ui.theme.rememberSafaiHaptics

internal enum class VaultPinError {
    REAL_SHORT,
    DECOY_SHORT,
    DECOY_SAME_AS_REAL,
    ACK_REQUIRED,
    REAL_MISMATCH,
    DECOY_MISMATCH
}

internal object VaultPinValidator {
    const val MIN_LEN = 4
    const val MAX_LEN = 10

    fun validateCreate(
        realPin: String,
        decoyPin: String,
        acknowledged: Boolean
    ): VaultPinError? {
        if (realPin.length !in MIN_LEN..MAX_LEN || !realPin.all { it.isDigit() }) {
            return VaultPinError.REAL_SHORT
        }
        if (decoyPin.isNotEmpty()) {
            if (decoyPin.length !in MIN_LEN..MAX_LEN || !decoyPin.all { it.isDigit() }) {
                return VaultPinError.DECOY_SHORT
            }
            if (decoyPin == realPin) {
                return VaultPinError.DECOY_SAME_AS_REAL
            }
        }
        if (!acknowledged) {
            return VaultPinError.ACK_REQUIRED
        }
        return null
    }

    fun validateConfirm(
        realPin: String,
        decoyPin: String,
        confirmReal: String,
        confirmDecoy: String
    ): VaultPinError? {
        if (confirmReal != realPin) return VaultPinError.REAL_MISMATCH
        if (decoyPin.isNotEmpty() && confirmDecoy != decoyPin) return VaultPinError.DECOY_MISMATCH
        return null
    }

    fun maskedSummary(pin: String): String = "•".repeat(pin.length)
}

private fun VaultPinError.toMessage(context: Context): String = when (this) {
    VaultPinError.REAL_SHORT -> context.getString(R.string.vault_pin_err_real_short)
    VaultPinError.DECOY_SHORT -> context.getString(R.string.vault_pin_err_decoy_short)
    VaultPinError.DECOY_SAME_AS_REAL -> context.getString(R.string.vault_pin_err_same)
    VaultPinError.ACK_REQUIRED -> context.getString(R.string.vault_pin_err_ack)
    VaultPinError.REAL_MISMATCH -> context.getString(R.string.vault_pin_err_real_mismatch)
    VaultPinError.DECOY_MISMATCH -> context.getString(R.string.vault_pin_err_decoy_mismatch)
}

private enum class VaultPinStep { VERIFY_CURRENT, CREATE, CONFIRM }

@Composable
internal fun VaultPinSetupDialog(
    hasExistingPin: Boolean = false,
    onVerifyCurrentPin: (String) -> Boolean = { true },
    onSavePins: (realPin: String, decoyPin: String) -> Result<Unit>,
    onSuccess: () -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val haptics = rememberSafaiHaptics()
    val reduceMotion = LocalReduceMotion.current

    var step by remember(hasExistingPin) {
        mutableStateOf(if (hasExistingPin) VaultPinStep.VERIFY_CURRENT else VaultPinStep.CREATE)
    }
    var currentPin by remember { mutableStateOf("") }
    var showCurrent by remember { mutableStateOf(false) }

    var realPin by remember { mutableStateOf("") }
    var showReal by remember { mutableStateOf(false) }
    var decoyPin by remember { mutableStateOf("") }
    var showDecoy by remember { mutableStateOf(false) }
    var acknowledged by remember { mutableStateOf(false) }

    var confirmReal by remember { mutableStateOf("") }
    var showConfirmReal by remember { mutableStateOf(false) }
    var confirmDecoy by remember { mutableStateOf("") }
    var showConfirmDecoy by remember { mutableStateOf(false) }

    var pinErr by remember { mutableStateOf<String?>(null) }

    fun clearConfirmDrafts() {
        confirmReal = ""
        showConfirmReal = false
        confirmDecoy = ""
        showConfirmDecoy = false
    }

    fun wipeDrafts() {
        currentPin = ""
        showCurrent = false
        realPin = ""
        showReal = false
        decoyPin = ""
        showDecoy = false
        acknowledged = false
        clearConfirmDrafts()
        pinErr = null
    }

    DisposableEffect(Unit) {
        onDispose { wipeDrafts() }
    }

    fun handleDismiss() {
        wipeDrafts()
        onDismiss()
    }

    val totalSteps = if (hasExistingPin) 3 else 2
    val stepNumber = when (step) {
        VaultPinStep.VERIFY_CURRENT -> 1
        VaultPinStep.CREATE -> if (hasExistingPin) 2 else 1
        VaultPinStep.CONFIRM -> if (hasExistingPin) 3 else 2
    }

    val dialogIcon = when (step) {
        VaultPinStep.VERIFY_CURRENT -> Icons.Rounded.Lock
        VaultPinStep.CREATE -> Icons.Rounded.Calculate
        VaultPinStep.CONFIRM -> Icons.Rounded.VerifiedUser
    }
    val dialogTitle = when (step) {
        VaultPinStep.VERIFY_CURRENT -> stringResource(R.string.vault_pin_step_verify_title)
        VaultPinStep.CREATE -> stringResource(R.string.vault_pin_create_title)
        VaultPinStep.CONFIRM -> stringResource(R.string.vault_pin_confirm_title)
    }

    GlassDialog(
        onDismissRequest = ::handleDismiss,
        icon = dialogIcon,
        title = dialogTitle,
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .imePadding()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(Spacing.sm)
            ) {
                Surface(
                    shape = RoundedCornerShape(GlassTokens.PillCornerRadius),
                    color = MaterialTheme.colorScheme.secondaryContainer,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.testTag("vault_pin_step_pill")
                ) {
                    Text(
                        text = stringResource(R.string.vault_pin_step_indicator, stepNumber, totalSteps),
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSecondaryContainer,
                        modifier = Modifier.padding(horizontal = Spacing.sm, vertical = Spacing.xxs)
                    )
                }

                AnimatedContent(
                    targetState = step,
                    transitionSpec = {
                        if (reduceMotion) {
                            EnterTransition.None togetherWith ExitTransition.None
                        } else {
                            fadeIn(tween(Motion.Short)) togetherWith fadeOut(tween(Motion.Short))
                        }
                    },
                    label = "vault_pin_step"
                ) { activeStep ->
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(Spacing.sm)
                    ) {
                        when (activeStep) {
                            VaultPinStep.VERIFY_CURRENT -> {
                                Text(
                                    text = stringResource(R.string.vault_pin_step_verify_desc),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                VaultPinInputField(
                                    value = currentPin,
                                    onValueChange = {
                                        currentPin = it
                                        pinErr = null
                                    },
                                    label = stringResource(R.string.vault_pin_current_label),
                                    visible = showCurrent,
                                    onToggleVisible = { showCurrent = !showCurrent },
                                    imeAction = ImeAction.Done,
                                    isError = pinErr != null,
                                    fieldTag = "verify_current_pin_input"
                                )
                            }

                            VaultPinStep.CREATE -> {
                                Text(
                                    text = stringResource(R.string.vault_pin_create_desc),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                VaultPinInputField(
                                    value = realPin,
                                    onValueChange = {
                                        realPin = it
                                        pinErr = null
                                    },
                                    label = stringResource(R.string.vault_pin_real_label),
                                    visible = showReal,
                                    onToggleVisible = { showReal = !showReal },
                                    imeAction = ImeAction.Next,
                                    isError = pinErr != null && realPin.length < VaultPinValidator.MIN_LEN,
                                    fieldTag = "setup_real_pin_input"
                                )
                                VaultPinInputField(
                                    value = decoyPin,
                                    onValueChange = {
                                        decoyPin = it
                                        pinErr = null
                                    },
                                    label = stringResource(R.string.vault_pin_decoy_label),
                                    visible = showDecoy,
                                    onToggleVisible = { showDecoy = !showDecoy },
                                    imeAction = ImeAction.Done,
                                    isError = pinErr != null && decoyPin.isNotEmpty() &&
                                        (decoyPin.length < VaultPinValidator.MIN_LEN || decoyPin == realPin),
                                    fieldTag = "setup_decoy_pin_input"
                                )
                                Surface(
                                    shape = RoundedCornerShape(GlassTokens.RecessedCornerRadius),
                                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(RoundedCornerShape(GlassTokens.RecessedCornerRadius))
                                            .toggleable(
                                                value = acknowledged,
                                                role = Role.Checkbox,
                                                onValueChange = { checked ->
                                                    acknowledged = checked
                                                    pinErr = null
                                                }
                                            )
                                            .heightIn(min = 48.dp)
                                            .padding(horizontal = Spacing.sm, vertical = Spacing.xs)
                                            .testTag("vault_pin_ack_checkbox"),
                                        verticalAlignment = Alignment.Top,
                                        horizontalArrangement = Arrangement.spacedBy(Spacing.xs)
                                    ) {
                                        Checkbox(
                                            checked = acknowledged,
                                            onCheckedChange = null,
                                            modifier = Modifier.padding(top = 2.dp)
                                        )
                                        Text(
                                            text = stringResource(R.string.vault_pin_ack_text),
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.weight(1f)
                                        )
                                    }
                                }
                            }

                            VaultPinStep.CONFIRM -> {
                                Text(
                                    text = stringResource(R.string.vault_pin_confirm_desc),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Surface(
                                    shape = RoundedCornerShape(GlassTokens.RecessedCornerRadius),
                                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                                ) {
                                    Column(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = Spacing.sm, vertical = Spacing.xs),
                                        verticalArrangement = Arrangement.spacedBy(Spacing.xxs)
                                    ) {
                                        Text(
                                            text = stringResource(
                                                R.string.vault_pin_summary_real,
                                                VaultPinValidator.maskedSummary(realPin),
                                                realPin.length
                                            ),
                                            style = MonoMetricStyle,
                                            color = MaterialTheme.colorScheme.onSurface
                                        )
                                        if (decoyPin.isNotEmpty()) {
                                            Text(
                                                text = stringResource(
                                                    R.string.vault_pin_summary_decoy,
                                                    VaultPinValidator.maskedSummary(decoyPin),
                                                    decoyPin.length
                                                ),
                                                style = MonoMetricStyle,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                    }
                                }
                                VaultPinInputField(
                                    value = confirmReal,
                                    onValueChange = {
                                        confirmReal = it
                                        pinErr = null
                                    },
                                    label = stringResource(R.string.vault_pin_confirm_real_label),
                                    visible = showConfirmReal,
                                    onToggleVisible = { showConfirmReal = !showConfirmReal },
                                    imeAction = if (decoyPin.isNotEmpty()) ImeAction.Next else ImeAction.Done,
                                    isError = pinErr != null && confirmReal != realPin,
                                    fieldTag = "confirm_real_pin_input"
                                )
                                if (decoyPin.isNotEmpty()) {
                                    VaultPinInputField(
                                        value = confirmDecoy,
                                        onValueChange = {
                                            confirmDecoy = it
                                            pinErr = null
                                        },
                                        label = stringResource(R.string.vault_pin_confirm_decoy_label),
                                        visible = showConfirmDecoy,
                                        onToggleVisible = { showConfirmDecoy = !showConfirmDecoy },
                                        imeAction = ImeAction.Done,
                                        isError = pinErr != null && confirmDecoy != decoyPin,
                                        fieldTag = "confirm_decoy_pin_input"
                                    )
                                }
                            }
                        }
                    }
                }

                pinErr?.let { errText ->
                    Text(
                        text = errText,
                        style = MaterialTheme.typography.labelSmall,
                        color = Danger,
                        modifier = Modifier
                            .fillMaxWidth()
                            .semantics { liveRegion = LiveRegionMode.Polite }
                            .testTag("vault_pin_error_text")
                    )
                }
            }
        },
        confirmButton = {
            when (step) {
                VaultPinStep.VERIFY_CURRENT -> {
                    Button(
                        onClick = {
                            if (currentPin.isNotEmpty() && onVerifyCurrentPin(currentPin)) {
                                haptics.snap()
                                currentPin = ""
                                showCurrent = false
                                pinErr = null
                                step = VaultPinStep.CREATE
                            } else {
                                haptics.warning()
                                pinErr = context.getString(R.string.vault_pin_current_wrong)
                            }
                        },
                        shape = RoundedCornerShape(GlassTokens.PillCornerRadius),
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("vault_pin_verify_btn")
                    ) {
                        Text(
                            text = stringResource(R.string.vault_pin_verify_btn),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                VaultPinStep.CREATE -> {
                    Button(
                        onClick = {
                            val err = VaultPinValidator.validateCreate(realPin, decoyPin, acknowledged)
                            if (err != null) {
                                haptics.warning()
                                pinErr = err.toMessage(context)
                            } else {
                                haptics.snap()
                                clearConfirmDrafts()
                                pinErr = null
                                step = VaultPinStep.CONFIRM
                            }
                        },
                        shape = RoundedCornerShape(GlassTokens.PillCornerRadius),
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("vault_pin_next_btn")
                    ) {
                        Text(
                            text = stringResource(R.string.action_next),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                VaultPinStep.CONFIRM -> {
                    Button(
                        onClick = {
                            val err = VaultPinValidator.validateConfirm(realPin, decoyPin, confirmReal, confirmDecoy)
                            if (err != null) {
                                haptics.warning()
                                pinErr = err.toMessage(context)
                                return@Button
                            }
                            onSavePins(realPin, decoyPin)
                                .onSuccess {
                                    haptics.confirm()
                                    wipeDrafts()
                                    onSuccess()
                                }
                                .onFailure { failure ->
                                    haptics.warning()
                                    pinErr = failure.localizedMessage
                                        ?: context.getString(R.string.vault_pin_err_real_short)
                                }
                        },
                        shape = RoundedCornerShape(GlassTokens.PillCornerRadius),
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("save_vault_pin_btn")
                    ) {
                        Text(
                            text = stringResource(R.string.vault_pin_save_btn),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        },
        dismissButton = {
            if (step == VaultPinStep.CONFIRM) {
                TextButton(
                    onClick = {
                        haptics.tap()
                        clearConfirmDrafts()
                        pinErr = null
                        step = VaultPinStep.CREATE
                    },
                    shape = RoundedCornerShape(GlassTokens.PillCornerRadius),
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("vault_pin_back_btn")
                ) {
                    Text(stringResource(R.string.action_back), maxLines = 1)
                }
            } else {
                TextButton(
                    onClick = ::handleDismiss,
                    shape = RoundedCornerShape(GlassTokens.PillCornerRadius),
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("vault_pin_cancel_btn")
                ) {
                    Text(stringResource(R.string.action_cancel), maxLines = 1)
                }
            }
        }
    )
}

@Composable
private fun VaultPinInputField(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    visible: Boolean,
    onToggleVisible: () -> Unit,
    imeAction: ImeAction,
    isError: Boolean,
    fieldTag: String
) {
    OutlinedTextField(
        value = value,
        onValueChange = { candidate ->
            if (candidate.length <= VaultPinValidator.MAX_LEN && candidate.all { it.isDigit() }) {
                onValueChange(candidate)
            }
        },
        label = { Text(label) },
        singleLine = true,
        isError = isError,
        shape = RoundedCornerShape(GlassTokens.RecessedCornerRadius),
        keyboardOptions = KeyboardOptions(
            keyboardType = KeyboardType.NumberPassword,
            imeAction = imeAction
        ),
        visualTransformation = if (visible) VisualTransformation.None else PasswordVisualTransformation(),
        trailingIcon = {
            IconButton(
                onClick = onToggleVisible,
                modifier = Modifier
                    .size(48.dp)
                    .testTag("${fieldTag}_toggle")
            ) {
                Icon(
                    imageVector = if (visible) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                    contentDescription = stringResource(
                        if (visible) R.string.vault_pin_hide_cd else R.string.vault_pin_show_cd
                    ),
                    modifier = Modifier.size(20.dp)
                )
            }
        },
        modifier = Modifier
            .fillMaxWidth()
            .testTag(fieldTag)
    )
}
