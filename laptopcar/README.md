# The laptop car

The GMS cars in 3D on a laptop, moved by the infotainment over a real CAN bus. "Open the left windows" on the
infotainment opens the left windows on the laptop; a door opened on the laptop opens on the infotainment.

![Wiring](wiring.svg)

## What you need

- Two USB-CAN adapters of the CANable kind (CANable 1 or 2, MKS CANable 2.0 and its copies). It doesn't matter whether
  they come with the candleLight or the slcan firmware, and the two may differ.
- Three short wires between them, a USB cable to the infotainment's USB port and one to the laptop.
- On the laptop: Chrome or Edge. Nothing is installed.

## Setting it up

1. Join the adapters: L to L, H to H, G to G. Put the small cap on the two **120R** pins of both boards. Leave **BOOT**
   empty (with a cap there the board waits for new firmware and is no adapter).
2. Plug one adapter into the infotainment. Android asks whether Gem may use it: allow it, and tick "always". With both
   Gem apps installed it asks which one to open.
3. Open `laptop-car.html` on the laptop, plug in the other adapter, press **Connect adapter** and choose it.
4. Both sides now say they are connected. The car takes over how everything stands on the infotainment.

In both Gem apps, Settings, CAN bus shows the state and the last messages, also without an adapter.

## Two apps, one adapter

The primary app and Gem IVI both talk to the car, one at a time: the app on the screen has the adapter. When you open the
other one it takes over within a second, and the laptop car then stands the way that app has it. The primary app's driver
sits on the left and Gem IVI's on the right; the laptop car changes sides with them.

## Which car

The laptop shows the car that is selected on the infotainment: the primary app's Vehicles page, or always the GMS SE PET
for Gem IVI. Choosing another one changes the laptop car within a few seconds. Without an adapter, click the car's name on
the page to choose one. Every command is sent and listed for every car; where a car has no such part, nothing moves:

| Car | Parts that don't move |
|---|---|
| GMS SE EV | none of the listed doors, windows, boots, flap or roof |
| GMS GT PET, HT PET, SE PET | front boot, charge port |
| GMS SV EV | front boot, charge port, roof (fixed glass) |
| GMS SV HEV | charge port, roof (none) |

Rear seat heating and the glovebox are only listed.

| It says | What to look at |
|---|---|
| "Adapter ready, no car answers yet" / "waiting for the screen" | The other side isn't connected yet, or L and H are swapped |
| "The other Gem app has the adapter" | Tap that line, or open this app again |
| "No adapter plugged in", though it is | The unit's USB port only charges: try another one. Or a cap sits on BOOT |
| The laptop's list of adapters is empty | Choose the other kind. The first shows candleLight boards, the second slcan boards |
| "Another program is using this adapter" | Close other CAN tools |

## On the bus

500 kbit/s, 11-bit identifiers, 8 bytes. The infotainment sends a control's message when it should change; the car
answers with the same layout 0x400 higher, and repeats all of it once a second. Byte 7 counts 0 to 15, byte 8 is the sum of
the other seven. `gem-car.dbc` is the list for CAN tools (also behind "DBC file" on the page).

These numbers are our own samples. When the car maker gives theirs, they change in one place:
`gemcar/src/main/kotlin/com/gemai/gemcar/Can.kt`. Then run `WRITE_CAN_TABLE=yes ./gradlew :gemcar:test`, which writes
`can-table.json` and `gem-car.dbc` anew, and build the page again.

## Building the page

    npm install && npm run build      # writes dist/laptop-car.html, everything in one file
    npm test

## Credits

Car models from Sketchfab, changed: makers' marks and pictures on the displays removed. GMS SE PET, GT PET and HT PET by
geyges and GMS SV EV by koelkastasbers, free standard licence. GMS SE EV by aarajesh, CC BY 4.0. GMS SV HEV by ddiaz-design,
CC BY-NC-SA 4.0: **not for commercial use**, so replace it before the page is sold or shipped with a product. three.js, meshoptimizer: MIT. Geist typeface: SIL OFL.
