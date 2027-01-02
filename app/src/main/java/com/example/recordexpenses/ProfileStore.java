package com.example.recordexpenses;

import android.content.Context;
import android.content.SharedPreferences;

import java.util.HashSet;
import java.util.Locale;
import java.util.Set;

public class ProfileStore implements LedgerPreferences {

    public static final String CLOUD_PROTOCOL_NUTSTORE = "NUTSTORE";
    public static final String CLOUD_PROTOCOL_WEBDAV = "WEBDAV";
    public static final String CLOUD_PROTOCOL_S3 = "S3";

    private static final String PREFS_NAME = "profile_prefs";
    /** PIN 摘要、AI API Key、云同步密码/SecretKey 等敏感凭据单独存放，备份规则整体排除该文件。 */
    private static final String SECURE_PREFS_NAME = "secure_prefs";
    private static final String KEY_ACCOUNT_ID = "account_id";
    private static final String KEY_NICKNAME = "nickname";
    private static final String KEY_GENDER = "gender";
    private static final String KEY_PHONE = "phone";
    private static final String KEY_WECHAT = "wechat";
    private static final String KEY_REMINDER_ENABLED = "reminder_enabled";
    private static final String KEY_REMINDER_TIME = "reminder_time";
    private static final String KEY_SECURITY_ENABLED = "security_enabled";
    private static final String KEY_PIN_HASH = "pin_hash";
    private static final String KEY_PIN_FAIL_COUNT = "pin_fail_count";
    private static final String KEY_PIN_LOCKOUT_UNTIL = "pin_lockout_until";
    private static final String KEY_PIN_LOCKOUT_ELAPSED_UNTIL = "pin_lockout_elapsed_until";
    private static final String KEY_AI_ENDPOINT = "ai_endpoint";
    private static final String KEY_AI_MODEL = "ai_model";
    private static final String KEY_AI_API_KEY = "ai_api_key";
    private static final String KEY_ACTIVE_LEDGER_ID = "active_ledger_id";
    private static final String KEY_DETAILS_AMOUNT_HIDDEN = "details_amount_hidden";
    private static final String KEY_IMPORTED_CSV_HASHES = "imported_csv_hashes";
    private static final String KEY_HIDDEN_NOTE_SUGGESTIONS = "hidden_note_suggestions";
    private static final String KEY_MONTHLY_BUDGET_PREFIX = "monthly_budget_";

    // 云端同步配置项
    private static final String KEY_CLOUD_PROTOCOL = "cloud_protocol";
    private static final String KEY_CLOUD_ENDPOINT = "cloud_endpoint";
    private static final String KEY_CLOUD_USERNAME = "cloud_username";
    private static final String KEY_CLOUD_SECRET = "cloud_secret";
    private static final String KEY_CLOUD_BUCKET = "cloud_bucket";
    private static final String KEY_CLOUD_REGION = "cloud_region";
    private static final String KEY_CLOUD_REMOTE_PATH = "cloud_remote_path";
    private static final String KEY_CLOUD_S3_VIRTUAL_HOSTED = "cloud_s3_virtual_hosted";
    private static final String KEY_CLOUD_AUTO_SYNC = "cloud_auto_sync_encrypted_v1";
    private static final String KEY_CLOUD_LAST_SYNC_TIME = "cloud_last_sync_time";
    private static final String KEY_CLOUD_LAST_SYNC_STATUS = "cloud_last_sync_status";

    private final SharedPreferences preferences;
    private final SharedPreferences securePreferences;
    private final Context context;

    public ProfileStore(Context context) {
        this.context = context.getApplicationContext();
        preferences = this.context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
        securePreferences = this.context.getSharedPreferences(SECURE_PREFS_NAME, Context.MODE_PRIVATE);
        migrateSecretsToSecurePrefs();
        ensureDefaults();
    }

