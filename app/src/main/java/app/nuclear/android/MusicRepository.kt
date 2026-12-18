package app.nuclear.android

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.net.URLEncoder
import java.util.concurrent.TimeUnit

class MusicRepository {
    private val client = OkHttpClient.Builder()
        .callTimeout(20, TimeUnit.SECONDS)
        .build()

    private suspend fun get(url: String): String = withContext(Dispatchers.IO) {
        val request = Request.Builder().url(url).header("User-Agent", "NuclearAndroid/0.1").build()
        client.newCall(request).execute().use { response ->
            if (!response.isSuccessful) error("HTTP ${response.code}")
            response.body?.string() ?: error("Empty response")
        }
    }

    suspend fun search(query: String): List<Track> = withContext(Dispatchers.IO) {
        val q = URLEncoder.encode(query, "UTF-8")
        val results = mutableListOf<Track>()

        // iTunes provides legal preview streams and artwork metadata.
        runCatching {
            val root = JSONObject(get("https://itunes.apple.com/search?term=$q&entity=song&limit=25"))
            val items = root.optJSONArray("results")
            if (items != null) for (i in 0 until items.length()) {
                val item = items.getJSONObject(i)
                val preview = item.optString("previewUrl")
                if (preview.isNotBlank()) results += Track(
                    id = "itunes:${item.optString("trackId")}",
                    title = item.optString("trackName", "Unknown"),
                    artist = item.optString("artistName", "Unknown"),
                    album = item.optString("collectionName"),
                    artwork = item.optString("artworkUrl100").replace("100x100", "600x600"),
                    streamUrl = preview,
                    source = "iTunes preview",
                    durationMs = item.optLong("trackTimeMillis")
                )
            }
        }

        // Internet Archive metadata search can expose full-length, openly hosted audio.
        runCatching {
            val archiveUrl = "https://archive.org/advancedsearch.php?q=$q%20AND%20mediatype%3Aaudio&fl[]=identifier,title,creator&rows=20&page=1&output=json"
            val root = JSONObject(get(archiveUrl))
            val docs = root.optJSONObject("response")?.optJSONArray("docs")
            if (docs != null) for (i in 0 until docs.length()) {
                val doc = docs.getJSONObject(i)
                val identifier = doc.optString("identifier")
                if (identifier.isBlank()) continue
                runCatching {
                    val meta = JSONObject(get("https://archive.org/metadata/$identifier"))
                    val allFiles = meta.optJSONArray("files") ?: return@runCatching
                    var audioName = ""
                    for (j in 0 until allFiles.length()) {
                        val f = allFiles.getJSONObject(j)
                        val name = f.optString("name")
                        val format = f.optString("format").lowercase()
                        if (name.isNotBlank() && (format.contains("mp3") || name.endsWith(".mp3"))) {
                            audioName = name
                            break
                        }
                    }
                    if (audioName.isNotBlank()) {
                        val title = doc.optString("title", identifier)
                        val creator = doc.optString("creator", "Internet Archive")
                        results += Track(
                            id = "archive:$identifier:$audioName",
                            title = title,
                            artist = creator,
                            streamUrl = "https://archive.org/download/$identifier/${java.net.URLEncoder.encode(audioName, "UTF-8").replace("+", "%20")}",
                            source = "Internet Archive"
                        )
                    }
                }
            }
        }
        results.distinctBy { it.id }
    }

    suspend fun lyrics(artist: String, title: String): String = withContext(Dispatchers.IO) {
        val a = URLEncoder.encode(artist, "UTF-8")
        val t = URLEncoder.encode(title, "UTF-8")
        runCatching {
            val json = JSONObject(get("https://api.lyrics.ovh/v1/$a/$t"))
            json.optString("lyrics").takeIf { it.isNotBlank() } ?: "Lyrics not found."
        }.getOrElse { "Lyrics are not available for this track." }
    }
}
