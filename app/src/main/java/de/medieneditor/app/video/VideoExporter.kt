package de.medieneditor.app.video

import android.content.Context
import android.net.Uri
import androidx.annotation.OptIn
import androidx.media3.common.Effect
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.util.UnstableApi
import androidx.media3.effect.Brightness
import androidx.media3.effect.Contrast
import androidx.media3.effect.Presentation
import androidx.media3.effect.RgbFilter
import androidx.media3.effect.ScaleAndRotateTransformation
import androidx.media3.transformer.Composition
import androidx.media3.transformer.EditedMediaItem
import androidx.media3.transformer.Effects
import androidx.media3.transformer.ExportException
import androidx.media3.transformer.ExportResult
import androidx.media3.transformer.ProgressHolder
import androidx.media3.transformer.Transformer
import java.io.File

enum class VideoFilter(val label: String) {
    NONE("Original"),
    GRAYSCALE("S/W"),
    INVERT("Negativ"),
}

enum class VideoResolution(val label: String, val height: Int?) {
    ORIGINAL("Original", null),
    P1080("1080p", 1080),
    P720("720p", 720),
    P480("480p", 480),
}

data class VideoEditSettings(
    val startMs: Long = 0,
    val endMs: Long = 0,
    val removeAudio: Boolean = false,
    /** Drehung gegen den Uhrzeigersinn in Grad (0/90/180/270). */
    val rotation: Int = 0,
    val filter: VideoFilter = VideoFilter.NONE,
    /** -1..1, 0 = unverändert */
    val brightness: Float = 0f,
    /** -1..1, 0 = unverändert */
    val contrast: Float = 0f,
    val resolution: VideoResolution = VideoResolution.ORIGINAL,
)

/**
 * Exportiert ein Video mit Media3 Transformer (Hardware-Encoder, H.264/AAC).
 * Muss vom Hauptthread aus benutzt werden; Callbacks kommen ebenfalls auf dem Hauptthread.
 */
@OptIn(UnstableApi::class)
class VideoExporter(private val context: Context) {

    private var transformer: Transformer? = null
    private var outputFile: File? = null

    fun export(uri: Uri, s: VideoEditSettings, onResult: (Result<File>) -> Unit) {
        cancel()

        val clipping = MediaItem.ClippingConfiguration.Builder()
            .setStartPositionMs(s.startMs)
            .setEndPositionMs(s.endMs)
            .build()
        val mediaItem = MediaItem.Builder()
            .setUri(uri)
            .setClippingConfiguration(clipping)
            .build()

        val videoEffects = buildList<Effect> {
            if (s.rotation % 360 != 0) {
                add(ScaleAndRotateTransformation.Builder().setRotationDegrees(s.rotation.toFloat()).build())
            }
            when (s.filter) {
                VideoFilter.GRAYSCALE -> add(RgbFilter.createGrayscaleFilter())
                VideoFilter.INVERT -> add(RgbFilter.createInvertedFilter())
                VideoFilter.NONE -> Unit
            }
            if (s.brightness != 0f) add(Brightness(s.brightness.coerceIn(-1f, 1f)))
            if (s.contrast != 0f) add(Contrast(s.contrast.coerceIn(-1f, 1f)))
            s.resolution.height?.let { add(Presentation.createForHeight(it)) }
        }

        val edited = EditedMediaItem.Builder(mediaItem)
            .setRemoveAudio(s.removeAudio)
            .setEffects(Effects(emptyList(), videoEffects))
            .build()

        val out = File(context.cacheDir, "export_${System.currentTimeMillis()}.mp4")
        outputFile = out

        val t = Transformer.Builder(context)
            .setVideoMimeType(MimeTypes.VIDEO_H264)
            .setAudioMimeType(MimeTypes.AUDIO_AAC)
            .addListener(object : Transformer.Listener {
                override fun onCompleted(composition: Composition, exportResult: ExportResult) {
                    transformer = null
                    onResult(Result.success(out))
                }

                override fun onError(
                    composition: Composition,
                    exportResult: ExportResult,
                    exportException: ExportException,
                ) {
                    transformer = null
                    out.delete()
                    onResult(Result.failure(exportException))
                }
            })
            .build()
        transformer = t
        t.start(edited, out.absolutePath)
    }

    /** Fortschritt 0..100 oder null, wenn (noch) unbekannt. */
    fun progress(): Int? {
        val t = transformer ?: return null
        val holder = ProgressHolder()
        return if (t.getProgress(holder) == Transformer.PROGRESS_STATE_AVAILABLE) holder.progress else null
    }

    fun cancel() {
        transformer?.cancel()
        transformer = null
        outputFile?.delete()
        outputFile = null
    }

    /** Nach erfolgreichem Speichern aufrufen, damit cancel() die Datei nicht mehr anfasst. */
    fun release() {
        outputFile = null
    }
}
