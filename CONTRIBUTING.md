# Contributing to DroidTravel

Thank you! You do not need to write Kotlin to help: most of this project is **data and checking facts**.
*(Кратко по-русски — в конце файла.)*

## Easy first contributions (no code)

* **Fix or add catalog data** — [docs/CATALOG.md](docs/CATALOG.md). A new ROM project is usually one JSON entry.
* **Skin / custom-ROM rules** — run `adb shell getprop` on your phone, find the property that identifies the system,
  add a rule to `catalog/skins.json`, say which device you verified it on.
* **Translations** — copy `app/src/main/res/values-ru/strings.xml` to `values-<lang>/` and translate.
  `python3 tools/check_resources.py` tells you what is missing or has mismatched placeholders.
* **Test on a real phone and report** — use *Copy device info* in the app and paste it into an issue
  (template: "Device report"). Tell us what the app said and what was actually true.

## Verify the API shape (high-value task)

`LineageBuildParser` reads the LineageOS updater API (`https://download.lineageos.org/api/v2/devices/<codename>/builds`).
Its JSON shape was taken from documentation, not from a live capture, so the parser is intentionally forgiving.
If you can, capture a real response (`curl`), compare it with `core/src/test/.../ParsersTest.kt`, add the real sample
as a test fixture and tighten the parser. This directly improves the strongest evidence the app can give.

## Ground rules

1. **Safety beats convenience.** A weak signal must never produce the "Compatible" verdict. The policy is
   `CompatibilityChecker.decide`; if you change it, update `CompatibilityCheckerTest` and explain why in the PR.
2. **Official sources only.** Link to a project's own pages; never to mirrors, file hosts or "pre-patched" builds.
   DroidTravel does not host or redistribute firmware.
3. **No guessing.** If a fact (a codename, a property, a URL) is not verified, do not add it. Say what you verified
   and how in the PR description.
4. **Privacy.** No analytics, no identifiers, no new network calls except codename lookups on a project's own
   servers. Anything that sends data off the phone must respect the "Check online" switch.
5. **HTTPS only**, and every user-typed string goes through `Codename.isValid` before it can reach a URL.

## Development

```bash
./gradlew :core:test            # must pass; also validates catalog/*.json
python3 tools/check_resources.py
./gradlew :app:assembleDebug    # needs the Android SDK
```

* `core/` is pure Kotlin so logic can be tested without Android. Put new logic there, with tests.
* `app/` is UI only (Jetpack Compose + Material 3). User-visible text goes in `strings.xml` (English **and** Russian).
* Keep files small and named for what they do. Add the standard header to new source files:

  ```
  // SPDX-License-Identifier: GPL-3.0-or-later
  // Copyright (C) <year> <your name>
  ```

## Pull requests

* One topic per PR; describe what you changed and **how you checked it**.
* CI must be green (`:core:test`, resource checks).
* By contributing you agree your work is licensed under GPL-3.0-or-later, like the rest of the project.

## Reporting security issues

Please do not open a public issue for a vulnerability. Contact the maintainer (Dr.Red) privately through the
contact method listed on the repository's profile.

---

### Кратко по-русски

Помочь можно и без кода: правьте данные в `catalog/` (см. `docs/CATALOG.md`), добавляйте правила определения оболочек,
переводите строки, проверяйте приложение на своём телефоне и присылайте «Скопировать данные устройства» в issue.
Главные правила: безопасность важнее удобства (слабый сигнал не даёт вердикт «Совместимо»), только официальные источники,
ничего непроверенного, никакой аналитики, только HTTPS. Перед PR: `./gradlew :core:test` и `python3 tools/check_resources.py`.
