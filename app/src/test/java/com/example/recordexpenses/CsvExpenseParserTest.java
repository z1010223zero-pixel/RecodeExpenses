package com.example.recordexpenses;

import org.junit.Assert;
import org.junit.Test;

import java.util.Calendar;
import java.util.Date;

public class CsvExpenseParserTest {

    @Test
    public void parseValidFiveColumnRow() {
        CsvExpenseParser.ParseOutcome outcome =
                CsvExpenseParser.parse("2026-04-01,餐饮,支出,18.5,午饭");
        Assert.assertTrue(outcome.success);
        Assert.assertEquals("餐饮", outcome.row.category);
        Assert.assertEquals(18.5, outcome.row.amount, 0.001);
        Assert.assertEquals(CsvExpenseParser.TYPE_EXPENSE, outcome.row.type);
        Assert.assertEquals("午饭", outcome.row.note);
        Calendar calendar = Calendar.getInstance();
        calendar.setTime(outcome.row.date);
        Assert.assertEquals(2026, calendar.get(Calendar.YEAR));
        Assert.assertEquals(Calendar.APRIL, calendar.get(Calendar.MONTH));
        Assert.assertEquals(1, calendar.get(Calendar.DAY_OF_MONTH));
    }

    @Test
    public void parseSevenColumnNativeRowWithLedgerAndTags() {
        CsvExpenseParser.ParseOutcome outcome =
                CsvExpenseParser.parse("2026-04-01 12:00:00,餐饮,支出,32.0,工作餐,旅行账本,\"报销,午餐\"");
        Assert.assertTrue(outcome.success);
        Assert.assertEquals("餐饮", outcome.row.category);
        Assert.assertEquals(CsvExpenseParser.TYPE_EXPENSE, outcome.row.type);
        Assert.assertEquals(32.0, outcome.row.amount, 0.001);
        Assert.assertEquals("工作餐", outcome.row.note);
        Assert.assertEquals("旅行账本", outcome.row.ledgerName);
        Assert.assertEquals("报销,午餐", outcome.row.tags);
    }

    @Test
    public void parseSixColumnThirdPartyRow() {
        CsvExpenseParser.ParseOutcome outcome =
                CsvExpenseParser.parse("2026-04-01,支出,餐饮,支付宝,12.5,地铁");
        Assert.assertTrue(outcome.success);
        Assert.assertEquals("餐饮", outcome.row.category);
        Assert.assertEquals(CsvExpenseParser.TYPE_EXPENSE, outcome.row.type);
        Assert.assertEquals(12.5, outcome.row.amount, 0.001);
        Assert.assertEquals("地铁", outcome.row.note);
    }

    @Test
    public void parseQuotedCommaInNote() {
        CsvExpenseParser.ParseOutcome outcome =
                CsvExpenseParser.parse("2026-04-01,餐饮,支出,18.5,\"午饭,加鸡腿\"");
        Assert.assertTrue(outcome.success);
        Assert.assertEquals("午饭,加鸡腿", outcome.row.note);
    }

    @Test
    public void parseEscapedQuotesInNote() {
        String[] values = CsvExpenseParser.splitCsv("2026-04-01,餐饮,支出,18.5,\"他说\"\"好吃\"\"\"");
        Assert.assertEquals(5, values.length);
        Assert.assertEquals("他说\"好吃\"", values[4]);
    }

    @Test
    public void parseChineseDateFormats() {
        CsvExpenseParser.ParseOutcome dateOnly =
                CsvExpenseParser.parse("2026年4月1日,餐饮,支出,18.5,午饭");
        Assert.assertTrue(dateOnly.success);
        CsvExpenseParser.ParseOutcome dateTime =
                CsvExpenseParser.parse("2026年4月1日 12:30:00,餐饮,支出,18.5,午饭");
        Assert.assertTrue(dateTime.success);
        Calendar calendar = Calendar.getInstance();
        calendar.setTime(dateTime.row.date);
        Assert.assertEquals(12, calendar.get(Calendar.HOUR_OF_DAY));
        Assert.assertEquals(30, calendar.get(Calendar.MINUTE));
    }

