package com.tingke.demo.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import java.io.File
import java.io.FileOutputStream
import java.security.MessageDigest

/**
 * 封面（专辑图）磁盘存储：内容寻址，同一张图永远落到同一个文件名。
 * 目录为 filesDir/covers/，所有 IO 均吞掉异常，失败返回 null / 空。
 */
class CoverStore(context: Context) {

    private val dir = File(context.filesDir, "covers").apply {
        runCatching { if (!exists()) mkdirs() }
    }

    /** 内容寻址保存：把 Bitmap 压成 JPEG 落盘，返回文件名（不含路径）；失败返回 null */
    fun save(bitmap: Bitmap): String? = runCatching {
        if (!dir.exists()) dir.mkdirs()
        val name = "$PREFIX${contentHash(bitmap)}.jpg"
        val target = File(dir, name)
        if (target.exists()) {
            // 内容相同即同名，直接返回，不重写
            name
        } else {
            val scaled = scaleDown(bitmap, MAX_EDGE)
            val ok = FileOutputStream(target).use { out ->
                scaled.compress(Bitmap.CompressFormat.JPEG, JPEG_QUALITY, out)
            }
            if (scaled !== bitmap) scaled.recycle()
            if (!ok) {
                target.delete()
                null
            } else {
                name
            }
        }
    }.getOrNull()

    /** 按文件名读回，供 Compose 用 */
    fun load(name: String): Bitmap? = runCatching {
        val file = File(dir, name)
        if (!file.exists()) {
            null
        } else {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(file.absolutePath, bounds)
            val options = BitmapFactory.Options().apply {
                inSampleSize = sampleSize(bounds.outWidth, bounds.outHeight, MAX_EDGE)
                inPreferredConfig = Bitmap.Config.RGB_565
            }
            BitmapFactory.decodeFile(file.absolutePath, options)
        }
    }.getOrNull()

    /** 启动时清理：keep 是所有仍被引用的文件名，其余删除 */
    fun prune(keep: Set<String>) {
        runCatching {
            dir.listFiles()?.forEach { entry ->
                if (entry.isFile && entry.name !in keep) entry.delete()
            }
        }
    }

    /** 目录总大小超过 maxBytes 时按最后修改时间 LRU 删除，直到低于阈值 */
    fun trimToSize(maxBytes: Long = 20L * 1024 * 1024) {
        runCatching {
            if (dirSizeBytes() <= maxBytes) return
            val files = dir.listFiles()
                ?.filter { it.isFile }
                ?.sortedBy { it.lastModified() }
                ?: return
            for (entry in files) {
                if (dirSizeBytes() <= maxBytes) break
                entry.delete()
            }
        }
    }

    fun delete(names: Collection<String>) {
        runCatching {
            names.forEach { name -> File(dir, name).delete() }
        }
    }

    fun clear() {
        runCatching {
            dir.listFiles()?.forEach { entry -> entry.delete() }
        }
    }

    fun dirSizeBytes(): Long = runCatching {
        dir.listFiles()
            ?.filter { it.isFile }
            ?.fold(0L) { total, entry -> total + entry.length() }
            ?: 0L
    }.getOrDefault(0L)

    /** 缩到 32×32 取 ARGB 像素，SHA-1 前 16 位 hex */
    private fun contentHash(bitmap: Bitmap): String {
        val small = Bitmap.createScaledBitmap(bitmap, HASH_EDGE, HASH_EDGE, true)
        val pixels = IntArray(HASH_EDGE * HASH_EDGE)
        small.getPixels(pixels, 0, HASH_EDGE, 0, 0, HASH_EDGE, HASH_EDGE)
        if (small !== bitmap) small.recycle()

        val data = ByteArray(pixels.size * 4)
        var index = 0
        for (pixel in pixels) {
            data[index++] = (pixel ushr 24).toByte()
            data[index++] = (pixel ushr 16).toByte()
            data[index++] = (pixel ushr 8).toByte()
            data[index++] = pixel.toByte()
        }
        val digest = MessageDigest.getInstance("SHA-1").digest(data)
        val builder = StringBuilder(digest.size * 2)
        for (byte in digest) {
            builder.append("%02x".format(byte.toInt() and 0xFF))
        }
        return builder.toString().take(HASH_HEX_LENGTH)
    }

    /** 长边缩到不超过 maxEdge；已足够小则原样返回 */
    private fun scaleDown(bitmap: Bitmap, maxEdge: Int): Bitmap {
        val width = bitmap.width
        val height = bitmap.height
        val longEdge = maxOf(width, height)
        if (longEdge <= maxEdge) return bitmap
        val ratio = maxEdge.toFloat() / longEdge
        val targetWidth = (width * ratio).toInt().coerceAtLeast(1)
        val targetHeight = (height * ratio).toInt().coerceAtLeast(1)
        return Bitmap.createScaledBitmap(bitmap, targetWidth, targetHeight, true)
    }

    /** 按目标长边计算 2 的幂采样率 */
    private fun sampleSize(width: Int, height: Int, target: Int): Int {
        var sample = 1
        var longEdge = maxOf(width, height)
        while (longEdge > 0 && longEdge / sample > target) {
            sample *= 2
        }
        return sample
    }

    private companion object {
        const val PREFIX = "c_"
        const val MAX_EDGE = 512
        const val HASH_EDGE = 32
        const val HASH_HEX_LENGTH = 16
        const val JPEG_QUALITY = 88
    }
}
