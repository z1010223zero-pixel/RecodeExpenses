package com.example.recordexpenses

import com.example.recordexpenses.dao.CategoryDao
import com.example.recordexpenses.dao.ExpenseDao
import com.example.recordexpenses.model.Category

class CategoryRepository internal constructor(
    private val transactions: TransactionRunner,
    private val dao: CategoryDao,
    private val expenses: ExpenseDao
) {
    private fun seed() {
        if (dao.countCategories() > 0) return
        transactions.runInTransaction {
            if (dao.countCategories() == 0) {
                for (type in listOf(ExpenseRepository.TYPE_EXPENSE, ExpenseRepository.TYPE_INCOME)) {
                    CategoryCatalog.getCategoriesForType(type).forEach {
                        dao.insertCategory(Category(it.name, it.type, it.iconResId, it.sortOrder))
                    }
                }
            }
        }
    }

    fun getCategoriesByType(type: Int): List<Category> {
        seed()
        return dao.getCategoriesByType(type)
    }

    private fun uniqueName(type: Int, name: String, exclude: Long): String {
        val clean = name.trim()
        require(clean.isNotEmpty()) { "分类名称不能为空" }
        require(dao.countByTypeAndNameExcludeId(type, clean, exclude) == 0) { "同类型下分类名称不能重复" }
        return clean
    }

    fun addCategory(type: Int, name: String, icon: Int) {
        seed()
        transactions.runInTransaction {
            val clean = uniqueName(type, name, 0)
            val last = dao.getCategoriesByType(type).lastOrNull()?.sortOrder ?: -1
            dao.insertCategory(Category(clean, type, icon, last + 1))
        }
    }

    fun renameCategory(type: Int, oldName: String, newName: String, icon: Int) {
        seed()
        transactions.runInTransaction {
            val row = requireNotNull(dao.getCategoryByNameAndType(oldName, type)) { "分类不存在" }
            val clean = uniqueName(type, newName, row.id)
            row.name = clean
            row.iconResId = icon
            dao.updateCategory(row)
            if (oldName != clean) expenses.updateCategoryName(type, oldName, clean)
        }
    }

    fun mergeAndDeleteCategory(type: Int, source: String, target: String) {
        require(source != target) { "请选择有效的迁移分类" }
        seed()
        transactions.runInTransaction {
            require(dao.getCategoriesByType(type).size > 1) { "至少保留一个分类" }
            val row = requireNotNull(dao.getCategoryByNameAndType(source, type)) { "分类不存在" }
            requireNotNull(dao.getCategoryByNameAndType(target, type)) { "分类不存在" }
            expenses.replaceCategoryName(type, source, target)
            dao.deleteCategoryById(row.id)
            applyOrder(dao.getCategoriesByType(type))
        }
    }

    fun reorderCategories(type: Int, orderedIds: List<Long>) {
        seed()
        transactions.runInTransaction {
            val byId = dao.getCategoriesByType(type).associateBy { it.id }
            require(orderedIds.size == byId.size && orderedIds.toSet() == byId.keys) { "排序数据不完整或重复" }
            applyOrder(orderedIds.map(byId::getValue))
        }
    }

    private fun applyOrder(rows: List<Category>) {
        rows.forEachIndexed { index, row ->
            if (row.sortOrder != index) {
                row.sortOrder = index
                dao.updateCategory(row)
            }
        }
    }
}