    @Test
    public void parseDateTimeFormat() {
        CsvExpenseParser.ParseOutcome outcome =
                CsvExpenseParser.parse("2026-04-01 08:00:00,工资,收入,2500.0,发薪");
        Assert.assertTrue(outcome.success);
        Assert.assertEquals(CsvExpenseParser.TYPE_INCOME, outcome.row.type);
        Assert.assertEquals(2500.0, outcome.row.amount, 0.001);
    }

    @Test
    public void parseEmptyDateDefaultsToNow() {
        CsvExpenseParser.ParseOutcome outcome =
                CsvExpenseParser.parse(",餐饮,支出,18.5,午饭");
        Assert.assertTrue(outcome.success);
        long skewMs = Math.abs(System.currentTimeMillis() - outcome.row.date.getTime());
        Assert.assertTrue("空日期应回退为当前时间，实际偏移 " + skewMs + "ms", skewMs < 60_000);
    }

    @Test
    public void parseInvalidDateFailsWithFormatError() {
        CsvExpenseParser.ParseOutcome outcome =
                CsvExpenseParser.parse("2026-13-40,餐饮,支出,18.5,午饭");
        Assert.assertFalse(outcome.success);
        Assert.assertEquals("字段格式不合法", outcome.errorMessage);
    }

    @Test
    public void parseTooFewFieldsFails() {
        CsvExpenseParser.ParseOutcome outcome =
                CsvExpenseParser.parse("2026-04-01,餐饮,支出");
        Assert.assertFalse(outcome.success);
        Assert.assertEquals("字段数量不足", outcome.errorMessage);
    }

    @Test
    public void parseUnsupportedTypeFails() {
        CsvExpenseParser.ParseOutcome outcome =
                CsvExpenseParser.parse("2026-04-01,餐饮,余额,18.5,午饭");
        Assert.assertFalse(outcome.success);
        Assert.assertEquals("类型仅支持“收入/支出/转账”", outcome.errorMessage);
    }

    @Test
    public void parseTypeKeywordFallback() {
        CsvExpenseParser.ParseOutcome expense =
                CsvExpenseParser.parse("2026-04-01,餐饮,支,18.5,午饭");
        Assert.assertTrue(expense.success);
        Assert.assertEquals(CsvExpenseParser.TYPE_EXPENSE, expense.row.type);
        CsvExpenseParser.ParseOutcome income =
                CsvExpenseParser.parse("2026-04-01,工资,收,2500.0,发薪");
        Assert.assertTrue(income.success);
        Assert.assertEquals(CsvExpenseParser.TYPE_INCOME, income.row.type);
    }

    @Test
    public void parseInvalidAmountFailsWithFormatError() {
        CsvExpenseParser.ParseOutcome outcome =
                CsvExpenseParser.parse("2026-04-01,餐饮,支出,abc,午饭");
        Assert.assertFalse(outcome.success);
        Assert.assertEquals("字段格式不合法", outcome.errorMessage);
    }

    @Test
    public void parseNonPositiveAmountFails() {
        CsvExpenseParser.ParseOutcome zero =
                CsvExpenseParser.parse("2026-04-01,餐饮,支出,0,午饭");
        Assert.assertFalse(zero.success);
        Assert.assertEquals("分类为空或金额不合法", zero.errorMessage);
        CsvExpenseParser.ParseOutcome negative =
                CsvExpenseParser.parse("2026-04-01,餐饮,支出,-5,午饭");
        Assert.assertFalse(negative.success);
        Assert.assertEquals("分类为空或金额不合法", negative.errorMessage);
    }

    @Test
    public void parseEmptyCategoryFails() {
        CsvExpenseParser.ParseOutcome outcome =
                CsvExpenseParser.parse("2026-04-01,,支出,18.5,午饭");
        Assert.assertFalse(outcome.success);
        Assert.assertEquals("分类为空或金额不合法", outcome.errorMessage);
    }

    @Test
    public void parseNonFiniteAmountFails() {
        CsvExpenseParser.ParseOutcome nan =
                CsvExpenseParser.parse("2026-04-01,餐饮,支出,NaN,午饭");
        Assert.assertFalse(nan.success);
        CsvExpenseParser.ParseOutcome infinity =
                CsvExpenseParser.parse("2026-04-01,餐饮,支出,Infinity,午饭");
        Assert.assertFalse(infinity.success);
    }

