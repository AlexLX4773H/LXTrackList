# <p align="center"><img src="app/src/main/res/mipmap-xxxhdpi/ic_launcher.png" alt="LX Track List Logo" width="96" style="border-radius: 20%;" /><br>LX Track List</p>

<p align="center">
  <strong>An offline-first Android app for tracking what you watch, read, play, and listen to.</strong><br>
  Anime, manga, manhwa, movies, TV shows, books, music, video games, software, and your own custom categories, all in one library.
</p>

<p align="center">
  <img src="https://img.shields.io/badge/Version-1.1.0-blue?style=flat-square" alt="Version" />
  <img src="https://img.shields.io/badge/Platform-Android_8.0+_(API_26--36)-3DDC84?style=flat-square&logo=android&logoColor=white" alt="Platform" />
  <img src="https://img.shields.io/badge/Language-Kotlin_2.x-7F52FF?style=flat-square&logo=kotlin&logoColor=white" alt="Language" />
  <img src="https://img.shields.io/badge/UI-Jetpack_Compose_&_Material_3-4285F4?style=flat-square&logo=jetpackcompose&logoColor=white" alt="Compose" />
  <img src="https://img.shields.io/badge/Database-Room_(SQLite)-00599C?style=flat-square&logo=sqlite&logoColor=white" alt="Room" />
  <img src="https://img.shields.io/badge/Theme-OLED_Dark_&_Neon_Lime_/_Custom_Themes-A7EF60?style=flat-square" alt="Theme" />
  <img src="https://img.shields.io/badge/Privacy-100%25_Local_&_Offline_First-success?style=flat-square" alt="Privacy" />
</p>

## What's new in 1.1.0

1.1.0 adds a Software category, lets you lock an entry's cover so refreshes keep it, and puts the profile name in manual backup file names.

