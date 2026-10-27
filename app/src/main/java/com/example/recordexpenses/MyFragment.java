package com.example.recordexpenses;

import android.content.Intent;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

import androidx.fragment.app.Fragment;
import androidx.lifecycle.ViewModelProvider;

import com.example.recordexpenses.ui.MyViewModel;

import java.util.Locale;

public class MyFragment extends Fragment {

    private ProfileStore profileStore;
    private MyViewModel viewModel;
    private TextView tvAvatar;
    private TextView tvNickname;
    private TextView tvAccountId;
    private TextView tvRecordsCount;
    private TextView tvRecordDays;
    private TextView tvTotalAmount;

    @Override
    public View onCreateView(LayoutInflater inflater, ViewGroup container, Bundle savedInstanceState) {
        View view = inflater.inflate(R.layout.fragment_my, container, false);
        profileStore = new ProfileStore(requireContext());
        AppContainer appContainer = ((RecordExpensesApp) requireActivity().getApplication()).getContainer();
        viewModel = new ViewModelProvider(this, appContainer.getViewModelFactory())
                .get(MyViewModel.class);

        tvAvatar = view.findViewById(R.id.tv_avatar);
        tvNickname = view.findViewById(R.id.tv_nickname);
        tvAccountId = view.findViewById(R.id.tv_account_id);
        tvRecordsCount = view.findViewById(R.id.tv_records_count);
        tvRecordDays = view.findViewById(R.id.tv_record_days);
        tvTotalAmount = view.findViewById(R.id.tv_total_amount);

        view.findViewById(R.id.row_account).setOnClickListener(v ->
                startActivity(new Intent(requireContext(), AccountSettingsActivity.class)));
        view.findViewById(R.id.row_settings).setOnClickListener(v ->
                startActivity(new Intent(requireContext(), SettingsActivity.class)));
        view.findViewById(R.id.row_import_export).setOnClickListener(v ->
                startActivity(new Intent(requireContext(), SettingsActivity.class)));
        view.findViewById(R.id.card_profile).setOnClickListener(v ->
                startActivity(new Intent(requireContext(), AccountSettingsActivity.class)));
        view.findViewById(R.id.row_about).setOnClickListener(v -> {
            String version;
            try {
                version = requireContext().getPackageManager()
                        .getPackageInfo(requireContext().getPackageName(), 0).versionName;
            } catch (android.content.pm.PackageManager.NameNotFoundException exception) {
                version = "unknown";
            }
            new androidx.appcompat.app.AlertDialog.Builder(requireContext())
                    .setTitle(R.string.about_app)
                    .setMessage(getString(R.string.about_message,
                            getString(R.string.app_name), version))
                    .setPositiveButton(R.string.confirm, null)
                    .show();
        });
        return view;
    }

    @Override
    public void onResume() {
        super.onResume();
        bindProfile();
        loadStats();
    }

    private void bindProfile() {
        ProfileStore.Profile profile = profileStore.getProfile();
        tvNickname.setText(profile.nickname);
        tvAccountId.setText(getString(R.string.account_id) + "  " + profile.accountId);
        tvAvatar.setText(profile.nickname.isEmpty() ? "我" : profile.nickname.substring(0, 1));
    }

    private void loadStats() {
        viewModel.loadStats(stats -> {
            if (!isAdded()) {
                return;
            }
            tvRecordsCount.setText(String.valueOf(stats.recordsCount));
            tvRecordDays.setText(String.valueOf(stats.recordDays));
            tvTotalAmount.setText(String.format(Locale.getDefault(), "%.2f", stats.totalAmount));
        }, error -> {
            if (isAdded()) {
                android.widget.Toast.makeText(requireContext(), "统计加载失败，请重试", android.widget.Toast.LENGTH_SHORT).show();
            }
        });
    }
}
