package org.csu.lightcompanion.app.notify

import java.util.Locale
import org.csu.lightcompanion.app.data.TodayStatus
import org.csu.lightcompanion.app.data.JsonCache
import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.app.NotificationCompat
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken
import org.csu.lightcompanion.app.MainActivity
import org.csu.lightcompanion.app.data.PlanReminder
import java.util.Calendar

/** 优先精确闹钟；无精确权限时退化为普通闹钟（Android 12+ 需 SCHEDULE_EXACT_ALARM） */
private fun setAlarmCompat(manager: AlarmManager, triggerAt: Long, operation: PendingIntent) {
    val exact = Build.VERSION.SDK_INT < Build.VERSION_CODES.S || manager.canScheduleExactAlarms()
    try {
        if (exact) {
            manager.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAt, operation)
        } else {
            manager.set(AlarmManager.RTC_WAKEUP, triggerAt, operation)
        }
    } catch (e: SecurityException) {
        runCatching { manager.set(AlarmManager.RTC_WAKEUP, triggerAt, operation) }
    }
}

/** 通知渠道与消息发送（含手表镜像提示：本机通知 + 手机端入口） */
object Notifier {

    private const val CHANNEL_REMINDER = "lc_reminder"
    private const val CHANNEL_PLAN = "lc_plan"

    fun ensureChannel(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        manager.createNotificationChannel(
            NotificationChannel(CHANNEL_REMINDER, "轻伴提醒", NotificationManager.IMPORTANCE_DEFAULT).apply {
                description = "状态提醒与安全提示"
            }
        )
        manager.createNotificationChannel(
            NotificationChannel(CHANNEL_PLAN, "计划提醒", NotificationManager.IMPORTANCE_HIGH).apply {
                description = "轻计划到点提醒"
            }
        )
    }

