# Car UI prototype on an Android head unit (evaluation)

Runs the web prototype [RyanZeeee/Tesla-UI-prototype](https://github.com/RyanZeeee/Tesla-UI-prototype) full-screen and offline on an Android IVI or tablet, inside a WebView. Its React/Three.js UI runs unchanged except for a small kiosk patch, which removes the bezel frame, the GitHub button and the page margins.

## Licence: evaluation only

- The prototype's code has **no open-source licence**. Its README says none was chosen, so all rights stay with the author.
- It includes a Tesla Model 3 model (CC BY 4.0, conflicting author credits) and album art with no recorded licence.
- So **nothing from that repository is committed here.** `build_web_ui.sh` fetches a pinned commit at build time.
- The APK is for private evaluation. Don't publish it (this repository is public) or show it to clients without the author's permission.

## Build

```
ivi-web-shell/build_web_ui.sh                        # needs git, Node.js 22, npm
./gradlew -p ivi-web-shell assembleRelease           # needs local.properties with sdk.dir
# -> ivi-web-shell/app/build/outputs/apk/release/app-release.apk (about 18 MB, any CPU)
```

## Older head units (compatibility build)

The original prototype targets Chrome 111+: its JavaScript uses ES2022 and its styles use CSS cascade layers. On a head unit with an older **Android System WebView** it showed only a black screen. The build therefore:
- lowers the JavaScript to ES2017
- lowers the CSS for Chrome 70-era engines
- unwraps the `@layer` blocks (`compat/unwrap_layers.py`)
- loads small polyfills first (`compat/polyfills.js`)

Expect it to work on WebView 85+ and mostly work from about 80. Below 84, flexbox gaps collapse.

If the UI still doesn't start within 8 seconds, the app shows the WebView version, the Android version and model, whether WebGL 2 works, and the script errors. The quickest fix is usually Play Store → update **Android System WebView**.

## On the head unit

- Landscape, full-screen, screen kept on, works offline.
- The design is a 16:10 screen (1920×1200). On a 1920×720 head unit it fills the height, with black bars on the left and right; filling the width needs a layout made for that shape.
- Car controls, navigation and music are simulations (see the original README).
- Seat positions and settings are kept between launches.
- If the WebView's renderer crashes, the app reloads instead of closing.
