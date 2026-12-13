package org.csu.lightcompanion.app.ui

import java.util.Locale
import java.util.Date
import java.text.SimpleDateFormat
import org.csu.lightcompanion.app.data.ActivityRequest
import kotlinx.coroutines.launch
import androidx.compose.ui.platform.LocalContext
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.AlertDialog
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
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import org.csu.lightcompanion.app.data.DayTimeline
import org.csu.lightcompanion.app.data.Repo
import org.csu.lightcompanion.app.data.WeekData

@Composable
fun TimelineScreen() {
    var refresh by remember { mutableIntStateOf(0) }
    var weekMode by remember { mutableStateOf(false) }
    var day by remember { mutableStateOf<DayTimeline?>(null) }
    var week by remember { mutableStateOf<WeekData?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    var loading by remember { mutableStateOf(true) }

    LaunchedEffect(refresh) {
        loading = true
        error = null
        try {
            day = Repo.timelineDay()
            week = Repo.timelineWeek()
        } catch (e: Exception) {
            error = e.message ?: "加载失败"
        } finally {
            loading = false
        }
    }

    if (loading && day == null && week == null) {
        LoadingBox()
        return
    }
    if (error != null && day == null && week == null) {
        ErrorBox(error ?: "", onRetry = { refresh++ })
        return
    }

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(PagePadding),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text("时间线", style = MaterialTheme.typography.titleLarge)
            TextButton(onClick = { refresh++ }) { Text("刷新") }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Chip("今天", !weekMode) { weekMode = false }
            Chip("本周回顾", weekMode) { weekMode = true }
        }
        if (weekMode) {
            WeekSection(week)
        } else {
            DaySection(day, onChanged = { refresh++ })
        }
        Spacer(Modifier.height(16.dp))
    }
}

@Composable
private fun DaySection(day: DayTimeline?, onChanged: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var showAdd by remember { mutableStateOf(false) }
    var actType by remember { mutableStateOf("散步") }
    var actMinutes by remember { mutableStateOf("15") }
    var beforeState by remember { mutableStateOf(3) }
    var afterState by remember { mutableStateOf(3) }
    if (day == null) {
        SectionCard { Text("暂无今日时间线数据") }
        return
    }
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        if (!day.insufficient.isNullOrBlank()) {
            SectionCard(title = "数据还不够") { Text(day.insufficient ?: "") }
        }

        SectionCard(title = "今日状态分") {
            val score = day.score
            if (score == null) {
                Text("还没有算出状态分，先做一次 10 秒记录。")
            } else {
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.Bottom
                ) {
                    Text(fmt1(score.totalScore), style = MaterialTheme.typography.headlineMedium)
                    Text(
                        "完整度 ${(((score.completeness ?: 0.0) * 100).toInt())}%",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.outline
                    )
                }
                Spacer(Modifier.height(6.dp))
                ScoreBar("睡眠恢复", score.sleepScore, null)
                ScoreBar("日间活动", score.activityScore, null)
                ScoreBar("情绪精力", score.moodScore, null)
                ScoreBar("身体信号", score.bodyScore, null)
            }
        }

        SectionCard(title = "状态记录") {
            if (day.checkins.isEmpty()) {
                Text("今天还没有记录。点「今日」页的 10 秒记录。")
            } else {
                day.checkins.forEach { item ->
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(
                                listOfNotNull(
                                    prettyTime(item.checkedAt),
                                    item.mood,
                                    item.energy?.let { "精力 $it/5" },
                                    item.fatigue?.let { "疲劳 $it/5" },
                                    item.sleepFeeling
                                ).joinToString(" · "),
                                style = MaterialTheme.typography.bodyLarge
                            )
                            val extra = listOfNotNull(
                                item.bodySignals?.takeIf { it.isNotBlank() }?.let { "身体：$it" },
                                item.note?.takeIf { it.isNotBlank() }
                            ).joinToString("；")
                            if (extra.isNotBlank()) {
                                Text(extra, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.outline)
                            }
                        }
                        TextButton(onClick = {
                            scope.launch {
                                runCatching { Repo.deleteCheckin(item.id) }
                                    .onSuccess { onChanged() }
                                    .onFailure { Toast.makeText(context, it.message ?: "删除失败", Toast.LENGTH_SHORT).show() }
                            }
                        }) { Text("删除") }
                    }
                    Spacer(Modifier.height(8.dp))
                }
            }
        }

        SectionCard(title = "活动记录") {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                TextButton(onClick = { showAdd = true }) { Text("记录活动") }
            }
            if (day.activities.isEmpty()) {
                Text("今天还没有活动记录。")
            } else {
                day.activities.forEach { item ->
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(
                                listOfNotNull(
                                    item.activityType,
                                    item.durationMinutes?.let { "$it 分钟" },
                                    prettyTime(item.startTime)
                                ).joinToString(" · "),
                                style = MaterialTheme.typography.bodyLarge
                            )
                            if (item.beforeState != null || item.afterState != null) {
                                Text(
                                    "前后状态 ${item.beforeState ?: "-"} -> ${item.afterState ?: "-"}",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.outline
                                )
                            }
                        }
                        TextButton(onClick = {
                            val aid = item.id ?: return@TextButton
                            scope.launch {
                                runCatching { Repo.deleteActivity(aid) }
                                    .onSuccess { onChanged() }
                                    .onFailure { Toast.makeText(context, it.message ?: "删除失败", Toast.LENGTH_SHORT).show() }
                            }
                        }) { Text("删除") }
                    }
                    Spacer(Modifier.height(8.dp))
                }
            }
        }

        SectionCard(title = "建议互动") {
            if (day.suggestionEvents.isEmpty()) {
                Text("今天还没有采纳或跳过建议。")
            } else {
                day.suggestionEvents.forEach { event ->
                    Text(
                        listOfNotNull(
                            prettyTime(event.shownAt),
                            actionText(event.action),
                            event.feedback?.let { "反馈 $it/5" }
                        ).joinToString(" · "),
                        style = MaterialTheme.typography.bodyLarge
                    )
                    Spacer(Modifier.height(6.dp))
                }
            }
        }

        if (day.deviceSummary.isNotEmpty()) {
            SectionCard(title = "手表数据摘要") {
                day.deviceSummary.forEach { (metric, summary) ->
                    Text(
                        "${metricText(metric)}：${fmt1(summary.value)}（来源 ${summary.source ?: "-"}，${summary.count} 条）",
                        style = MaterialTheme.typography.bodyLarge
                    )
                    Spacer(Modifier.height(4.dp))
                }
            }
        }
    }

    if (showAdd) {
        AlertDialog(
            onDismissRequest = { showAdd = false },
            title = { Text("记录一次活动") },
            text = {
                Column {
                    OutlinedTextField(
                        value = actType,
                        onValueChange = { actType = it },
                        label = { Text("做了什么，如 午后散步") },
                        modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(Modifier.height(8.dp))
                    OutlinedTextField(
                        value = actMinutes,
                        onValueChange = { actMinutes = it },
                        label = { Text("时长（分钟）") },
                        modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(Modifier.height(8.dp))
                    Text("活动前状态", style = MaterialTheme.typography.bodyMedium)
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        (1..5).forEach { v -> Chip("$v", beforeState == v) { beforeState = v } }
                    }
                    Spacer(Modifier.height(8.dp))
                    Text("活动后状态", style = MaterialTheme.typography.bodyMedium)
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        (1..5).forEach { v -> Chip("$v", afterState == v) { afterState = v } }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    val t = actType.trim()
                    if (t.isEmpty()) return@TextButton
                    val m = actMinutes.toIntOrNull() ?: 15
                    scope.launch {
                        try {
                            Repo.createActivity(
                                ActivityRequest(
                                    activityType = t,
                                    // 后端 Jackson 按 ISO-8601 解析 LocalDateTime，必须是 T 分隔
                                    startTime = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss", Locale.CHINA).format(Date()),
                                    durationMinutes = m,
                                    beforeState = beforeState,
                                    afterState = afterState
                                )
                            )
                            showAdd = false
                            onChanged()
                        } catch (e: Exception) {
                            Toast.makeText(context, e.message ?: "创建失败", Toast.LENGTH_SHORT).show()
                        }
                    }
                }) { Text("保存") }
            },
            dismissButton = {
                TextButton(onClick = { showAdd = false }) { Text("取消") }
            }
        )
    }
}

