package com.example.recordexpenses

import android.content.ActivityNotFoundException
import android.content.Intent
import android.os.Bundle
import android.speech.RecognizerIntent
import android.util.Log
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.OnBackPressedCallback
import androidx.activity.result.ActivityResultLauncher
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.ComposeView
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import com.example.recordexpenses.domain.AiEntryPolicy
import com.example.recordexpenses.domain.AnomalyPolicy
import com.example.recordexpenses.domain.PaymentNotificationPolicy
import com.example.recordexpenses.domain.SaveResult
import com.example.recordexpenses.domain.VoiceEntryPolicy
import com.example.recordexpenses.model.Category
import com.example.recordexpenses.model.Expense
import com.example.recordexpenses.model.Ledger
import com.example.recordexpenses.notify.ReminderNotifier
import com.example.recordexpenses.ui.RecordViewModel
import com.example.recordexpenses.ui.record.RecordScreen
import com.example.recordexpenses.ui.record.appendAmountValue
import com.example.recordexpenses.ui.record.deleteAmountCharacter
import com.example.recordexpenses.ui.theme.RecordExpensesTheme
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** 记账页（Compose 迁移版）：Activity 壳保留，分类宫格与金额面板均为 M3 实现。 */
class RecordActivity : ComponentActivity() {

    private var viewModel: RecordViewModel? = null
    private var profileStore: ProfileStore? = null
    private lateinit var receiptLauncher: ActivityResultLauncher<String>
    private lateinit var voiceLauncher: ActivityResultLauncher<Intent>

    // 可组合状态
    private var currentType by mutableStateOf(0) // 0: 支出, 1: 收入, 2: 转账
    private var categories by mutableStateOf<List<Category>>(emptyList())
    private var selectedCategory by mutableStateOf<Category?>(null)
    private var selectedCategoryLabel by mutableStateOf("")
    private var amountText by mutableStateOf("0")
    private var noteText by mutableStateOf("")
    private var tagsText by mutableStateOf("")
    private var receiptUris by mutableStateOf<List<String>>(emptyList())
    private var panelVisible by mutableStateOf(false)
    private var transferTargets by mutableStateOf<List<Ledger>>(emptyList())
    private var selectedTargetLedger: Ledger? = null

    // 弹窗状态
    private var noteDialogVisible by mutableStateOf(false)
    private var tagsDialogVisible by mutableStateOf(false)
    private var aiDialogVisible by mutableStateOf(false)
    private var aiDraft by mutableStateOf<AiEntryPolicy.AiDraft?>(null)
    private var transferPickerVisible by mutableStateOf(false)

    private var lastSavedExpense: Expense? = null
    private var savedCount = 0

