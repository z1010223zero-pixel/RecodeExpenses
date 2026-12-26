package com.example.recordexpenses

import android.os.Bundle
import android.os.SystemClock
import androidx.activity.ComponentActivity
import androidx.activity.OnBackPressedCallback
import androidx.activity.compose.setContent
import androidx.lifecycle.lifecycleScope
import com.example.recordexpenses.domain.PinLockPolicy
import com.example.recordexpenses.domain.PinVerifyGuard
import com.example.recordexpenses.domain.PinVerifyOutcome
import com.example.recordexpenses.ui.lock.LockScreen
import com.example.recordexpenses.ui.theme.RecordExpensesTheme
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.concurrent.atomic.AtomicBoolean

/** 启动密码校验页：Compose 迁移版，验证通过后进入主导航。 */
class LockActivity : ComponentActivity() {

    private lateinit var profileStore: ProfileStore
    private val verifyGuard = PinVerifyGuard()
    private val finishOnce = AtomicBoolean(false)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        profileStore = ProfileStore(this)
        // 返回键不允许退出锁屏（否则直接落到未解锁的主界面），改为退到桌面；
        // 回到前台时闸门会重新弹出本页
        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                moveTaskToBack(true)
            }
        })
        setContent {
            RecordExpensesTheme {
                LockScreen(
                    verifyPin = { pin, onResult -> verifyAsync(pin, onResult) },
                    initialFailCount = profileStore.getPinFailCount(),
                    initialLockoutUntilMs = PinLockPolicy.resolveEffectiveLockoutUntilElapsedMs(
                        wallLockoutUntilMs = profileStore.getPinLockoutUntil(),
                        elapsedLockoutUntilMs = profileStore.getPinLockoutElapsedUntil(),
                        nowWallMs = System.currentTimeMillis(),
                        nowElapsedMs = SystemClock.elapsedRealtime()
                    ),
                    onUnlock = { completeUnlock() }
                )
            }
        }
    }

    private fun completeUnlock() {
        if (!finishOnce.compareAndSet(false, true)) {
            return
        }
        if (!isFinishing && !isDestroyed) {
            setResult(RESULT_OK)
            finish()
        }
    }

    private fun verifyAsync(pin: String, onResult: (PinVerifyOutcome) -> Unit) {
        if (isFinishing || isDestroyed) {
            return
        }
        val token = verifyGuard.tryAcquire()
        if (token == 0L) {
            return
        }
        val job = lifecycleScope.launch(Dispatchers.IO) {
            var outcome: PinVerifyOutcome? = null
            try {
                val stored = profileStore.getPinHash() ?: ""
                val nowWall = System.currentTimeMillis()
                val nowElapsed = SystemClock.elapsedRealtime()
                val currentFailCount = profileStore.getPinFailCount()
                val currentLockoutUntil = PinLockPolicy.resolveEffectiveLockoutUntilElapsedMs(
                    wallLockoutUntilMs = profileStore.getPinLockoutUntil(),
                    elapsedLockoutUntilMs = profileStore.getPinLockoutElapsedUntil(),
                    nowWallMs = nowWall,
                    nowElapsedMs = nowElapsed
                )
                val evaluation = PinLockPolicy.evaluateAttempt(
                    pin = pin,
                    storedHash = stored,
                    currentFailCount = currentFailCount,
                    currentLockoutUntilMs = currentLockoutUntil,
                    nowMs = nowElapsed
                )
                if (!evaluation.blockedByLockout) {
                    if (evaluation.outcome.success) {
                        // 历史无盐摘要验证成功后透明升级为加盐格式，并仅在验证成功后清理退避状态
                        evaluation.upgradedPinHash?.let { profileStore.setPinHash(it) }
                        profileStore.setPinFailCount(0)
                        profileStore.setPinLockoutUntil(0L)
                        profileStore.setPinLockoutElapsedUntil(0L)
                    } else {
                        profileStore.setPinFailCount(evaluation.outcome.failCount)
                        if (evaluation.outcome.lockoutUntilMs != currentLockoutUntil) {
                            val nextElapsed = evaluation.outcome.lockoutUntilMs
                            profileStore.setPinLockoutElapsedUntil(nextElapsed)
                            profileStore.setPinLockoutUntil(
                                if (nextElapsed > nowElapsed) nowWall + (nextElapsed - nowElapsed) else 0L
                            )
                        }
                    }
                }
                outcome = evaluation.outcome
            } catch (ce: CancellationException) {
                throw ce
            } catch (_: Throwable) {
                val safeFailCount = runCatching { profileStore.getPinFailCount() }.getOrDefault(0)
                val safeLockoutUntil = runCatching {
                    PinLockPolicy.resolveEffectiveLockoutUntilElapsedMs(
                        wallLockoutUntilMs = profileStore.getPinLockoutUntil(),
                        elapsedLockoutUntilMs = profileStore.getPinLockoutElapsedUntil(),
                        nowWallMs = System.currentTimeMillis(),
                        nowElapsedMs = SystemClock.elapsedRealtime()
                    )
                }.getOrDefault(0L)
                outcome = PinVerifyOutcome(false, safeFailCount, safeLockoutUntil)
            } finally {
                if (outcome == null) {
                    verifyGuard.release(token, succeeded = false)
                }
            }

            val resolvedOutcome = outcome ?: return@launch
            withContext(Dispatchers.Main) {
                verifyGuard.release(token, succeeded = resolvedOutcome.success)
                if (!isFinishing && !isDestroyed) {
                    onResult(resolvedOutcome)
                }
            }
        }
        job.invokeOnCompletion { cause ->
            if (cause != null) {
                verifyGuard.release(token, succeeded = false)
            }
        }
    }
}
