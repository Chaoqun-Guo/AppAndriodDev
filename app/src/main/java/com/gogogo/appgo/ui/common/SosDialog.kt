package com.gogogo.appgo.ui.common

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import com.gogogo.appgo.ui.theme.appSemanticColors

@Composable
fun SosDialog(
    message: String,
    isOffline: Boolean,
    hasSmtpConfigured: Boolean,
    emailSending: Boolean,
    emailStatus: String,
    emailStatusIsError: Boolean,
    onSendEmail: () -> Unit,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current

    Dialog(onDismissRequest = onDismiss) {
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(20.dp),
            color = MaterialTheme.colorScheme.surfaceContainerLowest,
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        "紧急求助 / 位置共享",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = appSemanticColors().danger,
                    )
                    if (isOffline) {
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = appSemanticColors().dangerBg,
                        ) {
                            Text(
                                "无网络",
                                color = appSemanticColors().danger,
                                style = MaterialTheme.typography.labelSmall,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                            )
                        }
                    }
                }

                if (isOffline) {
                    Text(
                        "当前无互联网连接，建议优先使用“发求助短信”或“复制坐标”通过电话/卫星信道发送。",
                        style = MaterialTheme.typography.bodySmall,
                        color = appSemanticColors().danger,
                    )
                }

                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surfaceContainer,
                ) {
                    Text(
                        text = message,
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.padding(10.dp),
                    )
                }

                // Channel 1: SMS (works even with no mobile data!)
                Button(
                    onClick = {
                        val intent = Intent(Intent.ACTION_SENDTO, Uri.parse("smsto:")).apply {
                            putExtra("sms_body", message)
                        }
                        runCatching { context.startActivity(intent) }.onFailure {
                            Toast.makeText(context, "未找到可用短信应用", Toast.LENGTH_SHORT).show()
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFC62828)),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text("发求助短信（无流量可用）", color = Color.White)
                }

                // Channel 2: Encrypted SMTP email
                Button(
                    onClick = onSendEmail,
                    enabled = !emailSending && hasSmtpConfigured && !isOffline,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(
                        when {
                            emailSending -> "邮件发送中..."
                            isOffline -> "发 SMTP 邮件（当前无网）"
                            !hasSmtpConfigured -> "发 SMTP 邮件（需先在“我的”配置）"
                            else -> "发 SMTP 邮件给联系人"
                        }
                    )
                }

                if (emailStatus.isNotBlank()) {
                    Text(
                        emailStatus,
                        style = MaterialTheme.typography.bodySmall,
                        color = if (emailStatusIsError) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary,
                    )
                }

                // Channel 3 & 4: Copy & System Share
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    OutlinedButton(
                        modifier = Modifier.weight(1f),
                        onClick = {
                            val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                            cm.setPrimaryClip(ClipData.newPlainText("AppGo SOS", message))
                            Toast.makeText(context, "已复制求助位置信息", Toast.LENGTH_SHORT).show()
                        },
                    ) { Text("复制信息") }
                    OutlinedButton(
                        modifier = Modifier.weight(1f),
                        onClick = {
                            val share = Intent(Intent.ACTION_SEND).apply {
                                type = "text/plain"
                                putExtra(Intent.EXTRA_SUBJECT, "AppGo 户外求助 / 位置共享")
                                putExtra(Intent.EXTRA_TEXT, message)
                            }
                            runCatching { context.startActivity(Intent.createChooser(share, "分享位置信息")) }
                        },
                    ) { Text("系统分享") }
                }

                OutlinedButton(onClick = onDismiss, modifier = Modifier.fillMaxWidth()) {
                    Text("关闭")
                }
            }
        }
    }
}
