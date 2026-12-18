# LX Track List — Software Tracking Feature Implementation Plan

> **For agentic workers:** Implement this plan task by task, in order. Each step uses checkbox (`- [ ]`) syntax so you can track it. Read Part A (the spec) once before Task 1. Every task's requirements include the **Global Constraints** below. (Claude Code workers: use `superpowers:executing-plans` or `superpowers:subagent-driven-development`.)

**Goal:** Add a built-in **Software** category that tracks the apps and programs Alex uses. Progress is counted in hours (+5h per tap, 100h default target), and metadata comes from free, keyless APIs: Wikidata/Wikipedia, Flathub and the App Store.

**Architecture:** `MediaType.SOFTWARE` is a new built-in category that reuses existing `MediaEntry` columns, so there is **no Room migration**. Hours live in the existing `customUnitCurrent` / `customUnitTotal` columns (the same ones Games uses for custom units), and platforms live in the overloaded `gamePlatforms` column behind Software-only helpers. A new `SoftwareMetadataManager` queries Wikidata, Flathub and the App Store in parallel, merges the hits, and enriches the chosen one into `SoftwareDetails`. The Search tab, Detail refresh, Add/Edit linking and a new "Software Sync" job all use that manager.

**Tech Stack:** Kotlin 2.x, Jetpack Compose (Material 3), Room (DB stays at version 25), OkHttp, Gson, Coil, JUnit4 (`app/src/test`).

**Spec:** Part A of this document. The plan argues from it, so implementers read Part A before any task.

| | |
|---|---|
| **Target codebase** | `LXTrackList`, branch `feture/Softwares` (already checked out). App version 1.0.7, DB version 25. |
| **Planned by** | Claude Opus 5.5 (xhigh), 2026-12-17 |
| **Target implementer** | Antigravity, Gemini 4 Hydrogen, thought level **xhigh** |
| **Sanity check** | Grok 4.7: `docs/software_tracking_plan_review.md`. All 12 findings (R-01 to R-12) and the wording changes are applied in this revision. One correction to R-04: `Q218616` is "proprietary software"; the Wikidata item for mobile app is `Q620615`. |
| **Post-implementation fixes** | A code review after Tasks 1–14 led to 12 fixes, tracked in `docs/software_review_fixes_tracker.md`. Where that tracker and this plan disagree, the tracker wins. Notably, F-02 narrows the A.4.2 description rule to descriptions that are *about* a video game, and F-06 starts Software added as Completed (from Search or CSV without hours) at the hours target. |
| **Validation (run after implementation)** | Grok 4.7: `docs/software_tracking_validation.md` has 90 manual cases (2 added after the review fixes) and the unit-test checklist. Grok raised 13 ambiguities while writing it; they are resolved in this revision (validation doc, section 7). |

## Global Constraints

- **No schema change.** `LXTrackListDatabase` stays at `version = 25`. Add no columns and no migration.
- **No new Gradle dependencies.** Use the OkHttp, Gson, Coil and coroutines already in the project.
- **Keyless providers only.** Use no API keys, add no key fields to Settings, and leave `local.properties` alone.
- **Every Wikimedia request** (`www.wikidata.org`, `en.wikipedia.org`) sends `User-Agent: TmdbDnsHelper.USER_AGENT`.
- **Hours:** default total = **100.0**, step = **5.0**, unit label = **"Hours"**. Hours are `Double`, so decimals are allowed.
- **Status labels for Software:** "Using", "Plan to Use", "Completed", "On Hold", "Dropped". Copy the exact strings from the A.1 table.
- **External source strings:** `"Wikidata"`, `"Flathub"`, `"App Store"`. Never `"iTunes"`, because `ExternalSources.canonical("iTunes")` returns Apple Music.
- **Category order:** `SOFTWARE` is the **last** `MediaType` entry, after `MUSIC`, so it shows after Music in every list.
- **Tests:** JUnit4, plain JVM, under `app/src/test/kotlin/com/lx/tracklist/...`. Fixture JSON goes inline as raw strings, in the style of `GameRemoteClientTest.kt`.
- **Test command (Windows):** `.\gradlew.bat :app:testDebugUnitTest --tests "<FQCN>"`. Run the full suite with `.\gradlew.bat :app:testDebugUnitTest`.
- **Commits:** one per task, message prefix `software: `. Don't bump `versionName` / `versionCode`; Alex picks the release number.
- **Existing behaviour must not change.** All existing tests must still pass. A test may only be edited where it lists "all 8 media types" (see Task 1).

## Review Focus

These are the five inputs most likely to bite once Software ships. No user-facing spec line mentions them. Each has a pinning test in the task named.

1. **Silent `else ->` fall-through to anime/movie providers.** Many `when` blocks over `MediaType` end in `else ->` and assume anime/manga. Examples: `externalSyncSourcesFor`, `getDefaultSourceForType`, `SearchResultItem.webUrl` / `openWebLabel`, `DetailViewModel.loadRelatedEntries`, `TachiyomiResolverManager`, the StatsViewModel representative type, and the SettingsScreen default unit. Expected: a Software entry never calls MAL, AniList, Kitsu, MangaDex or TMDB, and never shows "Open MAL". Pinned by `SoftwareRoutingIsolationTest` (Task 3).
2. **Shared platform column collapsing.** `MediaEntry.canonicalizeGamePlatform` turns Windows/macOS/Linux into `"PC"` and Android/iOS into `"Mobile"`. Expected: Software platforms stay `"Windows, macOS, Linux"` through search-add, Add/Edit save, sync and refresh. Pinned by `SoftwareHoursTrackingTest.softwarePlatformsAreNeverGameCanonicalized` (Task 2) and `SoftwareAddEditTest.savingKeepsSoftwarePlatforms` (Task 8).
3. **Hours above the total.** This happens on import, or when the total is lowered after logging hours. Expected: "+" never *reduces* hours; the card shows the real hours; import raises the total to match the hours; Add/Edit refuses a total below the hours used. Pinned by `SoftwareHoursTrackingTest.incrementNeverReducesHoursAboveTotal` (Task 2), `SoftwareImportExportTest.importRaisesTotalToHoursUsed` (Task 12) and `SoftwareAddEditTest.totalBelowHoursUsedIsRejected` (Task 8).
4. **App Store vs Apple Music source.** If an App Store result is stored with source `"iTunes"`, it is canonicalized to Apple Music. Expected: App Store results are stored as `"App Store"`, route to `SyncJob.SOFTWARE`, and open `apps.apple.com`. Pinned by `SoftwareCategoryTest.appStoreSourceIsNotAppleMusic` (Task 1) and `FlathubAndAppStoreParsingTest.appStoreResultUsesAppStoreSource` (Task 5).
5. **Wikimedia 403 / 429.** Wikimedia rejects a missing or generic User-Agent with 403, and returns 429 above 200 req/min (new 2026 limits). Expected: requests carry the app UA, the host limiter spaces requests by at least 350 ms, a 429 pauses the host for `Retry-After`, and search falls back to Flathub and App Store results instead of failing. Pinned by `WikidataSoftwareParsingTest.requestsCarryAppUserAgent` (Task 4) and `SoftwareMetadataMergeTest.searchSurvivesOneProviderFailing` (Task 6).

---

# Part A — Feature Specification

## A.1 Category, placement and wording

| Item | Value |
|---|---|
| Enum | `MediaType.SOFTWARE("Software", "Software", isWatchType = false, isReadType = false)`. `isPlayType` and `isListenType` stay at their default `false`. |
| Position | Last entry (after `MUSIC`). Drawer, Library chips, Home counts, Stats and Settings all follow `MediaType.entries` order. |
| Search category | `SearchCategory.SOFTWARE("Software", "Wikidata / Flathub / App Store")`, last entry. |
| Drawer / search icon | `Icons.Default.Apps` |
| Creator role label | "Developer" |
| `consumeVerb` / `Past` / `Ing` | "Use" / "Used" / "Using" |
| `repeatVerb` / `repeatingLabel` / `repeatedLabel` / `timesRepeatedLabel` | "Revisit" / "Revisiting" / "Revisited" / "Times Revisited" |
| `personalDatesLabel` | "My Usage Dates" |
| `unreleasedBadge` / `unreleasedLabel` | "UNRELEASED" / "Unreleased" |
| `ongoingBadge` / `ongoingLabel` | `null` / `null` |
| `subcategoryPlaceholderExample` | "e.g. Productivity, Dev Tools, Creative..." |
| `alternateTitlePlaceholderExample` | "e.g. Former name or edition (Pro, Community)" |
| Status labels (`MediaStatus.getDisplayLabel(SOFTWARE)`) | WATCHING → **"Using"**, PLAN_TO_WATCH → **"Plan to Use"**, COMPLETED → "Completed", ON_HOLD → "On Hold", DROPPED → "Dropped" (derived from the verbs; no special case) |
| `MediaType.fromStringOrNull` aliases | "SOFTWARE", "SOFTWARES", "APP", "APPS", "APPLICATION", "APPLICATIONS", "PROGRAM", "PROGRAMS" (after normalization). "TOOL" is **not** an alias. |
| `MediaStatus.fromStringOrNull` new aliases | "USING" → WATCHING; "USED" → COMPLETED; "PLAN TO USE", "WANT TO USE" → PLAN_TO_WATCH |
| Custom category subtitle | `"Software • Hours"` |
| Release date label (Add/Edit, Detail) | "Release Date". Single date, like Games/Movies/Music, with no aired range and no airing flag. |
| Library release filter copy | Same as Games/Movies/Music: "Unreleased / Released". `supportsOngoingAiringFilter()` is `false`. |
| Search placeholder | "Search software and apps (Wikidata / Flathub / App Store)..." |
| Search attribution | "Results from Wikidata, Flathub & the App Store" |
| Card platform badge | `"💻 " + first two platforms joined ", " + (" +N" when more)`, e.g. `💻 Windows, macOS +1` |
| Sync job display name | "Software Sync" |
| Detail refresh source label | "Wikidata / Flathub / App Store" |

## A.2 Hours tracking rules

Software tracks a single quantity: **hours used** against a **target total** (default 100h). Persisted representation:

| Column | Software meaning |
|---|---|
| `trackingUnit` | Always `TrackingUnit.CUSTOM` (`TrackingUnit.sanitizeForMediaType(any, SOFTWARE) == CUSTOM`) |
| `customUnitLabel` | Always `"Hours"` when written. Readers ignore the stored label for Software and always show "Hours". |
| `customUnitCurrent` | Hours used (`Double`, ≥ 0) |
| `customUnitTotal` | Target hours. `0.0` or less means "use the default", which is 100.0. |

`MediaEntry.softwareTotalHours(): Double = if (customUnitTotal > 0.0) customUnitTotal else 100.0`.

Wherever this spec says "total" or "target", it means `softwareTotalHours()`, never the raw `customUnitTotal` column. A stored `0.0` means 100. Do **not** use `getEffectiveCustomUnitTotal()`: for the "Hours" label it returns `durationMinutes / 60` or `0`, never 100.

**Invariant:**
- Reaching the target from **+** or from the Detail "set hours" dialog marks the entry Completed. This applies from Using, On Hold or Dropped, and sets `finishDate` when it was null (the existing `applyIncrementCompletion` behaviour).
- Marking Completed by any path (Detail status picker, Library batch bar, Finish Revisit) sets hours to `max(hours used, target)`. Hours already above the target are never reduced.
- Dropping below the target from Completed (by **−** or by setting hours) moves the entry back to **Using**.
- The Add/Edit form is the only exception: it saves exactly the status and hours the user typed, as Games does.

Unlike Games, picking Completed from the status picker changes the hours here. That is deliberate (it keeps the Stats "Hours Used" figure consistent with completed cycles) and is listed as an open decision in Part D.

| Action | Before | After |
|---|---|---|
| **+** (card or Detail) | 0h, Using | 5h, Using |
| **+** | 12.5h | 17.5h |
| **+** | 97h of 100, Using | 100h, **Completed**, `finishDate` set if it was null |
| **+** | 100h of 100, Completed | unchanged (only `updatedAt` changes) |
| **+** | 120h of 100 (legacy/import) | 120h, Completed. Hours are **never reduced.** |
| **+** while Revisiting | 95h, `isRewatching = true`, rewatchCount 1 | 100h, Completed, rewatchCount 2, `isRewatching = false` |
| **+** on "Plan to Use" | 0h, Plan to Use | The UI asks to move it to Using; this already happens for every type except Movie/Music (`shouldPromptStatusOnIncrement()`). |
| **−** | 100h, Completed | 95h, **Using** |
| **−** | 50h, On Hold | 45h, On Hold |
| **−** | 3h | 0h (clamped) |
| Detail "Set hours" = 42.5 | 10h, Using | 42.5h, Using |
| Detail "Set hours" = 250 | 10h of 100, Using | 100h, Completed (capped at the target) |
| Detail "Set hours" = 130 | 120h of 100 (legacy/import), Completed | 120h, Completed. The upper bound is `max(target, current hours)`, so stored hours are never cut. |
| Detail "Set hours" = 40 | 100h, Completed | 40h, **Using** |
| Detail "Set hours" negative or blank | 30h, On Hold | 0h, On Hold. Status changes only by the Completed → Using rule above (e.g. 100h Completed → 0h, Using). |
| Mark Completed (status picker, batch bar, Finish Revisit) | 40h of 100 | 100h, Completed |
| Mark Completed | 120h of 100 | 120h, Completed (never reduced) |
| Cancel Revisit (snapshot exists) | 30h, Revisiting | Unchanged existing behaviour: `applyCancelRewatch` restores the snapshot's hours, status and dates |
| Cancel Revisit (no snapshot, e.g. after an app restart) | 30h of 100, Revisiting | Existing fallback: `fillCompletedProgressTotals` then Completed, so 100h, Completed, `isRewatching = false` (120h of 100 stays 120h) |
| Start Revisit | 100h, Completed | 0h, Using, `isRewatching = true` (existing `applyStartRewatch` already zeroes `customUnitCurrent`) |

**Display:**
- `displayProgress` = `"<used>/<total> Hours"`, with both values formatted by `MediaEntry.formatCustomUnitValue`. Examples: `"0/100 Hours"`, `"35/100 Hours"`, `"12.5/100 Hours"`, `"35/250 Hours"`, `"120/100 Hours"`.
- `progressFraction` = `(used / total).coerceIn(0f, 1f)`.
- Quick-step label: `"+5h"`. Accessibility text: `"+5h Progress"`.
- Detail hero: current = used, total = total, unit "Hours", subtitle "Hours used". The hero number keeps decimals the same way the card does: 12.5h shows "12.5", 35h shows "35". Today only Game custom units keep decimals (`DetailScreen.kt:1077` and the dialog prefill at `:914`); Software must be added there.
- Detail edit prompt: "Enter hours used".

**Time stats:**
- Spent minutes = `(used + rewatchCount × softwareTotalHours()) × 60`. Start Revisit zeroes the counter, so each finished cycle counts as one full target.
- Remaining minutes = `(softwareTotalHours() − used).coerceAtLeast(0) × 60`. This is 0 when Completed or Dropped (existing early return at `MediaEntry.kt:412`).

**Add/Edit form (Software section):**
- "Hours used": decimal field. Blank or negative saves 0h (`normalizeSoftwareHours()` clamps it); this is not a validation error.
- "Total hours": decimal field with placeholder "100". Blank saves `customUnitTotal = 100.0`, then `normalizeSoftwareHours()` runs.
- Validation, checked in this order; `<used>` is formatted with `MediaEntry.formatCustomUnitValue`:
  1. total ≤ 0: `"Total hours must be greater than 0."`
  2. total > 99,999: `"Total hours must be at most 99999."`
  3. total < hours used: `"Total hours must be at least the hours used (<used>h)"`

## A.3 Data mapping (no migration)

