package org.csu.lightcompanion.app.ui

import androidx.compose.ui.platform.LocalContext
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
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
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch
import org.csu.lightcompanion.app.data.ApiClient
import org.csu.lightcompanion.app.data.Repo
import org.csu.lightcompanion.app.data.Store
import org.csu.lightcompanion.app.ui.theme.Ink
import org.csu.lightcompanion.app.ui.theme.InkSoft
import org.csu.lightcompanion.app.ui.theme.KraftPaper
import org.csu.lightcompanion.app.ui.theme.PaperWhite
import org.csu.lightcompanion.app.ui.theme.TapeButter
import org.csu.lightcompanion.app.ui.theme.TapeSky
import org.csu.lightcompanion.app.ui.theme.Terracotta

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

    Box(
        Modifier
            .fillMaxSize()
            .background(KraftPaper)
            .drawBehind {
                // 横格纸线
                val step = 32.dp.toPx()
                var y = step
                while (y < size.height) {
                    drawLine(Ink.copy(alpha = 0.055f), Offset(0f, y), Offset(size.width, y), 1.2f)
                    y += step
                }
                // 左侧红色装订线
                drawLine(
                    Terracotta.copy(alpha = 0.22f),
                    Offset(52.dp.toPx(), 0f),
                    Offset(52.dp.toPx(), size.height),
                    1.6f
                )
            }
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp, vertical = 32.dp),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            // 手账印章 LOGO：纸白圆片 + 虚线环
            Box(
                modifier = Modifier
                    .size(84.dp)
                    .rotate(-3f)
                    .background(PaperWhite, CircleShape)
                    .paperDashedBorder(Terracotta.copy(alpha = 0.6f), 42.dp, strokeWidth = 1.6.dp, dash = 7.dp, gap = 5.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    "轻",
                    color = Terracotta,
                    fontSize = 36.sp,
                    fontWeight = FontWeight.Bold
                )
            }
            Spacer(Modifier.height(18.dp))

            // 标题 + 荧光笔划线
            Box(contentAlignment = Alignment.Center) {
                Box(
                    Modifier
                        .align(Alignment.BottomCenter)
                        .offset(y = (-2).dp)
                        .width(96.dp)
                        .height(12.dp)
                        .rotate(-1.5f)
                        .background(TapeButter.copy(alpha = 0.55f), RoundedCornerShape(1.dp))
                )
                Text("轻伴", style = MaterialTheme.typography.headlineLarge, color = Ink)
            }
            Spacer(Modifier.height(8.dp))
            Text(
                "大学生身心状态陪伴助手",
                style = MaterialTheme.typography.bodyMedium,
                color = InkSoft
            )
            Spacer(Modifier.height(24.dp))

            // 表单纸片
            PaperCard(tapeColor = TapeSky) {
                OutlinedTextField(
                    value = server,
                    onValueChange = { server = it },
                    label = { Text("服务器地址（模拟器用 10.0.2.2）") },
                    singleLine = true,
                    shape = RoundedCornerShape(8.dp),
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(12.dp))
                OutlinedTextField(
                    value = account,
                    onValueChange = { account = it },
                    label = { Text("账号") },
                    singleLine = true,
                    shape = RoundedCornerShape(8.dp),
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(12.dp))
                OutlinedTextField(
                    value = password,
                    onValueChange = { password = it },
                    label = { Text("密码") },
                    singleLine = true,
                    shape = RoundedCornerShape(8.dp),
                    visualTransformation = PasswordVisualTransformation(),
                    modifier = Modifier.fillMaxWidth()
                )
                if (registerMode) {
                    Spacer(Modifier.height(12.dp))
                    OutlinedTextField(
                        value = nickname,
                        onValueChange = { nickname = it },
                        label = { Text("昵称（可选）") },
                        singleLine = true,
                        shape = RoundedCornerShape(8.dp),
                        modifier = Modifier.fillMaxWidth()
                    )
                }

                if (error != null) {
                    Spacer(Modifier.height(10.dp))
                    Text(
                        error ?: "",
                        color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.bodyMedium
                    )
                }

                Spacer(Modifier.height(20.dp))
                Button(
                    onClick = { submit(registerMode) },
                    enabled = !busy,
                    shape = RoundedCornerShape(8.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = Terracotta),
                    modifier = Modifier.fillMaxWidth().height(54.dp)
                ) {
                    Text(
                        if (busy) "请稍候…" else if (registerMode) "注册并登录" else "登录",
                        style = MaterialTheme.typography.labelLarge
                    )
                }
                Spacer(Modifier.height(10.dp))
                OutlinedButton(
                    onClick = {
                        registerMode = !registerMode
                        error = null
                    },
                    shape = RoundedCornerShape(8.dp),
                    border = BorderStroke(1.dp, Ink.copy(alpha = 0.45f)),
                    modifier = Modifier.fillMaxWidth().height(50.dp)
                ) {
                    Text(if (registerMode) "已有账号，去登录" else "没有账号？去注册")
                }
            }

            Spacer(Modifier.height(10.dp))
            TextButton(onClick = {
                account = "demo"
                password = "123456"
            }) {
                Text("填入演示账号 demo / 123456", color = Terracotta)
            }
            Text(
                "演示数据均标记 is_demo，与真实数据隔离",
                style = MaterialTheme.typography.bodyMedium,
                color = InkSoft
            )
        }
    }
}
