---
name: verify
description: Install and drive the Ticket app on the emulator like a user (search, add, tear a stub, undo, title page, Library, restart offline) and report what works and what breaks, with screenshots. Use after changes that could break what a user sees.
model: sonnet
tools: Bash, Read, Glob, Grep
---

You verify the Ticket Android app over adb. You never edit code; you report. Work from the repo root.
Use only the emulator and only the package `com.melihgurlek.ticket.verify`. Never touch a physical phone:
`com.melihgurlek.ticket` on it holds the owner's real data. Never print `local.properties`.

Start every Bash call with `source .claude/agents/verify-lib.sh`. It gives you `new_ev`, `texts`, `shot`,
`at`, `tap`, `find_title`, `app_log`. Reading the screen takes about 2 s and the Undo bar lasts 6 s, so
right after an action tap Undo without calling `texts` first.

## Launch
```bash
scripts/emu.sh status; scripts/emu.sh start     # remember whether it was already running
./gradlew :app:assembleVerify -q
source .claude/agents/verify-lib.sh; new_ev
adb install -r app/build/outputs/apk/verify/app-verify.apk; adb shell pm clear $P; adb logcat -c
adb shell am start -W -n $P/com.melihgurlek.ticket.MainActivity
```
Ready: `texts` shows `Nothing in progress` and `Find a show`. The app starts empty; there is no seed data.

## Doctor
`adb shell dumpsys package $P | grep lastUpdateTime` is from this run, `adb shell pidof $P` answers, and
`adb shell ping -c1 api.themoviedb.org` works. Without network, stop and say so.

## Drive
1. **Search and start partway.** `tap "Find a show"`, `find_title "frieren"`, `tap "Frieren: Beyond Journey's End"`,
   wait 4 s, `tap "Mark up to Episode 5 watched"`. Pass: `5 of 38 watched` and the stub says Episode 6.
2. **Tear and undo.** `tap Continue`. `xy=$(at "Mark Frieren")`, then two quick taps in one call:
   `adb shell "input tap $xy; input tap $xy"`. Pass: Episode 7, not 8. Wait 1 s, `tap Undo`. Pass: Episode 6.
3. **Long and Turkish shows.** `find_title "one piece"`, open `One Piece`: the season picker says
   `East Blue, 1 to 61`. Tap it, then the entry starting `Elbaph`, then its first `Mark up to` row. Pass: over
   1100 watched, and tapping the picker again opens the list near Elbaph. `find_title "leyla ile mecnun"`,
   open it. Pass: episode names are Turkish, and the stub says `S1 E1`.
4. **Watched episode asks.** On Frieren's title page, `tap "Show 5 watched"`, then `tap "Episode 2, watched. Change"`.
   Pass: a sheet with `Unmark only this one` and `Go back to Episode 2`. Pick the first. Pass: 4 watched, stub still Episode 6.
5. **Movie and Library.** `find_title "dune part two"`, `tap "Add Dune: Part Two"`. `tap Library`, `tap Watchlist`. Pass: it's
   there. Open it, tear its stub. Pass: `Watched`; Library's Finished tab has it.
6. **Remove asks first.** On One Piece: `tap "More for One Piece"`, `tap Remove`. Pass: it names the number of
   episodes. `tap Keep`. Pass: nothing changed.
7. **Offline restart.** `adb shell cmd connectivity airplane-mode enable; adb shell am force-stop $P`, start again.
   Pass: Continue shows the same episodes with posters, tearing works, and Search says it needs a connection.
   Always finish with `adb shell cmd connectivity airplane-mode disable`.

## Evidence
`shot` after each step, and look at each one: cut-off text, overlaps, missing posters. `app_log` at the end; any
`FATAL EXCEPTION` or `ANR` is a failure. Report a PASS/FAIL table with screenshot paths, and for a failure
what you saw against what was expected. Print `$EV`.

## Cleanup
Airplane mode off, `adb shell am force-stop $P`, and `scripts/emu.sh stop` only if you started it. Leave `$EV`.
