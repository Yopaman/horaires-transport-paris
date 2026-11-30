# CLAUDE.md

Guidance for working in this repository.

## What this app is

**Horaires Transports** — an Android app reproducing core *Bonjour RATP* functionality for
Île-de-France: search a stop (metro, RER, Transilien, tram, bus, Noctilien), see the next
departures per line/direction, favourite individual **lines** so they show on the home page and a
home-screen widget, and highlight the **first and last service of the day** per direction.

Package: `town.pablo.horaires_transports`. Single `:app` module. Jetpack Compose + Material 3, MVVM
(ViewModel + StateFlow), manual DI, Room for favourites, Glance for the widget.

## Build & test

No `java` or Android SDK is installed globally. Use the **nix flake** dev shells (JDK 21 + Android
SDK from nixpkgs `androidenv`; the shell sets `ANDROID_HOME` and points AGP at the nix `aapt2`,
since the Maven one won't run on NixOS):

```bash
nix develop --command ./gradlew :app:testDebugUnitTest   # unit tests
nix develop --command ./gradlew :app:assembleDebug       # debug APK -> app/build/outputs/apk/debug/
nix develop .#emulator                                   # same + emulator & android-37.0 x86_64 image
```

The SDK is read-only in the nix store, so AGP can't auto-download platforms/build-tools: when
bumping `compileSdk` or build-tools, update `platformVersions`/`buildToolsVersions` in `flake.nix`.
Headless emulator (KVM available): `avdmanager create avd -n test -k
"system-images;android-37.0;google_apis;x86_64"` then `emulator -avd test -no-window -gpu
swiftshader_indirect` (set `ANDROID_AVD_HOME`/`ANDROID_USER_HOME` to a writable dir).

Gradle 9.5.0 · AGP 9.3.1 · compileSdk 37.1 (`release(37) { minorApiLevel = 1 }`, required by the
Compose BOM 2026.11.01) · minSdk 24 · targetSdk 36.

### AGP 9 built-in Kotlin (important)

AGP 9.3.1 ships **built-in Kotlin**, which breaks the usual Compose setup:

- Do **not** apply `org.jetbrains.kotlin.android` — it fails with "extension 'kotlin' already
  registered". The `kotlin { compilerOptions { … } }` DSL still works.
- Still apply `org.jetbrains.kotlin.plugin.compose`, `…plugin.serialization`, and
  `com.google.devtools.ksp`.
- KSP needs `android.disallowKotlinSourceSets=false` in `gradle.properties`.
- minSdk 24 + `java.time` needs core-library desugaring (already enabled).
- The XML theme `Theme.Material3.DayNight.NoActionBar` needs the `com.google.android.material`
  dependency even in a Compose app.

## API key

The app uses the **IDFM PRIM** API with a key **each user enters at runtime** — nothing is baked
into the APK. On first launch (no stored key) `AppNavHost` opens `ui/setup/ApiKeyScreen`; the key
can be changed later from the ⚙ action on Home. The key is checked with a 1-result `places` call
(rejected only on 401/403; offline → saved unverified), stored in private SharedPreferences by
`data/ApiKeyStore`, and read **per request** by `ApiKeyInterceptor` (redacted from HTTP logs).
Users create a key at https://prim.iledefrance-mobilites.fr (account → "Mes jetons
d'authentification"); no per-API subscription is needed.

## Data sources & quirks

Three feeds, all authenticated with the `apikey` header:

- **Navitia general v2** — `…/marketplace/v2/navitia/` (the base is already the `idfm` region root;
  **no** `coverage/…` segment). `places` for search; `stop_areas/{id}/stop_schedules` for boards.
- **SIRI Lite stop-monitoring** — `…/marketplace/stop-monitoring?MonitoringRef=STIF:StopArea:SP:{num}:`.
- **Disruptions bulk** — `…/marketplace/disruptions_bulk/disruptions/v2`: every current *and planned*
  disruption (~1 MB, mostly buses) with `lines[].impactedObjects` (type line / stop_point / network →
  `disruptionIds`). Drives the "Trafic" tab (`TrafficRepository`, cached 60 s, shared with the line
  screen). The line list per mode comes from Navitia `physical_modes/{id}/lines` (the bulk only lists
  disrupted lines).

Non-obvious behaviour verified against the live API:

- **Buses have no realtime in Navitia** (only `base_schedule`/`adapted_schedule`). Live bus
  countdowns come from **SIRI**, joined to Navitia by line C-code (SIRI `LineRef="STIF:Line::C01145:"`
  ↔ Navitia `links[type=line].id="line:IDFM:C01145"`), then by fuzzy destination match. SIRI times are
  UTC → convert to `Europe/Paris`. Rail (RER/metro/tram) uses Navitia realtime and is accurate.
- **Per-passage terminus**: a board can mix terminuses in one direction. Each `date_times[]` has a
  `links` `rel=terminus` (→ response `terminus[]` id→name) plus `type=notes` (→ `notes[]` headsign
  override). We show the destination per departure **only when a board mixes terminuses**.
- **`stop_schedules` default `count=10`** returns only buses at multi-mode hubs — always pass
  `count=100` (the max) **and page** with `start_page`: Gare de Lyon has 155 schedules, and the
  63/24/87/91 are only on page 2 (`allStopSchedules` merges all pages).
- **Several bus stops per stop_area**: one line+direction can stop at two physical stops of a
  station ~2 min apart (116 at Val de Fontenay: "RER" and "Louison Bobet"). Merging them doubled
  every bus, so bus boards are split per stop **place** (`netex_monomodal_stopplace` code on the
  stop_point), not per name — names lie (the 63's quay "Gare de Lyon" belongs to the "Gare de Lyon -
  Maison de la RATP" stop place). Rail platforms stay merged. SIRI passages are placed by quay
  (`MonitoringRef` `STIF:StopPoint:Q:{n}:` ↔ `stop_point:IDFM:{n}`) before destination matching.
  Favourites key on line|direction|stopKey; pre-v3 rows (empty stopKey) fall back in
  `FavoritesRepository.matchBoards`.
- **Search**: `places` doesn't index individual stops (stop_points); `pt_objects?type[]=stop_point`
  does. Stop hits open the parent stop_area filtered to that stop place (`stop` nav argument).
- **Traffic status**: a disruption is current when `now` (Paris time) falls in one of its
  `applicationPeriods`; ended ones are dropped. `BLOQUANTE` on **stops only** (e.g. "Saint-Michel
  non desservi" on metro 4) must not paint the whole line as interrupted: stop-only works → works,
  other stop-only → disrupted (`Disruption.lineStatus`). Messages are HTML (`AnnotatedString.fromHtml`).

The pure mapping (`buildStationBoard`, SIRI parsing, terminus resolution, fuzzy matching) lives in
`data/TransitRepository.kt` and is unit-tested with no Android deps
(`app/src/test/.../data/`). Add tests there when changing board logic. `LiveApiTest` hits the real
API and is skipped unless `PRIM_API_KEY` is set in the environment (never commit a key).

## Layout

```
data/remote/   Retrofit services (NavitiaService, SiriService) + DTOs + ApiKeyInterceptor
data/local/    Room: FavoriteLine entity/DAO, AppDatabase (line-level favourites)
data/          TransitRepository (board building), FavoritesRepository
domain/        Models (Station, LineRef, Departure, DirectionBoard, StationBoard), Modes helpers
di/            AppContainer — manual DI held by HorairesApp
ui/            Compose screens (setup, home, search, detail, traffic) + ViewModels, theme, components, format;
               AppNavHost holds the bottom bar (Accueil / Trafic), shown on top-level routes only
widget/        Glance FavoritesWidget + WidgetRefreshWorker (fetch runs in WorkManager, never on a timer)
```

## Conventions

- Favourites are **per line+direction**, not per station; only favourited lines show on Home/widget.
- The widget must **never auto-refresh** on a timer (`updatePeriodMillis=0`). It fetches on ↻, on
  favourites/API-key change, and on session start without a <60 s snapshot. Fetching goes through
  `WidgetRefreshWorker` (network-constrained WorkManager job), **not** the click's broadcast
  receiver, where OEM battery savers often block network. Data lives in Glance state, not locals.
- Match surrounding style: 4-space indent, trailing commas, `runCatching` for network calls with a
  `Log.e("Horaires", …)` on failure.
- UI strings are French and go through `strings.xml` (`stringResource(R.string.…)`).
- UI follows **Material 3 Expressive** (material3 1.5, `MaterialExpressiveTheme` + expressive motion
  in `ui/theme`). Reuse `ui/components`: content is grouped in tonal cards (`cardColor()`,
  `shapes.extraLarge`) holding segmented rows (`segmentShape` + `segmentColor()`, which is never
  pure black in dark mode); next departure in a filled `WaitPill`; `LoadingIndicator` instead of
  spinners; `IconButton(shapes = IconButtonDefaults.shapes())`. The widget mirrors this with
  rounded `secondaryContainer` station cards.

## Housekeeping

Don't commit build artifacts (`app/release/`, `/build`) or IDE files (`.idea/…`). `local.properties`
is git-ignored. Never hardcode an API key. **Always commit iteratively**: commit each
coherent step as soon as it builds and its tests pass (one feature/fix per commit, conventional
`feat:`/`fix:`/`build:`/`docs:` messages), without waiting to be asked. Never push: the user pushes
manually.
