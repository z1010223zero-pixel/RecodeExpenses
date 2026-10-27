package com.example.recordexpenses;

import android.os.Bundle;
import android.widget.EditText;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;

import com.example.recordexpenses.domain.PinLockPolicy;

/** 启动密码校验页：验证通过后进入主导航。 */
public class LockActivity extends AppCompatActivity {

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_lock);

        ProfileStore profileStore = new ProfileStore(this);
        EditText pinInput = findViewById(R.id.et_lock_pin);
        findViewById(R.id.btn_unlock).setOnClickListener(v -> {
            String pin = pinInput.getText().toString().trim();
            String pinHash = profileStore.getPinHash();
            if (PinLockPolicy.verify(pin, pinHash == null ? "" : pinHash)) {
                setResult(RESULT_OK);
                finish();
                return;
            }
            Toast.makeText(this, R.string.lock_wrong_pin, Toast.LENGTH_SHORT).show();
            pinInput.setText("");
        });
    }
}
