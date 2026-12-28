# NoraDraw

A personal offline coloring book for Android 8.0 and newer phones and tablets, including Amazon Fire tablets. NoraDraw ships with 12 original illustrations — dragons, pop heroes, animals, and holidays — and keeps every saved picture on the device. Downloaded catalog pages and imported family drawings join the same book, and colored copies stay available even if you later remove a template.

Each phone or tablet keeps its own library. Open a page in **My coloring book** to start a fresh copy, or open **Continue coloring** or **My pictures** to keep working on a saved one.

## Screenshots

<table>
  <tr>
    <td align="center" valign="top" width="25%">
      <a href="docs/screenshots/book-screen.png"><img src="docs/screenshots/book-screen.png" width="240" alt="NoraDraw book screen with Continue coloring and My coloring book" /></a>
      <br />
      <strong>Book screen</strong>
    </td>
    <td align="center" valign="top" width="25%">
      <a href="docs/screenshots/coloring-screen.png"><img src="docs/screenshots/coloring-screen.png" width="240" alt="NoraDraw coloring screen with Fill, Brush, Paint over, and Erase" /></a>
      <br />
      <strong>Coloring screen</strong>
    </td>
    <td align="center" valign="top" width="25%">
      <a href="docs/screenshots/crayon-box.png"><img src="docs/screenshots/crayon-box.png" width="240" alt="NoraDraw Crayon Box with 50 crayons grouped by color family" /></a>
      <br />
      <strong>Crayon Box</strong>
    </td>
    <td align="center" valign="top" width="25%">
      <a href="docs/screenshots/catalog-screen.png"><img src="docs/screenshots/catalog-screen.png" width="240" alt="NoraDraw Free coloring pages catalog" /></a>
      <br />
      <strong>Free coloring pages</strong>
    </td>
  </tr>
</table>

## Coloring tools and the Crayon Box

Tap **Fill** and a crayon, then tap a shape. **Brush** and **Paint over** use one finger: Brush stays inside the shape you start in, and Paint over can color across the outlines. **Erase** uses the same three tools and paints white. Fine, Medium, and Wide sizes appear for Brush and Paint over.

Pinch with two fingers to zoom (up to 8×) and move the paper. A second finger cancels the stroke in progress so you can navigate without leaving a mark. Each finished edit saves locally. **Undo** and **Redo** sit below the color swatches on the coloring screen and cover the six most recent edits in the current coloring session. They stay dimmed until there is something to undo or redo.

The quick color tray holds 12 favorite crayons. Tap the colorful crayon box icon to open the full **Crayon Box**: 50 crayons grouped as Reds & Pinks, Oranges & Yellows, Greens, Teals & Blues, Purples, Browns & Skin Tones, and Neutrals & Metallics.

## Music and sound effects

Background music follows the coloring page you have open. Dragons, Pop heroes, Animals, Holidays, Ocean, and Space each have their own looping track. Fantasy pages, family imports, the book, the free-pages browser, and photo import play the default dreamy synth-pop track. When the track changes, the current song fades out and the next one fades in. Opening another page in the same category keeps the music going.

On the book screen and the coloring screen, tap the speaker to mute or unmute. Hold the speaker to switch **Background music** and **Sound effects** on or off independently. Both start enabled, work offline, and remember your choices on this device. Picking a crayon or finishing a coloring edit plays a soft tap. Music pauses when you leave the app.

## Adding pages

Choose **+ Add a page → Browse free pages** to pick a template from the online catalog at [noradraw-catalog.pages.dev](https://noradraw-catalog.pages.dev). Browsing needs a connection; downloaded pages stay in your book for offline coloring. Pages already in the book show an **Added** badge.

Choose **+ Add a page → Import a photo or file** to pick a PNG or JPEG. Adjust **Outline strength**, lift your finger from the slider, then tap a shape to preview how it fills. If color spreads through a gap, try another setting or close the gap in the original drawing. **Add and color** saves a clean copy inside NoraDraw. Preview colors are discarded. The original image can be moved or deleted afterward.

Hold an imported catalog page or family page to remove the template. Colored pictures you already made stay in **Continue coloring**. Built-in illustrations stay in the book.

## Build your family APK

On a Linux or macOS computer, install JDK 17, Gradle 8.9, and the Android SDK (Android Studio's SDK Manager can install Android SDK Platform 35 and Build Tools 35.0.0). Point `ANDROID_HOME` at the SDK directory. The first build downloads Android dependencies.

From this folder run:

```sh
./scripts/build-apk.sh
```

Choose a signing password when prompted (at least six characters). The script creates a private family signing key in `~/.local/share/noradraw/family.jks` by default, uses it again on later runs, and produces **dist/NoraDraw.apk**. Back up the key and password privately. Use this same key for updates. To select an existing key file, set `NORA_KEYSTORE` to its absolute path (alias `noradraw`). You can also set `NORA_STORE_PASSWORD` in the environment to skip the prompt. Android Studio can open this folder as a Gradle project and build a signed release APK with its signing wizard.

## Install on a phone or tablet

1. Copy **NoraDraw.apk** to the Android device, for example to Downloads via USB.
2. Open the APK using the device’s Files app. If prompted, allow that app to install this file in Settings, then return and tap **Install**. A supervised device may require a parent to approve installation.
3. Open **NoraDraw**.

With USB debugging enabled, you can also install from a computer:

```sh
adb install -r dist/NoraDraw.apk
```

That command works for phones and Amazon Fire tablets. To install a later release, run the same command again, or open the new APK over the existing installation and tap **Update**. Updating in place keeps the drawings already on that device. Uninstalling or clearing app storage deletes pictures on that device.

## Verification and CI

With an Android emulator or device connected:

```sh
gradle :app:assembleDebug
gradle :app:lintDebug
gradle :app:connectedDebugAndroidTest
```

The tests cover region fills, clipped brush strokes, Paint over, erase modes, undo/redo, pinch cancellation, independently saved copies, catalog downloads, removing imported templates, the 50-crayon palette, the Crayon Box icon, per-category music with fade transitions, the shared book and coloring speaker, and Undo/Redo below the color swatches.

The GitHub Actions **Verify Android** workflow runs on push, pull request, and manual dispatch. It builds the debug APK and instrumentation tests, lints the app, then runs `connectedDebugAndroidTest` on an API 30 emulator.

For device acceptance, open the same design on a phone and tablet, zoom while brushing, rotate and relaunch after an edit, import a photographed drawing, delete the source photo, and reopen it in airplane mode. For an update check, install a release, make a picture, increase the version code, rebuild with the same key, and install over the existing app.

The bundled PNGs are ready to build. To regenerate them after changing the illustrations, run `python3 artwork/pages.py` with `rsvg-convert` installed.
