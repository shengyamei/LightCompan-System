package org.csu.lightcompanion.app.data

import android.content.Context
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * 断网只读缓存：把最近一次成功拉取的数据留在本地。
 * 网络不可用时页面展示缓存，并标注"离线数据 · 更新于 xx"。
 */
object JsonCache {

    private const val SP = "lc_cache"
    private val gson = Gson()

    private fun sp(context: Context) =
        context.applicationContext.getSharedPreferences(SP, Context.MODE_PRIVATE)

    fun save(context: Context, key: String, value: Any?) {
        val at = SimpleDateFormat("MM-dd HH:mm", Locale.CHINA).format(Date())
        runCatching {
            sp(context).edit()
                .putString("json_$key", gson.toJson(value))
                .putString("at_$key", at)
                .apply()
        }
    }

    fun <T> load(context: Context, key: String, clazz: Class<T>): T? {
        val raw = sp(context).getString("json_$key", null) ?: return null
        return runCatching { gson.fromJson(raw, clazz) }.getOrNull()
    }

    fun <T> loadList(context: Context, key: String, clazz: Class<T>): List<T>? {
        val raw = sp(context).getString("json_$key", null) ?: return null
        return runCatching {
            val type = TypeToken.getParameterized(List::class.java, clazz).type
            gson.fromJson<List<T>>(raw, type)
        }.getOrNull()
    }

    fun savedAt(context: Context, key: String): String? =
        sp(context).getString("at_$key", null)

    fun clear(context: Context) {
        runCatching { sp(context).edit().clear().apply() }
    }
}