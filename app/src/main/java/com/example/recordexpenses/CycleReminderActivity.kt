package com.example.recordexpenses

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import androidx.lifecycle.ViewModelProvider
import com.example.recordexpenses.ui.CycleReminderViewModel
import com.example.recordexpenses.ui.cyclereminder.CycleReminderScreen
import com.example.recordexpenses.ui.theme.RecordExpensesTheme

/** 周期提醒管理页：Compose 迁移版。 */
class CycleReminderActivity : ComponentActivity() {

    private val notificationPermissionLauncher =
            registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
                Toast.makeText(this,
                        getString(if (granted) R.string.reminder_permission_granted
                            else R.string.reminder_permission_denied),
                        Toast.LENGTH_SHORT).show()
            }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // 周期提醒到点也要发通知：入口处补上 Android 13+ 的运行时权限请求，
        // 否则只用本页的用户在 API 33+ 上通知会被静默丢弃
        requestNotificationPermissionIfNeeded()
        val container = (application as RecordExpensesApp).container
        val viewModel = ViewModelProvider(this, container.viewModelFactory)
                .get(CycleReminderViewModel::class.java)
        setContent {
            RecordExpensesTheme {
                CycleReminderScreen(viewModel = viewModel, onBack = { finish() })
            }
        }
    }

    private fun requestNotificationPermissionIfNeeded() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) {
            return
        }
        val permission = Manifest.permission.POST_NOTIFICATIONS
        if (ContextCompat.checkSelfPermission(this, permission)
                != PackageManager.PERMISSION_GRANTED) {
            notificationPermissionLauncher.launch(permission)
        }
    }
}
