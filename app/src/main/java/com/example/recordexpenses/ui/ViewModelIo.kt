package com.example.recordexpenses.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.function.Consumer

/**
 * 主流程 ViewModel 的统一 IO 收口：IO 段异常转发给 onError，取消异常原样上抛。
 * viewModelScope 中的未捕获异常会导致应用崩溃，因此所有
 * launch + withContext(Dispatchers.IO) 的组合都必须经由这里执行。
 */
internal fun <T> ViewModel.launchIo(
    onError: Consumer<Throwable>,
    block: suspend () -> T,
    onResult: (T) -> Unit
) {
    viewModelScope.launch {
        try {
            val result = withContext(Dispatchers.IO) { block() }
            onResult(result)
        } catch (cancellation: CancellationException) {
            throw cancellation
        } catch (error: Throwable) {
            onError.accept(error)
        }
    }
}
