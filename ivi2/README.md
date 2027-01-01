# Gem IVI (second look)

A second app, installed next to the primary one (`com.gemai.ivi2` beside `com.gemai.demoui`). It shares the primary
app's voice, car and device code; the screens are its own. The primary app and its look are not touched by it.

## What is real here

| | How |
|---|---|
| Calls, SIM in the unit | The app is chosen as Android's phone app. Android then hands it every call (`core/Calls.kt`), so ringing, dialling and talking all show in this look: on its own screen, or as the panel over the app in front. WhatsApp calls come through the same way or through their notification. |
| Calls, paired phone | Units with a second Bluetooth chip keep these calls in a phone app of their own; Android never hears of them. This app follows that app's call screen through Android's accessibility access, lays its own screen over it and presses its buttons (`core/UnitPhone.kt`, `core/PhoneScreen.kt`). Calling out types the number into it. |
| YouTube | YouTube's own search page and its official embedded player (`core/Tube.kt`). The panel beside it is ours. No account or key. |
| Google Maps | The real Maps app under our rail and panel. The panel reads the next turn and arrival time from Maps' guidance notification (`core/Maps.kt`). |
| Other apps | Any installed app opens under the rail (`core/Frame.kt`, windows drawn over other apps). |
| The car | Every control is also a CAN message, sent through a USB-CAN adapter in the unit's USB port (`CarLink.kt`, shared with the primary app), and the car's reports come back onto the screen. The other end is the 3D car in `laptopcar`. Settings, CAN bus lists the messages. |
| Music | **My music** needs no internet: the songs on the unit and its USB stick, and eleven that come with the app (`assets/music`, licences in Settings, Credits). Albums, artists, liked songs, search, shuffle, repeat; the steering wheel's keys work through its media session (`core/Music.kt`). Other music apps are followed through theirs. |
| Gem AI | Settings, Gem AI: offline, hybrid or full AI, the API key (typed, pasted or read from a text file; encrypted by the unit), the model, a connection test. |

Nothing is invented: without a phone line, contacts or a maps app the screen says so.

## One app, two cars, every client's own list

Settings, **This car** decides what the app is (`core/Garage.kt`, `ui/Garage.kt`):

- **Petrol or Electric.** Pictures, front boot or engine bay, fuel flap or charge port, the Fuel or Charge page, Gem's
  answers, the warnings, the scenes, the laptop car and the car manual all change over at once. Each car keeps its own
  name, figures and options.
- **Name and figures**: what the car is called, battery size, range, fast charging power, tank, range on a full tank.
- **Options**: about thirty parts, each fitted or not. What isn't fitted has no button, Gem says the car doesn't have it,
  its warning is never spoken and its lines are missing from the manual. "As from the factory" brings everything back.

The two cars' manuals and specification are in `car/`. In a manual, a line that ends in ` {sunroof}` is there only with
that option, ` {!sunroof}` only without it, and `{name}`, `{range}`, `{kwh}` and so on are filled in from the page above.
A new option is one line in `Garage.OPTIONS`, and its id at the lines and buttons that belong to it.

## What Android asks for, once

Phone, contacts, microphone, location; phone app; show over other apps; notification access; no battery limit. The
Settings panel ("Allow everything") goes through them one after another.

## Setting up a unit

1. Install the APK, open Gem IVI, tap **Allow everything** and follow Android's questions. If Android greys out a switch,
   Settings here says what to tap ("Allow restricted settings").
2. Settings, **Check this unit** lists what works and what is missing: SIM, paired phone, contacts, internet, YouTube,
   Google Maps, the CAN adapter. Each line leads to where it is fixed.
3. Contacts: add the driver's Google account in Android's settings, so "call Mummy" finds a number.
4. Settings, **Paired phone** (only without a SIM for calls): pair the phone with the unit as usual, turn on Gem IVI
   under Accessibility, tap **Show Gem how it works** and call that phone once from another one. Gem finds the number
   keys, Answer and End by itself. Where it can't, it asks to touch them once.
5. **Send the report** on the check page shares what the unit is and which of its apps handle calls, without names,
   numbers or messages. It is what is needed to connect to that unit's phone app directly.

## The GT6 (ZXW, Snapdragon 665, Android 13)

Its phone app is `com.szchoiceway.btsuite`; it is recognised by name. Its Bluetooth for calls ("GT6-BT-…") is a separate
chip, so calls of a paired phone go the way described above. Whether a SIM in the unit can call depends on the unit and the
SIM; the check page shows it.

## Limits

- A paired phone's call that goes on behind another app (Google Maps in front) can't be seen ending. Tapping Phone, or
  "hang up", brings it back.
- A phone app that draws its screen as one picture has no names or numbers to read: such a call shows as "Phone call".
- A call only counts as over when the phone app shows its ordinary page or closes its call window. If it can't be read, or
  a press has no effect, the unit's own call screen is shown instead of ours: nobody is told a call is over while the other
  side may still be listening.
- The accessibility access reads only the chosen phone app and, for a few seconds after a voice message, WhatsApp and
  Telegram.
- Other apps stay whole-screen apps with our rail on top. Putting them *inside* a frame needs the unit maker's signature.
- If a unit plays YouTube's sound without its picture, the panel says so and offers the video in YouTube's own app.
- YouTube pauses when the car moves and has no signed-in account.

## Pictures

`assets/look` holds the car (GMS SE PET, and GMS SE EV where it differs) rendered once per view, with each moving part as a strip of steps. `ui/CarView.kt`
blends them, so a window or door moves like a video at the cost of a photo. The wipers (`ui/Wipers.kt`) and the seats are
single pictures that turn and slide. `pictures/` holds the scripts that render them.

Build: `./gradlew :ivi2:assembleDebug`. Tests: `./gradlew :ivi2:testDebugUnitTest`.
