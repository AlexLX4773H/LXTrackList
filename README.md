# <p align="center"><img src="app/src/main/res/mipmap-xxxhdpi/ic_launcher.png" alt="LX Track List Logo" width="96" style="border-radius: 20%;" /><br>LX Track List</p>

<p align="center">
  <strong>A fast, sleek, offline-first personal media tracking Android application.</strong><br>
  Track Anime, Manga, Manhwa, Movies, TV Shows, Books, Music, Games, and Custom Media in one unified place.
</p>

<p align="center">
  <img src="https://img.shields.io/badge/Version-0.8.3-blue?style=flat-square" alt="Version" />
  <img src="https://img.shields.io/badge/Platform-Android_8.0+_(API_26--36)-3DDC84?style=flat-square&logo=android&logoColor=white" alt="Platform" />
  <img src="https://img.shields.io/badge/Language-Kotlin_2.x-7F52FF?style=flat-square&logo=kotlin&logoColor=white" alt="Language" />
  <img src="https://img.shields.io/badge/UI-Jetpack_Compose_&_Material_3-4285F4?style=flat-square&logo=jetpackcompose&logoColor=white" alt="Compose" />
  <img src="https://img.shields.io/badge/Database-Room_(SQLite)-00599C?style=flat-square&logo=sqlite&logoColor=white" alt="Room" />
  <img src="https://img.shields.io/badge/Theme-OLED_Dark_&_Neon_Lime_/_Custom_Themes-A7EF60?style=flat-square" alt="Theme" />
  <img src="https://img.shields.io/badge/Privacy-100%25_Local_&_Offline_First-success?style=flat-square" alt="Privacy" />
</p>

---

## 🚀 What's New in v0.8.3

v0.8.3 makes search and metadata refresh behave the way you'd expect.

- **🔍 Search by Creator (Library & Home)**: Search now finds entries by any credited name, not just the main one: Director, Developer, Author, Artist, Studio, Publisher, and Network. A game also matches on its publisher and second developer, and a manga on both its author and artist. Plot summary text is still ignored, so results stay relevant.
  - **Home search** now uses the same matching as the Library (credits plus album and movie series names), still also matches sub-category names, and ignores spaces before or after what you type.
- **📡 Scoped Airing Refresh (Home)**: In the Home refresh dialog, **Airing / Publishing** now refreshes only the airing entries in the tab or sub-category you're viewing. On the **All** tab it still covers the whole category.
- **🕒 Honest "Recently Updated"**: Refreshing an entry (sync jobs, the Home refresh, or the Detail screen) only moves it up in **Recently Updated** if something actually changed. A Detail refresh that finds nothing new now says **Already up to date** instead of "Metadata refreshed".

---

## 📦 v0.8.2 Release Notes

v0.8.2 adds importing from **Jellyfin server backups**.

