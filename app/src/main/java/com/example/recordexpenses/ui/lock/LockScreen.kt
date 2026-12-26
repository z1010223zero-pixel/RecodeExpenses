package com.example.recordexpenses.ui.lock

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.recordexpenses.R
import android.os.SystemClock
import com.example.recordexpenses.domain.PinVerifyOutcome
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * 启动密码校验页（现代卡片升级版）：锁头徽标 + 居中安全验证卡片 + 退避倒计时提示。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LockScreen(
    verifyPin: (String, (PinVerifyOutcome) -> Unit) -> Unit,
    initialFailCount: Int,
    initialLockoutUntilMs: Long,
    onUnlock: () -> Unit
) {
    var pin by remember { mutableStateOf("") }
    var verifying by remember { mutableStateOf(false) }
    var unlocked by remember { mutableStateOf(false) }
    var failCount by rememberSaveable { mutableIntStateOf(initialFailCount) }
    var lockoutUntilMs by rememberSaveable { mutableLongStateOf(initialLockoutUntilMs) }
    var nowMs by remember { mutableLongStateOf(SystemClock.elapsedRealtime()) }
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()

    LaunchedEffect(lockoutUntilMs) {
        while (SystemClock.elapsedRealtime() < lockoutUntilMs) {
            nowMs = SystemClock.elapsedRealtime()
            delay(500)
        }
        nowMs = SystemClock.elapsedRealtime()
    }
    val lockedOut = nowMs < lockoutUntilMs
    val inputEnabled = !lockedOut && !verifying && !unlocked
    val wrongPinMessage = stringResource(R.string.lock_wrong_pin)
    val tooManyAttemptsMessage = stringResource(R.string.lock_too_many_attempts)

    fun tryUnlock() {
        if (!inputEnabled) {
            return
        }
        val attempt = pin.trim()
        if (attempt.isEmpty()) {
            return
        }
        verifying = true
        verifyPin(attempt) { outcome ->
            verifying = false
            if (outcome.success) {
                unlocked = true
                pin = ""
                onUnlock()
            } else {
                failCount = outcome.failCount
                lockoutUntilMs = outcome.lockoutUntilMs
                pin = ""
                val locked = outcome.lockoutUntilMs > SystemClock.elapsedRealtime()
                scope.launch {
                    snackbarHostState.showSnackbar(
                        if (locked) tooManyAttemptsMessage else wrongPinMessage
                    )
                }
            }
        }
    }

    Scaffold(
        snackbarHost = { SnackbarHost(snackbarHostState) },
        containerColor = MaterialTheme.colorScheme.background
    ) { padding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(horizontal = 24.dp),
            contentAlignment = Alignment.Center
        ) {
            Surface(
                shape = RoundedCornerShape(28.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f)),
                shadowElevation = 4.dp,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 24.dp, vertical = 32.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Surface(
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.primaryContainer,
                        modifier = Modifier.size(64.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Outlined.Lock,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                modifier = Modifier.size(30.dp)
                            )
                        }
                    }
                    Spacer(Modifier.height(16.dp))
                    Text(
                        stringResource(R.string.lock_title),
                        fontSize = 20.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Spacer(Modifier.height(6.dp))
                    Text(
                        stringResource(R.string.lock_subtitle),
                        fontSize = 13.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center
                    )
                    if (lockedOut) {
                        Spacer(Modifier.height(10.dp))
                        val remainSeconds = (lockoutUntilMs - nowMs + 999) / 1000
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = MaterialTheme.colorScheme.errorContainer
                        ) {
                            Text(
                                stringResource(R.string.lock_retry_in_seconds, remainSeconds),
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onErrorContainer,
                                textAlign = TextAlign.Center,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                            )
                        }
                    }
                    Spacer(Modifier.height(24.dp))
                    OutlinedTextField(
                        value = pin,
                        onValueChange = {
                            if (inputEnabled) {
                                pin = it.filter { c -> c.isDigit() }.take(6)
                            }
                        },
                        modifier = Modifier.fillMaxWidth(),
                        label = { Text(stringResource(R.string.lock_pin_hint)) },
                        singleLine = true,
                        enabled = inputEnabled,
                        shape = RoundedCornerShape(16.dp),
                        visualTransformation = PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword)
                    )
                    Spacer(Modifier.height(20.dp))
                    Button(
                        onClick = { tryUnlock() },
                        shape = RoundedCornerShape(16.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.primaryContainer,
                            contentColor = MaterialTheme.colorScheme.onPrimaryContainer
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(52.dp),
                        enabled = pin.isNotEmpty() && inputEnabled
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.Center
                        ) {
                            if (verifying) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(18.dp),
                                    strokeWidth = 2.dp,
                                    color = LocalContentColor.current
                                )
                                Spacer(Modifier.width(8.dp))
                            }
                            Text(
                                stringResource(R.string.lock_unlock),
                                fontSize = 16.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }
            }
        }
    }
}
