# TSP Unbroken

[![build](https://github.com/LosPiotros/tsp-art-android/actions/workflows/build.yml/badge.svg)](https://github.com/LosPiotros/tsp-art-android/actions/workflows/build.yml)

An Android app that turns a photo into **one unbroken line** that a pen plotter can draw.

| Pick a style | Watch it draw | Compare | Ready to plot |
|:---:|:---:|:---:|:---:|
| <img src="docs/screenshots/style.png" width="190" alt="Style step with a recommended style for the photo"> | <img src="docs/screenshots/live-dots.png" width="190" alt="Dots appearing while the drawing is made"> | <img src="docs/screenshots/compare.png" width="190" alt="Slider comparing photo and drawing"> | <img src="docs/screenshots/result.png" width="190" alt="Finished drawing with plot time and line length"> |

## How it works

1. **Photo**: pick a photo, then crop, rotate, brighten or remove the background.
2. **Style**: choose how the line looks. The app suggests a style for your photo and previews every style on it.
3. **Paper**: set the paper size, margin and where the paper hangs on the board.
4. **Draw**: press *Generate drawing* and watch the dots appear. Compare it with the photo, replay the plot, and share it.

Dots are placed where the photo is dark, then joined by the shortest route that visits each dot once
(the travelling salesman problem, TSP). The result is a single line with no pen lifts.

<img src="docs/screenshots/styles.png" width="600" alt="One photo in eight line styles">

## Features

**Drawing**
- 21 line styles in five groups: dots and lines, halftone, one curve, sketch, and art that needs no photo
- Colour layers (one line per pen), borders, and a signature in a single-stroke Hershey font, joined into the same line
- Live dots while drawing, a before/after slider, and a plot replay with real timing

**Plotting**
- Machine profiles for a hanging polargraph or a flatbed XY plotter (A4 / A3 bed)
- Exports one G-code file (one per pen for colour), or SVG for other plotter software
- Sends the file to CNCjs on the plotter's computer; you still press Start
- *Watch it plot* follows the real plot's progress (read-only, never starts a plot)
- Never writes G-code outside the plotter's safe area

**Everything else**
- History of your last 15 drawings
- A share picture with the drawing, the photo and the stats
- English, 中文, हिन्दी, Español, Français, العربية, Português, Polski
- Works offline: no account, no ads, no tracking

<img src="docs/screenshots/share-card.png" width="300" alt="Share picture with the drawing, original photo, style and plot stats">

## Build

The drawing engine is the desktop [TSP art tool](https://github.com/LosPiotros/tsp-art-tool) (Python), run on the phone
through [Chaquopy](https://chaquo.com/chaquopy/). Clone it next to this repository as `../polargraph/TSP art tool`
(or set `engineDir` in `gradle.properties`), then:

```sh
./gradlew assembleDebug
```

A test APK is on the [releases page](https://github.com/LosPiotros/tsp-art-android/releases).

## Licence

[MIT](LICENSE). Third-party parts: [THIRD_PARTY_NOTICES.md](docs/THIRD_PARTY_NOTICES.md). Sample photo: NASA, public domain.
