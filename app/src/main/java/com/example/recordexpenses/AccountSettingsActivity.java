package com.example.recordexpenses;

import android.net.Uri;
import android.os.Bundle;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import androidx.lifecycle.ViewModelProvider;

import com.example.recordexpenses.ui.AccountViewModel;

public class AccountSettingsActivity extends AppCompatActivity {

    private ProfileStore profileStore;
    private AccountViewModel viewModel;
    private ActivityResultLauncher<String> exportProfileLauncher;
    private TextView tvAccountIdValue;
    private TextView tvNicknameValue;
    private TextView tvGenderValue;
    private TextView tvPhoneValue;
    private TextView tvWechatValue;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_account_settings);

        profileStore = new ProfileStore(this);
        AppContainer container = ((RecordExpensesApp) getApplication()).getContainer();
        viewModel = new ViewModelProvider(this, container.getViewModelFactory())
                .get(AccountViewModel.class);
        exportProfileLauncher = registerForActivityResult(
                new ActivityResultContracts.CreateDocument("application/json"), this::handleExportProfile);
        initViews();
        bindActions();
    }

    @Override
    protected void onResume() {
        super.onResume();
        bindProfile();
    }

    private void initViews() {
        findViewById(R.id.action_back).setOnClickListener(v -> finish());
        tvAccountIdValue = findViewById(R.id.tv_account_id_value);
        tvNicknameValue = findViewById(R.id.tv_nickname_value);
        tvGenderValue = findViewById(R.id.tv_gender_value);
        tvPhoneValue = findViewById(R.id.tv_phone_value);
        tvWechatValue = findViewById(R.id.tv_wechat_value);
    }

    private void bindActions() {
        findViewById(R.id.row_nickname).setOnClickListener(v ->
                showEditDialog(R.string.nickname, tvNicknameValue.getText().toString(), profileStore::updateNickname));
        findViewById(R.id.row_gender).setOnClickListener(v -> showGenderDialog());
        findViewById(R.id.row_phone).setOnClickListener(v ->
                showEditDialog(R.string.phone, tvPhoneValue.getText().toString(), profileStore::updatePhone));
        findViewById(R.id.row_wechat).setOnClickListener(v ->
                showEditDialog(R.string.wechat, tvWechatValue.getText().toString(), profileStore::updateWechat));
        findViewById(R.id.row_export_profile).setOnClickListener(v -> {
            String filename = "profile-" + profileStore.getProfile().accountId + ".json";
            exportProfileLauncher.launch(filename);
        });
        findViewById(R.id.btn_logout).setOnClickListener(v -> confirmLogout());
    }

    private void handleExportProfile(Uri uri) {
        if (uri == null) {
            return;
        }
        viewModel.exportProfile(uri,
                () -> Toast.makeText(this, R.string.export_success, Toast.LENGTH_SHORT).show(),
                error -> Toast.makeText(this,
                        getString(R.string.export_failed) + ": " + error.getMessage(),
                        Toast.LENGTH_LONG).show());
    }

    private void confirmLogout() {
        new AlertDialog.Builder(this)
                .setTitle(R.string.logout)
                .setMessage(R.string.logout_confirm_message)
                .setNegativeButton(R.string.cancel, null)
                .setPositiveButton(R.string.logout, (dialog, which) -> viewModel.logout(() -> {
                    bindProfile();
                    Toast.makeText(this, R.string.logout_done, Toast.LENGTH_SHORT).show();
                }, error -> Toast.makeText(this, "操作失败，请重试", Toast.LENGTH_SHORT).show()))
                .show();
    }

    private void bindProfile() {
        ProfileStore.Profile profile = profileStore.getProfile();
        tvAccountIdValue.setText(profile.accountId);
        tvNicknameValue.setText(profile.nickname);
        tvGenderValue.setText(profile.gender);
        tvPhoneValue.setText(profile.phone);
        tvWechatValue.setText(profile.wechat);
    }

    private void showEditDialog(int titleResId, String currentValue, ValueConsumer consumer) {
        android.widget.EditText editText = new android.widget.EditText(this);
        editText.setText(currentValue);
        editText.setSelection(editText.getText().length());

        new AlertDialog.Builder(this)
                .setTitle(titleResId)
                .setView(editText)
                .setNegativeButton(R.string.cancel, null)
                .setPositiveButton(R.string.confirm, (dialog, which) -> {
                    consumer.accept(editText.getText().toString().trim());
                    bindProfile();
                    Toast.makeText(this, R.string.save_success, Toast.LENGTH_SHORT).show();
                })
                .show();
    }

    private void showGenderDialog() {
        String[] genders = {getString(R.string.male), getString(R.string.female), getString(R.string.not_set)};
        new AlertDialog.Builder(this)
                .setTitle(R.string.gender)
                .setItems(genders, (dialog, which) -> {
                    profileStore.updateGender(genders[which]);
                    bindProfile();
                    Toast.makeText(this, R.string.save_success, Toast.LENGTH_SHORT).show();
                })
                .show();
    }

    private interface ValueConsumer {
        void accept(String value);
    }
}
