# cleanyourtv-plus

An unofficial, extended build of the [cleanyourtv](https://github.com/Gathin23/cleanyourtv) launcher for Android TV and Google TV. It keeps everything the official launcher does and adds new looks, an analog clock, a focus glow, motion effects, more wallpaper options and a new Appearance settings screen where all of it can be changed with the remote.

This is a personal fork. It is not made, reviewed or supported by the cleanyourtv project. For the official launcher, the debloat guide and the prompt, go to [cleanyourtv](https://github.com/Gathin23/cleanyourtv).

**To the cleanyourtv maintainers:** you're welcome to take any of these features into the official launcher, whole or in part, with no need to ask. If you'd like help adapting one, or a pull request, open an issue here and I'll gladly do it. If the official launcher ends up covering what this fork adds, I'll archive this repository and point people to yours.

<img src="../docs/switches/dock_style.jpg" width="640" alt="Home with the wooden shelf dock, the analog clock and a painting as wallpaper">

## What it adds

**Looks**
- Dock styles: wooden shelf, hover platform, paper strip, pill bar, or the standard band
- Matching tile looks (wood, paper, hover, pill) and top bar backdrops behind the clock and buttons
- An analog clock with five dial styles, ten clock fonts and the Inter font for the rest of Home
- A focus glow round the focused tile, with shapes, animations, a colour of your choice, and a colour that follows the time of day
- tvOS-style focus cards with a lift, a soft shadow and a glossy highlight

**Motion** (off by default; they turn themselves off when Animations is off or Reduced motion is on in Appearance → Motion, or when the TV's own Remove animations setting is on)
- The focused tile tilts toward the direction you moved
- A light sweep across the tile, other tiles stepping back, a small bounce
- A slowly drifting wallpaper

**Wallpaper**
- Change the rotation time, dimming and a vignette on the TV, without pushing a theme
- Your own pictures as wallpaper (picked with the Photos add-on), with captions from their file names
- Photos that follow the time of day, and theme packs to switch between themes pushed to the TV

**Settings**
- A new Appearance screen with a sidebar of 12 pages, sections that fold, sub-pages for details, settings greyed out with the reason when they don't apply, and it remembers where you were

<img src="../docs/plus/appearance.jpg" width="480" alt="The Appearance screen, Focus page, with the focus motion settings">

Screenshots of every new setting are in [docs/switches.md](../docs/switches.md), and every new theme key is in the Keys table in [themes/README.md](../themes/README.md).

## Tested on

TCL 65M8L Pro, Google TV on Android 14 (Mali-G52 GPU). Other Android TV and Google TV sets with Android 8 or later should work the way the official launcher does, but they haven't been tried.

## Install

cleanyourtv-plus installs as its own app, next to the official launcher, so trying it is safe: your current home screen stays until you choose the new one.

**On the TV, no computer needed**
1. Install **Downloader** (by AFTVnews) from the TV's app store.
2. Open it and type this address: `github.com/impascab/cleanyourtv-plus/releases/latest/download/cleanyourtv-plus.apk`. It downloads the latest version.
3. Install it when asked. If the TV blocks it, allow Downloader to install apps (Settings → Apps → Security → Unknown sources).
4. Make it your home screen: press Home, and if the TV asks which app to use, pick **cleanyourtv plus** and *Always*. Many Google TVs never ask and have no Home app setting; on those, run the one `set-home-activity` command below once from a computer.

**From a computer**
```
adb install cleanyourtv-plus.apk
adb shell cmd package set-home-activity io.github.impascab.cleanyourtvplus/com.gathin.tvhome.MainActivity
```

**Coming from the official cleanyourtv launcher?** Keep it installed until plus is your home screen. Then, if you used the remote helpers (Home and Input buttons), turn them on for plus in Settings → Accessibility, and you can uninstall the official one.

**Build it yourself** (JDK 17, Android SDK 34), in `launcher/`:
```
./gradlew --no-daemon testReleaseUnitTest assembleRelease -Pplus=true
```

Then open Home and press Settings (the gear) to reach the Appearance screen.

## Privacy and security

- **No internet access.** Like the official launcher, it has no `INTERNET` permission, no analytics and no network features. Nothing leaves the TV.
- **Same permissions as the official launcher**, nothing added. The two optional remote helpers (accessibility services) are the official launcher's: they only answer the remote's Home, Input and app buttons, and are off unless you turn them on.
- **Every release is built from this repository's code**, and each release lists the APK's SHA-256 so you can check the file. Before installing an update, check it's signed with the same key as the version you have (`apksigner verify --print-certs cleanyourtv-plus.apk`).
- Found a security problem? Please report it privately through GitHub's *Report a vulnerability* on this repository, not in a public issue.

## Differences from the official launcher's rules

The official launcher stays small on purpose. This fork doesn't follow some of its rules, which is why it lives here:
- The APK is about 1.9 MB, mostly the clock fonts; the official limit is 576 KB.
- Some defaults differ (for example, Open on start is offered by default).
- The new settings are in English only.
- The frosted dock uses a light CPU blur, off by default.

## Get involved

This launcher grows with the people who use it. You're very welcome to:
- **Report a bug**: open an issue with your TV model, Android version and what happened (a photo or screenshot helps).
- **Ask for a feature or a change**: open an issue and describe what you'd like to see.
- **Make it your own**: fork the repository and build your own version.
- **Send your code**: open a pull request with your change. If it works well and fits, we'll merge it into cleanyourtv-plus. Please say which TV you tested it on.

## Credits and licences

- Built on [cleanyourtv](https://github.com/Gathin23/cleanyourtv) by Gathin23 and its contributors, MIT licence.
- Fonts: SIL Open Font License; licence files in `launcher/font-licences/` and `launcher/INTER-LICENSE-OFL.txt`. The untouched originals are in `launcher/fonts-original/`, with `trim.py`, which removes hinting and unused font axes and checks that no letter's shape changes.
- Clock dials: AOSP (Apache-2.0) or CC0; see `launcher/CLOCK-NOTICE.txt`.
- Wood texture: CC0; see `launcher/TEXTURE-NOTICE.txt`.
- The code in this fork was written with Claude (Claude Code) and tested on the TV above.

Questions and bugs about this fork go to this repository's issues, not to cleanyourtv's.
