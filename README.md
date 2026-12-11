# Music Player Widget (Android App & Glance Widget)

Diese Beispiel-App ist ein kompakter **Musik-Player**, an dem sich die Entwicklung von **Android-Home-Screen-Widgets** Schritt für Schritt nachvollziehen lässt. Sie besteht aus zwei Teilen:

1. Einer **Haupt-App** mit **Jetpack Compose** und **MVVM-Architektur**.
2. Einem **interaktiven Home-Screen-Widget** mit **Jetpack Compose Glance**.

Beide Teile zeigen immer denselben Zustand: Wechselt man in der App den Song, ändert sich das Widget. Tippt man im Widget auf *Next*, zeigt die geöffnete App sofort den neuen Song.

> **Hinweis:** Die App spielt keinen echten Ton ab. Sie dient als Lehrbeispiel dafür, wie Titel, Interpret, Album-Cover und Play-Status zwischen App und Startbildschirm synchron gehalten werden.

---

## 📂 Projektstruktur

```text
com.example.musicplayerwidget/
│
├── data/
│   ├── model/
│   │   └── Song.kt                       <-- Datenmodell & zentrale Cover-Ermittlung
│   └── repository/
│       ├── SongRepository.kt             <-- Statische Mock-Daten (Songs 1–5)
│       └── MusicPlayerStateRepository.kt <-- Gemeinsamer Player-Zustand (SharedPreferences + StateFlow)
│
├── viewmodel/
│   └── PlayerViewModel.kt                <-- Zustand der App, beobachtet das Repository
│
├── ui/
│   ├── screens/
│   │   └── PlayerScreen.kt               <-- Compose-UI der Haupt-App
│   └── MusicWidgetPreview.kt             <-- Android-Studio-Vorschau des Widgets
│
├── MusicPlayerGlanceWidget.kt            <-- Glance-Widget, Layout, Sync-Funktion & ActionCallbacks
└── MainActivity.kt                       <-- Einstiegspunkt der App, meldet die Widget-Vorschau an

res/
├── xml/music_widget_provider.xml         <-- Widget-Metadaten (Größe, Resize, Vorschau)
├── layout/widget_preview.xml             <-- Statische Picker-Vorschau (Android 12–14)
└── drawable/cover_1.png … cover_5.png    <-- Album-Cover
```

---

## 🧭 Architektur auf einen Blick

```text
            ┌───────────────────────────────┐
            │  MusicPlayerStateRepository   │  ← einzige Quelle der Wahrheit
            │  (SharedPreferences+StateFlow)│
            └───────▲───────────────┬───────┘
                    │               │ collect (StateFlow)
         syncPlayerState()          ▼
        ┌───────────┴──────┐   ┌───────────────┐
        │  ActionCallbacks │   │ PlayerViewModel│ ──► PlayerScreen (Compose)
        │  (Widget-Klicks) │   └───────┬───────┘
        └───────────┬──────┘           │ syncPlayerState()
                    ▼                  ▼
            ┌──────────────────────────────────┐
            │ Glance-State aller Widget-       │ ──► MusicWidgetContent (Glance)
            │ Instanzen + updateAll()          │
            └──────────────────────────────────┘
```

Jede Änderung, ob aus der App oder aus dem Widget, läuft über **eine** Funktion: `syncPlayerState()`. Sie schreibt den neuen Zustand ins Repository und in alle Widgets.

---

## 🔍 Code-Erklärung (Datei für Datei)

### 1. Das Datenmodell (`data/model/Song.kt`)

```kotlin
data class Song(
    val id: Int,
    val title: String,
    val artist: String,
    val duration: Int,
    val coverUrl: String
) {
    val coverResId: Int
        get() = when (coverUrl) {
            "cover_1" -> R.drawable.cover_1
            "cover_2" -> R.drawable.cover_2
            "cover_3" -> R.drawable.cover_3
            "cover_4" -> R.drawable.cover_4
            "cover_5" -> R.drawable.cover_5
            else -> R.drawable.ic_launcher_foreground
        }
}
```
* `Song` ist eine unveränderliche Datenklasse.
* **`coverResId`** ermittelt an einer zentralen Stelle die passende Bild-Ressource. App und Widget nutzen beide diese Property und zeigen dadurch garantiert dasselbe Cover.