- **Software category.** Track apps and programs by hours used against a target (`100` hours by default), with platforms, developer, license, and links. Search, the Discover sheet (platform, genre, and tag filters), and the Software Sync job get their data from Wikidata, Wikipedia, Flathub, and the App Store, with no API keys. See [Software](#software).
- **Lock cover image.** Edit Entry has a new toggle under the Cover Image buttons, off by default. When it's on, Refresh Metadata, Fetch Missing, Re-fetch All, and the sync jobs leave the cover alone. You can still change the cover yourself, and backups keep the setting. It works for every category.
- **Backup file names include the profile.** Export to Output Folder and Export File… now save as `LX_Track_List_Backup_<profile>_<yyyyMMdd_HHmmss>.json` (ending in `_Encrypted.json` for passkey profiles), so you can tell whose backup a file is.
- **Wikimedia Commons icons load.** Wikimedia refused image requests without the app's User-Agent, so Software icons from Commons showed "Image Failed to Load". The app now sends its User-Agent to Wikimedia.
- **Upgrading:** your library moves to the new database version automatically, and every cover starts unlocked. Don't restore a backup that contains Software entries into 1.0.7 or older: those versions read Software entries as Anime.

## Overview

LX Track List is an open-source Android app that keeps all your media in one private library. You don't have to split your lists across MyAnimeList, AniList, Letterboxd, TV Time, MangaDex, Tachiyomi, Goodreads, IGDB, MusicBrainz, and Spotify. Anime, manga, manhwa, movies, TV shows, books, music, video games, software, and custom media all go into one database on your phone.

It's written in Kotlin with Jetpack Compose (Material 3) and Room (SQLite). The default look is pure OLED black with a `#A7EF60` neon-lime accent, and you can switch to a theme pack or pick your own accent color. Your data stays on your device.

## Features

### Discovering seasonal anime and other media

The discovery menu at the top right of the Search & Discover tab shows what's airing, trending, and coming soon.

#### Seasonal anime

- Browse past, current, and upcoming seasons (Winter, Spring, Summer, Fall) from a 2×2 picker that shows each season's emoji and months (*Jan – Mar*, *Apr – Jun*, and so on).
- Results come from AniList GraphQL, with Jikan API v4 (MAL) as an automatic fallback.
- Sort by Most Popular, Highest Rated, Release Date, or Title (A–Z).

#### Movies and TV (TMDB)

- Filter by release or first-air year, using quick year chips or a dropdown that runs from 1960 to two years past the current year.
- Sort by Most Popular, Highest Rated, Release Date, and Box Office for movies or Premiere Date for TV.

#### Searching inside filters

- Search text and Discovery filters work in either order. Type a query and then add filters, or pick filters and then type. The query stays in the search bar while you add or change filters.
- While filters are active (season, release year, platforms, genres/tags, adult mode), a search only returns results that fit them. This works in every category: Games, Movies, TV Shows, Anime, Manga, Manhwa, Light Novels, Books, and Music.
- Tapping `✕` on a filter chip removes that filter and reruns your query across the whole catalog. The search bar keeps its text and the results don't go blank.
- Clearing the search bar with its `✕` button brings back the full discovery list for the active filter.

#### Music discovery

Top Charts, By Genre (21 curated genres from `MusicTagRegistry`), and By Year, plus a language filter. Sort by Most Popular, Release Date, or Title (A–Z).

#### Load More

A Load More button at the bottom of discovery and search results fetches the next page and adds it to the list.

#### Game platforms

- The platform filter (`GamePlatformRegistry`) is multi-select on both IGDB and RAWG. One tap includes a platform (`✓`, combined with OR) and two taps exclude it (`✕`).
- Includes and excludes are sent as part of the server-side query to IGDB (Apicalypse) and RAWG, so combined text and platform searches return the right games.
- The header spells out the taps (`[✓] 1 tap = Include (OR)` and `[✕] 2 taps = Exclude`) and shows live counts.
- Platform groups: PC (Windows, macOS, Linux, DOS), PlayStation (PS5, PS4, PS3, PS2, PS1, Vita, PSP), Xbox (All, Series X/S, One, 360, Original), Nintendo (Switch, Wii U, Wii, GameCube, N64, 3DS, DS, GBA, SNES, NES), Mobile (Android & iOS), Linux / SteamOS, and Retro / Classics. In your Library, Windows, macOS, Linux, and DOS games are stored as PC, and Wii, Wii U, GameCube, 3DS, DS, N64, GBA, SNES, NES, and other classic consoles are stored as Retro.
- Active platform chips sit under the search bar. Tap one to remove it.

#### 18+ content

A small checkbox cycles through three states:

1. Off (the default): adult content is excluded.
2. Include 18+: standard and adult content together.
3. 18+ Only: adult titles only. For anime that means Hentai (AniList `$isAdult: true` / Jikan `Rx`); for movies and TV it means titles TMDB marks as adult.

The next tap goes back to Off.

#### Original language

- Pick one or more languages (matched with OR) for Anime, Movies, TV Shows, Manga, Manhwa, Light Novels, Books, and Music. Games has no language filter because the game APIs don't offer one.
- Uses ISO 639-1 / 639-2 codes, with native-script names and flag emojis (🇯🇵 Japanese, 🇰🇷 Korean, 🇨🇳 Chinese, 🇪🇸 Spanish, 🇫🇷 French, 🇩🇪 German, and more).
- Indian languages are included: Malayalam (`മലയാളം` • `ml`), Tamil (`தமிழ்` • `ta`), Telugu (`తెలుగు` • `te`), and Hindi (`हिन्दी` • `hi`).
- The language card sits near the top of the discovery sheet for Movies and further down for the other categories.

#### Books in any language

Book discovery covers every language on Google Books and Open Library. It uses language-native queries, Solr `*:*` wildcard base queries, matching on several codes for the same language (`(language:chi OR language:zho)`), and explicit field hydration.

#### Apply checkmark

In the Library tag filter and in the Tags & Genres and Original Language submenus of Search & Discover, the back arrow (`←`) turns into an Apply checkmark (`✓`) as soon as you select something.

#### Movie and TV previews

- TMDB previews in Search show studio and network chips, tappable `#genre` tags, and a formatted synopsis in the bottom sheet.
- TV previews fetch the season and episode counts (for example `3 Seasons • 24 Ep • 57 min/ep`), so you won't see "Episodes unknown".
- Long-press the main or alternate title in the expanded sheet to copy it. A toast confirms the copy.

Provider attribution notices are hidden while you browse discovery.

#### Parallel searches

- Anime: Jikan API v4 (MAL) and AniList GraphQL are queried at the same time. Kitsu is tried only if both come back empty.
- Manga: Jikan (MAL), MangaDex, and AniList at the same time. Manhwa: MangaDex and AniList at the same time, with Jikan (MAL) as the fallback.
- Running these in parallel makes anime, manga, and manhwa searches faster while staying inside each API's rate limits.

### The "Open ▾" menu

One Open ▾ dropdown in Search & Discover, Edit Entity (Sync from External DB), and Media Details opens the entry on other sites. Which sites it lists depends on the category:

- Video games: IGDB, RAWG, and SteamGridDB.
- Movies and TV shows: The Movie Database (TMDB), IMDb, and Rotten Tomatoes.
- Anime: MyAnimeList (MAL), AniList, and Kitsu.
- Manga and manhwa: MangaDex, MyAnimeList (MAL), AniList, and Kitsu.
- Light novels: AniList, MyAnimeList (MAL), BookWalker, and MangaDex.
- Books: Google Books, Open Library, and Goodreads.
- Music: MusicBrainz, Apple Music, Spotify, and YouTube Music.
- Software: Wikidata, Wikipedia, Flathub, App Store, and Official website.

#### Kitsu links

Kitsu's website needs the exact database slug in the URL, usually the Romaji title like `shingeki-no-kyojin`. An English title or a numeric id lands on `kitsu.app/404`. LX Track List looks up the slug through Kitsu's mappings endpoint (`/mappings?filter[externalSite]=myanimelist&include=item`) using the MAL id, or through Kitsu's search API. Slugs are cached in memory, so later taps open right away. If a title isn't on Kitsu at all, the link opens a Google site search (`site:kitsu.app/anime ...`) instead of a 404.

#### Spotify links

`ExternalLinkHelper` catches Spotify links for Music entries so they open the song itself, not Spotify's empty mobile Browse screen (`open.spotify.com/search/...`). The 22-character track id comes from the stored URL, MusicBrainz `url-rels`, Odesli / Songlink matching (`api.song.link`), or a DuckDuckGo `site:open.spotify.com/track` lookup.

With the Spotify app installed, the link opens `spotify:track:<id>` in the app. Without it, `https://open.spotify.com/track/<id>` opens in the browser. If no track id turns up, you get `spotify:search:<query>` in the app, or a Google `site:open.spotify.com/track` search when the app isn't installed.

### Unreleased media: NYA and NYP

Unreleased titles aren't labeled "Airing" or "Publishing". Anime and TV episodes and upcoming movies show NYA (Not Yet Aired), upcoming games and music show UNRELEASED, and manga, manhwa, light novels, and books show NYP (Not Yet Published).

For unreleased TV shows, games, movies, music, light novels, manga, and manhwa, library cards and detail screens show the release date and a countdown (for example `Nov 15, 2027 • In 358d`), the same banner used for anime broadcasts.

Advanced Filters → Extra Options has a release-state toggle that depends on the category. Each tap moves to the next state:

- Anime and TV shows (*Airing / Not Yet Aired*): Off → Only Airing → Only Not Yet Aired → Finished.
- Manga, manhwa, and books (*Publishing / Not Yet Published*): Off → Only Publishing → Only Not Yet Published → Finished.
- Movies, games, music, and software (*Unreleased / Released*): Off → Only Unreleased → Only Released.
- All categories (*Ongoing / Unreleased*): Off → Only Ongoing → Only Unreleased → Finished.

### Video games

#### Discovery and filters

- In Search & Discover, the platform filter covers individual PC, PlayStation, Xbox, Nintendo, Mobile, Linux/SteamOS, and Retro platforms, with include (`✓`, OR) and exclude (`✕`). Library filters match by the six umbrella platforms instead: PC, PlayStation, Xbox, Switch, Mobile, and Retro.
- Year chips for next year (`2027`), this year (`2026`), and last year (`2025`), plus `From ▾` and `To ▾` range pickers, the same as Movies discovery.
- The Select & Exclude Tags submenu (`GameTagRegistry`) includes (`✓`, OR on IGDB) or excludes (`✕`) IGDB genres such as Fighting, RPG, Strategy, and Visual Novel.
- The same three-state 18+ toggle (Off, Include 18+, 18+ Only), sized to fit the compact layout.

#### Platform icons

Detail screens show a vector icon for each platform, tinted to match the current theme:

- PC: a desktop monitor
- PlayStation (PS): the PlayStation logo
- Xbox: the Xbox logo
- Mobile: a smartphone
- Nintendo Switch: a Joy-Con
- Retro: an arcade joystick
- Custom / Other: a gamepad

#### Progress modes

- Percentage (0–100%): a slider with `-5%`, `-1%`, `+1%`, and `+5%` buttons, and a Completed tag added automatically.
- Custom units: track Levels, Cities, Chapters, Missions, Hours, or Quests, in whole numbers or decimals (`10.5` or `170.5` hours), with an optional target. If you track Hours without a target, the app uses the community average 100% completion time as the target and estimates your progress from it.

The edit screen keeps the unit controls compact, with preset chips and the progress and target fields side by side. The Original Language picker is a separate dialog with search and regional groups.

#### Average completion time

- The app gets the typical 100% completion time from IGDB's `game_time_to_beats` endpoint and RAWG's `playtime`.
- That time becomes the Hours target when you haven't set one, so you see `5 / 29.5 Hours` instead of `5 / ? Hours`.
- Missing values are filled in when you open an entry's detail screen. You can also edit the value as "Avg 100% Completion (Hours)" in Add/Edit, and detail pages show it as a badge.
- Very long playtimes and averages are shown in days, weeks, months, or years, so the stepper buttons don't get squeezed.

#### Metadata from IGDB, RAWG, and SteamGridDB

Search, link, and sync release dates, platforms, genres, IGDB/RAWG critic ratings, community completion times, and SteamGridDB cover and banner art. The Developer (creator) field is filled from IGDB/RAWG, and the developer (`Developer: ...`) and publisher (`Publisher: ...`) are added to the description. Search previews show genre `#tags` and metadata cards, and related-game previews show platform badges.

Settings → External Sync Jobs has a games sync job that updates every game in one batch, with a status indicator, a progress bar, the current game's title, and a Cancel button.

Resolve IDs also covers games: it matches unlinked or unverified entries to IGDB or RAWG when the titles match exactly.

### Music

- Discovery: browse the charts, or filter by release year range, original language, and 21 preset genres (`MusicTagRegistry`, from *Pop*, *Rock*, and *Hip-Hop / Rap* to *Anime OST*, *Video Game OST*, *J-Pop*, *K-Pop*, and *Ambient / Lo-Fi*). Sort by Most Popular, Release Date, or Title (A–Z).
- Each track stores the artist, album name and id, track number, length (`m:ss`), genres, release date, your listening dates (My Listening Dates), and how many times you've relistened. The status labels are Listening, Completed, Plan to Listen, On Hold, Dropped, and Relistened.
- Opening a music entry loads the other tracks from the same album through Apple Music / iTunes or MusicBrainz release groups and releases. They appear in the Related section in disc and track order, each with a preview, and you can add or link one with a tap.
- The Open ▾ menu links to MusicBrainz, Apple Music, Spotify, and YouTube Music from Search & Discover, Add/Edit, Details, and the Related track sheets. Spotify links open the song page, as described in [Spotify links](#spotify-links).
- The music sync job (`MusicSyncManager`) runs from Settings → External Sync Jobs, or from multi-select on Home and Library. It offers Fetch Missing and Re-fetch All, shows a progress bar with Cancel Sync, runs in `SyncForegroundService`, and caches high-resolution album art from iTunes and the Cover Art Archive.

### Software

- **Status labels & tracking unit:** Uses *Using*, *Plan to Use*, *Completed*, *On Hold*, *Dropped*, and *Revisiting* / *Revisited*. Progress tracks **hours used** (decimals allowed) against a **target total** (defaults to `100` hours), with a `+5h` quick-step button on cards, automatic completion on reaching the target, and automatic hour fill to `max(used, target)` when marked Completed.
- **Platforms & app icons:** Supports canonical platforms (`Windows`, `macOS`, `Linux`, `Android`, `iOS`, `iPadOS`, `ChromeOS`, `Web`) plus custom user entries. Cards display a `💻` platform badge and frame square app icons with `ContentScale.Fit` and 12 dp padding instead of cropping logos.
- **Keyless metadata providers & attribution:** Searches and merges metadata across **Wikidata** (CC0: entities, developers, platforms, licenses, Wikidata aliases, Wikimedia Commons SVG/PNG icons, release dates), **Wikipedia** (CC BY-SA intro extracts attributed via a `Wikipedia:` line in the description and an option in the Open menu), **Flathub** (Linux Flatpak catalog, high-res icons, categories, licenses), and **Apple App Store** (macOS/iOS/iPadOS platforms, 512 px icons, release dates, scaled 0–10 ratings when ≥ 5 user ratings exist). No API keys are required, and search displays `"Results from Wikidata, Flathub & the App Store"`.
- **Software Sync job:** Settings → External Sync Jobs → **Software Sync** (`SoftwareSyncManager`) provides **Fetch Missing** and **Re-fetch All** (and works from Home/Library batch refresh), throttling App Store requests in background sync while keeping titles, statuses, scores, comments, and hours intact.
- **Discover sheet:** the Discover menu on the Search tab works for Software the same way it does for Games. It has Most Popular and By Year, a sort order (Most Popular, Release Date, Title), Genres & Tags, and include/exclude chips for the eight platforms.

### In-app updates

Settings can check GitHub Releases for a new version. You see the release title, notes, and publish date before you update. The APK downloads in the background with a progress bar, a byte counter, and a notification, and when it finishes Android's package installer opens through `FileProvider`.

### Themes and accent colors

- Four anime and fantasy theme packs (*Beyond*, *Gate*, *Sky*, *Slime*), each with its own header art, sprites, and UI touches.
- Pick any accent color by hex code or from a preset palette. Tabs, progress bars, and buttons update as you choose.
- The base is true `#000000` black, which gives the most contrast and saves battery on AMOLED/OLED screens.

### Profile passkeys

Any profile can have an optional passkey. It keeps that profile's library, watch and reading history, and adult content filters away from anyone else using the phone. While switching away from a locked profile, the screen stays blank until the next profile finishes loading. The 4-digit passkey is stored on the device without hashing, so treat it as a casual privacy lock, not real security.

### Related media and albums

Entry details list related titles: sequels, prequels, the parent story, side stories, spin-offs, and adaptations for anime, manga, movies, TV, books, and games. Music entries list the other tracks on the same album in disc and track order, with previews, external links, and one-tap add or link. You can add any related title with one tap, or jump to it if it's already in your library.

### What you can track

Each media type has its own progress fields:

- Anime: total and watched episodes, seasons, your position inside an episode (`m:ss` / `h:mm:ss`, editable directly from the detail page's **Set Progress** dialog or in Add/Edit), airing status (NYA for upcoming titles), broadcast schedule, countdowns, and type (TV, Movie, OVA, ONA, Special).
- Manga and manhwa: chapters, volumes, or pages. Progress uses whichever of these you fill in, and future releases show NYP.
- Light novels: looked up through AniList's `NOVEL` format in GraphQL, then mapped to the MyAnimeList manga id (`idMal`) so they don't get matched to a doujinshi or an unrelated manga adaptation.
- Movies and live-action TV: single movies or whole franchises, runtime in minutes, TV seasons, current episode, and your watch position to the second (`m:ss` / `h:mm:ss`), editable from both the detail page and Add/Edit.
- Books: pages read, total chapters, volumes, ISBN, and authors, from Google Books and Open Library.
- Music: artist, album and track number, exact length (`m:ss`), listening dates, relisten count, genres, and the album's other tracks from Apple Music / iTunes, MusicBrainz, and the Cover Art Archive.
- Video games: completion percentage (0–100%) or custom milestones (Levels, Cities, Chapters, Missions, Hours, Quests) with decimals allowed (`10.5` hours). Also platforms with their own icons (PC, PS, Xbox, Switch, Mobile, Retro), play dates, replay counts, and position in a franchise.
- Software: hours used against a target total (default `100` hours, decimals allowed), revisit count, desktop/mobile/web platforms, developer credits, license, latest version, and links to Wikidata, Wikipedia, Flathub, the App Store, or the official website.
- Custom categories and subcategories: make your own (*Donghua*, *Web Novels*, *Podcasts*, *Documentaries*, ...) with a tracking unit (Episodes, Chapters, Volumes, Pages) and a badge color.

### External databases and sync

Metadata providers fill in covers, runtimes, episode counts, scores, and synopses.

To keep a cover you chose, turn on **Lock cover image** in Edit Entry, under the Cover Image buttons. Refresh Metadata, Fetch Missing, Re-fetch All, every sync job, a MyAnimeList pull, Merge imports, and duplicate merges then leave that cover alone. They can still fill a locked entry that has no cover. You can still change a locked cover yourself: type a URL or use Search Web, or for games, SteamGridDB (in Edit Entry or by tapping the cover on the detail screen). Applying a search result in Sync from External DB keeps a locked cover. An Overwrite import replaces the entry, cover and lock included, with the backup's copy. The lock is saved in backups.

- IGDB and RAWG (games): search, platforms, release dates, IGDB/RAWG critic scores, average 100% completion times (`game_time_to_beats`), and high-resolution cover and grid art from SteamGridDB.
- Apple Music / iTunes, MusicBrainz, and the Cover Art Archive (music): no API key needed. Track and album search, cover art, release dates, track numbers, genres, and album track lists (`ITunesApiClient`, `MusicBrainzApiClient`, `MusicMetadataManager`).
- Wikidata, Wikipedia, Flathub, and Apple App Store (software): keyless merged search and sync (`WikidataApiClient`, `FlathubApiClient`, `AppStoreSoftwareApiClient`, `SoftwareMetadataManager`).
- The games, music, and software sync jobs in Settings → External Sync Jobs show a status badge (`SYNCING`, `CONNECTED`, `ONLINE`, `READY`), a progress bar, the current title, pending and failed counts, and a Cancel button. Each offers Fetch Missing and Re-fetch All.
- MyAnimeList through Jikan and AniList GraphQL: search and metadata for anime and manga, no key needed.
- When an entry already has a MAL id, background and batch syncs fetch it by that id (`fetchAnimeDetailsById`, `fetchMangaDetailsById`) through Jikan API v4 and official MyAnimeList OAuth, so those titles don't fail to sync.
- When AniList's record for an anime is out of date (no episode count, airing with no schedule, or finished with no end date), Refresh Metadata and the sync jobs check MyAnimeList by the entry's MAL id (`MalAnimeFacts`): the official MAL API with the build's `MAL_CLIENT_ID` first, then the title's MyAnimeList page. MAL's episode count, airing status, dates, and broadcast time replace AniList's; the score, poster, and title stay AniList's.
- MyAnimeList shows visitors who aren't logged in one of its site icons in place of an 18+ title's poster: the blue "MyAnimeList" tile or the wide "MyAnimeList" banner (`twitter-card.png`). Jikan and the MAL page pass that image on. The app never saves one as a poster (`PlaceholderCovers` treats every image in MAL's `/img/sp/icon/` folder as a stand-in). An entry that already has one shows the app's placeholder on cards and the detail screen, is listed by the Placeholder cover filter, and is replaced by Fetch Missing even if the entry was synced moments ago. When no source has a real poster, Refresh Metadata and the sync jobs take the title's picture from the official MAL API (`MalPoster`, with the build's `MAL_CLIENT_ID`).
- `PlaceholderCovers` also knows the other sources' stand-ins: MyAnimeList's "N/A" images (`na.gif`, `na_series`), AniList's `default.jpg`, Kitsu's `missing.png`, MangaDex's `cover-placeholder.jpg`, IGDB's `nocover` images, Google Books' `no_cover_thumb.gif`, Open Library's `avatar_book` icons and `-1` cover ids, Goodreads' `/nophoto/` images, and common no-image file names (`no-image.png`, `nocover.jpg`, `placeholder.png`) from Mihon/Tachiyomi and CSV imports. TMDB, RAWG, Steam, SteamGridDB, iTunes, and the Cover Art Archive have no stand-in image: a missing cover there is empty or fails to load.
- Every sync job run (Anime & Manga, Movies & TV, Books, Games, Music, Software) writes a text log to `/LXTrackList/data/sync job logs/`, such as `Anime_Manga_Sync_20261208_125102.txt`. It records the mode, profile, and start time, then one line per entry (updated and what changed, no change, or failed and why), then how the run ended. Each job keeps its newest 20 logs.
- When AniList or Jikan answers HTTP 429 (too many requests), the app leaves that service alone for as long as it asks, up to about a minute, instead of sending more requests that would extend the block. The Anime & Manga sync job waits that time out, retries the entry instead of failing it, and notes the wait in its log.
- Two-way MyAnimeList sync: log in with OAuth2 (it's opt-in) and your progress, scores, and watch/read statuses sync with your MAL account in both directions.
- `SyncForegroundService` runs the heavy batch jobs (MAL, TMDB, MangaDex, Books, Games, Music, Software, and ID resolution) as an Android foreground service, with progress notifications and battery optimization settings.
- TMDB (movies and TV): search, seasonal discovery, high-resolution posters, release dates, runtimes, and season and episode breakdowns.
  - Production companies (Studio) and broadcast networks (Network, shown in the *Creator / Network* field on TV shows) are added to the description and shown as chips in search previews. Every update job keeps them current.
  - If your ISP blocks TMDB, the app uses DNS-over-HTTPS (Cloudflare and Google DNS) and switches between `api.themoviedb.org` and `api.tmdb.org`, so it stays reachable on restricted networks.
- MangaDex: manga, manhwa, and manhua, linked by UUID, with alternate title matching.
- Light novels: `AniListNovelApiClient` queries AniList only for `format: NOVEL` and gets the official MyAnimeList manga id (`idMal`), so "Open in MAL" goes to the light novel's own page.
- Fallback order: sync jobs first look up an entry by its stored id (MAL, AniList, MangaDex, or Kitsu). Without an id, manga title searches go Jikan (MAL) → MangaDex → AniList → Kitsu. Manhwa searches go MangaDex → AniList → Kitsu before trying MAL, so they find webtoons and manhwa that MyAnimeList doesn't list.

### Resolve IDs and audit reports

Resolve IDs links unlinked entries, custom records, and Tachiyomi/Mihon imports to official databases. It finds entries with no official id in Manga, Manhwa, Books, Movies, TV Shows, and Video Games (IGDB and RAWG).

- Matching ignores punctuation, accents, and spaces, so `"Never Die Extra"` matches `"Neverdie Extra"`.
- Bracketed quality and source tags are stripped first (`[Official]`, `[4K]`, `[HDR]`, `(2010)`, `(Webtoon)`).
- It also compares against original titles (Japanese kanji/romaji, Korean Hangul) and alternate titles.
- For games it queries IGDB and RAWG, pulls completion times, platforms, genres, ratings, and release dates, and fetches high-resolution cover art, falling back to the Steam CDN library poster.
- Your own title is kept. Official names and synonyms go into `alternateTitle`.
- Each run writes `.txt` and `.json` reports to `/LXTrackList/data/sync job logs/` listing resolved, skipped, and unmatched entries. The newest 20 reports are kept.
- Start it from Library multi-select (`[ 🔍 Resolve IDs ]`) or from Settings.

### Re-importing backups without duplicates

You can restore an old backup after titles or ids have changed without ending up with duplicates. The importer looks for an existing entry in this order:

1. The external source and id.
2. A Tachiyomi extension id saved in the notes (`[Tachiyomi ID: ...]`).
3. Alternate titles and synonyms (for example `"Wife is School Goddess"` and `"Picking up a School Beauty to Be My Wife"`).
4. The title with spaces and punctuation ignored.

When it merges, it keeps the higher reading or watching progress, the linked external ids, both sets of alternate names, and your notes.

With Merge, an entry you marked Completed goes back to the imported status (for example Reading) if the backup says it isn't finished and its progress is still short of the total.

Settings → Conflict Resolution has a Scan & Merge Duplicates tool that finds duplicate entries in your library and merges them.

### Profiles

Tap the avatar in the top bar to switch profiles. Each profile keeps its own library, progress, scores, tracker logins, theme, automatic backup settings, and statistics.

Settings → Content & Organization → Profile Order sets the order profiles appear in when you switch: drag a profile by its handle or use its arrows. New profiles go to the end, and Reset to Creation Order puts them back in the order you made them.

### Managing your library

- Every theme (Gate, Beyond, Slime, and Sky included) puts a `+` quick-progress button on cards in every category. The `−` button is only on the detail screen, so a stray tap on a card can't lower your progress.
- Select several entries to change them all at once:
  - Set the status: *Watching/Reading/Playing/Listening*, *Completed*, *On Hold*, *Dropped*, or *Plan to Watch/Read/Play/Listen*.
  - Set the category or subcategory.
  - Run Fetch Missing, Re-fetch All, or Resolve IDs in the background, with notifications.
  - Delete them, after a confirmation.
- The Library and Home search boxes match titles, alternate titles, tags, album and movie series names, and every credited name (Director, Developer, Author, Artist, Studio, Publisher, Network). Home also matches subcategory names.
- There are 10 sort options: Recently Updated, Title (A–Z / Z–A), Highest / Lowest Score, Highest / Lowest Progress, Most Rewatched / Reread / Replayed / Relistened, Most Time Watched / Read / Played / Listened, and Most Time to Watch / Read / Play / Listen. Recently Updated moves an entry only when its data changes; a refresh that returns the same data leaves it where it was. The labels follow the selected category; with no category selected they read *Most Repeated*, *Most Time Spent*, and *Most Time Remaining*.
- Advanced Filters combine Status, Score / Rating, Tags, Game Platforms (include/exclude, for games), and Original Language (native scripts and flags) with the Extra Options toggles: release state (Airing / Publishing / Unreleased), Favorites, Repeating (Rewatching / Rereading / Replaying / Relistening), External Tracking, Valid External ID, 18+ Content (Any / Only / Exclude), and Cover Image (Has Cover / Broken URL / Placeholder / No Cover; Broken URL lists covers that fail to load, and Placeholder lists covers that are a source's stand-in image). The category chips above the list pick the media type or custom category.

### Sync from External DB

When you edit an entry, the Sync from External DB dialog offers sources that fit its media type:

- Video games: `IGDB` and `RAWG`, with SteamGridDB artwork.
- Manga: `MAL`, `MangaDex`, and `AniList`. Manhwa: `MangaDex`, `AniList`, and `MAL`.
- Movies and TV shows: `TMDB`. IMDb and Rotten Tomatoes are only available as Open ▾ links.
- Anime: `MAL`, `AniList`, and `TMDB`.
- Books and light novels: `Google Books`, `Open Library`, `AniList`, and `MAL`.
- Music: a single combined `Apple Music / MusicBrainz` source.
- Software: `Wikidata`, `Flathub`, and `App Store` (merged multi-provider search).

You can type a title, an id, or paste the source's link. The source pills scroll sideways and stay on one line. The Open ▾ button links to IGDB, RAWG, SteamGridDB, TMDB, IMDb, Rotten Tomatoes, MAL, AniList, Kitsu, MusicBrainz, Apple Music, Spotify, and YouTube Music. Result cards expand to show the cover, full synopsis, broadcast schedule, release year, ratings, and genre tags.

### Statistics

- Status breakdown: a stacked bar and a grid for each status (*Watching/Reading/Playing/Listening*, *Plan to Watch/Read/Play/Listen*, *Completed*, *On Hold*, *Dropped*). The colors are based on MyAnimeList's status colors (green, grey, blue, gold, red) and stay the same in every theme.
- Time spent: total minutes are divided into 24-hour days (`Days Spent = Total Minutes / 1440.0`), alongside an estimate of how many days your backlog still needs (To Complete). Very large values switch to days, weeks, months, or years (`DurationFormatter`) so they don't get cut off. The Full Breakdown sheet (*Time Spent*, *To Complete*) and the Total Media Consumed card (*Hours Played*, *Listening Time*) show the exact length instead, such as `1y 2mo 3w 12h 37m 56s` (1y = 365 days, 1mo = 30 days), wrapping onto more lines when it's long. The rest of the Stats page keeps the short decimal form (`1.2 wks`).
- Scores: a 10-bar histogram (scores 1–10) that marks the peak and shows percentages on tap. The mean score leaves out unrated entries (`score == 0`), so they don't pull it down.
- Each category has its own metrics: episodes, chapters, volumes, pages, listening time, or hours played.

#### How time and rewatches are counted

| Category | Primary Progress Units | Standard Consumption Rate | Time Spent Formula (`Days = Minutes / 1440`) | Remaining Time Formula ("To Complete") | Rewatch / Reread Multiplier |
| :--- | :--- | :--- | :--- | :--- | :--- |
| **Anime** | Episodes | Episode length (defaults to `24 min` if unlisted) | `(Watched Ep + (Rewatch × Total Ep)) × Ep Length` | `(Total Ep - Watched Ep) × Ep Length / 1440` (uncompleted titles) | Full rewatch cycles multiply total series episodes and add to total time |
| **TV Shows** | Episodes & Seasons | Episode length (defaults to `45 min` if unlisted) | `(Watched Ep + (Rewatch × Total Ep)) × Ep Length` | `(Total Ep - Watched Ep) × Ep Length / 1440` (uncompleted titles) | Rewatches multiply full series episode count and append to watch time |
| **Movies** | Minutes / Runtime | Exact movie runtime (defaults to `100 min` if unlisted) | `((1 if Completed else 0) + Rewatch) × Duration` | `(Duration - Watched Minutes) / 1440` (uncompleted titles) | Each rewatch adds the full film duration in minutes |
| **Manga** | Pages, Chapters & Volumes | `5 min` per chapter (or `60 min` per volume, `0.25 min` per page) | `(Chapters + (Reread × Total Ch)) × 5 min` *(or Volumes × 60m, Pages × 0.25m)* | `(Total Ch - Read Ch) × 5 min / 1440` *(or Remaining Vol × 60m, Pages × 0.25m)* | Reread cycles multiply total chapter/volume/page count and accumulate reading time |
| **Manhwa** | Pages, Chapters & Volumes | `5 min` per chapter (or `60 min` per volume, `0.25 min` per page) | `(Chapters + (Reread × Total Ch)) × 5 min` *(or Volumes × 60m, Pages × 0.25m)* | `(Total Ch - Read Ch) × 5 min / 1440` *(or Remaining Vol × 60m, Pages × 0.25m)* | Reread cycles multiply total chapter/volume/page count and accumulate reading time |
| **Light Novels** *(counted under Books)* | Pages, Chapters, Volumes | `1.5 min` per page (fallback: `10 min`/ch, `180 min`/vol) | `(Pages + (Reread × Total Pages)) × 1.5 min` | `(Total Pages - Read Pages) × 1.5 min / 1440` | Rereads multiply total pages (or chapters/volumes) into cumulative read time |
| **Books** | Pages, Chapters, Volumes | `1.5 min` per page (fallback: `10 min`/ch, `180 min`/vol) | `(Pages + (Reread × Total Pages)) × 1.5 min` | `(Total Pages - Read Pages) × 1.5 min / 1440` | Rereads multiply total pages (or chapters/volumes) into cumulative read time |
| **Music** | Tracks & Duration (`m:ss`) | Track length in seconds (`durationMinutes / 60` min) | `((1 if Completed else 0) + Relistens) × Track Sec / 60` | `Track Sec / 60 / 1440` *(0 if Completed)* | Relisten counter multiplies track duration and accumulates total listening time |
| **Video Games** | Custom Units & % | Average 100% completion time (IGDB/RAWG or manual hours) | `((Progress % / 100) + Replay) × Completion Time` *(or Hours × 60m)* | `((100 - Progress %) / 100) × Completion Time / 1440` (uncompleted titles) | Replay counter tracks total completed playthroughs ("Replayed") |
| **Software** | Hours Used & Target Total (`100`h default) | Direct hours (`customUnitCurrent`) | `(Hours Used + (Revisit × Target Total)) × 60` min | `(Target Total - Hours Used).coerceAtLeast(0) × 60 / 1440` *(0 if Completed/Dropped)* | Each finished revisit adds one full target total (`Revisited`) |
| **Custom Categories**| Custom Units | Inherits Watch or Read rate depending on category type | Computed using respective Video or Reading formulas | Remaining units converted based on category type | Rewatch/reread multiplier mirrors primary media archetype |

A few rules behind the numbers:

- Every time figure is added up in minutes and divided by `1440.0` (24 hours × 60 minutes), so "days" means full 24-hour days of non-stop watching, reading, playing, or listening.
- To Complete only counts unfinished entries (`Watching`, `Plan to Watch`, `On Hold`). Entries marked `Completed` or `Dropped` add nothing to it.
- A rewatch or reread never overwrites your original progress. Each completed cycle (`rewatchCount`) adds the full episode, chapter, page, or runtime count to your time spent again, so lifetime totals keep growing.
- Mean score = sum of scores ÷ number of scored entries. Entries with no score or a score of 0 aren't counted, so an unrated backlog doesn't lower your average.
- Light novels are counted under Books in the statistics breakdowns and category totals.

### Import and export

You can export or import your whole collection whenever you want. The app's files live in `/storage/emulated/0/LXTrackList/`:

- `input/`: put backup files here and the app finds them for a one-tap import.
- `output/`: JSON exports from Export to Output Folder, named after the profile, e.g. `LX_Track_List_Backup_Main Profile_20261218_101500.json`. Export File… suggests the same name.
- `autobackup/`: automatic backups, one file per backed-up profile, named after the profile, e.g. `LX_AutoBackup_Main Profile_20261201_001829_P1.json`. By default the newest 7 per profile are kept, and each profile can change its folder and count. Older versions saved them to `output/autobackup/`; those files are moved here automatically.
- `data/sync job logs/`: one log per sync job run (e.g. `Anime_Manga_Sync_20261208_125102.txt`) and the ID resolution audit reports (`ID_Resolution_Report_*.txt/json`). Each job keeps its newest 20.
- `backup/`: a copy of a profile's library taken right before each import, e.g. `LX_PreImport_Main Profile_20261201_001829_081.json`. The 5 most recent are kept. These are separate from the automatic backups.

#### Automatic backups

Turn on Settings > Backup & Restore > Automatic Backups and pick Daily, Every 2 days, or Weekly. The setting belongs to the profile you're using: only profiles that turned it on are backed up, and each one has its own frequency, count, and folder. Whenever you open the app, or while it stays open, it makes the current period's backup for each of those profiles if it doesn't exist yet (Daily means one per calendar day), no matter which profile is open. A notification shows the progress, then the folder and file name of each backup. The settings page shows when the profile's last automatic backup was made and its file name.

#### Encrypted backups for passkey profiles

Backups of a profile with a passkey are encrypted with that passkey. That covers automatic backups, Export to Output Folder, Export File…, and the copy taken before each import. All of them end in `_Encrypted.json`. To import one, pick it on its own (Import All skips it) and enter the passkey the profile had when the backup was made.

- The passkey is a 4-digit PIN. The encryption stops someone who just opens the file, but not someone who copies it and tries all 10,000 PINs. Keep backup files somewhere private.
- If you change a profile's passkey, older backups still need the old one.

#### Import formats

- MyAnimeList XML, as plain `.xml` or compressed `.xml.gz`, for anime and manga.
- Tachiyomi / Mihon backups (`.tachibk` / `.proto.gz`). The status comes from the chapters you've read: none → Plan to Read, some → Reading, all → Completed. A series that's still ongoing stays in Reading even when you're caught up. Tracker statuses and category names don't set the status.
- Jellyfin server backups (the `.zip` from Jellyfin's Backup feature). Pick one Jellyfin user and the libraries to import. Watched, in progress, and unwatched become Completed, Watching, and Plan to Watch. A series is Completed only when every episode is watched and the show has ended; if you're caught up on a show that's still airing, it's Watching.
- Generic CSV with the standard columns (see the [sample below](#1-sample-input-csv-csv-for-load--import)). For `Software` rows (`type` = `Software`, `App`, `Apps`, or `Program`), hours used read from `hoursused`/`usedhours` or `progress`, and target hours from `totalhours`/`targethours` (defaulting to `100` and normalized so total ≥ used); the `hours` column keeps its Games meaning and is ignored for Software.
- JSON, the app's own full backup format. **Compatibility note:** Older app versions (≤ 1.0.7) map unknown `SOFTWARE` types to `ANIME` via `Converters.toMediaType`'s fallback, so backups containing Software entries should not be restored into older builds. Backups from before 1.1.0 have no cover lock setting, so their entries import with the cover unlocked.

#### Export

Backups are JSON you can read in any text editor. Settings > Backup & Restore > Export lets you choose where the file goes and filter by category, subcategory, or uncategorized items. Backups of passkey-protected profiles are encrypted with the profile's passkey (AES-256-GCM, with the key derived through PBKDF2) and need that passkey to import.

## Design

The interface is built for OLED screens:

- The background is true black (`#000000`), for contrast and battery life.
- The neon `#A7EF60` accent marks active tabs, progress bars, and action buttons. You can change it to any color.
- Cards are as tall as the cover, with compact text: the title lines up with the top of the cover, the progress bar with its bottom (with the +1 button beside it), and status badges sit in a tight row. The bar measures your progress against the total, or against the chapters or episodes released so far when the total isn't known. If neither is known and you've made some progress, the bar shows half full.
- The app draws edge to edge on Android, with dynamic navigation bars.

## Architecture and tech stack

The app uses MVVM with a repository layer:

```
app/src/main/kotlin/com/lx/tracklist/
├── data/
│   ├── exporter/          # JSON data exporter
│   ├── importer/          # MAL XML, Tachiyomi, Jellyfin backup, CSV, and JSON parsers
│   ├── local/             # Room Database, DAOs, TypeConverters, Cover Cache, StorageHelper, SyncJobLogs, PlaceholderCovers
│   ├── model/             # MediaEntry, UserProfile, CustomCategory, Enums
│   ├── remote/            # Jikan, TMDB, MangaDex, AniList, Kitsu, Books, IGDB, RAWG, Music, MAL OAuth clients
│   │   ├── mal/           # MyAnimeList OAuth2 token store & 2-way sync manager
│   │   ├── AniListNovelApiClient.kt # AniList Light Novel GraphQL & MAL ID mapping
│   │   ├── AppUpdateChecker.kt     # GitHub Releases API client
│   │   ├── AppUpdateDownloader.kt  # In-app APK downloader & installer
│   │   ├── BookMetadataManager.kt  # Unified Google Books & Open Library manager
│   │   ├── BookSyncManager.kt      # Books & Novels metadata batch sync manager
│   │   ├── GameMetadataManager.kt  # Unified IGDB, RAWG & SteamGridDB manager
│   │   ├── GameSyncManager.kt      # Video Game metadata & completion time sync manager
│   │   ├── GoogleBooksApiClient.kt # Google Books API client with multi-code language routing
│   │   ├── IgdbApiClient.kt        # IGDB Twitch OAuth API client (genres, platforms, time to beat)
│   │   ├── ITunesApiClient.kt      # Apple Music / iTunes track, chart & album search client
│   │   ├── JikanApiClient.kt       # Jikan v4 & AniList GraphQL seasonal client
│   │   ├── KitsuApiClient.kt       # Kitsu JSON:API client & slug resolver
│   │   ├── MalAnimeFacts.kt        # Checks out-of-date AniList anime against the MAL API or MAL page
│   │   ├── MalPoster.kt            # Fetches an anime or manga poster from the MAL API when no source has one
│   │   ├── MangaDexApiClient.kt
│   │   ├── MusicBrainzApiClient.kt # MusicBrainz recording, album release & URL relationship client
│   │   ├── MusicMetadataManager.kt # Unified Apple Music / iTunes & MusicBrainz music manager
│   │   ├── MusicModels.kt          # Music search result & track/album data models
│   │   ├── MusicSyncManager.kt     # Music metadata, cover & album track batch sync manager
│   │   ├── OpenLibraryApiClient.kt # Open Library Covers & Works API client
│   │   ├── RawgApiClient.kt        # RAWG Video Games Database API client
│   │   ├── SteamGridDbApiClient.kt # SteamGridDB vertical box art client
│   │   ├── SyncForegroundService.kt # Foreground service for uninterrupted batch sync
│   │   ├── TmdbApiClient.kt        # TMDB API with DoH & ISP Block Bypass
│   │   ├── TmdbDnsHelper.kt        # DNS-over-HTTPS resolver for restricted networks
│   │   ├── TmdbSyncManager.kt      # Movie & TV metadata batch sync manager
│   │   └── TachiyomiResolverManager.kt # Universal ID Resolution Engine (Anime, Manga, Manhwa, Books, Movies, TV Shows, Games; not Music)
│   └── repository/        # MediaRepository (Single source of truth & deduplication)
├── ui/
│   ├── components/        # Reusable Compose widgets (MediaCard, Drawers, Sheets, FilterChips)
│   ├── detail/            # Entry detail view, metadata refresh, and related media manager
│   ├── edit/              # Add and edit media screen with ExternalDbSyncDialog & Language Picker
│   │   └── OriginalLanguagePickerDialog.kt # ISO 639 searchable dialog with regional groupings
│   ├── home/              # Main dashboard with status tabs
│   ├── library/           # Searchable library with multi-sort, NYA/NYP, Platform & Language filters
│   ├── navigation/        # Compose Navigation graph and destinations
│   ├── search/            # Unified local & multi-database search & Discovery sheet
│   │   ├── AnimeTagRegistry.kt         # Anime/Manga preset genre & theme tags
│   │   ├── BookTagRegistry.kt          # Book subject & genre taxonomy
│   │   ├── DiscoveryModels.kt          # Discovery filters, seasons, sort enums & 3-state adult modes
│   │   ├── GameDiscoveryContent.kt     # Game discovery filters, platforms & year ranges
│   │   ├── GamePlatformRegistry.kt     # Comprehensive gaming platforms taxonomy & IGDB/RAWG mapping
│   │   ├── GamePlatformsSubMenu.kt     # Multi-select platform include (OR) / exclude submenu
│   │   ├── GameTagRegistry.kt          # IGDB genre filter taxonomy
│   │   ├── MusicDiscoveryContent.kt    # Music Top Charts, By Genre & By Year discovery UI
│   │   ├── MusicTagRegistry.kt         # Curated music genre presets
│   │   ├── OriginalLanguageRegistry.kt # ISO 639 language registry, multi-select matching & category filtering
│   │   ├── SearchDiscoveryLanguageSubMenu.kt # Discovery language picker with native script & flag badges
│   │   ├── SearchDiscoverySheet.kt     # Modal discovery sheet (Anime, Movie/TV, Games, Music, Books)
│   │   ├── SearchScreen.kt             # Search & Discover UI with scoped filters, rich previews & Load More
│   │   ├── SearchViewModel.kt          # Paging, scoped seasonal search, and discovery state
│   │   └── TmdbTagRegistry.kt          # TMDB Movie & TV genre taxonomy
│   ├── settings/          # Data import/export, External Sync Jobs, conflict resolution & updater
│   ├── stats/             # Visualization charts, proportional status distribution & score histograms
│   └── theme/             # Material 3 colors, typography, theme presets & custom accent picker
└── util/                  # DurationFormatter, ExternalLinkHelper (Kitsu & Spotify resolution), NotificationHelper
```

### Libraries

- Language: [Kotlin](https://kotlinlang.org/) 2.x
- UI: [Jetpack Compose](https://developer.android.com/jetpack/compose) with [Material 3](https://m3.material.io/)
- Database: [Room](https://developer.android.com/training/data-storage/room) 2.8+ on SQLite
- Images: [Coil Compose](https://coil-kt.github.io/coil/compose/) with a persistent disk cache
- Networking: [OkHttp3](https://square.github.io/okhttp/) with DNS-over-HTTPS, and [Gson](https://github.com/google/gson)
- CI: a GitHub Actions workflow builds a signed release APK and publishes it as a GitHub release whenever the version in `app/build.gradle.kts` changes on `main`.

## Getting started

### Prerequisites

- Android Studio Ladybug / Meerkat or newer
- Android SDK 36 (minimum SDK 26, Android 8.0 Oreo)
- JDK 17

### Building from source

1. Clone the repository:
   ```bash
   git clone https://github.com/AlexLX4773H/LXTrackList.git
   cd LXTrackList
   ```

2. Set up API keys (optional). Copy the example `.env` file:
   ```bash
   cp .env.example .env
   ```
   Add your own credentials to `.env` if you want TMDB, MAL OAuth, Google Books, or the game APIs (`.env.example` lists every key):
   ```properties
   TMDB_API_KEY=your_tmdb_api_key_here
   TMDB_READ_ACCESS_TOKEN=your_tmdb_read_access_token_here
   MAL_CLIENT_ID=your_mal_client_id_here
   GOOGLE_BOOKS_API_KEY=your_google_books_api_key_here
   IGDB_CLIENT_ID=your_igdb_client_id_here
   IGDB_CLIENT_SECRET=your_igdb_client_secret_here
   RAWG_API_KEY=your_rawg_api_key_here
   STEAMGRIDDB_API_KEY=your_steamgriddb_api_key_here
   ```
   Every key is optional. Blank values are ignored, and if `.env` doesn't set a key, an environment variable with the same name is used instead (handy for CI). `TMDB_API_KEY` (the v3 key) is only used when `TMDB_READ_ACCESS_TOKEN` is blank, and you only need `JIKAN_BASE_URL` for a self-hosted Jikan instance. `MAL_CLIENT_ID` is used for MAL OAuth, for reading episode counts and dates from the MAL API when AniList is out of date, and for fetching a title's poster from the MAL API when no other source has one; without it the app reads MyAnimeList pages instead, which show 18+ titles without their poster. The `KEYSTORE_*` signing values below are **not** read from `.env`.

   Jikan, AniList, MangaDex, Kitsu, Open Library, Apple Music / iTunes, MusicBrainz, the Cover Art Archive, and Odesli all work without any API key. If you're building an APK to share publicly, leave the API secrets in `.env` empty or pass `PUBLIC_RELEASE=true` / `-PPUBLIC_RELEASE=true`, so secrets like `IGDB_CLIENT_SECRET` don't get compiled into `BuildConfig`. Users can add their own keys in Settings → External Sync Jobs → API Keys.

3. Set the release signing variables (`KEYSTORE_*`). Release builds need a signing keystore and its credentials, passed as environment variables or Gradle properties. Without them the build fails; it won't fall back to default passwords or debug signing.
   ```properties
   KEYSTORE_PATH=release.jks
   KEYSTORE_PASSWORD=your_keystore_password
   KEY_ALIAS=your_key_alias
   KEY_PASSWORD=your_key_password
   ```
   - `KEYSTORE_PATH`: path to the `.jks`/`.keystore` file. Defaults to `app/release.jks` or `release.jks` if one exists.
   - `KEYSTORE_PASSWORD`: the keystore password (required).
   - `KEY_ALIAS`: the signing key's alias in the keystore (required).
   - `KEY_PASSWORD`: the signing key's password (required; if you leave it out, `KEYSTORE_PASSWORD` is used).

4. Build:
   ```bash
   # Build Debug APK
   ./gradlew assembleDebug

   # Run Unit Tests
   ./gradlew testDebugUnitTest

   # Build Release APK (requires KEYSTORE_* credentials above)
   ./gradlew assembleRelease

   # Public Release APK without bundled .env API secrets
   PUBLIC_RELEASE=true ./gradlew assembleRelease
   ```
   The APK ends up in `app/build/outputs/apk/`.

## Privacy and permissions

There's no telemetry: no trackers, ad networks, analytics SDKs, or tracking servers. Your media records, notes, scores, and preferences are stored only on your device, in local SQLite tables.

The app asks for these permissions:

- `INTERNET`: only for fetching metadata and cover art (Jikan, AniList, MyAnimeList, TMDB, MangaDex, Kitsu, Google Books, Open Library, IGDB, RAWG, SteamGridDB, Apple Music / iTunes, MusicBrainz, Cover Art Archive), resolving Spotify track links (Odesli), checking GitHub releases, and syncing with your MAL account if you connect it.
- `POST_NOTIFICATIONS` (optional): release and airing notifications, download progress, and background sync progress on Android 13+.
- `FOREGROUND_SERVICE` / `FOREGROUND_SERVICE_DATA_SYNC`: keeps long batch sync jobs (MAL, TMDB, MangaDex, Books, Games, Music) running in the background.
- `MANAGE_EXTERNAL_STORAGE` (optional): direct access to the `/LXTrackList` input, output, and data folders.
- `REQUEST_INSTALL_PACKAGES`: only for installing an update APK that the built-in update checker downloaded.

## Import and export samples

Backups and migrations use plain JSON and CSV files. Here are small examples of files you can import, and of what an export looks like.

### 1. Sample input CSV (`.csv`) for load / import

Column headers aren't case-sensitive. Only `title` (or `name`) is required; every other column is optional and falls back to a default.

```csv
title,mediaType,status,score,currentEpisodes,totalEpisodes,currentChapters,totalChapters,notes,tags,subCategory
"Frieren: Beyond Journey's End",ANIME,COMPLETED,10,28,28,0,0,"Masterpiece fantasy journey","fantasy, adventure",
"Solo Leveling",MANHWA,WATCHING,9,0,0,150,200,"High action hunter story","action, fantasy","Webtoon"
"Dune: Part Two",MOVIE,COMPLETED,9,0,0,0,0,"Epic sci-fi cinema","sci-fi, cinema",
"Elden Ring",GAME,COMPLETED,10,0,0,0,0,"Completed 100% achievements","souls, rpg, goty",
"Papercut",MUSIC,COMPLETED,10,0,0,0,0,"Hybrid Theory opening track","nu-metal, rock",
```

Supported CSV columns:

- `title` / `name` *(required)*, `alternateTitle`
- `mediaType` / `category` (`ANIME`, `MANGA`, `MANHWA`, `MOVIE`, `SHOW`, `BOOK`, `GAME`, `MUSIC`), `customCategory`, `subCategory`
- `status` (`WATCHING`, `COMPLETED`, `PLAN_TO_WATCH`, `ON_HOLD`, `DROPPED`; category verbs such as `READING`, `PLAYING`, `LISTENING`, `PLAN_TO_READ` are accepted as aliases), `priority` (`LOW`, `MEDIUM`, `HIGH`), `isFavorite`, `isAdult`
- `score` / `rating` (0–10), `externalScore`, `externalScoreSource`
- `progress` (goes to episodes, chapters, pages, or game % depending on the type)
- `currentEpisodes`, `totalEpisodes`, `totalSeasons`
- `currentVolumes`, `totalVolumes`, `currentChapters`, `totalChapters`, `currentPages`, `totalPages`, `trackingUnit`
- `platforms`, `gameProgressPercent`, `originalLanguage`
- `startDate`, `finishDate`, `releaseDate` (`yyyy-MM-dd` UTC)
- `creator` / `artist` / `author` / `developer` / `director`
- `album` / `series`, `track` / `track_number`, `musicAlbumId`
- `description` / `notes`, `user_comments`, `tags`, `coverUrl`
- `foreign_database_id` / `external_id`, `foreign_database_source` / `external_source` (e.g. `MAL`, `TMDB`)
- `runtime` / `duration`: minutes for video; for `MUSIC`, minutes (decimals allowed) or `m:ss`, converted to seconds; for `GAME`, use `hours`, converted to minutes
- `watchTime` / `watchTimeSeconds` (also `currentTime`, `currentTimeMinutes`, `currentTimeSeconds`): plain minutes, `m:ss`, `h:mm:ss`, or seconds
- `rewatch_count`, `is_rewatching`

### 2. Sample input JSON (`.json`) for load / import

The JSON importer accepts a backup wrapper object like this one, or a bare array of entries:

```json
{
  "app": "LX Track List",
  "version": 1,
  "entries": [
    {
      "title": "Steins;Gate",
      "alternateTitle": "シュタインズ・ゲート",
      "mediaType": "ANIME",
      "status": "COMPLETED",
      "score": 10,
      "currentEpisodes": 24,
      "totalEpisodes": 24,
      "isFavorite": true,
      "description": "A scientist invents time travel through a microwave.",
      "userComments": "One of my absolute favorite sci-fi series.",
      "tags": "sci-fi, thriller, time-travel"
    },
    {
      "title": "Berserk",
      "mediaType": "MANGA",
      "status": "WATCHING",
      "score": 10,
      "currentChapters": 375,
      "totalChapters": 0,
      "trackingUnit": "CHAPTERS",
      "isFavorite": true,
      "tags": "dark fantasy, seinen"
    },
    {
      "title": "Portal 2",
      "mediaType": "GAME",
      "status": "COMPLETED",
      "score": 10,
      "gamePlatforms": "PC, Xbox, PS",
      "gameProgressPercent": 100,
      "isFavorite": true,
      "tags": "puzzle, sci-fi, comedy"
    },
    {
      "title": "Papercut",
      "mediaType": "MUSIC",
      "status": "COMPLETED",
      "score": 10,
      "creator": "LINKIN PARK",
      "movieSeriesName": "Hybrid Theory",
      "movieSeriesNumber": 1,
      "durationMinutes": 184,
      "musicAlbumId": "528436018",
      "externalSource": "Apple Music",
      "externalId": "528436019",
      "tags": "rock, nu-metal"
    }
  ]
}
```

A bare array like `[ { "title": "...", "mediaType": "..." } ]` works too.

### 3. Sample output export (`.json`)

Exporting from Settings > Backup & Restore > Export gives you a pretty-printed JSON file like this:

```json
{
  "app": "LX Track List",
  "version": 1,
  "exportedAt": 1732233600000,
  "totalCount": 4,
  "entries": [
    {
      "id": 1,
      "userId": 0,
      "title": "Frieren: Beyond Journey's End",
      "mediaType": "ANIME",
      "status": "COMPLETED",
      "score": 10,
      "currentEpisodes": 28,
      "totalEpisodes": 28,
      "episodeLengthMinutes": 24,
      "isFavorite": true,
      "isExternallyTracked": true,
      "externalId": "52991",
      "externalSource": "MAL",
      "description": "After the defeat of the Demon King, elf mage Frieren embarks on a journey.",
      "tags": "fantasy, drama, adventure",
      "priority": "HIGH",
      "rewatchCount": 1,
      "isRewatching": false,
      "createdAt": 1705300000000,
      "updatedAt": 1732233600000
    },
    {
      "id": 2,
      "userId": 0,
      "title": "Dune: Part Two",
      "mediaType": "MOVIE",
      "status": "COMPLETED",
      "score": 9,
      "durationMinutes": 166,
      "movieSeriesName": "Dune",
      "movieSeriesNumber": 2,
      "isFavorite": true,
      "isExternallyTracked": false,
      "externalId": "693134",
      "externalSource": "TMDB",
      "tags": "sci-fi, adventure",
      "priority": "MEDIUM",
      "createdAt": 1709500000000,
      "updatedAt": 1732233600000
    },
    {
      "id": 3,
      "userId": 0,
      "title": "Portal 2",
      "mediaType": "GAME",
      "status": "COMPLETED",
      "score": 10,
      "gamePlatforms": "PC, Xbox, PS",
      "trackingUnit": "PERCENTAGE",
      "gameProgressPercent": 100,
      "replayCount": 2,
      "isReplaying": false,
      "isFavorite": true,
      "isExternallyTracked": true,
      "externalId": "72",
      "externalSource": "IGDB",
      "tags": "puzzle, sci-fi, platformer",
      "priority": "HIGH",
      "createdAt": 1710000000000,
      "updatedAt": 1732233600000
    },
    {
      "id": 4,
      "userId": 0,
      "title": "Papercut",
      "mediaType": "MUSIC",
      "status": "COMPLETED",
      "score": 10,
      "creator": "LINKIN PARK",
      "movieSeriesName": "Hybrid Theory",
      "movieSeriesNumber": 1,
      "musicAlbumId": "528436018",
      "durationMinutes": 184,
      "isFavorite": true,
      "isExternallyTracked": false,
      "externalId": "528436019",
      "externalSource": "Apple Music",
      "tags": "rock, nu-metal",
      "priority": "MEDIUM",
      "createdAt": 1715000000000,
      "updatedAt": 1732233600000
    }
  ]
}
```

## Contributing

Bug reports, feature requests, and pull requests are welcome. Open an issue, or send a pull request:

1. Fork the project.
2. Create a feature branch (`git checkout -b feature/AmazingFeature`).
3. Commit your changes (`git commit -m 'Add some AmazingFeature'`).
4. Push the branch (`git push origin feature/AmazingFeature`).
5. Open a pull request.

## License

LX Track List is open source under the MIT License.
