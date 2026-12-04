# cleanyourtv-plus

An unofficial, extended build of the [cleanyourtv](https://github.com/Gathin23/cleanyourtv) launcher for Android TV and Google TV. It keeps everything the official launcher does and adds new looks, an analog clock, a focus glow, motion effects, more wallpaper options, a screensaver you can set up with the remote, with its own clock, and a new Appearance settings screen where all of it can be changed.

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

**Screensaver** (with the Photos add-on in this repository, a separate small app)

| | The official launcher and Photos add-on | cleanyourtv-plus |
|---|---|---|
| Setting it up | From a computer: Google TV hides the settings of any screensaver but its own | Settings → Screensaver, with the remote: which screensaver runs, when it starts (5, 15, 30, 60 or 120 minutes), a "Try it now", and all of Photos' options as a page of the launcher's own settings |
| Which screensaver | Photos, and Home's own clock screensaver as a second choice | One list: Photos, with the clock as one of its options |
| Clock | A line with the time and date along the bottom, always or briefly with each picture | Its own card: over the pictures, briefly with each, or **Clock only**, the clock alone on black |
| Clock look | One style | Digital or analog with the header clock's six faces, 12 fonts, size, weight, seconds, 12/24 hours, clock, accent and face colours, background and glow, or simply **Same as Home's clock** |
| Clock movement | Moves a few pixels each minute | Still, Small shift, **Drift** (straight lines that bounce off the edges, like the old DVD logo), **Hop** (fades out and back in elsewhere every 1, 5 or 15 minutes) or **Float** (a slow curving path), with a speed; placement for a clock that stays put |
| Your pictures | A folder sent from a computer with `sync.sh` | Also chosen on the TV: browse the TV and USB drives and tick folders or single pictures |
| Slideshow | Filename order, crossfade, zoom and drift | Also shuffle, picture size (fit, fill, zoom, stretch), and crossfade, slide or cut with a choice of length |
| Look | None | Six picture frames (gilded, gold, dark and light wood, black, ivory) in three widths, a mat and a vignette |
| Night | None | The screen dims between two times you choose |

Options that don't apply grey out with the reason, in the launcher and in Photos' own settings screen alike: Placement only counts with Still or Small shift, and the picture options with Clock only.

**Settings**
- A new Appearance screen with a sidebar of 12 pages, sections that fold, sub-pages for details, settings greyed out with the reason when they don't apply, and it remembers where you were

<img src="../docs/plus/appearance.jpg" width="480" alt="The Appearance screen, Focus page, with the focus motion settings">

Screenshots of every new setting are in [docs/switches.md](../docs/switches.md), and every new theme key is in the Keys table in [themes/README.md](../themes/README.md).

## Tested on

TCL 65M8L Pro, Google TV on Android 14 (Mali-G52 GPU). Other Android TV and Google TV sets with Android 8 or later should work the way the official launcher does, but they haven't been tried.

## Install

There's no APK to download. Like [cleanyourtv](https://github.com/Gathin23/cleanyourtv), you build it from this code on your own computer and install it over ADB, so you can see exactly what goes on your TV.

**You need** a computer with Python 3, JDK 17 and Android SDK platform 34 with build-tools 34.0.0 (on macOS: `brew install openjdk@17 android-commandlinetools`, then `sdkmanager "platforms;android-34" "build-tools;34.0.0"`), and network ADB turned on on the TV. cleanyourtv's [Doing it by hand](https://github.com/Gathin23/cleanyourtv#doing-it-by-hand) lists the same, and [Troubleshooting](https://github.com/Gathin23/cleanyourtv/blob/main/docs/TROUBLESHOOTING.md#connecting) shows how to connect to the TV.

```bash
git clone https://github.com/impascab/cleanyourtv-plus.git && cd cleanyourtv-plus
python3 -m venv tools/venv && tools/venv/bin/pip install -r tools/requirements.txt
export TV_HOST=192.168.1.50          # your TV's IP address
launcher/build-and-install.sh        # builds the launcher, installs it and makes it Home
```

The script is cleanyourtv's own: it checks the TV's Android version before building, and rolls back if Home doesn't land on the launcher. With only Docker on the computer, [`tools/docker-build.sh`](../tools/docker-build.md) builds it instead. You can also hand the job to an AI assistant with cleanyourtv's [PROMPT.md](../PROMPT.md).

**Already using the official cleanyourtv launcher?** cleanyourtv-plus installs as the same app, so it replaces it and keeps your settings. Your TV may need you to uninstall the official build first, if that one was built on another computer.

**Switching Home back and forth:** Settings (the gear) → System → Default home opens the TV's own home picker.

Then open Home and press Settings (the gear) to reach the Appearance screen.

**The Photos screensaver** is its own app. Build and install it the same way, then pick it in Settings → Screensaver:

```bash
addons/photo-screensaver/build-and-install.sh
```

## Privacy and security

- **No internet access.** Like the official launcher, it has no `INTERNET` permission, no analytics and no network features. Nothing leaves the TV.
- **The Photos screensaver** only goes online for its weather, which is off until you turn it on, as in the official add-on. It reads your pictures and never changes or deletes them. It answers the launcher only: its options can be read and changed by an app holding `WRITE_SECURE_SETTINGS`, which ordinary apps can't get. The launcher shares one thing with it, its clock's look, read only.
- **Same permissions as the official launcher**, nothing added. The two optional remote helpers (accessibility services) are the official launcher's: they only answer the remote's Home, Input and app buttons, and are off unless you turn them on.
- **No prebuilt APKs.** You build it yourself from the code you can read here, the same way cleanyourtv works, so nobody has to trust a file built somewhere else.
- Found a security problem? Please report it privately through GitHub's *Report a vulnerability* on this repository, not in a public issue.

## Differences from the official launcher's rules

The official launcher stays small on purpose. This fork doesn't follow some of its rules, which is why it lives here:
- The app you build is about 1.9 MB, mostly the clock fonts; the official limit is 576 KB.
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
- Picture frames in the Photos screensaver: photographs of Rijksmuseum frames, CC0; see `addons/photo-screensaver/app/src/main/assets/frames/CREDITS.txt`. The prints, the sky and the date on a picture come from Photo Prints by [@shivamsingh262](https://github.com/shivamsingh262).
- The code in this fork was written with Claude (Claude Code) and tested on the TV above.

Questions and bugs about this fork go to this repository's issues, not to cleanyourtv's.