    private void migrateSecretsToSecurePrefs() {
        if (preferences.contains(KEY_PIN_HASH) || preferences.contains(KEY_AI_API_KEY)) {
            SharedPreferences.Editor secureEdit = securePreferences.edit();
            SharedPreferences.Editor publicEdit = preferences.edit();
            if (preferences.contains(KEY_PIN_HASH) && !securePreferences.contains(KEY_PIN_HASH)) {
                secureEdit.putString(KEY_PIN_HASH, preferences.getString(KEY_PIN_HASH, null));
                publicEdit.remove(KEY_PIN_HASH);
            }
            if (preferences.contains(KEY_AI_API_KEY) && !securePreferences.contains(KEY_AI_API_KEY)) {
                secureEdit.putString(KEY_AI_API_KEY, preferences.getString(KEY_AI_API_KEY, ""));
                publicEdit.remove(KEY_AI_API_KEY);
            }
            secureEdit.apply();
            publicEdit.apply();
        }
    }

    public Profile getProfile() {
        return new Profile(
                preferences.getString(KEY_ACCOUNT_ID, generateAccountId()),
                preferences.getString(KEY_NICKNAME, context.getString(R.string.default_nickname)),
                preferences.getString(KEY_GENDER, context.getString(R.string.not_set)),
                preferences.getString(KEY_PHONE, context.getString(R.string.not_set)),
                preferences.getString(KEY_WECHAT, context.getString(R.string.not_set))
        );
    }

    public void updateNickname(String nickname) {
        preferences.edit().putString(KEY_NICKNAME, emptyToDefault(nickname)).apply();
    }

    public void updateGender(String gender) {
        preferences.edit().putString(KEY_GENDER, emptyToDefault(gender)).apply();
    }

    public void updatePhone(String phone) {
        preferences.edit().putString(KEY_PHONE, emptyToDefault(phone)).apply();
    }

    public void updateWechat(String wechat) {
        preferences.edit().putString(KEY_WECHAT, emptyToDefault(wechat)).apply();
    }

    public boolean isReminderEnabled() {
        return preferences.getBoolean(KEY_REMINDER_ENABLED, false);
    }

    public void setReminderEnabled(boolean enabled) {
        preferences.edit().putBoolean(KEY_REMINDER_ENABLED, enabled).apply();
    }

    public String getReminderTime() {
        return preferences.getString(KEY_REMINDER_TIME, null);
    }

    public void setReminderTime(String timeOfDay) {
        preferences.edit().putString(KEY_REMINDER_TIME, timeOfDay).apply();
    }

    public boolean isSecurityEnabled() {
        return preferences.getBoolean(KEY_SECURITY_ENABLED, false);
    }

    public long getActiveLedgerId() {
        return preferences.getLong(KEY_ACTIVE_LEDGER_ID, 1L);
    }

    public void setActiveLedgerId(long ledgerId) {
        preferences.edit().putLong(KEY_ACTIVE_LEDGER_ID, ledgerId).apply();
    }

    /** 获取指定账本（或 ALL_LEDGERS_ID = -1L）的月度预算，未设置返回 0.0。 */
    public double getMonthlyBudget(long ledgerId) {
        String raw = preferences.getString(KEY_MONTHLY_BUDGET_PREFIX + ledgerId, "0");
        if (raw == null || raw.isEmpty()) {
            return 0D;
        }
        try {
            double val = Double.parseDouble(raw);
            return (Double.isFinite(val) && val > 0D) ? val : 0D;
        } catch (NumberFormatException ignored) {
            return 0D;
        }
    }

    /** 设置指定账本的月度预算（传 <= 0 表示清除预算）。 */
    public void setMonthlyBudget(long ledgerId, double amount) {
        String key = KEY_MONTHLY_BUDGET_PREFIX + ledgerId;
        if (!Double.isFinite(amount) || amount <= 0D) {
            preferences.edit().remove(key).apply();
        } else {
            preferences.edit()
                    .putString(key, String.format(Locale.US, "%.2f", amount))
                    .apply();
        }
    }

    public boolean isDetailsAmountHidden() {
        return preferences.getBoolean(KEY_DETAILS_AMOUNT_HIDDEN, false);
    }

    public void setDetailsAmountHidden(boolean hidden) {
        preferences.edit().putBoolean(KEY_DETAILS_AMOUNT_HIDDEN, hidden).apply();
    }

