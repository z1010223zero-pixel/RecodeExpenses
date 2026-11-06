package com.example.recordexpenses.ui.account

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.recordexpenses.ProfileStore
import com.example.recordexpenses.R
import com.example.recordexpenses.ui.common.PageHeader

/**
 * 账户设置页（现代卡片升级版）：信息卡（昵称/性别/手机/微信/账号ID）+ 导出资料卡 + 退出登录胶囊。
 */
@Composable
fun AccountSettingsScreen(
        profile: ProfileStore.Profile?,
        onBack: () -> Unit,
        onEditField: (String, String) -> Unit,
        onGenderClick: () -> Unit,
        onExportProfile: () -> Unit,
        onLogout: () -> Unit
) {
    val current = profile ?: return
    Column(
            modifier = Modifier
                    .fillMaxSize()
                    .background(MaterialTheme.colorScheme.background)
    ) {
        val notSetLabel = stringResource(R.string.not_set)
        val nicknameLabel = stringResource(R.string.nickname)
        val phoneLabel = stringResource(R.string.phone)
        val wechatLabel = stringResource(R.string.wechat)
        PageHeader(title = stringResource(R.string.account_settings), onBack = onBack)

        Surface(
                shape = RoundedCornerShape(22.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f)),
                shadowElevation = 1.dp,
                modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp)
        ) {
            Column(modifier = Modifier.padding(horizontal = 18.dp, vertical = 6.dp)) {
                InfoRow(
                        label = nicknameLabel,
                        value = current.nickname.ifEmpty { notSetLabel },
                        clickable = true,
                        onClick = { onEditField(nicknameLabel, current.nickname) }
                )
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))
                InfoRow(
                        label = stringResource(R.string.gender),
                        value = current.gender.ifEmpty { notSetLabel },
                        clickable = true,
                        onClick = onGenderClick
                )
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))
                InfoRow(
                        label = phoneLabel,
                        value = current.phone.ifEmpty { notSetLabel },
                        clickable = true,
                        onClick = { onEditField(phoneLabel, current.phone) }
                )
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))
                InfoRow(
                        label = wechatLabel,
                        value = current.wechat.ifEmpty { notSetLabel },
                        clickable = true,
                        onClick = { onEditField(wechatLabel, current.wechat) }
                )
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))
                InfoRow(
                        label = stringResource(R.string.account_id),
                        value = current.accountId,
                        clickable = false,
                        onClick = {}
                )
            }
        }

        Spacer(Modifier.height(14.dp))
        Surface(
                shape = RoundedCornerShape(22.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f)),
                shadowElevation = 1.dp,
                modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp)
                        .clip(RoundedCornerShape(22.dp))
                        .clickable(onClick = onExportProfile)
        ) {
            Row(
                    modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 18.dp, vertical = 16.dp),
                    verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                        stringResource(R.string.profile_export),
                        modifier = Modifier.weight(1f),
                        color = MaterialTheme.colorScheme.onSurface,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.SemiBold
                )
                Icon(
                        Icons.AutoMirrored.Filled.KeyboardArrowRight,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(20.dp)
                )
            }
        }

        Spacer(Modifier.weight(1f))
        Surface(
                shape = RoundedCornerShape(18.dp),
                color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.35f),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.5f)),
                modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp)
                        .clip(RoundedCornerShape(18.dp))
                        .clickable(onClick = onLogout)
        ) {
            Text(
                    stringResource(R.string.logout),
                    color = MaterialTheme.colorScheme.error,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Bold,
                    textAlign = TextAlign.Center,
                    modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 13.dp)
            )
        }
        Spacer(Modifier.height(20.dp))
    }
}

@Composable
private fun InfoRow(label: String, value: String, clickable: Boolean, onClick: () -> Unit) {
    Row(
            modifier = Modifier
                    .fillMaxWidth()
                    .then(if (clickable) Modifier.clickable(onClick = onClick) else Modifier)
                    .padding(vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
                label,
                modifier = Modifier.weight(1f),
                color = MaterialTheme.colorScheme.onSurface,
                fontSize = 15.sp,
                fontWeight = FontWeight.Medium
        )
        Text(
                value,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                fontSize = 13.sp
        )
        if (clickable) {
            Spacer(Modifier.size(4.dp))
            Icon(
                    Icons.AutoMirrored.Filled.KeyboardArrowRight,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(18.dp)
            )
        }
    }
}

/** 性别选择弹窗。 */
@Composable
fun GenderDialog(onDismiss: () -> Unit, onConfirm: (String) -> Unit) {
    val genders = listOf(
            stringResource(R.string.male),
            stringResource(R.string.female),
            stringResource(R.string.not_set)
    )
    AlertDialog(
            onDismissRequest = onDismiss,
            shape = RoundedCornerShape(24.dp),
            containerColor = MaterialTheme.colorScheme.surface,
            title = { Text(stringResource(R.string.gender), fontWeight = FontWeight.Bold) },
            text = {
                Column {
                    genders.forEach { gender ->
                        Text(
                                gender,
                                color = MaterialTheme.colorScheme.onSurface,
                                fontSize = 15.sp,
                                fontWeight = FontWeight.Medium,
                                modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(10.dp))
                                        .clickable { onConfirm(gender) }
                                        .padding(vertical = 12.dp, horizontal = 8.dp)
                        )
                    }
                }
            },
            dismissButton = {
                TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) }
            },
            confirmButton = {}
    )
}
