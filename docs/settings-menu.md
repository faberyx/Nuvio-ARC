# Settings Menu, IPTV & Sport Hub — Structure Reference

How the settings menu is built, and how the IPTV (Live TV) and Sport Hub pages plug into it.
Written against `bionic/sport-hub` (commit `492827d15`). All paths are relative to
`app/src/main/java/com/nuvio/tv/`.

## 1. The settings menu

### Files that matter

| File | Role |
| --- | --- |
| `ui/screens/settings/SettingsCatalog.kt` | The menu itself: `SettingsRailGroup`, `SettingsCategory`, `MENU`, `ESSENTIAL_MENU`, `visibleSettingsCategories()`, `reachableSettingsPages()` |
| `ui/screens/settings/SettingsMenuPages.kt` | `SettingsCategory.menuEntry(section, isEssentialMode)` — which menu entry a page belongs to |
| `ui/screens/settings/SettingsScreen.kt` | Rendering: the rail + detail pane, `settingsSectionSpec()` (title/icon per entry), the big `when` that picks each page composable |
| `ui/screens/settings/SettingsSearch.kt` | `menuTitle()` (what the rail calls an entry), search indexing |
| `ui/navigation/NuvioNavHost.kt` | The `settings` route; `SETTINGS_START_PAGE` argument lets another screen deep-link into a page |

### The two menus

There is no visual "rail group" column — `SettingsRailGroup` (FIND, YOU, LOOK, WATCH, SERVICES,
SYSTEM) is metadata attached to every `SettingsCategory`. The menu is a flat list, ordered
differently per experience mode:

- **Advanced menu** — `private val MENU` in `SettingsCatalog.kt`. Current order:

  ```
  Search · Account · Appearance · Layout · Content discovery · Playback ·
  IPTV · Sports · Sound · Subtitles · Picture · Scout · Tracking · Launcher ·
  Help · Debug
  ```

- **Essential menu** — `ESSENTIAL_MENU`, derived, not listed:

  ```kotlin
  private val ESSENTIAL_MENU =
      SettingsCategory.entries.filter { it.ordinal < SettingsCategory.EXPERIENCE.ordinal }
  ```

  **Gotcha:** the essential menu is computed from enum *ordinals*. Reordering or inserting
  values in `SettingsCategory` silently changes what essential users see. Ordinals 0–17
  (SEARCH through DEBUG) are in; `EXPERIENCE`(18) itself and everything after it — SOUND,
  SUBTITLES, PICTURE, HELP — are not. The essential menu therefore keeps the `ADVANCED` entry
  (ordinal 13), which is the "Switch to Advanced" page: that's how essential users get back.
  Essential mode has **no Help entry**.

### Filtering rules (`visibleSettingsCategories`)

After picking the menu, each entry is filtered by:

- `EXPERIENCE` — never shown (unconditional; it's the mode picker screen itself).
- `ACCOUNT`, `PROFILES`, `BACKUP` — primary profile only.
- `DEBUG` — debug build **and** not essential mode.
- `SCOUT` — only when `ScoutFeature.available`.
- `REPORT` — only when `IssueReports.available`.

### Entries vs. pages (`menuEntry`)

A **menu entry** is a rail item; a **page** can be a standalone entry or open *from a row*
on another page. `SettingsCategory.menuEntry(section, isEssentialMode)` maps a page to its
entry (advanced mode only; essential keeps `this`):

| Page | Entry it folds into |
| --- | --- |
| `MY_ACCOUNT`, `PROFILES`, `BACKUP` | `ACCOUNT` |
| `SOURCE_CHOICE`, `TORRENTS`, `SOURCE_CARDS` | `CONTENT_DISCOVERY` |
| `INTEGRATION` | `TRACKING` / `PLAYBACK` / `CONTENT_DISCOVERY` depending on the section being viewed |
| `ADVANCED`, `REPORT`, `ABOUT` | `HELP` |
| anything else | itself |

Two invariants the tests enforce (see §4):

1. **Fixed point:** every `MENU` item must satisfy `it.menuEntry(null, false) == it` — a menu
   entry can't fold into another entry. (This is why `ADVANCED` could *not* simply be added to
   `MENU` while it still folds into `HELP`; see commit history `9cd477204` → revert `957359152`.)
