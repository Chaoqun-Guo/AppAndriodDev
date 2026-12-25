package com.gogogo.appgo.ui.coordinator

import android.app.Application
import android.net.Uri
import android.util.Patterns
import com.gogogo.appgo.data.AppBackupManager
import com.gogogo.appgo.domain.share.SmtpEmailSender
import com.gogogo.appgo.model.ServiceIntegrationConfig
import com.gogogo.appgo.ui.AppUiState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * Domain coordinator encapsulating emergency SOS email sending, SMTP configuration
 * & test dispatch, and SAF local ZIP backup/restore with Zip-Slip protection.
 */
class SafetyCommsCoordinator(
    private val app: Application,
    private val scope: CoroutineScope,
    private val uiState: MutableStateFlow<AppUiState>,
    private val persistSettings: () -> Unit,
    private val buildSosMessage: () -> String,
    private val onBackupRestored: () -> Unit,
) {
    fun updateSmtpHost(value: String) = updateServiceSettings { it.copy(smtpHost = value.trim()) }

    fun updateSmtpPort(value: Int) = updateServiceSettings { it.copy(smtpPort = value.coerceIn(1, 65535)) }

    fun updateSmtpUsername(value: String) = updateServiceSettings { it.copy(smtpUsername = value.trim()) }

    fun updateSmtpPassword(value: String) = updateServiceSettings { it.copy(smtpPassword = value) }

    fun updateSmtpFromEmail(value: String) = updateServiceSettings { it.copy(smtpFromEmail = value.trim()) }

    fun setSmtpUseTls(enabled: Boolean) = updateServiceSettings { it.copy(smtpUseTls = enabled) }

    fun setSmtpEnabled(enabled: Boolean) = updateServiceSettings { it.copy(smtpEnabled = enabled && it.smtpConfigured) }

    private fun updateServiceSettings(transform: (ServiceIntegrationConfig) -> ServiceIntegrationConfig) {
        uiState.update { state ->
            val current = state.settings.serviceIntegration
            val changed = transform(current)
            val updated = changed.copy(
                mapEnabled = changed.mapEnabled && changed.mapApiKey.isNotBlank(),
                weatherEnabled = changed.weatherEnabled && changed.weatherApiKey.isNotBlank(),
                shareEnabled = changed.shareEnabled && changed.shareApiKey.isNotBlank(),
                smtpEnabled = changed.smtpEnabled && changed.smtpConfigured,
            )
            state.copy(settings = state.settings.copy(serviceIntegration = updated))
        }
        persistSettings()
    }

    fun sendSosEmail() {
        val state = uiState.value
        val smtp = state.settings.serviceIntegration
        val recipients = validRecipients(state)
        if (!smtp.smtpConfigured) {
            uiState.update {
                it.copy(shareEmailStatus = "请先在「我的 → SMTP 邮件服务」完成配置", shareEmailStatusIsError = true)
            }
            return
        }
        if (recipients.isEmpty()) {
            uiState.update {
                it.copy(shareEmailStatus = "请先在「我的 → 共享联系人邮箱」添加有效收件人", shareEmailStatusIsError = true)
            }
            return
        }
        if (state.shareEmailSending) return
        dispatchEmail(
            smtp = smtp,
            recipients = recipients,
            subject = "【SOS 求助】AppGo 户外位置共享",
            body = buildSosMessage(),
            pendingMsg = "正在发送求助邮件...",
            successMsg = "求助邮件已发送给 ${recipients.size} 位联系人",
            failPrefix = "发送失败",
            failFallback = "请检查网络或改用短信",
        )
    }

    fun sendTestSmtpEmail() {
        val state = uiState.value
        val smtp = state.settings.serviceIntegration
        val recipients = validRecipients(state)
        if (!smtp.smtpConfigured) {
            uiState.update {
                it.copy(shareEmailStatus = "请先填写完整的 SMTP 配置（主机、端口、账号、密码、发件人）", shareEmailStatusIsError = true)
            }
            return
        }
        if (recipients.isEmpty()) {
            uiState.update {
                it.copy(shareEmailStatus = "请先在上方添加至少一个有效的共享联系人邮箱", shareEmailStatusIsError = true)
            }
            return
        }
        if (state.shareEmailSending) return
        dispatchEmail(
            smtp = smtp,
            recipients = recipients,
            subject = "AppGo SMTP 测试邮件",
            body = "这是一封来自 AppGo 的 SMTP 测试邮件，说明邮件发送配置已正常工作。",
            pendingMsg = "正在发送测试邮件...",
            successMsg = "测试邮件已发送（${recipients.size} 位收件人）",
            failPrefix = "测试邮件发送失败",
            failFallback = "未知错误",
        )
    }

    private fun validRecipients(state: AppUiState): List<String> =
        state.profile.shareRecipientEmails
            .map { it.trim() }
            .filter { it.isNotBlank() && Patterns.EMAIL_ADDRESS.matcher(it).matches() }
            .distinct()

    private fun dispatchEmail(
        smtp: ServiceIntegrationConfig,
        recipients: List<String>,
        subject: String,
        body: String,
        pendingMsg: String,
        successMsg: String,
        failPrefix: String,
        failFallback: String,
    ) {
        uiState.update {
            it.copy(shareEmailSending = true, shareEmailStatus = pendingMsg, shareEmailStatusIsError = false)
        }
        scope.launch(Dispatchers.IO) {
            val result = SmtpEmailSender.send(
                host = smtp.smtpHost,
                port = smtp.smtpPort,
                useTls = smtp.smtpUseTls,
                username = smtp.smtpUsername,
                password = smtp.smtpPassword,
                fromEmail = smtp.smtpFromEmail,
                toEmails = recipients,
                subject = subject,
                body = body,
            )
            uiState.update {
                if (result.isSuccess) {
                    it.copy(shareEmailSending = false, shareEmailStatus = successMsg, shareEmailStatusIsError = false)
                } else {
                    it.copy(
                        shareEmailSending = false,
                        shareEmailStatus = "$failPrefix: ${result.exceptionOrNull()?.message ?: failFallback}",
                        shareEmailStatusIsError = true,
                    )
                }
            }
        }
    }

    fun exportBackupToUri(uri: Uri) {
        scope.launch(Dispatchers.IO) {
            val result = runCatching {
                val out = app.contentResolver.openOutputStream(uri) ?: error("无法写入目标文件")
                out.use { AppBackupManager.exportToZip(app.filesDir, it).getOrThrow() }
            }
            result.onSuccess { summary ->
                uiState.update {
                    it.copy(
                        backupStatus = "备份成功：${summary.gpxCount} 条轨迹、${summary.photoCount} 张航点照片（不含加密密码）",
                        backupStatusIsError = false,
                    )
                }
            }.onFailure { err ->
                uiState.update {
                    it.copy(backupStatus = "备份失败: ${err.message ?: "未知错误"}", backupStatusIsError = true)
                }
            }
        }
    }

    fun restoreBackupFromUri(uri: Uri) {
        scope.launch(Dispatchers.IO) {
            val result = runCatching {
                val input = app.contentResolver.openInputStream(uri) ?: error("无法读取备份文件")
                input.use { AppBackupManager.restoreFromZip(app.filesDir, it).getOrThrow() }
            }
            result.onSuccess { summary ->
                uiState.update {
                    it.copy(
                        backupStatus = "恢复成功：${summary.gpxCount} 条轨迹、${summary.photoCount} 张航点照片",
                        backupStatusIsError = false,
                    )
                }
                onBackupRestored()
            }.onFailure { err ->
                uiState.update {
                    it.copy(backupStatus = "恢复失败: ${err.message ?: "文件损坏或格式不符"}", backupStatusIsError = true)
                }
            }
        }
    }
}
