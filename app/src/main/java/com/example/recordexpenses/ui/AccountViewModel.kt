package com.example.recordexpenses.ui

import android.content.Context
import android.net.Uri
import androidx.lifecycle.ViewModel
import com.example.recordexpenses.ProfileStore
import org.json.JSONObject
import java.util.function.Consumer

class AccountViewModel(
    private val appContext: Context,
    private val profileStore: ProfileStore
) : ViewModel() {

    /** 个人资料导出为 JSON（账号 ID + 资料），内容小、组装在主线程、写文件走 IO。 */
    fun exportProfile(uri: Uri, onDone: Runnable, onError: Consumer<Throwable>) {
        val profile = profileStore.profile
        val json = JSONObject()
            .put("accountId", profile.accountId)
            .put("nickname", profile.nickname)
            .put("gender", profile.gender)
            .put("phone", profile.phone)
            .put("wechat", profile.wechat)
        launchIo(onError, {
            appContext.contentResolver.openOutputStream(uri)?.use { outputStream ->
                outputStream.write(json.toString(2).toByteArray(Charsets.UTF_8))
                outputStream.flush()
            } ?: throw IllegalStateException("Output stream unavailable")
        }) { onDone.run() }
    }

    /** 退出登录 = 重置个人资料字段；账单与账本数据不受影响。 */
    fun logout(onDone: Runnable, onError: Consumer<Throwable>) {
        launchIo(onError, { profileStore.resetProfile() }) { onDone.run() }
    }
}
