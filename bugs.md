# Bug Report — BoxTV (whole codebase, `app/src/main/java/com/boxtv` + core artifact) — 2027-01-01

Scope: full adversarial pass over the app codebase (186 Kotlin files) plus the consumed `tv.own.owntv.core` artifact where app behavior depends on it (verified against a local checkout of the core sources). Method: six parallel area audits (update/settings, shell, live/EPG, content, player/UI, misc/setup/profiles), every candidate re-verified against actual code, deduplicated, and mapped to the Critical/Intermediate/Normal taxonomy.

Limitations: this is static analysis only — no build toolchain was available locally, so no runtime reproduction or CI run backs these findings; "Trigger" paths are traced from code, not observed on a device. The core artifact is verified from a checkout, not from the exact AAR coordinates BoxTV consumes — entries that depend on core internals are marked Needs Verification.

## Summary
- Critical: 0 open, 2 fixed
- Intermediate: 0 open, 12 fixed
- Normal: 0 open, 5 fixed

## 🔴 Critical

### BUG-001: External-player routing ignores DRM — protected titles "play" in an external app that can't decrypt them
- **File:** app/src/main/java/com/boxtv/features/movies/MoviesScreen.kt:196; app/src/main/java/com/boxtv/features/movies/MovieViewModel.kt:602 (same pattern: features/series/SeriesScreen.kt:1170 + features/series/SeriesViewModel.kt:969; features/search/SearchScreen.kt:167 + features/search/SearchViewModel.kt:189)
- **Issue:** The screens decide fullscreen-vs-external on the raw `externalPlayer*` toggle, but the viewmodels only go external when `drmConfig == null` — a DRM-protected title is therefore kept in-app while the screen has already suppressed the fullscreen player UI (and, for downloads, `_lastPlayedId` was set, suppressing the "now playing" affordance). The user taps Play and sees nothing happen.
- **Trigger:** External-player toggle ON + any DRM-protected movie/episode → tap Play.
- **Impact:** Silent dead tap on every DRM title while the external toggle is on; user believes playback failed.
- **Suggested Fix:** Route on the same condition the viewmodel uses — the screen should only suppress fullscreen when `externalPlayer* && item.drmConfig == null` (expose the effective "will go external" decision from the viewmodel instead of re-deriving it in the screen).
- **Status:** Fixed

