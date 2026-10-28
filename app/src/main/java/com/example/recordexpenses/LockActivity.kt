package com.example.recordexpenses

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.OnBackPressedCallback
import androidx.activity.compose.setContent
import androidx.lifecycle.lifecycleScope
import com.example.recordexpenses.domain.PinLockPolicy
import com.example.recordexpenses.domain.PinVerifyOutcome
import com.example.recordexpenses.ui.lock.LockScreen
import com.example.recordexpenses.ui.theme.RecordExpensesTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** 启动密码校验页：Compose 迁移版，验证通过后进入主导航。 */
class LockActivity : ComponentActivity() {

    private lateinit var profileStore: ProfileStore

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
                    initialLockoutUntilMs = profileStore.getPinLockoutUntil(),
                    onUnlock = {
                        setResult(RESULT_OK)
                        finish()
                    }
                )
            }
        }
    }

    private fun verifyAsync(pin: String, onResult: (PinVerifyOutcome) -> Unit) {
        lifecycleScope.launch(Dispatchers.IO) {
            val stored = profileStore.getPinHash() ?: ""
            val ok = PinLockPolicy.verify(pin, stored)
            var failCount = profileStore.getPinFailCount()
            var lockoutUntil = profileStore.getPinLockoutUntil()
            if (ok) {
                // 历史无盐摘要验证成功后透明升级为加盐格式
                if (!PinLockPolicy.hasSaltedFormat(stored)) {
                    profileStore.setPinHash(PinLockPolicy.hash(pin))
                }
                failCount = 0
                lockoutUntil = 0L
                profileStore.setPinFailCount(0)
                profileStore.setPinLockoutUntil(0L)
            } else {
                failCount++
                profileStore.setPinFailCount(failCount)
                val lockout = PinLockPolicy.lockoutMillisFor(failCount)
                if (lockout > 0) {
                    lockoutUntil = System.currentTimeMillis() + lockout
                    profileStore.setPinLockoutUntil(lockoutUntil)
                }
            }
            withContext(Dispatchers.Main) {
                onResult(PinVerifyOutcome(ok, failCount, lockoutUntil))
            }
        }
    }
}