    private fun openApp(context: Context): PendingIntent {
        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        return PendingIntent.getActivity(
            context, 0, intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    /** 「去打卡」：直接打开到 10 秒记录页（通知快捷入口） */
    private fun openRecord(context: Context): PendingIntent {
        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra("open", "record")
        }
        return PendingIntent.getActivity(
            context, 1, intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    fun notifyText(context: Context, title: String, text: String, id: Int = 1000) {
        ensureChannel(context)
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val notification = NotificationCompat.Builder(context, CHANNEL_REMINDER)
            .setSmallIcon(android.R.drawable.ic_dialog_info)
            .setContentTitle(title)
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setAutoCancel(true)
            .setContentIntent(openApp(context))
            .build()
        runCatching { manager.notify(id, notification) }
    }

    /** 到期计划一次性推送（最多 3 条，避免打扰） */
    fun notifyPlans(context: Context, plans: List<PlanReminder>) {
        plans.take(3).forEach { notifyDue(context, it.id, it.title ?: "轻计划") }
    }

    /**
     * 单条到期提醒：正文带今日状态摘要（手表的通知页也能看到），
     * 并提供「稍后 10 分钟」「去打卡」两个动作。
     */
    fun notifyDue(context: Context, planId: Long, title: String) {
        ensureChannel(context)
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val noticeId = (3000 + planId).toInt()
        val head = statusSummary(context)
        val text = buildString {
            if (!head.isNullOrBlank()) append(head).append(" · ")
            append("到点啦：").append(title).append("，完成后回来打卡")
        }
        val snooze = PendingIntent.getBroadcast(
            context, 2600 + planId.toInt(),
            Intent(context, SnoozeReceiver::class.java).apply {
                putExtra("planId", planId)
                putExtra("title", title)
                putExtra("noticeId", noticeId)
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val notification = NotificationCompat.Builder(context, CHANNEL_PLAN)
            .setSmallIcon(android.R.drawable.ic_dialog_info)
            .setContentTitle("轻伴 · 计划提醒")
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setAutoCancel(true)
            .setContentIntent(openApp(context))
            .addAction(0, "稍后 10 分钟", snooze)
            .addAction(0, "去打卡", openRecord(context))
            .build()
        runCatching { manager.notify(noticeId, notification) }
    }

    /** 通知上的「稍后」：10 分钟后再提醒一次 */
    fun notifyLater(context: Context, planId: Long, title: String, delayMs: Long) {
        val manager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val triggerAt = System.currentTimeMillis() + delayMs
        val operation = PendingIntent.getBroadcast(
            context, 2600 + planId.toInt(),
            Intent(context, ReminderReceiver::class.java).apply {
                putExtra("planId", planId)
                putExtra("title", title)
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        setAlarmCompat(manager, triggerAt, operation)
    }

    /** 今日状态摘要（读本地缓存），让通知本身成为当天状态的镜像 */
    private fun statusSummary(context: Context): String? {
        val cached = runCatching { JsonCache.load(context, "today", TodayStatus::class.java) }.getOrNull()
            ?: return null
        val total = cached.totalScore ?: return null
        val score = String.format(Locale.CHINA, "%.0f", total)
        val band = cached.band?.takeIf { it.isNotBlank() } ?: return "今日状态 " + score + " 分"
        return "今日状态 " + score + " 分 · " + band
    }
}

/** 计划本地缓存：断网时仍能按时间提醒 */
object PlanCache {

    private const val SP = "lc_plans"
    private const val KEY = "plans_json"
    private val gson = Gson()

    private fun sp(context: Context) =
        context.applicationContext.getSharedPreferences(SP, Context.MODE_PRIVATE)

    fun save(context: Context, plans: List<PlanReminder>) {
        runCatching { sp(context).edit().putString(KEY, gson.toJson(plans)).apply() }
    }

    fun load(context: Context): List<PlanReminder> {
        val raw = sp(context).getString(KEY, null) ?: return emptyList()
        return runCatching {
            val type = object : TypeToken<List<PlanReminder>>() {}.type
            gson.fromJson<List<PlanReminder>>(raw, type) ?: emptyList()
        }.getOrDefault(emptyList())
    }
}

/** 本地闹钟：为每个启用的计划排下一次提醒 */
object ReminderScheduler {

    fun reschedule(context: Context, plans: List<PlanReminder>) {
        val manager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        plans.forEach { cancel(context, manager, it.id) }
        plans.filter { it.enabled && !it.remindTime.isNullOrBlank() }
            .forEach { schedule(context, manager, it) }
    }

    private fun pending(context: Context, planId: Long, title: String): PendingIntent {
        val intent = Intent(context, ReminderReceiver::class.java).apply {
            putExtra("planId", planId)
            putExtra("title", title)
        }
        return PendingIntent.getBroadcast(
            context, planId.toInt(), intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    private fun cancel(context: Context, manager: AlarmManager, planId: Long) {
        runCatching { manager.cancel(pending(context, planId, "")) }
    }

    private fun schedule(context: Context, manager: AlarmManager, plan: PlanReminder) {
        val triggerAt = nextTrigger(plan.remindTime, plan.repeatRule) ?: return
        val operation = pending(context, plan.id, plan.title ?: "轻计划")
        setAlarmCompat(manager, triggerAt, operation)
    }

    /** HH:mm -> 下一次触发的毫秒时间戳 */
    private fun nextTrigger(remindTime: String?, rule: String?): Long? {
        if (remindTime.isNullOrBlank()) return null
        val parts = remindTime.trim().split(":")
        val hour = parts.getOrNull(0)?.trim()?.toIntOrNull() ?: return null
        val minute = parts.getOrNull(1)?.trim()?.toIntOrNull() ?: 0
        if (hour !in 0..23 || minute !in 0..59) return null
        val calendar = Calendar.getInstance()
        calendar.set(Calendar.HOUR_OF_DAY, hour)
        calendar.set(Calendar.MINUTE, minute)
        calendar.set(Calendar.SECOND, 0)
        calendar.set(Calendar.MILLISECOND, 0)
        if (calendar.timeInMillis <= System.currentTimeMillis()) {
            calendar.add(Calendar.DAY_OF_YEAR, if (rule == "weekly") 7 else 1)
        }
        return calendar.timeInMillis
    }
}

/** 闹钟触发：发通知并重排下一次 */
class ReminderReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val title = intent.getStringExtra("title") ?: "轻计划"
        val planId = intent.getLongExtra("planId", 0L)
        Notifier.notifyDue(context, planId, title)
        ReminderScheduler.reschedule(context, PlanCache.load(context))
    }
}

/** 开机/应用更新后恢复闹钟 */
class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        Notifier.ensureChannel(context)
        ReminderScheduler.reschedule(context, PlanCache.load(context))
    }
}

/** 通知上的「稍后 10 分钟」：关掉当前通知，10 分钟后重新提醒 */
class SnoozeReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val planId = intent.getLongExtra("planId", 0L)
        val title = intent.getStringExtra("title") ?: "轻计划"
        val noticeId = intent.getIntExtra("noticeId", 2000)
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        runCatching { manager.cancel(noticeId) }
        Notifier.notifyLater(context, planId, title, 10 * 60 * 1000L)
    }
}