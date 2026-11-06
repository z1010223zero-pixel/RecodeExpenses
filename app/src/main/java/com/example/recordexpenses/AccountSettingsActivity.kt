package com.example.recordexpenses

import android.net.Uri
import android.os.Bundle
import android.widget.Toast
import androidx.activity.result.ActivityResultLauncher
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.ComposeView
import androidx.lifecycle.ViewModelProvider
import com.example.recordexpenses.ui.AccountViewModel
import com.example.recordexpenses.ui.account.AccountSettingsScreen
import com.example.recordexpenses.ui.account.GenderDialog
import com.example.recordexpenses.ui.details.TextInputDialog
import com.example.recordexpenses.ui.theme.RecordExpensesTheme

/** 账户设置页（Compose 迁移版）：资料编辑/导出/重置，Ivy 风格。 */
class AccountSettingsActivity : AppCompatActivity() {

    private var profileStore: ProfileStore? = null
    private var viewModel: AccountViewModel? = null
    private var exportProfileLauncher: ActivityResultLauncher<String>? = null

    private var profile by mutableStateOf<ProfileStore.Profile?>(null)
    private var editFieldTitle by mutableStateOf("")
    private var editFieldValue by mutableStateOf("")
    private var editDialogVisible by mutableStateOf(false)
    private var genderDialogVisible by mutableStateOf(false)
    private var logoutDialogVisible by mutableStateOf(false)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        profileStore = ProfileStore(this)
        refreshProfile()
        val container = (application as RecordExpensesApp).container
        viewModel = ViewModelProvider(this, container.viewModelFactory)
                .get(AccountViewModel::class.java)
        exportProfileLauncher = registerForActivityResult(
                ActivityResultContracts.CreateDocument("application/json"), this::handleExportProfile)

        val composeView = ComposeView(this).apply {
            setContent {
                RecordExpensesTheme {
                    AccountSettingsScreen(
                            profile = profile,
                            onBack = { finish() },
                            onEditField = { title, current ->
                                editFieldTitle = title
                                editFieldValue = current
                                editDialogVisible = true
                            },
                            onGenderClick = { genderDialogVisible = true },
                            onExportProfile = ::launchExport,
                            onLogout = { logoutDialogVisible = true }
                    )
                    if (editDialogVisible) {
                        TextInputDialog(
                                title = editFieldTitle,
                                initialValue = editFieldValue,
                                placeholder = "",
                                onDismiss = { editDialogVisible = false },
                                onConfirm = { value ->
                                    editDialogVisible = false
                                    applyFieldEdit(editFieldTitle, value)
                                }
                        )
                    }
                    if (genderDialogVisible) {
                        GenderDialog(
                                onDismiss = { genderDialogVisible = false },
                                onConfirm = { gender ->
                                    genderDialogVisible = false
                                    profileStore?.updateGender(gender)
                                    refreshProfile()
                                    Toast.makeText(this@AccountSettingsActivity,
                                            R.string.save_success, Toast.LENGTH_SHORT).show()
                                }
                        )
                    }
                    if (logoutDialogVisible) {
                        com.example.recordexpenses.ui.common.MessageAlertDialog(
                                state = com.example.recordexpenses.ui.common.MessageDialogState(
                                        title = getString(R.string.logout),
                                        message = getString(R.string.logout_confirm_message),
                                        negative = getString(R.string.cancel),
                                        positive = getString(R.string.logout),
                                        onPositive = { performLogout() }
                                ),
                                onDismiss = { logoutDialogVisible = false }
                        )
                    }
                }
            }
        }
        setContentView(composeView)
    }

    override fun onResume() {
        super.onResume()
        refreshProfile()
    }

    private fun refreshProfile() {
        profile = profileStore?.profile ?: return
    }

    private fun applyFieldEdit(title: String, value: String) {
        val store = profileStore ?: return
        when (title) {
            getString(R.string.nickname) -> store.updateNickname(value)
            getString(R.string.phone) -> store.updatePhone(value)
            getString(R.string.wechat) -> store.updateWechat(value)
        }
        refreshProfile()
        Toast.makeText(this, R.string.save_success, Toast.LENGTH_SHORT).show()
    }

    private fun launchExport() {
        val store = profileStore ?: return
        RecordExpensesApp.suppressNextForegroundLock(this)
        exportProfileLauncher?.launch("profile-${store.profile.accountId}.json")
    }

    private fun handleExportProfile(uri: Uri?) {
        if (uri == null) {
            return
        }
        viewModel?.exportProfile(uri, {
            Toast.makeText(this, R.string.export_success, Toast.LENGTH_SHORT).show()
        }, { error ->
            Toast.makeText(this,
                    getString(R.string.export_failed) + ": " + error.message,
                    Toast.LENGTH_LONG).show()
        })
    }

    private fun performLogout() {
        viewModel?.logout({
            refreshProfile()
            Toast.makeText(this, R.string.logout_done, Toast.LENGTH_SHORT).show()
        }, {
            Toast.makeText(this, "操作失败，请重试", Toast.LENGTH_SHORT).show()
        })
    }
}
