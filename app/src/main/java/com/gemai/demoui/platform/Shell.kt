package com.gemai.demoui.platform

import com.gemai.gemvoice.Reply

/**
 * What another front end does its own way: placing calls, playing videos, opening maps, choosing the screen to show.
 * The primary look sets none ([com.gemai.demoui.model.Cockpit.shell] stays null) and every default here means
 * "not handled": the code then does exactly what it always did.
 */
interface Shell {
    /** The driver sits on the right, so "front left" is the passenger. */
    val rightHandDrive: Boolean get() = false
    /** False: never invent people, songs, places or calls when the real ones are missing. */
    val samples: Boolean get() = true

    /** The result of [play]: [on] is the app's name, "" for the screen's own player, null when it could not be played. */
    class Played(val on: String?)
    fun play(query: String?, provider: String?, kind: String): Played? = null
    /** play, pause, next, previous, search, seek, … (see BrainEnv.media); null when not handled here. */
    fun media(action: String, value: Int?, query: String?): Boolean? = null
    /** What is playing, asked only when [samples] is false. */
    fun nowPlaying(): String? = null
    /** A phone call is on. */
    val inCall: Boolean get() = false
    /** This is an answer to something the look itself has just asked or offered. */
    fun answers(text: String): Boolean = false
    /** "Hey Gem" is always heard on this screen itself, also while online. */
    val offlineWake: Boolean get() = false
    fun volumeChanged(percent: Int) {}

    /** The car itself did something, by hand or because it drives; [was]: how it stood before. */
    fun carMoved(was: com.gemai.gemcar.CarState) {}
    /** The car on the bus has told its number; the letters in it say what kind of car it is. */
    fun carNumber(number: String) {}
    /** A short line on the screen; false: not shown here. */
    fun line(text: String): Boolean = false

    /** A setting only this look has ("moodLevel"); null: none by that name. */
    fun setting(id: String): Any? = null
    fun changeSetting(id: String, value: Any): Boolean = false

    /** An option this car was not ordered with ([option]: "glovebox", "tpms", …). */
    fun lacks(option: String): Boolean = false
    /** Kilometres to go on the running route, as far as it is known. */
    val routeKm: Int? get() = null

    /** null: not handled here. */
    fun navigate(kind: String, query: String?): Boolean? = null
    fun eta(): String? = null
    /** A route is running, or was just started; null: as [eta] says. */
    val guiding: Boolean? get() = null
    fun openApp(name: String): Boolean? = null

    fun call(name: String, number: String): Boolean? = null
    fun answer(): Boolean? = null
    fun hangUp(): Boolean? = null
    fun recentCalls(): List<Pair<String, Boolean>>? = null

    /** Answers something said before the command engine sees it (yes or no to an incoming call). */
    fun intercept(text: String): Reply? = null
    /** Whether [intercept] has something to do with [text]. */
    fun owns(text: String): Boolean = false
    /** Private things (messages, contacts, appointments) are not to be told or shown now: somebody else has the keys. */
    val hidden: Boolean get() = false
    /** The next words should be heard on this unit itself, so that [heardVoice] gets their sound. */
    val needsVoice: Boolean get() = false
    /** What was said and how it sounded, on the listening thread, before anything is done about it. */
    fun heardVoice(text: String, pcm: FloatArray) {}
    /** Shows the screen that goes with [r]; true when done here. */
    fun show(r: Reply): Boolean = false
    /** Gem has finished speaking: go back to where the driver was, after [ms]. */
    fun settle(ms: Long) {}
}
