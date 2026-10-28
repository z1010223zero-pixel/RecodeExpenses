package com.example.recordexpenses

import android.content.Intent
import android.os.Bundle
import android.widget.Toast
import androidx.activity.result.ActivityResultLauncher
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.fragment.app.Fragment
import com.example.recordexpenses.ui.nav.NavBottomBar
import com.example.recordexpenses.ui.nav.NavTab
import com.example.recordexpenses.ui.theme.RecordExpensesTheme

/** 主界面（Compose 迁移版）：Fragment 容器 + Compose 底部导航栏。 */
class NavigationActivity : AppCompatActivity() {

    private var recordLauncher: ActivityResultLauncher<Intent>? = null
    private var currentTab by mutableStateOf(NavTab.DETAILS)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // 启动密码校验统一由 RecordExpensesApp 的 LockGateLifecycleCallbacks 处理
        // （冷启动与后台返回都会触发，此处不再自查避免双重跳转）

        setContentView(R.layout.activity_main_with_nav)
        val navBar = findViewById<androidx.compose.ui.platform.ComposeView>(R.id.compose_nav_bar)
        navBar.setContent {
            RecordExpensesTheme {
                NavBottomBar(
                        currentTab = currentTab,
                        onTabSelected = ::selectTab,
                        onRecordClick = {
                            recordLauncher?.launch(Intent(this, RecordActivity::class.java))
                        }
                )
            }
        }

        recordLauncher = registerForActivityResult(
                ActivityResultContracts.StartActivityForResult(), { result ->
                    if (result.resultCode != RESULT_OK || result.data == null) {
                        return@registerForActivityResult
                    }
                    if (result.data!!.getBooleanExtra("record_saved", false)) {
                        selectTab(NavTab.DETAILS)
                    }
                })

        if (!handleOpenTabIntent(intent)) {
            selectTab(NavTab.DETAILS)
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleOpenTabIntent(intent)
    }

    /** 处理页内快捷入口（如明细页「图表」）的 tab 定向打开请求。 */
    private fun handleOpenTabIntent(intent: Intent?): Boolean {
        if (intent == null || !intent.getBooleanExtra("open_tab_charts", false)) {
            return false
        }
        selectTab(NavTab.CHARTS)
        return true
    }

    private fun selectTab(tab: NavTab) {
        currentTab = tab
        val fragment: Fragment = when (tab) {
            NavTab.DETAILS -> DetailsFragment()
            NavTab.CHARTS -> ChartsFragment()
            NavTab.DISCOVER -> DiscoverFragment()
            NavTab.MY -> MyFragment()
        }
        supportFragmentManager.beginTransaction()
                .replace(R.id.container, fragment)
                .commit()
    }
}
