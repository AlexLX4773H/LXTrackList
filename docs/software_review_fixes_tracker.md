# Software category: code-review fixes tracker

This is the working file for fixing the code-review findings on the Software category. It is the work order for the implementer and the tracking record for the orchestrator. **Gemini: read this whole file before you start, then keep the status table up to date as you go (see "Workflow").**

| | |
|---|---|
| **Orchestrator** | Claude Opus 5.5. Writes this file, reviews each fix and verifies the end result. |
| **Implementer** | Gemini 4 Hydrogen (thought level xhigh) |
| **Repo / branch** | `C:\LX\Git Repos\LXTrackList`, branch `feture/Softwares` |
| **Base commit** | `f348569` (end of the Software implementation, Tasks 1–14) |
| **Source** | Code review of `feture/Softwares` vs `main`, run 2026-12-18: 14 findings (8 important, 6 nits). Each finding is restated in full below, so no other document is needed. |
| **Background docs** (read-only) | `docs/software_tracking_feature_plan.md` (spec), `docs/software_tracking_validation.md` (manual QA) |

---

## Status board

Status values: `TODO` → `IN PROGRESS` → `DONE`, or `BLOCKED` (explain why in Notes) or `SKIPPED` (only the orchestrator sets this).

| Order | ID | Severity | Title | Status | Commit | Notes |
|---|---|---|---|---|---|---|
| 1 | F-07 | important (confirmed live) | Flathub search drops every hit | DONE | 62a799d | Tests: `liveSearchHitWithStringMainCategoryParses`, `oneMalformedHitDoesNotDropTheOthers`, `humanizeCategoryCapitalises` |
| 2 | F-SEAM | prerequisite | Injectable providers for `SoftwareMetadataManager` | DONE | cf53ac2 | Needed by F-04, F-03, F-14, F-09. Tests: `seamDefaultsReturnEmptySearch` |
| 3 | F-04 | important | Failed detail fetches saved as success | DONE | f204b6f | Tests: `allDetailFetchesFailingIsAFailureEvenWithAHit`, `strictPartialFailureIsAFailure`, `syncResolveDoesNotFallBackToHitOnFailure`, `notFoundIsNotAnError` |
| 4 | F-03 | important | Sync links a same-name app from a different developer | DONE | 31f5f5f | Tests: `syncSkipsSameTitleHitFromDifferentDeveloper`, `syncWithNoCompatibleHitIsNoMatch`, `blankCreatorStillMatchesTopHit` |
| 5 | F-14 | nit | ID lookup ignores `foreignDatabaseId` | SKIPPED | — | **Closed by the orchestrator: not a bug.** Gemini correctly found that `MediaEntry.foreignDatabaseId` / `foreignDatabaseSource` are getters that alias `externalId` / `externalSource` (`MediaEntry.kt:551-555`), so the lookup already uses them. The review finding was a false positive. |
| 6 | F-09 | nit | `.take(50)` drops labels for lower-ranked hits | DONE | 887bdac | Tests: `searchLabelsAllIdsNotJustFifty` |
| 7 | F-01 | important | Broken icon makes Fetch Missing a forced overwrite | DONE | a30ef3c | Tests: `brokenCoverReplacesOnlyTheCover` |
| 8 | F-05 | important | App Store throttle is per search, not per request | DONE | a72c5fd | Tests: `MinSpacingGateTest` (`backToBackCallsAtZeroSleepZeroThreeThousandAndThreeThousand`, `callAfterFiveThousandMsDoesNotSleep`, `callAfterOneThousandMsSleepsTwoThousandMs`) |
| 9 | F-08 | important | Two Software Sync jobs can start at once | DONE | 9356c0b | no test (by design) |
| 10 | F-02 | important | "video game" substring excludes real apps (Steam, emulators) | DONE | 7a9fa9c | Tests: `descriptionExclusionRule` |
| 11 | F-06 | important | Adding as Completed keeps 0 hours | DONE | 4d2aef5 | Tests: `SoftwareSearchTest.addAsCompletedFillsHours`, `SoftwareImportExportTest.csvCompletedWithoutHoursFillsToTotal`, `SoftwareImportExportTest.jsonKeepsStoredHours` |
| 12 | F-10 | nit | Detail refresh shows network errors as "no match" | DONE | 10700ab | Tests: `refreshFailureIsNotReportedAsNoMatch` |
| 13 | F-11 | nit | Batch Completed does N single reads and no transaction | DONE | 5936716 | verified by compile + review |
| 14 | F-13 | nit | Out-of-date 429 comments in `HostRateLimiter` | DONE | b13daae | comments only |
| — | F-12 | nit | `temp_device.db-shm/-wal` committed | SKIPPED | | Alex's decision: leave as is. **Don't touch these files.** |

