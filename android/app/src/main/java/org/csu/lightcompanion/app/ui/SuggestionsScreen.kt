package org.csu.lightcompanion.app.ui

import org.csu.lightcompanion.app.data.JsonCache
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
import kotlinx.coroutines.launch
import org.csu.lightcompanion.app.data.Repo
import org.csu.lightcompanion.app.data.SuggestionView

@Composable
fun SuggestionsScreen() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var refresh by remember { mutableIntStateOf(0) }
    var items by remember { mutableStateOf<List<SuggestionView>>(emptyList()) }
    var excluded by remember { mutableStateOf<MutableSet<Long>>(mutableSetOf()) }
    var error by remember { mutableStateOf<String?>(null) }
    var offlineNote by remember { mutableStateOf<String?>(null) }
    var loading by remember { mutableStateOf(true) }
    var completeTarget by remember { mutableStateOf<SuggestionView?>(null) }
    var feedback by remember { mutableStateOf(4) }
    var closeTagVisible by remember { mutableStateOf(false) }
    var tagToClose by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(refresh) {
        loading = true
        error = null
        try {
            val excludeParam = if (excluded.isEmpty()) null else excluded.joinToString(",")
            val fresh = Repo.suggestions(excludeParam)
            items = fresh
            JsonCache.save(context, "suggestions", fresh)
            offlineNote = null
        } catch (e: Exception) {
            val cached = JsonCache.loadList(context, "suggestions", SuggestionView::class.java)
            if (cached != null) {
                items = cached.filter { it.id !in excluded }
                offlineNote = "离线建议 · 更新于 " + (JsonCache.savedAt(context, "suggestions") ?: "上次") + "（来自缓存，采纳与完成需联网）"
            } else {
                error = e.message ?: "加载失败"
            }
        } finally {
            loading = false
        }
    }

    fun toast(text: String) = Toast.makeText(context, text, Toast.LENGTH_SHORT).show()

    if (loading && items.isEmpty()) {
        LoadingBox()
        return
    }
    if (error != null && items.isEmpty()) {
        ErrorBox(error ?: "", onRetry = { refresh++ })
        return
    }

    val safetyMode = items.any { it.safetyMode }

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(PagePadding),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Text("3 个微行动", style = MaterialTheme.typography.titleLarge)
            Row {
                TextButton(onClick = {
                    excluded.addAll(items.map { it.id })
                    refresh++
                }) { Text("换一批") }
                TextButton(onClick = { closeTagVisible = true }) { Text("关闭此类") }
            }
        }

        if (offlineNote != null) {
            SectionCard {
                Text(
                    offlineNote ?: "",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.error
                )
            }
        }

        if (safetyMode) {
            SectionCard {
                Text(
                    "已进入安全模式：今天不再推荐运动类建议，请优先休息与求助。",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.error
                )
            }
        }

        items.forEach { item ->
            SectionCard {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text(item.title ?: "未命名建议", style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                    Pill("${item.durationMinutes ?: 0} 分钟")
                }
                Spacer(Modifier.height(6.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Pill("证据 ${item.evidenceLevel ?: "C"}（${evidenceText(item.evidenceLevel)}）")
                    item.tags?.split(",")?.filter { it.isNotBlank() }?.take(2)?.forEach { Pill(it.trim()) }
                }
                Spacer(Modifier.height(8.dp))
                Text(item.reason ?: "", style = MaterialTheme.typography.bodyLarge)
                Spacer(Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onClick = {
                        scope.launch {
                            runCatching { Repo.suggestionAction(item.id, "selected") }
                            toast("已选择：${item.title}")
                        }
                    }) { Text("选它") }
                    OutlinedButton(onClick = {
                        scope.launch {
                            runCatching { Repo.suggestionAction(item.id, "skip") }
                            excluded.add(item.id)
                            refresh++
                        }
                    }) { Text("跳过") }
                    OutlinedButton(onClick = {
                        scope.launch {
                            runCatching { Repo.suggestionAction(item.id, "not_suitable") }
                            toast("已记录：不适合我")
                            excluded.add(item.id)
                            refresh++
                        }
                    }) { Text("不适合我") }
                }
                TextButton(onClick = { completeTarget = item; feedback = 4 }) { Text("完成并评分") }
            }
        }

        if (items.isEmpty()) {
            SectionCard { Text("暂时没有可推荐的建议，稍后再试或调整偏好。") }
        }

        Text(
            "提示：理由由 AI 生成、仅供参考；选择/跳过/完成会回流为偏好（EMA α=0.3）",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.outline
        )
    }

    completeTarget?.let { target ->
        AlertDialog(
            onDismissRequest = { completeTarget = null },
            title = { Text("完成「${target.title}」，给自己打个分") },
            text = {
                Column {
                    Text("这次体验怎么样？（1 差 - 5 好）", style = MaterialTheme.typography.bodyMedium)
                    Spacer(Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        (1..5).forEach { v -> Chip("$v", feedback == v) { feedback = v } }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    val id = target.id
                    completeTarget = null
                    scope.launch {
                        try {
                            Repo.suggestionComplete(id, feedback)
                            toast("已记录反馈，排序会随偏好调整")
                            excluded.add(id)
                            refresh++
                        } catch (e: Exception) {
                            toast(e.message ?: "提交失败")
                        }
                    }
                }) { Text("提交") }
            },
            dismissButton = {
                TextButton(onClick = { completeTarget = null }) { Text("取消") }
            }
        )
    }

    if (closeTagVisible) {
        val tags = items.flatMap { it.tags?.split(",") ?: emptyList() }
            .map { it.trim() }.filter { it.isNotBlank() }.distinct()
        AlertDialog(
            onDismissRequest = { closeTagVisible = false },
            title = { Text("关闭哪一类建议？（可随时重新打开）") },
            text = {
                Column {
                    if (tags.isEmpty()) {
                        Text("当前没有可关闭的类别", style = MaterialTheme.typography.bodyMedium)
                    } else {
                        tags.forEach { tag ->
                            Row(
                                Modifier.fillMaxWidth().padding(vertical = 4.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(tag, style = MaterialTheme.typography.bodyLarge)
                                TextButton(onClick = { tagToClose = tag }) { Text("关闭") }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    closeTagVisible = false
                    tagToClose?.let { tag ->
                        scope.launch {
                            try {
                                Repo.closeTag(tag)
                                toast("已关闭「$tag」类建议")
                                tagToClose = null
                                refresh++
                            } catch (e: Exception) {
                                toast(e.message ?: "操作失败")
                            }
                        }
                    }
                }) { Text("完成") }
            }
        )
    }
}

private fun evidenceText(level: String?): String = when (level) {
    "A" -> "指南/综述"
    "B" -> "研究支持"
    else -> "经验性"
}