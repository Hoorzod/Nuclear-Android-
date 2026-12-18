package app.nuclear.android

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.net.URLEncoder
import java.util.concurrent.TimeUnit

interface MusicProvider {
    val name: String
    suspend fun search(query: String): List<Track>
}

class MusicRepository {
    private val client = OkHttpClient.Builder()
        .callTimeout(35, TimeUnit.SECONDS)
        .build()

    private suspend fun get(url: String): String = withContext(Dispatchers.IO) {
        val request = Request.Builder().url(url)
            .header("User-Agent", "NuclearAndroid/1.0")
            .header("Accept", "application/json")
            .build()
        client.newCall(request).execute().use { response ->
            if (!response.isSuccessful) error("HTTP ${response.code}")
            response.body?.string() ?: error("Empty response")
        }
    }

    private fun enc(value: String) = URLEncoder.encode(value, "UTF-8")

    private val audius = object : MusicProvider {
        override val name = "Audius"
        override suspend fun search(query: String): List<Track> {
            val root = JSONObject(get("https://api.audius.co/v1/tracks/search?query=${enc(query)}&limit=25&app_name=NuclearAndroid"))
            val items = root.optJSONArray("data") ?: return emptyList()
            val out = mutableListOf<Track>()
            for (i in 0 until items.length()) {
                val item = items.optJSONObject(i) ?: continue
                val id = item.optString("id")
                if (id.isBlank()) continue
                val title = item.optString("title", "Unknown")
                val user = item.optJSONObject("user")
                val artist = user?.optString("name") ?: "Unknown"
                val stream = "https://api.audius.co/v1/tracks/$id/stream?app_name=NuclearAndroid"
                val options = mutableListOf(AudioOption("MP3 · 320 kbps stream", stream, false))
                if (item.optBoolean("is_downloadable", false)) {
                    options += AudioOption("Original file · artist-enabled download",
                        "https://api.audius.co/v1/tracks/$id/download?app_name=NuclearAndroid", true)
                }
                out += Track(
                    id = "audius:$id", title = title, artist = artist,
                    album = item.optString("album"),
                    artwork = item.optJSONObject("artwork")?.optString("1000x1000") ?: "",
                    streamUrl = stream, source = name,
                    durationMs = item.optLong("duration") * 1000L,
                    options = options
                )
            }
            return out
        }
    }

    private val archive = object : MusicProvider {
        override val name = "Internet Archive"
        override suspend fun search(query: String): List<Track> {
            val searchUrl = "https://archive.org/advancedsearch.php?q=${enc(query)}%20AND%20mediatype%3Aaudio&fl[]=identifier,title,creator&rows=18&page=1&output=json"
            val root = JSONObject(get(searchUrl))
            val docs = root.optJSONObject("response")?.optJSONArray("docs") ?: return emptyList()
            val out = mutableListOf<Track>()
            for (i in 0 until docs.length()) {
                val doc = docs.optJSONObject(i) ?: continue
                val identifier = doc.optString("identifier")
                if (identifier.isBlank()) continue
                runCatching {
                    val meta = JSONObject(get("https://archive.org/metadata/$identifier"))
                    val files = meta.optJSONArray("files") ?: return@runCatching
                    val options = mutableListOf<AudioOption>()
                    for (j in 0 until files.length()) {
                        val f = files.optJSONObject(j) ?: continue
                        val fileName = f.optString("name")
                        val format = f.optString("format").lowercase()
                        val lower = fileName.lowercase()
                        val audio = lower.endsWith(".mp3") || lower.endsWith(".flac") ||
                            lower.endsWith(".ogg") || lower.endsWith(".opus") || lower.endsWith(".m4a") ||
                            format.contains("mp3") || format.contains("flac") || format.contains("ogg")
                        if (!audio || fileName.isBlank() || f.optString("source") == "original" && f.optString("private") == "true") continue
                        val size = f.optString("size").toLongOrNull() ?: 0L
                        val kbps = f.optString("bitrate").toIntOrNull()
                        val quality = when {
                            lower.endsWith(".flac") -> "FLAC · lossless"
                            lower.endsWith(".opus") -> "Opus"
                            lower.endsWith(".ogg") -> "OGG"
                            lower.endsWith(".m4a") -> "M4A/AAC"
                            kbps != null && kbps > 0 -> "MP3 · $kbps kbps"
                            else -> "MP3"
                        }
                        val sizeText = if (size > 0) " · ${size / 1024 / 1024} MB" else ""
                        val encodedName = fileName.split("/").joinToString("/") { enc(it).replace("+", "%20") }
                        options += AudioOption("$quality$sizeText", "https://archive.org/download/$identifier/$encodedName", true)
                    }
                    if (options.isNotEmpty()) {
                        val title = doc.optString("title", identifier)
                        out += Track(
                            id = "archive:$identifier", title = title,
                            artist = doc.optString("creator", "Internet Archive"),
                            streamUrl = options.first().url, source = name,
                            options = options.sortedByDescending { it.label.contains("FLAC") }
                        )
                    }
                }
            }
            return out
        }
    }

    private val providers: List<MusicProvider> = listOf(audius, archive)

    suspend fun search(query: String): List<Track> = coroutineScope {
        val tasks = providers.map { provider -> async(Dispatchers.IO) {
            runCatching { provider.search(query) }.getOrElse { emptyList() }
        } }
        tasks.flatMap { it.await() }.distinctBy { it.id }
    }

    suspend fun lyrics(artist: String, title: String): String = withContext(Dispatchers.IO) {
        runCatching {
            val json = JSONObject(get("https://api.lyrics.ovh/v1/${enc(artist)}/${enc(title)}"))
            json.optString("lyrics").takeIf { it.isNotBlank() } ?: "Lyrics not found."
        }.getOrElse { "Lyrics are not available for this track." }
    }
}
