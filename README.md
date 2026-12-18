# Media Swipe

Android app for sorting photos and videos one at a time. Tap any item in the grid to start there,
swipe left to mark it for trash, swipe right to keep it. Tap **Done** whenever you like to review the
marked items, unselect any you want to keep, and move the rest to Android's system trash
(restorable for 30 days from the app's **Trash** screen).

- Kotlin + Jetpack Compose, Coil 3 for images and video frames, `MediaStore` for media and trash.
- `minSdk` 30 (`MediaStore.createTrashRequest`), `targetSdk` 35.
- Pure review logic lives in `app/src/main/java/com/mediaswipe/app/core/` and is unit tested.

## Build and run

```sh
./gradlew testDebugUnitTest lintDebug assembleDebug
adb install -r app/build/outputs/apk/debug/app-debug.apk
```

Needs JDK 17 and the Android SDK (path in `local.properties`, which is not committed).
