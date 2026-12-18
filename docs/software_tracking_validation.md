# Software tracking — manual validation

Testers use this document after the Software category is implemented. It checks that the app matches [docs/software_tracking_feature_plan.md](software_tracking_feature_plan.md). It is not an implementation guide.

| | |
|---|---|
| **Written by** | Grok 4.7 (medium reasoning). Claude Opus 5.5 then resolved the ambiguities Grok raised, in the plan and here (section 7). |
| **Plan** | `docs/software_tracking_feature_plan.md` |
| **Plan date** | 2026-12-17 (header: planned 2026-12-17; providers verified live the same day) |
| **App the plan targets** | LX Track List 1.0.7, Room database version 25, branch `feture/Softwares` |
| **Review** | `docs/software_tracking_plan_review.md` was applied into the plan. Where the review and the plan disagree, follow the plan. One correction the plan already states: Wikidata `Q218616` is "proprietary software" and `Q620615` is "mobile app". |

## 1. Purpose, prerequisites, and how to record results

**Purpose.** Confirm the installed app follows Part A (behaviour), the user-visible parts of Part C, and the defaults in Part D. Every expected result below cites the plan section it comes from. User-visible strings are copied from the plan. Do not treat a behaviour as wrong when Part D lists it as a chosen default (section 6).

**Prerequisites.**

- A debug APK built after implementation (`.\gradlew.bat :app:assembleDebug`), installed on a device or emulator.
- A dedicated test profile, so real library data is left alone. A second profile is required for SW-EDG-07.
- Network on for search, add, and sync. A way to turn the network off (airplane mode) for SW-EDG-06.
- The seed entries and import files in section 2.
- Optional: a pre-existing custom category literally named Software, created before this feature existed. Only SW-IMP-12 needs it. Without it, run the reserved-name half of that case and mark the "already exists" half BLOCKED.

**Out of scope (A.9).** Do not file these as failures: Discovery or trending for Software, related software, GitHub / Homebrew / Chocolatey / Play Store providers, automatic usage tracking, a Library platform filter that applies to Software, per-platform hours, SVG logos, a cloud cache.

**How to record a result.** Fill one row in section 5. Use:

- **PASS** — the app matched the expected result, including the exact strings quoted here.
- **FAIL** — it did not. In Notes, write what the app actually showed, especially the exact label or message.
- **BLOCKED** — the case could not be run (no network, no second profile, no pre-existing custom category, live provider down). Say why.

Run P0 cases first. One failure does not stop the rest. Live provider text (a version number, a rating, a Wikipedia sentence) can change after 2026-12-17. Those cases pass when the field is present, correctly labeled, and consistent with the live source. They fail when the structural rule is broken (wrong source name, platforms collapsed to "PC" or "Mobile", hours reduced, a video game kept as software).

## 2. Test data

Create or search these titles on the test profile. Hours and status in the "Start as" column are the state later cases assume, unless a case says to start from a fresh add.

| Title | Why it is here | Start as | Notes from the plan |
|---|---|---|---|
| Blender | Rich desktop app. Wikidata, Flathub, and Wikipedia all know it. | Using, 0 hours, total blank or 100 | Wikidata `Q173136`. Flathub id `org.blender.Blender` (not the search field `org_blender_Blender`). Developer Blender Foundation. Site `https://www.blender.org`. English Wikipedia title `Blender (software)`. Release 2 Jan 1994 (year 1994 on search cards). A "blender" App Store search is a weak, often unrelated hit (A.4.1). |
| Notion | App Store app with a rating and an iPad. | Add from search when a case needs it | Track id `1232780281`, seller "Notion Labs, Incorporated", store release `2017-09-14`, devices include iPhone and iPad. US storefront only. |
| OBS Studio | Exact-title ranking against similarly named tools. | Add from search | Flathub id used in the plan: `com.obsproject.Studio`. |
| GIMP | CSV row whose hours exceed the target. | Import, do not hand-edit | See CSV below. |
| Krita | CSV row with an empty progress and no total. | Import | Defaults to Plan to Use and 100 hours. |
| Inkscape | CSV header written as "Hours Used" and "Total_Hours". | Import | On Hold, 7.5 of 50. |
| Notes | Same title, two developers. | Two hand-entered Software entries: developer `Apple` and developer `Google`, plus a search for "Notes" | Library identity and search merge use different blank-developer rules (A.4.2 and A.5). |
| FeatherPad | Obscure app with thinner metadata than Blender. | Search and add if it appears | A small Flatpak text editor. If it is missing, use the thinnest real software hit in any result list and write its name in Notes. The case is the keep-thin-results rule, not this one title. |

Also have, for regression cases, one ordinary Game, one Music track, and one Anime already on the test profile (or add them through their existing flows).

Hand-entered Software entries are enough for hours, cards, stats, and category switching. Search cases need the network.

### CSV — `software_seed.csv`

Hours used are the `progress` column. The `hours` column is gameplay time for Games and must be ignored for Software (A.8).

```csv
title,type,status,progress,totalhours,hours
Blender,App,Using,42.5,200,999
Krita,software,plan to use,,,
GIMP,software,completed,150,100,40
NotAProgram,tool,Using,5,10,
AliasDone,PROGRAMS,used,8,10,
```

### CSV — `software_headers.csv`

Header keys are compared after spaces, `_`, and `-` are removed (Task 12).

```csv
Title,Type,Status,Hours Used,Total_Hours
Inkscape,Software,On Hold,7.5,50
```

### CSV — `software_used_hours.csv`

`usedhours` / `targethours` are the other accepted names. `want to use` is a Plan to Use alias (A.1).

```csv
title,type,status,usedhours,targethours
Notion,application,want to use,1,80
```

### CSV — `software_hours_column_only.csv`

No `progress` column. The `hours` column must not become hours used.

```csv
title,type,status,hours
OBS Studio,App,Using,12
```

### JSON backup snippet

The app's backup is a wrapper with an `entries` array of entry objects (the existing Gson backup). Import this file with the app's JSON import. A second entry forces `normalizeSoftwareHours()` (A.8): a total of 0 becomes 100, and a total below the hours used is raised.

```json
{
  "app": "LX Track List",
  "version": 2,
  "exportedAt": 1765929600000,
  "totalCount": 2,
  "customCategories": [],
  "subCategories": [],
  "entries": [
    {
      "title": "Blender JSON",
      "mediaType": "SOFTWARE",
      "status": "WATCHING",
      "trackingUnit": "CUSTOM",
      "customUnitLabel": "Hours",
      "customUnitCurrent": 12.5,
      "customUnitTotal": 100.0,
      "gamePlatforms": "Windows, Linux",
      "externalId": "Q173136",
      "externalSource": "Wikidata"
    },
    {
      "title": "Legacy Hours",
      "mediaType": "SOFTWARE",
      "status": "COMPLETED",
      "trackingUnit": "CHAPTERS",
      "customUnitLabel": "Chapters",
      "customUnitCurrent": 150.0,
      "customUnitTotal": 0.0,
      "gamePlatforms": "Linux"
    }
  ]
}
```

Import from Settings. The input folder accepts CSV and JSON ("Copy your MAL XML/GZ, Tachiyomi (.tachibk), CSV, or JSON files there"), or use **Manual File Import & Export**. After each import, confirm the type filter includes Software before checking rows, so a filter does not hide them.

## 3. Test cases

Priorities: **P0** blocks release (hours, statuses, data loss, wrong provider). **P1** is the rest of the spec. **P2** is timing, length, and cases that need an extra profile or a pre-existing category.

### 3.1 Category and wording

#### SW-CAT-01 — Software is a real category, last, with the apps icon

**Priority:** P0 · **Plan:** A.1 (Position, Search category, Drawer / search icon); A.6 Home

**Preconditions:** Test profile open. No Software filter applied yet.

**Steps:**

1. Open the category drawer, the Library type chips, the Search category bar, Home counts, and Stats.
2. Compare Software's position with Music.

**Expected:** The category name is `Software`. It is last, after Music, in every list that follows media-type order. The drawer and the Search category use the apps icon. Home shows a Software count.

#### SW-CAT-02 — The five status labels

**Priority:** P0 · **Plan:** A.1 status table

**Preconditions:** One Software entry.

**Steps:**

1. Open the status picker on Detail.
2. Read every status, including the ones not currently selected. Set each in turn and read the Library card and the Detail status.

**Expected:** The five labels are exactly `Using`, `Plan to Use`, `Completed`, `On Hold`, and `Dropped`. There is no "Watching", "Playing", "Plan to Play", or "Plan to Watch" on a Software entry.

#### SW-CAT-03 — Developer, Revisit, and My Usage Dates

**Priority:** P0 · **Plan:** A.1 (`Creator role label`, repeat verbs, `personalDatesLabel`); A.2 Plan-to-Use row for the shared increment dialog

**Preconditions:** A Completed Software entry at 100 hours, and a separate Plan to Use entry at 0 hours.

**Steps:**

1. On Add/Edit for a Software entry, read the creator field label, the repeat-count field label, and the personal-dates section.
2. On the Completed entry, read the button that starts another run. Start it, read the banner, then read the finish button. Cancel afterwards if later hours cases still need this entry at 100 (SW-HRS-13 covers the full start/cancel result).
3. On the Plan to Use entry, tap + once and read the dialog. Dismiss it.

**Expected:**

- Creator role label: `Developer`.
- Dates section: `My Usage Dates`.
- Repeat wording uses `Revisit`, `Revisiting`, `Revisited`, and `Times Revisited`. The start control reads `Start Revisit`. While a revisit is in progress the banner reads `Revisiting` (and `Revisiting (#2)` only after one revisit is already finished). The finish control reads `Finish Revisit`. The count field on Add/Edit is `Times Revisited`.
- The + dialog title is `Start Using?`. The body contains `is currently in Plan to Use` and `change its status to Using`, plus `Adding progress indicates you have started this title.` The actions are `Start Using` and `Keep as Plan to Use`.

#### SW-CAT-04 — Search placeholder, attribution, and refresh source label

**Priority:** P0 · **Plan:** A.1 Search placeholder, Search attribution, Detail refresh source label; A.5

**Preconditions:** Network on.

**Steps:**

1. Select Software in Search and read the empty search field.
2. Submit `blender` and read the results footer.
3. Open a Software entry's refresh control and read the source name it names (the success text is checked in SW-DTL-01).

**Expected:**

- Placeholder: `Search software and apps (Wikidata / Flathub / App Store)...`
- Footer: `Results from Wikidata, Flathub & the App Store`
- Refresh source label: `Wikidata / Flathub / App Store`
- Software has no Discovery control (also SW-SRC-09).

#### SW-CAT-05 — Library release filter, with no airing filter

**Priority:** P1 · **Plan:** A.1 Library release filter copy; Task 3 `singleReleaseDateAndNoAiringFilter`

**Preconditions:** Library open on Software.

**Steps:**

1. Open the Library filters for Software.
2. Compare with the Anime filters on the same build.

**Expected:** Software offers the same release filter copy as Games, Movies, and Music: `Unreleased / Released`. It does not offer an ongoing or airing filter.

#### SW-CAT-06 — Subcategory and alternate-title hints, and the custom-category subtitle

**Priority:** P1 · **Plan:** A.1 `subcategoryPlaceholderExample`, `alternateTitlePlaceholderExample`, Custom category subtitle

**Preconditions:** Add/Edit open for a new Software entry.

**Steps:**

1. Read the subcategory hint and the alternate-title hint.
2. If the UI shows a custom-category summary for a Software custom category, read that subtitle. Otherwise create a custom category whose type is Software and whose name is not `Software` (for example `Work Apps`) and read its subtitle.

**Expected:**

- Subcategory hint: `e.g. Productivity, Dev Tools, Creative...`
- Alternate title hint: `e.g. Former name or edition (Pro, Community)`
- Custom category subtitle: `Software • Hours`

