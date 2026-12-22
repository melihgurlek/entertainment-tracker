# v1 spec

**The bar:** open the app, see what you're watching, mark the next episode with one tap.

## Screens

Two tabs, plus search and a title page.

1. **Continue:** one show at a time. First is the show you watched last, or whose next episode came out last. The poster is a ticket: tap the stub
   to tear it off and mark the episode, with undo. Swipe, or tap a small poster, to switch show. The app
   opens here, or on Library when nothing is in progress.
2. **Library:** poster grid with Watching / Watchlist / Finished / Dropped, and one filter: all, movies,
   shows, anime. Watching is in three groups: Ready to watch (Continue's order), Coming up (soonest first,
   with the day), and Caught up (no date yet). The other tabs put the latest first. No episode labels.
3. **Search:** one box for everything. Your own titles come first, offline too, then TMDB. A result has one button, Add. Open it to mark episodes or a
   movie watched.
4. **Title page:** poster, short facts, the same stub, every season as a tab, episodes, one button
   for the rest of a season, optional rating. A menu holds private note, move to Watchlist, drop and remove.

Settings holds only export, import and the TMDB credit.

## Rules

- Marking an episode watched starts the show automatically.
- Every aired episode watched and the show has ended: Finished. Still running: it leaves Continue and
  returns when a new episode airs.
- Tapping a later episode marks everything up to it. Tapping a watched one asks: unmark only this one,
  or go back to it. Nothing unmarks several episodes without asking.
- The next episode is the one after the furthest watched, so a single unmarked old episode doesn't pull
  the show back.
- The order of Continue is set when it's opened and never changes under a thumb. A backlog doesn't jump
  forward every week, because its next episode came out long ago.
- Taps are ignored while a stub is falling, so a double tap can't mark two episodes.
- Specials (season 0) are the last entry in the season picker and don't count toward progress. Tapping one
  marks only that one, never the ones before it.
- Removing a title that has watched episodes asks first and says how many would be lost.
- Undo reverts only what that action changed, never a rating or note added since. If the show had left
  Continue, Undo brings it back into view.
- Any season can be opened at any time. Marking a later season marks the ones before it too, and the button
  then says "Mark up to here".
- Import adds to what is on the phone and never removes anything. Where both have a title, the one used last
  decides its list, rating and note. A file that can't be read changes nothing.
- Unaired episodes and unreleased movies can't be marked watched. A movie without a date can.
- Watchlist is grouped like Watching when something in it isn't out yet. What has come out since it was added
  moves to the front.
- The description shows until a title is started, then "Last watched" takes over.
- A watched date shows only for a mark made on its own, on a title already in the app. Marking many at once, or
  marking while adding, is catching up on the past, and today's date would be false. The app never asks for a date.
- Rating is never forced and never interrupts. Finishing a show offers Rate next to Undo, and Finished shows the
  rating under a poster that has one.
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

- `Title`: source, sourceId, kind (movie/show), isAnime, name, year, release date, description, poster path, status, fetchedAt
- `Episode`: titleId, TMDB episode id, season, number, name, airDate
- `Entry`: titleId, listing (watchlist/watching/dropped), rating?, note?, addedAt, activeAt. Finished and
  caught up are worked out from the watches, never stored.
- `Watch`: titleId, episode id + season + number (null for a movie), watchedAt

`Title` and `Episode` are a replaceable cache. `Entry` and `Watch` are the user's data, and a metadata
refresh never deletes them. If TMDB gives an episode a new id, its watch follows by season and number. `source` and `kind` are the only allowance for books. `isAnime` is the
Animation genre plus Japanese origin.

TMDB's terms forbid caching for more than 6 months: shows in Watching refresh daily and finished shows weekly, when the app is opened; everything else
well before that limit. The TMDB credit is required.
