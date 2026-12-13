package com.gotravel.app.core

import android.content.Context

/**
 * 高德 Key 的运行时配置。
 * 优先级：App 内填写的 Key（SharedPreferences）> AndroidManifest 里的 ${AMAP_KEY}（构建期注入）。
 * 两个 SDK 都支持运行时设置 Key，所以用户装完 App 后可以直接在界面里粘贴自己的 Key。
 */
object AmapKeyStore {

    private const val PREFS = "amap_key_prefs"
    private const val KEY = "amap_key"

    fun saved(context: Context): String =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getString(KEY, "").orEmpty().trim()

    fun save(context: Context, key: String) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit().putString(KEY, key.trim()).apply()
    }

    fun clear(context: Context) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().remove(KEY).apply()
    }

    /** 清单里构建期注入的 Key（可能是占位串） */
    fun manifestKey(context: Context): String = runCatching {
        val info = context.packageManager.getApplicationInfo(
            context.packageName, android.content.pm.PackageManager.GET_META_DATA
        )
        info.metaData?.getString("com.amap.api.v2.apikey").orEmpty().trim()
    }.getOrDefault("")

    /** 真正生效的 Key：先看 App 里填的，再看清单 */
    fun effective(context: Context): String {
        val saved = saved(context)
        if (saved.isNotEmpty()) return saved
        val manifest = manifestKey(context)
        return if (isUsable(manifest)) manifest else ""
    }

    fun hasKey(context: Context): Boolean = effective(context).isNotEmpty()

    private fun isUsable(key: String): Boolean =
        key.isNotEmpty() && !key.startsWith("REPLACE")

    /**
     * 把 Key 交给高德 SDK。必须在创建 MapView / 发起搜索之前调用。
     * 地图 SDK：MapsInitializer.setApiKey；搜索 SDK：ServiceSettings.getInstance().setApiKey
     */
    fun apply(context: Context) {
        val key = effective(context)
        if (key.isEmpty()) return
        runCatching { com.amap.api.maps.MapsInitializer.setApiKey(key) }
        runCatching { com.amap.api.services.core.ServiceSettings.getInstance().setApiKey(key) }
    }
}
