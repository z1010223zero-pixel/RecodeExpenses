package com.example.recordexpenses

import android.content.Intent
import android.os.Bundle
import android.view.View
import androidx.activity.result.ActivityResultLauncher
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.fragment.app.Fragment
import com.example.recordexpenses.ui.nav.NavBottomBar
import com.example.recordexpenses.ui.nav.NavTab
import com.example.recordexpenses.ui.theme.RecordExpensesTheme

/** 主界面（Compose 迁移版）：Fragment 容器 + Compose 底部导航栏 + 系统状态栏/导航栏安全区自动避让。 */
class NavigationActivity : AppCompatActivity() {

    private var recordLauncher: ActivityResultLauncher<Intent>? = null
    private var currentTab by mutableStateOf(NavTab.DETAILS)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // 启动密码校验统一由 RecordExpensesApp 的前台闸门处理
        // （冷启动与后台返回都会触发，此处不再自查避免双重跳转）

        setContentView(R.layout.activity_main_with_nav)
        val rootView = findViewById<View>(R.id.main_root)
        ViewCompat.setOnApplyWindowInsetsListener(rootView) { view, windowInsets ->
            val insets = windowInsets.getInsets(
                WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.displayCutout()
            )
            view.setPadding(insets.left, insets.top, insets.right, insets.bottom)
            WindowInsetsCompat.CONSUMED
        }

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
                    if (result.data!!.getBooleanExtra(EXTRA_RECORD_SAVED, false)) {
                        selectTab(NavTab.DETAILS)
                    }
                })

        if (savedInstanceState != null) {
            // 旋转重建：恢复选中 tab；容器内 Fragment 由 FragmentManager 自动还原，不重新 replace
            currentTab = savedInstanceState.getSerializable(KEY_CURRENT_TAB) as? NavTab
                    ?: NavTab.DETAILS
            if (supportFragmentManager.findFragmentById(R.id.container) == null) {
                selectTab(currentTab)
            }
        } else if (!handleOpenTabIntent(intent)) {
            selectTab(NavTab.DETAILS)
        }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putSerializable(KEY_CURRENT_TAB, currentTab)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleOpenTabIntent(intent)
    }

    /** 处理页内快捷入口（如明细页「图表」）的 tab 定向打开请求。 */
    private fun handleOpenTabIntent(intent: Intent?): Boolean {
        if (intent == null || !intent.getBooleanExtra(EXTRA_OPEN_TAB_CHARTS, false)) {
            return false
        }
        // 消费掉 extra：旋转重建时会读到旧 intent，不清理会再次强制跳 CHARTS
        intent.removeExtra(EXTRA_OPEN_TAB_CHARTS)
        selectTab(NavTab.CHARTS)
        return true
    }

    private fun selectTab(tab: NavTab) {
        currentTab = tab
        val currentFragment = supportFragmentManager.findFragmentById(R.id.container)
        if (currentFragment != null && fragmentClassFor(tab).isInstance(currentFragment)) {
            // 同 tab 重复点击不重建，保留列表滚动/筛选状态
            return
        }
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

    private fun fragmentClassFor(tab: NavTab): Class<out Fragment> = when (tab) {
        NavTab.DETAILS -> DetailsFragment::class.java
        NavTab.CHARTS -> ChartsFragment::class.java
        NavTab.DISCOVER -> DiscoverFragment::class.java
        NavTab.MY -> MyFragment::class.java
    }

    companion object {
        /** 跨页面传递 key 收敛为常量，避免多处硬编码字符串 typo 后静默失效。 */
        const val EXTRA_OPEN_TAB_CHARTS = "open_tab_charts"
        const val EXTRA_RECORD_SAVED = "record_saved"
        private const val KEY_CURRENT_TAB = "nav_current_tab"
    }
}
