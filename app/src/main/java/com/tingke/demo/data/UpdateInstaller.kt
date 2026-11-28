package com.tingke.demo.data

import android.content.Context
import android.content.Intent
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.util.Log
import androidx.core.content.FileProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest

/**
 * 应用内更新：下载 + 调起系统安装器。
 *
 * 边界说明（这也是所有非 root 应用的边界）：
 *  - 下载可以完全静默，装包这一步必须经过系统的安装确认界面，这是 Android 的安全模型，
 *    没有系统签名或设备所有者权限无法绕过；
 *  - 因此这里做到的是"用户不用找链接、不用传文件"，只留系统那一屏确认。
 *
 * 数据安全：
 *  - 覆盖安装不会动 /data/data/<pkg>，记录与画布布局本来就会保留；
 *  - 安装前仍把两个小 JSON 复制一份到 files/backup，作为极端情况下的兜底；
 *  - 启动时只有在 captures.json 整个消失的情况下才用备份恢复（避免"复活"用户主动删掉的数据）。
 */
object UpdateInstaller {

    private const val TAG = "Tingke"
    private const val MIN_VALID_APK = 1_000_000L

    /**
     * 下载源。GitHub 直链在国内经常不可达，因此按顺序回退。
     * 想换成自建对象存储时，只改这个列表即可（把 OSS/COS 的地址放第一位）。
     */
    private val MIRROR_PREFIXES = listOf(
        "",                             // GitHub 原始直链
        "https://ghproxy.net/",         // 公共加速
        "https://gh-proxy.com/"         // 备用加速
    )

    private fun candidates(url: String): List<String> =
        MIRROR_PREFIXES.map { it + url }.distinct()

    suspend fun download(
        context: Context,
        info: UpdateInfo,
        onProgress: (Int) -> Unit
    ): Result<File> = withContext(Dispatchers.IO) {
        runCatching {
            if (info.apkUrl.isBlank()) error("没有可下载的安装包")
            val dir = File(context.cacheDir, "update").apply { mkdirs() }
            val target = File(dir, "tingke-${info.version}.apk")

            if (target.exists() && target.length() >= MIN_VALID_APK &&
                (info.sizeBytes <= 0 || target.length() == info.sizeBytes) &&
                verifyApk(context, target)
            ) {
                onProgress(100)
                return@runCatching target
            }

            var lastError: Throwable? = null
            for ((index, url) in candidates(info.apkUrl).withIndex()) {
                try {
                    downloadOne(url, target, info.sizeBytes, index, onProgress)
                    if (!verifyApk(context, target)) {
                        target.delete()
                        error("签名校验未通过（第 ${index + 1} 个源）")
                    }
                    onProgress(100)
                    return@runCatching target
                } catch (t: Throwable) {
                    lastError = t
                    Log.w(TAG, "第 ${index + 1} 个源失败：${t.message}")
                }
            }
            throw lastError ?: IllegalStateException("所有下载源都不可用")
        }.onFailure { Log.w(TAG, "更新下载失败：${it.message}") }
    }

    private fun downloadOne(
        url: String,
        target: File,
        expectedSize: Long,
        sourceIndex: Int,
        onProgress: (Int) -> Unit
    ) {
        val dir = target.parentFile ?: error("缓存目录不可用")
        val conn = (URL(url).openConnection() as HttpURLConnection).apply {
                connectTimeout = 15_000
                readTimeout = 30_000
                instanceFollowRedirects = true
                requestMethod = "GET"
                setRequestProperty("User-Agent", "tingke-android")
            }
            try {
                if (conn.responseCode !in 200..299) error("HTTP ${conn.responseCode}")
                val total = conn.contentLengthLong.takeIf { it > 0 } ?: expectedSize

                val part = File(dir, target.name + ".part")
                var read = 0L
                conn.inputStream.use { input ->
                    part.outputStream().use { output ->
                        val buffer = ByteArray(64 * 1024)
                        while (true) {
                            val n = input.read(buffer)
                            if (n < 0) break
                            output.write(buffer, 0, n)
                            read += n
                            if (total > 0) {
                                onProgress(((read * 100) / total).toInt().coerceIn(0, 100))
                            }
                        }
                    }
                }

                if (read < MIN_VALID_APK) error("下载文件过小：$read 字节")
                if (total > 0 && read != total) error("下载不完整：$read/$total")
                if (!part.renameTo(target)) {
                    part.copyTo(target, overwrite = true)
                    part.delete()
                }
                Log.i(TAG, "第 ${sourceIndex + 1} 个源下载完成：${target.name} ($read 字节)")
            } finally {
                conn.disconnect()
            }
    }

