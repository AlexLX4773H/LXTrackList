# Jellyfin Backup Import Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Import a Jellyfin server backup zip from Settings → Import. The user picks one Jellyfin user and a subset of libraries, and that user's watch history sets each entry's status and progress.

**Architecture:**
- A streaming reader (Gson `JsonReader` over `ZipInputStream`) turns the zip into a slim in-memory `JellyfinBackup`.
- A pure builder maps it to `MediaEntry` lists per library for one user.
- An immutable `JellyfinImportPreview` carried on the existing `ImportPreviewState` drives a new Jellyfin section inside the existing import dialog.
- `confirmImport` feeds the selected entries into the unchanged `MediaRepository.importEntries`.

**Tech Stack:** Kotlin, Jetpack Compose (Material 3), Gson 2.11 (`com.google.gson.stream.JsonReader`), `java.util.zip`, `java.time.Instant`, JUnit 4.

**Spec:** `docs/superpowers/specs/2026-11-29-jellyfin-backup-import-design.md`. Read it first. Its status/progress rules and its sample tables are the source of truth.

## Global Constraints

- Only these tables are read: `Users.json` (`Id`, `Username` only, never `Password`), `BaseItems.json`, `UserData.json`, `BaseItemProviders.json`. The zip `manifest.json` is used for detection and `ServerVersion`.
- `BaseItems.json` (38 MB in the sample) must be **streamed**. Never call `readText()` on it or build a DOM for it.
- Database JSON files may start with a UTF-8 BOM (`﻿`). Strip it before `JsonReader`.
- The zip entry order is not fixed. Read in one pass into raw records, then join.
- All Jellyfin ids are stored **normalised**: lowercase, with dashes removed. (`TopParentId` is dashed; `PhysicalFolderIds` are not.)
- Ticks: 1 tick = 100 ns. Minutes = `ticks / 600_000_000`. Seconds = `ticks / 10_000_000`.
- Dates are ISO-8601 with up to 7 fractional digits (`2026-05-27T18:01:51.0117034Z`). Parse with `Instant.parse` and store epoch millis. Unparseable → null.
- The sample `data/input/jellyfin-backup-20261129142918.zip` holds personal data. **Never commit it** or copy it into `src/test`.
- UI rules that existing tests enforce on `ui/**`:
  - no `fontSize = <digit>` (use `MaterialTheme.typography`);
  - `Card(shape = lxCardShape(), border = BorderStroke(lxCardBorderWidth(), LXBorder))`;
  - theme color tokens (`LXPrimaryGreen`, `LXTextPrimary`, `LXTextSecondary`, `LXSurfaceBlack`, `LXSurfaceElevated`, `LXBorder`) and no hard-coded `Color(0x…)`.
- Exact copy:
  - non-Jellyfin zip → `Not a supported backup file`;
  - import-all skip note → `<file name>: Jellyfin backups must be imported one at a time`;
  - switch label → `Keep library names as sub-categories`;
  - user label → `Jellyfin user`;
  - unsupported library → `Not supported`.
- Test command (from repo root, PowerShell): `.\gradlew.bat :app:testDebugUnitTest --tests "<FQN>" --console=plain -q`. Tests run with the working dir = `app/`.

## Review Focus

1. **A `.zip` that isn't a Jellyfin backup** must show `Not a supported backup file` and import nothing. It must not fall through to the CSV sniffer and produce garbage entries. Test owned by Task 4.
2. **Backups from other Jellyfin versions** may have a BOM, unknown extra fields, `null` fields, a `CollectionFolder` whose `Data` is `null`, or `UserData.json` stored before `BaseItems.json`. These must parse without crashing. A library with no usable `Data` is unsupported. Fixture and test owned by Task 1.
3. **Picking a Jellyfin user with no watch history** (`guest_1`, `Mine` in the sample) must make every entry Plan to Watch, with nothing dropped. Test owned by Task 2.
4. **Re-importing the same backup** must not duplicate entries. A second MERGE import inserts 0. Test owned by Task 4.
5. **Switching the Jellyfin user after unticking libraries** must keep the library ticks while the counts update. Test owned by Task 3.

---

### Task 1: Backup model and streaming reader

**Files:**
- Create: `app/src/main/kotlin/com/lx/tracklist/data/importer/jellyfin/JellyfinBackup.kt` (model)
- Create: `app/src/main/kotlin/com/lx/tracklist/data/importer/jellyfin/JellyfinBackupReader.kt`
- Create (test helper): `app/src/test/kotlin/com/lx/tracklist/data/importer/jellyfin/JellyfinFixture.kt`
- Test: `app/src/test/kotlin/com/lx/tracklist/data/importer/jellyfin/JellyfinBackupReaderTest.kt`

