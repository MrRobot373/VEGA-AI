package com.gemai.ivi2.core

import android.Manifest
import android.app.Application
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.media.AudioManager
import android.provider.Settings
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.graphics.ImageBitmap
import androidx.core.content.ContextCompat
import com.gemai.demoui.model.Cockpit
import com.gemai.demoui.model.VehicleProfile
import com.gemai.demoui.platform.AppEntry
import com.gemai.demoui.platform.Contacts
import com.gemai.demoui.platform.Integrations
import com.gemai.demoui.platform.MediaHub
import com.gemai.demoui.platform.Notifications
import com.gemai.demoui.platform.Shell
import com.gemai.gemcar.CarState
import com.gemai.gemcar.WindowPos
import com.gemai.gemvoice.Kind
import com.gemai.gemvoice.Reply
import com.gemai.ivi2.MainActivity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

/** What the panel shows. The first seven are on the rail; the rest open from the app grid. */
enum class Tab { CAR, CLIMATE, SEATS, LIGHTS, MEDIA, MAP, PHONE, APPS, MESSAGES, NOTES, MANUAL, STATUS, SETTINGS, WEB }
/** Which picture of the car fills the screen. WR and WL are the driver's (right) and passenger's (left) windows. */
enum class Shot { HERO, WR, WL, TOP, REAR, FRONT, CABIN, SEAT, SEATP, WIPE, SIDE, SIDEP, BONNET, FUEL, GLOVE, BELTS, PACK }

enum class From { TUBE, APP, LOCAL, NONE }
data class Now(val from: From, val source: String, val title: String, val artist: String, val playing: Boolean, val pos: Float, val length: Float, val art: ImageBitmap?)

/**
 * The one state behind every screen of this look: the activity, the rail and panels over other apps, the call
 * screens and Gem's voice all read and change this. It lives as long as the app does.
 */
class Ivi private constructor(val app: Application, live: Boolean) : Shell {
    /** This look's own settings, kept across restarts. */
    private val store = app.getSharedPreferences("ivi2", Context.MODE_PRIVATE)
    private val kept = mutableStateMapOf<String, Any>().apply { store.all.forEach { (k, v) -> if (v != null) put(k, v) } }
    fun option(id: String, default: Boolean) = kept[id] as? Boolean ?: default
    /** A kept text, blank when there is none. */
    fun words(id: String) = kept[id] as? String ?: ""
    fun text(id: String) = kept[id] as? String ?: ""
    fun keep(id: String, v: Any) { kept[id] = v; store.edit().apply { when (v) { is Boolean -> putBoolean(id, v); is Float -> putFloat(id, v); else -> putString(id, v.toString()) } }.apply(); if (id == "heyGem") m.voice.switchHandsFree(v == true) }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    fun later(ms: Long, block: () -> Unit): Job = scope.launch { delay(ms); block() }
    fun ui(block: () -> Unit) { scope.launch(Dispatchers.Main) { block() } }
    fun io(block: () -> Unit) { scope.launch(Dispatchers.IO) { block() } }

    /** Which car this is, and what it has. */
    val garage = Garage(app)
    val m: Cockpit
    val tube = Tube(this)
    val web = Web(this)
    val micTest = MicTest(this)
    val radio by lazy { Radio(this) }
    val people by lazy { People(this) }
    /** Gem's own eye on the car, and what it does with several things at once. */
    val watch = Watch(this)
    val scenes = Scenes(this)
    /** The speed above which Gem says something. */
    var limit: Int get() = words("limit").toIntOrNull() ?: 100; set(v) = keep("limit", v.coerceIn(40, 140).toString())
    enum class Side { DRIVER, PASSENGER }
    /** Whose side the voice came from; null when that isn't known. */
    var speaker by mutableStateOf<Side?>(null); internal set
    /** Bonnet and flap move only while parked; says so otherwise. */
    fun shut(what: String): Boolean = m.car.parked.also { if (!it) tell("Park first, then the $what opens") }
    /** Something on the screen listens or speaks that Gem must not talk into. */
    val busy: Boolean get() = people.line != null || micTest.at != null || scenes.play == Scenes.Play.SHOW || scenes.play == Scenes.Play.ARRIVE
    /** The radio's page takes the place of the media page. */
    var radioOpen by mutableStateOf(false)
    var webWide by mutableStateOf(false)
    internal fun run(block: suspend CoroutineScope.() -> Unit): Job = scope.launch(block = block)
    internal suspend fun <T> work(block: () -> T): T = kotlinx.coroutines.withContext(Dispatchers.Default) { block() }
    /** YouTube's own app is on this unit. */
    val tubeApp: Boolean by lazy { Integrations.installed(app, Tube.APP) }
    val maps = Maps(this)
    val music = Music(this)
    val setup = Setup(this)
    val link get() = m.link

