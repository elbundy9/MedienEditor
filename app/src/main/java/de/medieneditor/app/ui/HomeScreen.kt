@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)

package de.medieneditor.app.ui

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts.PickVisualMedia
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(onImagePicked: (Uri) -> Unit, onVideoPicked: (Uri) -> Unit) {
    val pickImage = rememberLauncherForActivityResult(PickVisualMedia()) { uri ->
        if (uri != null) onImagePicked(uri)
    }
    val pickVideo = rememberLauncherForActivityResult(PickVisualMedia()) { uri ->
        if (uri != null) onVideoPicked(uri)
    }

    Scaffold(topBar = { TopAppBar(title = { Text("Medien Editor") }) }) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Text(
                "Was möchtest du bearbeiten?",
                style = MaterialTheme.typography.titleLarge
            )
            ModeCard(
                emoji = "🖼️",
                title = "Bild bearbeiten",
                subtitle = "Zuschneiden, drehen, spiegeln, Filter, Helligkeit, Kontrast, Sättigung, Wärme",
                onClick = { pickImage.launch(PickVisualMediaRequest(PickVisualMedia.ImageOnly)) }
            )
            ModeCard(
                emoji = "🎬",
                title = "Video bearbeiten",
                subtitle = "Kürzen, Ton entfernen, drehen, Filter, Helligkeit, Kontrast, Auflösung",
                onClick = { pickVideo.launch(PickVisualMediaRequest(PickVisualMedia.VideoOnly)) }
            )
            Spacer(Modifier.height(8.dp))
            Text(
                "Tipp: In der Galerie kannst du auch „Teilen → Medien Editor“ wählen.\n" +
                    "Ergebnisse landen in Bilder/MedienEditor bzw. Filme/MedienEditor.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun ModeCard(emoji: String, title: String, subtitle: String, onClick: () -> Unit) {
    ElevatedCard(onClick = onClick, modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(20.dp)) {
            Text(emoji, fontSize = 36.sp)
            Spacer(Modifier.height(8.dp))
            Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(4.dp))
            Text(subtitle, style = MaterialTheme.typography.bodyMedium)
        }
    }
}
