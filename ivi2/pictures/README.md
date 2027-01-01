# How the car's pictures are made

The wiper, front and seat pictures are rendered from the 3D car in `vehicles/gms-se-pet` with Blender's Cycles (`pip install bpy pillow numpy`).

1. `rig/prepare.mjs`, run in `laptopcar` (copy it there), and `rig/export.cjs hi` take the car apart into seats, wipers and doors: `rig_hi.glb` in `GEM_WORK`.
2. `python wipe.py 100`, `mask.py`, `geo.py`: the windscreen, both blades, the bonnet in front of them, and the numbers for `ui/Wipers.kt`.
3. `python front.py 100`: the front, and each lamp's light alone.
4. `python side.py Driver 100`, `side.py Passenger 100`: cabin, backrest and cushion of each front seat.
5. `python pack.py` writes them to `assets/look`, with the heated steering wheel and the rear fog lamp drawn from the existing pictures.

What is under the bonnet and behind the flap, and everything the electric car has of its own, is in `parts/`.
