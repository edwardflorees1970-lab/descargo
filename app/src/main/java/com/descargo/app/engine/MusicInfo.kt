package com.descargo.app.engine

import android.util.Log
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.text.Normalizer
import kotlin.math.abs
import kotlin.math.min

/**
 * Cleans song names taken from video titles and completes their tags from free public databases:
 *  - Deezer, then iTunes, then MusicBrainz: real title/artist, album, year, genre, track number, cover.
 *  - LRCLIB: plain lyrics.
 * A result is only used when its title and artist agree with what the video says.
 */
object MusicInfo {
    private const val TAG = "MusicInfo"
    private const val UA = "Descargo/1.9 (Android app; https://musicbrainz.org/doc/MusicBrainz_API)"

    data class Match(
        val title: String,
        val artist: String,
        val album: String?,
        val year: String?,
        val genre: String? = null,
        val track: Int? = null,
        val albumArtist: String? = null,
        val coverUrl: String? = null,
        val releaseId: String? = null,
        val releaseGroupId: String? = null,
        val source: String = "",
        /** Lower = closer to what the video says (see [score]). */
        val score: Double = 0.0,
    )

    // ---------- Cleaning ----------

    private const val NOISE_WORDS =
        "official|oficial|video|vídeo|audio|lyrics?|letras?|visuali[sz]er|hd|hq|4k|8k|1080p|720p|remaster(?:ed)?|" +
            "mv|m/v|explicit|clean|sub(?:titulad[oa]|s)?|traducid[ao]|español|english|color coded|prod\\.?|topic|" +
            "full song|audio only|with lyrics|videoclip|clip oficial|estreno|premiere"
    private val BRACKETS = Regex("""\s*[(\[【「][^)\]】」]*?\b(?:$NOISE_WORDS)\b[^)\]】」]*?[)\]】」]""", RegexOption.IGNORE_CASE)
    private val FEAT = Regex("""\s*[(\[]?\b(?:ft\.?|feat\.?|featuring)\s+([^)\]|]+?)(?:[)\]]|(?=\s+[-–—|])|$)""", RegexOption.IGNORE_CASE)
    private val SEP = Regex("""\s+(?:-|–|—|‒|\|\||//|~)\s+|\s{2,}""")
    private val EMOJI = Regex("""[\x{1F000}-\x{1FFFF}\x{2600}-\x{27BF}\x{FE0F}]""")

    fun cleanArtist(a: String): String = a
        .replace(Regex("""\s*-\s*Topic$"""), "")
        .replace(Regex("""VEVO$"""), "")
        .replace(Regex("""\s+(Official|Oficial|Music|TV|Channel)$""", RegexOption.IGNORE_CASE), "")
        .trim()

    /**
     * Song title and artist from a video title such as "Artist - Song (Official Video) ft. X | Extra".
     * [channelArtist] (the uploader / artist tag) is used only when the title names no artist.
     */
    fun guess(rawTitle: String, channelArtist: String): Pair<String, String> {
        var t = rawTitle.replace(Regex("""#\S+"""), "").replace(EMOJI, "")
        t = BRACKETS.replace(t, "")
        t = t.replace(Regex("""\s+\|\s+.*$"""), "") // "Song | Live session"
        var feat: String? = null
        FEAT.find(t)?.let { m ->
            feat = m.groupValues[1].trim().trimEnd(')', ']')
            t = t.removeRange(m.range)
        }
        val parts = SEP.split(t, 2).map { it.trim() }.filter { it.isNotEmpty() }
        var (artist, song) = if (parts.size == 2) parts[0] to parts[1] else cleanArtist(channelArtist) to t.trim()
        song = BRACKETS.replace(song, "").trim().trim('"', '\'', '“', '”', '«', '»').trim()
        if (feat != null && !artist.contains(feat!!, ignoreCase = true)) artist = "$artist, $feat"
        return song.ifBlank { rawTitle.trim() } to artist
    }

    /** Old name kept for callers: strips noise and splits "Artist - Song". */
    fun clean(title: String, artist: String): Pair<String, String> = guess(title, artist)

