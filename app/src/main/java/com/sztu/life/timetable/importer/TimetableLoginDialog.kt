package com.sztu.life.timetable.importer

import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.sztu.life.SztuServices
import com.sztu.life.account.AccountKind
import com.sztu.life.ui.AppDialog
import com.sztu.life.ui.AppDialogActions
import com.sztu.life.ui.AppTextField
import com.sztu.life.ui.rememberPageColors

/**
 * Foreground login for the 教务系统. Credentials never leave the app UI: the hidden WebView is
 * driven by [AutoImportRunner]. Manual web login is only offered after the auto attempt fails.
 */
@Composable
fun TimetableLoginDialog(
    show: Boolean,
    services: SztuServices,
    onDismiss: () -> Unit,
    onManualLogin: () -> Unit,
) {
    val colors = rememberPageColors()
    val activity = LocalContext.current as? ComponentActivity
    var username by remember { mutableStateOf(services.accounts.username(AccountKind.TIMETABLE).orEmpty()) }
    var password by remember { mutableStateOf("") }
    var loading by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var runner by remember { mutableStateOf<AutoImportRunner?>(null) }

    fun cancelRunner() {
        runner?.cancel()
        runner = null
    }

    fun submit() {
        if (activity == null || username.isBlank() || password.isBlank()) return
        error = null
        loading = true
        val autoRunner = AutoImportRunner(
            activity = activity,
            services = services,
            username = username.trim(),
            password = password,
            onSuccess = {
                loading = false
                onDismiss()
            },
            onFailure = { message ->
                loading = false
                error = message
            },
        )
        runner = autoRunner
        autoRunner.start()
    }

    AppDialog(
        show = show,
        title = "导入课表",
        summary = "使用教务系统账号登录",
        onDismissRequest = {
            if (!loading) {
                cancelRunner()
                onDismiss()
            }
        },
    ) {
        if (loading) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(vertical = 18.dp),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                CircularProgressIndicator(
                    modifier = Modifier.size(22.dp),
                    color = colors.primary,
                    strokeWidth = 2.dp,
                )
                Spacer(Modifier.size(10.dp))
                Text("正在登录教务系统…", fontSize = 13.sp, color = colors.onSurfaceVariant)
            }
        } else {
            AppTextField(
                value = username,
                onValueChange = { username = it },
                label = "学号",
            )
            AppTextField(
                value = password,
                onValueChange = { password = it },
                label = "密码",
                password = true,
            )
            error?.let { message ->
                Text(message, fontSize = 12.sp, color = colors.error)
                TextButton(
                    onClick = {
                        cancelRunner()
                        onManualLogin()
                    },
                ) {
                    Text("改用网页手动登录", color = colors.primary)
                }
            }
            AppDialogActions(
                confirmText = "登录并导入",
                onConfirm = { submit() },
                dismissText = "取消",
                onDismiss = {
                    cancelRunner()
                    onDismiss()
                },
                confirmEnabled = !loading && username.isNotBlank() && password.isNotBlank(),
            )
        }
    }
}

