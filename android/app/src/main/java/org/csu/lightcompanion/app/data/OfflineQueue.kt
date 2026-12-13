package org.csu.lightcompanion.app.data

import android.content.Context
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken

/**
 * 离线记录队列：断网时先把 10 秒记录存在本地，恢复网络后按顺序补传。
 * 上传失败（仍是网络问题）就保留，下次刷新再试。
 */
object OfflineQueue {

    private const val SP = "lc_offline"
    private const val KEY = "pending_checkins"
    private val gson = Gson()

    private fun sp(context: Context) =
        context.applicationContext.getSharedPreferences(SP, Context.MODE_PRIVATE)

    fun pending(context: Context): List<CheckinRequest> {
        val raw = sp(context).getString(KEY, null) ?: return emptyList()
        return runCatching {
            val type = object : TypeToken<List<CheckinRequest>>() {}.type
            gson.fromJson<List<CheckinRequest>>(raw, type) ?: emptyList()
        }.getOrDefault(emptyList())
    }

    fun size(context: Context): Int = pending(context).size

    fun enqueue(context: Context, req: CheckinRequest) {
        val list = pending(context) + req
        runCatching { sp(context).edit().putString(KEY, gson.toJson(list)).apply() }
    }

    private fun replace(context: Context, list: List<CheckinRequest>) {
        runCatching { sp(context).edit().putString(KEY, gson.toJson(list)).apply() }
    }

    /** 依次补传，返回成功条数；中途失败则保留剩余待传 */
    suspend fun flush(context: Context): Int {
        val list = pending(context)
        if (list.isEmpty()) return 0
        var done = 0
        var rest: List<CheckinRequest> = emptyList()
        for ((index, item) in list.withIndex()) {
            val ok = runCatching { Repo.createCheckin(item) }.isSuccess
            if (ok) {
                done++
            } else {
                rest = list.subList(index, list.size)
                break
            }
        }
        replace(context, rest)
        return done
    }
}