---

### 2. Der gemeinsame Zustand (`MusicPlayerStateRepository.kt`)

```kotlin
object MusicPlayerStateRepository {
    private val _songIndex = MutableStateFlow(0)
    val songIndex: StateFlow<Int> = _songIndex.asStateFlow()

    private val _isPlaying = MutableStateFlow(false)
    val isPlaying: StateFlow<Boolean> = _isPlaying.asStateFlow()

    fun refresh(context: Context) { /* lädt den Zustand aus den SharedPreferences */ }

    fun setSongIndex(context: Context, index: Int) {
        _songIndex.value = index
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit(commit = true) { putInt(KEY_SONG_INDEX, index) }
    }
}
```
* App und Widget haben unterschiedliche Lebenszyklen. Ein Widget-Klick kann z. B. ausgeführt werden, während die App gar nicht geöffnet ist. Deshalb liegt der Zustand **dauerhaft in SharedPreferences**.
* **`StateFlow`**: Zusätzlich hält das Repository den Zustand als beobachtbaren Flow. Die App abonniert ihn und sieht Änderungen aus dem Widget sofort.
* **`commit = true`** schreibt synchron statt im Hintergrund (`apply()`). Damit ist der Wert garantiert gespeichert, bevor Widget oder App ihn wieder lesen.

---

### 3. Das Widget (`MusicPlayerGlanceWidget.kt`)

```kotlin
class MusicPlayerGlanceWidget : GlanceAppWidget() {
    override val stateDefinition: GlanceStateDefinition<*> = PreferencesGlanceStateDefinition

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        provideContent {
            val prefs = currentState<Preferences>()
            val currentIndex = prefs[MusicKeys.SONG_INDEX] ?: 0
            val isPlaying = prefs[MusicKeys.IS_PLAYING] ?: false

            val songs = SongRepository.getAllSongs()
            val song = songs.getOrNull(currentIndex) ?: songs.firstOrNull()

            MusicWidgetContent(song = song, isPlaying = isPlaying)
        }
    }

    override suspend fun providePreview(context: Context, widgetCategory: Int) {
        provideContent {
            MusicWidgetContent(song = SongRepository.getAllSongs().firstOrNull(), isPlaying = true)
        }
    }
}
```
* **`GlanceAppWidget`** ist die Basisklasse jedes Glance-Widgets. Glance übersetzt die Compose-artige UI im Hintergrund in klassische Android-`RemoteViews`.
* **`PreferencesGlanceStateDefinition`**: Jede Widget-Instanz bekommt ihren eigenen, DataStore-basierten Zustand.
* **`currentState<Preferences>()`** liest Song-Index und Play-Status. Ändert sich dieser Zustand, zeichnet Glance das Widget automatisch neu.
* **`getOrNull(...) ?: firstOrNull()`**: Ein ungültiger Index oder eine leere Liste führt nicht zum Absturz.
* **`providePreview()`** erzeugt die Vorschau, die ab Android 15 in der Widget-Auswahl erscheint (siehe Abschnitt 8).

---

### 4. Das Widget-Layout (`MusicWidgetContent`)