2. **Reachability:** `reachableSettingsPages()` — every page must be reachable either as a menu
   item or via a row on a reachable page (`SettingsMenuPagesTest`: "every page belongs to an
   entry of the menu").

### Rendering (`SettingsScreen.kt`)

- `settingsSectionSpec(category)` gives each entry its title (`category.menuTitle(isEssentialMode)`,
  overridden in `SettingsSearch.kt`), icon, and `SettingsSectionDestination` (`Inline` vs
  `External`).
- The screen keeps `selectedCategory`, a per-category `FocusRequester` map
  (`contentFocusRequesters`), and renders the selected page through a big `when (category)`.
- Deep link: navigate to `Screen.Settings` with the `SETTINGS_START_PAGE` argument (a
  `SettingsCategory.name`) to open a specific page (used by `PlaybackAvailabilityProvider.onOpenServers`,
  which lands on Content discovery).

### Adding a new top-level settings page — checklist

1. Add the value to `SettingsCategory` (ordinal position matters for the essential menu).
2. Add it to `MENU` in `SettingsCatalog.kt` in the desired order.
3. Add a `settingsSectionSpec` branch in `SettingsScreen.kt` (title/icon/destination).
4. Add a render branch in the page `when` + a `FocusRequester` in `contentFocusRequesters`.
5. Make sure every settings *row* on the new page is in the search index —
   `SettingsSearchCoverageTest` fails otherwise.
6. Update `SettingsCatalogTest` / `SettingsMenuPagesTest` expectations (menu order lists are
   asserted literally).

## 2. IPTV (Live TV)

### Settings entry

- `SettingsCategory.IPTV` → `settingsSectionSpec` title `R.string.tv_nav_live`, icon
  `Icons.Default.LiveTv`, `Inline` destination (`SettingsScreen.kt`).
- Renders `LiveTvSettingsContent(page = LiveTvPage.HUB, …)` (`SettingsScreen.kt`).
- In **both** menus: IPTV is listed explicitly in `MENU`, and its ordinal is below
  `EXPERIENCE`, so essential users see it too. (It was missing from `MENU` until commit
  `ffbffb49c`.)

### `ui/screens/settings/LiveTvSettingsContent.kt`

One composable serves several "pages" via the `page` parameter (`LiveTvPage` enum in the same
file): `ALL`, `HUB` (the settings-menu variant), and the tabbed pages `MAIN` ("Setup"),
`GUIDE`, `PLAYBACK`, `ON_DEMAND`, `INTEGRATION`, `TVHEADEND` (`LIVE_TABS`). `show(p)` gates
each block. Content is a list of collapsible `SettingsGroupCard` sections with stable item
keys:

- `sources` — **Playlists & Guides** (add M3U / Stalker / Xtream / add-on / EPG, update now)
- `channels` — **Channels** (name cleanup, …)
- `groups` — **Groups & Channel Order** — *collapsed by default*. Contains:
  - *Built-In Groups*: Show Favorites, Show Recently Watched, Show All Channels
  - *The List*: Group by Playlist, Show Channel Counts, Group Order, Channel Order
- `on_demand`, `layout` (guide look), `watching` (playback), `picture`, `listings`, …

Labels/subtitles are hardcoded in the composable, **not** in `strings.xml`.

### Settings model & persistence

- `livetv/model/LiveTvModels.kt` — `LiveTvSettings` data class (all defaults live here), plus
  the special group ids: `ChannelGroup.ALL = "__all__"`, `FAVORITES = "__fav__"`,
  `RECENT = "__recent__"`, `SEARCH = "__search__"`, `CUSTOM_PREFIX = "custom:"`.
- `livetv/data/LiveTvPreferences.kt` — DataStore mapping (`Keys`, read, write). Adding a
  setting = field in `LiveTvSettings` + key + read + write lines.
- View model: `livetv/ui/LiveTvViewModel.kt` (`settings`, `uiState`, `defaultGroupId =
  ChannelGroup.ALL`, `selectGroup`, `highlightPlaylist`/`selectPlaylist`, `awaitGroups`).

### The guide screen (`livetv/ui/LiveTvGuideScreen.kt`, route `livetv`)

- Columns: channel grid + group list (`GroupColumn`). **The playlist selector column was
  removed** (commit `492827d15`): the guide always runs as "All playlists", and it opens on the
  All channels group by default (`defaultGroupId`). Pressing Left on the groups column opens
  the app sidebar.
- `selectPlaylist` never filtered channels — it only jumped to a playlist's first group.
- `onOpenSettings` from the guide is currently a no-op ("Live TV settings screen not ported
  yet" — `NuvioNavHost.kt`); settings are reached through the settings menu, not the guide.

## 3. Sport Hub

### Settings entry

- `SettingsCategory.SPORTS` → `settingsSectionSpec` title `R.string.tv_nav_sports`, icon
  `Icons.Default.EmojiEvents`, `Inline` (`SettingsScreen.kt`). Listed in `MENU` since
  `ffbffb49c`; ordinal below `EXPERIENCE`, so it's in the essential menu too.
- Renders `SportsSettingsContent` (`ui/screens/settings/SportsSettingsContent.kt`):
  "Your Teams" (teams/leagues/words followed), region & league visibility, network/event
  channel mapping, blocked channels. Rows hand off to the hub via
  `SportsLaunch.openArrange()` / `onOpenTeams`.

### The Sport Hub screen (`livetv/sports/SportsScreen.kt`)

- Routes: `Screen.Sports` (`livetv/sports`) and `Screen.CalendarGame`, both rendered by the
  same `rootComposable` in `NuvioNavHost.kt`.
- `showHub: Boolean = false` parameter (ported from Nuvio-ReSeq) plus a `LaunchedEffect`
  reset — controls whether the hub landing is shown.
- `SportsLaunch` (object in `SportsScreen.kt`) is the cross-screen handoff: `openPicker()`,
  `openArrange()`, `openEvent(id)` with `take…` one-shot consumers. The Sports settings page
  calls `SportsLaunch.openArrange()` from its follow-management rows.
- Entry points: home Live TV rows (`livetv/home/LiveTvLauncherRows.kt`), `SportsHost.kt`,
  and the sidebar (`MainActivity.kt`). From the hub: `onOpenLive` / `onOpenGuide` navigate to
  the `livetv` route; `onReturnToSports` pops back to `Screen.Sports`.

## 4. Tests that police this structure

| Test | Enforces |
| --- | --- |
| `SettingsCatalogTest` | Menu contents/order per mode & profile; visibility filters |
| `SettingsMenuPagesTest` | Every page belongs to a menu entry; `menuEntry` fixed-point invariant |
| `SettingsSearchTest` / `SettingsSearchShelfTest` / `SettingsSearchWordsTest` | Search behavior |
| `SettingsSearchCoverageTest` | **Every settings row is findable by settings search** — adding rows without indexing them fails here |

Known pre-existing failures as of `e88acbe15` (not caused by the menu work):
`SettingsSearchCoverageTest` (7 launcher rows missing from the search index) and
4× `ThemeSettingsViewModelTest` (supporter/theme entitlement).

## 5. Recent commits worth knowing

| Commit | What |
| --- | --- |
| `60521beb7` | Sports cluster port from Nuvio-ReSeq; guide `showGuide` fix; playlist-selector setting (setting later removed) |
| `ffbffb49c` | Added `IPTV` + `SPORTS` to `MENU` (they were implemented but never listed) |
| `e88acbe15` | Added `LAUNCHER` to `MENU`; fixed the long-red `SettingsMenuPagesTest` |
| `9cd477204` → `957359152` | `ADVANCED` as a first-class menu entry, added then **reverted** — it stays a page under Help; the mode switch lives on the Help page ("Advanced settings" link) |
| `492827d15` | Removed the guide's playlist selector column + its `showPlaylistSelector` setting/prefs key/toggle |