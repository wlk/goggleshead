# Goggles Head Tracking for Minecraft

[![Download on Modrinth](https://img.shields.io/badge/Modrinth-Download-00AF5C?style=for-the-badge&logo=modrinth&logoColor=white)](https://modrinth.com/mod/goggleshead)

**Download: <https://modrinth.com/mod/goggleshead>** (Fabric and NeoForge)

![Goggles Head Tracking: look around by turning your head, with any opentrack UDP tracker.](docs/images/promo.png)

A client-side mod for **Minecraft Java Edition 26.4** on [Fabric](https://fabricmc.net/) and
[NeoForge](https://neoforged.net/) that lets you look around by turning your head.

It works with **any head tracker that speaks the [opentrack](https://github.com/opentrack/opentrack)
"UDP over network" protocol**: FPV or VR goggles with head tracking, opentrack itself (webcam face
tracking, IMU sensors, phone apps, ...), or any program that sends opentrack UDP packets. DJI
Goggles 3 are one example; nothing in the mod is specific to them.

## Supported trackers

The mod listens for opentrack UDP packets on `127.0.0.1:4242` (opentrack's default; the address
and port can be changed in the settings) and turns the player's view, or only the camera, by the
same amount your head turns. Each packet is 48 bytes: six little-endian doubles `x, y, z, yaw,
pitch, roll` with angles in degrees. Only the orientation is used; position values are ignored.

| Tracker | Setup |
|---|---|
| **Any opentrack-compatible tracker** | Send opentrack UDP to `127.0.0.1:4242`, or set the mod's port to where your tracker sends. |
| [opentrack](https://github.com/opentrack/opentrack) (any input: webcam face tracking, IMU, phone, ...) | Output *UDP over network*, remote IP `127.0.0.1`, port `4242`. |
| **Example: DJI Goggles 3** with [shramko-goggles-link](https://github.com/AndriiShramko/shramko-goggles-link) | Nothing to configure: it mirrors your screen into the goggles over USB and sends the goggles' head orientation to `127.0.0.1:4242`. |

```
head tracker --UDP 127.0.0.1:4242 (opentrack protocol)--> Minecraft + this mod

e.g. DJI Goggles 3 --USB--> shramko-goggles-link --UDP 127.0.0.1:4242--> Minecraft + this mod
           ^                         |
           +------ screen mirror ----+
```

No opentrack installation is needed when your tracker already sends opentrack UDP. How
shramko-goggles-link produces the data for DJI Goggles 3 is documented in detail in
[docs/PROTOCOL.md](docs/PROTOCOL.md).

## Features

- **Player mode** (default): turning your head turns the player. Aim, crosshair, block targeting and
  walking direction follow your head. The mouse keeps working on top of it.
- **Camera mode**: head movement only rotates the first-person camera ("free look"); aim and
  walking direction stay with the mouse.
- **Per-axis mapping**: choose which head axis drives each view axis (yaw, pitch, roll) or turn it
  off, invert it, scale it, and limit how far it may go. Useful for sideways-mounted trackers or to
  keep the view within a range.
- Optional **roll**: tilting your head tilts the view.
- **Settings screen** (MidnightLib), reachable from the mod list ([Mod Menu](https://modrinth.com/mod/modmenu)
  on Fabric, *Mods* on NeoForge), the MidnightLib button in *Options*, or a key. Changes apply
  immediately, including the UDP port.
- **English and Polish**: menus, keys and messages follow the game language (*Options → Language*);
  English is used for every other language.
- Smooth at any frame rate: the pose is applied every rendered frame (whatever rate the tracker
  sends; DJI Goggles 3 send 100 Hz), with optional frame-rate independent smoothing.
- **Recentre** key: whatever direction you face becomes "straight ahead"; the view does not jump.
- Full turns on a swivel chair keep turning the player instead of snapping back at 180 degrees.
- Looking further up or down than Minecraft's 90 degree limit does not shift your view: when your
  head comes back, the player comes back to where they were.
- **Mod on/off switch** in the settings: switched off, the mod can stay installed but does
  nothing at all (no network port, no view or player changes, its recentre and toggle keys do
  nothing) until you switch it back on.
- Safe defaults: listens on loopback only, ignores malformed packets, stops applying the head pose
  half a second after packets stop, and never crashes the game over a bad config file.

## Requirements

| What | Version |
|---|---|
| Minecraft Java Edition | 26.4 |
| Mod loader | **either** [Fabric Loader](https://fabricmc.net/use/installer/) 0.20.1 or newer with [Fabric API](https://modrinth.com/mod/fabric-api) for 26.4, **or** [NeoForge](https://neoforged.net/) 26.4.0.34-beta or newer |
| [MidnightLib](https://modrinth.com/mod/midnightlib) | 1.10.0 or newer for 26.4, matching your loader (stores the config and draws the settings screen) |
| [Mod Menu](https://modrinth.com/mod/modmenu) | Fabric only, optional: adds a *Configure* button to the mod list (NeoForge has one built in) |
| Java | 25 (bundled with the official launcher for Minecraft 26.x) |
| Head tracker | Anything that sends opentrack UDP packets, see [Supported trackers](#supported-trackers). For example DJI Goggles 3 with [shramko-goggles-link](https://github.com/AndriiShramko/shramko-goggles-link) (Windows installer, or its macOS / Linux ports; its launchers always enable head tracking). |

## Install

1. Install a loader for Minecraft 26.4: the [Fabric installer](https://fabricmc.net/use/installer/)
   or the [NeoForge installer](https://neoforged.net/).
2. Download the file for your loader from [Modrinth](https://modrinth.com/mod/goggleshead) (or
   [build it](#building-from-source)) and put it into your `mods` folder together with its
   dependencies. Launchers that install from Modrinth pull them in automatically.
   - Fabric: `goggleshead-fabric-<version>.jar`, [Fabric API](https://modrinth.com/mod/fabric-api),
     [MidnightLib](https://modrinth.com/mod/midnightlib) (Fabric build), optionally
     [Mod Menu](https://modrinth.com/mod/modmenu)
   - NeoForge: `goggleshead-neoforge-<version>.jar`, [MidnightLib](https://modrinth.com/mod/midnightlib)
     (NeoForge build)

   The `mods` folder is in your Minecraft folder:
   - Windows: `%APPDATA%\.minecraft\mods`
   - macOS: `~/Library/Application Support/minecraft/mods`
   - Linux: `~/.minecraft/mods`
3. Start Minecraft with the Fabric or NeoForge profile.

## Use

1. Start your head tracker so it sends opentrack UDP (for DJI Goggles 3: connect the goggles and
   start shramko-goggles-link so your screen shows in the goggles).
2. Start Minecraft and join a world.
3. Look straight at the screen and press **R** (recentre). Turn your head: the view follows.

| Key (default) | Action |
|---|---|
| `R` | Recentre: current head direction becomes straight ahead |
| `H` | Toggle head tracking on/off (saved to the config) |
| *unbound* | Open the settings screen |
| *unbound* | Reload `config/goggleshead.json` after editing it by hand |

All keys can be changed in *Options → Controls → Key Binds → Goggles Head Tracking*. Each key
shows a status line above the hotbar, for example `Head tracking: ON (UDP 127.0.0.1:4242)` or
`waiting for head tracking data` when no packets arrive.

### Try it without a tracker

```bash
python3 tools/fake_goggles.py                       # slow left-right head sweep at 100 Hz
python3 tools/fake_goggles.py --pattern nod         # look up and down
python3 tools/fake_goggles.py --pattern roll        # tilt (set Roll > Tilt driven by > Head roll)
python3 tools/fake_goggles.py --pattern still --yaw 30 --pitch 10
```

It sends standard opentrack UDP packets, exactly like shramko-goggles-link does. Python 3.9+,
standard library only.

## Configuration

Open the settings screen from the mod list (*Mods → Goggles Head Tracking → Configure* with Mod
Menu on Fabric, *Mods → Goggles Head Tracking → Config* on NeoForge), from the MidnightLib button in
*Options*, or with the *Open settings* key. *Done* saves and applies the
settings immediately; the view is recentred on your current head direction.

| General | Yaw (Pitch and Roll look the same) |
|---|---|
| ![General settings: mod on/off, head tracking on/off, mode, listen address, UDP port, smoothing, timeout](docs/images/settings-general.png) | ![Yaw settings: source axis, invert, scale, left and right limits](docs/images/settings-yaw.png) |

With the game set to Polish, the same screen is in Polish:

![General settings in Polish](docs/images/settings-general-pl.png)

The settings live in `config/goggleshead.json` (inside your Minecraft folder), created on first
start. You can also edit the file and press your *Reload config file* key. Invalid values are
replaced with defaults, written back, and reported in the game log. A file that cannot be read at
all is first copied to `goggleshead.json.bak`, so hand edits are never lost.

**General**

| Key | Default | Range | Meaning |
|---|---|---|---|
| `modEnabled` | `true` | | Master switch. `false`: the mod does nothing at all: it closes its UDP port, never changes the view or the player, and the recentre and toggle keys do nothing. Switch it back on in the settings screen. |
| `enabled` | `true` | | Pause/resume head tracking (also the `H` key); the mod keeps its UDP port open |
| `mode` | `PLAYER` | `PLAYER`, `CAMERA` | See [Features](#features) |
| `bindAddress` | `127.0.0.1` | IP address | Address to listen on (IP only, no host names). Keep loopback: any other address lets every device on your network move your view, and is logged as a warning. |
| `port` | `4242` | 1-65535 | UDP port your tracker sends to (opentrack's default is 4242; shramko-goggles-link: `--opentrack-port`) |
| `smoothingMs` | `10` | 0-1000 | Smoothing time constant; `0` = raw (lowest latency), higher = steadier but laggier |
| `timeoutMs` | `500` | 50-60000 | Stop applying the pose after this long without packets |

**Per axis** (`yaw…`, `pitch…`, `roll…`; one tab each in the settings screen)

| Key | Default | Range | Meaning |
|---|---|---|---|
| `<axis>Source` | yaw: `YAW`, pitch: `PITCH`, roll: `NONE` | `YAW`, `PITCH`, `ROLL`, `NONE` | Which head axis drives this view axis. `NONE` turns the axis off. Swap sources for a tracker mounted sideways. |
| `<axis>Invert` | `false` | | Flip the direction |
| `<axis>Scale` | `1.0` | 0-10 | Degrees in game per degree of head movement. `2.0` lets you look behind you with a 90 degree head turn. |
| `<axis>Min`, `<axis>Max` | yaw/roll `-180`/`180`, pitch `-90`/`90` | within that range, must include 0 | How far the head may move the view from straight ahead, after scale and invert (negative = left/down, positive = right/up). For yaw, the full range means unlimited: full turns on a swivel chair keep turning the player. |

### Checking axis directions

The mod expects opentrack's convention: yaw > 0 = right, pitch > 0 = up, roll > 0 = right
shoulder. Trackers differ (shramko-goggles-link, for example, marks its signs as not yet verified
on real DJI Goggles 3). To check yours, close Minecraft and run:

```bash
python3 tools/pose_monitor.py
```

Turn right: yaw should grow. Look up: pitch should grow. Tilt right: roll should grow. Otherwise
switch on *Invert* for that axis. The monitor also shows the packet rate (expect about 100 Hz).

### Using opentrack at the same time

Only one program can listen on UDP 4242. To keep opentrack's curves and filters, chain them:
opentrack input *UDP over network* on port 4242, output *UDP over network* to `127.0.0.1:4243`,
and set the port to 4243 in the settings.

## Troubleshooting

| Status message / symptom | Cause and fix |
|---|---|
| `cannot listen (... Address already in use)` | Another program owns the port, usually opentrack or `tools/pose_monitor.py`. Close it, or change the port (see chaining above). |
| `waiting for head tracking data on UDP 127.0.0.1:4242` | No packets. Check that your tracker is running and sends opentrack UDP to this address and port (for DJI Goggles 3: that shramko-goggles-link is streaming); run `tools/pose_monitor.py` with Minecraft closed to see whether packets arrive. |
| View drifts slowly | IMU trackers (such as goggles) drift. Press `R` to recentre. |
| View moves the wrong way | Switch on *Invert* for that axis in the settings. |
| Turning your head moves the wrong axis | Change *driven by* in the axis tabs (for example yaw driven by head roll). |
| View jitters | Raise `smoothingMs` (e.g. 25). |
| Head movement ignored in menus | By design: the player is only turned while playing (no screen open, not paused). |

## Building from source

Prerequisites: **JDK 25** (for example [Temurin](https://adoptium.net/) or `sdk install java 25-tem`)
and Git. Gradle is not needed: the wrapper (`./gradlew`) downloads it. Started from
an older JDK (17 or newer), Gradle still runs the build on JDK 25 and downloads one if none is
installed (`gradle/gradle-daemon-jvm.properties`). Fabric Loom and NeoForge's ModDevGradle
download Minecraft and libraries on the first build (a few GB, cached in `~/.gradle`); NeoForge's
tooling also needs a Java 21 runtime, which Gradle downloads by itself.

```bash
git clone <this repository> minecraft-head-tracking
cd minecraft-head-tracking
./gradlew build            # Windows: gradlew.bat build
```

One build produces both mods: `fabric/build/libs/goggleshead-fabric-<version>.jar` and
`neoforge/build/libs/goggleshead-neoforge-<version>.jar` (the `-sources.jar` files are not needed
to play). `build` compiles with Error Prone, runs all unit/integration tests, and enforces
coverage, Checkstyle, PMD, SpotBugs and formatting.

Run a development client with the mod and MidnightLib (plus Mod Menu on Fabric) loaded:

```bash
./gradlew :fabric:runClient
./gradlew :neoforge:runClient
```

IntelliJ IDEA: *File → Open* the project folder; Loom and ModDevGradle generate run
configurations. Minecraft 26.4 is not obfuscated, so the game's classes have their real names.

### Quality tooling

| Command | What it does | Report |
|---|---|---|
| `./gradlew test` | JUnit 6 unit tests plus UDP integration tests on real loopback sockets; checks that every translation has exactly the English keys and placeholders | `common/build/reports/tests/test/` |
| `./gradlew :common:jacocoTestReport` | Line/branch coverage of the core package (build fails below 80%) | `common/build/reports/jacoco/test/html/` |
| `./gradlew :common:pitest` | PIT mutation testing of the core package (fails below 90% mutation score) | `common/build/reports/pitest/` |
| `./gradlew :fabric:runClientGameTest` | End-to-end test in a real Fabric client (see below) | `fabric/build/run/clientGameTest/` (log, screenshots) |
| `./gradlew :neoforge:runE2e` | The same end-to-end test in a real NeoForge client | `neoforge/run/e2e/` (log, screenshots) |
| `./gradlew checkstyleMain pmdMain spotbugsMain` | Static analysis (also part of `build`) | `<module>/build/reports/{checkstyle,pmd,spotbugs}/` |
| `./gradlew spotlessApply` | Formats Java (tabs, import order, unused imports), Gradle, JSON, Markdown and Python files | |
| `./gradlew dependencyUpdates` | Lists newer versions of Gradle and of the libraries, tools and plugins in `gradle/libs.versions.toml`, except the plugins `build-logic` applies (see [Keeping dependencies up to date](#keeping-dependencies-up-to-date)) | console |
| Error Prone | Runs inside every `compileJava`; warnings fail the build | compiler output |

The end-to-end test is shared by both loaders (`common/src/e2e/`): a fake tracker streams opentrack
UDP while the test opens the settings screen through the loader's mod list, switches the game to
Polish and back, and checks player and camera rotation (also lying in a bed), recentring, the
toggle key, per-axis limits and sources, roll and restarting the listener on a new port. Each run
opens a game window for about a minute; on headless Linux use `xvfb-run`.

Rule files live in `config/` (`checkstyle/checkstyle.xml`, `pmd/ruleset.xml`,
`spotbugs/exclude.xml`); tool versions are in `gradle/libs.versions.toml`.

### Project layout

Everything that does not depend on the loader lives once in `common`; each loader module adds
only its entrypoint and how it hooks into the camera. Gradle compiles the common sources and
resources into each loader's jar, so players install a single file.

```
common/          Shared code, compiled against vanilla Minecraft
  src/main/java/dev/langiewicz/goggleshead/
    core/        Minecraft-independent logic: opentrack packet parser, UDP listener thread,
                 pose pipeline (centre, unwrap, per-axis source/invert/scale/limits, smoothing,
                 timeout), config validation, view angle maths
    client/      GogglesHead facade (called by both loaders), per-frame controller, MidnightLib
                 config (GogglesHeadConfig), key mappings, status messages
    mixin/       MouseHandlerMixin (per-frame player turn), used on both loaders
  src/main/resources/assets/goggleshead/
                 icon.png, lang/en_us.json (default), lang/pl_pl.json
  src/test/      JUnit tests
  src/e2e/       End-to-end scenario shared by both loaders (GameDriver, FakeTracker, Bedtime)
fabric/          Fabric entrypoint, Mod Menu integration, CameraMixin (camera offset and roll),
                 client game test running the shared scenario
neoforge/        NeoForge entrypoint (config screen in the mods list), CameraMixin (camera offset
                 and roll), test mod running the shared scenario
build-logic/     Gradle convention plugins: Java tooling, and packaging common into loader jars
tools/           fake_goggles.py (sender for testing), pose_monitor.py (inspect live packets),
                 opentrack_udp.py (packet format and helpers both use),
                 make_icon.py (draws icon.png), make_promo.py (draws the promo banner),
                 pixel_font.py (5x7 pixel font for the banner)
docs/PROTOCOL.md The opentrack UDP format, and how shramko-goggles-link produces it for DJI Goggles 3
docs/images/     README images: promo.png and icon.png (from the scripts) and settings screenshots
                 (from the end-to-end test)
config/          Checkstyle, PMD and SpotBugs rules
```

### Icon, promo banner and screenshots

<img src="docs/images/icon.png" alt="Mod icon: a pixel-art grass block wearing FPV goggles" width="128" align="right">

The icon and the promo banner are drawn by scripts (standard library only), so they can be
changed and regenerated. The banner is 1280x640, the size GitHub uses for a repository's social
preview (*Settings → Social preview*), and also works in the Modrinth gallery.

```bash
python3 tools/make_icon.py                                      # mod icon, 128x128
python3 tools/make_icon.py --out docs/images/icon.png --scale 8 # README copy, 256x256
python3 tools/make_promo.py                                     # docs/images/promo.png, 1280x640
```

The settings screenshots come from the end-to-end test, which captures every tab in English
and Polish (`neoforge/run/e2e/screenshots/goggleshead-settings-*.png` after
`./gradlew :neoforge:runE2e`). The README copies are scaled to half width.

### Translations

Minecraft picks `common/src/main/resources/assets/goggleshead/lang/<language>.json` for the game
language (for example `pl_pl.json` for Polish) and falls back to `en_us.json` for anything
missing. To add a language, copy `en_us.json` to the game's language code and translate the
values; `./gradlew test` checks that the file has exactly the English keys and placeholders.

### Publishing to Modrinth

Dependencies come only from [Modrinth's Maven](https://support.modrinth.com/en/articles/8801191-modrinth-maven)
and releases go to the Modrinth project set by `modrinth_project_id` in `gradle.properties`, using
[Minotaur](https://github.com/modrinth/minotaur):

```bash
./gradlew modrinth -Pmodrinth_debug=true                 # dry run: prints both versions, uploads nothing
MODRINTH_TOKEN=<token> ./gradlew build modrinth          # upload the Fabric and the NeoForge jar
```

Each loader becomes its own Modrinth version (`<version>+fabric`, `<version>+neoforge`) with its
own dependencies.

The token needs the *Create versions* scope. Set `MODRINTH_CHANGELOG` to attach release notes.

### Keeping dependencies up to date

Versions live in two places:

- `gradle/libs.versions.toml`: every library, Gradle plugin and build tool the mod is built with.
- `gradle.properties`: the mod's own metadata, the Minecraft version, and the oldest loader and
  MidnightLib versions players may use (`fabric_loader_min_version`, `neoforge_min_version`,
  `midnightlib_min_version`). These are separate from the build versions, so an update does not
  make players update too. Raise them only when the mod needs something newer.

[Dependabot](.github/dependabot.yml) opens pull requests every Monday for the version catalog,
the Gradle wrapper and the GitHub Actions; the build workflow checks each one, including both
game clients. Updates are grouped into one pull request for the Minecraft toolchain (Loom, Fabric
Loader, ModDevGradle, NeoForge, NeoForm), one for everything else, and one for the Gradle wrapper.
Dependabot keeps NeoForge and NeoForm on Minecraft 26.4 and does not track:

- **Fabric API**: its version line runs across Minecraft versions, so Dependabot cannot tell a
  26.4 build from a 26.4.1 one. `./gradlew dependencyUpdates` lists only the builds for the
  Minecraft version in `gradle.properties`.
- **Mixin** (`sponge-mixin`): must match the version both loaders bundle, so update it together
  with them; `./gradlew dependencyUpdates` lists newer versions.
- **MidnightLib, Mod Menu, Placeholder API**: Modrinth's Maven does not list versions; check their
  Modrinth pages ([MidnightLib](https://modrinth.com/mod/midnightlib/versions),
  [Mod Menu](https://modrinth.com/mod/modmenu/versions),
  [Placeholder API](https://modrinth.com/mod/placeholder-api/versions)), filtered to 26.4.

The [dependency-submission](.github/workflows/dependency-submission.yml) workflow sends the full
dependency graph to GitHub on every push to `main`, so Dependabot alerts also cover transitive
Gradle dependencies.

### Updating to a newer Minecraft version

In `gradle.properties`, bump `minecraft_version` and `minecraft_version_range`. In
`gradle/libs.versions.toml`, bump `neoform`; for Fabric `fabric-loader`, `loom` and `fabric-api`
(values from <https://fabricmc.net/develop>); for NeoForge `neoforge` and `moddevgradle` (values
from <https://projects.neoforged.net/neoforged/neoforge>); and the Modrinth versions of MidnightLib,
Mod Menu and Placeholder API. Then raise the minimum versions in `gradle.properties` to the
versions for the new Minecraft, and the NeoForge and NeoForm bounds in `.github/dependabot.yml`.
The mixins target Minecraft internals (`Camera.alignWithEntity` and
`MouseHandler.handleAccumulatedMovement`, on both loaders); if those change, the game reports a
mixin error at startup. `./gradlew :fabric:runClientGameTest` and then `./gradlew :neoforge:runE2e`
verify the whole chain on both loaders after an update. Run them one after the other, not in one
Gradle call: the build runs projects in parallel, and both clients listen on UDP port 4242.

## Limitations

- Orientation only: position values in the packets are ignored, so there is no lean/parallax.
- Roll and camera-mode offsets apply in first person; third person uses the player's rotation.
- Yaw limits narrower than the full circle measure the head from the centre, so they stop full
  swivel-chair turns.
- IMU trackers (such as goggles) drift slowly in yaw; recentre with `R` when needed.

## License

MIT, see [LICENSE](LICENSE). Not affiliated with DJI, opentrack, Mojang/Microsoft, or the
shramko-goggles-link project (AGPL-3.0); this mod contains no code from them and only reads the
opentrack UDP packets trackers publish.