```kotlin
private val TitleColor = ColorProvider(day = Color.White, night = Color.White)
private val ArtistColor = ColorProvider(day = Color.LightGray, night = Color.LightGray)

@Composable
fun MusicWidgetContent(song: Song?, isPlaying: Boolean) {
    GlanceTheme {
        Box(
            modifier = GlanceModifier
                .fillMaxWidth()
                .height(100.dp)
                .background(Color(0xFF222222))
                .padding(12.dp)
                .clickable(actionStartActivity<MainActivity>()),
            contentAlignment = Alignment.Center
        ) {
            if (song == null) {
                Text("Keine Songs verfügbar", style = TextStyle(color = ArtistColor))
                return@Box
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Image(provider = ImageProvider(song.coverResId), contentDescription = "Album Art",
                      modifier = GlanceModifier.size(64.dp))
                Spacer(modifier = GlanceModifier.width(16.dp))
                Column(modifier = GlanceModifier.defaultWeight()) {
                    Text(song.title, style = TextStyle(color = TitleColor, fontWeight = FontWeight.Bold))
                    Text(song.artist, style = TextStyle(color = ArtistColor))
                    Row {
                        Image(
                            provider = ImageProvider(android.R.drawable.ic_media_next),
                            contentDescription = "Next",
                            modifier = GlanceModifier.clickable(actionRunCallback<NextActionCallback>())
                        )
                        // Previous & Play/Pause analog
                    }
                }
            }
        }
    }
}
```
* **Glance statt Material:** Alle UI-Bausteine kommen aus `androidx.glance.*` (`androidx.glance.text.Text`, `androidx.glance.layout.Row` …), nicht aus `androidx.compose.material3`.
* **`GlanceModifier`** ersetzt den normalen Compose-`Modifier`.
* **`ColorProvider(day, night)`** (aus `androidx.glance.color`) ersetzt `Color` als Textfarbe. Pro Farbe kann man einen Wert für den hellen und den dunklen Modus angeben.
* **`ImageProvider(resId)`** ersetzt `painterResource` und lädt Drawables widget-kompatibel.
* **Zwei Arten von Klicks:**
  * `actionStartActivity<MainActivity>()`: Ein Tipp auf den Hintergrund öffnet die App.
  * `actionRunCallback<NextActionCallback>()`: Ein Tipp auf einen Button führt Code im Hintergrund aus, **ohne** die App zu öffnen.
* Dieselbe Funktion wird für das Widget, die Picker-Vorschau und die Android-Studio-Vorschau genutzt. So sehen alle drei immer gleich aus.

---

### 5. Zentrale Synchronisation (`syncPlayerState`)

```kotlin
suspend fun syncPlayerState(context: Context, songIndex: Int, isPlaying: Boolean) {
    MusicPlayerStateRepository.setSongIndex(context, songIndex)
    MusicPlayerStateRepository.setIsPlaying(context, isPlaying)

    val glanceIds = GlanceAppWidgetManager(context).getGlanceIds(MusicPlayerGlanceWidget::class.java)
    glanceIds.forEach { id ->
        updateAppWidgetState(context, PreferencesGlanceStateDefinition, id) { prefs ->
            prefs.toMutablePreferences().apply {
                this[MusicKeys.SONG_INDEX] = songIndex
                this[MusicKeys.IS_PLAYING] = isPlaying
            }
        }
    }
    MusicPlayerGlanceWidget().updateAll(context)
}
```
* **Ein Weg für alle Änderungen:** App und Widget rufen beide diese Funktion auf.
* **Schritt 1:** Der neue Zustand wird im Repository gespeichert. Die App bekommt ihn über den `StateFlow` mit.
* **Schritt 2:** `GlanceAppWidgetManager.getGlanceIds()` findet **alle** platzierten Instanzen des Widgets. `updateAppWidgetState` schreibt in jede **denselben** Wert, damit mehrere Widgets nie auseinanderlaufen.
* **Schritt 3:** `updateAll()` zeichnet alle Widgets sofort neu.
* Die Funktion ist `suspend`, weil das Schreiben in den Widget-State asynchron passiert.

---

### 6. Die Interaktions-Callbacks (`ActionCallback`)

```kotlin
class NextActionCallback : ActionCallback {
    override suspend fun onAction(context: Context, glanceId: GlanceId, parameters: ActionParameters) {
        val size = SongRepository.getAllSongs().size
        if (size == 0) return
        MusicPlayerStateRepository.refresh(context)
        val next = (MusicPlayerStateRepository.songIndex.value + 1).mod(size)
        syncPlayerState(context, next, MusicPlayerStateRepository.isPlaying.value)
    }
}
```
* **`ActionCallback`** läuft im Hintergrund, wenn im Widget ein Button mit `actionRunCallback<...>()` angetippt wird.
* Ablauf bei einem Klick:
  1. Den aktuellen Zustand aus dem Repository laden (`refresh`).
  2. Den nächsten Index **einmal** berechnen. `mod` liefert auch bei −1 einen gültigen Index, deshalb springt *Previous* vom ersten Song zum letzten.
  3. Mit `syncPlayerState()` an App und alle Widgets verteilen.
