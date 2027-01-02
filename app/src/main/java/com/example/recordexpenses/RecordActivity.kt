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
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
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
import com.example.recordexpenses.domain.NoteSuggestionPolicy
import com.example.recordexpenses.domain.PaymentNotificationPolicy
import com.example.recordexpenses.domain.ReceiptOcrPolicy
import com.example.recordexpenses.domain.RecordDraftPolicy
import com.example.recordexpenses.domain.SaveResult
import com.example.recordexpenses.domain.VoiceEntryPolicy
import com.example.recordexpenses.model.Category
import com.example.recordexpenses.model.Expense
import com.example.recordexpenses.domain.RepeatEntry
import com.example.recordexpenses.domain.AccountChoices
import com.example.recordexpenses.model.Ledger
import com.example.recordexpenses.notify.ReminderNotifier
import com.example.recordexpenses.sync.CloudSyncWorker
import com.example.recordexpenses.ui.RecordViewModel
import com.example.recordexpenses.ui.common.DateTimePickerSheet
import com.example.recordexpenses.ui.record.RecordScreen
import com.example.recordexpenses.ui.record.enterAmountKey
import com.example.recordexpenses.domain.AmountExpression
import com.example.recordexpenses.ui.record.deleteAmountCharacter
import com.example.recordexpenses.ui.theme.RecordExpensesTheme
import com.example.recordexpenses.widget.QuickRecordWidgetProvider
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

/**
 * 记账页（Compose 升级版）：
 * 支持历史日期补录、「再记一笔（保存并继续）」、保存后即时撤销 Snackbar、
 * 支付账户选择（微信/支付宝/银行卡/现金）、小票票据智能识别与保存后自动云同步。
 */
class RecordActivity : ComponentActivity() {

    private var viewModel: RecordViewModel? = null
    private var profileStore: ProfileStore? = null
    private lateinit var receiptLauncher: ActivityResultLauncher<String>
    private lateinit var voiceLauncher: ActivityResultLauncher<Intent>
    private val snackbarHostState = SnackbarHostState()

    // 可组合状态
    private var currentType by mutableStateOf(0) // 0: 支出, 1: 收入, 2: 转账
    private var categories by mutableStateOf<List<Category>>(emptyList())
    private var selectedCategory by mutableStateOf<Category?>(null)
    private var selectedCategoryLabel by mutableStateOf("")
    private var amountText by mutableStateOf("0")
    private var noteText by mutableStateOf("")
    private var tagsText by mutableStateOf("")
    private var accountIndex by mutableIntStateOf(0)
    private var accountOptions by mutableStateOf(ACCOUNT_OPTIONS)
    private var accountLedger: Long? = null
    private var repeatLedger: Long? = null
    private var selectedDateMillis by mutableLongStateOf(System.currentTimeMillis())
    private var receiptUris by mutableStateOf<List<String>>(emptyList())
    private var panelVisible by mutableStateOf(false)
    private var transferTargets by mutableStateOf<List<Ledger>>(emptyList())
    private var selectedTargetLedger: Ledger? = null

    // 弹窗状态
    private var tagsDialogVisible by mutableStateOf(false)
    private var receiptOcrDialogVisible by mutableStateOf(false)
    private var aiDialogVisible by mutableStateOf(false)
    private var aiDraft by mutableStateOf<AiEntryPolicy.AiDraft?>(null)
    private var transferPickerVisible by mutableStateOf(false)
    private var discardDialogVisible by mutableStateOf(false)
    private var accountPickerVisible by mutableStateOf(false)
    private var dateTimePickerVisible by mutableStateOf(false)
    private var pendingOtherDirtyType by mutableIntStateOf(-1)
    private var noteStats by mutableStateOf<List<NoteSuggestionPolicy.NoteStat>>(emptyList())
    private var hiddenNotes by mutableStateOf<Set<String>>(emptySet())
    private var noteLoadGeneration = 0L

    // 票据写入及失败重试状态机（账单入库后即持有原 expenseId，覆盖首次写入/重试中旋转重建窗口，绝不重复入账）
    private var receiptSaveSession by mutableStateOf(RecordDraftPolicy.ReceiptSaveSession())
    private var pendingRetryExpense: Expense? = null
    private var isSubmittingExpense = false

    // 各收支类型独立草稿缓存（支出/收入/转账互不干扰，避免切 tab 串标签/附件或误清空）
    private var draftStore: Map<Int, RecordDraftPolicy.TypeDraft> = emptyMap()

    private var lastSavedExpense: Expense? = null
    private var savedCount = 0

