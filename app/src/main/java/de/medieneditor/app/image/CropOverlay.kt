package de.medieneditor.app.image

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import kotlin.math.hypot

enum class DragMode { NONE, MOVE, TOP_LEFT, TOP_RIGHT, BOTTOM_LEFT, BOTTOM_RIGHT }

/** Zuschnitt in normierten Koordinaten (0..1) relativ zum Bild. */
data class CropRect(val left: Float, val top: Float, val right: Float, val bottom: Float) {

    val width get() = right - left
    val height get() = bottom - top

    /**
     * Verschiebt den Rahmen oder zieht an einer Ecke.
     * [aspect] = gewünschtes Verhältnis Breite/Höhe in normierten Einheiten (null = frei).
     */
    fun drag(mode: DragMode, dx: Float, dy: Float, aspect: Float?): CropRect {
        if (mode == DragMode.NONE) return this
        if (mode == DragMode.MOVE) {
            val nl = (left + dx).coerceIn(0f, 1f - width)
            val nt = (top + dy).coerceIn(0f, 1f - height)
            return CropRect(nl, nt, nl + width, nt + height)
        }
        if (aspect == null) {
            return when (mode) {
                DragMode.TOP_LEFT -> copy(
                    left = (left + dx).coerceIn(0f, right - MIN),
                    top = (top + dy).coerceIn(0f, bottom - MIN)
                )
                DragMode.TOP_RIGHT -> copy(
                    right = (right + dx).coerceIn(left + MIN, 1f),
                    top = (top + dy).coerceIn(0f, bottom - MIN)
                )
                DragMode.BOTTOM_LEFT -> copy(
                    left = (left + dx).coerceIn(0f, right - MIN),
                    bottom = (bottom + dy).coerceIn(top + MIN, 1f)
                )
                DragMode.BOTTOM_RIGHT -> copy(
                    right = (right + dx).coerceIn(left + MIN, 1f),
                    bottom = (bottom + dy).coerceIn(top + MIN, 1f)
                )
                else -> this
            }
        }
        // Festes Seitenverhältnis: Breite aus dx, Höhe folgt; gegenüberliegende Ecke bleibt fix.
        val growsLeft = mode == DragMode.TOP_LEFT || mode == DragMode.BOTTOM_LEFT
        val newW = (width + if (growsLeft) -dx else dx).coerceAtLeast(MIN)
        val newH = newW / aspect
        val candidate = when (mode) {
            DragMode.TOP_LEFT -> CropRect(right - newW, bottom - newH, right, bottom)
            DragMode.TOP_RIGHT -> CropRect(left, bottom - newH, left + newW, bottom)
            DragMode.BOTTOM_LEFT -> CropRect(right - newW, top, right, top + newH)
            DragMode.BOTTOM_RIGHT -> CropRect(left, top, left + newW, top + newH)
            else -> this
        }
        val eps = 0.0001f
        val fits = candidate.left >= -eps && candidate.top >= -eps &&
            candidate.right <= 1f + eps && candidate.bottom <= 1f + eps && newH >= MIN
        return if (fits) candidate else this
    }

    companion object {
        const val MIN = 0.08f
        val FULL = CropRect(0f, 0f, 1f, 1f)

        /** Größtmöglicher zentrierter Rahmen mit dem normierten Seitenverhältnis [aspect]. */
        fun forAspect(aspect: Float?): CropRect {
            if (aspect == null) return FULL
            val (w, h) = if (aspect >= 1f) 1f to 1f / aspect else aspect to 1f
            val l = (1f - w) / 2f
            val t = (1f - h) / 2f
            return CropRect(l, t, l + w, t + h)
        }
    }
}

@Composable
fun CropOverlay(
    crop: CropRect,
    normalizedAspect: Float?,
    onCropChange: (CropRect) -> Unit,
    modifier: Modifier = Modifier,
) {
    val currentCrop by rememberUpdatedState(crop)
    val currentAspect by rememberUpdatedState(normalizedAspect)
    val onChange by rememberUpdatedState(onCropChange)
    val touchRadius = with(LocalDensity.current) { 32.dp.toPx() }

    Canvas(
        modifier.pointerInput(Unit) {
            var mode = DragMode.NONE
            var working = currentCrop
            detectDragGestures(
                onDragStart = { pos ->
                    working = currentCrop
                    mode = hitTest(working, pos, size.width.toFloat(), size.height.toFloat(), touchRadius)
                },
                onDragEnd = { mode = DragMode.NONE },
                onDragCancel = { mode = DragMode.NONE },
                onDrag = { change, amount ->
                    if (mode != DragMode.NONE) {
                        change.consume()
                        working = working.drag(
                            mode,
                            amount.x / size.width,
                            amount.y / size.height,
                            currentAspect
                        )
                        onChange(working)
                    }
                }
            )
        }
    ) {
        val l = crop.left * size.width
        val t = crop.top * size.height
        val r = crop.right * size.width
        val b = crop.bottom * size.height
        val dim = Color.Black.copy(alpha = 0.55f)

        // Abgedunkelter Bereich außerhalb
        drawRect(dim, Offset.Zero, Size(size.width, t))
        drawRect(dim, Offset(0f, b), Size(size.width, size.height - b))
        drawRect(dim, Offset(0f, t), Size(l, b - t))
        drawRect(dim, Offset(r, t), Size(size.width - r, b - t))

        // Drittel-Linien
        val grid = Color.White.copy(alpha = 0.45f)
        val stroke1 = 1.dp.toPx()
        for (i in 1..2) {
            val x = l + (r - l) * i / 3f
            val y = t + (b - t) * i / 3f
            drawLine(grid, Offset(x, t), Offset(x, b), stroke1)
            drawLine(grid, Offset(l, y), Offset(r, y), stroke1)
        }

        // Rahmen + Eckgriffe
        drawRect(Color.White, Offset(l, t), Size(r - l, b - t), style = Stroke(2.dp.toPx()))
        val handle = 9.dp.toPx()
        listOf(Offset(l, t), Offset(r, t), Offset(l, b), Offset(r, b)).forEach {
            drawCircle(Color.White, handle, it)
        }
    }
}

private fun hitTest(c: CropRect, p: Offset, w: Float, h: Float, radius: Float): DragMode {
    val l = c.left * w
    val t = c.top * h
    val r = c.right * w
    val b = c.bottom * h
    fun near(x: Float, y: Float) = hypot(p.x - x, p.y - y) <= radius
    return when {
        near(l, t) -> DragMode.TOP_LEFT
        near(r, t) -> DragMode.TOP_RIGHT
        near(l, b) -> DragMode.BOTTOM_LEFT
        near(r, b) -> DragMode.BOTTOM_RIGHT
        p.x in l..r && p.y in t..b -> DragMode.MOVE
        else -> DragMode.NONE
    }
}