#### SW-CAT-07 — "Software" is reserved for a new custom category

**Priority:** P1 · **Plan:** A.1 via Task 1 `softwareUnitsSourcesRoutingAndCategory`; A.8 last bullet; Part D item 4

**Preconditions:** Add-custom-category flow available.

**Steps:**

1. Try to create a custom category named `Software`.

**Expected:** Creation is rejected with `"Software" is a reserved category name.` The quotation marks are part of the message. The built-in Software category is unchanged.

#### SW-CAT-08 — Unreleased badge, and no ongoing badge

**Priority:** P2 · **Plan:** A.1 `unreleasedBadge` / `ongoingBadge`

**Preconditions:** A Software entry whose release date is in the future. Set the date on Add/Edit if search does not return one.

**Steps:**

1. View the entry on the Library card and on Detail.
2. Read any airing or ongoing badge.

**Expected:** The short badge is `UNRELEASED` and the long label is `Unreleased`, the same pair Games use. There is no ongoing badge and no ongoing label.

### 3.2 Hours tracking

Stored total `0` means 100 everywhere the spec says "target" (A.2 `softwareTotalHours`). The Add/Edit form is the only path that saves the status and hours exactly as typed.

#### SW-HRS-01 — Default 100 and +5 from zero

**Priority:** P0 · **Plan:** A.2 rows "+" 0h and display; Global Constraints

**Preconditions:** Blender, Using, 0 hours used, total left at the default.

**Steps:**

1. Read the Library card and Detail before any tap.
2. Tap + once on the card.
3. Open Detail and tap + once more.

**Expected:** The progress text starts at `0/100 Hours`. The step control reads `+5h`. After the first tap it is `5/100 Hours` and still Using. After the second tap it is `10/100 Hours` and still Using. The unit shown is `Hours`.

#### SW-HRS-02 — Decimals

**Priority:** P0 · **Plan:** A.2 "+" 12.5h row and display examples

**Preconditions:** A Software entry set, on Add/Edit, to 12.5 hours used and total 100, status Using. Save it.

**Steps:**

1. Read the card progress text.
2. Open Detail and read the hero number.
3. Go back and tap + once on the card.

**Expected:** The card shows `12.5/100 Hours`, then `17.5/100 Hours`. The Detail hero number reads `12.5`, not `12` (Task 7 `detailHeroCurrentText`). Status stays Using. The fraction bar matches 12.5% then 17.5% of the track.

#### SW-HRS-03 — Reaching the target completes from Using, On Hold, and Dropped

**Priority:** P0 · **Plan:** A.2 invariant and the 97h "+" row; Part D item 1

**Preconditions:** Three Software entries, totals 100, hours used 97, statuses Using, On Hold, and Dropped. Clear the finish date on each first (re-save from Add/Edit with no finish date) so the "sets finish date when it was null" rule can be seen.

**Steps:**

1. Tap + once on each entry.
2. Read status, hours, and finish date.

**Expected:** Each becomes `100/100 Hours` and `Completed`. Each finish date is filled in. The last step adds 3 hours, not 5, and the control still reads `+5h`. On Hold and Dropped are not left in place once the target is reached this way.

#### SW-HRS-04 — + at the target, and + above the target, never removes hours

**Priority:** P0 · **Plan:** A.2 "+" 100h and 120h rows; Review Focus 3

**Preconditions:** One Completed entry at 100 of 100. One Completed entry at 120 of 100 (import GIMP, or set this up after SW-IMP-04). Note `updatedAt` is not on screen; use the visible hours and status only.

**Steps:**

1. Tap + on the 100-hour entry.
2. Tap + on the 120-hour entry.
3. Read both progress strings and both bars.

**Expected:** The first stays `100/100 Hours` and Completed. The second stays `120/100 Hours` and Completed. Hours are not reduced to 100. The 120-hour bar is full (`progressFraction` capped at 1).

#### SW-HRS-05 — + while Revisiting finishes the revisit

**Priority:** P0 · **Plan:** A.2 "+" while Revisiting row

**Preconditions:** A Completed Software entry at 100 of 100. Start Revisit, then set hours used to 95 while it is still revisiting (Detail set-hours). The revisit count before this + tap is 0 if this is the first revisit.

**Steps:**

1. Confirm the banner shows the entry is revisiting and hours are 95.
2. Tap +.

