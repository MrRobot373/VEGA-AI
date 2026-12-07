package com.gemai.demoui.model

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.ceil
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

// Port of the prototype's navigation/mapData.ts: demo roads, places and routing.

data class MapPoint(val x: Float, val y: Float)
data class MapNode(val id: String, val x: Float, val y: Float)

enum class PlaceKind { Home, Work, Park, Shopping, Culture, Coffee, Charging }

data class MapPlace(val id: String, val name: String, val kind: PlaceKind, val detail: String, val node: MapNode)

data class RoadLeg(val end: Float, val street: String, val heading: Float, val exitHeading: Float)

data class MapRoute(
    val id: String,
    val label: String,
    val points: List<MapPoint>,
    val length: Float,
    val distance: Float,
    val minutes: Int,
    val legs: List<RoadLeg>,
)

const val MAP_WIDTH = 1340f
const val MAP_HEIGHT = 1080f
const val MIN_ZOOM = 0.6f
const val MAX_ZOOM = 2.25f

private val coordinates = linkedMapOf(
    "origin" to (1500f to 1500f), "interchange" to (1470f to 1410f), "west" to (1260f to 1315f), "northwest" to (1110f to 1180f), "park" to (1260f to 1180f),
    "northeast" to (1640f to 1280f), "upperEast" to (1900f to 1120f), "monroe" to (1880f to 1425f), "midtown" to (1510f to 1605f),
    "west14" to (1265f to 1610f), "plaza" to (1260f to 1530f), "parkWest" to (1700f to 1605f), "spring10" to (1510f to 1695f),
    "parkSouth" to (1830f to 1690f), "techWest" to (1270f to 1695f), "downtown" to (1530f to 1875f), "ponce" to (1840f to 1840f),
    "campus" to (1350f to 1830f), "south" to (1550f to 2000f), "east" to (2070f to 1990f),
    "seventeenth" to (1507f to 1540f), "piedmont10" to (1660f to 1694f),
)
val mapNodes = coordinates.map { (id, p) -> MapNode(id, p.first, p.second) }
private val nodeById = mapNodes.associateBy { it.id }
private fun node(id: String) = nodeById.getValue(id)
val ORIGIN = node("origin")

private fun len(a: MapPoint, b: MapPoint) = hypot(b.x - a.x, b.y - a.y)
private fun heading(a: MapPoint, b: MapPoint) = (atan2((b.x - a.x).toDouble(), (-(b.y - a.y)).toDouble()) * 180 / PI).toFloat()
private fun MapNode.pt() = MapPoint(x, y)

/** Catmull–Rom samples, as in the prototype. */
private fun curve(anchors: List<MapPoint>): List<MapPoint> {
    val result = ArrayList<MapPoint>()
    for (i in 0 until anchors.size - 1) {
        val a = anchors[max(0, i - 1)]; val b = anchors[i]; val c = anchors[i + 1]; val d = anchors[min(anchors.size - 1, i + 2)]
        val steps = max(6, ceil(len(b, c) / 7f).toInt())
        for (j in 0 until steps) {
            val t = j.toFloat() / steps; val t2 = t * t; val t3 = t2 * t
            fun v(pa: Float, pb: Float, pc: Float, pd: Float) =
                .5f * (2 * pb + (pc - pa) * t + (2 * pa - 5 * pb + 4 * pc - pd) * t2 + (-pa + 3 * pb - 3 * pc + pd) * t3)
            result.add(MapPoint(v(a.x, b.x, c.x, d.x), v(a.y, b.y, c.y, d.y)))
        }
    }
    result.add(anchors.last())
    return result
}

class Road(val id: String, val from: MapNode, val to: MapNode, val street: String, val points: List<MapPoint>) {
    val length = points.zipWithNext { a, b -> len(a, b) }.sum()
}

private fun road(from: String, to: String, street: String, vararg anchors: Pair<Int, Int>): Road {
    val pts = curve(listOf(node(from).pt()) + anchors.map { MapPoint(it.first.toFloat(), it.second.toFloat()) } + listOf(node(to).pt()))
    return Road("$from/$to", node(from), node(to), street, pts)
}

