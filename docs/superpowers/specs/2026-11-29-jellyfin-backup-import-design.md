# Jellyfin Backup Import — Design

Date: 2026-11-29
Status: Draft for approval

## Intent

Let LX Track List import a **Jellyfin server backup** (`jellyfin-backup-*.zip`) from Settings → Import, the same way it imports `.tachibk` files. The user picks **one Jellyfin user** and **which libraries** to bring in. Everything in the chosen libraries becomes an LX entry, and that user's watch history sets each entry's status and progress (Completed / Watching / Plan to Watch).

Why: the user's real viewing happens on their Jellyfin server. LX should mirror what's on the server and how far they've got, without re-entering it by hand.

## Goals

- Recognise a Jellyfin backup zip, whether it's picked with the file picker or listed in the home input folder.
- In the existing import preview dialog, show a Jellyfin section with:
  - a **Jellyfin user** dropdown (exactly one user per import);
  - a **library checklist**: library name → target LX category, item count, and a status breakdown for the selected user;
  - a **"Keep library names as sub-categories"** switch (off by default).
- Import every Movie, Series, and music track in the selected libraries. Set status and progress from the selected user's data.
- Reuse the existing import pipeline: the conflict strategy, the pre-import snapshot, notifications, and the status message.

## Non-goals

- Cover images. The backup has none (`Options.Metadata: false`). The existing sync jobs fill covers later.
- Importing several Jellyfin users at once, or merging their histories.
- Rewatch counts. Jellyfin's `PlayCount` counts play *starts*, not completions, so it's unreliable for this.
- Ratings or community scores from Jellyfin (see Builder's calls).
- Library types other than `movies`, `tvshows`, and `music` (books, photos, music videos, home videos, box sets, playlists, Live TV).
- Overriding the target category per library in the UI.
- Writing anything back to Jellyfin.

## Anti-goals (would be a failure even if it "works")

- Loading the whole 38 MB `BaseItems.json` into one String or DOM. It must be streamed.
- Silently creating sub-categories per library when the switch is off.
- Pulling any other user's watch data into the import.
- Storing anything sensitive from the backup. `Users.json` contains password hashes, so read only `Id` and `Username`.
- Breaking existing import formats, or "Import all input files".

## What a Jellyfin backup contains (verified against the sample)

Sample: `data/input/jellyfin-backup-20261129142918.zip` (Jellyfin `ServerVersion 12.4.0.0`, `BackupEngineVersion 0.2.0`). The repo's `data/input` is untracked. The sample holds personal data, so it must never be committed.

Zip layout:
- `manifest.json`: `ServerVersion`, `BackupEngineVersion`, `DateCreated`, and `Options` (`Database: true`). This file plus `Database/BaseItems.json` is the detection signature.
- `Database/*.json`: each file is one JSON array per DB table. Files may have a UTF-8 BOM. The entry order in the zip is not guaranteed (`UserData.json` comes before `BaseItems.json` in the sample).
- `Root/default/<Library>/options.xml`, `*.collection`, `*.mblink`: library folders. These aren't needed, because the same information is in `BaseItems.json`.

Tables used and the fields read:

| File | Fields read |
|---|---|
| `Users.json` | `Id`, `Username` |
| `BaseItems.json` | `Id`, `Type`, `Name`, `OriginalTitle`, `Overview`, `Genres` (pipe-separated), `Studios` (pipe-separated), `PremiereDate`, `EndDate`, `ProductionYear`, `RunTimeTicks`, `IndexNumber`, `ParentIndexNumber`, `IsVirtualItem`, `ExtraType`, `OwnerId`, `OriginalLanguage`, `Album`, `Artists`, `AlbumArtists`, `ParentId`, `TopParentId`, `SeasonId`, `SeriesId`, `Data` (a JSON string, parsed only for CollectionFolder and Series) |
| `UserData.json` | `ItemId`, `UserId`, `Played`, `PlayCount`, `PlaybackPositionTicks`, `IsFavorite`, `LastPlayedDate` |
| `BaseItemProviders.json` | `ItemId`, `ProviderId`, `ProviderValue` |

Item types (the `Type` field is a full .NET class name; match on its last segment):
- `CollectionFolder`: a **library**. `Name` is the library name. `Data.CollectionType` is one of `movies` / `tvshows` / `music` / …. `Data.PhysicalFolderIds` is a list of GUIDs **without dashes**.
- Items link to their library through `TopParentId`, which is the id of a **physical folder** (with dashes), not the CollectionFolder. Map each physical folder id to its library through `PhysicalFolderIds`, normalising dashes. One library can have several physical folders: "Shows English" has two.
- `Movie`, `Series`, `Season`, `Episode`, `MusicAlbum`, `Audio` are the content.
- Ignore `Video` items with `ExtraType`/`OwnerId` set (featurettes and other extras), and any item with `IsVirtualItem = true`.
- `Series.Data.Status` is `"Ended"` or `"Continuing"`.
- `ItemId = 00000000-0000-0000-0000-000000000001` (`PLACEHOLDER`) in UserData is detached history for items that no longer exist. Ignore it.
- **UserData has up to 3 rows per (user, item)**: the same history saved under different `CustomDataKey`s (the Jellyfin id, the TMDB id, the IMDb id, or a `shoko://` key). Merge them into one record per (user, item):
  - `Played` / `IsFavorite` = true if any row is true;
  - `LastPlayedDate` = the latest one;
  - `PlaybackPositionTicks` = the value from the row with the latest `LastPlayedDate`.

  The rows always agree in the sample, but merging must not depend on that. All counts below are distinct items, not rows.

Library inventory in the sample:

| Library | Type | Items | Anime signal |
|---|---|---|---|
| Anime 0 / 1 / 2 / U2 | tvshows (Shokofin) | 26 / 72 / 1 / 11 series | AniDB + Shoko provider IDs on every series |
| Shows English, Comedy | tvshows | 10 / 2 series | Tmdb / Tvdb / Imdb |
| Movies English / Hindi / Malayalam | movies | 696 / 20 / 7 | Tmdb / Imdb |
| Music Lossless | music | 8 albums, 33 tracks | MusicBrainz on albums |

Users: `alex`, `lx`, `inju`, `guest_1`, `guest_2`, `Mine`. Watch records, counted as distinct Movie/Series/Episode/Audio items with history: lx 131, inju 24, alex 19, guest_2 6, and none for the other two.

Expected result for user `lx` (from a reference script run on the sample):

| Library | Completed | Watching | Plan to Watch | Total |
|---|---|---|---|---|
| Anime 0 | 0 | 7 | 19 | 26 |
| Anime 1 | 2 | 2 | 68 | 72 |
| Anime 2 | 0 | 1 | 0 | 1 |
| Anime U2 | 0 | 4 | 7 | 11 |
| Shows English | 0 | 2 | 8 | 10 |
| Comedy | 0 | 0 | 2 | 2 |
| Movies English | 16 | 3 | 677 | 696 |
| Movies Hindi | 0 | 0 | 20 | 20 |
| Movies Malayalam | 0 | 1 | 6 | 7 |
| Music Lossless | 0 | 0 | 33 | 33 |

## Approaches considered

- **A. Libraries become sub-categories, reusing the tachibk checkbox list as it is.** This is the least new code. Its drawback is that every import permanently adds a sub-category per library ("Anime 0", "Anime 1", "Anime 2", "Anime U2"), which is clutter.
- **B. Libraries are an import-time choice, with an optional "keep as sub-categories" switch. (Chosen.)** The zip is parsed once into an in-memory model. The existing preview dialog gains a Jellyfin section with a user dropdown and a library checklist. Entries are rebuilt cheaply when the user changes. This gives no clutter by default, and A's behaviour is one switch away.
- **C. A separate Jellyfin import wizard.** This has the most room for detail, but it duplicates the conflict strategy, snapshot, and notification handling the current dialog already has. Rejected.

The user picked **B**.

## Decided behaviour

### Detection & entry points
- A file is a Jellyfin backup when it is a zip (starts with `PK\x03\x04`) containing `manifest.json` and `Database/BaseItems.json`. The `.zip` extension alone isn't enough. A zip that doesn't match → "Not a supported backup file" error.
- `StorageHelper.isSupportedFormat` accepts `.zip`. `detectType` → `"Jellyfin Backup (.zip)"` for zips.
- `importFromUri` and `importLocalFile` both route Jellyfin zips to the new flow.
- **"Import all input files"** skips Jellyfin zips and adds a parse note: `"<name>: Jellyfin backups must be imported one at a time"`. It does this because the user and library choice is per backup. (Builder's call; see below.)

### Library → LX category

| CollectionType | Target |
|---|---|
| `movies` | `MOVIE` |
| `music` | `MUSIC` (one entry per `Audio` track; LX tracks songs, not albums) |
| `tvshows` | `ANIME` if more than half of the library's series have an `AniDB` or `Shoko Series` provider ID, **or** the library name contains "anime" (case-insensitive); otherwise `SHOW` |
| anything else | Listed greyed out as "Not supported", not selectable |

### Status & progress (selected user only)
"Played" = UserData `Played == true`. "Started" = `PlaybackPositionTicks > 0` and not played.

**Movie**
- Played → `COMPLETED`, `finishDate = LastPlayedDate`.
- Started → `WATCHING`, `currentTimeMinutes = PlaybackPositionTicks / 600_000_000`.
- Otherwise → `PLAN_TO_WATCH`.

**Series** (regular episodes only: `ParentIndexNumber != 0`, not virtual, not an extra)
- Every regular episode played, **or** the Series item's own UserData is `Played` → `COMPLETED`.
- At least one episode played or started → `WATCHING`.
- Otherwise → `PLAN_TO_WATCH`.
- In Shokofin anime libraries, each Jellyfin Series is already one AniDB anime, which is one LX entry (MAL-style, one season per entry). In the sample, every "extra" season on an anime series is `Specials` (season 0), so it's excluded by the regular-episode rule.
- **ANIME** (and SHOW libraries with a single season):
  - `currentEpisodes` = number of played regular episodes;
  - `totalEpisodes` = number of regular episodes on the server.
- **SHOW with several seasons:**
  - `seasonEpisodesJson` = episodes per season, indexed by season number;
  - `totalSeasons` = number of regular seasons;
  - `currentSeasons` = the season of the furthest played episode;
  - `currentEpisodes` = played episodes in that season.

  This matches `MediaEntry.getTotalWatchedEpisodes()`, which treats `currentEpisodes` as within-season.
- If the furthest-progress episode is started but not played, set `currentTimeMinutes` from its position.
- `startDate` = earliest `LastPlayedDate` among played episodes. `finishDate` = latest, only when `COMPLETED`.
- `isAiring = (Data.Status == "Continuing")`.

**Music track (`Audio`)**
- Played → `COMPLETED`.
- Started → `WATCHING` (shown as Listening).
- Otherwise → `PLAN_TO_WATCH` (Plan to Listen).
- `finishDate = LastPlayedDate` when played.

**All types:** `isFavorite` = UserData `IsFavorite` on the Movie, Series, or Audio item.

### Metadata carried over
- `title` = `Name`. `alternateTitle` = `OriginalTitle` when it differs.
- `description` = `Overview`. `tags` = `Genres`, with `|` converted to `, ` (LX tags are comma-separated).
- `airedStartDate` / `airedEndDate` = `PremiereDate` / `EndDate`. `originalLanguage` = `OriginalLanguage`.
- `creator`: the first non-blank `Studios` value for Movie/Series, or the first `Artists` value (falling back to `AlbumArtists`) for Audio.
- Movie: `durationMinutes` = `RunTimeTicks / 600_000_000`.
- Series: `episodeLengthMinutes` from the Series `RunTimeTicks` when present.
- Audio:
  - `durationMinutes` column = **seconds** (`RunTimeTicks / 10_000_000`), per the MUSIC overload;
  - album title → the music album field (`movieSeriesName`);
  - `IndexNumber` → the track number field (`movieSeriesNumber`).
- External IDs:
  - Movie/Series with a `Tmdb` provider: `externalSource = TMDB`, `externalId` = the TMDB id. TMDB sync can then enrich them without guessing.
  - Anime: no external ID, because LX has no AniDB source. The Jikan/MAL sync matches by title as it does today.
  - Music: none.
- `createdAt` = the item's `DateCreated` (when it was added to the server) if present, otherwise now.

### Preview dialog (Jellyfin section)
Shown in the existing import preview dialog instead of the "Choose types / categories" list when the source is a Jellyfin backup. The conflict-strategy setting and the Import/Cancel buttons are unchanged.

```
Import Preview — jellyfin-backup-20261129142918.zip
Jellyfin 12.4 backup · 10 libraries

Jellyfin user        [ lx ▾ ]          131 watched items

Libraries                                   [Deselect All]
[x] Anime 0          → Anime     26 · 7 watching
[x] Anime 1          → Anime     72 · 2 completed · 2 watching
[x] Movies English   → Movies   696 · 16 completed · 3 watching
[x] Music Lossless   → Music     33
...
[ ] Keep library names as sub-categories

878 selected to import                    [Cancel] [Import]
```

- User dropdown: lists every user and their watch-record count. Default = the user with the most records. Changing it rebuilds the entries and counts for that user.
- Libraries: all supported libraries are pre-selected. Each counts toward "N selected to import".
- When the switch is on, each entry's `subCategory` = library name, and matching `SubCategory(categoryKey = <MediaType name>, name = <library>)` records are passed to `importEntries`.

## Constraints

- Android, Kotlin, Compose. Gson 2.11 is already a dependency: use `com.google.gson.stream.JsonReader` to stream the big tables.
- The import path currently reads files as a `ByteArray` (about 17 MB for the sample, which is acceptable). Zip entries need random access or two passes, because of table order. Using `ZipInputStream` over the bytes several times, or a temp file with `ZipFile`, are both fine.
- Must keep memory bounded: keep only the slim fields listed above, and only for the item types used.
- Must not break the existing importer tests or the `parseBytesWithContentSniffing` routing for other formats.

## Builder's calls (made here, open to correction)

- "Import all input files" skips Jellyfin zips with a note, rather than prompting mid-batch.
- Default Jellyfin user = the one with the most watch records.
- Unsupported library types are shown greyed out rather than hidden, so the user can see why they're missing.
- Jellyfin `Rating` and `CommunityRating` aren't imported. User ratings are empty in the sample, and `CommunityRating` mixes sources (AniDB-scale values on anime), which would break the existing score/source pairing rules.
- Library type is decided per library, not per series.
- Tests:
  - unit tests build a small **synthetic** Jellyfin zip in code: two users, one each of movie/anime/show/music libraries, and played/started/unplayed items;
  - an extra test parses `data/input/jellyfin-backup-*.zip` **only if present** (skipped otherwise), to check counts against the inventory above;
  - the real backup is never committed.
- The new code lives in `data/importer/JellyfinImporter.kt`. It exposes `parse(bytes) → JellyfinBackup` (users, libraries, slim items, user data, providers) and `buildEntries(backup, userId, libraryIds, keepSubCategories) → entries + subCategories`. Preview state carries the parsed `JellyfinBackup` plus `selectedUserId`, `selectedLibraryIds`, and `keepLibrariesAsSubCategories`.

## Left to the builder

- The exact Kotlin shape of the slim model and of the preview-state additions.
- Single-pass versus multi-pass zip reading.
- Exact wording of the helper text, and the styling, as long as it matches the existing import dialog's cards and chips.
- How season numbers with gaps map into `seasonEpisodesJson`. Missing seasons are 0, which the existing helpers already tolerate.
