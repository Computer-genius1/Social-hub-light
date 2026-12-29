# Social Hub Light

A free Android picture tour of [Social Hub](https://play.google.com/store/apps/details?id=com.socialhub), the $1.99 app that puts your social networks on one screen. People swipe through 11 slides that show what the full app does and why it's worth buying.

Light has none of Social Hub's features. It asks for no internet access and collects nothing. The only thing it opens is the full app's Google Play page.

## Build

Open the folder in Android Studio and press Run, or:

    ./gradlew assembleRelease

The APK lands in `app/build/outputs/apk/release/`. Works on Android 7.0 and newer.

## Change the tour

- **Words and price:** `app/src/main/res/values/strings.xml`
- **Slide order, pictures and colours:** `app/src/main/java/com/socialhub/light/Slides.kt`
- **Screenshots:** `app/src/main/res/drawable-nodpi/shot_*.webp`, taken from Social Hub 1.2.1 (with the tile and settings icon fixes) running on Android 11 with the status bar cropped off
- **Store link:** `FULL_APP_PACKAGE` in `Slides.kt`

## Trademarks

Network names and logos belong to their owners, who don't sponsor or endorse Social Hub.
