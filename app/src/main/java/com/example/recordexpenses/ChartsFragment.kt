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

/** 图表 tab（Compose 升级版）：支持按周/月/年自由前后翻页回溯历史图表。 */
class ChartsFragment : Fragment() {

    private var viewModel: ChartsViewModel? = null
    private var currentType by mutableIntStateOf(ExpenseRepository.TYPE_EXPENSE)
    private var currentPeriod by mutableIntStateOf(ExpenseRepository.PERIOD_MONTH)
    private var periodOffset by mutableIntStateOf(0)
    private var chartData by mutableStateOf<ExpenseRepository.ChartData?>(null)
    private var errorText by mutableStateOf<String?>(null)
    private var generation = 0
    private var hidden by mutableStateOf(true)

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        val appContainer = (requireActivity().application as RecordExpensesApp).container
        viewModel = ViewModelProvider(requireActivity(), appContainer.viewModelFactory)
                .get(ChartsViewModel::class.java)

        if (savedInstanceState == null) {
            periodOffset = arguments?.getInt(KEY_PERIOD_OFFSET, 0) ?: 0
        } else {
            currentType = savedInstanceState.getInt(KEY_CURRENT_TYPE, ExpenseRepository.TYPE_EXPENSE)
            currentPeriod = savedInstanceState.getInt(KEY_CURRENT_PERIOD, ExpenseRepository.PERIOD_MONTH)
            periodOffset = savedInstanceState.getInt(KEY_PERIOD_OFFSET, 0)
        }

        return ComposeView(requireContext()).apply {
            setContent {
                RecordExpensesTheme {
                    ChartsScreen(
                        currentType = currentType,
                        currentPeriod = currentPeriod,
                        periodOffset = periodOffset,
                        chartData = chartData,
                        errorText = errorText,
                        hidden = hidden,
                        onReveal = { hidden = false },
                        onRetry = ::refresh,
                        onCurrent = {
                            periodOffset = 0
                            refresh()
                        },
                        onSwitchType = { type ->
                            if (currentType != type) {
                                currentType = type
                                refresh()
                            }
                        },
                        onSwitchPeriod = { period ->
                            if (currentPeriod != period) {
                                currentPeriod = period
                                periodOffset = 0
                                refresh()
                            }
                        },
                        onPreviousPeriod = {
                            periodOffset--
                            refresh()
                        },
                        onNextPeriod = {
                            if (periodOffset < 0) {
                                periodOffset++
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
        outState.putInt(KEY_PERIOD_OFFSET, periodOffset)
    }

    private fun refresh() {
        val request = ++generation
        chartData = null
        errorText = null
        viewModel?.loadChart(currentType, currentPeriod, periodOffset,
                { data ->
                    if (request == generation) chartData = data
                },
                {
                    if (request == generation) errorText = "加载失败，点此重试"
                })
    }

    override fun onResume() {
        super.onResume()
        hidden = ProfileStore(requireContext()).isDetailsAmountHidden()
        refresh()
    }

    companion object {
        fun forMonth(offset: Int) = ChartsFragment().apply {
            arguments = Bundle().apply { putInt(KEY_PERIOD_OFFSET, offset) }
        }

        private const val KEY_CURRENT_TYPE = "charts_current_type"
        private const val KEY_CURRENT_PERIOD = "charts_current_period"
        private const val KEY_PERIOD_OFFSET = "charts_period_offset"
    }
}
