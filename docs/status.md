# Status

## Todo

**Phase 0, check the data source (done)**
- [x] Melih: put a TMDB key in `local.properties`
- [x] Check 21 titles on TMDB: seasons, episode numbering, dates, posters
- [x] Decide: TMDB only, or revisit the source for anime

**Phase 1, design (done)**
- [x] Write the v1 spec
- [x] Three visual directions: Continue, Library, Title page
- [x] Compare with mockups from five other AIs, all with real posters (`docs/mockups/compare.html`)
- [x] Melih: narrowed it to A Poster, B Ticket and Lovable
- [x] Combine the three into one working prototype (`docs/mockups/combined.html`)
- [x] Melih: rejected the combined design
- [x] One Ticket: a single idea, the poster is the ticket (`docs/mockups/one-ticket.html`)
- [x] Three design critics, and fixes for what they found
- [x] Second round with three new critics, and fixes
- [x] Melih: approved One Ticket, with new episodes moving a show to the front
- [x] Mock the remaining screens: search, settings, add flow
- [x] Record it in `docs/design.md`

**Now: phase 2, core loop on the phone**
- [x] Project scaffold (from wordwidget), `core` and `app` modules
- [x] Next-episode and state rules with tests
- [x] Room database and TMDB client
- [x] Search, add, Continue, mark watched, undo
- [x] Write the verify agent (`.claude/agents/verify.md`)
- [x] Run it once end to end; it's a draft until then
- [x] Install the latest build on the phone
- [x] Melih: accept the USB debugging prompt
- [ ] Melih: use the app for a few days, and settle the name (settled: Stub)

**Phase 3, Library and title page**
- [x] Library grid with states and filter
- [x] Group Watching by what can be watched, instead of a label on every poster (Melih)
- [x] Find your own titles by name, gear icon for Settings (Melih, from using it)
- [x] Title page: seasons, "watched up to here", rating, note
- [x] Make other seasons and marking many episodes obvious (Melih, from using it)

**Phase 4, keep the data safe**
- [x] Metadata refresh job
- [x] Offline and error states
- [x] Export, import, Android Auto Backup

**Phase 5, polish**
- [x] Seven small fixes from two critics
- [x] Release dates for movies and unstarted shows
- [x] Short description and watched dates on the title page
- [x] Give the last episode its tear too, on Continue and the title page (Melih, from using it)
- [x] Open a caught-up show on the last watched season (Melih, from using it)
- [x] A stamp for finishing a show
- [x] Stamp "Caught up" too, and keep watched episodes in view while unmarking (Melih, from using it)
- [ ] Check that Google backup has run for Ticket on the phone
- [x] Large text and TalkBack labels
- [ ] Listen to it once with TalkBack on
- [x] Speed check with 300+ titles: nothing to fix
- [x] Release key, together with the final name: Stub
- [ ] Melih: move the data from Ticket to Stub on the phone, then uninstall Ticket
- [ ] Melih: keep a copy of the release key and its password somewhere safe

## Log

### 2026-12-21
- Decided: Kotlin + Compose instead of Rust. The app is Android only, and its waiting is network, image
  decoding and SQLite, so Rust would add a binding layer without a visible gain.
- Decided: TMDB as the only source, pending the phase 0 check. AniList returned 8 separate results for
  Attack on Titan; TVmaze has no movie search.
- Found: TMDB forbids caching for more than 6 months, requires a credit, and is free only for
  non-commercial use. Its limit is around 40 requests per second.
- Decided: the app opens on Continue, or on Library when nothing is in progress. No import in v1.
- Done: private GitHub repo, v1 spec. The TMDB check is written and waiting for the key.
- Done: phase 0. Checked 21 titles on TMDB. Every one came back as the first or second result, anime as
  one entry per show, with a poster and a date on every regular episode. Decided: TMDB only.
- Found, and now rules in the spec: One Piece and Naruto Shippuden number episodes straight through
  the seasons; Jujutsu Kaisen and Frieren put everything in one season; Turkish shows come back with
  English names ("As If" for Gibi); announced seasons can be empty; some specials have no date.
- Done: clickable mockup of three directions in `docs/mockups/index.html`. A Poster (one show at a
  time), B Ticket (tear off the stub), C Counter (the number is the button). Posters are gitignored.
- Decided: no app code until a direction is picked and the remaining screens are mocked.
- Found: TMDB gives Gibi's episode names in English by default, so Turkish shows need Turkish metadata.
- Done: compared mockups from ChatGPT, DeepSeek, Gemini, Grok and Lovable. All five use the same list of
  rows with a check button. Recommended: B Ticket with C's number grid. Worth taking from the others:
  jumping by episode range (Gemini), "28 / 38" progress (four of the five). To avoid: three buttons on every
  search result, which all of them drew in some form.
