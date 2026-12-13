package org.csu.lightcompanion.app.data

import android.content.Context

/** 本地会话：token 与服务器地址（SharedPreferences，退出即清 token） */
class Store(context: Context) {

    private val sp = context.applicationContext.getSharedPreferences("lightcompanion", Context.MODE_PRIVATE)

    var token: String?
        get() = sp.getString("token", null)
        set(value) {
            sp.edit().putString("token", value).apply()
        }

    var baseUrl: String
        get() = sp.getString("base_url", DEFAULT_BASE) ?: DEFAULT_BASE
        set(value) {
            sp.edit().putString("base_url", normalize(value)).apply()
        }

    companion object {
        const val DEFAULT_BASE = "http://10.0.2.2:8080/api/"

        /** 补全协议与结尾斜杠，Retrofit 要求 baseUrl 以 / 结尾 */
        fun normalize(url: String): String {
            var u = url.trim()
            if (u.isEmpty()) return DEFAULT_BASE
            if (!u.startsWith("http://") && !u.startsWith("https://")) u = "http://$u"
            if (!u.endsWith("/")) u = "$u/"
            return u
        }
    }
}