**Expected:** Hours are 100, status is Completed, the revisiting flag is off, and Times Revisited is 1 higher than before the tap (0 becomes 1 on a first revisit; the plan's worked example is count 1 becoming 2).

#### SW-HRS-06 — + on Plan to Use asks before it changes status

**Priority:** P0 · **Plan:** A.2 "+" on "Plan to Use" row; Task 2 `timeStats` (`shouldPromptStatusOnIncrement`)

**Preconditions:** Krita, or any Software entry, status Plan to Use, 0 hours.

**Steps:**

1. Tap +.
2. Choose `Keep as Plan to Use` if the dialog still allows the tap to add hours. If the only way to see both outcomes is two entries, use a second Plan to Use entry and choose `Start Using` on that one.

**Expected:** The dialog in SW-CAT-03 appears before the status changes. `Keep as Plan to Use` leaves the status as Plan to Use. `Start Using` moves it to Using. In both cases the hour step still follows the + rules (0 becomes 5 when the tap is applied). Movie and Music do not use this prompt; Software does.

#### SW-HRS-07 — Minus

**Priority:** P0 · **Plan:** A.2 "−" rows and the "dropping below the target" invariant

**Preconditions:** Three Software entries: 100 Completed; 50 On Hold; 3 Using. Totals 100.

**Steps:**

1. Tap − once on each.

**Expected:** 100 Completed becomes 95 and `Using`. 50 On Hold becomes 45 and stays On Hold. 3 becomes `0/100 Hours` (clamped, not −2). A Dropped entry that is decremented stays Dropped, because only Completed is moved by −.

#### SW-HRS-08 — Detail set-hours: normal, cap, and back to Using

**Priority:** P0 · **Plan:** A.2 set-hours rows; Task 7 `setHours`

**Preconditions:** One Using entry at 10 of 100. One Completed entry at 100 of 100. The edit prompt is checked in SW-DTL-04.

**Steps:**

1. On the 10-hour entry, set hours to `42.5` and save.
2. Set hours to `250` and save.
3. On the Completed 100-hour entry, set hours to `40` and save.
4. On an On Hold entry at 30 of 100, submit a negative value, then open the dialog again and submit it blank.
5. On a Completed entry at 100 of 100, submit a blank value.

**Expected:**

- 42.5 stays Using, progress `42.5/100 Hours`.
- 250 is stored as 100, status Completed (capped at the target).
- 40 on a Completed entry becomes 40 and `Using`.
- Step 4: both submissions store `0/100 Hours` and the status stays On Hold.
- Step 5: hours become 0 and the status becomes Using (the Completed → Using rule, A.2).

#### SW-HRS-09 — Set-hours does not cut hours that are already above the target

**Priority:** P0 · **Plan:** A.2 set-hours 130 row; Task 7 `setHours` legacy case

**Preconditions:** A Completed entry at 120 hours of a target of 100.

**Steps:**

1. Open set-hours and enter `130`. Save.
2. Open set-hours again and enter `110`. Save.
3. Enter `90`. Save.

**Expected:** 130 is stored as 120 and stays Completed. The upper bound is the greater of the target and the hours already stored. 110 is stored as 110 and stays Completed, because 110 is still at or above the target and below the stored 120. 90 is stored as 90 and becomes Using.

#### SW-HRS-10 — Mark Completed from the Detail status picker fills hours

**Priority:** P0 · **Plan:** A.2 Mark Completed rows; Task 7 `statusPickerCompletedFillsHours`; Part D item 2

**Preconditions:** A Software entry at 40 of 100, status Using, no finish date. A second Software entry whose stored total is 0 (Add/Edit blank total, or the legacy JSON entry before normalize — if normalize already rewrote 0 to 100, set the case up with 40 used and a target of 100 and treat the "0 means 100" fill as the unit-test pin in `completedHoursNeverReduce`). A third entry at 120 of 100.

**Steps:**

1. On the 40-hour entry, choose `Completed` from the status picker. Do not use set-hours.
2. On the 120-hour entry, choose `Completed` again (it may already be Completed; if the picker will not re-apply, set it to On Hold first, then back to Completed).
3. Set a Software entry to On Hold from the picker and confirm hours do not jump.

**Expected:** 40 becomes `100/100 Hours`, Completed, with a finish date. 120 stays 120, Completed. On Hold does not change hours. A stored total of 0 is a target of 100, so Mark Completed from 40 fills to 100, not to 0.

#### SW-HRS-11 — Library batch Completed fills Software only

**Priority:** P0 · **Plan:** A.2 Mark Completed; Task 7 `batchCompletedPicksOnlySoftware`

**Preconditions:** One Software entry at 40 of 100, Using. One Game at 40% progress (or 40 of a custom unit), not Completed. Both visible in Library.

**Steps:**

1. Select both entries.
2. Use the Library batch status action to set `Completed`.

**Expected:** The Software entry is 100 hours and Completed. The Game's progress value is still 40. Games do not gain this fill.

#### SW-HRS-12 — Finish Revisit fills to the target

**Priority:** P0 · **Plan:** A.2 Mark Completed row (Finish Revisit); Task 7 `fillCompletedProgressTotals`

**Preconditions:** Completed Software entry at 100 of 100. Start Revisit, then set hours to 40 while revisiting. Note the revisit count.

**Steps:**

1. Tap `Finish Revisit`.

**Expected:** Hours become 100 (max of 40 and the target), status Completed, revisiting ends, and Times Revisited increases by 1. Repeat with a revisit that is already at 120 of 100: Finish leaves 120 in place.

#### SW-HRS-13 — Start Revisit and Cancel Revisit

**Priority:** P0 · **Plan:** A.2 Start Revisit and Cancel Revisit rows

**Preconditions:** Completed Software entry, 80 hours used, target 100. (Mark Completed would have raised 80 to 100; set 80 from Add/Edit while leaving status Completed, which is the one path that may save that combination.)

**Steps:**

1. Tap `Start Revisit`. Read hours, status, and the banner.
2. Change hours to 15.
3. Tap the Cancel control next to `Finish Revisit`.
4. Start Revisit again, set hours to 30, then force-stop the app (the snapshot is held in memory, so a restart drops it). Reopen the entry and tap Cancel.

**Expected:** Start sets hours to `0/100 Hours`, status Using, and shows `Revisiting`. The stored revisit count does not increase on start. Cancel restores the snapshot: 80 hours and Completed, not revisiting, same revisit count as before Start. It does not leave the entry at 15, and it does not fill 15 up to 100. Step 4 (no snapshot): the entry becomes `100/100 Hours`, Completed, not revisiting (A.2 "Cancel Revisit (no snapshot)" row). If a force-stop doesn't clear the snapshot on your build, mark step 4 BLOCKED.

#### SW-HRS-14 — Add/Edit does not auto-complete

**Priority:** P0 · **Plan:** A.2 invariant exception ("The Add/Edit form is the only exception")

**Preconditions:** Add/Edit for a Software entry.

**Steps:**

1. Enter hours used `100`, total `100`, status `Using`. Save.
2. Enter hours used `10`, total `100`, status `Completed`. Save.

**Expected:** The first save stays Using at 100. The second stays Completed at 10. The form does not run the + or Mark Completed rules.

#### SW-HRS-15 — The three total-hours errors, in order

**Priority:** P0 · **Plan:** A.2 validation list; Task 8 `totalBelowHoursUsedIsRejected`

**Preconditions:** Add/Edit, Software. Save stays disabled while an error is shown (Task 8).

**Steps:**

1. Hours used 0, total `0`. Read the error. Repeat with total `-5`.
2. Hours used 0, total `100000`.
3. Hours used 120, total 100.
4. Hours used 12.5, total 10.
5. Hours used 150, total 0 (order check).
6. Hours used 50, total left blank.

**Expected:** Exact messages:

1. `Total hours must be greater than 0.`
2. `Total hours must be at most 99999.`
3. `Total hours must be at least the hours used (120h)`
4. `Total hours must be at least the hours used (12.5h)`
5. Still `Total hours must be greater than 0.` The "at least the hours used" check does not win when the total is 0 or negative.
6. Blank total is valid (no error). The save itself is SW-HRS-16.

The first two messages end with a period. The "at least the hours used" message does not.

#### SW-HRS-16 — Blank total saves 100, and the label is always Hours

**Priority:** P0 · **Plan:** A.2 form rules; A.2 "Readers ignore the stored label"; Task 8 `blankTotalSavesHundred`

**Preconditions:** New Software entry.

**Steps:**

1. Enter 5 hours used, leave total blank, save.
2. Reopen Add/Edit and read the unit label and both hour fields.
3. If a debug or export view shows the label, confirm it is Hours even when an older row was labeled something else (the JSON "Legacy Hours" entry after SW-IMP-05).

**Expected:** Saved total is 100, used is 5, tracking is the custom hours unit, label `Hours`. Progress reads `5/100 Hours`. Changing a stored label away from Hours still displays `Hours` for Software.

### 3.3 Data and descriptions

#### SW-DAT-01 — Description lines for a Wikidata-backed app

**Priority:** P0 · **Plan:** A.3 description format; Task 6 `detailsFieldPriority`

**Preconditions:** Network on. Add Blender from Search (details fetch, not a hand-typed shell).

**Steps:**

1. Open Detail and read the description from top to bottom.
2. Refresh once (SW-DTL-01) and read it again.

**Expected:** Metadata lines, when the value exists, are exactly these labels, each on its own line, after the body:

```text
Developer: Blender Foundation
Publisher: <only when Wikidata has a publisher>
License: <Wikidata license label, or the Flathub license when Wikidata has none>
Latest version: <live version>
Website: https://www.blender.org
Wikipedia: https://en.wikipedia.org/wiki/Blender_(software)
```

Empty lines are omitted. A second refresh does not duplicate the block. The body is the Wikipedia intro when that extract was used. `Developer:` and `Publisher:` stay searchable from Library and Home search.

The license sentence in the plan's sample (`GNU General Public License, version 3.0 or later`) and the fixture string in Task 6 (`version 2.0 or later`) are examples of the line, not a live promise. Pass on the `License:` label and on Wikidata winning over Flathub's SPDX id when both exist.

#### SW-DAT-02 — Wikipedia line is the attribution, and only when the body is the extract

**Priority:** P1 · **Plan:** A.3 Wikipedia paragraph; A.4.2 Attribution

**Preconditions:** Blender from SW-DAT-01. A second Software entry whose description you replace by hand with a short sentence and no Wikipedia line (or an App Store app that has no English Wikipedia extract).

**Steps:**

1. On Blender, read the Wikipedia URL.
2. On the entry with no extract, confirm there is no `Wikipedia:` line.
3. Edit Blender's description, save, refresh with a forced re-fetch (section 3.7), and confirm the old metadata lines were replaced rather than stacked.

**Expected:** Blender's URL is `https://en.wikipedia.org/wiki/Blender_(software)`: the English article title, spaces as `_`, parentheses left as-is. The line is present because the body is the Wikipedia extract (CC BY-SA). It is absent when the body is not that extract.

#### SW-DAT-03 — Platforms stay specific

**Priority:** P0 · **Plan:** A.3 Platforms rules 1–10; Review Focus 2

**Preconditions:** Blender and Notion added from search.

**Steps:**

1. Read Blender's platform chips and card badge.
2. Read Notion's chips.
3. Search or add any hit that is only described as Windows, macOS, and Linux.

**Expected:** Names are the canonical ones: `Windows`, `macOS`, `Linux`, `Android`, `iOS`, `iPadOS`, `ChromeOS`, `Web`. Blender shows the desktop names it actually has (the plan's merged example is `Windows`, `macOS`, `Linux`) and does not collapse them to `PC`. Notion includes `iOS` and, because its devices include an iPad, `iPadOS`. It does not collapse those to `Mobile`. `iPad` from a provider is `iPadOS`, not iOS. Windows Phone / Windows Mobile values are dropped. Anything unrecognized (the plan's examples include Solaris) is dropped from provider data.

#### SW-DAT-04 — Custom platforms typed by hand are kept

**Priority:** P1 · **Plan:** A.3 "In Add/Edit the user may also type custom platforms"; Task 2 `softwarePlatformsAreNeverGameCanonicalized`

**Preconditions:** Add/Edit on a Software entry.

**Steps:**

1. Select the Windows and iOS chips.
2. Type `Steam Deck` in the free-text platform field. Save.
3. Reopen the entry.

**Expected:** Chips offered are exactly `Windows`, `macOS`, `Linux`, `Android`, `iOS`, `iPadOS`, `ChromeOS`, `Web`, plus the free-text field. After save the platforms include `Windows`, `iOS`, and `Steam Deck`. `Steam Deck` is not dropped and is not renamed. Canonical names come first in canonical order; custom names follow, alphabetically.

#### SW-DAT-05 — One release date

**Priority:** P1 · **Plan:** A.1 Release date label; A.3 `airedStartDate`; Task 9 add mapping

**Preconditions:** Blender added from search.

**Steps:**

1. Read the date label on Detail and on Add/Edit.
2. Read the date value and the year on the search card (search card layout is SW-SRC-10).

**Expected:** The label is `Release Date`. There is a single date, no aired-end range, and no airing flag. Blender's date is 2 January 1994 (stored instant `757468800000`), shown in the same date format the app already uses for Games. The search year is `1994`.

#### SW-DAT-06 — Icon, tags, and the App Store score

**Priority:** P1 · **Plan:** A.3 `coverImageUri`, `tags`, `externalScore`; Task 5 score rule

**Preconditions:** Blender and Notion added from search.

**Steps:**

1. Look at both covers on the card and on Detail (cropping is SW-CRD-02).
2. Read Blender's tags.
3. Read Notion's score and its score source if the UI shows one.

**Expected:**

- The cover is a square icon or logo, not a poster crop. Source order is Flathub's largest icon, then App Store `artworkUrl512`, then the Wikidata logo, then the Wikipedia thumbnail.
- Tags are comma-separated, de-duplicated ignoring case, and at most 8. Flathub categories are split from CamelCase (`3DGraphics` displays as `3D Graphics`). A free license adds `Open Source`. The plan's Blender example includes `Graphics`, `3D Graphics`, and `Open Source` when those sources return them.
- Notion's score is on a 0–10 scale: the store's star rating times 2 (about 9.5 while the live rating is about 4.8), and the source is `App Store`. A result with fewer than 5 ratings stores no score.

### 3.4 Providers and search

#### SW-SRC-01 — Blender is one merged hit, anchored on Wikidata

**Priority:** P0 · **Plan:** A.4.2 Search, Merging, anchor priority; Task 6 `mergesByCrossIdsAndKeepsWikidataAnchor`

**Preconditions:** Network on. Software search.

**Steps:**

1. Search `blender`.
2. Open the Blender result that is the 3D suite. Read its source, developer, icon, and Open action.
3. Confirm you do not see a second full entry for the same Flathub id.

**Expected:** Wikidata, Flathub, and the App Store are queried for one submit. The suite and its Flathub record are one hit when the Flathub id matches Wikidata P4655 (`org.blender.Blender`). The anchor source is `Wikidata` (priority Wikidata, then Flathub, then App Store). The icon may still be the Flathub icon. The Open action for that hit is `Open Wikidata` and goes to `https://www.wikidata.org/wiki/Q173136`.

#### SW-SRC-02 — Video games and non-software are left out

**Priority:** P0 · **Plan:** A.4.2 "Is software" rule

**Preconditions:** Network on.

**Steps:**

1. Search `blender` and read every result subtitle or description.
2. Search `Celeste` (or another title whose Wikidata item is a video game).

**Expected:** Blender the application is listed. The German municipality and the surname are not listed as software results. A video game is excluded even when the item has a developer or a platform. Exclusion wins over the keep rules. `Q620615` (mobile app) and `Q218616` (proprietary software) are keep classes in the plan; testers will see that as real apps remaining in the list, not as raw ids.

#### SW-SRC-03 — Thin software is kept

**Priority:** P1 · **Plan:** A.4.2 keep rule for instance-of software; Task 4 `thinSoftwareItemsAreKept`

**Preconditions:** Network on.

**Steps:**

1. Search `FeatherPad`. If it is absent, search until a result appears that has a title and little else (no license, no icon, or no version).
2. Add that hit.

**Expected:** The hit is shown and can be added. Missing license, icon, or version does not drop it. Add still succeeds. Record the title you used.

#### SW-SRC-04 — Same title merges only with a compatible developer

**Priority:** P0 · **Plan:** A.4.2 Merging (c); Task 6 `titleMergeNeedsCompatibleDeveloper`

**Preconditions:** Network on.

**Steps:**

1. Search `Notes`.
2. Count hits that share the title `Notes` and read their developers.

**Expected:** Two hits with the same normalized title and different non-blank developers stay as two results (the plan's pair is Alpha Inc and Beta LLC; live names will differ). A trademark or `Notes™` with a developer that case-insensitively equals or contains the other (`alpha inc` versus `Alpha Inc`) is one hit. A hit with the same title and a blank developer stays separate from a hit that has a developer, unless a Flathub id or an App Store id already matched. Titles are compared after lowercasing, stripping ® and ™, and cutting at the first ` - ` or `: `.

#### SW-SRC-05 — Already in library uses the developer too

**Priority:** P0 · **Plan:** A.5 "Already in library"; Task 9 `sameTitleDifferentDeveloperIsNotTheSameApp`

**Preconditions:** Hand-entered Software `Notes` by `Apple`, and Software `Notes` by `Google`. Neither has an external id. Network on.

**Steps:**

1. Search `Notes`.
2. Find a result whose developer is Apple, or clearly contains "Apple" (loose match: equal, or one contains the other).
3. Find a result whose developer is a different company.
4. Add a Blender entry from Wikidata if it is not already there, then search `blender` again and look at the Flathub-backed Blender hit.

**Expected:** The Apple result is marked already in the library. The other company's `Notes` is not, even though the title matches. Blank developer does not block a match: a `Notes` result with no developer can show already-in-library against the Apple entry. This is the opposite of search merging, where a blank developer stays separate (SW-SRC-04). The same app saved from two providers still counts as one when the developers loosely match.

#### SW-SRC-06 — One provider down still returns hits; all three down shows the error

**Priority:** P0 · **Plan:** A.4.2 Failure behaviour; Task 6 `searchSurvivesOneProviderFailing`, `allProvidersFailingIsAnError`

**Preconditions:** Network on, then a way to simulate a dead network. A partial outage may be SW-EDG-05 if you cannot block a single host.

**Steps:**

1. Turn the network off and search `blender`.
2. Turn the network on and search a nonsense string such as `zzqq-no-such-software-9f3`.

**Expected:** When all three providers fail, the message is exactly `Couldn't reach Wikidata, Flathub, or the App Store. Please check your connection and try again.` When every provider succeeds with no hits, the app shows the same empty-results state other categories already use. The plan does not quote that empty string (see Ambiguities). A search that still has Flathub or the App Store must list those hits even if Wikidata fails; that half is SW-EDG-05 when you can only see it on a slow or partial network.

#### SW-SRC-07 — Search Open buttons and the attribution footer

**Priority:** P1 · **Plan:** A.5 "Open" button; A.1 attribution; Task 3 `searchItemLinksNeverPointAtMal`

**Preconditions:** Results for Blender (Wikidata), a Flathub-only app, and Notion (App Store).

**Steps:**

1. Read the footer.
2. Use Open on each anchor type.
3. Confirm none of the Software results offer MAL, AniList, Kitsu, MangaDex, IGDB, RAWG, TMDB, or Apple Music.

**Expected:**

- Footer: `Results from Wikidata, Flathub & the App Store`
- Labels: `Open Wikidata`, `Open Flathub`, `Open App Store`
- Wikidata URL: `https://www.wikidata.org/wiki/<QID>`
- Flathub URL: `https://flathub.org/apps/<appId>` with the real app id (`org.blender.Blender`), not the underscored search id
- App Store URL: the hit's store URL, otherwise `https://apps.apple.com/app/id<trackId>` (Notion: `https://apps.apple.com/app/id1232780281`)

#### SW-SRC-08 — App Store is stored as App Store, from the US storefront

**Priority:** P0 · **Plan:** A.4.2 App Store calls; Global Constraints external source strings; Review Focus 4; Part D item 5

**Preconditions:** Add Notion from an App Store hit, or any hit whose only anchor is the App Store.

**Steps:**

1. Add it and read the stored source on Detail or Add/Edit (the external database field).
2. Run a Software Sync or a Detail refresh on it (SW-DTL-01) and read the source again.
3. Use its Open action.

**Expected:** The source string is `App Store`, including after sync. It is never `iTunes` and never `Apple Music`. Open goes to `apps.apple.com`, not an Apple Music URL. Results come from the US storefront (`country=us`). An app that is not on the US store is absent; that absence is the chosen default, not a defect.

#### SW-SRC-09 — No Discovery for Software

**Priority:** P1 · **Plan:** A.5 first bullet; A.9

**Preconditions:** Search open.

**Steps:**

1. Select Software and look for the Discovery entry point.
2. Select Games and confirm Discovery is still there for Games.

**Expected:** Software has no Discovery menu and does not request a trending list. Games still have theirs.

#### SW-SRC-10 — Result subtitle and preview units

**Priority:** P1 · **Plan:** A.5 subtitle and preview; Task 9 `cardSubtitleAndPreview`

**Preconditions:** Search `blender` and open the preview for the suite.

**Steps:**

1. Read the card subtitle.
2. Open the preview and read the units line.

**Expected:** Subtitle shape: `Developer: <developer> • <year> • <up to 3 platforms separated by " • "> +N` when more than three platforms exist. The plan's Blender example with four platforms is `Developer: Blender Foundation • 1994 • Windows • macOS • Linux +1`. Unknown parts are left out, not shown as blanks. Preview units list every platform with ` • `, then the license, for example `Windows • macOS • Linux • iPadOS • GPL-3.0`. The `+N` truncation is only on the card subtitle.

#### SW-SRC-11 — Add to Library uses hour defaults

**Priority:** P0 · **Plan:** A.5 Add to Library; Task 9 `addMapsHoursDefaultsAndPlatforms` and the manual smoke step

**Preconditions:** Network on. A query that returns Blender.

**Steps:**

1. Add Blender.
2. Repeat with a result while the device is online but, if you can, after the details call has failed (airplane mode in the moment between the result list and Add). If that timing is impractical, mark this half BLOCKED and still check a normal add.

**Expected:** A normal add shows `0/100 Hours`, unit `Hours`, developer filled, platforms as in SW-DAT-03, and the external id of the anchor (`Q173136` / `Wikidata` for Blender). Release date is kept. If details fail, the add still succeeds from the search hit, with the same hour defaults. The status is whichever one you picked in the add sheet, as for other categories (A.5). The target is 100 whatever the status. Hours used start at 0, except when you add the app as **Completed**: then it starts at `100/100 Hours` with a full bar, and Stats "Hours Used" counts the 100 (review fix F-06).

#### SW-SRC-12 — Exact title ranks first

**Priority:** P1 · **Plan:** A.4.2 Ranking; Task 6 `rankingPutsExactTitleFirst`

**Preconditions:** Network on.

**Steps:**

1. Search `obs studio`.
2. Read the first result title.

**Expected:** The first result is the exact normalized title `OBS Studio`, ahead of a longer Wikidata title such as `OBS Studio Tools`, even if the longer one has a Wikidata id. Ranking order is: exact normalized title, then has a Wikidata id, then has an icon, then Wikidata / Flathub / App Store.

#### SW-SRC-13 — Game-related software is not mistaken for a video game

**Priority:** P0 · **Plan:** A.4.2 "Is software" rule, as narrowed by review fix F-02 (`docs/software_review_fixes_tracker.md`)

**Preconditions:** Network on.

**Steps:**

1. Search `steam`.
2. Search `dolphin emulator`.
3. Search `Celeste`.

**Expected:** Steam (the Valve client) and the Dolphin emulator appear as software results. Their Wikidata descriptions mention "video game" ("video game digital distribution service", "video game console emulator") but aren't about a video game, so they're kept. The game Celeste is still not a software result: items whose description is about a video game ("2018 video game", "video game developed by …") or that are instances of Q7889 stay excluded.

#### SW-SRC-14 — Flathub results appear in live search

**Priority:** P0 · **Plan:** A.4 provider matrix; review fix F-07

**Preconditions:** Network on.

**Steps:**

1. Search `blender` and open the preview of the Blender result. Note its sources.
2. Search for a Linux desktop app that has a Flathub page but no Wikidata item and no App Store listing; pick one on flathub.org before the test and record its name in Notes.

**Expected:** Blender's merged result carries the Flathub source: the Open buttons include `Open Flathub` with `https://flathub.org/apps/org.blender.Blender`. The Linux-only app appears as its own result with source Flathub, its Flathub icon, and a category such as `Graphics` or `3D Graphics` (capitalised, with spaces). Before F-07, live Flathub results were all dropped, so this case would have failed.

### 3.5 Add/Edit and Sync from External DB

#### SW-EDT-01 — Software section on the form

**Priority:** P0 · **Plan:** A.6 Add/Edit; A.2 form fields; Task 8 screen steps

**Preconditions:** Add/Edit for a new Software entry.

**Steps:**

1. Read the section under the shared fields.
2. Read the total field's empty hint.

**Expected:** A platform chip picker (SW-DAT-04), an `Hours used` decimal field, and a `Total hours` decimal field whose placeholder is `100`. There is no episode, chapter, or percentage block on a Software entry.

#### SW-EDT-02 — Save stays disabled while the total is invalid

**Priority:** P0 · **Plan:** Task 8 "Save is disabled while `validateSoftwareHours` returns an error"; A.2 validation

**Preconditions:** SW-HRS-15 messages visible.

**Steps:**

1. Enter total `0` and try to save.
2. Correct the total to `100` and save.

**Expected:** The error is shown as the total field's supporting text. Save cannot be completed while the error is up. A valid total saves.

#### SW-EDT-03 — Sync from External DB lists the three sources

**Priority:** P0 · **Plan:** A.6 "Sync from External DB"; Task 3 `externalSyncSourcesFor`; Task 8 dialog step

**Preconditions:** Add/Edit for Software, network on. The button label is the existing one, `Sync from External DB`.

**Steps:**

1. Open the dialog and read the sources.
2. Search `blender`.
3. Read one row.

**Expected:** The sources are Wikidata, Flathub, and App Store, and the default source is Wikidata. Rows show the icon, the title, `Developer: X • year` when those are known, and a source chip. No MAL, AniList, Kitsu, MangaDex, or TMDB source is offered.

#### SW-EDT-04 — Picking a database row does not touch hours, status, or title

**Priority:** P0 · **Plan:** Task 8 `applySoftwareSelection`; A.7 preservation is the sync cousin of this rule

**Preconditions:** A Software entry titled `My Blender`, status On Hold, 42 hours of 300, a local cover, your own comments. Network on.

**Steps:**

1. Sync from External DB, pick the real Blender, and apply.
2. Read title, status, hours, comments, cover, developer, description, platforms, and alternate titles.

**Expected:** Title stays `My Blender`. Status stays On Hold. Hours stay 42 of 300. Comments stay. The provider title `Blender` is added to alternate titles. Developer, description, tags, release date, external id, and score fill in. Platforms are the union, with the ones you already had kept first. The cover updates only when it was empty or already a remote http(s) URL; a local cover stays.

#### SW-EDT-05 — Saving writes Software platforms as themselves

**Priority:** P0 · **Plan:** Review Focus 2; Task 8 `savingKeepsSoftwarePlatforms`

**Preconditions:** Add/Edit, Software.

**Steps:**

1. Set platforms to Windows, macOS, and Linux. Save.
2. Reopen, and also look at the Library card badge.

**Expected:** The stored platforms are `Windows, macOS, Linux`, not `PC`. The badge can still shorten them for display (SW-CRD-01); the stored value does not.

### 3.6 Detail refresh and the Open menu

#### SW-DTL-01 — Refresh messages

**Priority:** P0 · **Plan:** A.7 Detail refresh; A.1 source label

**Preconditions:** Blender in the library, linked to Wikidata. A second Software entry with a nonsense title and no external id, for example `Zzqq No Such App 9f3`. Network on.

**Steps:**

1. Refresh Blender. Read the message.
2. Refresh Blender again without changing anything upstream. Read the message.
3. Refresh the nonsense title. Read the message.
4. Turn on airplane mode and refresh Blender. Read the message, then turn the network back on.
5. Search the screen, including a failed refresh, for `Software refresh is not available yet`.

**Expected:**

- After a real change: `Metadata refreshed from Wikidata / Flathub / App Store (Blender)` (the plan passes `"<source> (<title>)"` into the existing success helper, which prefixes `Metadata refreshed from`).
- When nothing changed: `Already up to date: no changes from Wikidata / Flathub / App Store (Blender)`.
- No match: `No matching software found for "Zzqq No Such App 9f3"`.
- Offline (step 4): the message starts with `Failed to refresh from Wikidata / Flathub / App Store: ` and is followed by the connection error. It is **not** `No matching software found…`. Blender's description and icon are unchanged (review fixes F-10 and F-04).
- `Software refresh is not available yet` does not appear. That string is an interim from Task 3 and Task 14 says it is gone before validation.

#### SW-DTL-02 — Open menu order

**Priority:** P0 · **Plan:** A.6 Open menu; Task 10 `buildSoftwareOpenOptions` and `openOptions`

**Preconditions:** Blender linked to Wikidata, with a website and a Wikipedia line. Notion linked to the App Store, with no website and no Wikipedia line stored.

**Steps:**

1. Open Blender's Open menu and read the entries top to bottom. Follow each.
2. Open Notion's Open menu and read the entries.

**Expected:** Order is Wikidata, then Wikipedia, then Flathub, then App Store, then Official website. Each row is omitted only under the Task 10 rules:

- Wikidata is always present: `https://www.wikidata.org/wiki/<QID>` when the source is Wikidata, otherwise a Wikidata search URL for the title.
- Wikipedia is present only when a Wikipedia URL is stored. Blender's target is `https://en.wikipedia.org/wiki/Blender_(software)`.
- Flathub is always present: `https://flathub.org/apps/<id>` when the source is Flathub, otherwise `https://flathub.org/apps/search?q=<title>`.
- App Store is present only when the source is App Store. Notion's target is `https://apps.apple.com/app/id1232780281`.
- Official website is present only when a website URL is stored. Blender's is `https://www.blender.org`.

Blender shows exactly `Wikidata`, `Wikipedia`, `Flathub`, `Official website` (no App Store row). Notion shows exactly `Wikidata`, `Flathub`, `App Store`. The labels have no "Open" prefix. Fail this case if the order, a label, or a URL is wrong.

Search-screen buttons stay `Open Wikidata` / `Open Flathub` / `Open App Store` (SW-SRC-07). That is a different control from this menu.

#### SW-DTL-03 — Related software is not fetched

**Priority:** P1 · **Plan:** A.6 Related section; A.3 `relatedEntriesJson`; Task 10 `loadRelatedEntries`

**Preconditions:** A Software entry open on Detail, network on. Watch the screen for a few seconds.

**Expected:** No related-items section appears. Nothing is fetched for alternatives or forks. The section stays hidden the same way it does for any entry with no related items.

#### SW-DTL-04 — Hero, edit prompt, release date, and platform chips

**Priority:** P1 · **Plan:** A.2 Detail hero and edit prompt; A.6 Detail; Task 7 `heroInfo` and screen steps

**Preconditions:** A Software entry at 35 of 100.

**Steps:**

1. Read the hero numbers, unit, and subtitle.
2. Open the hours editor and read the prompt. Confirm the keyboard allows a decimal and that the field is prefilled with 35.
3. Read the platform chips and the release-date heading.

**Expected:** Hero current 35, total 100, unit `Hours`, subtitle `Hours used`. The editor prompt is `Enter hours used`. Chips come from the Software platform list, not the Game list. The date heading is `Release Date`. Decimal hero values are checked in SW-HRS-02.

### 3.7 Sync

#### SW-SYN-01 — Fill-missing sync keeps fields you already filled

**Priority:** P0 · **Plan:** A.7 preservation, fill when blank; Task 10 `fillOnlyWhenNotForced`; Task 13 `needsSync`

**Preconditions:** Software entry `Blender`, creator `Kept`, description `Kept desc`, a cover already set, hours 42 of 300, status On Hold, score 9, a comment, a favorite flag. Network on.

**Steps:**

1. Settings → metadata sync → Software Sync. Tap `Fetch Missing`. Do not run Re-fetch All.
2. Open the entry.

**Expected:** Creator stays `Kept`. Description stays `Kept desc`. Status, score, hours, personal dates, comments, favorite, categories, and title are unchanged. An entry that already has a cover, a creator, and a description is not in the "needs sync" set for a fill-missing run. An entry missing any one of those three is eligible.

#### SW-SYN-02 — Re-fetch replaces metadata and keeps your cover when you do not ask to replace covers

**Priority:** P0 · **Plan:** A.7 force refresh and cover rules; Task 10 `syncPreservesUserFields`

**Preconditions:** Entry titled `My Blender`, On Hold, score 9, 42 of 300, platforms only `Windows`, comment `mine`, cover a local image (not an http URL). Linked or matchable to real Blender.

**Steps:**

1. Run Re-fetch All, leave "replace custom covers" off, and confirm (SW-SYN-06).
2. Read the entry.

**Expected:** Title stays `My Blender`. Status stays On Hold. Score stays 9. Hours stay 42 and 300. Comment stays. Local cover stays. Creator and description are replaced with the provider's. Platforms become the union with your order first: `Windows` plus the provider's platforms (the plan's example result is `Windows, macOS, Linux`). Alternate titles include `Blender`. External id is set if it was missing (`Q173136` when Wikidata matched). A last-synced time is updated.

#### SW-SYN-03 — A remote cover is replaced on re-fetch; an existing external id is kept

**Priority:** P1 · **Plan:** A.7 cover rule and external-id rule

**Preconditions:** Two Software entries. One has an http(s) cover URL and a known external id `Q173136` / `Wikidata`. One has a local cover.

**Steps:**

1. Re-fetch with custom-cover replacement off.
2. Read both covers and the external id of the first entry.
3. On a later run, re-fetch with `Also replace custom covers` on, using a copy or the local-cover entry.

**Expected:** The http(s) cover is replaced on a forced refresh even when custom covers are not selected. The local cover is kept until that checkbox is on. An external id that is already set is kept, not swapped for another provider's id.

#### SW-SYN-04 — Software Sync card and who it counts

**Priority:** P0 · **Plan:** A.7 Settings card; Task 13 wiring; A.1 sync job display name

**Preconditions:** At least three Software entries, one of them with a blank title if the app allows that save (otherwise skip the blank-title count and mark that half BLOCKED). One Game in the same library.

**Steps:**

1. Open Settings → metadata sync.
2. Read the Software card title, its actions, and the eligible count.
3. Compare the layout with the Music Sync card on the same screen.

**Expected:** The card title is `Software Sync`. Its buttons are `Fetch Missing` and `Re-fetch All`, the same as the Music Sync card. The description under the title reads exactly: `Fetches app icons, developers, descriptions, platforms, licenses, release dates and links for Software from Wikidata, Wikipedia, Flathub and the App Store.` The count includes Software entries with a non-blank title and excludes Games. A blank title is not counted (Task 13).

#### SW-SYN-05 — Notifications

**Priority:** P1 · **Plan:** Task 13 NotificationHelper; A.7 "same ... notification channel and logs"

**Preconditions:** Notification permission granted. At least three Software entries eligible for a fill-missing sync, or use Re-fetch so the job has work.

**Steps:**

1. Start Software Sync.
2. Read the progress notification, including its channel if the system UI shows the channel description.
3. Wait until it finishes. Read the completion notification.
4. Start it again and use `Cancel Sync` on the notification.

**Expected:** Progress is shown while the job runs, then a completion notification. The channel description is `Shows completion updates for Software Sync`. Completion uses the same pattern as Music Sync, with the job name `Software Sync`. A cancel ends in the same canceled state Music uses. Logs for the job exist wherever Music Sync writes logs.

#### SW-SYN-06 — Re-fetch asks first

**Priority:** P0 · **Plan:** Task 13 manual check "Re-fetch All asks for confirmation first"; A.7 same UI as Music Sync

**Preconditions:** Software Sync card visible, at least one Software entry.

**Steps:**

1. Tap Re-fetch All.
2. Read the dialog. Dismiss it and confirm no sync started.
3. Open it again, leave the cover checkbox off, and confirm.
4. Open it again and turn the cover checkbox on before confirming, if SW-SYN-03 still needs that run.

**Expected:** Nothing runs until you confirm. The dialog matches Music Sync's dialog on this build. Today that dialog is titled `Re-fetch All?`, the message is `Replaces covers, descriptions and tags for <N> entries.`, the confirm button is `Re-fetch All`, and the checkbox is `Also replace custom covers`. If Music's dialog text has changed, Software must match Music, not this sentence.

#### SW-SYN-07 — Home and Library pull-to-refresh include Software

**Priority:** P1 · **Plan:** A.7 Home / Library pull-to-refresh; Task 13 Home and Library refresh

**Preconditions:** A Software entry that still needs metadata (blank description), and a Music entry that needs metadata. Network on.

**Steps:**

1. On Home, pull to refresh. Watch which jobs run.
2. On Library, pull to refresh with both entries in the refreshed set.

**Expected:** Software entries are refreshed by Software Sync, the same way Music entries are refreshed by Music Sync. The Software entry receives metadata. The Music entry still uses Music sync only. A Software entry is not sent through the music, game, or anime job.

#### SW-SYN-08 — App Store calls inside the sync job are spaced

**Priority:** P2 · **Plan:** A.4.2 "During Software Sync, `SoftwareSyncManager` also waits 3,000 ms before each App Store request"

**Preconditions:** Three or more Software entries whose only source is the App Store. Network on.

**Steps:**

1. Re-fetch those entries.
2. Watch the progress notification timing.

**Expected:** App Store work is spaced by about 3 seconds per request, so a few App Store entries do not finish in one burst. Wikidata and Flathub do not use that 3-second wait. This is a rough observation, not a stopwatch test. The shared iTunes limiter stays at its existing interval so Music sync is not slowed (unit test `requestsCarryAppUserAgent`).

### 3.8 Import, export, and category switching

#### SW-IMP-01 — CSV seed rows, types, and statuses

**Priority:** P0 · **Plan:** A.8 CSV; A.1 aliases; Task 12 `csvSoftwareRow`

**Preconditions:** Empty test profile, or titles that will not collide. Import `software_seed.csv`.

**Steps:**

1. Import the file.
2. Open Blender, Krita, GIMP, AliasDone, and look for NotAProgram.

**Expected:**

| Title | Type | Status | Hours |
|---|---|---|---|
| Blender | Software | Using | 42.5 of 200 |
| Krita | Software | Plan to Use | 0 of 100, unit Hours |
| GIMP | Software | Completed | used 150, total **150** (SW-IMP-04) |
| AliasDone | Software | Completed | 8 of 10 |

`App`, `software`, and `PROGRAMS` are Software. `Using`, `plan to use`, and `used` map to Using, Plan to Use, and Completed. Importing as Completed does **not** fill 8 up to 10; only the Mark Completed paths do that. `NotAProgram` with type `tool` is not Software (`TOOL` is not an alias). Record what the importer did with that row; the plan only requires that it is not Software.

#### SW-IMP-02 — Header variants

**Priority:** P0 · **Plan:** A.8; Task 12 `headerVariantsMap`

**Preconditions:** Import `software_headers.csv` and `software_used_hours.csv`.

**Expected:** Inkscape is Software, On Hold, 7.5 of 50. Notion is Software, Plan to Use (`want to use`), 1 of 80. `Hours Used`, `Total_Hours`, `usedhours`, and `targethours` are accepted.

#### SW-IMP-03 — The hours column is not Software progress

**Priority:** P0 · **Plan:** A.8 "The existing `hours` column keeps its Games meaning"

**Preconditions:** Import `software_hours_column_only.csv`. Also look at Blender from `software_seed.csv`, which has `hours` = 999 and `progress` = 42.5.

**Expected:** OBS Studio is Software, Using, **0** of 100. It is not 12 hours. Blender from the seed file is 42.5 of 200, not 999.

#### SW-IMP-04 — A total below the hours used is raised

**Priority:** P0 · **Plan:** A.8 `normalizeSoftwareHours`; Task 12 `importRaisesTotalToHoursUsed`; Review Focus 3

**Preconditions:** GIMP row from the seed file: progress 150, total 100, status completed.

**Expected:** Hours used stay 150. Total becomes 150, not 100. Progress reads `150/150 Hours`. Status stays Completed.

#### SW-IMP-05 — JSON round trip and normalize

**Priority:** P0 · **Plan:** A.8 JSON backup; Task 12 `jsonRoundTrip`

**Preconditions:** The JSON snippet in section 2. Then export the two entries and import that export into a clean profile (or after deleting them).

**Steps:**

1. Import the snippet.
2. Read both entries.
3. Export to JSON and import that file again.

**Expected:** `Blender JSON` is Software, Using, 12.5 of 100, platforms `Windows, Linux`, source `Wikidata`, id `Q173136`. `Legacy Hours` is Software, label `Hours` (not Chapters), hours used 150, total **150** (0 means the default 100, then the total is raised to the hours used), tracking is the custom unit. The second import matches the first. A backup that contains Software must not be restored on an app version 1.0.7 or older; those builds read an unknown type as Anime (A.8). Confirm the README says so (Task 14). That README check is P2 and can be BLOCKED if the docs commit is not in the build you installed.

#### SW-IMP-06 — Import dedupe tells two developers apart

**Priority:** P0 · **Plan:** A.8 dedupe; A.5 identity rule; Task 9 `sameTitleDifferentDeveloperIsNotTheSameApp`; Task 12 wires the check at the music-identity call sites

**Preconditions:** Library already contains Software `Notes` by `Apple`.

**Steps:**

1. Import a CSV with two rows: `Notes,App,Using,1,10` is not enough, because the seed CSV in this pack has no developer column. Hand-import by the app's import if it has a creator column; if it does not, add the second copy through Add/Edit-from-import is not available. Use two JSON entries instead, both titled `Notes`, `mediaType` `SOFTWARE`, creators `Apple` and `Google`, and a third import of `Notes` with creator `apple inc.`.
2. Count library rows titled Notes.

**Expected:** `Google` produces a second Software entry. `apple inc.` does not: it loosely matches `Apple` (equal, or one contains the other) and is the same app. A blank creator does not split them. A Software `Blender` never merges with a Game or Anime named Blender.

If the CSV importer has no developer field, run this case with the JSON backup only, and say that in Notes.

#### SW-IMP-07 — Anime to Software

**Priority:** P0 · **Plan:** A.8 "Into Software from anything else"; Task 8 `categorySwitchRules`

**Preconditions:** An Anime entry with some episodes watched. Add/Edit, change the type to Software. Read the warning, then save if the warning is right.

**Expected:** The warning includes `Tracking will switch to Hours (100h target)`. After the switch, hours used are 0, total is 100, unit label is `Hours`. Episode progress is gone. An Anime entry normally has no platforms, so `Platforms will clear` is not listed; the app adds that sentence only when the entry being switched has platforms (`AddEditViewModel.kt:1096`).

#### SW-IMP-08 — Game that already uses Hours, into Software

**Priority:** P0 · **Plan:** A.8 Game-with-Hours exception; Task 8 gameHours assertions

**Preconditions:** A Game whose tracking unit is custom, label exactly `Hours`, 40 of 200, platforms `Windows`.

**Steps:**

1. Change the type to Software and read every warning.
2. Save and reopen.

**Expected:** Hours used stay 40. Total stays 200. Platforms are cleared. The only warning among the hours/platform/tracking sentences is `Platforms will clear`. There is no `Tracking will switch to Hours (100h target)` and no reset of the 40.

#### SW-IMP-09 — Game on a percentage, or a custom unit that is not Hours, into Software

**Priority:** P1 · **Plan:** A.8 "Into Software from anything else"

**Preconditions:** A Game at 40% (default percentage), platforms `Windows`. Optionally a second Game with a custom unit labeled `Levels`.

**Steps:**

1. Switch each to Software and read the warning and the hour fields.

**Expected:** This is the "anything else" path, not SW-IMP-08. Hours become 0 of 100, label `Hours`. Platforms clear. The warning includes `Tracking will switch to Hours (100h target)`.

#### SW-IMP-10 — Software to Game

**Priority:** P0 · **Plan:** A.8 Software → Game; Task 8 `toGame`

**Preconditions:** Software, 40 of 200, label Hours, platforms `Windows`, status Using.

**Steps:**

1. Change the type to Game. Read the warnings. Save.

**Expected:** It stays a custom Hours unit, 40 of 200. Platforms clear. The warning includes `Platforms will clear`. It does not include `Hours progress will reset` and it does not say the tracking unit resets to Percentage.

#### SW-IMP-11 — Software to Book

**Priority:** P0 · **Plan:** A.8 Software → any other type; Task 8 `toBook`

**Preconditions:** Software, 40 of 100, platforms `Windows`.

**Steps:**

1. Change the type to Book. Read the warnings. Save.
2. Repeat from a Software entry that has no platforms, and record whether the platform sentence appears.

**Expected:** Hours are reset. Warnings include `Hours progress will reset` and, when there were platforms, `Platforms will clear`. The no-platform repeat must not claim platforms will clear (`when there were any`).

#### SW-IMP-12 — An existing custom category named Software still works

**Priority:** P2 · **Plan:** A.8 last bullet; Part D item 4

**Preconditions:** A profile that already had a custom category named Software before this feature. If you cannot load one, mark this half BLOCKED. SW-CAT-07 covers the new-name rejection.

**Steps:**

1. Open Library and find both the built-in Software category and the custom one.
2. Open an entry that still lives in the custom category.
3. Use the Library batch "change category" action if you want to move it onto the built-in type. That move is optional.

**Expected:** The old custom category is still listed beside the built-in one. Its entries still open. Nothing is migrated automatically.

### 3.9 Card, Library, and Stats

#### SW-CRD-01 — Platform badge

**Priority:** P0 · **Plan:** A.1 card platform badge; Task 11 manual visual check

**Preconditions:** A Software entry with Windows, macOS, and Linux. A second with no platforms. A third with four platforms.

**Steps:**

1. Read the Library card badge on each.

**Expected:** Three platforms show `💻 Windows, macOS +1` (space after the emoji, comma-space between the first two names, space before `+1`). Four platforms show the first two in canonical order and ` +2`. No platforms means no badge. The badge does not use the Game controller emoji and does not say `PC`.

#### SW-CRD-02 — The icon is not cropped

**Priority:** P1 · **Plan:** A.6 Covers; Task 11 `softwareCoverContentScale`

**Preconditions:** Blender or Notion, whose icon is a full square logo.

**Steps:**

1. Compare the Software card with a Game or Anime poster card.
2. Open Detail and look at the header image.

**Expected:** The Software icon is fully visible, fit inside the poster box with padding (the plan specifies 12 dp on the existing surface colour), on the card and in the Detail header. It is not edge-cropped the way posters are. Game and Anime posters stay cropped.

#### SW-CRD-03 — Card progress and the +5h control

**Priority:** P0 · **Plan:** A.6 Card; A.2 display and quick-step; Task 11 manual check

**Preconditions:** A Software entry at 35 of 100, Using, with Windows, macOS, and Linux.

**Steps:**

1. Read the card.
2. Turn on a screen reader and focus the step control, if one is available. Otherwise mark the accessibility half BLOCKED.
3. Tap +.

**Expected:** The card shows a non-cropped icon, `💻 Windows, macOS +1`, the text `35/100 Hours`, a bar at 35%, and `+5h`. The screen reader name is `+5h Progress`. After the tap the text is `40/100 Hours`.

#### SW-CRD-04 — Stats "Hours Used" includes finished revisits

**Priority:** P0 · **Plan:** A.2 time stats; A.6 Stats; Task 11 `hoursUsedSumsSpentTime`; Part D item 6

**Preconditions:** A library whose only Software entries are these three:

- Using, 35 of 100, revisit count 0
- Completed, 100 of 100, Times Revisited 1 (finish one revisit, SW-HRS-12)
- Plan to Use, 0 of 100

No other Software entries on this profile.

**Steps:**

1. Open Stats for Software and read Hours Used.
2. Start a new revisit on the Completed entry and read Hours Used again before you finish it. Cancel the revisit afterwards so you do not disturb other cases.

**Expected:** With the three entries at rest, Hours Used is **235**. That is 35, plus 100 current on the completed entry, plus one full target of 100 for the finished revisit. The formula is `(hours used + revisit count × target) / 60` minutes, summed, then shown in hours. Plan to Use at 0 adds nothing.

While a revisit is in progress, Start has zeroed the counter and has not yet increased the revisit count, so the previous cycle is not in the total until Finish. After Start, before any new hours, the 235 drops by the 200 that entry was contributing (100 used + 100 for the finished revisit). Record the mid-revisit number; the required figure is the at-rest 235.

A Dropped or Completed entry contributes 0 remaining time. A Using entry at 35 of 100 has 65 hours remaining, if the screen shows remaining time the way other categories do.

#### SW-CRD-05 — Software stat labels, and the all-categories total

**Priority:** P1 · **Plan:** A.6 Stats; Task 11 `softwareSummaryUsesSoftwareLabels`

**Preconditions:** The three entries from SW-CRD-04, plus any non-Software time already on the profile. Note the all-categories time before adding Software, if you can start from a known number. Otherwise compare Software's 235 with the all-categories figure after the Software entries exist.

**Steps:**

1. Read the Software summary status labels and the repeat label.
2. Open the all-categories totals and see whether Software's hours are inside them.

**Expected:** Labels are `Using`, `Plan to Use`, and `Revisited` (not Watching, Plan to Watch, or Replayed). The all-categories time includes the Software hours.

#### SW-CRD-06 — The Library platform filter does not hide Software

**Priority:** P1 · **Plan:** A.6 Library; A.9 platform filter out of scope

**Preconditions:** Library contains a Windows Software entry and a PlayStation (or other non-matching) Game. The Game platform filter is available.

**Steps:**

1. Filter Library to a platform the Software entry does not use, with the type filter set so both categories can show, if the UI allows that. If the platform filter only exists inside Games, set it there and then switch the type chip to Software, and also to All.

**Expected:** Software entries stay visible. The platform filter does not remove them. Games still filter as before.

### 3.10 Isolation and regression

#### SW-ISO-01 — Software never uses anime, manga, or movie providers

**Priority:** P0 · **Plan:** Review Focus 1; Task 3; A.6 refresh and related

**Preconditions:** A Software entry with and without an external id. Network on.

**Steps:**

1. Search Software and use every Open action (SW-SRC-07, SW-DTL-02).
2. Open Sync from External DB (SW-EDT-03).
3. Refresh the entry and watch for a related-row load (SW-DTL-03).
4. Read the external source after an App Store add (SW-SRC-08).

**Expected:** No Software path calls or links MAL, AniList, Kitsu, MangaDex, or TMDB, and none shows `Open MAL`. Add/Edit sources are only Wikidata, Flathub, and App Store. The default source is Wikidata. Resolver / Tachiyomi matching does not run on Software.

#### SW-ISO-02 — Games, Music, and Anime still behave as before

**Priority:** P0 · **Plan:** Global Constraints "Existing behaviour must not change"; Task 3

**Preconditions:** One Game, one Music track, one Anime.

**Steps:**

1. Search each category and read the placeholder and the result source.
2. Open each entry's Open action.
3. Tap + on the Game and on the Anime and confirm their units are unchanged (percentage or episodes, not Hours, unless that Game was already custom Hours).

**Expected:** Games still use their game providers and game progress. Music still uses Apple Music / MusicBrainz and does not gain an App Store software source. Anime still uses its anime providers, including `Open MAL` when that entry has a MAL link. None of them show `Search software and apps (Wikidata / Flathub / App Store)...` or `0/100 Hours` unless you are looking at a Software entry.

#### SW-ISO-03 — Marking a Game Completed does not fill its progress

**Priority:** P0 · **Plan:** Task 7 `statusPickerCompletedFillsHours` Game assertion; A.2 "Unlike Games"

**Preconditions:** A Game at 40% (or 40 of its custom unit), status not Completed.

**Steps:**

1. Set it to Completed from the Detail status picker.
2. If SW-HRS-11 already did the batch half, do not repeat it.

**Expected:** The Game's progress stays 40. Only Software fills on Completed.

#### SW-ISO-04 — Sync and refresh do not canonicalize Software platforms into PC or Mobile

**Priority:** P0 · **Plan:** Review Focus 2; A.3; A.7 platform union

**Preconditions:** Blender with platforms `Windows, macOS, Linux` after add.

**Steps:**

1. Run a fill-missing sync and a Detail refresh.
2. Reopen platforms on Add/Edit and on the card.

**Expected:** They are still `Windows`, `macOS`, and `Linux`. They are not rewritten to `PC`. An iOS / iPadOS app is not rewritten to `Mobile`.

### 3.11 Edge cases

#### SW-EDG-01 — Empty title

**Priority:** P1 · **Plan:** Task 13 count (`title.isNotBlank`); A.7 title is never overwritten

**Preconditions:** Add/Edit, Software.

**Steps:**

1. Try to save a Software entry with an empty title.
2. If the save is rejected, record the existing validation and stop. PASS if Software uses the same empty-title rule as other categories.
3. If the save is accepted, open Software Sync and read the count, then search and sync. Confirm the app does not crash and that a later sync does not invent a title.

**Expected:** No Software-only crash. A blank title is not included in the Software Sync eligible count. The plan does not define a new empty-title error.

#### SW-EDG-02 — A very long title

**Priority:** P2 · **Plan:** A.3 "The user's title is never overwritten by sync"; no length limit is specified

**Preconditions:** A Software entry whose title is at least 300 characters.

**Steps:**

1. Save it. Open Library, Detail, and Search-from-library.
2. Refresh or re-fetch it.

**Expected:** The app does not crash. The title you typed is still the title after sync. The plan does not require truncation at a particular length. Note any clipping as a display issue in Notes, and fail only if the stored title changes or the app crashes.

#### SW-EDG-03 — 99999 is allowed and 100000 is not

**Priority:** P0 · **Plan:** A.2 validation items 2 and the boundary in Task 8

**Preconditions:** Add/Edit, Software, hours used 0.

**Steps:**

1. Set total to `99999` and save.
2. Set total to `99999.1` or `100000` and try to save.

**Expected:** 99999 saves and the progress target is 99999 (`0/99999 Hours`). 100000 and any total above 99999 show `Total hours must be at most 99999.` and do not save. This is the same rule as SW-HRS-15, checked at the boundary.

#### SW-EDG-04 — Negative and zero inputs

**Priority:** P0 · **Plan:** A.2 set-hours negative row, "−" clamp, validation item 1

**Preconditions:** A Software entry at 3 hours, Using.

**Steps:**

1. Detail set-hours: enter `-3`.
2. Tap − until it would go below 0.
3. Add/Edit: total `0`, then total `-5`, with hours used 0.
4. Add/Edit: hours used `-2`, total `100`. Record the result.

**Expected:** Set-hours of −3 stores 0. Minus stops at 0. Totals of 0 and −5 show `Total hours must be greater than 0.` Step 4 is not a validation error: the entry saves with `0/100 Hours` (A.2 "Hours used" rule; `normalizeSoftwareHours` clamps it). Negative hours on the card, or a crash, is a FAIL.

#### SW-EDG-05 — Slow network or one provider failing

**Priority:** P1 · **Plan:** A.4.2 Failure behaviour and rate limits; Review Focus 5

**Preconditions:** Network on, then a constrained network if the device can throttle it.

**Steps:**

1. Search `blender` on a slow connection.
2. If a provider errors or returns 429, read the results and any message.
3. Search again after the network recovers.

**Expected:** Hits from the providers that responded are shown. The search fails with `Couldn't reach Wikidata, Flathub, or the App Store. Please check your connection and try again.` only when all three fail. A single 429 does not wipe the other providers. You do not need to prove the 350 ms Wikimedia spacing by hand; that is `WikidataSoftwareParsingTest.requestsCarryAppUserAgent`.

#### SW-EDG-06 — Airplane mode in the middle of a sync

**Priority:** P1 · **Plan:** A.7 preservation; Task 13 `cancelSync`

**Preconditions:** Several Software entries eligible for re-fetch. Note each entry's hours, status, and title.

**Steps:**

1. Start Re-fetch All.
2. After the notification shows progress, turn on airplane mode.
3. If the notification offers `Cancel Sync`, use it.
4. Turn the network back on and read every entry that was in the job. Run the job again.

**Expected:** Hours, status, score, comments, and titles are unchanged on every entry. Entries the job had already updated keep the metadata it wrote and still keep those user fields. The job stops or reports failure; it does not clear the library. Entries that failed offline keep their previous description and icon. They are **not** overwritten with a one-line search summary and **not** marked as synced (review fix F-04). A later run with the network on fills what is still missing. The plan does not specify a unique airplane-mode toast.

#### SW-EDG-07 — Switching profiles

**Priority:** P1 · **Plan:** Task 13 `syncLibrary` profile id and profile name; Global Constraints, existing behaviour

**Preconditions:** Two profiles, A and B.

**Steps:**

1. On A, add Software `Blender` at 10 hours, Using.
2. Switch to B. Look at Library, Home, Stats, and the Software Sync count.
3. On B, add Software `Krita`.
4. Switch back to A. Run Software Sync from A.

**Expected:** B does not list A's Blender. A does not list B's Krita. Counts, stats, and sync on A affect only A's Software entries. This is the same profile split the other categories already use. The job may prefix a notification with the profile name, the way other sync jobs do.

## 4. Automated test checklist

Run these from the repo root on Windows after implementation. They are the JVM unit tests Part C names. They do not hit the network. A failing class blocks the manual cases that cite it.

Full suite, then the debug APK:

```text
.\gradlew.bat :app:testDebugUnitTest
.\gradlew.bat :app:assembleDebug
```

Task 14 expects `BUILD SUCCESSFUL` and 0 failures for the suite, then `BUILD SUCCESSFUL` for the APK.

| Class | Method | Gradle `--tests` value |
|---|---|---|
| `SoftwareCategoryTest` | `softwareLabelsAndVerbs` | `com.lx.tracklist.data.model.SoftwareCategoryTest` |
| `SoftwareCategoryTest` | `softwareTypeAndStatusAliases` | `com.lx.tracklist.data.model.SoftwareCategoryTest` |
| `SoftwareCategoryTest` | `softwareUnitsSourcesRoutingAndCategory` | `com.lx.tracklist.data.model.SoftwareCategoryTest` |
| `SoftwareCategoryTest` | `appStoreSourceIsNotAppleMusic` | `com.lx.tracklist.data.model.SoftwareCategoryTest` |
| `MediaTypeTest` | Not named. Task 1 updates the "all 8 media types" tests to "all 9". | `com.lx.tracklist.data.model.MediaTypeTest` |
| `SoftwareHoursTrackingTest` | `defaultTotalAndDisplay` | `com.lx.tracklist.data.model.SoftwareHoursTrackingTest` |
| `SoftwareHoursTrackingTest` | `incrementAndAutoComplete` | `com.lx.tracklist.data.model.SoftwareHoursTrackingTest` |
| `SoftwareHoursTrackingTest` | `incrementNeverReducesHoursAboveTotal` | `com.lx.tracklist.data.model.SoftwareHoursTrackingTest` |
| `SoftwareHoursTrackingTest` | `decrementRules` | `com.lx.tracklist.data.model.SoftwareHoursTrackingTest` |
| `SoftwareHoursTrackingTest` | `timeStats` | `com.lx.tracklist.data.model.SoftwareHoursTrackingTest` |
| `SoftwareHoursTrackingTest` | `normalizeSoftwareHours` | `com.lx.tracklist.data.model.SoftwareHoursTrackingTest` |
| `SoftwareHoursTrackingTest` | `softwarePlatformsAreNeverGameCanonicalized` | `com.lx.tracklist.data.model.SoftwareHoursTrackingTest` |
| `SoftwareHoursTrackingTest` | `completedHoursNeverReduce` | `com.lx.tracklist.data.model.SoftwareHoursTrackingTest` |
| `SoftwareHoursTrackingTest` | `storedZeroTotalMeansHundredEverywhere` | `com.lx.tracklist.data.model.SoftwareHoursTrackingTest` |
| `SoftwareRoutingIsolationTest` | `addEditSourcesAreSoftwareOnly` | `com.lx.tracklist.data.remote.SoftwareRoutingIsolationTest` |
| `SoftwareRoutingIsolationTest` | `resolversSkipSoftware` | `com.lx.tracklist.data.remote.SoftwareRoutingIsolationTest` |
| `SoftwareRoutingIsolationTest` | `searchItemLinksNeverPointAtMal` | `com.lx.tracklist.data.remote.SoftwareRoutingIsolationTest` |
| `SoftwareRoutingIsolationTest` | `singleReleaseDateAndNoAiringFilter` | `com.lx.tracklist.data.remote.SoftwareRoutingIsolationTest` |
| `WikidataSoftwareParsingTest` | `searchUrlAndUserAgent` | `com.lx.tracklist.data.remote.WikidataSoftwareParsingTest` |
| `WikidataSoftwareParsingTest` | `requestsCarryAppUserAgent` | `com.lx.tracklist.data.remote.WikidataSoftwareParsingTest` |
| `WikidataSoftwareParsingTest` | `thinSoftwareItemsAreKept` | `com.lx.tracklist.data.remote.WikidataSoftwareParsingTest` |
| `WikidataSoftwareParsingTest` | `parsesSoftwareEntityAndFiltersNonSoftware` | `com.lx.tracklist.data.remote.WikidataSoftwareParsingTest` |
| `WikidataSoftwareParsingTest` | `videoGamesAreNotSoftware` | `com.lx.tracklist.data.remote.WikidataSoftwareParsingTest` |
| `WikidataSoftwareParsingTest` | `timePrecision` | `com.lx.tracklist.data.remote.WikidataSoftwareParsingTest` |
| `WikidataSoftwareParsingTest` | `labelsIntroAndLogo` | `com.lx.tracklist.data.remote.WikidataSoftwareParsingTest` |
| `WikidataSoftwareParsingTest` | `descriptionBuilderStripsOldMetadata` | `com.lx.tracklist.data.remote.WikidataSoftwareParsingTest` |
| `FlathubAndAppStoreParsingTest` | `flathubSearchAndAppstream` | `com.lx.tracklist.data.remote.FlathubAndAppStoreParsingTest` |
| `FlathubAndAppStoreParsingTest` | `flathubIconPicksLargest` | `com.lx.tracklist.data.remote.FlathubAndAppStoreParsingTest` |
| `FlathubAndAppStoreParsingTest` | `htmlToText` | `com.lx.tracklist.data.remote.FlathubAndAppStoreParsingTest` |
| `FlathubAndAppStoreParsingTest` | `appStoreResultUsesAppStoreSource` | `com.lx.tracklist.data.remote.FlathubAndAppStoreParsingTest` |
| `FlathubAndAppStoreParsingTest` | `appStoreScoreNeedsFiveRatings` | `com.lx.tracklist.data.remote.FlathubAndAppStoreParsingTest` |
| `SoftwareMetadataMergeTest` | `mergesByCrossIdsAndKeepsWikidataAnchor` | `com.lx.tracklist.data.remote.SoftwareMetadataMergeTest` |
| `SoftwareMetadataMergeTest` | `titleMergeNeedsCompatibleDeveloper` | `com.lx.tracklist.data.remote.SoftwareMetadataMergeTest` |
| `SoftwareMetadataMergeTest` | `rankingPutsExactTitleFirst` | `com.lx.tracklist.data.remote.SoftwareMetadataMergeTest` |
| `SoftwareMetadataMergeTest` | `searchSurvivesOneProviderFailing` | `com.lx.tracklist.data.remote.SoftwareMetadataMergeTest` |
| `SoftwareMetadataMergeTest` | `allProvidersFailingIsAnError` | `com.lx.tracklist.data.remote.SoftwareMetadataMergeTest` |
| `SoftwareMetadataMergeTest` | `detailsFieldPriority` | `com.lx.tracklist.data.remote.SoftwareMetadataMergeTest` |
| `SoftwareDetailProgressTest` | `setHours` | `com.lx.tracklist.ui.detail.SoftwareDetailProgressTest` |
| `SoftwareDetailProgressTest` | `markCompletedFillsHours` | `com.lx.tracklist.ui.detail.SoftwareDetailProgressTest` |
| `SoftwareDetailProgressTest` | `statusPickerCompletedFillsHours` | `com.lx.tracklist.ui.detail.SoftwareDetailProgressTest` |
| `SoftwareDetailProgressTest` | `batchCompletedPicksOnlySoftware` | `com.lx.tracklist.ui.detail.SoftwareDetailProgressTest` |
| `SoftwareDetailProgressTest` | `heroInfo` | `com.lx.tracklist.ui.detail.SoftwareDetailProgressTest` |
| `SoftwareDetailProgressTest` | `heroNumberKeepsDecimals` | `com.lx.tracklist.ui.detail.SoftwareDetailProgressTest` |
| `SoftwareAddEditTest` | `totalBelowHoursUsedIsRejected` | `com.lx.tracklist.ui.edit.SoftwareAddEditTest` |
| `SoftwareAddEditTest` | `blankTotalSavesHundred` | `com.lx.tracklist.ui.edit.SoftwareAddEditTest` |
| `SoftwareAddEditTest` | `savingKeepsSoftwarePlatforms` | `com.lx.tracklist.ui.edit.SoftwareAddEditTest` |
| `SoftwareAddEditTest` | `categorySwitchRules` | `com.lx.tracklist.ui.edit.SoftwareAddEditTest` |
| `SoftwareSearchTest` | `cardSubtitleAndPreview` | `com.lx.tracklist.ui.search.SoftwareSearchTest` |
| `SoftwareSearchTest` | `placeholderAndAttribution` | `com.lx.tracklist.ui.search.SoftwareSearchTest` |
| `SoftwareSearchTest` | `addMapsHoursDefaultsAndPlatforms` | `com.lx.tracklist.ui.search.SoftwareSearchTest` |
| `SoftwareSearchTest` | `sameTitleDifferentDeveloperIsNotTheSameApp` | `com.lx.tracklist.ui.search.SoftwareSearchTest` |
| `SoftwareSyncTest` | `syncPreservesUserFields` | `com.lx.tracklist.data.remote.SoftwareSyncTest` |
| `SoftwareSyncTest` | `fillOnlyWhenNotForced` | `com.lx.tracklist.data.remote.SoftwareSyncTest` |
| `SoftwareSyncTest` | `openOptions` | `com.lx.tracklist.data.remote.SoftwareSyncTest` |
| `SoftwareSyncTest` | `eligibilityAndNeedsSync` | `com.lx.tracklist.data.remote.SoftwareSyncTest` |
| `SoftwareStatsTest` | `hoursUsedSumsSpentTime` | `com.lx.tracklist.ui.stats.SoftwareStatsTest` |
| `SoftwareStatsTest` | `softwareSummaryUsesSoftwareLabels` | `com.lx.tracklist.ui.stats.SoftwareStatsTest` |
| `SoftwareImportExportTest` | `csvSoftwareRow` | `com.lx.tracklist.data.importer.SoftwareImportExportTest` |
| `SoftwareImportExportTest` | `importRaisesTotalToHoursUsed` | `com.lx.tracklist.data.importer.SoftwareImportExportTest` |
| `SoftwareImportExportTest` | `headerVariantsMap` | `com.lx.tracklist.data.importer.SoftwareImportExportTest` |
| `SoftwareImportExportTest` | `jsonRoundTrip` | `com.lx.tracklist.data.importer.SoftwareImportExportTest` |

Command shape:

```text
.\gradlew.bat :app:testDebugUnitTest --tests "<FQCN>"
```

Example:

```text
.\gradlew.bat :app:testDebugUnitTest --tests "com.lx.tracklist.data.model.SoftwareHoursTrackingTest"
```

Task 1 also runs both category classes together:

```text
.\gradlew.bat :app:testDebugUnitTest --tests "com.lx.tracklist.data.model.SoftwareCategoryTest" --tests "com.lx.tracklist.data.model.MediaTypeTest"
```

Task 3 says you may extract `shouldSearchAnimeProvidersForRelated` and assert it is false for Software. That method is not in the required list. If it exists, it should be false for Software and the class above should still pass.

`SoftwareSyncTest` is created in Task 10 and extended in Task 13. One `--tests` value covers both methods.

## 5. Results

Leave Result, Tester, Date, and Notes blank until you run the case.

| ID | Priority | Result (PASS/FAIL/BLOCKED) | Tester | Date | Notes |
|---|---|---|---|---|---|
| SW-CAT-01 | P0 | | | | |
| SW-CAT-02 | P0 | | | | |
| SW-CAT-03 | P0 | | | | |
| SW-CAT-04 | P0 | | | | |
| SW-CAT-05 | P1 | | | | |
| SW-CAT-06 | P1 | | | | |
| SW-CAT-07 | P1 | | | | |
| SW-CAT-08 | P2 | | | | |
| SW-HRS-01 | P0 | | | | |
| SW-HRS-02 | P0 | | | | |
| SW-HRS-03 | P0 | | | | |
| SW-HRS-04 | P0 | | | | |
| SW-HRS-05 | P0 | | | | |
| SW-HRS-06 | P0 | | | | |
| SW-HRS-07 | P0 | | | | |
| SW-HRS-08 | P0 | | | | |
| SW-HRS-09 | P0 | | | | |
| SW-HRS-10 | P0 | | | | |
| SW-HRS-11 | P0 | | | | |
| SW-HRS-12 | P0 | | | | |
| SW-HRS-13 | P0 | | | | |
| SW-HRS-14 | P0 | | | | |
| SW-HRS-15 | P0 | | | | |
| SW-HRS-16 | P0 | | | | |
| SW-DAT-01 | P0 | | | | |
| SW-DAT-02 | P1 | | | | |
| SW-DAT-03 | P0 | | | | |
| SW-DAT-04 | P1 | | | | |
| SW-DAT-05 | P1 | | | | |
| SW-DAT-06 | P1 | | | | |
| SW-SRC-01 | P0 | | | | |
| SW-SRC-02 | P0 | | | | |
| SW-SRC-03 | P1 | | | | |
| SW-SRC-04 | P0 | | | | |
| SW-SRC-05 | P0 | | | | |
| SW-SRC-06 | P0 | | | | |
| SW-SRC-07 | P1 | | | | |
| SW-SRC-08 | P0 | | | | |
| SW-SRC-09 | P1 | | | | |
| SW-SRC-10 | P1 | | | | |
| SW-SRC-11 | P0 | | | | |
| SW-SRC-12 | P1 | | | | |
| SW-SRC-13 | P0 | | | | |
| SW-SRC-14 | P0 | | | | |
| SW-EDT-01 | P0 | | | | |
| SW-EDT-02 | P0 | | | | |
| SW-EDT-03 | P0 | | | | |
| SW-EDT-04 | P0 | | | | |
| SW-EDT-05 | P0 | | | | |
| SW-DTL-01 | P0 | | | | |
| SW-DTL-02 | P0 | | | | |
| SW-DTL-03 | P1 | | | | |
| SW-DTL-04 | P1 | | | | |
| SW-SYN-01 | P0 | | | | |
| SW-SYN-02 | P0 | | | | |
| SW-SYN-03 | P1 | | | | |
| SW-SYN-04 | P0 | | | | |
| SW-SYN-05 | P1 | | | | |
| SW-SYN-06 | P0 | | | | |
| SW-SYN-07 | P1 | | | | |
| SW-SYN-08 | P2 | | | | |
| SW-IMP-01 | P0 | | | | |
| SW-IMP-02 | P0 | | | | |
| SW-IMP-03 | P0 | | | | |
| SW-IMP-04 | P0 | | | | |
| SW-IMP-05 | P0 | | | | |
| SW-IMP-06 | P0 | | | | |
| SW-IMP-07 | P0 | | | | |
| SW-IMP-08 | P0 | | | | |
| SW-IMP-09 | P1 | | | | |
| SW-IMP-10 | P0 | | | | |
| SW-IMP-11 | P0 | | | | |
| SW-IMP-12 | P2 | | | | |
| SW-CRD-01 | P0 | | | | |
| SW-CRD-02 | P1 | | | | |
| SW-CRD-03 | P0 | | | | |
| SW-CRD-04 | P0 | | | | |
| SW-CRD-05 | P1 | | | | |
| SW-CRD-06 | P1 | | | | |
| SW-ISO-01 | P0 | | | | |
| SW-ISO-02 | P0 | | | | |
| SW-ISO-03 | P0 | | | | |
| SW-ISO-04 | P0 | | | | |
| SW-EDG-01 | P1 | | | | |
| SW-EDG-02 | P2 | | | | |
| SW-EDG-03 | P0 | | | | |
| SW-EDG-04 | P0 | | | | |
| SW-EDG-05 | P1 | | | | |
| SW-EDG-06 | P1 | | | | |
| SW-EDG-07 | P1 | | | | |

90 cases: 8 category, 16 hours, 6 data, 14 search, 5 Add/Edit, 4 Detail, 8 sync, 12 import and switching, 6 card and stats, 4 isolation, 7 edge.

## 6. Open decisions to confirm with the owner

These are the defaults in Part D. The plan already chose them. Confirm with Alex before filing a failure that asks for the other behaviour.

1. **Reaching the target auto-completes**, like Games. From +, and from the Detail set-hours dialog, including when the status was On Hold or Dropped. Finish date is set when it was empty.
2. **Marking Completed fills hours** to `max(hours used, target)` on the Detail status picker, the Library batch status action, and Finish Revisit. Games do not do this. Hours already above the target stay.
3. **The repeat word is "Revisit".** Controls read `Start Revisit` and `Finish Revisit`.
4. **No migration** for a custom category that is already named Software. New custom categories cannot take that name (`"Software" is a reserved category name.`).
5. **App Store results use the US storefront** (`country=us`). Apps that are not listed there will not appear.
6. **Stats "Hours Used"** counts each finished revisit as a full target on top of the current hours. The worked example is 235 for 35 hours plus a completed 100-hour entry with one finished revisit. Games that log Hours count only the logged hours, so the two categories differ on purpose.

## 7. Ambiguities found, and how they were resolved

Grok's first pass found 13 ambiguities. Claude then resolved them in the plan and updated the cases above to match. Plan section names are used instead of line numbers, because the line numbers shift with each edit.

| # | Ambiguity | Resolution | Cases updated |
|---|---|---|---|
| 1 | Open-menu label: "Wikipedia" or "Open Wikipedia" | **Resolved.** The menu label is `Wikipedia`, with no "Open" prefix. A.4.2 now says "the Detail Open menu's "Wikipedia" option". | SW-DTL-02 |
| 2 | Open menu "as available" vs Wikidata and Flathub always shown | **Resolved.** A.6 now spells out the Task 10 rule: Wikidata and Flathub always appear (search pages as a fallback); Wikipedia, App Store and Official website appear only when known. | SW-DTL-02 |
| 3 | Settings button "Sync (fill missing)" and the missing card description | **Resolved.** A.7 now uses the real Music labels, `Fetch Missing` and `Re-fetch All`, and quotes the card description. | SW-SYN-01, SW-SYN-04 |
| 4 | Detail hero decimals | **Resolved.** A.2 and Task 7 add `detailHeroCurrentText`, so the hero shows `12.5`, not `12`. New unit test: `heroNumberKeepsDecimals`. | SW-HRS-02, SW-DTL-04 |
| 5 | Anime → Software and "Platforms will clear" | **Resolved by the code.** That warning appears only when the entry has platforms (`AddEditViewModel.kt:1096`), and Anime entries normally have none. | SW-IMP-07 |
| 6 | Blank or negative set-hours and the status | **Resolved.** The A.2 row now says: 0h, status unchanged, except that Completed drops to Using. | SW-HRS-08 |
| 7 | Status when adding from search | **Resolved.** A.5 now says the status is whatever the user picks in the add sheet; `toMediaEntry`'s Plan to Use default applies only when no status is passed. | SW-SRC-11 |
| 8 | Empty-search wording is not quoted | **Open, deliberately.** The search reuses the existing empty-results state. SW-SRC-06 compares it with another category on the same build. | none |
| 9 | "Detail button" in Part D | **Resolved.** Part D now names the Detail status picker, the Library batch bar and Finish Revisit, the same three paths as A.2. | none |
| 10 | Part D revisit arithmetic vs the Task 11 total | **No conflict.** Part D's example is one entry (35h plus 1 revisit at 100h = 135h). Task 11's 235 covers three entries. Both follow the A.2 formula. SW-CRD-04 still expects 235 for the Task 11 data. | none |
| 11 | Negative hours used on Add/Edit | **Resolved.** A.2 now says a blank or negative "Hours used" saves 0h and is not a validation error. | SW-EDG-04 |
| 12 | Sample license text differs (GPL 3.0 vs 2.0) | **Not a conflict.** Both are illustrations. SW-DAT-01 expects the live Wikidata P275 label. | none |
| 13 | Cancel Revisit with no snapshot | **Resolved.** A.2 has a new row: with no snapshot, the existing fallback fills to the target and sets Completed. | SW-HRS-13 (step 4) |

The QID correction is not an ambiguity. The plan header and A.4.2 agree: `Q218616` is proprietary software and `Q620615` is mobile app. This supersedes the swap in the earlier review.