    public void setSecurityEnabled(boolean enabled) {
        preferences.edit().putBoolean(KEY_SECURITY_ENABLED, enabled).apply();
    }

    public String getPinHash() {
        return securePreferences.getString(KEY_PIN_HASH, null);
    }

    public void setPinHash(String pinHash) {
        securePreferences.edit().putString(KEY_PIN_HASH, pinHash).apply();
    }

    public int getPinFailCount() {
        return securePreferences.getInt(KEY_PIN_FAIL_COUNT, 0);
    }

    public void setPinFailCount(int count) {
        securePreferences.edit().putInt(KEY_PIN_FAIL_COUNT, count).apply();
    }

    public long getPinLockoutUntil() {
        return securePreferences.getLong(KEY_PIN_LOCKOUT_UNTIL, 0L);
    }

    public void setPinLockoutUntil(long lockoutUntil) {
        securePreferences.edit().putLong(KEY_PIN_LOCKOUT_UNTIL, lockoutUntil).apply();
    }

    public long getPinLockoutElapsedUntil() {
        return securePreferences.getLong(KEY_PIN_LOCKOUT_ELAPSED_UNTIL, 0L);
    }

    public void setPinLockoutElapsedUntil(long lockoutElapsedUntil) {
        securePreferences.edit().putLong(KEY_PIN_LOCKOUT_ELAPSED_UNTIL, lockoutElapsedUntil).apply();
    }

    public String getAiEndpoint() {
        return preferences.getString(KEY_AI_ENDPOINT, "");
    }

    public String getAiModel() {
        return preferences.getString(KEY_AI_MODEL, "");
    }

    public String getAiApiKey() {
        return CredentialStore.read(securePreferences, KEY_AI_API_KEY, getAiEndpoint());
    }

    public String getBackupPassword() {
        return CredentialStore.read(securePreferences, "backup_password", "backup-v1");
    }

    public void setBackupPassword(String password) {
        if (password.trim().length() < 12) throw new IllegalArgumentException("备份口令至少 12 位");
        CredentialStore.save(securePreferences, "backup_password", password.trim(), "backup-v1");
    }

    public void setAiConfig(String endpoint, String model, String apiKey) {
        CredentialStore.save(securePreferences, KEY_AI_API_KEY, apiKey, endpoint == null ? "" : endpoint.trim());
        preferences.edit()
                .putString(KEY_AI_ENDPOINT, endpoint == null ? "" : endpoint.trim())
                .putString(KEY_AI_MODEL, model == null ? "" : model.trim())
                .apply();
    }

    public boolean isAiConfigured() {
        return !getAiEndpoint().isEmpty() && !getAiModel().isEmpty();
    }

    /** 读取当前云同步配置（含坚果云 / 自定义 WebDAV / S3 兼容协议）。 */
    public CloudSyncConfig getCloudSyncConfig() {
        String protocol = preferences.getString(KEY_CLOUD_PROTOCOL, CLOUD_PROTOCOL_NUTSTORE);
        String defaultEndpoint = CLOUD_PROTOCOL_NUTSTORE.equals(protocol)
                ? "https://dav.jianguoyun.com/dav/"
                : "";
        String endpoint = preferences.getString(KEY_CLOUD_ENDPOINT, defaultEndpoint);
        return new CloudSyncConfig(
                protocol == null ? CLOUD_PROTOCOL_NUTSTORE : protocol,
                endpoint,
                preferences.getString(KEY_CLOUD_USERNAME, ""),
                CredentialStore.read(securePreferences, KEY_CLOUD_SECRET, endpoint),
                preferences.getString(KEY_CLOUD_BUCKET, ""),
                preferences.getString(KEY_CLOUD_REGION, "auto"),
                preferences.getString(KEY_CLOUD_REMOTE_PATH, "RecordExpenses/record-expenses-sync.zip"),
                preferences.getBoolean(KEY_CLOUD_AUTO_SYNC, false),
                preferences.getString(KEY_CLOUD_LAST_SYNC_TIME, ""),
                preferences.getString(KEY_CLOUD_LAST_SYNC_STATUS, ""),
                isS3VirtualHostedStyle()
        );
    }

