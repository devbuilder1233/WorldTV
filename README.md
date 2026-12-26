# WorldTV — live TV for Android TV, worldwide

WorldTV is a lean, remote-first live TV app for Android TV, Google TV and TV boxes.
It streams **real, working public channels from around the world** — thousands of live
broadcasts from news, sport, movies, kids, music, documentary, culture and more, across
~150 countries — using the free, open **[iptv-org](https://github.com/iptv-org)** public
database as its channel guide. No account, no subscription, no bundled playlist to rot.

Built with Kotlin, Jetpack Compose (Material 3) and AndroidX Media3 (ExoPlayer).

## Download

**Latest release: [WorldTV 1.0.3](https://github.com/devbuilder1233/WorldTV/releases/tag/v1.0.3)**

- Direct APK: [`WorldTV-1.0.3.apk`](https://github.com/devbuilder1233/WorldTV/releases/download/v1.0.3/WorldTV-1.0.3.apk)
- All releases: <https://github.com/devbuilder1233/WorldTV/releases>

Install with `adb install -r WorldTV-1.0.3.apk`, or sideload it on the TV with a file manager or
the Downloader app. Requires Android 8.0 (API 26) or newer. This is a debug-signed build.

Version 1.0.3 adds more Pakistani and Indian channels:

- **More Pakistan & India channels** — a set of verified, working public streams is bundled into
  the catalog so silent Pakistani and Indian channels that have no live URL in the iptv-org
  database now play. This includes HD feeds for ARY Qtv and a handful of Pakistani and Indian
  regional news / general-interest channels.

Version 1.0.2 improves stream playback:

- **High-quality sources first** — each channel's streams are ranked 1080p > 1080i > 720p > 576p >
  … > unlabelled, with HLS/DASH preferred over progressive files and HTTPS over HTTP at the same
  resolution, so a channel with an HD feed starts in HD instead of a low-bitrate mirror.
- **Extension-less streams fixed** — URLs without `.m3u8`/`.mpd` (HLS behind redirects or
  query-only endpoints) are retried as HLS when the progressive attempt fails.
- **Stalled streams no longer hang** — a source that does not become ready within 12 s (or
  stalls mid-playback) is skipped automatically in favour of the next backup; a single-source
  channel times out to the error card after 30 s with Retry.
- **Faster zapping** — the player remembers the best source that actually worked for each
  channel this session, so returning to a channel skips its dead sources.

Version 1.0.1 fixed the guide getting stuck on the loading screen: the catalog build now takes
seconds instead of minutes (precompiled regexes, precomputed sort keys), guide downloads have a
hard 60 s timeout so a stalled connection can't hang loading, and the loading screen reports each
stage it is on.

## Features

- **Home** — rotating "Featured" hero banner with hand-picked global broadcasters, then
  rows for *Continue watching*, *Your favorites*, top categories and top countries.
- **Countries** — browse every country with live channels, flag first, channel counts included.
- **Categories** — News, Sports, Movies, Entertainment, Kids, Music, Documentary, Series,
  Comedy, Animation, Culture, Lifestyle, Science, Travel, Cooking, Education, Business,
  Weather, Auto, Family, Outdoor and more, plus *All channels*.
- **Search** — search by channel name, alternate name, country or category (accent- and
  case-insensitive, multi-word). Typed entirely with the remote through a built-in on-screen
  TV keyboard, so no device IME is needed.
- **Favorites** — star channels from the in-player channel menu (`★` badge everywhere).
- **Settings** — hide adult content (on by default), manual guide refresh, clear logo cache,
  clear recently watched, library stats and credits.
- **Player** — full-screen playback with:
  - ▲/▼ or CH+/CH− channel surfing across the list you came from,
  - channel menu with live sidebar list, Favorite toggle and a **Next source** button,
  - **high-quality sources first** — each channel's streams are ranked by resolution (1080p >
    1080i > 720p > … > unlabelled), then HLS/DASH over progressive, then HTTPS over HTTP,
  - **automatic backup sources** — each channel carries all of its public streams, best
    quality first; if one dies, stalls for 12 s, or fails to parse, WorldTV moves on to the next,
  - **format fallback** — extension-less URLs (HLS behind redirects, query-only endpoints) are
    retried as HLS when the progressive attempt fails,
  - per-stream `Referer` / `Origin` / `User-Agent` headers (many public CDNs require them),
  - HLS (`.m3u8`) and DASH (`.mpd`) support, plus progressive streams, over OkHttp,
  - remembers the best working source per channel for the session, so returning to a channel
    skips dead feeds,
  - clear "Channel unavailable" card with **Try again / Next / Previous** when every source fails,
  - keeps the screen on and pauses playback while the app is in the background,
  - remembers what you were watching and puts focus right back on it when you return.
- **Guide data** — the iptv-org tables (~20 MB of text: channels, streams, countries,
  categories, logos) are downloaded once, streamed through `android.util.JsonReader`,
  joined and compacted into an in-memory catalog (closed channels, dead links and channels
  without an `http(s)` stream are dropped). Cached on device for 24 h, refreshed automatically
  once a day, and reused offline when the network is down.
- **Resilient UI** — real channel logos with a colored monogram fallback when an image is
  missing or fails; every screen is fully D-pad focus driven with focus zoom, borders and
  automatic focus restoration.

## Remote controls

| Context | Key | Action |
| --- | --- | --- |
| Anywhere | ▲ ▼ ◀ ▶ | Move focus |
| Anywhere | OK / Enter | Select / play / open |
| Lists, tabs | Back | Return to previous screen / tab |
| Player | ▲ / ▼ (or CH+ / CH−) | Next / previous channel in the current list |
| Player | OK, Menu or ◀ | Open the channel menu (sidebar list, ★ Favorite, ⟳ Next source) |
| Player, menu open | ▲ ▼ | Browse channels, OK tunes to the highlighted channel |
| Player, menu open | ◀ / ▶ | Move between action buttons and the sidebar |
| Player | Play / Pause keys | Pause / resume |
| Player | Back | Close menu, or leave the player |

## Building

Requirements: Android Studio (Ladybug or newer) **or** just a JDK 17+ and the Android SDK
(platform 35). The Gradle wrapper pins Gradle 9.6.0 and AGP 9.5.1 (built-in Kotlin).

```bash
# from the WorldTV folder
./gradlew assembleDebug           # build the APK
./gradlew testDebugUnitTest       # run the catalog unit tests
adb install -r app/build/outputs/apk/debug/app-debug.apk
adb shell am start -n com.worldtv.app/.MainActivity
```

The APK is written to `app/build/outputs/apk/debug/app-debug.apk`.
The easiest alternative is simply opening the `WorldTV` folder in Android Studio and
pressing **Run** with an Android TV emulator or a connected TV / box selected.

**On your TV:** enable *Developer options → USB debugging* (or network debugging on
Google TV), connect with `adb connect <tv-ip>:5555`, then install with the `adb install`
command above. The app appears in the leanback launcher as **WorldTV**.

- `minSdk 26` (Android 8.0) — works on Android TV 8+, Google TV and Fire TV/boxes.
- `targetSdk 35`, landscape, no touchscreen required, TV banner included.
- Cleartext HTTP is permitted because many public stream URLs are `http://`.

## Project layout

```
app/src/main/java/com/worldtv/app/
  WorldTvApp.kt            Application: shared OkHttpClient, prefs, repository, Coil loader
  MainActivity.kt          Single Activity host
  data/
    Models.kt              StreamSource, Channel, CountryInfo, CategoryInfo, Catalog (+ search/featured)
    ExtraChannels.kt       Bundled verified PK/IN streams, merged into the catalog
    CatalogBuilder.kt      Pure join/filter/sort of the iptv-org tables → Catalog
    IptvApi.kt             Downloads the 5 JSON tables, streaming JsonReader parsers
    StreamFormat.kt        HLS/DASH/progressive URL detection and fallback order
    CatalogRepository.kt   StateFlow: Loading / Ready / Error, 24h cache, stale offline fallback
    Prefs.kt               SharedPreferences: favorites, recents, hide-NSFW
  ui/
    WorldTvRoot.kt         Tab bar, navigation stack, loading + error screens
    HomeScreen.kt          Featured hero, category/country/recents/favorites rows
    ChannelGrid.kt         Shared 6-column channel grid with focus restore
    BrowseScreens.kt       Countries, Categories, Search (+ TvKeyboard dialog), Favorites, Settings
    PlayerScreen.kt        ExoPlayer + TextureView, D-pad handling, channel menu, failover
    Components.kt          ChannelCard, ChannelArt, TvButton, TopTab, Pill, EmptyState, helpers
    TvKeyboard.kt          D-pad on-screen keyboard
    Theme.kt               Dark palette and TV-sized typography
app/src/test/java/com/worldtv/app/CatalogBuilderTest.kt   JUnit tests for the data layer
```

## How it works

1. **Guide download** — on first launch `CatalogRepository` fetches
   `https://iptv-org.github.io/api/{channels,streams,countries,categories,logos}.json` into
   app files with a progress screen. Files are parsed one at a time with a pull parser and
   discarded, so the big JSON never sits whole in memory. Downloads have a 60 s call timeout
   and 20 s read timeout, so a stalled connection surfaces on the error screen with a Retry
   button instead of hanging forever; while the guide is built the loading screen names the
   current stage ("Downloading live streams…", "Reading channels…", "Joining channel guide…").
2. **Catalog build** — `CatalogBuilder` keeps channels that are open and have at least one
   valid `http(s)` stream, attaches every playable source sorted by resolution (progressive
   before interlaced, e.g. 1080p > 1080i > 720p), then HLS > DASH > progressive, then HTTPS
   over HTTP, deduplicates URLs, picks the best logo (in-use raster images, channel logo over
   feed variant, PNG over JPG), and turns title-only "unmapped" streams into searchable web
   channels.
   Search is a simple normalized (lowercase, accent-stripped) token match with ranking:
   exact name → name prefix → name contains → other fields (alt names, country, category).
3. **Playback** — each `StreamSource` becomes a Media3 `MediaSource` built from an
   `OkHttpDataSource.Factory` with `Referer`/`Origin`/`User-Agent` headers, explicit HLS/DASH
   MIME when the URL says so, rendered into a `TextureView`. Extension-less URLs are opened as
   progressive first and retried as HLS on failure. Player errors, premature ends and 12-second
   buffering stalls walk the stream list (a lone remaining source gets 30 s); when it is
   exhausted an error card offers retry, next and previous. The best source that reached READY
   is remembered per channel for the session so zapping back skips dead feeds.
4. **Refresh** — the cache is valid for 24 hours (`updated.txt` stamp). Settings → *Refresh
   channel guide* forces a re-download; if that fails while a cache exists the cached guide
   keeps working and is marked stale. *Clear logo cache* wipes Coil's memory + disk caches.

## Data source & honesty

- All channel names, logos, stream URLs and metadata come from the community-maintained
  **iptv-org** project (<https://github.com/iptv-org/iptv>, CC0 for the lists). WorldTV
  itself hosts no video and stores no channel lists — it only reads what those public
  broadcasters publish on the open web.
- These are **real** live streams, and real internet streams break: channels go offline,
  move to new URLs, or restrict playback to their home country (geo-blocking). WorldTV
  mitigates this with automatic backup sources, manual source switching and one-tap retry,
  but no IPTV app can guarantee every channel plays from every network. The guide updates
  daily so dead links get replaced and new channels appear.
- Adult channels flagged NSFW in the guide are hidden by default; the filter can be
  disabled in Settings.
- Streams that work on a phone or TV are the unencrypted public/HLS streams in the guide.
  DRM-protected pay-TV streams are not included and cannot be played by this app.

## Troubleshooting

- **Guide won't load?** The first launch needs internet to fetch the ~20 MB guide; after that it
  is cached for 24 h. Check the TV's connection and press *Retry*. With `adb` connected,
  `adb logcat -s WorldTVRepo` prints each download's size and timing, the catalog build time,
  and the exact reason for any failure.

## Testing

`app/src/test/java/com/worldtv/app/` covers the pure-Kotlin data layer:
stream join/dedupe/quality ordering (including HLS/HTTPS tie-breaking), stream format
detection and format-fallback lists, header cleanup, NSFW flagging (`is_nsfw` and `xxx`),
logo selection, web-channel creation, country/category counting, sorting, search ranking
and accent/case-insensitivity, visible-count filtering, curated featured selection,
resolution ordering and stream counting.

```bash
./gradlew testDebugUnitTest
```
