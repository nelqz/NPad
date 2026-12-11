# NPad

A minimal, pure-black notepad for Android. No accounts, no sync, no tracking —
just a fast custom UI for writing and finding notes locally.

## Features

- Create, edit, and delete notes (long-press a card, or use the trash button
  in the editor — both ask for confirmation)
- Live search across titles and bodies
- Auto-save: notes are written when you leave the editor or background the
  app, but only when something actually changed
- Word/character count and save status in the editor
- Notes sorted by most recently edited, with “Today HH:mm” timestamps
- Bundled dark UI everywhere: custom cards, buttons, icons, search field,
  delete dialog, and a black adaptive launcher icon (minimalist paper outline)
- Zero third-party dependencies — platform Android APIs only

## Requirements

- Android 5.0 (API 21) or newer
- Java 17 source level
- `compileSdk` 36, `targetSdk` 34

## Building

Open the project in **AIDE+** and run the `debug` variant.

A standard Gradle build also works in a desktop environment with JDK 17+
(AGP 8.13 is declared in the root `build.gradle`; generate the wrapper first
if your checkout doesn't include one):

```sh
./gradlew assembleDebug
```

## How notes are stored

Each note is a plain UTF-8 text file in the app's private storage:

```
<filesDir>/notes/<id>.txt
```

- Line 1 is the title; everything after the first newline is the body.
- `<id>` is a creation timestamp (skipping any IDs already taken).
- Saves are atomic: the note is written to a temporary file and renamed over
  the original, so a crash mid-save can't corrupt it.
- Nothing leaves the device. Deleting a note deletes its file permanently.

## Project structure

```
app/src/main/java/com/n/pad/
├── MainActivity.java   # List + editor screens, search, custom delete dialog
├── Note.java           # Note model (id, title, body, modified time)
└── NoteStore.java      # Local plain-text storage (load / save / delete)
app/src/main/res/
├── layout/             # main, list, editor, note item, delete dialog
├── drawable/           # Custom ripple buttons/cards and vector icons
├── mipmap-anydpi-v26/  # Adaptive launcher icon (minimalist paper on black)
└── values*/            # Black theme (API 21 base, v23/v27 variants)
```

## License

[MIT](LICENSE)
