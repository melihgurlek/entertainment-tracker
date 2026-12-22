<p align="center">
  <img src="docs/logo.svg" width="88" height="88" alt="" />
</p>

<h1 align="center">Stub</h1>

<p align="center">
  <b>Tear off a stub, and the episode is watched.</b><br />
  An Android app for keeping track of movies, shows and anime. No account, no feed, no ads.
</p>

<p align="center">
  <img src="docs/screenshots/tear.webp" width="250" alt="Tapping the ticket stub: Episode 11 tears off and falls, and Episode 12 is already underneath" />
  &nbsp;&nbsp;
  <img src="docs/screenshots/title.webp" width="250" alt="A show's page: poster, rating, the next episode and the list of episodes" />
  &nbsp;&nbsp;
  <img src="docs/screenshots/library.webp" width="250" alt="Library: the shows that have an episode to watch" />
</p>

## Why Stub

Most trackers want to be a social network. This one answers a single question: *what was I watching,
and which episode is next?*

- **One tap.** The app opens on what you're watching. Tap the stub and the episode is marked. Undo is right there.
- **It knows where you are.** Tap the last episode you saw and everything before it is marked too, or mark a
  whole season at once.
- **Your data stays with you.** It lives on your phone and works offline. Export it to a file whenever you like.
- **The poster sets the colour.** Every show gets its own.

## What it does

- **Continue:** the shows with an episode waiting, most recent first.
- **Library:** what's ready to watch, what's coming and on which day, your watchlist, and what you finished or dropped.
- **Search:** your own titles first, even offline, then everything on TMDB. "gıbı" finds *Gibi*.
- **Release dates:** something that isn't out yet says when it will be, and can't be marked by accident.
- **Watched dates:** when you saw an episode. Left out when you were catching up on the past, because the date would be wrong.
- **Ratings and private notes,** if you want them. It never asks.
- **Anime that makes sense:** one entry per show, and the episode numbers people use (One Piece 1156, not S23 E1156).

It leaves out feeds, recommendations, streaks, stats and notifications on purpose.
The full list and the reasons are in [the spec](docs/spec.md).

## Build it

There's no download, because the app needs a TMDB key and the one it's built with ends up inside the APK. Building
your own takes a few minutes:

1. Get a free API key from [TMDB](https://www.themoviedb.org/settings/api).
2. Install the Android SDK, and put both in `local.properties` in the project folder:
   ```properties
   sdk.dir=/path/to/Android/Sdk
   tmdb.key=your_key
   ```
3. Plug in a phone with USB debugging on, and run:
   ```sh
   ./gradlew :app:assembleRelease
   adb install app/build/outputs/apk/release/app-release.apk
   ```

It needs Android 8 or newer. Without a release key of your own, the build is signed with your debug key.

## How it's made

Kotlin and Jetpack Compose, with Room for storage. The rules about what comes next, what counts as finished and
how episodes are numbered are in `core`, which is plain Kotlin with its own tests.

```sh
./gradlew :core:test :app:testDebugUnitTest
```

The app was built with Claude Code. The [log](docs/status.md) has every decision, including the design that was
thrown away, and the [design notes](docs/design.md) explain the one that stayed.

## Credits

This product uses TMDB and the TMDB APIs but is not endorsed, certified, or otherwise approved by TMDB. Posters
belong to their owners.

The typeface is [Schibsted Grotesk](https://github.com/schibsted/schibsted-grotesk), under the
[SIL Open Font License](app/src/main/assets/licenses/SchibstedGrotesk-OFL.txt).
