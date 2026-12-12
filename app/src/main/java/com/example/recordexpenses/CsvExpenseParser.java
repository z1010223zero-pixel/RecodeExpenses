package com.example.recordexpenses;

import java.text.ParsePosition;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;

/**
 * CSV 记账行解析器：不依赖 Android 框架，可在本地单元测试中直接覆盖。
 *
 * 解析规则：
 * 1. 5 列本机历史格式：日期 / 分类 / 类型 / 金额 / 备注
 * 2. 6-7 列本机增强格式（第 4 列为数值金额）：日期 / 分类 / 类型 / 金额 / 备注 / 账本 / 标签
 * 3. 6 列及以上第三方账单格式（第 5 列为数值金额）：日期 / 类型 / 分类 / 账户 / 金额 / 备注
 */
public final class CsvExpenseParser {

    /** 与 ExpenseRepository 的类型取值保持一致：0 支出，1 收入，2 转账。 */
    public static final int TYPE_EXPENSE = 0;
    public static final int TYPE_INCOME = 1;
    public static final int TYPE_TRANSFER = 2;

    private static final String TYPE_EXPENSE_TEXT = "支出";
    private static final String TYPE_INCOME_TEXT = "收入";
    public static final String TYPE_TRANSFER_TEXT = "转账";
    /** 转账行的转入账本以该前缀编码在备注列：转入:账本名 [原备注]。 */
    public static final String TRANSFER_NOTE_PREFIX = "转入:";

    public static final class ParsedRow {
        public final String category;
        public final double amount;
        public final int type;
        public final Date date;
        public final String note;
        public final String ledgerName;
        public final String tags;

        public ParsedRow(String category, double amount, int type, Date date, String note) {
            this(category, amount, type, date, note, "", "");
        }

        public ParsedRow(String category, double amount, int type, Date date, String note,
                         String ledgerName, String tags) {
            this.category = category;
            this.amount = amount;
            this.type = type;
            this.date = date;
            this.note = note;
            this.ledgerName = ledgerName == null ? "" : ledgerName;
            this.tags = tags == null ? "" : tags;
        }
    }

    public static final class ParseOutcome {
        public final boolean success;
        public final ParsedRow row;
        public final String errorMessage;

        private ParseOutcome(boolean success, ParsedRow row, String errorMessage) {
            this.success = success;
            this.row = row;
            this.errorMessage = errorMessage;
        }

        public static ParseOutcome success(ParsedRow row) {
            return new ParseOutcome(true, row, "");
        }

        public static ParseOutcome fail(String errorMessage) {
            return new ParseOutcome(false, null, errorMessage);
        }
    }

    /** 导入预览统计：数据行的总数 / 可导入数 / 失败数、日期范围与重复文件指纹预警。 */
    public static final class ImportStats {
        public final int totalLines;
        public final int validCount;
        public final int failedCount;
        public final Date minDate;
        public final Date maxDate;
        public final String fileHash;
        public final boolean duplicateFile;

        public ImportStats(int totalLines, int validCount, int failedCount, Date minDate, Date maxDate) {
            this(totalLines, validCount, failedCount, minDate, maxDate, "", false);
        }

        public ImportStats(int totalLines, int validCount, int failedCount, Date minDate, Date maxDate,
                           String fileHash, boolean duplicateFile) {
            this.totalLines = totalLines;
            this.validCount = validCount;
            this.failedCount = failedCount;
            this.minDate = minDate;
            this.maxDate = maxDate;
            this.fileHash = fileHash == null ? "" : fileHash;
            this.duplicateFile = duplicateFile;
        }
    }

    /** 对数据行（已去表头）做只读解析统计，供导入前预览。 */
    public static ImportStats analyzeLines(List<String> dataLines) {
        int valid = 0;
        int failed = 0;
        Date min = null;
        Date max = null;
        for (String line : dataLines) {
            ParseOutcome outcome = parse(line);
            if (!outcome.success) {
                failed++;
                continue;
            }
            valid++;
            Date date = outcome.row.date;
            if (min == null || date.before(min)) {
                min = date;
            }
            if (max == null || date.after(max)) {
                max = date;
            }
        }
        return new ImportStats(dataLines.size(), valid, failed, min, max);
    }