    private fun norm(s: String): String {
        var x = Normalizer.normalize(s.lowercase(), Normalizer.Form.NFD).replace(Regex("""\p{Mn}+"""), "")
        x = x.replace(Regex("""[(\[].*?[)\]]"""), " ").replace(Regex("""\b(feat|ft|featuring)\b.*"""), " ")
        return x.replace(Regex("""[^a-z0-9]+"""), " ").trim()
    }

    private fun words(s: String) = norm(s).split(' ').filter { it.length > 1 }.toSet()

    private val BAD = Regex("""karaoke|instrumental|tribute|cover|8-bit|lullaby|made famous|originally performed|in the style of""", RegexOption.IGNORE_CASE)
    private val COMPILATION = Regex("""greatest hits|best of|grandes [eé]xitos|lo mejor de|\bhits\b|decades|collection|colecci[oó]n|essential|anthology|antolog[ií]a|\bgold\b|\bnow\b|compilation|recopilatorio|\bmix\b|playlist|workout|party|fitness|años|\d0s\b""", RegexOption.IGNORE_CASE)
    private val VERSION = Regex("""remix|live|en vivo|acoustic|acústico|sped up|slowed""", RegexOption.IGNORE_CASE)

    /** Lower is better; null = not the same song. */
    private fun score(
        rank: Int, wantTitle: String, wantArtist: String, durationSec: Double?,
        title: String, artist: String, album: String, lengthSec: Double?,
    ): Double? {
        val nw = norm(wantTitle)
        val nt = norm(title)
        if (nw.isBlank() || nt.isBlank()) return null
        val sameTitle = nt == nw || (nw.length > 3 && (nt.contains(nw) || nw.contains(nt)))
        if (!sameTitle) return null
        val wa = words(wantArtist)
        if (wa.isNotEmpty() && (wa intersect words(artist)).isEmpty()) return null
        val extra = "$title $album"
        if (BAD.containsMatchIn(extra) && !BAD.containsMatchIn(wantTitle)) return null
        var s = rank.toDouble()
        if (nt != nw) s += 4
        if (VERSION.containsMatchIn(title) && !VERSION.containsMatchIn(wantTitle)) s += 8
        // Same recording on a "Greatest Hits" or a playlist album: prefer the original release.
        if (COMPILATION.containsMatchIn(album) && !COMPILATION.containsMatchIn(wantTitle)) s += 10
        if (durationSec != null && lengthSec != null && lengthSec > 0) {
            val off = abs(lengthSec - durationSec)
            if (off > 45) return null
            s += min(off, 45.0) / 3
        }
        return s
    }

    private fun albumName(s: String?) = s?.replace(Regex("""\s+-\s+(Single|EP)$"""), "")?.trim()?.ifBlank { null }

    /** Blocking. Best match from Deezer, iTunes or MusicBrainz, or null when none is clearly the same song. */
    fun lookup(title: String, artist: String, durationSec: Double? = null): Match? {
        if (title.isBlank()) return null
        val found = listOfNotNull(deezer(title, artist, durationSec), itunes(title, artist, durationSec))
        val best = found.minByOrNull { it.score }
            ?: return if (artist.isNotBlank()) musicBrainz(title, artist) else null
        // Both catalogues found it: the earliest year is the song's own (albums get re-released),
        // and either one may know the genre.
        val year = found.mapNotNull { it.year?.toIntOrNull() }.minOrNull()?.toString() ?: best.year
        return best.copy(year = year, genre = best.genre ?: found.firstNotNullOfOrNull { it.genre })
    }

