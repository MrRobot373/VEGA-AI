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

The laptop shows the car that is selected on the infotainment: the primary app's Vehicles page, or in Gem IVI Settings,
This car (Petrol: GMS SE PET, Electric: GMS SE EV (Gem IVI)). Choosing another one changes the laptop car within a few seconds. Without an adapter, click the car's name on
the page to choose one. Every command is sent and listed for every car; where a car has no such part, nothing moves:

| Car | Parts that don't move |
|---|---|
| GMS SE EV | none of the listed doors, windows, boots, flap or roof |
| GMS SE PET | front boot, charge port (it has a bonnet, a fuel flap and a glovebox that open) |
| GMS SE EV (Gem IVI) | bonnet and fuel flap (it has a front boot and a charge port that open) |
| GMS GT PET, HT PET | front boot, charge port, bonnet, fuel flap |
| GMS SV EV | front boot, charge port, roof (fixed glass) |
| GMS SV HEV | charge port, roof (none) |

Bonnet, fuel flap and glovebox open on the GMS SE PET, the petrol car of Gem IVI; on the other cars they are only listed,
as is rear seat heating.

## The electric car

With Electric chosen in Gem IVI the laptop shows the same car without a grille opening and exhausts, with a front boot and
a charge port. The first tab then has a charger:

| Press on the laptop | What happens |
|---|---|
| Wall box | the port opens, the cable goes in, the battery fills with 4 to 11 kW, as much as the charging current set in Gem IVI gives |
| Fast | the same with up to 170 kW: full power up to 40%, about a third of it at 80% |
| Unplug | the cable comes out and the port closes |
| 12%, 40%, 80%, 100% | the battery stands there at once, for trying warnings and the end of charging |

The ring around the socket is white when the port is open, blue while a cable waits and green while it charges. With a
charging start set in Gem IVI, a wall box waits until that time (the laptop's clock). Charging stops at the limit set in
Gem IVI. The battery fills as fast as a real one; use the percent buttons to jump.

## What Gem should notice

The first tab of the page is the car itself: who sits where and whether they are buckled up, rain, mist on the glass, tyre
pressure, how long the drive has been, the turn signals, and the key (get in, lock and leave, leave a child or a pet).
None of this can be asked for from the infotainment, only the car knows it. Set it and drive off with the speed slider:

| Set on the laptop | Gem IVI |
|---|---|
| Tap a seat until it says "Belt open", then drive | asks for the belt by name, the seat turns red, and thanks once it is on |
| Open the boot or a door, then drive | "The boot is still open. Shall I close it?" |
| Rain, with a window open | "Shall I close it?"; automatic wipers follow the rain |
| Mist up | "Shall I clear it?"; a yes turns the defroster on until the glass is clear |
| A tyre at 1.8 bar | says which one, and looks for a tyre shop |
| Two hours later, while driving | suggests a tea break |
| Faster than the speed chosen in Gem IVI (100 at first) | a calm word |
| Lock and leave | goodbye, mirrors fold, everything goes dark; Get in wakes it all up again |
| Leave a child, leave a pet | warns, keeps the air on, and unlocks for a child |

Glass mists up by itself in the rain with the A/C off, and clears with the defroster, as in a real car.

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

The engine under the bonnet of the GMS SE PET (`models/engine.glb`) is our own model, as are the bonnet's inner side and the
sign on the grille; the page and the pictures in Gem IVI show the same one.

## Credits

Car models from Sketchfab, changed: makers' marks and pictures on the displays removed. GMS SE PET, GT PET and HT PET by
geyges and GMS SV EV by koelkastasbers, free standard licence. GMS SE EV by aarajesh, CC BY 4.0. GMS SV HEV by ddiaz-design,
CC BY-NC-SA 4.0: **not for commercial use**, so replace it before the page is sold or shipped with a product. three.js, meshoptimizer: MIT. Geist typeface: SIL OFL.

## As a page of a car simulator

Opened as `laptop-car.html?sim` from a simulator's own web server, the page shows that simulator's car instead of being one: it
reads the values (names as in `can-table.json`) from `/api/gem/stream` and sends what is clicked to `/api/gem/set`.
