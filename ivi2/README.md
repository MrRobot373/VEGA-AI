# Gem IVI (second look)

A second app, installed next to the primary one (`com.gemai.ivi2` beside `com.gemai.demoui`). It shares the primary
app's voice, car and device code; the screens are its own. The primary app and its look are not touched by it.

## What is real here

| | How |
|---|---|
| Calls | The app is chosen as Android's phone app. Android then hands it every call (`core/Calls.kt`), so ringing, dialling and talking all show in this look: on its own screen, or as the panel over the app in front. WhatsApp calls come through the same way or through their notification. |
| YouTube | YouTube's own search page and its official embedded player (`core/Tube.kt`). The panel beside it is ours. No account or key. |
| Google Maps | The real Maps app under our rail and panel. The panel reads the next turn and arrival time from Maps' guidance notification (`core/Maps.kt`). |
| Other apps | Any installed app opens under the rail (`core/Frame.kt`, windows drawn over other apps). |
| The car | Every control is also a CAN message, sent through a USB-CAN adapter in the unit's USB port (`CarLink.kt`, shared with the primary app), and the car's reports come back onto the screen. The other end is the 3D car in `laptopcar`. Settings, CAN bus lists the messages. |
| Music | Whatever plays on the unit, through its media session; music apps start by voice and this screen comes back. |

Nothing is invented: without a phone line, contacts or a maps app the screen says so.

## What Android asks for, once

Phone, contacts, microphone, location; phone app; show over other apps; notification access; no battery limit. The
Settings panel ("Allow everything") goes through them one after another.

## Limits

- A phone paired by Bluetooth rings here only when the unit hands its calls to Android. Units that keep their
  Bluetooth phone in an app of their own do not.
- Other apps stay whole-screen apps with our rail on top. Putting them *inside* a frame needs the unit maker's signature.
- YouTube pauses when the car moves and has no signed-in account.

## Pictures

`assets/look` holds the car (GMS SE PET) rendered once per view, with each moving part as a strip of steps. `ui/CarView.kt`
blends them, so a window or door moves like a video at the cost of a photo.

Build: `./gradlew :ivi2:assembleDebug`. Tests: `./gradlew :ivi2:testDebugUnitTest`.