    private fun deezer(title: String, artist: String, durationSec: Double?): Match? = runCatching {
        val queries = buildList {
            if (artist.isNotBlank()) add("artist:\"${artist.substringBefore(',').replace("\"", "")}\" track:\"${title.replace("\"", "")}\"")
            add("$artist $title".trim())
        }
        for (q in queries) {
            val json = getJson("https://api.deezer.com/search?limit=10&q=" + enc(q)) as? JSONObject ?: continue
            val data = json.optJSONArray("data") ?: continue
            val scored = (0 until data.length()).map { data.getJSONObject(it) }.mapIndexedNotNull { i, e ->
                score(
                    i, title, artist, durationSec, e.optString("title"),
                    e.optJSONObject("artist")?.optString("name").orEmpty(),
                    e.optJSONObject("album")?.optString("title").orEmpty(), e.optDouble("duration", Double.NaN).takeIf { !it.isNaN() },
                )?.let { it to e }
            }.minByOrNull { it.first } ?: continue
            val (bestScore, best) = scored
            val album = best.optJSONObject("album")
            // Full track: release date, position and every credited artist.
            val full = getJson("https://api.deezer.com/track/" + best.optLong("id")) as? JSONObject
            val contributors = full?.optJSONArray("contributors")?.let { c ->
                (0 until c.length()).map { c.getJSONObject(it).optString("name") }.filter { it.isNotBlank() }.distinct()
            }.orEmpty()
            val main = best.optJSONObject("artist")?.optString("name").orEmpty()
            val genre = album?.optLong("id")?.let { id ->
                (getJson("https://api.deezer.com/album/$id") as? JSONObject)
                    ?.optJSONObject("genres")?.optJSONArray("data")?.optJSONObject(0)?.optString("name")
            }
            return Match(
                title = best.optString("title"),
                artist = contributors.ifEmpty { listOf(main) }.joinToString(", "),
                album = albumName(album?.optString("title")),
                year = (full?.optString("release_date") ?: album?.optString("release_date")).orEmpty().take(4).ifBlank { null },
                genre = genre?.ifBlank { null },
                track = full?.optInt("track_position")?.takeIf { it > 0 },
                albumArtist = main.ifBlank { null },
                coverUrl = album?.optString("cover_xl")?.ifBlank { null } ?: album?.optString("cover_big")?.ifBlank { null },
                source = "Deezer",
                score = bestScore,
            )
        }
        null
    }.onFailure { Log.w(TAG, "deezer failed", it) }.getOrNull()

    private fun itunes(title: String, artist: String, durationSec: Double?): Match? = runCatching {
        val json = getJson("https://itunes.apple.com/search?entity=song&limit=15&term=" + enc("$artist $title".trim())) as? JSONObject
            ?: return null
        val res = json.optJSONArray("results") ?: return null
        val (bestScore, best) = (0 until res.length()).map { res.getJSONObject(it) }.mapIndexedNotNull { i, e ->
            score(
                i, title, artist, durationSec, e.optString("trackName"), e.optString("artistName"),
                e.optString("collectionName"), e.optDouble("trackTimeMillis", Double.NaN).div(1000).takeIf { !it.isNaN() },
            )?.let { it to e }
        }.minByOrNull { it.first } ?: return null
        Match(
            title = best.optString("trackName"),
            artist = best.optString("artistName").replace(" & ", ", "),
            album = albumName(best.optString("collectionName")),
            year = best.optString("releaseDate").take(4).ifBlank { null },
            genre = best.optString("primaryGenreName").ifBlank { null },
            track = best.optInt("trackNumber").takeIf { it > 0 },
            albumArtist = best.optString("collectionArtistName").ifBlank { best.optString("artistName") }.ifBlank { null },
            coverUrl = best.optString("artworkUrl100").ifBlank { null }?.replace("100x100bb", "1000x1000bb"),
            source = "iTunes",
            score = bestScore + 0.5, // Deezer wins ties: fuller credits and 1000 px covers.
        )
    }.onFailure { Log.w(TAG, "itunes failed", it) }.getOrNull()

    private fun musicBrainz(title: String, artist: String): Match? = runCatching {
        val q = "recording:\"${title.replace("\"", "")}\" AND artist:\"${artist.substringBefore(',').replace("\"", "")}\""
        val json = getJson("https://musicbrainz.org/ws/2/recording?fmt=json&limit=3&query=" + enc(q)) as? JSONObject
            ?: return null
        val recs = json.optJSONArray("recordings") ?: return null
        val rec = (0 until recs.length()).map { recs.getJSONObject(it) }
            .firstOrNull { it.optInt("score") >= 90 } ?: return null
        val credit = rec.optJSONArray("artist-credit")?.let { ac ->
            (0 until ac.length()).joinToString("") { i ->
                val c = ac.getJSONObject(i)
                c.optJSONObject("artist")?.optString("name").orEmpty() + c.optString("joinphrase")
            }
        }?.ifBlank { null } ?: artist
        // Prefer the original studio album: official, type Album, no Live/Compilation, earliest date.
        val releases = rec.optJSONArray("releases")
        val rel = releases?.let { r ->
            val all = (0 until r.length()).map { r.getJSONObject(it) }
            fun rank(o: JSONObject): Int {
                val rg = o.optJSONObject("release-group")
                val secondary = rg?.optJSONArray("secondary-types")?.length() ?: 0
                var score = 0
                if (o.optString("status") == "Official") score += 4
                if (rg?.optString("primary-type") == "Album") score += 2
                if (secondary == 0) score += 3
                return score
            }
            all.sortedWith(compareByDescending<JSONObject> { rank(it) }.thenBy { it.optString("date").ifBlank { "9999" } })
                .firstOrNull()
        }
        Match(
            title = rec.optString("title").ifBlank { title },
            artist = credit,
            album = rel?.optString("title")?.ifBlank { null },
            year = (rel?.optString("date") ?: rec.optString("first-release-date")).take(4).ifBlank { null },
            releaseId = rel?.optString("id")?.ifBlank { null },
            releaseGroupId = rel?.optJSONObject("release-group")?.optString("id")?.ifBlank { null },
            source = "MusicBrainz",
        )
    }.onFailure { Log.w(TAG, "musicbrainz failed", it) }.getOrNull()

    /** Downloads the album cover to [dest]: the match's own art, then the Cover Art Archive. */
    fun cover(match: Match, dest: File): Boolean {
        val urls = listOfNotNull(
            match.coverUrl,
            match.releaseId?.let { "https://coverartarchive.org/release/$it/front-500" },
            match.releaseGroupId?.let { "https://coverartarchive.org/release-group/$it/front-500" },
        )
        return urls.any { download(it, dest) }
    }

    /** Video thumbnail as a fallback cover; YouTube's maxres copy has no black bars. */
    fun thumbnail(url: String, dest: File): Boolean {
        val hi = url.replace(Regex("""/(hq|mq|sd)default(\.\w+)"""), "/maxresdefault.jpg").replace("/vi_webp/", "/vi/")
            .replace(Regex("""maxresdefault\.webp"""), "maxresdefault.jpg")
        return listOf(hi, url).distinct().any { download(it, dest) }
    }

    private fun download(u: String, dest: File): Boolean = runCatching {
        val c = open(u)
        if (c.responseCode != 200) return false
        c.inputStream.use { i -> dest.outputStream().use { i.copyTo(it) } }
        dest.length() > 1000
    }.getOrDefault(false)

    fun lyrics(title: String, artist: String, durationSec: Int?): String? = runCatching {
        val base = "https://lrclib.net/api/get?track_name=${enc(title)}&artist_name=${enc(artist.substringBefore(','))}" +
            (durationSec?.let { "&duration=$it" } ?: "")
        val exact = getJson(base) as? JSONObject
        exact?.optString("plainLyrics")?.ifBlank { null }?.let { return it }
        val found = getJson("https://lrclib.net/api/search?q=" + enc("${artist.substringBefore(',')} $title")) as? JSONArray ?: return null
        (0 until found.length()).map { found.getJSONObject(it) }
            .firstOrNull { norm(it.optString("trackName")) == norm(title) && it.optString("plainLyrics").isNotBlank() }
            ?.optString("plainLyrics")
    }.getOrNull()

    private fun enc(s: String) = URLEncoder.encode(s, "UTF-8")

    private fun open(url: String): HttpURLConnection =
        (URL(url).openConnection() as HttpURLConnection).apply {
            connectTimeout = 10_000
            readTimeout = 15_000
            instanceFollowRedirects = true
            setRequestProperty("User-Agent", UA)
            setRequestProperty("Accept", "application/json")
        }

    @Volatile private var lastMb = 0L

    private fun getJson(url: String): Any? {
        if ("musicbrainz.org" in url) {
            // MusicBrainz allows ~1 request/second.
            synchronized(this) {
                val wait = 1100 - (System.currentTimeMillis() - lastMb)
                if (wait > 0) Thread.sleep(wait)
                lastMb = System.currentTimeMillis()
            }
        }
        var c = open(url)
        if ("musicbrainz.org" in url && c.responseCode == 503) {
            Thread.sleep(1500)
            c = open(url)
        }
        if (c.responseCode != 200) return null
        val text = c.inputStream.bufferedReader().use { it.readText() }
        return if (text.trimStart().startsWith("[")) JSONArray(text) else JSONObject(text)
    }
}