    // 旋转恢复与 AI 跨类型回填用：分类/账本异步加载完成后按名称/ID 回填选中项
    private var pendingSelectedCategoryName: String? = null
    private var pendingTargetLedgerId = -1L

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val container = (application as RecordExpensesApp).container
        viewModel = ViewModelProvider(this, container.viewModelFactory)
                .get(RecordViewModel::class.java)
        profileStore = ProfileStore(this)
        receiptLauncher = registerForActivityResult(
                ActivityResultContracts.GetMultipleContents(), this::onReceiptsPicked)
        voiceLauncher = registerForActivityResult(
                ActivityResultContracts.StartActivityForResult(), this::onVoiceResult)
        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                finishWithResult()
            }
        })

        val composeView = ComposeView(this).apply {
            setContent {
                RecordExpensesTheme {
                    RecordScreen(
                            currentType = currentType,
                            categories = categories,
                            selectedCategoryName = selectedCategory?.name,
                            selectedCategoryLabel = selectedCategoryLabel,
                            amountText = amountText,
                            noteText = noteText,
                            tagsText = tagsText,
                            receiptCount = receiptUris.size,
                            panelVisible = panelVisible,
                            noteDialogVisible = noteDialogVisible,
                            tagsDialogVisible = tagsDialogVisible,
                            aiDialogVisible = aiDialogVisible,
                            aiDraft = aiDraft,
                            transferPickerVisible = transferPickerVisible,
                            transferTargets = transferTargets,
                            onTypeSwitch = ::switchType,
                            onCancel = ::finishWithResult,
                            onCategoryClick = ::onCategoryClick,
                            onSelectedCategoryClick = ::showTransferTargetPicker,
                            onPanelBack = ::hideAmountPanel,
                            onNoteClick = { noteDialogVisible = true },
                            onNoteConfirm = { text ->
                                noteDialogVisible = false
                                noteText = text
                                applyCategoryRecommendation(text)
                            },
                            onNoteDismiss = { noteDialogVisible = false },
                            onTagsClick = { tagsDialogVisible = true },
                            onTagsConfirm = { text ->
                                tagsDialogVisible = false
                                tagsText = text
                            },
                            onTagsDismiss = { tagsDialogVisible = false },
                            onReceiptClick = {
                                RecordExpensesApp.suppressNextForegroundLock(this@RecordActivity)
                                receiptLauncher.launch("image/*")
                            },
                            onVoiceClick = ::startVoiceRecognition,
                            onAiClick = { startAiParsing() },
                            onAiConfirm = { text ->
                                aiDialogVisible = false
                                if (text.isNotEmpty()) {
                                    requestAiDraft(text)
                                }
                            },
                            onAiDismiss = { aiDialogVisible = false },
                            onAiDraftConfirm = {
                                val draft = aiDraft
                                aiDraft = null
                                draft?.let(::applyAiDraft)
                            },
                            onAiDraftDismiss = { aiDraft = null },
                            onTransferPick = { ledger ->
                                selectedTargetLedger = ledger
                                selectedCategoryLabel =
                                        getString(R.string.transfer_target_selected, ledger.name)
                                transferPickerVisible = false
                            },
                            onTransferPickerDismiss = { transferPickerVisible = false },
                            onKey = { value -> amountText = appendAmountValue(amountText, value) },
                            onClear = { amountText = "0" },
                            onDelete = { amountText = deleteAmountCharacter(amountText) },
                            onDone = ::saveCurrentExpense
                    )
                }
            }
        }
        setContentView(composeView)

        if (savedInstanceState != null) {
            restoreFormState(savedInstanceState)
        } else {
            loadCategories()
        }
        applyPaymentNoticePrefill(savedInstanceState)
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        // 记账表单旋转/进程恢复不清空：金额、备注、标签、票据、分类与转账目标全部持久化
        outState.putInt(KEY_TYPE, currentType)
        outState.putString(KEY_AMOUNT, amountText)
        outState.putString(KEY_NOTE, noteText)
        outState.putString(KEY_TAGS, tagsText)
        outState.putStringArrayList(KEY_RECEIPTS, ArrayList(receiptUris))
        outState.putString(KEY_CATEGORY, selectedCategory?.name)
        outState.putString(KEY_CATEGORY_LABEL, selectedCategoryLabel)
        outState.putLong(KEY_TARGET_LEDGER, selectedTargetLedger?.id ?: -1L)
        outState.putBoolean(KEY_PANEL_VISIBLE, panelVisible)
    }

    private fun restoreFormState(state: Bundle) {
        currentType = state.getInt(KEY_TYPE, 0)
        amountText = state.getString(KEY_AMOUNT, "0") ?: "0"
        noteText = state.getString(KEY_NOTE, "") ?: ""
        tagsText = state.getString(KEY_TAGS, "") ?: ""
        receiptUris = state.getStringArrayList(KEY_RECEIPTS) ?: emptyList()
        selectedCategoryLabel = state.getString(KEY_CATEGORY_LABEL, "") ?: ""
        panelVisible = state.getBoolean(KEY_PANEL_VISIBLE, false)
        pendingSelectedCategoryName = state.getString(KEY_CATEGORY)
        pendingTargetLedgerId = state.getLong(KEY_TARGET_LEDGER, -1L)
        if (currentType == 2) {
            loadTransferTargets()
        } else {
            loadCategories()
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        applyPaymentNoticePrefill(null)
    }

    private fun onReceiptsPicked(uris: List<android.net.Uri>) {
        // content:// 的临时读授权重启即失效，先拷进应用私有目录再入库
        lifecycleScope.launch(Dispatchers.IO) {
            val persisted = uris.take(9).mapNotNull { LocalImageStore.persist(applicationContext, it) }
            withContext(Dispatchers.Main) {
                if (persisted.isNotEmpty()) {
                    receiptUris = persisted
                }
            }
        }
    }

    private fun onVoiceResult(result: androidx.activity.result.ActivityResult) {
        if (result.resultCode != RESULT_OK || result.data == null) {
            return
        }
        val results = result.data!!.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)
        if (!results.isNullOrEmpty()) {
            handleVoiceTranscript(results[0])
        }
    }

    /** 支付通知监听（P6-3）：通知点击带入金额/类型/备注，仅在首次创建时预填一次。 */
    private fun applyPaymentNoticePrefill(savedInstanceState: Bundle?) {
        if (savedInstanceState != null) {
            return
        }
        val intent = getIntent()
        if (intent == null ||
                !intent.getBooleanExtra(PaymentNotificationPolicy.EXTRA_FROM_PAYMENT, false)) {
            return
        }
        // 本 Activity 已在栈顶时再点通知会走 onNewIntent：表单有草稿时不覆盖用户输入
        val hasDraft = amountText != "0" || noteText.isNotEmpty() || tagsText.isNotEmpty()
                || selectedCategory != null || receiptUris.isNotEmpty()
        if (hasDraft) {
            Toast.makeText(this, R.string.payment_notice_prefill_skipped, Toast.LENGTH_LONG).show()
            return
        }
        var type = intent.getIntExtra(PaymentNotificationPolicy.EXTRA_TYPE, 0)
        if (type != 0 && type != 1) {
            type = 0
        }
        switchType(type)
        val amount = intent.getDoubleExtra(PaymentNotificationPolicy.EXTRA_AMOUNT, 0.0)
        if (amount > 0) {
            amountText = if (amount % 1 == 0.0) amount.toLong().toString() else amount.toString()
        }
        val note = intent.getStringExtra(PaymentNotificationPolicy.EXTRA_NOTE)
        if (!note.isNullOrBlank()) {
            noteText = note.trim()
            applyCategoryRecommendation(noteText)
        }
        panelVisible = true
        Toast.makeText(this, R.string.payment_notice_prefilled, Toast.LENGTH_LONG).show()
    }

    private fun switchType(type: Int) {
        currentType = type
        selectedCategory = null
        selectedTargetLedger = null
        amountText = "0"
        noteText = ""
        if (type == 2) {
            loadTransferTargets()
            selectedCategoryLabel = getString(R.string.transfer_target_hint)
            panelVisible = true
        } else {
            panelVisible = false
            selectedCategoryLabel = ""
            loadCategories()
        }
    }

    private fun loadTransferTargets() {
        viewModel?.loadTransferTargets({ targets ->
            transferTargets = targets
            val pendingId = pendingTargetLedgerId
            if (pendingId >= 0) {
                selectedTargetLedger = targets.firstOrNull { it.id == pendingId }
                pendingTargetLedgerId = -1L
            }
        }, { error ->
            Log.e(TAG, "loadTransferTargets failed", error)
            Toast.makeText(this, "账本加载失败，请重试", Toast.LENGTH_SHORT).show()
        })
    }

    private fun loadCategories() {
        viewModel?.loadCategories(currentType, { loaded ->
            categories = loaded
            val pendingName = pendingSelectedCategoryName
            if (pendingName != null) {
                val matched = loaded.firstOrNull { it.name == pendingName }
                selectedCategory = matched
                if (matched != null && selectedCategoryLabel.isEmpty()) {
                    selectedCategoryLabel = matched.name
                }
                pendingSelectedCategoryName = null
            }
        }, { error ->
            Log.e(TAG, "loadCategories failed", error)
            Toast.makeText(this, "分类加载失败，请重试", Toast.LENGTH_SHORT).show()
        })
    }

    private fun onCategoryClick(category: Category) {
        selectedCategory = category
        selectedCategoryLabel = category.name
        panelVisible = true
    }

    private fun hideAmountPanel() {
        panelVisible = false
        selectedCategory = null
        selectedCategoryLabel = ""
    }

    private fun showTransferTargetPicker() {
        if (transferTargets.isEmpty()) {
            Toast.makeText(this, R.string.transfer_no_target, Toast.LENGTH_SHORT).show()
            return
        }
        transferPickerVisible = true
    }

    /** 自动分类推荐（PRD V1.5）：备注确认后按历史推荐并自动选中，用户仍可手改。 */
    private fun applyCategoryRecommendation(note: String) {
        if (currentType == 2) {
            return
        }
        viewModel?.recommendCategory(note, currentType, { recommended ->
            if (recommended.isNullOrEmpty()) {
                return@recommendCategory
            }
            val match = categories.firstOrNull { it.name == recommended }
            if (match != null) {
                selectedCategory = match
                selectedCategoryLabel = getString(R.string.category_recommended, match.name)
                panelVisible = true
            }
        })
    }

    private fun saveCurrentExpense() {
        if (currentType == 2) {
            saveCurrentTransfer()
            return
        }
        val category = selectedCategory
        if (category == null) {
            Toast.makeText(this, "请选择类目", Toast.LENGTH_SHORT).show()
            return
        }
        val amount = try {
            amountText.toDouble()
        } catch (exception: NumberFormatException) {
            Toast.makeText(this, "金额格式不正确", Toast.LENGTH_SHORT).show()
            return
        }
        if (amount <= 0) {
            Toast.makeText(this, "金额必须大于 0", Toast.LENGTH_SHORT).show()
            return
        }
        saveExpense(category, amount)
    }

    private fun saveExpense(category: Category, amount: Double) {
        viewModel?.save(currentType, amount, category.name, noteText, tagsText,
                { result ->
                    if (result is SaveResult.Success) {
                        lastSavedExpense = result.expense
                        savedCount++
                        if (receiptUris.isNotEmpty() && lastSavedExpense != null && lastSavedExpense!!.id > 0L) {
                            viewModel?.saveReceipts(lastSavedExpense!!.id,
                                    ArrayList(receiptUris), { }, { error ->
                                        Log.e(TAG, "saveReceipts failed", error)
                                    })
                        }
                        // 记账成功即返回首页（明细页），用户可直接看到新账单
                        checkAnomalyQuietly(category.name)
                        Toast.makeText(this,
                                getString(R.string.record_saved_snackbar, category.name),
                                Toast.LENGTH_SHORT).show()
                        finishWithResult()
                        return@save
                    }
                    if (result is SaveResult.Invalid) {
                        Toast.makeText(this, result.message, Toast.LENGTH_SHORT).show()
                    }
                },
                { error ->
                    Log.e(TAG, "saveExpense failed", error)
                    Toast.makeText(this, "保存失败，请重试", Toast.LENGTH_SHORT).show()
                })
    }

    /** 转账保存（PRD §5.1.4）：不计入收支统计，撤销链路与普通记账一致。 */
    private fun saveCurrentTransfer() {
        val target = selectedTargetLedger
        if (target == null) {
            Toast.makeText(this, R.string.transfer_pick_required, Toast.LENGTH_SHORT).show()
            return
        }
        val amount = try {
            amountText.toDouble()
        } catch (exception: NumberFormatException) {
            Toast.makeText(this, "金额格式不正确", Toast.LENGTH_SHORT).show()
            return
        }
        if (amount <= 0) {
            Toast.makeText(this, "金额必须大于 0", Toast.LENGTH_SHORT).show()
            return
        }
        viewModel?.saveTransfer(target.id, amount, noteText,
                { result ->
                    if (result is SaveResult.Success) {
                        lastSavedExpense = result.expense
                        savedCount++
                        Toast.makeText(this, getString(R.string.transfer_saved_toast), Toast.LENGTH_SHORT).show()
                        finishWithResult()
                        return@saveTransfer
                    }
                    if (result is SaveResult.Invalid) {
                        Toast.makeText(this, result.message, Toast.LENGTH_SHORT).show()
                    }
                },
                { error ->
                    Log.e(TAG, "saveTransfer failed", error)
                    Toast.makeText(this, "转账失败，请重试", Toast.LENGTH_SHORT).show()
                })
    }

    /** 语音记账（PRD V2）：系统识别 → VoiceEntryPolicy 解析 → 自动填金额/分类/备注。 */
    private fun startVoiceRecognition() {
        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
        intent.putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL,
                RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
        intent.putExtra(RecognizerIntent.EXTRA_LANGUAGE, "zh-CN")
        intent.putExtra(RecognizerIntent.EXTRA_PROMPT, getString(R.string.voice_prompt))
        try {
            RecordExpensesApp.suppressNextForegroundLock(this)
            voiceLauncher.launch(intent)
        } catch (exception: ActivityNotFoundException) {
            Toast.makeText(this, R.string.voice_unavailable, Toast.LENGTH_LONG).show()
        }
    }

    private fun handleVoiceTranscript(transcript: String) {
        val categoryNames = categories.map { it.name }
        val parsed = VoiceEntryPolicy.parse(transcript, categoryNames)

        val summary = StringBuilder(getString(R.string.voice_recognized_prefix))
        var anyFilled = false
        val parsedAmount = parsed.amount
        if (parsedAmount != null && parsedAmount > 0) {
            amountText = if (parsedAmount % 1 == 0.0) {
                parsedAmount.toLong().toString()
            } else {
                parsedAmount.toString()
            }
            summary.append(" 金额 ").append(amountText)
            anyFilled = true
        }
        if (parsed.category != null) {
            val match = categories.firstOrNull { it.name == parsed.category }
            if (match != null) {
                selectedCategory = match
                selectedCategoryLabel = match.name
                summary.append(" 分类 ").append(match.name)
                anyFilled = true
            }
        }
        if (parsed.cleanedNote.isNotEmpty()) {
            noteText = parsed.cleanedNote
            summary.append(" 备注「").append(noteText).append("」")
            anyFilled = true
        }
        panelVisible = true
        Toast.makeText(this,
                if (anyFilled) summary.toString() else getString(R.string.voice_parse_empty),
                Toast.LENGTH_LONG).show()
    }

    /** 大模型自动记账（PRD V2）：粘贴账单文本 → AI 解析草稿 → 确认后填表单。 */
    private fun startAiParsing() {
        val store = profileStore
        if (store == null || !store.isAiConfigured()) {
            Toast.makeText(this, R.string.ai_not_configured, Toast.LENGTH_LONG).show()
            startActivity(Intent(this, SettingsActivity::class.java))
            return
        }
        aiDialogVisible = true
    }

    private fun requestAiDraft(text: String) {
        val store = profileStore ?: return
        Toast.makeText(this, R.string.ai_parsing, Toast.LENGTH_SHORT).show()
        viewModel?.aiDraft(store.aiEndpoint, store.aiModel, store.aiApiKey, text, currentType,
                { draft ->
                    if (!isFinishing && !isDestroyed) {
                        if (draft == null) {
                            Toast.makeText(this, R.string.ai_parse_failed, Toast.LENGTH_LONG).show()
                        } else {
                            aiDraft = draft
                        }
                    }
                },
                { error ->
                    Log.e(TAG, "aiDraft failed", error)
                    Toast.makeText(this,
                            getString(R.string.ai_parse_failed) + ": " + error.message,
                            Toast.LENGTH_LONG).show()
                })
    }

    private fun applyAiDraft(draft: AiEntryPolicy.AiDraft) {
        val sameType = (draft.type == currentType)
        // 先设置 pendingSelectedCategoryName，确保跨收支类型切换触发异步 loadCategories 后能准确回填
        pendingSelectedCategoryName = draft.category.ifEmpty { null }
        switchType(draft.type)
        val amount = draft.amount
        amountText = if (amount % 1 == 0.0) amount.toLong().toString() else amount.toString()
        if (draft.category.isNotEmpty()) {
            selectedCategoryLabel = draft.category
            if (sameType) {
                val match = categories.firstOrNull { it.name == draft.category }
                if (match != null) {
                    selectedCategory = match
                    selectedCategoryLabel = match.name
                    pendingSelectedCategoryName = null
                }
            }
        }
        noteText = draft.note
        panelVisible = true
        Toast.makeText(this, R.string.ai_draft_applied, Toast.LENGTH_SHORT).show()
    }

    private fun finishWithResult() {
        if (savedCount > 0) {
            setResult(RESULT_OK, Intent().putExtra(NavigationActivity.EXTRA_RECORD_SAVED, true))
        }
        finish()
    }

    /** 记账成功后的异常消费检测：静默失败、同日同类只提醒一次（PRD §5.4）。 */
    private fun checkAnomalyQuietly(categoryName: String) {
        viewModel?.checkAnomaly(categoryName, { outcome ->
            if (!outcome.anomaly) {
                return@checkAnomaly
            }
            val appContext = applicationContext
            val store = ProfileStore(appContext)
            val today = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())
            val flag = "anomaly_${categoryName}_$today"
            if (store.hasFlag(flag)) {
                return@checkAnomaly
            }
            store.setFlag(flag)
            ReminderNotifier.showAnomalyReminder(appContext, categoryName,
                    outcome.todayTotal, outcome.priorDailyAvg, AnomalyPolicy.DEFAULT_THRESHOLD)
        })
    }

    companion object {
        private const val TAG = "RecordActivity"
        private const val KEY_TYPE = "record_type"
        private const val KEY_AMOUNT = "record_amount"
        private const val KEY_NOTE = "record_note"
        private const val KEY_TAGS = "record_tags"
        private const val KEY_RECEIPTS = "record_receipts"
        private const val KEY_CATEGORY = "record_category"
        private const val KEY_CATEGORY_LABEL = "record_category_label"
        private const val KEY_TARGET_LEDGER = "record_target_ledger"
        private const val KEY_PANEL_VISIBLE = "record_panel_visible"
    }
}
