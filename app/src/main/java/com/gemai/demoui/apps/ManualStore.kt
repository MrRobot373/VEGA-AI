package com.gemai.demoui.apps

import android.content.Context
import com.gemai.gemvoice.ManualIndex

typealias ManualTopic = com.gemai.gemvoice.ManualTopic

/** Reads a car's manual from assets/vehicles/<id>/manual.txt ("# Title" starts a topic). Search is shared with Gem's voice. */
object ManualStore {
    fun parse(text: String): List<ManualTopic> = ManualIndex.parse(text)

    /** What a front end changes in a manual before it is read, so that it speaks of the car as it is fitted. */
    var adjust: (vehicleId: String, text: String) -> String = { _, t -> t }

    fun load(ctx: Context, vehicleId: String): List<ManualTopic> =
        runCatching { parse(adjust(vehicleId, ctx.assets.open("vehicles/$vehicleId/manual.txt").bufferedReader().readText())) }.getOrDefault(emptyList())

    /** Every word of [query] (or its usual alternative) must appear in the topic; title and heading matches rank first. */
    fun search(all: List<ManualTopic>, query: String): List<ManualTopic> = ManualIndex(all).search(query)
}