| `MediaEntry` field | Software content | Source priority (first non-blank wins) |
|---|---|---|
| `title` | Name. The user's title is never overwritten by sync. | Search pick |
| `alternateTitle` | Other provider names and Wikidata aliases (newline-separated, existing merge rules) | Wikidata aliases, Flathub name, App Store name |
| `creator` | Developer(s), joined with ", " | Wikidata P178 labels, Flathub `developer_name`, App Store `sellerName` / `artistName` |
| `description` | Body text plus metadata lines (see below) | Wikipedia intro extract, Flathub description (HTML → text), App Store description (first 1,200 chars), Wikidata one-line description |
| `tags` | Categories (", " separated) | Flathub `categories` (CamelCase split, e.g. "3DGraphics" → "3D Graphics"), App Store `genres`, Wikidata P136 labels. Add "Open Source" when the license is free (Flathub `is_free_license`, or the Wikidata P31/P275 label contains "free software" / "open-source"). Dedupe case-insensitively and keep at most 8. |
| `coverImageUri` | App icon / logo | Flathub largest icon, App Store `artworkUrl512`, Wikidata P154 logo via `https://commons.wikimedia.org/wiki/Special:FilePath/<file>?width=512`, Wikipedia thumbnail |
| `airedStartDate` | Initial release | Wikidata earliest P577, else P571; App Store `releaseDate` |
| `gamePlatforms` (overloaded) | Software platforms, via `SoftwarePlatforms.format(SoftwarePlatforms.fromProvider(...))` | Wikidata P306 + P400 labels, App Store (iOS → `"iOS"`, plus `"iPadOS"` when `supportedDevices` has an iPad; Mac → `"macOS"`), Flathub → `"Linux"`. The union of all sources is canonicalized. |
| *(license, in the description)* | License line | Wikidata P275 labels (several joined with ", "), else Flathub `project_license` |
| `externalId` / `externalSource` | Anchor ID | Wikidata QID (`"Q173136"`, `"Wikidata"`), Flathub app ID (`"org.blender.Blender"`, `"Flathub"`), App Store track ID (`"1232780281"`, `"App Store"`) |
| `externalScore` / `externalScoreSource` | Rating on a 0–10 scale | App Store `averageUserRating × 2` (only when `userRatingCount ≥ 5`), with source `"App Store"`; otherwise null |
| `trackingUnit`, `customUnitLabel`, `customUnitCurrent`, `customUnitTotal` | Hours (A.2) | Defaults `CUSTOM`, `"Hours"`, `0.0`, `100.0` |
| `relatedEntriesJson` | Not used in v1 (always `null` / empty) | — |
| `originalLanguage` | Not fetched. `getEffectiveLanguage()` falls back to `"en"`. | — |
| `durationMinutes`, `movieSeries*`, `musicAlbumId`, game franchise fields | Unused | — |

**Description format.** Built by `buildSoftwareDescriptionWithMetadata`. Lines are omitted when empty. Any existing metadata lines are stripped from the body first so refreshes don't duplicate them.

```
<body text>

Developer: Blender Foundation
Publisher: <Wikidata P123 labels, when present>
License: GNU General Public License, version 3.0 or later
Latest version: 5.3
Website: https://www.blender.org
Wikipedia: https://en.wikipedia.org/wiki/Blender_(software)
```

The `Wikipedia:` line is written only when the body is the Wikipedia extract. It is the CC BY-SA attribution for that text. The URL is `https://en.wikipedia.org/wiki/` plus the enwiki title, with spaces turned into `_` and the rest URL-encoded except `(`, `)` and `_`.

The existing `MediaEntry.CREDIT_LINE_REGEX` already accepts `Developer:` / `Publisher:`, so Library and Home search find software by developer with no change. `MediaEntry.softwareWebsiteUrl()` reads the `Website:` line back for the "Open" menu, and `MediaEntry.softwareWikipediaUrl()` reads the `Wikipedia:` line.

**Platforms.** `SoftwarePlatforms.CANONICAL = listOf("Windows", "macOS", "Linux", "Android", "iOS", "iPadOS", "ChromeOS", "Web")`. Provider values are mapped by case-insensitive matching, checked in this order:

1. "windows phone" / "windows mobile" → dropped.
2. "windows" → Windows.
3. "macos" / "mac os" / "os x" → macOS.
4. "linux" / "ubuntu" / "debian" / "fedora" / "flatpak" → Linux.
5. "android" → Android.
6. "ipados" / "ipad" → iPadOS.
7. "ios" / "iphone" → iOS.
8. "chromeos" / "chrome os" → ChromeOS.
9. "web" / "browser" → Web.
10. Anything else → dropped.

Provider data therefore only ever yields canonical names. In Add/Edit the user may also type custom platforms, which are kept verbatim, like Games' custom platforms. Formatting sorts canonical names first, in `CANONICAL` order, then custom names alphabetically, and dedupes case-insensitively.

## A.4 Metadata providers

### A.4.1 Options considered (verified live on 2026-12-17)

