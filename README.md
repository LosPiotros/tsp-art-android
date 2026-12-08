# TSP Unbroken

[![build](https://github.com/LosPiotros/tsp-art-android/actions/workflows/build.yml/badge.svg)](https://github.com/LosPiotros/tsp-art-android/actions/workflows/build.yml)

An Android app that turns a photo into **one unbroken line** that a pen plotter can draw.

<p>
  <img src="docs/screenshots/style.png" width="200" alt="Pick a style, with a recommendation for your photo">
  <img src="docs/screenshots/live-dots.png" width="200" alt="Dots appear while the drawing is made">
  <img src="docs/screenshots/compare.png" width="200" alt="Drag to compare photo and drawing">
  <img src="docs/screenshots/result.png" width="200" alt="Ready to plot">
</p>

## How it works

1. **Photo**: pick a photo. Crop it, turn it, brighten it or cut out the background.
2. **Style**: choose how the line looks. The app recommends a style for your photo and previews every style on it.
3. **Paper**: paper size, margin and where the paper hangs on the board.
4. **Draw**: press *Generate drawing* and watch the dots appear. Then compare the drawing with the photo, watch it plot, and share it.

Behind the scenes, dots are placed where the photo is dark, then joined by the shortest route that
visits every dot once (the travelling salesman problem, TSP). The result is one line with no pen lifts.

## Features

- 21 line styles in five groups: dots and lines, halftone, one curve, sketch (now with silhouette fill and strong outline), and art that needs no photo
- Live dots while the drawing is made, a before/after slider, and a replay of the plot with real timing
- Exports **one G-code file** (one per pen with colour pens), an SVG for other plotter software, or loads it into CNCjs on the plotter's computer (you still press Start)
- Follow the plotter: Watch it plot shows how far the real plot is (read-only, never starts a plot)
- Machine profiles: hanging polargraph or flatbed XY plotter (A4 / A3 bed)
- Signature: your name or initials in a single-stroke Hershey font, joined into the same line
- Borders and colour layers (one line per pen)
- Never writes G-code outside the plotter's safe area
- History of your last 15 drawings, and a share picture with the drawing, photo and stats
- English, 中文, हिन्दी, Español, Français, العربية, Português, Polski
- Works offline: no account, no ads, no tracking

<img src="docs/screenshots/styles.png" width="600" alt="One photo in eight line styles">

## Build

The drawing engine is the desktop [TSP art tool](https://github.com/LosPiotros/tsp-art-tool) (Python). It runs on the phone through [Chaquopy](https://chaquo.com/chaquopy/).
Clone it next to this repository as `../polargraph/TSP art tool` (or set `engineDir` in `gradle.properties`), then:

```
./gradlew assembleDebug
```

A test APK is on the [releases page](https://github.com/LosPiotros/tsp-art-android/releases).

## Licence

[MIT](LICENSE). Third-party parts: [THIRD_PARTY_NOTICES.md](THIRD_PARTY_NOTICES.md). Sample photo: NASA, public domain.