- Done: combined prototype with every screen, light and dark. From A: artwork, and colour per title. From B:
  tear-off stubs. From Lovable: calm light background and compact rows. Plus C's number grid and season
  ranges for long shows.
- Decided: the last-watched show gets the large ticket. The order changes only when you come back to
  Continue, so tickets don't move under your thumb. Search matches Turkish letters loosely ("gıbı" finds Gibi).

### 2026-12-22
- Melih rejected the combined prototype: an amalgamation, not a design. Cause: features from three designs
  were merged with no single idea leading. Lesson: pick one idea and cut the rest.
- Done: One Ticket. The poster is the ticket on every screen that marks something, and colour comes from
  the poster itself.
- Critics: a blind judge ranked it first of five (then Ticket, Poster, Combined, Lovable). The visual critic
  gave the first version 6/10. The usability critic found marks being erased silently, double taps marking
  two episodes, and no way to drop a show. All of these are fixed and tested in the prototype.
- Changed in the spec: Library has a Watching tab, because caught-up shows had no home. Search results have
  one button.
- Open: switching between many shows takes two taps. Fine for 2 to 5 shows, weaker for 8 or more.
- Not mocked yet: missing posters, no connection.
- Second round: new critics, told not to invent problems. Head of design: build it as it is. Visual: 8/10.
  Daily use: ready to build after closing one hole. Fixed: Remove wiped the whole history in one tap, long
  episode labels wrapped on small phones, a misplaced arrow, specials had no design, Undo could lose a rating.
- Not changed: on short phones the Undo bar covers part of the small posters. The suggested alternative puts
  it over the bottom navigation, which the first round found worse (Undo next to Search).

### 2026-12-22, the app
- Decided: Continue puts the show you watched last, or whose next episode came out last, first. If many
  shows at once turn out to be a nuisance, the row of small posters can open as a grid.
- Done: first working app, on Melih's phone (release build, 1.9 MB). Search, add, Continue with tear and
  undo, title page with seasons and specials, Library, rating, note, drop, remove. The title page and
  Library came along early because starting a show partway needs the episode list.
- Done: shows in progress refresh daily when the app opens, the rest every 60 days. No background job yet.
- Changed from the plan: no navigation library; five screens fit in a small list the app keeps itself.
- Found and fixed: the season list opened at the top, far from the current season of a long show.
- Missing: export and import. Until then the data is only on the phone, plus Android's own backup if it's on.
- Checked on the emulator: search, start partway, tear, double tap, undo, One Piece's season list. 17 automated
  tests pass. Not checked yet: restart in airplane mode, movies, Library, Turkish shows, remove, and the season
  list fix.

### 2026-12-22, seasons and safe data
- Found by Melih using the app: a 90-episode show looked like it had to be marked one by one, and other seasons
  looked locked. Both were possible (tap the last episode seen; the season name was a dropdown) but nothing on
  the screen said so. Now every season is a tab, one button marks the rest of a season, and a line explains the tap.
- Done: export and import. The file holds the episode lists too, so a restore works offline. Import only adds.
- Found and fixed: one title deleted from TMDB would have stopped every refresh after it, for good. A refresh
  that failed offline now runs again when the app is reopened, not only the next day.
- Found and fixed: if TMDB gave an episode a new id, its watched mark would have been lost.
- Search now says when TMDB itself is down instead of blaming the connection.
- Checked: Android's own backup brings everything back after an uninstall (emulator, local backup). On the phone it
  needs Google backup switched on. The release build exports and imports the same file byte for byte.
- The database layout is now saved in `app/schemas`, for migrating from it later.
- Verify agent: first full run, all 9 steps pass, including restart in airplane mode. It found dark status bar icons
  over an open sheet (fixed) and mistakes in its own instructions (corrected).
- Melih: the new season header was crowded. Now it's one row, the watched count folds the watched episodes, and the hint
  shows only until the first mark.
- Melih: the settings icon looked like a filter, Library had no search, and Drop was hard to find. Now a gear; the one
  search box shows your own titles first, offline too, rather than a second box in Library; the empty Dropped tab
  says where Drop is.
- Melih: the labels under Library posters were noise and the order looked random (it was last touched, which nobody can
  see). Now three groups carry the status, and only a coming date is written under a poster.
- Finished shows now refresh weekly instead of every 60 days, so a revived show comes back within a week.
- Melih: the "Everything" picker was in an odd place. It sat under the tabs but applied to all of them; now it's the page
  title above them. With Movies picked, the Watching tab is hidden, since it was always empty.

### 2026-12-22, speed check
- Library of 350 titles, 22,322 episodes and 13,109 watches (real names and posters, made-up episodes), release build
  on the emulator. Tearing a stub: new state in 8 to 22 ms, one repeat update at 66 ms. Cold start 0.7 to 1.0 s, the same as with 15
  titles, so the size of the library doesn't show. Refreshing 100 shows: about 3.5 s of processing in the
  background, no dropped frames.
