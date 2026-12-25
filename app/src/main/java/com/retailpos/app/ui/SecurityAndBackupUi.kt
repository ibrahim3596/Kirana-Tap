package com.retailpos.app.ui

import android.content.Context
import android.content.ContextWrapper
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.fragment.app.FragmentActivity
import com.retailpos.app.security.BiometricUnlockHelper
import com.retailpos.app.security.PinHasher

fun findFragmentActivity(context: Context): FragmentActivity? {
    var current: Context? = context
    while (current is ContextWrapper) {
        if (current is FragmentActivity) return current
        current = current.baseContext
    }
    return current as? FragmentActivity
}

@Composable
fun AppLockGate(store: RetailStoreContract) {
    var pin by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }
    val activity = findFragmentActivity(LocalContext.current)
    val canUseDeviceUnlock = remember(activity) {
        activity != null && BiometricUnlockHelper.canUseDeviceUnlock(activity)
    }

    LaunchedEffect(canUseDeviceUnlock) {
        if (canUseDeviceUnlock && activity != null) {
            BiometricUnlockHelper.promptDeviceUnlock(
                activity = activity,
                onAuthenticated = { store.unlockWithDeviceCredential() },
                onError = { /* keep manual PIN & fallback button visible */ }
            )
        }
    }

    val attemptUnlock: (String) -> Unit = { candidate ->
        val cooldownMs = store.pinLockCooldownRemainingMs
        when {
            cooldownMs > 0L -> error = "Too many wrong attempts. Wait ${(cooldownMs / 1000L) + 1} seconds."
            !PinHasher.isValidFourDigitPin(candidate) -> error = "Enter your 4-digit PIN."
            store.verifyAppLockPin(candidate) -> error = null
            else -> {
                pin = ""
                val postCooldown = store.pinLockCooldownRemainingMs
                error = if (postCooldown > 0L) {
                    "Too many wrong attempts. Locked for 30 seconds."
                } else {
                    "Incorrect PIN. Try again."
                }
            }
        }
    }

    Surface(
        modifier = Modifier.fillMaxSize(),
        color = MaterialTheme.colorScheme.background,
        contentColor = MaterialTheme.colorScheme.onBackground
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .imePadding()
                .padding(horizontal = 24.dp),
            contentAlignment = Alignment.Center
        ) {
            Column(
                modifier = Modifier.widthIn(max = 360.dp).fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                KiranaTapBrandBadge(size = 56.dp)
                Text(
                    store.shopName,
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    textAlign = TextAlign.Center
                )
                Text(
                    "Enter 4-digit PIN",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center
                )
                Spacer(Modifier.height(4.dp))
                FormField(
                    label = "4-digit PIN",
                    value = pin,
                    onValueChange = { raw ->
                        val digits = raw.filter(Char::isDigit).take(4)
                        pin = digits
                        error = null
                        if (digits.length == 4) {
                            attemptUnlock(digits)
                        }
                    },
                    placeholder = "••••",
                    numeric = true,
                    secure = true
                )
                if (error != null) {
                    Text(
                        error.orEmpty(),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                        textAlign = TextAlign.Center
                    )
                }
                if (canUseDeviceUnlock && activity != null) {
                    SecondaryAction("Use phone lock / biometric", Modifier.fillMaxWidth()) {
                        BiometricUnlockHelper.promptDeviceUnlock(
                            activity = activity,
                            onAuthenticated = { store.unlockWithDeviceCredential() },
                            onError = { error = it }
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun AppLockSettingsDialog(
    store: RetailStoreContract,
    onDismiss: () -> Unit,
    onMessage: (String) -> Unit
) {
    val activity = findFragmentActivity(LocalContext.current)
    val needsInitialPin = !store.pinConfigured
    var mode by remember(store.pinConfigured) {
        mutableStateOf(if (needsInitialPin) "Set PIN" else "Toggle")
    }
    var currentPin by remember { mutableStateOf("") }
    var newPin by remember { mutableStateOf("") }
    var deviceVerified by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Owner App Lock") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    when {
                        needsInitialPin -> "Set a 4-digit owner PIN to turn on App Lock."
                        store.appLockEnabled -> "App lock is currently ON at startup."
                        else -> "App lock is currently OFF for faster billing."
                    },
                    style = MaterialTheme.typography.bodyMedium
                )
                if (!needsInitialPin) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf("Toggle", "Change PIN").forEach { option ->
                            FilterChip(
                                selected = mode == option,
                                onClick = { mode = option; error = null },
                                label = { Text(option) }
                            )
                        }
                    }
                }
                when (mode) {
                    "Set PIN" -> {
                        FormField(
                            "New 4-digit PIN",
                            newPin,
                            { newPin = it.filter(Char::isDigit).take(4); error = null },
                            "••••",
                            numeric = true,
                            secure = true
                        )
                    }
                    "Toggle" -> {
                        FormField(
                            "Confirm 4-digit PIN",
                            currentPin,
                            { currentPin = it.filter(Char::isDigit).take(4); error = null },
                            "••••",
                            numeric = true,
                            secure = true
                        )
                    }
                    "Change PIN" -> {
                        FormField(
                            "Current 4-digit PIN",
                            currentPin,
                            { currentPin = it.filter(Char::isDigit).take(4); error = null },
                            "••••",
                            numeric = true,
                            secure = true
                        )
                        FormField(
                            "New 4-digit PIN",
                            newPin,
                            { newPin = it.filter(Char::isDigit).take(4); error = null },
                            "••••",
                            numeric = true,
                            secure = true
                        )
                    }
                    else -> {
                        FormField(
                            "New 4-digit PIN",
                            newPin,
                            { newPin = it.filter(Char::isDigit).take(4); error = null },
                            "••••",
                            numeric = true,
                            secure = true
                        )
                    }
                }
                if (!needsInitialPin && activity != null && BiometricUnlockHelper.canUseDeviceUnlock(activity) && mode != "DeviceReset") {
                    TextButton(
                        onClick = {
                            BiometricUnlockHelper.promptDeviceUnlock(
                                activity = activity,
                                title = "Reset Owner PIN",
                                subtitle = "Verify your phone lock before setting a new 4-digit PIN",
                                onAuthenticated = {
                                    deviceVerified = true
                                    mode = "DeviceReset"
                                    error = null
                                },
                                onError = { error = it }
                            )
                        }
                    ) { Text("Forgot PIN? Verify with phone lock") }
                }
                if (error != null) Text(error.orEmpty(), color = MaterialTheme.colorScheme.error)
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    when (mode) {
                        "Set PIN" -> {
                            if (!PinHasher.isValidFourDigitPin(newPin)) {
                                error = "Enter a 4-digit numeric PIN."
                            } else if (store.configureOwnerPin(store.ownerPhone, newPin) &&
                                store.setAppLockEnabled(true, newPin)
                            ) {
                                onDismiss()
                                onMessage("Owner PIN saved and app lock turned on.")
                            } else {
                                error = "Could not save PIN. Please try again."
                            }
                        }
                        "Toggle" -> {
                            val target = !store.appLockEnabled
                            if (store.setAppLockEnabled(target, currentPin)) {
                                onDismiss()
                                onMessage(if (target) "App lock enabled. KiranaTap will ask for your PIN on launch." else "App lock turned off.")
                            } else {
                                error = "Incorrect owner PIN. Tap 'Forgot PIN? Verify with phone lock' below to reset."
                            }
                        }
                        "Change PIN" -> {
                            if (!PinHasher.isValidFourDigitPin(newPin)) {
                                error = "New PIN must be 4 digits."
                            } else if (store.changeOwnerPin(currentPin, newPin)) {
                                onDismiss()
                                onMessage("Owner PIN updated on this phone.")
                            } else {
                                error = "Current PIN did not match."
                            }
                        }
                        "DeviceReset" -> {
                            if (deviceVerified && store.resetPinWithDeviceCredential(newPin)) {
                                onDismiss()
                                onMessage("Owner PIN reset successfully.")
                            } else {
                                error = "Verify your phone lock and enter a 4-digit PIN."
                            }
                        }
                    }
                }
            ) {
                Text(
                    when (mode) {
                        "Set PIN" -> "Save & Turn On"
                        "Toggle" -> if (store.appLockEnabled) "Turn off lock" else "Turn on lock"
                        else -> "Save PIN"
                    }
                )
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

@Composable
fun BackupPassphraseDialog(
    isRestore: Boolean,
    busy: Boolean,
    errorText: String?,
    onDismiss: () -> Unit,
    onConfirm: (String) -> Unit
) {
    var passphrase by remember { mutableStateOf("") }
    var confirmPassphrase by remember { mutableStateOf("") }
    var localError by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = { if (!busy) onDismiss() },
        title = { Text(if (isRestore) "Restore encrypted backup" else "Create encrypted backup") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    if (isRestore) {
                        "Enter the backup passphrase. The file will be verified before replacing your current shop data."
                    } else {
                        "Choose a passphrase (4+ characters). You will need this passphrase to restore on any phone."
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                FormField("Backup passphrase", passphrase, { passphrase = it; localError = null }, "Passphrase", secure = true)
                if (!isRestore) {
                    FormField("Confirm passphrase", confirmPassphrase, { confirmPassphrase = it; localError = null }, "Re-enter passphrase", secure = true)
                }
                if (busy) {
                    LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                    Text(
                        if (isRestore) "Verifying and restoring backup…" else "Encrypting backup archive…",
                        style = MaterialTheme.typography.bodySmall
                    )
                }
                val displayedError = localError ?: errorText
                if (displayedError != null) Text(displayedError, color = MaterialTheme.colorScheme.error)
            }
        },
        confirmButton = {
            TextButton(
                enabled = !busy,
                onClick = {
                    when {
                        passphrase.length < 4 -> localError = "Passphrase must be at least 4 characters."
                        !isRestore && passphrase != confirmPassphrase -> localError = "Passphrases do not match."
                        else -> onConfirm(passphrase)
                    }
                }
            ) {
                Text(if (isRestore) "Verify & Restore" else "Choose save location")
            }
        },
        dismissButton = {
            TextButton(enabled = !busy, onClick = onDismiss) { Text("Cancel") }
        }
    )
}
