package com.vega.drive.map

import java.util.PriorityQueue
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.hypot
import kotlin.math.sin

/** A point in metres: x east, y north. */
data class P(val x: Float, val y: Float) {
    operator fun minus(o: P) = P(x - o.x, y - o.y)
    operator fun plus(o: P) = P(x + o.x, y + o.y)
    operator fun times(k: Float) = P(x * k, y * k)
    fun len() = hypot(x, y)
}

class Road(val a: Int, val b: Int, val major: Boolean, val name: String, val length: Float)
class Block(val x0: Float, val y0: Float, val x1: Float, val y1: Float, val park: Boolean)
class Building(val x0: Float, val y0: Float, val x1: Float, val y1: Float, val shade: Float)
enum class PoiKind { HOME, WORK, CHARGER, FOOD, SHOP, TRANSIT, PARK, HEALTH, AIRPORT, FUEL }
class Poi(val name: String, val kind: PoiKind, val node: Int, val address: String)

enum class Turn { START, LEFT, RIGHT, SLIGHT_LEFT, SLIGHT_RIGHT, STRAIGHT, ARRIVE }
class Maneuver(val turn: Turn, val at: Float, val street: String, val point: P)

/** A route: polyline with cumulative distances, and the manoeuvres along it. */
class Route(val points: List<P>, val streets: List<String>, val destination: Poi) {
    val cumulative: FloatArray = FloatArray(points.size).also { c ->
        for (i in 1 until points.size) c[i] = c[i - 1] + (points[i] - points[i - 1]).len()
    }
    val length: Float get() = cumulative.last()
    val maneuvers: List<Maneuver> = buildList {
        add(Maneuver(Turn.START, 0f, streets.firstOrNull() ?: "", points.first()))
        for (i in 1 until points.size - 1) {
            val a = points[i] - points[i - 1]; val b = points[i + 1] - points[i]
            val ang = Math.toDegrees((atan2(b.y, b.x) - atan2(a.y, a.x)).toDouble()).let { var d = it; while (d > 180) d -= 360; while (d < -180) d += 360; d }
            if (abs(ang) < 20 && streets[i - 1] == streets[i]) continue
            val t = when {
                abs(ang) < 20 -> Turn.STRAIGHT
                ang > 0 && ang < 50 -> Turn.SLIGHT_LEFT
                ang > 0 -> Turn.LEFT
                ang > -50 -> Turn.SLIGHT_RIGHT
                else -> Turn.RIGHT
            }
            add(Maneuver(t, cumulative[i], streets[i], points[i]))
        }
        add(Maneuver(Turn.ARRIVE, cumulative.last(), destination.name, points.last()))
    }

    /** Position and heading (radians, 0 = east, counter-clockwise) at [d] metres along the route. */
    fun at(d: Float): Pair<P, Float> {
        val dd = d.coerceIn(0f, length)
        var i = cumulative.indexOfFirst { it >= dd }.coerceAtLeast(1)
        if (i >= points.size) i = points.size - 1
        val a = points[i - 1]; val b = points[i]
        val seg = cumulative[i] - cumulative[i - 1]
        val t = if (seg <= 0f) 0f else (dd - cumulative[i - 1]) / seg
        val dir = b - a
        return P(a.x + dir.x * t, a.y + dir.y * t) to atan2(dir.y, dir.x)
    }

    fun nextManeuver(d: Float): Maneuver = maneuvers.firstOrNull { it.at > d + 1f } ?: maneuvers.last()
}

/**
 * An invented city, generated from a fixed seed so it is the same on every head unit: a street grid with avenues
 * every 600 m, a river crossed by bridges on the avenues, parks, a lake, building footprints and named places.
 * It stands in for a real map so the demo works offline; the routing and guidance logic is the real thing.
 */
class City(seed: Long = 7L) {
    val cols = 41; val rows = 29; val spacing = 200f
    val x0 = -(cols - 1) / 2 * spacing; val y0 = -(rows - 1) / 2 * spacing
    val nodes = ArrayList<P>()
    val roads = ArrayList<Road>()
    val blocks = ArrayList<Block>()
    val buildings = ArrayList<Building>()
    val pois = ArrayList<Poi>()
    val adjacency: Array<MutableList<Int>>
    val lake = P(1500f, 1250f) to P(380f, 230f)   // centre, radii

