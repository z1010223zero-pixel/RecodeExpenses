package com.example.recordexpenses

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.ComposeView
import androidx.fragment.app.Fragment
import androidx.lifecycle.ViewModelProvider
import com.example.recordexpenses.ui.ChartsViewModel
import com.example.recordexpenses.ui.charts.ChartsScreen
import com.example.recordexpenses.ui.theme.RecordExpensesTheme

/** 图表 tab（Compose 迁移版）：Fragment 壳保留，MPAndroidChart 经 AndroidView 互操作。 */
class ChartsFragment : Fragment() {

    private var viewModel: ChartsViewModel? = null
    private var currentType by mutableIntStateOf(ExpenseRepository.TYPE_EXPENSE)
    private var currentPeriod by mutableIntStateOf(ExpenseRepository.PERIOD_MONTH)
    private var chartData by mutableStateOf<ExpenseRepository.ChartData?>(null)
    private var errorText by mutableStateOf<String?>(null)

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        val appContainer = (requireActivity().application as RecordExpensesApp).container
        viewModel = ViewModelProvider(requireActivity(), appContainer.viewModelFactory)
                .get(ChartsViewModel::class.java)

        if (savedInstanceState != null) {
            currentType = savedInstanceState.getInt(KEY_CURRENT_TYPE, ExpenseRepository.TYPE_EXPENSE)
            currentPeriod = savedInstanceState.getInt(KEY_CURRENT_PERIOD, ExpenseRepository.PERIOD_MONTH)
        }

        return ComposeView(requireContext()).apply {
            setContent {
                RecordExpensesTheme {
                    ChartsScreen(
                        currentType = currentType,
                        currentPeriod = currentPeriod,
                        chartData = chartData,
                        errorText = errorText,
                        onSwitchType = { type ->
                            if (currentType != type) {
                                currentType = type
                                refresh()
                            }
                        },
                        onSwitchPeriod = { period ->
                            if (currentPeriod != period) {
                                currentPeriod = period
                                refresh()
                            }
                        }
                    )
                }
            }
        }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putInt(KEY_CURRENT_TYPE, currentType)
        outState.putInt(KEY_CURRENT_PERIOD, currentPeriod)
    }

    private fun refresh() {
        viewModel?.loadChart(currentType, currentPeriod,
                { data ->
                    chartData = data
                    errorText = null
                },
                { error ->
                    errorText = "图表加载失败：${error.message}"
                })
    }

    override fun onResume() {
        super.onResume()
        refresh()
    }

    companion object {
        private const val KEY_CURRENT_TYPE = "charts_current_type"
        private const val KEY_CURRENT_PERIOD = "charts_current_period"
    }
}
