# Gx Galaxy

Carl's own game space, in the CJVFX family style: a Lobby
with your featured game and live gauges, a game library with a
profile per game, and an in-game bar — crosshair, chips,
recording, mini tools — that follows you into the game.
Original code and design (the game-space idea is the classic
one RedMagic, Xiaomi and others made popular; nothing of
theirs is copied).

**Status: in development — early builds, free to try.**

- Package: `com.cjd.gxgalaxy`
- Version: 0.20 (versionCode 20)
- Android 8.0+ (minSdk 26, targetSdk 34)
- Signed with its OWN key — see `signing/keystore-info.txt`.
  All of Carl's apps have different packages AND different
  signatures, so they install side by side.
- APK size: 26.5 MB (26,466,059 bytes) — of which ~25.6 MB
  is the on-device text reader + translator (ML Kit) and its
  support libraries; Gx Galaxy itself is still ~0.4 MB of
  that (v0.8 added ~0.2 MB, most of it the companion's
  character art). Carl lifted the family size limit for this app in
  v0.2 ("a booster is for everyone — let it reach MB").
  Dark-first by design: the lobby is a deep-space cockpit.
  Since v0.15 the app's own pages also offer Light and
  System appearance; the in-game overlay stays dark.
- **Works offline — online just makes it better.** The
  Lobby, library, profiles, boost, game bar, recording,
  macros and stats run entirely on the phone. Only AI
  Chat (your own key), the mini browser, update checks
  and the chips' ping reading use the internet; they are
  labelled online-only and degrade quietly offline.

## The three tabs

- **Lobby** — rebuilt in v0.3 around a big central
  **reactor ring** (Gx Galaxy's own drawn art: layered
  glowing circles, violet segmented arcs turning one way,
  cyan arcs counter-turning, a tick ring — the animation
  runs only while the Lobby is on screen). The selected
  game's icon sits large in the ring's centre; beside/below
  it, the game's name in big type, its real stats (playtime
  today / last 30 days, size, last played) and the big
  **BOOST & PLAY** button: boost, apply the game's profile,
  launch it, bring the overlay. A **game rail** (icon + name
  + real playtime/size line) runs down the left in landscape
  and as a horizontal rail under the ring in portrait;
  tapping a game selects it into the ring. The selection
  persists (GameStore) and falls back to the first library
  game if the selected one is removed. The top bar carries
  the Gx Galaxy wordmark, a live clock and the real battery
  %. The v0.1 gauges (free RAM, battery temperature, display
  refresh rate) stay as compact readouts under the ring. Bo
  the mascot wears a gaming headset here when the library
  is empty.
- **Games** — the library: games Android itself categorises
  as games (`ApplicationInfo.category == CATEGORY_GAME`), plus
  anything added by hand from the "Add any app" picker (store
  categories cannot be read offline, and the app says so).
  Search, favorites (long-press), hide (long-press). Playtime
  today / last 30 days comes from usage stats when the user
  granted usage access; without it the figures read "no data",
  never a guess. Tapping a game opens its page: profile
  editor, macro studio, sessions, and the extras notes.
- **Settings** — the watcher switch, the session log, the
  text-reading note, About (version, manual update check, and
  the credit: Made by Carl Justine Dagohoy / CJVFX · ZGDNEXT, with the in-development label), the
  door to **Setup — ways in**, and (v0.3) three more pages:
  **Access mode** (the three modes Non-root / Shizuku / Root
  with live status, a setup tutorial per mode, and the
  what-each-mode-can-do feature matrix), **Floating apps**
  (your float list for the in-game picker) and the **Safe
  list** (apps the force-stop parade never stops).

## The game bar (overlay)

A foreground overlay service owns every floating window. The
**G handle** sits on the screen edge (drag it; the spot is
remembered) and opens the **game bar** — or, since v0.6, an
**edge swipe** does: Settings → "Open the game bar with"
offers the floating icon (default), swipe up from the
bottom edge, swipe down from the top, swipe left from the
right edge, or swipe right from the left edge, plus an
"also show the floating icon" safety toggle (see
"What's new in v0.6"). In portrait it is
the panel: performance modes (**Battery saving / Balance /
Performance** — renamed in v0.3; the top tier's short tag
is **Max** — with a plain note about what each can and
cannot do on this phone), two rows of tiles (Record,
Screenshot, Floating apps, Crosshair, Timer, Notes, Music,
Magnifier, Calculator, Browser, Switch game, Read text,
Macro), toggles (Game Focus, Network guard, Mistouch
guard, Eye-care), and volume + overlay-brightness sliders.
The bar closes on an outside tap.

**What the modes actually do (v0.3):** the stored values
never changed (0/1/2 since v0.1 — only the names did, so
old profiles carry over untouched). **Battery saving**:
slowest chip cadence (ping 6 s, chips text 10 s), wing
entrance animations off, a dimmer overlay default (0.35
window brightness when the profile has no explicit
brightness), conservative boost. **Balance**: the standard
cadence (3 s / 5 s), nothing forced. **Performance**:
fastest cadence (1.5 s / 2 s), screen-awake default on,
Game Focus default on, and the **force-stop parade** (see
Watcher, below). Forcing the processor or refresh rate
stays labelled as needing a Shizuku/root helper that this
build does not include.

**The bar's first chip is the frame-rate slot.** With a
true source it would read "FPS n"; in this build there is
no shell helper, so it shows the display's real refresh
rate labelled **Hz** — never dressed up as FPS (the pure
`FpsChip` label logic, desktop-tested; the tested `GfxInfo`
parser stays wired behind the same seam, so the chip
upgrades the day the bridge lands, with no UI change). The
wings' status pill carries the same chip as its first
segment.

**In landscape (v0.2) the bar becomes two wings**, in Gx
Galaxy's own drawn art (deep-space black, violet + cyan —
an original take on the game-space wing idea Carl pointed
at in the RedMagic AI Game Space; no assets, text or styling
copied). The wings slide in from both edges and the game
stays visible in the centre; tapping the centre closes
them. The **left wing** carries three ring gauges fed only
by real readings (battery temperature, display Hz, free
RAM), the same performance-mode switch with the same
honest notes, and two per-game quick cards (Crosshair
on/off + style, Game Focus on/off). The **right wing** is a
two-column tool grid: Display Hz (toggles the chips),
WiFi (system panel), Record, Screenshot, Lock rotation
(real where the phone lets the app write the setting;
otherwise it opens Display settings and says why),
Optimize (the boost, run in place, with its measured
result), Touch (the macro section), Floating apps, Timer,
Music, Notes, Calculator. **Top-left** sit four round
shortcuts (Lobby, Notes, Games, Settings). A **status pill**
at the bottom centre shows the frame-rate chip first, then
the time, the battery % and the
phone's real network speed — TrafficStats byte counters
sampled a second apart, formatted by the pure `NetSpeed`
class (desktop-tested); on a phone whose counters are
unsupported it honestly reads "net —". Leaving the game
removes every wing window, exactly as the portrait bar.

