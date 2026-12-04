package com.vega.drive.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Radio
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.vega.drive.media.Library
import com.vega.drive.media.MediaState
import com.vega.drive.media.Source

/** Album art drawn from the track's seed: a gradient with a few soft shapes (no images shipped). */
@Composable
fun Artwork(seed: Int, hue: Float, modifier: Modifier = Modifier, radius: Dp = 12.dp) {
    val shapes = remember(seed) {
        val r = java.util.Random(seed.toLong())
        List(5) { floatArrayOf(r.nextFloat(), r.nextFloat(), 0.15f + r.nextFloat() * 0.45f, r.nextFloat(), r.nextInt(3).toFloat()) }
    }
    Canvas(modifier.clip(RoundedCornerShape(radius))) {
        val a = Color.hsv(hue % 360f, 0.65f, 0.55f); val b = Color.hsv((hue + 40f) % 360f, 0.7f, 0.22f)
        drawRect(Brush.linearGradient(listOf(a, b), Offset.Zero, Offset(size.width, size.height)))
        for (s in shapes) {
            val c = Color.hsv((hue + s[3] * 80f) % 360f, 0.5f, 0.95f, alpha = 0.22f)
            val center = Offset(s[0] * size.width, s[1] * size.height)
            when (s[4].toInt()) {
                0 -> drawCircle(c, s[2] * size.minDimension, center)
                1 -> drawCircle(c, s[2] * size.minDimension * 0.8f, center, style = Stroke(size.minDimension * 0.05f))
                else -> drawRect(c, Offset(center.x - s[2] * size.width / 2, center.y - size.height * 0.03f), androidx.compose.ui.geometry.Size(s[2] * size.width, size.height * 0.06f))
            }
        }
    }
}

private fun mmss(s: Int) = "%d:%02d".format(s / 60, s % 60)

@Composable
fun MiniPlayer(media: MediaState, onOpen: () -> Unit) {
    Card(Modifier.fillMaxWidth().height(104.dp)) {
        Row(Modifier.fillMaxSize().padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
            Artwork(media.seed, media.hue, Modifier.size(76.dp).press(onClick = onOpen))
            Column(Modifier.weight(1f).padding(horizontal = 16.dp).press(onClick = onOpen)) {
                Label(media.title, 18, FontWeight.SemiBold)
                Label(media.subtitle, 15, color = T.c.dim)
                Spacer(Modifier.height(10.dp))
                if (media.source == Source.LIBRARY) Progress(media.position / media.track.seconds.toFloat())
                else Label("Live", 13, FontWeight.Medium, T.c.red)
            }
            Icon(Icons.Rounded.SkipPrevious, "Previous", tint = T.c.text, modifier = Modifier.size(40.dp).press { media.previous() })
            Box(Modifier.padding(horizontal = 6.dp).size(52.dp).clip(CircleShape).background(T.c.cardHi).press { media.toggle() }, contentAlignment = Alignment.Center) {
                Icon(if (media.playing) Icons.Rounded.Pause else Icons.Rounded.PlayArrow, "Play", tint = T.c.text, modifier = Modifier.size(32.dp))
            }
            Icon(Icons.Rounded.SkipNext, "Next", tint = T.c.text, modifier = Modifier.size(40.dp).press { media.next() })
        }
    }
}

@Composable
private fun Progress(v: Float, modifier: Modifier = Modifier) {
    Box(modifier.fillMaxWidth().height(4.dp).clip(CircleShape).background(T.c.line)) {
        Box(Modifier.fillMaxHeight().fillMaxWidth(v.coerceIn(0f, 1f)).background(T.c.text))
    }
}

