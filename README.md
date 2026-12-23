<img src="docs/icon.png" width="88" alt="">

# LumaNight

A night light, sleep timer and black screen for Android TV, Google TV, phones and tablets. One button makes your TV softer every evening. No ads, no account, no tracking.

![LumaNight on a TV](docs/tv-home.png)

## Join the test

LumaNight is in closed testing on Google Play, and more testers are very welcome. Use the same Google account for every step.

1. Join the [LumaNight Testers group](https://groups.google.com/g/lumanight-testers). Other members can't see who is in it.
2. Open the [test page](https://play.google.com/apps/testing/com.lumanight.tv) and choose **Become a tester**.
3. Install LumaNight from Google Play on your phone, tablet or TV.
4. Please stay in the group and the test for at least 14 days.

If the test page says the app isn't available, try again later: access can take a few days to open. Still stuck? Write to kiarashapps@gmail.com.

## What it does

- **Auto Night Light on TV:** dims and warms the picture a little every night, in three strengths. Changes made by day are only previewed.
- **Night filter on phones and tablets:** Gentle, Medium or Strong, by hand, at set hours, from sunset to sunrise or when the room gets dark.
- **Schedule:** the same hours every night, different hours per night, or sunset to sunrise without using your location.
- **Sleep timer:** slowly gets darker and quieter, then shows a black screen and can pause what's playing.
- **Black screen:** hides the picture while the sound keeps playing.
- **Sleep sounds on TV:** rain, ocean, fireplace or a deep hum.
- **Phone Remote on TV:** change the settings from a phone's browser on your home network. It is off by default and needs the code shown on the TV.

| Phone | Phone Remote |
|---|---|
| <img src="docs/phone-home.png" width="220" alt="LumaNight on a phone"> | <img src="docs/tv-phone-remote.png" width="520" alt="The Phone Remote page on a TV"> |

LumaNight draws a layer over the picture. It can't lower the TV's own backlight, and some protected video may not be affected.

## Build it

You need JDK 17 or newer and the Android SDK (platform 37). Android 9 or newer runs it.

```sh
./gradlew testDebugUnitTest assembleDebug           # phone and tablet
./gradlew testDebugUnitTest assembleDebug -PtvOnly  # TV, with Phone Remote
```

Both builds write to the same folder, so copy the first APK before building the second. If a TV hides the "Display over other apps" setting:

```sh
adb shell appops set com.lumanight.tv SYSTEM_ALERT_WINDOW allow
```

## Where things are

Code is in `app/src/main/kotlin/com/lumanight/tv`:

| Folder | What it holds |
|---|---|
| `ui` | TV and phone screens |
| `engine` | what the night light should do right now |
| `scheduler` | nights, hours and sunset |
| `remote` | the small web server behind Phone Remote |

The Phone Remote page and the Internet permission are in `app/src/tvOnly`, so the phone version has neither. `tools` has the scripts that test the app on emulators.

## Privacy

Nothing is collected or sent to anyone. [Privacy policy](https://greatmanbear.github.io/lumanight-privacy/)

## Suggestions

Ideas and bug reports are welcome in [Issues](https://github.com/GreatManBear/lumanight/issues). Please leave out email addresses and other personal details. For code changes, open an issue first. By sending code, you agree that it can be used in LumaNight, including the version on Google Play and any paid version.

## License

You can read the code, learn from it, change it and share it for **noncommercial** purposes, as long as you keep the credit line and the license with it. Selling it or using it in a commercial product isn't allowed without permission: ask at kiarashapps@gmail.com. The full terms are in the [PolyForm Noncommercial License 1.0.0](LICENSE.md).

The LumaNight name, icon and store pictures are not part of that license, so please give your own version a different name and icon. The Gradle wrapper files come from Gradle and keep their own Apache 2.0 license.
