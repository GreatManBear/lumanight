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

- **Auto Night Light on TV:** dims the picture a little every night, in three strengths. Black stays black. Changes made by day are only previewed. On Hisense TVs, switch LumaNight on under **Device Assistant > App Manager > Self-launched applications** first. These TVs otherwise stop it from starting by itself after they were off.
- **Compare:** a split screen shows the picture with and without the filter.
- **Night filter on phones and tablets:** Gentle, Medium or Strong, by hand, at set hours, from sunset to sunrise or when the room gets dark. Extra dim makes a bright page much darker for the moment.
- **Outside mode on phones and tablets:** full brightness for the sun with one tap, and the filter waits. Ends by itself, or when you are back inside. In full sun it lets Android's adaptive brightness take over, which can go brighter than any app may ask for.
- **Widgets and tiles on phones:** switch the filter, automatic mode, extra dim, the black screen and Outside mode from the home screen or Quick Settings.
- **No notifications:** LumaNight never asks to send them.
- **Schedule:** the same hours every night, different hours per night, or sunset to sunrise without using your location.
- **Sleep timer:** slowly gets darker and quieter, then shows a black screen and can pause what's playing.
- **Night Sound:** keeps yelling, sirens and explosions close to the level of normal talking and lifts quiet voices, so a show doesn't wake anyone. The **Sleep** style holds them the hardest, and a short film demo lets you hear the difference. Works with YouTube and most apps; Dolby 5.1 films usually skip it.
- **Black screen:** hides the picture while the sound keeps playing.
- **Sleep sounds:** real recordings of rain, ocean waves, a fireplace and a stream, or brown noise. Off until you pick one. [Credits](SOUND-CREDITS.md)
- **Phone Remote on TV:** change the settings from a phone's browser on your home network. It is off by default and needs the code shown on the TV.

![Compare: the picture without and with the filter](docs/tv-compare.png)

| Phone | Widget | Phone Remote |
|---|---|---|
| <img src="docs/phone-home.png" width="220" alt="LumaNight on a phone"> | <img src="docs/phone-widget.png" width="220" alt="The LumaNight widget on a home screen"> | <img src="docs/tv-phone-remote.png" width="520" alt="The Phone Remote page on a TV"> |

LumaNight draws a layer over the picture. It can't lower the TV's own backlight (LumaNight Plus can on some TVs, see below), and some protected video may not be affected.

## LumaNight Plus: deeper controls

Plus is a separate version for people who are comfortable with adb. It is not on Google Play and installs next to the normal app, on phones and TVs. Use only one of the two at a time.

It adds a **Device** page that changes the device's own settings, as far as the device has them:

- the TV's backlight, brightness, contrast and similar picture settings, with a lower backlight at night
- Android's own Night Light and Extra Dim, instead of a layer over the picture
- Night Sound in players that normally can't be reached (Android 12 or later)
- on TVs with Android 11 or later, **Turn Off TV** as an ending for the sleep timer

**Turn Off TV** pauses playback and puts the TV in standby once nobody has pressed a button for five minutes. Some TVs show their own warning first; any button keeps the TV on. For this Plus changes Android's `attentive_timeout` setting for a few minutes and then puts it back.

The original values are saved first and put back in the morning, or when you choose Undo. What is available differs per brand, and many TVs keep their picture settings closed. Plus runs on a Hisense Android TV, where Night Sound works on everything the TV mixes itself, but that TV keeps its backlight closed to apps, so the backlight control has only been tested on emulators. Please [report](https://github.com/GreatManBear/lumanight/issues) how it works on your TV.

Download the APK from [Releases](https://github.com/GreatManBear/lumanight/releases/latest).

To unlock the page once, turn on USB or network debugging on the device, connect with adb and run:

```sh
adb shell pm grant com.lumanight.tv.plus android.permission.WRITE_SECURE_SETTINGS
adb shell pm grant com.lumanight.tv.plus android.permission.DUMP
```

## Build it

You need JDK 17 or newer and the Android SDK (platform 37). Android 9 or newer runs it.

```sh
./gradlew testDebugUnitTest assembleDebug           # phone and tablet
./gradlew testDebugUnitTest assembleDebug -PtvOnly  # TV, with Phone Remote
./gradlew testDebugUnitTest assembleDebug -Pplus    # LumaNight Plus, phone and TV
```

All builds write to the same folder, so copy one APK before building the next. If a TV hides the "Display over other apps" setting:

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
| `widget` | the home screen widgets on phones |
| `remote` | the small web server behind Phone Remote |

The Phone Remote page and the Internet permission are in `app/src/tvOnly`, so the phone version has neither. LumaNight Plus is in `app/src/plus`. `tools` has the scripts that test the app on emulators.

## Privacy

Nothing is collected or sent to anyone. [Privacy policy](https://greatmanbear.github.io/lumanight-privacy/)

## Suggestions

Ideas and bug reports are welcome in [Issues](https://github.com/GreatManBear/lumanight/issues). Please leave out email addresses and other personal details. For code changes, open an issue first. By sending code, you agree that it can be used in LumaNight, including the version on Google Play and any paid version.

## License

You can read the code, learn from it, change it and share it for **noncommercial** purposes, as long as you keep the credit line and the license with it. Selling it or using it in a commercial product isn't allowed without permission: ask at kiarashapps@gmail.com. The full terms are in the [PolyForm Noncommercial License 1.0.0](LICENSE.md).

The LumaNight name, icon and store pictures are not part of that license, so please give your own version a different name and icon. The Gradle wrapper files come from Gradle and keep their own Apache 2.0 license.
