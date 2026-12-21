# v1 spec

**The bar:** open the app, see what you're watching, mark the next episode with one tap.

## Screens

Two tabs, plus search and a title page.

1. **Continue:** shows in progress, most recently watched first. Poster, next episode, one-tap
   "watched" with undo. The app opens here, or on Library when nothing is in progress.
2. **Library:** poster grid with Watchlist / Finished / Dropped, and one filter: all, movies, shows,
   anime.
3. **Search:** one box for everything. Add to watchlist, start watching, or mark watched from the
   result.
4. **Title page:** poster, short facts, seasons and episodes, "watched up to here", optional rating
   and private note.

Settings holds only export, import and the TMDB credit.

## Rules

- Marking an episode watched starts the show automatically.
- Every aired episode watched and the show has ended: Finished. Still running: it leaves Continue and
  returns when a new episode airs.
- Specials (season 0) are visible but don't count toward progress.
- Unaired episodes can't be marked watched.
- Rating is never forced and never interrupts.
- Everything already added works offline.

## Naming and numbering

- Turkish titles show their original name ("Gibi", not "As If"). Everything else shows the English one.
- Season is shown only when it says something: "S2 E4" normally, "Episode 48" when a show has a single
  season or numbers its episodes straight through (One Piece 1156, not S23 E1156).
- Never compute an episode number from its position. TMDB's own number is used, and it may have gaps.
- A season with no episodes yet is hidden. An episode without a date counts as unaired, except
  specials, which can always be marked.

## Not in v1

Social features, feeds, recommendations, stats, streaks, notifications, cast pages, trailers,
streaming availability, custom lists, widget, sync, importers, books.

## Data

TMDB is the only source. Data lives in Room on the phone.

- `Title`: source, sourceId, kind (movie/show), isAnime, name, year, poster path, status, fetchedAt
- `Episode`: titleId, TMDB episode id, season, number, name, airDate
- `Entry`: titleId, state (watchlist/watching/finished/dropped), rating?, note?, dates, updatedAt
- `Watch`: titleId, episode id + season + number (null for a movie), watchedAt

`Title` and `Episode` are a replaceable cache. `Entry` and `Watch` are the user's data, and a metadata
refresh never deletes them. `source` and `kind` are the only allowance for books. `isAnime` is the
Animation genre plus Japanese origin.

TMDB's terms forbid caching for more than 6 months: running shows refresh weekly, everything else
well before that limit. The TMDB credit is required.
