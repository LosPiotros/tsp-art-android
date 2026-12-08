# TSP Unbroken

An Android app that turns a photo into a single unbroken line that a pen plotter can draw.

![Main screen](docs/main-screen-emulator.png)

- Pick a photo, crop it, remove the background and adjust the tone.
- The app places dots by the photo's darkness and joins them with one short tour.
- It shows how the plotter will draw it, and estimates the plot time.
- It exports one G-code file, or sends it straight to CNCjs. Sending only loads the file; you press Start yourself.
- G-code outside the plotter's safe area is never saved.
- English and Polish.

## Building

The drawing engine is the desktop [TSP art tool](https://github.com/LosPiotros/tsp-art-tool).
Clone it next to this repository, so the folders look like this:

```
polargraph/TSP art tool/   <- the engine
tsp-art-android/           <- this app
```

Or set `engineDir` in `gradle.properties` to where the engine is.
The build copies the engine's Python modules into the app.

Then build with Android Studio, or:

```
./gradlew assembleDebug
```

The Python tests for the app's engine bridge are in `tests/`.

## Licence

MIT, see [LICENSE](LICENSE). Third-party parts are listed in [THIRD_PARTY_NOTICES.md](THIRD_PARTY_NOTICES.md).
