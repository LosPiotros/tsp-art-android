# TSP Unbroken

An Android app that turns a photo into one unbroken line for a pen plotter.

<img src="docs/main-screen-emulator.png" width="240" alt="Main screen">

- Crop the photo, remove the background, adjust the tone
- Preview the plot at real speed
- Export one G-code file, or load it into CNCjs (you press Start)
- G-code outside the plotter's safe area is never written
- Offline, no account, no ads. English and Polish.

## Build

Clone the engine, [tsp-art-tool](https://github.com/LosPiotros/tsp-art-tool), to `../polargraph/TSP art tool`, then:

```
./gradlew assembleDebug
```

## Licence

[MIT](LICENSE)
