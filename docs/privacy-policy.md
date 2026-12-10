# TSP Unbroken – Privacy policy

Last updated: 10 December 2026

TSP Unbroken turns a photo into a single-line drawing (G-code) for a pen plotter.

**Nothing leaves your phone unless you send it.** The app has no accounts, no ads, no analytics
and no tracking. It uses the network for one thing only: your own plotter. When you set up "Send
to plotter" and tap it, it connects to the CNCjs address you typed in (your own plotter's
computer) and loads the drawing there. With "Follow the plotter" turned on in Watch it plot, it
asks that same address every few seconds how far the plot is; it only reads, it never starts or
changes a plot. "Find CNCjs on my network" listens for computers that announce themselves on
your local network and checks whether CNCjs's port is open on them; it sends them nothing else.

- **Photos.** You choose a photo with Android's photo picker. The app copies it into its own
  private storage to work on it. It is never uploaded.
- **Files you make.** The G-code and any .tspart project you save are written on your phone. They
  only go somewhere else when you share them yourself (for example to Drive or e-mail), using
  the app you pick.
- **Settings.** Your drawing and plotter settings, presets and your last drawing are kept in the
  app's private storage so they are there next time. Android's own backup may copy the settings
  and presets to your Google account; photos, drawings, the drawing history and error reports
  are left out of backups.
- **Error reports.** If the app crashes, it keeps a short technical report on the phone and offers
  to share it the next time it starts. It is only sent if you choose to share it.
- **Plotter connection.** The CNCjs address and secret you type in (or scan from a QR code, which
  the app always asks about before saving) are kept in the app's private storage on the phone,
  the secret encrypted with a key that never leaves the phone. They are left out of phone
  backups and are only sent to that address. "Forget" removes them. With an http:// address
  (usual for CNCjs at home), the login token and the drawing travel unencrypted over your own
  network, so the app uses http:// only for addresses on your own network; use https:// for
  anything else.
- **Notifications.** Used only to show progress while a drawing is being made, and to say when it is ready if the app is not on screen.
- **Vibration.** One short buzz when a drawing is ready.

Uninstalling the app deletes everything it stored. Questions: <add your contact here>.