@Composable
private fun WeekSection(week: WeekData?) {
    if (week == null) {
        SectionCard { Text("暂无周回顾数据") }
        return
    }
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        SectionCard(title = "本周概览") {
            Text(
                "${week.start ?: ""} 至 ${week.end ?: ""}",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.outline
            )
            Spacer(Modifier.height(6.dp))
            if (week.scores.isEmpty()) {
                Text("本周还没有状态分记录。")
            } else {
                week.scores.forEach { score ->
                    Row(
                        Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(score.scoreDate ?: "-", style = MaterialTheme.typography.bodyLarge)
                        Text(
                            "${fmt1(score.totalScore)} 分",
                            style = MaterialTheme.typography.bodyLarge
                        )
                    }
                    Spacer(Modifier.height(6.dp))
                }
            }
        }

        if (!week.insufficient.isNullOrBlank()) {
            SectionCard(title = "样本说明") { Text(week.insufficient ?: "") }
        }

        SectionCard(title = "可观察到的规律") {
            if (week.observations.isEmpty()) {
                Text("同类活动累计不足 3 次时，不给出规律结论。")
            } else {
                week.observations.forEach { obs ->
                    Text(
                        "${obs.activityType ?: "活动"}：${obs.conclusion ?: "暂无结论"}",
                        style = MaterialTheme.typography.bodyLarge
                    )
                    Text(
                        "样本 ${obs.sampleSize} 次 · 能量变化 ${fmt1(obs.avgEnergyChange)}" +
                            (obs.confounders?.takeIf { it.isNotBlank() }?.let { " · 干扰因素：$it" } ?: ""),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.outline
                    )
                    Spacer(Modifier.height(8.dp))
                }
            }
            Spacer(Modifier.height(4.dp))
            Text(
                "相关不等于因果，AI 生成、仅供参考",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.outline
            )
        }
    }
}

private fun actionText(action: String?): String = when (action) {
    "selected" -> "选择尝试"
    "skip" -> "换一批"
    "not_suitable" -> "不适合我"
    "complete" -> "已完成"
    "closed" -> "关闭此类"
    else -> action ?: "互动"
}

private fun metricText(metric: String): String = when (metric.lowercase()) {
    "steps" -> "步数"
    "sleep_hours" -> "睡眠时长"
    "heart_rate" -> "心率"
    else -> metric
}