### BUG-002: `ingestBackgroundImage` deletes all existing backgrounds before copying the new one, and every caller swallows failures
- **File:** app/src/main/java/com/boxtv/ui/components/BackgroundImageChooserDialog.kt:198-206
- **Issue:** `dir.listFiles()?.forEach { it.delete() }` runs before the copy; if the copy then fails (unreadable source, storage full, source deleted mid-copy — or the source itself is an old `background_*.png` inside the destination dir, which the StorageBrowser's APP root can expose), the old background is already gone. All four callers wrap the call in `runCatching { … }.getOrNull()` (features/shell/components/SettingsGlass.kt:149, SettingsGlass.kt:169, features/settings/SettingsScreen.kt:1494, SettingsScreen.kt:1515) so the failure is invisible.
- **Trigger:** Pick a background image that fails to copy (e.g. a truncated/corrupt file, or a previous `background_*.png` from the same folder).
- **Impact:** Silent loss of the user's background — old image deleted, new one never installed, settings left pointing at a deleted file, no error shown.
- **Suggested Fix:** Copy to a temp file in `dir` first; delete the other entries only after the copy succeeds (and exclude `source` from the wipe). Optionally surface failures instead of `getOrNull()`.
- **Status:** Fixed

## 🟡 Intermediate

### BUG-003: Update toast: Back on the "update available" card dismisses without `dismissOffered()` — update re-offered every startup
- **File:** app/src/main/java/com/boxtv/features/update/UpdateStatusToast.kt:87
- **Issue:** `BackHandler { onDone() } // Back = Later` hides the card but never calls `manager.dismissOffered()`, unlike the explicit "Later" button (line 102). The dismissal isn't recorded, so the next startup re-offers the same update.
- **Trigger:** Update available → press Back on the card (the natural D-pad exit) instead of tapping Later.
- **Impact:** The "Later" choice is silently not honored; the update card returns on every launch.
- **Suggested Fix:** `BackHandler { manager.dismissOffered(); onDone() }`.
- **Status:** Fixed

### BUG-004: `playByIdAsync` always returns `true` — deep-link launches open fullscreen even when playback was blocked
- **File:** app/src/main/java/com/boxtv/features/movies/MovieViewModel.kt:681-685
- **Issue:** `playByIdAsync` calls `play()` (which launches a coroutine that can bail: adult-block at line 593, Stalker resolve failure at line 627) and returns `true` unconditionally. The caller `features/shell/OwnTVShell.kt:503` uses the result to decide whether to `openFullscreen`.
- **Trigger:** Deep link (or launcher integration) to a movie that hits the adult-content block or a Stalker `create_link` resolve failure.
- **Impact:** Fullscreen player UI opens over a dead/black screen with no content and no explanation.
- **Suggested Fix:** Make `play()` (or a variant) report the actual outcome (e.g. return a `Boolean`/result from the coroutine, or gate fullscreen on `_playingMovie`/`playingRef` becoming set) and have `playByIdAsync` propagate it.
- **Status:** Fixed

### BUG-005: EPG `load()` is unserialized — concurrent loads can leave `_state` and `rowCache` describing different windows
- **File:** app/src/main/java/com/boxtv/features/epg/EpgViewModel.kt:657-821 (triggers at 280-302; shared fields at 229-236; cache-mutation window at 771-779)
- **Issue:** Every trigger (query debounce, sort/category change, guide-settle, screen mount) launches an independent `viewModelScope.launch` with no job handle, cancellation, or generation counter. Two overlapping loads both mutate `rowCache`, `cachedWindow`, `loadedSourceIds`, `lastStored` and `_state` with no ordering. Worse, `loadedSourceIds`/`lastStored` are assigned (lines 771-772) *before* `rowCache.clear()` (line 775), so a concurrent load that observes the new guards can fill the cache with old-window data that the later clear then wipes or mixes in.
- **Trigger:** Rapid typing in the guide search (300 ms debounce fires per pause), or a background EPG settle firing while a previous load is still running DAO work on a large playlist.
- **Impact:** Stale or mixed guide contents: rows showing programmes for a window that no longer matches `state.windowStart/windowEnd`, cache churn, wrong "stored" counts.
- **Suggested Fix:** Keep a `loadJob: Job?`, cancel it at the start of `load()` and launch the replacement; guard the pass-2 merge and any post-await state writes with a generation counter. Move the `loadedSourceIds`/`lastStored` assignment after the cache clear/fill.
- **Status:** Fixed

### BUG-006: EPG catch-up pass-2 merge has no generation guard — stale-window programmes re-enter the cache after a window change
- **File:** app/src/main/java/com/boxtv/features/epg/EpgViewModel.kt:809-819
- **Issue:** The background merge captures `ids`/`windowStart`/`visiblePastStart` from one load, then unconditionally merges into the shared `rowCache` and bumps `_cacheRevision` whenever it finishes — even if a newer `load()` has since cleared the cache for a different window or source set (e.g. half-hour rollover, source removed).
- **Trigger:** Open the guide with deep catch-up history, then change window/sources (wait for a half-hour rollover or re-sync) while pass 2 is still querying.
- **Impact:** Rows show programmes from the old window/source set; the revision bump forces a re-read of the bad data.
- **Suggested Fix:** Capture a load-generation counter in `load()`; merge/bump only if it still matches (or cancel the pass-2 job together with the load job per BUG-005).
- **Status:** Fixed

### BUG-007: Manual EPG match doesn't invalidate the row cache when the stored count is unchanged
- **File:** app/src/main/java/com/boxtv/features/epg/EpgViewModel.kt:462-468, 770-784; row keys at features/epg/EpgScreen.kt:805
- **Issue:** `setEpgMatch` → `fillMatchedInBackground` → `load()` only re-batches `rowCache` when the window, source ids, or stored-programme count changed. A manual match that adds no *new* stored programmes (the feed already had them) leaves the cache and the composed rows — keyed on `channel.id` + `windowStart` + `cacheRevision` — showing the previous channel's programmes.
- **Trigger:** Long-press a guide channel → "Match EPG" → pick a feed whose programmes are already stored.
- **Impact:** The row keeps showing the old channel's schedule until a window rollover or a `cacheRevision` bump happens to force a re-read.
- **Suggested Fix:** After a match change, clear/invalidate the affected channel's cache entry (or bump `_cacheRevision`) unconditionally, regardless of `stored`.
- **Status:** Fixed

### BUG-008: `setEpgShift(null)` wait-for-write guard is vacuous — cache cleared against the old shift
- **File:** app/src/main/java/com/boxtv/features/epg/EpgViewModel.kt:448-458 (guard at 455)
- **Issue:** `custom.first { it.epgShifts[key]?.toIntOrNull() == minutes }` with `minutes == null` matches `null == null`, which is already true before the DataStore write lands. The wait returns immediately, so `shiftedRowCache.clear()` and the `_cacheRevision` bump run while rows may still read the old shift from `custom`.
- **Trigger:** Pick "follow global" (null) for a channel that has a per-channel shift set.
- **Impact:** Rows briefly render with the stale offset; the clear/invalidation is wasted.
- **Suggested Fix:** Wait on presence + value, e.g. `custom.first { (key in it.epgShifts) == (minutes != null) && it.epgShifts[key]?.toIntOrNull() == minutes }`.
- **Status:** Fixed

### BUG-009: AFR quick-jump row always opens the warning dialog, even when the real row would just toggle AFR off
- **File:** app/src/main/java/com/boxtv/features/settings/VideoPlayerSettingsScreen.kt:1515 (quick-jump at 505; real row at 570-576)
- **Issue:** `dialogForQuickKey("vp_afr")` unconditionally returns `Dialog.AFR_WARNING`, but the actual row (`toggleAutoFrameRate`) only warns when turning AFR *ON*. On pre-Android-12 devices with AFR already enabled, the quick-jump can never toggle it off from the settings-search dialog.
- **Trigger:** Android ≤ 11, AFR enabled → search/jump to "Auto f…" and press OK.
- **Impact:** Warning dialog appears instead of toggling; user must back out and use the real row.
- **Suggested Fix:** Make the quick-jump action mirror the row: warn only when currently off (i.e. when the action would turn it on), otherwise toggle directly.
- **Status:** Fixed

### BUG-010: StartupMode.FAVORITES branch lacks the `playerMode == NONE` guard the other startup branches have
- **File:** app/src/main/java/com/boxtv/features/shell/OwnTVShell.kt:351-355 (compare 341 and 380)
- **Issue:** LAST_CHANNEL (line 341) and SPECIFIC_CHANNEL (line 380) only auto-start playback when `playerMode == PlayerMode.NONE`; the FAVORITES branch switches section, selects the Favorites key, and arms `restoreFocus` unconditionally. A deep-link/launcher launch that resolves around the same startup can have its `playerMode` clobbered or its focus restored into the wrong section.
- **Trigger:** `StartupMode.FAVORITES` + a launcher deep link resolved in the same startup window (or any path where `playerMode` is already set before this effect runs).
- **Impact:** Startup race: shell state (section/focus/player mode) ends up inconsistent with what the deep-link asked for.
- **Suggested Fix:** Guard the FAVORITES branch the same way (`if (playerMode == PlayerMode.NONE)`), or run it only after deep-link handling completes.
- **Confidence:** Needs Verification — race window depends on effect ordering that only reproduces on-device.
- **Status:** Fixed

### BUG-011: Downloads: fullscreen opens unconditionally, but `play()` can bail after the adult/download-permission gate
- **File:** app/src/main/java/com/boxtv/features/downloads/DownloadsScreen.kt:194; app/src/main/java/com/boxtv/features/downloads/DownloadsViewModel.kt:163-177 (bail at 170, `_lastPlayedId` set at 165)
- **Issue:** The screen opens fullscreen whenever the toggle is off, but `DownloadsViewModel.play()` can return early at `isDownloadAllowed` (line 170) — after `_lastPlayedId` was already set (line 165) and before `player.play` (line 175). The external branch (171-173) also skips `player.play`, so fullscreen has nothing to show there either.
- **Trigger:** External toggle OFF + a download whose profile permission has since been revoked (or an external-player download path) → tap Play.
- **Impact:** Empty/black fullscreen player with no error; the "now playing" marker was already set, so nothing recovers the state.
- **Suggested Fix:** Have `play()` report whether it actually started playback (return value or a playing-state the screen observes) and only open fullscreen then; move `_lastPlayedId` assignment after the permission gate.
- **Status:** Fixed

### BUG-012: `backgroundHandoff` is set once and never reset — later wizard runs in the same activity skip failed-import cleanup
- **File:** app/src/main/java/com/boxtv/features/setup/SetupViewModel.kt:186 (flag) + core `SourceImporter.cleanupFailedAdd` (keeps the source row when the flag is set); `SetupViewModel.state` exposes `importer.state` directly (SetupViewModel.kt:53)
- **Issue:** `continueInBackground` sets `importer.backgroundHandoff = true` and nothing ever clears it. `SourceImporter` is a Koin factory (fresh per wizard), but `SetupViewModel` is activity-scoped (`koinViewModel()`), and "Add profile" re-renders `Onboarding` inside the same activity (MainActivity.kt:390). A second import that fails after a background handoff takes the `backgroundHandoff` cleanup branch: the half-imported source row is kept instead of deleted, leaving junk in Settings → Playlists. The same stale flag also suppresses the semi-auto EPG prompt (SetupViewModel.kt:138) for later imports in that activity.
- **Trigger:** First-run → "Run in background" (flag set) → later in the same activity, Add profile → import fails.
- **Impact:** Orphaned/partial source rows persist; EPG prompt silently skipped.
- **Suggested Fix:** Reset `backgroundHandoff` (and importer state) at the start of each import in `runImport`, or scope the flag per import rather than per importer.
- **Confidence:** Needs Verification — core-side behavior confirmed from a core checkout, not the exact consumed artifact.
- **Status:** Fixed

### BUG-013: SetupWizard's profile editor passes no `takenNames` — duplicate profile names become creatable during onboarding
- **File:** app/src/main/java/com/boxtv/features/setup/SetupWizard.kt:120-122 (contrast features/settings/ManageProfilesScreen.kt:160, 168)
- **Issue:** `ProfileEditorDialog` defaults `takenNames = emptySet()`, so the duplicate-name validation (ProfileComponents.kt:148) never fires in the wizard, while ManageProfilesScreen passes the real set. Backup restore matches profiles by name, so two profiles with the same name collide on restore.
- **Trigger:** First-run onboarding → create a profile → add another profile with the same name.
- **Impact:** Duplicate-named profiles; a later backup restore can merge/activate the wrong profile.
- **Suggested Fix:** Pass the existing profile names (lowercased) as `takenNames` from SetupWizard, same as ManageProfilesScreen.
- **Status:** Fixed

### BUG-014: Successful backup restore during onboarding dumps the user back to the chooser instead of into the app
- **File:** app/src/main/java/com/boxtv/features/setup/SetupViewModel.kt:155-167 (`onRestored` → `onDone(null)`); app/src/main/java/com/boxtv/features/setup/SetupWizard.kt:195-200 + 460-524
- **Issue:** `importBackup`/`restoreWithPassword` complete via `onDone(null)` — the `null` profile id means "don't enter the shell", so the wizard stays on `Step.IMPORT_BACKUP`, which renders the Success state with only a Back button. Back runs `vm.reset(); step = backupOrigin` (line 199), dropping the user back to the restore chooser even though the restore succeeded and activated a profile. The only way forward is re-picking the same backup or adding content manually.
- **Trigger:** First-run (or Add profile) → Restore from backup → pick/restore successfully.
- **Impact:** Confusing dead-end after a successful restore; user may re-import or think the restore failed.
- **Suggested Fix:** On restore Success, offer a Continue/Enter action that leaves onboarding (the restored profile is already active — `importer.finish()`/`setActiveProfile` ran inside the core), or call `onDone` with the restored active profile id.
- **Status:** Fixed

## 🟢 Normal

### BUG-015: `NumberInputDialog` never commits the typed value on IME Done, contrary to its documented contract
- **File:** app/src/main/java/com/boxtv/ui/components/NumberInputDialog.kt:51 (doc), 110-122 (field), 156-160 (Save commits)
- **Issue:** The doc says "on Done it is parsed, clamped to [min]..[max], and committed" and the field comment says "Done commits + moves focus back to −", but `commitText()` is only called from the Save button. `OwnTVTextField`'s `onDone` (OwnTVTextField.kt:190-194) just exits editing and restores focus; no Done callback reaches `commitText()`.
- **Trigger:** Type a number (e.g. "100") → press IME Done → the field exits editing but the value is never committed; a subsequent step-press recomposition reverts the text to the old value.
- **Impact:** User believes a value was set when it wasn't.
- **Suggested Fix:** Add an `onEditingDone` callback to `OwnTVTextField` (or expose the field's focus-exit path) and call `commitText()` from it, or fix the comments to match the Save-only behavior.
- **Status:** Fixed

### BUG-016: StorageBrowser new-folder dialog reports failure when the folder already exists
- **File:** app/src/main/java/com/boxtv/ui/components/StorageBrowser.kt:198
- **Issue:** `File(it, StorageAccess.sanitize(name)).mkdirs()` returns `false` when the directory already exists, so creating a folder whose name is taken shows the "create failed" error instead of succeeding/refreshing.
- **Trigger:** New-folder dialog → type the name of an existing folder in the current directory → Create.
- **Impact:** False error; the desired folder is present but the user is told creation failed and the list isn't refreshed.
- **Suggested Fix:** `val target = File(it, StorageAccess.sanitize(name)); val created = target.isDirectory || target.mkdirs()`.
- **Status:** Fixed

### BUG-017: Trailer seek-right clamp goes negative for sub-second reported durations
- **File:** app/src/main/java/com/boxtv/ui/components/TrailerPlayerScreen.kt:165-168
- **Issue:** `target.coerceAtMost(durationSec - 1f)` is negative whenever `0 < durationSec <= 1` (e.g. a duration reported before it settles), sending a negative seek target to the YouTube IFrame player.
- **Trigger:** Press D-pad Right on the trailer overlay while the reported duration is sub-second.
- **Impact:** Invalid seek request; at best a no-op, at worst a player error that trips the `failed` fallback.
- **Suggested Fix:** Clamp the cap to zero: `target.coerceAtMost((durationSec - 1f).coerceAtLeast(0f))`.
- **Confidence:** Needs Verification — depends on whether the IFrame bridge reports sub-second durations in practice; the negative clamp is unconditional in code.
- **Status:** Fixed

### BUG-018: Guide category lookup is O(rows × categories) per recomposition
- **File:** app/src/main/java/com/boxtv/features/epg/EpgScreen.kt:533
- **Issue:** `guideCategories.firstOrNull { it.categoryId == channel.categoryId }` runs for every composed row on every recomposition (30 s `liveNow` tick, scrolling). With up to 20 000 channels this is measurable jank on low-end TV boxes.
- **Trigger:** Large guide with many categories; any tick or scroll.
- **Impact:** Avoidable per-frame work on the main thread.
- **Suggested Fix:** Build a `Map<Long, String>` from `guideCategories` once above the `LazyColumn` and look up by `channel.categoryId`.
- **Status:** Fixed

### BUG-019: Locale script-family switch silently no-ops when no Activity is found
- **File:** app/src/main/java/com/boxtv/core/i18n/LocalizedContent.kt:56-61
- **Issue:** `findActivity(hostContext)?.recreate()` — if the context chain doesn't resolve to an Activity (null), the recreate is skipped with no fallback and no log; the UI keeps rendering with the old script family until some other event recreates it.
- **Trigger:** Script-family locale switch in a context where `LocalContext` is not Activity-wrapped (e.g. a service-held or wrapped context).
- **Impact:** Locale change appears not to take effect; no diagnostic.
- **Suggested Fix:** Log/fallback (e.g. request recreate via the application's registered activity, or at minimum `Log.w`) when `findActivity` returns null.
- **Status:** Fixed

## ✅ Resolved

All 19 findings (BUG-001 through BUG-019) were fixed in the working tree on 2027-01-01. They remain listed in their severity sections above with `- **Status:** Fixed` for traceability. The app-side fixes are verified by code inspection only — no local build toolchain exists, so CI is the only build verifier; BUG-012/BUG-017's core/IFrame-dependent behavior was not runtime-confirmed.

---

### Candidates investigated and rejected (kept for history)

- **Xtream edit can't clear credentials** (SettingsViewModel.kt:910 blank-fallback): unreachable — the edit form gates Save/Test on non-blank user+password (`canStart`/`canTest`, AddSourceScreen.kt:373-381).
- **Series `playFromHomeAsync` false-success**: synchronous guards return before the async bail; the external branch's caller already suppresses fullscreen.
- **Stale source-test overwrite** (AddSourceScreen.kt:262-270): the Test button is disabled while `Running` (`onClick = { if (sourceTest == null) … }`), so two probes can't overlap.
- **Catch-up external leaks channel `httpHeaders`**: `playCatchupExternal` (LiveViewModel.kt:1969) calls `launch(url, name, title)` only; `ExternalPlayerLauncher.launch` attaches headers only when passed (core ExternalPlayerLauncher.kt:33-39, 97-113).
- **Shell `settingsRepo` shadowing, `probeDatabase` visibility, `buildFrostMipPyramid` aliasing, `checkAutoRefresh` latch, empty-channel-list focus trap, home `seriesId=0` continuation**: each traced to a guard/contract that makes it a non-issue.
- **TrailerPlayerScreen player keyed to `Unit` not `videoKey`** (TrailerPlayerScreen.kt:118): latent only — all current callers transition through `null` between keys (MoviesScreen.kt:788-790, SeriesScreen.kt:854, HomeScreen.kt:535); not logged as a bug since no reachable trigger exists today.