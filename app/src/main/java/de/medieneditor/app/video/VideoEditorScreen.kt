@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)

package de.medieneditor.app.video

import android.media.MediaMetadataRetriever
import android.net.Uri
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.RangeSlider
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.MediaItem
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.PlayerView
import de.medieneditor.app.util.MediaSaver
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Locale
import kotlin.math.max
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun VideoEditorScreen(uri: Uri, onBack: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val snackbar = remember { SnackbarHostState() }

    // ---------- Player ----------
    val player = remember(uri) {
        ExoPlayer.Builder(context).build().apply {
            setMediaItem(MediaItem.fromUri(uri))
            prepare()
        }
    }
    val exporter = remember { VideoExporter(context) }
    DisposableEffect(player) {
        onDispose {
            player.release()
            exporter.cancel()
        }
    }

    // ---------- Zustand ----------
    var durationMs by remember { mutableLongStateOf(0L) }
    var range by remember { mutableStateOf(0f..1f) }
    var removeAudio by remember { mutableStateOf(false) }
    var rotation by remember { mutableIntStateOf(0) }
    var filter by remember { mutableStateOf(VideoFilter.NONE) }
    var brightness by remember { mutableStateOf(0f) }
    var contrast by remember { mutableStateOf(0f) }
    var resolution by remember { mutableStateOf(VideoResolution.ORIGINAL) }
    var exporting by remember { mutableStateOf(false) }
    var progress by remember { mutableIntStateOf(0) }

    LaunchedEffect(uri) {
        val d = withContext(Dispatchers.IO) {
            val r = MediaMetadataRetriever()
            try {
                r.setDataSource(context, uri)
                r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L
            } catch (e: Exception) {
                0L
            } finally {
                r.release()
            }
        }
        durationMs = d
        range = 0f..max(d, 1L).toFloat()
    }

    // Vorschau im gewählten Bereich in Schleife abspielen
    LaunchedEffect(player) {
        while (true) {
            delay(100)
            if (durationMs > 0 && player.isPlaying && player.currentPosition >= range.endInclusive.toLong()) {
                player.seekTo(range.start.toLong())
            }
        }
    }

    fun startExport() {
        if (durationMs <= 0) return
        player.pause()
        exporting = true
        progress = 0
        val settings = VideoEditSettings(
            startMs = range.start.toLong(),
            endMs = range.endInclusive.toLong(),
            removeAudio = removeAudio,
            rotation = rotation,
            filter = filter,
            brightness = brightness,
            contrast = contrast,
            resolution = resolution,
        )
        exporter.export(uri, settings) { result ->
            scope.launch {
                if (!exporting) return@launch // abgebrochen
                val saved = result.mapCatching { file ->
                    val savedUri = withContext(Dispatchers.IO) { MediaSaver.saveVideo(context, file) }
                    file.delete()
                    exporter.release()
                    savedUri
                }
                exporting = false
                saved.onSuccess { savedUri ->
                    val r = snackbar.showSnackbar(
                        "Gespeichert in Filme/MedienEditor",
                        actionLabel = "Teilen",
                        duration = SnackbarDuration.Long
                    )
                    if (r == SnackbarResult.ActionPerformed) MediaSaver.share(context, savedUri, "video/mp4")
                }.onFailure {
                    snackbar.showSnackbar("Export fehlgeschlagen: ${it.message}")
                }
            }
        }
        scope.launch {
            while (exporting) {
                exporter.progress()?.let { progress = it }
                delay(250)
            }
        }
    }

    Scaffold(
        snackbarHost = { SnackbarHost(snackbar) },
        topBar = {
            TopAppBar(
                title = { Text("Video") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Zurück")
                    }
                },
                actions = {
                    TextButton(onClick = { startExport() }, enabled = durationMs > 0 && !exporting) {
                        Text("Exportieren")
                    }
                }
            )
        }
    ) { padding ->
        Column(
            Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
        ) {
            AndroidView(
                factory = { ctx ->
                    PlayerView(ctx).apply {
                        this.player = player
                        useController = true
                    }
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(280.dp)
            )

            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {

                // ---------- Kürzen ----------
                Section("Kürzen")
                val maxRange = max(durationMs, 1L).toFloat()
                RangeSlider(
                    value = range,
                    onValueChange = { new ->
                        val startChanged = new.start != range.start
                        range = new
                        player.seekTo(if (startChanged) new.start.toLong() else new.endInclusive.toLong())
                    },
                    valueRange = 0f..maxRange,
                    enabled = durationMs > 0
                )
                Text(
                    "${formatMs(range.start.toLong())} – ${formatMs(range.endInclusive.toLong())}" +
                        "   (Länge ${formatMs((range.endInclusive - range.start).toLong())})",
                    style = MaterialTheme.typography.bodyMedium
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = {
                        val pos = player.currentPosition.toFloat().coerceAtMost(range.endInclusive - 100f)
                        range = pos.coerceAtLeast(0f)..range.endInclusive
                    }) { Text("Start hier") }
                    OutlinedButton(onClick = {
                        val pos = player.currentPosition.toFloat().coerceAtLeast(range.start + 100f)
                        range = range.start..pos.coerceAtMost(maxRange)
                    }) { Text("Ende hier") }
                }

                HorizontalDivider()

                // ---------- Ton ----------
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Ton entfernen", modifier = Modifier.weight(1f))
                    Switch(checked = removeAudio, onCheckedChange = { removeAudio = it })
                }

                HorizontalDivider()

                // ---------- Drehen ----------
                Section("Drehen")
                ChipRow(
                    options = listOf(0, 90, 180, 270),
                    selected = rotation,
                    label = { if (it == 0) "0°" else "↺ $it°" },
                    onSelect = { rotation = it }
                )

                // ---------- Filter ----------
                Section("Filter")
                ChipRow(
                    options = VideoFilter.entries,
                    selected = filter,
                    label = { it.label },
                    onSelect = { filter = it }
                )

                // ---------- Licht ----------
                Section("Licht")
                LabeledSlider("Helligkeit", brightness, -0.5f..0.5f) { brightness = it }
                LabeledSlider("Kontrast", contrast, -0.6f..0.6f) { contrast = it }

                // ---------- Auflösung ----------
                Section("Auflösung")
                ChipRow(
                    options = VideoResolution.entries,
                    selected = resolution,
                    label = { it.label },
                    onSelect = { resolution = it }
                )

                Text(
                    "Drehung, Filter, Licht und Auflösung werden beim Export angewendet. " +
                        "Das Ergebnis wird als MP4 (H.264) in Filme/MedienEditor gespeichert.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                Button(
                    onClick = { startExport() },
                    enabled = durationMs > 0 && !exporting,
                    modifier = Modifier.fillMaxWidth()
                ) { Text("Video exportieren") }

                Spacer(Modifier.height(24.dp))
            }
        }
    }

    if (exporting) {
        AlertDialog(
            onDismissRequest = {},
            title = { Text("Video wird exportiert") },
            text = {
                Column {
                    LinearProgressIndicator(
                        progress = { progress / 100f },
                        modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(Modifier.height(8.dp))
                    Text("$progress %")
                }
            },
            confirmButton = {},
            dismissButton = {
                TextButton(onClick = {
                    exporter.cancel()
                    exporting = false
                }) { Text("Abbrechen") }
            }
        )
    }
}

@Composable
private fun Section(title: String) {
    Text(title, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun <T> ChipRow(options: List<T>, selected: T, label: (T) -> String, onSelect: (T) -> Unit) {
    Row(
        Modifier.horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        options.forEach { o ->
            FilterChip(selected = o == selected, onClick = { onSelect(o) }, label = { Text(label(o)) })
        }
    }
}

@Composable
private fun LabeledSlider(
    label: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    onChange: (Float) -> Unit,
) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(label, modifier = Modifier.width(90.dp))
        Slider(value = value, onValueChange = onChange, valueRange = range, modifier = Modifier.weight(1f))
        Text(
            "${(value * 100).roundToInt()}",
            textAlign = TextAlign.End,
            modifier = Modifier.width(44.dp)
        )
    }
}

private fun formatMs(ms: Long): String {
    val totalSec = ms / 1000
    val tenth = (ms % 1000) / 100
    return String.format(Locale.GERMANY, "%d:%02d,%d", totalSec / 60, totalSec % 60, tenth)
}
