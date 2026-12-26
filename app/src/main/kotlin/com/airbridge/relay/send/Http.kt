package com.airbridge.relay.send

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.MediaType.Companion.toMediaTypeOrNull
import okhttp3.MultipartBody
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.util.concurrent.TimeUnit

object Http {

    private val JSON = "application/json; charset=utf-8".toMediaType()
    private val TEXT = "text/plain; charset=utf-8".toMediaType()

    private val client: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(20, TimeUnit.SECONDS)
        .writeTimeout(20, TimeUnit.SECONDS)
        .build()

    data class Result(val code: Int, val body: String, val error: String? = null) {
        val ok: Boolean get() = error == null && code in 200..299
        fun describe(): String = error ?: "HTTP $code ${body.take(160)}"
    }

    suspend fun postJson(url: String, json: String, headers: Map<String, String> = emptyMap()): Result =
        execute {
            Request.Builder()
                .url(url)
                .post(json.toRequestBody(JSON))
                .apply { headers.forEach { (key, value) -> header(key, value) } }
                .build()
        }

    suspend fun postText(url: String, text: String, headers: Map<String, String> = emptyMap()): Result =
        execute {
            Request.Builder()
                .url(url)
                .post(text.toRequestBody(TEXT))
                .apply { headers.forEach { (key, value) -> header(key, value) } }
                .build()
        }

    suspend fun getJson(url: String, headers: Map<String, String> = emptyMap()): Result =
        execute {
            Request.Builder()
                .url(url)
                .get()
                .apply { headers.forEach { (key, value) -> header(key, value) } }
                .build()
        }

    /** PUT 原始字节（ntfy 附件上传）。 */
    suspend fun putBytes(
        url: String,
        bytes: ByteArray,
        mediaType: String,
        headers: Map<String, String> = emptyMap()
    ): Result = execute {
        Request.Builder()
            .url(url)
            .put(bytes.toRequestBody(mediaType.toMediaTypeOrNull() ?: "application/octet-stream".toMediaType()))
            .apply { headers.forEach { (key, value) -> header(key, value) } }
            .build()
    }

    /** multipart/form-data 上传（Telegram sendPhoto / sendAnimation）。 */
    suspend fun postMultipart(
        url: String,
        fields: Map<String, String>,
        fileField: String,
        fileName: String,
        mime: String,
        bytes: ByteArray
    ): Result = execute {
        val multipart = MultipartBody.Builder()
            .setType(MultipartBody.FORM)
            .apply {
                fields.forEach { (key, value) -> addFormDataPart(key, value) }
                addFormDataPart(
                    fileField,
                    fileName,
                    bytes.toRequestBody(mime.toMediaTypeOrNull() ?: "application/octet-stream".toMediaType())
                )
            }
            .build()
        Request.Builder()
            .url(url)
            .post(multipart)
            .build()
    }

    /** 构建请求（如地址写错、请求头含非法字符）和网络异常都收敛成失败结果，不让发送协程崩溃。 */
    private suspend fun execute(build: () -> Request): Result = withContext(Dispatchers.IO) {
        try {
            val request = build()
            client.newCall(request).execute().use { response ->
                Result(response.code, response.body?.string().orEmpty())
            }
        } catch (e: Exception) {
            Result(0, "", e.message ?: e.javaClass.simpleName)
        }
    }
}