    private val rnd = java.util.Random(seed)
    private val avenueNames = listOf("Tagore Avenue", "Ashoka Avenue", "Lake Avenue", "Patel Avenue", "Station Avenue", "Sarojini Avenue", "Netaji Avenue", "Hill Avenue", "Nehru Avenue", "Port Avenue", "Kalam Avenue")
    private val roadNames = listOf("Ring Road", "MG Road", "Park Road", "Market Road", "River Road", "College Road", "Temple Road")

    fun node(i: Int, j: Int) = j * cols + i
    fun riverY(x: Float) = 230f * sin(x / 950f) + 120f
    private fun inLake(x: Float, y: Float) = ((x - lake.first.x) / (lake.second.x + 30)).let { it * it } + ((y - lake.first.y) / (lake.second.y + 30)).let { it * it } < 1f

    init {
        for (j in 0 until rows) for (i in 0 until cols) nodes += P(x0 + i * spacing, y0 + j * spacing)
        adjacency = Array(nodes.size) { mutableListOf() }
        fun streetName(vertical: Boolean, k: Int): String {
            val major = k % 3 == 0
            return if (vertical) (if (major) avenueNames[(k / 3) % avenueNames.size] else "${ordinal(k + 1)} Cross Street")
            else (if (major) roadNames[(k / 3) % roadNames.size] else "${ordinal(k + 1)} Main Street")
        }
        fun add(a: Int, b: Int, major: Boolean, name: String) {
            val pa = nodes[a]; val pb = nodes[b]
            val mid = (pa + pb) * 0.5f
            if (inLake(mid.x, mid.y) || inLake(pa.x, pa.y) || inLake(pb.x, pb.y)) return
            val ra = pa.y - riverY(pa.x); val rb = pb.y - riverY(pb.x)
            if (ra * rb < 0 && !major) return            // only avenues bridge the river
            if (abs(mid.y - riverY(mid.x)) < 45f && pa.x != pb.x) return
            roads += Road(a, b, major, name, (pb - pa).len())
            val r = roads.size - 1
            adjacency[a] += r; adjacency[b] += r
        }
        for (j in 0 until rows) for (i in 0 until cols - 1) {
            val major = j % 3 == 0
            if (major || rnd.nextFloat() < 0.86f) add(node(i, j), node(i + 1, j), major, streetName(false, j))
        }
        for (i in 0 until cols) for (j in 0 until rows - 1) {
            val major = i % 3 == 0
            if (major || rnd.nextFloat() < 0.86f) add(node(i, j), node(i, j + 1), major, streetName(true, i))
        }
        // blocks, parks and building footprints
        for (j in 0 until rows - 1) for (i in 0 until cols - 1) {
            val bx0 = x0 + i * spacing + 14; val by0 = y0 + j * spacing + 14
            val bx1 = bx0 + spacing - 28; val by1 = by0 + spacing - 28
            val cx = (bx0 + bx1) / 2; val cy = (by0 + by1) / 2
            if (inLake(cx, cy)) continue
            val r0 = by0 - riverY(bx0); val r1 = by1 - riverY(bx1); val r2 = by0 - riverY(bx1); val r3 = by1 - riverY(bx0)
            val nearRiver = listOf(r0, r1, r2, r3).let { l -> l.any { it > 0 } && l.any { it < 0 } } || abs(cy - riverY(cx)) < 90
            if (nearRiver) continue
            val park = rnd.nextFloat() < 0.08f || (i == 19 && j == 17)
            blocks += Block(bx0, by0, bx1, by1, park)
            if (park) continue
            val n = 2 + rnd.nextInt(4)
            val w = (bx1 - bx0); val h = (by1 - by0)
            for (k in 0 until n) {
                val fx = rnd.nextFloat() * 0.55f; val fy = rnd.nextFloat() * 0.55f
                val fw = 0.25f + rnd.nextFloat() * 0.35f; val fh = 0.25f + rnd.nextFloat() * 0.35f
                buildings += Building(bx0 + fx * w, by0 + fy * h, bx0 + ((fx + fw).coerceAtMost(1f)) * w, by0 + ((fy + fh).coerceAtMost(1f)) * h, rnd.nextFloat())
            }
        }
        val reachable = reachableFrom(node(20, 14))
        fun poi(name: String, kind: PoiKind, i: Int, j: Int) {
            var n = node(i, j)
            if (n !in reachable) n = reachable.minBy { (nodes[it] - nodes[n]).len() }
            val p = nodes[n]
            pois += Poi(name, kind, n, nearestStreet(n) + ", " + district(p))
        }
        poi("Home", PoiKind.HOME, 14, 9)
        poi("Office — Tech Park", PoiKind.WORK, 29, 19)
        poi("Central Station", PoiKind.TRANSIT, 20, 13)
        poi("City Mall", PoiKind.SHOP, 24, 11)
        poi("FastCharge Hub", PoiKind.CHARGER, 17, 17)
        poi("Riverside Charging", PoiKind.CHARGER, 26, 15)
        poi("Lakeview Park", PoiKind.PARK, 26, 19)
        poi("City Hospital", PoiKind.HEALTH, 11, 16)
        poi("Chai Point Café", PoiKind.FOOD, 22, 8)
        poi("Spice Garden Restaurant", PoiKind.FOOD, 32, 12)
        poi("Airport Terminal", PoiKind.AIRPORT, 35, 24)
        poi("Fuel & EV Station", PoiKind.FUEL, 8, 21)
        poi("Old Market", PoiKind.SHOP, 15, 14)
        poi("Science College", PoiKind.WORK, 9, 7)
    }

