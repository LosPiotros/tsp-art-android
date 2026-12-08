# Real phone and test plot checklist

Everything here was checked on the emulator only. Tick these off on a real phone and the real
plotter before a release. Write down the phone model, Android version and app version.

## 1. Install and first start

- [ ] Install the APK (or the Play internal test) on the phone; it opens without a crash.
- [ ] The welcome screen shows; the app's language follows the phone's (try one other language).
- [ ] ⋮ > About shows the version, the privacy text and the open-source list (incl. Hershey fonts).

## 2. A drawing, end to end

- [ ] Pick a photo with the photo picker (a portrait, then a landscape).
- [ ] Style step: the three recommended styles have reasons; the previews appear.
- [ ] Generate with the suggested dots: note the time on this phone: ____ s for ____ dots.
- [ ] The live dots move while it works; Stop stops within a few seconds.
- [ ] Turn the screen off during Generate: the notification shows progress; it finishes.
- [ ] Watch it plot: Play, 1000×, pinch zoom, slider.
- [ ] Share G-code: exactly one .gcode file reaches the app you pick (Drive, e-mail).
- [ ] Share SVG: one .svg opens in another app at the paper size.
- [ ] Save the project (.tspart), close the app, open the project again: the drawing comes back.

## 3. New in this version

- [ ] Paper > More options > Signature: type your initials, press Done; they show under the
      drawing, joined into the line (no separate stroke). Try Plain and Bottom left.
- [ ] Drawing > More options > Colour pens: "black, red". Generate shows the inks mixed and the
      note "one G-code file per pen"; Share sends two files; Send to plotter refuses politely.
- [ ] Silhouette + fill after a cut-out (Edit > subject box > Cut out): a clean outline round
      the subject, dots only inside. Strong outline + fill on a face.
- [ ] My plotter > Start from a plotter type > Flatbed plotter, A4 size: the motor values hide,
      the bed shows in the sketch, the paper turns sideways and sits inside it. Then back to
      Hanging plotter: the motor values and the old placement return.

## 4. The plotter link (CNCjs on the Pi)

- [ ] My plotter > Send to plotter: type the CNCjs address and secret (never in a file or chat),
      Save and check: "Connected: <port> · Idle", $28 shown.
- [ ] Send to plotter: the file appears in CNCjs as loaded, NOT started.
- [ ] In CNCjs, start the plot. On the phone open Watch it plot > Follow the plotter: the pen dot
      follows within a few seconds; the line shows the file, percent and time left.
- [ ] With another file loaded in CNCjs, Follow says it is another file and does not move the pen.
- [ ] Turn Wi-Fi off: Follow says CNCjs cannot be reached; nothing crashes.

## 5. Test plot (do this before any big drawing)

- [ ] Pen up / no pen for the first run: load a small drawing (A5, about 5,000 dots) and run it
      in the air. Watch the corners of the paper: the pen must stay inside the sheet.
- [ ] Check the first G-code lines in CNCjs: G21, G90, G1 F..., G0 to the start, M0 (pause), then
      only G1 moves, M2 at the end. No arcs, no Z, no servo commands.
- [ ] With the pen in: plot the small drawing. Note the real time vs the app's estimate:
      real ____ min, estimate ____ min.
- [ ] Plot a signature-only test: initials at 10 mm on A5 paper; check they are readable.
- [ ] Colour layers: plot pen 1, change the pen at the M0 pause/end, load file 2 on the same
      paper; the layers line up.

## 6. Notes

Problems found (what you did, what happened, screenshot or the crash report from ⋮ > Report):

-