    private CsvExpenseParser() {
    }

    public static ParseOutcome parse(String csvLine) {
        if (csvLine == null || csvLine.chars().filter(c -> c == '"').count() % 2 != 0) {
            return ParseOutcome.fail("引号未闭合");
        }
        String[] values = splitCsv(csvLine);
        if (values.length < 5) {
            return ParseOutcome.fail("字段数量不足");
        }
        try {
            CsvSchema schema = detectSchema(values);
            Date date = parseDate(values[schema.dateIndex]);
            if (date == null) {
                return ParseOutcome.fail("字段格式不合法");
            }
            String category = cleanCell(values[schema.categoryIndex]);
            String typeText = normalizeTypeText(values[schema.typeIndex]);
            int type;
            if (TYPE_INCOME_TEXT.equals(typeText)) {
                type = TYPE_INCOME;
            } else if (TYPE_EXPENSE_TEXT.equals(typeText)) {
                type = TYPE_EXPENSE;
            } else if (TYPE_TRANSFER_TEXT.equals(typeText)) {
                type = TYPE_TRANSFER;
            } else {
                return ParseOutcome.fail("类型仅支持“收入/支出/转账”");
            }
            java.math.BigDecimal decimal = new java.math.BigDecimal(cleanCell(values[schema.amountIndex]));
            double amount = decimal.doubleValue();
            if (!Double.isFinite(amount) || decimal.stripTrailingZeros().scale() > 2
                    || decimal.compareTo(java.math.BigDecimal.valueOf(amount)) != 0
                    || amount > 999999999999.99) {
                return ParseOutcome.fail("金额超出范围或精度超过分");
            }
            String note = schema.noteIndex >= 0 && schema.noteIndex < values.length
                    ? cleanCell(values[schema.noteIndex]) : "";
            String ledgerName = schema.ledgerIndex >= 0 && schema.ledgerIndex < values.length
                    ? cleanCell(values[schema.ledgerIndex]) : "";
            String tags = schema.tagsIndex >= 0 && schema.tagsIndex < values.length
                    ? cleanCell(values[schema.tagsIndex]) : "";
            // isFinite 拒绝 "NaN"/"Infinity"：parseDouble 均可解析成功且 Infinity>0，
            // 一旦入库会让后续 SUM(amount) 统计全部失效
            if (category.isEmpty() || !Double.isFinite(amount) || amount <= 0) {
                return ParseOutcome.fail("分类为空或金额不合法");
            }
            return ParseOutcome.success(new ParsedRow(category, amount, type, date, note, ledgerName, tags));
        } catch (Exception exception) {
            return ParseOutcome.fail("字段格式不合法");
        }
    }

    public static String[] splitCsv(String line) {
        List<String> values = new ArrayList<>();
        StringBuilder current = new StringBuilder();
        boolean inQuotes = false;
        for (int i = 0; i < line.length(); i++) {
            char c = line.charAt(i);
            if (c == '"') {
                if (inQuotes && i + 1 < line.length() && line.charAt(i + 1) == '"') {
                    current.append('"');
                    i++;
                } else {
                    inQuotes = !inQuotes;
                }
                continue;
            }
            if (c == ',' && !inQuotes) {
                values.add(current.toString());
                current.setLength(0);
                continue;
            }
            current.append(c);
        }
        values.add(current.toString());
        return values.toArray(new String[0]);
    }

    /**
     * 按逻辑记录切分整段 CSV 内容：引号字段内的换行不会切断记录。
     * 逐行 readLine 会把含换行的引号字段拆成两条脏数据，第三方账单导出常见。
     */
    public static List<String> splitCsvRecords(String content) {
        List<String> records = new ArrayList<>();
        StringBuilder current = new StringBuilder();
        boolean inQuotes = false;
        for (int i = 0; i < content.length(); i++) {
            char c = content.charAt(i);
            if (c == '"') {
                inQuotes = !inQuotes;
                current.append(c);
            } else if ((c == '\n' || c == '\r') && !inQuotes) {
                if (c == '\r' && i + 1 < content.length() && content.charAt(i + 1) == '\n') {
                    i++;
                }
                records.add(current.toString());
                current.setLength(0);
            } else {
                current.append(c);
            }
        }
        if (current.length() > 0) {
            records.add(current.toString());
        }
        return records;
    }