    var tab by mutableStateOf(Tab.CAR)
    var shot by mutableStateOf(Shot.HERO)
    /** This app's own screen is in front (otherwise the rail floats over another app). */
    var visible: Boolean get() = inFront
        set(v) {
            if (v == inFront) return
            val wasPlaying = tube.playing
            inFront = v; if (v) starts++ else hiddenAt = android.os.SystemClock.elapsedRealtime()
            link.inFront = v
            // Moving the player between this screen and the small window over other apps can pause it: it plays on.
            if (wasPlaying) later(1200) { if (tube.state == Tube.State.PAUSED && Calls.live.isEmpty()) tube.resume() }
        }
    private var inFront by mutableStateOf(false)
    /** When this screen last went behind another one, and when another app was last opened from here. */
    internal var hiddenAt = -10_000L; internal var launchedAt = 0L
    /** All of this app's screens are there to use, in the activity or in front of the unit's own call screen. */
    private val here get() = visible || UnitPhone.covering
    /** Counts how often this screen came to the front: each time it takes the video player back from the small window. */
    var starts by mutableIntStateOf(0); private set
    /** Over another app: the panel is open, or the rail is tucked away. */
    var panelOpen by mutableStateOf(false)
    var railHidden by mutableStateOf(false)
    /** The video uses the panel's place too. */
    var wide by mutableStateOf(false)
    /** The package of the app under the rail. */
    var frontApp by mutableStateOf<String?>(null); private set
    /** What to look up in the car manual, a contact or number to show, the message thread that is open. */
    var manualQuery by mutableStateOf("")
    var dialled by mutableStateOf("")
    var phonePage by mutableStateOf(0)
    var thread by mutableStateOf<String?>(null)
    var typing by mutableStateOf<String?>(null)
    /** Settings shows the messages on the CAN bus. */
    var busOpen by mutableStateOf(false)
    /** The page of Settings that is open: "phone" (the paired phone), "check" (what works on this unit). */
    var page by mutableStateOf("")
    /** The window being dragged now: its picture follows the finger, not the motor. */
    var dragging by mutableStateOf<WindowPos?>(null)
    val frontFog: Boolean get() = m.flag("frontFog")
    val rearFog: Boolean get() = m.flag("rearFog")
    /** Fog lamps shine only with the low beams, as in any car: those come on with them. */
    fun setFog(front: Boolean, on: Boolean) {
        if (on && m.car.lights.headlights in listOf(com.gemai.gemcar.HeadlightMode.OFF, com.gemai.gemcar.HeadlightMode.PARKING)) m.setHeadlights(com.gemai.gemcar.HeadlightMode.ON)
        m.changeSetting(if (front) "frontFog" else "rearFog", on); shot = if (front) Shot.FRONT else Shot.REAR
    }
    /** The Car page is in parts, so that every button is there at once: windows and wipers, doors, charging or fuel, and the rest. */
    enum class CarPage(val title: String) { WINDOWS("Windows"), DOORS("Doors"), ENERGY("Fuel"), MORE("More") }
    var carPage by mutableStateOf(CarPage.WINDOWS)
    /** The Lights page: outside the car, or in the cabin. */
    var lightsInside by mutableStateOf(false)
    val cabinLight: Boolean get() = m.pref("domeLights") == "On"
    /** The lamps flash a few times: "find my car". */
    var flashing by mutableStateOf(false); private set
    private var flashJob: Job? = null
    fun flash(show: Boolean = true) { if (show) shot = Shot.FRONT; flashing = true; flashJob?.cancel(); flashJob = later(3600) { flashing = false } }
    /** Driver and passenger each have their own temperature on the Climate page. */
    var twoZones by mutableStateOf(false)
    val zonesApart: Boolean get() = twoZones || m.car.climate.driverTemp != m.car.climate.passengerTemp
    fun warmer(zone: com.gemai.gemcar.Zone, by: Float) { if (zone == com.gemai.gemcar.Zone.DRIVER) m.driverTemp += by else m.passengerTemp += by; if (!m.climatePowered) m.climatePowered = true }
    /** Windows shut, wipers off, outside air shut: ready for the brushes. */
    fun carWash(on: Boolean) { if (on) { m.setWindow(null, 0f); m.setWipers(com.gemai.gemcar.WiperMode.OFF); m.recirculate = true; if (m.sunroofOpen) m.sunroofOpen = false }; m.saveSettings(mapOf("washMode" to on), null) }
    /** Whose seat the Seats page is about. */
    var seat by mutableStateOf(com.gemai.gemcar.Zone.DRIVER)
    /** Which light the colours on the Lights page are for: the doors, or the dashboard (and, with one colour, all of it). */
    var moodDoors by mutableStateOf(false)
    var moodLevel: Float get() = kept["moodLevel"] as? Float ?: .8f; set(v) = keep("moodLevel", v)
    /** Both front seats together; "passenger 24 degrees" by voice sets one side. */
    fun warmer(by: Float) { val t = m.driverTemp + by; m.driverTemp = t; m.passengerTemp = t; if (!m.climatePowered) m.climatePowered = true }
    /** A line the screen says by itself ("This unit can't place calls"). */
    var notice by mutableStateOf<String?>(null); private set
    private var noticeJob: Job? = null
    fun tell(text: String) { notice = text; noticeJob?.cancel(); noticeJob = later(4500) { notice = null } }
    var clock by mutableLongStateOf(System.currentTimeMillis()); private set

    override val rightHandDrive get() = true
    override val samples get() = false
    override val offlineWake get() = true
    override fun setting(id: String): Any? = when (id) { "moodLevel" -> (moodLevel * 100).roundToInt(); "plainScreen" -> true; "bargeIn" -> option("bargeIn", true); "profile" -> people.current ?: "Driver 1"; "unitPrice" -> unitPrice; "fuelPrice" -> fuelPrice; else -> null }
    override fun changeSetting(id: String, value: Any): Boolean = if ((id == "unitPrice" || id == "fuelPrice") && value is Number) { keep(id, value.toFloat()); true } else if (id == "profile") people.use(value.toString()) else (id == "moodLevel" && value is Int).also { if (it) moodLevel = (value as Int) / 100f }
    override fun line(text: String): Boolean { tell(text); return true }
    override fun lacks(option: String): Boolean = Garage.OPTIONS.any { it.id == option } && !garage.has(option)
    override val routeKm: Int? get() = maps.km
    /** What a unit of electricity and a litre of petrol cost here, once somebody has said so. */
    val unitPrice: Float? get() = kept["unitPrice"] as? Float
    val fuelPrice: Float? get() = kept["fuelPrice"] as? Float

    /** Changes the car ([change]) and brings everything in line with it. [fresh]: it is another car, parked and locked. */
    fun fit(fresh: Boolean = false, change: () -> Unit) { change(); refit(fresh); if (fresh) { twoZones = false; seat = com.gemai.gemcar.Zone.DRIVER; rearSeats = false; shot = Shot.HERO; carPage = CarPage.WINDOWS } }
    private fun refit(fresh: Boolean) {
        VehicleProfile.start = garage.kind.id
        m.switchVehicle(garage.kind.id, fresh)
        m.vehicle.extras = setOfNotNull("turn", "bonnet".takeIf { !garage.electric && garage.has("bonnet") }, "fuel_flap".takeIf { garage.has("fuel_flap") })
        // What the car hasn't got any more is off or shut.
        for ((option, setting) in listOf("front_fog" to "frontFog", "rear_fog" to "rearFog", "glovebox" to "glovebox", "fold_mirrors" to "foldMirrors", "auto_high" to "adaptiveLights", "way_home" to "headlightExit", "alarm" to "securityAlarm")) if (!garage.has(option) && m.flag(setting)) m.changeSetting(setting, false)
        if (!garage.has("rear_heat")) rearSeats = false
        if (!garage.has("zones")) { twoZones = false; if (m.passengerTemp != m.driverTemp) m.passengerTemp = m.driverTemp }
        m.vehicle.setTempSync(!garage.has("zones"))
        m.syncCar()
    }
    /** The picture for the Charge or Fuel page: the port when something is there to see, else the battery in the car. */
    fun energyShot(c: CarState = m.car): Shot = if (!garage.electric || c.body.chargePortOpen && !c.energy.charging) Shot.FUEL else Shot.PACK
    /** The Charge or Fuel page, from anywhere. */
    fun openEnergy() { open(Tab.CAR); carPage = CarPage.ENERGY; shot = energyShot() }
    /** The Seats page is about the back seats. */
    var rearSeats by mutableStateOf(false)

    init {
        garage.install()
        Contacts.samples = false
        m = Cockpit(app)
        m.shell = this
        refit(false)
        m.voice.speaks = if (words("lang") == "HI") com.gemai.gemvoice.nlu.Lang.HI else com.gemai.gemvoice.nlu.Lang.EN
        Calls.attach(this)
        UnitPhone.attach(this)
        m.playing = false           // the shared player starts with the primary look's sample song "on"
        music.begin()
        m.vehicle.setOutsideTemp(31f)   // until the car says it on the bus: the simulated one forgets it at every start
        Notifications.tap = { maps.read(it) }
        Notifications.gone = { k -> maps.gone(k); Calls.notificationGone(k) }
        if (live) start()
    }

    private val audio get() = app.getSystemService(AudioManager::class.java)