**Interfaces:**
- Produces (package `com.lx.tracklist.data.importer.jellyfin`):
```kotlin
object JellyfinIds { fun normalize(raw: String?): String? }          // lowercase, no dashes, blank -> null
data class JellyfinUser(val id: String, val name: String)
data class JellyfinLibrary(
    val id: String, val name: String, val collectionType: String?,
    val targetType: MediaType?,                 // null = unsupported
    val physicalFolderIds: Set<String>
)
enum class JellyfinItemKind { MOVIE, SERIES, EPISODE, AUDIO }
data class JellyfinItem(
    val id: String, val kind: JellyfinItemKind, val name: String,
    val originalTitle: String?, val overview: String?,
    val genres: List<String>, val studios: List<String>,
    val premiereDate: Long?, val endDate: Long?, val dateCreated: Long?,
    val runTimeTicks: Long?, val indexNumber: Int?, val parentIndexNumber: Int?,
    val originalLanguage: String?, val album: String?,
    val artists: List<String>, val albumArtists: List<String>,
    val topParentId: String?, val seriesId: String?,
    val seriesStatus: String?                   // Series only: Data.Status ("Ended"/"Continuing")
)
data class JellyfinUserData(
    val itemId: String, val played: Boolean, val playbackPositionTicks: Long,
    val isFavorite: Boolean, val lastPlayedDate: Long?
)
data class JellyfinBackup(
    val serverVersion: String?,
    val users: List<JellyfinUser>,                       // sorted by name, case-insensitive
    val libraries: List<JellyfinLibrary>,                // sorted by name, case-insensitive
    val items: Map<String, JellyfinItem>,                // non-virtual, non-extra only
    val userData: Map<String, Map<String, JellyfinUserData>>, // userId -> itemId -> merged record
    val providers: Map<String, Map<String, String>>      // itemId -> {"Tmdb"|"AniDB"|"Shoko Series" -> value}
) {
    fun libraryOf(item: JellyfinItem): JellyfinLibrary?
    fun watchedItemCount(userId: String): Int            // distinct items in `items` with a userData record
}
object JellyfinBackupReader {
    fun isJellyfinBackup(bytes: ByteArray): Boolean       // zip containing manifest.json AND Database/BaseItems.json
    fun read(bytes: ByteArray): JellyfinBackup            // throws IllegalArgumentException("Not a supported backup file")
}
```
- Produces (test helper): `object JellyfinFixture { fun zipBytes(): ByteArray; fun notJellyfinZip(): ByteArray }`.

**Fixture contents.** Build the JSON with Gson. Each fixture id is a dashed GUID in BaseItems/UserData and undashed in `PhysicalFolderIds`. Write the zip entries in this order: `manifest.json`, `Database/Users.json`, `Database/UserData.json`, `Database/BaseItems.json`, `Database/BaseItemProviders.json`.
- `manifest.json`: `{"ServerVersion":"12.4.0.0","Options":{"Database":true}}`.
- `Users.json`, written **with a BOM**: `alice`, `bob`, `empty`. Each has a `Password` field, plus an unknown field `"Extra":{"x":[1,2]}`.
- Libraries (`MediaBrowser.Controller.Entities.CollectionFolder`):

  | Library | `CollectionType` | Physical folders |
  |---|---|---|
  | `Films` | `movies` | P_MOV |
  | `Cartoons JP` | `tvshows` | P_ANI |
  | `Shows` | `tvshows` | P_TV1, P_TV2 |
  | `Songs` | `music` | P_MUS |
  | `Books` | `books` | P_BOOK |
  | `Broken` | none: `Data: null` | none |

  Also add an `AggregateFolder` and a `UserRootFolder`, which must both be ignored.
- Movies (`…Movies.Movie`, `TopParentId` = P_MOV):
  - `Alpha`:
    - `OriginalTitle "Alfa"`, `RunTimeTicks 72_000_000_000`;
    - `Genres "Drama|Comedy"`, `Studios "Studio A|"`;
    - `DateCreated "2026-01-02T03:04:05.1234567Z"`;
    - Tmdb `101`.
  - `Beta`, Tmdb `102`.
  - `Gamma`, no providers.
  - `Ghost`, with `IsVirtualItem: true`, which must be dropped.
  - A `…Entities.Video` with `ExtraType: 10` and an `OwnerId`, which must be dropped.
- Anime (`…TV.Series` / `…TV.Episode`, `TopParentId` = P_ANI):
  - `Kaiju Days`:
    - `Data {"Status":"Continuing"}`, providers AniDB `500` and `Shoko Series` `9`;
    - episodes S1E1, S1E2, S1E3 (`ParentIndexNumber 1`), plus one special `SP1` (`ParentIndexNumber 0`).
  - `Robo Club`:
    - `Data {"Status":"Ended"}`, AniDB `501`;
    - episodes S1E1, S1E2.
- TV:
  - `Space Trip` (P_TV1):
    - `Data {"Status":"Ended"}`, Tmdb `900`;
    - episodes S1E1, S1E2, S2E1, S2E2, S2E3.
  - `Quiet Town` (P_TV2): Tmdb `901`, episodes S1E1, S1E2.
  - `Old Show` (P_TV2): episode S1E1.
- Music (P_MUS):
  - one `…Audio.MusicAlbum` `First Light`;
  - `…Audio.Audio` `Opening`: `IndexNumber 1`, `Album "First Light"`, `Artists "Band X"`, `RunTimeTicks 2_100_000_000`;
  - `…Audio.Audio` `Closing`: `IndexNumber 2`, `Artists null`, `AlbumArtists "Band X"`.
- Books (P_BOOK): one `…Entities.Book`.
- UserData for `alice`:
  - `Alpha` played, as **3 rows** with `CustomDataKey` = its id / `"101"` / `"tt1"`:
    - all rows have `LastPlayedDate "2026-05-01T10:00:00Z"`;
    - only the second row has `IsFavorite true`;
    - the third row has `Played false`.
  - `Beta`: not played, `PlaybackPositionTicks 18_000_000_000`.
  - Kaiju Days:
    - S1E1 played `2026-02-01T00:00:00Z`;
    - S1E2 played `2026-02-03T00:00:00Z`;
    - S1E3 not played, position `6_000_000_000`;
    - `SP1` played.
  - Robo Club: S1E1 played `2026-03-01T00:00:00Z`, S1E2 played `2026-03-05T00:00:00Z`.
  - Space Trip: S1E1, S1E2 and S2E1 played.
  - `Old Show` (the **Series** item itself): `Played true`.
  - `Opening` played `2026-04-01T00:00:00Z`.
  - A row with `ItemId 00000000-0000-0000-0000-000000000001`, which must be ignored.