    /** 保存云同步连接配置，应用密码 / SecretKey 存入 secure_prefs。 */
    public void saveCloudSyncConfig(
            String protocol,
            String endpoint,
            String username,
            String secret,
            String bucket,
            String region,
            String remotePath,
            boolean autoSyncEnabled
    ) {
        String cleanProtocol = (protocol == null || protocol.trim().isEmpty())
                ? CLOUD_PROTOCOL_NUTSTORE : protocol.trim();
        String cleanEndpoint = endpoint == null ? "" : endpoint.trim();
        if (CLOUD_PROTOCOL_NUTSTORE.equals(cleanProtocol) && cleanEndpoint.isEmpty()) {
            cleanEndpoint = "https://dav.jianguoyun.com/dav/";
        }
        String cleanRemotePath = (remotePath == null || remotePath.trim().isEmpty())
                ? "RecordExpenses/record-expenses-sync.zip"
                : remotePath.trim();
        CredentialStore.save(securePreferences, KEY_CLOUD_SECRET, secret, cleanEndpoint);
        preferences.edit()
                .putString(KEY_CLOUD_PROTOCOL, cleanProtocol)
                .putString(KEY_CLOUD_ENDPOINT, cleanEndpoint)
                .putString(KEY_CLOUD_USERNAME, username == null ? "" : username.trim())
                .putString(KEY_CLOUD_BUCKET, bucket == null ? "" : bucket.trim())
                .putString(KEY_CLOUD_REGION, (region == null || region.trim().isEmpty()) ? "auto" : region.trim())
                .putString(KEY_CLOUD_REMOTE_PATH, cleanRemotePath)
                .putBoolean(KEY_CLOUD_AUTO_SYNC, autoSyncEnabled)
                .apply();
    }

    public void setCloudAutoSyncEnabled(boolean enabled) {
        preferences.edit().putBoolean(KEY_CLOUD_AUTO_SYNC, enabled).apply();
    }

    public boolean isS3VirtualHostedStyle() {
        return preferences.getBoolean(KEY_CLOUD_S3_VIRTUAL_HOSTED, false);
    }

    public void setS3VirtualHostedStyle(boolean enabled) {
        preferences.edit().putBoolean(KEY_CLOUD_S3_VIRTUAL_HOSTED, enabled).apply();
    }

    public boolean isCloudSyncConfigured() {
        CloudSyncConfig cfg = getCloudSyncConfig();
        return cfg.isConfigured();
    }

    public void recordCloudSyncStatus(String timeText, String statusText) {
        preferences.edit()
                .putString(KEY_CLOUD_LAST_SYNC_TIME, timeText == null ? "" : timeText)
                .putString(KEY_CLOUD_LAST_SYNC_STATUS, statusText == null ? "" : statusText)
                .apply();
    }

    public boolean hasFlag(String key) {
        return preferences.getBoolean("flag_" + key, false);
    }

    public void setFlag(String key) {
        preferences.edit().putBoolean("flag_" + key, true).apply();
    }

    public boolean hasImportedCsvHash(String sha256) {
        if (sha256 == null || sha256.isEmpty()) {
            return false;
        }
        Set<String> existing = preferences.getStringSet(KEY_IMPORTED_CSV_HASHES, null);
        return existing != null && existing.contains(sha256);
    }

    public void recordImportedCsvHash(String sha256) {
        if (sha256 == null || sha256.isEmpty()) {
            return;
        }
        Set<String> existing = preferences.getStringSet(KEY_IMPORTED_CSV_HASHES, null);
        Set<String> updated = existing == null ? new HashSet<>() : new HashSet<>(existing);
        updated.add(sha256);
        preferences.edit().putStringSet(KEY_IMPORTED_CSV_HASHES, updated).apply();
    }

    public Set<String> getHiddenNoteSuggestions() {
        Set<String> existing = preferences.getStringSet(KEY_HIDDEN_NOTE_SUGGESTIONS, null);
        return existing == null ? new HashSet<>() : new HashSet<>(existing);
    }

