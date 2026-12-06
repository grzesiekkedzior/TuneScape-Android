package io.github.grzesiekkedzior.tunescape.playback.stream

import io.github.grzesiekkedzior.tunescape.playback.PlaybackFailure.Kind
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.Proxy
import java.net.Socket
import java.net.SocketAddress
import javax.net.SocketFactory

/** OkHttp connects an unbound socket to the address it obtained from its route selector. */
internal class GuardedSocketFactory(
    private val create: () -> CheckedStreamSocket = ::CheckedStreamSocket,
) : SocketFactory() {
    override fun createSocket(): Socket = create()

    // Connected overloads could initiate a lookup or a dial outside the checked route.
    override fun createSocket(host: String?, port: Int): Socket = unsupported()
    override fun createSocket(host: String?, port: Int, local: InetAddress?, localPort: Int): Socket = unsupported()
    override fun createSocket(host: InetAddress?, port: Int): Socket = unsupported()
    override fun createSocket(host: InetAddress?, port: Int, local: InetAddress?, localPort: Int): Socket = unsupported()

    private fun unsupported(): Nothing = throw StreamException(Kind.ProhibitedDestination)
}

internal open class CheckedStreamSocket : Socket(Proxy.NO_PROXY) {
    final override fun connect(endpoint: SocketAddress?, timeout: Int) {
        val address = (endpoint as? InetSocketAddress)?.address
        if (address == null || !PublicAddressPolicy.allows(address) || endpoint.port !in 1..65535) {
            throw StreamException(Kind.ProhibitedDestination)
        }
        connectPublic(endpoint, timeout)
    }

    protected open fun connectPublic(endpoint: InetSocketAddress, timeout: Int) = super.connect(endpoint, timeout)
}
