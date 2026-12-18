package app.nuclear.android

import android.graphics.Color
import android.graphics.Typeface
import android.os.Bundle
import android.app.DownloadManager
import android.net.Uri
import android.os.Environment
import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.view.Gravity
import android.view.View
import android.view.inputmethod.EditorInfo
import android.widget.*
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.lifecycleScope
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject

class MainActivity : AppCompatActivity() {
    private val repo = MusicRepository()
    private lateinit var player: ExoPlayer
    private lateinit var root: LinearLayout
    private lateinit var content: LinearLayout
    private lateinit var nowPlaying: TextView
    private lateinit var searchInput: EditText
    private val results = mutableListOf<Track>()
    private val favorites = linkedMapOf<String, Track>()
    private val queue = mutableListOf<Track>()
    private var current: Track? = null
    private var pendingDownload: Pair<Track, AudioOption>? = null
    private val prefs by lazy { getSharedPreferences("nuclear", MODE_PRIVATE) }
    private val bg = Color.rgb(16, 17, 15)
    private val panel = Color.rgb(29, 31, 27)
    private val accent = Color.rgb(184, 243, 74)
    private val white = Color.rgb(244, 245, 239)
    private val muted = Color.rgb(157, 162, 149)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        player = ExoPlayer.Builder(this).build()
        loadFavorites()
        buildShell()
        showSearch()
    }

    private fun buildShell() {
        root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(bg)
            setPadding(dp(18), dp(18), dp(18), dp(8))
        }
        val brand = TextView(this).apply {
            text = "NUCLEAR"
            textSize = 25f
            letterSpacing = .18f
            setTextColor(accent)
            typeface = Typeface.DEFAULT_BOLD
        }
        root.addView(brand)
        val subtitle = TextView(this).apply {
            text = "Music, without the noise."
            textSize = 12f
            setTextColor(muted)
        }
        root.addView(subtitle)
        val tabs = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; setPadding(0, dp(18), 0, dp(12)) }
        listOf("Search", "Library", "Playlists").forEach { label ->
            val b = Button(this).apply {
                text = label
                isAllCaps = false
                setTextColor(white)
                setBackgroundTintList(android.content.res.ColorStateList.valueOf(panel))
                setOnClickListener { when(label) { "Search" -> showSearch(); "Library" -> showLibrary(); else -> showPlaylists() } }
            }
            tabs.addView(b, LinearLayout.LayoutParams(0, dp(44), 1f).apply { marginEnd = dp(6) })
        }
        root.addView(tabs)
        content = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        val scroll = ScrollView(this).apply { addView(content) }
        root.addView(scroll, LinearLayout.LayoutParams(-1, 0, 1f))
        val divider = View(this).apply { setBackgroundColor(panel) }
        root.addView(divider, LinearLayout.LayoutParams(-1, dp(1)))
        nowPlaying = TextView(this).apply {
            text = "Nothing playing"
            textSize = 13f
            setTextColor(white)
            setPadding(0, dp(12), 0, dp(8))
        }
        root.addView(nowPlaying)
        val controls = LinearLayout(this).apply { gravity = Gravity.CENTER; orientation = LinearLayout.HORIZONTAL }
        val previous = actionButton("−") { player.seekToPrevious() }
        val play = actionButton("PLAY / PAUSE") { if (player.isPlaying) player.pause() else player.play() }
        val next = actionButton("+") { player.seekToNext() }
        controls.addView(previous); controls.addView(play); controls.addView(next)
        root.addView(controls)
        setContentView(root)
    }

    private fun showSearch() {
        content.removeAllViews()
        searchInput = EditText(this).apply {
            hint = "Search tracks or artists"
            setHintTextColor(muted)
            setTextColor(white)
            textSize = 15f
            setSingleLine(true)
            imeOptions = EditorInfo.IME_ACTION_SEARCH
            setPadding(dp(12), 0, dp(12), 0)
            setBackgroundColor(panel)
            setOnEditorActionListener { _, action, _ ->
                if (action == EditorInfo.IME_ACTION_SEARCH) { search(text.toString()); true } else false
            }
        }
        content.addView(searchInput, LinearLayout.LayoutParams(-1, dp(52)))
        val searchButton = actionButton("SEARCH") { search(searchInput.text.toString()) }
        content.addView(searchButton)
        addSection("Discover music")
        addText("Search Audius and Internet Archive. Full tracks and downloadable files only.")
        addText("Choose a stream or an available file format. Quality depends on each source and track.")
    }

    private fun search(query: String) {
        if (query.isBlank()) return
        content.removeViews(2, (content.childCount - 2).coerceAtLeast(0))
        addText("Searching…")
        lifecycleScope.launch {
            val found = runCatching { repo.search(query) }.getOrElse {
                addText("Search failed: ${it.message ?: "network error"}")
                emptyList()
            }
            results.clear()
            results.addAll(found)
            content.removeViews(2, (content.childCount - 2).coerceAtLeast(0))
            if (found.isEmpty()) addText("No playable results found.")
            found.forEach { addTrackRow(it) }
        }
    }

    private fun showLibrary() {
        content.removeAllViews()
        addSection("Your library")
        if (favorites.isEmpty()) addText("No favorites yet. Add tracks with the ☆ button in search results.")
        favorites.values.forEach { addTrackRow(it) }
    }

    private fun showPlaylists() {
        content.removeAllViews()
        addSection("Queue")
        if (queue.isEmpty()) addText("Your play queue is empty.")
        queue.forEach { addTrackRow(it, false) }
        if (queue.isNotEmpty()) content.addView(actionButton("CLEAR QUEUE") { queue.clear(); showPlaylists() })
    }

    private fun addTrackRow(track: Track, allowFavorite: Boolean = true) {
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(12), dp(9), dp(6), dp(9))
            setBackgroundColor(panel)
        }
        val labels = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        labels.addView(TextView(this).apply { text = track.title; textSize = 14f; setTextColor(white); maxLines = 2; typeface = Typeface.DEFAULT_BOLD })
        labels.addView(TextView(this).apply { text = "${track.artist}  ·  ${track.source}"; textSize = 11f; setTextColor(muted); maxLines = 1 })
        labels.setOnClickListener { chooseAudio(track, false) }
        row.addView(labels, LinearLayout.LayoutParams(0, -2, 1f))
        if (allowFavorite) row.addView(actionButton(if (favorites.containsKey(track.id)) "★" else "☆") {
            if (favorites.containsKey(track.id)) favorites.remove(track.id) else favorites[track.id] = track
            saveFavorites()
            showLibraryIfVisible()
        })
        row.addView(actionButton("＋") { queue.add(track); Toast.makeText(this, "Added to queue", Toast.LENGTH_SHORT).show() })
        if (track.options.any { it.downloadable }) row.addView(actionButton("↓") { chooseAudio(track, true) })
        content.addView(row, LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = dp(6) })
    }

    private fun showLibraryIfVisible() { /* Keep current screen stable; changes persist immediately. */ }

    private fun play(track: Track, url: String = track.streamUrl) {
        current = track
        nowPlaying.text = "Loading: ${track.label()}"
        player.setMediaItem(MediaItem.fromUri(url))
        player.prepare()
        player.playWhenReady = true
        player.addListener(object : Player.Listener {
            override fun onPlaybackStateChanged(playbackState: Int) {
                if (playbackState == Player.STATE_READY) nowPlaying.text = "Playing: ${track.label()}"
                if (playbackState == Player.STATE_ENDED) nowPlaying.text = "Finished: ${track.label()}"
            }
            override fun onPlayerError(error: androidx.media3.common.PlaybackException) {
                nowPlaying.text = "Playback error: ${error.errorCodeName}"
            }
        })
    }

    private fun chooseAudio(track: Track, download: Boolean) {
        val choices = track.options.filter { !download || it.downloadable }
        if (choices.isEmpty()) {
            Toast.makeText(this, "No downloadable version is available for this track.", Toast.LENGTH_LONG).show()
            return
        }
        val labels = choices.map { it.label }.toTypedArray()
        androidx.appcompat.app.AlertDialog.Builder(this)
            .setTitle(if (download) "Download quality / format" else "Playback quality")
            .setItems(labels) { _, which ->
                val selected = choices[which]
                if (download) downloadTrack(track, selected) else play(track, selected.url)
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    private fun downloadTrack(track: Track, option: AudioOption) {
        if (Build.VERSION.SDK_INT <= 28 && checkSelfPermission(Manifest.permission.WRITE_EXTERNAL_STORAGE) != PackageManager.PERMISSION_GRANTED) {
            pendingDownload = track to option
            requestPermissions(arrayOf(Manifest.permission.WRITE_EXTERNAL_STORAGE), 7001)
            return
        }
        runCatching {
            val extension = option.url.substringBefore("?").substringAfterLast(".", "mp3").take(5)
            val safeName = (track.title + " - " + track.artist).replace(Regex("[\\\\/:*?\"<>|]"), "_").take(100)
            val request = DownloadManager.Request(Uri.parse(option.url))
                .setTitle(track.title)
                .setDescription("${track.artist} · ${option.label}")
                .setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED)
                .setAllowedOverMetered(true)
                .setAllowedOverRoaming(true)
                .setDestinationInExternalPublicDir(Environment.DIRECTORY_MUSIC, "$safeName.$extension")
            val manager = getSystemService(DOWNLOAD_SERVICE) as DownloadManager
            manager.enqueue(request)
            Toast.makeText(this, "Download started · Music folder", Toast.LENGTH_LONG).show()
        }.onFailure {
            Toast.makeText(this, "Download failed: ${it.message}", Toast.LENGTH_LONG).show()
        }
    }
    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, grantResults: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode == 7001) {
            val pending = pendingDownload
            pendingDownload = null
            if (grantResults.firstOrNull() == PackageManager.PERMISSION_GRANTED && pending != null) downloadTrack(pending.first, pending.second)
            else Toast.makeText(this, "Storage permission denied.", Toast.LENGTH_SHORT).show()
        }
    }

    private fun loadFavorites() {
        runCatching {
            val array = JSONArray(prefs.getString("favorites", "[]"))
            for (i in 0 until array.length()) {
                val o = array.getJSONObject(i)
                val t = Track(o.getString("id"), o.getString("title"), o.getString("artist"),
                    o.optString("album"), o.optString("artwork"), o.getString("url"), o.getString("source"), o.optLong("duration"))
                favorites[t.id] = t
            }
        }
    }

    private fun saveFavorites() {
        val array = JSONArray()
        favorites.values.forEach { t ->
            array.put(JSONObject().put("id", t.id).put("title", t.title).put("artist", t.artist)
                .put("album", t.album).put("artwork", t.artwork).put("url", t.streamUrl)
                .put("source", t.source).put("duration", t.durationMs))
        }
        prefs.edit().putString("favorites", array.toString()).apply()
    }

    private fun addSection(value: String) {
        content.addView(TextView(this).apply {
            text = value; textSize = 19f; setTextColor(white); typeface = Typeface.DEFAULT_BOLD
            setPadding(0, dp(14), 0, dp(10))
        })
    }

    private fun addText(value: String) {
        content.addView(TextView(this).apply { text = value; textSize = 13f; setTextColor(muted); setPadding(0, dp(6), 0, dp(6)) })
    }

    private fun actionButton(value: String, action: () -> Unit): Button =
        Button(this).apply {
            text = value; textSize = 11f; isAllCaps = false; setTextColor(accent)
            setBackgroundTintList(android.content.res.ColorStateList.valueOf(panel))
            setPadding(dp(8), 0, dp(8), 0)
            setOnClickListener { action() }
        }

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()

    override fun onDestroy() {
        player.release()
        super.onDestroy()
    }
}
