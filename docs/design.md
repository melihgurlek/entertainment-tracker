# Design: One Ticket

**One idea:** the poster is a ticket, and watching an episode tears off its stub. Everything else stays
quiet. The working reference is `docs/mockups/one-ticket.html`.

- **Stub:** the only thing that marks the next episode, on Continue and on the title page; movies get the
  same one. Paper colour, big label ("Episode 29"), episode name under it, round check button: an outline until it's watched, then filled. Bitten top
  corners and a perforated edge. It falls for 480 ms, with a haptic tick, and the next one is already there.
  Under the last one it says "Caught up", with no check. Only a finished show gets a stamp: "FINISHED" lands
  tilted on the bare ticket (200 ms, stronger haptic). Continue shows that for about a second, then turns to
  the next show; the title page keeps it.
- **Seasons:** a row of tabs like Library's, never a dropdown; it was missed on the phone. Shows numbered straight
  through use ranges ("62 to 77"). Under it, one row only: how much is watched (tap to fold those episodes) and
  a plain text button for the rest. The hint about tapping an episode shows only until the first mark.
- **Library:** what is shown ("Everything", "Anime") is the page title and a picker, above the tabs because it
  applies to all of them. Movies have no Watching tab.
- **Colour:** taken from the poster. Its strongest hue at 19% lightness and at most 27% saturation fills the
  screen, with white text; the paper is the same hue at 94%. Library, Search and Settings are neutral
  `#20272B` with paper `#EDF0F1`. There is no light theme and no accent colour.
- **Type:** Schibsted Grotesk only (it has ğ ş ı İ). Stub 31, title 26, row 18, navigation 17, body 16.
  The stub label shrinks to fit and never wraps.
- **Shape:** ticket corners 14, buttons and bars 12, posters 5 to 9. Nothing has a shadow.
- **Motion:** only the tear, the stamp on a finished show, Continue turning to the next show after a last episode, the colour change (400 ms), and short fades. Android's
  "remove animations" setting turns them off.
- **Words:** plain and short. The button says what happens, and the message afterwards uses the same word.
- **Touch:** at least 48 dp. The one exception is the rating stars, 48 high and about 43 wide, so five fit beside the poster. Undo stays for 6 seconds, above the navigation.
- **Missing poster:** a plain block with the title on it.