    /**
     * 校验下载到的 APK：包名一致 + 签名证书与本机安装的版本完全一致。
     *
     * 这条是走第三方加速时的关键防线：任何中间人改过的包都签不出我们的证书，
     * 校验不过就直接丢弃，不会交给系统安装器。
     */
    fun verifyApk(context: Context, apk: File): Boolean = runCatching {
        if (!apk.exists() || apk.length() < MIN_VALID_APK) return false
        val pm = context.packageManager
        val flags = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            PackageManager.GET_SIGNING_CERTIFICATES
        } else {
            @Suppress("DEPRECATION") PackageManager.GET_SIGNATURES
        }
        val archive = pm.getPackageArchiveInfo(apk.absolutePath, flags) ?: return false
        if (archive.packageName != context.packageName) return false

        val self = signerDigests(pm.getPackageInfo(context.packageName, flags))
        val downloaded = signerDigests(archive)
        self.isNotEmpty() && self == downloaded
    }.getOrDefault(false)

    private fun signerDigests(info: PackageInfo): Set<String> {
        val signatures = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            info.signingInfo?.apkContentsSigners ?: emptyArray()
        } else {
            @Suppress("DEPRECATION") info.signatures ?: emptyArray()
        }
        return signatures.mapTo(mutableSetOf()) { signature ->
            MessageDigest.getInstance("SHA-256")
                .digest(signature.toByteArray())
                .joinToString("") { "%02x".format(it) }
        }
    }

    /** 是否已允许「安装未知来源应用」 */
    fun canInstall(context: Context): Boolean = runCatching {
        context.packageManager.canRequestPackageInstalls()
    }.getOrDefault(false)

    fun openInstallPermission(context: Context) {
        runCatching {
            context.startActivity(
                Intent(
                    Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                    Uri.parse("package:${context.packageName}")
                ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            )
        }.onFailure { Log.w(TAG, "打不开安装权限页：${it.message}") }
    }

    fun install(context: Context, apk: File): Result<Unit> = runCatching {
        require(apk.exists() && apk.length() >= MIN_VALID_APK) { "安装包不完整" }
        snapshotUserData(context)

        val uri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            apk
        )
        context.startActivity(
            Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(uri, "application/vnd.android.package-archive")
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
        )
    }.onFailure { Log.w(TAG, "调起安装失败：${it.message}") }

    // ------------------------------------------------------------ 数据兜底

    private val BACKUP_FILES = listOf("captures.json", "board.json")

    fun snapshotUserData(context: Context) {
        runCatching {
            val dir = File(context.filesDir, "backup").apply { mkdirs() }
            BACKUP_FILES.forEach { name ->
                val src = File(context.filesDir, name)
                if (src.exists()) src.copyTo(File(dir, name), overwrite = true)
            }
            Log.i(TAG, "升级前已备份 ${BACKUP_FILES.count { File(context.filesDir, it).exists() }} 个文件")
        }
    }

    /** 只在记录文件完全消失时恢复；用户主动清空（文件被重写为空数组）不会触发 */
    fun restoreIfMissing(context: Context) {
        runCatching {
            val main = File(context.filesDir, "captures.json")
            if (main.exists()) return
            val backup = File(context.filesDir, "backup/captures.json")
            if (!backup.exists()) return
            backup.copyTo(main, overwrite = true)
            val boardBackup = File(context.filesDir, "backup/board.json")
            if (boardBackup.exists()) boardBackup.copyTo(File(context.filesDir, "board.json"), overwrite = true)
            Log.w(TAG, "记录文件缺失，已从升级前备份恢复")
        }
    }
}
