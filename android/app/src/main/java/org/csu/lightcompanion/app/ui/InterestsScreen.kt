package org.csu.lightcompanion.app.ui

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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import org.csu.lightcompanion.app.data.InterestTry
import org.csu.lightcompanion.app.data.Repo
import org.csu.lightcompanion.app.data.ReviewItem
import org.csu.lightcompanion.app.data.Topic
import org.csu.lightcompanion.app.data.TryRequest

@Composable
fun InterestsScreen() {
    val scope = rememberCoroutineScope()
    var refresh by remember { mutableIntStateOf(0) }
    var loading by remember { mutableStateOf(true) }
    var error by remember { mutableStateOf<String?>(null) }
    var topics by remember { mutableStateOf<List<Topic>>(emptyList()) }
    var tries by remember { mutableStateOf<List<InterestTry>>(emptyList()) }
    var review by remember { mutableStateOf<List<ReviewItem>>(emptyList()) }

    var input by remember { mutableStateOf("") }
    var chatBusy by remember { mutableStateOf(false) }
    var chatLog by remember { mutableStateOf<List<String>>(emptyList()) }

    var tryTopic by remember { mutableStateOf<Topic?>(null) }
    var tryTitle by remember { mutableStateOf("") }
    var creating by remember { mutableStateOf(false) }

    var completeItem by remember { mutableStateOf<InterestTry?>(null) }
    var enjoyment by remember { mutableIntStateOf(3) }
    var energyDelta by remember { mutableIntStateOf(0) }

    LaunchedEffect(refresh) {
        loading = true
        error = null
        try {
            topics = Repo.topics()
            tries = Repo.tries()
            review = Repo.review()
        } catch (e: Exception) {
            error = e.message ?: "加载失败"
        } finally {
            loading = false
        }
    }

    if (loading && topics.isEmpty() && tries.isEmpty()) {
        LoadingBox()
        return
    }
    if (error != null && topics.isEmpty() && tries.isEmpty()) {
        ErrorBox(error ?: "", onRetry = { refresh++ })
        return
    }

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(PagePadding),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text("兴趣探索", style = MaterialTheme.typography.titleLarge)
            TextButton(onClick = { refresh++ }) { Text("刷新") }
        }
        Text(
            "先小步试一次，再决定要不要继续；不追求坚持，只收集自己的真实感受。",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.outline
        )

        SectionCard(title = "可以试试这些方向") {
            if (topics.isEmpty()) {
                Text("暂时没有推荐话题。")
            } else {
                topics.forEach { topic ->
                    Column(Modifier.fillMaxWidth()) {
                        Text(topic.title ?: topic.topic ?: "", style = MaterialTheme.typography.titleMedium)
                        Text(
                            topic.desc ?: "",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.outline
                        )
                        Spacer(Modifier.height(6.dp))
                        OutlinedButton(onClick = {
                            tryTopic = topic
                            tryTitle = topic.title ?: topic.topic ?: ""
                        }) { Text("试一试") }
                    }
                    Spacer(Modifier.height(12.dp))
                }
            }
        }

        SectionCard(title = "和 AI 聊聊想试什么") {
            chatLog.takeLast(6).forEach { line ->
                Text(line, style = MaterialTheme.typography.bodyLarge)
                Spacer(Modifier.height(6.dp))
            }
            OutlinedTextField(
                value = input,
                onValueChange = { input = it },
                label = { Text("比如：最近想学点安静的爱好") },
                modifier = Modifier.fillMaxWidth(),
                minLines = 2
            )
            Spacer(Modifier.height(8.dp))
            Button(
                enabled = input.isNotBlank() && !chatBusy,
                onClick = {
                    val message = input.trim()
                    if (message.isEmpty()) return@Button
                    chatBusy = true
                    scope.launch {
                        try {
                            val result = Repo.chat(message)
                            chatLog = chatLog + "我：$message" +
                                "AI：${result.reply ?: "暂无回复"}" +
                                (if (result.offline) "（离线模板）" else "")
                            input = ""
                        } catch (e: Exception) {
                            chatLog = chatLog + "提示：${e.message ?: "对话失败"}"
                        } finally {
                            chatBusy = false
                        }
                    }
                },
                modifier = Modifier.fillMaxWidth()
            ) { Text(if (chatBusy) "思考中…" else "发送") }
            Spacer(Modifier.height(6.dp))
            Text(
                "AI 生成、仅供参考",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.outline
            )
        }

        SectionCard(title = "我的尝试") {
            if (tries.isEmpty()) {
                Text("还没有尝试记录。从上面的方向里挑一个最小的动作。")
            } else {
                tries.forEach { item ->
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text(
                            item.tryTitle ?: item.topic ?: "",
                            style = MaterialTheme.typography.titleSmall,
                            modifier = Modifier.weight(1f)
                        )
                        Pill(if (item.completedAt == null) "待完成" else "已完成")
                    }
                    Text(
                        listOfNotNull(
                            item.topic,
                            prettyTime(item.plannedAt),
                            item.enjoyment?.let { "享受 $it/5" },
                            item.energyChange?.let { "能量 ${fmt1(it)}" }
                        ).joinToString(" · "),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.outline
                    )
                    if (item.completedAt == null) {
                        Spacer(Modifier.height(6.dp))
                        OutlinedButton(onClick = {
                            completeItem = item
                            enjoyment = 3
                            energyDelta = 0
                        }) { Text("完成后记录感受") }
                    }
                    Spacer(Modifier.height(12.dp))
                }
            }
        }

        SectionCard(title = "回看：我试过什么") {
            if (review.isEmpty()) {
                Text("完成 1 次尝试后，这里会汇总你的真实感受。")
            } else {
                review.forEach { item ->
                    Text(
                        "${item.topic ?: "-"}：${item.count} 次 · 平均享受 ${fmt1(item.avgEnjoyment)}/5 · 能量 ${fmt1(item.avgEnergyChange)}",
                        style = MaterialTheme.typography.bodyLarge
                    )
                    if (!item.note.isNullOrBlank()) {
                        Text(
                            item.note ?: "",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.outline
                        )
                    }
                    Spacer(Modifier.height(8.dp))
                }
            }
        }
        Spacer(Modifier.height(16.dp))
    }

    val currentTopic = tryTopic
    if (currentTopic != null) {
        AlertDialog(
            onDismissRequest = { tryTopic = null },
            title = { Text("安排一次小尝试") },
            text = {
                Column {
                    Text(
                        currentTopic.desc ?: "",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.outline
                    )
                    Spacer(Modifier.height(8.dp))
                    OutlinedTextField(
                        value = tryTitle,
                        onValueChange = { tryTitle = it },
                        label = { Text("这次具体做什么（越具体越好）") },
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                TextButton(
                    enabled = tryTitle.isNotBlank() && !creating,
                    onClick = {
                        val title = tryTitle.trim()
                        if (title.isEmpty()) return@TextButton
                        creating = true
                        scope.launch {
                            try {
                                Repo.createTry(TryRequest(topic = currentTopic.topic ?: "other", tryTitle = title))
                                tryTopic = null
                                refresh++
                            } catch (e: Exception) {
                                error = e.message ?: "创建失败"
                            } finally {
                                creating = false
                            }
                        }
                    }
                ) { Text("加入我的尝试") }
            },
            dismissButton = {
                TextButton(onClick = { tryTopic = null }) { Text("取消") }
            }
        )
    }

    val currentComplete = completeItem
    if (currentComplete != null) {
        AlertDialog(
            onDismissRequest = { completeItem = null },
            title = { Text("感受怎么样") },
            text = {
                Column {
                    Text("享受程度：$enjoyment / 5", style = MaterialTheme.typography.bodyMedium)
                    Spacer(Modifier.height(6.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        (1..5).forEach { v -> Chip("$v", enjoyment == v) { enjoyment = v } }
                    }
                    Spacer(Modifier.height(12.dp))
                    Text("做完之后能量变化：$energyDelta", style = MaterialTheme.typography.bodyMedium)
                    Spacer(Modifier.height(6.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(-2, -1, 0, 1, 2).forEach { v ->
                            Chip(if (v > 0) "+$v" else "$v", energyDelta == v) { energyDelta = v }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    scope.launch {
                        try {
                            Repo.completeTry(currentComplete.id, enjoyment, energyDelta.toDouble())
                            completeItem = null
                            refresh++
                        } catch (e: Exception) {
                            error = e.message ?: "提交失败"
                        }
                    }
                }) { Text("保存") }
            },
            dismissButton = {
                TextButton(onClick = { completeItem = null }) { Text("取消") }
            }
        )
    }
}