    private fun ordinal(n: Int) = "$n" + when { n % 100 in 11..13 -> "th"; n % 10 == 1 -> "st"; n % 10 == 2 -> "nd"; n % 10 == 3 -> "rd"; else -> "th" }

    private fun district(p: P) = when {
        p.y > riverY(p.x) && p.x > 600 -> "Lakeside"
        p.y > riverY(p.x) -> "North Town"
        p.x > 600 -> "East Bank"
        else -> "Old City"
    }

    fun nearestStreet(n: Int): String = adjacency[n].map { roads[it] }.maxByOrNull { if (it.major) 1 else 0 }?.name ?: "Unnamed road"

    private fun reachableFrom(start: Int): Set<Int> {
        val seen = HashSet<Int>(); val stack = ArrayDeque<Int>(); stack += start
        while (stack.isNotEmpty()) {
            val n = stack.removeLast(); if (!seen.add(n)) continue
            for (r in adjacency[n]) { val rd = roads[r]; stack += if (rd.a == n) rd.b else rd.a }
        }
        return seen
    }

    /** Shortest route by travel time (avenues are faster). */
    fun route(from: Int, to: Poi): Route? {
        val dist = FloatArray(nodes.size) { Float.MAX_VALUE }
        val prev = IntArray(nodes.size) { -1 }
        val prevRoad = IntArray(nodes.size) { -1 }
        val q = PriorityQueue<Pair<Float, Int>>(compareBy { it.first })
        dist[from] = 0f; q += 0f to from
        while (q.isNotEmpty()) {
            val (d, n) = q.poll()!!
            if (d > dist[n]) continue
            if (n == to.node) break
            for (ri in adjacency[n]) {
                val r = roads[ri]; val m = if (r.a == n) r.b else r.a
                val cost = r.length / (if (r.major) 14f else 8f) + 4f  // seconds, plus a little per intersection
                if (d + cost < dist[m]) { dist[m] = d + cost; prev[m] = n; prevRoad[m] = ri; q += dist[m] to m }
            }
        }
        if (dist[to.node] == Float.MAX_VALUE) return null
        val path = ArrayList<Int>(); val streets = ArrayList<String>()
        var n = to.node
        while (n != -1) { path += n; if (prevRoad[n] >= 0) streets += roads[prevRoad[n]].name; n = prev[n] }
        path.reverse(); streets.reverse()
        if (path.size < 2) return null
        return Route(path.map { nodes[it] }, streets, to)
    }

    fun nearestNode(p: P): Int = nodes.indices.filter { adjacency[it].isNotEmpty() }.minBy { (nodes[it] - p).len() }

    fun search(query: String): List<Poi> {
        val q = query.trim().lowercase()
        if (q.isEmpty()) return pois
        return pois.filter { it.name.lowercase().contains(q) || it.kind.name.lowercase().contains(q) || it.address.lowercase().contains(q) }
    }

    val home: Poi get() = pois.first { it.kind == PoiKind.HOME }
}