- **📺 Jellyfin Backup Import**: Settings → Import now accepts the `.zip` made by Jellyfin's Backup feature (from the file picker or the `input/` folder).
  - **Pick one Jellyfin user**: their watch history sets each entry's status. Played → **Completed**, partly watched → **Watching**, unwatched → **Plan to Watch**. Episode progress, resume position, watch dates and favorites carry over too.
  - **Pick which libraries to import**, the same way you pick categories for a Tachiyomi backup. Each library shows where it will land and its counts, e.g. `Anime 1 → Anime · 72 · 2 completed · 2 watching`.
  - **Where entries land**: Movie libraries go to **Movies**, music libraries to **Music** (one entry per song), and TV libraries to **Anime** (when they use AniDB / Shokofin IDs or "anime" is in the library's name) or **TV Shows**. Movies and TV shows keep their TMDB ID, so the TMDB sync job can fill in covers and details.
  - **Optional**: keep library names as sub-categories.
- **🔀 Safer Merging**:
  - A Merge import no longer changes a status you already have in LX unless the imported history is newer.
  - Different songs that share a title (e.g. "Intro" on two albums) are no longer merged into one entry, for every import format.
- **💾 Large Backups**: Zip files are read without loading them fully into memory, so backups that include metadata or trickplay images don't crash the app. **Import all input files** skips Jellyfin backups with a note, since each one needs a user and libraries chosen.

---

## 📦 v0.8.1 Release Notes

v0.8.1 is a small follow-up that refines the compact media cards introduced in v0.8.0.

- **🔤 Smaller Card Text (Home & Library)**: Card text is one size step smaller (title 13sp, studio/author and progress 10sp, badges and the airing schedule 9sp), so long two-line titles no longer push the card taller than its cover.
- **➕ Tidier Bottom Row**: The **+1** quick-progress button now sits beside the airing schedule and progress bar instead of on its own row, so the progress bar lines up with the bottom of the cover even on airing entries. Works the same in every theme.
- The Related footer under each card uses the same smaller text.

---

## 📦 v0.8.0 Release Notes

v0.8.0 is a stability and polish release built from a full audit of v0.7.2 (201 fixes across every tab and category), plus a redesigned compact media card.

- **🃏 Compact Media Cards (Home & Library)**:
  - Cards are now only as tall as the cover: the title lines up with the top of the cover and the progress bar with its bottom.
  - Favorite and ⋮ menu are small icons at the top right; progress text and badges sit just above the progress bar; the Related footer is slimmer.
  - Consistent across every theme (Default, Clean Light, Crimson Dark, Slate Blue & Grey, Beyond, Gate, Sky, Slime).

- **🛡️ Data Safety & Security**:
  - Fixed a passkey lock bypass from the lock screen, and the PIN keypad now scrolls on small screens.
  - Editing an entry no longer wipes its created date, related items, broadcast schedule, or franchise data.
  - Removed Room's destructive migration fallback. Database schema **v22** (`MIGRATION_21_22`) adds `lastMetadataSyncAt` and normalizes stored source names (e.g. `XBox` → `Xbox`) without touching your data.
  - Deleting from a card now asks for confirmation, and deleting a custom category no longer hides its entries.
  - **Scan & Merge Duplicates** no longer merges different works that share a title.

- **🔄 Sync Jobs & Sources**:
  - Sync jobs no longer overwrite edits made while they run, and metadata-only updates no longer push to MyAnimeList.
  - Correct IDs and sources are written everywhere (Light Novel MAL IDs, IGDB vs. RAWG IDs, AniList vs. MAL related IDs). **Resolve IDs** no longer sends Music through the manga resolver, and **Fetch Missing** no longer replaces valid covers.
  - Shared job cards with honest readiness badges (Games no longer shows `ONLINE` without keys), last-run summaries, and a confirmation before **Re-fetch All**.
  - In-app API key entry under **Settings → External Sync Jobs → API Keys** (TMDB, Google Books, IGDB, RAWG, SteamGridDB).

- **📥 Import & Export**:
  - CSV-imported entries can now be synced, minimal JSON files (like the samples below) import cleanly, and Tachiyomi / Mihon tracker statuses map correctly.
  - Improved MAL XML import, CSV unit/column handling, type and status aliases, merge rules, and pre-import snapshots in `backup/`.

- **🧩 Category Parity**:
  - Custom categories have their own base media type instead of behaving like whichever category was opened last.
  - One consistent Light Novel rule, a **Priority** (Low / Medium / High) selector in Add/Edit, and the **Open ▾** menu on the Detail screen for every category.
  - Library platform, language, and airing filters fixed; hidden filters no longer silently empty the list.

- **📊 Statistics**:
  - Custom-category entries are no longer double-counted, **To Complete** excludes Dropped titles, and default episode lengths are Anime 24 min, TV Shows 45 min, Movies 100 min.
  - Fixed a crash for custom categories named like a built-in type.

- **✍️ Wording, Dialogs & Sizes**:
  - Category-aware status labels (no more raw `Plan_to_watch`) and consistent naming (*TV Shows*, *On Hold*, *Reread*, *Xbox*).
  - Unified dialog styling, a discard-changes prompt in Add/Edit, consistent typography and pill/chip sizes, and tablet layout breakpoints.

- **🎵 Previously in v0.7.x**: Full **Music** tracking and discovery (Apple Music / iTunes, MusicBrainz, Cover Art Archive), related album tracks, the Music sync job, and direct Spotify track deep-linking. See the **Music & Album Tracking** section below.

---

## 📖 Overview

**LX Track List** is an open-source, all-in-one personal media tracking app designed for Android. Instead of fragmenting your collection across separate platforms (MyAnimeList, AniList, Letterboxd, TV Time, MangaDex, Tachiyomi, Goodreads, IGDB, MusicBrainz, Spotify), LX Track List consolidates your Anime, Manga, Manhwa, Movies, TV Shows, Books, **Music**, Video Games, and Custom Media into a single, cohesive, and private database.

Built from the ground up with **Kotlin**, **Jetpack Compose (Material 3)**, and **Room (SQLite)**, the app emphasizes lightning-fast performance, elegant aesthetics (OLED pure black paired with `#A7EF60` electric neon accents, plus custom theme packs and user-defined accent colors), and total data sovereignty.

---

## ✨ Features at a Glance

### 🌟 Seasonal Anime & Media Discovery Engine
Discover what's airing, trending, and premiering directly inside the **Search & Discover** tab via the top-right discovery menu:
- **Seasonal Anime Browser**:
  - Browse past, current, and upcoming anime seasons (**Winter**, **Spring**, **Summer**, **Fall**) with an intuitive 2×2 card selector, season emojis, and month ranges (e.g., *Jan – Mar*, *Apr – Jun*).
  - High-performance **AniList GraphQL** query pipeline with automatic **Jikan API v4 (MAL)** fallback for instant, robust results.
  - Sort by **Most Popular**, **Highest Rated**, **Release Date**, or **Title (A–Z)**.
- **TMDB Movie & TV Show Discovery**:
  - Filter movies and TV shows by release / first-air year.
  - Supports extended year horizons up to **Current Year + 2** (e.g. 2027) with quick-access year chips and a complete dropdown (1960 to Current Year + 2).
  - Sort by **Most Popular**, **Highest Rated**, **Release Date**, and **Box Office** (Movies) or **Premiere Date** (TV).
- **Bidirectional Scoped Title Search & Query Persistence**:
  - **Type First or Filter First**: Type a search query first and then apply Discovery filters, or pick Discovery filters and then type—the search query text is seamlessly preserved across filter additions and modifications.
  - **Active Filter Scoped Search**: When Discovery filters are active (e.g. seasonal anime, release year, platforms, genres/tags, adult mode), searches execute strictly within those constraints across all media categories (Games, Movies, TV Shows, Anime, Manga, Manhwa, Light Novels, Books, and Music).
  - **Seamless Filter Dismissal**: Tapping the `✕` chip on an active filter smoothly transitions back to an unconstrained catalog search for the active query without clearing the search bar or blanking results.
  - **Instant Discovery Restoration**: Clearing the search query via the search bar `✕` button immediately restores the full discovery catalog for the active filter.
- **Music Discovery (`Top Charts`, `By Genre`, `By Year`)**:
  - Browse top charts, filter by 21 curated music genres (`MusicTagRegistry`), pick release year ranges, filter by language, and sort by **Most Popular**, **Release Date**, or **Title (A–Z)**.
- **On-Demand "Load More" Pagination**:
  - Clean, dedicated load-more button at the bottom of discovery and search result lists to smoothly paginate and append deeper archives.
- **Game Platform Multi-Select & Exclusion (Discover Games)**:
  - Multi-select platform filtering powered by `GamePlatformRegistry` with inclusion (`✓` - `OR` condition) and exclusion (`✕`) support across IGDB and RAWG.
  - Platform inclusion/exclusion constraints are embedded directly into upstream server-side queries across IGDB (Apicalypse) and RAWG for accurate, comprehensive combined text and platform search results.
  - Clean, uncompressed instructional header (`[✓] 1 tap = Include (OR)` and `[✕] 2 taps = Exclude`) with live active counts.
  - Search platform taxonomy: **PC** (Windows, macOS, Linux, DOS), **PlayStation** (PS5, PS4, PS3, PS2, PS1, Vita, PSP), **Xbox** (All, Series X/S, One, 360, Original), **Nintendo** (Switch, Wii U, Wii, GameCube, N64, 3DS, DS, GBA, SNES, NES), **Mobile** (Android & iOS), **Linux / SteamOS**, and **Retro / Classics** (with Windows/macOS/Linux/DOS stored canonically as **PC** and Wii/Wii U/GameCube/3DS/DS/N64/GBA/SNES/NES/classic consoles stored canonically as **Retro** in your Library).
  - Active platform filter chips appear directly beneath search bars with one-tap dismissal.
- **Subtle 3-State 18+ Content Cycle**:
  - Compact, unobtrusive checkbox with a 3-state click cycle:
    1. **Off (Default)**: Strict family-safe content only (18+ excluded).
    2. **Include 18+**: Returns standard and adult content together.
    3. **18+ Only**: Strictly isolates and returns **only** 18+ entities (*Hentai* for Anime via AniList `$isAdult: true` / Jikan `Rx`, and verified adult entities for TMDB Movies/TV).
    4. Next click cycles back to **Off**.
- **Original Language Multi-Select & Discovery**:
  - Filter discoveries by original language with multi-select `OR` logic across Anime, Movies, TV Shows, Manga, Manhwa, Light Novels, Books, and Music (game APIs don't expose an original-language filter, so Games discovery has none).
  - Complete ISO 639-1 / 639-2 code mapping, localized native script names, and flag emojis (e.g., 🇯🇵 Japanese, 🇰🇷 Korean, 🇨🇳 Chinese, 🇪🇸 Spanish, 🇫🇷 French, 🇩🇪 German).
  - Full support for Indian languages: **Malayalam** (`മലയാളം` • `ml`), **Tamil** (`தமிழ்` • `ta`), **Telugu** (`తెలుగు` • `te`), and **Hindi** (`हिन्दी` • `hi`).
  - Category-aware placement: the language filter card sits near the top for Movies and further down in the other categories' discovery sheets.
- **Multilingual Book Discovery (Google Books & Open Library)**:
  - Deep international book discovery across Google Books and Open Library without English category lockouts.
  - Uses language-native query resolution, Solr `*:*` wildcard base queries, multi-code terminology matching (`(language:chi OR language:zho)`), and explicit field hydration.
- **Dynamic Apply Action (`✓`) in Submenus**:
  - Submenu headers in **Library (Tags Filter)** and **Search & Discover (Tags & Genres, Original Language)** dynamically morph the back arrow (`←`) into a prominent **Apply checkmark** (`✓`) whenever filters are selected.
- **Rich Movie & TV Previews with Studios, Publishers & Genre Chips**:
  - TMDB Movie and TV previews in Search automatically display production studio and broadcasting network chips, clickable `#genre` tags, and metadata-formatted synopses in the bottom sheet.
  - TMDB TV show previews automatically fetch authoritative season counts and total episodes (e.g. `3 Seasons • 24 Ep • 57 min/ep`), eliminating "Episodes unknown".
  - Long-pressing the primary or alternate title in the expanded search bottom sheet copies it straight to the clipboard with instant toast confirmation.
- **Clean Discovery UI**:
  - Automatically hides external provider attribution notices during discovery browsing to keep the catalog clean and immersive.
- **Accelerated Multi-Source Search**:
  - **Anime**: Jikan API v4 (MAL) and AniList GraphQL are queried in parallel; Kitsu is queried only if both return nothing.
  - **Manga**: Jikan (MAL), MangaDex, and AniList are queried in parallel. **Manhwa**: MangaDex and AniList in parallel, with Jikan (MAL) as fallback.
  - Speeds up Anime, Manga, and Manhwa search queries while respecting upstream rate limits.

### 🌐 Unified Multi-Platform "Open ▾" Launcher & Kitsu Resolver
Seamlessly open external media pages on authoritative platforms without screen clutter or broken links:
- **Centralized "Open ▾" Dropdown**:
  - Replaces messy separate platform buttons and ISP workaround rows with a sleek, consolidated dropdown menu across **Search & Discover**, **Edit Entity (Sync from External DB)**, and **Media Details**.
  - Automatically curates relevant platforms based on media category:
    - **Video Games**: *IGDB*, *RAWG*, and *SteamGridDB*.
    - **Movies & TV Shows**: *The Movie Database (TMDB)*, *IMDb*, and *Rotten Tomatoes*.
    - **Anime**: *MyAnimeList (MAL)*, *AniList*, and *Kitsu*.
    - **Manga & Manhwa**: *MangaDex*, *MyAnimeList (MAL)*, *AniList*, and *Kitsu*.
    - **Light Novels**: *AniList*, *MyAnimeList (MAL)*, *BookWalker*, and *MangaDex*.
    - **Books**: *Google Books*, *Open Library*, and *Goodreads*.
    - **Music**: *MusicBrainz*, *Apple Music*, *Spotify*, and *YouTube Music*.
- **Dynamic Kitsu Exact Slug Resolution (Zero 404s)**:
  - Kitsu's web frontend (SPA) requires exact database slugs (typically Romaji, e.g. `shingeki-no-kyojin`) rather than generic English titles or raw numeric IDs, which previously led to blank `kitsu.app/404` errors.
  - LX Track List dynamically resolves the exact slug via Kitsu's official mappings endpoint (`/mappings?filter[externalSite]=myanimelist&include=item`) using the MAL ID, or queries Kitsu's search API.
  - Features an in-memory resolution cache for instant subsequent launches and a guaranteed safe Google site search fallback (`site:kitsu.app/anime ...`) if an entry is unlisted, completely eliminating 404 dead ends.
- **Dynamic Spotify Track Resolution & Deep-Linking**:
  - Intercepts Spotify links in `ExternalLinkHelper` so Music entities open directly to the **song page** rather than Spotify's empty mobile web Browse screen (`open.spotify.com/search/...`).
  - Resolves exact 22-character Spotify track IDs from stored URLs, MusicBrainz `url-rels`, **Odesli / Songlink** cross-platform track matching (`api.song.link`), and a DuckDuckGo `site:open.spotify.com/track` lookup.
  - Launches `spotify:track:<id>` directly in the Spotify Android app when installed (falling back to `https://open.spotify.com/track/<id>` in browser). If no track ID is found, it opens `spotify:search:<query>` in the Spotify app, or a Google `site:open.spotify.com/track` web search when the app isn't installed.

### ⏳ Universal "NYA" (Not Yet Aired) & "NYP" (Not Yet Published) Tracking
Clear, accurate status tracking for upcoming and unreleased media across all entertainment categories:
- **Distinct Status Badges**:
  - Prevents unreleased media from being ambiguously labeled as "Airing" or "Publishing".
  - Displays **"NYA"** (Not Yet Aired) for Anime and TV Show episodes and upcoming Movies, **"UNRELEASED"** for upcoming Video Games and Music, and **"NYP"** (Not Yet Published) for Manga, Manhwa, Light Novels, and Books.
- **Universal Release Countdowns & Schedule Banners**:
  - For unreleased titles across **TV Shows**, **Video Games**, **Movies**, **Music**, **Light Novels**, **Manga**, and **Manhwa**, automatically calculates and displays the release/premiere/publication date and remaining countdown (e.g. `Nov 15, 2027 • In 358d`) directly on library cards and in detail views, matching the real-time countdown banner used for Anime broadcasts.
- **Advanced Airing Status Filter**:
  - A category-aware toggle under **Advanced Filters → Extra Options** cycles through these states with each tap:
    - **Anime & TV Shows** (*Airing / Not Yet Aired*): Off → Only Airing → Only Not Yet Aired → Finished.
    - **Manga, Manhwa & Books** (*Publishing / Not Yet Published*): Off → Only Publishing → Only Not Yet Published → Finished.
    - **Movies, Games & Music** (*Unreleased / Released*): Off → Only Unreleased → Only Released.
    - **All categories** (*Ongoing / Unreleased*): Off → Only Ongoing → Only Unreleased → Finished.

### 🎮 Video Games & Interactive Media Tracking
Comprehensive video game tracking with dedicated progress modes, platform icons, rich metadata, and advanced discovery:
- **Advanced Game Discovery & Platform Filtering (Search & Discover)**:
  - **Multi-Select Platform Filter & Exclusion**: Search discovery filters across granular PC, PlayStation, Xbox, Nintendo, Mobile, Linux/SteamOS, and Retro platforms with inclusion (`✓` - `OR` condition) and exclusion (`✕`), while Library filters match entries by their six canonical umbrella platforms (**PC**, **PlayStation**, **Xbox**, **Switch**, **Mobile**, **Retro**).
  - **Next Year & Range Selection**: Quick preset chips for next year (e.g. `2027`), current year (`2026`), and previous year (`2025`), alongside custom `From ▾` and `To ▾` year range pickers, matching Movies discovery.
  - **Game Genre Filtering**: Integrated **Select & Exclude Tags** sub-menu powered by `GameTagRegistry` supporting inclusion (✓ OR on IGDB) and exclusion (✕) across IGDB genres (Fighting, RPG, Strategy, Visual Novel, etc.).
  - **3-State 18+ Cycle**: Cycle through Off, Include 18+, and 18+ Only modes with compact, vertically optimized UI sizing.
- **Platform Badges with Dedicated Vector Icons**:
  - Entity details showcase distinct, crisp vector icons tailored to each platform:
    - **PC**: Desktop monitor display icon
    - **PlayStation (PS)**: Authentic PlayStation logo icon
    - **Xbox**: Official Xbox logo icon
    - **Mobile**: Modern smartphone device icon
    - **Nintendo Switch**: Iconic Switch Joy-Con icon
    - **Retro**: Classic arcade joystick icon
    - **Custom / Other**: Gamepad controller icon
  - Color-tinted to match the active theme, replacing generic emojis.
- **Dual Progress Tracking Modes**:
  - **Percentage Mode (0–100%)**: Smooth slider with fine-grained `-5%`, `-1%`, `+1%`, and `+5%` stepper buttons, and automatic "Completed" milestone tag.
  - **Compact Custom Units Mode**: Track game-specific milestones using progression metrics such as **Levels**, **Cities**, **Chapters**, **Missions**, **Hours**, and **Quests**, with full support for integer and decimal values (e.g. `10.5` or `170.5` Hours) and optional target caps. If no target cap is set for Hours, the app automatically adopts the community 100% average completion time as the display target and computes accurate estimated progress.
- **Streamlined Edit UI & Language Picker**:
  - Vertical-optimized, compact custom unit controls with quick preset chips and side-by-side progress and target inputs.
  - Dedicated Original Language Picker dialog with instant search and regional groupings.
- **Community Average 100% Completion Time & Smart Duration Formatter**:
  - Automatically queries IGDB's `game_time_to_beats` endpoint and RAWG `playtime` to retrieve typical 100% completion durations.
  - Serves as the automated target baseline for Hours tracking when no explicit target cap is specified (e.g., displaying `5 / 29.5 Hours` instead of `5 / ? Hours`).
  - Auto-heals existing entries on detail screen visits, provides an editable "Avg 100% Completion (Hours)" input in Add/Edit, and displays completion badges on detail pages.
  - Smart duration formatting automatically scales very large playtimes and averages into readable human units (days, weeks, months, or years) without compressing UI stepper buttons.
- **IGDB, RAWG & SteamGridDB Metadata Integration**:
  - Search, link, and synchronize game details, release dates, platforms, genres, IGDB/RAWG external critic ratings, community completion times, and SteamGridDB cover/banner artwork.
  - **Developer & Publisher Auto-Enrichment**: Fills the **Developer** (creator) field from IGDB/RAWG, embeds developer (`Developer: ...`) and publisher (`Publisher: ...`) into game descriptions, displays genre `#tags` and metadata cards in search preview sheets, and displays platform badges in related game preview sheets.
- **Dedicated External Games Sync Job**:
  - Full batch metadata synchronization in **Settings $\rightarrow$ External Sync Jobs** with status indicator, live progress bar, current game title, and cancel support.
- **Automated "Resolve IDs" for Video Games**:
  - Automatically searches and matches unlinked or unverified game entries to official IGDB or RAWG entries using confident exact title matching.

### 🎵 Music & Album Tracking
Dedicated music library tracking with keyless metadata discovery, sibling album track linking, and direct Spotify track deep-linking:
- **Music Discovery (`Top Charts`, `By Genre`, `By Year`)**:
  - Browse trending charts or filter tracks by release year ranges, Original Languages, and 21 preset genres (`MusicTagRegistry`, from *Pop*, *Rock*, and *Hip-Hop / Rap* to *Anime OST*, *Video Game OST*, *J-Pop*, *K-Pop*, and *Ambient / Lo-Fi*), sorted by **Most Popular**, **Release Date**, or **Title (A–Z)**.
- **Track, Artist & Album Metadata**:
  - Tracks **Artist** attribution, **Album** name & ID, **Track #**, exact track length (`m:ss`), genres, release dates, listening dates (`My Listening Dates`), and relisten counts (**Listening**, **Completed**, **Plan to Listen**, **On Hold**, **Dropped**, **Relistened**).
- **Automatic Related Album Tracks**:
  - Viewing any Music entity automatically loads the other tracks from the same album via **Apple Music / iTunes** or **MusicBrainz** release groups/releases, ordered by disc and track number in the **Related** section with rich track previews and one-tap library addition or linking.
- **Unified Music "Open ▾" & Direct Spotify Deep-Linking**:
  - Access *MusicBrainz*, *Apple Music*, *Spotify*, and *YouTube Music* from **Search & Discover**, **Add/Edit**, **Details**, and **Related** track sheets.
  - Dynamically resolves exact 22-character Spotify track IDs via MusicBrainz `url-rels`, **Odesli / Songlink** (`api.song.link`), and search fallback so Spotify opens straight to the song page (in the Spotify app via `spotify:track:<id>` or browser via `open.spotify.com/track/<id>`) rather than Spotify's empty mobile web landing page.
- **Dedicated External Music Sync Job (`MusicSyncManager`)**:
  - Full batch sync under **Settings $\rightarrow$ External Sync Jobs** (as well as Home and Library multi-select) with **Fetch Missing**, **Re-fetch All**, live progress bar, **Cancel Sync**, `SyncForegroundService` background execution, and high-res album artwork caching via iTunes & Cover Art Archive.

### 🚀 In-App GitHub Releases & APK Auto-Updater
Keep your app up to date effortlessly without opening a web browser:
- **One-Tap Release Check**: Checks GitHub Releases API for new versions directly in **Settings**.
- **Changelog & Notes Viewer**: Read release titles, notes, and published dates before updating.
- **Built-in APK Downloader**: Downloads the latest release APK in the background with real-time download progress bar, downloaded bytes counter, and system notification.
- **Direct Installer Prompt**: Automatically triggers Android's package installer via secure `FileProvider` upon download completion.

### 🎨 Custom Themes & User Accent Color Picker
Tailor the app's visual identity to your liking:
- **Built-In Anime & Fantasy Theme Packs**: Preset aesthetic themes (*Beyond*, *Gate*, *Sky*, *Slime*) featuring custom header art, themed sprites, and stylized UI flourishes.
- **User Custom Accent Color Picker**: Choose any accent color via hex code input or preset palette with instant live preview across tabs, progress bars, and buttons.
- **OLED Pure Black Base**: Built on true `#000000` blacks for maximum contrast and battery savings on AMOLED/OLED displays.

### 🔐 Profile Security & App Lock / Passkey
- **Per-Profile PIN / Passkey Lock**: Set an optional passkey for any user profile.
- Protect your personal libraries, reading/watching history, and adult content filters from unauthorized access.
- Seamless unlock dialog. The 4-digit passkey is stored locally on the device (not hashed), so treat it as a casual privacy lock rather than strong security.

### 🔗 Related Media, Albums & Franchise Graph
- When viewing entry details, LX Track List automatically catalogs and visualizes related media:
  - **Sequels**, **Prequels**, **Parent Story**, **Side Stories**, **Spin-offs**, and **Adaptations** for Anime, Manga, Movies, TV, Books, and Games.
  - **Album Sibling Tracks** for **Music**, listing other tracks from the same album sorted by disc and track number with rich track preview sheets, external links, and one-tap library addition or linking.
- One-tap addition of related entries directly to your library, or quick jump to existing entries.

### 🎬 Comprehensive Media Support
Track each medium with metrics tailored to its natural progression:
- **Anime**: Total and watched episodes, seasons, airing status (including NYA for upcoming titles), broadcast schedule, countdowns, and series types (TV, Movie, OVA, ONA, Special).
- **Manga & Manhwa**: Read chapters, volumes, or total pages. Flexible progress tracking adapts based on which metrics you choose to populate, with NYP status for future releases.
- **Light Novels**: First-class support with dedicated AniList `NOVEL` GraphQL integration. Automatically maps to authoritative MyAnimeList manga IDs (`idMal`) to prevent mismatching with doujinshis or unrelated manga adaptations.
- **Movies & Live-Action TV Shows**: Track standalone movies or full cinematic franchises, runtime in minutes, TV seasons, and current episode progress.
- **Books**: Track pages read, total chapters, volume progress, ISBN, and authors via Google Books and Open Library.
- **Music**: Track songs with Artist attribution, Album & Track numbers, exact track duration (`m:ss`), listening dates, relisten counts, genres, and automatic sibling album tracks via Apple Music / iTunes, MusicBrainz, and Cover Art Archive.
- **Video Games**: Track game completion percentage (0–100%) or custom progress milestones (Levels, Cities, Chapters, Missions, Hours, Quests) with full decimal precision support (e.g. `10.5` hours). Manage multi-platform libraries with distinct, themed vector icons (PC, PS, Xbox, Switch, Mobile, Retro), play dates, replay counts, and franchise series progression.
- **Custom Categories & Subcategories**: Create custom categories (e.g., *Donghua*, *Web Novels*, *Podcasts*, *Documentaries*) with custom tracking units (Episodes, Chapters, Volumes, Pages) and badge accent colors.

### 🌐 Multi-Source External DB & Cascading Sync
LX Track List integrates with major metadata providers to enrich your library with covers, runtimes, episode counts, scores, and synopses:
- **IGDB & RAWG (Video Games)**: Direct game search, platform identification, release dates, IGDB/RAWG critic scores, community average 100% completion times (`game_time_to_beats`), and high-resolution cover/grid artwork via SteamGridDB.
- **Apple Music / iTunes, MusicBrainz & Cover Art Archive (Music)**: Keyless track/album search, cover art, release dates, track numbering, genres, and album tracklists (`ITunesApiClient`, `MusicBrainzApiClient`, `MusicMetadataManager`).
- **Dedicated External Games & Music Sync Jobs**: Full batch sync jobs under **Settings $\rightarrow$ External Sync Jobs** with status badge (`SYNCING`, `CONNECTED`, `ONLINE`), live progress bar, current title, pending/failed counts, and cancellation. Supports both **Fetch Missing** and **Re-fetch All**.
- **MyAnimeList (Jikan API & AniList GraphQL)**: Fast, keyless search and metadata synchronization for Anime and Manga.
- **Direct ID Hydration & Robust Sync**: Background and batch synchronization jobs prioritize authoritative direct ID queries (`fetchAnimeDetailsById`, `fetchMangaDetailsById`) via Jikan API v4 and official MyAnimeList OAuth, preventing sync job failures when titles have pre-existing MAL IDs.
- **Official MyAnimeList (MAL) 2-Way Sync**: Built-in OAuth2 authentication allows opt-in, live bi-directional sync of progress, scores, and watch/read statuses directly to your MyAnimeList account.
- **Foreground Sync Service (`SyncForegroundService`)**: Runs intensive batch sync jobs (MAL, TMDB, MangaDex, Books, Games, Music, and ID Resolution) as an Android Foreground Service with live progress notifications and battery optimization management.
- **The Movie Database (TMDB)**: Direct search, seasonal discovery, high-resolution poster retrieval, release dates, runtimes, and season/episode breakdowns for Movies and TV Shows.
  - **Studio & Publisher Metadata**: Automatically captures production companies (**Studio**) and broadcasting networks (**Network**, the *Creator / Network* field on TV Shows) into entry descriptions, formats search preview cards with metadata chips, and synchronizes across all update jobs.
  - **ISP Block Bypass**: Built-in DNS-over-HTTPS (DoH via Cloudflare & Google DNS) and automatic fallback routing (`api.themoviedb.org` $\leftrightarrow$ `api.tmdb.org`) ensures uninterrupted connectivity even on restricted networks.
- **MangaDex API**: Full native integration for Manga, Manhwa, and Manhua with direct UUID linking and alternate title matching.
- **Light Novel AniList & MAL Accurate Mapping**: Specialized `AniListNovelApiClient` queries AniList GraphQL strictly for Light Novels (`format: NOVEL`) and resolves the official MyAnimeList manga ID (`idMal`), guaranteeing that clicking "Open in MAL" navigates directly to the authentic Light Novel entry.
- **Intelligent Fallback Cascading**: Sync jobs look up an entry by its stored ID first (MAL, AniList, MangaDex, or Kitsu). Without an ID, Manga title searches cascade **Jikan (MAL) $\rightarrow$ MangaDex $\rightarrow$ AniList $\rightarrow$ Kitsu**, while Manhwa searches start with **MangaDex $\rightarrow$ AniList $\rightarrow$ Kitsu** before trying MAL, to find webtoons and manhwa that MyAnimeList does not index.

### 🔍 Automated "Resolve IDs" Engine & Audit Reports
Easily link unlinked entries, custom records, or Tachiyomi/Mihon imports to official databases:
- **Universal Resolution**: Identifies entries lacking official database IDs across Manga, Manhwa, Books, Movies, TV Shows, and Video Games (IGDB & RAWG).
- **High-Confidence Matching Engine**:
  - Punctuation-agnostic, accent-agnostic, and space-agnostic title matching (e.g. matching `"Never Die Extra"` with `"Neverdie Extra"`).
  - Automatically strips bracketed quality/source tags (e.g. `[Official]`, `[4K]`, `[HDR]`, `(2010)`, `(Webtoon)`).
  - Matches against candidate original titles (e.g. Japanese Kanji/Romaji, Korean Hangul) and alternative titles.
- **Video Games Resolution Flow**: Automatically queries IGDB and RAWG APIs, extracts community completion times, platforms, genres, ratings, and release dates, and fetches high-res cover art with Steam CDN library poster fallback.
- **Title Preservation**: Preserves the user's custom or recognizable title, while cataloging official canonical names and synonyms into `alternateTitle`.
- **Persistent Audit Reports**: Generates comprehensive `.txt` and `.json` audit reports in `/LXTrackList/data/` detailing resolved, skipped, and unmatched entries.
- **One-Tap Access**: Accessible directly from **Library Multi-Select** (`[ 🔍 Resolve IDs ]`) and **Settings**.

### 🛡️ Smart Backup Re-Import Deduplication & Library Merge
Never worry about duplicate entries when restoring backups after names or IDs change:
- **Multi-Tier Matching**: Re-importing backups automatically identifies existing entries through:
  1. Authoritative external source and ID.
  2. Preserved Tachiyomi extension IDs stored in notes (`[Tachiyomi ID: ...]`).
  3. Alternate titles and synonyms (e.g. `"Wife is School Goddess"` $\leftrightarrow$ `"Picking up a School Beauty to Be My Wife"`).
  4. Normalized space- and punctuation-agnostic titles.
- **Intelligent Field Merging**: Automatically preserves higher reading/watching progress, keeps linked external IDs, merges alternate names, and retains custom notes.
- **Scan & Merge Duplicates Tool**: A dedicated tool in **Settings $\rightarrow$ Conflict Resolution** that scans your library for duplicate entries and merges them safely.

### 👥 Multi-User Profiles with Full Isolation
- Switch seamlessly between different user profiles by tapping the avatar in the top navigation bar.
- Individual libraries, progress, scores, external tracking credentials, theme preferences, and statistics remain completely isolated per profile.

### 📑 Power Library & Batch Management
- **Card Quick Progress (`+`)**: Every visual theme (including Gate, Beyond, Slime, and Sky) provides a consistent `+` quick-progress action directly on media cards across all categories; `−` decrements are Detail-screen only to prevent accidental card mis-taps.
- **Multi-Select Batch Actions**: Select multiple entries to perform bulk operations in seconds:
  - **Set Status**: Bulk update to *Watching/Reading/Playing/Listening*, *Completed*, *On Hold*, *Dropped*, or *Plan to Watch/Read/Play/Listen*.
  - **Set Category / Subcategory**: Bulk categorize your items.
  - **Batch DB Sync**: Bulk **Fetch Missing**, **Re-fetch All**, or **Resolve IDs** with background notifications.
  - **Delete**: Bulk removal with confirmation.
- **Search Everything You Know About an Entry**: The Library and Home search boxes match titles, alternate titles, tags, album / movie series names, and every credited name (Director, Developer, Author, Artist, Studio, Publisher, Network). Home also matches sub-category names.
- **10 Dynamic Sort Options**: Recently Updated (moves only when an entry actually changes, not on a refresh that returns the same data), Title (A–Z / Z–A), Highest / Lowest Score, Highest / Lowest Progress, **Most Rewatched / Reread / Replayed / Relistened**, **Most Time Watched / Read / Played / Listened**, and **Most Time to Watch / Read / Play / Listen**. Labels adapt to the selected category; with no category selected they read *Most Repeated*, *Most Time Spent*, and *Most Time Remaining*.
- **Granular Advanced Filters**: Combine Status, Score / Rating, Tags, **Game Platforms** (multi-select include/exclude for Games), and **Original Language** (native scripts and flag emojis) with the **Extra Options** toggles: release state (Airing / Publishing / Unreleased), Favorites, Rewatching / Rereading / Replaying / Relistening, External Tracking, and Valid External ID. Category chips above the list pick the media type or custom category.

### ✏️ Context-Aware External DB Sync Dialog
- When manually editing an entry, the **Sync from External DB** dialog automatically adapts its source chips to the item's media type:
  - **Video Games**: Offers `IGDB` and `RAWG` (with SteamGridDB custom artwork).
  - **Manga**: Offers `MAL`, `MangaDex`, and `AniList`. **Manhwa**: Offers `MangaDex`, `AniList`, and `MAL`.
  - **Movies / TV Shows**: Offers `TMDB` (IMDb and Rotten Tomatoes are available as **Open ▾** links only).
  - **Anime**: Offers `MAL`, `AniList`, and `TMDB`.
  - **Books & Light Novels**: Offers `Google Books`, `Open Library`, `AniList`, and `MAL`.
  - **Music**: One combined `Apple Music / MusicBrainz` source.
- Horizontally scrollable source pills with single-line enforcement prevent text wrapping.
- Unified **"Open ▾"** button provides clean, one-tap access to IGDB, RAWG, SteamGridDB, TMDB, IMDb, Rotten Tomatoes, MAL, AniList, Kitsu, MusicBrainz, Apple Music, Spotify, and YouTube Music without cluttering the cards.
- Expandable result cards display high-res cover art, full synopsis, broadcast schedule, release year, ratings, and genre tags.

### 📊 Deep Statistics & Visual Analytics
Gain full visibility into your media consumption habits with precision calculations, proportional status distributions, and interactive score histograms:
- **Comprehensive Status Distribution**: Visual proportional stacked bar charts and breakdown grids across statuses (*Watching/Reading/Playing/Listening*, *Plan to Watch/Read/Play/Listen*, *Completed*, *On Hold*, *Dropped*) styled with authentic MAL/AniList theme tokens.
- **Precision Time Tracking & Dynamic Scaling (`DurationFormatter`)**: Converts total consumed minutes into exact 24-hour days (`Days Spent = Total Minutes / 1440.0`), alongside estimated days remaining to finish your backlog (`To Complete`). When hours become very large, values dynamically format into human intervals (days, weeks, months, years) without UI clipping.
- **Unskewed Mean Scores & 10-Point Score Distribution**: Interactive 10-bar frequency histograms (Scores 1–10) with peak detection, percentage tooltips, and an arithmetic mean score that strictly excludes unrated entries (`score == 0` or unrated) to prevent skewing.
- **Multi-Category Metric Breakdown**: Dedicated metrics tailored to each medium (Episodes, Chapters, Volumes, Pages, Track Listening Time, or Playtime Hours).

#### 🧮 How Statistics, Time & Rewatches Are Calculated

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
| **Custom Categories**| Custom Units | Inherits Watch or Read rate depending on category type | Computed using respective Video or Reading formulas | Remaining units converted based on category type | Rewatch/reread multiplier mirrors primary media archetype |

> **Key Analytics Rules**:
> - **Days Spent Conversion**: All time calculations internally aggregate exact minutes and divide by **`1440.0`** ($24\text{ hours} \times 60\text{ minutes}$) to yield pure 24-hour days of non-stop consumption.
> - **"To Complete" Remaining Time**: Computed strictly across active uncompleted entries (`Watching`, `Plan to Watch`, `On Hold`). Entries marked `Completed` or `Dropped` contribute 0 to remaining time.
> - **Rewatch / Reread Accounting**: Rewatching or rereading an entry does not overwrite your original progress. Instead, every completed cycle increment (`rewatchCount`) multiplies the total episode/chapter/page/runtime count and accumulates into your total time spent, ensuring lifetime stats are never lost.
> - **Fair Mean Score**: $\text{Mean Score} = \frac{\sum \text{Scores}}{\text{Count of Scored Entries}}$. Entries without a score or scored 0 are strictly excluded from the denominator so unrated backlog items never artificially depress your average.
> - **Light Novels**: Light Novels are counted under **Books** in Statistics breakdowns and category totals.

### 🔄 Open Import & Export (Data Sovereignty)
Your data belongs to you. You can export or import your collection at any time:
- **Standard Storage Structure** (`/storage/emulated/0/LXTrackList/`):
  - `input/`: Drop backup files here for instant one-tap scanning and import.
  - `output/`: Full database JSON exports.
  - `data/`: Automated ID resolution audit reports (`ID_Resolution_Report_*.txt/json`).
  - `backup/`: Automatic JSON snapshots of your library taken before each import (the 5 most recent are kept).
- **Supported Import Formats**:
  - **MyAnimeList XML** (Supports both uncompressed `.xml` and compressed `.xml.gz` exports for anime and manga).
  - **Tachiyomi / Mihon Backups** (`.tachibk` / `.proto.gz`).
  - **Jellyfin Server Backups** (`.zip` from Jellyfin's Backup feature). Pick one Jellyfin user and the libraries to import; watched / in-progress / unwatched become Completed / Watching / Plan to Watch.
  - **Generic CSV** (Standardized column structure).
  - **JSON** (Native full backup format).
- **Export Formats**: Full database backup in human-readable JSON.

---

## 🎨 Design & UI Philosophy

LX Track List features a modern, distraction-free user interface optimized for OLED screens:
- **True Black Background (`#000000`)**: Maximizes battery efficiency and contrast.
- **Electric Neon Accent (`#A7EF60`)**: Vibrant visual feedback for active tabs, progress bars, and action buttons (customizable to any color).
- **Compact Card Layout**: Cover-height cards with compact text: the title aligned to the top of the cover, the progress bar to its bottom with the **+1** quick action beside it, and status badges in a tight, scannable row.
- **Edge-to-Edge Experience**: Full immersive Android edge-to-edge support with dynamic navigation bars.

---

## 🛠️ Architecture & Tech Stack

The project follows modern Android architecture best practices (MVVM + Repository pattern):

```
app/src/main/kotlin/com/lx/tracklist/
├── data/
│   ├── exporter/          # JSON data exporter
│   ├── importer/          # MAL XML, Tachiyomi, Jellyfin backup, CSV, and JSON parsers
│   ├── local/             # Room Database, DAOs, TypeConverters, Cover Cache, StorageHelper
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

### Key Libraries
- **Language**: [Kotlin](https://kotlinlang.org/) 2.x
- **UI Framework**: [Jetpack Compose](https://developer.android.com/jetpack/compose) with [Material 3](https://m3.material.io/)
- **Database**: [Room](https://developer.android.com/training/data-storage/room) 2.8+ with SQLite
- **Image Loading**: [Coil Compose](https://coil-kt.github.io/coil/compose/) with persistent disk cache
- **Networking**: [OkHttp3](https://square.github.io/okhttp/) with DNS-over-HTTPS (DoH) & [Gson](https://github.com/google/gson)
- **CI/CD**: GitHub Actions workflow for automated builds, testing, and APK artifact publishing.

---

## 🚀 Getting Started

### Prerequisites
- Android Studio Ladybug / Meerkat (or newer)
- Android SDK 36 (Minimum SDK: 26 / Android 8.0 Oreo)
- JDK 17

### Building from Source

1. **Clone the repository**:
   ```bash
   git clone https://github.com/AlexLX4773H/LXTrackList.git
   cd LXTrackList
   ```

2. **Configure Environment Keys (Optional)**:
   Copy the example `.env` file:
   ```bash
   cp .env.example .env
   ```
   Add your personal API credentials in `.env` if you wish to use TMDB, MAL OAuth, Google Books, or Video Game APIs (see `.env.example` for all keys):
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
   Every key is optional: blank values are ignored, and an environment variable with the same name is used when `.env` doesn't set it (useful for CI). `TMDB_API_KEY` (v3 key) is only a fallback when `TMDB_READ_ACCESS_TOKEN` is blank, and `JIKAN_BASE_URL` is only needed for a self-hosted Jikan instance. The `KEYSTORE_*` signing values below are **not** read from `.env`.

   *(Note: Jikan, AniList, MangaDex, Kitsu, Open Library, Apple Music / iTunes, MusicBrainz, Cover Art Archive, and Odesli work out-of-the-box without requiring any API keys. For **publicly distributed APK builds**, leave `.env` API secrets empty or pass `PUBLIC_RELEASE=true` / `-PPUBLIC_RELEASE=true` so secrets like `IGDB_CLIENT_SECRET` are not compiled into `BuildConfig`; end users can configure personal API keys directly in **Settings → External Sync Jobs → API Keys**).*

3. **Release Signing Variables (`KEYSTORE_*`)**:
   Release builds require an explicit signing keystore and credentials (provided via environment variables or Gradle properties) and will fail without falling back to default passwords or debug signing:
   ```properties
   KEYSTORE_PATH=release.jks
   KEYSTORE_PASSWORD=your_keystore_password
   KEY_ALIAS=your_key_alias
   KEY_PASSWORD=your_key_password
   ```
   - `KEYSTORE_PATH`: Path to the `.jks`/`.keystore` file (defaults to `app/release.jks` or `release.jks` if present).
   - `KEYSTORE_PASSWORD`: Password protecting the keystore (required).
   - `KEY_ALIAS`: Signing key alias inside the keystore (required).
   - `KEY_PASSWORD`: Signing key password (required; falls back to `KEYSTORE_PASSWORD` if omitted).

4. **Build the APK**:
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
   The compiled APK will be located in `app/build/outputs/apk/`.

---

## 🔒 Privacy & Permissions

- **Zero Telemetry**: No trackers, no ad networks, no analytics SDKs, and no external tracking servers.
- **Local Storage**: All media records, notes, scores, and preferences reside solely on your device in local SQLite tables.
- **Minimal Permissions**:
  - `INTERNET`: Required solely for fetching metadata and cover art (Jikan, AniList, TMDB, MangaDex, Kitsu, Google Books, Open Library, IGDB, RAWG, SteamGridDB, Apple Music / iTunes, MusicBrainz, Cover Art Archive), resolving Spotify track links (Odesli), checking GitHub releases, or syncing with your official MAL account.
  - `POST_NOTIFICATIONS`: Optional for release/airing notifications, download progress, and background sync progress on Android 13+.
  - `FOREGROUND_SERVICE` / `FOREGROUND_SERVICE_DATA_SYNC`: Keeps long-running batch sync jobs (MAL, TMDB, MangaDex, Books, Games, Music) active reliably in the background.
  - `MANAGE_EXTERNAL_STORAGE`: Optional for accessing `/LXTrackList` input, output, and data directories directly.
  - `REQUEST_INSTALL_PACKAGES`: Required solely for initiating direct in-app updates when a new APK is downloaded via the built-in update checker.

---

## 📂 Import & Export Data Samples

LX Track List supports flexible backup, restore, and migration workflows using standard JSON and CSV files. Below are small samples for loading/importing data into the app and the resulting output export.

### 1. Sample Input CSV (`.csv`) for Load / Import

The CSV importer supports standard headers (case-insensitive). Only `title` (or `name`) is required; all other fields are optional with smart defaults.

```csv
title,mediaType,status,score,currentEpisodes,totalEpisodes,currentChapters,totalChapters,notes,tags,subCategory
"Frieren: Beyond Journey's End",ANIME,COMPLETED,10,28,28,0,0,"Masterpiece fantasy journey","fantasy, adventure",
"Solo Leveling",MANHWA,WATCHING,9,0,0,150,200,"High action hunter story","action, fantasy","Webtoon"
"Dune: Part Two",MOVIE,COMPLETED,9,0,0,0,0,"Epic sci-fi cinema","sci-fi, cinema",
"Elden Ring",GAME,COMPLETED,10,0,0,0,0,"Completed 100% achievements","souls, rpg, goty",
"Papercut",MUSIC,COMPLETED,10,0,0,0,0,"Hybrid Theory opening track","nu-metal, rock",
```

> **Supported CSV Columns**:
> - `title` / `name` *(Required)*, `alternateTitle`
> - `mediaType` / `category` (`ANIME`, `MANGA`, `MANHWA`, `MOVIE`, `SHOW`, `BOOK`, `GAME`, `MUSIC`), `customCategory`, `subCategory`
> - `status` (`WATCHING`, `COMPLETED`, `PLAN_TO_WATCH`, `ON_HOLD`, `DROPPED`; category verbs such as `READING`, `PLAYING`, `LISTENING`, `PLAN_TO_READ` are accepted as aliases), `priority` (`LOW`, `MEDIUM`, `HIGH`), `isFavorite`
> - `score` / `rating` (0–10), `externalScore`, `externalScoreSource`
> - `progress` (routes by type: episodes / chapters / pages / game %)
> - `currentEpisodes`, `totalEpisodes`, `totalSeasons`
> - `currentVolumes`, `totalVolumes`, `currentChapters`, `totalChapters`, `currentPages`, `totalPages`, `trackingUnit`
> - `platforms`, `gameProgressPercent`, `originalLanguage`
> - `startDate`, `finishDate`, `releaseDate` (`yyyy-MM-dd` UTC)
> - `creator` / `artist` / `author` / `developer` / `director`
> - `album` / `series`, `track` / `track_number`, `musicAlbumId`
> - `description` / `notes`, `user_comments`, `tags`, `coverUrl`
> - `foreign_database_id` / `external_id`, `foreign_database_source` / `external_source` (e.g. `MAL`, `TMDB`)
> - `runtime` / `duration` (minutes for Video; minutes/decimal or `m:ss` converted to seconds for `MUSIC`; use `hours` for `GAME` hours → minutes), `rewatch_count`, `is_rewatching`

### 2. Sample Input JSON (`.json`) for Load / Import

The JSON importer accepts either a backup wrapper object or a raw JSON array of media items:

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

*(Note: Direct JSON arrays like `[ { "title": "...", "mediaType": "..." } ]` are also supported).*

### 3. Sample Output Export (`.json`)

When exporting your library from **Settings > Backup & Restore > Export**, the app outputs a structured, pretty-printed JSON file:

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

---

## 🤝 Contributing

Contributions, bug reports, and feature requests are welcome!
Feel free to open an issue or submit a pull request.

1. Fork the Project
2. Create your Feature Branch (`git checkout -b feature/AmazingFeature`)
3. Commit your Changes (`git commit -m 'Add some AmazingFeature'`)
4. Push to the Branch (`git push origin feature/AmazingFeature`)
5. Open a Pull Request

---

## 📄 License

This project is open-source and available under the terms of the **MIT License**.

---

<p align="center">
  Crafted with care for media enthusiasts and collectors everywhere. 🎬🎵🎮📖🍿
</p>
