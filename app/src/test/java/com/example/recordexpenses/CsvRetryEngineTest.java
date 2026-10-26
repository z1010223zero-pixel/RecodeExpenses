package com.example.recordexpenses;

import org.junit.Assert;
import org.junit.Test;

import java.util.ArrayList;
import java.util.Date;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public class CsvRetryEngineTest {

    private static CsvExpenseParser.ParsedRow sampleRow() {
        return new CsvExpenseParser.ParsedRow("餐饮", 18.5, CsvExpenseParser.TYPE_EXPENSE,
                new Date(), "午饭");
    }

    private static class StubParser implements CsvRetryEngine.RowParser {
        private final Map<String, CsvExpenseParser.ParseOutcome> outcomes = new HashMap<>();

        void whenParses(String line) {
            outcomes.put(line, CsvExpenseParser.ParseOutcome.success(sampleRow()));
        }

        void whenFails(String line, String errorMessage) {
            outcomes.put(line, CsvExpenseParser.ParseOutcome.fail(errorMessage));
        }

        @Override
        public CsvExpenseParser.ParseOutcome parse(String rawLine) {
            CsvExpenseParser.ParseOutcome outcome = outcomes.get(rawLine);
            if (outcome == null) {
                return CsvExpenseParser.ParseOutcome.fail("字段格式不合法");
            }
            return outcome;
        }
    }

    private static class RecordingSink implements CsvRetryEngine.RowSink {
        final List<CsvExpenseParser.ParsedRow> inserted = new ArrayList<>();
        final List<CsvExpenseParser.ParsedRow> failOn = new ArrayList<>();

        @Override
        public void insert(CsvExpenseParser.ParsedRow row) throws Exception {
            if (failOn.contains(row)) {
                throw new IllegalStateException("insert failed");
            }
            inserted.add(row);
        }
    }

    private static List<CsvRetryEngine.FailedRow> rows(CsvRetryEngine.FailedRow... rows) {
        List<CsvRetryEngine.FailedRow> list = new ArrayList<>();
        for (CsvRetryEngine.FailedRow row : rows) {
            list.add(row);
        }
        return list;
    }

    @Test
    public void retryAllSucceed() {
        StubParser parser = new StubParser();
        parser.whenParses("2026-04-01,餐饮,支出,18.5,午饭");
        RecordingSink sink = new RecordingSink();
        List<CsvRetryEngine.FailedRow> input = rows(
                new CsvRetryEngine.FailedRow(2, "2026-04-01,餐饮,支出,18.5,午饭"));

        CsvRetryEngine.RetryOutcome outcome = CsvRetryEngine.retryRows(input, parser, sink);

        Assert.assertEquals(1, outcome.successCount);
        Assert.assertTrue(outcome.failedErrors.isEmpty());
        Assert.assertTrue(outcome.remainingRows.isEmpty());
        Assert.assertEquals(1, sink.inserted.size());
    }

    @Test
    public void retryKeepsParseFailuresWithOriginalLineNumber() {
        StubParser parser = new StubParser();
        parser.whenFails("2026-04-01,餐饮,支出,abc,午饭", "字段格式不合法");
        parser.whenParses("2026-04-01,交通,支出,12.0,地铁");
        RecordingSink sink = new RecordingSink();
        List<CsvRetryEngine.FailedRow> input = rows(
                new CsvRetryEngine.FailedRow(2, "2026-04-01,餐饮,支出,abc,午饭"),
                new CsvRetryEngine.FailedRow(3, "2026-04-01,交通,支出,12.0,地铁"));

        CsvRetryEngine.RetryOutcome outcome = CsvRetryEngine.retryRows(input, parser, sink);

        Assert.assertEquals(1, outcome.successCount);
        Assert.assertEquals(1, outcome.failedErrors.size());
        Assert.assertEquals("原第2行重试失败: 字段格式不合法", outcome.failedErrors.get(0));
        Assert.assertEquals(1, outcome.remainingRows.size());
        Assert.assertEquals(2, outcome.remainingRows.get(0).lineNo);
        Assert.assertEquals(1, sink.inserted.size());
    }

    @Test
    public void retryInsertFailureDoesNotAbortBatch() {
        CsvExpenseParser.ParsedRow failingRow = sampleRow();
        CsvExpenseParser.ParsedRow goodRow = new CsvExpenseParser.ParsedRow(
                "交通", 12.0, CsvExpenseParser.TYPE_EXPENSE, new Date(), "地铁");
        MapParser parser = new MapParser();
        parser.when("bad-row", failingRow);
        parser.when("good-row", goodRow);
        RecordingSink sink = new RecordingSink();
        sink.failOn.add(failingRow);
        List<CsvRetryEngine.FailedRow> input = rows(
                new CsvRetryEngine.FailedRow(2, "bad-row"),
                new CsvRetryEngine.FailedRow(3, "good-row"));

        CsvRetryEngine.RetryOutcome outcome = CsvRetryEngine.retryRows(input, parser, sink);

        Assert.assertEquals(1, outcome.successCount);
        Assert.assertEquals(1, outcome.failedErrors.size());
        Assert.assertEquals("原第2行重试失败: 写入失败", outcome.failedErrors.get(0));
        Assert.assertEquals(1, outcome.remainingRows.size());
        Assert.assertEquals(2, outcome.remainingRows.get(0).lineNo);
        Assert.assertEquals(1, sink.inserted.size());
        Assert.assertEquals(goodRow, sink.inserted.get(0));
    }

    @Test
    public void retryEmptyList() {
        CsvRetryEngine.RetryOutcome outcome = CsvRetryEngine.retryRows(
                new ArrayList<CsvRetryEngine.FailedRow>(), new StubParser(), new RecordingSink());
        Assert.assertEquals(0, outcome.successCount);
        Assert.assertTrue(outcome.failedErrors.isEmpty());
        Assert.assertTrue(outcome.remainingRows.isEmpty());
    }

    @Test
    public void retrySingleRowSuccessRemovesRow() {
        StubParser parser = new StubParser();
        parser.whenParses("2026-04-01,餐饮,支出,18.5,午饭");
        RecordingSink sink = new RecordingSink();
        List<CsvRetryEngine.FailedRow> input = rows(
                new CsvRetryEngine.FailedRow(2, "2026-04-01,餐饮,支出,abc,午饭"),
                new CsvRetryEngine.FailedRow(3, "2026-04-01,交通,支出,12.0,地铁"));

        CsvRetryEngine.RetryOutcome outcome = CsvRetryEngine.retrySingleRow(
                input, 2, "2026-04-01,餐饮,支出,18.5,午饭", parser, sink);

        Assert.assertEquals(1, outcome.successCount);
        Assert.assertTrue(outcome.failedErrors.isEmpty());
        Assert.assertEquals(1, outcome.remainingRows.size());
        Assert.assertEquals(3, outcome.remainingRows.get(0).lineNo);
        Assert.assertEquals(1, sink.inserted.size());
    }

    @Test
    public void retrySingleRowParseFailureKeepsCorrectedLine() {
        StubParser parser = new StubParser();
        parser.whenFails("2026-04-01,餐饮,支出,xx,午饭", "字段格式不合法");
        RecordingSink sink = new RecordingSink();
        List<CsvRetryEngine.FailedRow> input = rows(
                new CsvRetryEngine.FailedRow(2, "2026-04-01,餐饮,支出,abc,午饭"));

        CsvRetryEngine.RetryOutcome outcome = CsvRetryEngine.retrySingleRow(
                input, 2, "2026-04-01,餐饮,支出,xx,午饭", parser, sink);

        Assert.assertEquals(0, outcome.successCount);
        Assert.assertEquals(1, outcome.failedErrors.size());
        Assert.assertEquals("原第2行重试失败: 字段格式不合法", outcome.failedErrors.get(0));
        Assert.assertEquals(1, outcome.remainingRows.size());
        Assert.assertEquals(2, outcome.remainingRows.get(0).lineNo);
        Assert.assertEquals("2026-04-01,餐饮,支出,xx,午饭", outcome.remainingRows.get(0).rawLine);
        Assert.assertTrue(sink.inserted.isEmpty());
    }

    @Test
    public void retrySingleRowInsertFailureKeepsCorrectedLine() {
        CsvExpenseParser.ParsedRow row = sampleRow();
        StubParserWithRow parser = new StubParserWithRow(row);
        RecordingSink sink = new RecordingSink();
        sink.failOn.add(row);
        List<CsvRetryEngine.FailedRow> input = rows(
                new CsvRetryEngine.FailedRow(2, "2026-04-01,餐饮,支出,abc,午饭"));

        CsvRetryEngine.RetryOutcome outcome = CsvRetryEngine.retrySingleRow(
                input, 2, "2026-04-01,餐饮,支出,18.5,午饭", parser, sink);

        Assert.assertEquals(0, outcome.successCount);
        Assert.assertEquals("原第2行重试失败: 写入失败", outcome.failedErrors.get(0));
        Assert.assertEquals(1, outcome.remainingRows.size());
        Assert.assertEquals("2026-04-01,餐饮,支出,18.5,午饭", outcome.remainingRows.get(0).rawLine);
    }

    @Test
    public void retrySingleRowUnknownLineNo() {
        StubParser parser = new StubParser();
        RecordingSink sink = new RecordingSink();
        List<CsvRetryEngine.FailedRow> input = rows(
                new CsvRetryEngine.FailedRow(2, "2026-04-01,餐饮,支出,abc,午饭"));

        CsvRetryEngine.RetryOutcome outcome = CsvRetryEngine.retrySingleRow(
                input, 9, "2026-04-01,餐饮,支出,18.5,午饭", parser, sink);

        Assert.assertEquals(0, outcome.successCount);
        Assert.assertEquals("第9行不在失败列表中", outcome.failedErrors.get(0));
        Assert.assertEquals(1, outcome.remainingRows.size());
        Assert.assertTrue(sink.inserted.isEmpty());
    }

    private static class StubParserWithRow implements CsvRetryEngine.RowParser {
        private final CsvExpenseParser.ParsedRow row;

        StubParserWithRow(CsvExpenseParser.ParsedRow row) {
            this.row = row;
        }

        @Override
        public CsvExpenseParser.ParseOutcome parse(String rawLine) {
            return CsvExpenseParser.ParseOutcome.success(row);
        }
    }

    private static class MapParser implements CsvRetryEngine.RowParser {
        private final Map<String, CsvExpenseParser.ParsedRow> rows = new HashMap<>();

        void when(String line, CsvExpenseParser.ParsedRow row) {
            rows.put(line, row);
        }

        @Override
        public CsvExpenseParser.ParseOutcome parse(String rawLine) {
            CsvExpenseParser.ParsedRow row = rows.get(rawLine);
            if (row == null) {
                return CsvExpenseParser.ParseOutcome.fail("字段格式不合法");
            }
            return CsvExpenseParser.ParseOutcome.success(row);
        }
    }
}
