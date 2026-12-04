# Photo screensaver

A system screensaver (Android's "Daydream") for any Android TV or Google TV that shows your own pictures
and MP4 clips, separate from the launcher. Pictures go in filename order, each displayed for 20 seconds
(or what you set through sync or settings) and fade into the next with optional Ken Burns animation (zoom
and drift). A clip plays once, muted and cropped to fill the screen, then the loop moves on; a lone clip 
loops. Any key wakes the TV back to where it was.

Package `com.gathin.photodream`. You see it as **Photos** (Dutch: **Foto's**) in the TV's screensaver
settings. On cleanyourtv's Home it is also a module card, **Photos**: OK starts the same slideshow at once,
holding OK (or Menu) opens the settings, Back leaves.

## Options

Except for Ken Burns animation, all options are off by default. Change them in the screensaver's own
settings (TV settings > screensaver > Photos > settings), or by holding OK (or pressing Menu) in the card's
slideshow. Google TV has no settings entry for other screensavers, so there it is the slideshow only:

| Option | What it does |
|---|---|
| Ken Burns animation (zoom and drift) | Enable the slow zoom and drift effect on each picture. On by default; turn it off for a static slideshow. |
| Time per picture | Seconds each picture stays on screen, from 5 to 3600. Starts with sync's value from `seconds.txt` (20 seconds if missing or invalid); changing it in settings overrides sync. |
| When a picture was taken | Month and year, from a name ending in the date (`trip-20231202.jpg`) or else the camera's EXIF date |
| Three prints | Three pictures at a time as tilted prints, the whole picture, never cropped; clips are skipped |
| Sky | Behind the prints, a sky that follows the time of day |
| Weather | Temperature and a symbol, from the TV's rough location and Open-Meteo, every 30 minutes |

### Clock

The clock has its own card. **Show**: Off, Over pictures, Briefly with each (10 seconds as each picture comes in, then
it fades; with three prints it stays), or **Clock only**, the clock alone on black with no pictures loaded.
**Movement**: Still, Small shift (a few dp each minute, against burn-in), Drift (straight diagonal lines that bounce off
the edges, like the old DVD logo), Hop (fades out and back in somewhere else every 1, 5 or 15 minutes) or Float (a slow
curving path); **Speed** sets Drift's and Float's pace. **Placement** (bottom left, bottom centre, centre, top left, top
right) counts only when the clock keeps its spot, with Still and Small shift. Then the look, the same options as the
cleanyourtv-plus header clock: digital or analog (six faces, Android 12 and up), size, seconds, 12 or 24 hours, the date,
and under **Clock look** the font (12, as in the launcher), weight, clock, accent and face colours, background (soft
shadow, frosted pill, a disc behind the dial) and glow. With a frame or mat the clock stays inside the opening. The old
"Time and date" switches carry over to Show once. With the clock off, the weather keeps its own look, white, at the
bottom right.

**Same as Home's clock** shows only with a launcher that shares its clock's look (cleanyourtv-plus answers on
`content://<its package>.clock_look`, method `get`). On, the clock takes the type, analog face, font, weight,
colours, background, glow, seconds and 12/24 hours from the clock on Home each time the screensaver starts, and
those rows grey out; what shows, the movement, the size and the date stay this app's own.

The weather needs location access (asked when you switch it on) and the TV's location services on; the
settings say when they are off and open the TV's location settings. The prints, the sky and the date on a
picture come from Photo Prints by [@shivamsingh262](https://github.com/shivamsingh262) (#936).

## Install

JDK 17 and Android SDK 34, as for the launcher, and the `tools/venv` from the main README. The small
`gradlew` scripts reuse the launcher's pinned Gradle wrapper with this folder as the project, so no wrapper
JAR is copied into the add-on; keep this folder inside the repository when building.

```sh
TV_HOST=192.168.1.50 addons/photo-screensaver/build-and-install.sh
```

```powershell
powershell -ExecutionPolicy Bypass -File addons\photo-screensaver\build-and-install.ps1 -TvHost 192.168.1.50
```

## Your pictures

Create a `pictures/` folder here (it is gitignored, so your pictures stay yours), put pictures (JPG, PNG,
WebP, up to 10 MB, 4K at most) and MP4 clips (H.264 or HEVC, up to 1 GB) in it, named with letters, digits,
`-`, `_` and `.` only, at most 100 files, and run:

```sh
TV_HOST=192.168.1.50 addons/photo-screensaver/sync.sh                          # or pass another folder
TV_HOST=192.168.1.50 SECONDS_PER_PICTURE=30 IDLE_MINUTES=5 START=1 addons/photo-screensaver/sync.sh
TV_HOST=192.168.1.50 START=1 addons/photo-screensaver/sync.sh                  # and show it now
TV_HOST=192.168.1.50 addons/photo-screensaver/sync.sh --off                    # previous screensaver back
```

```powershell
addons\photo-screensaver\sync.ps1 -TvHost 192.168.1.50 [-Seconds 30] [-IdleMinutes 5] [-Start]
addons\photo-screensaver\sync.ps1 -TvHost 192.168.1.50 -Off
```

It makes Photos the TV's screensaver and syncs the folder by md5: only new or changed files are sent, and
files you removed are removed from the TV. A sync that broke off (standby, Wi-Fi drop) is finished by
running it again. Files go through the shell as base64, about 200 KB/s, so keep clips short: a minute of
1080p at 8 Mbit/s is about 60 MB, roughly five minutes to send. The screensaver the TV had before the
first run is remembered for `--off`; `build-and-install.sh --uninstall` does `--off` and removes the app.

Set the time per picture with `sync.ps1 -Seconds` or `SECONDS_PER_PICTURE` for `sync.sh` (5 to 3600 seconds,
default 20). Sync writes `seconds.txt`, which supplies the interval until you change it in the app's
settings. Merely opening settings or focusing the field does not save an override. A saved override takes
priority over later syncs, in both full-screen and three-prints modes. Open the screensaver settings on
your TV (TV settings > screensaver > Photos > settings) or hold OK / press Menu in the Photos card on the
launcher's Home. The idle timeout (when the screensaver starts) is set via `sync.ps1 -IdleMinutes` or the
`IDLE_MINUTES` environment variable with `sync.sh`.

## Options in the launcher's own settings

A launcher can show these options in its own settings (cleanyourtv-plus does: Settings › Screensaver ›
Screensaver options) through a small contract, version 1, on the provider `com.gathin.photodream.screensaver_options`:

- `call("rows")` returns `version`, `title` and `rows`, a list of Bundles with `section`, `key`, `label`, optional
  `sub`, and `kind`: `choice` (`labels`, `values`, `index`; `switch` true for
  an Off/On choice drawn as a switch), `switch` (`on`), or `open` (`intent`, one of this app's screens or Android's
  all-files access screen for it, and `button`).
- A row that depends on another has `needs`, that row's key: it must be on. With `needs_in` (a list of values) one of
  those values counts instead, and `needs_why` is the note meanwhile. A row others depend on can carry `why`, their note
  while it is off. All three are optional additions to version 1: a launcher that doesn't know them treats `needs` as
  "must be on".
- `call("set", key, {"value": …})` saves one value and returns `ok`; values a row doesn't offer are refused.

Only a caller holding `WRITE_SECURE_SETTINGS` (granted over ADB) is answered. The rows are the same list this app's
own settings screen draws (OptionList), so the two always offer the same options. Any screensaver can offer the same contract under
`<its package>.screensaver_options`.

## Memory

At most two screen-sized pictures are held, as GPU bitmaps, and one hardware video player. A 4K picture
is decoded at screen size. On a TCL 43P69K (1.5 GB) a 1080p clip played with the screensaver at about
42 MB and 705 MB RAM still free.

## Permissions

- **Network: `INTERNET` and `ACCESS_COARSE_LOCATION`**, used only by the weather option, which is off by
  default. With it on, the TV's rough location, rounded to two decimals (about 1 km), goes to
  `api.open-meteo.com` every 30 minutes while the screensaver runs, and the temperature and weather code
  come back, with whether it is day. Nothing else goes out; with the weather off, the app makes no network connection at all.
- **Reading pictures: `READ_MEDIA_IMAGES` and `READ_MEDIA_VIDEO`** (`READ_EXTERNAL_STORAGE` up to Android 12)
  for the TV's shared Pictures folder, and **`MANAGE_EXTERNAL_STORAGE`** (all-files access, granted once over
  ADB or in the TV's Special app access) for any folder on the TV or a USB drive chosen in the folder picker.
  All are only read: nothing in the app writes, renames or deletes a file there. Without them, the pictures
  synced into the app's own folder (`Android/data/com.gathin.photodream/files/pictures`) still play. No
  background service.
- **`SlideshowActivity`** (exported) is the module card; **`SettingsActivity`** (exported) is opened by the
  TV's screensaver settings. Both only show the slideshow or change its options.
- **`FolderBrowserActivity`** (exported) is the folder picker; a launcher can open it with
  `com.gathin.photodream.action.PICK_PICTURES` to choose wallpapers, and gets read access to the pictures picked
  there, and only those, through **`ShareProvider`** (not exported).
- **`OptionsProvider`** (exported) gives a launcher this app's options for its own settings screen (see
  [Options in the launcher's own settings](#options-in-the-launchers-own-settings)); only callers holding
  `WRITE_SECURE_SETTINGS` are answered. **`AskLocationActivity`** (exported) only shows Android's location
  question for the weather, for a launcher's Weather row.
- **Same as Home's clock** reads the clock's look from a launcher's `<package>.clock_look` provider; the
  `<queries>` entry for Home apps lets the app find it. Nothing is sent the other way.
- **`FilesProvider`** (exported) is how `sync.sh` writes the pictures, so the app owns them: on TCL G10 a
  file the adb shell copies into `Android/data` is unreadable for the app. Only callers holding
  `WRITE_SECURE_SETTINGS` may use it, which the adb shell has and ordinary apps cannot get, and only
  picture and clip names and `seconds.txt` are accepted.
- **`PhotoDream`** is the screensaver service, bound by the system only (`BIND_DREAM_SERVICE`).
- **TCL only:** `build-and-install.sh` allows `APP_AUTO_START` with `appops`, because TCL's TclAppBoot
  blocks the provider without it. Elsewhere that op doesn't exist and the line does nothing.

## Tested on

TCL 43P69K (G10, Google TV 12, Realtek), Netherlands. The Clock card, the folder picker and the options in the
launcher's settings: TCL 65M8L Pro (Google TV 14), with cleanyourtv-plus.

## Fonts and clock faces

The clock fonts are copied from the cleanyourtv-plus launcher, each under the SIL Open Font License 1.1 (see
[`font-licences/`](font-licences)); the analog faces and where they come from are in [`CLOCK-NOTICE.txt`](CLOCK-NOTICE.txt).
