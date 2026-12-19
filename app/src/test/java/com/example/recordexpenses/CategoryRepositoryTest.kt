package com.example.recordexpenses

import com.example.recordexpenses.dao.CategoryDao
import com.example.recordexpenses.dao.ExpenseDao
import com.example.recordexpenses.model.Category
import java.lang.reflect.Proxy
import org.junit.Assert.*
import org.junit.Test

class CategoryRepositoryTest {
    private val rows = mutableListOf<Category>()
    private val moves = mutableListOf<List<Any?>>()
    private val categories = object : CategoryDao {
        override fun countCategories() = rows.size
        override fun getAllCategories() = rows.toList()
        override fun getCategoriesByType(type: Int) = rows.filter { it.type == type }.sortedBy { it.sortOrder }
        override fun getCategoryByNameAndType(name: String, type: Int) =
            rows.find { it.name == name && it.type == type }
        override fun countByTypeAndNameExcludeId(type: Int, name: String, excludeId: Long) =
            rows.count { it.type == type && it.name == name && it.id != excludeId }
        override fun insertCategory(category: Category) {
            category.id = (rows.maxOfOrNull { it.id } ?: 0L) + 1
            rows.add(category)
        }
        override fun updateCategory(category: Category) {
            rows[rows.indexOfFirst { it.id == category.id }] = category
        }
        override fun deleteCategoryById(id: Long) { rows.removeAll { it.id == id } }
    }
    private val expenses = Proxy.newProxyInstance(ExpenseDao::class.java.classLoader,
        arrayOf(ExpenseDao::class.java)) { _, method, args ->
        check(method.name in setOf("updateCategoryName", "replaceCategoryName"))
        moves.add(args.toList())
        null
    } as ExpenseDao
    private val repo = CategoryRepository({ it.run() }, categories, expenses)

    init {
        categories.insertCategory(Category("food", 0, 1, 0))
        categories.insertCategory(Category("other", 0, 2, 1))
        categories.insertCategory(Category("pay", 1, 3, 0))
    }

    @Test fun rejectsDuplicateAndWrongTypeBeforeWriting() {
        for (ids in listOf(listOf(2L, 2L), listOf(2L, 3L), listOf(1L))) {
            assertThrows(IllegalArgumentException::class.java) { repo.reorderCategories(0, ids) }
            assertEquals(listOf(0, 1, 0), rows.map { it.sortOrder })
        }
        repo.reorderCategories(0, listOf(2, 1))
        assertEquals(listOf("other", "food"), repo.getCategoriesByType(0).map { it.name })
    }

    @Test fun renameAndMergeUpdateExpensesAndPreserveOtherType() {
        assertThrows(IllegalArgumentException::class.java) { repo.addCategory(0, " food ", 4) }
        repo.addCategory(0, "travel", 4)
        repo.renameCategory(0, "food", " meals ", 5)
        repo.mergeAndDeleteCategory(0, "other", "meals")
        assertEquals(listOf(listOf(0, "food", "meals"), listOf(0, "other", "meals")), moves)
        assertEquals(listOf(0, 1), repo.getCategoriesByType(0).map { it.sortOrder })
        assertEquals("pay", repo.getCategoriesByType(1).single().name)
    }
}
