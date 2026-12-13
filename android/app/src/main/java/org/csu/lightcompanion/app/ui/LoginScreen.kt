package org.csu.lightcompanion.app.ui

import androidx.compose.ui.platform.LocalContext
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import org.csu.lightcompanion.app.data.ApiClient
import org.csu.lightcompanion.app.data.Repo
import org.csu.lightcompanion.app.data.Store

@Composable
fun LoginScreen(initialServer: String, onLogged: (String) -> Unit) {
    var account by remember { mutableStateOf("demo") }
    var password by remember { mutableStateOf("123456") }
    var server by remember { mutableStateOf(initialServer) }
    var nickname by remember { mutableStateOf("") }
    var registerMode by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()
    val context = LocalContext.current

    fun submit(register: Boolean) {
        if (busy) return
        busy = true
        error = null
        // 记住用户填写的服务器地址：重启/换网络后仍能连上
        Store(context).baseUrl = server
        ApiClient.baseUrl = server
        scope.launch {
            try {
                val result = if (register) {
                    Repo.register(account.trim(), password, nickname.ifBlank { null })
                } else {
                    Repo.login(account.trim(), password)
                }
                val t = result.token
                if (t.isNullOrBlank()) {
                    error = "服务端未返回 token"
                } else {
                    onLogged(t)
                }
            } catch (e: Exception) {
                error = e.message ?: "网络异常"
            } finally {
                busy = false
            }
        }
    }

    Column(
        modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(24.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text("轻伴", style = MaterialTheme.typography.headlineLarge)
        Spacer(Modifier.height(6.dp))
        Text("大学生身心状态陪伴助手", style = MaterialTheme.typography.bodyMedium)
        Spacer(Modifier.height(28.dp))

        OutlinedTextField(
            value = server,
            onValueChange = { server = it },
            label = { Text("服务器地址（模拟器用 10.0.2.2）") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )
        Spacer(Modifier.height(10.dp))
        OutlinedTextField(
            value = account,
            onValueChange = { account = it },
            label = { Text("账号") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )
        Spacer(Modifier.height(10.dp))
        OutlinedTextField(
            value = password,
            onValueChange = { password = it },
            label = { Text("密码") },
            singleLine = true,
            visualTransformation = PasswordVisualTransformation(),
            modifier = Modifier.fillMaxWidth()
        )
        if (registerMode) {
            Spacer(Modifier.height(10.dp))
            OutlinedTextField(
                value = nickname,
                onValueChange = { nickname = it },
                label = { Text("昵称（可选）") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
        }

        if (error != null) {
            Spacer(Modifier.height(10.dp))
            Text(error ?: "", color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyMedium)
        }

        Spacer(Modifier.height(18.dp))
        Button(
            onClick = { submit(registerMode) },
            enabled = !busy,
            modifier = Modifier.fillMaxWidth()
        ) {
            Text(if (busy) "请稍候…" else if (registerMode) "注册并登录" else "登录")
        }
        Spacer(Modifier.height(8.dp))
        OutlinedButton(
            onClick = {
                registerMode = !registerMode
                error = null
            },
            modifier = Modifier.fillMaxWidth()
        ) {
            Text(if (registerMode) "已有账号，去登录" else "没有账号？去注册")
        }
        Spacer(Modifier.height(12.dp))
        TextButton(onClick = {
            account = "demo"
            password = "123456"
        }) {
            Text("填入演示账号 demo / 123456")
        }
        Text(
            "演示数据均标记 is_demo，与真实数据隔离",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.outline
        )
    }
}