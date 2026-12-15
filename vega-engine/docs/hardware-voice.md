# Hardware and audio for voice (idea 8)

## Measured: what noise does (200 real recordings, IndicConformer → NLU + sound match, `voice/eval_noise.py`)

| Noise added | Loudness compared with the voice | Commands right (top 1) |
|---|---|---|
| none | clean | 82.0% |
| road rumble (low frequency) | 10 dB quieter | 76.0% |
| road rumble | 5 dB quieter | 74.0% |
| road rumble | as loud as the voice | 74.5% |
| fan / AC blower (broadband hiss) | 10 dB quieter | 67.5% |
| fan / AC blower | 5 dB quieter | 63.5% |

(The sound pool here still contains the exact prompts, so look at the drops, not the absolute numbers. The noise is synthetic: real cabin noise must be recorded in the car.)

Road rumble costs 6–8 points; the AC blower costs 15–18. The blower is the bigger enemy because its noise covers the same frequencies as speech.

## What to do, cheapest first

1. **Push-to-talk button on the steering wheel.** Removes wake-word errors, tells us exactly when the command starts and ends, and makes the recogniser's job one short clip. Most production cars still offer it. Zero model cost.
2. **Turn the blower down while listening.** When push-to-talk is pressed, drop the fan one or two steps for the ~3 seconds of listening, and duck the music. Measured above: that is worth more than any model change. (Cars from several makers do exactly this.)
3. **Microphone placement.** Headliner or overhead console, pointed at the driver, 20–40 cm from the mouth. Not in the head unit itself (behind the screen it hears the speakers and the dashboard vents). A directional (cardioid) electret or MEMS mic is a few hundred rupees.
4. **Two microphones + beamforming** (later): driver and passenger mics let the system know who spoke and cancel the other side. Needs the mic array and DSP support from the head-unit vendor.
5. **Echo cancellation.** If music or a call is playing, the head unit must subtract its own speaker output from the mic (AEC). Android's `AcousticEchoCanceler` works only if the vendor's audio HAL supports it — test on the GT6.
6. **Noise suppression in software.** RNNoise (BSD licence, tiny, CPU-light) before the recogniser. Must be measured: noise suppression sometimes *lowers* recogniser accuracy because the model was trained on noisy, unprocessed speech. Test it with real cabin recordings before switching it on.
7. **Record in the car.** The recorder page already has a "condition" field (quiet / music / AC on / driving). The next recording round should be done in a parked car with the AC on and then while driving, so we measure the real numbers instead of the synthetic ones above.
