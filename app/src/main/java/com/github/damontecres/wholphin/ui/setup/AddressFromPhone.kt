package com.github.damontecres.wholphin.ui.setup

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import com.github.damontecres.wholphin.util.WholphinDispatchers
import kotlinx.coroutines.withContext
import timber.log.Timber
import java.io.InputStream
import java.io.OutputStream
import java.net.Inet4Address
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.NetworkInterface
import java.net.ServerSocket
import java.net.Socket
import java.net.URLDecoder
import java.security.SecureRandom

/**
 * Typing the server's address on a phone (Ben 2026-12-27). There is no server yet that could help, so the TV itself
 * shows one small page to phones on the same Wi-Fi, for as long as the sign-in page with the QR code is open. The page
 * has one box; what is typed there comes back here. Its address has a secret part, which only the QR code tells.
 */
internal class AddressFromPhone(
    private val home: InetAddress,
    private val onAddress: (String) -> Unit,
) {
    private val secret = List(SECRET_LONG) { SECRET_LETTERS[SecureRandom().nextInt(SECRET_LETTERS.length)] }.joinToString("")
    private var door: ServerSocket? = null

    @Volatile private var closed = false

    /** What the QR code holds, once [open] worked */
    var url: String? = null
        private set

    /** Starts listening. False when this TV doesn't let us. */
    fun open(): Boolean =
        try {
            val socket = ServerSocket()
            socket.bind(InetSocketAddress(home, 0))
            door = socket
            // (the page was left while this was starting)
            if (closed) socket.close()
            url = "http://${home.hostAddress}:${socket.localPort}/$secret"
            true
        } catch (ex: Exception) {
            Timber.w(ex, "No page for the phone")
            false
        }

    /** Answers phones one at a time until [close] */
    fun serve() {
        val socket = door ?: return
        while (!socket.isClosed) {
            try {
                socket.accept().use(::answer)
            } catch (ex: Exception) {
                if (!socket.isClosed) Timber.d(ex, "The phone's page")
            }
        }
    }

    fun close() {
        closed = true
        try {
            door?.close()
        } catch (ex: Exception) {
            Timber.d(ex, "Closing the phone's page")
        }
    }

    private fun answer(phone: Socket) {
        phone.soTimeout = PHONE_WAIT_MS
        val ask = readAsk(phone.getInputStream())
        val out = phone.getOutputStream()
        if (ask == null || ask.path != "/$secret") {
            send(out, "404 Not Found", page("Nothing here", "Point your phone's camera at the square on the TV again."))
            return
        }
        val address = addressIn(ask.body)
        if (address == null) {
            send(out, "200 OK", page("What's the address?", "The one you open Glowfin with when you're not at home.", form = true))
        } else {
            send(out, "200 OK", page("Look at your TV", "It's going in now. You can close this page."))
            onAddress(address)
        }
    }

    private fun send(
        out: OutputStream,
        status: String,
        html: String,
    ) {
        val bytes = html.toByteArray()
        val head =
            "HTTP/1.1 $status\r\nContent-Type: text/html; charset=utf-8\r\nContent-Length: ${bytes.size}\r\n" +
                "Cache-Control: no-store\r\nConnection: close\r\n\r\n"
        out.write(head.toByteArray())
        out.write(bytes)
        out.flush()
    }

    internal class Ask(
        val path: String,
        val body: String,
    )

    companion object {
        /** One request, never more than [MOST_HEAD] of its first part and [MOST_BODY] of what was typed */
        internal fun readAsk(from: InputStream): Ask? {
            val head = StringBuilder()
            while (!head.endsWith("\r\n\r\n")) {
                val next = from.read()
                if (next < 0 || head.length >= MOST_HEAD) return null
                head.append(next.toChar())
            }
            val lines = head.lines()
            val path = lines.first().split(' ').getOrNull(1) ?: return null
            val long =
                lines
                    .firstOrNull { it.startsWith("Content-Length:", ignoreCase = true) }
                    ?.substringAfter(':')
                    ?.trim()
                    ?.toIntOrNull() ?: 0
            if (long !in 0..MOST_BODY) return null
            val body = ByteArray(long)
            var read = 0
            while (read < long) {
                val got = from.read(body, read, long - read)
                if (got < 0) return null
                read += got
            }
            return Ask(path, String(body))
        }

        /** The address in a sent form ("address=myserver.duckdns.org"), null when there is none */
        internal fun addressIn(body: String): String? =
            try {
                body
                    .split('&')
                    .firstOrNull { it.startsWith("address=") }
                    ?.let { URLDecoder.decode(it.removePrefix("address="), "UTF-8").trim() }
                    ?.takeIf { it.isNotEmpty() && it.length <= MOST_ADDRESS && it.none { c -> c.isWhitespace() || c.isISOControl() } }
            } catch (ex: IllegalArgumentException) {
                null
            }

        /** This TV's own address on the Wi-Fi or cable at home */
        internal fun homeAddress(): InetAddress? =
            try {
                NetworkInterface
                    .getNetworkInterfaces()
                    ?.asSequence()
                    ?.filter { it.isUp && !it.isLoopback && !it.isPointToPoint }
                    ?.flatMap { it.inetAddresses.asSequence() }
                    ?.firstOrNull { it is Inet4Address && it.isSiteLocalAddress }
            } catch (ex: Exception) {
                Timber.d(ex, "This TV's own address")
                null
            }

        private fun page(
            title: String,
            line: String,
            form: Boolean = false,
        ): String {
            val box =
                if (form) {
                    "<form method=post><input name=address type=text inputmode=url autocapitalize=off autocorrect=off spellcheck=false " +
                        "autofocus placeholder=myserver.duckdns.org required><button>Send to the TV</button></form>"
                } else {
                    ""
                }
            return "<!doctype html><html lang=en><meta charset=utf-8><meta name=viewport content=\"width=device-width,initial-scale=1\">" +
                "<title>Glowfin</title><style>body{margin:0;padding:72px 24px;background:#0f1b33;color:#fff;" +
                "font:17px/1.5 Lexend,system-ui,sans-serif}h1{font-weight:300;font-size:34px;line-height:1.17;margin:0 0 10px}" +
                "p{margin:0 0 28px;opacity:.8}input,button{width:100%;box-sizing:border-box;height:58px;border:0;border-radius:12px;" +
                "font:inherit;font-size:18px;padding:0 18px}input{background:#ffffff1f;color:#fff;margin-bottom:14px}" +
                "input:focus{outline:2px solid #fff}button{background:#fff;color:#11131a;font-weight:500}</style>" +
                "<h1>$title</h1><p>$line</p>$box</html>"
        }

        private const val SECRET_LETTERS = "abcdefghjkmnpqrstuvwxyz23456789"
        private const val SECRET_LONG = 8
        private const val PHONE_WAIT_MS = 5_000
        private const val MOST_HEAD = 8_192
        private const val MOST_BODY = 1_024
        private const val MOST_ADDRESS = 200
    }
}

/** Opens the phone's page while this is on screen. Gives back what the QR code should hold, null until (or if never) ready. */
@Composable
internal fun rememberAddressFromPhone(onAddress: (String) -> Unit): String? {
    val latest by rememberUpdatedState(onAddress)
    var url by remember { mutableStateOf<String?>(null) }
    // (numbered, so the same address can be sent again when it didn't answer the first time)
    var sent by remember { mutableStateOf<Pair<Int, String>?>(null) }
    val open = remember { arrayOfNulls<AddressFromPhone>(1) }
    LaunchedEffect(Unit) {
        withContext(WholphinDispatchers.IO) {
            val home = AddressFromPhone.homeAddress() ?: return@withContext
            val page = AddressFromPhone(home) { sent = (sent?.first ?: 0) + 1 to it }
            open[0] = page
            if (page.open()) {
                url = page.url
                page.serve()
            }
        }
    }
    LaunchedEffect(sent) { sent?.let { latest(it.second) } }
    // (closing it ends the wait for the next phone)
    DisposableEffect(Unit) { onDispose { open[0]?.close() } }
    return url
}