/** Full player: now playing on the left, library or radio stations on the right. */
@Composable
fun MusicPanel(media: MediaState) {
    Row(Modifier.fillMaxSize().padding(28.dp)) {
        Column(Modifier.width(380.dp).fillMaxHeight(), horizontalAlignment = Alignment.CenterHorizontally) {
            Artwork(media.seed, media.hue, Modifier.size(300.dp), 20.dp)
            Spacer(Modifier.height(22.dp))
            Label(media.title, 26, FontWeight.SemiBold)
            Label(media.subtitle, 17, color = T.c.dim)
            Spacer(Modifier.height(18.dp))
            if (media.source == Source.LIBRARY) {
                Bar(media.position / media.track.seconds.toFloat(), { media.position = (it * media.track.seconds).toInt() }, Modifier.fillMaxWidth(), T.c.text.copy(alpha = 0.6f), 10.dp)
                Row(Modifier.fillMaxWidth().padding(top = 6.dp)) {
                    Label(mmss(media.position), 13, color = T.c.faint); Spacer(Modifier.weight(1f)); Label(mmss(media.track.seconds), 13, color = T.c.faint)
                }
            }
            Spacer(Modifier.height(8.dp))
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(18.dp)) {
                Icon(Icons.Rounded.Shuffle, "Shuffle", tint = if (media.shuffle) T.c.accent else T.c.dim, modifier = Modifier.size(30.dp).press { media.shuffle = !media.shuffle })
                Icon(Icons.Rounded.SkipPrevious, "Previous", tint = T.c.text, modifier = Modifier.size(48.dp).press { media.previous() })
                Box(Modifier.size(72.dp).clip(CircleShape).background(T.c.text).press { media.toggle() }, contentAlignment = Alignment.Center) {
                    Icon(if (media.playing) Icons.Rounded.Pause else Icons.Rounded.PlayArrow, "Play", tint = T.c.bg, modifier = Modifier.size(44.dp))
                }
                Icon(Icons.Rounded.SkipNext, "Next", tint = T.c.text, modifier = Modifier.size(48.dp).press { media.next() })
                Icon(Icons.Rounded.Repeat, "Repeat", tint = if (media.repeat) T.c.accent else T.c.dim, modifier = Modifier.size(30.dp).press { media.repeat = !media.repeat })
            }
        }
        Spacer(Modifier.width(32.dp))
        Column(Modifier.weight(1f).fillMaxHeight()) {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Chip("Library", media.source == Source.LIBRARY) { if (media.source != Source.LIBRARY) media.play(media.index) }
                Chip("Radio", media.source == Source.RADIO) { if (media.source != Source.RADIO) media.tune(media.station) }
                Spacer(Modifier.weight(1f))
                Label("Demo music is generated on the head unit", 13, color = T.c.faint, modifier = Modifier.align(Alignment.CenterVertically))
            }
            Spacer(Modifier.height(14.dp))
            LazyColumn(Modifier.fillMaxSize()) {
                if (media.source == Source.LIBRARY) itemsIndexed(Library.tracks) { i, t ->
                    val current = i == media.index
                    Row(
                        Modifier.fillMaxWidth().height(68.dp).clip(RoundedCornerShape(12.dp))
                            .background(if (current) T.c.cardHi else Color.Transparent).press { media.play(i) }.padding(horizontal = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Artwork(t.seed, t.hue, Modifier.size(48.dp), 8.dp)
                        Column(Modifier.weight(1f).padding(horizontal = 14.dp)) {
                            Label(t.title, 17, FontWeight.Medium, if (current) T.c.accent else T.c.text)
                            Label("${t.artist} · ${t.album}", 14, color = T.c.dim)
                        }
                        if (current && media.playing) Icon(Icons.Rounded.GraphicEq, null, tint = T.c.accent, modifier = Modifier.size(22.dp).padding(end = 4.dp))
                        Label(mmss(t.seconds), 14, color = T.c.faint, modifier = Modifier.padding(horizontal = 12.dp))
                        Icon(if (i in media.liked) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder, "Like",
                            tint = if (i in media.liked) T.c.red else T.c.faint, modifier = Modifier.size(26.dp).press { if (i == media.index) media.like() else { if (i in media.liked) media.liked.remove(i) else media.liked.add(i) } })
                    }
                } else itemsIndexed(Library.stations) { i, s ->
                    val current = i == media.station
                    Row(
                        Modifier.fillMaxWidth().height(68.dp).clip(RoundedCornerShape(12.dp))
                            .background(if (current) T.c.cardHi else Color.Transparent).press { media.tune(i) }.padding(horizontal = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box(Modifier.size(48.dp).clip(RoundedCornerShape(8.dp)).background(Color.hsv(s.hue, 0.5f, 0.45f)), contentAlignment = Alignment.Center) {
                            Icon(Icons.Rounded.Radio, null, tint = Color.White)
                        }
                        Column(Modifier.weight(1f).padding(horizontal = 14.dp)) {
                            Label(s.name, 17, FontWeight.Medium, if (current) T.c.accent else T.c.text)
                            Label(s.genre, 14, color = T.c.dim)
                        }
                        Label("${s.frequency} FM", 16, FontWeight.Medium, T.c.dim)
                    }
                }
            }
        }
    }
}
