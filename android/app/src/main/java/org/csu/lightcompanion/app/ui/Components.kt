package org.csu.lightcompanion.app.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import org.csu.lightcompanion.app.ui.theme.ActivityOrange
import org.csu.lightcompanion.app.ui.theme.BodyGreen
import org.csu.lightcompanion.app.ui.theme.Ink
import org.csu.lightcompanion.app.ui.theme.MoodPurple
import org.csu.lightcompanion.app.ui.theme.SleepBlue
import org.csu.lightcompanion.app.ui.theme.TapeButter
import org.csu.lightcompanion.app.ui.theme.Terracotta
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** 分数格式化：保留 1 位小数 */
fun fmt1(value: Double?): String =
    if (value == null) "--" else String.format(Locale.CHINA, "%.1f", value)

/** 服务端时间可能是 ISO（2026-12-11T23:39:15.627）或空格分隔，统一成可读形式 */
fun prettyTime(raw: String?): String {
    if (raw.isNullOrBlank()) return ""
    val cleaned = raw.replace('T', ' ')
    val dot = cleaned.indexOf('.')
    val base = if (dot > 0) cleaned.substring(0, dot) else cleaned
    return if (base.length >= 16) base.substring(0, 16) else base
}

fun todayIso(): String = SimpleDateFormat("yyyy-MM-dd", Locale.CHINA).format(Date())

/** 维度对应的荧光笔色 */
fun dimensionColor(label: String): Color = when {
    label.contains("睡眠") -> SleepBlue
    label.contains("活动") -> ActivityOrange
    label.contains("情绪") -> MoodPurple
    label.contains("身体") -> BodyGreen
    else -> Terracotta
}

/** 手账虚线描边 */
fun Modifier.paperDashedBorder(
    color: Color,
    corner: Dp,
    strokeWidth: Dp = 1.2.dp,
    dash: Dp = 6.dp,
    gap: Dp = 4.5.dp
): Modifier = drawBehind {
    val stroke = Stroke(
        width = strokeWidth.toPx(),
        pathEffect = PathEffect.dashPathEffect(floatArrayOf(dash.toPx(), gap.toPx()))
    )
    val inset = strokeWidth.toPx() / 2f
    drawRoundRect(
        color = color,
        topLeft = Offset(inset, inset),
        size = Size(size.width - strokeWidth.toPx(), size.height - strokeWidth.toPx()),
        cornerRadius = CornerRadius(corner.toPx(), corner.toPx()),
        style = stroke
    )
}

/** 手账纸片卡片：纸白底 + 虚线描边 + 右上角斜贴的纸胶带 */
@Composable
fun PaperCard(
    modifier: Modifier = Modifier,
    tapeColor: Color = TapeButter,
    content: @Composable ColumnScope.() -> Unit
) {
    val scheme = MaterialTheme.colorScheme
    Box(modifier.fillMaxWidth()) {
        Column(
            Modifier
                .fillMaxWidth()
                .shadow(1.5.dp, RoundedCornerShape(10.dp))
                .background(scheme.surface, RoundedCornerShape(10.dp))
                .paperDashedBorder(scheme.outlineVariant, 10.dp)
                .padding(horizontal = 18.dp, vertical = 16.dp)
        ) {
            content()
        }
        // 纸胶带
        Box(
            Modifier
                .align(Alignment.TopEnd)
                .offset(x = (-18).dp, y = (-7).dp)
                .rotate(-5f)
                .width(62.dp)
                .height(16.dp)
                .background(tapeColor.copy(alpha = 0.6f), RoundedCornerShape(1.dp))
        )
    }
}

/** 大纸片卡片容器，可带标题 */
@Composable
fun SectionCard(
    modifier: Modifier = Modifier,
    title: String? = null,
    tapeColor: Color = TapeButter,
    content: @Composable ColumnScope.() -> Unit
) {
    PaperCard(modifier = modifier, tapeColor = tapeColor) {
        if (!title.isNullOrBlank()) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("✎", color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.titleMedium)
                Spacer(Modifier.width(6.dp))
                Text(title, style = MaterialTheme.typography.titleMedium)
            }
            Spacer(Modifier.height(10.dp))
        }
        content()
    }
}

/** 快捷选项 chip（点击切换）：和纸胶带质感 */
@Composable
fun Chip(label: String, selected: Boolean, onClick: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    Box(
        Modifier
            .rotate(if (selected) -1.2f else 0f)
            .shadow(if (selected) 1.dp else 0.dp, RoundedCornerShape(4.dp))
            .background(
                if (selected) scheme.primary.copy(alpha = 0.88f) else scheme.secondaryContainer.copy(alpha = 0.6f),
                RoundedCornerShape(4.dp)
            )
            .clickable { onClick() }
            .padding(horizontal = 14.dp, vertical = 8.dp)
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            color = if (selected) scheme.onPrimary else scheme.onSurface
        )
    }
}

/** 标签：印章/贴纸样式（细描边） */
@Composable
fun Pill(
    text: String,
    color: Color = MaterialTheme.colorScheme.secondaryContainer,
    contentColor: Color? = null
) {
    Surface(
        shape = RoundedCornerShape(4.dp),
        color = color,
        border = BorderStroke(1.dp, (contentColor ?: Ink).copy(alpha = 0.35f))
    ) {
        Text(
            text = text,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.Medium,
            color = contentColor ?: MaterialTheme.colorScheme.onSurface
        )
    }
}

@Composable
fun DemoBadge(demo: Boolean) {
    if (demo) {
        Pill("演示数据", MaterialTheme.colorScheme.tertiaryContainer, MaterialTheme.colorScheme.onTertiaryContainer)
    }
}

@Composable
fun LoadingBox() {
    Column(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
        Spacer(Modifier.height(12.dp))
        Text("加载中…", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.outline)
    }
}

@Composable
fun ErrorBox(message: String, onRetry: () -> Unit) {
    Column(
        modifier = Modifier.fillMaxSize().padding(24.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text("加载失败", style = MaterialTheme.typography.titleMedium)
        Spacer(Modifier.height(8.dp))
        Text(message, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.outline)
        Spacer(Modifier.height(8.dp))
        TextButton(onClick = onRetry) { Text("重试") }
    }
}

/** 维度条：荧光笔划线效果（分数 0-100 + 权重） */
@Composable
fun ScoreBar(label: String, score: Double?, weight: Double?) {
    val value = ((score ?: 0.0) / 100.0).coerceIn(0.0, 1.0).toFloat()
    val barColor = dimensionColor(label)
    val scheme = MaterialTheme.colorScheme
    Column(Modifier.padding(vertical = 7.dp)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    Modifier.size(7.dp).background(barColor, RoundedCornerShape(1.dp))
                )
                Spacer(Modifier.width(7.dp))
                Text(label, style = MaterialTheme.typography.bodyMedium)
            }
            Text(
                buildString {
                    append(fmt1(score))
                    if (weight != null && weight > 0) append(" · 权重 ").append((weight * 100).toInt()).append("%")
                },
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.SemiBold,
                color = scheme.onSurface
            )
        }
        Spacer(Modifier.height(6.dp))
        LinearProgressIndicator(
            progress = { value },
            modifier = Modifier.fillMaxWidth().height(10.dp),
            color = barColor.copy(alpha = 0.75f),
            trackColor = barColor.copy(alpha = 0.18f),
            strokeCap = StrokeCap.Square
        )
    }
}

/** 页面统一内边距 */
val PagePadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp)
