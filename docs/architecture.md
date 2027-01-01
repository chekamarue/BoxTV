# BoxTV architecture map

> Written 2027-01-01 against the v4.3.0 working tree. A map of *where things live and why*, not a
> specification — for the internationalization plan see `docs/internationalization.md`, for the
> translation workflow see `tools/i18n/README.md`.

## The shape of the app

BoxTV is an Android TV player built on the OwnTV core library (`tv.own.owntv:core`, pinned tag,
built from source in CI). The app owns presentation, navigation, and the BoxTV-specific features
(update flow, adult filter, profile gate); the core owns the database, sync workers, playlist/EPG
parsing, and the shared theme/components. **No core changes from this repo** — anything the app
needs that core does not expose is solved app-side (see "App-side patterns" below).

```text
app/src/main/java/com/boxtv/
├── OwnTVApp.kt / MainActivity.kt   Application + single Activity; Koin start; locale bootstrap
├── di/                             Koin modules (AppModule, PlayerModule) — the only DI wiring
├── core/i18n/                      Locale runtime: LocalizedContent locals, RTL key remap
├── features/                       One folder per screen/feature (list below)
├── player/                         Playback: HUD, subtitles, mini-player, frame-rate, direct-tune
└── ui/
    ├── components/                 Shared Compose primitives (OwnTVButton, DialogPanel, FocusTrap…)
    ├── format/                     Pure formatters (time, numbers) — no Android deps, unit-tested
    └── theme/                      OwnTVTheme colors/typography re-export + app tweaks
```

## Features (`features/`)

| Folder | Owns |
|---|---|
| `shell` | The host: nav ladder, profile card, auto-refresh check (`AutoRefreshRules`), migration refill |
| `home` | Home rows: trending, hero, continuations; adult-filter threading via `AdultFilter.Pass` |
| `live` | Live TV: channel grid, zap list, catch-up (`CatchupContinue`) |
| `movies` / `series` | VOD browsing, detail pages, trailers |
| `epg` | Guide timeline, programme detail |
| `search` | Cross-content search; adult filter on three result lists |
| `downloads` | Download manager UI; `DownloadsViewModel` filters hidden categories via a `Pass` |
| `profiles` | Profile gate, PIN dialog, avatars; locked profiles show the `LOCK` badge |
| `settings` | All settings screens (35 files — the largest folder), incl. `AdultFilter` + prefs |
| `update` | BoxTV's own updater (`BoxTVUpdateManager`, dialog, status toast) — core has none |
| `setup` | First-run source setup wizard |
| `more` | More screen: about, error log, local sync, companion |
| `customize` | Appearance: theme, accent, zoom, glass, background |
| `subtitles` | Subtitle settings + download |
| `recovery` | Error-log driven recovery flows |

## App-side patterns (deliberate, not accidental)

- **Adult filter** — `features/settings/AdultFilter.kt`. Global "Hide adult content" switch
  (default on), reusing core's `AdultCategoryClassifier`. Single-id checks for playback gates;
  `AdultFilter.Pass` (a per-pass HashMap memoizer) for list filtering, because core's `CategoryDao`
  has no batch `getByIds` and core's interface cannot be extended from the app.
- **Updater** — `features/update/BoxTVUpdateManager.kt`. Targets `chekamarue/BoxTV` releases only;
  `State.Installed` is the terminal success state the dialog/toast close on.
- **Preferences** — each new app-owned preference gets its own DataStore file (see
  `features/settings/AdultFilterPrefs.kt`), never a shared file, so a corrupt prefs file cannot
  take out unrelated settings.
- **Strings** — new user-facing strings live in `values/strings.xml` **and all 25 locale folders**
  (English fallback placeholder where a translation does not exist yet). Gates:
  `tools/i18n/check_locale_coverage.py` (coverage) and `check_hardcoded_strings.py` (ratchet).
- **Focus** — TV hardware has no touch; every interactive surface goes through
  `FocusableSurface`/`FocusRequester`, dialogs trap focus with `Modifier.trapAllFocusExit()` and
  `modalScrim()`.
- **No fake error color** — `OwnTVTheme.colors.error` maps to the favourite color (a theme quirk);
  error UI uses `onSurface`/`onSurfaceVariant`/`primary` instead.

## Build & CI

- `app/build.gradle.kts` — product flavors split ABI: `standard` (arm) + `x86_64`; R8 on for
  release; version name/code injected by CI from the git tag.
- `.github/workflows/android.yml` — four jobs: `verify-pin` (core pin bumps only), `check`
  (unit tests + lint, the gate), `release-build` (unsigned standardRelease + APK size guard;
  **skipped on tags** — `build` guards the signed artifact there instead), `build` (signed APKs,
  publishes the GitHub Release on `v*` tags; release notes extracted from `CHANGELOG_APP.md`).
- Releases: tag `vX.Y.Z` → CI builds, extracts the short bullet notes from `CHANGELOG_APP.md`
  (`## vX.Y.Z` section), and publishes. `CHANGELOG.md` is the long developer log;
  `CHANGELOG_APP.md` is what the in-app updater shows.

## Testing

- `app/src/test/` — JVM unit tests only (no emulator): pure logic (formatters, rules, classifiers,
  `AdultFilter.Pass` with a fake DAO, `StorageAccess` name rules) plus the LiveZap coroutine
  harness. Compose UI is not unit-tested; it is verified by the D-pad smoke pass before release.

## Audit decisions recorded as wontfix

- **Update manager split** (audit finding 12): `BoxTVUpdateManager` stays one file. It is one
  cohesive feature — check, download, install, status — and splitting it across files would move
  code without removing coupling; the state machine is the feature.
- **Focus-settle delays** (audit finding 13): the `delay(60..80)` calls before `requestFocus()`
  in Compose effects are not a pattern to refactor — each waits for a different composition to
  finish (dialog entry, list scroll, screen transition) and the value is tuned per site. The
  `delay(2_000)`/`delay(2_500)` in `UpdateStatusToast` are the toast's visible lifetime, not a
  settle. Sites without a comment get one when touched; none are scheduled for removal.