    // 旋转恢复与 AI 跨类型回填用：分类/账本异步加载完成后按名称/ID 回填选中项（按代次防乱序竞态）
    private var pendingSelectedCategoryName: String? = null
    private var pendingTargetLedgerId = -1L
    private val categoryLoadCoordinator = RecordDraftPolicy.CategoryLoadCoordinator()
    private var transferLoadGeneration = 0L

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val container = (application as RecordExpensesApp).container
        viewModel = ViewModelProvider(this, container.viewModelFactory)
                .get(RecordViewModel::class.java)
        profileStore = ProfileStore(this)
        hiddenNotes = profileStore?.getHiddenNoteSuggestions() ?: emptySet()
        val repeat = intent.getBundleExtra(EXTRA_REPEAT)
        repeatLedger = repeat?.getLong(KEY_REPEAT_LEDGER) ?: intent.getLongExtra(KEY_REPEAT_LEDGER, -1L).takeIf { it > 0 }
        val sourceAccount = repeat?.getString(KEY_REPEAT_ACCOUNT)
        if (sourceAccount != null && sourceAccount !in ACCOUNT_OPTIONS) {
            accountOptions = ACCOUNT_OPTIONS + sourceAccount
        }
        savedInstanceState?.getStringArrayList(KEY_OPTIONS)?.let { accountOptions = it }
        accountLedger = savedInstanceState?.getLong(KEY_OPTIONS_LEDGER)?.takeIf { it > 0 } ?: repeatLedger
        viewModel?.loadAccounts({ ledger, names ->
            if (accountLedger == null || accountLedger == ledger) {
                accountLedger = ledger
                accountOptions = AccountChoices.append(accountOptions, names)
            }
        }, { Log.w(TAG, "Account choices unavailable", it) })
        receiptLauncher = registerForActivityResult(
                ActivityResultContracts.GetMultipleContents(), this::onReceiptsPicked)
        voiceLauncher = registerForActivityResult(
                ActivityResultContracts.StartActivityForResult(), this::onVoiceResult)
        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                requestCancel()
            }
        })

        val composeView = ComposeView(this).apply {
            setContent {
                RecordExpensesTheme {
                    val noteSuggestions = androidx.compose.runtime.remember(
                        noteStats, selectedCategory?.name, noteText, hiddenNotes, currentType
                    ) {
                        NoteSuggestionPolicy.suggest(
                            stats = noteStats,
                            selectedCategory = if (currentType == 2) null else selectedCategory?.name,
                            query = noteText,
                            hiddenNotes = hiddenNotes
                        )
                    }
                    RecordScreen(
                            currentType = currentType,
                            categories = categories,
                            selectedCategoryName = selectedCategory?.name,
                            selectedCategoryLabel = selectedCategoryLabel,
                            amountText = amountText,
                            noteText = noteText,
                            noteSuggestions = noteSuggestions,
                            tagsText = tagsText,
                            accountName = accountOptions[accountIndex],
                            selectedDate = Date(selectedDateMillis),
                            receiptUris = receiptUris,
                            panelVisible = panelVisible,
                            snackbarHostState = snackbarHostState,
                            tagsDialogVisible = tagsDialogVisible,
                            receiptOcrDialogVisible = receiptOcrDialogVisible,
                            aiDialogVisible = aiDialogVisible,
                            aiDraft = aiDraft,
                            transferPickerVisible = transferPickerVisible,
                            transferTargets = transferTargets,
                            discardDialogVisible = discardDialogVisible,
                            accountPickerVisible = accountPickerVisible,
                            accountOptions = accountOptions,
                            receiptRetryCount = if (receiptSaveSession.showRetryDialog) {
                                receiptSaveSession.pending?.uris?.size ?: 0
                            } else {
                                0
                            },
                            otherDirtyDraftTypeLabel = typeLabelOrNull(pendingOtherDirtyType),
                            onTypeSwitch = { targetType -> switchType(targetType) },
                            onCancel = ::requestCancel,
                            onDiscardConfirm = {
                                discardDialogVisible = false
                                finishWithResult()
                            },
                            onDiscardDismiss = { discardDialogVisible = false },
                            onNewAccount = { name ->
                                accountOptions = AccountChoices.append(accountOptions, listOf(name))
                                accountIndex = accountOptions.indexOf(name.trim())
                                accountPickerVisible = false
                            },
                            onAccountPick = { idx ->
                                accountIndex = idx.coerceIn(0, accountOptions.lastIndex)
                                accountPickerVisible = false
                            },
                            onAccountPickerDismiss = { accountPickerVisible = false },
                            onReceiptRetryConfirm = ::retryPendingReceipts,
                            onReceiptRetrySkip = ::skipPendingReceipts,
                            onOtherDraftSwitch = ::switchToPendingOtherDraft,
                            onOtherDraftDiscardExit = {
                                pendingOtherDirtyType = -1
                                draftStore = emptyMap()
                                finishWithResult()
                            },
                            onCategoryClick = ::onCategoryClick,
                            onSelectedCategoryClick = ::showTransferTargetPicker,
                            onPanelBack = ::hideAmountPanel,
                            onCycleAccount = {
                                accountPickerVisible = true
                            },
                            onPickDateTime = { dateTimePickerVisible = true },
                            onSaveAndContinue = { saveCurrentExpense(finishAfterSave = false) },
                            onNoteChange = { text ->
                                noteText = text
                            },
                            onNoteSuggestionClick = { chosen ->
                                noteText = chosen
                            },
                            onHideNoteSuggestion = { target ->
                                profileStore?.hideNoteSuggestion(target)
                                hiddenNotes = profileStore?.getHiddenNoteSuggestions() ?: emptySet()
                            },
                            onNoteDone = {
                                applyCategoryRecommendation(noteText)
                            },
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
                            onReceiptOcrConfirm = { ocrText ->
                                receiptOcrDialogVisible = false
                                applyReceiptOcrText(ocrText)
                            },
                            onReceiptOcrDismiss = { receiptOcrDialogVisible = false },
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
                            onKey = { value -> amountText = enterAmountKey(amountText, value) },
                            onClear = { amountText = "0" },
                            onDelete = { amountText = deleteAmountCharacter(amountText) },
                            onDone = { saveCurrentExpense(finishAfterSave = true) }
                    )
                    if (dateTimePickerVisible) {
                        DateTimePickerSheet(
                            initialMillis = selectedDateMillis,
                            onDismiss = { dateTimePickerVisible = false },
                            onConfirm = { pickedMillis ->
                                selectedDateMillis = pickedMillis
                                dateTimePickerVisible = false
                            }
                        )
                    }
                }
            }
        }
        setContentView(composeView)

        if (savedInstanceState != null) {
            restoreFormState(savedInstanceState)
        } else if (repeat != null) {
            repeat.putInt(KEY_ACCOUNT_INDEX, accountOptions.indexOf(sourceAccount).coerceAtLeast(0))
            restoreFormState(repeat)
            Toast.makeText(this, "已预填新账单，请核对后保存", Toast.LENGTH_SHORT).show()
        } else if (intent.hasExtra(KEY_DATE_MILLIS)) {
            selectedDateMillis = intent.getLongExtra(KEY_DATE_MILLIS, selectedDateMillis)
            loadCategories()
        } else {
            loadCategories()
        }
        applyPaymentNoticePrefill(savedInstanceState)
        if (savedInstanceState == null && intent?.getBooleanExtra(EXTRA_START_VOICE, false) == true) {
            intent.removeExtra(EXTRA_START_VOICE)
            startVoiceRecognition()
        }
        loadFrequentNotes(currentType)
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putInt(KEY_TYPE, currentType)
        outState.putString(KEY_AMOUNT, amountText)
        outState.putString(KEY_NOTE, noteText)
        outState.putString(KEY_TAGS, tagsText)
        outState.putInt(KEY_ACCOUNT_INDEX, accountIndex)
        outState.putStringArrayList(KEY_OPTIONS, ArrayList(accountOptions))
        accountLedger?.let { outState.putLong(KEY_OPTIONS_LEDGER, it) }
        outState.putLong(KEY_DATE_MILLIS, selectedDateMillis)
        outState.putStringArrayList(KEY_RECEIPTS, ArrayList(receiptUris))
        outState.putString(
            KEY_CATEGORY,
            RecordDraftPolicy.effectiveCategoryNameForInstanceState(
                selectedCategory?.name,
                pendingSelectedCategoryName
            )
        )
        outState.putString(KEY_CATEGORY_LABEL, selectedCategoryLabel)
        outState.putLong(
            KEY_TARGET_LEDGER,
            RecordDraftPolicy.effectiveTargetLedgerIdForInstanceState(
                selectedTargetLedger?.id,
                pendingTargetLedgerId
            )
        )
        outState.putBoolean(KEY_PANEL_VISIBLE, panelVisible)
        outState.putString(KEY_STORED_DRAFTS, RecordDraftPolicy.encodeDraftStore(draftStore))
        outState.putInt(KEY_PENDING_OTHER_DIRTY_TYPE, pendingOtherDirtyType)
        outState.putString(
            KEY_PENDING_RECEIPT_RETRY,
            receiptSaveSession.saveToBundleString()
        )
    }

    private fun restoreFormState(state: Bundle) {
        currentType = state.getInt(KEY_TYPE, 0)
        amountText = state.getString(KEY_AMOUNT, "0") ?: "0"
        noteText = state.getString(KEY_NOTE, "") ?: ""
        tagsText = state.getString(KEY_TAGS, "") ?: ""
        accountIndex = state.getInt(KEY_ACCOUNT_INDEX, 0).coerceIn(0, accountOptions.lastIndex)
        selectedDateMillis = state.getLong(KEY_DATE_MILLIS, System.currentTimeMillis())
        receiptUris = state.getStringArrayList(KEY_RECEIPTS) ?: emptyList()
        selectedCategoryLabel = state.getString(KEY_CATEGORY_LABEL, "") ?: ""
        panelVisible = state.getBoolean(KEY_PANEL_VISIBLE, false)
        pendingSelectedCategoryName = state.getString(KEY_CATEGORY)
        pendingTargetLedgerId = state.getLong(KEY_TARGET_LEDGER, -1L)
        draftStore = RecordDraftPolicy.decodeDraftStore(state.getString(KEY_STORED_DRAFTS))
        pendingOtherDirtyType = state.getInt(KEY_PENDING_OTHER_DIRTY_TYPE, -1)
        receiptSaveSession = RecordDraftPolicy.ReceiptSaveSession.restoreFromBundleString(
            state.getString(KEY_PENDING_RECEIPT_RETRY)
        )
        if (!receiptSaveSession.canSubmitNewExpense()) {
            // 账单已在重建前入库成功，确保返回主页时仍通知刷新流水
            if (savedCount == 0) savedCount = 1
        }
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

    private fun loadFrequentNotes(type: Int) {
        val requestGen = ++noteLoadGeneration
        noteStats = emptyList()
        viewModel?.loadFrequentNotes(type) { stats ->
            if (requestGen == noteLoadGeneration && currentType == type) {
                noteStats = stats
            }
        }
    }

    private fun onReceiptsPicked(uris: List<android.net.Uri>) {
        lifecycleScope.launch(Dispatchers.IO) {
            val persisted = uris.take(9).mapNotNull { LocalImageStore.persist(applicationContext, it) }
            withContext(Dispatchers.Main) {
                if (persisted.isNotEmpty()) {
                    receiptUris = persisted
                    receiptOcrDialogVisible = true
                }
            }
        }
    }

    /** 票据小票智能识别（PRD V1.5）：从票据文本提取金额、商户备注、支付方式与推荐分类。 */
    private fun applyReceiptOcrText(rawText: String) {
        if (rawText.isBlank()) {
            return
        }
        val categoryNames = categories.map { it.name }
        val draft = ReceiptOcrPolicy.parse(rawText, categoryNames)
        draft.amount?.let { amt ->
            if (amt > 0) {
                amountText = AmountExpression.prefill(amt)
            }
        }
        draft.category?.let { catName ->
            val match = categories.firstOrNull { it.name == catName }
            if (match != null) {
                selectedCategory = match
                selectedCategoryLabel = match.name
            }
        }
        val matchedAccIndex = accountOptions.indexOfFirst { it == draft.accountName }
        if (matchedAccIndex >= 0) {
            accountIndex = matchedAccIndex
        }
        if (draft.note.isNotEmpty()) {
            noteText = draft.note
            if (selectedCategory == null) {
                applyCategoryRecommendation(draft.note)
            }
        }
        panelVisible = true
        Toast.makeText(this, "已根据小票信息自动填充草稿", Toast.LENGTH_SHORT).show()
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

    private fun applyPaymentNoticePrefill(savedInstanceState: Bundle?) {
        if (savedInstanceState != null) {
            return
        }
        val intent = getIntent()
        if (intent == null ||
                !intent.getBooleanExtra(PaymentNotificationPolicy.EXTRA_FROM_PAYMENT, false)) {
            return
        }
        val hasDraft = RecordDraftPolicy.hasAnyDirtyDraft(currentType, captureCurrentDraft(), draftStore)
                || selectedCategory != null
        if (hasDraft) {
            Toast.makeText(this, R.string.payment_notice_prefill_skipped, Toast.LENGTH_LONG).show()
            return
        }
        var type = intent.getIntExtra(PaymentNotificationPolicy.EXTRA_TYPE, 0)
        if (type != 0 && type != 1) {
            type = 0
        }
        switchType(type, preserveCurrentDraft = false, restoreTargetDraft = false)
        val amount = intent.getDoubleExtra(PaymentNotificationPolicy.EXTRA_AMOUNT, 0.0)
        if (amount > 0) {
            amountText = AmountExpression.prefill(amount)
        }
        val note = intent.getStringExtra(PaymentNotificationPolicy.EXTRA_NOTE)
        if (!note.isNullOrBlank()) {
            noteText = note.trim()
            if (note.contains("支付宝")) {
                accountIndex = accountOptions.indexOf("支付宝").coerceAtLeast(0)
            } else if (note.contains("云闪付") || note.contains("银行")) {
                accountIndex = accountOptions.indexOf("银行卡").coerceAtLeast(0)
            } else if (note.contains("微信")) {
                accountIndex = accountOptions.indexOf("微信").coerceAtLeast(0)
            }
            applyCategoryRecommendation(noteText)
        }
        panelVisible = true
        Toast.makeText(this, R.string.payment_notice_prefilled, Toast.LENGTH_LONG).show()
    }

    private fun captureCurrentDraft(): RecordDraftPolicy.TypeDraft {
        return RecordDraftPolicy.TypeDraft(
            amountText = amountText,
            noteText = noteText,
            tagsText = tagsText,
            receiptUris = receiptUris,
            categoryName = selectedCategory?.name ?: pendingSelectedCategoryName,
            categoryLabel = selectedCategoryLabel,
            targetLedgerId = selectedTargetLedger?.id ?: pendingTargetLedgerId,
            panelVisible = panelVisible,
            accountIndex = accountIndex,
            dateMillis = selectedDateMillis
        )
    }

    private fun switchType(
        type: Int,
        preserveCurrentDraft: Boolean = true,
        restoreTargetDraft: Boolean = true
    ) {
        val nowMillis = System.currentTimeMillis()
        val result = RecordDraftPolicy.switchType(
            currentType = currentType,
            targetType = type,
            currentDraft = captureCurrentDraft(),
            storedDrafts = draftStore,
            transferDefaultLabel = getString(R.string.transfer_target_hint),
            defaultDateMillis = nowMillis,
            preserveCurrentDraft = preserveCurrentDraft,
            restoreTargetDraft = restoreTargetDraft
        )
        if (!result.changed) {
            return
        }
        draftStore = result.storedDrafts
        currentType = result.activeType
        val restored = result.activeDraft
        amountText = restored.amountText
        noteText = restored.noteText
        tagsText = restored.tagsText
        receiptUris = restored.receiptUris
        accountIndex = restored.accountIndex.coerceIn(0, accountOptions.lastIndex)
        selectedDateMillis = if (restored.dateMillis > 0L) restored.dateMillis else nowMillis
        selectedCategory = null
        selectedTargetLedger = null
        // 切换类型后立即清空旧列表，防止新类型异步列表到达前用户误点旧类型分类/账本
        categories = emptyList()
        transferTargets = emptyList()
        selectedCategoryLabel = restored.categoryLabel
        panelVisible = restored.panelVisible
        pendingSelectedCategoryName = restored.categoryName
        pendingTargetLedgerId = restored.targetLedgerId
        if (type == RecordDraftPolicy.TYPE_TRANSFER) {
            categoryLoadCoordinator.invalidate()
            loadTransferTargets()
        } else {
            transferLoadGeneration++
            loadCategories()
        }
        loadFrequentNotes(type)
    }

    private fun typeLabelOrNull(type: Int): String? {
        return when (type) {
            RecordDraftPolicy.TYPE_EXPENSE -> getString(R.string.expense)
            RecordDraftPolicy.TYPE_INCOME -> getString(R.string.income)
            RecordDraftPolicy.TYPE_TRANSFER -> getString(R.string.transfer)
            else -> null
        }
    }

    private fun switchToPendingOtherDraft() {
        val target = pendingOtherDirtyType
        pendingOtherDirtyType = -1
        if (target >= 0) {
            switchType(target, preserveCurrentDraft = false, restoreTargetDraft = true)
        }
    }

    private fun requestCancel() {
        if (RecordDraftPolicy.hasAnyDirtyDraft(currentType, captureCurrentDraft(), draftStore)) {
            discardDialogVisible = true
        } else {
            finishWithResult()
        }
    }

    private fun loadTransferTargets() {
        val requestGen = ++transferLoadGeneration
        viewModel?.loadTransferTargets({ targets ->
            if (requestGen != transferLoadGeneration || currentType != RecordDraftPolicy.TYPE_TRANSFER) {
                return@loadTransferTargets
            }
            transferTargets = targets
            val pendingId = pendingTargetLedgerId
            if (pendingId >= 0) {
                val matched = targets.firstOrNull { it.id == pendingId }
                selectedTargetLedger = matched
                if (matched != null) {
                    selectedCategoryLabel = getString(R.string.transfer_target_selected, matched.name)
                }
                pendingTargetLedgerId = -1L
            }
        }, { error ->
            if (requestGen != transferLoadGeneration || currentType != RecordDraftPolicy.TYPE_TRANSFER) {
                return@loadTransferTargets
            }
            Log.e(TAG, "loadTransferTargets failed", error)
            Toast.makeText(this, "账本加载失败，请重试", Toast.LENGTH_SHORT).show()
        })
    }

    private fun loadCategories() {
        val request = categoryLoadCoordinator.nextRequest(currentType)
        viewModel?.loadCategories(request.type, { loaded ->
            val outcome = categoryLoadCoordinator.onLoaded(
                request = request,
                activeType = currentType,
                loaded = loaded,
                currentCategories = categories,
                currentSelected = selectedCategory,
                currentLabel = selectedCategoryLabel,
                pendingCategoryName = pendingSelectedCategoryName,
                nameOf = { it.name }
            )
            if (!outcome.applied) {
                return@loadCategories
            }
            categories = outcome.categories
            selectedCategory = outcome.selectedCategory
            selectedCategoryLabel = outcome.selectedCategoryLabel
            if (repeatLedger != null && pendingSelectedCategoryName != null && selectedCategory == null) {
                selectedCategoryLabel = ""
                panelVisible = false
                Toast.makeText(this, "原分类不可用，请重新选择分类", Toast.LENGTH_LONG).show()
            }
            pendingSelectedCategoryName = outcome.pendingCategoryName
        }, { error ->
            if (request.generation != categoryLoadCoordinator.currentGeneration() || request.type != currentType) {
                return@loadCategories
            }
            Log.e(TAG, "loadCategories failed", error)
            Toast.makeText(this, "分类加载失败，请重试", Toast.LENGTH_SHORT).show()
        })
    }

    private fun onCategoryClick(category: Category) {
        if (!RecordDraftPolicy.isCategoryOwnedByActiveType(
                categoryType = category.type,
                categoryName = category.name,
                activeType = currentType,
                loadedNames = categories.map { it.name }
            )
        ) {
            return
        }
        pendingSelectedCategoryName = null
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

    private fun applyCategoryRecommendation(note: String) {
        if (currentType == 2) {
            return
        }
        val requestedType = currentType
        val requestedGen = categoryLoadCoordinator.currentGeneration()
        viewModel?.recommendCategory(note, requestedType, { recommended ->
            if (recommended.isNullOrEmpty() || currentType != requestedType ||
                requestedGen != categoryLoadCoordinator.currentGeneration()
            ) {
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

    private fun saveCurrentExpense(finishAfterSave: Boolean) {
        if (isSubmittingExpense) {
            return
        }
        if (!receiptSaveSession.canSubmitNewExpense()) {
            // 账单已成功入库（票据正在写入或待重试），严禁再次触发主账单入库
            if (!receiptSaveSession.inFlight) {
                Toast.makeText(this, R.string.record_receipt_retry_title, Toast.LENGTH_SHORT).show()
            }
            return
        }
        val amount = AmountExpression.result(amountText)?.toDouble()
        if (amount == null || amount <= 0) {
            val message = if (amount == null) "请补全算式或检查金额范围" else "金额必须大于 0"
            Toast.makeText(this, message, Toast.LENGTH_SHORT).show()
            return
        }
        if (currentType == 2) {
            saveCurrentTransfer(amount, finishAfterSave)
            return
        }
        val category = selectedCategory
        if (category == null || !RecordDraftPolicy.isCategoryOwnedByActiveType(
                categoryType = category.type,
                categoryName = category.name,
                activeType = currentType,
                loadedNames = categories.map { it.name }
            )
        ) {
            selectedCategory = null
            Toast.makeText(this, "请选择类目", Toast.LENGTH_SHORT).show()
            return
        }
        saveExpense(category, amount, finishAfterSave)
    }

    private fun saveExpense(category: Category, amount: Double, finishAfterSave: Boolean) {
        val occurredAt = Date(selectedDateMillis)
        val pendingReceipts = ArrayList(receiptUris)
        val accountName = accountOptions[accountIndex]
        val successMsg = getString(R.string.record_saved_snackbar, category.name)
        isSubmittingExpense = true
        viewModel?.save(currentType, amount, category.name, occurredAt, noteText, tagsText, accountName,
                { result ->
                    isSubmittingExpense = false
                    if (result is SaveResult.Success) {
                        val saved = result.expense
                        lastSavedExpense = saved
                        savedCount++
                        checkAnomalyQuietly(category.name)
                        handleReceiptsAfterSave(saved, pendingReceipts, successMsg, finishAfterSave)
                        return@save
                    }
                    if (result is SaveResult.Invalid) {
                        Toast.makeText(this, result.message, Toast.LENGTH_SHORT).show()
                    }
                },
                { error ->
                    isSubmittingExpense = false
                    Log.e(TAG, "saveExpense failed", error)
                    Toast.makeText(this, "保存失败，请重试", Toast.LENGTH_SHORT).show()
                }, expectedLedger = accountLedger)
    }

    private fun saveCurrentTransfer(amount: Double, finishAfterSave: Boolean) {
        val target = selectedTargetLedger
        if (target == null) {
            Toast.makeText(this, R.string.transfer_pick_required, Toast.LENGTH_SHORT).show()
            return
        }
        val occurredAt = Date(selectedDateMillis)
        val pendingReceipts = ArrayList(receiptUris)
        val accountName = accountOptions[accountIndex]
        val successMsg = getString(R.string.transfer_saved_toast)
        isSubmittingExpense = true
        viewModel?.saveTransfer(target.id, amount, occurredAt, noteText, accountName, tagsText,
                { result ->
                    isSubmittingExpense = false
                    if (result is SaveResult.Success) {
                        val saved = result.expense
                        lastSavedExpense = saved
                        savedCount++
                        handleReceiptsAfterSave(saved, pendingReceipts, successMsg, finishAfterSave)
                        return@saveTransfer
                    }
                    if (result is SaveResult.Invalid) {
                        Toast.makeText(this, result.message, Toast.LENGTH_SHORT).show()
                    }
                },
                { error ->
                    isSubmittingExpense = false
                    Log.e(TAG, "saveTransfer failed", error)
                    Toast.makeText(this, "转账失败，请重试", Toast.LENGTH_SHORT).show()
                }, expectedLedger = accountLedger)
    }

    /** 账单已成功入账后持久化票据；写入开始前即锁定原 expenseId（覆盖首次写与重试中重建窗口），绝不重复入账。 */
    private fun handleReceiptsAfterSave(
        saved: Expense?,
        pendingReceipts: List<String>,
        successMessage: String,
        finishAfterSave: Boolean,
        expenseIdOverride: Long = saved?.id ?: -1L
    ) {
        QuickRecordWidgetProvider.updateAllWidgets(applicationContext)
        CloudSyncWorker.enqueueImmediateIfEnabled(applicationContext)
        if (pendingReceipts.isEmpty()) {
            completeAfterSave(saved, successMessage, finishAfterSave)
            return
        }
        if (expenseIdOverride <= 0L) {
            Toast.makeText(this, R.string.record_receipt_retry_title, Toast.LENGTH_SHORT).show()
            completeAfterSave(saved, successMessage, finishAfterSave)
            return
        }
        pendingRetryExpense = saved
        receiptSaveSession = receiptSaveSession.beginFirstWrite(
            expenseId = expenseIdOverride,
            uris = pendingReceipts,
            successMessage = successMessage,
            finishAfterSave = finishAfterSave
        )
        dispatchReceiptSave(saved, expenseIdOverride, pendingReceipts, successMessage, finishAfterSave)
    }

    private fun dispatchReceiptSave(
        saved: Expense?,
        expenseId: Long,
        uris: List<String>,
        successMessage: String,
        finishAfterSave: Boolean
    ) {
        viewModel?.saveReceipts(
            expenseId,
            uris,
            {
                receiptSaveSession = receiptSaveSession.onWriteSucceeded()
                pendingRetryExpense = null
                completeAfterSave(saved, successMessage, finishAfterSave)
            },
            { error ->
                Log.e(TAG, "saveReceipts failed for expenseId=$expenseId", error)
                receiptSaveSession = receiptSaveSession.onWriteFailed()
            }
        )
    }

    private fun retryPendingReceipts() {
        val retry = receiptSaveSession.pending ?: return
        if (receiptSaveSession.inFlight) return
        val saved = pendingRetryExpense
        receiptSaveSession = receiptSaveSession.beginRetry()
        dispatchReceiptSave(saved, retry.expenseId, retry.uris, retry.successMessage, retry.finishAfterSave)
    }

    private fun skipPendingReceipts() {
        val retry = receiptSaveSession.pending ?: return
        val saved = pendingRetryExpense
        receiptSaveSession = receiptSaveSession.onSkip()
        pendingRetryExpense = null
        completeAfterSave(saved, retry.successMessage, retry.finishAfterSave)
    }

    private fun completeAfterSave(saved: Expense?, successMessage: String, finishAfterSave: Boolean) {
        if (finishAfterSave) {
            Toast.makeText(this, successMessage, Toast.LENGTH_SHORT).show()
            when (val outcome = RecordDraftPolicy.evaluateSaveAndExit(currentType, draftStore)) {
                is RecordDraftPolicy.SaveExitOutcome.ExitImmediately -> {
                    draftStore = draftStore - currentType
                    finishWithResult()
                }
                is RecordDraftPolicy.SaveExitOutcome.PromptOtherDirtyDraft -> {
                    draftStore = outcome.remainingStoredDrafts
                    resetFormForNextEntry()
                    pendingOtherDirtyType = outcome.otherType
                }
            }
        } else {
            resetFormForNextEntry()
            if (saved != null) {
                showUndoSnackbar(saved, successMessage)
            } else {
                Toast.makeText(this, successMessage, Toast.LENGTH_SHORT).show()
            }
        }
    }

    /** 「再记一笔」清空当前金额/备注/标签/票据，保留当前所选分类与日期，方便连续快速录入。 */
    private fun resetFormForNextEntry() {
        amountText = "0"
        noteText = ""
        tagsText = ""
        receiptUris = emptyList()
        draftStore = draftStore - currentType
        if (currentType != 2) {
            loadCategories()
        }
        loadFrequentNotes(currentType)
    }

    /** 保存后即时撤销提示（PRD §5.1.3.2）：点「撤销」将刚记的账单移入回收站。 */
    private fun showUndoSnackbar(savedExpense: Expense, message: String) {
        val undoLabel = getString(R.string.undo)
        val undoneToast = getString(R.string.record_undo_done)
        lifecycleScope.launch {
            val result = snackbarHostState.showSnackbar(
                message = message,
                actionLabel = undoLabel,
                duration = SnackbarDuration.Short
            )
            if (result == SnackbarResult.ActionPerformed) {
                viewModel?.undoSave(savedExpense, {
                    QuickRecordWidgetProvider.updateAllWidgets(applicationContext)
                    CloudSyncWorker.enqueueImmediateIfEnabled(applicationContext)
                    Toast.makeText(this@RecordActivity, undoneToast, Toast.LENGTH_SHORT).show()
                }, { error ->
                    Log.e(TAG, "undoSave failed", error)
                })
            }
        }
    }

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
            amountText = AmountExpression.prefill(parsedAmount)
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
        if (!sameType) {
            switchType(draft.type, preserveCurrentDraft = true, restoreTargetDraft = false)
        }
        pendingSelectedCategoryName = draft.category.ifEmpty { null }
        val amount = draft.amount
        amountText = AmountExpression.prefill(amount)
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
        private const val EXTRA_REPEAT = "repeat_draft"
        private const val KEY_REPEAT_LEDGER = "repeat_ledger"
        private const val KEY_REPEAT_ACCOUNT = "repeat_account"

        internal fun datedIntent(context: android.content.Context, date: Long, ledger: Long) =
            Intent(context, RecordActivity::class.java).putExtra(KEY_DATE_MILLIS, date)
                .putExtra(KEY_REPEAT_LEDGER, ledger)

        internal fun repeatIntent(context: android.content.Context, entry: RepeatEntry): Intent {
            val fields = Bundle().apply {
                putLong(KEY_REPEAT_LEDGER, entry.ledgerId)
                putString(KEY_REPEAT_ACCOUNT, entry.account)
                putInt(KEY_TYPE, entry.type)
                putString(KEY_AMOUNT, entry.amount)
                putString(KEY_CATEGORY, entry.category)
                putString(KEY_NOTE, entry.note)
                putString(KEY_TAGS, entry.tags)
                putBoolean(KEY_PANEL_VISIBLE, true)
            }
            return Intent(context, RecordActivity::class.java).putExtra(EXTRA_REPEAT, fields)
        }

        private const val TAG = "RecordActivity"
        const val EXTRA_START_VOICE = "extra_start_voice"
        val ACCOUNT_OPTIONS = AccountChoices.defaults
        private const val KEY_OPTIONS = "record_options"
        private const val KEY_OPTIONS_LEDGER = "record_options_ledger"
        private const val KEY_TYPE = "record_type"
        private const val KEY_AMOUNT = "record_amount"
        private const val KEY_NOTE = "record_note"
        private const val KEY_TAGS = "record_tags"
        private const val KEY_ACCOUNT_INDEX = "record_account_index"
        private const val KEY_DATE_MILLIS = "record_date_millis"
        private const val KEY_RECEIPTS = "record_receipts"
        private const val KEY_CATEGORY = "record_category"
        private const val KEY_CATEGORY_LABEL = "record_category_label"
        private const val KEY_TARGET_LEDGER = "record_target_ledger"
        private const val KEY_PANEL_VISIBLE = "record_panel_visible"
        private const val KEY_STORED_DRAFTS = "record_stored_drafts"
        private const val KEY_PENDING_OTHER_DIRTY_TYPE = "record_pending_other_dirty_type"
        private const val KEY_PENDING_RECEIPT_RETRY = "record_pending_receipt_retry"
    }
}
