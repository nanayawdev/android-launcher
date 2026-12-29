# Launcher

A light, simple home screen for low-cost Android phones. Android 10 and newer.

It's an early version and still being tested.

- Time, battery and the eight apps you choose on the home screen
- Swipe up for all apps, on a wheel with the alphabet along its rim or in a grid, with plain or coloured icons
- Long-press an app for its menu, or empty space for dark and light colours
  and settings
- Six clock styles, three icon styles and eight wallpapers to mix, or your own
  picture
- If you like, an African proverb on the lock screen, a new one each time the
  screen turns off
- No internet permission

Written in Kotlin with Jetpack Compose.

## Build it

You need JDK 17 and the Android SDK, with `ANDROID_HOME` set.

```sh
./gradlew :app:assembleRelease
```

The app ends up in `app/build/outputs/apk/release`. It's signed with your own
debug key, which is fine for trying it but not for publishing.

To add an icon, put our name for it and its Hugeicons name in `tools/icons.txt`,
run `python tools/icons.py`, and match it to an app in `Glyphs.kt`. Apps without
one share a plain icon. `tools/background.py` draws the
wallpapers.

## Licence

Copyright (c) 2026 nanayawdev

This is free software under the [GNU GPL, version 3](LICENSE) or, if you prefer,
any later version. You can use, change and share it, but if you give or sell
anyone a copy, changed or not, you must give them its source code under the same
licence. It comes with no warranty.

Icons from the free [Hugeicons](https://hugeicons.com) set, under the
[MIT licence](licences/Hugeicons-MIT.txt). The battery line is in
[Antonio](licences/Antonio-OFL.txt), under the SIL Open Font License. App logos belong to their owners.
