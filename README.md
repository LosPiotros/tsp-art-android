# TSP Unbroken

Turn a photo into one unbroken line for your pen plotter. An Android app.

<p>
  <img src="docs/main-screen-emulator.png" width="240" alt="Main screen">
  <img src="docs/sim-screen-emulator.png" width="240" alt="Watch it plot">
</p>

- Crop the photo, remove its background, adjust the tone
- Watch the drawing replay with the plotter's real timing
- Export one G-code file, or load it into CNCjs (it never starts the plotter for you)
- G-code that leaves the plotter's safe area is never saved
- Works offline, no account, no ads. English and Polish.

## Build

The engine is the desktop [TSP art tool](https://github.com/LosPiotros/tsp-art-tool). Clone it
to `../polargraph/TSP art tool` (or set `engineDir` in `gradle.properties`), then:

```
./gradlew assembleDebug
```

## Licence

[MIT](LICENSE). Third-party parts: [THIRD_PARTY_NOTICES.md](THIRD_PARTY_NOTICES.md).