    @Test
    public void splitCsvRecordsKeepsQuotedNewlineIntact() {
        java.util.List<String> records = CsvExpenseParser.splitCsvRecords(
                "日期,分类,类型,金额,备注\n"
                        + "2026-04-01,餐饮,支出,18.5,\"两行\n备注\"\n"
                        + "2026-04-02,工资,收入,2500.0,发薪\r\n");
        Assert.assertEquals(3, records.size());
        Assert.assertEquals("2026-04-01,餐饮,支出,18.5,\"两行\n备注\"", records.get(1));
        CsvExpenseParser.ParseOutcome outcome = CsvExpenseParser.parse(records.get(1));
        Assert.assertTrue(outcome.success);
        Assert.assertEquals("两行\n备注", outcome.row.note);
    }

    @Test
    public void parseTransferRowWithEncodedTarget() {
        CsvExpenseParser.ParseOutcome outcome =
                CsvExpenseParser.parse("2026-04-01,转账,转账,500.0,转入:家庭 积蓄搬家");
        Assert.assertTrue(outcome.success);
        Assert.assertEquals(CsvExpenseParser.TYPE_TRANSFER, outcome.row.type);
        Assert.assertEquals("转入:家庭 积蓄搬家", outcome.row.note);
    }

    @Test
    public void parseTransferKeywordFallback() {
        CsvExpenseParser.ParseOutcome outcome =
                CsvExpenseParser.parse("2026-04-01,转账,转出,100.0,转入:家庭");
        Assert.assertTrue(outcome.success);
        Assert.assertEquals(CsvExpenseParser.TYPE_TRANSFER, outcome.row.type);
    }

    @Test
    public void parseTrimsCellsAndBom() {
        CsvExpenseParser.ParseOutcome outcome =
                CsvExpenseParser.parse("\uFEFF2026-04-01 , 餐饮 , 支出 , 18.5 , 午饭 ");
        Assert.assertTrue(outcome.success);
        Assert.assertEquals("餐饮", outcome.row.category);
        Assert.assertEquals("午饭", outcome.row.note);
    }

    @Test
    public void analyzeLinesSummarizesValidAndFailedRows() {
        CsvExpenseParser.ImportStats stats = CsvExpenseParser.analyzeLines(java.util.Arrays.asList(
                "2026-04-01,餐饮,支出,18.5,午饭",
                "2026-04-05,工资,收入,2500.0,发薪",
                "bad-line",
                "2026-04-10,购物,支出,99.0,"
        ));
        Assert.assertEquals(4, stats.totalLines);
        Assert.assertEquals(3, stats.validCount);
        Assert.assertEquals(1, stats.failedCount);
        Assert.assertEquals("2026-04-01", formatDate(stats.minDate));
        Assert.assertEquals("2026-04-10", formatDate(stats.maxDate));
    }

    @Test
    public void analyzeLinesHandlesEmptyInput() {
        CsvExpenseParser.ImportStats stats = CsvExpenseParser.analyzeLines(java.util.Collections.emptyList());
        Assert.assertEquals(0, stats.totalLines);
        Assert.assertEquals(0, stats.validCount);
        Assert.assertNull(stats.minDate);
        Assert.assertNull(stats.maxDate);
    }

    private String formatDate(java.util.Date date) {
        return new java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.US).format(date);
    }

    @Test
    public void splitCsvRecordsHandlesCrlfAndNoTrailingNewline() {
        java.util.List<String> records = CsvExpenseParser.splitCsvRecords(
                "a,b\r\n1,2\r\n3,4");
        Assert.assertEquals(3, records.size());
        Assert.assertEquals("3,4", records.get(2));
    }

    @Test
    public void splitCsvRecordsKeepsEmptyMiddleLines() {
        java.util.List<String> records = CsvExpenseParser.splitCsvRecords("a,b\n\nc,d");
        Assert.assertEquals(3, records.size());
        Assert.assertEquals("", records.get(1));
    }

    @Test
    public void splitCsvRecordsUnterminatedQuoteTakesRestAsOneRecord() {
        java.util.List<String> records = CsvExpenseParser.splitCsvRecords("a,\"未闭合\n还有内容");
        Assert.assertEquals(1, records.size());
    }

    @Test
    public void splitCsvRecordsEmptyContentGivesEmptyList() {
        Assert.assertTrue(CsvExpenseParser.splitCsvRecords("").isEmpty());
        Assert.assertEquals(1, CsvExpenseParser.splitCsvRecords("\n").size());
    }
}
