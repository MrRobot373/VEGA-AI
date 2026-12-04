package com.vega.drive.media

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/** An invented track. The synthesizer turns [seed] into its music; [hue] colours its artwork. */
class Track(val title: String, val artist: String, val album: String, val seconds: Int, val seed: Int, val hue: Float, val bpm: Int)

class Station(val name: String, val frequency: String, val genre: String, val seed: Int, val hue: Float)

object Library {
    val tracks = listOf(
        Track("Monsoon Drive", "The Night Lanes", "Wet Roads", 222, 11, 205f, 92),
        Track("Neon Ghats", "Kavya Rao", "Neon Ghats", 245, 23, 285f, 104),
        Track("Highway 48", "Second Gear", "Mile Markers", 198, 37, 25f, 118),
        Track("Chai at Midnight", "Lo-fi Bombay", "Late Shift", 176, 41, 32f, 78),
        Track("Saffron Sky", "Arjun & The Echoes", "Saffron Sky", 261, 53, 40f, 96),
        Track("City of Lights", "Meera Sen", "Afterglow", 215, 67, 320f, 110),
        Track("Coastline", "Tidal Room", "Salt", 230, 71, 185f, 88),
        Track("Desert Bloom", "Rann Collective", "Salt Flats", 252, 83, 15f, 100),
        Track("Rainy Window", "Lo-fi Bombay", "Late Shift", 164, 97, 215f, 74),
        Track("Overdrive", "Second Gear", "Mile Markers", 207, 101, 355f, 126),
    )
    val stations = listOf(
        Station("Drive FM", "91.1", "Pop", 5, 200f),
        Station("City Beats", "93.5", "Bollywood", 9, 330f),
        Station("Raag Radio", "98.3", "Classical", 13, 45f),
        Station("Highway Rock", "101.7", "Rock", 17, 10f),
        Station("Calm Waves", "104.0", "Ambient", 19, 180f),
    )
}

enum class Source { LIBRARY, RADIO }

class MediaState {
    var source by mutableStateOf(Source.LIBRARY)
    var index by mutableIntStateOf(0)
    var station by mutableIntStateOf(0)
    var playing by mutableStateOf(false)
    var position by mutableIntStateOf(0)          // seconds
    var shuffle by mutableStateOf(false)
    var repeat by mutableStateOf(false)
    val liked = mutableStateListOf(1, 4)

    val track: Track get() = Library.tracks[index]
    val title: String get() = if (source == Source.RADIO) Library.stations[station].name else track.title
    val subtitle: String get() = if (source == Source.RADIO) Library.stations[station].let { "${it.frequency} FM · ${it.genre}" } else track.artist
    val hue: Float get() = if (source == Source.RADIO) Library.stations[station].hue else track.hue
    val seed: Int get() = if (source == Source.RADIO) Library.stations[station].seed else track.seed

    fun toggle() { playing = !playing }
    fun play(i: Int) { source = Source.LIBRARY; index = i; position = 0; playing = true }
    fun tune(i: Int) { source = Source.RADIO; station = i; position = 0; playing = true }
    fun next() {
        if (source == Source.RADIO) { station = (station + 1) % Library.stations.size; return }
        index = if (shuffle) (index + 3 + (position % 5)) % Library.tracks.size else (index + 1) % Library.tracks.size
        position = 0
    }
    fun previous() {
        if (source == Source.RADIO) { station = (station + Library.stations.size - 1) % Library.stations.size; return }
        if (position > 3) position = 0 else { index = (index + Library.tracks.size - 1) % Library.tracks.size; position = 0 }
    }
    fun like() { if (index in liked) liked.remove(index) else liked.add(index) }

    /** One second of playback; moves to the next track at the end. */
    fun tick() {
        if (!playing || source == Source.RADIO) return
        position++
        if (position >= track.seconds) { if (repeat) position = 0 else next() }
    }
}