* `PrevActionCallback` und `PlayPauseActionCallback` funktionieren genauso.

---

### 7. Das App-ViewModel (`viewmodel/PlayerViewModel.kt`)

```kotlin
class PlayerViewModel(application: Application) : AndroidViewModel(application) {
    private val _currentSongIndex = mutableIntStateOf(0)
    val currentSongIndex: State<Int> = _currentSongIndex

    init {
        MusicPlayerStateRepository.refresh(application)
        viewModelScope.launch {
            MusicPlayerStateRepository.songIndex.collect { _currentSongIndex.intValue = it }
        }
        viewModelScope.launch {
            MusicPlayerStateRepository.isPlaying.collect { _isPlaying.value = it }
        }
    }

    fun nextSong() {
        if (songs.isEmpty()) return
        sync((_currentSongIndex.intValue + 1).mod(songs.size), _isPlaying.value)
    }

    private fun sync(index: Int, playing: Boolean) {
        viewModelScope.launch { syncPlayerState(getApplication(), index, playing) }
    }
}
```
* **Widget → App:** Im `init` abonniert das ViewModel die `StateFlow`s des Repositorys (`collect`). Tippt man im Widget auf *Next*, aktualisiert sich die geöffnete App sofort.
* **App → Widget:** `nextSong()`, `previousSong()` und `playPause()` berechnen nur den neuen Wert und übergeben ihn an `syncPlayerState()`.
* **`viewModelScope`**: `syncPlayerState` ist eine `suspend`-Funktion und läuft deshalb in einer Coroutine. Sie wird automatisch abgebrochen, wenn das ViewModel zerstört wird.

---

### 8. Widget-Vorschau in der Widget-Auswahl (`MainActivity.kt`)

```kotlin
private fun publishWidgetPreview() {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.VANILLA_ICE_CREAM) return
    lifecycleScope.launch {
        try {
            GlanceAppWidgetManager(applicationContext)
                .setWidgetPreviews(MusicPlayerGlanceReceiver::class)
        } catch (_: Exception) { /* z. B. Rate-Limit – beim nächsten Start erneut */ }
    }
}
```
* Ab **Android 15** kann die Widget-Auswahl eine echte, aus Code erzeugte Vorschau zeigen. Sie stammt aus `providePreview()` (Abschnitt 3).
* Das System zeigt sie aber erst, nachdem die App sie mit **`setWidgetPreviews()`** angemeldet hat. Die `MainActivity` macht das bei jedem Start.
* Ältere Android-Versionen nutzen die Einträge `previewLayout` und `previewImage` aus den Widget-Metadaten (Abschnitt 10).

---

### 9. Das Compose UI der App (`ui/screens/PlayerScreen.kt`)

```kotlin
@Composable
fun PlayerScreen(viewModel: PlayerViewModel = viewModel()) {
    val isPlaying by viewModel.isPlaying
    val currentSong = viewModel.currentSong ?: return  // leere Liste → Platzhalter

    Column(...) {
        Image(painter = painterResource(id = currentSong.coverResId), contentDescription = "Album Cover")
        Text(text = currentSong.title)
        Text(text = currentSong.artist)
        IconButton(onClick = { viewModel.nextSong() }) {
            Icon(imageVector = Icons.Default.SkipNext, contentDescription = "Next")
        }
    }
}
```
* `PlayerScreen` liest die States des ViewModels. Ändern sie sich, z. B. durch einen Klick im Widget, setzt Compose die betroffenen UI-Teile automatisch neu zusammen (**Recomposition**).
* Gut zum Vergleich mit Abschnitt 4: Hier stehen die normalen Compose-Bausteine (`Modifier`, `painterResource`, Material3), im Widget die Glance-Gegenstücke.

---

### 10. Registrierung: Receiver, Manifest & Metadaten