- On the phone, with Melih's own library: cold start 242 to 368 ms, median 259.
- Decided: change nothing. The worry was that every tap reads all episodes again; it doesn't, only a change to a
  title's own data does.
- Not measured: scrolling a big Library, and a big library on the phone itself.

### 2026-12-22, review of the whole app
- Fixed: a season missing from TMDB's answer was deleted from the phone, which moved the next episode. It now stays
  as it was. Export emptied the old file before the new contents were ready. Seasons of 1,000+ episodes did
  too much work while scrolling. Poster colours that failed were retried after every tap. A huge file picked for import
  could crash the app. Dates on the title page followed the phone's language while the app is in English.
- Not changed: "every tap rebuilds everything" (measured at 8 to 22 ms), saving a note on each letter (waiting would
  risk losing text), a deleted title being asked for once a day (one request), the date changing at midnight with
  the app open (fixed by reopening it), and the TMDB key inside the APK (known, personal use only).
- For the accessibility pass: rating stars are 38 dp wide, and design.md asks for 48.

### 2026-12-22, two critics
- One used the app on the emulator with 38 titles, one compared it with other trackers. Both: marking the next episode is very
  good, everything around it is thin (what's coming, what a title was about, when it was watched).
- Fixed: Library tabs shared one scroll position; Search kept the last query; a finished show moved to Watchlist
  said it would return; the check was filled before watching and outlined after; the next episode was missing from the
  list; own titles in search had no year or type; landscape was broken, so the app is portrait only.
- Decided: no rewatching for now, Melih almost never does. A widget is the best later idea. Known and left: US episodes
  can show as ready up to a day early, because TMDB gives the local air date without a time.
- Done: release dates, descriptions and watched dates. Database version 2; the upgrade only adds two columns and has every
  title fetched again. Tested from a version 1 database, and by upgrading the phone's own build on the emulator.
- Decided: no automatic backup to a folder. Google backup is on and Ticket is in its queue, which covers a lost phone; a
  folder on the phone wouldn't. It hadn't run for Ticket yet on this day.

### 2026-12-22, Stub
- Decided: the app is called Stub, `com.melihgurlek.stub`. It installs beside the old one, so data moves by export and import.
  The code keeps its `ticket` package, and export files keep `"app": "ticket"`, so older files still import.
- Release key: `~/.android/stub-release.jks`, password in `local.properties` as `release.password`. Neither is in git.
- New icon: the torn stub on amber, also as a themed icon. Drawn in four versions; the two-part ones were mush at 48 px.
- Ratings stay. Finishing a show from Continue offers Rate next to Undo; Finished shows the rating under the poster.
- Double text size checked on Continue, title page, Library and Settings. Undo stays longer for people who ask Android for more time.
  TalkBack labels were only checked as text, not by ear.
- Decided: no work on motion or a light theme. The tear is the one animation that matters, and colour comes from the poster.
- Done: README with a recording of the tear, and the repository made public. The history and pull requests were searched for keys
  first; none were found. No APK is published, because the TMDB key is inside it.

### 2026-12-25, the last stub
- Found by Melih using the app: running out of episodes had no animation. The title page removed the stub at once, and on
  Continue it fell off an empty space before the poster blinked away.
- Done: the last stub uncovers "Caught up" (with the date of the next episode, if there is one) or "Finished". Continue then
  turns to the next show, or fades to the empty screen. The title page keeps that stub in place of the line of text.
- Checked on the emulator: last episode on both screens, with one show and with two, Undo and a swipe during the pause. Going from the end
  of one season to the next already tore like any other episode. Not seen on screen: "Caught up" with a date.

### 2026-12-25, unmark and the stamp
- Found by Melih: unmarking takes too long once Undo is gone. The menu now has "Unmark S4 E12", always the furthest watched
  episode. Not on the "Caught up" stub, where a stray tap would erase a mark.
- Found: a caught-up show opened on a season that isn't out ("0 of 0 watched"). It now opens on the last watched season.
- Decided: keep the tear, no shredding or rolling up; the poster is a ticket, and tickets tear. Finishing a show is rare, so
  that gets a stamp. "Caught up" stays quiet.
- "Caught up" with a date was seen on the phone and looks right.
- Melih, after trying it: "Unmark" in the menu isn't needed, so it's gone again. Unmarking felt long mostly because the page
  opened on the wrong season.

### 2026-12-25, stamp for everyone
- Melih: "there is no stamp". It worked, but only for shows that have ended, and that was 1 of the 5 on the phone with nothing left to
  watch. Now "Caught up" is stamped too, with the next date under it, or that there's none yet.
- Fixed: unmarking an episode in a fully watched season folded the watched ones away, so each further unmark meant unfolding and
  scrolling again. They now stay open until you change season or leave.
- Checked on the emulator: three unmarks in a row, the stamp on both screens, and at double text size, where it was cut off at first.
