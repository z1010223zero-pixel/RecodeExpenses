package com.example.recordexpenses.ui

import androidx.lifecycle.ViewModel
import com.example.recordexpenses.CategoryRepository
import com.example.recordexpenses.model.Category
import java.util.function.Consumer

class CategoryManagementViewModel(private val repository: CategoryRepository) : ViewModel() {

    fun loadCategories(
        type: Int,
        onResult: Consumer<List<Category>>,
        onError: Consumer<Throwable>
    ) {
        launchIo(onError, { repository.getCategoriesByType(type) }) { onResult.accept(it) }
    }

    fun reorderCategories(
        type: Int,
        orderedIds: List<Long>,
        onDone: Runnable,
        onError: Consumer<Throwable>
    ) {
        launchIo(onError, { repository.reorderCategories(type, orderedIds) }) { onDone.run() }
    }

    fun saveCategory(
        type: Int,
        category: Category?,
        name: String,
        iconResId: Int,
        onDone: Runnable,
        onError: Consumer<Throwable>
    ) {
        launchIo(onError, {
            if (category == null) {
                repository.addCategory(type, name, iconResId)
            } else {
                repository.renameCategory(type, category.getName(), name, iconResId)
            }
        }) { onDone.run() }
    }

    fun mergeAndDeleteCategory(
        type: Int,
        sourceName: String,
        targetName: String,
        onDone: Runnable,
        onError: Consumer<Throwable>
    ) {
        launchIo(onError, {
            repository.mergeAndDeleteCategory(type, sourceName, targetName)
        }) { onDone.run() }
    }
}
