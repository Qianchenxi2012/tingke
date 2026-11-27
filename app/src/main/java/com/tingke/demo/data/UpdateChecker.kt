package com.tingke.demo.data

import android.util.Log
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

data class UpdateInfo(
    val version: String,
    val notes: String,
    val apkUrl: String,
    val sizeBytes: Long,
    val pageUrl: String,
    val isNewer: Boolean
)

/**
 * 更新检查：读 GitHub Releases 的 latest。
 *
 * 三个刻意的约束：
 *  1. 只在用户点「检查更新」时请求，不做后台轮询——匿名 API 每小时 60 次，不能被随手烧掉；
 *  2. 任何异常都吞掉并返回失败，更新检查绝不能影响主流程；
 *  3. 只读取，不自动下载安装（那需要 REQUEST_INSTALL_PACKAGES 与一堆兼容处理）。
 */
object UpdateChecker {

    private const val TAG = "Tingke"
    private const val API = "https://api.github.com/repos/Qianchenxi2012/tingke/releases/latest"

    suspend fun check(currentVersion: String): Result<UpdateInfo?> = withContext(Dispatchers.IO) {
        runCatching {
            val conn = (URL(API).openConnection() as HttpURLConnection).apply {
                connectTimeout = 8_000
                readTimeout = 8_000
                requestMethod = "GET"
                setRequestProperty("Accept", "application/vnd.github+json")
                setRequestProperty("User-Agent", "tingke-android")
            }
            try {
                if (conn.responseCode != 200) {
                    Log.w(TAG, "更新检查失败：HTTP ${conn.responseCode}")
                    return@runCatching null
                }
                val text = conn.inputStream.bufferedReader().use { it.readText() }
                val root = JSONObject(text)
                val tag = root.optString("tag_name").removePrefix("v").trim()
                if (tag.isBlank()) return@runCatching null

                var apkUrl = ""
                var size = 0L
                root.optJSONArray("assets")?.let { assets ->
                    for (i in 0 until assets.length()) {
                        val asset = assets.optJSONObject(i) ?: continue
                        if (asset.optString("name").endsWith(".apk", ignoreCase = true)) {
                            apkUrl = asset.optString("browser_download_url")
                            size = asset.optLong("size")
                            break
                        }
                    }
                }

                UpdateInfo(
                    version = tag,
                    notes = root.optString("body").take(600),
                    apkUrl = apkUrl,
                    sizeBytes = size,
                    pageUrl = root.optString("html_url"),
                    isNewer = compare(tag, currentVersion) > 0
                )
            } finally {
                conn.disconnect()
            }
        }.onFailure { Log.w(TAG, "更新检查异常：${it.javaClass.simpleName} ${it.message}") }
    }

    /** 逐段比较数字：0.4.0 > 0.3.1；非数字段按字典序 */
    internal fun compare(a: String, b: String): Int {
        fun parts(v: String) = v.split('.', '-', '_').filter { it.isNotBlank() }
        val pa = parts(a)
        val pb = parts(b)
        for (i in 0 until maxOf(pa.size, pb.size)) {
            val x = pa.getOrNull(i) ?: "0"
            val y = pb.getOrNull(i) ?: "0"
            val nx = x.toIntOrNull()
            val ny = y.toIntOrNull()
            val cmp = if (nx != null && ny != null) nx.compareTo(ny) else x.compareTo(y)
            if (cmp != 0) return cmp
        }
        return 0
    }
}