val mapRoads = listOf(
    road("origin", "interchange", "Brookwood", 1492 to 1460, 1478 to 1430),
    road("interchange", "west", "Northside Drive", 1427 to 1363, 1362 to 1343),
    road("west", "northwest", "Northside Drive", 1195 to 1283, 1145 to 1250, 1123 to 1213),
    road("northwest", "park", "Collier Road", 1145 to 1190, 1200 to 1190),
    road("west", "park", "Howell Mill Road", 1260 to 1275, 1260 to 1220),
    road("interchange", "northeast", "Buford Highway", 1491 to 1380, 1540 to 1349, 1600 to 1317),
    road("northeast", "upperEast", "Buford Highway", 1720 to 1219, 1798 to 1173, 1855 to 1150),
    road("northeast", "monroe", "Monroe Drive", 1670 to 1264, 1740 to 1258, 1748 to 1300, 1780 to 1365, 1820 to 1390),
    road("origin", "seventeenth", "Spring Street"),
    road("seventeenth", "midtown", "Spring Street", 1510 to 1570),
    road("midtown", "west14", "14th Street", 1430 to 1610, 1360 to 1604),
    road("west14", "plaza", "State Street", 1262 to 1573),
    road("plaza", "west", "Howell Mill Road", 1260 to 1440),
    road("plaza", "seventeenth", "17th Street", 1320 to 1535, 1368 to 1565, 1408 to 1558, 1438 to 1543),
    road("midtown", "parkWest", "14th Street", 1595 to 1605, 1650 to 1605),
    road("parkWest", "monroe", "Piedmont Avenue", 1702 to 1586, 1730 to 1557, 1780 to 1513, 1820 to 1470),
    road("midtown", "spring10", "Spring Street", 1510 to 1650),
    road("parkWest", "piedmont10", "Piedmont Avenue", 1688 to 1650),
    road("spring10", "piedmont10", "10th Street", 1600 to 1695),
    road("piedmont10", "parkSouth", "10th Street", 1750 to 1690),
    road("parkSouth", "monroe", "Monroe Drive", 1845 to 1610, 1862 to 1520),
    road("spring10", "techWest", "10th Street", 1380 to 1695),
    road("west14", "techWest", "State Street", 1268 to 1655),
    road("spring10", "downtown", "Spring Street", 1510 to 1775, 1514 to 1820),
    road("techWest", "campus", "Ferst Drive", 1300 to 1735, 1340 to 1750, 1420 to 1758, 1440 to 1780, 1410 to 1810),
    road("campus", "downtown", "North Avenue", 1400 to 1865, 1460 to 1875),
    road("downtown", "ponce", "Ponce de Leon Avenue", 1630 to 1872, 1740 to 1870, 1800 to 1840),
    road("parkSouth", "ponce", "Monroe Drive", 1810 to 1770, 1820 to 1810),
    road("downtown", "south", "Downtown Connector", 1520 to 1912, 1530 to 1960),
    road("south", "east", "Freedom Parkway", 1630 to 2005, 1725 to 2070, 1810 to 2073, 1900 to 2043, 1990 to 2010),
    road("ponce", "east", "Boulevard", 1840 to 1910, 1840 to 1995, 1950 to 1995),
)

val mapPlaces = listOf(
    MapPlace("home", "Home", PlaceKind.Home, "Northside · Residential area", node("northwest")),
    MapPlace("work", "Work", PlaceKind.Work, "Midtown · Technology park", node("campus")),
    MapPlace("river-park", "Riverside Park", PlaceKind.Park, "Northside Park · South entrance", node("park")),
    MapPlace("plaza", "City Plaza", PlaceKind.Shopping, "Atlantic Station · Parking", node("plaza")),
    MapPlace("gallery", "Arts Center", PlaceKind.Culture, "Brookwood · East entrance", node("northeast")),
    MapPlace("coffee", "Lakeside Cafe", PlaceKind.Coffee, "Piedmont Park · Lakeside", node("parkSouth")),
    MapPlace("charge-river", "Park Fast Charger", PlaceKind.Charging, "250 kW · 8 stalls available (demo)", node("monroe")),
    MapPlace("charge-west", "Plaza Fast Charger", PlaceKind.Charging, "250 kW · 6 stalls available (demo)", node("west14")),
    MapPlace("charge-east", "Central Fast Charger", PlaceKind.Charging, "250 kW · 12 stalls available (demo)", node("south")),
)