- **Chips** — a small movable-by-design strip: the
  frame-rate slot first (the display's refresh rate labelled
  **Hz** in this build — see the bar note above), ping in ms
  (a timed TCP connection to a public host; its cadence
  follows the performance mode), battery temperature,
  battery %, and after 5 minutes a battery drain estimate
  in %/h. Each figure is labelled as what it is. A real
  per-game FPS needs a shell helper (see "What this build
  does not include"), so no chip ever claims to be one. The
  pure `GfxInfo` parser for `dumpsys gfxinfo … framestats`
  is written, unit-tested and ready for the day the helper
  lands.
- **Crosshair** — drawn, four styles (cross, dot, circle+dot,
  X), six colours, size and centre offsets, all per game.
- **Recording / screenshots** — MediaProjection behind the
  system's own per-session consent screen, every time. Video
  (screen + microphone) lands in Movies/GxGalaxy, screenshots
  in Pictures/GxGalaxy and open in a small crop/share screen.
  A face-camera bubble can ride along in recordings.
- **Magnifier** — a window showing the centre of the captured
  screen, zoomed, refreshed a few times a second; the UI says
  plainly that it runs slightly behind.
- **Mini windows** — Notes (saved), Calculator, Timer with
  respawn presets (5/10/15/30/60 s) + stopwatch, and a mini
  browser (WebView). Draggable by their headers — and since
  v0.3 **adjustable**: a corner resize handle (min/max
  bounds, clamped into the display by the pure `FloatBounds`
  math), an opacity slider in the header menu, and size +
  position + opacity remembered per tool (GameStore) and
  restored on reopen.
- **Floating apps** — the tile opens a **picker sheet**
  inside the overlay (v0.3): a grid of your **float list**
  (editable in Settings → Floating apps, and from the
  picker's own Edit list row) plus the mini tools (Notes,
  Calculator, Timer, Browser, Magnifier). Tapping an app
  floats it. **Since v0.6, with a Shizuku/root helper live
  the helper does the floating** (see "What's new in
  v0.6"): it switches the system's freeform support on —
  remembering each setting's prior value first — and starts
  the app with windowing mode FREEFORM, so it opens as a
  small window over the game, then best-effort resizes its
  task to the remembered bounds. Without a helper, the
  v0.3 intent route runs: freeform windowing requested
  (reflection-guarded `setLaunchWindowingMode` + launch
  bounds). First float uses sensible default bounds (about
  60% of the screen width, right side, vertically centered);
  the bounds are remembered per package and reapplied on
  the next float where the platform accepts them — the
  picker's help line says plainly which route is live and
  that the system's own freeform handles then let you move
  and resize the window. Where floating fails either way,
  the app opens normally and the toast says so — never
  silently.
- **Music** — the active media session's track label and
  play/pause (tap) / next (long-press), through notification
  access.
- **Quick reply** — when notifications carrying a reply
  action are up, the bar lists them with a reply field;
  sending goes through the notification's own RemoteInput
  action, the same button the shade would show.
- **Game Focus** (v0.3 name for the bundle; the profile
  toggle was "No disturb" in v0.1/v0.2 and migrates
  automatically) — when a session starts, Game Focus saves
  the current DND filter state, turns Do Not Disturb on
  (with DND access) and holds notifications through the
  listener (alerts counted in the bar; nothing is deleted);
  when the session ends it restores the previous DND state
  exactly. The bar — panel and wings alike — shows a
  visible **"Game Focus on"** chip while it is live. Without
  DND policy access, Game Focus still holds notifications
  and the chip says DND itself needs the access, tapping
  through to Access mode. Default ON for Performance
  profiles, available to any mode.
- **Mistouch guard** — two transparent edge strips that
  swallow touches. **Eye-care** — a warm translucent wash
  with the profile's on/off (intensity fixed at 35% in v0.1).

## Watcher, profiles, limits, sessions

The **game watcher** (a switch; default off) polls usage
stats every 2 s. A library game coming to the front starts a
session: profile applied (overlay, Game Focus, keep-awake,
brightness), and leaving ends it — the session (game, start,
end, battery at both ends) joins the log on the game's page
and in Settings. A per-game **daily limit** (minutes + the
user's own message) blocks launches past the limit with a
full-screen note that names itself as the user's own setting.

**v0.3 watcher fix (the v0.1 crash).** On Carl's phone,
turning "Watch for games" ON made the app vanish, and after
that it would not open at all. Three root causes, all in the
v0.1 code: (1) `AndroidManifest.xml` declared the watcher
`foregroundServiceType="dataSync"` but the app nowhere
declared the `FOREGROUND_SERVICE_DATA_SYNC` permission —
on Android 14+ (targetSdk 34) `startForeground()` inside
`GameWatcherService.onCreate()` threw a SecurityException
and killed the process the moment the watcher started.
(2) The toggle persisted `watcher_on=true` *before*
starting, and both the Lobby and Settings pages ended with
an unconditional auto-start when the flag was on — every
launch rebuilt a page in `onResume`, re-entered the same
crash, and died before the switch could be reached;
`START_STICKY` resurrected the service into the same wall.
(3) The 2-second poll ran on the **main thread**, doing
UsageStats Binder calls, a full PackageManager launcher
scan and a full session-log parse every tick — the "not
responding" half of the report. Nothing was guarded, and
without usage access the poll silently no-oped forever
with the switch reading ON. The fix: polling moved to the
service's own HandlerThread with the library set cached
for 30 s and every platform call guarded (3 failures in a
row → a plain "watcher paused" state; missing usage access
→ a "needs access" state on the switch card); both
foreground services now use the `specialUse` type with its
permission declared (the overlay service previously
declared **no** type while calling `startForeground()` —
the same crash waiting at the first session start); and a
**crash-loop guard** (`WatcherGuard`, pure + desktop
tested): the app never auto-starts the watcher before the
UI is up, a synchronous "watcher-starting" marker is set
before each start attempt, and if a launch finds that
marker still set, it clears it, forces the watcher OFF and
shows a one-line notice. **An upgrade over a v0.1/v0.2
install with the watcher flag ON therefore opens normally,
with the watcher off and the notice shown once** — the
user can simply turn it on again.

**The Performance force-stop parade (v0.3).** Part of Game
Focus under Performance. Triggers: switching a session's
bar to Performance, and a session starting (Boost & Play or
watcher detection) for a game whose profile is Performance.
With the accessibility helper on, the parade uses the
family's proven No root mechanism (K-Task ZJ): for each
target app it opens the app's App Info page, taps **Force
stop**, taps the confirmation, backs out — one at a time,
with a floating progress window (current app + count) and
a STOP button; the game never receives the taps. Targets
are recent/background apps from usage stats, **excluding**
the game, Gx Galaxy itself, the launcher, the active
keyboard, the **Safe list** (Settings, and linked from each
game's profile) and a hard blocklist of system essentials
(System UI, Android system, phone/telecom, dialers,
Settings) — the filtering is pure (`ParadeLogic`) and
desktop-tested. The watcher never ends a session while a
parade is on screen. Afterwards the bar/toast shows the
honest line — "Force-stopped X apps, Y skipped
(protected)" — and the counts are written into the session
record. Without the accessibility helper (or usage access),
the parade falls back to the measured
killBackgroundProcesses pass and a plain note that full
force-stop needs the Accessibility switch, with a
tap-through to the Access mode tutorial. Battery saving
and Balance never parade (Balance keeps the v0.1 boost;
Battery saving stays conservative).

**Boost** measures free RAM, asks Android to stop killable
background processes of other user apps
(`killBackgroundProcesses` — the system decides what is
killable), asks for a cache trim where the system still
offers it, then measures again and reports exactly the
before/after and how many stop requests were made. It never
claims a freed amount it did not measure.

## Macros and key mapping

Behind a first-use warning screen ("Some games ban accounts
for automation … use at your own risk" — accepted once,
stored), the **macro studio** records tap points over the
game through a slightly tinted see-through catcher (the game
underneath does not receive the recording taps; positions and
delays are what is kept), with loop count and loop interval,
stored per game. Playback runs through an accessibility
service the user enables by hand; it performs only the
recorded taps. The manifest config lets it read window
content **only while a force-stop parade the user
triggered is running**, and only to find the Force stop
button on App Info pages — the service description in
Android's settings says exactly that. **Volume keys** can be armed per game
to start/stop its macro while that game is in front — the key
is swallowed only then.

## Network guard

A VpnService sinkhole: while it runs, only the game (plus the
profile's allowed apps, and Gx Galaxy itself) bypasses the
VPN; everything else is routed into a tunnel that reads
packets and drops them — contents are never forwarded,
logged or inspected. The UI repeats the honest costs: it
uses the phone's one VPN slot, Android shows its key icon,
and blocking traffic is all it does.

## What this build does not include (on purpose, in the open)

1. ~~**The shell helper (root / Shizuku).**~~ **Included
   since v0.5** — see "What's new in v0.5" below. The family
   backend was ported in full (force-stop boost tier, real
   FPS reads, force refresh rate, per-app DPI, freeze /
   clear-all-caches, root CPU governor, FLAG_SECURE
   screenshot retake), the Access mode page detects both
   helpers live, and the matrix now folds the live tier in.
   Non-root remains the default and loses nothing.
2. ~~On-device text reading (OCR) for the translator tile.~~
   **Included since v0.2** — Carl lifted the size limit for
   this app, so the seam (`OcrHolder`) is filled: ML Kit's
   bundled Latin recognizer reads the captured frame on the
   phone (models in assets, native pipeline for arm64-v8a +
   armeabi-v7a; the x86 emulator slices are not shipped),
   and ML Kit Translate translates on-device between
   English, Tagalog, Spanish, Japanese, Korean and Chinese.
   A language pack downloads once per language through
   Google's model service; the translator window shows the
   state as it is — checking, downloading, ready, or a plain
   failure note — and the text itself never leaves the
   phone. Measured cost, in the shipped APK: native
   pipelines 20.7 MB as stored (OCR engine 7.9 MB +
   translate engine 12.8 MB, both ABIs together), OCR
   models 1.1 MB of assets, and ML Kit + support-library
   code is most of the 3.3 MB dex — about **25.6 MB of
   the 25.9 MB APK** in all.

## Updates

The family pattern: at most once a day, online only, the app
reads the shared catalogue
(`https://raw.githubusercontent.com/ceejvfx/ceejvfx-apps/main/catalogue.json`,
with the pre-rebrand catalogue as a fallback whenever the
primary cannot be read or does not parse as a catalogue),
matches its entry by package name (`com.cjd.gxgalaxy` — the
catalogue's "gxgalaxy" entry), and offers a newer version
once (Update now / Later / Skip this version), verifying the
download's SHA-256 when the catalogue carries one. A healthy
catalogue without an entry reads as "up to date" — covered
by the desktop proof. Settings → About has the manual check.

## Permissions (Setup — ways in)

Draw over apps · Usage access · Notification access · DND
access · Accessibility (macros, key mapping, force-stop
parade) · Ignore battery optimisation
· Camera + microphone · Screen capture (system consent per
session) · VPN (system consent, for the guard). Each row in
Setup names what it unlocks and shows its live status.

## Building

Gradle project (AGP 8.2.2, Java 17) — or in this sandbox,
where Gradle cannot run:

    sh build/manual/build.sh

(aapt2 → javac → d8 → zipalign → apksigner with the app's own
key. Since v0.2 the script also plays AGP's AAR handling by
hand for the ML Kit graph in `mlkit-deps/`: classes jars to
the classpath and dex, library resources compiled + linked
with per-package R classes, assets merged, ARM native
libraries packaged, and the libraries' manifest components
merged into `build/manual/AndroidManifest.xml`.) Desktop
proof of the pure logic:

    sh desktop-test/run-tests.sh

(GfxInfo framestats parsing, PingStats, NetSpeed formatting
and rate math, GameStore profile / macro / session
round-trips and day math, Catalogue shapes, the watcher
crash-loop guard, lobby selection, the Access matrix, the
performance-mode rename + migration, Game Focus migration,
the parade's label matching / per-app machine / queue /
target filtering, the FPS chip labels, the float-list and
window-state round-trips, the FloatBounds geometry, (v0.4)
the ping alert's episode logic, the screen-filter colours,
the lobby themes/accents, the range-circle storage, and
the GIF encoder's block stream, (v0.5) the shell command
builders + capability mapping, (v0.6) the EdgeSwipe
gesture classifier and the FreeformLaunch settings /
launch-verdict / task-id parsing, and (v0.7) the FPS
statistics (average, percentile lows, min/max, the stutter
counter, the CSV shape), the /proc/stat CPU-load math,
the Dual Press hold detector, the profile's cover /
recorder / Wi-Fi fields, the session FPS + power /
temperature record, the App Templates store, and the
charging-node command builders, and (v0.8) the character
pack validator (manifest-first, referenced-file and
no-extras rules, path and id safety), the companion line
pools and rotation, the panel-style parameters, the
barrage capacity/lane/lifetime model, the playlist
wrap/remove/store round-trips, the Task Manager's PSS
parser and stop verdicts, the backup round-trip with its
transient-key exclusions and refusal cases, and the
profile's companion/barrage fields, and (v0.9) the Hunt
Mode preset data and command builders (identity exactness,
the safety gate over every built line), the kernel-node
table and its parsers (bracketed scheduler, TCP lists,
frequency figures, the write gate that builds nothing for
untabled paths or unclean values), the process-name →
package trim, the Thermal Advance stage machine over fed
temperature series, the Max+ rung (names, tags, legacy
names, cadence, normalization), the profile's v0.9 fields
and the session note's write-only-when-non-empty rule, the
AOSP recipe's header/sections, and the observe protocol —
the desktop helper's refusal (the polling-fallback signal)
and hand-written event frames parsed whole — 413 checks,
plus 6 catalogue checks.)

## What's new in v0.7

Wave 1 of the parity plan (the study in
`reference/ZKMNEXT_STUDY.md`): the results-and-records
wave. Nine items, all our own implementations in the
existing architecture:

1. **FPS Results.** The shell FPS sampler now also keeps
   the session's frame-rate series (one point every 4 s).
   When the watcher closes a session it peeks the series
   out of the still-running overlay and stores it with the
   record. Each game's page gains an **FPS results**
   button: per session — average, peak, lowest, the 1% and
   5% lows (the mean of the slowest points, the benchmark
   convention), a hand-drawn line chart of FPS over time,
   and a **Share CSV** of the raw series. Following the
   decompile study's confirmed data model, the record also
   carries a **stutter counter** (a point that dropped
   more than 20% against the previous one), the session's
   **average power draw in watts** (battery current ×
   voltage from BatteryManager, sampled by the watcher —
   no helper needed) and the **peak battery temperature**.
   Honest absence throughout: a phone that exposes no
   usable current reading records no power figure, and a
   session recorded without a live helper has no series —
   the page says so instead of inventing numbers.
   *Note for a future wave:* the reference app's FPS
   source is `dumpsys SurfaceFlinger --latency`. Our
   gfxinfo framestats path works, but if it ever shows
   gaps on a given device, SurfaceFlinger latency is the
   fallback candidate to evaluate — noted here, not built.
2. **CPU telemetry in the chips.** Whole-device CPU load
   from /proc/stat deltas (pure math, desktop-tested) now
   rides the overlay chips ("CPU 37%") and a fourth Lobby
   gauge. It is labelled as what it is — the whole
   phone's load, not the game's — and simply never
   appears on a phone where /proc/stat cannot be read.
3. **Per-game covers.** Pick any picture on a game's
   page, slide to choose the 2:1 banner band, and it
   becomes the game's Lobby hero backdrop (dimmed under a
   scrim) and its rail tile. Stored per game; removing it
   falls back to the plain reactor design.
4. **App Templates.** Named lists with two halves:
   **never close** (joins the protected set everywhere —
   parade, boost, template closes) and **close at start**
   (closed when a watcher session begins, through the
   same protected rules, so protection always wins). The
   old Safe list migrated in as the first template.
   Templates export/import as a JSON file, with a preview
   (names + counts) before an import replaces yours.
5. **Wi-Fi low-latency lock.** A per-game switch: during
   the session the overlay holds a WifiManager
   low-latency lock (public API, no helper) and releases
   it at session end. The game page reports what actually
   happened last session — held, or refused.
6. **Dexopt "Optimize game".** Per game, in Root /
   Shizuku extras: `cmd package compile -m speed-profile`
   through the helper, with the result reported. Code
   only — saves and data are never touched.
7. **Recorder pro settings.** Per game: resolution
   (Native / 1080p / 720p caps, aspect kept), frame rate
   (30 / 60) and bitrate (4 / 8 / 16 / 32 Mbps), applied
   to MediaProjection recordings. The capture watermark
   behaves exactly as before, on top.
8. **Charging control.** Settings → Shell tools scans
   the known battery switch nodes through the helper and
   offers Pause / Resume with the heat warning up front;
   the value found first is saved and Restore writes it
   back exactly. Phones that expose no reachable switch
   get a plain "not available here" — and a refused write
   is reported, never faked. (The study found vendor
   tables run wider than our four known nodes; widening
   the candidate list is a noted follow-up, not in this
   wave's scope.)
9. **Start gate + Dual Press Launch.** BOOST & PLAY now
   checks what the game still needs — draw-over-apps,
   usage access, and (only when Game Focus is on) DND
   access — and blocks with a plain list of what each
   unlocks; finish Setup, come back, and the boost starts
   by itself. A missing shell helper is an advisory note,
   never a blocker. And in Settings → Open the game bar
   with, **Dual Press Launch** adds a second way in: hold
   both side edges for about half a second. It runs
   alongside the picked trigger; the page warns about the
   side-swipe clash honestly.

## What's new in v0.9

Wave 3 of the parity plan: the depth wave — the watcher
stops polling when it can listen instead, the display
itself becomes a per-game tool, and the ladder gains its
fourth rung. Eight items, all our own implementations:

1. **Event-driven game detection.** The shell helper grew
   a second protocol command: observe. Inside the helper,
   a hand-rolled raw Binder registers with
   ActivityManager's hidden process-observer interface
   (transaction codes resolved reflectively at runtime,
   parcels decoded by hand — no SDK-hidden APIs, no
   copied code), and foreground/died events are pushed to
   the app as they happen. The watcher runs both paths:
   events when the helper is live and registration
   succeeds, the existing 2-second usage-stats polling
   otherwise — and it retries the event stream about once
   a minute while polling, so a helper that appears later
   upgrades detection by itself. The Access page's new
   **Game detection** card says which path is live, in
   plain words. One honest limit: a foreground event
   carries a process name, and a game whose process name
   is not its package falls back to one usage-stats read
   for that event — the watcher never guesses.
2. **Hunt Mode lens.** Per game, in Root / Shizuku extras:
   Off / Enemy Pop / Night Scout / Vivid — our own
   saturation + colour-matrix presets, written into
   SurfaceFlinger by the helper at session start and
   reset to the identity values at session end. The page
   says it loudly: this is not an overlay — the tint
   covers the whole screen while the session runs. If a
   session ever dies with the lens on, a journal entry
   makes the watcher (or the next app launch) write the
   identity reset before anything else.
3. **Kernel depth (Root).** Shell tools, Root tier: GPU
   governor and GPU frequency readouts (Qualcomm kgsl
   nodes — the table we can stand behind; other vendors
   read as unavailable, never faked), the I/O scheduler
   pick and the TCP congestion pick, each set with the
   value found first saved for one-tap restore. Every
   read and write goes through a fixed node table in
   code: an untabled path or an unclean value builds no
   command at all. The Shizuku shell user cannot write
   these nodes, and the matrix says so.
4. **Screen Preset.** Per game: name a bundle of the
   picks as they stand — refresh rate, DPI, Hunt preset,
   screen filter — and Apply writes the whole set back
   through the same keys and fields the individual
   pickers use, so a session applies the bundle as one
   unit through the existing appliers. Nothing new runs
   at session start.
5. **AOSP recipe.** Settings → AOSP recipe generates —
   never runs — a commented shell script of the tweaks
   currently configured: the governor loop (with the
   saved governor as its restore), per-game refresh/DPI
   lines, per-game Hunt apply/reset lines, the freeform
   globals, and any kernel picks. The header states it is
   for the user's own phone, to read and run by hand;
   Copy and Share buttons carry the text out. An empty
   configuration produces the header and a plain "nothing
   is configured" note, never a script that looks ready
   but does nothing.
6. **Preload.** Per-game switch: on Boost & Play, before
   the boost measures, the helper pre-compiles the game's
   code (the dexopt speed-profile compile) and reads the
   game's APK end to end into the page cache, so its
   first real read comes from RAM. Each step's real
   outcome lands in the boost report and on the game's
   page ("Last preload: …"); with no helper live, the
   report says it was skipped and why.
7. **Thermal Advance.** Per-game opt-in, driven by the
   battery-temperature sampling the watcher already does:
   at 42 °C a warning toast, at 45 °C a suggestion to
   drop a mode, at 48 °C Performance/Max+ drops to
   Balance by itself. Every stage's line is appended to
   the session record's new note field, in the same words
   the player was shown. The stage machine fires each
   stage once and re-arms only below 39 °C, so a long hot
   session cannot flap the mode.
8. **Max+ tier.** The fourth rung above Performance:
   performance governor (Root), the panel's best refresh
   rate forced, the Hunt lens allowed (an unset preset
   defaults to Vivid in this tier), keep-awake, Game
   Focus and the parade — behind a heat-warning dialog
   every time the tier is entered from below, and with
   Thermal Advance's 48 °C cut-off armed in Max+ whether
   or not the per-game switch is on. Stated on the mode
   page and in the bar's mode note. (Housekeeping that
   came with it: Performance's short tag in the bar is
   now "Perf" — "Max+" owns the top.)

## Phone-test checklist (v0.9)

0. Install v0.9 over v0.8 (same key — Update, not a
   fresh install). Older checklists still apply where
   you have not run them (v0.6–v0.8 items first if
   pending).
1. **Event detection**: with Shizuku or Root live and
   the watcher ON, open Access mode — the Game
   detection card should read event-driven. Open a game:
   the session (companion, bar, chips) should start
   noticeably faster than the old up-to-2-second wait,
   and closing the game should end the session promptly.
   Kill the helper (stop Shizuku) and repeat: detection
   falls back to polling and the card says so.
2. **Hunt Mode**: pick Vivid for a game (Root / Shizuku
   extras on its page), start a session — the WHOLE
   screen takes the punchier grade, not just the game.
   End the session: colours return to normal. Repeat
   with Enemy Pop in a shooter and check red-marked
   enemies stand out more.
3. **Hunt restore**: with a lens on mid-session, force
   stop Gx Galaxy (Settings → Apps), then reopen it —
   the display must be back to normal colours (the
   journal restore), never left tinted.
4. **Kernel depth** (Root): Settings → Shell tools —
   GPU governor/frequency lines show real values or
   "not available on this phone"; switch the I/O
   scheduler to another entry in its own list, confirm
   the toast, then Restore and confirm the original is
   back. Same for TCP congestion if your phone lists
   more than one.
5. **Screen Preset**: set a game's refresh, DPI, Hunt
   and filter, save them as a named preset; change all
   four picks to something else; Apply the preset —
   all four return at once, and the next session runs
   with them.
6. **AOSP recipe**: Settings → AOSP recipe — the script
   lists the tweaks you actually configured (governor
   only after a governor save exists), Copy works, and
   the page never asks to run anything.
7. **Preload**: turn Preload on for a big game, Boost &
   Play — the report gains a Preload line saying what
   was done (dexopt + cache warm), and the game's page
   keeps it as "Last preload". Turn the helper off and
   repeat: the line honestly says skipped.
8. **Thermal Advance**: opt a Performance game in and
   play something heavy (or warm the phone charging +
   gaming): a warning toast near 42 °C, a suggestion
   near 45 °C. The 48 °C drop is hard to reach safely on
   demand — if it ever fires, the mode drops to Balance
   with a toast, and the session record (game page →
   sessions) carries the note.
9. **Max+**: tap Max+ on a game's page — the heat
   warning dialog appears first; accept and the mode
   sticks. In session: fastest chips, screen awake, the
   Hunt lens on (Vivid if unset), and the bar's mode
   note states the 48 °C cut-off. The short tag in the
   bar's mode segment reads Max+; Performance now reads
   Perf.

## What's new in v0.20

- **Report a problem**: Settings -> Start here opens an in-app
  feedback form (bug / suggestion / question / other) with an
  optional screenshot you pick, the exact app/version and
  phone lines shown before sending, and an offline draft that
  stays on the phone. Sending hands the report to your own
  email app (addressed to the developer) or share sheet to
  review first; copy is the fallback. Nothing is uploaded or
  sent from inside Gx Galaxy.

## What's new in v0.19

- **Scrollable cards**: Help, What's new and every pop-up
  card scroll inside a capped area while the title and
  buttons stay pinned on screen; Back or a tap outside
  closes the card. The in-game help/picker mini windows
  scroll the same way under their pinned header.

## What's new in v0.18

- **Back stays in the app**: sub-pages return to their
  parent, the setup wizard steps back, a Games search
  clears, Games/Settings return to the Lobby, and only at
  the Lobby does Back exit, on a second press. In a game,
  Back closes the game bar, wings, mini windows and
  full-screen covers instead of reaching the game.

## What's new in v0.17

- **Less scrolling**: Settings (only Start here open) and
  each game's page (only Profile open) collapse secondary
  sections behind tappable headings; Lobby Game watcher
  collapsed; Games search + Add a game in one row; compact
  cards, buttons and game rows.
- **Help in one place**: one Help button in the Lobby top
  bar and in Settings opens the full guide; main screens
  keep only a tiny hint.
- Works offline — online only adds AI Chat, mini browser,
  update checks and ping, labelled where they live.

## What's new in v0.16

- **Clearer start**: Settings begins with Help and groups
  everything under Start here / Your games / Look & feel /
  Advanced instead of one flat list.
- **Simple guide**: plain-English "How Gx Galaxy works"
  (Settings → Help, Lobby empty state) — add a game,
  BOOST & PLAY, game bar, and No root / Shizuku / Root in
  plain words. In development — early build, free to try.
- **Empty states with a next action**: Lobby and Games offer
  Add a game, search with no match offers Clear search, the
  app picker says when everything is already added.
- **Consistent labels**: No root everywhere (was Non-root),
  Choose a mode, Setup — permissions, Add a game.
- Works offline — online only adds AI Chat, mini browser,
  update checks and ping, labelled where they live.

## What's new in v0.15

Feature wave; the paused non-root auto force-stop parade
was not extended, and there are no home-screen widgets.

- **Appearance — Light / Dark / System** (Settings →
  Appearance & Lobby theme): Dark stays the default
  cockpit; Light is a real theme for the app's pages
  (cards, tab bar, dialogs, light status/nav bars, the
  Lobby resting on a plain light background instead of
  the starfield); System follows the phone's night mode.
  The in-game bar and wings stay dark over games in every
  mode, and the copy says so.
- **Accent themes:** six accents now (Violet, Cyan,
  Magenta, Emerald, Amber, Rose), tinting the ring,
  gauges and BOOST & PLAY as before, plus tabs, links and
  highlights. Bright accents darken in Light mode so text
  stays readable.
- **Haptics:** small touch feedback on buttons, tabs,
  switches and game-bar tiles, with a Settings switch;
  the phone's own touch-feedback setting still wins.
- **Animations:** press feedback is now actually attached
  to every page's clickable views, and page rows rise in
  staggered (first ten only, so long pages never make
  anyone wait). An Animations switch in Settings; the
  system animator scale is honoured on top.
- **What's new:** shown once after an update (never on a
  fresh install — the wizard is that first run), and
  readable any time in Settings → About.
- **Crash report copy:** Settings → Last crash report
  gains one-tap Copy beside Share and Clear.
- **Per-game profiles, completed:** profiles already
  persisted per package and applied on launch (perf mode,
  Game Focus/DND, chips, crosshair and the rest); v0.15
  adds explicit per-game **Boost on launch**, **Game bar
  on launch** and **FPS overlay** switches (defaults keep
  the old behaviour), honoured by Boost & Play, direct
  launches and the watcher alike.
- **FPS overlay (honest):** a per-game frame-rate pill.
  With a live Shizuku/Root helper it shows true game FPS
  measured via `dumpsys gfxinfo … framestats`. Without a
  helper no app can read another game's FPS, so the pill
  shows the display's cadence measured from Choreographer
  frame times, labelled "Display n fps measured · not
  game FPS" — never dressed up as game FPS.
- **Quick Settings tile:** "Gx game bar" toggles the bar
  (Boost lives inside as Optimize) for the Lobby's picked
  game from the shade; with no game picked or no
  draw-over-apps permission it opens Gx Galaxy instead of
  failing silently. Settings explains how to add it.
- **Offline-first copy:** Settings gains an "Offline
  first" card ("Works offline — online just makes it
  better", what online adds, and the current connection
  state); AI Chat and the mini browser are labelled
  online-only where they live, AI Chat refuses gracefully
  offline (a local-network endpoint still works), and the
  mini browser shows a plain offline page instead of a
  browser error. Nothing nags or blocks offline.

## What's new in v0.14

Audit-and-fix release; no new features, and the paused
non-root auto force-stop parade was not extended.

- **Update popup crash fixed:** the daily check's callback
  can arrive on its network thread, and the popup was shown
  from there — it now always hops to the UI thread, and a
  finishing/destroyed activity never gets a dialog.
- **Update checker fault isolation:** a failed daily check
  no longer spends the once-a-day slot (it retries next
  open); a primary catalogue that answers but does not parse
  now falls through to the fallback catalogue; a remembered
  update with no safe https download link is never offered;
  downloads refuse non-https links, and a refused installer
  launch reports plainly instead of crashing.
- **Launch guards:** BOOST & PLAY, Record taps, the point
  picker and template capture now survive a game that was
  uninstalled/disabled or a refused overlay start, with a
  plain toast instead of a crash.
- **Honest labelling:** Settings → About now reads
  "In development — early build, free to try" and credits
  CJVFX · ZGDNEXT. Tab items carry content descriptions and
  a selected state for accessibility services.
- README caught up: version, the ceejvfx catalogue home
  (v0.13 moved the update check there, keeping the old
  catalogue as fallback), and this section.

## What's new in v0.12

- **New launcher icon:** the mini host with the violet-cyan core
  ring — matching the new icon family across all five apps.
- **Gx Galaxy has its own ad now:** a 23-second spot in the
  family format — the mini opens the lobby and boosts a game,
  captions explain each beat, and the main form (A2) makes the
  hero moment in the reveal. It ships on the gxgalaxy-v0.12
  release and plays in the Hub.
- The app itself is unchanged from v0.11.

## What's new in v0.11

The presentation wave. v0.10 closed the feature scope; this
wave changes how the app FEELS — the surfaces a player
actually lives in become console surfaces. All art, copy
and visuals are Gx Galaxy's own (violet-cyan identity, the
mascot's two forms, the reactor/core art); the reference
app's formula — landscape, choice-rich, animated — is what
was followed, never its assets, names or wording.

1. **Setup wizard.** First run (and any time from
   Settings) opens a full-screen landscape step flow with
   progress dots: Welcome → Before you start (honest notes:
   Play Protect may warn about sideloaded apps; official
   and free, from our GitHub; no account, nothing
   collected; permissions asked one by one) → Player
   profile → Access (Non-root / Shizuku / Root cards with
   live status) → Permissions (six accesses, each tagged
   Required / Recommended / Optional with a one-line
   purpose, a Grant button and an "X of 6 granted" count)
   → Glass effect → Panel style → Screen mode → You're
   all set (summary chips). Skippable from every step,
   resumable where it stopped (the step is stored), never
   traps the user; returning from a system grant screen
   rebuilds the step so statuses tell the truth.
2. **Player profile.** An offline name + avatar (the
   mascot's main form, her mini form, Bo, or a photo picked
   from the phone — copied into private storage). The
   avatar + name ride the Lobby's top bar as a player chip;
   the name and the avatar choice travel in exported
   backups (the photo file itself is listed among the
   files a backup does not include, like cover art).
3. **Console Lobby.** In landscape with Screen mode =
   Console (the default), the Lobby is a console: a cover
   rail down the left (cover art or icon, name, a glowing
   card for the featured game), the **Gx core** in the
   centre — our reactor ring grown a faceted crystal heart
   that turns slowly — with the game's icon riding it and
   the live gauges (CPU / GPU / RAM / battery) as HUD
   readouts underneath, and on the right the featured
   game's big cover, its name in big italic type, its real
   stats, and a slanted **blade BOOST & PLAY** button. A
   slim icon rail (companion, Career, Games, Settings)
   closes the right edge. Compact screen mode keeps the
   v0.3 split layout; portrait is unchanged. The top bar
   gains the player chip and a session timer beside the
   clock and battery.
4. **Launch theatre.** BOOST & PLAY no longer shows a
   dialog: a full-screen landscape sequence takes over —
   starfield, the Gx core, a big percentage, and step lines
   that appear as each REAL step completes (mode set,
   preload result, the clean-up with its real force-stop /
   stop-request counts, Game Focus, the refresh pick at its
   real Hz — a line exists only for a step that ran),
   closing on the measured result ("620.0 MB of memory
   cleared" style, from the real before/after figures).
   Tap to skip; Battery saving shortens the hold; when the
   game opens, the bar's own launch animation steps aside
   because the theatre already played.
5. **Console Deck panel style.** A fourth in-game bar
   style: a wide bottom-centre deck with angular clipped
   corners — CPU wing left, GPU wing right, the brand,
   a live clock and battery in the centre, the FPS chip
   and status under them, the tiles paged in wings of six
   with dot indicators, then the Game Focus segment, the
   four quick toggles, the volume/brightness sliders and
   the music row. Galaxy / Compact / High contrast are
   untouched; the Deck is offered in the wizard, in
   Settings → Game bar style, everywhere styles are picked.
6. **Achievements + Career page.** Six local achievements
   (Seasoned player, Game collector, Marathon, Night owl,
   Time well spent, Regular) with Bronze / Silver / Gold
   frames, folded from the session log on the phone — no
   server. An unlock raises a toast and the companion
   celebrates in the game. The **Career page** (landscape,
   from the console rail or Settings) shows the player
   card, a drawn bar chart of the last 7 days' playtime,
   all-time totals, per-game totals with a **notes field
   per game**, and the achievements grid with live
   progress. History from before v0.11 is seeded silently —
   nobody is spammed for old games.
7. **Coach-mark tour.** After the wizard, a short tour
   (games rail → Boost & Play → companion → Career →
   Settings) dims the Lobby and points at each surface
   with a ring, an arrow and one line of text. Shown once;
   re-runnable from Settings ("Take the Lobby tour
   again"). A step whose target is not on screen is
   skipped, never pointed at nothing.
8. **Glass, wired.** The wizard's glass choice is real:
   with glass on, slide-over panels and the tab bar wear
   the frosted surface; with it off they go solid — the
   honest note rides along in the wizard (off = lighter
   GPU, cooler, better battery). In-game dialogs stay
   solid either way, per the v0.6 readability rule.

Desktop proof: 498 checks + 6 catalogue checks, all
passing (33 new: the wizard step machine, screen modes,
the launch-step script's honesty rules, achievement
folding/tiers/unlock diffs, career week bucketing and
totals, the by-name greeting, the Deck style row).

## Phone-test checklist (v0.11)

The point of this wave is FEEL — judge it like a player,
not a checklist robot.

0. **Install over v0.10** — no data loss; version reads
   0.11 in Settings → About. On first open the **wizard**
   should appear by itself.
1. **Wizard flow**: walk it end to end. The dots fill,
   Back/Next behave, Skip works from any step. Kill the
   app mid-wizard and reopen — it resumes at your step.
   On Permissions, grant one item and come back: the
   count and the row update without restarting the app.
   Pick a photo avatar — it should show in the tiles, the
   Lobby chip and the Career card. Finish: the tour
   offers itself.
2. **Console Lobby**: hold the phone sideways. The cover
   rail scrolls, the core turns, the featured game's
   cover and big italic name sit right, BOOST & PLAY is
   the blade. The player chip shows YOUR name + avatar;
   the session timer ticks. Re-run the wizard from
   Settings and switch Screen mode to Compact — the
   classic split returns. Portrait still works as before.
3. **Launch sequence**: BOOST & PLAY a game. The theatre
   takes the whole screen; the percentage climbs WITH the
   step lines, and the lines match what your tier really
   does (helper live: force-stop counts; non-root: stop
   requests; no helper + a refresh pick: NO refresh line).
   The last line states the real cleared figure. Tap
   mid-sequence: it skips. Battery saving mode: shorter.
   The game opens and the bar arrives WITHOUT the old
   launch animation replaying.
4. **Console Deck**: Settings → Game bar style → Console
   Deck, then open the bar in a game (landscape AND
   portrait). CPU/GPU wings read live, the clock ticks,
   the dots page the tiles, Focus/toggles/sliders/music
   all work, and the deck sits bottom-centre, clear of
   the game.
5. **Greeting by name**: start a session with a name set —
   the companion's first line uses it. Clear the name
   (wizard → profile) and repeat: a plain line, no hole.
6. **Achievements**: play a first session (or cross any
   threshold): a toast names the unlock, and in the game
   the companion celebrates it. Career page: the week's
   bars match your real play, the frames match your
   history, a note saved on a game is still there when
   you come back.
7. **Tour**: finish the wizard once — the tour runs over
   the console Lobby and every ring lands on its target.
   Settings → "Take the Lobby tour again" replays it.
8. **Glass**: wizard → Glass off: the tab bar and the
   slide-over panels go solid; Glass on: frosted again.
   On your phone, off should feel a touch lighter when
   panels open.

## What's new in v0.10

Wave 4 — the final wave of the parity plan: the study's
DECIDE list, decided and built (or honestly noted). Eleven
items:

1. **Input mapping — framework tier.** Per game (game page →
   Input mapping, behind the same ban-risk warning gate as
   macros): up to four floating **trigger buttons** over the
   game — drag to place, tap to fire a tap at a stored point
   (set by tapping in the game through a one-tap picker),
   play the game's macro, or rapid-fire while held (1–20/s).
   With a Shizuku/Root helper live, taps are injected through
   the helper's `input` tool and a macro can play back as a
   timed sequence of injected taps; without one, the
   accessibility service makes the same taps. The native
   evdev tier is documented in the Access matrix as not
   shipped (needs a native input pipeline), never faked.
2. **Session recap card.** When a session of a minute or
   more ends, a notification offers the recap: duration, FPS
   average/peak/lowest with 1%/5% lows and stutters where
   measured, peak temperature, average power, battery used,
   the boost outcome, the day's total. In the app: game page →
   Sessions → "Session recap", with a **Share the recap card**
   button that draws the card to a PNG and shares it. Figures
   the session did not measure are not lines — nothing
   invented. The notification can be switched off on the
   recap page.
3. **In-app Album.** Settings → Album: everything in
   Pictures/GxGalaxy and Movies/GxGalaxy (screenshots,
   recordings, GIFs), newest first, Today / Earlier, with
   thumbnails, an in-app viewer/player, Share and Delete.
   Listed straight from the folders the captures already use
   — no new permission.
4. **Session time reminders.** Per game: Off / every 15 /
   30 / 45 / 60 / 90 / 120 minutes. When one comes due in a
   session, a small pill shows "You've been playing for …"
   and the companion speaks. Separate from the daily limits;
   reminders never block anything.
5. **AI Chat (your own key).** Settings → AI Chat: an
   OpenAI-compatible endpoint field, a model field and your
   own API key. No key ships with the app and nothing is
   proxied — the phone talks straight to the endpoint you
   typed. The key lives only in the app's private storage
   and is excluded from backups by name. Chats are kept in
   memory only. An http:// endpoint (a local server) is
   allowed, with a plain note that it sends the key
   unencrypted.
6. **AI Trigger.** Per game, in Input mapping: capture a
   small template in the game (a draggable square over the
   button, cropped from a captured frame), pick the match
   strength (60–98%) and the action (tap the match / play
   the macro). During sessions the overlay checks a
   downscaled frame every ~2.5 s with simple template
   matching — described as exactly that in the app — and
   fires with a cooldown. Ban-risk warning gate applies.
7. **sysctl recipes.** Settings → Kernel values: the common
   kernel values read through the helper, and a copyable
   recipe script in the AOSP recipe's spirit — every write
   line commented out, current values shown so a write can
   be undone. Generate-only; the app never writes these.
8. **Texture Quality via ANGLE.** Per game, in the Root /
   Shizuku extras: the system's own ANGLE driver-selection
   lists — System default / ANGLE / Native — read and
   written through the helper, with the live status shown.
   Honestly framed as a GL driver choice: Vulkan games
   ignore it, and the beta-grade ANGLE feature overrides
   some apps write are not offered (per-ROM, unstable).
9. **Frame Generation — honest note only.** The Access
   matrix and the game page say it plainly: inventing
   in-between frames needs vendor/system support inside
   the graphics stack; an app cannot add it. There is no
   frame-generation switch anywhere in this app.
10. **Video/GIF lobby wallpapers.** Lobby theme → Custom:
    pick a video or a GIF (SAF); it plays muted and looped
    behind the Lobby (TextureView for video, a small
    Movie-backed view for GIFs), centre-cropped. With the
    phone's battery saver on it rests as a still frame;
    an unreadable file falls back to the drawn themes.
11. **Virtual-display floating windows — honest note
    only.** The reference app's private virtual display is
    hosted by a shell-side server on non-public display
    APIs; Gx Galaxy's helper runs public shell commands
    only, so the matrix marks it Not in this build in
    every mode and points at the shipped route: freeform
    floating windows.

**Parity status.** The study's matrix counted 80 features:
6 HAVE · 32 PARTIAL · 42 MISSING at study time. Waves 1–4
have since landed the large majority of the buildable
remainder — monitoring depth (FPS results with lows,
stutters, power and temperature; CPU telemetry), the
character system with packs and the mini companion,
barrage, panel styles, the Task Manager, backup/export,
the music playlist, event-driven detection, the Hunt
lens, kernel depth, screen presets, the AOSP recipe,
preload, Thermal Advance and Max+, and now the whole
input-mapping family, recaps, the Album, reminders, AI
Chat, the AI Trigger, sysctl recipes, ANGLE driver choice
and custom lobby wallpapers. What remains out is out on
purpose and labelled in the app: true frame generation
and virtual-display floating (vendor/system territory),
the native evdev injection tier, ANGLE feature overrides,
and the reference app's store/account surface (plugin
store, cloud sync, sign-in) — Gx Galaxy has no accounts
and no store, by family design.

## Phone-test checklist (v0.10)

0. **Install over v0.9** — no data loss; version reads
   0.10 in Settings → About.
1. **Trigger buttons**: on a game's page accept the
   warning (if not yet), open Input mapping, add a trigger,
   set its tap point in the game, turn the buttons on, and
   start a session: the button floats, drags, and tapping
   it taps the stored point. With Shizuku live, repeat —
   the tap should land the same way through the helper.
   Rapid fire: hold the button and count the taps feel
   right at the set rate; dragging it cancels the fire.
2. **Recap**: play a session over a minute with the
   watcher on, leave the game: the recap notification
   appears with real figures; tap it — the card opens.
   Game page → Sessions → Session recap shows the same
   card; Share produces the PNG. A session with no helper
   shows no FPS lines (honest), not fake ones.
3. **Album**: Settings → Album lists your Gx screenshots,
   recordings and GIFs; open one of each kind, share one,
   delete one (it disappears from the folder too).
4. **Reminders**: set a game to "Every 15 min", play past
   15 minutes: the pill appears and the companion speaks
   (when she is on). Set it back to Off: silence.
5. **AI Chat**: without a key, Send explains a key is
   needed. Paste your own key (and endpoint/model if not
   OpenAI's), Save, send a message: the reply lands in the
   transcript. Leave the page and return: the conversation
   is gone (by design). Export a backup from Settings →
   Backup and search the file: your key is NOT in it.
6. **AI Trigger**: capture a template over a stable
   on-screen button, turn the trigger on, and watch it
   fire when the button appears (threshold ~85 first;
   lower it if a restyled button is missed). Check the
   cooldown: a button that stays on screen fires once,
   not repeatedly.
7. **sysctl**: Settings → Kernel values fills in with the
   phone's real values (helper live); Copy the recipe and
   confirm every write line starts with "#". With no
   helper, values read as not read — no invented numbers.
8. **ANGLE**: with the helper live, set a GL game to
   ANGLE, relaunch it, and check the status line reads
   ANGLE; set it back to System default and confirm the
   status returns to "System decides". A Vulkan game is
   unaffected either way (expected — the page says so).
9. **Wallpaper**: pick a short video: the Lobby plays it
   muted and looped behind the content; pick a GIF: it
   animates. Turn the phone's battery saver on and reopen
   the Lobby: a still frame instead. "Use the drawn
   themes instead" restores the starfield.
10. **The honest notes**: Access mode shows Frame
    Generation and Virtual-display floating windows as
    "Not in this build yet" in all three modes, with the
    reasons — and no switch anywhere pretends otherwise.

## What's new in v0.8

Wave 2 of the parity plan: the character-and-presence
wave. Eight items, all our own implementations and
formats:

1. **Character system.** Gx Galaxy now has its own
   character pack format: a zip whose `gxpack.json`
   manifest is validated FIRST — format and version,
   a plain pack id, both forms named as safe relative
   paths, every referenced file present in the zip, and
   nothing in the zip the manifest does not name (the
   manifest-first lesson from the decompile study,
   applied to our own schema). The manifest also carries
   an anchors table in our format (named points per form,
   coordinates 0..1) for future outfit/effect anchoring,
   and per-event lines. The bundled pack is our mascot in
   her two forms — main (the A2 art Carl approved) and
   mini (C2) — downscaled to ~179 KB of WebP assets so
   the APK stays lean, plus her anchor table. Settings →
   **Character** shows the full form on a stage card with
   the mini beside her name, lists packs (built-in +
   imported), switches the active one, removes imported
   ones, and imports new packs with the validator's
   verdict shown word for word. She has no name yet in
   any copy — she is "Gx Mascot" until Carl names her.
2. **Mini companion overlay.** During sessions (never on
   manual bar opens), the active character's mini form
   sits at the screen's edge: draggable (position
   remembered), tap to open the bar. She speaks in little
   speech bubbles on four game moments — session start,
   boost done (parade finish, parade fallback, wing
   Optimize), low battery (once per downward crossing of
   20%, re-armed above 25%), and the ping warning (riding
   the existing ping pill's episode logic). Lines are
   ours, playful plain English, rotated per event; a pack
   may bring its own lines per event and they win over
   the built-in pool. Toggles: per game (default on) and
   a global master switch on the Character page.
3. **Barrage bubbles.** A per-game toggle (default off):
   the companion's lines also drift across the top of
   the game as barrage bubbles. Deliberately cheap — one
   container window, at most 3 plain text views alive,
   2 lanes, a single translation animation each; the
   pure Barrage model decides capacity and lifetimes
   (5–9 s by line length) and drops lines when full
   rather than queueing.
4. **Panel styles.** Settings → Game bar style: three
   looks for the bar, wings and every picker — **Galaxy**
   (the current gradient style, unchanged), **Compact**
   (flat surfaces, tighter padding, smaller type, quiet
   1.8dp wing glow) and **High contrast** (near-black
   fills, strong cyan edges, bigger type, 4.5dp glow).
   One global pick; every popup/tile surface resolves
   through the style, and the v0.6 rule still holds —
   dialog windows stay fully opaque in every style.
5. **Launch animation + UI sounds.** A real session
   start now opens with a ~1 s drawn welcome — the
   lobby's starfield and reactor ring with the wordmark,
   over the game; a tap dismisses it, Battery saving
   mode never shows it, and Settings can turn it off.
   UI sounds (Settings, OFF by default) add small
   synthesized ToneGenerator blips — no audio assets —
   for bar open and tile taps.
6. **Task Manager.** Settings → Task Manager lists
   running apps with honest numbers: with the Shizuku/
   root helper live, real per-process memory (PSS parsed
   from `dumpsys meminfo`, biggest first); without one,
   the list is ordered by last use and the page says
   plainly that no honest memory figure exists there.
   Stop runs the same ladder as everything else (helper
   force-stop → one-app accessibility parade → Android's
   background stop, the last now backed by the
   KILL_BACKGROUND_PROCESSES permission) and the same
   protections: never-close (Safe list + templates),
   system apps and Gx Galaxy itself show their reason
   instead of a Stop button.
7. **Backup / export.** Settings → Backup exports every
   setting — profiles, macros, templates, the session
   log, lists and switches — as one JSON file (typed
   entries, so booleans come back booleans), and imports
   it back behind a preview dialog that counts what the
   file holds. Honest exclusions, enforced in the format
   itself: transient state (parade counts, the watcher
   marker, freeform prior values, Wi-Fi lock state)
   never travels, and files never travel — cover
   pictures and character-pack art are listed by name
   under "filesNotIncluded" and shown in the preview.
   Foreign files and newer format versions are refused
   with the reason.
8. **Music playlist.** Settings → Music playlist: pick
   audio files once (SAF, read permission kept). In a
   session, when a playlist exists the bar's Music tile
   (portrait and wings) opens the playlist player —
   current track, Play/Pause, Prev/Next with wrap,
   tap-to-play from the list, auto-advance on track end,
   a quiet toast when a file has gone missing. With no
   playlist, the tile behaves exactly as before (the
   media-session music line).

## Phone-test checklist (v0.8)

0. Install v0.8 over v0.7 (same key — Update, not a
   fresh install). Older checklists still apply where
   you have not run them.
1. **Character page**: Settings → Character — the
   mascot's full form fills the stage card, her mini
   sits beside her name, the anchor list shows, and the
   built-in pack reads "in use".
2. **Broken pack import**: import any ordinary zip (a
   photo zip, anything) — it must be refused with the
   validator's reasons listed (no manifest, or the
   specific problems), and nothing new appears in the
   pack list. (A valid pack needs gxpack.json + the two
   art files it names — Muse can build you a test pack
   on request.)
3. **Companion**: start a session (BOOST & PLAY or the
   watcher). She appears at the left edge after the
   launch animation, says a session-start line, drags
   where you leave her (and stays there next session),
   and a tap opens the bar. Turn her off per game and
   globally and confirm both switches win.
4. **Companion lines**: run the wing Optimize (or a
   Performance parade) — a boost-done line. Let the
   battery cross under 20% in a session — one
   low-battery line, not a stream of them. On bad Wi-Fi,
   the ping warning brings her line with the pill.
5. **Barrage**: turn Barrage bubbles on for a game —
   her lines now also drift across the top, never more
   than a few at once, and the game stays smooth.
6. **Panel styles**: switch to Compact — bar, wings and
   pickers go flat and tighter; High contrast — black
   fills, cyan edges, bigger type; back to Galaxy — the
   original look, pixel for pixel.
7. **Launch animation + sounds**: a session start shows
   the ~1 s starfield/ring welcome; a tap skips it; a
   Battery saving game never shows it. UI sounds ON:
   soft blips on bar open and tile taps; OFF: silence.
8. **Task Manager**: with Shizuku live — real memory
   figures, biggest first, Stop force-stops through the
   helper; a protected app and a system app show their
   reasons instead of a Stop button. Without a helper —
   the page says memory is unavailable and lists by
   last use; Stop uses the parade or Android's stop and
   reports which.
9. **Backup**: export a backup (share sheet opens with
   gx-backup.json), change a setting, import the file —
   the preview counts profiles/macros/sessions and
   lists any cover/pack files by name; after Import,
   the changed setting is back. Importing a random JSON
   file is refused with the reason.
10. **Playlist**: Settings → Music playlist → Add songs
    (pick 2–3). In a session, the Music tile opens the
    playlist: Play works, Next/Prev wrap, tapping a
    track plays it, and the next song starts by itself
    when one ends. Delete the playlist (remove all) and
    the tile goes back to the old music line.

## Phone-test checklist (v0.7)

0. Install v0.7 over v0.6 (same key — Update, not a
   fresh install). Older checklists still apply where
   you have not run them (v0.6 items first if pending).
1. **Start gate**: turn OFF "Draw over other apps" for
   Gx Galaxy in system settings, then BOOST & PLAY a
   game — the "Before you play" list appears and Play
   does not proceed. Re-allow it from Setup, come back,
   and the boost starts BY ITSELF. Repeat with Game
   Focus on and DND access off — it should be listed;
   with Game Focus off it should not.
2. **FPS Results**: with Shizuku live and the watcher
   on, play one real MLBB session (a few minutes), end
   it, then open the game's page → FPS results. Expect
   the session with average / peak / lowest, 1% and 5%
   lows, a stutter count, the chart line, and Share CSV
   producing a file another app can open. If your phone
   reports battery current, a power line (~watts) and a
   peak battery temperature line appear too; if it
   doesn't, their absence is correct, not a bug.
3. **CPU chip**: in that same session, the chips should
   show "CPU n%" changing as the game loads and idles —
   whole-phone load, so it moves with everything, not
   just the game.
4. **Cover**: on any game's page, Pick a cover picture,
   slide the band, save — the Lobby hero and that game's
   rail tile now wear it, and the ring/figures stay
   readable over it. Remove the cover — the plain design
   is back.
5. **Templates**: Settings → App Templates shows your
   Safe list as the first template. Make a second one,
   put a chat app on its close-at-start list, start a
   watcher session — the Templates page afterwards shows
   the close result line, and the chat app was closed
   (unless it is also protected — protection wins).
   Export the file, then Import it back: the preview
   lists names and counts before anything is replaced.
6. **Wi-Fi lock**: turn it on for a game, play on Wi-Fi,
   and check the game's page after: "Last session: the
   Wi-Fi lock was held." (or "refused" — either is a
   truthful answer for your phone).
7. **Recorder settings**: set a game to 720p / 60 fps /
   16 Mbps, record from the bar, and check the saved
   video's details in your gallery — it should match
   the picks, and the watermark (if on) still shows.
8. **Dexopt**: in a game's Root / Shizuku extras, tap
   "Optimize this game" — a success line ("Compiled…")
   or an honest helper failure, never silence.
9. **Charging control** (Root tier is the realistic
   one): Settings → Shell tools → Charging control. If
   your phone exposes a switch node, Pause asks with
   the heat warning first; charging pauses; Resume and
   Restore both work. If it shows "not available here",
   that is the honest answer for this phone.
10. **Dual Press**: Settings → Open the game bar with →
    turn on Dual Press Launch. In a session, hold BOTH
    side edges ~half a second — the bar opens. Release
    early and it must not. (If you also use a side
    swipe trigger, expect the noted edge sharing.)

## What's new in v0.6

Carl phone-tested v0.5 in Mobile Legends — the session
crash is gone — and sent screenshots with four complaints,
plus one more ask while the build was open. All five are
addressed here, each by its mechanism:

1. **The wings are full-bleed now.** They sat inset with
   dead margins because an overlay window without a
   display-cutout mode is laid out *away* from a punch-hole
   — on Carl's phone the whole overlay was pushed ~30 dp
   off the holed edge. Every overlay window now declares
   `LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS` (API 30+;
   `SHORT_EDGES` on 28/29), so the wing surfaces span the
   full display, flush with both screen edges. Only the
   surfaces go under the hole: the wing content, the
   top-left shortcuts and the status pill keep the
   cutout's safe-inset distance (`DisplayCutout` insets,
   read per wing build). The portrait bar is a centred
   floating panel by design; it gets the same window mode,
   so nothing about its placement is inset by the hole
   either.
2. **Popups are solid.** The float picker rendered
   see-through over the left wing. Root cause, in the
   shared mini-window machinery: every mini — pickers
   included — applied its *remembered per-window opacity*
   (`root.setAlpha(saved.opacityPct)`), and the float
   picker's kind had a ~half opacity remembered from an
   earlier slider test, so the "picker" opened at half
   strength over the gauges; its card fill was also a
   theme-attr colour (`?attr/appSurface`), one bad
   resolution away from the same trick. The fix splits
   minis in two: **dialog windows** (float picker,
   timer/stopwatch chooser, range editor, GIF picker, AFK
   help, record chooser, game switcher, text reader) are
   pinned to alpha 1.0, show no opacity control, and ignore
   a remembered opacity (their next save writes 100 back,
   healing the stored value); **tool windows** (notes,
   calculator, timer, browser, magnifier) keep the opacity
   feature. Every overlay popup surface — minis, the
   portrait bar, the wing quick cards, the parade windows,
   the macro tap bar — now uses the new `popup_bg`:
   hardcoded opaque colours (never a theme attr), a
   violet→cyan gradient edge, and an elevation shadow on
   the mini cards. A popup also can no longer open taller
   than the screen: after measuring, its height and
   position are clamped into the display (in landscape the
   picker's 300 dp list alone used to push its bottom off
   the screen).
3. **Tiles answer the finger.** Wing and bar tiles used
   `btn_soft`, a plain shape with no pressed state, and
   the picker cells had no background at all — nothing
   visibly happened on a tap. Tiles and picker cells now
   use `tile_bg`: a violet→cyan gradient edge with a dark
   violet-to-teal gradient fill at rest, and a clearly
   brighter fill with a cyan edge while pressed; a press
   also dips the tile to 94% and springs it back (drawn
   state drawables + a view animator — no assets).
   Battery saving keeps its calm: no dip there, the
   pressed colours still answer. The unselected
   performance-segment items gained a pressed fill, the
   round shortcuts got the dip too, and every overlay
   switch (bar toggle rows, the wing Crosshair / Game
   Focus cards, the range editor) now wears the family's
   gradient switch track + thumb, so on and off are
   unmistakable.
4. **Floating apps open SMALL.** Tapping a float-list app
   used to open it full-screen on Carl's phone: the intent
   route can only *request* freeform, and the phone's
   freeform support was off. With a Shizuku/root helper
   live, the float now goes through the helper: it first
   reads and remembers the prior values of
   `enable_freeform_support` and `force_resizable_activities`
   (the global settings Taskbar-style launchers use —
   stored as `ff_prior_*`, with a was-never-set flag, so a
   restore can put back exactly what was there), switches
   them on, then runs
   `am start -W -a android.intent.action.MAIN -c android.intent.category.LAUNCHER --windowingMode 5 -n <pkg>/<activity>`
   — the app opens as a small freeform window over the
   game, like the YouTube window in Carl's reference photo.
   The task's id is then hunted in `dumpsys activity
   recents` (pure `FreeformLaunch.parseTaskId`, both the
   `Task{… #id …}` and legacy `TaskRecord{…}` shapes) and
   the window is resized to the remembered FloatBounds —
   best-effort: a dump that does not name the task leaves
   the window at the system's freeform size, still
   floating. If the helper launch fails or the helper
   stops answering, the old intent route runs and the
   toast says the app opened normally — never silently.
   All the new command lines are built by `PrivCommands`
   (validated keys, values, class names — inner-class `$`
   names refused) and checked against the shell server's
   refusal list like every other builder.
5. **Choose how the bar opens.** Settings → **Open the
   game bar with** (mirrored as a card in Setup) is a
   single-choice picker over five triggers: the floating
   icon (default), swipe up from the bottom edge, swipe
   down from the top edge, swipe left from the right edge,
   swipe right from the left edge. A swipe trigger watches
   a thin (~22 dp) invisible strip along that one edge;
   the pure `EdgeSwipe` classifier fires only on a
   deliberate swipe — ~48 dp of travel in the named
   direction, inside a 37° cone. Two honest limits, both
   stated on the settings page: an overlay strip cannot
   hand a touch back to the game once it lands in the
   strip (that is the platform's rule — the strip stays
   thin and hugs one edge for exactly this reason), and
   edge swipes can clash with the phone's own back/home
   gestures, bottom and top being the safest picks on
   gesture-navigation phones. A swipe choice can also keep
   the floating icon via **Also show the floating icon**,
   so nobody can lock themselves out of the bar; the
   watcher's tap-to-open notification remains a third way
   in. The choice is global (not per game) and applies
   from the next session.

Desktop proof: 219 checks + 6 catalogue checks, all
passing (21 new: the EdgeSwipe classifier's directions,
threshold and cone; the FreeformLaunch settings read-back,
launch verdicts and task-id parsing in both dump shapes;
and the new PrivCommands builders, including their
refusals and the every-builder-passes-the-server check).

## Phone-test checklist (v0.6)

0. Install v0.6 over v0.5 (same key — Update, not a fresh
   install). The v0.5 list still applies where you have
   not run it yet (Shizuku FPS first).
1. **Wings flush**: in Mobile Legends (landscape), open
   the bar — both wing panels now touch the left and
   right screen edges and run the full height; no dead
   strip on the punch-hole side. The gauges, shortcuts
   and status pill still sit clear of the hole itself.
2. **Picker solid**: open Floating apps over the wings —
   the picker is a solid dark card with a glowing edge;
   nothing of the wing shows through its text, and its
   bottom (Edit list) is on screen. Same for Timer,
   Range, GIF and AFK off. (The Notes/Calculator windows
   may still be translucent IF you set their opacity —
   that is the tools' own slider, under their ••• menu.)
3. **Tile feel**: press any wing tile and any bar tile —
   it brightens with a cyan edge and dips slightly under
   your finger, and springs back on release. The Crosshair
   and Game Focus switches show a violet-cyan track when
   on, grey when off. In Battery saving mode there is no
   dip, but the colour change still answers.
4. **Float small (Shizuku)**: with Shizuku live (Access
   mode reads ACTIVE), float YouTube (or any video app)
   from the picker mid-game — it opens as a SMALL window
   over the game, near the size you last left it, and its
   own handles move/resize it. First float on a phone
   whose freeform support was off may still open
   full-screen once on some models — float it again; if
   it persists, a reboot after the helper switched the
   setting on settles it. Without a helper, the old
   behaviour (and its honest toast) is unchanged.
5. **Bar trigger**: Settings → Open the game bar with →
   pick "Swipe up — from the bottom edge". Next session:
   no G handle; a short swipe up from the very bottom
   edge opens the bar, and ordinary bottom-edge taps on
   game buttons outside that thin strip play as before.
   Turn on "Also show the floating icon" — both ways in
   now work. Switch back to Floating icon — the strip is
   gone next session.

## What's new in v0.5

Two workstreams in one build: the session-start crash hunt
(Carl hit the system "Gx Galaxy keeps stopping" dialog the
moment a chosen game — Mobile Legends — started, on both
the Boost & Play and watcher paths), and the root/Shizuku
shell backend the app had been honestly missing.

### The crash hunt — what was found

**Confirmed by code inspection:**

1. **`OverlayService.onCreate` registered its capture-result
   receiver without an export flag.** The app targets
   Android 34; on Android 14+, registering a receiver for a
   non-system action (`CaptureService.RESULT_ACTION`)
   without `RECEIVER_EXPORTED`/`RECEIVER_NOT_EXPORTED`
   throws `SecurityException`. `OverlayService` is first
   created exactly at session start — on both entry paths —
   so the process died the moment a game started. Fixed:
   registered with `Context.RECEIVER_NOT_EXPORTED` on
   API 33+, and the registration itself is guarded.
2. **`OverlayService.onStartCommand` called the 2-arg
   `startForeground` unguarded.** Any platform refusal —
   background-start rules on the watcher path, a type
   quirk — threw out of the service and killed the process.
   Fixed: a guarded 3-arg call (explicit
   `FOREGROUND_SERVICE_TYPE_SPECIAL_USE` on API 34+) that
   returns false on refusal; the service then stops itself
   quietly and the process lives.
3. **`showAll()` ran its whole window build unguarded.**
   The `WindowManager.addView` calls were individually
   guarded, but view construction and profile application
   between them were not — one throw anywhere propagated
   out of `onStartCommand`. Fixed: every session-start step
   (handle, chips, crosshair, eye care, filter, circles,
   guards, brightness, tickers, FPS sampler, shell extras,
   parade trigger) now runs through a per-step guard that
   records the failure and degrades only that feature.

**Hardened preventively (no defect confirmed, now guarded
anyway):** the watcher's profile load; `MainActivity`'s
Boost & Play boost run, launch profile load, and overlay
service start; `CaptureService`'s foreground start (plus a
null-NotificationManager guard); the overlay's
notification-channel creation. Game Focus was re-verified
line by line and was already correct: `applyDnd` checks
`isNotificationPolicyAccessGranted()` inside try/catch, so
missing DND access was never a suspect. The wing/gauge
drawing math was re-read and no defect was found there.

**The lawful fallback:** if the overlay's foreground start
is refused from the background, the watcher now checks two
seconds later whether the bar came up; if not, it posts a
tap-to-open notification. Tapping it brings `MainActivity`
forward, which starts the overlay from the foreground
(lawful) and returns the user to the game. A refused start
is a degraded session, never a dead process.

**The crash net (`GxApp` + `CrashLog`):** a default
uncaught-exception handler is installed in
`Application.onCreate`, before anything else runs. It
writes the last crash — timestamp, app version, thread,
a live "session state" note the watcher/overlay keep
current, and the full stack trace — to a private file,
then chains to the system handler. Guarded steps also
record their caught failures there (a CRASH record is not
overwritten by a later caught error for 7 days).
Settings → **Last crash report** shows the record with a
one-tap Share button — that is how future traces travel.

### The shell backend (root / Shizuku)

Ported from the family's working stack in K-Task ZJ /
Pack by CJVFX, re-namespaced (`GXG1` protocol magic,
`gxgalaxy.shell` property): `PrivBackend` with
`RootBackend` (a plain-Java helper, `RootHelperMain`,
started through `su` + app_process) and `ShizukuBackend`
(a user service, `ShellShizukuService`, inside Shizuku's
shell process), speaking the same length-prefixed
`ShellProtocol` over pipes via `ShellClient`/`ShellServer`.
The server refuses any command line with shell punctuation
beyond the fixed shapes Gx sends (Gx's set is slightly
wider than the siblings': the governor write needs `>`).
All commands are built by `PrivCommands` — validated
package names, governor names, number ranges, paths — and
every builder's output is desktop-tested against the
server's refusal list so the two cannot drift. The Shizuku
dependency is the family's `dev.rikka.shizuku:api` +
`provider` 13.1.5; the manual build resolves the same jars
from `shizuku-deps/`.

What it wires up:

- **True FPS.** A `PrivFps` sampler thread runs
  `dumpsys gfxinfo <game> framestats` through the backend
  every ~2 s into the already-tested `GfxInfo` parser and
  feeds the overlay's existing `FpsChip` seam. Values go
  stale after 5 s; any helper failure stops the sampler
  and the chip falls back to the Hz label.
- **Boost tier.** `Boost.run` adds a shell force-stop pass
  over the parade's protected candidate set (never the
  game, Gx Galaxy, launcher, keyboard, Safe list, system
  blocklist). The result names the tier that actually ran
  ("Shell helper (Shizuku)" / "(Root)" / "Standard clean")
  and the Boost dialog, wing Optimize, and parade note all
  report it as-is. The session-start Performance trigger
  prefers this instant path when a helper is live.
- **Per-game extras** (game page → Root / Shizuku extras):
  refresh-rate picks (Off/60/90/120/144) and DPI picks
  (Off/320/360/400/440) stored per game, applied through
  the helper when a session for that game starts and put
  back at session end; freeze/thaw for the game itself
  (`pm disable`/`pm enable`, with a confirm dialog).
  Honest shape, stated in the matrix: `wm density` is
  device-wide, so the DPI applies while that game runs.
- **Settings → Shell tools:** clear all app caches
  (`pm trim-caches` — cache only; `pm clear` is never
  built, app data is never wiped) and, Root only, the CPU
  governor: read, set performance (with the heat warning),
  restore the previously saved governor. The Shizuku shell
  user cannot write the governor, so in Shizuku mode the
  card says exactly that.
- **FLAG_SECURE screenshots.** When a MediaProjection
  screenshot comes back fully black (the secure-screen
  signature) and a helper is live, `CaptureService` retakes
  it with the shell's own `screencap` into the same
  Pictures/GxGalaxy folder.
- **Access mode page, live.** Real detection (Shizuku
  installed / running / needs-permission / ready; root via
  an actual `su -c id` check behind a "Check for root"
  button), pick-the-mode buttons, the permission-request
  flow (denial is a displayed state, not an error), and
  the matrix folded with the live tier by `PrivCaps`: a
  mode above the tier that answers reads "Not the active
  way in" instead of pretending. Non-root stays the
  default; every backend call runs off the main thread,
  and every failure invalidates the cached backend and
  degrades to the Non-root path with a plain note.

Desktop proof: 198 checks, all passing (17 new: command
builders + the server's refusal list, the tier math and
capability→matrix mapping, and a real ShellClient↔
ShellServer conversation over pipes running the widened
Gx command shapes).

## Phone-test checklist (v0.5)

The crash first:

1. Install v0.5 over v0.4 (same key — it must offer
   Update, not a fresh install). Open Mobile Legends the
   way that crashed before — Boost & Play AND by just
   opening the game with the watcher on. The "keeps
   stopping" dialog must not appear; the game bar should
   come up. If anything still goes wrong: Settings →
   Last crash report → Share, and send the report — it
   now contains the real stack trace.
2. Watcher ON + open a game from the launcher while Gx
   Galaxy is closed: bar appears. (If a phone refuses the
   background start, a "game bar could not open" notification
   appears instead — tap it: the app opens, starts the bar,
   and puts you back in the game.)
3. Session start with permissions missing, in any mix
   (DND access off, notification access off, overlay
   permission off): no crash; the affected feature alone
   is off, the rest of the session works.

Shizuku:

4. Set up Shizuku (Access mode page has the guide), start
   it, tap "Allow Gx Galaxy in Shizuku", allow, then
   "Use Shizuku". The card must read ACTIVE.
5. In a game, the bar's first chip must read "FPS n" with
   a live number while playing (not Hz). Stop Shizuku
   (force-stop the Shizuku app) mid-session: the chip
   falls back to Hz and nothing crashes.
6. Boost & Play a game: the result must say
   "Clean tier used: Shell helper (Shizuku)" and a
   force-stopped count above zero (with recent apps to
   stop). The wing Optimize reports the same tier.
7. Game page → Root / Shizuku extras: set a refresh-rate
   pick the phone supports, start the game — the panel
   follows; end the session — the pick is put back.
   Freeze the game from its page: its icon greys out and
   it will not open; thaw it back from the same page.
8. Settings → Shell tools → Clear all app caches runs
   and toasts success. (Governor rows are Root-only and
   say so here.)
9. Screenshot a screen that blocks capture (e.g. a
   banking app's screen): with Shizuku live, the saved
   shot is the real picture, not a black frame.

Root (this phone is rooted — Magisk):

10. Access mode → "Check for root" → Grant in Magisk →
    "Use Root". Card reads ACTIVE.
11. Repeat 5–8 in Root mode: FPS reads FPS, boost tier
    says "Shell helper (Root)".
12. Settings → Shell tools shows the current CPU
    governor; "Set CPU governor to performance" asks with
    the heat warning, sets it (the read-back changes),
    and "Restore the previous governor" puts it back.

## What's new in v0.4

Eight additions, each modelled on a feature of the big
game spaces (RedMagic, Xiaomi, Samsung, ROG) and rebuilt
the Gx Galaxy way:

1. **Ping warning.** The overlay's rolling ping now feeds
   a pure episode watcher (`PingAlert`): when the ping
   stays at or above the game's threshold (profile setting,
   default 100 ms, 0 = off) for about five seconds, one
   small dismissible "Connection unstable — ping N ms"
   pill appears under the chips. One pill per bad spell,
   a 60-second cooldown against flapping, and recovering
   below the threshold re-arms it.
2. **Ability range circles.** Up to three drawn rings the
   player places around their character to judge skill
   range. The bar's **Range** tile opens edit mode: drag
   the rings on the game, set each one's radius (40–300 dp)
   and colour (the family palette), then Done locks them.
   Stored per game (position as screen permille, so
   rotation/resolution changes keep the placement).
3. **Multiple stopwatches.** The **Timer** tile now opens
   a chooser: the existing countdown timer, or up to four
   floating stopwatch chips. Chips are draggable, tap
   starts/stops, long-press resets (at zero, removes), and
   they keep counting while the bar is closed.
4. **Screen filters.** Per game: None / Bright / Saturated
   / Night / Scout, applied automatically by the profile,
   cycled by the bar's **Filter** tile, intensity 10–80%.
   Honest framing, in the UI too: a filter is a translucent
   colour wash — it tints the picture; it cannot truly
   re-grade or invert the game.
5. **GIF maker.** The bar's **GIF** tile: pick a recording
   from Movies/GxGalaxy, trim start + length (up to 5 s),
   and get an animated GIF at 480 px wide, ~10 fps, in
   Pictures/GxGalaxy, with a Share action. Encoding is a
   compact pure-Java GIF89a writer (`GifEncoder`, fixed
   256-colour palette, LZW) — no new libraries.
6. **AFK screen off.** The **AFK off** tile explains, then
   starts: a true-black cover (OLED pixels off), a wake
   lock so the game keeps running, a tiny dim clock that
   drifts position against burn-in, and touch-and-hold
   (~1 s) to wake. The help says it plainly: on LCD the
   panel still glows slightly; the game keeps running
   because the device does not sleep.
7. **Lobby themes.** Settings → Lobby theme: four drawn
   space backgrounds (Nebula Violet, Deep Cyan, Crimson
   Drift, Emerald Void — gradients, nebula blobs and a
   seeded starfield, no images) and an accent (Violet /
   Cyan / Magenta) that re-tints the reactor ring, the
   lobby gauges and BOOST & PLAY. Lobby-only in v0.4 —
   the overlay keeps the family palette.
8. **Capture watermark.** Settings → Captures (default
   OFF): screenshots get a small drawn "Gx Galaxy"
   wordmark bottom-right; recordings get the same mark as
   a small overlay window while they run, so it is part of
   the captured picture — the toggle's note says so.

Still open, unchanged from v0.3: the root/Shizuku shell
backend is not in this build (true game FPS, the
force-stop boost tier, force refresh rate, per-app DPI,
freeze, clear-all-caches stay explained-but-inactive).
*(Closed in v0.5 — see below.)*

## Phone-test checklist (v0.4)

0. First, the v0.3 list still applies — above all item 1
   (upgrade with the watcher ON) and the parade / Game
   Focus checks. Then the eight new things:
1. **Ping warning**: set a game's Ping warning low (e.g.
   30 ms) in its profile, play on a normal connection —
   within ~10 s one "Connection unstable" pill appears
   under the chips; tap dismisses it; it does NOT keep
   reappearing while the ping stays bad. Set the warning
   to 0: no pill ever. Set it back to 100: on a healthy
   connection, no pill.
2. **Range circles**: in a game, bar → Range: turn Circle 1
   on, drag it over your character, set radius and colour,
   Done. The ring stays, touch passes through it, and it
   is still placed after the session restarts. Turn on a
   second circle with a different colour.
3. **Stopwatches**: bar → Timer → Add a stopwatch chip:
   tap starts it, close the bar — it keeps counting; tap
   stops; long-press resets to zero; long-press at zero
   removes it. Add up to four; the fifth is refused.
4. **Screen filters**: set Scout in a game's profile —
   the warm wash is on when the session starts. Bar →
   Filter cycles Bright → Saturated → Night → Scout →
   off, with a toast naming each. Intensity slider in the
   profile changes the wash's strength.
5. **GIF maker**: record ~10 s from the bar, stop, then
   bar → GIF: pick the recording, trim a 3 s piece, Make
   GIF — progress counts frames, the GIF lands in
   Pictures/GxGalaxy, plays as an animation in the
   gallery, and Share offers it to other apps.
6. **AFK screen off**: bar → AFK off → Start: the screen
   goes true black with a tiny dim clock; the game keeps
   running (check its state after a minute); a short tap
   does NOT wake it; touch-and-hold ~1 s does.
7. **Lobby themes**: Settings → Lobby theme → Deep Cyan +
   Cyan accent: the Lobby sky changes, the ring and gauges
   turn cyan, BOOST & PLAY follows. The in-game bar and
   wings stay violet/cyan as before.
8. **Watermark**: Settings → Captures → watermark ON:
   take a screenshot from the bar — the saved picture has
   the small Gx Galaxy wordmark bottom-right. Record a
   few seconds — the wordmark window is visible while
   recording and appears in the video. Turn it OFF: new
   captures are clean again.

## Phone-test checklist (v0.3)

1. **Upgrade with the watcher ON**: install v0.3 over a
   v0.1/v0.2 install whose "Watch for games" was left ON
   (or turn it on in v0.2 first, force-stop the app, then
   upgrade). The app must OPEN, show the one-line watcher
   notice once, and sit with the watcher OFF. Turn it on
   again: no vanish, no "not responding"; without usage
   access the switch card says it needs access.
2. Lobby: the reactor ring turns slowly and stops when you
   leave the tab; tapping rail games swaps the ring's icon,
   name and stats; kill and reopen the app — the same game
   is still selected; remove that game from the library —
   the Lobby falls back to the first game. Clock and
   battery % are real.
3. Access mode (Settings): Non-root reads ACTIVE, Shizuku
   and Root read NOT IN THIS BUILD; the matrix lists every
   feature once per mode; the Setup page links into it.
4. Performance parade: with the accessibility helper ON
   and a game profile set to Performance, start the game —
   the parade walks background apps' App Info pages with
   the progress window + STOP; the game, launcher, keyboard
   and Safe-list apps are untouched; the result line and
   the session record show the counts. Repeat with the
   helper OFF: the fallback note appears instead. Switch a
   running session's bar to Performance — same parade.
   Battery saving and Balance sessions never parade.
5. Game Focus: session starts → the bar shows the "Game
   Focus on" chip, DND turns on, a notification is held;
   session ends → DND is back to exactly what it was
   before. Without DND access, the chip carries the
   "needs access" note and tapping it opens Access mode.
6. FPS chip: first in the bar's status row and first in
   the wings' pill, reading "Hz <refresh rate>" — never
   "FPS" in this build.
7. Floating apps: the tile opens the picker in-game; mini
   tools open from it; Edit list opens the Settings editor;
   a picked app floats (freeform phone) at about 60% width
   on the right, and floats at the remembered bounds the
   next time; mini windows resize by the corner handle,
   the opacity slider works, and size/position/opacity are
   still as left after closing and reopening the window.
8. Mode cadence: Performance chips visibly refresh faster
   than Balance, Battery saving slowest; Battery saving
   opens the wings with no entrance motion and a dimmer
   bar.

## Phone-test checklist (v0.2, kept)

1. Lobby gauges show real numbers; BOOST & PLAY on a game:
   boost dialog figures match a before/after look at system
   RAM; the game launches with the G handle visible.
2. In game: handle tap opens the bar; outside tap closes it;
   handle drag persists after reopening the app.
3. Crosshair: enable per game in its profile; check style,
   colour, size and offsets land where expected.
4. Chips: Hz matches the display; ping updates ~every 3 s;
   drain line appears after ~5 minutes.
5. Record (after allowing capture once from Setup): the tile
   offers Screen only / Screen + face camera; video lands in
   Movies/GxGalaxy with mic sound, and the facecam bubble is
   visible in the picture when chosen.
6. Screenshot opens the crop screen; crop + share works.
7. Timer presets beep at zero; Notes save; Calculator maths;
   Browser loads a page; Magnifier shows the centre crop and
   its delay note.
8. Music: with music playing, the Music tile shows the track;
   tap toggles play/pause, long-press skips.
9. Game Focus (was "No disturb"): with DND + notification
   access on and the profile's Game Focus on, a notification
   during the game is
   held (count in the bar) and returns after; DND restores.
   A chat notification with a reply button can be answered
   from the bar's Quick reply section.
10. Floating apps: on a freeform-capable phone the chosen app
    floats; on others it opens normally with the toast.
11. Network guard: consent flow, then a background app has
    no network while the game does; the VPN key icon shows;
    stopping the guard restores traffic.
12. Macros: warning screen first; record taps over a game,
    play them back with the helper on; volume-key arm works
    only while that game is in front.
13. Watcher: open a library game → profile applies; close it
    → a session appears on the game's page.
14. Daily limit: set 1 minute, play past it, relaunch → the
    blocker shows your message.
15. Update check (Settings → About) with no catalogue entry
    yet reads "up to date", not an error.
16. Wings: in a landscape game, tap the G handle — both
    wings slide in, the game stays visible in the centre,
    and tapping the centre closes them. Leaving the game
    leaves nothing on screen. Gauges: battery temperature
    matches a system reading, Hz matches the display's
    refresh rate, free RAM is in the system settings'
    neighbourhood.
17. Wing tools: WiFi opens the system WiFi panel; Lock
    rotation either flips the setting (after "modify system
    settings" is allowed) or opens Display settings with the
    note; Optimize reports before/after free RAM; the Hz
    tile toggles the chips; Record/Shot/Timer/Music/Notes/
    Calculator/Float apps/Touch behave as in the portrait
    bar. Top-left shortcuts open Lobby/Games/Settings on the
    right tab.
18. Status pill: the clock is right, battery % matches the
    status bar, and the network speed moves when a download
    starts and settles near 0 KB/S when the phone is idle —
    it is the whole phone's traffic, so a background download
    counts too.
19. Read text (translator): with capture allowed, Read text
    on a screen with clear text (a chat, a menu) — the
    window shows the words it read. Copy works. Pick
    English → Tagalog and tap Translate: the first time, the
    state line shows the language pack downloading, then
    the translation appears; the second time it goes
    straight to "Language pack ready". Try Japanese or
    Korean text the same way. Airplane mode before the
    first download should end in the plain failure note,
    not a hang or a crash.
20. Portrait games still get the v0.1 panel, unchanged.
