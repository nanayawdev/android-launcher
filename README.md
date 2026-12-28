# Launcher

A light, simple home screen for low-cost Android phones. Android 10 and newer.

It's an early version and still being tested.

- Time, date, battery and up to eight apps on the home screen
- Swipe up for all apps, with search and a letter strip
- Long-press an app for its menu, or empty space for dark and light colours
- No internet permission

Written in Kotlin with Jetpack Compose.

## Build it

You need JDK 17 and the Android SDK, with `ANDROID_HOME` set.

```sh
./gradlew :app:assembleRelease
```

The app ends up in `app/build/outputs/apk/release`. It's signed with your own
debug key, which is fine for trying it but not for publishing.

To add an icon, put its Phosphor name in `tools/icons.txt`, run
`python tools/icons.py`, and match it to an app in `Glyphs.kt`.

## Licence

[MIT](LICENSE). Icons by [Phosphor](https://phosphoricons.com), also
[MIT](tools/PHOSPHOR-LICENSE). App logos belong to their owners.
