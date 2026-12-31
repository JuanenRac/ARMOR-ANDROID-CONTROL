// =============================================================================
// ARMOR-ANDROID-CONTROL - app/src/main/java/es/electrohobby3d/armor/MediaViewer.kt
// Copyright (C) 2026 JuanenRac (Electro Hobby 3D) <electrohobby3d@gmail.com>
// GPL-3.0-or-later - see LICENSE
// =============================================================================
// ARMOR-ANDROID-CONTROL - looking at a photo or a video kept on the server.
// Copyright (C) 2026 JuanenRac (Electro Hobby 3D). GPL-3.0-or-later.
package es.electrohobby3d.armor

import android.graphics.BitmapFactory
import android.net.Uri
import android.widget.MediaController
import android.widget.VideoView
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import es.electrohobby3d.armor.model.MediaItem
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.net.HttpURLConnection
import java.net.URL

/** A photo or a video of the evidence library, in a window: the photo is drawn, the video plays with the controls of the phone. Both are asked for with the session the app holds. */
@Composable
fun MediaViewerDialog(item: MediaItem, url: String, cookie: Pair<String, String>?, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss, containerColor = ArmorColors.SurfaceRaised,
        title = { Text(if (item.kind == "snapshot") tr("Foto") else tr("Vídeo")) },
        text = {
            Box(Modifier.fillMaxWidth().height(300.dp).clip(RoundedCornerShape(12.dp)).background(Color.Black), contentAlignment = Alignment.Center) {
                if (item.kind == "snapshot") StillPicture(url, cookie)
                else Clip(url, cookie)
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text(tr("Cerrar")) } },
    )
}

private const val MAX_PICTURE_BYTES = 12 * 1024 * 1024
private const val MAX_VIDEO_BYTES = 200L * 1024 * 1024

/** The answer for a file of the library, asked with the same certificate rules as the rest of the app and without following redirects. The caller disconnects it. */
private fun openMedia(url: String, cookie: Pair<String, String>?): HttpURLConnection {
    TrustPins.checkScheme(url)
    val connection = URL(url).openConnection() as HttpURLConnection
    connection.instanceFollowRedirects = false
    TrustPins.apply(connection, connection.url.host)
    connection.connectTimeout = 8_000; connection.readTimeout = 20_000
    cookie?.let { connection.setRequestProperty("Cookie", "${it.first}=${it.second}") }
    return connection
}

/** The video is fetched by the app into a temporary file of its cache and played from there; the file is removed when the window closes. */
@Composable
private fun Clip(url: String, cookie: Pair<String, String>?) {
    val cache = LocalContext.current.cacheDir
    val file = remember(url) { java.io.File(cache, "evidence-${java.util.UUID.randomUUID()}.mp4") }
    DisposableEffect(file) { onDispose { file.delete() } }
    val fetched by produceState<Result<java.io.File>?>(null, url) {
        value = withContext(Dispatchers.IO) {
            runCatching {
                val connection = openMedia(url, cookie)
                try {
                    if (connection.responseCode != 200) error("HTTP ${connection.responseCode}")
                    connection.inputStream.use { stream -> file.outputStream().use { out -> copyUpTo(stream, out, MAX_VIDEO_BYTES) } }
                    file
                } finally { connection.disconnect() }
            }
        }
    }
    when (val shown = fetched) {
        null -> CircularProgressIndicator()
        else -> shown.fold(
            onSuccess = { local ->
                AndroidView(
                    modifier = Modifier.fillMaxSize(),
                    factory = { context ->
                        VideoView(context).apply {
                            setMediaController(MediaController(context).also { it.setAnchorView(this) })
                            setVideoURI(Uri.fromFile(local))
                            setOnPreparedListener { start() }
                        }
                    },
                    onRelease = { it.stopPlayback() },
                )
            },
            onFailure = { Text(tr("No se pudo abrir"), color = MaterialTheme.colorScheme.error) },
        )
    }
}

/** Copies [stream] to [out] and fails when it is longer than [limit] bytes. */
internal fun copyUpTo(stream: java.io.InputStream, out: java.io.OutputStream, limit: Long) {
    val buffer = ByteArray(64 * 1024)
    var total = 0L
    while (true) {
        val count = stream.read(buffer)
        if (count < 0) return
        total += count
        if (total > limit) throw java.io.IOException("too large")
        out.write(buffer, 0, count)
    }
}

@Composable
private fun StillPicture(url: String, cookie: Pair<String, String>?) {
    val picture by produceState<Result<android.graphics.Bitmap>?>(null, url) {
        value = withContext(Dispatchers.IO) {
            runCatching {
                val connection = openMedia(url, cookie)
                try {
                    if (connection.responseCode != 200) error("HTTP ${connection.responseCode}")
                    val bytes = connection.inputStream.use { stream -> readUpTo(stream, MAX_PICTURE_BYTES) }   // readNBytes exists only from Android 13
                    BitmapFactory.decodeByteArray(bytes, 0, bytes.size) ?: error(tr("La imagen no se pudo leer"))
                } finally { connection.disconnect() }
            }
        }
    }
    when (val shown = picture) {
        null -> CircularProgressIndicator()
        else -> shown.fold(
            onSuccess = { Image(it.asImageBitmap(), tr("Foto guardada"), Modifier.fillMaxSize(), contentScale = ContentScale.Fit) },
            onFailure = { Text(it.message ?: tr("No se pudo abrir"), color = MaterialTheme.colorScheme.error) },
        )
    }
}

/** Up to [limit] bytes of [stream] (less if it ends first). */
private fun readUpTo(stream: java.io.InputStream, limit: Int): ByteArray {
    val buffer = ByteArray(limit)
    var read = 0
    while (read < limit) {
        val count = stream.read(buffer, read, limit - read)
        if (count < 0) break
        read += count
    }
    return buffer.copyOf(read)
}
