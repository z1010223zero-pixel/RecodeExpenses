package com.example.recordexpenses.ui.lock

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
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
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.recordexpenses.R
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * 启动密码校验页（Compose + M3）。校验由调用方注入（异步回调），本组件只负责交互。
 * 失败次数与退避锁定截止时间由调用方持久化，这里仅镜像展示并倒计时。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LockScreen(
    verifyPin: (String, (com.example.recordexpenses.domain.PinVerifyOutcome) -> Unit) -> Unit,
    initialFailCount: Int,
    initialLockoutUntilMs: Long,
    onUnlock: () -> Unit
) {
    var pin by remember { mutableStateOf("") }
    var failCount by rememberSaveable { mutableIntStateOf(initialFailCount) }
    var lockoutUntilMs by rememberSaveable { mutableLongStateOf(initialLockoutUntilMs) }
    var nowMs by remember { mutableLongStateOf(System.currentTimeMillis()) }
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()

    // 锁定期间每秒刷新时钟驱动倒计时文案与按钮恢复
    LaunchedEffect(lockoutUntilMs) {
        while (System.currentTimeMillis() < lockoutUntilMs) {
            nowMs = System.currentTimeMillis()
            delay(500)
        }
        nowMs = System.currentTimeMillis()
    }
    val lockedOut = nowMs < lockoutUntilMs
    // @Composable 的 stringResource 不能在局部函数/协程里调用，先在组合上下文取好
    val wrongPinMessage = stringResource(R.string.lock_wrong_pin)
    val tooManyAttemptsMessage = stringResource(R.string.lock_too_many_attempts)

    fun tryUnlock() {
        if (lockedOut) {
            return
        }
        val attempt = pin.trim()
        if (attempt.isEmpty()) {
            return
        }
        verifyPin(attempt) { outcome ->
            if (outcome.success) {
                onUnlock()
            } else {
                failCount = outcome.failCount
                lockoutUntilMs = outcome.lockoutUntilMs
                pin = ""
                val locked = outcome.lockoutUntilMs > System.currentTimeMillis()
                scope.launch {
                    snackbarHostState.showSnackbar(
                        if (locked) tooManyAttemptsMessage else wrongPinMessage
                    )
                }
            }
        }
    }

    Scaffold(snackbarHost = { SnackbarHost(snackbarHostState) }) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(horizontal = 32.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Text(
                stringResource(R.string.lock_title),
                style = MaterialTheme.typography.headlineSmall
            )
            Spacer(Modifier.height(8.dp))
            Text(
                stringResource(R.string.lock_subtitle),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center
            )
            if (lockedOut) {
                Spacer(Modifier.height(8.dp))
                val remainSeconds = (lockoutUntilMs - nowMs + 999) / 1000
                Text(
                    stringResource(R.string.lock_retry_in_seconds, remainSeconds),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.error,
                    textAlign = TextAlign.Center
                )
            }
            Spacer(Modifier.height(32.dp))
            OutlinedTextField(
                value = pin,
                onValueChange = { pin = it.filter { c -> c.isDigit() }.take(6) },
                modifier = Modifier.fillMaxWidth(),
                label = { Text(stringResource(R.string.lock_pin_hint)) },
                singleLine = true,
                enabled = !lockedOut,
                visualTransformation = PasswordVisualTransformation(),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword)
            )
            Spacer(Modifier.height(24.dp))
            Button(
                onClick = { tryUnlock() },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(56.dp),
                enabled = pin.isNotEmpty() && !lockedOut
            ) {
                Text(stringResource(R.string.lock_unlock))
            }
        }
    }
}
