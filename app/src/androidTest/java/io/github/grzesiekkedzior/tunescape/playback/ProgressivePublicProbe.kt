package io.github.grzesiekkedzior.tunescape.playback

import android.app.Instrumentation
import android.os.SystemClock
import android.util.Log
import androidx.annotation.OptIn
import androidx.media3.common.util.UnstableApi
import androidx.test.core.app.ActivityScenario
import androidx.test.platform.app.InstrumentationRegistry
import io.github.grzesiekkedzior.tunescape.MainActivity
import io.github.grzesiekkedzior.tunescape.model.RadioStation
import io.github.grzesiekkedzior.tunescape.playback.stream.PublicAddressPolicy
import io.github.grzesiekkedzior.tunescape.playback.stream.StreamDnsException
import io.github.grzesiekkedzior.tunescape.playback.stream.StreamHttpClient
import io.github.grzesiekkedzior.tunescape.playback.stream.StreamNetworkPolicy
import io.github.grzesiekkedzior.tunescape.playback.stream.StreamUrlPolicy
import com.google.common.net.InetAddresses
import java.io.IOException
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.Proxy
import java.net.UnknownHostException
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.concurrent.TimeoutException
import java.util.concurrent.atomic.AtomicLong
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import okhttp3.Call
import okhttp3.Dns
import okhttp3.EventListener
import okhttp3.Handshake
import okhttp3.Response
import okhttp3.ResponseBody
import okio.Buffer
import okio.ForwardingSource
import okio.buffer

/** Explicit one-attempt diagnostic. The platform and app queries use the same isolated device. */
@OptIn(markerClass = [UnstableApi::class])
internal fun runProgressivePublicProbe(instrumentation: Instrumentation) = runBlocking {
    val args = InstrumentationRegistry.getArguments()
    val label = checkNotNull(args.getString("progressiveLabel")).takeIf { it.matches(Regex("[a-z0-9-]{1,48}")) }
        ?: error("A bounded case label is required.")
    val address = checkNotNull(args.getString("progressiveUrl"))
    val source = StreamUrlPolicy.parse(address)
    val comparison = args.getString("progressiveAddress")?.let(InetAddresses::forString)
    check(comparison == null || PublicAddressPolicy.allows(comparison))
    val root = SystemClock.elapsedRealtime()
    fun note(event: String) = Log.i(PROGRESSIVE_TEST_TAG,
        "case=$label elapsed_ms=${SystemClock.elapsedRealtime() - root} $event")
    val platform = Executors.newSingleThreadExecutor { Thread(it, "platform DNS comparison").apply { isDaemon = true } }
    try {
        val result = platform.submit<String> {
            try {
                val dns = InetAddress.getAllByName(source.host)
                "answers=${dns.size} unique=${dns.distinct().size} v6=${dns.count { it.address.size == 16 }} " +
                    "public=${dns.count(PublicAddressPolicy::allows)}"
            } catch (_: UnknownHostException) {
                "UnknownHost"
            }
        }
        note("platform_dns=${try { result.get(4, TimeUnit.SECONDS) } catch (_: TimeoutException) { "Timeout" }}")
    } finally {
        platform.shutdownNow()
    }

    val transferred = AtomicLong()
    val policy = StreamNetworkPolicy()
    val network = StreamHttpClient(policy, lookup = Dns { name ->
        if (comparison != null && name == source.host) listOf(comparison) else Dns.SYSTEM.lookup(name)
    }, configureTls = { builder ->
        builder.addInterceptor { chain ->
            val response = chain.proceed(chain.request())
            val body = response.body
            val instrumented = object : ResponseBody() {
                private val observed = object : ForwardingSource(body.source()) {
                    override fun read(sink: Buffer, byteCount: Long): Long {
                        val read = super.read(sink, byteCount)
                        if (read > 0) {
                            val total = transferred.addAndGet(read)
                            if (total == read) note("first_body_bytes=$read")
                        }
                        return read
                    }
                }.buffer()
                override fun contentType() = body.contentType()
                override fun contentLength() = body.contentLength()
                override fun source() = observed
            }
            response.newBuilder().body(instrumented).build()
        }
    }, observe = {
        object : EventListener() {
            override fun dnsStart(call: Call, domainName: String) { note("phase=dns") }
            override fun dnsEnd(call: Call, domainName: String, inetAddressList: List<InetAddress>) {
                note("dns_answers=${inetAddressList.size} v6=${inetAddressList.count { it.address.size == 16 }}")
            }
            override fun connectStart(call: Call, inetSocketAddress: InetSocketAddress, proxy: Proxy) {
                note("phase=tcp")
            }
            override fun secureConnectStart(call: Call) { note("phase=tls") }
            override fun secureConnectEnd(call: Call, handshake: Handshake?) { note("tls=${handshake?.tlsVersion}") }
            override fun responseHeadersEnd(call: Call, response: Response) {
                val type = response.header("Content-Type")?.substringBefore(';')?.lowercase()
                val mime = type?.takeIf { it in setOf("audio/mpeg", "audio/aac", "audio/aacp", "audio/flac",
                    "audio/ogg", "application/ogg", "application/vnd.apple.mpegurl", "application/octet-stream") }
                note("http=${response.code} mime=${mime ?: "other"} icy_interval=${response.header("icy-metaint")?.toIntOrNull()}")
            }
            override fun callFailed(call: Call, ioe: IOException) {
                val reason = (ioe as? StreamDnsException)?.failure?.resolverFailure
                note("call_failure=${ioe.javaClass.simpleName} dns_reason=$reason")
            }
        }
    })
    val audio = ProgressiveAudioEvidence()
    ActivityScenario.launch(MainActivity::class.java).use {
        val engine = onProgressiveMain {
            ExoPlayerPlaybackEngine(instrumentation.targetContext, policy, network).apply { addDiagnostics(audio, true) }
        }
        try {
            val starting = SystemClock.elapsedRealtime()
            onProgressiveMain { engine.play(RadioStation(label, "Public diagnostic", address)) }
            val observed = withTimeout(15_000) {
                engine.state.first { it.phase == PlaybackPhase.Playing || it.failure != null }
            }
            val observedMs = SystemClock.elapsedRealtime() - starting
            if (observed.phase == PlaybackPhase.Playing) {
                val position = audio.awaitPosition()
                onProgressiveMain(engine::stop)
                engine.awaitProgressive { it.phase == PlaybackPhase.Idle }
                audio.report(label, observedMs, position)
            }
            note("phase=${observed.phase} failure=${observed.failure} bytes=${transferred.get()} " +
                "track=${audio.format?.sampleMimeType} decoder=${audio.decoder} comparative=${comparison != null}")
        } finally {
            onProgressiveMain(engine::release)
            engine.awaitProgressive { it.failure?.kind == PlaybackFailure.Kind.Released }
        }
    }
}
