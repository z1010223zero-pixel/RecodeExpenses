package com.example.recordexpenses

import android.os.Bundle
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.ComposeView
import androidx.lifecycle.ViewModelProvider
import com.example.recordexpenses.model.Category
import com.example.recordexpenses.ui.CategoryManagementViewModel
import com.example.recordexpenses.ui.category.CategoryDeleteDialog
import com.example.recordexpenses.ui.category.CategoryEditDialog
import com.example.recordexpenses.ui.category.CategoryManageScreen
import com.example.recordexpenses.ui.theme.RecordExpensesTheme
import java.util.Collections

/** 分类管理页（Compose 迁移版）：排序/编辑/删除/合并，Ivy 风格。 */
class CategoryManagementActivity : AppCompatActivity() {

    private var viewModel: CategoryManagementViewModel? = null

    private var currentType by mutableStateOf(ExpenseRepository.TYPE_EXPENSE)
    private var categories by mutableStateOf<List<Category>>(emptyList())
    private var editDialogOpen by mutableStateOf(false)
    private var editTarget by mutableStateOf<Category?>(null)
    private var deleteTarget by mutableStateOf<Category?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val container = (application as RecordExpensesApp).container
        viewModel = ViewModelProvider(this, container.viewModelFactory)
                .get(CategoryManagementViewModel::class.java)

        val composeView = ComposeView(this).apply {
            setContent {
                RecordExpensesTheme {
                    CategoryManageScreen(
                            currentType = currentType,
                            categories = categories,
                            onBack = { finish() },
                            onSwitchType = { type ->
                                if (currentType != type) {
                                    currentType = type
                                    loadCategories()
                                }
                            },
                            onAddClick = {
                                editTarget = null
                                editDialogOpen = true
                            },
                            onMoveUp = { moveCategory(it, -1) },
                            onMoveDown = { moveCategory(it, 1) },
                            onEdit = { category ->
                                editTarget = category
                                editDialogOpen = true
                            },
                            onDelete = ::onDelete
                    )
                    if (editDialogOpen) {
                        CategoryEditDialog(
                                category = editTarget,
                                currentType = currentType,
                                onDismiss = { editDialogOpen = false },
                                onConfirm = { name, iconResId ->
                                    editDialogOpen = false
                                    saveCategory(editTarget, name, iconResId)
                                }
                        )
                    }
                    deleteTarget?.let { target ->
                        CategoryDeleteDialog(
                                source = target,
                                targets = categories.filter { it.id != target.id },
                                onDismiss = { deleteTarget = null },
                                onConfirm = { destination ->
                                    deleteTarget = null
                                    mergeAndDelete(target, destination)
                                }
                        )
                    }
                }
            }
        }
        setContentView(composeView)
        loadCategories()
    }

    private fun loadCategories() {
        viewModel?.loadCategories(currentType, { loaded ->
            categories = loaded
        }, { Toast.makeText(this, "分类加载失败，请重试", Toast.LENGTH_SHORT).show() })
    }

    private fun onDelete(category: Category) {
        if (categories.size <= 1) {
            Toast.makeText(this, R.string.category_keep_one, Toast.LENGTH_SHORT).show()
            return
        }
        deleteTarget = category
    }

    private fun moveCategory(category: Category, delta: Int) {
        val currentIndex = categories.indexOf(category)
        val targetIndex = currentIndex + delta
        if (currentIndex < 0 || targetIndex < 0 || targetIndex >= categories.size) {
            return
        }
        categories = categories.toMutableList().apply { Collections.swap(this, currentIndex, targetIndex) }
        persistCurrentOrder()
    }

    private fun persistCurrentOrder() {
        viewModel?.reorderCategories(currentType, categories.map { it.id }, this::loadCategories,
                { error -> Toast.makeText(this, error.message ?: "", Toast.LENGTH_SHORT).show() })
    }

    private fun saveCategory(category: Category?, name: String, iconResId: Int) {
        viewModel?.saveCategory(currentType, category, name, iconResId, {
            Toast.makeText(this, R.string.save_success, Toast.LENGTH_SHORT).show()
            loadCategories()
        }, { error -> Toast.makeText(this, error.message ?: "", Toast.LENGTH_SHORT).show() })
    }

    private fun mergeAndDelete(source: Category, destination: Category) {
        viewModel?.mergeAndDeleteCategory(currentType, source.name, destination.name, {
            Toast.makeText(this, R.string.category_delete_success, Toast.LENGTH_SHORT).show()
            loadCategories()
        }, { error -> Toast.makeText(this, error.message ?: "", Toast.LENGTH_SHORT).show() })
    }
}
