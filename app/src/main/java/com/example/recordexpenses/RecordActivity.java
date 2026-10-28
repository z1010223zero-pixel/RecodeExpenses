package com.example.recordexpenses;

import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.content.ContextCompat;
import androidx.lifecycle.ViewModelProvider;

import android.content.Context;
import android.content.Intent;
import android.os.Bundle;
import android.util.Log;
import android.widget.GridView;
import android.widget.TextView;
import android.widget.Toast;

import com.example.recordexpenses.adapter.CategoryAdapter;
import com.example.recordexpenses.domain.AnomalyPolicy;
import com.example.recordexpenses.domain.PaymentNotificationPolicy;
import com.example.recordexpenses.domain.SaveResult;
import com.example.recordexpenses.domain.VoiceEntryPolicy;
import com.example.recordexpenses.model.Category;
import com.example.recordexpenses.model.Expense;
import com.example.recordexpenses.notify.ReminderNotifier;
import com.example.recordexpenses.ui.RecordViewModel;
import com.google.android.material.snackbar.Snackbar;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Date;
import java.util.List;
import java.util.Locale;

public class RecordActivity extends AppCompatActivity implements CategoryAdapter.OnCategoryClickListener {

    private static final String TAG = "RecordActivity";
    private static final int TYPE_TRANSFER = 2;

