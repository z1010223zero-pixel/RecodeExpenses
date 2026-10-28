package com.example.recordexpenses;

import android.content.Context;
import android.content.SharedPreferences;

import java.util.Locale;

public class ProfileStore {

    private static final String PREFS_NAME = "profile_prefs";
    /** PIN 摘要、AI API Key 等敏感凭据单独存放，备份规则整体排除该文件。 */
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
    private static final String KEY_AI_ENDPOINT = "ai_endpoint";
    private static final String KEY_AI_MODEL = "ai_model";
    private static final String KEY_AI_API_KEY = "ai_api_key";
    private static final String KEY_ACTIVE_LEDGER_ID = "active_ledger_id";
    private static final String KEY_DETAILS_AMOUNT_HIDDEN = "details_amount_hidden";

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

    /** 一次性迁移：把历史版本存在 profile_prefs 里的敏感字段搬到 secure_prefs 并从旧文件清除。 */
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

    /** 每日提醒时刻，"HH:mm"；未设置或非法时由调用方回退默认值。 */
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

    public boolean isDetailsAmountHidden() {
        return preferences.getBoolean(KEY_DETAILS_AMOUNT_HIDDEN, false);
    }

    public void setDetailsAmountHidden(boolean hidden) {
        preferences.edit().putBoolean(KEY_DETAILS_AMOUNT_HIDDEN, hidden).apply();
    }

    public void setSecurityEnabled(boolean enabled) {
        preferences.edit().putBoolean(KEY_SECURITY_ENABLED, enabled).apply();
    }

    /** 启动密码的摘要（v2 加盐或历史无盐 SHA-256）；null 表示未设置。 */
    public String getPinHash() {
        return securePreferences.getString(KEY_PIN_HASH, null);
    }

    public void setPinHash(String pinHash) {
        securePreferences.edit().putString(KEY_PIN_HASH, pinHash).apply();
    }

    /** PIN 连续失败次数（用于退避锁定），验证成功时清零。 */
    public int getPinFailCount() {
        return securePreferences.getInt(KEY_PIN_FAIL_COUNT, 0);
    }

    public void setPinFailCount(int count) {
        securePreferences.edit().putInt(KEY_PIN_FAIL_COUNT, count).apply();
    }

    /** PIN 退避锁定截止时间戳（epoch 毫秒），0 表示未锁定。 */
    public long getPinLockoutUntil() {
        return securePreferences.getLong(KEY_PIN_LOCKOUT_UNTIL, 0L);
    }

    public void setPinLockoutUntil(long lockoutUntil) {
        securePreferences.edit().putLong(KEY_PIN_LOCKOUT_UNTIL, lockoutUntil).apply();
    }

    /** AI 记账服务配置（P6-2，OpenAI 兼容 chat/completions）；endpoint 为空视为未配置。 */
    public String getAiEndpoint() {
        return preferences.getString(KEY_AI_ENDPOINT, "");
    }

    public String getAiModel() {
        return preferences.getString(KEY_AI_MODEL, "");
    }

    public String getAiApiKey() {
        return securePreferences.getString(KEY_AI_API_KEY, "");
    }

    public void setAiConfig(String endpoint, String model, String apiKey) {
        preferences.edit()
                .putString(KEY_AI_ENDPOINT, endpoint == null ? "" : endpoint.trim())
                .putString(KEY_AI_MODEL, model == null ? "" : model.trim())
                .apply();
        securePreferences.edit()
                .putString(KEY_AI_API_KEY, apiKey == null ? "" : apiKey.trim())
                .apply();
    }

    public boolean isAiConfigured() {
        return !getAiEndpoint().isEmpty() && !getAiModel().isEmpty();
    }

    /** 一次性事件标记（如当日异常消费已提醒过），key 会带日期等上下文由调用方拼装。 */
    public boolean hasFlag(String key) {
        return preferences.getBoolean("flag_" + key, false);
    }

    public void setFlag(String key) {
        preferences.edit().putBoolean("flag_" + key, true).apply();
    }

    /** 退出登录时重置个人资料字段；账号 ID 与账单/账本数据保留。 */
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
}