    private fun start() {
        m.system.start(); m.system.tick()
        readVolume()
        ContextCompat.registerReceiver(app, object : BroadcastReceiver() { override fun onReceive(c: Context, i: Intent) = readVolume() }, IntentFilter("android.media.VOLUME_CHANGED_ACTION"), ContextCompat.RECEIVER_EXPORTED)
        ContextCompat.registerReceiver(app, object : BroadcastReceiver() { override fun onReceive(c: Context, i: Intent) = m.refreshApps() },
            IntentFilter().apply { addAction(Intent.ACTION_PACKAGE_ADDED); addAction(Intent.ACTION_PACKAGE_REMOVED); addDataScheme("package") }, ContextCompat.RECEIVER_EXPORTED)
        io { val list = m.apps.entries(); ui { if (m.appList.isEmpty()) m.refreshApps().also { list.size } } }
        m.voice.start()
        m.voice.switchHandsFree(option("heyGem", true))
        Frame(this).watch(scope)
        music.watch(scope)
        link.start(scope)
        run { while (true) { delay(12_000); people.keep(); m.voice.speaks.name.let { if (it != words("lang")) keep("lang", it) } } }
        run { delay(4000); while (true) { delay(350); watch.look() } }
        run { var was = m.vehicle.state.value; m.vehicle.state.collect { now -> val b = was; was = now; if (b.body.locked != now.body.locked || b.comfort.occupied[0] != now.comfort.occupied[0] || b.speedKmh > 0 != now.speedKmh > 0 || b.gear != now.gear) scenes.moved(b, now) } }
        // The unit sleeps with the car: when it wakes after a while, somebody has got in.
        ContextCompat.registerReceiver(app, object : BroadcastReceiver() { override fun onReceive(c: Context, i: Intent) { val at = android.os.SystemClock.elapsedRealtime()
            if (i.action == Intent.ACTION_SCREEN_OFF) { offAt = at; people.keep() } else if (offAt > 0 && at - offAt > 180_000) { people.left(); welcomedAt = Long.MIN_VALUE / 2; greet() } } }, IntentFilter().apply { addAction(Intent.ACTION_SCREEN_OFF); addAction(Intent.ACTION_SCREEN_ON) }, ContextCompat.RECEIVER_EXPORTED)
        io { m.voice.warmUp() }
        scope.launch { while (isActive) { delay(500); val t = System.currentTimeMillis(); if (now.playing || Calls.live.isNotEmpty() || m.sosAt != null || t / 15_000 != clock / 15_000) { clock = t; m.system.tick() }; sos(t) } }
        scope.launch { snapshotFlow { Notifications.list.toList() }.collect { l -> l.forEach(Calls::fromNotification) } }
        scope.launch { snapshotFlow { MediaHub.ext?.takeIf { it.playing }?.pkg }.collect { pkg -> if (pkg != null && pkg == waitingFor) { waitingFor = null; later(900) { back(Tab.MEDIA) } } } }
        // The car starts to move: moving pictures stop, as in any car.
        scope.launch { snapshotFlow { m.car.speedKmh > 0 }.collect { moving -> if (moving && tube.playing) { tube.pause(); tell("The video is paused while the car moves") } } }
    }

    private fun sos(t: Long) { m.sosAt?.let { if (t - it >= 5000) m.fireSos() } }

    // ------------------------------------------------------------------ moving between screens

    private data class Place(val tab: Tab, val shot: Shot, val panel: Boolean)
    private var before: Place? = null
    private var shown: Place? = null
    private var settleJob: Job? = null
    private fun here() = Place(tab, shot, panelOpen)

    /** The picture that belongs to the car screen now: whatever stands open is what you see. */
    fun carShot(c: CarState = m.car): Shot = when {
        c.body.doorsOpen || c.body.sunroofOpen -> Shot.TOP
        c.body.trunkOpen -> Shot.REAR
        c.body.bonnetOpen || c.body.frunkOpen -> Shot.BONNET
        c.energy.charging -> Shot.PACK
        c.body.fuelFlapOpen || c.body.chargePortOpen -> Shot.FUEL
        c.windows.fl > 0 || c.windows.rr > 0 -> Shot.WR
        c.windows.fr > 0 || c.windows.rl > 0 -> Shot.WL
        c.wipers.mode != com.gemai.gemcar.WiperMode.OFF -> Shot.WIPE
        else -> Shot.HERO
    }
    private fun shotFor(t: Tab) = when (t) { Tab.CLIMATE -> Shot.CABIN; Tab.SEATS -> if (rearSeats) Shot.BELTS else if (seat == com.gemai.gemcar.Zone.DRIVER) Shot.SEAT else Shot.SEATP; Tab.LIGHTS -> if (lightsInside) Shot.CABIN else if (rearFog && !frontFog) Shot.REAR else Shot.FRONT; else -> carShot() }

    /** A tap on the rail or the app grid. */
    fun open(t: Tab) {
        touched()
        if (!here) { over(t); return }
        if (t == Tab.MAP) { tab = Tab.MAP; if (maps.installed) maps.open(); return }
        if (t == Tab.MEDIA && tab == Tab.MEDIA) wide = !wide && tube.onScreen else wide = false
        if (t != Tab.MEDIA) { music.open = false; radioOpen = false }
        if (t != Tab.WEB) webWide = false
        tab = t; shot = shotFor(t)
        if (t == Tab.PHONE) Calls.loadRecent()
        if (t == Tab.SETTINGS) page = ""
    }

    /** The same tap while another app is in front: Car goes home, Map opens the map, the rest open over the app. */
    private fun over(t: Tab) {
        when {
            t == Tab.CAR -> back(Tab.CAR)
            t == Tab.PHONE && Calls.live.any { it.id.startsWith("u:") } -> { tab = t; UnitPhone.returnTo() }
            t == Tab.MAP && frontApp != Maps.PKG && maps.installed -> { tab = Tab.MAP; maps.open() }
            tab == t && panelOpen -> panelOpen = false
            else -> { tab = t; shot = shotFor(t); panelOpen = true; if (t == Tab.PHONE) Calls.loadRecent() }
        }
    }

    /** Anything the driver touches cancels Gem's own "go back to where you were". */
    fun touched() { touchedAt = android.os.SystemClock.elapsedRealtime(); settleJob?.cancel(); before = null; shown = null; closeSoon?.cancel() }

    /** When the driver last touched the screen or spoke to Gem. */
    internal var touchedAt = 0L

    /** Shows something on the car for a moment, then goes back to what was there. */
    fun glance(s: Shot, ms: Long) {
        if (s == shot && tab == Tab.CAR) return
        if (before == null) before = here()
        if (tab == Tab.MEDIA || tab == Tab.WEB || tab == Tab.MAP) { if (tube.onScreen && tube.playing && s != Shot.BELTS) { before = null; return }; tab = Tab.CAR }
        shot = s; shown = here(); settle(ms)
    }

    /** Starts typing something ("contact", "tube", "place", "home", …) on this app's own screen, where there is a keyboard. */
    fun type(what: String) { touched(); if (!visible) back(tab, really = true); typing = what }
    /** Asks Android for one thing from the set-up list; needs this app's screen. */
    var asking by mutableStateOf<Setup.Need?>(null)
    fun askFor(n: Setup.Need) { if (!visible) back(really = true); asking = n }

    /** Brings this app's screen to the front. */
    fun back(t: Tab? = null, really: Boolean = false) {
        if (t != null) { tab = t; shot = shotFor(t); if (t != Tab.MEDIA) { wide = false; music.open = false } }
        panelOpen = false; frontApp = null
        if (visible || UnitPhone.covering && !really) return
        launchedAt = android.os.SystemClock.elapsedRealtime()
        runCatching { app.startActivity(Intent(app, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_REORDER_TO_FRONT or Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_NO_ANIMATION)) }
    }
    fun front(t: Tab) { touched(); back(t) }