    private static Date parseDate(String raw) {
        String value = cleanCell(raw);
        if (value.isEmpty()) {
            // 空日期沿用导入的历史行为：以导入时刻作为记账时间，避免整行失败。
            return new Date();
        }
        for (SimpleDateFormat format : getSupportedDateFormats()) {
            format.setLenient(false);
            ParsePosition pos = new ParsePosition(0);
            Date parsed = format.parse(value, pos);
            if (parsed != null && pos.getIndex() == value.length()) return parsed;
        }
        return null;
    }

    // 日期是机器格式，固定 Locale 避免非拉丁数字 locale 解析失败。
    private static List<SimpleDateFormat> getSupportedDateFormats() {
        List<SimpleDateFormat> formats = new ArrayList<>();
        formats.add(new SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US));
        formats.add(new SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US));
        formats.add(new SimpleDateFormat("yyyy-MM-dd", Locale.US));
        formats.add(new SimpleDateFormat("yyyy年M月d日 HH:mm:ss", Locale.US));
        formats.add(new SimpleDateFormat("yyyy年M月d日", Locale.US));
        return formats;
    }

    private static String cleanCell(String value) {
        return value == null ? "" : stripBom(value).trim();
    }

    private static String stripBom(String text) {
        if (text != null && !text.isEmpty() && text.charAt(0) == '\uFEFF') {
            return text.substring(1);
        }
        return text;
    }

    private static String normalizeTypeText(String value) {
        String normalized = cleanCell(value);
        if (TYPE_EXPENSE_TEXT.equals(normalized) || TYPE_INCOME_TEXT.equals(normalized)
                || TYPE_TRANSFER_TEXT.equals(normalized)) {
            return normalized;
        }
        if (normalized.contains("支")) {
            return TYPE_EXPENSE_TEXT;
        }
        if (normalized.contains("收")) {
            return TYPE_INCOME_TEXT;
        }
        if (normalized.contains("转")) {
            return TYPE_TRANSFER_TEXT;
        }
        return normalized;
    }

    private static boolean isNumericAmountCell(String raw) {
        String text = cleanCell(raw);
        if (text.isEmpty()) {
            return false;
        }
        try {
            double v = Double.parseDouble(text);
            return Double.isFinite(v);
        } catch (NumberFormatException ignored) {
            return false;
        }
    }

    private static boolean isRecognizedTypeCell(String raw) {
        String normalized = normalizeTypeText(raw);
        return TYPE_EXPENSE_TEXT.equals(normalized)
                || TYPE_INCOME_TEXT.equals(normalized)
                || TYPE_TRANSFER_TEXT.equals(normalized);
    }

    private static CsvSchema detectSchema(String[] values) {
        if (values.length >= 6) {
            // 本机扩展格式（6/7列：日期,分类,类型,金额,备注[,账本,标签]）：第 3 列(index=2)为类型且第 4 列(index=3)为金额；
            // 第三方 6 列格式（日期,类型,分类,账户,金额,备注）：第 2 列(index=1)为类型且第 5 列(index=4)为金额。
            if (isRecognizedTypeCell(values[2]) && isNumericAmountCell(values[3])) {
                return new CsvSchema(0, 1, 2, 3, 4, 5, values.length >= 7 ? 6 : -1);
            }
            return new CsvSchema(0, 2, 1, 4, 5, -1, -1);
        }
        return new CsvSchema(0, 1, 2, 3, 4, -1, -1);
    }

    private static final class CsvSchema {
        final int dateIndex;
        final int categoryIndex;
        final int typeIndex;
        final int amountIndex;
        final int noteIndex;
        final int ledgerIndex;
        final int tagsIndex;

        CsvSchema(int dateIndex, int categoryIndex, int typeIndex, int amountIndex,
                  int noteIndex, int ledgerIndex, int tagsIndex) {
            this.dateIndex = dateIndex;
            this.categoryIndex = categoryIndex;
            this.typeIndex = typeIndex;
            this.amountIndex = amountIndex;
            this.noteIndex = noteIndex;
            this.ledgerIndex = ledgerIndex;
            this.tagsIndex = tagsIndex;
        }
    }
}
