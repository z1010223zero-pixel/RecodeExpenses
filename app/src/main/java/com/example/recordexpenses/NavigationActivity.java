package com.example.recordexpenses;

import androidx.appcompat.app.AppCompatActivity;
import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.core.content.ContextCompat;
import androidx.fragment.app.Fragment;

import android.content.Intent;
import android.os.Bundle;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

public class NavigationActivity extends AppCompatActivity {

    private LinearLayout navDetails, navCharts, navDiscover, navMy;
    private LinearLayout navRecord;
    private ImageView iconDetails, iconCharts, iconDiscover, iconMy;
    private TextView labelDetails, labelCharts, labelDiscover, labelMy;
    private ActivityResultLauncher<Intent> recordLauncher;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        // 启动密码（设置页「启动密码」开关）：开启时先校验，验证通过才进主界面
        ProfileStore profileStore = new ProfileStore(this);
        if (profileStore.isSecurityEnabled() && profileStore.getPinHash() != null) {
            startActivity(new Intent(this, LockActivity.class));
            finish();
            return;
        }

        setContentView(R.layout.activity_main_with_nav);

        initViews();
        initLaunchers();
        setupListeners();
        selectNavItem(navDetails);
        loadFragment(new DetailsFragment());
    }

    private void initLaunchers() {
        recordLauncher = registerForActivityResult(new ActivityResultContracts.StartActivityForResult(), result -> {
            if (result.getResultCode() != RESULT_OK || result.getData() == null) {
                return;
            }
            if (result.getData().getBooleanExtra("record_saved", false)) {
                selectNavItem(navDetails);
                loadFragment(new DetailsFragment());
            }
        });
    }

    private void initViews() {
        navDetails = findViewById(R.id.nav_details);
        navCharts = findViewById(R.id.nav_charts);
        navRecord = findViewById(R.id.nav_record);
        navDiscover = findViewById(R.id.nav_discover);
        navMy = findViewById(R.id.nav_my);
        iconDetails = findViewById(R.id.icon_details);
        iconCharts = findViewById(R.id.icon_charts);
        iconDiscover = findViewById(R.id.icon_discover);
        iconMy = findViewById(R.id.icon_my);
        labelDetails = findViewById(R.id.label_details);
        labelCharts = findViewById(R.id.label_charts);
        labelDiscover = findViewById(R.id.label_discover);
        labelMy = findViewById(R.id.label_my);
    }

    private void setupListeners() {
        navDetails.setOnClickListener(v -> {
            selectNavItem(navDetails);
            loadFragment(new DetailsFragment());
        });

        navCharts.setOnClickListener(v -> {
            selectNavItem(navCharts);
            loadFragment(new ChartsFragment());
        });

        navRecord.setOnClickListener(v -> recordLauncher.launch(new Intent(this, RecordActivity.class)));

        navDiscover.setOnClickListener(v -> {
            selectNavItem(navDiscover);
            loadFragment(new DiscoverFragment());
        });

        navMy.setOnClickListener(v -> {
            selectNavItem(navMy);
            loadFragment(new MyFragment());
        });
    }

    private void selectNavItem(LinearLayout selectedItem) {
        int selectedColor = ContextCompat.getColor(this, R.color.primaryDark);
        int normalColor = ContextCompat.getColor(this, R.color.textSecondary);

        iconDetails.setColorFilter(selectedItem == navDetails ? selectedColor : normalColor);
        iconCharts.setColorFilter(selectedItem == navCharts ? selectedColor : normalColor);
        iconDiscover.setColorFilter(selectedItem == navDiscover ? selectedColor : normalColor);
        iconMy.setColorFilter(selectedItem == navMy ? selectedColor : normalColor);

        labelDetails.setTextColor(selectedItem == navDetails ? selectedColor : normalColor);
        labelCharts.setTextColor(selectedItem == navCharts ? selectedColor : normalColor);
        labelDiscover.setTextColor(selectedItem == navDiscover ? selectedColor : normalColor);
        labelMy.setTextColor(selectedItem == navMy ? selectedColor : normalColor);
    }

    private void loadFragment(Fragment fragment) {
        getSupportFragmentManager().beginTransaction()
                .replace(R.id.container, fragment)
                .commit();
    }
}
