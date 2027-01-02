@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)

package com.rigatoni534.hearth.tv

import android.content.Context
import android.content.pm.PackageManager
import android.graphics.BitmapFactory
import android.net.ConnectivityManager
import android.os.Build
import android.util.Log
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.google.zxing.BarcodeFormat
import com.google.zxing.EncodeHintType
import com.google.zxing.qrcode.QRCodeWriter
import java.io.InputStream
import java.net.Inet4Address
import java.net.InetAddress
import java.net.ServerSocket
import java.net.Socket
import java.net.SocketException
import java.security.SecureRandom
import kotlin.concurrent.thread
import kotlinx.coroutines.launch

/**
 * A little page that a phone on the same network can send a picture to. It's only there between [open] and [close], and
 * only for who has the [code] that's in its address, which is a new one each time.
 */
internal class PictureDrop(private val biggest: Int, private val clear: Boolean, private val onPicture: (ByteArray) -> Unit) {
    private val code = SecureRandom().let { r -> (1..8).map { Letters[r.nextInt(Letters.length)] }.joinToString("") }
    private var server: ServerSocket? = null

    /** Gives back its address. */
    fun open(at: InetAddress): String? = runCatching {
        val s = ServerSocket(0, 8, at)
        server = s
        thread(name = "picture-drop", isDaemon = true) {
            while (!s.isClosed) try {
                // One that came in just as it closed doesn't get an answer anymore.
                s.accept().use { if (!s.isClosed) answer(it) }
            } catch (e: SocketException) {
                if (s.isClosed) break
            } catch (e: Exception) {
                Log.i("Hearth", "A phone's request went wrong: ${e.javaClass.simpleName}")
            }
        }
        "http://${at.hostAddress}:${s.localPort}/$code"
    }.onFailure { Log.w("Hearth", "The page for the phone can't open", it) }.getOrNull()

    fun close() {
        runCatching { server?.close() }
        server = null
    }

    private fun answer(socket: Socket) {
        socket.soTimeout = 15_000
        val from = socket.getInputStream().buffered()
        val first = line(from)?.split(' ') ?: return
        var length = 0
        var headers = 0
        while (true) {
            val header = line(from) ?: return
            if (header.isEmpty()) break
            if (++headers > 100) return
            if (header.startsWith("content-length:", ignoreCase = true)) length = header.substringAfter(':').trim().toIntOrNull() ?: 0
        }
        fun say(status: String, type: String, body: ByteArray) = socket.getOutputStream().run {
            write("HTTP/1.1 $status\r\nContent-Type: $type\r\nContent-Length: ${body.size}\r\nCache-Control: no-store\r\nConnection: close\r\n\r\n".toByteArray())
            write(body)
            flush()
        }
        when {
            first.getOrNull(1) != "/$code" -> say("404 Not Found", "text/plain", "Not here".toByteArray())
            first[0] == "GET" -> say("200 OK", "text/html; charset=utf-8", page(biggest, clear).toByteArray())
            first[0] == "POST" && length in 1..MostBytes -> {
                val body = ByteArray(length)
                var at = 0
                while (at < length) at += from.read(body, at, length - at).also { if (it < 0) return }
                val size = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                BitmapFactory.decodeByteArray(body, 0, length, size)
                if (size.outWidth in 1..8192 && size.outHeight in 1..8192) {
                    onPicture(body)
                    say("200 OK", "text/plain", "ok".toByteArray())
                } else say("415 Unsupported Media Type", "text/plain", "That's no picture".toByteArray())
            }
            else -> say("400 Bad Request", "text/plain", "That's too big".toByteArray())
        }
    }

    private fun line(from: InputStream): String? {
        val text = StringBuilder()
        while (text.length < 8192) {
            val c = from.read()
            if (c < 0) return null
            if (c == '\n'.code) return text.toString().trimEnd('\r')
            text.append(c.toChar())
        }
        return null
    }

    companion object {
        private const val Letters = "abcdefghjkmnpqrstuvwxyz23456789"
        private const val MostBytes = 24 * 1024 * 1024

        /** Where this TV is on the network at home. */
        fun here(context: Context): InetAddress? = runCatching {
            val networks = context.getSystemService(ConnectivityManager::class.java)
            networks.getLinkProperties(networks.activeNetwork)?.linkAddresses?.map { it.address }?.firstOrNull { it is Inet4Address && !it.isLoopbackAddress }
        }.getOrNull()
    }
}