private data class Step(val node: MapNode, val edge: Road, val reverse: Boolean)
private data class Leg(val edge: Road, val reverse: Boolean)

private val neighbors: Map<String, List<Step>> = HashMap<String, MutableList<Step>>().also { map ->
    for (edge in mapRoads) {
        map.getOrPut(edge.from.id) { mutableListOf() }.add(Step(edge.to, edge, false))
        map.getOrPut(edge.to.id) { mutableListOf() }.add(Step(edge.from, edge, true))
    }
}

private fun shortestPath(destination: MapNode, penalized: Set<String> = emptySet()): List<Leg> {
    val distances = HashMap<String, Float>().apply { put(ORIGIN.id, 0f) }
    val previous = HashMap<String, Triple<String, Road, Boolean>>()
    val pending = LinkedHashSet(mapNodes.map { it.id })
    while (pending.isNotEmpty()) {
        var current: String? = null
        var minimum = Float.POSITIVE_INFINITY
        for (id in pending) { val d = distances[id] ?: Float.POSITIVE_INFINITY; if (d < minimum) { minimum = d; current = id } }
        if (current == null || current == destination.id) break
        pending.remove(current)
        for (n in neighbors[current].orEmpty()) {
            val cost = minimum + n.edge.length * (if (n.edge.id in penalized) 2.8f else 1f)
            if (n.node.id in pending && cost < (distances[n.node.id] ?: Float.POSITIVE_INFINITY)) {
                distances[n.node.id] = cost
                previous[n.node.id] = Triple(current, n.edge, n.reverse)
            }
        }
    }
    val legs = ArrayList<Leg>()
    var cursor = destination.id
    while (cursor != ORIGIN.id) {
        val parent = previous.getValue(cursor)
        legs.add(0, Leg(parent.second, parent.third))
        cursor = parent.first
    }
    return legs
}

private val routeCache = HashMap<String, List<MapRoute>>()

fun routesTo(place: MapPlace): List<MapRoute> = routeCache.getOrPut(place.id) {
    val primary = shortestPath(place.node)
    val alternative = shortestPath(place.node, primary.map { it.edge.id }.toSet())
    val choices = mutableListOf(primary)
    if (alternative.map { it.edge.id } != primary.map { it.edge.id }) choices.add(alternative)
    choices.mapIndexed { index, segments ->
        val points = ArrayList<MapPoint>(); val legs = ArrayList<RoadLeg>()
        var length = 0f
        for (s in segments) {
            val samples = if (s.reverse) s.edge.points.reversed() else s.edge.points
            points.addAll(if (points.isNotEmpty()) samples.drop(1) else samples)
            length += s.edge.length
            legs.add(RoadLeg(length, s.edge.street,
                heading(samples[0], samples[min(5, samples.size - 1)]),
                heading(samples[max(0, samples.size - 6)], samples.last())))
        }
        MapRoute(place.id + "-" + index, if (index == 0) "Recommended" else "Alternative", points, length,
            (length * .006f * 10).roundToInt() / 10f, max(3, (length / 80 + 2).roundHalfUp()), legs)
    }
}

private fun Float.roundHalfUp(): Int = kotlin.math.floor(this + 0.5f).toInt()

data class Guidance(val meters: Int, val instruction: String, val turn: String, val street: String)

fun guidance(route: MapRoute): Guidance {
    val traveled = 0f
    val legIndex = route.legs.indexOfFirst { it.end >= traveled }
    val leg = route.legs.getOrNull(max(0, legIndex)) ?: route.legs.last()
    val next = route.legs.getOrNull(legIndex + 1)
    val turn = if (next != null) ((next.heading - leg.exitHeading + 540) % 360) - 180 else 0f
    return Guidance(
        meters = max(0, (((leg.end - traveled) * 6 / 10)).roundHalfUp() * 10),
        instruction = if (next == null) "Arriving at destination" else if (abs(turn) < 35) "Continue straight" else if (turn > 0) "Turn right ahead" else "Turn left ahead",
        turn = if (next == null) "arrival" else if (abs(turn) < 35) "straight" else if (turn > 0) "right" else "left",
        street = leg.street,
    )
}