```kotlin
class MusicPlayerGlanceReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = MusicPlayerGlanceWidget()
}
```

```xml
<!-- AndroidManifest.xml -->
<receiver android:name=".MusicPlayerGlanceReceiver" android:exported="true">
    <intent-filter>
        <action android:name="android.appwidget.action.APPWIDGET_UPDATE" />
    </intent-filter>
    <meta-data
        android:name="android.appwidget.provider"
        android:resource="@xml/music_widget_provider" />
</receiver>
```

```xml
<!-- res/xml/music_widget_provider.xml -->
<appwidget-provider
    android:minWidth="280dp"
    android:minHeight="100dp"
    android:updatePeriodMillis="86400000"
    android:resizeMode="horizontal|vertical"
    android:widgetCategory="home_screen"
    android:previewImage="@drawable/cover_1"
    android:previewLayout="@layout/widget_preview" />
```
* **`GlanceAppWidgetReceiver`** verbindet die System-Broadcasts von Android mit der Widget-Klasse.
* **`APPWIDGET_UPDATE`**: Ohne diesen Intent-Filter erscheint das Widget nicht in der Widget-Auswahl.
* **`minWidth` / `minHeight`** bestimmen die Startgröße (hier ein flaches Mini-Player-Querformat).
* **`resizeMode`**: Nutzer können das Widget in beide Richtungen vergrößern.
* **`updatePeriodMillis`**: automatische Aktualisierung durch das System (hier alle 24 h). Alle anderen Updates kommen über `syncPlayerState()`.
* **`previewLayout`** (ab Android 12) und **`previewImage`** (älter): statische Vorschau in der Widget-Auswahl, solange keine generierte Vorschau angemeldet ist.

---

### 11. Vorschau in Android Studio (`ui/MusicWidgetPreview.kt`)

```kotlin
@OptIn(ExperimentalGlancePreviewApi::class)
@Preview(widthDp = 280, heightDp = 100)
@Composable
fun MusicWidgetContentPreview() {
    MusicWidgetContent(song = SongRepository.getAllSongs().firstOrNull(), isPlaying = true)
}
```
* Glance hat eine **eigene `@Preview`-Annotation** (`androidx.glance.preview.Preview`), nicht die aus Compose.
* Sie rendert die **echte** Widget-Funktion `MusicWidgetContent`. Die IDE-Vorschau zeigt also genau das, was später auf dem Homescreen erscheint.
* Benötigte Abhängigkeiten: `androidx.glance:glance-preview` und `androidx.glance:glance-appwidget-preview`. Die API ist noch als experimentell markiert, daher `@OptIn`.

---

## ⚠️ Typische Stolpersteine

1. **Falsche Imports:** `Text`, `Row`, `Image` usw. gibt es in Compose **und** in Glance. Im Widget müssen es immer die `androidx.glance.*`-Varianten sein.
2. **Receiver vergessen:** Ohne `<receiver>` im Manifest taucht das Widget nicht in der Auswahl auf.
3. **Mehrere Widget-Instanzen:** Ein Nutzer kann das Widget mehrfach platzieren. Zustandsänderungen müssen deshalb an **alle** `glanceIds` gehen, und der neue Wert wird nur einmal berechnet.
4. **Zustand nur an einer Stelle:** Alle Änderungen laufen über `syncPlayerState()`. Würden App und Widget den Zustand getrennt pflegen, liefen sie früher oder später auseinander.
5. **Leere Daten:** Widgets sollten bei fehlenden Daten einen Platzhalter zeigen statt abzustürzen. Ein abgestürztes Widget zeigt auf dem Homescreen nur noch eine Fehlermeldung.
6. **Picker-Vorschau ab Android 15:** `providePreview()` allein reicht nicht. Die Vorschau muss zusätzlich mit `setWidgetPreviews()` angemeldet werden.

---

## 🚀 Fazit

Dieses Projekt zeigt an einem überschaubaren Beispiel, wie ein Glance-Widget aufgebaut, registriert und gestaltet wird, und wie App und Widget über einen gemeinsamen Zustand synchron bleiben.