---

## Workflow (Gemini)

1. **Baseline.** Run `.\gradlew.bat :app:testDebugUnitTest` once before any change and write the result under "Verification log" (the expected baseline is 872 tests, 0 failures, 2 skipped).
2. **Work in the order of the status board.** For each fix:
   1. Set its status to `IN PROGRESS`.
   2. Write the listed test(s) first. Run the test class and confirm the new tests fail (or don't compile) for the right reason. F-08 and F-13 have no test, and F-11 has no new test; that's noted on each one.
   3. Make the change described under "Required change". Keep it to what's described. Don't refactor neighbouring code.
   4. Run the test class, then the full unit suite. The suite must show no failures beyond the baseline.
   5. Set the status to `DONE` and write a short Notes entry: the test names added and anything you did differently from this file.
   6. Commit with the listed message. Stage the fix's files **and this tracker** by explicit path.
   7. Write the SHA of the commit you just made into the fix's `Commit` cell. That edit goes into the next fix's commit, as described in step 3.
3. **Finish.** Run `.\gradlew.bat :app:testDebugUnitTest` and `.\gradlew.bat :app:assembleDebug`. Write both results under "Verification log", then commit the tracker alone: `docs: review-fix tracker results`.
4. **If a fix can't be done as described,** or doing it would change user-visible behaviour beyond what's described here: set it to `BLOCKED`, explain in Notes, skip to the next fix, and include it in your final report. Don't guess.

### Rules

- **Git:**
  - Commit only on `feture/Softwares`.
  - Never push, amend, rebase, force, or switch or create branches.
  - Stage explicit paths only: never `git add -A`, `git add .` or `git commit -a` / `-am`.
  - Never stage `temp_device.db`, `temp_device.db-shm`, `temp_device.db-wal`, `local.properties`, build outputs or IDE files.
  - Check `git status --short` before each commit.
- **No schema change:** the database stays at `version = 25`, with no entity or column changes. Adding a DAO `@Query` method is fine.
- **No new Gradle dependencies.**
- **Unit tests never touch the network.** Use the F-SEAM fakes.
- **Read-only docs:** don't edit `docs/software_tracking_feature_plan.md`, `docs/software_tracking_plan_review.md` or `docs/software_tracking_validation.md`. The orchestrator owns those.
- **User-visible strings:** copy every string this file quotes exactly.
- **Test command:** `.\gradlew.bat :app:testDebugUnitTest --tests "<FQCN>"`.

---

## Fixes

### F-07: Flathub search drops every hit (do this first)

**Problem.** `FlathubApiClient.parseSearchHits` wraps the whole list in one try/catch. `parseAppObject` reads `obj.getAsJsonArray("categories") ?: obj.getAsJsonArray("main_categories")`. In the **live** Flathub search response, `main_categories` is a plain string and there is no `categories` field. The orchestrator confirmed this against a saved live response. `getAsJsonArray` throws `ClassCastException`, the outer catch returns `emptyList()`, and so Flathub never contributes to search or sync in production.

Here is a trimmed real search hit (Flathub `POST /api/v2/search`, 2026-12-17). Use it as the test fixture:

```json
{"hits": [{"app_id": "org.blender.Blender", "name": "Blender", "summary": "Free and open source 3D creation suite", "developer_name": "Blender Foundation", "main_categories": "graphics", "sub_categories": ["3DGraphics"], "icon": "https://dl.flathub.org/media/org/blender/Blender/01beb69fc29f78483cfd73d724fc8fc8/icons/128x128/org.blender.Blender.png", "project_license": "GPL-3.0", "is_free_license": true}]}
```

**Required change** (`data/remote/FlathubApiClient.kt`):
- Add a private helper that reads a field as a list of strings whether it is a JSON array of strings, a single string, or missing or null. It must never throw.
- Categories are the union, in this order, of `categories`, `main_categories` and `sub_categories`, each read through that helper and passed through `humanizeCategory`, with case-insensitive duplicates removed.
- `humanizeCategory` must also capitalise the first letter: `"graphics"` becomes `"Graphics"`, and `"3DGraphics"` still becomes `"3D Graphics"`.
- In `parseSearchHits`, catch errors **per hit** inside the `mapNotNull`, so one bad hit is skipped and the rest are kept. Keep the outer try/catch only for a root that isn't JSON.
- Any other `getAsJsonArray` / `getAsJsonObject` call in `parseAppObject` (`icons`, `urls`, `releases`) must tolerate a field of the wrong type by treating it as absent.

**Tests** (add to `app/src/test/kotlin/com/lx/tracklist/data/remote/FlathubAndAppStoreParsingTest.kt`):
- `liveSearchHitWithStringMainCategoryParses`: the fixture above gives exactly 1 hit, with `appId == "org.blender.Blender"`, `developerName == "Blender Foundation"`, `iconUrl` equal to the `icon` URL, `license == "GPL-3.0"`, and categories containing `"Graphics"` and `"3D Graphics"`.
- `oneMalformedHitDoesNotDropTheOthers`: two hits, the first with `"icons": "oops"` and `"urls": "oops"` and the second being the Blender hit. Both hits parse; the first one has a null icon/homepage fallback where needed. A hit with no `app_id` or `name` is still dropped.
- `humanizeCategoryCapitalises`: `"graphics"` gives `"Graphics"`, `"3DGraphics"` gives `"3D Graphics"` and `"AudioVideo"` gives `"Audio Video"`.

**Commit:** `software: parse live Flathub search hits (string main_categories, per-hit errors)`

---

### F-SEAM: Injectable providers for `SoftwareMetadataManager` (prerequisite)

**Why.** F-04, F-03, F-14 and F-09 change logic inside `SoftwareMetadataManager` that calls the network clients directly, so none of it can be unit-tested yet. This adds a seam. On its own it changes no behaviour.

**Required change** (`data/remote/SoftwareMetadataManager.kt`, plus small parameter additions to the clients for F-05):
- Add `internal class SoftwareProviders(...)`, a set of suspend function values whose parameter and return types **match the existing client functions exactly**:
  - `wikidataSearch(query, limit)` → `WikidataApiClient.searchSoftware`
  - `wikidataEntity(qid)` → `WikidataApiClient.getEntity`
  - `wikidataLabels(ids)` → `WikidataApiClient.fetchLabels`
  - `wikipediaIntro(title)` → `WikidataApiClient.fetchWikipediaIntro`
  - `flathubSearch(query, limit)` → `FlathubApiClient.searchApps`
  - `flathubApp(id)` → `FlathubApiClient.getApp`
  - `appStoreSearch(query, limit, beforeRequest)` → `AppStoreSoftwareApiClient.search`
  - `appStoreLookup(id, beforeRequest)` → `AppStoreSoftwareApiClient.lookup`

  Give it a `companion object { val Live = SoftwareProviders(...) }` wired to the real clients. (`beforeRequest` is the F-05 parameter. Add it to both App Store client functions now, as `beforeRequest: (suspend () -> Unit)? = null`, and invoke it immediately before **each** HTTP request: twice in `search` (iOS and Mac) and once in `lookup`.)
- Thread an internal `providers: SoftwareProviders = SoftwareProviders.Live` parameter through `searchSoftwareInternal`, `searchWikidataHits`, `fetchDetailsInternal` and `resolveSoftwareMetadataForSyncInternal`, and use it in place of the direct client calls. Public signatures (`searchSoftware`, `getSoftwareDetails`, `resolveSoftwareMetadataForSync`) stay unchanged and use `Live`.
- Replace the current `beforeAppStoreSearch` / `beforeAppStoreLookup` hooks with one `beforeAppStoreRequest: (suspend () -> Unit)?` that is passed down as `beforeRequest` to both App Store calls.
- Add a small fake builder in a test helper file, e.g. `app/src/test/kotlin/com/lx/tracklist/data/remote/FakeSoftwareProviders.kt`, where every provider defaults to `Result.success(empty)` and can be overridden per test.

**Tests:** `seamDefaultsReturnEmptySearch` (in a new `SoftwareMetadataProvidersTest.kt`): with all fakes empty, `searchSoftwareInternal("blender", providers = fake)` returns `Result.success(emptyList())`. The existing suite must stay green.

**Commit:** `software: injectable providers for metadata manager (test seam, no behaviour change)`

---

### F-04: Failed detail fetches are saved as success with thin data

**Problem.** In `fetchDetailsInternal`, the `fallbackHit` branch returns `hitToDetails(fallbackHit)` **before** the "every attempted fetch failed" check. Also, `resolveSoftwareMetadataForSyncInternal` ends with `detailsRes.getOrNull() ?: hitToDetails(topHit)`. So when Wikidata is rate-limited or the network drops mid-sync, the entry is stored with only the one-line search summary. Because the merge is forced on Re-fetch All, that replaces a good Wikipedia description, and `lastMetadataSyncAt` is set, so later Fetch Missing runs skip the entry.

**Required change:**
- `fetchDetailsInternal`: when `attempted > 0 && failures >= attempted`, return `Result.failure(lastError)` **before** any hit fallback.
- Add a `strict: Boolean` parameter to `fetchDetailsInternal`. When `strict` is true and **any** attempted fetch failed with an error, return `Result.failure(lastError)`. A provider that answers "not found" (`Result.success(null)`) is not an error. When `strict` is false, keep today's partial-merge behaviour.
- `resolveSoftwareMetadataForSyncInternal` (used by the Software Sync job and Detail refresh) calls `fetchDetailsInternal(strict = true)` and, if that fails, returns the failure: **remove** the `?: hitToDetails(topHit)` fallback for the failure case. If details come back as `success(null)` (providers answered but had nothing), falling back to `hitToDetails(topHit)` is still fine.
- `getSoftwareDetails(hit)` (Search add, Add/Edit database link) stays lenient (`strict = false`). Search add already falls back to the hit when details fail (`SearchViewModel`, `getSoftwareDetails(hit).getOrNull()`), so Add still succeeds offline.

**Tests** (in `SoftwareMetadataProvidersTest.kt`, using the fakes):
- `allDetailFetchesFailingIsAFailureEvenWithAHit`: `getEntity` and `getApp` fail with `IOException("down")`, a fallback hit is present, and `fetchDetailsInternal(strict = false)` gives `isFailure`.
- `strictPartialFailureIsAFailure`: the entity succeeds, `fetchWikipediaIntro` fails, `strict = true` gives `isFailure`, and `strict = false` gives success with the Wikidata data merged.
- `syncResolveDoesNotFallBackToHitOnFailure`: search returns one exact-title hit, every detail fetch fails, and `resolveSoftwareMetadataForSyncInternal(...)` gives `isFailure`.
- `notFoundIsNotAnError`: the entity returns `success(null)`, Flathub returns an app, `strict = true` gives success with the Flathub data.

**Commit:** `software: don't save thin hit data when detail fetches fail during sync`

---

### F-03: Sync links a same-name app from a different developer

**Problem.** `resolveSoftwareMetadataForSyncInternal` takes the **top** search hit and checks only the title (`TitleMatch.isConfidentExactMatch`). It never compares the entry's `creator` with the hit's `developer`, even though imports and Search use `MediaRepository.isSoftwareIdentityCompatible` for exactly this. A library "Notes" by Apple can be linked to another "Notes", and `keepExistingId` then keeps the wrong ID for good.

**Required change:** in place of `firstOrNull()`, pick the **first** hit (in the existing rank order) that both passes `TitleMatch.isConfidentExactMatch(entry.title, hit.title, null, entry.alternateTitle)` **and** satisfies `MediaRepository.isSoftwareIdentityCompatible(entry, MediaEntry(title = hit.title, mediaType = MediaType.SOFTWARE, status = entry.status, creator = hit.developer))`. A blank creator on either side never contradicts, which is the existing rule. If no hit qualifies, return `Result.success(null)`, which is the "no match" path.

**Tests** (in `SoftwareMetadataProvidersTest.kt`):
- `syncSkipsSameTitleHitFromDifferentDeveloper`: the entry is "Notes" by "Apple". The hits are ["Notes" by "Google" (Q1), "Notes" by "Apple Inc." (Q2)]. The details fetch for Q2 is used, and the result has `externalId == "Q2"`.
- `syncWithNoCompatibleHitIsNoMatch`: the only hit is "Notes" by "Google", and the result is `success(null)`.
- `blankCreatorStillMatchesTopHit`: the entry has no creator, and the first exact-title hit is used.

**Commit:** `software: sync only links hits whose developer is compatible`

---

### F-14: ID lookup ignores `foreignDatabaseId`

**Problem.** `needsSync`, `isSoftwareSource` and `applySyncedSoftwareDetails` read `externalId ?: foreignDatabaseId`, but `resolveSoftwareMetadataForSyncInternal` reads only `entry.externalId` / `entry.externalSource`. An entry imported with only `foreignDatabaseId = "Q173136"` and `foreignDatabaseSource = "Wikidata"` counts as linked, yet its ID is never used and a title search runs instead.

**Required change:** resolve the stored reference as a pair. Use (`externalId`, `externalSource`) when `externalId` is not blank, and otherwise (`foreignDatabaseId`, `foreignDatabaseSource`). Pass that pair to the ID lookup.

**Test:** `foreignDatabaseIdIsUsedForLookup`. The entry has `externalId = null`, `foreignDatabaseId = "Q173136"` and `foreignDatabaseSource = "Wikidata"`. The fake `wikidataEntity` is called with `"Q173136"`, and the fake search is **not** called.

**Commit:** `software: use foreignDatabaseId for the sync ID lookup`

---

### F-09: `.take(50)` drops labels for lower-ranked Wikidata hits

**Problem.** `searchWikidataHits` cuts the label IDs with `.take(50)`, but `WikidataApiClient.fetchLabels` already chunks requests by 50. Ten entities with many OS, platform and license claims go over 50 IDs, and the later hits lose their platforms and license.

**Required change:** remove `.take(50)` and let `fetchLabels` chunk the IDs.

**Test:** `searchLabelsAllIdsNotJustFifty`. The fake Wikidata search returns 10 entities with 60 distinct label IDs between them, and the fake `wikidataLabels` records the IDs it receives and returns a label for each. It receives all 60, and the 10th hit has non-empty `platforms`.

**Commit:** `software: fetch labels for every Wikidata search hit`

---

### F-01: A broken icon turns "Fetch Missing" into a forced overwrite

**Problem.** `SoftwareSyncManager.syncSingleEntryWithOutcome` computes `effectiveForce = forceRefresh || isCoverBroken` and passes it as `forceRefresh`. That becomes `MergePolicy(overwrite = true)`, which replaces the developer, description, tags, release date and score, not just the cover. Games and Music pass the broken-cover flag only to cover handling (`MergePolicy.isCoverBroken`).

**Required change:**
- Add `isCoverBroken: Boolean = false` to `applySyncedSoftwareDetails`, and pass it into `MergePolicy(isCoverBroken = isCoverBroken, ...)`.
- In `syncSingleEntryWithOutcome`, pass `forceRefresh` unchanged and `isCoverBroken` separately. Delete `effectiveForce`.

**Test** (in `SoftwareSyncTest.kt`): `brokenCoverReplacesOnlyTheCover`. The entry has creator "Me", description "Mine", tags "Mine" and `coverImageUri = "https://old.example/broken.png"`. The details have a new developer, description, tags and `iconUrl = "https://new.example/icon.png"`. Calling `applySyncedSoftwareDetails(..., forceRefresh = false, isCoverBroken = true)` gives a cover of `"https://new.example/icon.png"`, while creator, description and tags are unchanged.

**Commit:** `software: broken icon replaces only the cover on Fetch Missing`

---

### F-05: The App Store throttle runs per search, not per request

**Problem.** The 3,000 ms sync delay runs once per search, but `AppStoreSoftwareApiClient.search` makes two requests (iOS and Mac), and the details phase adds a `lookup`. That works out to about 22–30 iTunes calls a minute during a sync, against a limit of roughly 20 a minute. Apple then starts answering 403/429 and the App Store provider fails silently for the rest of the run. The plan required the delay "before any App Store request inside the job".

**Required change:**
- Add `internal class MinSpacingGate(private val minSpacingMs: Long, private val clock: () -> Long = System::currentTimeMillis, private val sleeper: suspend (Long) -> Unit = { delay(it) })`, with a `suspend fun await()` guarded by a `Mutex`. The first call doesn't wait; each later call waits until at least `minSpacingMs` has passed since the previous call **started**.
- `SoftwareSyncManager` creates **one** gate per `syncLibrary` run (and one per `syncSingleEntry` call), with `APP_STORE_SYNC_DELAY_MS = 3_000L`. It passes `beforeAppStoreRequest = { gate.await() }`, which reaches every App Store HTTP request through the F-SEAM `beforeRequest` parameter.
- Don't change `HostRateLimiter`'s iTunes interval. It's shared with Music.

**Test:** `MinSpacingGateTest`, with a fake clock and a recording sleeper:
- three back-to-back calls at t=0 sleep 0, 3000 and 3000 ms;
- a call made 5,000 ms after the previous one doesn't sleep;
- a call made 1,000 ms after the previous one sleeps 2,000 ms.

**Commit:** `software: space every App Store request 3 s apart during sync`

---

### F-08: Two Software Sync jobs can start at once

**Problem.** `syncLibrary` checks `_syncState.value.isRunning` and sets the running state without the `synchronized(this)` block that `GameSyncManager.syncLibrary` (around line 287) and `TachiyomiResolverManager` use. Library starts sync on `Dispatchers.IO` and Settings starts it on Main, so two calls can both pass the check. `syncJob` is then overwritten, and `cancelSync` can't stop the first job.

**Required change:** mirror `GameSyncManager`. Wrap the running check, the cancel-other-profile branch, `cancelNotified.set(false)`, the initial `_syncState.value = ...` and the `syncJob = scope.launch { ... }` assignment in a single `synchronized(this) { ... }`.

**Test:** none (concurrency). The orchestrator verifies this by reading the code. Write "no test (by design)" in Notes.

**Commit:** `software: guard Software Sync start like Game Sync`

---

### F-02: The "video game" substring excludes real apps

**Problem.** In `WikidataApiClient` (around line 180), `isExcluded` also rejects any entity whose description *contains* "video game". That matches Steam ("video game digital distribution service"), emulators ("video game console emulator") and similar, so they disappear from Software search and sync. (This rule came from the plan's A.4.2, which was too broad; this fix supersedes it.)

**Required change:** keep the P31 rule (`Q7889` excluded). Replace the substring test with: exclude when the description, lowercased and trimmed, matches
`^(?:.*\s)?video game(?: series)?(?:\s+(?:developed|published|released|made|created|designed|by|for|from)\b.*)?$`.
In words: "video game" (optionally followed by "series") is the head noun, at the end of the description or followed only by a clause like "developed by …" or "for …". Put the regex in a named constant with a one-line comment.

**Tests** (in `WikidataSoftwareParsingTest.kt`, `descriptionExclusionRule`):

| Description | Expected |
|---|---|
| `video game digital distribution service` | kept |
| `video game console emulator` | kept |
| `game engine developed by Unity Technologies` | kept |
| `free and open-source 3D computer graphics software` | kept |
| `2015 video game` | excluded |
| `video game developed by Valve` | excluded |
| `action role-playing video game series` | excluded |
| `platform game for Nintendo Switch` | kept (no "video game"; P31 is the backstop) |

Test the rule through a small `internal fun isVideoGameDescription(description: String?): Boolean` so the parser and the test share it.

**Commit:** `software: only exclude descriptions that are about a video game`

---

### F-06: Adding as Completed keeps 0 hours

**Problem.** `SoftwareSearchResult.toMediaEntry` always sets `customUnitCurrent = 0.0`. A Software entry added from Search with status Completed therefore shows "0/100 Hours" and an empty bar, and adds 0 to Stats "Hours Used". CSV import with status Completed and no hours value has the same gap. The Detail picker, the batch bar and Finish Revisit already fill hours.

**Required change:**
- `toMediaEntry`: when `status == MediaStatus.COMPLETED`, return the built entry passed through `withSoftwareCompletedHours()`. That gives hours = max(0, target) = target, 100 by default.
- `CsvImporter`, Software rows only: when the status is Completed **and** no hours value was given (`hoursused` and `progress` both blank), set hours used to the total. When an hours value **was** given, keep it exactly; an import saves what it's given, like Add/Edit.
- The JSON importer is unchanged. A backup restore keeps stored hours exactly.

**Tests:**
- `SoftwareSearchTest.addAsCompletedFillsHours`: `hit.toMediaEntry(status = MediaStatus.COMPLETED)` has `customUnitCurrent == 100.0` and `customUnitTotal == 100.0`. `status = WATCHING` still gives 0.0.
- `SoftwareImportExportTest.csvCompletedWithoutHoursFillsToTotal`: the row `Obsidian,software,completed,,` gives 100/100, the row `Zed,software,completed,,250` gives 250/250, and the row `GIMP,software,completed,40,100` gives 40/100 (unchanged).
- `SoftwareImportExportTest.jsonKeepsStoredHours`: a Completed entry at 40/100 round-trips as 40/100.

**Commit:** `software: Completed entries from Search and CSV start at the hours target`

---

### F-10: Detail refresh shows network errors as "no match"

**Problem.** The Detail refresh's Software branch (`DetailViewModel`, around line 690) calls `resolveSoftwareMetadataForSync(...).getOrNull()`, so any failure shows `No matching software found for "<title>"`, even offline.

**Required change:** add `internal fun softwareRefreshFailureMessage(result: Result<SoftwareDetails?>, sourceDisplayName: String, title: String): String?` in `DetailViewModel`'s companion. It returns:
- for a failure: `"Failed to refresh from <sourceDisplayName>: <message>"`, where `<message>` is the error's `message ?: localizedMessage ?: "Unknown error"` (the same wording as the generic path, `DetailViewModel.kt` around line 1153);
- for `success(null)`: `"No matching software found for \"<title>\""`;
- for success with details: `null`.

Use it in the Software branch. Don't call `attemptFallbackResolution` for Software.

**Test** (in `SoftwareDetailProgressTest.kt` or a new `SoftwareDetailRefreshTest.kt`): `refreshFailureIsNotReportedAsNoMatch`, covering all three cases. The failure case uses `IOException(SoftwareMetadataManager.ALL_PROVIDERS_FAILED_MESSAGE)` and expects `"Failed to refresh from Wikidata: Couldn't reach Wikidata, Flathub, or the App Store. Please check your connection and try again."`.

**Commit:** `software: Detail refresh reports connection errors`

---

### F-11: Batch Completed does N single-row reads and no transaction

**Problem.** `MediaRepository.batchUpdateStatus(ids, COMPLETED)` reads every selected row one at a time (`dao.getEntryByIdAndUserSync`), including non-Software rows. It then writes each Software row separately, outside a transaction.

**Required change:**
- Add a DAO query to `MediaEntryDao`: `@Query("SELECT * FROM media_entries WHERE userId = :userId AND mediaType = :mediaType AND id IN (:ids)") suspend fun getEntriesByIdsTypeAndUser(userId: Long, ids: List<Long>, mediaType: MediaType): List<MediaEntry>`. Check the table name against the existing queries.
- In `batchUpdateStatus`, when `status == COMPLETED`, run inside `db.withTransaction { ... }`:
  1. load the selected Software rows with that one query;
  2. update each with `withSoftwareCompletedHours().copy(status = COMPLETED, finishDate = finishDate ?: now, updatedAt = now)`;
  3. bulk-update the remaining IDs with `updateStatusForIdsAndUser`.

  Keep `softwareIdsNeedingHourFill` and its existing test.

**Test:** no new unit test (it needs the DAO). The existing `batchCompletedPicksOnlySoftware` must stay green, and the app must compile. Write "verified by compile + review" in Notes.

**Commit:** `software: batch Completed loads Software rows in one query inside a transaction`

---

### F-13: Out-of-date 429 comments in `HostRateLimiter`

**Problem.** These comments say only Jikan and AniList are paused after a 429, but `PAUSE_ON_429_HOSTS` now also includes Wikidata and Wikipedia:
- the file header (around line 26);
- the `recordRateLimited` doc (around lines 191–193);
- `JikanApiClient.kt` around line 233.

Without `Retry-After`, Wikidata and Wikipedia get the same fallback as Jikan (2 s, doubling per consecutive 429). Nothing documents that.

**Required change:** update those three comments to name all four hosts and to state the Wikimedia fallback explicitly. Make no code change.

**Test:** none (comments only).

**Commit:** `docs: HostRateLimiter comments name the Wikimedia 429 pause`

---

## Verification log

*(Gemini fills this in.)*

| When | Command | Result |
|---|---|---|
| Baseline, before F-07 | `.\gradlew.bat :app:testDebugUnitTest` | 872 tests, 0 failures, 2 skipped (PASS) |
| Final | `.\gradlew.bat :app:testDebugUnitTest` | 893 tests, 0 failures, 2 skipped (PASS) |
| Final | `.\gradlew.bat :app:assembleDebug` | BUILD SUCCESSFUL (exit 0) |

## Orchestrator review log

*(Claude fills this in after Gemini reports.)*

Reviewed on 2026-12-18 by reading every diff in `f348569..20c5670` and re-running the suite independently: `:app:testDebugUnitTest --rerun` gave 893 tests, 0 failures, 2 skipped (the same 2 as the baseline), and `:app:assembleDebug` succeeded. Scope check: 22 files changed; none of the off-limits files (the plan, review or validation docs, `temp_device.db*`, Gradle files) were touched; the database is still version 25.

| ID | Verdict | Notes |
|---|---|---|
| F-07 | Accepted | Per-hit `try/catch`. `stringList` / `arrayOrNull` / `objectOrNull` never throw. Categories are `categories` + `main_categories` + `sub_categories`, with duplicates removed case-insensitively. `humanizeCategory` capitalises. The test uses the real live hit shape. |
| F-SEAM | Accepted | `SoftwareProviders` mirrors the client signatures exactly and `Live` is wired to the real clients. Public API is unchanged. Making the internal helpers `internal` for the tests is fine. |
| F-04 | Accepted | The all-failed check now runs before the hit fallback. `strict = true` is used for sync and Detail refresh, `strict = false` for Search add and the database link. Sync no longer falls back to `hitToDetails` on failure. Known limit: in strict mode a failed Wikipedia fetch fails the whole entry; that is intended, so it gets retried. |
| F-03 | Accepted | Picks the first hit that both matches the title and passes `isSoftwareIdentityCompatible`, in rank order. |
| F-14 | Closed (not a bug) | See the status board. |
| F-09 | Accepted | `.take(50)` removed; `fetchLabels` chunks. |
| F-01 | Accepted | `isCoverBroken` now goes only to `MergePolicy.isCoverBroken`. `effectiveForce` is gone from the single-entry path. |
| F-05 | Accepted | `beforeRequest` is invoked before each HTTP request (twice in `search`, once in `lookup`). One `MinSpacingGate` is shared across a `syncLibrary` run. `lastStartedAtMs: Long?` is a sensible improvement. The `HostRateLimiter` iTunes interval is untouched. |
| F-08 | Accepted (by review) | The running check, state reset and `syncJob` launch are all inside `synchronized(this)`, matching `GameSyncManager`. |
| F-02 | Accepted | The regex is a named constant behind `isVideoGameDescription`. The P31 Q7889 rule is kept. The test covers all 8 cases in the table. |
| F-06 | Accepted | `toMediaEntry` fills to the target for Completed. CSV fills only when both `hoursused` and `progress` are blank. The JSON restore is unchanged. |
| F-10 | Accepted | `softwareRefreshFailureMessage` separates a failure, no match and success. `attemptFallbackResolution` is not called for Software. |
| F-11 | Accepted (by review) | One `IN` query for the Software rows and `withTransaction` when a database is present. The direct path when `database == null` matches `reorderUsers` and `importEntries`. |
| F-13 | Accepted | All three comments now name the four hosts and the 2 s doubling fallback. |

## Orchestrator follow-ups (not for Gemini): done 2026-12-18

- `docs/software_tracking_validation.md`:
  - ✅ added **SW-SRC-13**, Steam / Dolphin kept and Celeste excluded (F-02);
  - ✅ added **SW-SRC-14**, Flathub results in live search (F-07);
  - ✅ extended **SW-SRC-11**, adding as Completed gives `100/100 Hours` (F-06);
  - ✅ extended **SW-DTL-01** step 4, the offline refresh message (F-10), and **SW-EDG-06**, no thin data saved offline (F-04).
- ✅ `docs/software_tracking_feature_plan.md`: the header now points to this tracker and notes the F-02 and F-06 changes.
