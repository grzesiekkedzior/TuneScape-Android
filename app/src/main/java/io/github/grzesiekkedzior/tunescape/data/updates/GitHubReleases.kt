package io.github.grzesiekkedzior.tunescape.data.updates

import com.google.gson.Strictness
import com.google.gson.stream.JsonReader
import com.google.gson.stream.JsonToken
import io.github.grzesiekkedzior.tunescape.BuildConfig
import kotlinx.coroutines.suspendCancellableCoroutine
import okhttp3.Call
import okhttp3.Callback
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import java.io.IOException
import java.util.concurrent.TimeUnit
import kotlin.coroutines.resume

private const val REPOSITORY = "grzesiekkedzior/TuneScape-Android"
internal const val PROJECT_URL = "https://github.com/$REPOSITORY"
private const val MAX_BYTES = 512L * 1024
private const val NOTES_LIMIT = 8000

internal data class Release(val tag: String, val name: String?, val notes: String) {
    val page get() = "$PROJECT_URL/releases/tag/$tag"
}

internal fun interface ReleaseSource {
    suspend fun latest(): Release?
}

internal class GitHubReleases(client: OkHttpClient = OkHttpClient()) : ReleaseSource {
    private val http = client.newBuilder()
        .followRedirects(false)
        .followSslRedirects(false)
        .retryOnConnectionFailure(false)
        .connectTimeout(5, TimeUnit.SECONDS)
        .readTimeout(8, TimeUnit.SECONDS)
        .callTimeout(15, TimeUnit.SECONDS)
        .build()

    override suspend fun latest(): Release? = suspendCancellableCoroutine { continuation ->
        val request = Request.Builder()
            .url("https://api.github.com/repos/$REPOSITORY/releases/latest")
            .header("Accept", "application/vnd.github+json")
            .header("X-GitHub-Api-Version", "2026-03-10")
            .header("User-Agent", "TuneScape/${BuildConfig.VERSION_NAME}")
            .build()
        val call = http.newCall(request)
        continuation.invokeOnCancellation { call.cancel() }
        call.enqueue(object : Callback {
            override fun onFailure(call: Call, e: IOException) = continuation.resume(null)

            override fun onResponse(call: Call, response: Response) {
                val release = try {
                    response.use {
                        val source = it.body.source()
                        if (it.code != 200 || it.body.contentLength() > MAX_BYTES ||
                            source.request(MAX_BYTES + 1)
                        ) null else parseRelease(source.readByteArray().decodeToString(throwOnInvalidSequence = true))
                    }
                } catch (_: IOException) {
                    null
                } catch (_: IllegalStateException) {
                    null
                }
                continuation.resume(release)
            }
        })
    }
}

private fun JsonReader.optionalText(): String? = when (peek()) {
    JsonToken.NULL -> { nextNull(); null }
    JsonToken.STRING -> nextString()
    else -> throw IOException("Expected text")
}

private fun parseRelease(json: String): Release? {
    val reader = JsonReader(json.reader()).apply { strictness = Strictness.STRICT }
    var tag: String? = null
    var name: String? = null
    var notes = ""
    var draft: Boolean? = null
    var preview: Boolean? = null
    var url: String? = null
    val fields = mutableSetOf<String>()
    reader.beginObject()
    while (reader.hasNext()) {
        val key = reader.nextName()
        if (!fields.add(key)) return null
        when (key) {
            "tag_name" -> tag = reader.optionalText()
            "name" -> name = reader.optionalText()
            "body" -> notes = reader.optionalText().orEmpty().trim()
            "draft" -> draft = reader.nextBoolean()
            "prerelease" -> preview = reader.nextBoolean()
            "html_url" -> url = reader.optionalText()
            else -> reader.skipValue()
        }
    }
    reader.endObject()
    if (reader.peek() != JsonToken.END_DOCUMENT || draft != false || preview != false || tag == null) return null
    if (version(tag) == null) return null
    val bounded = if (notes.length > NOTES_LIMIT) notes.take(NOTES_LIMIT).dropLastWhile { it.isHighSurrogate() } + "…" else notes
    return Release(tag, name, bounded).takeIf { it.page == url }
}
