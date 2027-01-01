# The parts under the bonnet and behind the flap

Engine bay, front boot, filler neck, charge port with plug, closed nose, covers for the exhaust openings and the battery:
all built by script in Blender's Cycles, for the petrol and the electric GMS SE. `pip install bpy pillow numpy`.

The scripts look for everything in `/gem-work`. Once:

1. Copy this folder to a work folder and link it: `ln -s <work folder> /gem-work`. In it, `pushed` links to this repository
   and `shots` is an empty folder.
2. `rig_hi.glb` in the work folder is the car taken apart (step 1 of `../README.md`).

Then, from the work folder (the last numbers are samples and processor threads):

| Command | Picture |
|---|---|
| `python eng/bay.py frames 160 x 2 36 --steps 0,1,2,3,4,5,6,7,8,9,10` | the bonnet opening over the engine; with `--ev` over the front boot |
| `python eng/port.py pet frames 200 40 2 --steps 0,1,2,3,4,5,6,7,8,9,10` | the fuel flap |
| `python eng/port.py ev frames 200 40 2 --steps 0,1,2,3,4,5,6,7,8,9,10,p1,p2,p3,p4,p5,p6,p7,p8,light` | the charge port, the plug going in, the ring's light |
| `python eng/port_closed.py ev frames 150 60 2 --steps 0` (and `pet`) | the closed flap alone; `finish.py` sets it into the first frame |
| `python eng/cells.py car 150 64 2`, `case 150 48 2`, `fill 150 10 2 1,2,3,4,5,6,7,8,9,10` | the dark car, the battery and its ten steps of charge |
| `python eng/patch.py hero ev 300 48 2 --crop 600,300,810,400 --out d_hero_ev.png` | what the electric car changes in an older picture |
| `python pack3.py frunk port plug flap pack patch` | writes them to `assets/look` |
| `python eng/export_ev.py ev` (and `pet`) | the light models for the laptop page, `laptopcar/models` |
