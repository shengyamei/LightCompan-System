package org.csu.lightcompanion.app.ui

import org.csu.lightcompanion.app.data.OfflineQueue
import org.csu.lightcompanion.app.data.JsonCache
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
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
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.csu.lightcompanion.app.data.MeResult
import org.csu.lightcompanion.app.data.Repo
import org.csu.lightcompanion.app.data.TodayStatus
import org.csu.lightcompanion.app.notify.PlanCache
import org.csu.lightcompanion.app.notify.ReminderScheduler
import org.csu.lightcompanion.app.ui.theme.Ink
import org.csu.lightcompanion.app.ui.theme.InkSoft
import org.csu.lightcompanion.app.ui.theme.PaperWhite
import org.csu.lightcompanion.app.ui.theme.Terracotta
import org.csu.lightcompanion.app.ui.theme.bandAccent
import org.csu.lightcompanion.app.ui.theme.bandTape
import androidx.compose.ui.platform.LocalContext

@Composable
fun TodayScreen(onRecord: () -> Unit, onPlans: () -> Unit, onLogout: () -> Unit) {
    val context = LocalContext.current
    var refresh by remember { mutableIntStateOf(0) }
    var status by remember { mutableStateOf<TodayStatus?>(null) }
    var me by remember { mutableStateOf<MeResult?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    var offlineNote by remember { mutableStateOf<String?>(null) }
    var flushed by remember { mutableIntStateOf(0) }

    LaunchedEffect(refresh) {
        error = null
        flushed = runCatching { OfflineQueue.flush(context) }.getOrDefault(0)
        try {
            status = Repo.scoreToday()
            me = Repo.me()
            JsonCache.save(context, "today", status)
            offlineNote = null
            runCatching {
                val plans = Repo.plans()
                PlanCache.save(context, plans)
                ReminderScheduler.reschedule(context, plans)
            }
        } catch (e: Exception) {
            val cached = JsonCache.load(context, "today", TodayStatus::class.java)
            if (cached != null) {
                status = cached
                offlineNote = "离线数据 · 更新于 " + (JsonCache.savedAt(context, "today") ?: "上次") + "，恢复网络后请点刷新"
            } else {
                error = e.message ?: "加载失败"
            }
        }
    }

    if (error != null && status == null) {
        ErrorBox(error ?: "", onRetry = { refresh++ })
        return
    }
    if (status == null) {
        LoadingBox()
        return
    }

    val s = status!!
    val accent = bandAccent(s.band)
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(PagePadding),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Column {
                Text("今日状态", style = MaterialTheme.typography.titleLarge)
                Text(
                    listOfNotNull(me?.nickname?.ifBlank { me?.account }, prettyTime(s.date), s.baselineVersion).joinToString(" · "),
                    style = MaterialTheme.typography.bodyMedium,
                    color = InkSoft
                )
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                DemoBadge(me?.demo == true)
                TextButton(onClick = { refresh++ }) { Text("刷新", color = Terracotta) }
            }
        }

        if (flushed > 0) {
            SectionCard {
                Text("已补传 $flushed 条离线记录", style = MaterialTheme.typography.bodyMedium)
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

        // ===== 今日手账页：大分数 + 荧光笔维度 =====
        PaperCard(tapeColor = bandTape(s.band)) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Column {
                    Text("今日心情分", style = MaterialTheme.typography.bodyMedium, color = InkSoft)
                    Row(verticalAlignment = Alignment.Bottom) {
                        Text(
                            fmt1(s.totalScore),
                            style = MaterialTheme.typography.headlineLarge.copy(fontSize = 52.sp, lineHeight = 56.sp),
                            color = accent
                        )
                        Text(
                            " / 100",
                            style = MaterialTheme.typography.bodyMedium,
                            color = InkSoft,
                            modifier = Modifier.padding(bottom = 9.dp)
                        )
                    }
                    Text("总分 / 100", style = MaterialTheme.typography.bodyMedium, color = InkSoft)
                }
                Column(horizontalAlignment = Alignment.End) {
                    Pill(
                        s.band ?: "暂无档位",
                        PaperWhite,
                        accent
                    )
                    Spacer(Modifier.height(6.dp))
                    Text(
                        "完整度 ${(s.completeness * 100).toInt()}%",
                        style = MaterialTheme.typography.bodyMedium,
                        color = InkSoft
                    )
                }
            }
            Spacer(Modifier.height(10.dp))
            val weightOf: (String) -> Double? = { dim ->
                s.factors.firstOrNull { it.dimension == dim }?.weight
            }
            ScoreBar("睡眠恢复", s.sleepScore, weightOf("睡眠恢复"))
            ScoreBar("日间活动", s.activityScore, weightOf("日间活动"))
            ScoreBar("情绪精力", s.moodScore, weightOf("情绪精力"))
            ScoreBar("身体信号", s.bodyScore, weightOf("身体信号"))
            if (s.insufficient) {
                Spacer(Modifier.height(6.dp))
                Text(
                    "数据不足：部分维度按剩余权重归一化，结果仅供参考",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.error
                )
            }
        }

        SectionCard(title = "为什么是这个结论") {
            Text(s.explanation ?: "暂无解释文案", style = MaterialTheme.typography.bodyLarge)
            Spacer(Modifier.height(8.dp))
            Text(
                "AI 生成、仅供参考；不作为医学评估",
                style = MaterialTheme.typography.bodyMedium,
                color = InkSoft
            )
            if (s.baseline != null) {
                Spacer(Modifier.height(4.dp))
                Text(
                    "个人基线 ${fmt1(s.baseline)}（${s.baselineVersion ?: "general"}）",
                    style = MaterialTheme.typography.bodyMedium,
                    color = InkSoft
                )
            }
        }

        Row(horizontalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.fillMaxWidth()) {
            Button(
                onClick = onRecord,
                shape = RoundedCornerShape(8.dp),
                colors = ButtonDefaults.buttonColors(containerColor = Terracotta),
                modifier = Modifier.weight(1f).height(52.dp)
            ) { Text("10 秒记录") }
            OutlinedButton(
                onClick = onPlans,
                shape = RoundedCornerShape(8.dp),
                border = BorderStroke(1.dp, Ink.copy(alpha = 0.45f)),
                modifier = Modifier.weight(1f).height(52.dp)
            ) { Text("我的计划") }
        }

        Text(
            "数据来源：穿戴导入 + 主动反馈；红牌场景优先展示求助入口",
            style = MaterialTheme.typography.bodyMedium,
            color = InkSoft,
            modifier = Modifier.padding(bottom = 8.dp)
        )
    }
}