| Provider | Cost / auth | Limits | Good for | Gaps | Verdict |
|---|---|---|---|---|---|
| **Wikidata Action API** (`www.wikidata.org/w/api.php`: `wbsearchentities`, `wbgetentities`) | Free, no key; **User-Agent required** (Wikimedia UA policy) | 2026 limits: 10 req/min for unidentified clients, **200 req/min with a compliant UA**, ≤ 3 concurrent; honour `Retry-After` on 429 | Universal identity (QID), developer, publisher, license, OS/platform, website, logo, release date, latest version (preferred-rank P348), **cross-IDs: Flathub ID P4655, App Store ID P3861**, Play Store ID P3418 | Claims reference QIDs, so labels cost one extra batched call; search also returns non-software items | **Primary.** Identity and facts |
| **Wikipedia** (`en.wikipedia.org/w/api.php?action=query&prop=extracts\|pageimages`) | Free, no key; UA required | Same Wikimedia limits | Best human-readable description (intro extract) and a thumbnail | Needs an enwiki sitelink from Wikidata. RESTBase `/api/rest_v1/page/summary` is deprecated (no date), so use the Action API. | **Primary description** |
| **Flathub API v2** (`flathub.org/api/v2`: `POST /search`, `GET /appstream/{id}`) | Free, no key | None documented; be polite (300 ms) | Clean summary and description, SPDX license, developer, **good square icons**, categories, homepage, latest version | Linux/Flatpak apps only; no ratings; no release date | **Secondary.** Icons, desktop apps |
| **App Store (iTunes Search API)** (`itunes.apple.com/search?media=software&entity=software\|desktopSoftware`, `/lookup?id=`) | Free, no key | **~20 calls/min** (documented) | iOS/iPadOS/macOS apps: description, `artworkUrl512`, rating (`averageUserRating`, `userRatingCount`), version, `releaseDate`, genres, price, `sellerUrl` | Store apps only. Relevance for desktop-only apps is weak (a search for "blender" returned an unrelated CAD app). The `iTunes` source name collides with Apple Music (Review Focus #4). | **Tertiary.** Mobile/Mac apps, ratings |
| GitHub REST (`api.github.com/search/repositories`) | Free; optional token | **10 searches/min** and 60 req/h unauthenticated | Open-source repos: stars, topics, license, homepage | Rate limits are too tight for a no-key mobile app; repos aren't products | Out of scope v1 (possible later "GitHub token" opt-in) |
| Homebrew formulae API (`formulae.brew.sh/api/cask/{token}.json`) | Free | None stated | Mac casks: desc, homepage, version | **No search endpoint** (needs the whole multi-MB index) | Not recommended |
| Chocolatey OData (`community.chocolatey.org/api/v2`) | Free | ~20 req/min per IP; filtering "only via supported tools" | Windows packages | Undocumented query syntax, strict limits | Not recommended |
| Simple Icons CDN (`cdn.jsdelivr.net/npm/simple-icons@v16/icons/<slug>.svg`) | Free (CC0 repo; trademarks apply) | CDN | Brand SVG logos | SVG, so Coil needs an SVG decoder (a new dependency); slug guessing | Not in v1 |
| Clearbit Logo API | — | — | — | **Shut down 2025-12-01** | Do not use |

### A.4.2 Chosen chain

**Search** (user types a query and submits): three independent coroutines run in parallel, each with its own `Result`:

1. **Wikidata:** `wbsearchentities` (limit 10), then one batched `wbgetentities` (`props=labels|descriptions|aliases|claims|sitelinks`, `languages=en`, `sitefilter=enwiki`). Keep only *software* items (rule below), then fetch one batched label call for the developer QIDs. At most 3 calls.
2. **Flathub:** `POST /search?locale=en` with `{"query": q, "hits_per_page": 10, "page": 1}`. 1 call.
3. **App Store:** `entity=software` (limit 5), then `entity=desktopSoftware` (limit 5), both with `country=us`. 2 calls.

Then `mergeSearchResults` runs, and the top 20 are kept.

**"Is software" rule for Wikidata items.** The exclusion is checked first and always wins: exclude an item when P31 contains `Q7889` (video game) or its English description contains "video game". Otherwise keep it when either:
- its claims contain at least one of P348, P306, P400, P277, P1324, P4655, P3861, P3418, P178; or
- P31 contains one of `Q7397` (software), `Q166142` (application software), `Q620615` (mobile app), `Q218616` (proprietary software) or `Q506883` (free and open-source software). These IDs were verified live; they cover thin items that only state "instance of software".

(Search for "Blender" returns the 3D suite and drops the German municipality and the surname.)

**Merging.** Two hits are the same software when any of these holds:
- (a) Wikidata P4655 equals Flathub `app_id`.
- (b) Wikidata P3861 equals the App Store `trackId`.
- (c) Normalized titles are equal **and** both developers are non-blank **and** they loosely match. Titles are normalized by lowercasing, stripping ®/™, and cutting at the first `" - "` or `": "`. Developers loosely match when they are case-insensitive equal or one contains the other. Two hits with the same title and a blank developer on either side stay separate unless (a) or (b) matched.

The merged hit keeps the anchor source with priority **Wikidata > Flathub > App Store** and fills blank fields from the others. Field priority follows the A.3 table.

**Ranking:**
1. Normalized title exactly equals the normalized query.
2. Has a Wikidata QID.
3. Has an icon.
4. Provider order (Wikidata, Flathub, App Store).

**Details** (on Add to Library, Detail refresh and Sync), `getSoftwareDetails`:
- **Wikidata QID known:** `wbgetentities` for the QID, then one batched label call for every referenced QID (P178, P123, P275, P306, P400, P31, P136), then the Wikipedia intro for the enwiki sitelink (`prop=extracts|pageimages&exintro=1&explaintext=1&exchars=1200&piprop=thumbnail&pithumbsize=512&formatversion=2`).
- **Flathub ID known** (from the hit or P4655): `GET /appstream/{id}?locale=en`.
- **App Store ID known** (from the hit or P3861): `GET /lookup?id={id}&country=us`.
- Each fetch is optional; a failed one is skipped. `mergeDetails` applies the A.3 priority table.

**Rate limits and headers:**
- Add `HostRateLimiter` intervals: `www.wikidata.org` 350 ms, `en.wikipedia.org` 350 ms, `flathub.org` 300 ms. `itunes.apple.com` already has 300 ms (`MIN_ITUNES_INTERVAL_MS`), shared with Music. **Do not change it**, or Music sync slows down.
- Add `www.wikidata.org` and `en.wikipedia.org` to the 429-pause host set, honouring `Retry-After` and capped by `MAX_PAUSE_MS`.
- During **Software Sync**, `SoftwareSyncManager` also waits 3,000 ms before each App Store request, to stay under ~20/min.
- All Wikimedia calls send `TmdbDnsHelper.USER_AGENT`.

**Failure behaviour:**
- A provider that fails or times out contributes nothing. The search still returns the other providers' hits.
- Only when all three fail does search fail, with the message: `"Couldn't reach Wikidata, Flathub, or the App Store. Please check your connection and try again."`
- An empty merge (every provider succeeded with no hits) shows the existing empty-results state.

**Attribution:** search footer `"Results from Wikidata, Flathub & the App Store"`. Wikidata is CC0. Wikipedia text is CC BY-SA, so it is attributed by the `Wikipedia:` description line (A.3) and the Detail Open menu's "Wikipedia" option (A.6).

## A.5 Search and add flow

- Selecting **Software** in the Search tab category bar shows the A.1 placeholder. There is **no Discovery menu** for Software, because no free provider offers trending software lists. Hide the discovery entry point for `SearchCategory.SOFTWARE`, and make every Discovery `when` branch for it a no-op or empty value.
- **Result card subtitle** (`formatSearchCardSubtitle`): `"Developer: <developer> • <year> • <platforms>"`, with up to 3 platforms joined `" • "` plus `" +N"`. Unknown parts are omitted.
- **Preview sheet units** (`formatSearchPreviewUnits`): platforms joined `" • "`, then license when known, e.g. `"Windows • macOS • Linux • GPL-3.0"`.
- **"Open" button:** label "Open Wikidata" / "Open Flathub" / "Open App Store".
  - Wikidata URL: `https://www.wikidata.org/wiki/<QID>`.
  - Flathub URL: `https://flathub.org/apps/<appId>`.
  - App Store URL: the hit's `trackViewUrl`, else `https://apps.apple.com/app/id<trackId>`.
- **Add to Library:** the status is whatever the user picks in the existing add sheet, as for every other category. `toMediaEntry`'s default of Plan to Use applies only when no status is passed. Then call `getSoftwareDetails(hit)`. If that fails, fall back to the hit itself, so the add still succeeds. Then build the entry with `SoftwareSearchResult.toMediaEntry(..., details)` using the hours defaults (A.2).
- **"Already in library" detection** uses the existing `matchesExternal` (title + year fallback; different sources fall through to the title check). For Software it then also requires `MediaRepository.isSoftwareIdentityCompatible`: when both developers are non-blank they must loosely match (same rule as A.4.2 (c)). So two different apps called "Notes" are not treated as one, but the same app saved from two providers still is.

## A.6 Library, card, Detail, Add/Edit, Stats

- **Card:**
  - Platform badge (A.1).
  - Progress text is `displayProgress` and the bar is `progressFraction`.
  - The quick-step button shows "+5h".
  - **Covers:** Software covers are square icons, so the poster box draws them with `ContentScale.Fit` plus 12 dp padding on the existing surface colour instead of `Crop`. This applies on cards and in the Detail header, so logos aren't cut off.
- **Detail:**
  - Hero and edit dialog per A.2.
  - Platform chips, rendered like the game chips but from `getSoftwarePlatformList()`.
  - "Release Date".
  - Description with metadata lines.
  - Refresh from source (A.7).
  - The "Open" menu offers, in this order: "Wikidata" (always; a search page when the entry has no QID), "Wikipedia" (only when the description has a `Wikipedia:` line), "Flathub" (always; a search page unless the source is Flathub), "App Store" (only when the source is App Store), and "Official website" (only when the description has a `Website:` line). Exact URLs are in Task 10.
  - Related section: nothing is fetched; it stays hidden as it does for any entry with no related items.
- **Add/Edit Software section:**
  - "Platforms" chip picker: preset chips are `SoftwarePlatforms.CANONICAL`, plus a free-text field for custom values.
  - "Hours used" field and "Total hours" field (A.2).
  - Category switch rules in A.8.
  - The existing "Sync from External DB" button searches Wikidata, Flathub and App Store for Software.
- **Library:** the release filter copy is the Games one. The platform filter stays Games-only in v1, and Software entries pass through it untouched.
- **Stats:**
  - Software has its own summary with representative type `SOFTWARE`, so labels read "Using" / "Plan to Use" / "Revisited".
  - A **"Hours Used"** figure equals the sum of `calculateSpentTimeMinutes() / 60` over Software entries.
  - The All-categories totals include Software time.
- **Home:** counts come from `MediaType.entries`, so nothing extra is needed beyond the compile fixes.

## A.7 Sync and refresh (consistent with other categories)

- **Detail → "Refresh metadata":** `SoftwareMetadataManager.resolveSoftwareMetadataForSync(entry, skipIdLookup = forceReLink)`, then `SoftwareSyncManager.applySyncedSoftwareDetails(..., forceRefresh = true)`.
  - Message on success: `detailRefreshResultMessage(changed, "<source> (<title>)")`.
  - Message on no match: `No matching software found for "<title>"`.
- **Settings → Metadata sync → "Software Sync" card:** buttons "Fetch Missing" and "Re-fetch All" (the same labels as the Music card, `SettingsScreen.kt:4296-4310`), with the same UI, foreground service, notification channel and logs as the "Music Sync" card. Card description: "Fetches app icons, developers, descriptions, platforms, licenses, release dates and links for Software from Wikidata, Wikipedia, Flathub and the App Store." "Re-fetch All" asks for confirmation first, as every other card does.
  - Eligible entries: `isSoftwareSource(entry)`.
  - `needsSync` is true when the cover, creator or description is blank, using `SyncJobReadiness.evaluateNeedsSync`.
- **Home / Library pull-to-refresh** groups `SyncJob.SOFTWARE` entries into `SoftwareSyncManager`, as they do for Music.
- **Preservation rules** for `applySyncedSoftwareDetails`:
  - Never change `status`, `score`, hours fields, personal dates, `userComments`, `isFavorite`, categories, or `title`.
  - Platforms: take the union, keeping the user's existing order first.
  - `creator`, `description`, `tags` and `airedStartDate`: fill when blank; replace when `forceRefresh`.
  - Cover: fill when blank; replace when `forceRefresh && replaceCustomCovers`, or when the current cover is a remote `http(s)` URL and `forceRefresh` is true.
  - `externalId` / `externalSource`: set when missing; keep otherwise.
  - Provider titles merge into `alternateTitle` via `MetadataMergeRules.mergeStoredAlternateTitles`.
  - Stamp `lastMetadataSyncAt = now`.

## A.8 Import/export, type switching, edge cases

- **JSON backup:** Software round-trips through the existing Gson DTOs, since every field already exists. `JsonImporter` defaults the unit for SOFTWARE to `CUSTOM` and applies `MediaEntry.normalizeSoftwareHours()`, which:
  - sets the label to "Hours";
  - sets the total to 100 when it is ≤ 0;
  - raises the total to the hours used when the hours exceed it.

  Older app versions (≤ 1.0.7) read `SOFTWARE` as ANIME through `Converters.toMediaType`'s fallback, so a backup made with Software entries must not be restored into an older build. Note this in the README.
- **CSV import:**
  - Type and status aliases come from A.1.
  - Hours used come from the `progress` column, else the new optional header `hoursused` / `usedhours`.
  - The total comes from the new optional header `totalhours` / `targethours`, defaulting to 100.
  - `normalizeSoftwareHours()` is applied.
  - The existing `hours` column keeps its Games meaning ("time to beat") and is **not** read for Software.
- **Category switch in Add/Edit** (`applyCategorySwitch` / `describeCategorySwitchChanges`):
  - **Into Software from Game with a custom "Hours" unit:** keep hours used and total; clear platforms. Warning: "Platforms will clear".
  - **Into Software from anything else:** unit `CUSTOM`, label "Hours", hours `0.0`, total `100.0`; platforms cleared. Warning: "Tracking will switch to Hours (100h target)".
  - **Software → Game:** keep `CUSTOM` / "Hours" / hours / total (Games support custom Hours); clear platforms. Warning: "Platforms will clear".
  - **Software → any other type:** reset the hours fields. Warnings: "Hours progress will reset", plus "Platforms will clear" when there were any.
- **Dedupe / compatibility:** `MediaRepository.isMediaTypeCompatible(SOFTWARE, x)` is true only for `x == SOFTWARE`. This already holds, because every type flag is false. A Software "Blender" never merges with any other type. Within Software, import dedupe also calls the new `isSoftwareIdentityCompatible` wherever `isMusicIdentityCompatible` is called today (`MediaRepository.kt:906` and `:940`).
- **Custom category named "Software":** "Software" becomes a reserved name for *new* custom categories (`validateCustomCategoryName` already rejects built-in names). An *existing* custom category called "Software" keeps working and appears next to the built-in one. v1 does no automatic migration; the user can move entries with the Library batch "change category" action.

## A.9 Out of scope for v1

Discovery/trending for Software; related software (alternatives, forks); GitHub/Homebrew/Chocolatey/Play Store providers; automatic usage tracking from Android UsageStats; a Library platform filter for Software; per-platform hours; SVG logos; a cloud cache.

---

# Part B — File map

| File | Responsibility | Task |
|---|---|---|
| `data/model/MediaType.kt` | `SOFTWARE` entry, verbs, labels, aliases | 1 |
| `data/model/MediaStatus.kt` | Use-verb aliases | 1 |
| `data/model/TrackingUnit.kt` | `SOFTWARE_UNITS`, sanitize → CUSTOM | 1 |
| `data/model/CustomCategory.kt` | `"Software • Hours"` subtitle | 1 |
| `data/model/ExternalSources.kt` | `WIKIDATA`, `FLATHUB`, `APP_STORE` + canonical + editable sources | 1 |
| `data/remote/SyncRouter.kt` | `SyncJob.SOFTWARE`, routing | 1 |
| `ui/detail/DetailViewModel.kt` | `DetailRefreshProvider.SOFTWARE`; set-progress; complete fill; refresh; related | 1, 3, 7, 10 |
| `ui/search/SearchViewModel.kt` | `SearchCategory.SOFTWARE`, formatters, search, add | 1, 9 |
| *(all other files with exhaustive `when` over `MediaType` / `SearchCategory` / `SyncJob` / `DetailRefreshProvider`)* | compile-safe branches (A.1 values or the Task 1 interim values) | 1 |
| `data/model/MediaEntry.kt` | Hours model, `softwareTotalHours`, `normalizeSoftwareHours`, `softwareWebsiteUrl`, `getSoftwarePlatformList` | 2 |
| `data/model/SoftwarePlatforms.kt` (new) | Platform canonicalization and formatting | 2 |
| `edit/ExternalDbSearch.kt`, `edit/AddEditViewModel.kt`, `remote/TachiyomiResolverManager.kt`, `remote/JikanSyncManager.kt`, `stats/StatsViewModel.kt`, `settings/SettingsScreen.kt` | `else ->` leak guards | 3 |
| `data/remote/SoftwareModels.kt` (new) | `SoftwareSearchResult`, `SoftwareDetails`, description builder, `toMediaEntry` | 4 |
| `data/remote/WikidataApiClient.kt` (new) | Wikidata and Wikipedia requests and parsers | 4 |
| `data/remote/HostRateLimiter.kt` | Intervals and 429 pause for the new hosts | 4 |
| `data/remote/FlathubApiClient.kt` (new) | Flathub search and appstream | 5 |
| `data/remote/AppStoreSoftwareApiClient.kt` (new) | iTunes Search (software) and lookup | 5 |
| `data/remote/SoftwareMetadataManager.kt` (new) | Parallel search, merge, rank, details, sync resolution | 6 |
| `ui/detail/DetailScreen.kt` | Progress info, prompt, chips, cover fit | 7, 11 |
| `ui/edit/AddEditViewModel.kt`, `ui/edit/AddEditScreen.kt` | Software form, validation, switch rules, DB link | 8 |
| `ui/search/SearchScreen.kt`, `ui/search/SearchDiscoverySheet.kt` | Software search UI, no discovery | 9 |
| `util/ExternalLinkHelper.kt` | `buildSoftwareOpenOptions` | 10 |
| `ui/components/MediaCard.kt`, `ui/stats/*`, `ui/library/*` | Card badge and cover fit, Stats hours, filter copy | 11 |
| `data/importer/CsvImporter.kt`, `data/importer/JsonImporter.kt` | Hours import rules | 12 |
| `data/remote/SoftwareSyncManager.kt` (new), `SyncForegroundService.kt`, `util/NotificationHelper.kt`, `ui/settings/*`, `ui/home/HomeViewModel.kt`, `ui/library/LibraryViewModel.kt`, `data/local/SyncJobLogs.kt` | Software Sync job | 13 |
| `README.md`, `docs/Entity-Field-Source-Reference.md` | Docs | 14 |

All paths are relative to `app/src/main/kotlin/com/lx/tracklist/`, except the docs and tests.

---

# Part C — Tasks

### Task 1: Software category exists and the app compiles

**Files:**
- Modify: `data/model/MediaType.kt`, `data/model/MediaStatus.kt`, `data/model/TrackingUnit.kt`, `data/model/CustomCategory.kt`, `data/model/ExternalSources.kt`, `data/remote/SyncRouter.kt`, `ui/search/SearchViewModel.kt` (`SearchCategory`), `ui/detail/DetailViewModel.kt` (`DetailRefreshProvider`), `ui/components/CategorySelectorDrawer.kt`, and every other file the compiler flags (see Step 5)
- Modify test: `app/src/test/kotlin/com/lx/tracklist/data/model/MediaTypeTest.kt` (the "all 8 media types" tests now cover 9)
- Create test: `app/src/test/kotlin/com/lx/tracklist/data/model/SoftwareCategoryTest.kt`

**Interfaces:**
- Produces:
  - `MediaType.SOFTWARE`
  - `SearchCategory.SOFTWARE`
  - `SyncJob.SOFTWARE("Software Sync")`
  - `DetailRefreshProvider.SOFTWARE`
  - `ExternalSources.WIKIDATA = "Wikidata"`, `ExternalSources.FLATHUB = "Flathub"`, `ExternalSources.APP_STORE = "App Store"`
  - `TrackingUnit.SOFTWARE_UNITS: List<TrackingUnit> = listOf(CUSTOM)`

- [ ] **Step 1: Write the failing test** `SoftwareCategoryTest`

```kotlin
@Test fun softwareLabelsAndVerbs() {
    assertEquals(MediaType.SOFTWARE, MediaType.entries.last())
    assertEquals("Software", MediaType.SOFTWARE.displayName)
    assertEquals("Software", MediaType.SOFTWARE.singularName)
    assertFalse(MediaType.SOFTWARE.isWatchType || MediaType.SOFTWARE.isReadType ||
        MediaType.SOFTWARE.isPlayType || MediaType.SOFTWARE.isListenType)
    assertEquals("Developer", MediaType.SOFTWARE.getCreatorRoleLabel())
    assertEquals(listOf("Use", "Used", "Using"),
        listOf(MediaType.SOFTWARE.consumeVerb(), MediaType.SOFTWARE.consumeVerbPast(), MediaType.SOFTWARE.consumeVerbIng()))
    assertEquals(listOf("Revisit", "Revisiting", "Revisited", "Times Revisited"),
        listOf(MediaType.SOFTWARE.repeatVerb(), MediaType.SOFTWARE.repeatingLabel(),
            MediaType.SOFTWARE.repeatedLabel(), MediaType.SOFTWARE.timesRepeatedLabel()))
    assertEquals("My Usage Dates", MediaType.SOFTWARE.personalDatesLabel())
    assertEquals("UNRELEASED", MediaType.SOFTWARE.unreleasedBadge())
    assertNull(MediaType.SOFTWARE.ongoingBadge())
    assertEquals(listOf("Using", "Plan to Use", "Completed", "On Hold", "Dropped"),
        MediaStatus.entries.map { it.getDisplayLabel(MediaType.SOFTWARE) })
}

@Test fun softwareTypeAndStatusAliases() {
    listOf("SOFTWARE", "software", "Softwares", "app", "Apps", "application", "Applications", "program", "PROGRAMS")
        .forEach { assertEquals(it, MediaType.SOFTWARE, MediaType.fromStringOrNull(it)) }
    assertNull(MediaType.fromStringOrNull("tool"))
    assertEquals(MediaStatus.WATCHING, MediaStatus.fromStringOrNull("USING"))
    assertEquals(MediaStatus.COMPLETED, MediaStatus.fromStringOrNull("used"))
    assertEquals(MediaStatus.PLAN_TO_WATCH, MediaStatus.fromStringOrNull("Plan to Use"))
    assertEquals(MediaStatus.PLAN_TO_WATCH, MediaStatus.fromStringOrNull("want_to_use"))
}

@Test fun softwareUnitsSourcesRoutingAndCategory() {
    assertEquals(TrackingUnit.CUSTOM, TrackingUnit.sanitizeForMediaType(TrackingUnit.CHAPTERS, MediaType.SOFTWARE))
    assertEquals(TrackingUnit.CUSTOM, TrackingUnit.sanitizeForMediaType(TrackingUnit.PERCENTAGE, MediaType.SOFTWARE))
    assertEquals("Software • Hours", CustomCategory(name = "Work Apps", mediaType = MediaType.SOFTWARE).summarySubtitle())
    assertEquals("\"Software\" is a reserved category name.", validateCustomCategoryName("Software"))
    assertEquals(listOf("Wikidata", "Flathub", "App Store"), ExternalSources.editableDatabaseSourcesFor(MediaType.SOFTWARE))
    assertEquals(SyncJob.SOFTWARE, SyncRouter.jobFor(MediaEntry(title = "Blender", mediaType = MediaType.SOFTWARE, status = MediaStatus.WATCHING)))
    assertEquals("Software Sync", SyncJob.SOFTWARE.displayName)
    assertEquals(MediaType.SOFTWARE, SearchCategory.SOFTWARE.toMediaType())
    assertEquals("Wikidata / Flathub / App Store", SearchCategory.SOFTWARE.sourceName)
}

@Test fun appStoreSourceIsNotAppleMusic() {
    assertEquals("Wikidata", ExternalSources.canonical("wikidata"))
    assertEquals("Flathub", ExternalSources.canonical("FLATHUB"))
    assertEquals("App Store", ExternalSources.canonical("app store"))
    assertEquals("App Store", ExternalSources.canonical("APPSTORE"))
    assertEquals("App Store", ExternalSources.canonical("APP_STORE"))
    assertEquals("Apple Music", ExternalSources.canonical("iTunes")) // unchanged
}
```

- [ ] **Step 2: Run it to confirm it fails to compile**

Run: `.\gradlew.bat :app:testDebugUnitTest --tests "com.lx.tracklist.data.model.SoftwareCategoryTest"`
Expected: compilation FAILS with `Unresolved reference: SOFTWARE`.

- [ ] **Step 3: Add the enum entries, labels and aliases**

Implement every A.1 row:
- `MediaType` and all its `when` functions.
- `MediaStatus.fromStringOrNull` aliases.
- `TrackingUnit.SOFTWARE_UNITS`, plus a sanitize rule: `mediaType == MediaType.SOFTWARE -> TrackingUnit.CUSTOM`.
- `CustomCategory.summarySubtitle`.
- `ExternalSources`: constants, canonical cases `"WIKIDATA"`, `"FLATHUB"`, `"APP STORE"`, `"APPSTORE"`, `"APP_STORE"`, and `editableDatabaseSourcesFor(SOFTWARE)`.
- `SyncJob.SOFTWARE`, plus `SyncRouter.jobFor`: `MediaType.SOFTWARE -> SyncJob.SOFTWARE`.
- `SearchCategory.SOFTWARE` (last) and `toMediaType`.
- `DetailRefreshProvider.SOFTWARE` (last).

- [ ] **Step 4: Add the hours model stubs that Step 5 depends on**

Add to `MediaEntry`, in its companion:
- `const val SOFTWARE_DEFAULT_TOTAL_HOURS = 100.0`
- `const val SOFTWARE_HOURS_STEP = 5.0`
- `const val SOFTWARE_HOURS_LABEL = "Hours"`

Add the instance function `fun softwareTotalHours(): Double` (A.2 formula). Task 2 fills in the behaviour. In this task, every MediaEntry `when` branch for `SOFTWARE` returns the **interim** value from the table below.

- [ ] **Step 5: Compile and fix every exhaustive `when`**

Run: `.\gradlew.bat :app:compileDebugKotlin`. For each "`when` expression must be exhaustive" error, add a `SOFTWARE` branch. Use the **final** value where A.1 / A.6 gives one. Otherwise use the **interim** value below; the task in the right-hand column replaces it.

| Site | SOFTWARE branch | Final in |
|---|---|---|
| `MediaEntry.calculateSpentTimeMinutes` / `calculateRemainingTimeMinutes` | `0.0` | Task 2 |
| `MediaEntry.displayProgress` | `status.getDisplayLabel(mediaType)` | Task 2 |
| `MediaEntry.knownProgressFraction` / `hasCurrentProgress` | `null` / `false` | Task 2 |
| `MediaEntry.incrementProgress` / `decrementProgress` | `copy(updatedAt = now)` | Task 2 |
| `MediaEntry.getEffectiveLanguage` fallback | `"en"` (final) | — |
| `DetailScreen.resolveDetailProgressInfo` | `ProgressInfo(entry.customUnitCurrent, entry.softwareTotalHours(), MediaEntry.formatCustomUnitValue(entry.softwareTotalHours()), "Hours", "Hours used")` (final) | — |
| `DetailScreen.progressEditPrompt` | `"Enter hours used"` (final) | — |
| `DetailScreen.formatRelatedUnitsInfo` | `null` (final) | — |
| `DetailViewModel.applySetProgress` | `cur.copy(updatedAt = now)` | Task 7 |
| `DetailViewModel` SyncJob → provider map | `SyncJob.SOFTWARE -> DetailRefreshProvider.SOFTWARE`; label `"Wikidata / Flathub / App Store"` (final) | — |
| `SearchViewModel.formatSearchCardSubtitle` primary units / `formatSearchPreviewUnits` | `null` | Task 9 |
| `SearchViewModel.formatSearchPlaceholder` | A.1 text (final) | — |
| `SearchViewModel` `executeSearch` category branch | `emptyList()` | Task 9 |
| `SearchScreen` category icon | `Icons.Default.Apps` (final) | — |
| `SearchDiscoverySheet` / `OriginalLanguageRegistry` category branches | Discovery: empty/no-op (final). Language options: same as `GAMES` (final). | — |
| `CategorySelectorDrawer` icon | `Icons.Default.Apps` (final) | — |
| `LibraryScreen` / `OriginalLanguagePickerDialog` MediaType → SearchCategory | `SearchCategory.SOFTWARE` (final) | — |
| `JellyfinEntryBuilder` item filter | `emptyList()` (final; Jellyfin has no software) | — |
| Any other site | the value A.1/A.6 implies; if none applies, the neutral value used for `MUSIC` in that `when` | — |

Also update `MediaTypeTest`'s "all 8 media types" tests to include SOFTWARE with the A.1 values, and rename them "all 9".

- [ ] **Step 6: Run the tests**

Run: `.\gradlew.bat :app:testDebugUnitTest --tests "com.lx.tracklist.data.model.SoftwareCategoryTest" --tests "com.lx.tracklist.data.model.MediaTypeTest"`. Expected: PASS.
Then run `.\gradlew.bat :app:testDebugUnitTest`. Expected: every pre-existing test PASSes.

- [ ] **Step 7: Commit**

`git add -A; git commit -m "software: add Software category, labels, sources and routing"`

---

### Task 2: Hours progress model and Software platforms

**Files:**
- Modify: `data/model/MediaEntry.kt`
- Create: `data/model/SoftwarePlatforms.kt`
- Test: `app/src/test/kotlin/com/lx/tracklist/data/model/SoftwareHoursTrackingTest.kt`

**Interfaces:**
- Consumes: Task 1 constants and `softwareTotalHours()`.
- Produces:
  - `fun MediaEntry.normalizeSoftwareHours(): MediaEntry`. Returns `this` for non-Software entries. For Software: `trackingUnit = CUSTOM`, `customUnitLabel = "Hours"`, `customUnitCurrent = max(0.0, current)`, `customUnitTotal = max(softwareTotalHours(), current)`.
  - `fun MediaEntry.getSoftwarePlatformList(): List<String> = SoftwarePlatforms.parse(gamePlatforms)`
  - `fun MediaEntry.softwareWebsiteUrl(): String?`. Returns the URL after `"Website: "` on a description line, or null.
  - `fun MediaEntry.softwareWikipediaUrl(): String?`. Same, for the `"Wikipedia: "` line.
  - `fun MediaEntry.withSoftwareCompletedHours(): MediaEntry`. Returns `this` for non-Software entries; for Software, `copy(customUnitCurrent = max(customUnitCurrent, softwareTotalHours()))`. Every "mark Completed" path (Tasks 7 and 11) uses it.
  - `object SoftwarePlatforms { val CANONICAL: List<String>; fun canonicalize(raw: String): String?; fun fromProvider(raw: List<String>): List<String>; fun format(platforms: List<String>): String?; fun parse(raw: String?): List<String> }`. The helpers behave like this:
    - `canonicalize` returns the canonical name, or null when the value is unrecognized or dropped (A.3 rules).
    - `fromProvider` is for provider data. It keeps only values that canonicalize, deduped and in `CANONICAL` order.
    - `format` is for anything the user typed. It canonicalizes recognized values, keeps unrecognized ones verbatim, sorts canonical names first and then the rest alphabetically, dedupes case-insensitively, and returns null when the list is empty.
    - `parse` splits on "," and dedupes case-insensitively **without** dropping custom values.

- [ ] **Step 1: Write the failing tests** (values from A.2, A.3)

```kotlin
private fun sw(used: Double = 0.0, total: Double = 0.0, status: MediaStatus = MediaStatus.WATCHING,
               rewatching: Boolean = false, rewatchCount: Int = 0) = MediaEntry(
    title = "Blender", mediaType = MediaType.SOFTWARE, status = status,
    trackingUnit = TrackingUnit.CUSTOM, customUnitLabel = "Hours",
    customUnitCurrent = used, customUnitTotal = total,
    isRewatching = rewatching, rewatchCount = rewatchCount)

@Test fun defaultTotalAndDisplay() {
    assertEquals(100.0, sw().softwareTotalHours(), 0.0)
    assertEquals("0/100 Hours", sw().displayProgress)
    assertEquals("12.5/100 Hours", sw(12.5).displayProgress)
    assertEquals("35/250 Hours", sw(35.0, 250.0).displayProgress)
    assertEquals("35/100 Hours", sw(35.0).copy(customUnitLabel = "Levels").displayProgress) // label ignored
    assertEquals(0.35f, sw(35.0).progressFraction, 0.0001f)
    assertEquals("+5h", sw().progressStepLabel())
    assertEquals("+5h Progress", sw().progressStepContentDescription())
}

@Test fun incrementAndAutoComplete() {
    assertEquals(5.0, sw(0.0).incrementProgress().customUnitCurrent, 0.0)
    assertEquals(17.5, sw(12.5).incrementProgress().customUnitCurrent, 0.0)
    val done = sw(97.0).incrementProgress()
    assertEquals(100.0, done.customUnitCurrent, 0.0)
    assertEquals(MediaStatus.COMPLETED, done.status)
    assertNotNull(done.finishDate)
    val revisit = sw(95.0, rewatching = true, rewatchCount = 1).incrementProgress()
    assertEquals(MediaStatus.COMPLETED, revisit.status); assertEquals(2, revisit.rewatchCount); assertFalse(revisit.isRewatching)
}

@Test fun incrementNeverReducesHoursAboveTotal() {
    val e = sw(120.0, 100.0).incrementProgress()
    assertEquals(120.0, e.customUnitCurrent, 0.0)
    assertEquals(MediaStatus.COMPLETED, e.status)
    assertEquals("120/100 Hours", sw(120.0, 100.0).displayProgress)
    assertEquals(1f, sw(120.0, 100.0).progressFraction, 0.0f)
}

@Test fun decrementRules() {
    val back = sw(100.0, status = MediaStatus.COMPLETED).decrementProgress()
    assertEquals(95.0, back.customUnitCurrent, 0.0); assertEquals(MediaStatus.WATCHING, back.status)
    val hold = sw(50.0, status = MediaStatus.ON_HOLD).decrementProgress()
    assertEquals(45.0, hold.customUnitCurrent, 0.0); assertEquals(MediaStatus.ON_HOLD, hold.status)
    assertEquals(0.0, sw(3.0).decrementProgress().customUnitCurrent, 0.0)
}

@Test fun timeStats() {
    assertEquals((35.0 + 100.0) * 60.0, sw(35.0, rewatchCount = 1).calculateSpentTimeMinutes(), 0.001)
    assertEquals(65.0 * 60.0, sw(35.0).calculateRemainingTimeMinutes(), 0.001)
    assertEquals(0.0, sw(35.0, status = MediaStatus.DROPPED).calculateRemainingTimeMinutes(), 0.0)
    assertTrue(sw(status = MediaStatus.PLAN_TO_WATCH).shouldPromptStatusOnIncrement())
}

@Test fun normalizeSoftwareHours() {
    val n = MediaEntry(title = "X", mediaType = MediaType.SOFTWARE, status = MediaStatus.WATCHING,
        trackingUnit = TrackingUnit.CHAPTERS, customUnitCurrent = 150.0, customUnitTotal = 100.0).normalizeSoftwareHours()
    assertEquals(TrackingUnit.CUSTOM, n.trackingUnit); assertEquals("Hours", n.customUnitLabel)
    assertEquals(150.0, n.customUnitTotal, 0.0)
    assertEquals(100.0, sw(total = 0.0).normalizeSoftwareHours().customUnitTotal, 0.0)
}

@Test fun softwarePlatformsAreNeverGameCanonicalized() {
    assertEquals(listOf("Windows", "macOS", "Linux", "iPadOS"),
        SoftwarePlatforms.fromProvider(listOf("GNU/Linux", "Microsoft Windows", "iPadOS", "macOS", "Solaris", "cross-platform", "Windows Phone")))
    assertEquals("Windows, iOS, Steam Deck", SoftwarePlatforms.format(listOf("iOS", "Steam Deck", "windows"))) // user custom kept
    assertNull(SoftwarePlatforms.format(emptyList()))
    val e = sw().copy(gamePlatforms = "Windows, macOS, Linux")
    assertEquals(listOf("Windows", "macOS", "Linux"), e.getSoftwarePlatformList())
    assertEquals("https://www.blender.org",
        sw().copy(description = "Body\n\nDeveloper: Blender Foundation\nWebsite: https://www.blender.org").softwareWebsiteUrl())
    assertEquals("https://en.wikipedia.org/wiki/Blender_(software)",
        sw().copy(description = "Body\n\nWikipedia: https://en.wikipedia.org/wiki/Blender_(software)").softwareWikipediaUrl())
}

@Test fun completedHoursNeverReduce() {
    assertEquals(100.0, sw(40.0).withSoftwareCompletedHours().customUnitCurrent, 0.0)
    assertEquals(120.0, sw(120.0, 100.0).withSoftwareCompletedHours().customUnitCurrent, 0.0)
    assertEquals(100.0, sw(40.0, total = 0.0).withSoftwareCompletedHours().customUnitCurrent, 0.0) // 0 means 100
}

@Test fun storedZeroTotalMeansHundredEverywhere() {
    val back = sw(100.0, total = 0.0, status = MediaStatus.COMPLETED).decrementProgress()
    assertEquals(MediaStatus.WATCHING, back.status)
    assertEquals((35.0 + 100.0) * 60.0, sw(35.0, total = 0.0, rewatchCount = 1).calculateSpentTimeMinutes(), 0.001)
}
```

- [ ] **Step 2: Run them and confirm they fail**

Run: `.\gradlew.bat :app:testDebugUnitTest --tests "com.lx.tracklist.data.model.SoftwareHoursTrackingTest"`
Expected: FAIL. The interim values from Task 1 are wrong, and `normalizeSoftwareHours` / `SoftwarePlatforms` don't exist yet.

- [ ] **Step 3: Implement the Software branches in `MediaEntry`**

Replace the Task 1 interim branches using the A.2 rules:
- `calculateSpentTimeMinutes`, `calculateRemainingTimeMinutes`
- `displayProgress`, `knownProgressFraction`, `hasCurrentProgress` (true when hours > 0)
- `progressStepLabel` (`SOFTWARE -> "+5h"`)
- `incrementProgress`, `decrementProgress`

In every Software branch, start with `val total = softwareTotalHours()` and `val used = customUnitCurrent`. Never read `customUnitTotal` or `getEffectiveCustomUnitTotal()` directly (A.2).

**Increment:** `next = if (used >= total) used else min(used + 5.0, total)`, `isDone = next >= total`. Then call `applyIncrementCompletion(isDone, now) { copy(trackingUnit = CUSTOM, customUnitLabel = "Hours", customUnitTotal = total, customUnitCurrent = next) }`.

**Decrement:** `next = max(used - 5.0, 0.0)`. The status becomes `WATCHING` when it was `COMPLETED` and `next < total`.

**Time:** spent = `(used + rewatchCount * total) * 60.0`; remaining = `(total - used).coerceAtLeast(0.0) * 60.0`, after the existing Completed/Dropped early return.

Then add `SoftwarePlatforms.kt` and the five extension or member functions listed under Interfaces (`normalizeSoftwareHours`, `getSoftwarePlatformList`, `softwareWebsiteUrl`, `softwareWikipediaUrl`, `withSoftwareCompletedHours`).

- [ ] **Step 4: Run the tests**

Same command as Step 2. Expected: PASS.

- [ ] **Step 5: Commit**

`git commit -am "software: hours progress model and platform helpers"` (also `git add` the new files).

---

### Task 3: Isolate Software from anime/movie providers (the `else ->` leaks)

**Files:**
- Modify:
  - `ui/edit/AddEditViewModel.kt`: `externalSyncSourcesFor`, `getDefaultSourceForType`, `defaultTrackingUnitFor`
  - `ui/edit/ExternalDbSearch.kt`
  - `ui/search/SearchViewModel.kt`: `SearchResultItem.webUrl`, `openWebLabel`
  - `data/remote/TachiyomiResolverManager.kt`: `isEligibleForResolution`, and the `matchAndResolve` entry
  - `data/remote/JikanSyncManager.kt`: ID validity
  - `ui/detail/DetailViewModel.kt`: `loadRelatedEntries`, `refreshMetadataFromExternalSource`
  - `ui/stats/StatsViewModel.kt`: representative type
  - `ui/settings/SettingsScreen.kt`: `defaultTrackingUnitForBaseType`
  - `ui/library/LibraryViewModel.kt`: `supportsOngoingAiringFilter`, airing copy
  - `ui/edit/AddEditViewModel.kt`: `isSingleReleaseDateType`
  - `ui/edit/AddEditScreen.kt`: release-date label
- Test: `app/src/test/kotlin/com/lx/tracklist/data/remote/SoftwareRoutingIsolationTest.kt`

**Interfaces:**
- Consumes: Task 1 enums.
- Produces:
  - `ExternalDbSource.WIKIDATA("Wikidata", "Wikidata")`, `ExternalDbSource.FLATHUB("Flathub", "Flathub")`, `ExternalDbSource.APP_STORE("App Store", "App Store")`, appended.
  - `externalSyncSourcesFor(SOFTWARE) == listOf(WIKIDATA, FLATHUB, APP_STORE)`
  - `getDefaultSourceForType(SOFTWARE) == WIKIDATA`
  - `defaultTrackingUnitFor(SOFTWARE) == CUSTOM`

- [ ] **Step 1: Write the failing tests**

```kotlin
private val sw = MediaEntry(title = "Blender", mediaType = MediaType.SOFTWARE, status = MediaStatus.WATCHING)

@Test fun addEditSourcesAreSoftwareOnly() {
    assertEquals(listOf(ExternalDbSource.WIKIDATA, ExternalDbSource.FLATHUB, ExternalDbSource.APP_STORE),
        AddEditViewModel.externalSyncSourcesFor(MediaType.SOFTWARE))
    assertEquals(ExternalDbSource.WIKIDATA, AddEditViewModel.getDefaultSourceForType(MediaType.SOFTWARE, null, false, false))
    assertEquals(TrackingUnit.CUSTOM, defaultTrackingUnitFor(MediaType.SOFTWARE))
}

@Test fun resolversSkipSoftware() {
    assertFalse(TachiyomiResolverManager.isEligibleForResolution(sw))
    assertFalse(TachiyomiResolverManager.isEligibleForResolution(sw.copy(externalId = null)))
}

@Test fun searchItemLinksNeverPointAtMal() {
    fun item(src: String, id: String) = SearchResultItem(externalId = id, externalSource = src, mediaType = MediaType.SOFTWARE, title = "Blender")
    assertEquals("https://www.wikidata.org/wiki/Q173136", item("Wikidata", "Q173136").webUrl)
    assertEquals("Open Wikidata", item("Wikidata", "Q173136").openWebLabel)
    assertEquals("https://flathub.org/apps/org.blender.Blender", item("Flathub", "org.blender.Blender").webUrl)
    assertEquals("Open Flathub", item("Flathub", "org.blender.Blender").openWebLabel)
    assertEquals("https://apps.apple.com/app/id1232780281", item("App Store", "1232780281").webUrl)
    assertEquals("Open App Store", item("App Store", "1232780281").openWebLabel)
}

@Test fun singleReleaseDateAndNoAiringFilter() {
    assertFalse(MediaType.SOFTWARE.supportsOngoingAiringFilter())
}
```

Also add, in the same file, a `DetailViewModel` companion-level check if the related-loading decision is extracted. The production change in Step 3 makes `loadRelatedEntries` return `Result.success(emptyList())` for `DetailRefreshProvider.SOFTWARE` **before** any MAL/TMDB title search. If you extract that decision to an `internal fun shouldSearchAnimeProvidersForRelated(plan, entry): Boolean`, assert it is false for Software.

- [ ] **Step 2: Run and confirm failure**

`.\gradlew.bat :app:testDebugUnitTest --tests "com.lx.tracklist.data.remote.SoftwareRoutingIsolationTest"`. Expected: FAIL in `addEditSourcesAreSoftwareOnly` (no `ExternalDbSource.WIKIDATA` yet) and in `searchItemLinksNeverPointAtMal` (`openWebLabel` falls through to `"Open MAL"` at `SearchViewModel.kt:351`). `resolversSkipSoftware` may already pass after Task 1, because `TachiyomiResolverManager.isEligibleForResolution` returns false for unknown types (`TachiyomiResolverManager.kt:161`). Keep it as a pin, and still add the explicit branch so a later refactor can't break it.

- [ ] **Step 3: Implement the guards**

Add an explicit `MediaType.SOFTWARE` / `SOFTWARE` branch before each `else` in the files listed above:
- `TachiyomiResolverManager`: Software is never eligible, and the `matchAndResolve` entry returns `Skipped(... "skipped — not supported (Software)")`, as Music does.
- `JikanSyncManager`: treat Wikidata/Flathub/App Store IDs as valid when non-blank, as with Music.
- `StatsViewModel`: representative type `SOFTWARE` when the summary is Software (this adds an `isSoftware` flag in Task 11; here only add the branch).
- `SettingsScreen.defaultTrackingUnitForBaseType`: `SOFTWARE -> CUSTOM`.
- `isSingleReleaseDateType`: include `SOFTWARE`.
- `LibraryViewModel`: Software goes in the Movie/Game/Music release copy group.
- `DetailViewModel.refreshMetadataFromExternalSource`: an **interim** early return for `DetailRefreshProvider.SOFTWARE` that sets `_metadataRefreshMessage.value = "Software refresh is not available yet"`. Task 10 replaces it.

Then run a search: `git grep -n "else ->" -- app/src/main/kotlin | Select-String "MediaType|SearchCategory|mediaType"`. Review each hit that can receive a Software entry, and add a branch wherever the `else` would reach an anime/manga/movie/book provider.

- [ ] **Step 4: Run the test and the full suite**

Expected: PASS for both.

- [ ] **Step 5: Commit**

`git commit -am "software: keep Software out of anime, manga and movie provider paths"`

---

### Task 4: Wikidata and Wikipedia client

**Files:**
- Create: `data/remote/SoftwareModels.kt`, `data/remote/WikidataApiClient.kt`
- Modify: `data/remote/HostRateLimiter.kt`
- Test: `app/src/test/kotlin/com/lx/tracklist/data/remote/WikidataSoftwareParsingTest.kt`

**Interfaces:**
- Produces (`SoftwareModels.kt`):
  - `data class SoftwareSearchResult(val externalId: String, val externalSource: String, val title: String, val developer: String? = null, val summary: String? = null, val iconUrl: String? = null, val releaseDateMillis: Long? = null, val platforms: List<String> = emptyList(), val tags: List<String> = emptyList(), val license: String? = null, val score: Float? = null, val webUrl: String? = null, val wikidataId: String? = null, val flathubId: String? = null, val appStoreId: String? = null)` with `val releaseYear: String?` derived from `releaseDateMillis`, and `fun toMediaEntry(userId: Long = 0L, status: MediaStatus = MediaStatus.PLAN_TO_WATCH, customCategory: String? = null, subCategory: String? = null, details: SoftwareDetails? = null): MediaEntry` (A.3 mapping; details fields win over hit fields; hours defaults; `isAdult = false`).
  - `data class SoftwareDetails(val externalId: String, val externalSource: String, val title: String, val description: String? = null, val developers: List<String> = emptyList(), val publishers: List<String> = emptyList(), val iconUrl: String? = null, val releaseDateMillis: Long? = null, val platforms: List<String> = emptyList(), val tags: List<String> = emptyList(), val license: String? = null, val latestVersion: String? = null, val websiteUrl: String? = null, val score: Float? = null, val scoreSource: String? = null, val alternateTitles: List<String> = emptyList(), val wikidataId: String? = null, val flathubId: String? = null, val appStoreId: String? = null)`
  - `fun buildSoftwareDescriptionWithMetadata(body: String?, developers: List<String>, publishers: List<String>, license: String?, latestVersion: String?, websiteUrl: String?, wikipediaUrl: String? = null): String` (A.3 format; `wikipediaUrl` is non-null only when `body` is the Wikipedia extract)
  - `fun wikipediaArticleUrl(enwikiTitle: String): String` (A.3 URL rule)
- Produces (`WikidataApiClient` object):
  - `data class WikidataSoftwareEntity(val qid: String, val label: String, val description: String?, val aliases: List<String>, val enwikiTitle: String?, val developerIds: List<String>, val publisherIds: List<String>, val licenseIds: List<String>, val osIds: List<String>, val platformIds: List<String>, val instanceOfIds: List<String>, val genreIds: List<String>, val websiteUrl: String?, val logoFile: String?, val releaseDateMillis: Long?, val latestVersion: String?, val flathubId: String?, val appStoreId: String?, val isSoftware: Boolean)`
  - `data class WikipediaIntro(val extract: String, val thumbnailUrl: String?)`
  - `internal fun buildSearchUrl(query: String, limit: Int = 10): String`
  - `internal fun buildEntitiesUrl(ids: List<String>, props: String): String`. Takes at most 50 IDs, joined with `|`, and adds `languages=en&sitefilter=enwiki&format=json`.
  - `internal fun parseSearchIds(json: String): List<String>`
  - `internal fun parseEntities(json: String): List<WikidataSoftwareEntity>`
  - `internal fun parseLabels(json: String): Map<String, String>`
  - `internal fun parseWikipediaIntro(json: String): WikipediaIntro?`
  - `internal fun parseWikidataTime(time: String, precision: Int): Long?`
  - `fun commonsFileUrl(fileName: String, width: Int = 512): String`
  - `internal fun newRequest(url: String): okhttp3.Request`
  - `suspend fun searchSoftware(query: String, limit: Int = 10): Result<List<WikidataSoftwareEntity>>`
  - `suspend fun getEntity(qid: String): Result<WikidataSoftwareEntity?>`
  - `suspend fun fetchLabels(ids: Collection<String>): Result<Map<String, String>>`
  - `suspend fun fetchWikipediaIntro(enwikiTitle: String): Result<WikipediaIntro?>`

- [ ] **Step 1: Write the failing tests**

Use minimal inline fixtures shaped like the live responses verified in A.4.

```kotlin
@Test fun searchUrlAndUserAgent() {
    assertEquals("https://www.wikidata.org/w/api.php?action=wbsearchentities&search=Blender%203D&language=en&uselang=en&type=item&limit=10&format=json",
        WikidataApiClient.buildSearchUrl("Blender 3D"))
}

@Test fun requestsCarryAppUserAgent() {
    assertEquals(TmdbDnsHelper.USER_AGENT, WikidataApiClient.newRequest("https://www.wikidata.org/w/api.php").header("User-Agent"))
    assertTrue(HostRateLimiter.minIntervalForHost("www.wikidata.org") >= 350L)
    assertTrue(HostRateLimiter.minIntervalForHost("en.wikipedia.org") >= 350L)
    assertEquals(300L, HostRateLimiter.minIntervalForHost("itunes.apple.com")) // shared with Music, unchanged
}

@Test fun thinSoftwareItemsAreKept() {
    // Entity with only P31 = Q7397 (software), a description and an enwiki sitelink → isSoftware == true
    assertTrue(WikidataApiClient.parseEntities(FIXTURE_THIN_SOFTWARE).single().isSoftware)
}

@Test fun parsesSoftwareEntityAndFiltersNonSoftware() {
    // Two entities: Q173136 (claims P178, P275, P306, P856, P154, P577 precision 11, P348 with preferred "5.3"
    // and deprecated "3.6.6", P4655 "org.blender.Blender", sitelinks.enwiki.title "Blender (software)")
    // and Q506791 (description "municipality in Lower Saxony, Germany", no software claims).
    val entities = WikidataApiClient.parseEntities(FIXTURE_ENTITIES)
    val blender = entities.single { it.qid == "Q173136" }
    assertTrue(blender.isSoftware)
    assertFalse(entities.single { it.qid == "Q506791" }.isSoftware)
    assertEquals("Blender (software)", blender.enwikiTitle)
    assertEquals("https://www.blender.org", blender.websiteUrl)
    assertEquals("5.3", blender.latestVersion)
    assertEquals("org.blender.Blender", blender.flathubId)
    assertEquals(listOf("Q883799"), blender.developerIds)
    assertEquals(757468800000L, blender.releaseDateMillis) // +1994-01-02, precision 11
}

@Test fun videoGamesAreNotSoftware() {
    // Entity with P31 = Q7889 and P178/P400 present → isSoftware == false
    assertFalse(WikidataApiClient.parseEntities(FIXTURE_GAME).single().isSoftware)
}

@Test fun timePrecision() {
    assertEquals(757468800000L, WikidataApiClient.parseWikidataTime("+1994-01-02T00:00:00Z", 11))
    assertEquals(1049155200000L, WikidataApiClient.parseWikidataTime("+2003-04-00T00:00:00Z", 10))
    assertEquals(1041379200000L, WikidataApiClient.parseWikidataTime("+2003-00-00T00:00:00Z", 9))
    assertNull(WikidataApiClient.parseWikidataTime("garbage", 11))
}

@Test fun labelsIntroAndLogo() {
    assertEquals(mapOf("Q883799" to "Blender Foundation", "Q1406" to "Microsoft Windows"), WikidataApiClient.parseLabels(FIXTURE_LABELS))
    val intro = WikidataApiClient.parseWikipediaIntro(FIXTURE_INTRO)!! // formatversion=2 query.pages[0].extract + thumbnail.source
    assertTrue(intro.extract.startsWith("Blender is a free and open-source 3D computer graphics software suite."))
    assertEquals("https://commons.wikimedia.org/wiki/Special:FilePath/Blender_logo_no_text.svg?width=512",
        WikidataApiClient.commonsFileUrl("Blender logo no text.svg"))
}

@Test fun descriptionBuilderStripsOldMetadata() {
    val d = buildSoftwareDescriptionWithMetadata("Body\n\nDeveloper: Old\nWebsite: https://old\nWikipedia: https://old",
        listOf("Blender Foundation"), emptyList(), "GPL-3.0", "5.3", "https://www.blender.org",
        wikipediaArticleUrl("Blender (software)"))
    assertEquals("Body\n\nDeveloper: Blender Foundation\nLicense: GPL-3.0\nLatest version: 5.3\nWebsite: https://www.blender.org\n" +
        "Wikipedia: https://en.wikipedia.org/wiki/Blender_(software)", d)
}
```

Use the existing `HostRateLimiter.minIntervalForHost(host)` (`HostRateLimiter.kt:106`); add no new accessor. Strip these line prefixes from the body before rebuilding: `Developer:`, `Publisher:`, `License:`, `Latest version:`, `Website:`, `Wikipedia:`.

- [ ] **Step 2: Run and confirm failure**

`.\gradlew.bat :app:testDebugUnitTest --tests "com.lx.tracklist.data.remote.WikidataSoftwareParsingTest"`. Expected: FAIL (unresolved references).

- [ ] **Step 3: Implement**

- Build `WikidataApiClient` with an OkHttp client from `TmdbDnsHelper.newClientBuilder().addInterceptor(HostRateLimitInterceptor())`, connect timeout 12 s and read timeout 15 s, in the same pattern as `ITunesApiClient`. Run requests on `Dispatchers.IO`.
- Implement the "is software" rule (A.4.2: exclusion first, then the claim list or the P31 class list) and the P348 rank selection (preferred, else the last normal value).
- Map time precision: 9 = Jan 1 of the year, 10 = the 1st of the month, ≥ 11 = the exact day, all in UTC.
- `commonsFileUrl` replaces spaces with `_` and URL-encodes the rest.
- `searchSoftware` does search IDs, then entities (`props=labels|descriptions|aliases|claims|sitelinks`), then filters `isSoftware`. It preserves the search order.
- Add the rate-limiter intervals (A.4.2) and both Wikimedia hosts to the 429-pause set.

- [ ] **Step 4: Run tests**

Expected: PASS.

- [ ] **Step 5: Commit**

`git commit -m "software: Wikidata and Wikipedia metadata client"` (after `git add` of the new files).

---

### Task 5: Flathub and App Store clients

**Files:**
- Create: `data/remote/FlathubApiClient.kt`, `data/remote/AppStoreSoftwareApiClient.kt`
- Modify: `data/remote/HostRateLimiter.kt` (`flathub.org` 300 ms)
- Test: `app/src/test/kotlin/com/lx/tracklist/data/remote/FlathubAndAppStoreParsingTest.kt`

**Interfaces:**
- Produces:
  - `data class FlathubApp(val appId: String, val name: String, val summary: String?, val description: String?, val developerName: String?, val license: String?, val isFreeLicense: Boolean, val iconUrl: String?, val categories: List<String>, val homepageUrl: String?, val latestVersion: String?)`
  - `FlathubApiClient`:
    - `internal fun buildSearchBody(query: String, hits: Int = 10): String`
    - `internal fun parseSearchHits(json: String): List<FlathubApp>`
    - `internal fun parseAppstream(json: String): FlathubApp?`
    - `internal fun htmlToPlainText(html: String): String`
    - `internal fun humanizeCategory(raw: String): String`
    - `suspend fun searchApps(query: String, limit: Int = 10): Result<List<FlathubApp>>`
    - `suspend fun getApp(appId: String): Result<FlathubApp?>`
  - `enum class AppStoreEntity(val param: String, val platform: String) { IOS("software", "iOS"), MAC("desktopSoftware", "macOS") }`
  - `data class AppStoreApp(val trackId: String, val name: String, val developer: String?, val description: String?, val artworkUrl: String?, val genres: List<String>, val rating: Float?, val ratingCount: Int, val version: String?, val releaseDateMillis: Long?, val price: Double?, val viewUrl: String?, val sellerUrl: String?, val platforms: List<String>)`
  - `AppStoreSoftwareApiClient`:
    - `internal fun buildSearchUrl(query: String, entity: AppStoreEntity, limit: Int = 5): String`
    - `internal fun buildLookupUrl(trackId: String): String`
    - `internal fun parseResults(json: String, entity: AppStoreEntity?): List<AppStoreApp>`
    - `suspend fun search(query: String, limit: Int = 5): Result<List<AppStoreApp>>`
    - `suspend fun lookup(trackId: String): Result<AppStoreApp?>`
  - Mappers in `SoftwareModels.kt`: `fun FlathubApp.toSearchResult(): SoftwareSearchResult`, `fun AppStoreApp.toSearchResult(): SoftwareSearchResult`

- [ ] **Step 1: Write the failing tests**

```kotlin
@Test fun flathubSearchAndAppstream() {
    assertEquals("{\"query\":\"blender\",\"hits_per_page\":10,\"page\":1}", FlathubApiClient.buildSearchBody("blender"))
    val hit = FlathubApiClient.parseSearchHits(FLATHUB_SEARCH).first() // fields as verified in A.4
    assertEquals("org.blender.Blender", hit.appId); assertEquals("Blender Foundation", hit.developerName)
    assertEquals("GPL-3.0", hit.license); assertTrue(hit.isFreeLicense)
    val app = FlathubApiClient.parseAppstream(FLATHUB_APPSTREAM)!!
    assertEquals("https://www.blender.org", app.homepageUrl); assertEquals("5.3", app.latestVersion)
    assertEquals(listOf("Graphics", "3D Graphics"), app.categories)
    assertEquals("Flathub", hit.toSearchResult().externalSource)
    assertEquals(listOf("Linux"), hit.toSearchResult().platforms)
    assertEquals("https://flathub.org/apps/org.blender.Blender", hit.toSearchResult().webUrl)
}

@Test fun flathubIconPicksLargest() {
    // appstream "icons": [{url .../64x64..., width 64}, {url .../128x128..., width 128}] → the 128 URL
    assertTrue(FlathubApiClient.parseAppstream(FLATHUB_APPSTREAM)!!.iconUrl!!.contains("128x128"))
}

@Test fun htmlToText() {
    assertEquals("Blender is great.\n\n• Modeling\n• Rendering",
        FlathubApiClient.htmlToPlainText("<p>Blender is great.</p><ul><li>Modeling</li><li>Rendering</li></ul>"))
}

@Test fun appStoreResultUsesAppStoreSource() {
    assertEquals("https://itunes.apple.com/search?term=notion&media=software&entity=software&limit=5&country=us",
        AppStoreSoftwareApiClient.buildSearchUrl("notion", AppStoreEntity.IOS))
    val app = AppStoreSoftwareApiClient.parseResults(APPSTORE_NOTION, AppStoreEntity.IOS).single()
    // fixture: trackId 1232780281, sellerName "Notion Labs, Incorporated", averageUserRating 4.77303,
    // userRatingCount 90953, releaseDate "2017-09-14T19:07:31Z", supportedDevices ["iPhone15-iPhone15","iPadPro11-iPadPro11"]
    assertEquals(1505416051000L, app.releaseDateMillis)
    assertEquals(listOf("iOS", "iPadOS"), app.platforms)
    val r = app.toSearchResult()
    assertEquals("App Store", r.externalSource)
    assertEquals(9.54606f, r.score!!, 0.0001f)
    assertEquals(SyncJob.SOFTWARE, SyncRouter.jobFor(r.toMediaEntry()))
}

@Test fun appStoreScoreNeedsFiveRatings() {
    // same fixture with userRatingCount 3 → score null
    assertNull(AppStoreSoftwareApiClient.parseResults(APPSTORE_FEW_RATINGS, AppStoreEntity.IOS).single().toSearchResult().score)
}
```

- [ ] **Step 2: Run and confirm failure**

`.\gradlew.bat :app:testDebugUnitTest --tests "com.lx.tracklist.data.remote.FlathubAndAppStoreParsingTest"`. Expected: FAIL.

- [ ] **Step 3: Implement**

- Flathub: `POST https://flathub.org/api/v2/search?locale=en` with a JSON body, and `GET https://flathub.org/api/v2/appstream/{appId}?locale=en`. Read the live JSON paths (verified 2026-12-17), and build the inline fixtures with exactly these keys so a wrong key fails the test:
  - `appId` comes from `app_id`, falling back to `id` only when `app_id` is absent. In search hits `id` is a different form (`org_blender_Blender`).
  - `homepageUrl` comes from `urls.homepage`. The top-level `homepage` is null.
  - `latestVersion` comes from the first `releases[]` entry with `type == "stable"`, else `releases.firstOrNull()?.version`.
  - `iconUrl` comes from the `icons[]` entry with the largest `width`, else the top-level `icon`.
  - `description` is HTML: run it through `htmlToPlainText`.
- `humanizeCategory` splits on lowercase→uppercase transitions and between letters and digits only when the digit run is the prefix: `"3DGraphics"` → `"3D Graphics"`, `"AudioVideo"` → `"Audio Video"`.
- App Store:
  - `search` runs IOS then MAC, merges, and dedupes by `trackId`.
  - Requests send `User-Agent: TmdbDnsHelper.USER_AGENT`.
  - `artworkUrl` = `artworkUrl512`, else `artworkUrl100`.
  - Platforms come from the entity, plus `"iPadOS"` when any `supportedDevices` entry starts with `"iPad"`.
  - Lookup results with no entity get platforms from `supportedDevices`; `"MacDesktop"` gives macOS.

- [ ] **Step 4: Run tests**

Expected: PASS.

- [ ] **Step 5: Commit**

`git commit -m "software: Flathub and App Store clients"` (after `git add`).

---

### Task 6: SoftwareMetadataManager (search merge, ranking, details)

**Files:**
- Create: `data/remote/SoftwareMetadataManager.kt`
- Test: `app/src/test/kotlin/com/lx/tracklist/data/remote/SoftwareMetadataMergeTest.kt`

**Interfaces:**
- Consumes: Tasks 4–5 clients and mappers.
- Produces (`object SoftwareMetadataManager`):
  - `suspend fun searchSoftware(query: String, limit: Int = 20): Result<List<SoftwareSearchResult>>`
  - `internal suspend fun searchWith(query: String, limit: Int, wikidata: suspend () -> Result<List<SoftwareSearchResult>>, flathub: suspend () -> Result<List<SoftwareSearchResult>>, appStore: suspend () -> Result<List<SoftwareSearchResult>>): Result<List<SoftwareSearchResult>>` (the testable core; the providers are injected)
  - `internal fun mergeSearchResults(query: String, batches: List<List<SoftwareSearchResult>>, limit: Int): List<SoftwareSearchResult>`
  - `internal fun normalizeTitle(raw: String): String`
  - `suspend fun getSoftwareDetails(hit: SoftwareSearchResult): Result<SoftwareDetails>`
  - `suspend fun getSoftwareDetails(externalId: String, externalSource: String, title: String): Result<SoftwareDetails>`
  - `internal fun mergeDetails(anchorTitle: String, wikidata: WikidataSoftwareEntity?, labels: Map<String, String>, wikipedia: WikipediaIntro?, flathub: FlathubApp?, appStore: AppStoreApp?): SoftwareDetails?`
  - `suspend fun resolveSoftwareMetadataForSync(entry: MediaEntry, skipIdLookup: Boolean = false): Result<SoftwareDetails?>`. Uses the stored ID unless `skipIdLookup`. Otherwise it searches by title and accepts the top hit only when `TitleMatch.isConfidentExactMatch(entry.title, hit.title, null, entry.alternateTitle)` holds.

- [ ] **Step 1: Write the failing tests**

```kotlin
private fun hit(src: String, id: String, title: String, dev: String? = null, wd: String? = null, fh: String? = null, asId: String? = null, icon: String? = null) =
    SoftwareSearchResult(externalId = id, externalSource = src, title = title, developer = dev, wikidataId = wd, flathubId = fh, appStoreId = asId, iconUrl = icon)

@Test fun mergesByCrossIdsAndKeepsWikidataAnchor() {
    val wd = hit("Wikidata", "Q173136", "Blender", "Blender Foundation", wd = "Q173136", fh = "org.blender.Blender")
    val fh = hit("Flathub", "org.blender.Blender", "Blender", "Blender Foundation", fh = "org.blender.Blender", icon = "https://dl.flathub.org/icon.png")
    val merged = SoftwareMetadataManager.mergeSearchResults("blender", listOf(listOf(wd), listOf(fh), emptyList()), 20)
    assertEquals(1, merged.size)
    assertEquals("Wikidata", merged[0].externalSource)
    assertEquals("https://dl.flathub.org/icon.png", merged[0].iconUrl)
}

@Test fun titleMergeNeedsCompatibleDeveloper() {
    val a = hit("Flathub", "a", "Notes", "Alpha Inc")
    val b = hit("App Store", "1", "Notes", "Beta LLC")
    assertEquals(2, SoftwareMetadataManager.mergeSearchResults("notes", listOf(listOf(a), listOf(b)), 20).size)
    val c = hit("App Store", "2", "Notes™", "alpha inc")
    assertEquals(1, SoftwareMetadataManager.mergeSearchResults("notes", listOf(listOf(a), listOf(c)), 20).size)
    val blank = hit("App Store", "3", "Notes", null)
    assertEquals(2, SoftwareMetadataManager.mergeSearchResults("notes", listOf(listOf(a), listOf(blank)), 20).size)
}

@Test fun rankingPutsExactTitleFirst() {
    val r = SoftwareMetadataManager.mergeSearchResults("obs studio",
        listOf(listOf(hit("Wikidata", "Q1", "OBS Studio Tools", wd = "Q1")), listOf(hit("Flathub", "com.obsproject.Studio", "OBS Studio"))), 20)
    assertEquals("OBS Studio", r.first().title)
    assertEquals("blender", SoftwareMetadataManager.normalizeTitle("Blender® - 3D Creation Suite"))
}

@Test fun searchSurvivesOneProviderFailing() = runTest {
    val res = SoftwareMetadataManager.searchWith("blender", 20,
        wikidata = { Result.failure(java.io.IOException("429")) },
        flathub = { Result.success(listOf(hit("Flathub", "org.blender.Blender", "Blender"))) },
        appStore = { Result.success(emptyList()) })
    assertEquals(1, res.getOrThrow().size)
}

@Test fun allProvidersFailingIsAnError() = runTest {
    val res = SoftwareMetadataManager.searchWith("x", 20, { Result.failure(Exception()) }, { Result.failure(Exception()) }, { Result.failure(Exception()) })
    assertEquals("Couldn't reach Wikidata, Flathub, or the App Store. Please check your connection and try again.", res.exceptionOrNull()?.message)
}

@Test fun detailsFieldPriority() {
    // wikidata: developerIds [Q883799], licenseIds [Q27016752], osIds [Q1406, Q14116], website https://www.blender.org,
    // releaseDateMillis 757468800000, latestVersion "5.3"; labels map those ids;
    // wikipedia extract "Blender is ..."; flathub: iconUrl ".../128x128/...", categories ["Graphics","3D Graphics"], isFreeLicense true
    val d = SoftwareMetadataManager.mergeDetails("Blender", WD, LABELS, INTRO, FH, null)!!
    assertEquals(listOf("Blender Foundation"), d.developers)
    assertTrue(d.description!!.startsWith("Blender is"))
    assertTrue(d.description!!.contains("\nLicense: GNU General Public License, version 2.0 or later"))
    assertEquals(listOf("Windows", "macOS", "Linux"), d.platforms) // Linux from Flathub union
    assertTrue(d.iconUrl!!.contains("128x128"))
    assertEquals(listOf("Graphics", "3D Graphics", "Open Source"), d.tags)
    assertEquals("Wikidata", d.externalSource); assertEquals("Q173136", d.externalId)
    assertTrue(d.description!!.endsWith("Wikipedia: https://en.wikipedia.org/wiki/Blender_(software)"))
}
```

**Depends on Task 2.** This task uses `SoftwarePlatforms.fromProvider` from Task 2. Tasks 4 and 5 depend only on Task 1.

- [ ] **Step 2: Run and confirm failure**

`.\gradlew.bat :app:testDebugUnitTest --tests "com.lx.tracklist.data.remote.SoftwareMetadataMergeTest"`. Expected: FAIL.

- [ ] **Step 3: Implement**

- Follow A.4.2 (merge keys, ranking, details chain) and the A.3 priority table.
- `searchSoftware` calls `searchWith` and runs the three providers with `coroutineScope { async {…} }`.
- For Wikidata search hits, resolve developer labels with one `fetchLabels` call before mapping.
- `getSoftwareDetails(hit)` fetches the Wikidata entity (using the hit's `wikidataId`), then labels, then the Wikipedia intro (via `enwikiTitle`), then Flathub (using `flathubId` or the entity's P4655), then App Store (using `appStoreId` or the entity's P3861). Skip any fetch with no ID, and treat any failed fetch as null.
- Fails only when every fetch fails **and** the hit itself is empty.

- [ ] **Step 4: Run tests**

Expected: PASS.

- [ ] **Step 5: Commit**

`git commit -m "software: metadata manager with merged multi-provider search"` (after `git add`).

---

### Task 7: Detail progress (set hours, mark complete on every path)

**Files:**
- Modify: `ui/detail/DetailViewModel.kt` (`applySetProgress`, `fillCompletedProgressTotals`, `updateStatus`), `ui/detail/DetailScreen.kt` (edit dialog accepts decimals for Software; platform chips; "Release Date"), `data/repository/MediaRepository.kt` (`batchUpdateStatus`)
- Test: `app/src/test/kotlin/com/lx/tracklist/ui/detail/SoftwareDetailProgressTest.kt`

**Interfaces:**
- Consumes: Task 2 model, including `withSoftwareCompletedHours()`.
- Produces:
  - Software behaviour of `DetailViewModel.applySetProgress(cur, newProgress, …)` and `fillCompletedProgressTotals(cur)`.
  - `internal fun applyStatusChange(cur: MediaEntry, newStatus: MediaStatus, todayStart: Long, now: Long): MediaEntry`, in `DetailViewModel`'s companion. Extract it from `updateStatus` (`DetailViewModel.kt:614-644`) with the same start/finish date logic, and for `newStatus == COMPLETED` also apply `withSoftwareCompletedHours()`. `updateStatus` then calls it.
  - `MediaRepository.batchUpdateStatus(ids, status)`: when `status == COMPLETED`, load the selected entries and call `update(entry.withSoftwareCompletedHours().copy(status = COMPLETED, finishDate = entry.finishDate ?: now, updatedAt = now))` for every **Software** entry. Keep the existing status-only DAO update (`updateStatusForIdsAndUser`) for all other IDs.
  - `internal fun softwareIdsNeedingHourFill(entries: List<MediaEntry>, status: MediaStatus): List<Long>`, a pure top-level function in `MediaRepository.kt`. It returns the IDs of Software entries when `status == COMPLETED`, else an empty list, so the batch rule is unit-testable without a DAO.

- [ ] **Step 1: Write the failing tests** (A.2 rows)

```kotlin
@Test fun setHours() {
    val base = sw(10.0)
    assertEquals(42.5, DetailViewModel.applySetProgress(base, 42.5).customUnitCurrent, 0.0)
    val full = DetailViewModel.applySetProgress(base, 250.0)
    assertEquals(100.0, full.customUnitCurrent, 0.0); assertEquals(MediaStatus.COMPLETED, full.status)
    val back = DetailViewModel.applySetProgress(sw(100.0, status = MediaStatus.COMPLETED), 40.0)
    assertEquals(MediaStatus.WATCHING, back.status)
    assertEquals(0.0, DetailViewModel.applySetProgress(base, -3.0).customUnitCurrent, 0.0)
    // hours already above the target are never cut (upper bound = max(target, current))
    val legacy = DetailViewModel.applySetProgress(sw(120.0, 100.0, status = MediaStatus.COMPLETED), 130.0)
    assertEquals(120.0, legacy.customUnitCurrent, 0.0); assertEquals(MediaStatus.COMPLETED, legacy.status)
}

@Test fun markCompletedFillsHours() {
    assertEquals(100.0, DetailViewModel.fillCompletedProgressTotals(sw(40.0)).customUnitCurrent, 0.0)
    assertEquals(250.0, DetailViewModel.fillCompletedProgressTotals(sw(40.0, 250.0)).customUnitCurrent, 0.0)
    assertEquals(120.0, DetailViewModel.fillCompletedProgressTotals(sw(120.0, 100.0)).customUnitCurrent, 0.0)
}

@Test fun statusPickerCompletedFillsHours() {
    val done = DetailViewModel.applyStatusChange(sw(40.0), MediaStatus.COMPLETED, todayStart = 1000L, now = 2000L)
    assertEquals(100.0, done.customUnitCurrent, 0.0); assertEquals(MediaStatus.COMPLETED, done.status)
    assertEquals(1000L, done.finishDate)
    val hold = DetailViewModel.applyStatusChange(sw(40.0), MediaStatus.ON_HOLD, 1000L, 2000L)
    assertEquals(40.0, hold.customUnitCurrent, 0.0) // only Completed fills
    val game = MediaEntry(title = "G", mediaType = MediaType.GAME, status = MediaStatus.WATCHING, gameProgressPercent = 40)
    assertEquals(40, DetailViewModel.applyStatusChange(game, MediaStatus.COMPLETED, 1000L, 2000L).gameProgressPercent) // Games unchanged
}

@Test fun batchCompletedPicksOnlySoftware() {
    val entries = listOf(sw(40.0).copy(id = 1), MediaEntry(id = 2, title = "G", mediaType = MediaType.GAME, status = MediaStatus.WATCHING))
    assertEquals(listOf(1L), softwareIdsNeedingHourFill(entries, MediaStatus.COMPLETED))
    assertEquals(emptyList<Long>(), softwareIdsNeedingHourFill(entries, MediaStatus.ON_HOLD))
}

@Test fun heroInfo() {
    val info = resolveDetailProgressInfo(sw(35.0))
    assertEquals(35.0, info.current, 0.0); assertEquals(100.0, info.total, 0.0)
    assertEquals("Hours", info.unit); assertEquals("Hours used", info.description)
}

@Test fun heroNumberKeepsDecimals() {
    assertEquals("12.5", detailHeroCurrentText(sw(12.5), 12.5))
    assertEquals("35", detailHeroCurrentText(sw(35.0), 35.0))
    val anime = MediaEntry(title = "A", mediaType = MediaType.ANIME, status = MediaStatus.WATCHING)
    assertEquals("7", detailHeroCurrentText(anime, 7.0))
}
```

(`sw(...)` is the same helper as in Task 2. Copy it into this file.)

- [ ] **Step 2: Run and confirm failure**

`.\gradlew.bat :app:testDebugUnitTest --tests "com.lx.tracklist.ui.detail.SoftwareDetailProgressTest"`. Expected: FAIL.

- [ ] **Step 3: Implement**

- `applySetProgress` SOFTWARE branch: `total = cur.softwareTotalHours()`, `value = clampedDouble.coerceAtMost(max(total, cur.customUnitCurrent))`; Completed when `value >= total`; `WATCHING` when it was Completed and `value < total`. Also normalize the unit, label and total as Task 2's increment does.
- `fillCompletedProgressTotals`: for Software, apply `withSoftwareCompletedHours()` (never reduces hours).
- `updateStatus`: call the new `applyStatusChange` and persist its result.
- `MediaRepository.batchUpdateStatus`: the Software fill described under Interfaces. This is new behaviour for a status change; Games keep today's behaviour.
- `DetailScreen`:
  - The edit dialog uses a decimal keyboard and prefills the current hours for Software, as the Game custom path does (`DetailScreen.kt:914`).
  - Extract `internal fun detailHeroCurrentText(entry: MediaEntry, current: Double): String` from the hero (`DetailScreen.kt:1077-1081`). It returns `MediaEntry.formatCustomUnitValue(current)` for Software and for Game with a CUSTOM unit, and `"${current.toInt()}"` otherwise. Use it in the hero so "12.5" isn't shown as "12".
  - The platform chip row renders `getSoftwarePlatformList()` for Software. The `GAME` chips stay as they are.
  - "Release Date" label: include SOFTWARE wherever MOVIE/GAME/MUSIC are grouped (e.g. `DetailScreen.kt` near lines 1424 and 1785).

- [ ] **Step 4: Run the tests and the full suite**

Expected: PASS.

- [ ] **Step 5: Commit**

`git commit -am "software: Detail hours editing and completion fill"`

---

### Task 8: Add/Edit Software section, validation, category switch, DB link

**Files:**
- Modify: `ui/edit/AddEditViewModel.kt` (`applyCategorySwitch`, `describeCategorySwitchChanges`, `applyEdits`, validation, external sync for the three sources, `applySoftwareSelection`), `ui/edit/AddEditScreen.kt` (Software section), `ui/edit/ExternalDbSearch.kt` (`ExternalResults.software`)
- Test: `app/src/test/kotlin/com/lx/tracklist/ui/edit/SoftwareAddEditTest.kt`

**Interfaces:**
- Consumes: Tasks 2, 3, 6.
- Produces:
  - `ExternalResults(..., val software: List<SoftwareSearchResult> = emptyList())`, included in `isEmpty` and `plus`.
  - `ExternalSyncUiState.softwareResults: List<SoftwareSearchResult> = emptyList()` (`AddEditViewModel.kt:57-67`), filled by `ExternalSyncUiState.withResults` (`:69-74`) from `results.software`.
  - `internal fun applySoftwareSelection(state: AddEditUiState, details: SoftwareDetails): AddEditUiState`. Fills the creator, description, tags, cover (only when blank or a remote URL), release date, platforms (union), external ID/source and score. Never touches hours, status or title; the provider title goes into the alternate titles.
  - `internal fun validateSoftwareHours(used: Double, total: Double?): String?`. Returns null when valid, or the A.2 error string.

- [ ] **Step 1: Write the failing tests**

```kotlin
@Test fun totalBelowHoursUsedIsRejected() {
    assertEquals("Total hours must be at least the hours used (120h)", validateSoftwareHours(120.0, 100.0))
    assertNull(validateSoftwareHours(50.0, null)) // blank → 100 default
    assertEquals("Total hours must be at least the hours used (12.5h)", validateSoftwareHours(12.5, 10.0))
    assertEquals("Total hours must be greater than 0.", validateSoftwareHours(0.0, 0.0))
    assertEquals("Total hours must be greater than 0.", validateSoftwareHours(0.0, -5.0))
    assertEquals("Total hours must be at most 99999.", validateSoftwareHours(0.0, 100000.0))
    assertNull(validateSoftwareHours(0.0, 99999.0))
}

@Test fun blankTotalSavesHundred() {
    val saved = applyEdits(original = null, s = softwareState(used = 5.0, total = null))
    assertEquals(100.0, saved.customUnitTotal, 0.0); assertEquals("Hours", saved.customUnitLabel)
    assertEquals(TrackingUnit.CUSTOM, saved.trackingUnit)
}

@Test fun savingKeepsSoftwarePlatforms() {
    val saved = applyEdits(original = null, s = softwareState(platforms = "Windows, macOS, Linux"))
    assertEquals("Windows, macOS, Linux", saved.gamePlatforms)
    assertEquals(listOf("Windows", "macOS", "Linux"), saved.getSoftwarePlatformList())
}

@Test fun categorySwitchRules() {
    val fromAnime = applyCategorySwitch(animeState(), MediaType.SOFTWARE)
    assertEquals(TrackingUnit.CUSTOM, fromAnime.trackingUnit); assertEquals("Hours", fromAnime.customUnitLabel)
    assertEquals(0.0, fromAnime.customUnitCurrent, 0.0); assertEquals(100.0, fromAnime.customUnitTotal!!, 0.0)
    assertTrue(describeCategorySwitchChanges(animeState(), MediaType.SOFTWARE).contains("Tracking will switch to Hours (100h target)"))

    // Game with a custom "Hours" unit → Software keeps hours and total, clears platforms
    val gameHours = gameState(unit = TrackingUnit.CUSTOM, label = "Hours", used = 40.0, total = 200.0, platforms = "Windows")
    val fromGame = applyCategorySwitch(gameHours, MediaType.SOFTWARE)
    assertEquals(40.0, fromGame.customUnitCurrent, 0.0); assertEquals(200.0, fromGame.customUnitTotal!!, 0.0)
    assertEquals("", fromGame.gamePlatforms)
    assertEquals(listOf("Platforms will clear"),
        describeCategorySwitchChanges(gameHours, MediaType.SOFTWARE).filter { it.contains("Platforms") || it.contains("Hours") || it.contains("Tracking") })

    val toGame = applyCategorySwitch(softwareState(used = 40.0, total = 200.0, platforms = "Windows"), MediaType.GAME)
    assertEquals(TrackingUnit.CUSTOM, toGame.trackingUnit); assertEquals("Hours", toGame.customUnitLabel)
    assertEquals(40.0, toGame.customUnitCurrent, 0.0); assertEquals(200.0, toGame.customUnitTotal!!, 0.0)
    assertEquals("", toGame.gamePlatforms)
    val toGameWarnings = describeCategorySwitchChanges(softwareState(used = 40.0, platforms = "Windows"), MediaType.GAME)
    assertTrue(toGameWarnings.contains("Platforms will clear"))
    assertFalse(toGameWarnings.any { it.contains("Percentage") || it.contains("Hours progress will reset") })

    val toBook = describeCategorySwitchChanges(softwareState(used = 40.0, platforms = "Windows"), MediaType.BOOK)
    assertTrue(toBook.contains("Hours progress will reset")); assertTrue(toBook.contains("Platforms will clear"))
}
```

Define the test helpers `softwareState(...)`, `gameState(...)` and `animeState()` from `AddEditUiState(...)` with the named fields (`mediaType`, `trackingUnit`, `customUnitLabel`, `customUnitCurrent`, `customUnitTotal`, `gamePlatforms`, `title = "Blender"`). The real signature is `applyEdits(original: MediaEntry?, s: AddEditUiState, activeUserId: Long = s.userId, now: Long = …)` (`AddEditViewModel.kt:1127`). The form's `customUnitTotal` is `Double?` while the entry's is `Double`. Today `applyEdits` stores null as `0.0` (`:1184`); for Software it must store `formTotal ?: 100.0` and then call `normalizeSoftwareHours()`.

- [ ] **Step 2: Run and confirm failure**

`.\gradlew.bat :app:testDebugUnitTest --tests "com.lx.tracklist.ui.edit.SoftwareAddEditTest"`. Expected: FAIL.

- [ ] **Step 3: Implement**

- **Software → Game is an exception to existing rules.** `applyCategorySwitch` normally sets `trackingUnit = defaultTrackingUnitFor(target)` (PERCENTAGE for Game), and `describeCategorySwitchChanges` normally adds "Tracking unit resets to Percentage". Skip both when the old type is SOFTWARE and the target is GAME, and keep `CUSTOM` / "Hours".
- **View model:** the A.8 switch rules, the A.2 validation and save rules, `applyEdits` (Software: unit CUSTOM, label "Hours", total = form value or 100, platforms saved verbatim), and wiring of external-sync search and apply for `WIKIDATA` / `FLATHUB` / `APP_STORE` through `SoftwareMetadataManager.searchSoftware` and `getSoftwareDetails`.
- **Screen:** a `MediaType.SOFTWARE ->` section next to the `MediaType.GAME ->` one (around `AddEditScreen.kt:1035`) containing:
  - "Platforms": FlowRow of `FilterChip` over `SoftwarePlatforms.CANONICAL`, plus a free-text field.
  - "Hours used": decimal `OutlinedTextField`.
  - "Total hours": decimal field with placeholder "100" and the validation error as `supportingText`.
- Save is disabled while `validateSoftwareHours` returns an error.
- **"Sync from External DB" dialog** (the existing button at `AddEditScreen.kt:348`): for Software it lists the three sources, searches through `SoftwareMetadataManager.searchSoftware`, and shows rows with the icon, title, `"Developer: X • year"` and a source chip. Picking a row calls `getSoftwareDetails`, then `applySoftwareSelection`.

- [ ] **Step 4: Run the tests and the full suite**

Expected: PASS.

- [ ] **Step 5: Commit**

`git commit -am "software: Add/Edit hours, platforms, switching and database link"`

---

### Task 9: Search tab integration

**Files:**
- Modify: `ui/search/SearchViewModel.kt` (formatters, attribution, `executeSearch`, `mapSoftwareToSearchResult`, add-to-library, `SearchResultItem.rawSoftwareResult`), `ui/search/SearchScreen.kt` (result row platforms, hide discovery, preview), `ui/search/SearchDiscoverySheet.kt` (no-op branches)
- Test: `app/src/test/kotlin/com/lx/tracklist/ui/search/SoftwareSearchTest.kt`

**Interfaces:**
- Consumes: Task 6.
- Produces:
  - `SearchResultItem.rawSoftwareResult: SoftwareSearchResult? = null`
  - `internal fun mapSoftwareToSearchResult(hit: SoftwareSearchResult): SearchResultItem`. Sets `mediaType = SOFTWARE`, `creator = hit.developer`, `posterUrl = hit.iconUrl`, `releaseYear`, `synopsis = hit.summary`, `score`, and `scoreSource = "App Store"` when a score is present.
  - The add flow builds `hit.toMediaEntry(..., details = SoftwareMetadataManager.getSoftwareDetails(hit).getOrNull())`.
  - `MediaRepository.isSoftwareIdentityCompatible(existing: MediaEntry, imported: MediaEntry): Boolean`, in `MediaRepository`'s `companion object` (`MediaRepository.kt:1653`) so the search screen and tests can call it without an instance. It returns true when either entry is not SOFTWARE. Otherwise it returns true unless both `creator` values are non-blank and don't loosely match (the same case-insensitive "equal or one contains the other" rule as `looselySame`, `MediaRepository.kt:1003`).

- [ ] **Step 1: Write the failing tests**

```kotlin
private val hit = SoftwareSearchResult(externalId = "Q173136", externalSource = "Wikidata", title = "Blender",
    developer = "Blender Foundation", releaseDateMillis = 757468800000L,
    platforms = listOf("Windows", "macOS", "Linux", "iPadOS"), license = "GPL-3.0", wikidataId = "Q173136")

@Test fun cardSubtitleAndPreview() {
    val item = mapSoftwareToSearchResult(hit)
    assertEquals("Developer: Blender Foundation • 1994 • Windows • macOS • Linux +1", formatSearchCardSubtitle(item))
    assertEquals("Windows • macOS • Linux • iPadOS • GPL-3.0", formatSearchPreviewUnits(item))
}

@Test fun placeholderAndAttribution() {
    assertEquals("Search software and apps (Wikidata / Flathub / App Store)...", formatSearchPlaceholder(SearchCategory.SOFTWARE))
    assertEquals("Results from Wikidata, Flathub & the App Store", formatSearchAttribution(SearchCategory.SOFTWARE, emptyList()))
}

@Test fun addMapsHoursDefaultsAndPlatforms() {
    val e = hit.toMediaEntry(status = MediaStatus.WATCHING)
    assertEquals(MediaType.SOFTWARE, e.mediaType); assertEquals("Blender Foundation", e.creator)
    assertEquals("Windows, macOS, Linux, iPadOS", e.gamePlatforms)
    assertEquals(TrackingUnit.CUSTOM, e.trackingUnit); assertEquals("Hours", e.customUnitLabel)
    assertEquals(0.0, e.customUnitCurrent, 0.0); assertEquals(100.0, e.customUnitTotal, 0.0)
    assertEquals("Wikidata", e.externalSource); assertEquals("Q173136", e.externalId)
    assertEquals(757468800000L, e.airedStartDate)
}

@Test fun sameTitleDifferentDeveloperIsNotTheSameApp() {
    val notesA = MediaEntry(title = "Notes", mediaType = MediaType.SOFTWARE, status = MediaStatus.WATCHING, creator = "Apple")
    val notesB = notesA.copy(creator = "Google")
    assertFalse(MediaRepository.isSoftwareIdentityCompatible(notesA, notesB))
    assertTrue(MediaRepository.isSoftwareIdentityCompatible(notesA, notesA.copy(creator = "apple inc.")))   // loose match
    assertTrue(MediaRepository.isSoftwareIdentityCompatible(notesA, notesA.copy(creator = null)))           // blank never contradicts
    assertTrue(MediaRepository.isSoftwareIdentityCompatible(notesA, notesA.copy(mediaType = MediaType.GAME))) // not both Software
}
```

- [ ] **Step 2: Run and confirm failure**

`.\gradlew.bat :app:testDebugUnitTest --tests "com.lx.tracklist.ui.search.SoftwareSearchTest"`. Expected: FAIL.

- [ ] **Step 3: Implement**

- Replace the Task 1 interim branches in `SearchViewModel`:
  - The `executeSearch` SOFTWARE branch calls `SoftwareMetadataManager.searchSoftware(query, limit = 20)` and maps each hit with `mapSoftwareToSearchResult`.
  - Software results set `canLoadMoreOverride = false` (no paging).
  - The error message comes from the result failure.
- `formatSearchAttribution` returns the A.1 string.
- Library match (`SearchViewModel.kt:755`): when `item.mediaType == SOFTWARE`, a `matchesExternal` hit counts only if `MediaRepository.isSoftwareIdentityCompatible(entry, MediaEntry(title = item.title, mediaType = SOFTWARE, creator = item.creator))` is also true.
- `SearchScreen`: Software rows show platform pills like game rows; hide the discovery entry point when `selectedCategory == SearchCategory.SOFTWARE`; and the preview's "Open" button uses `item.webUrl` / `openWebLabel`, which Task 3 made Software-aware.

- [ ] **Step 4: Run the tests and the full suite**

Expected: PASS.

- [ ] **Step 5: Manual smoke test on device or emulator**

Search "blender", then "notion", then "obs studio". In each case results appear, open links go to the right site, and Add creates an entry showing "0/100 Hours".

- [ ] **Step 6: Commit**

`git commit -am "software: Search tab with merged Wikidata, Flathub and App Store results"`

---

### Task 10: Detail refresh and "Open" options

**Files:**
- Modify: `ui/detail/DetailViewModel.kt` (replace the Task 3 interim refresh; related-loading returns empty), `util/ExternalLinkHelper.kt` (`buildSoftwareOpenOptions`, entry dispatch)
- Create: `data/remote/SoftwareSyncManager.kt`. This task adds only `applySyncedSoftwareDetails`; the rest comes in Task 13.
- Test: `app/src/test/kotlin/com/lx/tracklist/data/remote/SoftwareSyncTest.kt` (preservation part)

**Interfaces:**
- Produces:
  - `SoftwareSyncManager.applySyncedSoftwareDetails(entry: MediaEntry, details: SoftwareDetails, forceRefresh: Boolean, replaceCustomCovers: Boolean, now: Long): MediaEntry`
  - `ExternalLinkHelper.buildSoftwareOpenOptions(title: String, externalId: String?, externalSource: String?, websiteUrl: String?, wikipediaUrl: String?): List<ExternalOpenOption>`. Option order:
    1. Wikidata: `https://www.wikidata.org/wiki/<QID>` when the source is Wikidata, else `https://www.wikidata.org/w/index.php?search=<title>`.
    2. Wikipedia: `wikipediaUrl`, only when it is not null.
    3. Flathub: `https://flathub.org/apps/<id>` when the source is Flathub, else `https://flathub.org/apps/search?q=<title>`.
    4. App Store: `https://apps.apple.com/app/id<id>`, only when the source is App Store.
    5. Official website: only when `websiteUrl != null`.

    Titles: "Wikidata", "Wikipedia", "Flathub", "App Store", "Official website". Titles are URL-encoded in the search URLs.

- [ ] **Step 1: Write the failing tests**

```kotlin
@Test fun syncPreservesUserFields() {
    val user = MediaEntry(title = "My Blender", mediaType = MediaType.SOFTWARE, status = MediaStatus.ON_HOLD, score = 9,
        customUnitCurrent = 42.0, customUnitTotal = 300.0, trackingUnit = TrackingUnit.CUSTOM, customUnitLabel = "Hours",
        gamePlatforms = "Windows", userComments = "mine", coverImageUri = "content://local/cover.png")
    val d = SoftwareDetails(externalId = "Q173136", externalSource = "Wikidata", title = "Blender",
        description = "Body", developers = listOf("Blender Foundation"), iconUrl = "https://x/icon.png",
        platforms = listOf("macOS", "Linux"), tags = listOf("Graphics"), releaseDateMillis = 757468800000L)
    val out = SoftwareSyncManager.applySyncedSoftwareDetails(user, d, forceRefresh = true, replaceCustomCovers = false, now = 1L)
    assertEquals("My Blender", out.title); assertEquals(MediaStatus.ON_HOLD, out.status); assertEquals(9, out.score)
    assertEquals(42.0, out.customUnitCurrent, 0.0); assertEquals(300.0, out.customUnitTotal, 0.0)
    assertEquals("Windows, macOS, Linux", out.gamePlatforms)
    assertEquals("content://local/cover.png", out.coverImageUri) // custom cover kept
    assertEquals("Blender Foundation", out.creator); assertEquals("Q173136", out.externalId)
    assertTrue(out.alternateTitle!!.contains("Blender"))
    assertEquals(1L, out.lastMetadataSyncAt)
}

@Test fun fillOnlyWhenNotForced() {
    val e = MediaEntry(title = "Blender", mediaType = MediaType.SOFTWARE, status = MediaStatus.WATCHING, creator = "Kept", description = "Kept desc")
    val out = SoftwareSyncManager.applySyncedSoftwareDetails(e, SoftwareDetails("Q1", "Wikidata", "Blender", description = "New", developers = listOf("New Dev")), false, false, 1L)
    assertEquals("Kept", out.creator); assertEquals("Kept desc", out.description)
}

@Test fun openOptions() {
    val opts = ExternalLinkHelper.buildSoftwareOpenOptions("Blender", "Q173136", "Wikidata",
        "https://www.blender.org", "https://en.wikipedia.org/wiki/Blender_(software)")
    assertEquals(listOf("Wikidata", "Wikipedia", "Flathub", "Official website"), opts.map { it.title })
    assertEquals("https://www.wikidata.org/wiki/Q173136", opts[0].url)
    assertEquals("https://en.wikipedia.org/wiki/Blender_(software)", opts[1].url)
    assertEquals("https://flathub.org/apps/search?q=Blender", opts[2].url)

    val store = ExternalLinkHelper.buildSoftwareOpenOptions("Notion", "1232780281", "App Store", null, null)
    assertEquals(listOf("Wikidata", "Flathub", "App Store"), store.map { it.title })
    assertEquals("https://apps.apple.com/app/id1232780281", store[2].url)
}
```

- [ ] **Step 2: Run and confirm failure**

`.\gradlew.bat :app:testDebugUnitTest --tests "com.lx.tracklist.data.remote.SoftwareSyncTest"`. Expected: FAIL.

- [ ] **Step 3: Implement**

- `applySyncedSoftwareDetails` follows the A.7 preservation rules. The description goes through `buildSoftwareDescriptionWithMetadata`.
- `DetailViewModel.refreshMetadataFromExternalSource`: the SOFTWARE branch follows A.7, with its messages.
- `loadRelatedEntries`: SOFTWARE → `Result.success(emptyList())` with no network call.
- `ExternalLinkHelper` entry dispatch: `entry.mediaType == MediaType.SOFTWARE -> buildSoftwareOpenOptions(entry.title, entry.externalId, entry.externalSource, entry.softwareWebsiteUrl(), entry.softwareWikipediaUrl())`.

- [ ] **Step 4: Run the tests and the full suite**

Expected: PASS.

- [ ] **Step 5: Commit**

`git add -A; git commit -m "software: Detail refresh, open options and sync merge rules"`

---

### Task 11: Card, Library, Stats polish

**Files:**
- Modify: `ui/components/MediaCard.kt` (platform badge, cover `ContentScale.Fit` + padding for Software), `ui/detail/DetailScreen.kt` (header cover fit), `ui/stats/StatsViewModel.kt` + `ui/stats/StatsScreen.kt` (`isSoftware`, "Hours Used"), `ui/library/LibraryViewModel.kt` (copy already done in Task 3; verify)
- Test: `app/src/test/kotlin/com/lx/tracklist/ui/stats/SoftwareStatsTest.kt`

**Interfaces:**
- Produces:
  - Stats summary field `hoursUsed: Double` (default 0.0) and flag `isSoftware: Boolean`.
  - `internal fun softwareCoverContentScale(mediaType: MediaType): ContentScale`. Returns `ContentScale.Fit` for SOFTWARE and `ContentScale.Crop` otherwise. Card and Detail use it.

- [ ] **Step 1: Write the failing tests**

```kotlin
@Test fun hoursUsedSumsSpentTime() {
    val entries = listOf(sw(35.0), sw(100.0, status = MediaStatus.COMPLETED, rewatchCount = 1), sw(0.0, status = MediaStatus.PLAN_TO_WATCH))
    assertEquals(235.0, computeSoftwareHoursUsed(entries), 0.001) // 35 + (100 + 100)
}

@Test fun softwareSummaryUsesSoftwareLabels() {
    val s = summaryFor(MediaType.SOFTWARE) // build via the same factory StatsViewModel uses per category
    assertEquals("Using", s.getStatusLabel(MediaStatus.WATCHING))
    assertEquals("Plan to Use", s.getStatusLabel(MediaStatus.PLAN_TO_WATCH))
}
```

`internal fun computeSoftwareHoursUsed(entries: List<MediaEntry>): Double` sums `calculateSpentTimeMinutes() / 60.0` over entries with `mediaType == SOFTWARE`. Expose `summaryFor` by reusing StatsViewModel's existing per-category builder.

- [ ] **Step 2: Run and confirm failure**

`.\gradlew.bat :app:testDebugUnitTest --tests "com.lx.tracklist.ui.stats.SoftwareStatsTest"`. Expected: FAIL.

- [ ] **Step 3: Implement**

- Stats: the representative type is `SOFTWARE` when `isSoftware`; StatsScreen shows "Hours Used" for Software, formatted like the existing "hours played" figure, and the repeat label `MediaType.SOFTWARE.repeatedLabel()`.
- Card badge per A.1, shown for SOFTWARE when the platforms list isn't empty. Cover fit per A.6.

- [ ] **Step 4: Run the tests and the full suite**

Expected: PASS.

- [ ] **Step 5: Manual visual check**

A Software card shows a non-cropped square icon, `💻 Windows, macOS +1`, and "35/100 Hours" with "+5h".

- [ ] **Step 6: Commit**

`git commit -am "software: card badge, icon fit and Stats hours"`

---

### Task 12: Import and export

**Files:**
- Modify: `data/importer/CsvImporter.kt`, `data/importer/JsonImporter.kt`
- Test: `app/src/test/kotlin/com/lx/tracklist/data/importer/SoftwareImportExportTest.kt`

- [ ] **Step 1: Write the failing tests**

```kotlin
@Test fun csvSoftwareRow() {
    val csv = "title,type,status,progress,totalhours\nBlender,App,Using,42.5,200\nKrita,software,plan to use,,\n"
    val entries = CsvImporter.parse(csv.byteInputStream())
    val b = entries.first { it.title == "Blender" }
    assertEquals(MediaType.SOFTWARE, b.mediaType); assertEquals(MediaStatus.WATCHING, b.status)
    assertEquals(42.5, b.customUnitCurrent, 0.0); assertEquals(200.0, b.customUnitTotal, 0.0)
    val k = entries.first { it.title == "Krita" }
    assertEquals(MediaStatus.PLAN_TO_WATCH, k.status); assertEquals(100.0, k.customUnitTotal, 0.0)
    assertEquals(TrackingUnit.CUSTOM, k.trackingUnit)
}

@Test fun importRaisesTotalToHoursUsed() {
    val csv = "title,type,status,progress,totalhours\nGIMP,software,completed,150,100\n"
    assertEquals(150.0, CsvImporter.parse(csv.byteInputStream()).single().customUnitTotal, 0.0)
}

@Test fun headerVariantsMap() {
    // Header keys are normalized by stripping spaces, "_" and "-" (CsvImporter.kt:20-21)
    val csv = "Title,Type,Status,Hours Used,Total_Hours\nInkscape,Software,On Hold,7.5,50\n"
    val e = CsvImporter.parse(csv.byteInputStream()).single()
    assertEquals(MediaStatus.ON_HOLD, e.status); assertEquals(7.5, e.customUnitCurrent, 0.0); assertEquals(50.0, e.customUnitTotal, 0.0)
}

@Test fun jsonRoundTrip() {
    val e = MediaEntry(title = "Blender", mediaType = MediaType.SOFTWARE, status = MediaStatus.WATCHING,
        trackingUnit = TrackingUnit.CUSTOM, customUnitLabel = "Hours", customUnitCurrent = 12.5, customUnitTotal = 100.0,
        gamePlatforms = "Windows, Linux", externalId = "Q173136", externalSource = "Wikidata")
    val back = JsonImporter.parse(JsonExporter.exportToJson(listOf(e)).byteInputStream()).single()
    assertEquals(MediaType.SOFTWARE, back.mediaType); assertEquals(12.5, back.customUnitCurrent, 0.0)
    assertEquals("Windows, Linux", back.gamePlatforms); assertEquals("Wikidata", back.externalSource)
}
```

Entry points (verified): `CsvImporter.parse(inputStream: InputStream)` (`CsvImporter.kt:134`), `JsonImporter.parse(inputStream: InputStream)` (`JsonImporter.kt:249`), and `JsonExporter.exportToJson(entries, customCategories = emptyList(), subCategories = emptyList(), exportedAt = …): String` (`JsonExporter.kt:31`). Import dedupe for two Software entries with the same title but different developers is covered by `SoftwareSearchTest.sameTitleDifferentDeveloperIsNotTheSameApp` (Task 9). This task wires `isSoftwareIdentityCompatible` next to `isMusicIdentityCompatible` at `MediaRepository.kt:906` and `:940`.

- [ ] **Step 2: Run and confirm failure**

`.\gradlew.bat :app:testDebugUnitTest --tests "com.lx.tracklist.data.importer.SoftwareImportExportTest"`. Expected: FAIL.

- [ ] **Step 3: Implement**

- CSV header aliases, written in normalized form (lowercase, with spaces, `_` and `-` stripped): `hoursused` / `usedhours` and `totalhours` / `targethours`.
- `MediaRepository` import dedupe: at `:906` use `?.takeIf { isMusicIdentityCompatible(it, imported) && isSoftwareIdentityCompatible(it, imported) }`, and at `:940` `if (!isMusicIdentityCompatible(existing, imported) || !isSoftwareIdentityCompatible(existing, imported)) continue`.
- For SOFTWARE rows: hours used = the explicit `hoursused` column ?: the `progress` column ?: 0.0; total = `totalhours` ?: 100.0. Then apply `normalizeSoftwareHours()`.
- JSON importer: the default unit for SOFTWARE is CUSTOM, and `normalizeSoftwareHours()` is applied to every imported Software entry.

- [ ] **Step 4: Run the tests and the full suite**

Expected: PASS.

- [ ] **Step 5: Commit**

`git commit -am "software: CSV and JSON import rules for hours"`

---

### Task 13: Software Sync job (Settings, service, notifications)

**Files:**
- Modify: `data/remote/SoftwareSyncManager.kt` (complete it), `data/remote/SyncForegroundService.kt` (`SyncCombinedState.software`, running list, progress titles), `util/NotificationHelper.kt` (channel + completion notification), `ui/settings/SettingsViewModel.kt` (`startSoftwareSync`, eligible count), `ui/settings/SettingsScreen.kt` (Software Sync card + Re-fetch dispatch), `ui/home/HomeViewModel.kt` + `ui/library/LibraryViewModel.kt` (refresh grouping), `data/local/SyncJobLogs.kt` (if job-specific), `data/remote/SyncJobReadiness.kt` (if a job list exists there)
- Test: extend `app/src/test/kotlin/com/lx/tracklist/data/remote/SoftwareSyncTest.kt`

**Interfaces:**
- Produces, mirroring `MusicSyncManager` one-for-one:
  - `data class SoftwareSyncProgress(...)` with the same fields as `MusicSyncProgress`
  - `SoftwareSyncManager.progress: StateFlow<SoftwareSyncProgress>`
  - `fun isSoftwareSource(entry: MediaEntry): Boolean`
  - `fun needsSync(entry: MediaEntry, forceRefresh: Boolean, now: Long = System.currentTimeMillis()): Boolean`
  - `suspend fun syncSingleEntry(context, entry, repository, forceRefresh = false, replaceCustomCovers = false): Result<MediaEntry>`
  - `fun syncLibrary(context: Context, repository: MediaRepository, profileId: Long? = null, profileName: String? = null, forceRefresh: Boolean = false, targetEntryIds: Set<Long>? = null, replaceCustomCovers: Boolean = false)`, the same parameter list as `MusicSyncManager.syncLibrary`
  - `fun cancelSync(context: Context? = null)`
  - `SettingsViewModel.startSoftwareSync(context: Context, force: Boolean, replaceCustom: Boolean)`

- [ ] **Step 1: Write the failing tests**

```kotlin
@Test fun eligibilityAndNeedsSync() {
    val e = MediaEntry(title = "Blender", mediaType = MediaType.SOFTWARE, status = MediaStatus.WATCHING)
    assertTrue(SoftwareSyncManager.isSoftwareSource(e))
    assertTrue(SoftwareSyncManager.isSoftwareSource(e.copy(externalSource = "App Store", externalId = "1")))
    assertFalse(SoftwareSyncManager.isSoftwareSource(e.copy(mediaType = MediaType.GAME)))
    assertTrue(SoftwareSyncManager.needsSync(e, forceRefresh = false)) // no cover/creator/description
    val complete = e.copy(coverImageUri = "https://x", creator = "Blender Foundation", description = "d",
        externalId = "Q173136", externalSource = "Wikidata", lastMetadataSyncAt = System.currentTimeMillis())
    assertFalse(SoftwareSyncManager.needsSync(complete, forceRefresh = false))
    assertTrue(SoftwareSyncManager.needsSync(complete, forceRefresh = true))
}
```

- [ ] **Step 2: Run and confirm failure**

`.\gradlew.bat :app:testDebugUnitTest --tests "com.lx.tracklist.data.remote.SoftwareSyncTest"`. Expected: FAIL.

- [ ] **Step 3: Implement**

- Copy the structure of `MusicSyncManager.syncLibrary`: worker loop, cancellation, progress, logs and notifications. Swap in `SoftwareMetadataManager.resolveSoftwareMetadataForSync` and `applySyncedSoftwareDetails`.
- Add a 3,000 ms delay before any App Store request inside the job (A.4.2).
- Wire the job into:
  - `SyncForegroundService`: `SyncCombinedState` gains `val software: SoftwareSyncProgress`, which is included in `isAnyRunning`, the running list, titles and the summary parts.
  - `NotificationHelper`: a channel named `SyncJob.SOFTWARE.displayName`, with description "Shows completion updates for Software Sync".
  - The Settings card titled `SyncJob.SOFTWARE.displayName`, with Sync and Re-fetch buttons and `pendingRefetchJob = SyncJob.SOFTWARE`.
  - The Re-fetch `when`: `SyncJob.SOFTWARE -> onStartSoftwareSync(true, replaceCustom)`.
  - `SettingsViewModel` count: `SyncJob.SOFTWARE to entries.count { SoftwareSyncManager.isSoftwareSource(it) && it.title.isNotBlank() }`.
  - Home and Library refresh: route `grouped[SyncJob.SOFTWARE]` IDs to `SoftwareSyncManager.syncLibrary(..., targetEntryIds = ids)`, as Music does.

- [ ] **Step 4: Run the tests and the full suite**

Expected: PASS.

- [ ] **Step 5: Manual check**

Settings → Software Sync → Sync runs over 3+ Software entries, shows progress in the notification, and finishes with a completion notification. Re-fetch All asks for confirmation first.

- [ ] **Step 6: Commit**

`git add -A; git commit -m "software: Software Sync job in Settings, service and notifications"`

---

### Task 14: Documentation and final verification

**Files:**
- Modify: `README.md` (Features: a "Software" subsection with the A.1/A.2 summary, the provider list with attribution, and the A.8 note about older versions), `docs/Entity-Field-Source-Reference.md` (Software rows from the A.3 table)

- [ ] **Step 1: Update the docs** using the text from Part A. Keep the README voice consistent with the existing sections.

- [ ] **Step 2: Full verification**

Run, in order:
1. `.\gradlew.bat :app:testDebugUnitTest`. Expected: BUILD SUCCESSFUL, 0 failures.
2. `.\gradlew.bat :app:assembleDebug`. Expected: BUILD SUCCESSFUL.

- [ ] **Step 3: Manual validation**

Install the debug APK and walk through `docs/software_tracking_validation.md`. Record PASS/FAIL per case in that file's results table.

- [ ] **Step 4: Commit**

`git commit -am "software: docs for the Software category"`

---

# Part D — Handoff notes for the implementer

- **Order matters.** Task 1 must leave the build green, because later tasks rely on the enums. Tasks 4–5 (the API clients) depend only on Task 1. Task 6 also depends on Task 2, because it uses `SoftwarePlatforms` and the hours defaults.
- **Interim values.** Each placeholder from Task 1 (Step 5 table) and Task 3 (refresh early return) is replaced by a named later task. Before Task 14, search for `"Software refresh is not available yet"` and confirm it is gone.
- **Don't refactor neighbours.** Several touched files are large (`SettingsScreen.kt` is over 7,000 lines and `DetailScreen.kt` over 4,000). Add Software branches next to the Game/Music ones and change nothing else.
- **Network in tests.** Unit tests must never hit the network. Test parsers, builders and the injected `searchWith`; the clients themselves are exercised only by the manual checks.
- **Open decisions Alex may revisit (defaults chosen here):**
  1. Reaching the target auto-completes, like Games.
  2. Marking Completed fills hours to `max(used, target)` on every path: the Detail status picker, the Library batch bar and Finish Revisit. This differs from Games, which keep their hours when marked Completed.
  3. The repeat wording is "Revisit".
  4. There is no migration for an existing custom "Software" category.
  5. App Store results come from the US storefront (`country=us`).
  6. Stats count each finished revisit as a full target's worth of hours, on top of the current hours: hours used + revisits × target (e.g. 35h used with 1 finished revisit at a 100h target = 135h). Games that log "Hours" count only the logged hours (`MediaEntry.kt:371-378`), so the two categories differ here.
