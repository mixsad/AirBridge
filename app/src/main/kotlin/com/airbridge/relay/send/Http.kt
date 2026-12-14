package com.airbridge.relay.send

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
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

    suspend fun postJson(url: String, json: String, headers: Map<String, String> = emptyMap()): Result {
        val request = Request.Builder()
            .url(url)
            .post(json.toRequestBody(JSON))
            .apply { headers.forEach { (key, value) -> header(key, value) } }
            .build()
        return execute(request)
    }

    suspend fun postText(url: String, text: String, headers: Map<String, String> = emptyMap()): Result {
        val request = Request.Builder()
            .url(url)
            .post(text.toRequestBody(TEXT))
            .apply { headers.forEach { (key, value) -> header(key, value) } }
            .build()
        return execute(request)
    }

    suspend fun getJson(url: String, headers: Map<String, String> = emptyMap()): Result {
        val request = Request.Builder()
            .url(url)
            .get()
            .apply { headers.forEach { (key, value) -> header(key, value) } }
            .build()
        return execute(request)
    }

    private suspend fun execute(request: Request): Result = withContext(Dispatchers.IO) {
        try {
            client.newCall(request).execute().use { response ->
                Result(response.code, response.body?.string().orEmpty())
            }
        } catch (e: Exception) {
            Result(0, "", e.message ?: e.javaClass.simpleName)
        }
    }
}
