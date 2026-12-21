# Entertainment tracker

Android app (Kotlin + Jetpack Compose) for tracking movies, TV and anime. Scope and rules are in
`docs/spec.md`; anything under "Not in v1" stays out unless Melih says otherwise.

## Working rules

- `docs/status.md` holds the todo list and the log. Read it at the start of a session.
- Always keep the todo list current: add tasks before starting them, tick them when done.
- After finishing a piece of work, record it in the log (what was done, what was found, what was
  decided), in the same commit as the work.
- Commit and push to GitHub at every milestone, on a branch with a PR. Melih merges.
- The TMDB key lives in `local.properties` (gitignored). Never commit or print it.
