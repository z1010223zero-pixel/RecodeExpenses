package com.example.recordexpenses.domain

import com.example.recordexpenses.model.Category
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class CategoryHierarchyTest {
    private val sampleExpenseCategories = listOf(
        Category("餐饮", 0, 0, 0),
        Category("水果", 0, 0, 1),
        Category("零食", 0, 0, 2),
        Category("交通", 0, 0, 3),
        Category("服饰", 0, 0, 4),
        Category("自定义咖啡", 0, 0, 5)
    )

    @Test
    fun organizeGroupsExpenseCategoriesIntoFirstLevelSections() {
        val sections = CategoryHierarchy.organize(sampleExpenseCategories, type = 0)
        assertEquals(listOf("餐饮美食", "购物消费", "交通出行", "医疗其他"), sections.map { it.groupName })
        assertEquals(listOf("餐饮", "水果", "零食"), sections[0].items.map { it.name })
        assertEquals(listOf("自定义咖啡"), sections[3].items.map { it.name })
    }

    @Test
    fun organizeFiltersByCategoryNameOrParentGroupName() {
        val byItem = CategoryHierarchy.organize(sampleExpenseCategories, type = 0, query = "果")
        assertEquals(1, byItem.size)
        assertEquals(listOf("水果"), byItem[0].items.map { it.name })

        val byGroup = CategoryHierarchy.organize(sampleExpenseCategories, type = 0, query = "美食")
        assertEquals(1, byGroup.size)
        assertEquals(listOf("餐饮", "水果", "零食"), byGroup[0].items.map { it.name })
    }

    @Test
    fun organizeRespectsSelectedFirstLevelGroup() {
        val sections = CategoryHierarchy.organize(
            sampleExpenseCategories,
            type = 0,
            selectedGroup = "交通出行"
        )
        assertEquals(1, sections.size)
        assertEquals("交通出行", sections[0].groupName)
        assertEquals(listOf("交通"), sections[0].items.map { it.name })

        val empty = CategoryHierarchy.organize(sampleExpenseCategories, type = 0, query = "不存在")
        assertTrue(empty.isEmpty())
    }
}