    /** Opens another app under the rail. */
    fun launch(i: Intent): Boolean {
        launchedAt = android.os.SystemClock.elapsedRealtime(); UnitPhone.stepAside()
        val pkg = i.`package` ?: i.component?.packageName ?: i.resolveActivity(app.packageManager)?.packageName
        return runCatching { app.startActivity(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_NO_ANIMATION)); true }.getOrDefault(false).also {
            if (it) { frontApp = pkg; panelOpen = pkg == Maps.PKG; if (pkg == Maps.PKG) { tab = Tab.MAP; collapse(9000) } }
        }
    }
    fun launchApp(e: AppEntry): Boolean = e.pkg?.let { app.packageManager.getLaunchIntentForPackage(it) }?.let { it.setPackage(e.pkg); launch(it) } == true

    /** The panel over another app closes by itself after a while, unless it is being used. */
    private var closeSoon: Job? = null
    fun collapse(ms: Long) { closeSoon?.cancel(); closeSoon = later(ms) { if (Calls.ringing == null && m.sosAt == null) panelOpen = false } }

    // ------------------------------------------------------------------ calls

    private var beforeCall: Place? = null
    private var announceJob: Job? = null
    /** A call comes in: its panel shows at once, on this screen or over the app in front. */
    fun ringing(c: LiveCall) {
        if (beforeCall == null) beforeCall = here()
        railHidden = false
        if (tube.playing) { tube.pause(); videoWaits = true }
        if (!visible) { if (Settings.canDrawOverlays(app)) panelOpen = true else KeepAlive.ring(app, c) }
        announceJob?.cancel()
        if (option("sayCaller", true)) announceJob = later(3200) {
            if (Calls.ringing?.id == c.id) { Calls.silence(); m.voice.announce("${c.name} is calling. Shall I answer?", "${c.name} का कॉल आ रहा है। उठाऊँ?", listenAfter = true) }
        }
    }
    private var videoWaits = false
    fun callStarted() {
        announceJob?.cancel()
        // The other side should be heard, not Gem or a song; Gem's button still works during a call.
        if (tube.playing) { tube.pause(); videoWaits = true }
        m.voice.switchHandsFree(false)
        if (m.voice.phase != com.gemai.demoui.voice.VoicePhase.IDLE) m.voice.stop()
        if (beforeCall == null) beforeCall = here(); settleJob?.cancel(); before = null; tab = Tab.PHONE; if (!visible) { panelOpen = true; collapse(8000) }
        KeepAlive.quiet(app)
    }
    fun callsOver() {
        announceJob?.cancel(); KeepAlive.quiet(app)
        if (option("heyGem", true)) m.voice.switchHandsFree(true)
        if (videoWaits) { videoWaits = false; tube.resume() }
        beforeCall?.let { if (tab == Tab.PHONE) { tab = it.tab; shot = it.shot }; if (!visible) panelOpen = it.panel }
        beforeCall = null
    }

    override fun call(name: String, number: String): Boolean {
        if (Calls.place(name, number)) { tab = Tab.PHONE; return true }
        tell(if (UnitPhone.learnt == null && UnitPhone.candidates().isNotEmpty()) "Set up the paired phone in Settings first" else if (Calls.isPhoneApp()) "No SIM or paired phone line on this unit" else "Allow calls in Settings on this screen first")
        return false
    }
    override fun answer(): Boolean = Calls.answer()
    override fun hangUp(): Boolean = Calls.end()
    override fun recentCalls(): List<Pair<String, Boolean>> = Calls.recent.map { it.name to (it.kind != PastCall.Kind.OUT) }

    override val inCall get() = Calls.live.isNotEmpty()
    override fun answers(text: String) = watch.waitsFor(text) || scenes.knows(text)
    override fun owns(text: String): Boolean = Talk.radio(text, radio.stations) != null || Talk.web(text, tab == Tab.WEB && web.open) != null || scenes.knows(text)
    /** While the phone rings, a plain "yes" or "no" is about the call. */
    override fun intercept(text: String): Reply? {
        heard()
        val t = text.lowercase().trim(' ', '.', '!', '?', '।')
        if (Calls.ringing == null) {
            // "I'm leaving at six" asks for a cool car at six, not for the goodbye: what the whole sentence means goes first.
            val p = if (m.voice.waiting || m.sosAt != null || scenes.play != null && Talk.STOP.matches(Talk.plain(text)) || watch.waitsFor(text)) null else com.gemai.gemvoice.Said.plain(text)?.takeIf { it.lowercase() != t }
            return if (p == null) own(text, t) else if (p.startsWith("#")) null else own(p, p.lowercase())?.copy(lang = Talk.lang(text))
        }
        return when {
            NO.containsMatchIn(t) -> { Calls.end(Calls.ringing?.id); Reply("Declined.", "कॉल काट दी।", kind = Kind.ACTION, intent = "ivi.reject") }
            YES.containsMatchIn(t) -> { Calls.answer(); Reply("Connecting.", "जोड़ रही हूँ।", kind = Kind.ACTION, intent = "ivi.answer") }
            else -> null
        }
    }

    private fun own(text: String, t: String): Reply? = (watch.answer(text) ?: scenes.answer(text))?.also { m.syncCar(); show(it) } ?: people.answer(text) ?: aboutRadio(text) ?: aboutWeb(text) ?: aboutVideo(t)

    private fun said(text: String, en: String, hi: String, kind: Kind = Kind.ACTION, i: String) = Reply(en, hi, lang = Talk.lang(text), kind = kind, intent = i)
    /** "98.3 FM lagao", "Radio Mirchi", "next station", "radio off". */
    private fun aboutRadio(text: String): Reply? {
        val a = Talk.radio(text, radio.stations) ?: return null
        if ((a == Talk.Radio.Next || a == Talk.Radio.Previous || a == Talk.Radio.Off || a == Talk.Radio.Save) && !radio.on) return if (a == Talk.Radio.Off) said(text, "The radio is off already.", "रेडियो पहले से बंद है।", i = "media.radio.off") else { radio.start(); radioPage(); tuned(text) }
        when (a) { is Talk.Radio.Tune -> radio.tune(a.mhz); is Talk.Radio.Station -> radio.tune(radio.stations.first { it.first == a.name }.second); Talk.Radio.On -> radio.start(); Talk.Radio.Next -> radio.step(1); Talk.Radio.Previous -> radio.step(-1)
            Talk.Radio.Off -> { radio.off(); return said(text, "Radio off.", "रेडियो बंद कर दिया।", i = "media.radio.off") }
            Talk.Radio.Save -> { radio.star(); radioPage(); return said(text, "Saved ${Radio.text(radio.mhz)}.", "${Radio.text(radio.mhz)} सेव कर दिया।", i = "media.radio.save") } }
        radioPage(); return tuned(text)
    }
    private fun radioPage() { if (tab != Tab.MEDIA) { tab = Tab.MEDIA; shot = carShot() }; music.open = false; radioOpen = true; wide = false }
    private fun tuned(text: String): Reply = if (radio.state == Radio.State.NO_APP) said(text, "I can't find a radio app on this unit. Choose it on the screen.", "इस यूनिट पर रेडियो ऐप नहीं मिला। स्क्रीन पर चुनिए।", Kind.UNSUPPORTED, "media.radio.set")
        else { val n = radio.nameOf(radio.mhz); said(text, (n?.let { "$it, " } ?: "") + "${Radio.text(radio.mhz)} FM.", (n?.let { "$it, " } ?: "") + "${Radio.text(radio.mhz)} एफ़एम।", i = "media.radio.set") }

    /** "Search the web for …", "open wikipedia.org", and "scroll down" while a page is open. */
    private fun aboutWeb(text: String): Reply? {
        val a = Talk.web(text, tab == Tab.WEB && web.open) ?: return null
        if (!web.available) return said(text, "This unit has no web part, so pages can't open here.", "इस यूनिट पर वेब पेज नहीं खुल सकते।", Kind.UNSUPPORTED, "web")
        if (m.car.speedKmh > 0 && a != Talk.Web.Close) return said(text, "The browser is for when we've stopped. Ask me instead, and I'll read you the answer.", "ब्राउज़र गाड़ी रुकने पर चलेगा। मुझसे पूछिए, मैं जवाब सुना दूँगी।", Kind.REFUSED, "web")
        fun ok(en: String, hi: String) = said(text, en, hi, i = "web")
        return when (a) { is Talk.Web.Search -> { web.go(a.what); ok("Here's what the web says about ${a.what}.", "${a.what} के बारे में वेब पर यह मिला।") }; is Talk.Web.Site -> { web.go(a.address); ok("Opening ${a.address}.", "${a.address} खोल रही हूँ।") }
            Talk.Web.Open -> { front(Tab.WEB); ok("The browser is open. What shall I search for?", "ब्राउज़र खुल गया। क्या खोजूँ?") }; Talk.Web.Close -> { web.close(); front(Tab.CAR); ok("Browser closed.", "ब्राउज़र बंद कर दिया।") }
            Talk.Web.Back -> if (web.back()) ok("Going back.", "पीछे जा रही हूँ।") else ok("This is the first page.", "यह पहला पेज है।"); Talk.Web.Forward -> if (web.forward()) ok("Next page.", "अगला पेज।") else ok("There is no next page.", "अगला पेज नहीं है।")
            Talk.Web.Reload -> { web.again(); ok("Loading it again.", "फिर से लोड कर रही हूँ।") }; Talk.Web.Down -> { web.scroll(true); ok("Further down.", "नीचे।") }; Talk.Web.Up -> { web.scroll(false); ok("Further up.", "ऊपर।") } }
    }

    // ------------------------------------------------------------------ who is here, and hello

    override val hidden get() = people.valet
    override val needsVoice get() = people.needsVoice
    override fun heardVoice(text: String, pcm: FloatArray) = people.heard(text, pcm)

    var welcome by mutableStateOf<Welcome.Words?>(null); private set
    private var welcomedAt = Long.MIN_VALUE / 2
    val brand get() = text("brand").ifBlank { "Gem" }
    /** Somebody has got in: a word of welcome on the screen and aloud, then a moment to say hello back. */
    fun greet(now: Boolean = false) {
        val at = android.os.SystemClock.elapsedRealtime()
        if (!now && (!option("welcome", true) || at - welcomedAt < 600_000 || Calls.live.isNotEmpty() || m.car.speedKmh > 0)) return
        welcomedAt = at
        val t = java.time.LocalDateTime.now(); val today = m.events.firstOrNull { e -> java.time.Instant.ofEpochMilli(e.begin).atZone(java.time.ZoneId.systemDefault()).toLocalDateTime().let { it.isAfter(t) && it.toLocalDate() == t.toLocalDate() } }.takeIf { !people.valet }
        val first = today?.let { "${it.title} at ${java.time.Instant.ofEpochMilli(it.begin).atZone(java.time.ZoneId.systemDefault()).format(java.time.format.DateTimeFormatter.ofPattern("h:mm a", java.util.Locale.ENGLISH))}" }
        val w = Welcome.words(brand, people.current?.takeIf { it != People.GUEST && it != People.VALET }, t.toLocalDate(), t.toLocalTime(), m.car.energy.batteryPct <= 12, first, garage.electric)
        if (option("welcomeCar", true) && m.car.parked && visible) scenes.arrive(w.top, w.main) else { welcome = w; later(5200) { if (welcome === w) welcome = null } }
        later(if (now) 300 else 1200) { m.voice.announce(w.en, w.hi, listenAfter = people.needsVoice && micAllowed(), soft = true) }
    }
    fun welcomed() { welcome = null }
    private var offAt = 0L

    /** This app makes a sound of its own: what else plays stops. */
    fun soundStarts() { if (tube.playing) tube.pause(); if (MediaHub.ext?.playing == true) MediaHub.pause(); if (m.localMusic.active && m.playing) m.playMusic(false) }
    fun silenceOthers() { val f = android.media.AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN).setAudioAttributes(android.media.AudioAttributes.Builder().setUsage(android.media.AudioAttributes.USAGE_MEDIA).build()).build(); runCatching { audio.requestAudioFocus(f); audio.abandonAudioFocusRequest(f) } }

    /** With YouTube open: "close the video", "play the third one". */
    private fun aboutVideo(t: String): Reply? {
        if (tube.state == Tube.State.OFF) return null
        if (CLOSE_VIDEO.containsMatchIn(t)) { tube.close(); wide = false; return Reply("YouTube is closed.", "यूट्यूब बंद कर दिया।", kind = Kind.ACTION, intent = "media.stop") }
        if (PICK.containsMatchIn(t) && t.split(' ').size <= 7) {
            val i = ORDINALS.indexOfFirst { it.containsMatchIn(t) }
            tube.results.getOrNull(i)?.let { v -> tube.play(i); return Reply("Playing ${v.title.take(60)}.", "चला रही हूँ।", kind = Kind.ACTION, intent = "media.play") }
        }
        return null
    }

    // ------------------------------------------------------------------ voice: show what changed

    private var carBefore: CarState? = null
    private fun heard() { touchedAt = android.os.SystemClock.elapsedRealtime(); carBefore = m.vehicle.state.value; settleJob?.cancel() }

    override fun show(r: Reply): Boolean {
        val now = m.vehicle.state.value
        val moved = carBefore?.let { moved(it, now, carShot(now), shot) }
        carBefore = now
        val s = r.screen.orEmpty()
        val to: Pair<Tab, Shot>? = moved ?: when {
            s == "stay" || s == "call" || s == "sos" || s == "map" && !visible -> null
            s == "climate" -> Tab.CLIMATE to Shot.CABIN
            s == "map" -> Tab.MAP to shot
            s == "seats" -> Tab.SEATS to Shot.SEAT
            s == "lights" -> Tab.LIGHTS to if ("rear_fog" in r.intent) Shot.REAR else Shot.FRONT
            s == "music" -> Tab.MEDIA to shot
            s == "phone" -> { Calls.loadRecent(); Tab.PHONE to shot }
            s == "notes" -> Tab.NOTES to shot
            s.startsWith("messages") -> { thread = s.substringAfter(':', "").ifBlank { null }; Tab.MESSAGES to shot }
            s.startsWith("manual:") -> { manualQuery = s.removePrefix("manual:"); Tab.MANUAL to shot }
            s == "energy" -> { carPage = CarPage.ENERGY; Tab.CAR to energyShot(now) }
            s == "settings" || s.startsWith("page:") -> Tab.SETTINGS to shot
            s == "car" || s == "cabin" -> Tab.CAR to when { "window" in r.intent -> if (shot == Shot.WL) Shot.WL else Shot.WR; "door" in r.intent -> Shot.TOP; "trunk" in r.intent || "boot" in r.intent -> Shot.REAR; else -> carShot(now) }
            else -> null
        }
            .let { (if (r.kind == Kind.UNSUPPORTED) null else place(r.intent, now, moved != null)) ?: it }
        if (to == null) { if (s == "call") tab = Tab.PHONE; return true }
        if (moved != null) when (moved.first) {
            Tab.CAR -> carPage = if (moved.second == Shot.WIPE || moved.second == Shot.WR || moved.second == Shot.WL) CarPage.WINDOWS else if (moved.second == Shot.FUEL || moved.second == Shot.PACK) CarPage.ENERGY else if (moved.second == Shot.BONNET) CarPage.MORE else CarPage.DOORS
            Tab.LIGHTS -> lightsInside = moved.second == Shot.CABIN
            else -> Unit
        }
        if (before == null) before = here()
        if (to.first == Tab.SEATS) rearSeats = to.second == Shot.BELTS
        if (to.second == Shot.SEATP || to.second == Shot.SIDEP) seat = com.gemai.gemcar.Zone.PASSENGER else if (to.second == Shot.SEAT || to.second == Shot.SIDE) seat = com.gemai.gemcar.Zone.DRIVER
        tab = to.first; shot = to.second; wide = false; if (tab != Tab.MEDIA) music.open = false
        if (!visible) { panelOpen = true; closeSoon?.cancel() }
        shown = here()
        return true
    }

    /** The page and the picture for what only the words say: a setting of the car, or something that was as asked already. */
    private fun place(i: String, now: CarState, moved: Boolean): Pair<Tab, Shot>? {
        when {
            i.startsWith("window.") -> carPage = CarPage.WINDOWS
            i.startsWith("wiper.") || i.startsWith("washer.") && i != "washer.level.get" -> { carPage = CarPage.WINDOWS; return Tab.CAR to Shot.WIPE }
            i.startsWith("body.window_lock") || i.startsWith("body.walkaway") || i.startsWith("body.glovebox") -> { carPage = CarPage.MORE; return Tab.CAR to if ("glovebox" in i) Shot.GLOVE else Shot.HERO }
            i.startsWith("body.hood") || i.startsWith("body.frunk") -> { carPage = CarPage.MORE; return Tab.CAR to Shot.BONNET }
            i.startsWith("body.fuel_flap") || i.startsWith("body.charge_flap") -> { carPage = CarPage.ENERGY; return Tab.CAR to Shot.FUEL }
            i.startsWith("ev.") || i.startsWith("ice.") && "oil" !in i && "engine" !in i -> { carPage = CarPage.ENERGY; return Tab.CAR to energyShot(now) }
            i.startsWith("status.seatbelt") || i.startsWith("status.occupancy") -> return Tab.STATUS to Shot.BELTS
            i.startsWith("status.tpms") -> return Tab.STATUS to Shot.TOP
            i.startsWith("mirror.fold") || i.startsWith("mirror.unfold") || i == "mirror.status.get" || i.startsWith("security.carwash") || i.startsWith("security.alarm") -> { carPage = CarPage.MORE; return Tab.CAR to if (i.startsWith("mirror")) Shot.FRONT else Shot.HERO }
            i == "body.flash" || i == "body.locate" -> { carPage = CarPage.MORE; flash(); return Tab.CAR to Shot.FRONT }
            i.startsWith("body.") -> carPage = CarPage.DOORS
            i.startsWith("cabin.light.") || i.startsWith("cabin.color") || i.startsWith("cabin.brightness") || i.startsWith("cabin.theme") -> { lightsInside = true; return Tab.LIGHTS to Shot.CABIN }
            i.startsWith("light.") -> lightsInside = false
            i.startsWith("hvac.") && moved -> twoZones = false
            i.startsWith("ui.brightness") -> { page = "screen"; return Tab.SETTINGS to shot }
            i == "ui.interior" -> return Tab.CAR to Shot.CABIN
            i == "ui.top" -> return Tab.CAR to Shot.TOP
            i == "ui.rear" -> return Tab.CAR to Shot.REAR
            i == "ui.front" -> return Tab.CAR to Shot.FRONT
            i == "ui.exterior" || i == "ui.reset_camera" -> return Tab.CAR to Shot.HERO
            i.startsWith("seat.slide") || i.startsWith("seat.height") || i.startsWith("seat.recline") || i == "seat.forward" || i == "seat.back" -> if (!moved) return Tab.SEATS to Shot.SIDE
            i.startsWith("status.") && i != "status.manual.get" && i != "status.vin.get" && !i.startsWith("status.ota") && !i.startsWith("status.software") || i == "washer.level.get" || i == "hvac.outside_temp.get" || i == "ice.check_engine.get" -> if (!moved) return Tab.STATUS to shot
        }
        return null
    }

    override fun settle(ms: Long) {
        val b = before ?: return
        settleJob?.cancel()
        settleJob = later(ms) {
            // Only when the driver hasn't gone somewhere else meanwhile.
            if (here() == shown) { tab = b.tab; shot = if (b.tab == Tab.CAR) carShot() else b.shot; panelOpen = b.panel && !visible }
            before = null; shown = null
        }
    }

    /** The car itself did something (a door opened by hand): the car screen shows the side where it happened. */
    /** "GMSBEV…": an electric car is on the bus, so this screen becomes an electric car's. */
    override fun carNumber(number: String) {
        val k = kindOf(number) ?: return; if (garage.kind == k) return
        fit(fresh = true) { garage.kind = k }; tell(if (k == Garage.Kind.ELECTRIC) "An electric car is connected" else "A petrol car is connected")
    }
    override fun carMoved(was: CarState) {
        val now = m.vehicle.state.value
        if (tab == Tab.CAR && dragging == null) moved(was, now, carShot(now), shot)?.let { (t, s) -> if (t == Tab.CAR) { shot = s; carPage = if (was.windows != now.windows || was.wipers != now.wipers) CarPage.WINDOWS else if (s == Shot.FUEL || s == Shot.PACK) CarPage.ENERGY else if (s == Shot.BONNET) CarPage.MORE else CarPage.DOORS } }
        // The plug is in: a look at the port, then at the battery filling up.
        if (!was.energy.plugged && now.energy.plugged) later(5200) { if (tab == Tab.CAR && carPage == CarPage.ENERGY && shot == Shot.FUEL && m.car.energy.charging) shot = Shot.PACK }
    }

    // ------------------------------------------------------------------ media

    /** What is playing, wherever it plays: the video here, another app, or the unit's own songs. */
    val now: Now get() {
        val v = tube.current.takeIf { tube.onScreen }
        val e = MediaHub.ext
        val s = m.library.getOrNull(m.songIndex)?.takeIf { it.local != null && m.localMusic.active }
        fun ofTube() = Now(From.TUBE, "YouTube", v!!.title, v.by, tube.playing, tube.pos, tube.duration, tube.covers[v.id])
        clock       // read, so that whoever shows the position is redrawn as it moves
        fun ofApp() = Now(From.APP, e!!.app, e.title, e.artist, e.playing, e.positionNow() / 1000f, e.durationMs / 1000f, e.art)
        fun ofSong() = Now(From.LOCAL, "My music", s!!.title, s.artist, m.playing, m.localMusic.positionMs / 1000f, s.duration.toFloat(), music.art(s.local!!))
        return when {
            v != null && tube.playing -> ofTube()
            e?.playing == true -> ofApp()
            s != null && m.playing -> ofSong()
            v != null -> ofTube()
            e != null -> ofApp()
            s != null -> ofSong()
            else -> Now(From.NONE, "", "", "", false, 0f, 0f, null)
        }
    }
    override fun nowPlaying(): String? = now.takeIf { it.from != From.NONE }?.let { it.title + (if (it.artist.isNotBlank()) " by ${it.artist}" else "") }

    fun videoStarted() {
        // One sound at a time.
        if (MediaHub.ext?.playing == true) MediaHub.pause()
        if (m.localMusic.active && m.playing) m.playMusic(false)
    }

    fun playPause() { touched(); if (now.from == From.NONE) media("play", null, null) else media(if (now.playing) "pause" else "play", null, null) }

    override fun media(action: String, value: Int?, query: String?): Boolean? {
        val n = now
        return when (action) {
            "play" -> when (n.from) {
                From.TUBE -> { tube.resume(); true }
                From.APP -> { MediaHub.play(); true }
                From.LOCAL -> { m.playMusic(true); true }
                From.NONE -> if (m.hasLocalMusic) { m.selectSong(m.songIndex); true } else Integrations.defaultMusicApp(app)?.let { music(it, null, "song") != null } ?: false
            }
            "pause" -> when (n.from) { From.TUBE -> { tube.pause(); true }; From.APP -> { MediaHub.pause(); true }; From.LOCAL -> { m.playMusic(false); true }; From.NONE -> false }
            "next" -> when (n.from) { From.TUBE -> tube.next(); From.APP -> { MediaHub.next(); true }; From.LOCAL -> { m.skip(1); true }; From.NONE -> false }
            "previous" -> when (n.from) { From.TUBE -> { tube.previous(); true }; From.APP -> { MediaHub.previous(); true }; From.LOCAL -> { m.skip(-1); true }; From.NONE -> false }
            "search" -> play(query, null, "song").on != null
            "seek" -> seek((value ?: 0).toFloat())
            "seek_by" -> seek(n.pos + (value ?: 0))
            "shuffle", "repeat", "like" -> when (n.from) { From.APP -> MediaHub.custom(action, (value ?: 1) == 1); From.LOCAL -> m.playMode(action, (value ?: 1) == 1).also { if (action == "like") music.keepLikes() }; else -> false }
            else -> null       // volume and mute: the ordinary way
        }
    }
    fun seek(to: Float): Boolean {
        when (now.from) { From.TUBE -> tube.seek(to); From.APP -> MediaHub.seek((to.coerceAtLeast(0f) * 1000).toLong()); From.LOCAL -> m.seekTo(to.coerceAtLeast(0f)); From.NONE -> return false }
        return true
    }

    override fun play(query: String?, provider: String?, kind: String): Shell.Played {
        val q = query?.trim()?.takeIf { it.isNotEmpty() }
        if (provider == "youtube") return Shell.Played(if (youtube(q)) "YouTube" else null)
        if (provider != null && provider != "radio") return Shell.Played(music(provider, q, kind))
        if (q == null) return Shell.Played(if (media("play", null, null) == true) "" else null)
        val want = if (provider == "radio") "$q radio" else q
        val w = want.lowercase()
        val i = if (m.hasLocalMusic) m.library.indexOfFirst { w in it.title.lowercase() || w in it.artist.lowercase() || it.title.lowercase() in w } else -1
        if (i >= 0) { if (tube.onScreen) tube.close(); m.selectSong(i); return Shell.Played("") }
        music.group(w)?.let { g -> if (tube.onScreen) tube.close(); m.playAmong(g.first(), g); return Shell.Played("") }
        MediaHub.ext?.let { if (tube.playing) tube.pause(); MediaHub.playSearch(want); return Shell.Played(it.app) }
        Integrations.defaultMusicApp(app)?.let { p -> music(p, want, kind)?.let { return Shell.Played(it) } }
        return Shell.Played(if (youtube(want)) "YouTube" else null)
    }

    /** YouTube on this screen; its own app only where the unit has no WebView. */
    fun youtube(q: String?): Boolean {
        if (!tube.available) return Integrations.play(app, "youtube", q, "song") != null
        front(Tab.MEDIA)
        if (q != null) tube.search(q, play = true)
        return true
    }

    /** A music app starts the song in its own screen; once it plays, this screen comes back with its title and picture. */
    private var waitingFor: String? = null
    private fun music(provider: String, q: String?, kind: String): String? {
        val pkg = Integrations.MUSIC_APPS[provider]?.second ?: return null
        val label = Integrations.play(app, provider, q, kind) ?: return null
        if (tube.playing) tube.pause()
        frontApp = pkg; panelOpen = false; waitingFor = pkg
        later(12_000) { if (waitingFor == pkg) waitingFor = null }
        return label
    }

    private fun readVolume() {
        val max = audio.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1)
        val v = (audio.getStreamVolume(AudioManager.STREAM_MUSIC) * 100f / max).roundToInt()
        // Several percent share one step of the unit's volume: keep the finer number the driver set.
        if (kotlin.math.abs(v - m.volume) > 100 / max || v == 0 != (m.volume == 0)) { settingVolume = true; m.setVol(v); settingVolume = false }
    }
    private var settingVolume = false
    override fun volumeChanged(percent: Int) {
        if (settingVolume) return
        val max = audio.getStreamMaxVolume(AudioManager.STREAM_MUSIC)
        val step = (percent * max / 100f).roundToInt().coerceIn(if (percent > 0) 1 else 0, max)
        runCatching { audio.setStreamVolume(AudioManager.STREAM_MUSIC, step, 0) }
    }

    // ------------------------------------------------------------------ maps and apps

    override fun navigate(kind: String, query: String?): Boolean = when (kind) {
        "stop" -> maps.stop()
        "traffic" -> maps.traffic()
        "avoid_tolls" -> maps.avoidTolls()
        "home" -> maps.home.isNotBlank() && maps.go(maps.home)
        "work" -> maps.office.isNotBlank() && maps.go(maps.office)
        "fuel" -> maps.nearby("petrol pump")
        "charge" -> maps.nearby(CHARGERS)
        "food" -> maps.nearby("restaurants")
        "parking" -> maps.nearby("parking")
        "nearby" -> !query.isNullOrBlank() && maps.nearby(query)
        "route" -> !query.isNullOrBlank() && maps.route(query)
        else -> !query.isNullOrBlank() && maps.go(query)
    }
    override fun eta(): String? = maps.eta()
    override val guiding: Boolean get() = maps.guiding

    override fun openApp(name: String): Boolean {
        when (name.lowercase()) {
            "youtube" -> return youtube(null)
            "maps" -> return maps.open()
            "home" -> { front(Tab.CAR); return true }
            "music" -> { front(Tab.MEDIA); if (m.hasLocalMusic && !tube.onScreen) music.open = true; return true }
            "phone" -> { front(Tab.PHONE); Calls.loadRecent(); return true }
            "messages" -> { front(Tab.MESSAGES); return true }
            "notes" -> { front(Tab.NOTES); return true }
            "manual" -> { front(Tab.MANUAL); return true }
            "settings" -> { front(Tab.SETTINGS); return true }
            "browser", "web browser", "internet", "chrome" -> if (web.available) { front(Tab.WEB); return true }
            "radio", "fm", "fm radio" -> { front(Tab.MEDIA); radioOpen = true; radio.start(); return radio.state != Radio.State.NO_APP }
        }
        if (m.appList.isEmpty()) m.refreshApps()
        val n = name.lowercase().replace(" ", "")
        val list = m.appList.filter { it.installed && it.pkg != null }
        fun key(e: AppEntry) = e.label.lowercase().replace(" ", "")
        val e = list.firstOrNull { it.id == n || key(it) == n } ?: list.firstOrNull { key(it).contains(n) } ?: list.firstOrNull { key(it).length > 2 && n.contains(key(it)) } ?: return false
        return launchApp(e)
    }

    /** This app's screen is in front again: what may have changed outside is read again. */
    fun resumed() { if (setup.missing().none { it.must }) later(1500) { greet() }; frontApp = null; Calls.loadRecent(); if (option("heyGem", true) && micAllowed()) m.voice.switchHandsFree(true) }

    fun micAllowed() = ContextCompat.checkSelfPermission(app, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED

    companion object {
        /** What valet mode keeps to itself. */
        val PRIVATE = setOf(Tab.PHONE, Tab.MESSAGES, Tab.NOTES, Tab.WEB, Tab.SETTINGS)
        const val CHARGERS = "EV charging station"
        private val YES = Regex("\\b(yes|yeah|yep|ok|okay|sure|answer|accept|pick up|pick it up|receive|haan|haa|ha|han|uthao|utha lo|utha|le lo|theek hai)\\b|(^|\\s)(हाँ|हां|हा|उठाओ|उठा लो|उठाइए|उठा|ठीक है|जी)(?=\\s|$)")
        private val NO = Regex("\\b(no|nope|don'?t|do not|decline|reject|cut|ignore|not now|later|nahi|nahin|mat|kaat|kaato|kaat do|baad mein)\\b|(^|\\s)(नहीं|नही|मत|काट|काटो|काट दो|बाद में|रहने दो)(?=\\s|$)")

        private val CLOSE_VIDEO = Regex("\\b(?:close|stop|exit|quit|turn off|switch off|hide)\\b.*\\b(?:you ?tube|video)\\b|\\b(?:you ?tube|video)\\b.*\\b(?:band|close|hata|hatao)\\b|(?:यूट्यूब|वीडियो).*(?:बंद|हटा)")
        private val PICK = Regex("\\b(?:play|open|start|chala|chalao|lagao|wala|wali|one|video)\\b|चलाओ|लगाओ|वाला|वाली|वीडियो")
        private val ORDINALS = listOf("first|1st|pehla|pahla|pehle|पहला|पहले|पहली", "second|2nd|doosra|dusra|doosre|दूसरा|दूसरी|दूसरे", "third|3rd|teesra|tisra|तीसरा|तीसरी|तीसरे", "fourth|4th|chautha|चौथा|चौथी", "fifth|5th|paanchva|panchva|पाँचवाँ|पांचवां").map { Regex("(?:^|\\s)(?:$it)(?=\\s|$)") }

        @Volatile private var one: Ivi? = null
        val current: Ivi? get() = one
        fun get(c: Context): Ivi = one ?: Ivi(c.applicationContext as Application, live = !android.os.Build.FINGERPRINT.contains("robolectric")).also { one = it }
        /** Tests start fresh. */
        internal fun forget() { one = null }

        /** What a voice command changed on the car, as the screen that shows it. */
        fun kindOf(number: String): Garage.Kind? = if (!number.startsWith("GMS")) null else if (number.startsWith("GMSBEV") || number.startsWith("GMSFCEV")) Garage.Kind.ELECTRIC else Garage.Kind.PETROL
        fun moved(a: CarState, b: CarState, open: Shot, now: Shot): Pair<Tab, Shot>? {
            if (a.body.openDoors != b.body.openDoors) return Tab.CAR to Shot.TOP
            if (a.body.trunkOpen != b.body.trunkOpen) return Tab.CAR to Shot.REAR
            if (a.body.bonnetOpen != b.body.bonnetOpen || a.body.frunkOpen != b.body.frunkOpen) return Tab.CAR to Shot.BONNET
            if (a.body.fuelFlapOpen != b.body.fuelFlapOpen || a.body.chargePortOpen != b.body.chargePortOpen || a.energy.plugged != b.energy.plugged) return Tab.CAR to Shot.FUEL
            if (a.energy.charging != b.energy.charging && b.energy.plugged) return Tab.CAR to if (b.energy.charging) Shot.PACK else Shot.FUEL
            if (a.energy.run { listOf(chargeLimit, startAt, readyAt, amps, regen, warming, powerOut, cableLocked) } != b.energy.run { listOf(chargeLimit, startAt, readyAt, amps, regen, warming, powerOut, cableLocked) }) return Tab.CAR to if (b.body.chargePortOpen && !b.energy.charging) Shot.FUEL else Shot.PACK
            if (a.windows != b.windows) {
                val w = WindowPos.entries.filter { a.windows.of(it) != b.windows.of(it) }
                val right = w.any { it == WindowPos.FRONT_LEFT || it == WindowPos.REAR_RIGHT }
                val left = w.any { it == WindowPos.FRONT_RIGHT || it == WindowPos.REAR_LEFT }
                return Tab.CAR to if (left && (!right || now == Shot.WL)) Shot.WL else Shot.WR
            }
            if (a.body.sunroofOpen != b.body.sunroofOpen) return Tab.CAR to Shot.TOP
            if (a.wipers != b.wipers) return Tab.CAR to Shot.WIPE
            if (a.lights != b.lights) return Tab.LIGHTS to Shot.FRONT
            if (a.mood != b.mood) return Tab.LIGHTS to Shot.CABIN
            val ca = a.comfort; val cb = b.comfort
            if (a.seats != b.seats) return Tab.SEATS to if (a.seats.copy(passengerPosition = 0f, passengerRecline = 0f, passengerHeight = 0f) != b.seats.copy(passengerPosition = 0f, passengerRecline = 0f, passengerHeight = 0f)) Shot.SIDE else Shot.SIDEP
            if (ca.heatPassenger != cb.heatPassenger || ca.ventPassenger != cb.ventPassenger) return Tab.SEATS to Shot.SEATP
            if (ca.heatDriver != cb.heatDriver || ca.ventDriver != cb.ventDriver) return Tab.SEATS to Shot.SEAT
            if (ca.heatRear != cb.heatRear) return Tab.SEATS to Shot.BELTS
            if (ca.steeringHeat != cb.steeringHeat) return Tab.CLIMATE to Shot.CABIN
            if (a.climate != b.climate || ca.auto != cb.auto || ca.maxAc != cb.maxAc || ca.airFace != cb.airFace || ca.airFeet != cb.airFeet || ca.airWindshield != cb.airWindshield || ca.tempSync != cb.tempSync) return Tab.CLIMATE to if (!a.climate.rearDefrost && b.climate.rearDefrost && !b.climate.frontDefrost && b.weather.fogRear > .05f) Shot.REAR else Shot.CABIN
            if (a.body.locked != b.body.locked || a.childLock != b.childLock) return Tab.CAR to open
            return null
        }
    }
}