/** What the phone shows. It makes the picture smaller itself, so sending it is quick. */
private fun page(biggest: Int, clear: Boolean) = """
<!doctype html><html lang="en"><meta charset="utf-8"><meta name="viewport" content="width=device-width,initial-scale=1"><title>Hearth</title>
<style>
:root{color-scheme:light dark;--back:#fff8f5;--ink:#221a16;--soft:#53433d;--main:#8f4c30;--on:#fff}
@media(prefers-color-scheme:dark){:root{--back:#1a110e;--ink:#f1dfd8;--soft:#d8c2ba;--main:#ffb598;--on:#552008}}
body{margin:0;min-height:100vh;display:flex;flex-direction:column;align-items:center;justify-content:center;gap:20px;padding:24px;box-sizing:border-box;background:var(--back);color:var(--ink);font:18px system-ui,sans-serif;text-align:center}
h1{font-size:32px;margin:0}p{margin:0;color:var(--soft)}img{max-width:100%;max-height:45vh;border-radius:28px}
label,button{background:var(--main);color:var(--on);border:0;border-radius:99px;padding:18px 32px;font:600 18px system-ui,sans-serif}input{position:absolute;opacity:0;width:1px}[hidden]{display:none}
</style>
<h1>A picture for your TV</h1><p id="say">Pick one, and it shows up on the TV.</p><img id="seen" alt="" hidden>
<label id="pick">Pick a picture<input id="file" type="file" accept="image/*"></label><button id="send" hidden>Send it</button>
<script>
const at=i=>document.getElementById(i);let ready=null;
at('file').onchange=async()=>{const f=at('file').files[0];if(!f)return;try{
const i=new Image();i.src=URL.createObjectURL(f);await i.decode();const s=Math.min(1,$biggest/Math.max(i.naturalWidth,i.naturalHeight));
const c=document.createElement('canvas');c.width=Math.max(1,Math.round(i.naturalWidth*s));c.height=Math.max(1,Math.round(i.naturalHeight*s));c.getContext('2d').drawImage(i,0,0,c.width,c.height);
ready=await new Promise(r=>c.toBlob(r,${if (clear) "'image/png'" else "'image/jpeg',0.92"}));at('seen').src=i.src;at('seen').hidden=false;at('send').hidden=false;at('say').textContent='Looks good?';
}catch(e){at('say').textContent="This phone can't open that one. Try another.";}};
at('send').onclick=async()=>{at('send').hidden=true;at('say').textContent='Sending…';try{const r=await fetch(location.href,{method:'POST',body:ready});if(!r.ok)throw 0;at('say').textContent="It's on your TV now.";at('pick').hidden=true;
}catch(e){at('say').textContent="That didn't work. Is the page still open on your TV?";at('send').hidden=false;}};
</script></html>
""".trim()

private const val LocalNetwork = "android.permission.ACCESS_LOCAL_NETWORK"

/** Shows where to send a picture to, until one's there. It's never more than [biggest] pixels wide or high. [clear] keeps what's see-through. */
@Composable
internal fun FromPhone(title: String, biggest: Int, clear: Boolean, onGone: () -> Unit, onPicture: (ByteArray) -> Unit) = Over(onGone) {
    val context = LocalContext.current
    val scheme = MaterialTheme.colorScheme
    val type = MaterialTheme.typography
    val scope = rememberCoroutineScope()
    val got by rememberUpdatedState(onPicture)
    var allowed by remember { mutableStateOf(Build.VERSION.SDK_INT < 37 || context.checkSelfPermission(LocalNetwork) == PackageManager.PERMISSION_GRANTED) }
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { allowed = it }
    LaunchedEffect(Unit) { if (!allowed) ask.launch(LocalNetwork) }
    var address by remember { mutableStateOf<String?>(null) }
    if (allowed) DisposableEffect(Unit) {
        val drop = PictureDrop(biggest, clear) { picture -> scope.launch { got(picture) } }
        address = PictureDrop.here(context)?.let(drop::open)
        onDispose { drop.close() }
    }
    val first = remember { FocusRequester() }
    LaunchedEffect(Unit) { first.reach() }
    Box(Modifier.fillMaxSize().background(scheme.scrim.copy(alpha = 0.6f)), Alignment.Center) {
        Row(Modifier.width(720.dp).background(scheme.surfaceContainer, RoundedCornerShape(36.dp)).padding(28.dp), Arrangement.spacedBy(28.dp), Alignment.CenterVertically) {
            val to = address
            if (to != null) Code(to, Modifier.size(220.dp))
            Column(Modifier.weight(1f), Arrangement.spacedBy(12.dp)) {
                Text(title, color = scheme.onSurface, style = type.headlineMediumEmphasized)
                if (to != null) {
                    Text("Scan this with your phone, on the same Wi-Fi as the TV. Or open this in its browser:", color = scheme.onSurfaceVariant, style = type.bodyLarge)
                    Text(to.removePrefix("http://"), color = scheme.primary, style = type.titleLargeEmphasized)
                    Text("The page is gone as soon as this closes.", color = scheme.onSurfaceVariant, style = type.bodyMedium)
                } else Text(if (!allowed) "Android has to let Hearth talk to your phone over the Wi-Fi first." else "The TV isn't on a network, so your phone can't reach it.", color = scheme.onSurfaceVariant, style = type.bodyLarge)
                Pill("Cancel", Modifier.focusRequester(first), onClick = onGone)
            }
        }
    }
}

/** [text] for a phone's camera. Dark on white, whatever the theme is. */
@Composable
internal fun Code(text: String, modifier: Modifier) {
    val dots = remember(text) { QRCodeWriter().encode(text, BarcodeFormat.QR_CODE, 0, 0, mapOf(EncodeHintType.MARGIN to 0)) }
    Canvas(modifier.background(Color.White, RoundedCornerShape(24.dp)).padding(20.dp)) {
        val one = size.width / dots.width
        // A bit bigger than they are, so there are no lines in between.
        for (y in 0 until dots.height) for (x in 0 until dots.width) if (dots[x, y]) drawRect(Color.Black, Offset(x * one, y * one), Size(one + 0.5f, one + 0.5f))
    }
}