    public void hideNoteSuggestion(String note) {
        if (note == null) {
            return;
        }
        String clean = note.trim();
        if (clean.isEmpty()) {
            return;
        }
        Set<String> updated = getHiddenNoteSuggestions();
        updated.add(clean);
        preferences.edit().putStringSet(KEY_HIDDEN_NOTE_SUGGESTIONS, updated).apply();
    }

    public void resetProfile() {
        preferences.edit()
                .putString(KEY_NICKNAME, context.getString(R.string.default_nickname))
                .putString(KEY_GENDER, context.getString(R.string.not_set))
                .putString(KEY_PHONE, context.getString(R.string.not_set))
                .putString(KEY_WECHAT, context.getString(R.string.not_set))
                .apply();
    }

    private void ensureDefaults() {
        if (!preferences.contains(KEY_ACCOUNT_ID)) {
            preferences.edit()
                    .putString(KEY_ACCOUNT_ID, generateAccountId())
                    .putString(KEY_NICKNAME, context.getString(R.string.default_nickname))
                    .putString(KEY_GENDER, context.getString(R.string.not_set))
                    .putString(KEY_PHONE, context.getString(R.string.not_set))
                    .putString(KEY_WECHAT, context.getString(R.string.not_set))
                    .putLong(KEY_ACTIVE_LEDGER_ID, 1L)
                    .apply();
        }
    }

    private String emptyToDefault(String value) {
        if (value == null || value.trim().isEmpty()) {
            return context.getString(R.string.not_set);
        }
        return value.trim();
    }

    private String generateAccountId() {
        long seed = System.currentTimeMillis() % 100000000L;
        return String.format(Locale.getDefault(), "%08d", seed);
    }

    public static class Profile {
        public final String accountId;
        public final String nickname;
        public final String gender;
        public final String phone;
        public final String wechat;

        public Profile(String accountId, String nickname, String gender, String phone, String wechat) {
            this.accountId = accountId;
            this.nickname = nickname;
            this.gender = gender;
            this.phone = phone;
            this.wechat = wechat;
        }
    }

    public static class CloudSyncConfig {
        public final String protocol;
        public final String endpoint;
        public final String username;
        public final String secret;
        public final String bucket;
        public final String region;
        public final String remotePath;
        public final boolean autoSyncEnabled;
        public final String lastSyncTime;
        public final String lastSyncStatus;
        public final boolean useVirtualHostedStyle;

        public CloudSyncConfig(
                String protocol,
                String endpoint,
                String username,
                String secret,
                String bucket,
                String region,
                String remotePath,
                boolean autoSyncEnabled,
                String lastSyncTime,
                String lastSyncStatus
        ) {
            this(protocol, endpoint, username, secret, bucket, region, remotePath,
                    autoSyncEnabled, lastSyncTime, lastSyncStatus, false);
        }

        public CloudSyncConfig(
                String protocol,
                String endpoint,
                String username,
                String secret,
                String bucket,
                String region,
                String remotePath,
                boolean autoSyncEnabled,
                String lastSyncTime,
                String lastSyncStatus,
                boolean useVirtualHostedStyle
        ) {
            this.protocol = protocol == null ? CLOUD_PROTOCOL_NUTSTORE : protocol;
            this.endpoint = endpoint == null ? "" : endpoint;
            this.username = username == null ? "" : username;
            this.secret = secret == null ? "" : secret;
            this.bucket = bucket == null ? "" : bucket;
            this.region = region == null ? "auto" : region;
            this.remotePath = remotePath == null ? "RecordExpenses/record-expenses-sync.zip" : remotePath;
            this.autoSyncEnabled = autoSyncEnabled;
            this.lastSyncTime = lastSyncTime == null ? "" : lastSyncTime;
            this.lastSyncStatus = lastSyncStatus == null ? "" : lastSyncStatus;
            this.useVirtualHostedStyle = useVirtualHostedStyle;
        }

        public boolean isConfigured() {
            if (CLOUD_PROTOCOL_S3.equals(protocol)) {
                return !endpoint.isEmpty() && !username.isEmpty() && !secret.isEmpty() && !bucket.isEmpty();
            }
            return !endpoint.isEmpty() && !username.isEmpty() && !secret.isEmpty();
        }
    }
}
