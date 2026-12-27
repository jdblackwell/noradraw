# NoraDraw

A personal offline coloring book for Android 8.0 and newer. The 12 original illustrations include dragons, magical pop performers, animals and holidays. Choose a library page to start a new copy. Open **Continue coloring** or **My pictures** to edit a saved one. The two devices keep separate libraries.

## Build your family APK

On a Linux or macOS computer, install JDK 17, Gradle 8.9 and the Android SDK (Android Studio's SDK Manager can install Android SDK Platform 35 and Build Tools 35.0.0). Point `ANDROID_HOME` at the SDK directory. The first build downloads Android dependencies.

From this folder run:

```sh
./scripts/build-apk.sh
```

Choose a signing password when prompted. The script creates a private family signing key in `~/.local/share/noradraw/family.jks` by default, uses it again on later runs, and produces **dist/NoraDraw.apk**. Back up the key and password privately. Use this same key for updates. To select an existing key file, set `NORA_KEYSTORE` to its absolute path (alias `noradraw`). Android Studio can also open this folder as a Gradle project and build a signed release APK with its signing wizard.

## Install on her phone or tablet

1. Copy **NoraDraw.apk** to the Android device, for example to Downloads via USB.
2. Open the APK using the device’s Files app. If prompted, allow that app to install this file in Settings, then return and tap **Install**. A supervised device may require a parent to approve installation.
3. Open **NoraDraw**. To install a later release, open the new APK over the existing installation and tap **Update**. Uninstalling or clearing app storage deletes pictures on that device.

## Coloring and adding pages

Tap **Fill** and a swatch, then tap a shape. Brush or erase with one finger, starting inside the shape you want to change. Pinch with two fingers to zoom and move the paper. Each finished edit saves locally. Undo and redo sit in the coloring screen’s top bar and cover the six most recent edits in the current session. They stay dimmed until there is something to undo or redo.

On the coloring screen, tap the speaker to mute or unmute. Hold the speaker to switch background music and sound effects on or off independently. The book screen still opens those sound settings with **Sound**. Both start enabled, work offline, and remember your choices on this device. Picking a crayon or finishing a coloring edit plays a soft tap. Music pauses when you leave the app.

Choose **Add a page → Browse free pages** to pick a template from the online catalog. Downloaded pages stay in your book for offline coloring.

Choose **Add a page → Import a photo or file** to pick a PNG or JPEG. Adjust outline strength, lift your finger from the slider, then tap a shape to preview how it fills. If color spreads through a gap, try another setting or close the gap in the original drawing. **Add and color** saves a clean copy inside NoraDraw. Preview colors are discarded. The original image can be moved or deleted afterward.

## Verification

With an Android emulator or device connected, run `gradle :app:connectedDebugAndroidTest`. The tests cover region fills, clipped brush strokes, undo/redo, pinch cancellation, independently saved copies, and the coloring-screen icon top bar. The Android workflow builds, lints and runs the tests when the repository is hosted on GitHub.

For device acceptance, open the same design on a phone and tablet, zoom while brushing, rotate and relaunch after an edit, import a photographed drawing, delete the source photo, and reopen it in airplane mode. For an update check, install a release, make a picture, increase the version code, rebuild with the same key and install over the existing app.

The bundled PNGs are ready to build. To regenerate them after changing the illustrations, run `python3 artwork/pages.py` with `rsvg-convert` installed.