    private TextView tvExpense, tvIncome, tvTransfer, tvCancel;
    private TextView tvAmountDisplay;
    private TextView tvSelectedCategory;
    private TextView tvNote;
    private android.view.View amountPanel;
    private GridView gvCategories;
    private CategoryAdapter adapter;
    private List<Category> categories;
    private List<com.example.recordexpenses.model.Ledger> transferTargets;
    private com.example.recordexpenses.model.Ledger selectedTargetLedger;
    private RecordViewModel viewModel;
    private ProfileStore profileStore;
    private int currentType = 0; // 0: 支出, 1: 收入, 2: 转账
    private Category selectedCategory;
    private String amountText = "0";
    private String noteText = "";
    private String tagsText = "";
    private final java.util.List<String> receiptUris = new java.util.ArrayList<>();
    private androidx.activity.result.ActivityResultLauncher<String> receiptLauncher;
    private androidx.activity.result.ActivityResultLauncher<android.content.Intent> voiceLauncher;
    private Expense lastSavedExpense;
    private int savedCount;
    private int defaultGridBottomPadding;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_record);
        AppContainer container = ((RecordExpensesApp) getApplication()).getContainer();
        viewModel = new ViewModelProvider(this, container.getViewModelFactory())
                .get(RecordViewModel.class);
        profileStore = new ProfileStore(this);
        receiptLauncher = registerForActivityResult(
                new androidx.activity.result.contract.ActivityResultContracts.GetMultipleContents(),
                uris -> {
                    receiptUris.clear();
                    for (android.net.Uri uri : uris) {
                        receiptUris.add(uri.toString());
                        if (receiptUris.size() >= 9) {
                            break;
                        }
                    }
                    updateReceiptLabel();
                });
        voiceLauncher = registerForActivityResult(
                new androidx.activity.result.contract.ActivityResultContracts.StartActivityForResult(),
                result -> {
                    if (result.getResultCode() != RESULT_OK || result.getData() == null) {
                        return;
                    }
                    java.util.ArrayList<String> results =
                            result.getData().getStringArrayListExtra(android.speech.RecognizerIntent.EXTRA_RESULTS);
                    if (results != null && !results.isEmpty()) {
                        handleVoiceTranscript(results.get(0));
                    }
                });

        initViews();
        initCategories();
        setupListeners();
        applyPaymentNoticePrefill(savedInstanceState);
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        setIntent(intent);
        applyPaymentNoticePrefill(null);
    }

    /** 支付通知监听（P6-3）：通知点击带入金额/类型/备注，仅在首次创建时预填一次。 */
    private void applyPaymentNoticePrefill(Bundle savedInstanceState) {
        if (savedInstanceState != null) {
            return;
        }
        Intent intent = getIntent();
        if (intent == null
                || !intent.getBooleanExtra(PaymentNotificationPolicy.EXTRA_FROM_PAYMENT, false)) {
            return;
        }
        int type = intent.getIntExtra(PaymentNotificationPolicy.EXTRA_TYPE, 0);
        if (type != 0 && type != 1) {
            type = 0;
        }
        switchType(type);
        double amount = intent.getDoubleExtra(PaymentNotificationPolicy.EXTRA_AMOUNT, 0);
        if (amount > 0) {
            amountText = amount % 1 == 0 ? String.valueOf((long) amount) : String.valueOf(amount);
        }
        String note = intent.getStringExtra(PaymentNotificationPolicy.EXTRA_NOTE);
        if (note != null && !note.trim().isEmpty()) {
            noteText = note.trim();
        }
        updateAmountDisplay();
        showAmountPanel();
        Toast.makeText(this, R.string.payment_notice_prefilled, Toast.LENGTH_LONG).show();
    }

    private void initViews() {
        tvExpense = findViewById(R.id.tv_expense);
        tvIncome = findViewById(R.id.tv_income);
        tvTransfer = findViewById(R.id.tv_transfer);
        tvCancel = findViewById(R.id.tv_cancel);
        tvAmountDisplay = findViewById(R.id.tv_amount_display);
        tvSelectedCategory = findViewById(R.id.tv_selected_category);
        tvNote = findViewById(R.id.tv_note);
        amountPanel = findViewById(R.id.layout_amount_panel);
        gvCategories = findViewById(R.id.gv_categories);
        defaultGridBottomPadding = gvCategories.getPaddingBottom();
    }

    private void initCategories() {
        categories = Collections.emptyList();
        adapter = new CategoryAdapter(this, categories, this);
        gvCategories.setAdapter(adapter);
        loadCategories();
    }

    private void setupListeners() {
        tvExpense.setOnClickListener(v -> switchType(0));
        tvIncome.setOnClickListener(v -> switchType(1));
        tvTransfer.setOnClickListener(v -> switchType(TYPE_TRANSFER));
        tvCancel.setOnClickListener(v -> finishWithResult());
        findViewById(R.id.tv_panel_back).setOnClickListener(v -> hideAmountPanel());
        tvNote.setOnClickListener(v -> showNoteDialog());
        findViewById(R.id.tv_receipt).setOnClickListener(v -> receiptLauncher.launch("image/*"));
        findViewById(R.id.tv_tags).setOnClickListener(v -> showTagsDialog());
        findViewById(R.id.tv_voice).setOnClickListener(v -> startVoiceRecognition());
        findViewById(R.id.tv_ai).setOnClickListener(v -> startAiParsing());
        tvSelectedCategory.setOnClickListener(v -> {
            if (currentType == TYPE_TRANSFER) {
                showTransferTargetPicker();
            }
        });
        bindKeypad();
    }

    private void switchType(int type) {
        currentType = type;
        selectedCategory = null;
        selectedTargetLedger = null;
        amountText = "0";
        noteText = "";
        setTabSelected(tvExpense, type == 0);
        setTabSelected(tvIncome, type == 1);
        setTabSelected(tvTransfer, type == TYPE_TRANSFER);
        if (type == TYPE_TRANSFER) {
            gvCategories.setVisibility(android.view.View.GONE);
            loadTransferTargets();
            tvSelectedCategory.setText(R.string.transfer_target_hint);
            showAmountPanel();
        } else {
            gvCategories.setVisibility(android.view.View.VISIBLE);
            loadCategories();
            hideAmountPanel();
        }
    }

    private void setTabSelected(TextView tab, boolean selected) {
        tab.setBackgroundResource(selected ? R.drawable.tab_selected : 0);
        tab.setTextColor(ContextCompat.getColor(this,
                selected ? R.color.textPrimary : R.color.textSecondary));
    }

    private void loadTransferTargets() {
        viewModel.loadTransferTargets(targets -> {
            transferTargets = targets;
        }, error -> {
            Log.e(TAG, "loadTransferTargets failed", error);
            Toast.makeText(this, "账本加载失败，请重试", Toast.LENGTH_SHORT).show();
        });
    }

    private void showTransferTargetPicker() {
        if (transferTargets == null || transferTargets.isEmpty()) {
            Toast.makeText(this, R.string.transfer_no_target, Toast.LENGTH_SHORT).show();
            return;
        }
        String[] names = new String[transferTargets.size()];
        for (int i = 0; i < transferTargets.size(); i++) {
            names[i] = transferTargets.get(i).getName();
        }
        new AlertDialog.Builder(this)
                .setTitle(R.string.transfer_pick_target)
                .setItems(names, (dialog, which) -> {
                    selectedTargetLedger = transferTargets.get(which);
                    tvSelectedCategory.setText(getString(R.string.transfer_target_selected,
                            selectedTargetLedger.getName()));
                })
                .show();
    }

    private void loadCategories() {
        viewModel.loadCategories(currentType, loadedCategories -> {
            categories = loadedCategories;
            adapter = new CategoryAdapter(this, categories, this);
            gvCategories.setAdapter(adapter);
        }, error -> {
            Log.e(TAG, "loadCategories failed", error);
            Toast.makeText(this, "分类加载失败，请重试", Toast.LENGTH_SHORT).show();
        });
    }

    @Override
    public void onCategoryClick(Category category) {
        selectedCategory = category;
        adapter.setSelectedCategoryName(category.getName());
        showAmountPanel();
        tvSelectedCategory.setText(category.getName());
    }

    private void bindKeypad() {
        bindAppendKey(R.id.key_0, "0");
        bindAppendKey(R.id.key_1, "1");
        bindAppendKey(R.id.key_2, "2");
        bindAppendKey(R.id.key_3, "3");
        bindAppendKey(R.id.key_4, "4");
        bindAppendKey(R.id.key_5, "5");
        bindAppendKey(R.id.key_6, "6");
        bindAppendKey(R.id.key_7, "7");
        bindAppendKey(R.id.key_8, "8");
        bindAppendKey(R.id.key_9, "9");
        bindAppendKey(R.id.key_00, "00");
        bindAppendKey(R.id.key_dot, ".");
        findViewById(R.id.key_delete).setOnClickListener(v -> deleteLastCharacter());
        findViewById(R.id.key_clear).setOnClickListener(v -> {
            amountText = "0";
            updateAmountDisplay();
        });
        findViewById(R.id.key_done).setOnClickListener(v -> saveCurrentExpense());
    }

    private void bindAppendKey(int viewId, String value) {
        findViewById(viewId).setOnClickListener(v -> appendAmount(value));
    }

    private void appendAmount(String value) {
        if (".".equals(value)) {
            if (amountText.contains(".")) {
                return;
            }
            amountText += ".";
            updateAmountDisplay();
            return;
        }

        if ("0".equals(amountText)) {
            amountText = "00".equals(value) ? "0" : value;
        } else {
            amountText += value;
        }

        int dotIndex = amountText.indexOf('.');
        if (dotIndex >= 0 && amountText.length() - dotIndex > 3) {
            amountText = amountText.substring(0, dotIndex + 3);
        }
        updateAmountDisplay();
    }

    private void deleteLastCharacter() {
        if (amountText.length() <= 1) {
            amountText = "0";
        } else {
            amountText = amountText.substring(0, amountText.length() - 1);
            if (amountText.endsWith(".")) {
                amountText = amountText.substring(0, amountText.length() - 1);
            }
            if (amountText.isEmpty()) {
                amountText = "0";
            }
        }
        updateAmountDisplay();
    }

    private void updateAmountDisplay() {
        String displayValue = amountText;
        if (displayValue.endsWith(".")) {
            displayValue += "00";
        } else if (!displayValue.contains(".")) {
            displayValue += ".00";
        } else {
            int decimals = displayValue.length() - displayValue.indexOf('.') - 1;
            if (decimals == 0) {
                displayValue += "00";
            } else if (decimals == 1) {
                displayValue += "0";
            }
        }
        tvAmountDisplay.setText(displayValue);
        tvNote.setText(noteText.isEmpty() ? getString(R.string.add_note_hint) : "备注：" + noteText);
        tvNote.setTextColor(ContextCompat.getColor(this, noteText.isEmpty() ? R.color.textSecondary : R.color.textPrimary));
        TextView tvTags = findViewById(R.id.tv_tags);
        tvTags.setText(tagsText.isEmpty() ? getString(R.string.tags_hint_empty) : getString(R.string.tags_prefix) + tagsText);
        tvTags.setTextColor(ContextCompat.getColor(this, tagsText.isEmpty() ? R.color.textSecondary : R.color.textPrimary));
    }

    private void showAmountPanel() {
        amountPanel.setVisibility(android.view.View.VISIBLE);
        amountPanel.post(() -> {
            gvCategories.setPadding(
                    gvCategories.getPaddingLeft(),
                    gvCategories.getPaddingTop(),
                    gvCategories.getPaddingRight(),
                    amountPanel.getHeight() + dpToPx(12)
            );
            updateAmountDisplay();
        });
    }

    private void hideAmountPanel() {
        amountPanel.setVisibility(android.view.View.GONE);
        gvCategories.setPadding(
                gvCategories.getPaddingLeft(),
                gvCategories.getPaddingTop(),
                gvCategories.getPaddingRight(),
                defaultGridBottomPadding
        );
        selectedCategory = null;
        if (adapter != null) {
            adapter.setSelectedCategoryName(null);
        }
    }

    private void showNoteDialog() {
        final android.widget.EditText editText = new android.widget.EditText(this);
        editText.setHint(R.string.note_hint);
        editText.setText(noteText);
        editText.setSelection(editText.getText().length());

        new AlertDialog.Builder(this)
                .setTitle(R.string.note_title)
                .setView(editText)
                .setNegativeButton(R.string.cancel, null)
                .setPositiveButton(R.string.confirm, (dialog, which) -> {
                    noteText = editText.getText().toString().trim();
                    updateAmountDisplay();
                    applyCategoryRecommendation(noteText);
                })
                .show();
    }

    /** 自动分类推荐（PRD V1.5）：备注确认后按历史推荐并自动选中，用户仍可手改。 */
    private void applyCategoryRecommendation(String note) {
        if (currentType == TYPE_TRANSFER) {
            return;
        }
        viewModel.recommendCategory(note, currentType, recommended -> {
            if (recommended == null || recommended.isEmpty()) {
                return;
            }
            for (Category category : categories) {
                if (category.getName().equals(recommended)) {
                    selectedCategory = category;
                    adapter.setSelectedCategoryName(category.getName());
                    tvSelectedCategory.setText(getString(R.string.category_recommended, category.getName()));
                    showAmountPanel();
                    return;
                }
            }
        });
    }

    private void saveCurrentExpense() {
        if (currentType == TYPE_TRANSFER) {
            saveCurrentTransfer();
            return;
        }
        if (selectedCategory == null) {
            Toast.makeText(this, "请选择类目", Toast.LENGTH_SHORT).show();
            return;
        }

        double amount;
        try {
            amount = Double.parseDouble(amountText);
        } catch (NumberFormatException exception) {
            Toast.makeText(this, "金额格式不正确", Toast.LENGTH_SHORT).show();
            return;
        }
        if (amount <= 0) {
            Toast.makeText(this, "金额必须大于 0", Toast.LENGTH_SHORT).show();
            return;
        }
        saveExpense(selectedCategory, amount);
    }

    private void saveExpense(Category category, double amount) {
        viewModel.save(currentType, amount, category.getName(), noteText, tagsText,
                result -> {
                    if (result instanceof SaveResult.Success) {
                        lastSavedExpense = ((SaveResult.Success) result).getExpense();
                        savedCount++;
                        if (!receiptUris.isEmpty() && lastSavedExpense != null) {
                            viewModel.saveReceipts(lastSavedExpense.getId(),
                                    new java.util.ArrayList<>(receiptUris), () -> { },
                                    error -> Log.e(TAG, "saveReceipts failed", error));
                        }
                        resetEntryForNext();
                        // 保存成功轻提示不打断流（PRD §5.1.2.4），支持撤销（§5.1.3.2）与继续记下一笔（§5.1.2.3）
                        showUndoSnackbar(category.getName());
                        checkAnomalyQuietly(category.getName());
                        return;
                    }
                    if (result instanceof SaveResult.Invalid) {
                        String message = ((SaveResult.Invalid) result).getMessage();
                        Toast.makeText(this, message, Toast.LENGTH_SHORT).show();
                    }
                },
                error -> {
                    Log.e(TAG, "saveExpense failed", error);
                    Toast.makeText(this, "保存失败，请重试", Toast.LENGTH_SHORT).show();
                });
    }

    /** 转账保存（PRD §5.1.4）：不计入收支统计，撤销链路与普通记账一致。 */
    private void saveCurrentTransfer() {
        if (selectedTargetLedger == null) {
            Toast.makeText(this, R.string.transfer_pick_required, Toast.LENGTH_SHORT).show();
            return;
        }
        double amount;
        try {
            amount = Double.parseDouble(amountText);
        } catch (NumberFormatException exception) {
            Toast.makeText(this, "金额格式不正确", Toast.LENGTH_SHORT).show();
            return;
        }
        if (amount <= 0) {
            Toast.makeText(this, "金额必须大于 0", Toast.LENGTH_SHORT).show();
            return;
        }
        viewModel.saveTransfer(selectedTargetLedger.getId(), amount, noteText,
                result -> {
                    if (result instanceof SaveResult.Success) {
                        lastSavedExpense = ((SaveResult.Success) result).getExpense();
                        savedCount++;
                        resetEntryForNext();
                        showUndoSnackbar(getString(R.string.transfer));
                        return;
                    }
                    if (result instanceof SaveResult.Invalid) {
                        Toast.makeText(this, ((SaveResult.Invalid) result).getMessage(), Toast.LENGTH_SHORT).show();
                    }
                },
                error -> {
                    Log.e(TAG, "saveTransfer failed", error);
                    Toast.makeText(this, "转账失败，请重试", Toast.LENGTH_SHORT).show();
                });
    }

    /** 语音记账（PRD V2）：系统识别 → VoiceEntryPolicy 解析 → 自动填金额/分类/备注。 */
    private void startVoiceRecognition() {
        android.content.Intent intent = new android.content.Intent(android.speech.RecognizerIntent.ACTION_RECOGNIZE_SPEECH);
        intent.putExtra(android.speech.RecognizerIntent.EXTRA_LANGUAGE_MODEL,
                android.speech.RecognizerIntent.LANGUAGE_MODEL_FREE_FORM);
        intent.putExtra(android.speech.RecognizerIntent.EXTRA_LANGUAGE, "zh-CN");
        intent.putExtra(android.speech.RecognizerIntent.EXTRA_PROMPT, getString(R.string.voice_prompt));
        try {
            voiceLauncher.launch(intent);
        } catch (android.content.ActivityNotFoundException exception) {
            Toast.makeText(this, R.string.voice_unavailable, Toast.LENGTH_LONG).show();
        }
    }

    private void handleVoiceTranscript(String transcript) {
        List<String> categoryNames = new ArrayList<>();
        for (Category category : categories) {
            categoryNames.add(category.getName());
        }
        VoiceEntryPolicy.ParsedVoiceEntry parsed = VoiceEntryPolicy.parse(transcript, categoryNames);

        StringBuilder summary = new StringBuilder(getString(R.string.voice_recognized_prefix));
        boolean anyFilled = false;
        if (parsed.getAmount() != null && parsed.getAmount() > 0) {
            double amount = parsed.getAmount();
            amountText = amount % 1 == 0 ? String.valueOf((long) amount) : String.valueOf(amount);
            summary.append(" 金额 ").append(amountText);
            anyFilled = true;
        }
        if (parsed.getCategory() != null) {
            for (Category category : categories) {
                if (category.getName().equals(parsed.getCategory())) {
                    selectedCategory = category;
                    adapter.setSelectedCategoryName(category.getName());
                    summary.append(" 分类 ").append(category.getName());
                    anyFilled = true;
                    break;
                }
            }
        }
        if (!parsed.getCleanedNote().isEmpty()) {
            noteText = parsed.getCleanedNote();
            summary.append(" 备注「").append(noteText).append("」");
            anyFilled = true;
        }
        updateAmountDisplay();
        showAmountPanel();
        Toast.makeText(this, anyFilled ? summary.toString() : getString(R.string.voice_parse_empty),
                Toast.LENGTH_LONG).show();
    }

    /** 大模型自动记账（PRD V2）：粘贴账单文本 → AI 解析草稿 → 确认后填表单。 */
    private void startAiParsing() {
        if (!profileStore.isAiConfigured()) {
            Toast.makeText(this, R.string.ai_not_configured, Toast.LENGTH_LONG).show();
            startActivity(new Intent(this, SettingsActivity.class));
            return;
        }
        final android.widget.EditText input = new android.widget.EditText(this);
        input.setHint(R.string.ai_parse_hint);
        input.setInputType(android.text.InputType.TYPE_CLASS_TEXT
                | android.text.InputType.TYPE_TEXT_FLAG_MULTI_LINE);
        input.setMinLines(2);
        new AlertDialog.Builder(this)
                .setTitle(R.string.ai_parse_title)
                .setMessage(R.string.ai_parse_hint)
                .setView(input)
                .setNegativeButton(R.string.cancel, null)
                .setPositiveButton(R.string.confirm, (dialog, which) -> {
                    String text = input.getText().toString().trim();
                    if (text.isEmpty()) {
                        return;
                    }
                    Toast.makeText(this, R.string.ai_parsing, Toast.LENGTH_SHORT).show();
                    viewModel.aiDraft(profileStore.getAiEndpoint(), profileStore.getAiModel(),
                            profileStore.getAiApiKey(), text, currentType,
                            draft -> {
                                if (!isFinishing() && !isDestroyed()) {
                                    if (draft == null) {
                                        Toast.makeText(this, R.string.ai_parse_failed, Toast.LENGTH_LONG).show();
                                    } else {
                                        confirmAiDraft(draft);
                                    }
                                }
                            },
                            error -> {
                                Log.e(TAG, "aiDraft failed", error);
                                Toast.makeText(this, getString(R.string.ai_parse_failed)
                                        + ": " + error.getMessage(), Toast.LENGTH_LONG).show();
                            });
                })
                .show();
    }

    private void confirmAiDraft(com.example.recordexpenses.domain.AiEntryPolicy.AiDraft draft) {
        String message = getString(R.string.ai_draft_summary,
                draft.getType() == 1 ? getString(R.string.income) : getString(R.string.expense),
                String.format(Locale.getDefault(), "%.2f", draft.getAmount()),
                draft.getCategory().isEmpty() ? getString(R.string.not_set) : draft.getCategory(),
                draft.getNote().isEmpty() ? getString(R.string.not_set) : draft.getNote());
        new AlertDialog.Builder(this)
                .setTitle(R.string.ai_draft_confirm_title)
                .setMessage(message)
                .setNegativeButton(R.string.cancel, null)
                .setPositiveButton(R.string.confirm, (dialog, which) -> applyAiDraft(draft))
                .show();
    }

    private void applyAiDraft(com.example.recordexpenses.domain.AiEntryPolicy.AiDraft draft) {
        switchType(draft.getType());
        double amount = draft.getAmount();
        amountText = amount % 1 == 0 ? String.valueOf((long) amount) : String.valueOf(amount);
        if (!draft.getCategory().isEmpty()) {
            for (Category category : categories) {
                if (category.getName().equals(draft.getCategory())) {
                    selectedCategory = category;
                    adapter.setSelectedCategoryName(category.getName());
                    break;
                }
            }
        }
        noteText = draft.getNote();
        updateAmountDisplay();
        showAmountPanel();
        Toast.makeText(this, R.string.ai_draft_applied, Toast.LENGTH_SHORT).show();
    }

    private void resetEntryForNext() {
        amountText = "0";
        noteText = "";
        tagsText = "";
        receiptUris.clear();
        updateAmountDisplay();
        updateReceiptLabel();
    }

    private void updateReceiptLabel() {
        TextView tvReceipt = findViewById(R.id.tv_receipt);
        tvReceipt.setText(receiptUris.isEmpty()
                ? getString(R.string.receipt_add_hint)
                : getString(R.string.receipt_selected_count, receiptUris.size()));
    }

    private void showTagsDialog() {
        final android.widget.EditText editText = new android.widget.EditText(this);
        editText.setHint(R.string.tags_hint);
        editText.setText(tagsText);
        editText.setSelection(editText.getText().length());
        new AlertDialog.Builder(this)
                .setTitle(R.string.tags_title)
                .setView(editText)
                .setNegativeButton(R.string.cancel, null)
                .setPositiveButton(R.string.confirm, (dialog, which) -> {
                    tagsText = editText.getText().toString().trim();
                    updateAmountDisplay();
                })
                .show();
    }

    private void showUndoSnackbar(String categoryName) {
        Snackbar.make(findViewById(android.R.id.content),
                        getString(R.string.record_saved_snackbar, categoryName), Snackbar.LENGTH_LONG)
                .setAction(R.string.undo, v -> undoLastSave())
                .show();
    }

    private void undoLastSave() {
        if (lastSavedExpense == null) {
            return;
        }
        viewModel.undoSave(lastSavedExpense, () -> {
            lastSavedExpense = null;
            savedCount = Math.max(0, savedCount - 1);
            Toast.makeText(this, R.string.record_undo_done, Toast.LENGTH_SHORT).show();
        }, error -> {
            Log.e(TAG, "undoSave failed", error);
            Toast.makeText(this, "撤销失败，请重试", Toast.LENGTH_SHORT).show();
        });
    }

    private void finishWithResult() {
        if (savedCount > 0) {
            setResult(RESULT_OK, new Intent().putExtra("record_saved", true));
        }
        finish();
    }

    @Override
    public void onBackPressed() {
        finishWithResult();
    }

    /** 记账成功后的异常消费检测：静默失败、同日同类只提醒一次（PRD §5.4）。 */
    private void checkAnomalyQuietly(String categoryName) {
        viewModel.checkAnomaly(categoryName, outcome -> {
            if (!outcome.getAnomaly()) {
                return;
            }
            Context appContext = getApplicationContext();
            ProfileStore store = new ProfileStore(appContext);
            String today = new SimpleDateFormat("yyyy-MM-dd", Locale.US).format(new Date());
            String flag = "anomaly_" + categoryName + "_" + today;
            if (store.hasFlag(flag)) {
                return;
            }
            store.setFlag(flag);
            ReminderNotifier.showAnomalyReminder(appContext, categoryName,
                    outcome.getTodayTotal(), outcome.getPriorDailyAvg(), AnomalyPolicy.DEFAULT_THRESHOLD);
        });
    }

    private int dpToPx(int dp) {
        return Math.round(dp * getResources().getDisplayMetrics().density);
    }
}
