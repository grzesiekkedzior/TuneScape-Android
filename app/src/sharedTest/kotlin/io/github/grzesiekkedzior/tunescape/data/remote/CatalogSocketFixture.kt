package io.github.grzesiekkedzior.tunescape.data.remote

import io.github.grzesiekkedzior.tunescape.data.repository.RadioBrowserStationRepository
import io.github.grzesiekkedzior.tunescape.data.repository.StationRepository
import java.io.Closeable
import java.io.IOException
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.Proxy
import java.net.Socket
import java.net.SocketAddress
import java.net.UnknownHostException
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.Executors
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger
import javax.net.SocketFactory
import kotlin.time.Duration
import kotlinx.coroutines.delay
import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import mockwebserver3.RecordedRequest
import okhttp3.Call
import okhttp3.Connection
import okhttp3.Dns
import okhttp3.EventListener
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.tls.HandshakeCertificates
import okhttp3.tls.HeldCertificate
import okio.Buffer
import okio.GzipSink
import okio.buffer

internal const val MIRROR_A = "one.api.radio-browser.info"
internal const val MIRROR_B = "two.api.radio-browser.info"
internal const val MIRROR_C = "three.api.radio-browser.info"
internal const val MIRROR_D = "four.api.radio-browser.info"
internal const val STATIONS = "/json/stations/search"
internal const val COUNTRIES = "/json/countrycodes"

