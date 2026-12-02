package com.mangaos.app.presentation.security

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.mangaos.app.R
import com.mangaos.app.core.designsystem.Spacing
import com.mangaos.app.core.util.appString
import com.mangaos.app.di.ServiceLocator
import kotlinx.coroutines.delay

/**
 * The second-factor gate around the signed-in app.
 *
 * When the account has a PIN and this process has not been unlocked yet, nothing of the app is
 * composed: the PIN screen comes first. A guest, an account without a PIN and an app that is
 * already unlocked go straight through. The check is asynchronous, so the gate stays blank
 * instead of flashing the app for a frame and then locking it.
 */
@Composable
fun AppLockGate(uid: String?, content: @Composable () -> Unit) {
    var state by remember(uid) { mutableStateOf(Gate.CHECKING) }

    LaunchedEffect(uid) {
        state = when {
            uid == null -> Gate.OPEN
            ServiceLocator.appLock.isUnlocked(uid) -> Gate.OPEN
            ServiceLocator.appLock.isEnabled(uid) -> Gate.LOCKED
            else -> Gate.OPEN
        }
    }

    when (state) {
        Gate.OPEN -> content()
        Gate.CHECKING -> Box(Modifier.fillMaxSize())
        Gate.LOCKED -> PinUnlockScreen(
            uid = uid,
            onUnlocked = {
                uid?.let { ServiceLocator.appLock.markUnlocked(it) }
                state = Gate.OPEN
            },
        )
    }
}

private enum class Gate { CHECKING, LOCKED, OPEN }

/**
 * Enter the PIN. Six digits submit on their own; a wrong entry is counted, and after five wrong
 * entries the field waits out the lock instead of accepting more guesses.
 */
@Composable
private fun PinUnlockScreen(uid: String?, onUnlocked: () -> Unit) {
    var pin by remember { mutableStateOf("") }
    var error by remember { mutableStateOf(false) }
    var lockedUntil by remember { mutableLongStateOf(ServiceLocator.appLock.lockedUntil()) }
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    var checking by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        while (true) {
            now = System.currentTimeMillis()
            delay(500)
        }
    }

    val remaining = (lockedUntil - now).coerceAtLeast(0L)
    val locked = remaining > 0L

    LaunchedEffect(pin) {
        if (pin.length != PIN_LENGTH || locked || checking) return@LaunchedEffect
        val target = uid ?: return@LaunchedEffect
        checking = true
        val correct = runCatching { ServiceLocator.appLock.verify(target, pin) }.getOrDefault(false)
        checking = false
        if (correct) {
            ServiceLocator.appLock.clearFailures()
            onUnlocked()
        } else {
            val wait = ServiceLocator.appLock.registerFailure()
            if (wait > 0L) lockedUntil = System.currentTimeMillis() + wait
            error = true
            pin = ""
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(Spacing.xl),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Icon(
            imageVector = Icons.Outlined.Lock,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(34.dp),
        )
        Spacer(Modifier.height(Spacing.md))
        Text(
            text = appString(R.string.two_factor_unlock_title),
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(Spacing.xs))
        Text(
            text = if (locked) {
                appString(R.string.two_factor_locked, ((remaining + 999) / 1000).toString())
            } else {
                appString(R.string.two_factor_unlock_message)
            },
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(Spacing.lg))
        OutlinedTextField(
            value = pin,
            onValueChange = { value ->
                error = false
                pin = value.filter(Char::isDigit).take(PIN_LENGTH)
            },
            enabled = !locked,
            singleLine = true,
            isError = error,
            label = { Text(appString(R.string.two_factor_pin_label)) },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
            visualTransformation = PasswordVisualTransformation(),
            modifier = Modifier.fillMaxWidth(),
        )
        if (error) {
            Spacer(Modifier.height(Spacing.xs))
            Text(
                text = appString(
                    R.string.two_factor_pin_wrong,
                    ServiceLocator.appLock.attemptsLeft().toString(),
                ),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.error,
                textAlign = TextAlign.Center,
            )
        }
    }
}

private const val PIN_LENGTH = 6
