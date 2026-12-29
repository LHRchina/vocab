package com.picwords.app.data.sync

import java.io.InputStream
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.Socket
import java.security.MessageDigest
import java.security.cert.CertificateException
import java.security.cert.X509Certificate
import javax.net.ssl.SSLContext
import javax.net.ssl.SSLSocket
import javax.net.ssl.X509TrustManager

// The QR code carries both the short-lived certificate pin and a one-use bearer capability.
// Never install a global trust manager, follow redirects or send credentials before pin verification.
internal class MacLink private constructor(val ip: InetAddress, val port: Int, private val pin: String, private val token: String) {
    companion object {
        private val pattern = Regex("""picwords://sync/([0-9]{1,3}(?:\.[0-9]{1,3}){3})/([1-9][0-9]{3,4})/([a-f0-9]{64})/([a-f0-9]{48})""")
        fun parse(text: String): MacLink? {
            val (addr, port, pin, token) = pattern.matchEntire(text.trim())?.destructured ?: return null
            val parts = addr.split('.').map { it.toInt() }
            if (parts.any { it > 255 } || port.toInt() !in 1024..65535) return null
            val ip = InetAddress.getByAddress(parts.map { it.toByte() }.toByteArray())
            if (!ip.isSiteLocalAddress) return null
            return MacLink(ip, port.toInt(), pin, token)
        }
    }

    private val trust = object : X509TrustManager {
        override fun getAcceptedIssuers() = emptyArray<X509Certificate>()
        override fun checkClientTrusted(chain: Array<X509Certificate>, type: String) { throw CertificateException() }
        override fun checkServerTrusted(chain: Array<X509Certificate>, type: String) {
            val leaf = chain.firstOrNull() ?: throw CertificateException()
            leaf.checkValidity()
            val actual = MessageDigest.getInstance("SHA-256").digest(leaf.encoded).joinToString("") { "%02x".format(it) }
            if (actual != pin) throw CertificateException("Unrecognized Mac")
        }
    }

    fun <T> receive(read: (InputStream, Long) -> T): T {
        val ctx = SSLContext.getInstance("TLS").apply { init(null, arrayOf(trust), null) }
        Socket().use { raw ->
            raw.connect(InetSocketAddress(ip, port), 8000)
            raw.soTimeout = 20000
            (ctx.socketFactory.createSocket(raw, ip.hostAddress, port, true) as SSLSocket).use { tls ->
                tls.soTimeout = 20000
                tls.enabledProtocols = tls.supportedProtocols.filter { it == "TLSv1.3" || it == "TLSv1.2" }.toTypedArray()
                tls.startHandshake()
                val request = "GET /sync HTTP/1.0\r\nAuthorization: Bearer $token\r\n\r\n"
                tls.outputStream.write(request.toByteArray(Charsets.US_ASCII))
                val input = tls.inputStream.buffered()
                val header = StringBuilder()
                while (!header.endsWith("\r\n\r\n")) {
                    val b = input.read()
                    require(b >= 0 && header.length < 8192)
                    header.append(b.toChar())
                }
                require(header.startsWith("HTTP/1.0 200 "))
                val size = header.lines().first { it.startsWith("Content-Length: ") }.substringAfter(": ").toLong()
                require(size in 1..2_000_000_000L)
                return read(input, size)
            }
        }
    }
}