- UserData for `bob`: `Beta` played.

`notJellyfinZip()` is a zip containing only `notes.txt`.

- [ ] **Step 1: Write the failing tests** in `JellyfinBackupReaderTest`:
```kotlin
@Test fun `detects jellyfin zip and rejects other zips`() {
    assertTrue(JellyfinBackupReader.isJellyfinBackup(JellyfinFixture.zipBytes()))
    assertFalse(JellyfinBackupReader.isJellyfinBackup(JellyfinFixture.notJellyfinZip()))
    assertFalse(JellyfinBackupReader.isJellyfinBackup("title\nA".toByteArray()))
}
@Test fun `reads users libraries and target types`() {
    val b = JellyfinBackupReader.read(JellyfinFixture.zipBytes())
    assertEquals("12.4.0.0", b.serverVersion)
    assertEquals(listOf("alice", "bob", "empty"), b.users.map { it.name })
    assertEquals(listOf("Books", "Broken", "Cartoons JP", "Films", "Shows", "Songs"), b.libraries.map { it.name })
    val t = b.libraries.associate { it.name to it.targetType }
    assertEquals(MediaType.ANIME, t["Cartoons JP"])   // via AniDB ids, name has no "anime"
    assertEquals(MediaType.SHOW, t["Shows"]); assertEquals(MediaType.MOVIE, t["Films"]); assertEquals(MediaType.MUSIC, t["Songs"])
    assertNull(t["Books"]); assertNull(t["Broken"])
}
@Test fun `drops virtual items extras and albums and maps items to libraries across physical folders`() {
    val b = JellyfinBackupReader.read(JellyfinFixture.zipBytes())
    val names = b.items.values.map { it.name }
    assertFalse("Ghost" in names); assertFalse("First Light" in names)
    assertEquals(3, b.items.values.count { it.kind == JellyfinItemKind.MOVIE })
    assertEquals("Shows", b.libraryOf(b.items.values.first { it.name == "Old Show" })!!.name)   // P_TV2
    assertEquals("Shows", b.libraryOf(b.items.values.first { it.name == "Space Trip" })!!.name) // P_TV1
}
@Test fun `merges duplicate user data rows and ignores placeholder`() {
    val b = JellyfinBackupReader.read(JellyfinFixture.zipBytes())
    val alice = b.users.first { it.name == "alice" }.id
    val alpha = b.items.values.first { it.name == "Alpha" }.id
    val ud = b.userData.getValue(alice).getValue(alpha)
    assertTrue(ud.played); assertTrue(ud.isFavorite)
    assertEquals(Instant.parse("2026-05-01T10:00:00Z").toEpochMilli(), ud.lastPlayedDate)
    assertEquals(13, b.watchedItemCount(alice))   // Alpha, Beta, 4 Kaiju eps, 2 Robo eps, 3 Space eps, Old Show, Opening
    assertEquals(1, b.watchedItemCount(b.users.first { it.name == "bob" }.id))
    assertEquals(0, b.watchedItemCount(b.users.first { it.name == "empty" }.id))
}
@Test fun `keeps only whitelisted providers and parses fields`() {
    val b = JellyfinBackupReader.read(JellyfinFixture.zipBytes())
    val alpha = b.items.values.first { it.name == "Alpha" }
    assertEquals(mapOf("Tmdb" to "101"), b.providers[alpha.id])
    assertEquals(listOf("Drama", "Comedy"), alpha.genres); assertEquals(listOf("Studio A"), alpha.studios)
    assertEquals(Instant.parse("2026-01-02T03:04:05.1234567Z").toEpochMilli(), alpha.dateCreated)
    assertEquals("Continuing", b.items.values.first { it.name == "Kaiju Days" }.seriesStatus)
}
@Test(expected = IllegalArgumentException::class) fun `read rejects non jellyfin zip`() {
    JellyfinBackupReader.read(JellyfinFixture.notJellyfinZip())
}
```

- [ ] **Step 2: Run the tests and check they fail**
Run: `.\gradlew.bat :app:testDebugUnitTest --tests "com.lx.tracklist.data.importer.jellyfin.JellyfinBackupReaderTest" --console=plain -q`
Expected: compilation FAIL (unresolved `JellyfinBackupReader`).

- [ ] **Step 3: Write the model in `JellyfinBackup.kt` and the reader in `JellyfinBackupReader.kt`**
  - `isJellyfinBackup` iterates `ZipInputStream` entry names only.
  - `read` makes one pass:
    - each needed entry → BOM-stripped `InputStreamReader(UTF_8)` → `JsonReader`;
    - `beginArray`, then one object per row, `skipValue()` for every unread field;
    - the Type match uses the segment after the last `.`.
  - Keep raw rows, then join once all entries are read.
  - Item kinds kept: `Movie`, `Series`, `Episode`, `Audio`. Drop `IsVirtualItem == true` and any item with `ExtraType` or `OwnerId` set.
  - For `CollectionFolder` and `Series` only, parse the `Data` string with `JsonParser.parseString`. Any failure → treat as absent.
  - Pipe-separated lists: split on `|`, trim, drop blanks.
  - Providers whitelist: `Tmdb`, `AniDB`, `Shoko Series`.
  - UserData merge per (user, item):
    - `played` / `isFavorite` = any row true;
    - `lastPlayedDate` = the max;
    - position = taken from the row with the max `lastPlayedDate`.
  - Drop rows whose item isn't in `items`.
  - Target type per library:
    - `movies` → `MOVIE`;
    - `music` → `MUSIC`;
    - `tvshows` → `ANIME` if `2 * seriesWithAniDbOrShokoId > seriesCount` or the name contains "anime" (ignore case), else `SHOW`;
    - anything else, or no `Data` → null.