internal class CatalogSocketFixture(
    val policy: RadioBrowserNetworkPolicy = RadioBrowserNetworkPolicy(),
    private val nanoTime: () -> Long = System::nanoTime,
    private val wallTimeMillis: () -> Long = System::currentTimeMillis,
    trusted: Boolean = true,
    protocols: List<Protocol> = listOf(Protocol.HTTP_1_1),
) : Closeable {
    private val loopback = InetAddress.getByAddress(byteArrayOf(127, 0, 0, 1))
    private val routes = ConcurrentHashMap<InetAddress, Int>()
    private val names = ConcurrentHashMap<String, InetAddress>()
    private val servers = mutableListOf<MockWebServer>()
    private val workers = Executors.newFixedThreadPool(2)
    private val authority = HeldCertificate.Builder().commonName("Catalog test CA").certificateAuthority(1).build()
    private val trustedAuthority = if (trusted) authority else
        HeldCertificate.Builder().commonName("Different test CA").certificateAuthority(0).build()
    private val trust = HandshakeCertificates.Builder().addTrustedCertificate(trustedAuthority.certificate).build()

    val resolutions = AtomicInteger()
    val calls = CopyOnWriteArrayList<Call>()
    val acquisitions = CopyOnWriteArrayList<ConnectionUse>()
    val responseHeaders = LinkedBlockingQueue<Call>()
    val endedCalls = LinkedBlockingQueue<Call>()
    val releasedCalls = LinkedBlockingQueue<Call>()

    val client: OkHttpClient = radioBrowserHttpClient(policy, wallTimeMillis).newBuilder()
        .proxy(Proxy.NO_PROXY)
        .protocols(protocols)
        .dns(Dns { host -> listOf(names[host] ?: throw UnknownHostException("No controlled test route.")) })
        .socketFactory(loopbackFactory())
        .sslSocketFactory(trust.sslSocketFactory(), trust.trustManager)
        .eventListener(object : EventListener() {
            override fun connectionAcquired(call: Call, connection: Connection) {
                acquisitions += ConnectionUse(connection, call.request().url.host, connection.route().address.url.host)
            }

            override fun responseHeadersEnd(call: Call, response: okhttp3.Response) {
                responseHeaders.add(call)
            }

            override fun connectionReleased(call: Call, connection: Connection) {
                releasedCalls.add(call)
            }

            override fun callEnd(call: Call) {
                endedCalls.add(call)
            }

            override fun callFailed(call: Call, ioe: IOException) {
                endedCalls.add(call)
            }
        }).build()

    private val serverProtocols = protocols

    fun server(
        vararg hosts: String,
        certificateName: String? = null,
        expired: Boolean = false,
        missingIntermediate: Boolean = false,
    ): MockWebServer {
        val credentials = credentials(
            certificateName?.let(::listOf) ?: hosts.toList(), expired, missingIntermediate,
        )
        return MockWebServer().apply {
            servers.add(this)
            protocols = serverProtocols
            useHttps(credentials.sslSocketFactory())
            start(loopback, 0)
            route(port, *hosts)
        }
    }

    fun credentials(
        hosts: List<String>,
        expired: Boolean = false,
        missingIntermediate: Boolean = false,
    ): HandshakeCertificates {
        val signer = if (missingIntermediate) HeldCertificate.Builder().certificateAuthority(0)
            .signedBy(authority).build() else authority
        val leaf = HeldCertificate.Builder().commonName("Controlled catalog mirror").signedBy(signer).apply {
            for (host in hosts) addSubjectAlternativeName(host)
            if (expired) validityInterval(1_600_000_000_000L, 1_600_000_010_000L)
        }.build()
        return HandshakeCertificates.Builder().heldCertificate(leaf).build()
    }

    fun route(port: Int, vararg hosts: String) {
        val address = InetAddress.getByAddress(byteArrayOf(127, 0, 0, (routes.size + 2).toByte()))
        routes[address] = port
        for (host in hosts) names[host] = address
    }

    fun api(
        vararg hosts: String,
        resolve: ((() -> Boolean) -> List<String>) = { hosts.toList() },
        pause: suspend (Duration) -> Unit = { delay(it) },
    ): RadioBrowserApiClient {
        val discovery = RadioBrowserServerDiscovery(
            policy, nanoTime,
            resolve = { stillNeeded ->
                resolutions.incrementAndGet()
                resolve(stillNeeded)
            },
            executor = workers,
            shuffle = { it },
        )
        return RadioBrowserApiClient(
            "1c-test", policy, nanoTime, wallTimeMillis, discovery,
            calls = Call.Factory { request -> client.newCall(request).also(calls::add) },
            pause = pause,
        )
    }

    fun repository(api: RadioBrowserApiClient): StationRepository =
        RadioBrowserStationRepository(RadioBrowserRemoteDataSource(api))

    override fun close() {
        client.dispatcher.cancelAll()
        client.connectionPool.evictAll()
        try {
            for (server in servers.asReversed()) server.close()
        } finally {
            client.dispatcher.executorService.shutdownNow()
            workers.shutdownNow()
            check(workers.awaitTermination(5, TimeUnit.SECONDS)) { "Controlled DNS worker did not terminate." }
        }
    }

    private fun loopbackFactory(): SocketFactory = object : SocketFactory() {
        override fun createSocket(): Socket = object : Socket() {
            override fun connect(endpoint: SocketAddress?, timeout: Int) {
                val address = (endpoint as? InetSocketAddress)?.address
                val port = routes[address] ?: throw IOException("Only controlled loopback routes are permitted.")
                super.connect(InetSocketAddress(loopback, port), timeout)
            }
        }

        override fun createSocket(host: String?, port: Int): Socket = unsupported()
        override fun createSocket(host: String?, port: Int, localHost: InetAddress?, localPort: Int): Socket = unsupported()
        override fun createSocket(host: InetAddress?, port: Int): Socket = unsupported()
        override fun createSocket(host: InetAddress?, port: Int, localAddress: InetAddress?, localPort: Int): Socket = unsupported()

        private fun unsupported(): Nothing = throw IOException("The controlled client must create an unconnected socket.")
    }

    data class ConnectionUse(val connection: Connection, val host: String, val routeHost: String)
}

internal fun MockWebServer.recorded(): RecordedRequest =
    checkNotNull(takeRequest(5, TimeUnit.SECONDS)) { "No recorded request on the controlled server." }

internal fun MockWebServer.enqueueJson(json: String = "[]") = enqueue(
    MockResponse.Builder().addHeader("Content-Type", "application/json").body(json).build(),
)

internal fun gzipJson(json: String): MockResponse {
    val compressed = Buffer()
    GzipSink(compressed).buffer().use { it.writeUtf8(json) }
    return MockResponse.Builder().addHeader("Content-Encoding", "gzip").body(compressed).build()
}

internal inline fun <reified T : Exception> catalogFailure(block: () -> Any): T {
    try {
        block()
    } catch (failure: Exception) {
        if (failure !is T) throw failure
        return failure
    }
    throw AssertionError("Expected controlled catalog failure " + T::class.java.simpleName)
}
