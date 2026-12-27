package com.xicilus.questmate.core

import com.github.luben.zstd.ZstdInputStream
import java.io.InputStream
import java.util.concurrent.TimeUnit
import java.util.zip.GZIPInputStream
import java.util.zip.InflaterInputStream
import okhttp3.Interceptor
import okhttp3.OkHttpClient
import okhttp3.Response
import okhttp3.ResponseBody.Companion.asResponseBody
import okio.buffer
import okio.source
import org.brotli.dec.BrotliInputStream

object Http {
    /** API calls: no cookie jar, headers are set by hand per request. */
    val client: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(20, TimeUnit.SECONDS)
            .readTimeout(30, TimeUnit.SECONDS)
            .writeTimeout(30, TimeUnit.SECONDS)
            .followRedirects(true)
            .build()
    }

    /** Discord REST calls: advertises gzip/deflate/br/zstd like Chromium and decodes the answer. */
    val api: OkHttpClient by lazy {
        client.newBuilder().addInterceptor(RequestLog).addInterceptor(ContentDecoder).build()
    }
}

/**
 * Detailed log of the REST calls: method, path, status and time. Never headers and never request bodies
 * (that is where the token lives); for an error only a short piece of the answer is kept.
 */
object RequestLog : Interceptor {
    override fun intercept(chain: Interceptor.Chain): Response {
        val req = chain.request()
        val target = req.url.encodedPath + (req.url.encodedQuery?.let { "?$it" } ?: "")
        val started = System.nanoTime()
        val res = try {
            chain.proceed(req)
        } catch (e: java.io.IOException) {
            RunBus.debug("${req.method} $target failed after ${(System.nanoTime() - started) / 1_000_000} ms: ${e.javaClass.simpleName}")
            throw e
        }
        if (RunBus.verbose) {
            val ms = (System.nanoTime() - started) / 1_000_000
            val extra = when {
                res.code == 429 -> ", retry after ${res.header("Retry-After") ?: "?"} s"
                !res.isSuccessful -> runCatching { ", " + res.peekBody(300).string().replace(Regex("\\s+"), " ") }.getOrDefault("")
                else -> ""
            }
            RunBus.debug("${req.method} $target → ${res.code} ($ms ms)$extra")
        }
        return res
    }
}

/**
 * OkHttp only decodes gzip, and only when it set Accept-Encoding itself. Since we send the browser's value
 * (gzip, deflate, br, zstd) the server may answer in any of the four, so they are all decoded here.
 */
object ContentDecoder : Interceptor {
    private val ACCEPT: String get() = ClientConfig.current.static.acceptEncoding

    override fun intercept(chain: Interceptor.Chain): Response {
        val req = chain.request()
        val res = chain.proceed(
            if (req.header("Accept-Encoding") == null) req.newBuilder().header("Accept-Encoding", ACCEPT).build() else req
        )
        val body = res.body ?: return res
        if (res.request.method == "HEAD" || res.code == 204 || res.code == 304 || body.contentLength() == 0L) return res
        val raw = body.byteStream()
        val plain: InputStream = when (res.header("Content-Encoding")?.trim()?.lowercase()) {
            "gzip", "x-gzip" -> Deferred(raw) { GZIPInputStream(raw) }
            "deflate" -> Deferred(raw) { InflaterInputStream(raw) }
            "br" -> Deferred(raw) { BrotliInputStream(raw) }
            "zstd" -> Deferred(raw) { ZstdInputStream(raw) }
            else -> return res
        }
        return res.newBuilder()
            .removeHeader("Content-Encoding")
            .removeHeader("Content-Length")
            .body(plain.source().buffer().asResponseBody(body.contentType(), -1L))
            .build()
    }

    /** Opens the decoder on the first read, so a decoder that reads a header on creation fails where the caller can handle it. */
    private class Deferred(private val raw: InputStream, private val open: () -> InputStream) : InputStream() {
        private var s: InputStream? = null
        private fun stream(): InputStream = s ?: open().also { s = it }
        override fun read(): Int = stream().read()
        override fun read(b: ByteArray, off: Int, len: Int): Int = stream().read(b, off, len)
        override fun close() {
            runCatching { s?.close() }
            raw.close()
        }
    }
}
