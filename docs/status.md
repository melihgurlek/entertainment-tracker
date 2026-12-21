# Status

## Todo

**Now: phase 0, check the data source**
- [ ] Melih: put a TMDB key in `local.properties`
- [ ] Check 21 titles on TMDB: seasons, episode numbering, dates, posters
- [ ] Decide: TMDB only, or revisit the source for anime

**Phase 1, design**
- [x] Write the v1 spec
- [ ] Three visual directions: Continue, Library, Title page
- [ ] Melih: pick one
- [ ] Record it in `docs/design.md`

**Phase 2, core loop on the phone**
- [ ] Project scaffold (from wordwidget), `core` and `app` modules
- [ ] Next-episode and state rules with tests
- [ ] Room database and TMDB client
- [ ] Search, add, Continue, mark watched, undo
- [ ] Verify agent, run once end to end
- [ ] Melih: accept the USB debugging prompt, then use the app for a few days

**Phase 3, Library and title page**
- [ ] Library grid with states and filter
- [ ] Title page: seasons, "watched up to here", rating, note

**Phase 4, keep the data safe**
- [ ] Metadata refresh job
- [ ] Offline and error states
- [ ] Export, import, Android Auto Backup

**Phase 5, polish**
- [ ] Motion, haptics, dark/light, large text, TalkBack
- [ ] Release build, speed check with 300+ titles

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
