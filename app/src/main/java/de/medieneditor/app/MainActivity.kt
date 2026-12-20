package de.medieneditor.app

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.core.content.IntentCompat
import de.medieneditor.app.image.ImageEditorScreen
import de.medieneditor.app.ui.HomeScreen
import de.medieneditor.app.ui.theme.MedienEditorTheme
import de.medieneditor.app.video.VideoEditorScreen

sealed interface Screen {
    data object Home : Screen
    data class Image(val uri: Uri) : Screen
    data class Video(val uri: Uri) : Screen
}

class MainActivity : ComponentActivity() {

    /** Medium, das per "Teilen" oder "Bearbeiten mit" an die App übergeben wurde. */
    private var incoming by mutableStateOf<Screen?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        incoming = screenFromIntent(intent)

        setContent {
            MedienEditorTheme {
                var screen by remember { mutableStateOf<Screen>(Screen.Home) }

                LaunchedEffect(incoming) {
                    incoming?.let {
                        screen = it
                        incoming = null
                    }
                }

                when (val s = screen) {
                    Screen.Home -> HomeScreen(
                        onImagePicked = { screen = Screen.Image(it) },
                        onVideoPicked = { screen = Screen.Video(it) }
                    )

                    is Screen.Image -> {
                        BackHandler { screen = Screen.Home }
                        ImageEditorScreen(uri = s.uri, onBack = { screen = Screen.Home })
                    }

                    is Screen.Video -> {
                        BackHandler { screen = Screen.Home }
                        VideoEditorScreen(uri = s.uri, onBack = { screen = Screen.Home })
                    }
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        incoming = screenFromIntent(intent)
    }

    private fun screenFromIntent(intent: Intent?): Screen? {
        if (intent == null) return null
        val uri: Uri = when (intent.action) {
            Intent.ACTION_SEND -> IntentCompat.getParcelableExtra(intent, Intent.EXTRA_STREAM, Uri::class.java)
            Intent.ACTION_EDIT, Intent.ACTION_VIEW -> intent.data
            else -> null
        } ?: return null
        val type = intent.type ?: contentResolver.getType(uri) ?: return null
        return when {
            type.startsWith("image/") -> Screen.Image(uri)
            type.startsWith("video/") -> Screen.Video(uri)
            else -> null
        }
    }
}
