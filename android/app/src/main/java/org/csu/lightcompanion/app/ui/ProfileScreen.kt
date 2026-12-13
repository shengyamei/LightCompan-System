package org.csu.lightcompanion.app.ui

import android.content.Context
import android.content.Intent
import android.widget.Toast
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import com.google.gson.GsonBuilder
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlinx.coroutines.launch
import org.csu.lightcompanion.app.data.DataSourceAuth
import org.csu.lightcompanion.app.data.DataSourceRequest
import org.csu.lightcompanion.app.data.MeResult
import org.csu.lightcompanion.app.data.PreferencesView
import org.csu.lightcompanion.app.data.ProfileUpdate
import org.csu.lightcompanion.app.data.Repo
import org.csu.lightcompanion.app.data.SafetyRule
import org.csu.lightcompanion.app.data.Store
import org.csu.lightcompanion.app.data.UserProfile

@Composable
fun ProfileScreen(onLogout: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val store = remember { Store(context) }

    var refresh by remember { mutableIntStateOf(0) }
    var loading by remember { mutableStateOf(true) }
    var error by remember { mutableStateOf<String?>(null) }
    var me by remember { mutableStateOf<MeResult?>(null) }
    var sources by remember { mutableStateOf<List<DataSourceAuth>>(emptyList()) }
    var prefs by remember { mutableStateOf<PreferencesView?>(null) }
    var rules by remember { mutableStateOf<List<SafetyRule>>(emptyList()) }
    var healthText by remember { mutableStateOf<String?>(null) }
    var exportText by remember { mutableStateOf<String?>(null) }
    var showDelete by remember { mutableStateOf(false) }
    var llmOffline by remember { mutableStateOf(false) }

    var minutes by remember { mutableStateOf("") }
    var interests by remember { mutableStateOf("") }
    var social by remember { mutableStateOf("") }
    var music by remember { mutableStateOf("") }
    var limits by remember { mutableStateOf("") }
    var saving by remember { mutableStateOf(false) }

    LaunchedEffect(refresh) {
        loading = true
        error = null
        try {
            me = Repo.me()
            val profile = runCatching { Repo.profile() }.getOrNull()
            if (profile != null) {
                minutes = profile.availableMinutes?.toString() ?: ""
                interests = profile.interests ?: ""
                social = profile.socialPreference ?: ""
                music = profile.musicPreference ?: ""
                limits = profile.bodyLimitations ?: ""
            }
            sources = runCatching { Repo.dataSources() }.getOrDefault(emptyList())
            prefs = runCatching { Repo.preferences() }.getOrNull()
            rules = runCatching { Repo.safetyRules() }.getOrDefault(emptyList())
            llmOffline = runCatching { Repo.health() }
                .map { (it["llmOffline"]?.toString() ?: "false").toBoolean() }
                .getOrDefault(llmOffline)
        } catch (e: Exception) {
            error = e.message ?: "加载失败"
        } finally {
            loading = false
        }
    }

    if (loading && me == null) {
        LoadingBox()
        return
    }
    if (error != null && me == null) {
        ErrorBox(error ?: "", onRetry = { refresh++ })
        return
    }

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(PagePadding),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text("我的", style = MaterialTheme.typography.titleLarge)
            TextButton(onClick = { refresh++ }) { Text("刷新") }
        }

        SectionCard {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Column {
                    Text(me?.nickname ?: "未设置昵称", style = MaterialTheme.typography.titleLarge)
                    Text(
                        "账号 ${me?.account ?: "-"}",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.outline
                    )
                }
                DemoBadge(me?.demo == true)
            }
            Spacer(Modifier.height(6.dp))
            Text(
                "服务地址 ${store.baseUrl}",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.outline
            )
        }

        SectionCard(title = "偏好与限制") {
            OutlinedTextField(
                value = minutes,
                onValueChange = { minutes = it },
                label = { Text("每天可投入分钟数") },
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(Modifier.height(8.dp))
            OutlinedTextField(
                value = interests,
                onValueChange = { interests = it },
                label = { Text("兴趣关键词（逗号分隔）") },
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(Modifier.height(8.dp))
            OutlinedTextField(
                value = social,
                onValueChange = { social = it },
                label = { Text("社交偏好（独处 / 小范围 / 都可以）") },
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(Modifier.height(8.dp))
            OutlinedTextField(
                value = music,
                onValueChange = { music = it },
                label = { Text("音乐偏好") },
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(Modifier.height(8.dp))
            OutlinedTextField(
                value = limits,
                onValueChange = { limits = it },
                label = { Text("身体限制（如膝盖不适、不能久站）") },
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(Modifier.height(10.dp))
            Button(
                enabled = !saving,
                onClick = {
                    saving = true
                    scope.launch {
                        try {
                            Repo.updateProfile(
                                ProfileUpdate(
                                    availableMinutes = minutes.trim().toIntOrNull(),
                                    interests = interests.ifBlank { null },
                                    socialPreference = social.ifBlank { null },
                                    musicPreference = music.ifBlank { null },
                                    bodyLimitations = limits.ifBlank { null }
                                )
                            )
                            Toast.makeText(context, "已保存", Toast.LENGTH_SHORT).show()
                        } catch (e: Exception) {
                            Toast.makeText(context, e.message ?: "保存失败", Toast.LENGTH_SHORT).show()
                        } finally {
                            saving = false
                        }
                    }
                },
                modifier = Modifier.fillMaxWidth()
            ) { Text(if (saving) "保存中…" else "保存资料") }
        }

        SectionCard(title = "数据与授权") {
            Text(
                "只在你授权后读取穿戴数据；可随时关闭，关闭后不再导入。",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.outline
            )
            Spacer(Modifier.height(8.dp))
            if (sources.isEmpty()) {
                Text("还没有授权任何数据源。")
            } else {
                sources.forEach { source ->
                    Row(
                        Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text(
                                "${sourceTypeText(source.sourceType)} · ${source.deviceName ?: "未命名设备"}",
                                style = MaterialTheme.typography.bodyLarge
                            )
                            Text(
                                "上次同步 ${prettyTime(source.lastSyncAt).ifBlank { "暂无" }}",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.outline
                            )
                        }
                        Switch(
                            checked = source.authorized,
                            onCheckedChange = { checked ->
                                scope.launch {
                                    try {
                                        Repo.updateDataSource(
                                            source.id,
                                            DataSourceRequest(
                                                sourceType = source.sourceType ?: "watch",
                                                deviceName = source.deviceName,
                                                authorized = checked
                                            )
                                        )
                                        refresh++
                                    } catch (e: Exception) {
                                        Toast.makeText(context, e.message ?: "授权更新失败", Toast.LENGTH_SHORT).show()
                                    }
                                }
                            }
                        )
                    }
                    Spacer(Modifier.height(8.dp))
                }
            }
            OutlinedButton(
                onClick = {
                    scope.launch {
                        try {
                            Repo.addDataSource(
                                DataSourceRequest(
                                    sourceType = "watch",
                                    deviceName = "我的手表",
                                    authorized = true
                                )
                            )
                            refresh++
                        } catch (e: Exception) {
                            Toast.makeText(context, e.message ?: "新增失败", Toast.LENGTH_SHORT).show()
                        }
                    }
                },
                modifier = Modifier.fillMaxWidth()
            ) { Text("添加手表数据源") }
        }

        SectionCard(title = "建议偏好") {
            val p = prefs
            if (p == null) {
                Text("暂无偏好数据。")
            } else {
                if (p.closedTags.isEmpty()) {
                    Text("当前没有被关闭的建议类型。", style = MaterialTheme.typography.bodyMedium)
                } else {
                    Text("已关闭的类型（可恢复）", style = MaterialTheme.typography.bodyMedium)
                    Spacer(Modifier.height(6.dp))
                    p.closedTags.forEach { tag ->
                        Row(
                            Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(tag, style = MaterialTheme.typography.bodyLarge)
                            TextButton(onClick = {
                                scope.launch {
                                    runCatching { Repo.reopenTag(tag) }
                                    refresh++
                                }
                            }) { Text("恢复") }
                        }
                    }
                }
                if (p.weights.isNotEmpty()) {
                    Spacer(Modifier.height(8.dp))
                    Text("标签权重", style = MaterialTheme.typography.bodyMedium)
                    p.weights.forEach { (key, value) ->
                        Text(
                            "$key：${fmt1(value)}",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.outline
                        )
                    }
                }
                if (p.dimWeights.isNotEmpty()) {
                    Spacer(Modifier.height(8.dp))
                    Text("维度权重", style = MaterialTheme.typography.bodyMedium)
                    p.dimWeights.forEach { (key, value) ->
                        Text(
                            "$key：${fmt1(value)}",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.outline
                        )
                    }
                }
            }
        }

        SectionCard(title = "安全规则（只读）") {
            Text(
                "命中红牌时优先展示求助入口，不可永久关闭。",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.outline
            )
            Spacer(Modifier.height(8.dp))
            if (rules.isEmpty()) {
                Text("暂未获取到规则清单。")
            } else {
                rules.take(12).forEach { rule ->
                    Text(
                        "${rule.id ?: "-"} · ${levelText(rule.level)}：${rule.message ?: ""}",
                        style = MaterialTheme.typography.bodyMedium
                    )
                    Spacer(Modifier.height(4.dp))
                }
            }
        }

        SectionCard(title = "演示与运维（联调用）") {
            Text(
                "答辩/联调用：重置演示数据、手动算分、切换离线规则模式。",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.outline
            )
            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                OutlinedButton(
                    onClick = {
                        scope.launch {
                            runCatching { Repo.adminResetDemo() }
                                .onSuccess { Toast.makeText(context, "演示数据已重置", Toast.LENGTH_SHORT).show() }
                                .onFailure { Toast.makeText(context, it.message ?: "重置失败", Toast.LENGTH_SHORT).show() }
                        }
                    },
                    modifier = Modifier.weight(1f)
                ) { Text("重置演示数据") }
                OutlinedButton(
                    onClick = {
                        scope.launch {
                            runCatching { Repo.adminScoreAll() }
                                .onSuccess { Toast.makeText(context, "已触发算分", Toast.LENGTH_SHORT).show() }
                                .onFailure { Toast.makeText(context, it.message ?: "触发失败", Toast.LENGTH_SHORT).show() }
                        }
                    },
                    modifier = Modifier.weight(1f)
                ) { Text("手动算分") }
            }
            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                OutlinedButton(
                    onClick = {
                        scope.launch {
                            val next = !llmOffline
                            runCatching { Repo.adminOffline(next) }
                                .onSuccess {
                                    llmOffline = next
                                    Toast.makeText(
                                        context,
                                        if (next) "已切到离线规则模式" else "已恢复大模型",
                                        Toast.LENGTH_SHORT
                                    ).show()
                                }
                                .onFailure { Toast.makeText(context, it.message ?: "切换失败", Toast.LENGTH_SHORT).show() }
                        }
                    },
                    modifier = Modifier.weight(1f)
                ) { Text(if (llmOffline) "离线模式：开" else "离线模式：关") }
                OutlinedButton(
                    onClick = {
                        scope.launch {
                            runCatching { Repo.clearDemoDevice() }
                                .onSuccess { Toast.makeText(context, "已清除演示设备数据", Toast.LENGTH_SHORT).show() }
                                .onFailure { Toast.makeText(context, it.message ?: "清除失败", Toast.LENGTH_SHORT).show() }
                        }
                    },
                    modifier = Modifier.weight(1f)
                ) { Text("清除演示数据") }
            }
        }

        SectionCard(title = "我的数据") {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                OutlinedButton(
                    onClick = {
                        scope.launch {
                            runCatching { Repo.exportData() }
                                .onSuccess { data ->
                                    exportText = GsonBuilder().setPrettyPrinting().create().toJson(data)
                                }
                                .onFailure { Toast.makeText(context, it.message ?: "导出失败", Toast.LENGTH_SHORT).show() }
                        }
                    },
                    modifier = Modifier.weight(1f)
                ) { Text("导出数据") }
                OutlinedButton(
                    onClick = {
                        scope.launch {
                            runCatching { Repo.health() }
                                .onSuccess { data ->
                                    healthText = data.entries.joinToString("\n") { "${it.key}: ${it.value}" }
                                }
                                .onFailure { healthText = "服务端不可达：${it.message ?: "-"}" }
                        }
                    },
                    modifier = Modifier.weight(1f)
                ) { Text("服务状态") }
            }
            Spacer(Modifier.height(8.dp))
            Text(
                "注销会删除账号与个人数据，演示账号可重新注册体验。",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.outline
            )
            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                OutlinedButton(onClick = { showDelete = true }, modifier = Modifier.weight(1f)) {
                    Text("注销账号")
                }
                Button(onClick = onLogout, modifier = Modifier.weight(1f)) { Text("退出登录") }
            }
        }
        Spacer(Modifier.height(16.dp))
    }

    if (exportText != null) {
        AlertDialog(
            onDismissRequest = { exportText = null },
            title = { Text("我的数据（JSON）") },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState())) {
                    Text(exportText ?: "", style = MaterialTheme.typography.bodySmall)
                }
            },
            confirmButton = { TextButton(onClick = { exportText?.let { shareExportJson(context, it) } }) { Text("分享文件") } },
            dismissButton = { TextButton(onClick = { exportText = null }) { Text("关闭") } }
        )
    }

    if (healthText != null) {
        AlertDialog(
            onDismissRequest = { healthText = null },
            title = { Text("服务状态") },
            text = { Text(healthText ?: "") },
            confirmButton = { TextButton(onClick = { healthText = null }) { Text("关闭") } }
        )
    }

    if (showDelete) {
        AlertDialog(
            onDismissRequest = { showDelete = false },
            title = { Text("确认注销账号？") },
            text = { Text("账号与个人数据将被删除，且无法恢复。") },
            confirmButton = {
                TextButton(onClick = {
                    scope.launch {
                        try {
                            Repo.deleteAccount()
                            showDelete = false
                            store.token = null
                            onLogout()
                        } catch (e: Exception) {
                            Toast.makeText(context, e.message ?: "注销失败", Toast.LENGTH_SHORT).show()
                        }
                    }
                }) { Text("确认注销") }
            },
            dismissButton = { TextButton(onClick = { showDelete = false }) { Text("取消") } }
        )
    }
}

private fun sourceTypeText(type: String?): String = when (type) {
    "watch" -> "手表"
    "phone" -> "手机"
    "health" -> "健康平台"
    else -> type ?: "数据源"
}

private fun levelText(level: String?): String = when (level) {
    "high" -> "高风险"
    "medium" -> "中风险"
    "low" -> "低风险"
    else -> level ?: "提示"
}

/** 将导出的 JSON 写入缓存目录，通过 FileProvider 分享给其他应用 */
private fun shareExportJson(context: Context, json: String) {
    try {
        val dir = File(context.cacheDir, "exports").apply { mkdirs() }
        val stamp = SimpleDateFormat("yyyyMMdd-HHmmss", Locale.CHINA).format(Date())
        val file = File(dir, "lightcompanion-export-$stamp.json")
        file.writeText(json)
        val uri = FileProvider.getUriForFile(context, context.packageName + ".fileprovider", file)
        val send = Intent(Intent.ACTION_SEND).apply {
            type = "application/json"
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_SUBJECT, "轻伴 · 我的数据")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(Intent.createChooser(send, "分享我的数据"))
    } catch (e: Exception) {
        Toast.makeText(context, e.message ?: "分享失败", Toast.LENGTH_SHORT).show()
    }
}
