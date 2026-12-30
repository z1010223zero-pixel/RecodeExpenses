package com.example.recordexpenses

import com.example.recordexpenses.domain.MoneyMath
import com.example.recordexpenses.domain.MoneyMath.fromCents
import com.example.recordexpenses.model.Expense
import com.example.recordexpenses.model.Category
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale

/** Keep money in cents until constructing a presentation model. */
internal object StatsRepository {
    @JvmStatic fun totalCents(rows: List<Expense>): Long =
        rows.fold(0L) { total, row -> Math.addExact(total, row.amountCents) }

    @JvmStatic fun rankings(rows: List<Expense>, total: Long, categories: List<Category>):
        List<ExpenseRepository.RankingItemModel> {
        val icons = categories.associate { it.name to it.iconResId }
        return rows.groupBy { it.category?.takeIf(String::isNotBlank) ?: "未分类" }
            .map { (name, records) ->
                val cents = totalCents(records)
                ExpenseRepository.RankingItemModel(name, fromCents(cents),
                    if (total > 0) cents * 100.0 / total else 0.0,
                    icons[name] ?: CategoryCatalog.getIconForName(name), records)
            }.sortedWith(compareByDescending<ExpenseRepository.RankingItemModel> { it.amount }
                .thenBy { it.category })
    }

    private class AnnualTotals(var income: Long = 0, var expense: Long = 0)

    @JvmStatic fun yearRows(rows: List<Expense>): List<ExpenseRepository.BillRow> {
        val years = sortedMapOf<Int, AnnualTotals>(reverseOrder())
        val calendar = Calendar.getInstance(Locale.US)
        for (row in rows) {
            calendar.time = row.date ?: continue
            if (row.type != ExpenseRepository.TYPE_INCOME && row.type != ExpenseRepository.TYPE_EXPENSE) continue
            val year = years.getOrPut(calendar[Calendar.YEAR]) { AnnualTotals() }
            if (row.type == ExpenseRepository.TYPE_INCOME) {
                year.income = Math.addExact(year.income, row.amountCents)
            } else {
                year.expense = Math.addExact(year.expense, row.amountCents)
            }
        }
        return years.map { (year, sum) ->
            ExpenseRepository.BillRow(year, -1, fromCents(sum.income), fromCents(sum.expense))
        }
    }

    fun billSummary(rows: List<ExpenseRepository.BillRow>): ExpenseRepository.BillSummary {
        var income = 0L
        var expense = 0L
        for (row in rows) {
            income = Math.addExact(income, MoneyMath.toCents(row.income))
            expense = Math.addExact(expense, MoneyMath.toCents(row.expense))
        }
        return ExpenseRepository.BillSummary(fromCents(income), fromCents(expense))
    }

    private fun grouped(rows: List<Expense>, format: SimpleDateFormat): Map<String, Long> {
        val sums = mutableMapOf<String, Long>()
        for (row in rows) {
            val key = format.format(row.date ?: continue)
            sums[key] = Math.addExact(sums[key] ?: 0L, row.amountCents)
        }
        return sums
    }

    @JvmStatic fun trendPoints(rows: List<Expense>, period: Int, range: ExpenseRepository.DateRange):
        List<ExpenseRepository.ChartPoint> {
        val yearly = period == ExpenseRepository.PERIOD_YEAR
        val cursor = Calendar.getInstance(Locale.US).apply { time = range.start }
        val key = SimpleDateFormat(if (yearly) "yyyy-MM" else "yyyy-MM-dd", Locale.US)
        val label = SimpleDateFormat(if (yearly) "MM月" else "dd", Locale.getDefault())
        val totals = grouped(rows, key)
        val count = when (period) {
            ExpenseRepository.PERIOD_YEAR -> 12
            ExpenseRepository.PERIOD_WEEK -> 7
            else -> cursor.getActualMaximum(Calendar.DAY_OF_MONTH)
        }
        return List(count) {
            val date = cursor.time
            cursor.add(if (yearly) Calendar.MONTH else Calendar.DAY_OF_MONTH, 1)
            ExpenseRepository.ChartPoint(label.format(date), fromCents(totals[key.format(date)] ?: 0L))
        }
    }

    @JvmStatic fun topDays(rows: List<Expense>): List<ExpenseRepository.DaySpend> =
        grouped(rows, SimpleDateFormat("yyyy-MM-dd", Locale.US)).entries
            .sortedWith(compareByDescending<Map.Entry<String, Long>> { it.value }.thenBy { it.key })
            .take(5)
            .map { ExpenseRepository.DaySpend(it.key.substring(5), fromCents(it.value)) }
}
