package com.example.recordexpenses

import android.os.Bundle
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.ViewModelProvider
import com.example.recordexpenses.model.Ledger
import com.example.recordexpenses.ui.LedgerManagementViewModel
import com.example.recordexpenses.ui.details.TextInputDialog
import com.example.recordexpenses.ui.ledger.LedgerManageScreen
import com.example.recordexpenses.ui.theme.RecordExpensesTheme

/** 账本管理页（Compose 迁移版）：新增/切换账本，Ivy 风格。 */
class LedgerManagementActivity : AppCompatActivity() {

    private var viewModel: LedgerManagementViewModel? = null

    private var ledgers by mutableStateOf<List<Ledger>>(emptyList())
    private var activeLedgerId by mutableStateOf(0L)
    private var addDialogVisible by mutableStateOf(false)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val container = (application as RecordExpensesApp).container
        viewModel = ViewModelProvider(this, container.viewModelFactory)
                .get(LedgerManagementViewModel::class.java)

        val composeView = ComposeView(this).apply {
            setContent {
                RecordExpensesTheme {
                    LedgerManageScreen(
                            ledgers = ledgers,
                            activeLedgerId = activeLedgerId,
                            onBack = { finish() },
                            onAddClick = { addDialogVisible = true },
                            onSwitchLedger = ::switchLedger
                    )
                    if (addDialogVisible) {
                        TextInputDialog(
                                title = stringResource(R.string.ledger_add),
                                initialValue = "",
                                placeholder = stringResource(R.string.ledger_name_hint),
                                onDismiss = { addDialogVisible = false },
                                onConfirm = { name ->
                                    addDialogVisible = false
                                    addLedger(name)
                                }
                        )
                    }
                }
            }
        }
        setContentView(composeView)
    }

    override fun onResume() {
        super.onResume()
        loadLedgers()
    }

    private fun loadLedgers() {
        viewModel?.loadLedgers({ bundle ->
            ledgers = bundle.ledgers
            activeLedgerId = bundle.activeLedgerId
        }, { Toast.makeText(this, "账本加载失败，请重试", Toast.LENGTH_SHORT).show() })
    }

    private fun addLedger(name: String) {
        viewModel?.addLedger(name, {
            Toast.makeText(this, R.string.ledger_add_success, Toast.LENGTH_SHORT).show()
            loadLedgers()
        }, { error -> Toast.makeText(this, error.message ?: "", Toast.LENGTH_SHORT).show() })
    }

    private fun switchLedger(ledger: Ledger) {
        viewModel?.switchLedger(ledger.id, {
            Toast.makeText(this, getString(R.string.ledger_switch_success, ledger.name), Toast.LENGTH_SHORT).show()
            loadLedgers()
        }, { Toast.makeText(this, "切换账本失败，请重试", Toast.LENGTH_SHORT).show() })
    }
}
