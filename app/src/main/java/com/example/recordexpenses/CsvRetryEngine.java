package com.example.recordexpenses;

import java.util.ArrayList;
import java.util.List;

/**
 * CSV 失败行重试引擎：不依赖 Android 框架与数据库，可在本地单元测试中直接覆盖。
 *
 * 语义：
 * 批量重试对每一行独立处理，单行失败不中断整批；仍失败的行保留在失败列表中，
 * 以便继续重试。单行修正重试按原始行号定位，修正后仍失败时保留修正后的内容，
 * 成功后该行从失败列表中移除。
 */
public final class CsvRetryEngine {

    public static final class FailedRow {
        public final int lineNo;
        public final String rawLine;

        public FailedRow(int lineNo, String rawLine) {
            this.lineNo = lineNo;
            this.rawLine = rawLine;
        }
    }

    public interface RowParser {
        CsvExpenseParser.ParseOutcome parse(String rawLine);
    }

    public interface RowSink {
        void insert(CsvExpenseParser.ParsedRow row) throws Exception;
    }

    public static final class RetryOutcome {
        public final int successCount;
        public final List<String> failedErrors;
        public final List<FailedRow> remainingRows;

        public RetryOutcome(int successCount, List<String> failedErrors, List<FailedRow> remainingRows) {
            this.successCount = successCount;
            this.failedErrors = failedErrors;
            this.remainingRows = remainingRows;
        }
    }

    private CsvRetryEngine() {
    }

    public static RetryOutcome retryRows(List<FailedRow> rows, RowParser parser, RowSink sink) {
        int success = 0;
        List<String> errors = new ArrayList<>();
        List<FailedRow> remaining = new ArrayList<>();
        for (FailedRow row : rows) {
            CsvExpenseParser.ParseOutcome outcome = parser.parse(row.rawLine);
            if (!outcome.success) {
                remaining.add(row);
                errors.add("原第" + row.lineNo + "行重试失败: " + outcome.errorMessage);
                continue;
            }
            try {
                sink.insert(outcome.row);
                success++;
            } catch (Exception exception) {
                remaining.add(row);
                errors.add("原第" + row.lineNo + "行重试失败: 写入失败");
            }
        }
        return new RetryOutcome(success, errors, remaining);
    }

    public static RetryOutcome retrySingleRow(List<FailedRow> rows, int lineNo, String correctedLine,
                                              RowParser parser, RowSink sink) {
        List<FailedRow> remaining = new ArrayList<>(rows);
        FailedRow target = null;
        int targetIndex = -1;
        for (int i = 0; i < remaining.size(); i++) {
            if (remaining.get(i).lineNo == lineNo) {
                target = remaining.get(i);
                targetIndex = i;
                break;
            }
        }
        if (target == null) {
            List<String> errors = new ArrayList<>();
            errors.add("第" + lineNo + "行不在失败列表中");
            return new RetryOutcome(0, errors, remaining);
        }
        CsvExpenseParser.ParseOutcome outcome = parser.parse(correctedLine);
        if (!outcome.success) {
            remaining.set(targetIndex, new FailedRow(lineNo, correctedLine));
            List<String> errors = new ArrayList<>();
            errors.add("原第" + lineNo + "行重试失败: " + outcome.errorMessage);
            return new RetryOutcome(0, errors, remaining);
        }
        try {
            sink.insert(outcome.row);
        } catch (Exception exception) {
            remaining.set(targetIndex, new FailedRow(lineNo, correctedLine));
            List<String> errors = new ArrayList<>();
            errors.add("原第" + lineNo + "行重试失败: 写入失败");
            return new RetryOutcome(0, errors, remaining);
        }
        remaining.remove(targetIndex);
        return new RetryOutcome(1, new ArrayList<String>(), remaining);
    }
}
