package com.vega.drive.three

import kotlin.math.PI

private val X = floatArrayOf(1f, 0f, 0f)
private val Y = floatArrayOf(0f, 1f, 0f)
private val Z = floatArrayOf(0f, 0f, 1f)

/** The three original models in assets/models (made by tools/models/make_models.mjs) and what can move in them. */
object Models {
    /** Car: +x is forward, +z is the right-hand (driver's, RHD) side, y up. */
    val car = SceneModel(
        file = "car.glb",
        motions = mapOf(
            "frunk" to listOf(Motion("frunk_pivot", Z, 0.62f)),
            "trunk" to listOf(Motion("trunk_pivot", Z, -0.95f)),
            "port" to listOf(Motion("chargeport_pivot", Y, -1.6f)),
        ),
        glows = mapOf("port" to Glow("portLed", 0.17f, 0.83f, 0.42f, 18f)),
        spinNodes = listOf("wheel_fl", "wheel_fr", "wheel_rl", "wheel_rr"),
        emissiveStrength = mapOf("headlamp" to 28f, "taillamp" to 16f, "portLed" to 18f),
        paintMaterial = "paint",
        anchors = listOf("a_frunk", "a_trunk", "a_port"),
    )

    /** One front seat. Forward is -z. */
    val seat = SceneModel(
        file = "seat.glb",
        motions = mapOf(
            "slide" to listOf(Motion("seat_slide", move = floatArrayOf(0f, 0f, -0.16f))),
            "recline" to listOf(Motion("seat_back", X, 0.32f)),
            "height" to listOf(Motion("seat_slide", move = floatArrayOf(0f, 0.06f, 0f))),
            "head" to listOf(Motion("seat_head", move = floatArrayOf(0f, 0.07f, 0f))),
        ),
        glows = mapOf("heat" to Glow("seat_heat", 1f, 0.32f, 0.08f, 5f)),
    )

    /** Open-top cabin for the climate view. Driver sits front-right (seat_fr). */
    val cabin = SceneModel(
        file = "cabin.glb",
        glows = mapOf(
            "heat_fl" to Glow("seat_fl_heat", 1f, 0.32f, 0.08f, 5f),
            "heat_fr" to Glow("seat_fr_heat", 1f, 0.32f, 0.08f, 5f),
        ),
        anchors = listOf("vent_l", "vent_cl", "vent_cr", "vent_r", "face_fl", "face_fr", "feet_fl", "feet_fr", "windshield"),
        emissiveStrength = mapOf("screen" to 6f),
    )
}

/** Camera presets. Yaw 0 looks at the car's nose; yaw grows towards the car's right side. */
object Poses {
    private const val PI_F = PI.toFloat()
    val carHome = CameraPose(yaw = 0.62f, pitch = 0.30f, distance = 7.4f, tx = 0f, ty = 0.15f, tz = 0f, fov = 28f, yawRange = PI_F)
    val carFrunk = CameraPose(yaw = 0.38f, pitch = 0.42f, distance = 8.2f, tx = 0.9f, ty = 0.6f, tz = 0f, fov = 28f, yawRange = PI_F)
    val carTrunk = CameraPose(yaw = PI_F - 0.48f, pitch = 0.40f, distance = 8.6f, tx = -0.9f, ty = 0.65f, tz = 0f, fov = 28f, yawRange = PI_F)
    val carPort = CameraPose(yaw = PI_F - 1.2f, pitch = 0.2f, distance = 6.2f, tx = -1.3f, ty = 0.7f, tz = 0.3f, fov = 28f, yawRange = PI_F)
    val carTop = CameraPose(yaw = 0.0001f, pitch = 1.35f, distance = 11f, tx = 0f, ty = 0.4f, tz = 0f, fov = 30f, maxPitch = 1.45f, yawRange = 0.3f)
    val carDrive = CameraPose(yaw = PI_F, pitch = 0.2f, distance = 9f, tx = 0.6f, ty = 0.25f, tz = 0f, fov = 30f, yawRange = 0.6f)

    /** Cabin from above and behind the rear bench, slightly towards the driver's side. */
    val cabin = CameraPose(yaw = PI_F / 2 + 0.06f, pitch = 0.95f, distance = 4.5f, tx = 0f, ty = 0.3f, tz = -0.05f, fov = 38f, maxPitch = 1.3f, minPitch = 0.4f, yawRange = 0.5f)

    /** Seat in three-quarter side view, facing the left of the screen. */
    val seat = CameraPose(yaw = PI_F - 0.55f, pitch = 0.2f, distance = 2.9f, tx = 0f, ty = 0.48f, tz = 0f, fov = 30f, yawRange = 1.2f)
}
