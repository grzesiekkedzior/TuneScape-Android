package io.github.grzesiekkedzior.tunescape.playback

import io.github.grzesiekkedzior.tunescape.playback.stream.CheckedStreamSocket
import io.github.grzesiekkedzior.tunescape.playback.stream.GuardedSocketFactory
import io.github.grzesiekkedzior.tunescape.playback.stream.StreamHttpClient
import io.github.grzesiekkedzior.tunescape.playback.stream.StreamNetworkPolicy
import java.io.Closeable
import java.io.IOException
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.ServerSocket
import java.net.Socket
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicLong
import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import okhttp3.Call
import okhttp3.Dns
import okhttp3.EventListener
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.tls.HandshakeCertificates
import okhttp3.tls.HeldCertificate

internal const val RADIO = "radio.audit.test"
internal const val EDGE = "edge.audit.test"

internal class ControlledRadio : Closeable {
    private val loopback = InetAddress.getByAddress(byteArrayOf(127, 0, 0, 1))
    val publicAddress = InetAddress.getByAddress(byteArrayOf(93, 184.toByte(), 216.toByte(), 34))
    private val allowedPorts = ConcurrentHashMap.newKeySet<Int>()
    private val securePorts = mutableSetOf<Int>()
    private val servers = mutableListOf<MockWebServer>()
    private val reservedSockets = mutableListOf<Socket>()
    private val rawListeners = mutableListOf<ServerSocket>()
    private val ca = HeldCertificate.Builder().certificateAuthority(0).build()
    private val trust = HandshakeCertificates.Builder().addTrustedCertificate(ca.certificate).build()
    val dialed = CopyOnWriteArrayList<InetSocketAddress>()
    val started = LinkedBlockingQueue<Call>()
    val headers = LinkedBlockingQueue<Call>()
    val bodyReads = LinkedBlockingQueue<Call>()
    val canceled = LinkedBlockingQueue<Call>()
    val finished = LinkedBlockingQueue<Call>()
    val receivedBytes = AtomicLong()

    fun server(tls: Boolean = false, names: List<String> = listOf(RADIO, EDGE)): MockWebServer =
        MockWebServer().apply {
            protocols = listOf(Protocol.HTTP_1_1)
            if (tls) {
                val certificate = HeldCertificate.Builder().signedBy(ca).apply {
                    names.forEach(::addSubjectAlternativeName)
                }.build()
                useHttps(HandshakeCertificates.Builder().heldCertificate(certificate).build().sslSocketFactory())
            }
            start(loopback, 0)
            allowedPorts.add(port)
            if (tls) securePorts.add(port)
            servers.add(this)
        }

    fun unreachablePort(): Int = Socket().apply {
        bind(InetSocketAddress(loopback, 0))
        reservedSockets.add(this)
        allowedPorts.add(localPort)
    }.localPort

    fun silentTlsListener(): ServerSocket = ServerSocket(0, 1, loopback).apply {
        soTimeout = 5_000
        allowedPorts.add(localPort)
        rawListeners.add(this)
    }

    fun client(
        policy: StreamNetworkPolicy = StreamNetworkPolicy(),
        dns: Dns = Dns { listOf(publicAddress) },
        trustFixture: Boolean = true,
    ): StreamHttpClient = StreamHttpClient(
        policy, dns,
        GuardedSocketFactory {
            object : CheckedStreamSocket() {
                override fun connectPublic(endpoint: InetSocketAddress, timeout: Int) {
                    if (endpoint.address != publicAddress || endpoint.port !in allowedPorts) {
                        throw IOException("Only fixture routes are allowed.")
                    }
                    dialed.add(endpoint)
                    super.connectPublic(InetSocketAddress(loopback, endpoint.port), timeout)
                }
            }
        },
        configureTls = { if (trustFixture) it.sslSocketFactory(trust.sslSocketFactory(), trust.trustManager) },
        observe = {
            object : EventListener() {
                override fun callStart(call: Call) { started.add(call) }
                override fun responseHeadersEnd(call: Call, response: Response) { headers.add(call) }
                override fun responseBodyStart(call: Call) { bodyReads.add(call) }
                    override fun responseBodyEnd(call: Call, byteCount: Long) { receivedBytes.addAndGet(byteCount) }
                override fun canceled(call: Call) { canceled.add(call) }
                override fun callEnd(call: Call) { finished.add(call) }
                override fun callFailed(call: Call, ioe: IOException) { finished.add(call) }
            }
        },
    )

    fun url(server: MockWebServer, path: String, host: String = RADIO): String =
        "${if (server.port in securePorts) "https" else "http"}://$host:${server.port}/$path"

    override fun close() {
        for (server in servers.asReversed()) server.close()
        reservedSockets.forEach(Socket::close)
        rawListeners.forEach(ServerSocket::close)
    }
}

internal fun redirect(location: String, code: Int = 302): MockResponse =
    MockResponse.Builder().code(code).addHeader("Location", location).body("redirect body").build()

internal fun <T> LinkedBlockingQueue<T>.nextEvent(): T =
    checkNotNull(poll(6, TimeUnit.SECONDS)) { "No recorded fixture event." }
