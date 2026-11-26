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

No `java` is on PATH in this environment. Use the nix JDK 21:

```bash
export JAVA_HOME=/nix/store/74icc1j3bvsjqs51mih1qh9gafawpdq2-openjdk-21.0.13.0.2+1
export PATH="$JAVA_HOME/bin:$PATH"
export GRADLE_OPTS="-Dorg.gradle.daemon=false"
./gradlew :app:testDebugUnitTest    # unit tests
./gradlew :app:assembleDebug        # debug APK -> app/build/outputs/apk/debug/app-debug.apk
./gradlew :app:installDebug         # install to a connected device (adb)
```

Gradle 9.5.0 · AGP 9.3.1 · compileSdk 37 (AGP auto-provisions the platform) · minSdk 24 ·
targetSdk 36. Android SDK at `/home/pablo/Android/Sdk`.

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
Users get/subscribe a key at https://prim.iledefrance-mobilites.fr (*Navitia general v2* and
*stop-monitoring*).

## Data sources & quirks

Two feeds, both authenticated with the `apikey` header:

- **Navitia general v2** — `…/marketplace/v2/navitia/` (the base is already the `idfm` region root;
  **no** `coverage/…` segment). `places` for search; `stop_areas/{id}/stop_schedules` for boards.
- **SIRI Lite stop-monitoring** — `…/marketplace/stop-monitoring?MonitoringRef=STIF:StopArea:SP:{num}:`.

Non-obvious behaviour verified against the live API:

- **Buses have no realtime in Navitia** (only `base_schedule`/`adapted_schedule`). Live bus
  countdowns come from **SIRI**, joined to Navitia by line C-code (SIRI `LineRef="STIF:Line::C01145:"`
  ↔ Navitia `links[type=line].id="line:IDFM:C01145"`), then by fuzzy destination match. SIRI times are
  UTC → convert to `Europe/Paris`. Rail (RER/metro/tram) uses Navitia realtime and is accurate.
- **Per-passage terminus**: a board can mix terminuses in one direction. Each `date_times[]` has a
  `links` `rel=terminus` (→ response `terminus[]` id→name) plus `type=notes` (→ `notes[]` headsign
  override). We show the destination per departure **only when a board mixes terminuses**.
- **`stop_schedules` default `count=10`** returns only buses at multi-mode hubs — always pass
  `count=100` (the max) so metro/RER/tram appear.
- **Search limitation**: Navitia autocomplete does not index bus **quays (stop_points)** as
  searchable stations; reach them via the parent stop_area.

The pure mapping (`buildStationBoard`, SIRI parsing, terminus resolution, fuzzy matching) lives in
`data/TransitRepository.kt` and is unit-tested with no Android deps
(`app/src/test/.../data/`). Add tests there when changing board logic.

## Layout

```
data/remote/   Retrofit services (NavitiaService, SiriService) + DTOs + ApiKeyInterceptor
data/local/    Room: FavoriteLine entity/DAO, AppDatabase (line-level favourites)
data/          TransitRepository (board building), FavoritesRepository
domain/        Models (Station, LineRef, Departure, DirectionBoard, StationBoard), Modes helpers
di/            AppContainer — manual DI held by HorairesApp
ui/            Compose screens (setup, home, search, detail) + ViewModels, theme, components, format
widget/        Glance FavoritesWidget (refreshes only on the ↻ button, never automatically)
```

## Conventions

- Favourites are **per line+direction**, not per station; only favourited lines show on Home/widget.
- The widget must **never auto-refresh** — only the in-widget ↻ button (`updatePeriodMillis=0`).
- Match surrounding style: 4-space indent, trailing commas, `runCatching` for network calls with a
  `Log.e("Horaires", …)` on failure.
- UI strings are French and go through `strings.xml` (`stringResource(R.string.…)`).

## Housekeeping

Don't commit build artifacts (`app/release/`, `/build`) or IDE files (`.idea/…`). `local.properties`
is git-ignored. Never hardcode an API key. Commit only when asked; the user pushes manually.
