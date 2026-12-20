@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)

package de.medieneditor.app.image

import android.graphics.Bitmap
import android.net.Uri
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.TabRow
import androidx.compose.material3.Slider
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import de.medieneditor.app.util.MediaSaver
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt

enum class ImageTool(val label: String) {
    CROP("Zuschneiden"),
    ROTATE("Drehen"),
    FILTER("Filter"),
    ADJUST("Anpassen"),
}

enum class CropAspect(val label: String, val ratio: Float?) {
    FREE("Frei", null),
    SQUARE("1:1", 1f),
    R4_3("4:3", 4f / 3f),
    R3_4("3:4", 3f / 4f),
    R16_9("16:9", 16f / 9f),
    R9_16("9:16", 9f / 16f),
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ImageEditorScreen(uri: Uri, onBack: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val snackbar = remember { SnackbarHostState() }

    var original by remember { mutableStateOf<Bitmap?>(null) }
    var loadError by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(uri) {
        try {
            original = ImageProcessor.loadBitmap(context, uri)
        } catch (e: Exception) {
            loadError = e.message ?: "Bild konnte nicht geladen werden"
        }
    }

    var rotation by remember { mutableIntStateOf(0) }
    var flipH by remember { mutableStateOf(false) }
    var flipV by remember { mutableStateOf(false) }
    var crop by remember { mutableStateOf(CropRect.FULL) }
    var aspect by remember { mutableStateOf(CropAspect.FREE) }
    var adj by remember { mutableStateOf(ImageAdjustments()) }
    var tool by remember { mutableStateOf(ImageTool.CROP) }
    var showOriginal by remember { mutableStateOf(false) }
    var saving by remember { mutableStateOf(false) }

    val transformed = remember(original, rotation, flipH, flipV) {
        original?.let { ImageProcessor.transform(it, rotation, flipH, flipV) }
    }
    val preview = remember(transformed, crop, tool) {
        transformed?.let { if (tool == ImageTool.CROP) it else ImageProcessor.crop(it, crop) }
    }
    val previewImage = remember(preview) { preview?.asImageBitmap() }
    val thumb = remember(transformed, crop) {
        transformed?.let { ImageProcessor.thumbnail(ImageProcessor.crop(it, crop), 180).asImageBitmap() }
    }
    val matrix = remember(adj) { ImageProcessor.colorMatrix(adj) }
    val colorFilter = remember(matrix) { ColorFilter.colorMatrix(ColorMatrix(matrix)) }

    fun resetGeometry() {
        crop = CropRect.FULL
        aspect = CropAspect.FREE
    }

    fun save() {
        val src = transformed ?: return
        scope.launch {
            saving = true
            val result = runCatching {
                withContext(Dispatchers.Default) {
                    val bmp = ImageProcessor.render(src, crop, matrix)
                    MediaSaver.saveImage(context, bmp)
                }
            }
            saving = false
            result.onSuccess { saved ->
                val r = snackbar.showSnackbar(
                    "Gespeichert in Bilder/MedienEditor",
                    actionLabel = "Teilen",
                    duration = SnackbarDuration.Long
                )
                if (r == SnackbarResult.ActionPerformed) MediaSaver.share(context, saved, "image/jpeg")
            }.onFailure {
                snackbar.showSnackbar("Fehler beim Speichern: ${it.message}")
            }
        }
    }

    Scaffold(
        snackbarHost = { SnackbarHost(snackbar) },
        topBar = {
            TopAppBar(
                title = { Text("Bild") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Zurück")
                    }
                },
                actions = {
                    TextButton(onClick = { showOriginal = !showOriginal }) {
                        Text(if (showOriginal) "Nachher" else "Vorher")
                    }
                    IconButton(onClick = {
                        rotation = 0; flipH = false; flipV = false
                        adj = ImageAdjustments()
                        resetGeometry()
                    }) {
                        Icon(Icons.Filled.Refresh, contentDescription = "Zurücksetzen")
                    }
                    IconButton(onClick = { save() }, enabled = transformed != null && !saving) {
                        if (saving) CircularProgressIndicator(Modifier.size(22.dp), strokeWidth = 2.dp)
                        else Icon(Icons.Filled.Check, contentDescription = "Speichern")
                    }
                }
            )
        }
    ) { padding ->
        Column(
            Modifier
                .fillMaxSize()
                .padding(padding)
        ) {
            // ---------- Vorschau ----------
            Box(
                Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .padding(16.dp),
                contentAlignment = Alignment.Center
            ) {
                when {
                    loadError != null -> Text(
                        "Fehler: $loadError",
                        color = MaterialTheme.colorScheme.error,
                        textAlign = TextAlign.Center
                    )
                    preview == null || previewImage == null -> CircularProgressIndicator()
                    else -> {
                        val ratio = preview.width.toFloat() / preview.height
                        Box(Modifier.aspectRatio(ratio)) {
                            Image(
                                bitmap = previewImage,
                                contentDescription = "Vorschau",
                                modifier = Modifier.fillMaxSize(),
                                contentScale = ContentScale.FillBounds,
                                colorFilter = if (showOriginal) null else colorFilter
                            )
                            if (tool == ImageTool.CROP) {
                                CropOverlay(
                                    crop = crop,
                                    normalizedAspect = aspect.ratio?.let { it / ratio },
                                    onCropChange = { crop = it },
                                    modifier = Modifier.fillMaxSize()
                                )
                            }
                        }
                    }
                }
            }

            // ---------- Werkzeug-Bereich ----------
            Surface(tonalElevation = 2.dp) {
                Column {
                    Box(
                        Modifier
                            .fillMaxWidth()
                            .height(170.dp)
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        when (tool) {
                            ImageTool.CROP -> CropPanel(
                                selected = aspect,
                                onSelect = { a ->
                                    aspect = a
                                    val img = transformed
                                    val imgRatio = if (img != null) img.width.toFloat() / img.height else 1f
                                    crop = CropRect.forAspect(a.ratio?.let { it / imgRatio })
                                }
                            )
                            ImageTool.ROTATE -> RotatePanel(
                                onRotateLeft = { rotation = (rotation + 270) % 360; resetGeometry() },
                                onRotateRight = { rotation = (rotation + 90) % 360; resetGeometry() },
                                onFlipH = { flipH = !flipH; resetGeometry() },
                                onFlipV = { flipV = !flipV; resetGeometry() },
                            )
                            ImageTool.FILTER -> FilterPanel(
                                thumb = thumb,
                                adjustments = adj,
                                onSelect = { adj = adj.copy(filter = it) }
                            )
                            ImageTool.ADJUST -> AdjustPanel(adj = adj, onChange = { adj = it })
                        }
                    }
                    TabRow(selectedTabIndex = tool.ordinal) {
                        ImageTool.entries.forEach { t ->
                            Tab(
                                selected = tool == t,
                                onClick = { tool = t },
                                text = { Text(t.label, maxLines = 1) }
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CropPanel(selected: CropAspect, onSelect: (CropAspect) -> Unit) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(
            "Ecken ziehen zum Zuschneiden, Mitte ziehen zum Verschieben",
            style = MaterialTheme.typography.bodySmall
        )
        Row(
            Modifier
                .horizontalScroll(rememberScrollState())
                .padding(top = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            CropAspect.entries.forEach { a ->
                FilterChip(
                    selected = a == selected,
                    onClick = { onSelect(a) },
                    label = { Text(a.label) }
                )
            }
        }
    }
}

@Composable
private fun RotatePanel(
    onRotateLeft: () -> Unit,
    onRotateRight: () -> Unit,
    onFlipH: () -> Unit,
    onFlipV: () -> Unit,
) {
    Row(
        Modifier.horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        OutlinedButton(onClick = onRotateLeft) { Text("⟲ 90°") }
        OutlinedButton(onClick = onRotateRight) { Text("⟳ 90°") }
        OutlinedButton(onClick = onFlipH) { Text("⇆ Spiegeln") }
        OutlinedButton(onClick = onFlipV) { Text("⇅ Spiegeln") }
    }
}

@Composable
private fun FilterPanel(
    thumb: androidx.compose.ui.graphics.ImageBitmap?,
    adjustments: ImageAdjustments,
    onSelect: (ImageFilter) -> Unit,
) {
    if (thumb == null) return
    LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        items(ImageFilter.entries) { f ->
            val filter = remember(f, adjustments) {
                ColorFilter.colorMatrix(ColorMatrix(ImageProcessor.colorMatrix(adjustments.copy(filter = f))))
            }
            val selected = f == adjustments.filter
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier
                    .width(84.dp)
                    .clickable { onSelect(f) }
            ) {
                Image(
                    bitmap = thumb,
                    contentDescription = f.label,
                    contentScale = ContentScale.Crop,
                    colorFilter = filter,
                    modifier = Modifier
                        .size(76.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .then(
                            if (selected) Modifier.border(
                                BorderStroke(3.dp, MaterialTheme.colorScheme.primary),
                                RoundedCornerShape(10.dp)
                            ) else Modifier
                        )
                )
                Text(
                    f.label,
                    style = MaterialTheme.typography.labelMedium,
                    color = if (selected) MaterialTheme.colorScheme.primary else Color.Unspecified,
                    modifier = Modifier.padding(top = 4.dp)
                )
            }
        }
    }
}

@Composable
private fun AdjustPanel(adj: ImageAdjustments, onChange: (ImageAdjustments) -> Unit) {
    Column(Modifier.fillMaxWidth()) {
        AdjustSlider("Helligkeit", adj.brightness) { onChange(adj.copy(brightness = it)) }
        AdjustSlider("Kontrast", adj.contrast) { onChange(adj.copy(contrast = it)) }
        AdjustSlider("Sättigung", adj.saturation) { onChange(adj.copy(saturation = it)) }
        AdjustSlider("Wärme", adj.warmth) { onChange(adj.copy(warmth = it)) }
    }
}

@Composable
private fun AdjustSlider(label: String, value: Float, onChange: (Float) -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.height(34.dp)) {
        Text(label, style = MaterialTheme.typography.bodySmall, modifier = Modifier.width(80.dp))
        Slider(
            value = value,
            onValueChange = onChange,
            valueRange = -1f..1f,
            modifier = Modifier.weight(1f)
        )
        Text(
            "${(value * 100).roundToInt()}",
            style = MaterialTheme.typography.bodySmall,
            textAlign = TextAlign.End,
            modifier = Modifier.width(40.dp)
        )
    }
}
