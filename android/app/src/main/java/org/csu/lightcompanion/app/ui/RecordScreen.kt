package org.csu.lightcompanion.app.ui

import org.csu.lightcompanion.app.data.OfflineQueue
import org.csu.lightcompanion.app.data.BizError
import android.widget.Toast
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import org.csu.lightcompanion.app.data.CheckinRequest
import org.csu.lightcompanion.app.data.DeviceImportRequest
import org.csu.lightcompanion.app.data.Repo
import org.csu.lightcompanion.app.data.SafetyResult

private val MOODS = listOf("很好", "好", "一般", "有点累", "很差")
private val SLEEP = listOf("睡得好", "一般", "没睡够", "熬夜")
private val BODY = listOf("无", "肩颈紧", "头痛", "胃不舒服", "眼睛干", "心慌")

@Composable
fun RecordScreen(onClose: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var mood by remember { mutableStateOf(MOODS[2]) }
    var energy by remember { mutableStateOf(3) }
    var fatigue by remember { mutableStateOf(3) }
    var sleepFeeling by remember { mutableStateOf(SLEEP[1]) }
    var bodySignals by remember { mutableStateOf<Set<String>>(emptySet()) }
    var note by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf<String?>(null) }
    var safety by remember { mutableStateOf<SafetyResult?>(null) }

    // 手表数据导入
    var importedName by remember { mutableStateOf<String?>(null) }
    var importedContent by remember { mutableStateOf("") }
    var importDemo by remember { mutableStateOf(false) }
    var importNote by remember { mutableStateOf<String?>(null) }
    var importing by remember { mutableStateOf(false) }

    val pickFile = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri: Uri? ->
        if (uri != null) {
            runCatching {
                val name = uri.lastPathSegment?.substringAfterLast('/') ?: "data.csv"
                val text = context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() } ?: ""
                importedName = name
                importedContent = text
                importNote = if (text.isBlank()) "文件为空" else "已读取 ${text.length} 字符"
            }.onFailure { importNote = "读取失败：${it.message}" }
        }
    }

    fun submit() {
        if (busy) return
        busy = true
        message = null
        scope.launch {
            try {
                Repo.createCheckin(
                    CheckinRequest(
                        mood = mood,
                        energy = energy,
                        fatigue = fatigue,
                        sleepFeeling = sleepFeeling,
                        bodySignals = bodySignals.filter { it != "无" }.joinToString(",").ifBlank { null },
                        note = note.ifBlank { null }
                    )
                )
                val checkText = listOf(mood, bodySignals.joinToString("，"), note).joinToString("，")
                val result = runCatching { Repo.safetyCheck(checkText) }.getOrNull()
                if (result?.redFlag == true) {
                    safety = result
                } else {
                    message = "已记录，状态卡会在下次刷新时更新"
                    onClose()
                }
            } catch (e: Exception) {
                if (e is BizError) {
                    message = e.message
                } else {
                    OfflineQueue.enqueue(
                        context,
                        CheckinRequest(
                            mood = mood,
                            energy = energy,
                            fatigue = fatigue,
                            sleepFeeling = sleepFeeling,
                            bodySignals = bodySignals.filter { it != "无" }.joinToString(",").ifBlank { null },
                            note = note.ifBlank { null }
                        )
                    )
                    Toast.makeText(context, "网络不可用，已存到本地，联网后自动上传", Toast.LENGTH_LONG).show()
                    onClose()
                }
            } finally {
                busy = false
            }
        }
    }

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(PagePadding),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text("10 秒记录", style = MaterialTheme.typography.titleLarge)
            TextButton(onClick = onClose) { Text("关闭") }
        }

        SectionCard(title = "此刻感受") {
            Text("情绪", style = MaterialTheme.typography.bodyMedium)
            Spacer(Modifier.height(6.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                MOODS.forEach { m -> Chip(m, mood == m) { mood = m } }
            }
            Spacer(Modifier.height(12.dp))
            Text("精力：$energy / 5", style = MaterialTheme.typography.bodyMedium)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                (1..5).forEach { v -> Chip("$v", energy == v) { energy = v } }
            }
            Spacer(Modifier.height(12.dp))
            Text("疲劳：$fatigue / 5", style = MaterialTheme.typography.bodyMedium)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                (1..5).forEach { v -> Chip("$v", fatigue == v) { fatigue = v } }
            }
        }

        SectionCard(title = "睡眠与身体") {
            Text("睡眠感受", style = MaterialTheme.typography.bodyMedium)
            Spacer(Modifier.height(6.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                SLEEP.forEach { s -> Chip(s, sleepFeeling == s) { sleepFeeling = s } }
            }
            Spacer(Modifier.height(12.dp))
            Text("身体信号（可多选）", style = MaterialTheme.typography.bodyMedium)
            Spacer(Modifier.height(6.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                BODY.take(3).forEach { b ->
                    Chip(b, b in bodySignals) {
                        bodySignals = if (b == "无") setOf("无")
                        else (bodySignals - "无").let { if (b in it) it - b else it + b }
                    }
                }
            }
            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                BODY.drop(3).forEach { b ->
                    Chip(b, b in bodySignals) {
                        bodySignals = if (b == "无") setOf("无")
                        else (bodySignals - "无").let { if (b in it) it - b else it + b }
                    }
                }
            }
            Spacer(Modifier.height(12.dp))
            OutlinedTextField(
                value = note,
                onValueChange = { note = it },
                label = { Text("补充一句（可选）") },
                modifier = Modifier.fillMaxWidth(),
                minLines = 2
            )
        }

        SectionCard(title = "手表数据导入（CSV / JSON）") {
            Text(
                "表头支持中英文：time/日期、steps/步数、sleep_hours/睡眠时长、heart_rate/心率",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.outline
            )
            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = { pickFile.launch("text/*") }) { Text("选择文件") }
                Chip("标记为演示数据", importDemo) { importDemo = !importDemo }
            }
            importedName?.let {
                Spacer(Modifier.height(8.dp))
                Text("已选：$it", style = MaterialTheme.typography.bodyMedium)
            }
            importNote?.let {
                Spacer(Modifier.height(4.dp))
                Text(it, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.outline)
            }
            Spacer(Modifier.height(8.dp))
            Button(
                enabled = importedContent.isNotBlank() && !importing,
                onClick = {
                    importing = true
                    importNote = null
                    scope.launch {
                        try {
                            val format = if ((importedName ?: "").endsWith(".json")) "json" else "csv"
                            val rows = Repo.importDevice(
                                DeviceImportRequest(
                                    format = format,
                                    deviceName = importedName?.substringBeforeLast('.') ?: "我的手表",
                                    content = importedContent,
                                    demo = importDemo
                                )
                            )
                            importNote = "导入成功：$rows 行"
                        } catch (e: Exception) {
                            importNote = e.message ?: "导入失败"
                        } finally {
                            importing = false
                        }
                    }
                },
                modifier = Modifier.fillMaxWidth()
            ) { Text(if (importing) "导入中…" else "导入") }
        }

        message?.let {
            Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyMedium)
        }

        Button(onClick = { submit() }, enabled = !busy, modifier = Modifier.fillMaxWidth()) {
            Text(if (busy) "提交中…" else "完成记录")
        }
        Spacer(Modifier.height(16.dp))
    }

    safety?.let { result ->
        AlertDialog(
            onDismissRequest = {
                safety = null
                onClose()
            },
            title = { Text("需要优先照顾自己") },
            text = {
                Column {
                    Text(result.message ?: "检测到需要关注的信号，请优先寻求专业支持。")
                    Spacer(Modifier.height(10.dp))
                    Text(
                        "可联系：学校心理中心 / 精神科急诊 / 120；全国心理援助热线 12356。请不要独处。",
                        style = MaterialTheme.typography.bodyMedium
                    )
                    Spacer(Modifier.height(8.dp))
                    Text(
                        "红牌提示不提供永久关闭；当日建议将自动避开运动类。",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.outline
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    safety = null
                    onClose()
                }) { Text("我知道了") }
            }
        )
    }
}