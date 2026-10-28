package com.example.recordexpenses

import android.content.Intent
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.ComposeView
import androidx.fragment.app.Fragment
import androidx.lifecycle.ViewModelProvider
import com.example.recordexpenses.ui.MyViewModel
import com.example.recordexpenses.ui.mine.MyScreen
import com.example.recordexpenses.ui.theme.RecordExpensesTheme

/** 「我的」tab（Compose 迁移版）：保留 Fragment 壳，内容为 ComposeView。 */
class MyFragment : Fragment() {

    private var viewModel: MyViewModel? = null
    private var profileState by mutableStateOf<ProfileStore.Profile?>(null)
    private var statsState by mutableStateOf<ExpenseRepository.UserStats?>(null)

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        val appContainer = (requireActivity().application as RecordExpensesApp).container
        viewModel = ViewModelProvider(this, appContainer.viewModelFactory)
                .get(MyViewModel::class.java)
        val appVersion = try {
            requireContext().packageManager
                    .getPackageInfo(requireContext().packageName, 0).versionName ?: "unknown"
        } catch (exception: Exception) {
            "unknown"
        }

        return ComposeView(requireContext()).apply {
            setContent {
                RecordExpensesTheme {
                    profileState?.let { profile ->
                        MyScreen(
                            profile = profile,
                            stats = statsState,
                            onOpenAccount = { openActivity(AccountSettingsActivity::class.java) },
                            onOpenImportExport = { openActivity(SettingsActivity::class.java) },
                            onOpenSettings = { openActivity(SettingsActivity::class.java) },
                            appVersion = appVersion
                        )
                    }
                }
            }
        }
    }

    private fun openActivity(target: Class<*>) {
        startActivity(Intent(requireContext(), target))
    }

    override fun onResume() {
        super.onResume()
        profileState = ProfileStore(requireContext()).getProfile()
        viewModel?.loadStats(
            { stats -> statsState = stats },
            { /* 统计失败时保留旧值 */ }
        )
    }
}
