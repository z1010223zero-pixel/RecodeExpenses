package com.example.recordexpenses.ui.common

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.recordexpenses.domain.AppUpdatePolicy
import java.io.File

/** 应用内更新弹窗状态机（供主界面启动自动检查与设置页手动检查复用）。 */
sealed class AppUpdateDialogState {
    object Hidden : AppUpdateDialogState()
    data class Available(
        val release: AppUpdatePolicy.ReleaseInfo,
        val isManual: Boolean
    ) : AppUpdateDialogState()

    data class Downloading(
        val release: AppUpdatePolicy.ReleaseInfo,
        val downloadedBytes: Long,
        val totalBytes: Long
    ) : AppUpdateDialogState()

    data class ReadyToInstall(
        val release: AppUpdatePolicy.ReleaseInfo,
        val apkFile: File,
        val verifiedSha256: Boolean,
        val needsInstallPermission: Boolean
    ) : AppUpdateDialogState()

    data class Error(
        val release: AppUpdatePolicy.ReleaseInfo,
        val message: String
    ) : AppUpdateDialogState()
}

@Composable
fun AppUpdateDialog(
    state: AppUpdateDialogState,
    currentVersionName: String,
    onDismiss: () -> Unit,
    onIgnoreVersion: (String) -> Unit,
    onStartDownload: (AppUpdatePolicy.ReleaseInfo) -> Unit,
    onCancelDownload: () -> Unit,
    onRequestInstallPermission: () -> Unit,
    onInstallApk: (File) -> Unit
) {
    when (state) {
        AppUpdateDialogState.Hidden -> return

        is AppUpdateDialogState.Available -> {
            val release = state.release
            val notes = release.releaseNotes.ifBlank {
                "包含功能优化与问题修复。覆盖安装将完整保留原有账单、资产与设置。"
            }
            AlertDialog(
                onDismissRequest = onDismiss,
                shape = RoundedCornerShape(24.dp),
                containerColor = MaterialTheme.colorScheme.surface,
                title = {
                    Text(
                        text = "发现新版本 V${release.versionName}",
                        fontWeight = FontWeight.Bold
                    )
                },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            text = "当前版本 V$currentVersionName · 安装包 ${AppUpdatePolicy.formatFileSize(release.apkSizeBytes)}",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(max = 220.dp)
                                .verticalScroll(rememberScrollState())
                        ) {
                            Text(
                                text = notes,
                                style = MaterialTheme.typography.bodyMedium,
                                lineHeight = 20.sp
                            )
                        }
                        Text(
                            text = "下载完成后将自动校验 SHA-256 并唤起系统安装器覆盖升级，保留原有账单与设置。",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                },
                dismissButton = {
                    Row {
                        if (!state.isManual) {
                            TextButton(onClick = { onIgnoreVersion(release.tagName) }) {
                                Text("忽略此版")
                            }
                        }
                        TextButton(onClick = onDismiss) {
                            Text("稍后")
                        }
                    }
                },
                confirmButton = {
                    TextButton(onClick = { onStartDownload(release) }) {
                        Text("立即更新", fontWeight = FontWeight.Bold)
                    }
                }
            )
        }

        is AppUpdateDialogState.Downloading -> {
            val progress = if (state.totalBytes > 0L) {
                (state.downloadedBytes.toFloat() / state.totalBytes.toFloat()).coerceIn(0f, 1f)
            } else {
                null
            }
            val progressLabel = if (progress != null) {
                val percent = (progress * 100).toInt()
                "${AppUpdatePolicy.formatFileSize(state.downloadedBytes)} / ${AppUpdatePolicy.formatFileSize(state.totalBytes)} ($percent%)"
            } else {
                "已下载 ${AppUpdatePolicy.formatFileSize(state.downloadedBytes)}..."
            }
            AlertDialog(
                onDismissRequest = {},
                shape = RoundedCornerShape(24.dp),
                containerColor = MaterialTheme.colorScheme.surface,
                title = {
                    Text(
                        text = "正在下载 V${state.release.versionName}",
                        fontWeight = FontWeight.Bold
                    )
                },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        if (progress != null) {
                            LinearProgressIndicator(
                                progress = { progress },
                                modifier = Modifier.fillMaxWidth()
                            )
                        } else {
                            LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                        }
                        Text(
                            text = progressLabel,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                },
                confirmButton = {
                    TextButton(onClick = onCancelDownload) {
                        Text("取消下载")
                    }
                }
            )
        }

        is AppUpdateDialogState.ReadyToInstall -> {
            AlertDialog(
                onDismissRequest = onDismiss,
                shape = RoundedCornerShape(24.dp),
                containerColor = MaterialTheme.colorScheme.surface,
                title = {
                    Text(
                        text = "安装包已就绪（V${state.release.versionName}）",
                        fontWeight = FontWeight.Bold
                    )
                },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            text = if (state.verifiedSha256) {
                                "SHA-256 完整性校验已通过。点击下方按钮进行同签名覆盖安装，原有账单与设置不会丢失。"
                            } else {
                                "安装包已下载完成。点击下方按钮进行同签名覆盖安装，原有账单与设置不会丢失。"
                            },
                            style = MaterialTheme.typography.bodyMedium,
                            lineHeight = 20.sp
                        )
                        if (state.needsInstallPermission) {
                            Spacer(Modifier.height(2.dp))
                            Text(
                                text = "首次应用内更新需先在系统设置中开启「允许安装未知应用」，开启后返回即可安装。",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                },
                dismissButton = {
                    TextButton(onClick = onDismiss) {
                        Text("稍后")
                    }
                },
                confirmButton = {
                    if (state.needsInstallPermission) {
                        TextButton(onClick = onRequestInstallPermission) {
                            Text("去开启安装权限", fontWeight = FontWeight.Bold)
                        }
                    } else {
                        TextButton(onClick = { onInstallApk(state.apkFile) }) {
                            Text("立即安装", fontWeight = FontWeight.Bold)
                        }
                    }
                }
            )
        }

        is AppUpdateDialogState.Error -> {
            AlertDialog(
                onDismissRequest = onDismiss,
                shape = RoundedCornerShape(24.dp),
                containerColor = MaterialTheme.colorScheme.surface,
                title = {
                    Text("更新失败", fontWeight = FontWeight.Bold)
                },
                text = {
                    Text(state.message, style = MaterialTheme.typography.bodyMedium)
                },
                dismissButton = {
                    TextButton(onClick = onDismiss) {
                        Text("关闭")
                    }
                },
                confirmButton = {
                    TextButton(onClick = { onStartDownload(state.release) }) {
                        Text("重试", fontWeight = FontWeight.Bold)
                    }
                }
            )
        }
    }
}
