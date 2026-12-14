# DroidTravel

**Find a firmware for your Android phone — and know how sure you can be that it fits.**
*(Русская версия: [README.ru.md](README.ru.md))*

DroidTravel reads what your phone is (model, codename, Android version, manufacturer skin, bootloader state),
asks the official sources of open-source Android projects whether they support *exactly that device*,
and gives you the project's own install guide for your model. It can also look up firmware for other phones
and verify the SHA-256 of a downloaded file before you flash it.

> **DroidTravel never flashes anything.** Flashing needs an unlocked bootloader and fastboot/recovery on a computer.
> The app searches, checks, explains and links to official pages. It is not a guarantee: always follow the
> official guide for your exact model.

## What it does

| | |
|---|---|
| **My phone** | Model, codename (`Build.DEVICE`), Android + security patch, skin (One UI, HyperOS, ColorOS…) or custom ROM, bootloader locked/unlocked, A/B slots. No root needed. |
| **Compatibility check** | Every ROM in the catalog is checked and gets an honest verdict, with the reasons shown. |
| **Other phones** | Search by name, codename or model number (`Pixel 8`, `shiba`, `SM-G973F`). |
| **Verify file** | SHA-256 of a downloaded file, compared with the project's published checksum. All on-device. |

### How verdicts work

| Verdict | Meaning |
|---|---|
| **Compatible** | Exact codename match, the project's own data confirms it (live builds or its official device list), and your model is not contradicted. |
| **Probably compatible** | The project confirms the device, but we reached it by a weaker route (an alternate system name, or by model number because the codename differs — typical for Samsung). |
| **Not confirmed** | Some data exists but is not enough: only a doc page, no live builds, your model is not on the list (maybe another hardware variant), or you are offline. |
| **Not supported** | The project does not list the device. |
| **Could not check** | We could not ask the project and have no local data. |

The whole policy is one small function, [`CompatibilityChecker.decide`](core/src/main/kotlin/org/droidtravel/core/compat/Compatibility.kt),
covered by tests that fail if the rules are loosened.

## Projects in the catalog (v0.1)

| Project | How it is checked | Evidence |
|---|---|---|
| **LineageOS** | updater API for the codename + bundled device index from the LineageOS wiki (662 devices, model numbers) | live builds = strong |
| **GrapheneOS** | official device list (verified 2026-12-12, from <https://grapheneos.org/releases>) | list = strong |
| **/e/OS** | per-device doc page exists | page only = weak ("not confirmed") |

Adding a project is usually one JSON entry, no code — see [docs/CATALOG.md](docs/CATALOG.md).

## Privacy

* No accounts, no analytics, no ads. The only permission is `INTERNET`.
* Online checks send **only a device codename** to the projects' public servers (e.g. `download.lineageos.org`).
  There is a switch to turn this off; the app then uses bundled data only.
* "Copy device info" copies model/codename/build info for bug reports. It contains no serial number, IMEI or account data.

## Build

Requirements: JDK 17, Android SDK (API 35). Easiest: open the folder in Android Studio.

```bash
./gradlew :core:test            # logic + catalog validation, no Android SDK needed
./gradlew :app:assembleDebug    # debug APK
./gradlew :app:assembleRelease  # release APK (see signing below)
python3 tools/check_resources.py
```

Command-line checker for the logic (also useful when adding catalog entries):

```bash
./gradlew :core:run --args="shiba"          # by codename
./gradlew :core:run --args="SM-G973F"       # by model number
./gradlew :core:run --args="--offline shiba"
```

**Release signing.** An unsigned release APK cannot be installed. Create a key once
(`keytool -genkeypair -v -keystore release.jks -alias droidtravel -keyalg RSA -keysize 4096 -validity 10000`)
and put this in `keystore.properties` (git-ignored) next to `settings.gradle.kts`:

```properties
storeFile=release.jks
storePassword=...
keyAlias=droidtravel
keyPassword=...
```

**Without a local Android setup:** push to GitHub and run the *CI* workflow manually (Actions → CI → Run workflow).
It builds the release APK and attaches it as an artifact. Add the secrets listed in
[`.github/workflows/ci.yml`](.github/workflows/ci.yml) to sign with your own key; otherwise a throw-away key is used.

## Project layout

```
catalog/            roms.json, lineage_devices.json (generated), skins.json  — the data, edit via PR
core/               pure Kotlin/JVM: catalog parsing, providers, compatibility policy, SHA-256 (32 tests)
app/                Android UI, Jetpack Compose (Material 3), minSdk 26
tools/              generators and checks (device index, resources, links)
docs/CATALOG.md     how to add a ROM project or fix data
```

## Status and known limits

* **Early MVP.** The `core` module is compiled and tested; the Android UI follows standard Compose patterns but
  needs a first build on a machine with the Android SDK — please open an issue for anything that does not compile.
* The LineageOS API response parser is deliberately forgiving because the exact JSON shape was taken from
  documentation, not from a live capture. See CONTRIBUTING → "Verify the API shape".
* Skin/ROM detection rules in `catalog/skins.json` are best-effort and need confirmation on real devices.
* Downloading inside the app is intentionally not implemented yet: the app opens the official download page and
  helps you verify the file afterwards.

## Data sources

* Device names, codenames and model numbers: [LineageOS Wiki](https://github.com/LineageOS/lineage_wiki)
  (`tools/gen_lineage_index.py`). Check the wiki's licence terms before redistributing the generated index.
* GrapheneOS device list: <https://grapheneos.org/releases>.

## License

GPL-3.0-or-later — see [LICENSE](LICENSE). Copyright © 2026 **Dr.Red** and contributors ([AUTHORS.md](AUTHORS.md)).
