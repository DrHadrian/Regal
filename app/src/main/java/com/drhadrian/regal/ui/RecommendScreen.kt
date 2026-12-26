package com.drhadrian.regal.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.os.Build
import android.util.Log
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import com.drhadrian.regal.Album
import com.drhadrian.regal.Mix
import com.drhadrian.regal.R
import com.drhadrian.regal.RegalModel
import com.drhadrian.regal.Recommend
import com.drhadrian.regal.clock
import java.io.File
import java.io.IOException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
fun RecommendAlbumScreen(model: RegalModel, album: Album) {
    var rating by rememberSaveable { mutableStateOf(album.vinyls > 0) }
    var note by rememberSaveable { mutableStateOf(album.note.isNotEmpty()) }
    var line by rememberSaveable { mutableStateOf("") }
    val best = Recommend.best(album)
    val opinion = if (rating && album.vinyls > 0) word(album.vinyls) else null
    val start = stringResource(R.string.start_with)
    val said = listOf(line.trim(), if (note) album.note else "").filter { it.isNotEmpty() }
    Sending(model, album.title, { Recommend.album(album, opinion, said, start) }, {
        if (album.vinyls > 0) Option(stringResource(R.string.show_rating), rating) { rating = it }
        if (album.note.isNotEmpty()) Option(stringResource(R.string.show_note), note) { note = it }
        Line(line) { line = it }
    }) {
        Row(Modifier.fillMaxWidth().padding(start = Side, end = Side, top = 24.dp), Arrangement.spacedBy(16.dp), Alignment.Bottom) {
            Sleeve(album, Tall)
            Column(Modifier.weight(1f).padding(bottom = 12.dp), Arrangement.spacedBy(4.dp)) {
                Text(album.title, style = MaterialTheme.typography.titleLarge, maxLines = 3, overflow = TextOverflow.Ellipsis)
                Text(album.year?.let { stringResource(R.string.year_artist, album.artist, it) } ?: album.artist, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2, overflow = TextOverflow.Ellipsis)
                if (rating && album.vinyls > 0) Vinyls(album.vinyls, ground = MaterialTheme.colorScheme.surfaceContainer)
            }
        }
        Board()
        Column(Modifier.padding(Side), Arrangement.spacedBy(8.dp)) {
            said.forEach { Text(it, style = MaterialTheme.typography.bodyLarge) }
            if (best.isNotEmpty()) Text(start, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            best.forEach { Song(it.title, it.seconds) }
        }
    }
}

@Composable
fun RecommendMixScreen(model: RegalModel, mix: Mix) {
    val tunes = model.tunes(mix)
    var line by rememberSaveable { mutableStateOf(mix.line) }
    Sending(model, mix.name, { Recommend.mix(mix.name, line.trim(), tunes) }, { Line(line) { line = it } }) {
        Row(Modifier.fillMaxWidth().padding(start = Side, end = Side, top = 24.dp), Arrangement.spacedBy(16.dp), Alignment.Bottom) {
            MixSleeve(mix.name, tunes, Tall)
            Column(Modifier.weight(1f).padding(bottom = 12.dp), Arrangement.spacedBy(4.dp)) {
                Text(mix.name, style = MaterialTheme.typography.titleLarge, maxLines = 3, overflow = TextOverflow.Ellipsis)
                Text(songsText(tunes), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        Board()
        Column(Modifier.padding(Side), Arrangement.spacedBy(8.dp)) {
            if (line.isNotBlank()) Text(line.trim(), style = MaterialTheme.typography.bodyLarge)
            tunes.forEach { Song("${it.track.title}, ${it.album.artist}", it.track.seconds) }
        }
    }
}

@Composable
private fun Song(title: String, seconds: Int) {
    Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(12.dp)) {
        Text(title, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
        if (seconds > 0) Text(clock(seconds), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun Option(text: String, on: Boolean, onChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth().toggleable(on, role = Role.Switch, onValueChange = onChange).heightIn(min = 56.dp).padding(horizontal = Side), verticalAlignment = Alignment.CenterVertically) {
        Text(text, Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
        Switch(on, null)
    }
}

@Composable
private fun Line(line: String, onChange: (String) -> Unit) = TextField(line, { onChange(it.take(280)) }, Modifier.fillMaxWidth().padding(horizontal = Side, vertical = 8.dp), label = { Text(stringResource(R.string.add_line)) }, colors = fieldColors())

/** The card just as it is sent, what can be changed about it, and the two ways to send it. */
@Composable
private fun Sending(model: RegalModel, name: String, text: () -> String, options: @Composable () -> Unit, card: @Composable () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val layer = rememberGraphicsLayer()
    var busy by remember { mutableStateOf(false) }
    Column(Modifier.fillMaxSize().imePadding()) {
        Top(model::back, stringResource(R.string.recommend))
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
            Column(
                Modifier.fillMaxWidth().drawWithContent {
                    layer.record { this@drawWithContent.drawContent() }
                    drawLayer(layer)
                }.background(MaterialTheme.colorScheme.surfaceContainer),
            ) { card() }
            Column(Modifier.padding(vertical = 8.dp)) { options() }
        }
        Buttons {
            JoinedButton(stringResource(R.string.copy_text), true) {
                context.getSystemService(ClipboardManager::class.java).setPrimaryClip(ClipData.newPlainText(name, text()))
                // Newer phones say so themselves.
                if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) model.copied()
            }
            JoinedButton(stringResource(R.string.send_picture), false, icon = R.drawable.ic_share, enabled = !busy) {
                busy = true
                scope.launch {
                    try {
                        val picture = layer.toImageBitmap().asAndroidBitmap()
                        context.startActivity(withContext(Dispatchers.IO) { sending(context, name, picture, text()) })
                    } catch (e: IOException) {
                        Log.e("Regal", "The picture can't be written", e)
                        model.shareFailed()
                    } finally {
                        busy = false
                    }
                }
            }
        }
    }
}

private fun sending(context: Context, name: String, picture: Bitmap, text: String): Intent {
    val file = File(context.cacheDir, "shared").apply { mkdirs() }.let { File(it, "regal.png") }
    file.outputStream().use { picture.compress(Bitmap.CompressFormat.PNG, 100, it) }
    val uri = FileProvider.getUriForFile(context, "${context.packageName}.files", file)
    val send = Intent(Intent.ACTION_SEND).setType("image/png").putExtra(Intent.EXTRA_STREAM, uri).putExtra(Intent.EXTRA_TEXT, text).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    send.clipData = ClipData.newRawUri(name, uri)
    return Intent.createChooser(send, null)
}