- [ ] **Step 4: Run the tests and check they pass.** Same command. Expected: `BUILD SUCCESSFUL`, 6 tests passed.

- [ ] **Step 5: Commit**
```bash
git add app/src/main/kotlin/com/lx/tracklist/data/importer/jellyfin app/src/test/kotlin/com/lx/tracklist/data/importer/jellyfin
git commit -m "feat(import): stream-read Jellyfin backup zips into a slim model"
```

---

### Task 2: Entry builder (status, progress, metadata) and real-sample check

**Files:**
- Create: `app/src/main/kotlin/com/lx/tracklist/data/importer/jellyfin/JellyfinEntryBuilder.kt`
- Test: `app/src/test/kotlin/com/lx/tracklist/data/importer/jellyfin/JellyfinEntryBuilderTest.kt`
- Test: `app/src/test/kotlin/com/lx/tracklist/data/importer/jellyfin/JellyfinRealBackupSampleTest.kt`

**Interfaces:**
- Consumes: Task 1 model and `JellyfinFixture`.
- Produces:
```kotlin
data class JellyfinImportPayload(val entries: List<MediaEntry>, val subCategories: List<SubCategory>)
object JellyfinEntryBuilder {
    /** Key = library id; one key per library whose targetType != null (empty list allowed). */
    fun buildEntries(backup: JellyfinBackup, userId: String, nowMillis: Long = System.currentTimeMillis()): Map<String, List<MediaEntry>>
    fun selectForImport(
        backup: JellyfinBackup, entriesByLibrary: Map<String, List<MediaEntry>>,
        selectedLibraryIds: Set<String>, keepLibrariesAsSubCategories: Boolean
    ): JellyfinImportPayload
}
```

- [ ] **Step 1: Write the failing tests** in `JellyfinEntryBuilderTest`. Use a helper `entry(title)` that looks up alice's built entries by title.
```kotlin
@Test fun `movie status favorite metadata and tmdb id`() {
    val alpha = entry("Alpha")
    assertEquals(MediaType.MOVIE, alpha.mediaType); assertEquals(MediaStatus.COMPLETED, alpha.status)
    assertTrue(alpha.isFavorite); assertEquals("Alfa", alpha.alternateTitle); assertEquals(120, alpha.durationMinutes)
    assertEquals("Drama, Comedy", alpha.tags); assertEquals("Studio A", alpha.creator)
    assertEquals(ExternalSources.TMDB, alpha.externalSource); assertEquals("101", alpha.externalId)
    assertEquals(Instant.parse("2026-05-01T10:00:00Z").toEpochMilli(), alpha.finishDate)
    assertEquals(Instant.parse("2026-01-02T03:04:05.1234567Z").toEpochMilli(), alpha.createdAt)
    val beta = entry("Beta"); assertEquals(MediaStatus.WATCHING, beta.status); assertEquals(30, beta.currentTimeMinutes)
    assertEquals(MediaStatus.PLAN_TO_WATCH, entry("Gamma").status)
}
@Test fun `anime counts regular episodes only and has no external id`() {
    val k = entry("Kaiju Days")
    assertEquals(MediaType.ANIME, k.mediaType); assertEquals(MediaStatus.WATCHING, k.status)
    assertEquals(2, k.currentEpisodes); assertEquals(3, k.totalEpisodes); assertEquals(10, k.currentTimeMinutes)
    assertTrue(k.isAiring); assertNull(k.externalId)
    assertEquals(Instant.parse("2026-02-01T00:00:00Z").toEpochMilli(), k.startDate); assertNull(k.finishDate)
    val r = entry("Robo Club"); assertEquals(MediaStatus.COMPLETED, r.status); assertEquals(2, r.currentEpisodes)
    assertEquals(Instant.parse("2026-03-05T00:00:00Z").toEpochMilli(), r.finishDate)
}
@Test fun `multi season show uses season episode tracking`() {
    val s = entry("Space Trip")
    assertEquals(MediaType.SHOW, s.mediaType); assertEquals(MediaStatus.WATCHING, s.status)
    assertEquals("[2,3]", s.seasonEpisodesJson); assertEquals(2, s.totalSeasons)
    assertEquals(2, s.currentSeasons); assertEquals(1, s.currentEpisodes); assertEquals(3, s.getTotalWatchedEpisodes())
    assertEquals("900", s.externalId)
    val q = entry("Quiet Town"); assertEquals(MediaStatus.PLAN_TO_WATCH, q.status); assertEquals(2, q.totalEpisodes); assertNull(q.seasonEpisodesJson)
    assertEquals(MediaStatus.COMPLETED, entry("Old Show").status)   // series-level Played flag
}
@Test fun `music tracks map album artist track number and seconds`() {
    val o = entry("Opening")
    assertEquals(MediaType.MUSIC, o.mediaType); assertEquals(MediaStatus.COMPLETED, o.status)
    assertEquals("Band X", o.creator); assertEquals("First Light", o.movieSeriesName)
    assertEquals(1, o.movieSeriesNumber); assertEquals(210, o.durationMinutes)
    val c = entry("Closing"); assertEquals("Band X", c.creator); assertEquals(MediaStatus.PLAN_TO_WATCH, c.status)
}
@Test fun `user without history gets everything as plan to watch`() {   // Review Focus 3
    val b = JellyfinBackupReader.read(JellyfinFixture.zipBytes())
    val built = JellyfinEntryBuilder.buildEntries(b, b.users.first { it.name == "empty" }.id)
    assertEquals(setOf("Films", "Cartoons JP", "Shows", "Songs"), built.keys.map { id -> b.libraries.first { it.id == id }.name }.toSet())
    assertEquals(10, built.values.sumOf { it.size })
    assertTrue(built.values.flatten().all { it.status == MediaStatus.PLAN_TO_WATCH && !it.isFavorite })
}
@Test fun `selectForImport filters libraries and adds sub-categories only when asked`() {
    val b = JellyfinBackupReader.read(JellyfinFixture.zipBytes())
    val built = JellyfinEntryBuilder.buildEntries(b, b.users.first { it.name == "alice" }.id)
    val films = b.libraries.first { it.name == "Films" }.id
    val plain = JellyfinEntryBuilder.selectForImport(b, built, setOf(films), keepLibrariesAsSubCategories = false)
    assertEquals(3, plain.entries.size); assertTrue(plain.entries.all { it.subCategory == null }); assertTrue(plain.subCategories.isEmpty())
    val kept = JellyfinEntryBuilder.selectForImport(b, built, setOf(films), keepLibrariesAsSubCategories = true)
    assertTrue(kept.entries.all { it.subCategory == "Films" })
    assertEquals(listOf("MOVIE" to "Films"), kept.subCategories.map { it.categoryKey to it.name })
}
```

