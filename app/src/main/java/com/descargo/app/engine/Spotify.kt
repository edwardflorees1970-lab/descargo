package com.descargo.app.engine

import android.content.Context
import android.util.Log
import com.yausername.youtubedl_android.YoutubeDL
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import kotlin.math.abs

/**
 * Spotify audio is DRM-protected and yt-dlp has no Spotify extractor. Instead we read the
 * song names from Spotify's public embed page and download the same song from YouTube.
 */
object Spotify {
    private const val TAG = "Spotify"

    data class Track(val title: String, val artist: String, val durationSec: Double?, val cover: String?) {
        val fullTitle get() = if (artist.isBlank()) title else "$artist - $title"
        /** yt-dlp search; the "audio" hint favours clean uploads over music videos with intros. */
        val query get() = "ytsearch5:$fullTitle audio"
    }

    data class Item(val type: String, val name: String, val owner: String?, val cover: String?, val tracks: List<Track>)

    private val LINK = Regex("""open\.spotify\.com/(?:intl-[a-z]{2}(?:-[a-z]{2})?/)?(?:embed/)?(track|album|playlist|episode|show|artist)/([A-Za-z0-9]+)""", RegexOption.IGNORE_CASE)
    private val URI = Regex("""spotify:(track|album|playlist|episode|show|artist):([A-Za-z0-9]+)""")

    fun isSpotify(url: String): Boolean {
        val u = url.lowercase()
        return u.contains("open.spotify.com/") || u.contains("spotify.link/") || u.contains("spoti.fi/") || u.startsWith("spotify:")
    }

    private const val UA = "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0 Mobile Safari/537.36"

    private fun get(url: String): Pair<String, String> {
        val c = (URL(url).openConnection() as HttpURLConnection).apply {
            connectTimeout = 10_000
            readTimeout = 15_000
            instanceFollowRedirects = true
            setRequestProperty("User-Agent", UA)
            setRequestProperty("Accept-Language", "es,en;q=0.8")
        }
        val body = c.inputStream.bufferedReader().use { it.readText() }
        return c.url.toString() to body
    }

    /** (type, id) of a Spotify link; short links (spotify.link / spoti.fi) are followed. */
    private fun parse(url: String): Pair<String, String>? {
        (LINK.find(url) ?: URI.find(url))?.let { return it.groupValues[1].lowercase() to it.groupValues[2] }
        // Short links land on a page (or redirect) that names the open.spotify.com URL.
        val (finalUrl, body) = get(url)
        return (LINK.find(finalUrl) ?: LINK.find(body))?.let { it.groupValues[1].lowercase() to it.groupValues[2] }
    }

    private fun cover(o: JSONObject?): String? {
        val imgs = o?.optJSONObject("visualIdentity")?.optJSONArray("image")
            ?: o?.optJSONObject("coverArt")?.optJSONArray("sources") ?: return null
        return (0 until imgs.length()).map { imgs.getJSONObject(it) }
            .maxByOrNull { it.optInt("maxWidth", it.optInt("width")) }?.optString("url")?.ifBlank { null }
    }

    /** Blocking. Reads a track, album or playlist from Spotify's embed page. */
    fun resolve(url: String): Item {
        val (type, id) = parse(url) ?: throw IllegalStateException("Enlace de Spotify no reconocido.")
        when (type) {
            "episode", "show" -> throw IllegalStateException(
                "Los podcasts de Spotify están protegidos y no se pueden descargar. Busca el episodio en YouTube o en la web del podcast."
            )
            "artist" -> throw IllegalStateException("Abre un álbum, una playlist o una canción del artista y copia ese enlace.")
        }
        val (_, html) = get("https://open.spotify.com/embed/$type/$id")
        val json = Regex("""<script id="__NEXT_DATA__" type="application/json">(.*?)</script>""", RegexOption.DOT_MATCHES_ALL)
            .find(html)?.groupValues?.get(1) ?: throw IllegalStateException("Spotify no respondió. Intenta de nuevo.")
        val e = JSONObject(json).getJSONObject("props").getJSONObject("pageProps")
            .getJSONObject("state").getJSONObject("data").getJSONObject("entity")
        val art = cover(e)
        return if (type == "track") {
            val artists = e.optJSONArray("artists")
            val artist = (0 until (artists?.length() ?: 0)).joinToString(", ") { artists!!.getJSONObject(it).optString("name") }
            val t = Track(e.optString("name").ifBlank { e.optString("title") }, artist, e.optDouble("duration", Double.NaN).div(1000).takeIf { !it.isNaN() }, art)
            Item(type, t.fullTitle, artist, art, listOf(t))
        } else {
            val list = e.optJSONArray("trackList")
            val tracks = (0 until (list?.length() ?: 0)).map { list!!.getJSONObject(it) }.map {
                Track(it.optString("title"), it.optString("subtitle"), it.optDouble("duration", Double.NaN).div(1000).takeIf { d -> !d.isNaN() }, art)
            }.filter { it.title.isNotBlank() }
            if (tracks.isEmpty()) throw IllegalStateException("Esta lista de Spotify está vacía o es privada.")
            Item(type, e.optString("name").ifBlank { e.optString("title") }, e.optString("subtitle").ifBlank { null }, art, tracks)
        }
    }

    /**
     * Blocking. Searches YouTube for "[artist] - [title] audio" and picks the first result whose
     * length is within 5 s of the Spotify track (else the closest one). Returns the video URL.
     */
    fun findOnYouTube(ctx: Context, query: String, durationSec: Double?): String {
        val resp = Engine.withNetworkRetry {
            val req = Engine.baseRequest(ctx, query, playlist = true)
            req.addOption("--flat-playlist")
            req.addOption("--dump-single-json")
            YoutubeDL.getInstance().execute(req, null, null)
        }
        val line = resp.out.lineSequence().lastOrNull { it.trimStart().startsWith("{") }
            ?: throw IllegalStateException("No se encontró la canción.")
        val arr = JSONObject(line).optJSONArray("entries")
        val entries = (0 until (arr?.length() ?: 0)).map { arr!!.getJSONObject(it) }
            .filter { it.optString("url").isNotBlank() || it.optString("id").isNotBlank() }
        if (entries.isEmpty()) throw IllegalStateException("No se encontró esta canción en YouTube.")
        val pick = if (durationSec == null) entries.first() else entries.withIndex().minBy { (i, o) ->
            val d = o.optDouble("duration", Double.NaN)
            val off = if (d.isNaN()) 600.0 else abs(d - durationSec)
            if (off <= 5) i.toDouble() else 100 + off
        }.value
        val u = pick.optString("url").ifBlank { "https://www.youtube.com/watch?v=" + pick.optString("id") }
        Log.i(TAG, "\"$query\" -> $u (${pick.optString("title")})")
        return u
    }

    // "--parse-metadata FROM:TO" with a literal FROM: the "@" keeps it from being read as a field
    // name, "%" and ":" are escaped for yt-dlp's template / FROM:TO syntax.
    private fun lit(s: String) = "@" + s.replace("%", "%%").replace(":", "\\:")

    /** yt-dlp options that name the file and tags after the Spotify song, not the YouTube video. */
    fun metadataArgs(t: Track): List<Pair<String, String?>> = buildList {
        if (t.artist.isNotBlank()) add("--parse-metadata" to "${lit(t.artist)}:@(?P<artist>.+)")
        add("--parse-metadata" to "${lit(t.fullTitle)}:@(?P<title>.+)")
    }
}
