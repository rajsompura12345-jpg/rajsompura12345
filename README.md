# RAJU AI EDITOR (v0.3.0)

Personal, free Android video editor. Works fully on the device. No paid API.

## Working now
- Several videos on one timeline
- Split, trim, copy, delete, reorder; undo and redo
- Project saved automatically
- 9:16, 16:9, 1:1, 4:5 with fit or crop
- Hindi/English text with colour, size, place, timing and animation
- Background music (repeats or is cut to the video), with volume control
- Transitions: fade black, flash white, zoom, slide
- Export to `Movies/RajuAIEditor` in 1080p, or 4K when the device encoder supports it
- Original videos are only read, never changed or deleted

## Not built yet
Video overlay tracks, cross dissolve, speed and glitch effects, keyframes, masking, tracking,
green screen, background removal, captions, sound effects, beat sync, media library,
reference style, AI editing.

## Build (from a phone)
- Every change on `main` builds an APK and publishes it under **Releases**.
- Branches named `dev/...` run the tests on an Android emulator.
- Optional secrets `KEYSTORE_BASE64` and `KEYSTORE_PASSWORD` keep the signing key fixed,
  so new APKs install over old ones. Never commit the key to this repository.
