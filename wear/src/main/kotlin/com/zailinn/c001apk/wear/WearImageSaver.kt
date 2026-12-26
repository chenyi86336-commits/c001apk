package com.zailinn.c001apk.wear

import android.content.ContentValues
import android.content.Context
import android.os.Environment
import android.provider.MediaStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request

object WearImageSaver {
    suspend fun save(context: Context, http: OkHttpClient, url: String): Result<Unit> =
        withContext(Dispatchers.IO) {
            runCatching {
                val safeUrl = normalizeImageUrl(url) ?: error("无效图片地址")
                val request = Request.Builder().url(safeUrl).build()
                http.newCall(request).execute().use { response ->
                    check(response.isSuccessful) { "下载失败 (HTTP ${response.code})" }
                    val body = response.body ?: error("空响应")
                    val contentType = response.header("Content-Type").orEmpty().substringBefore(';').trim()
                    val ext = when {
                        contentType.contains("gif") || safeUrl.lowercase().contains(".gif") -> "gif"
                        contentType.contains("png") || safeUrl.lowercase().contains(".png") -> "png"
                        contentType.contains("webp") || safeUrl.lowercase().contains(".webp") -> "webp"
                        else -> "jpg"
                    }
                    val mime = when (ext) {
                        "gif" -> "image/gif"
                        "png" -> "image/png"
                        "webp" -> "image/webp"
                        else -> "image/jpeg"
                    }
                    val values = ContentValues().apply {
                        put(MediaStore.Images.Media.DISPLAY_NAME, "c001apk_${System.currentTimeMillis()}.$ext")
                        put(MediaStore.Images.Media.MIME_TYPE, mime)
                        put(MediaStore.Images.Media.RELATIVE_PATH, "${Environment.DIRECTORY_PICTURES}/c001apk")
                        put(MediaStore.Images.Media.IS_PENDING, 1)
                    }
                    val resolver = context.contentResolver
                    val uri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
                        ?: error("无法创建相册文件")
                    try {
                        resolver.openOutputStream(uri)?.use { out ->
                            body.byteStream().copyTo(out)
                        } ?: error("无法写入相册文件")
                        values.clear()
                        values.put(MediaStore.Images.Media.IS_PENDING, 0)
                        resolver.update(uri, values, null, null)
                        Unit
                    } catch (e: Exception) {
                        resolver.delete(uri, null, null)
                        throw e
                    }
                }
            }
        }
}
