package org.csu.lightcompanion.app.ui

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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import org.csu.lightcompanion.app.data.PlanReminder
import org.csu.lightcompanion.app.data.PlanRequest
import org.csu.lightcompanion.app.data.Repo
import org.csu.lightcompanion.app.notify.Notifier
import org.csu.lightcompanion.app.notify.PlanCache
import org.csu.lightcompanion.app.notify.ReminderScheduler

@Composable
fun PlansScreen(onClose: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var refresh by remember { mutableIntStateOf(0) }
    var plans by remember { mutableStateOf<List<PlanReminder>>(emptyList()) }
    var error by remember { mutableStateOf<String?>(null) }
    var loading by remember { mutableStateOf(true) }

    var showAdd by remember { mutableStateOf(false) }
    var title by remember { mutableStateOf("") }
    var remindTime by remember { mutableStateOf("19:00") }
    var repeatRule by remember { mutableStateOf("daily") }

    fun afterChange(list: List<PlanReminder>) {
        plans = list
        PlanCache.save(context, list)
        ReminderScheduler.reschedule(context, list)
    }

    LaunchedEffect(refresh) {
        loading = true
        error = null
        try {
            afterChange(Repo.plans())
        } catch (e: Exception) {
            error = e.message ?: "加载失败"
        } finally {
            loading = false
        }
    }

    if (loading && plans.isEmpty()) {
        LoadingBox()
        return
    }
    if (error != null && plans.isEmpty()) {
        ErrorBox(error ?: "", onRetry = { refresh++ })
        return
    }

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(PagePadding),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text("轻计划与提醒", style = MaterialTheme.typography.titleLarge)
            Row {
                TextButton(onClick = { showAdd = true }) { Text("新建") }
                TextButton(onClick = onClose) { Text("关闭") }
            }
        }

        plans.forEach { plan ->
            SectionCard {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text(plan.title ?: "", style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                    Pill(if (plan.enabled) "已开启" else "已暂停")
                }
                Spacer(Modifier.height(4.dp))
                Text(
                    "提醒 ${plan.remindTime ?: "--"} · ${repeatText(plan.repeatRule)} · 上次完成 ${prettyTime(plan.lastDoneAt).ifBlank { "未完成" }}",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.outline
                )
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onClick = {
                        scope.launch {
                            try {
                                Repo.planDone(plan.id)
                                Toast.makeText(context, "已打卡", Toast.LENGTH_SHORT).show()
                                refresh++
                            } catch (e: Exception) {
                                Toast.makeText(context, e.message ?: "操作失败", Toast.LENGTH_SHORT).show()
                            }
                        }
                    }) { Text("打卡") }
                    OutlinedButton(onClick = {
                        scope.launch {
                            try {
                                Repo.updatePlan(
                                    plan.id,
                                    PlanRequest(
                                        title = plan.title ?: "",
                                        type = plan.type,
                                        remindTime = plan.remindTime,
                                        repeatRule = plan.repeatRule,
                                        enabled = !plan.enabled
                                    )
                                )
                                refresh++
                            } catch (e: Exception) {
                                Toast.makeText(context, e.message ?: "操作失败", Toast.LENGTH_SHORT).show()
                            }
                        }
                    }) { Text(if (plan.enabled) "暂停" else "恢复") }
                    OutlinedButton(onClick = {
                        scope.launch {
                            try {
                                Repo.deletePlan(plan.id)
                                refresh++
                            } catch (e: Exception) {
                                Toast.makeText(context, e.message ?: "操作失败", Toast.LENGTH_SHORT).show()
                            }
                        }
                    }) { Text("删除") }
                }
            }
        }

        if (plans.isEmpty()) {
            SectionCard { Text("还没有轻计划。选一个微行动，安排到具体时间。") }
        }

        Button(onClick = { refresh++ }, modifier = Modifier.fillMaxWidth()) { Text("刷新到期提醒") }
        Button(
            onClick = {
                scope.launch {
                    runCatching {
                        val due = Repo.plansDue()
                        if (due.isEmpty()) {
                            Toast.makeText(context, "当前没有到期未打卡的计划", Toast.LENGTH_SHORT).show()
                        } else {
                            Notifier.notifyPlans(context, due)
                            Toast.makeText(context, "已发送 ${due.size} 条提醒", Toast.LENGTH_SHORT).show()
                        }
                    }.onFailure {
                        Toast.makeText(context, it.message ?: "获取失败", Toast.LENGTH_SHORT).show()
                    }
                }
            },
            modifier = Modifier.fillMaxWidth()
        ) { Text("检查到期并立即提醒") }
        Spacer(Modifier.height(16.dp))
    }

    if (showAdd) {
        AlertDialog(
            onDismissRequest = { showAdd = false },
            title = { Text("新建轻计划") },
            text = {
                Column {
                    OutlinedTextField(
                        value = title,
                        onValueChange = { title = it },
                        label = { Text("计划标题，如 晚饭后散步 15 分钟") },
                        modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(Modifier.height(8.dp))
                    OutlinedTextField(
                        value = remindTime,
                        onValueChange = { remindTime = it },
                        label = { Text("提醒时间 HH:mm") },
                        modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(Modifier.height(8.dp))
                    Text("重复", style = MaterialTheme.typography.bodyMedium)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf("none" to "不重复", "daily" to "每天", "weekly" to "每周").forEach { (v, label) ->
                            Chip(label, repeatRule == v) { repeatRule = v }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    val t = title.trim()
                    if (t.isEmpty()) return@TextButton
                    scope.launch {
                        try {
                            Repo.createPlan(PlanRequest(title = t, type = "custom", remindTime = remindTime, repeatRule = repeatRule, enabled = true))
                            showAdd = false
                            title = ""
                            refresh++
                        } catch (e: Exception) {
                            Toast.makeText(context, e.message ?: "创建失败", Toast.LENGTH_SHORT).show()
                        }
                    }
                }) { Text("创建") }
            },
            dismissButton = {
                TextButton(onClick = { showAdd = false }) { Text("取消") }
            }
        )
    }
}

private fun repeatText(rule: String?): String = when (rule) {
    "daily" -> "每天"
    "weekly" -> "每周"
    else -> "不重复"
}