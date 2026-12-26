package com.example.recordexpenses.domain

import com.example.recordexpenses.model.Category

/**
 * 记账分类的一级/二级层级映射与搜索过滤（纯 JVM 逻辑，不改变 Room 已有平铺 category 字符串）。
 * 任何用户自定义分类自动归入对应收支类型的「其他」分组。
 */
data class CategorySection(
    val groupName: String,
    val items: List<Category>
)

object CategoryHierarchy {
    const val GROUP_ALL = "全部"

    private val expenseGroups: List<Pair<String, List<String>>> = listOf(
        "餐饮美食" to listOf("餐饮", "蔬菜", "水果", "零食", "烟酒"),
        "购物消费" to listOf("购物", "日用", "服饰", "美容", "数码"),
        "交通出行" to listOf("交通", "汽车", "旅行"),
        "居住生活" to listOf("住房", "居家", "通讯", "维修"),
        "家庭人情" to listOf("孩子", "长辈", "宠物", "社交", "礼金", "礼物"),
        "文娱学习" to listOf("娱乐", "运动", "书籍", "学习", "办公"),
        "医疗其他" to listOf("医疗", "其他")
    )

    private val incomeGroups: List<Pair<String, List<String>>> = listOf(
        "工作所得" to listOf("工资", "奖金", "兼职"),
        "理财回款" to listOf("理财", "报销", "退款"),
        "人情其他" to listOf("礼金", "其他")
    )

    private val expenseNameToGroup: Map<String, String> = buildMap {
        for ((group, names) in expenseGroups) {
            for (name in names) put(name, group)
        }
    }

    private val incomeNameToGroup: Map<String, String> = buildMap {
        for ((group, names) in incomeGroups) {
            for (name in names) put(name, group)
        }
    }

    fun groupNames(type: Int): List<String> =
        (if (type == 1) incomeGroups else expenseGroups).map { it.first }

    fun groupOf(categoryName: String?, type: Int): String {
        val clean = categoryName?.trim().orEmpty()
        return if (type == 1) {
            incomeNameToGroup[clean] ?: "人情其他"
        } else {
            expenseNameToGroup[clean] ?: "医疗其他"
        }
    }

    fun organize(
        categories: List<Category>,
        type: Int,
        query: String = "",
        selectedGroup: String? = null
    ): List<CategorySection> {
        val keyword = query.trim()
        val activeGroup = selectedGroup?.takeIf { it.isNotBlank() && it != GROUP_ALL }
        val grouped = linkedMapOf<String, MutableList<Category>>()
        for (group in groupNames(type)) {
            grouped[group] = mutableListOf()
        }
        for (category in categories) {
            val group = groupOf(category.name, type)
            if (activeGroup != null && group != activeGroup) continue
            if (keyword.isNotEmpty()) {
                val nameHit = category.name.orEmpty().contains(keyword, ignoreCase = true)
                val groupHit = group.contains(keyword, ignoreCase = true)
                if (!nameHit && !groupHit) continue
            }
            grouped.getOrPut(group) { mutableListOf() }.add(category)
        }
        return grouped.entries
            .filter { it.value.isNotEmpty() }
            .map { CategorySection(it.key, it.value) }
    }
}
