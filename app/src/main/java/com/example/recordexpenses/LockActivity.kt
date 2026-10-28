package com.example.recordexpenses

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import com.example.recordexpenses.domain.PinLockPolicy
import com.example.recordexpenses.ui.lock.LockScreen
import com.example.recordexpenses.ui.theme.RecordExpensesTheme

/** 启动密码校验页：Compose 迁移版，验证通过后进入主导航。 */
class LockActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val profileStore = ProfileStore(this)
        setContent {
            RecordExpensesTheme {
                LockScreen(
                    verifyPin = { pin ->
                        val pinHash = profileStore.getPinHash()
                        PinLockPolicy.verify(pin, pinHash ?: "")
                    },
                    onUnlock = {
                        setResult(RESULT_OK)
                        finish()
                    }
                )
            }
        }
    }
}
