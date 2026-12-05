# Lintel

<img src="docs/images/logo.svg" alt="Lintel logo: a beam over a doorway with a screen beneath it" width="320">

A calm, ad-free home screen for Google TV (and, experimentally, [Amazon Fire TV](#supported-devices)),
with your weather, calendar, cameras, smart home and music on it. Written in Kotlin with Compose for TV.

**Website: [lintel.brwn.is/tv](https://lintel.brwn.is/tv/)**

**[Quick setup](#quick-setup)** · [Features](#features) · [Supported devices](#supported-devices) ·
[Settings](#settings) · [Smart home](#what-works-with-your-smart-home) · [Permissions](#permissions) ·
[Security](#security) · [Bug reports](#bug-reports) · [Known limits](#known-limits)

![Home screen with clock, weather, heating, now playing, favourite apps and Continue watching](docs/images/home.jpg)

## Screenshots

| Calendar widget and the now playing row | Cameras and inputs |
| --- | --- |
| ![Home screen with the calendar widget and now playing as its own row](docs/images/home-calendar.jpg) | ![Camera thumbnails and inputs with icons for a Wii, PlayStation, Blu-ray player and soundbar](docs/images/cameras-inputs.jpg) |
| **Hourly weather for any day** | **Calendar** |
| ![Hour by hour forecast for the chosen day with a 10-day list](docs/images/weather.jpg) | ![Calendar with event dots and the chosen day's events](docs/images/calendar.jpg) |
| **Smart home panel** | **Full screen** |
| ![Side panel with heating buttons, vacuum map and lights](docs/images/panel.jpg) | ![Full-screen home view with climate dial, vacuum map and lights](docs/images/panel-full.jpg) |
| **Clean chosen rooms** | **Doorbell pop-up** |
| ![List of rooms with two ticked](docs/images/rooms.jpg) | ![Front door camera in the corner of the screen](docs/images/popup.jpg) |
| **Music screen** | **Rearranging favourites** |
| ![Dim album art, clock, weather and home status](docs/images/music.jpg) | ![Wobbling app tiles with one picked up](docs/images/edit.jpg) |
| **Settings PIN** | **Settings from your phone** |
| ![Number pad to choose a PIN](docs/images/pin.jpg) | ![A code to scan with a phone](docs/images/phone-code.jpg) |

**On your phone**

<p>
<img src="docs/images/phone-menu.jpg" width="250" alt="Phone settings page with a list of sections">
<img src="docs/images/phone-lights.jpg" width="250" alt="Lights and plugs ticked from a list">
<img src="docs/images/phone-wallpaper.jpg" width="250" alt="Wallpaper categories as tick boxes">
</p>

*Demo data throughout: the calendar entries, readings, floor plan, devices, music, viewing history,
inputs and network address are made up, and the camera pictures are stock photos. Photos from
[Unsplash](https://unsplash.com) by Luca Bravo (wallpaper), and Marius Christensen, Pix Tresa,
Giorgio Trovato and Alex Suprun (cameras).*

## Features

**On the home screen**

- **Widgets:** clock (12 or 24-hour), weather with a 5-day forecast, heating, and a calendar from any
  number of iCal / webcal links, or a plain month view
- **Weather and calendar screens:** ten days of weather with each day's hours and details, and thirty
  days of events
- **Apps:** a favourites row, every other app, and physical inputs with an icon guessed from each name
  (Wii, PS5, Blu-ray, soundbar and so on). Hold OK to move, remove and add favourites
- **Continue watching:** what you recently played on this TV, optionally with artwork found online
- **Now playing:** artwork with previous, play or pause, and next; select the artwork to open the player
- **Cameras:** stills and full-screen live video, picked [from Home Assistant](#cameras) or added by RTSP link
- **Wallpaper:** photos from Unsplash by category, with a "New wallpaper" tile, or your own picture
- **Layout:** choose which widgets and rows show, and in what order

**Smart home** (through [Home Assistant](#heating-from-home-assistant); see
[what works](#what-works-with-your-smart-home))

- Thermostats, with temperature changes if you allow them
- Robot vacuums (including emptying a Roborock dock), and on/off control of lights, plugs, switches and fans
- A doorbell press shows its camera [over whatever you're watching](#camera-pop-ups), motion too if you like
- Without Home Assistant, heating can come straight from [tado°](#heating-straight-from-tado) or
  [Google Nest](#google-nest-thermostat-experimental), view only

**Looking after itself**

- **[Settings from your phone](#settings-from-your-phone):** scan a code on the TV, with an optional PIN
- **Home button:** opens Lintel instead of Google TV's home screen; Home and Back return to your first favourite
- **[Music screen](#music-screen) (optional):** a dim clock and album art instead of the screensaver while music plays
- **Screensaver:** select the clock to start Google's
- **[Updates](#updates):** from the TV, or by itself during the screensaver if you turn that on

Used on a Google TV Streamer and a TCL Google TV, both Android 14.

## Supported devices

| Device | Status |
| --- | --- |
| Google TV and Android TV, Android 9 or later | Supported. Tried on Android 14 |
| Amazon Fire TV on **Fire OS 7, 8 or 14** | **Experimental and untested** |
| Fire TV on Vega OS (Fire TV Stick 4K Select, Stick HD 2026, Stick 4K 3rd gen) | Not supported: it isn't Android |
| Fire TV on Fire OS 5 or 6 (older sticks, Cube 1st gen, older TVs) | Not supported: too old |

**Fire TV disclaimer:** nobody has tried this on a Fire TV. It was built from Amazon's documentation
and what other projects report, so any part of it may not work, and a Fire TV update could stop it.
What to expect even if it does:

- Amazon's home screen may show briefly (reports suggest longer on Fire OS 7) before Lintel
  covers it, because the Home button itself can't be taken over.
- Selecting the clock does nothing: the screensaver shortcut is Google's.
- On Fire OS 7 and 8 updates can't install by themselves; choose **Update** on the TV.
- "Continue watching", "Now playing", inputs and camera pop-ups are all unproven there.

The [setup script](#quick-setup) asks which device you have and gives Fire TV's own steps (ADB
debugging, no pairing code). To undo, follow `restore.txt` in the backup folder it makes. If you try
it, an issue saying what worked and what didn't would be very welcome.

## What works with your smart home

Lintel talks to [Home Assistant](https://www.home-assistant.io), so the make of a device mostly
doesn't matter: what counts is the kind of entity Home Assistant gives it. Not every kind is
supported.

| You have | Home Assistant type | On the TV | Worth knowing |
| --- | --- | --- | --- |
| Thermostat | `climate` | Temperature and target; warmer and cooler if you allow it | No changes while it is off or set to a heat and cool range |
| Temperature or humidity sensor | `sensor` | Shown with the heating | Optional; replaces the thermostat's own reading |
| Robot vacuum | `vacuum` | State, battery, start, pause and dock | A map needs an `image` entity for it. Choosing rooms and [emptying the dock](#smart-home-panel) are Roborock only |
| Lights, plugs, switches, fans, toggles | `light`, `switch`, `fan`, `input_boolean` | On and off | No brightness, colour or speed |
| Doorbell (motion too, if you ask) | `event`, `binary_sensor`, or anything that turns on | A camera pops up over what you're watching | The camera needs to be added to Lintel |
| Camera | `camera`, or its own RTSP link | Pictures and live video | See [Cameras](#cameras). Home Assistant must be able to stream it |
| Maintenance readings (filter, brushes and so on) | `sensor` | Listed on the full screen when there are no lights or plugs | |

Locks, blinds, garage doors and alarms are left out on purpose. Media players, scenes and
automations aren't supported either.

It has been used with a tado° thermostat, a Roborock vacuum and UniFi Protect cameras. Other makes
use the same entity types, but haven't been tried: an issue saying what worked, or didn't, is
welcome.

## Quick setup

One command, run on a computer on the same network as the TV. Nothing needs installing first.

**macOS or Linux** (Terminal):

    curl -fsSL https://lintel.brwn.is/tv/setup.sh | bash

**Windows** (PowerShell):

    irm https://lintel.brwn.is/tv/setup.ps1 | iex

Those short links redirect to the latest release's `setup.sh` and `setup.ps1` on
[GitHub](https://github.com/darksn0ww/lintel/releases/latest); you can download them from there instead.

**You only need the computer once.** The script asks which device you have, walks you through
turning debugging on, and asks for the TV's IP address (on Google TV, also the ports and pairing
code). It backs the TV up, installs the latest release and switches it on. For a new install you can
then set everything up [from your phone](#settings-from-your-phone), where a short guide asks the
questions, or answer them in the script.
If `adb` is missing it offers to download it from Google.

Afterwards:

| To | Do this on the TV or your phone |
| --- | --- |
| Change settings | **Settings from phone** in the Apps row |
| Update | Let it update itself, or choose **Update** in the Apps row |
| Rearrange apps | Hold OK |

Then turn debugging off again. The exceptions that still need adb: the [watchdog](watchdog/) (which
TCL TVs need to keep the Home button after a restart), a forgotten settings PIN, and Google Nest or
a picture of your own as wallpaper, which only the script can set up.

To install your own build or reuse settings: `bash setup.sh --apk my.apk --config config.json`,
or on Windows set `$env:TVD_APK` and `$env:TVD_CONFIG` first. On macOS or Linux, once paired,
`bash setup.sh --tv <ip:port>` updates without asking anything (it skips the backup).

Running a script straight from the internet means trusting it: you can download and read
[setup.sh](setup.sh) or [setup.ps1](setup.ps1) first.

### With or without Home Assistant

The script asks, for a new setup. [Home Assistant](https://www.home-assistant.io) is a free smart home
server; Lintel works either way.

| | With | Without |
| --- | --- | --- |
| Weather, calendar, apps, now playing | Yes | Yes |
| Camera pictures and full screen | Yes | Yes |
| Heating on the home screen | Yes | [tado](#heating-straight-from-tado) or [Nest](#google-nest-thermostat-experimental) only |
| Changing the temperature | Yes | No |
| Next scheduled temperature (tado) | Yes | No |
| Vacuum, lights, plugs, switches and fans | Yes | No |
| Doorbell and motion pop-ups | Yes | No |
| Quicker, lighter camera thumbnails | Yes | No |
| Cameras picked from a list, with no links | Yes | No |

With it you need a server the TV can reach and a token. Without it, tado allows about 100 requests a
day, so readings are less frequent, and Google Nest is experimental and needs your own Google
developer project.

## Checking a download

Releases can't be altered once published, and every APK is signed with the same key. Its
certificate's SHA-256 fingerprint is:

    968e4cb1a2a7f0c2831ac7c7f014c34a99d87559e0bc61ff30a6a5aad8943a39

The setup scripts refuse a downloaded APK that isn't signed with it. To check one yourself:

    apksigner verify --print-certs lintel.apk

This protects against a swapped APK, not against someone who can change the setup script itself.

## Back up and restore

The setup scripts back up before changing anything, into `lintel-backup-<date>/` in the
folder you run them from: the TV settings they touch (as ready-to-run commands in `restore.txt`),
the list of installed apps, the previous version of Lintel, and your `config.json`.

**That folder can contain your tokens and private links.** Don't share or sync it (Windows doesn't
restrict who on the PC can read it), and delete backups you no longer need. What can't be saved is data inside the app, such as "Continue watching"
and your favourites (see below).

To back up by hand before installing:

    adb connect <tv-ip:port>
    adb shell settings get secure enabled_accessibility_services
    adb shell settings get secure accessibility_enabled
    adb shell settings get secure enabled_notification_listeners
    adb shell settings get secure screensaver_enabled
    adb shell settings get system screen_off_timeout
    adb shell pm list packages > packages.txt
    adb shell pm path io.github.darksn0ww.lintel        # if already installed, then:
    adb pull <the path it printed> previous-app.apk

Note each value, and keep a copy of your `config.json`.

To go back to how the TV was:

    adb uninstall io.github.darksn0ww.lintel
    adb shell settings put <secure|system> <name> '<old value>'
    adb shell settings delete <secure|system> <name>     # if the old value was "null"

Uninstalling alone brings back Google TV's home screen. To return to an older version of Lintel,
uninstall, then `adb install previous-app.apk`.

## Install a release by hand

You need [`adb`](https://developer.android.com/tools/releases/platform-tools) on a Mac or Linux computer.

1. Download `lintel.apk`, `setup.sh` and `config.example.json` from the
   [latest release](../../releases/latest).
2. On the TV, turn on Developer options and Wireless debugging, then `adb pair` and `adb connect`.
3. Copy `config.example.json` to `config.json`, edit it, and run:

       bash setup.sh --tv <tv-ip:port> --apk lintel.apk --config config.json

To update, run the same command with the new APK and leave out `--config`.
This switches on an accessibility service (see [Permissions](#permissions)).

## Requirements to build from source

- A Google TV / Android TV device (Android 9 or later) with Wireless debugging
- JDK 17, the Android SDK (platform 35) and `adb`. `deploy.sh` is written for zsh.

## Build and install

1. Tell Gradle where the SDK is: set `ANDROID_HOME`, or add `sdk.dir=...` to `local.properties`.
2. On the TV, enable Developer options and Wireless debugging, then `adb pair` and `adb connect`.
3. Copy the example settings, edit them, and deploy:

       cp config.example.json config.json
       ./deploy.sh <tv-ip:port> --config config.json

4. For "Continue watching" (optional), allow notification access once:

       adb shell cmd notification allow_listener io.github.darksn0ww.lintel/io.github.darksn0ww.lintel.MediaListener

Builds are signed with your local Android debug key. Updating an installed app from another
computer needs the same key.

## Settings

`config.json` is imported into the app's private storage and is git-ignored. **Never commit it**:
it holds your API key and private links. If a new file can't be read, the TV keeps the old
settings and says so on screen. [config.example.json](config.example.json) shows every key.

| Key | Meaning |
| --- | --- |
| `place`, `latitude`, `longitude` | Weather location |
| `location` | `"auto"` finds the location from your internet connection instead (via [geojs.io](https://www.geojs.io), which sees your public IP address) |
| `unsplashKey` | [Unsplash access key](https://unsplash.com/developers); without it you get a plain background |
| `unsplashQueries`, `wallpaperMinutes` | Photo categories or search words, and how often the picture changes |
| `unsplashMix` | `true` to mix up to five categories in each batch of 30 photos (one request each). Otherwise each batch is one category |
| `wallpaper` | Your own picture instead: a web link, or `"file"` for a `wallpaper.img` next to `config.json` (the setup script handles this) |
| `calendars` | `webcal://` or `https://` .ics links; without any, the widget shows this month |
| `cameras` | `name`, and either `entity` (a Home Assistant camera) or `url` (RTSP), with optional `hd` and `entity`. See [Cameras](#cameras) |
| `snapshotSeconds` | How often camera stills refresh (default 15) |
| `favourites`, `hidden` | Package names to pin or hide |
| `layout` | [Which widgets and rows show](#layout), and in what order |
| `nowPlaying` | `"widget"` (default): takes the calendar's place while something plays, and for 5 minutes after a pause. `"row"`: a row of its own |
| `musicScreen`, `musicScreenStatus` | The [music screen](#music-screen) and what it shows (off by default) |
| `twelveHourClock` | `true` for a 12-hour clock (default 24-hour) |
| `webArtwork` | `true` to find pictures for "Continue watching" cards without one (Plex's, for example). Sends the show or film's name to [TVmaze](https://www.tvmaze.com) or Wikipedia, which also see your IP address. Off by default |
| `homeAssistant` | Heating and the smart home panel through [Home Assistant](#heating-from-home-assistant) |
| `alerts` | [Camera pop-ups](#camera-pop-ups) |
| `tado`, `tadoZone` | Or ask [tado](#heating-straight-from-tado) directly, and which room |
| `nest` | Or ask [Google Nest](#google-nest-thermostat-experimental) directly; written by the setup script |
| `updateCheck` | `false` stops the check for a newer release (on by default) |
| `autoUpdate` | `true` installs new releases by itself ([Updates](#updates); off by default) |

Most of these can also be changed [from your phone](#settings-from-your-phone).

**Cameras:** UniFi Protect links (`rtsps://…:7441/…?enableSrtp`) are converted to Protect's plain
RTSP port 7447, so that video is unencrypted on your local network. Other links are used exactly
as written; the player supports `rtsp://` (including `user:password@`), not `rtsps://`.

### Favourites changed on the TV

When you rearrange favourites with hold-OK, the setup scripts copy the new list back into your
`config.json` the next time they install that file. To do only that, on macOS or Linux:

    bash setup.sh --tv <tv-ip:port> --config config.json --pull-favourites

If you have edited `favourites` in the file since changing them on the TV, the file wins.

## Choosing where heating comes from

| Source | Set | Needs Home Assistant? | Tried on real hardware? |
| --- | --- | --- | --- |
| HomeKit thermostats | `homeAssistant.climate` | Yes, with its **HomeKit Device** integration | With a tado° thermostat only |
| Hive and other thermostats | `homeAssistant.climate` | Yes | No (covered by tests) |
| tado° directly | `"tado": true` | No | Not since it was last reworked |
| Google Nest directly | `nest` | No, but needs your own Google Device Access project (one-off US$5) | No |

Lintel doesn't speak HomeKit itself: Home Assistant does, and Lintel reads from
Home Assistant. Going through Home Assistant also gives the smart home panel.

Direct tado° is subject to tado's limit of 100 API requests a day without a subscription. Each
refresh uses one request, spread out to fit, so readings are less frequent than through HomeKit.

If more than one source is set, Home Assistant wins, then Nest, then tado°. Only that one is
contacted.

## Heating straight from tado

Set `"tado": true` (and `tadoZone` for a particular room), deploy, then select the heating card
and approve the code in your browser. Accounts without a subscription get few API requests a
day, shared by all your devices, so readings can be 30 minutes old or more. Don't run this
alongside Home Assistant's tado integration unless you have allowance to spare.

## Heating from Home Assistant

The heating card reads a Home Assistant `climate` entity over the
[REST API](https://developers.home-assistant.io/docs/api/rest/), once a minute while Lintel
is on screen. It reads any `climate` entity: HomeKit thermostats, Hive, tado° and others,
including ones that cool or hold a temperature range. It has been used with a tado° thermostat,
both through the cloud and through HomeKit; the other types are covered by tests only.

**Hive:** add Home Assistant's built-in Hive integration and use its `climate` entity. Lintel
has no direct Hive sign-in, as Hive offers no official API.

**tado limits its cloud API** (100 requests a day without a subscription). For live readings with
no limit, add the tado bridge with Home Assistant's **HomeKit Device** integration and use that
`climate` entity and its sensors.

1. In Home Assistant, add a user for the TV (**Settings > People**) with **Administrator** off.
2. Sign in as that user, open its profile, and under **Security > Long-lived access tokens**
   create a token. It is shown once.
3. Add this to your `config.json`:

       "homeAssistant": {
         "url": "http://HOME_ASSISTANT_IP:8123",
         "token": "LONG_LIVED_ACCESS_TOKEN",
         "climate": "climate.living_room",
         "temperature": "sensor.living_room_temperature",
         "humidity": "sensor.living_room_humidity",
         "name": "Living Room"
       }

   `url` and `climate` must match your setup (find entity IDs under **Developer tools > States**).
   `temperature`, `humidity` and `name` are optional.
4. Deploy with that `config.json`.

If the address, token or climate entity is missing, the card says "Home Assistant not configured".
If a read fails, it keeps the last values and marks them stale. "Updated" is when Home Assistant
last heard the value (`last_reported`, or `last_updated` on older versions), not when the TV
asked.

The token lives only in `config.json` (git-ignored) and the app's private storage; it is not built
into the APK. Anyone who has it can control your Home Assistant as that user, and over plain
`http` it crosses your network unencrypted.

### Smart home panel

Add any of these to `homeAssistant` and select the heating card (or, with no thermostat, the Smart
home card) to open a panel with your vacuum and on/off tiles for lights, plugs, switches and fans.
The button at its top makes it full screen; Back shrinks it again:

    "vacuum": "vacuum.robot",
    "battery": "sensor.robot_battery",
    "devices": [{"name": "Lamp", "entity": "light.lamp"}],
    "maps": ["image.robot_downstairs", "image.robot_upstairs"],
    "mapSelect": "select.robot_selected_map",
    "dockMap": "image.robot_downstairs",
    "care": [{"name": "Filter", "entity": "sensor.robot_filter_time_left"}]

`care` lists sensors shown on the full screen when there are no plugs or lights. `maps` shows the vacuum's map in the panel (the Roborock integration provides these `image`
entities). With `mapSelect`, the floor the vacuum has selected is shown.
If only one floor has a dock, set `dockMap` to that floor's map and it is shown whenever the vacuum is
docked. With a dock on each floor, leave `dockMap` out: the selected floor is shown.

**Changing the heating:** off unless you set `"heatingControl": true`. The panel then has warmer and
cooler buttons (half a degree each), which set the `climate` entity's target a moment after your last
press. Not offered while the heating is off or in a heat and cool range, or with tado or Nest read
directly.

**Emptying the dustbin (Roborock):** if the dock can empty the vacuum, a bin button appears with the
others. Nothing needs setting up, as long as Home Assistant still calls the switch
`switch.<vacuum>_dock_dust_emptying`. It works while the vacuum is docked; press again to stop.

**Cleaning chosen rooms (Roborock):** expand the panel and choose **Clean rooms…**. It lists the rooms
of the floor the vacuum has selected, and nothing starts until you press **Clean**. Name your rooms in
the Roborock app. If Home Assistant still shows them as "Room 16" and so on, so does Lintel.
It won't offer rooms while the vacuum is docked on one floor with another floor's map selected.

**What the TV can command:** only the entities listed in your settings (plus your vacuum's own
dustbin-emptying switch), and for on/off tiles only
`light`, `switch`, `fan` and `input_boolean` devices. That is a limit of the app, not of the
token, which can do whatever its Home Assistant user can.

### Next scheduled change (tado, experimental)

> **Experimental.** Tried with one tado V2/V3 setup; tado X is not supported.

Home Assistant's tado integration doesn't publish the schedule, so `tools/tado-schedule.py`
fetches it, at most once every 7 days (a few API calls the first time, then two a week).

1. Copy the script to `/config/tado_schedule/` on Home Assistant.
2. From a Home Assistant terminal, sign in once:
   `python3 /config/tado_schedule/tado-schedule.py login`
3. Add to `configuration.yaml`, then restart:

       command_line:
         - sensor:
             name: Tado living room schedule
             command: "python3 /config/tado_schedule/tado-schedule.py --zone 'Living Room'"
             value_template: "{{ value_json.fetched }}"
             json_attributes: [schedule, zone]
             scan_interval: 3600
             command_timeout: 30

   The hourly run only reads the script's cache until a week has passed.
4. Add `"schedule": "sensor.tado_living_room_schedule"` to `homeAssistant` in `config.json`.

After changing your schedule in tado, run the script with `--force` (and the same `--zone`).
The folder holds a tado sign-in and is included in Home Assistant backups: keep both private.

## Google Nest thermostat (experimental)

> **Untested on real hardware.** Written from Google's documentation; reports and fixes are welcome.

Shows current temperature, target and eco mode. It is read-only.

You need your own credentials:

1. Register for [Device Access](https://developers.google.com/nest/device-access/registration)
   with the Google account that owns the thermostat. Google charges a one-off US$5.
2. In [Google Cloud](https://console.cloud.google.com), create a project, enable the **Smart Device
   Management API**, and create an OAuth client of type **Web application** with the redirect URI
   `https://www.google.com`.
3. On the OAuth consent screen, add the `https://www.googleapis.com/auth/sdm.service` scope and
   **publish the app to production**. Left in testing, sign-ins can stop working after 7 days.
4. In the [Device Access console](https://console.nest.google.com/device-access), create a project
   using that OAuth client ID. Note the project ID.
5. Run the [setup script](#quick-setup), create new settings and choose **Google Nest**. It signs
   you in and writes the `nest` block. Add `nest.room` to choose between several thermostats.

See Google's [authorisation guide](https://developers.google.com/nest/device-access/authorize).
The secret and token are stored in `config.json` and the app's private storage: keep them private.

## Cameras

There are two ways to add a camera, and you can mix them.

| | From Home Assistant | By RTSP link |
| --- | --- | --- |
| You need | Home Assistant with the camera added to it | A camera or recorder that gives an RTSP link |
| On the TV | Pick it from a list; no links or camera passwords | Paste the link |
| Live video | A few seconds behind | Near enough instant |
| If Home Assistant is down | No pictures or video | Carries on |
| Encrypted | Only if your Home Assistant is on `https` | No |

**From Home Assistant**

1. Add the camera to Home Assistant with its integration (UniFi Protect, ONVIF, Generic Camera and
   so on) and check it plays live there.
2. Connect Lintel to [Home Assistant](#heating-from-home-assistant).
3. On your phone: **Settings from phone > Cameras > Add a camera from Home Assistant**. Or answer the
   camera question in the [setup script](#quick-setup). Or in `config.json`:

       "cameras": [{"name": "Garden", "entity": "camera.garden"}]

Where there are several entities for one camera, a lower resolution one is easier on the TV. If
Home Assistant shows a still but can't stream a camera, neither can Lintel.

The first time you open one in a while, Home Assistant takes about ten seconds to start the video;
Lintel shows the last still until then. Its **Preload camera stream** setting may shorten the wait.

**By RTSP link**

1. Find the camera's RTSP link (its app or manual will say; many need a separate camera account).
2. On your phone: **Settings from phone > Cameras > Add a camera by its link**. Or answer the camera
   questions in the setup script. Or in `config.json`:

       "cameras": [{"name": "Front", "url": "rtsp://user:password@192.168.1.20:554/stream2", "hd": "rtsp://user:password@192.168.1.20:554/stream1"}]

A password containing `/`, `?`, `#` or `%` must be percent-encoded. An `@` works typed
as it is or as `%40`.

### Camera pictures from Home Assistant

A camera added by link can also name its Home Assistant `entity`. Its tile is then a picture fetched
from Home Assistant, which is far less work for the TV than opening the video. If Home Assistant
can't supply one, the tile uses `url` as before. Full screen is live from the camera, and a pop-up
shows the picture at once, then switches to live video.

## Settings from your phone

Open **Settings from phone** in the Apps row and scan the code with a phone on the same Wi-Fi.

The first time, the page opens as a short **setup guide**: where you are, wallpaper, calendar, Home
Assistant, your home, cameras and layout. Every step can be skipped, each is saved as you go, and
**Run the setup guide** brings it back later. If you choose phone setup in the
[setup script](#quick-setup), it only asks about updates, permissions
and the screensaver.

- The TV serves the page only while that screen is open, and closes it after ten minutes without a save.
- Wallpaper photo categories are tick boxes, and you can add your own search words.
- Once Home Assistant is connected, lights, plugs and switches are listed for you to tick. A device's
  own settings (camera privacy, recording, child locks) are left out.
- The first time, the TV offers to set a four-digit PIN for this screen, or **Never ask**. It stops
  people in the room, not people on your network. Forgotten it?
  `adb shell am broadcast -n io.github.darksn0ww.lintel/.ResetPinReceiver`
- The code holds a one-off password. Without it nothing can be read or changed.
- Saved keys, tokens, calendar links and camera links are never sent to the phone: leave a box blank
  to keep what is saved. Changing the Home Assistant address means typing the token again.
- **The connection is not encrypted.** Someone able to watch your network traffic could read what you
  type, and the one-off password. Use it only on a network you trust.
- The setup script's `--config` replaces everything, including changes made from your phone.

## Music screen

`"musicScreen": true` (or tick it on the phone settings page). While something is playing and
Lintel is on screen, Google's screensaver is held off, and after two minutes without the remote a
dim screen shows the album art, clock, date and weather. Play, pause, skip and volume buttons work
without waking it; any other button returns to the home screen. It ends about half a minute after the
music stops, and the screensaver then works as usual.

`musicScreenStatus` lists what else to show on it: `"heating"`, `"vacuum"`, and the entity ID of any
light or plug in your `devices`, for example `["heating", "light.lamp"]`. Each gets its own line, and
it only reads them. The phone settings page has a tick box for each.

It exists because Google's screensaver needs so much memory that a TV with little of it can close the
music app to make room. It doesn't help while another app is on screen. It needs notification access.

## Camera pop-ups

When your doorbell is pressed, its camera appears in the top corner for a while. **Back** closes it.
On your phone this is under **Doorbell pop-ups**, or in `config.json`:

```json
"alerts": [{"entity": "event.front_door_doorbell", "camera": "Front", "name": "Doorbell", "seconds": 30}]
```

Use the doorbell's own `event` or `binary_sensor` entity. **Motion is off unless you ask for it:**
tick **Also pop up for motion**, or add `"motion": "binary_sensor.front_door_person_detected"` (any
motion or person sensor). A motion pop-up never replaces one already showing. `entity` can be
anything that turns on, if you want a pop-up for something else.

A camera [from Home Assistant](#cameras) shows still pictures for the first ten seconds or so, then
live video, so give it 30 seconds or more.

`camera` is a name from `cameras`. This needs `homeAssistant` with an address and token, the sensor
(from whichever Home Assistant integration your doorbell or camera uses) and Lintel's Home button
switched on, as that is what draws the pop-up. It is checked every couple of seconds while the screen is on. To try one:

```bash
adb shell am broadcast -n io.github.darksn0ww.lintel/.TestAlertReceiver --es camera Front
```

Some TVs can't decode a camera while playing something else, and then only the title appears.

## Layout

```json
"layout": {"widgets": ["clock", "weather", "calendar"], "rows": ["favourites", "playing", "cameras", "apps"]}
```

Widgets: `clock`, `weather`, `heating`, `calendar`. Rows: `favourites`, `playing`, `recent`, `cameras`,
`inputs`, `apps`. They show in the order given, and anything left out is hidden.

## Updates

Once a day (every six hours with `autoUpdate`) Lintel asks GitHub which release is latest. If it is
newer than the one installed, a notice shows above the widgets and an **Update** tile appears in the
Apps row. GitHub sees your public IP address, as with any
visit; set `"updateCheck": false` to turn this off. By default nothing is downloaded or
installed unless you ask: choose **Update** in the Apps row, and Android may ask you to confirm.
The first time, it also asks for permission to install apps.

### Automatic updates (optional)

With `"autoUpdate": true` (the setup script asks) Lintel downloads a newer release and
installs it two minutes into the screensaver, without a prompt. It needs `updateCheck` left on,
Android 12 or later, and your permission to install apps: say yes when the setup script asks, or open the TV's
"install unknown apps" screen from Lintel's own prompt. Android and Lintel both
refuse an update that isn't signed with the same key as the installed app.

A bad release would install itself too, and going back means uninstalling.

**TCL TVs** block apps from starting themselves, so after a restart the Home button is off until
something switches it back on: run the [watchdog](watchdog/). Allowing Lintel's `AUTO_START`
permission (the setup script and the watchdog both do) lets it come back after its own updates, but
the TV withdraws it at every restart. A Google TV Streamer needs none of this.

## Permissions

The setup script asks for each of these, one at a time, and finishes the step by showing what the TV
really allows.

| Permission | Why |
| --- | --- |
| Accessibility service (the Home button) | Catches the Home button, presses "Start now" after you select the clock, and draws camera pop-ups. Android sends it all remote key presses; it acts only on Home (except over the screensaver) and on Back while a camera pop-up is showing, and passes every other key through, noting only that the remote was used so it can call off a pending "Start now" or update. |
| Install apps (optional) | Lets Lintel install its own signed updates, from the **Update** tile or by itself. |
| Notification access (optional) | Reads what is playing, for "Continue watching", "Now playing" and the music screen. It opts out of receiving notifications. |
| `AUTO_START` (TCL only, optional) | Lets Lintel come back after its own updates, until the TV next restarts. |

## Bug reports

If something isn't working, the TV can tell us what happened without anyone needing adb:

1. On the TV, choose **Settings from phone** and scan the code.
2. Open **Report a problem** at the bottom of the page.
3. Say what went wrong, choose **Copy report**, then paste it into a
   [new issue](https://github.com/darksn0ww/lintel/issues/new).

Nothing is sent by itself. The report has the TV model and Android version, which permissions are
on, how many of each thing is set up, whether each connection last worked, why Android recently
closed Lintel, where it last crashed, and a short log of changes. It leaves out names, addresses,
links, keys and tokens, but read it before posting: issues are public. If Lintel won't open at all,
there is no report to make, so describe what you see instead.

## Security

Lintel was designed and built by Charlie, with help from AI (Claude). It has had AI code reviews and has automated tests, but **no
independent human security audit**. The code is all here, so you don't have to take this list on
trust.

### What leaves your TV

There is no Lintel server, and no analytics, advertising or telemetry. [Bug reports](#bug-reports)
are never automatic: nothing goes anywhere unless you copy a report and post it yourself, and it
contains no personal data. The app connects to:

| Where | When | What it is told |
| --- | --- | --- |
| GitHub | Update checks (on unless you turn them off) and updates | Nothing beyond an ordinary request |
| Open-Meteo | Weather | Your latitude and longitude |
| geojs.io | Only with automatic location | Your IP address, to estimate where you are |
| Unsplash | Only with your own key | Your key and photo search words |
| TVmaze and Wikipedia | Only with web artwork turned on | The title of a show missing a picture |
| tado, Google Nest | Only if you sign in to them | Your sign-in token and heating requests |
| Links you or your apps provide | Home Assistant, cameras, calendars, your own wallpaper, album art | What that link and sign-in need |

The setup scripts and the phone page also use Open-Meteo to look up a town you type, and Google's download site if
`adb` is missing.

### The app and its updates

- Releases can't be altered once published, and the main branch can't be rewritten or deleted.
- Every APK is signed with one key. The setup scripts check the [signature](#checking-a-download) and
  checksum before installing.
- The app only installs an update from this repository's releases that has the same app ID, the
  expected version and the same signing key. Android checks the signature again.
- No web view, no downloaded code and no shell commands. HTTPS certificate checks are Android's own,
  unchanged.

### Your tokens and links

- Keys, tokens, calendar links and camera passwords are never built into the app. They are kept in
  its private storage on the TV.
- Cloud backup and device-to-device transfer are turned off for all of it.
- The phone page never receives a saved secret; it is only told that one exists.
- Changing the Home Assistant address means typing the token again, so a saved token isn't sent
  somewhere new.
- Lintel's own log lines contain no tokens, links or titles.
- [Bug reports](#bug-reports) are made only when you ask, read by you first, and never sent by the
  app. Error messages are left out of them, since those can quote links.

### Permissions and access

- The accessibility service **can't read what is on screen**. See [Permissions](#permissions) for
  what it does with remote key presses.
- Notification access is used only to find what is playing, and opts out of receiving notifications.
- The services other parts of Android can reach require system-only permissions. The commands that
  reset the PIN, test a pop-up or announce a watchdog repair can only be sent by the system or adb.

### Settings from your phone

- The TV runs this page only while its screen is open, and closes it after ten minutes without a save.
- It answers home-network addresses only.
- Reading or saving settings needs a random one-off 128-bit code from the QR code. Twenty wrong
  codes lock it.
- Requests must name the TV's own address, are limited in size, time and number, and the page is
  served with a strict content security policy and no caching.
- An optional four-digit PIN guards the screen, with a one-minute wait after five wrong tries.

### Smart home controls

- Lights, switches, fans and toggles can only be switched if you added them to Lintel. The one
  exception is the dustbin-emptying switch belonging to a vacuum you added.
- Changing the heating is off until you turn it on, and stays within the thermostat's range.
- Entity names are checked before being used in a request to Home Assistant.

### Where to take care

- **The phone page is plain HTTP.** Someone able to watch your network while you use it could read
  the code and anything you type.
- Home Assistant over `http://` isn't encrypted, and neither is video from a camera added by link. Some of this you
  can change: see [encryption on your network](#encryption-on-your-network).
- An accessibility service is a powerful permission: Android sends it every remote key press.
- The PIN keeps people in the room out. It is not protection against anyone who can read the TV's
  files.
- Anyone holding the remote can use the cameras and controls you have added.
- On Android 9 and 10 (including Fire OS 7), another app with storage permission could place a
  settings file where Lintel imports it from.
- **Turn debugging off after setup.** If you run the [watchdog](watchdog/), debugging stays on and
  the key in its volume can control the TV, so protect that machine.
- The setup scripts back up first and ask before each permission. Piping a script from the internet
  means trusting it: download and read it first if you prefer.
- For Home Assistant, make a separate non-administrator user for the TV.

### Encryption on your network

| Connection | Can it be encrypted? | How |
| --- | --- | --- |
| Home Assistant, including camera pictures taken from it | **Yes, today** | Give Lintel an `https://` address with a publicly trusted certificate, for example your own domain through a reverse proxy, or Home Assistant Cloud. A self-signed certificate won't work. |
| Video from a camera added by link | No | Lintel doesn't encrypt it, even from an `rtsps://` link, and UniFi Protect's usual link is switched to plain RTSP. |
| Video from a Home Assistant camera | **Yes, today** | It follows your Home Assistant address, so it is encrypted if that is `https`. |
| Settings from your phone | No | Only use it on a network you trust. |

### Reporting a problem

Found a security hole? Please [report it privately](https://github.com/darksn0ww/lintel/security/advisories/new)
rather than opening a public issue. Leave tokens, camera links and calendar links out of the report.

## Known limits

- Some TVs (TCL, for one) block auto-start, so after a restart Google TV's home returns. Run the
  [watchdog](watchdog/), or `bash setup.sh --tv <tv-ip:port> --enable-only`.
- The [phone settings](#settings-from-your-phone) page is not encrypted.
- "Continue watching" only knows what apps report. Some give no artwork or episode number, and
  selecting a card opens the app, not the episode.
- Some TVs can't play camera video over another app, so a pop-up there may show only a still picture
  or its title.
- Untested: [Fire TV](#supported-devices), Google Nest and tado X. The Windows setup script has been tested on Windows.

## Extras

- [Debloating a TCL Google TV](docs/debloat-tcl.md)

## Credits

Optional "Continue watching" artwork: TV data and images from [TVmaze](https://www.tvmaze.com)
(CC BY-SA); film images from [Wikipedia](https://www.wikipedia.org) pages, which belong to their owners.

Weather data by [Open-Meteo](https://open-meteo.com) (CC BY 4.0). Photos from
[Unsplash](https://unsplash.com). Font: [Inter](https://github.com/rsms/inter), under the
[SIL Open Font License](licenses/Inter-OFL.txt).

Not affiliated with Google, Apple, Amazon, TCL, Ubiquiti, Roborock, Plex, Spotify, Home Assistant,
tado° or Unsplash.

## Licence

[MIT](LICENSE)
