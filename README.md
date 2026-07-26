# Horaires Transports

Android app for Île-de-France public transport schedules, in the spirit of *Bonjour RATP*.

- 🔎 **Search** any stop — metro, RER, Transilien, tram, bus (and Noctilien).
- ⏱️ **Next departures** in real time, grouped by line and direction.
- 🌙 **First & last service of the day** highlighted per line/direction (e.g. last metro ≈ 00h47),
  computed from the theoretical timetable — no hard-coded times.
- ⭐ **Favorites** shown on the home screen with their next passages.
- 🧩 **Home-screen widget** listing your favorite stations and their next departures.

## Where to put the API key (required)

The app talks to **Île-de-France Mobilités PRIM** and needs a personal API key.

1. Create a free account at **https://prim.iledefrance-mobilites.fr**.
2. Go to your profile → **« Mes jetons d'authentification »** and create/copy your API key.
3. Subscribe that key to the datasets used here (in the PRIM catalogue → *Souscrire*):
   - **Calculateur Île-de-France Mobilités – Navitia general (v2)** — search + timetables.
   - *(optional, for later)* the real-time *Next Departures / SIRI Lite stop-monitoring* API.
4. Paste the key into **`local.properties`** at the project root (this file is git-ignored):

   ```properties
   PRIM_API_KEY=your_key_here
   ```

   Alternatively, set an environment variable `PRIM_API_KEY` before building.

5. Rebuild. The key is read in `app/build.gradle.kts` and exposed as
   `BuildConfig.PRIM_API_KEY`, then attached to every request via the `apikey` HTTP header
   (`data/remote/ApiKeyInterceptor.kt`). If the key is missing, the app runs but shows a
   "clé API manquante" message instead of schedules.

## Build & run

```bash
./gradlew assembleDebug        # build the debug APK
./gradlew testDebugUnitTest    # run unit tests (first/last logic, no key needed)
./gradlew installDebug         # install on a connected device/emulator
```

Requires JDK 17+ and the Android SDK (compileSdk 37, minSdk 24).

## How schedules & first/last are computed

The IDFM Navitia endpoint `stop_areas/{id}/stop_schedules` is called twice per station
(`data/TransitRepository.kt`):

- `data_freshness=realtime` over the next ~2 h → the **live next passages** shown on screen.
  Navitia's `display_informations` also carries each line's code, colour and direction, which is
  what lets the app draw proper line badges.
- `data_freshness=base_schedule` over the **service day** (anchored at 03:00, so trains running
  past midnight stay attached to the correct day) → the earliest/latest passage per
  (line, direction) = **first / last of day**. A live departure whose scheduled time matches the
  day's last passage is flagged « Dernier » (and « Premier » for the first).

> **Note on real time:** the live source is Navitia's realtime freshness rather than the separate
> SIRI Lite *stop-monitoring* feed. Navitia returns realtime times **and** the line
> colour/code/direction needed for the UI in a single call, whereas SIRI would require a separate
> line referential to render badges. The `apikey` header and base URLs make adding SIRI later
> straightforward. See `data/remote/NavitiaService.kt`.

## Project structure

```
data/remote/   Retrofit NavitiaService + DTOs + ApiKeyInterceptor
data/local/    Room favorites (entity / DAO / database)
data/          TransitRepository (search, board, first/last) + FavoritesRepository
domain/        Models, transport-mode & colour mapping
di/            AppContainer (manual DI, held by HorairesApp)
ui/            Compose screens (Home, Search, Detail) + ViewModels + theme + navigation
widget/        Glance FavoritesWidget + receiver + WorkManager refresh
```
