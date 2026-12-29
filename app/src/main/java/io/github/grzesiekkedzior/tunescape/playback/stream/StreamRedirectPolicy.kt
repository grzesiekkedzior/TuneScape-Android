package io.github.grzesiekkedzior.tunescape.playback.stream

import io.github.grzesiekkedzior.tunescape.playback.PlaybackFailure.Kind
import okhttp3.HttpUrl
import okhttp3.Interceptor
import okhttp3.Request
import okhttp3.Response

private val supportedRedirects = setOf(301, 302, 303, 307, 308)
private val radioHeaders = listOf("Accept", "Accept-Encoding", "Icy-MetaData", "Range", "User-Agent")

internal fun isStreamRedirect(code: Int): Boolean = code in supportedRedirects

internal class StreamRedirectPolicy : Interceptor {
    override fun intercept(chain: Interceptor.Chain): Response {
        val original = chain.request()
        var target = StreamUrlPolicy.parse(original.url.toString())
        val visited = hashSetOf<HttpUrl>()
        repeat(4) {
            if (!visited.add(target)) throw StreamException(Kind.RedirectPolicy)
            val request = Request.Builder().url(target).apply {
                for (header in radioHeaders) original.header(header)?.let { header(header, it) }
            }.build()
            val response = chain.proceed(request)
            if (!isStreamRedirect(response.code)) return response
            target = response.use { StreamUrlPolicy.redirect(target, it.header("Location")) }
        }
        throw StreamException(Kind.RedirectPolicy)
    }
}
