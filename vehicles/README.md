# GMS vehicles

One folder per demo vehicle. Vehicles are known only by their GMS code; real makes and model names are
never used in the app, the manuals or these files.

| Code | Folder | Body | Powertrain |
|---|---|---|---|
| GMS SE EV | `gms-se-ev` | Sedan | Electric (the car the app shows today) |
| GMS GT PET | `gms-gt-pet` | 5-door fastback | Petrol |
| GMS SE PET | `gms-se-pet` | Sedan | Petrol |
| GMS HT PET | `gms-ht-pet` | 5-door hatchback | Petrol |
| GMS SV HEV | `gms-sv-hev` | SUV | Petrol hybrid |
| GMS SV EV | `gms-sv-ev` | SUV | Electric |

Code letters: SE sedan, GT grand tourer, HT hatchback, SV SUV; EV electric, PET petrol, HEV hybrid.

## Each folder

- `model.glb` – the 3D model, with real names removed from every internal label. Used to make the app's
  car pictures (top view, side view, roofless cabin); the app itself does not load it.
- `profile.json` – specifications, energy (battery or tank), tyres, the vehicle's features, and
  `app_controls`: which controls and pages the app shows for this vehicle (for example a petrol car has a
  fuel door and a Fuel page instead of the charge port and charging card). `model.parts` lists the parts
  that move (doors, boot, bonnet or front trunk, charge or fuel flap, sunroof) and how to move them.
- `manual.txt` – the owner's manual in the app's manual format: each `# Title` line starts a topic.

Specifications are demo values for fictional vehicles.

## Still to do before client use

- Remove badges and logos from the models and their textures before rendering client pictures.
- Check each model's licence in `CREDITS.md`; two of them are not cleared for client use.