- [ ] **Step 2: Write `JellyfinRealBackupSampleTest`.** It locates the first `jellyfin-backup-*.zip` in `../data/input` or `data/input`, and uses `Assume.assumeTrue(file != null)` so it is skipped when the file is absent. Assertions for user `lx` (from the spec's sample table):
```kotlin
assertEquals(setOf("alex", "lx", "inju", "guest_1", "guest_2", "Mine"), b.users.map { it.name }.toSet())
assertEquals(131, b.watchedItemCount(lx))
// per library: name -> Triple(completed, watching, total)
val expected = mapOf(
    "Anime 0" to Triple(0, 7, 26), "Anime 1" to Triple(2, 2, 72), "Anime 2" to Triple(0, 1, 1),
    "Anime U2" to Triple(0, 4, 11), "Shows English" to Triple(0, 2, 10), "Comedy" to Triple(0, 0, 2),
    "Movies English" to Triple(16, 3, 696), "Movies Hindi" to Triple(0, 0, 20),
    "Movies Malayalam" to Triple(0, 1, 7), "Music Lossless" to Triple(0, 0, 33)
)
// plus: Anime* libraries target ANIME; Shows English & Comedy -> SHOW; Movies* -> MOVIE; Music Lossless -> MUSIC; total 878
```

- [ ] **Step 3: Run both test classes and check they fail**
Run: `.\gradlew.bat :app:testDebugUnitTest --tests "com.lx.tracklist.data.importer.jellyfin.*" --console=plain -q`
Expected: compilation FAIL (unresolved `JellyfinEntryBuilder`).

- [ ] **Step 4: Write `JellyfinEntryBuilder`**, following the spec's "Status & progress" and "Metadata carried over" sections exactly.
  - Regular episode = `parentIndexNumber != 0`. A null `parentIndexNumber` counts as season 1.
  - Single-season vs. season tracking:
    - ANIME, and SHOW with ≤ 1 distinct regular season, use `currentEpisodes`/`totalEpisodes`.
    - SHOW with > 1 season sets `seasonEpisodesJson` as a Gson list indexed by season number (gaps = 0), and `totalSeasons` = the max season number.
  - Furthest-progress episode = the max `(season, indexNumber)` among played or started episodes:
    - `currentSeasons` = its season;
    - `currentEpisodes` = played episodes in that season;
    - if it is started rather than played, `currentTimeMinutes` comes from its position.
  - Anime never gets an external id.
  - `updatedAt = nowMillis`. `createdAt = dateCreated ?: nowMillis`. Leave `userId`/`id` at defaults.
  - Order within a library: by title, case-insensitive.
  - `selectForImport` keeps the library order of `backup.libraries`. Sub-categories are `SubCategory(categoryKey = targetType.name, name = library.name)`, one per selected library with ≥ 1 entry.

- [ ] **Step 5: Run the tests and check they pass.** Same command. Expected: all Task 1 and 2 tests pass, and the real-sample test passes on this machine (the file is present).

- [ ] **Step 6: Commit** the builder and both test files: `feat(import): map Jellyfin items and watch history to entries`.

---

### Task 3: Jellyfin preview state

**Files:**
- Create: `app/src/main/kotlin/com/lx/tracklist/ui/settings/JellyfinImportPreview.kt`
- Test: `app/src/test/kotlin/com/lx/tracklist/ui/settings/JellyfinImportPreviewTest.kt`

**Interfaces:**
- Consumes: `JellyfinBackup`, `JellyfinEntryBuilder.buildEntries/selectForImport`, `JellyfinImportPayload`.
- Produces (package `com.lx.tracklist.ui.settings`):
```kotlin
data class JellyfinLibraryRow(val library: JellyfinLibrary, val count: Int, val completed: Int, val watching: Int) {
    val isSupported: Boolean get() = library.targetType != null
}
data class JellyfinImportPreview(
    val backup: JellyfinBackup,
    val selectedUserId: String,
    val entriesByLibrary: Map<String, List<MediaEntry>>,
    val selectedLibraryIds: Set<String>,
    val keepLibrariesAsSubCategories: Boolean = false
) {
    val libraryRows: List<JellyfinLibraryRow>      // every library in backup order; unsupported rows have zeros
    val totalCount: Int                            // all built entries
    val selectedCount: Int                         // entries in selected libraries
    fun withUser(userId: String): JellyfinImportPreview   // rebuilds entries, keeps selectedLibraryIds
    fun toggleLibrary(libraryId: String): JellyfinImportPreview   // no-op for unsupported
    fun withAllLibrariesSelected(selected: Boolean): JellyfinImportPreview
    fun payload(): JellyfinImportPayload
    companion object { fun create(backup: JellyfinBackup): JellyfinImportPreview }
}
fun formatJellyfinVersion(serverVersion: String?): String?          // "12.4.0.0" -> "12.4", null -> null
fun formatJellyfinLibrarySummary(row: JellyfinLibraryRow): String  // see test
fun formatWatchedItems(count: Int): String                         // "1 watched item" / "131 watched items"
```

- [ ] **Step 1: Write the failing tests**
```kotlin
@Test fun `create defaults to user with most history and selects all supported libraries`() {
    val p = JellyfinImportPreview.create(JellyfinBackupReader.read(JellyfinFixture.zipBytes()))
    assertEquals("alice", p.backup.users.first { it.id == p.selectedUserId }.name)
    assertEquals(4, p.selectedLibraryIds.size); assertEquals(10, p.selectedCount); assertEquals(10, p.totalCount)
    assertFalse(p.libraryRows.first { it.library.name == "Books" }.isSupported)
}
@Test fun `switching user keeps library selection and updates counts`() {   // Review Focus 5
    val p0 = JellyfinImportPreview.create(JellyfinBackupReader.read(JellyfinFixture.zipBytes()))
    val songs = p0.backup.libraries.first { it.name == "Songs" }.id
    val p1 = p0.toggleLibrary(songs).withUser(p0.backup.users.first { it.name == "bob" }.id)
    assertFalse(songs in p1.selectedLibraryIds); assertEquals(8, p1.selectedCount)
    val films = p1.libraryRows.first { it.library.name == "Films" }
    assertEquals(1, films.completed); assertEquals(0, films.watching)   // bob: Beta played
}
@Test fun `toggling an unsupported library does nothing and payload honours switch`() {
    val p = JellyfinImportPreview.create(JellyfinBackupReader.read(JellyfinFixture.zipBytes()))
    val books = p.backup.libraries.first { it.name == "Books" }.id
    assertEquals(p.selectedLibraryIds, p.toggleLibrary(books).selectedLibraryIds)
    assertEquals(0, p.withAllLibrariesSelected(false).selectedCount)
    assertEquals(4, p.copy(keepLibrariesAsSubCategories = true).payload().subCategories.size)
}
@Test fun `formatting helpers`() {
    assertEquals("12.4", formatJellyfinVersion("12.4.0.0")); assertEquals("10.11.3", formatJellyfinVersion("10.11.3"))
    assertNull(formatJellyfinVersion(null))
    assertEquals("1 watched item", formatWatchedItems(1)); assertEquals("131 watched items", formatWatchedItems(131))
    val lib = JellyfinLibrary("x", "Anime 1", "tvshows", MediaType.ANIME, emptySet())
    assertEquals("72 · 2 completed · 2 watching", formatJellyfinLibrarySummary(JellyfinLibraryRow(lib, 72, 2, 2)))
    assertEquals("26 · 7 watching", formatJellyfinLibrarySummary(JellyfinLibraryRow(lib, 26, 0, 7)))
    assertEquals("33", formatJellyfinLibrarySummary(JellyfinLibraryRow(lib, 33, 0, 0)))
    assertEquals("Not supported", formatJellyfinLibrarySummary(JellyfinLibraryRow(lib.copy(targetType = null), 0, 0, 0)))
}
```
`formatJellyfinVersion` drops trailing `.0` components but always keeps at least two components.

- [ ] **Step 2: Run the tests and check they fail.** `--tests "com.lx.tracklist.ui.settings.JellyfinImportPreviewTest"`. Expected: compilation FAIL.
- [ ] **Step 3: Write `JellyfinImportPreview.kt`.**
  - `create`: the default user is the one with the max `watchedItemCount`, ties broken by `users` order. It selects every supported library.
  - `libraryRows` are computed from `entriesByLibrary`.
- [ ] **Step 4: Run the tests and check they pass.** Expected: 4 tests passed.
- [ ] **Step 5: Commit**: `feat(import): Jellyfin import preview state`.

---

### Task 4: Import routing, ViewModel actions, and file list support

**Files:**
- Modify: `app/src/main/kotlin/com/lx/tracklist/ui/settings/SettingsViewModel.kt`:
  - `ImportPreviewState` (lines 65-82);
  - companion (`parseBytesWithContentSniffing` 325-352, `sniffUnrecognizedExtension` 380-402, `preparePreviewEntriesForImport` 404-417);
  - `importLocalFile` 1200-1255, `importAllLocalFiles` 1257-1322, `confirmImport` 1356-1450, `importFromUri` 1672-1725, `parseFromStreamWithErrors` 1850-1858.
- Modify: `app/src/main/kotlin/com/lx/tracklist/data/local/StorageHelper.kt:336-357`
- Test: `app/src/test/kotlin/com/lx/tracklist/ui/settings/JellyfinImportRoutingTest.kt`

**Interfaces:**
- Consumes: `JellyfinBackupReader`, `JellyfinImportPreview` (Task 3).
- Produces:
  - `ImportPreviewState.jellyfin: JellyfinImportPreview? = null`. When it is set, `totalCount`/`selectedCount` delegate to it, and `allEntries`/`categoryGroups` are empty.
  - Companion:
    - `internal const val UNSUPPORTED_ZIP_ERROR = "Not a supported backup file"`
    - `internal const val JELLYFIN_IMPORT_ALL_SKIP_NOTE = "Jellyfin backups must be imported one at a time"`
    - `internal fun readJellyfinPreviewOrNull(bytes: ByteArray): JellyfinImportPreview?`
    - `internal fun entriesAndSubCategoriesForImport(preview: ImportPreviewState, targetUserId: Long): Pair<List<MediaEntry>, List<SubCategory>>`
  - ViewModel: `fun selectJellyfinUser(userId: String)`, `fun toggleJellyfinLibrary(libraryId: String)`, `fun setAllJellyfinLibrariesSelected(selected: Boolean)`, `fun setKeepJellyfinLibrariesAsSubCategories(enabled: Boolean)`.
  - `StorageHelper.isSupportedFormat` / `detectType` become `internal`. `.zip` is supported and is detected as `"Jellyfin Backup (.zip)"`.

- [ ] **Step 1: Write the failing tests** in `JellyfinImportRoutingTest`:
```kotlin
@Test fun `non jellyfin zip yields clear error and no entries`() {   // Review Focus 1
    val r = SettingsViewModel.parseBytesWithContentSniffing(JellyfinFixture.notJellyfinZip(), "export.zip", importAsFavorites = false)
    assertTrue(r.entries.isEmpty()); assertEquals(listOf("Not a supported backup file"), r.errors)
    val sniffed = SettingsViewModel.parseBytesWithContentSniffing(JellyfinFixture.notJellyfinZip(), "export.bin", importAsFavorites = false)
    assertTrue(sniffed.entries.isEmpty()); assertEquals(listOf("Not a supported backup file"), sniffed.errors)
}
@Test fun `jellyfin zip produces preview and others do not`() {
    assertNotNull(SettingsViewModel.readJellyfinPreviewOrNull(JellyfinFixture.zipBytes()))
    assertNull(SettingsViewModel.readJellyfinPreviewOrNull(JellyfinFixture.notJellyfinZip()))
}
@Test fun `confirm payload for jellyfin uses selection user id and switch`() {
    val jf = SettingsViewModel.readJellyfinPreviewOrNull(JellyfinFixture.zipBytes())!!
    val state = ImportPreviewState(sourceName = "b.zip", allEntries = emptyList(), categoryGroups = emptyList(), jellyfin = jf.copy(keepLibrariesAsSubCategories = true))
    val (entries, subs) = SettingsViewModel.entriesAndSubCategoriesForImport(state, targetUserId = 7L)
    assertEquals(10, entries.size); assertTrue(entries.all { it.userId == 7L && it.id == 0L }); assertEquals(4, subs.size)
    assertEquals(10, state.selectedCount)
}
@Test fun `confirm payload for regular imports is unchanged`() {
    // two entries (ANIME, MOVIE), only TYPE:ANIME selected, one preview SubCategory -> 1 entry with userId 7, same SubCategory list
}
@Test fun `storage helper lists zip as jellyfin backup`() {
    assertTrue(StorageHelper.isSupportedFormat("jellyfin-backup-1.zip"))
    assertEquals("Jellyfin Backup (.zip)", StorageHelper.detectType("jellyfin-backup-1.zip"))
}
@Test fun `re-importing the same jellyfin payload inserts nothing new`() {   // Review Focus 4
    // MediaRepository with Proxy DAOs as in Imp08BackupCategoriesAndVersionTest, but "getAllEntriesByUserSync"
    // returns saved entries, "update" replaces by id, and the external-id finders search saved entries.
    // import entriesAndSubCategoriesForImport(...) twice with ConflictStrategy.MERGE, targetUserId = 1L
    // assert first inserted == 10, second inserted == 0
}
```

- [ ] **Step 2: Run the tests and check they fail.** `--tests "com.lx.tracklist.ui.settings.JellyfinImportRoutingTest"`. Expected: compilation FAIL.

- [ ] **Step 3: Implement**
  - In `parseBytesWithContentSniffing`, bytes starting with `PK\u0003\u0004` → `JsonImportResult(errors = listOf(UNSUPPORTED_ZIP_ERROR))`. This applies to every extension and happens before the extension switch. Jellyfin zips never reach this function.
  - Replace `parseFromStreamWithErrors` with a bytes-first flow shared by `importLocalFile` and `importFromUri`:
    - read the bytes;
    - if `readJellyfinPreviewOrNull` → set `importPreview = ImportPreviewState(sourceName, emptyList(), emptyList(), selectedCategoryKeys = emptySet(), jellyfin = it)`;
    - otherwise run the existing path unchanged.
    - Do the parsing on `Dispatchers.IO`.
  - `importAllLocalFiles`: when a file's bytes are a Jellyfin backup, add the error `"${fileInfo.name}: $JELLYFIN_IMPORT_ALL_SKIP_NOTE"` and skip that file.
  - `confirmImport`:
    - uses `entriesAndSubCategoriesForImport` for both kinds;
    - for Jellyfin, `importedSubCategories` = the payload's sub-categories and `importedCustomCategories` = empty;
    - the rest (snapshot, notification, status message, parse-error note) is unchanged.
  - The new ViewModel actions update `importPreview.jellyfin` through the Task 3 methods. `selectJellyfinUser` runs `withUser` on `Dispatchers.Default`. All of them are ignored while `isImporting`.
  - `StorageHelper`: add `.zip` to `isSupportedFormat`. Add `lower.endsWith(".zip") -> "Jellyfin Backup (.zip)"` before the `else` branch in `detectType`. Change both to `internal`.

- [ ] **Step 4: Run the new tests and the existing import tests, and check they pass**
Run: `.\gradlew.bat :app:testDebugUnitTest --tests "com.lx.tracklist.ui.settings.*" --tests "com.lx.tracklist.data.importer.*" --tests "com.lx.tracklist.ImporterExporterTest" --console=plain -q`
Expected: `BUILD SUCCESSFUL`.

- [ ] **Step 5: Commit**: `feat(import): route Jellyfin backups into the import preview`.

---

### Task 5: Jellyfin section in the import dialog, README, and full verification

**Files:**
- Create: `app/src/main/kotlin/com/lx/tracklist/ui/settings/JellyfinImportSection.kt`
- Modify: `app/src/main/kotlin/com/lx/tracklist/ui/settings/SettingsScreen.kt:694-806` (summary Select-All button, Tachiyomi toggle, category list)
- Modify: `README.md:355-359` (Supported Import Formats)
- Test: `app/src/test/kotlin/com/lx/tracklist/ui/settings/JellyfinImportSectionSourceTest.kt`

**Interfaces:**
- Consumes: `JellyfinImportPreview`, `JellyfinLibraryRow`, the format helpers (Task 3), and the ViewModel actions (Task 4).
- Produces:
```kotlin
@Composable
internal fun JellyfinImportSection(
    jellyfin: JellyfinImportPreview, isEnabled: Boolean,
    onSelectUser: (String) -> Unit, onToggleLibrary: (String) -> Unit,
    onSetAllLibraries: (Boolean) -> Unit, onKeepSubCategoriesChange: (Boolean) -> Unit
)
```

- [ ] **Step 1: Write the failing source test** (same `readSource` pattern as `Siz09CardShapeTokensTest`):
```kotlin
@Test fun `settings dialog renders the jellyfin section in place of the category list`() {
    val screen = readSource("src/main/kotlin/com/lx/tracklist/ui/settings/SettingsScreen.kt")
    assertTrue(screen.contains("JellyfinImportSection("))
    assertTrue(screen.contains("preview.jellyfin"))
}
@Test fun `jellyfin section uses theme tokens and exact copy`() {
    val src = readSource("src/main/kotlin/com/lx/tracklist/ui/settings/JellyfinImportSection.kt")
    listOf("Jellyfin user", "Keep library names as sub-categories", "lxCardShape()", "formatJellyfinLibrarySummary(", "formatWatchedItems(")
        .forEach { assertTrue("missing $it", src.contains(it)) }
    assertFalse(Regex("""shape\s*=\s*RoundedCornerShape\(\d+\.dp\)""").containsMatchIn(src))
    assertFalse(Regex("""Color\(0x""").containsMatchIn(src))
}
```

- [ ] **Step 2: Run it and check it fails.** `--tests "com.lx.tracklist.ui.settings.JellyfinImportSectionSourceTest"`. Expected: FAIL (the file is missing).

- [ ] **Step 3: Write `JellyfinImportSection` and wire it in.** Follow the spec's dialog sketch:
  - A header line: `Jellyfin <formatJellyfinVersion> backup · <n> libraries`. Drop the version part when it is null.
  - A `Card` row labelled `Jellyfin user`:
    - the selected username, with a `DropdownMenu` of all users, each showing `formatWatchedItems(backup.watchedItemCount(id))`;
    - the trailing text is the selected user's watched-items line.
  - A `Libraries` label with a `Select All`/`Deselect All` `TextButton`.
  - One row per `libraryRows` entry: a `Checkbox`, the library name, `→ <targetType.displayName>`, and `formatJellyfinLibrarySummary(row)`. Unsupported rows are disabled and dimmed with `LXTextSecondary`.
  - A `Switch` row: `Keep library names as sub-categories`.
  - Match the Tachiyomi toggle card's styling (`SettingsScreen.kt:715-786`).
  - In `SettingsScreen`, when `preview.jellyfin != null`:
    - render `JellyfinImportSection` instead of the Tachiyomi toggle, the "Choose types / categories" label and the `CategoryGroupCard` list;
    - hide the summary card's Select/Deselect-All button.
  - The summary counts and the Import button already use `preview.totalCount`/`selectedCount`.

- [ ] **Step 4: Update the README.** Under **Supported Import Formats**, add after the Tachiyomi line:
  `  - **Jellyfin Server Backups** (`.zip` from Jellyfin's Backup feature). Pick one Jellyfin user and the libraries to import; watched / in-progress / unwatched become Completed / Watching / Plan to Watch.`

- [ ] **Step 5: Run the full unit suite and a compile, and check they pass**
Run: `.\gradlew.bat :app:testDebugUnitTest --console=plain -q` then `.\gradlew.bat :app:assembleDebug --console=plain -q`
Expected: both `BUILD SUCCESSFUL`, including the existing `Siz01`/`Siz09`/`Ui06` source-scan tests.

- [ ] **Step 6: Manual check, if a device or emulator is connected** (`adb devices` lists one).
  - Install the debug APK, copy the sample zip into the app's `input/` folder (or pick it with the file picker), and open Settings → Import.
  - Confirm:
    - the user dropdown defaults to `lx`;
    - the 10 libraries show the spec's counts (e.g. `Movies English → Movies 696 · 16 completed · 3 watching`);
    - unticking libraries lowers "selected to import" from 878;
    - Import completes with a status message.
  - If no device is connected, say so in the hand-off instead of claiming this check.

- [ ] **Step 7: Commit**: `feat(import): Jellyfin user and library picker in import dialog`, including the README.
