package com.descargo.app.engine

import org.junit.Assert.assertEquals
import org.junit.Test

class MusicInfoTest {
    private fun g(t: String, ch: String) = MusicInfo.guess(t, ch)

    @Test
    fun cleansVideoTitles() {
        assertEquals("DtMF" to "Bad Bunny", g("Bad Bunny - DtMF (Letra)", "iPerol"))
        assertEquals("DtMF" to "BAD BUNNY", g("BAD BUNNY - DtMF (Visualizer) | DeBÍ TiRAR MÁS FOToS", "Bad Bunny"))
        assertEquals("BZRP Music Sessions" to "SHAKIRA", g("SHAKIRA || BZRP Music Sessions #53 (Official Video)", "Jazpix"))
        assertEquals("Despacito" to "Luis Fonsi, Daddy Yankee", g("Luis Fonsi - Despacito ft. Daddy Yankee", "Luis Fonsi"))
        assertEquals("Despacito" to "Luis Fonsi, Daddy Yankee", g("Luis Fonsi  Despacito (Lyrics / Lyric Video) ft. Daddy Yankee", "Taz Network"))
        assertEquals("Bohemian Rhapsody" to "Queen", g("Queen - Bohemian Rhapsody (Lyrics In Spanish & English / Letras en Inglés y en Español)", "x"))
        assertEquals("Si Antes Te Hubiera Conocido" to "KAROL G", g("KAROL G - Si Antes Te Hubiera Conocido | Coke Studio", "KAROL G"))
        assertEquals("Never Gonna Give You Up" to "Rick Astley", g("Never Gonna Give You Up", "Rick Astley - Topic"))
        assertEquals("Hotel California" to "Eagles", g("Hotel California", "EaglesVEVO"))
        assertEquals("LA DURANGO" to "Peso Pluma, Junior H", g("Peso Pluma, Junior H - LA DURANGO (Video Oficial)", "Peso Pluma"))
    }

    @Test
    fun looksUpOnline() {
        val cases = listOf(
            Triple("DtMF", "Bad Bunny", 237.0),
            Triple("BZRP Music Sessions", "SHAKIRA", 218.0),
            Triple("Despacito", "Luis Fonsi, Daddy Yankee", 229.0),
            Triple("Bohemian Rhapsody", "Queen", 355.0),
            Triple("LA DURANGO", "Peso Pluma, Junior H", 262.0),
            Triple("Never Gonna Give You Up", "Rick Astley", 213.0),
        )
        for ((t, a, d) in cases) {
            val m = MusicInfo.lookup(t, a, d)
            println("$a / $t -> ${m?.source}: ${m?.artist} | ${m?.title} | ${m?.album} | ${m?.year} | ${m?.genre} | #${m?.track} | ${m?.coverUrl?.take(50)}")
            assert(m != null) { "no match for $a / $t" }
        }
    }

    @Test
    fun noWrongMatches() {
        // A home video or an unknown cover must keep its own name, not get a famous song's tags.
        assertEquals(null, MusicInfo.lookup("Cumpleaños de la abuela Rosa 2019", "Familia Pérez", 300.0))
        assertEquals(null, MusicInfo.lookup("Despacito", "Coro Escolar San Martín", 229.0))
    }
}
