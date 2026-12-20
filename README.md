# Medien Editor – Android-App für Bild- und Videobearbeitung

Kotlin · Jetpack Compose (Material 3) · Media3 (ExoPlayer + Transformer) · Android 10+

## Funktionen

**Bild**
- Zuschneiden mit Ziehrahmen (Frei, 1:1, 4:3, 3:4, 16:9, 9:16), Drittel-Raster
- Drehen (90° links/rechts), horizontal/vertikal spiegeln
- 9 Filter mit Live-Vorschaubildern: Original, Lebhaft, Warm, Kalt, Vintage, Sepia, S/W, Noir, Negativ
- Regler: Helligkeit, Kontrast, Sättigung, Wärme (live)
- Vorher/Nachher-Vergleich, Zurücksetzen
- Speichern als JPEG in **Bilder/MedienEditor**, danach direkt teilen

**Video**
- Vorschau mit Player, Abspielen in Schleife innerhalb des gewählten Bereichs
- Kürzen per Bereichsregler oder „Start hier / Ende hier“ an der aktuellen Position
- Ton entfernen
- Drehen (90/180/270°), Filter (S/W, Negativ), Helligkeit, Kontrast
- Auflösung verkleinern (1080p, 720p, 480p)
- Hardware-beschleunigter Export (H.264/AAC MP4) mit Fortschrittsanzeige und Abbrechen
- Speichern in **Filme/MedienEditor**, danach direkt teilen

**Allgemein**
- Keine Speicher-Berechtigungen nötig (System-Foto-Picker + MediaStore)
- Aus der Galerie über „Teilen“ oder „Bearbeiten mit“ aufrufbar
- Dynamische Farben (Material You) ab Android 12, sonst eigenes dunkles Design

## APK bauen

### Variante A – ohne PC, direkt vom Handy (GitHub Actions)
1. Auf github.com ein neues (privates) Repository anlegen.
2. Den Inhalt dieses Ordners hochladen („Add file → Upload files“, ZIP vorher entpacken).
   Wichtig: der versteckte Ordner `.github/workflows` muss mit hoch.
3. Unter **Actions** startet „APK bauen“ automatisch (oder per „Run workflow“).
4. Nach ca. 5–8 Minuten unten bei **Artifacts** `MedienEditor-APK` herunterladen,
   entpacken und `app-debug.apk` oder `app-release.apk` installieren
   (Installation aus unbekannten Quellen erlauben).

### Variante B – Android Studio (PC)
1. Ordner in Android Studio öffnen („Open“), Gradle-Sync abwarten.
2. Handy per USB verbinden → ▶ Run, oder **Build → Build APK(s)**.
3. Die APK liegt unter `app/build/outputs/apk/debug/app-debug.apk`.

### Variante C – Kommandozeile
```
./gradlew assembleDebug        # Debug-APK
./gradlew assembleRelease      # verkleinerte Release-APK (mit Debug-Schlüssel signiert)
```
Voraussetzungen: JDK 17+ und Android SDK (Platform 35), `ANDROID_HOME` gesetzt oder `local.properties` mit `sdk.dir=…`.

## Projektstruktur
```
app/src/main/java/de/medieneditor/app/
├── MainActivity.kt            Navigation, Teilen/Bearbeiten-Intents
├── ui/HomeScreen.kt           Startbildschirm (Bild oder Video wählen)
├── ui/theme/Theme.kt          Material-3-Design
├── image/ImageEditorScreen.kt Bildeditor-Oberfläche
├── image/CropOverlay.kt       Zuschneide-Rahmen mit Gesten
├── image/ImageProcessor.kt    Laden, Drehen, Zuschneiden, Farbmatrix-Filter, Export
├── video/VideoEditorScreen.kt Videoeditor-Oberfläche mit Player
├── video/VideoExporter.kt     Export mit Media3 Transformer + GL-Effekten
└── util/MediaSaver.kt         Speichern in der Galerie, Teilen
```

## Versionen
Gradle 8.14.3 · Android Gradle Plugin 8.7.3 · Kotlin 2.1.0 · Compose BOM 2024.12.01 · Media3 1.5.1 · compileSdk/targetSdk 35 · minSdk 29

## Ideen für später
Text und Sticker aufs Bild, Schärfen/Weichzeichnen, Video-Geschwindigkeit, Musik unterlegen,
mehrere Clips aneinanderhängen (Media3 `Composition`), Video-Filter live in der Vorschau.
