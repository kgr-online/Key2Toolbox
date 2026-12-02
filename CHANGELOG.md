# Changelog

All notable changes to Key2 Toolbox are documented here.

## [Unreleased]

## [5.8.1] - 2026-12-01

### Added

- **Adaptive launcher icon** with a monochrome layer for themed icons.

### Changed

- **The key light follows the BlackBerry Settings option** (adaptive or fixed brightness) instead of a fixed maximum, and updates live when you change it or the screen brightness. It stays off with "only when pressed", which cannot be reproduced here.

## [5.8] - 2026-11-30

### Added

- **Navigation (Display tab), replacing Keyboard Nav Lock, and holding the Toolbelt.** With the Toolbelt on, its visibility drives the rest: while it shows, the capacitive keys are blocked, the on-screen bar and gesture navigation are on and the gesture hint is hidden; while it is hidden (fullscreen apps, lockscreen) the keys work again. With it off, pick Leave to the system, Physical keys, Gestures or Three buttons. Your own bar, mode and hint are restored when you leave a mode or the service stops. Root.
- **Capacitive keys light up again while they are active under the on-screen bar** (the ROM forces their light off whenever that bar is on).
- **Suppress the camera and microphone chip** (Toolbelt screen), next to the location one.

### Changed

- System back gesture under a side strip is off by default.
- QR / Aztec Enlarger: removed the "Test now" card.
- The bar, mode and hint never follow fullscreen: each change makes Launcher3 restart.

### Removed

- The keyboard Nav Lock modes (block while typing, double-tap Back, Disable ALWAYS).

## [5.7.2] - 2026-11-30

### Changed

- **Battery meter moved into the Battery card of the Info tab** (power, charge state, current, energy, time to full, notification switch). The separate System screen is gone.
- **Telemetry Block enrolls newly detected apps on its own** at boot, after an app is installed or removed, and hourly, like "Block all telemetry now". Apps you untick by hand stay out.

### Fixed

- Lists keep their scroll position when you go back from a section.

## [5.7.1] - 2026-11-30

### Added

- **Recents: keep Toolbox running on Close all.** Close all, and dismissing Toolbox's own card, no longer force-stop Toolbox. Android switches off the accessibility service of a force-stopped app, so Recents used to disable the service it runs in. Toolbox's task is now only removed from the list. New switch on the Recents screen, on by default, shown with the Slim List, Masonry and standalone Grid overlays.

## [5.7.0] - 2026-11-28

### Added

- **Recents (Grid): animation speed.** The two-row Grid Overview, which the LSPosed hook builds inside the launcher, now runs faster. The hook scales the animator duration of the launcher process only (Overview open, task launch and dismiss, the fallback Recents activity), on top of the system animator scale, and re-reads the factor each time Overview opens. New slider on the Recents screen, 25 to 150 %, default 60 %. Spring and fling animations are not affected. Only active in Grid mode.
- **MGLRU switch (ZRAM screen).** Turns on the Multi-Gen LRU page-reclaim algorithm that the Key2 ROM ships disabled. It sets `persist.vendor.key2.mglru.enabled`, which the ROM's `key2-mglru.rc` applies to `/sys/kernel/mm/lru_gen/enabled` immediately and again at every boot, so no reboot is needed and the choice persists. If init does not react within a second, the app writes the sysfs file itself. The card only shows on kernels that expose `lru_gen`. Its effect on performance and battery is not assessed by the ROM.
- **ZRAM: 2.5 GB size.** New option between 2 GB and 3 GB. 2560 MiB is what the Key2 vendor `post_boot` script configures on 5 GB+ units, so the stock size can now be restored from the app.

### Changed

- **Adaptive Keyboard Backlight, Lockscreen PIN on Keyboard and Double-Tap to Wake are hidden when the ROM provides them** (detected from the ROM Settings app). Toolbox no longer activates its copy and switches off what it had installed: the `kbd_light.sh` loop and boot script, the `dt2w.sh` boot script, and the PIN daemon, with the accessibility service ignoring the PIN preference. The ROM's own settings and touch/backlight nodes are not written.
- **Boot scripts poll less.** The forced US Wi-Fi regdomain, Location Indicator Off and Extra Dim night-schedule scripts now read first and write only when the value drifted, re-check at growing intervals after boot and then slowly (Extra Dim sleeps until the next edge of its window, capped at 120 s) instead of waking every 30 to 60 s.
- **Nav-button writes resolve the sysfs node once.** Every wake ran four passes (now, +0.6 s, +1.2 s, +2.5 s), each scanning all `/sys/class/input/event*` with a subshell and `cat` per device, about 0.7 s of CPU per wake measured on a unit with nine input devices. The `0dbutton` path is now looked up once and cached, a failed write drops the cache so a changed event index is found again, and on units with no `synaptics_dsx_2` device (the FTS touch panel) the miss is cached for five minutes and the wake passes are skipped. The log no longer reports `success=true` for a loop that matched nothing.

## [5.6.0] - 2026-10-31

### Added

- **QR / Aztec Enlarger (Display), ported from Q25 Toolbox.** Finds a QR or Aztec code on screen and redraws it full-screen on white at maximum brightness (Extra Dim off meanwhile, everything restored on dismiss). Capture is `takeScreenshot` with a root `screencap` retry for FLAG_SECURE apps; decoding is ZXing with a zxing-cpp fallback for small dense codes. Trigger: new Gestures action.
- **Airplane Scheduler (Network).** Several schedules with days of the week, overnight windows, one-shot mode, skip-next and optional Wi-Fi off. Root instead of Shizuku (`cmd connectivity airplane-mode`), exact alarms, re-armed on boot, app update and clock change. State-based: a window end reverts only what the schedule changed. Idea from probecat/airplane-scheduler-app (GPL-3.0); no code copied.
- **Battery Meter (System).** Live power, current, voltage, temperature, energy and time to full, with an optional ongoing notification and a mA/µA workaround. Idea from montafra/beam (MIT).
- **Recents (Masonry, Slim List): per-task action buttons.** Wide Masonry tiles show app info, split screen and screenshot inline next to the close button; 1x1 tiles and Slim List rows reach the same actions through the icon menu. Split screen and screenshot bring the task to the front first, then use the system global actions.

### Fixed

- **Less work around unlock.** SCREEN_ON and USER_PRESENT each queued five root shells for the nav-button reconcile; they now share one burst. IME and nav state are re-read only on window events (they were re-read, with a `windows()` query, on every accessibility event). QR Enlarger frees its enlarged bitmap on dismiss.
- The two notification listeners are labelled "Key2 Toolbox: LED Notify" and "Key2 Toolbox: Ticker" in Notification access (both showed the bare app name).

- **Recents (Masonry): swiping a tile away also removed its neighbour.** `removeView` sends ACTION_CANCEL to a view that is the current touch target before taking it out of its child array. The cancel re-entered the swipe listener, which dismissed again; the outer removal then dropped the next sibling by a stale index, so the neighbour left the grid though its task stayed open. Dismissal is now idempotent and the gesture state is cleared before any removal.
- **Pocket keyboard lock daemon: event-driven keyguard state instead of a 1 s `dumpsys` poll.** The watchdog forked `dumpsys window policy` every second around the clock; measured on-device that cost 176 ms of CPU per second (10.6 s/min with its children, plus the matching system_server binder work) and cut the platform to one short suspend cycle every ~6 s - several %/h of continuous battery drain, day and night, with no wakelock visible anywhere. The new design (`KeyguardStateWriter`): on every SCREEN_OFF/SCREEN_ON/USER_PRESENT the app asks `KeyguardManager` directly and writes `<state> <elapsedRealtime-s>` to a state file via root; the daemon reads it with pure shell builtins (zero forks) while the stamp is fresh, and falls back to the old dumpsys check every 5 s only when the stamp goes stale (app dead, accessibility off, root write failed). Same blocking semantics, same PIN-input safety rule on both sides; the PIN-pref change also triggers an immediate re-write.
  - Transition application only: no chmod churn while idle; trap/restore semantics unchanged.

## [5.5.9] - 2026-10-18

### Added

- **GMS Sensor Guard (System).** Stops the background sensor hammering by Google Play services (its location library keeps the accelerometer registered at 50 Hz plus the ambient-light sensor in short continuous bursts, draining battery under the "Google Play services" attribution). Found by IvanTheTolerable (Discord):
  - Revokes GMS's `ACTIVITY_RECOGNITION` appop at the UID level - measured on-device, location requests (network/GPS fixes) keep being served normally while the sensor bursts stop. The package-level `cmd appops set` form is accepted but silently never applied on this ROM; only the UID form works, so the UID is resolved at runtime (it differs per device/flash).
  - Play services is force-stopped on toggle to release already-running sensor listeners; the appop does not reliably survive reboots on LineageOS (observed on-device on a sibling device: after a reboot the UID mode is gone and the bursts resume), so a one-shot boot script (`/data/adb/service.d/gms_guard_boot.sh`) re-asserts it at every boot - it also covers "Reset app preferences" and GMS reinstalls.
  - State is read back from the OS on every render, never from a local pref, so the switch reflects adb-side changes too.
  - Secondary toggles for the `wifi_scan_always_enabled` / `ble_scan_always_enabled` background scans, plus an explanation of the trade-offs of the manual settings (Google Location Accuracy, Wi-Fi/BLE scanning, A-GPS).
- **Lockscreen PIN digits via a root daemon; scope the accessibility key filter** (in-flight work from this branch, released with 5.5.9).

### Changed

- **kbd_light and pocket keyboard lock daemons:** per-tick loops stick to shell builtins (`read` instead of `$(cat ...)`, cached keypad node checked against its sysfs name) - the old grep pipelines cost ~9 forks per tick, about 16% of a core measured on-device.

### Fixed

- **Toolbelt colour mode picker showed a bare "2"** in Catalan, German, French, Italian, Dutch and Portuguese: the `toolbelt_color_modes` array was missing its third item ("Follow the app") in those locales (inherited from upstream 5.5.8, whose translation pass covered the keys but not the new array item), so the FOLLOW_APP option fell back to its numeric id.

## [5.5.8] - 2026-10-13

### Changed

- **Toolbelt rewritten around one decision function** (`ToolbeltPolicy`, unit tested). Per-app settings beat the
  global ones. Fullscreen and the soft keyboard only hide the belt; they never change its colour. The old "keep belt in
  fullscreen" list is now a per-app option and is migrated on first start.
- **Per-app Toolbelt settings** (colour and fullscreen behaviour): for each app, "when it is fullscreen" is use the
  global setting, hide the toolbar or keep it.
- **Icon colour follows the bar the user actually sees** (bar colour composited over the app behind it), so light/dark
  icons can no longer disagree with the bar at any opacity. New colour mode "Follow the app": a light or dark bar
  chosen from the app's own pixels just above the belt, with hysteresis (no flicker on mid greys).
- **Colour changes fade** (about 0.2 s) instead of snapping, for the bar and the icons together.
- **While any input-method window is up**, including the short physical-keyboard strip, the belt is always opaque black.
- **Recents: the Grid layout is hidden on Lineage 23**, whose Overview already has two rows (it stays visible if it is
  the saved choice). "Stock (single row)" is now just "Stock" in every language.
- **Lineage 23 support** (Android 16): Platform detection, Recents hooks that match the new launcher signatures
  (`applyLoadPlan(List, int)`, `ScrimColors`), task snapshots found in their per-user subdirectory, and the module
  directories created on fresh root setups. `WRITE_SECURE_SETTINGS` is granted at first launch with root.
- **Translations**: Call Proximity Sleep, Lockscreen Keyboard Lock, Zygisk Detach, the Telemetry app list, the Slim Recents
  background and the Toolbelt per-app settings are now translated in every language (all keys are covered).

### Fixed

- **A2DP offload on Lineage 23:** the BBProbFix toggle wrote props that leave Bluetooth without sound there. The toggle
  is hidden on Lineage 23 (use Developer options) and a leftover block is removed.

## [5.5.7] - 2026-10-06

### Changed

- **Recents: the tile of the app you came from now has a picture** (it was empty). The
  system only keeps a snapshot of a task when it goes to the background, so the app in
  front never had one. It is now captured live with the accessibility service's
  `takeScreenshot` (no root; the root `screencap` it replaces cost ~2 s here), started
  before the overlay appears and in parallel with loading the task list, so it adds no
  delay. Needs the `canTakeScreenshot` capability, so the accessibility service may need
  to be switched off and on once after updating. With a picture, Back and a background tap
  expand that tile again instead of fading.

- **Recents: the blurred background is now a still picture, not the compositor's live blur.**
  The live blur flickered about once a second while Recents was open (Adreno 512), stuck
  until the window was removed and vanished in one frame. The screenshot taken when Recents
  opens is now blurred once, in software, and drawn behind the scrim, so it fades with the
  rest of the window, costs nothing per frame and no longer needs the system's cross-window
  blur (it works under Battery Saver too). The background is frozen while Recents is open.
  Same slider, same scale (1% = 1 dp).

### Removed

- **The optional "blur support" module** (`k2tb_enableblurs`) and its Recents-screen card:
  the blur no longer needs the ROM to advertise background blur. An already installed
  module is left on the device untouched (remove it from the root manager if unwanted).

### Fixed

- **Edge gestures: the side strips no longer disappear after unlocking.** They were
  rebuilt only on `SCREEN_ON` (still locked, so skipped) and `USER_PRESENT`, which the
  system sent but never reached the service's receiver; after an unlock, especially a
  biometric one, nothing rebuilt them until a setting changed. Two safety nets now
  rebuild them: a once-a-second check while the screen is on but locked (it rebuilds as
  soon as the keyguard is gone) and a check on accessibility events whenever they should
  be up and are not. The saved original of the
  system back-gesture setting no longer lives under the `gest_` prefix, so saving it
  does not trigger a rebuild of the strips.

## [5.5.6] - 2026-10-05

### Added

- **Google TTS Quick Settings tile.** A "Google TTS" tile (speaker icon) that opens
  the Google Text-to-speech engine settings straight from the shade and collapses
  the panel. The engine's settings activity (`com.google.android.tts`
  `EngineSettings`) is not exported, so the tile launches it with root; Key2 Toolbox
  must be granted root. Add it from the Quick Settings edit screen.

### Changed

- **Two module cards moved to the tab they belong in.** *Call Proximity Sleep* moved
  from Network to Display, and *Lockscreen Keyboard Lock* moved from Network to
  Keyboard. Placement only; their settings are unchanged.

### Fixed

- **Recents appearance: the "Background colour" label no longer wraps mid-word**
  ("Backgrou / nd colour"). The shared picker row gave its label a fixed 76 dp;
  it is now 140 dp. The other pickers using that row (Toolbelt) get the same wider
  label column.

## [5.5.5] - 2026-10-05

### Added

- **Edge gestures: switch off the system back gesture under a strip.** With gesture
  navigation, the system's own back gesture starts from the same edge and fired
  together with a custom strip. Each side has a switch that sets the system's
  back-gesture sensitivity on that side (`back_gesture_inset_scale_left/right`) to 0
  while its strip is on screen, and writes the user's own value back as soon as the
  strip goes away (lockscreen, screen off, an excluded app, the switch turned off,
  the accessibility service stopping). Off by default.

## [5.5.4] - 2026-10-05

### Added

- **Edge gestures: custom side strips** (ported from Q25 Toolbox). Thin invisible
  strips on the left and right edges, each Off or Custom with its own thickness,
  length and swipe distance. Every gesture (straight inward, diagonal up, diagonal
  down), as a plain swipe or held, runs an action: Back, Home, Recents,
  Notifications, Quick settings, Lock screen, Screenshot, Power menu, Split
  screen, Flashlight or Previous app (defaults: swipe = Back, hold = Previous app,
  diagonal down = Notifications, diagonal up = Quick settings). Optional arrow
  that follows the finger (colours, size, travel, opacity, tilt, with a live
  preview; each colour can come from the Material You palette: pick a family and
  then a shade, and it follows the wallpaper), configurable vibration, apps where
  the strips are switched off, and a button to copy one side onto the other. Not
  shown on the lockscreen or with the screen off. Included in backups. The bottom strip and the native bottom-gesture
  switch of Q25 Toolbox are not ported: the Toolbelt owns the bottom edge.

## [5.5.3] - 2026-10-04

### Added

- **Toolbelt: Search and Open Menu slot actions.** *Search* sends `KEYCODE_SEARCH`
  (spawns the system / app search); *Open Menu* sends `KEYCODE_MENU` (opens the
  foreground app's options menu). Both run on the root worker. A magnifying-glass
  icon joins the slot icon picker.
- **Toolbelt: keep the belt in chosen fullscreen apps.** A per-app list exempts
  apps from the fullscreen auto-hide, for launchers that hide their own status bar.
  Launchers (home apps) now appear in the app pickers.
- **Grid without LSPosed** (from Q25 Toolbox). A standalone two-row Grid overlay
  (newest tile large on the right, older ones in two rows to its left, "Close all"
  at the far end) draws the Grid mode whenever the LSPosed module is not injected
  in the launcher. That is checked from the launcher's `/proc/<pid>/maps` with
  root, not from this app: the module can be enabled for the app and not for the
  launcher. With the module in the launcher, the launcher still draws the Grid.
  The Recents screen says which path is in use.
- **Tile corner radius** for the overlay Grid (default 22 dp) and for Masonry
  (default 0 = square).
- **Masonry and Grid: tile entrance/exit animation** (from Q25 Toolbox). Opening,
  the newest tile shrinks from full screen into place while the rest rise in;
  closing, the tapped tile (or the newest, on Back) grows to full screen as the
  scrim fades. Only a tile that has a snapshot expands (the app in front has none
  yet, so Back and a background tap fade instead of covering the screen with a
  dark placeholder).
- **Slim List / Masonry / Grid: background blur and animation duration** (from Q25
  Toolbox). The Recents screen gets a blur slider and an animation-duration slider
  (0 = no animation). Durations follow the system animator scale; **Battery Saver
  with `disable_animation=true` turns all animations off**, and blur is
  unavailable under Battery Saver.
- **Recents: optional "blur support" module** for ROMs that do not advertise
  background blur (the Key2's does not). Install/remove from the Recents screen;
  reboot to apply.
- **AdBlock: fallback hosts mount.** If the root manager does not overlay the
  module's hosts file, a `service.sh` bind-mounts it over `/system/etc/hosts` (a
  no-op where the overlay already works); also applied right after install and
  once per app launch.

### Changed

- **Masonry Recents opens straight away.** The live `screencap` for the "hero"
  tile cost ~2 s on the Key2's square panel and sat on the open path, so the whole
  quilt waited on it. The hero now uses its stored snapshot like every other tile,
  the window comes up right after the (cached) task list, and snapshots stream in
  behind it. App label/icon lookups and the per-app banner colours are cached and
  pre-warmed off the main thread. Cold open ~2 s to first frame in tens of ms; a
  warm re-open paints snapshots in ~150 ms.
- **Toolbelt, transparent mode: the keyboard strip no longer hides the belt.** The
  belt stays and turns opaque black while only the physical-keyboard toolbar strip
  is up (the full soft keyboard still hides it).
- **Tapping the app already in front no longer runs `am start`** from Recents (it
  re-triggered the app's launch transition).

### Fixed

- **Location icon suppression survives reboots.** The `device_config` flag is reset
  during boot, so enabling the toggle also installs a `service.d` script that
  re-applies it after boot (then watches for drift); turning it off removes it.
- **Telemetry: the per-app blocklist is now in backups** and is rewritten to the
  root watchdog's file on restore (it was skipped, so a restore left the list empty).
- **Recents overlays: flash of the whole list after closing.** The system could show
  the window's last frame after it was removed; the window is now made transparent
  at the compositor level before removal. The blur is switched off in one step when
  the exit starts.

## [5.3.7] - 2026-08-31

### Changed

- **Masonry Recents is now a standalone snapshot quilt, no Xposed.** It used to
  force Launcher3's tablet two-row grid via LSPosed hooks; it is now drawn as
  our own accessibility overlay (the same window as Slim List). A gap-free
  3-column quilt of square tiles, newest at the bottom (scroll up for older):
  the most recent app is a wide 3x2 "hero", the rest pack into 2x2 + 1x1 blocks
  that each fill a full 3-wide strip. Each tile is the app's last snapshot under
  a name strip tinted with the app's own (desaturated) icon colour. The hero
  gets a **live screenshot** (the foreground app has no fresh stored snapshot),
  the rest come from the system snapshot cache
  (`/data/system_ce/<user>/snapshots/`, root - the same images stock Overview
  uses), decoded half-size and cached per session so reopening is instant.
  Resume / swipe-to-dismiss / close-all are shared with Slim List. Grid is now
  the only Recents mode that touches the launcher process; the two
  masonry-only launcher hooks are gone.

### Fixed

- **Slim List / Masonry: the list and Close-all button now clear the toolbelt**
  instead of sitting under it.
- **Translucent toolbelt: the belt now hides while typing.** The short
  physical-keyboard toolbar strip (hide-keyboard / language switch) used to
  show through the see-through belt; the belt now slides away for any input
  method window in translucent mode (other colour modes are unchanged - they
  still only hide for a full soft keyboard).

## [5.3.6] - 2026-08-31

### Fixed

- **Ctrl / SYM key remap no longer risks bricking the physical keyboard.** The
  old mechanism ran a non-atomic in-place `sed -i` on the vendor keylayout
  file; a reset caught mid-write left it as garbage and the physical keyboard
  dead until it was rebuilt by hand (the capacitive nav keys are a separate
  input device and kept working), and a boot script re-ran the same `sed` every
  boot without ever repairing it. The feature now resolves the keyboard's real
  `KeyLayoutFile` from `dumpsys input` and edits it safely: build the new
  keylayout from a pristine golden copy, validate it, write it to a temp file
  and `mv` (atomic rename) - never in place. A hardened boot script re-applies
  it every boot and self-heals a corrupt keylayout from the golden copy first.
  Takes effect live via a `uevent` remove/add, no reboot. (An APatch module
  overlay of `/vendor` was tried and does not mount on the Key2's partitions.)
- **Ctrl / SYM remap no longer disables SELinux.** The old scripts wrapped the
  keylayout edit in `setenforce 0` / `setenforce 1`, making the whole system
  permissive for a moment on every boot. Verified on-device that the root
  domain can remount `/vendor` rw, write the keylayout and relabel it with
  SELinux enforcing, so the `setenforce` calls are gone.

### Added

- **Ctrl remap: pick which key becomes Ctrl** - the Convenience/Fn key
  (scancode 110) or the Currency key (scancode 5). Previously fixed to Fn.

## [5.3.1] - 2026-08-29

### Added

- **Toolbelt: "Suppress the location privacy icon".** New toggle on the Toolbelt
  screen. Every time an app reads location, Android briefly forces the
  navigation bar back over the current fullscreen app to show the status-bar
  location icon — which pops the belt back on top of the app. The toggle turns
  that icon off system-wide (`device_config privacy
  location_indicators_enabled=false`) and freezes feature-flag sync so it
  survives a reboot. Disclaimer spells out the trade-offs (no GPS-in-use cue, no
  further device_config server updates; mic/camera indicators unaffected). Root
  only; covered by Backup/Restore (Toolbelt module); translated into all seven
  languages.

### Fixed

- **Nav Lock: capacitive keys coming back to life after unlocking.** The
  synaptics touch controller reloads its firmware default (keys enabled)
  whenever the panel powers back up, and on this device that reload can land
  seconds after the wake broadcast — past the old fixed retry ladder — after
  which nothing re-asserted because the reconcile path trusted a stale cache.
  The wake path now runs a self-verifying poll that re-reads the real sysfs
  node and re-pushes until it confirms the keys are off, and the
  accessibility-event path re-checks the node (throttled) whenever the keys are
  meant to be disabled.

## [5.3] - 2026-08-29

### Added

- **Global Telemetry Block — per-app viewer.** The Telemetry screen gets a
  "Show per-app status" list: every app carrying a Crashlytics / Analytics /
  Performance prefs file, and for each surface whether collection is currently
  forced off or still leaking (leaking apps listed first).
- **Backup/Restore now covers Toolbelt and Recents Layout.** The eight Toolbelt
  config keys join the per-key backup map under a new *Toolbelt* module; Recents
  Layout (which lives in two `Settings.Global` keys, not prefs) gets its own
  backup section. On restore the launcher-hook mirror is re-pushed so a restored
  belt takes effect without a manual toggle.

### Changed

- **Global Telemetry Block — broader and faster.** The watchdog now also
  neutralises Firebase / Google Analytics (`measurement_enabled` /
  `measurement_enabled_from_api` / `firebase_analytics_collection_enabled`),
  Performance Monitoring and the Firebase master data-collection flag — not just
  Crashlytics — flipping every occurrence to false and injecting the opt-out
  into the Crashlytics and GMS-measurement prefs of apps that don't have one.
  Re-scan interval 30 → 10 minutes, with a burst of passes after boot and
  immediately after any app install/removal, so new apps are covered in about a
  minute instead of up to half an hour.
- **Toolbelt slots respond instantly.** A slot with no double-tap action fires
  on finger-up instead of waiting out the ~300 ms double-tap timeout, and the
  haptic fires on touch-down.
- **Toolbelt in the Key2 Toolbox app itself** now paints the reserved
  navigation-bar strip with the app's own Material You surface tint, so the
  Translucent belt reads as part of the app chrome rather than sitting on a flat
  black/white band.

### Fixed

- Toolbelt and Recents Layout are now translated into all seven shipped
  languages (both were English-only since 5.1).

## [5.2] - 2026-08-29

### Fixed

- **Toolbelt / Recents Layout: launcher crash-loop and stranded app
  transitions.** With both modules active, `RecentsHookInit` forced
  `DeviceProfile.isTablet = true` across the launcher process and cleared
  `isTaskbarPresent` on every `DeviceProfile` - including the Taskbar's own.
  On this build `NavButtonLayoutFactory.getUiLayoutter()` has no branch for
  `(isTablet && !isTaskbarPresent)` and throws `"No layoutter found"` on every
  Taskbar-window configuration change (entering / leaving fullscreen, rotation,
  dark-mode toggle, IME), killing `com.android.launcher3` in a loop. The
  Taskbar flashing over fullscreen apps and app transitions freezing
  mid-animation (a `GestureState` crash in `AbsSwipeUpHandler` when the
  launcher process dies during the recents animation) both followed from that.
  The tablet override and the `isTaskbarPresent` clear now skip the Taskbar's
  own `DeviceProfile`, and a guard on `getUiLayoutter()` flips
  `isTaskbarPresent` on for the call if a profile still reaches the throwing
  branch.

- **Toolbelt reappearing over a fullscreen app.** The immersive check keyed off
  whether a status-bar strip was on screen, so a transient reveal - the privacy
  indicator on a location / mic / camera access, or a deliberate swipe from the
  top edge - counted as "left fullscreen" and slid the belt back in. It now
  reads the focused app window's *requested* inset visibility from
  `dumpsys window` (cached, refreshed on window changes); a transient reveal
  does not change the request, so the belt stays hidden and only returns when
  the app itself drops immersive.

- **Overview showing the launcher's own tile.** On a third-party-home setup
  (KISS) QuickStep's Launcher / RecentsActivity task could leak into Overview
  as a blank, thumbnail-less card. `RecentsView.applyLoadPlan` now drops any
  task belonging to the launcher package or carrying a HOME intent.

### Changed

- **Toolbelt collapse is now a pull-to-grab gesture.** The grip strip and
  handle pill drag the belt with the finger between shown and collapsed, with
  an elastic pull past either end and a damped-spring settle on release (a
  fling picks the direction, otherwise it snaps to the nearer state). A tap
  still toggles. The fullscreen / IME auto-hide uses the same spring.

## [5.1] - 2026-08-28

### Added

- **Toolbelt** (Display tab): a BlackBerry Q20-style bar of five customizable
  icons pinned to the bottom of the screen that replaces the on-screen
  navigation. It reserves its height like a real nav bar, so app content ends
  above it. Q20 defaults: phone (dialer, long-press = voice assist), BlackBerry
  logo (Recents), centre Home, Back (long-press = last app), hangup. Each
  slot's icon and its single / double / long-tap actions are configurable
  (Home, Back, Recents, Notifications, Quick Settings, Power dialog, Screenshot,
  Lock, Split-screen, Voice assist, Dialer, Last app, Launch app, Toggle belt,
  Hangup, Hangup-or-Home). "Launch app" opens an app picker. Hangup-or-Home
  acts as Home unless a call is in progress (detected via `AudioManager.mode`,
  no permission), then it ends the call with a root `KEYCODE_ENDCALL`.

  Appearance settings: bar height (36-88 dp), icon size, haptic-feedback
  strength (via the `Vibrator` API - `View.performHapticFeedback` does not fire
  from an overlay window), and a colour mode - Fixed (black), Material You
  (`system_neutral*`), or Transparent (a faint scrim so the app's own window
  background shows through the reserved strip). Optional "Collapsible" mode adds
  a grab strip: swipe down / tap / long-press to hide the belt and reclaim its
  space, tap the strip to bring it back. The belt also auto-hides in fullscreen
  apps, while the soft keyboard is up, and on the lockscreen.

  The belt is a `TYPE_ACCESSIBILITY_OVERLAY` window drawn by
  `Key2AccessibilityService` (same mechanism as the Ticker). Hiding the
  on-screen nav bar, reserving the belt's inset and disabling the **bottom**
  swipe-up gesture (home / recents / quickswitch - the **edge back-gesture is
  deliberately left working**) is a second LSPosed hook,
  `com.kgr.key2toolbox.xposed.NavBarHookInit`, scoped to the launcher and gated
  on the world-readable `Settings.Global` keys `key2_toolbelt_active` /
  `key2_toolbelt_inset_px`. On this device the nav bar is the Launcher3
  Taskbar, so the hook overrides `TaskbarStashController` /
  `TaskbarInsetsController` height reporting and skips
  `TouchInteractionService.onInputEvent`. Verified by decompiling
  `TrebuchetQuickStep.apk`. The taskbar only re-reads its inset on recreation,
  so the app restarts the launcher when the reserved height changes (invisible
  when a third-party launcher is the home app). Without an Xposed framework the
  belt still draws but the nav bar / bottom gesture stay active.

- **Recents Layout** (Display tab): a toggle that forces the launcher's
  two-row grid Overview instead of the stock single row of task cards.
  Implemented entirely as an LSPosed module
  (`com.kgr.key2toolbox.xposed.RecentsHookInit`), scoped to
  `com.android.launcher3` (the AOSP Launcher3 that LineageOS 22.2 ships on
  the Key2). Needs an Xposed framework (LSPosed / APatch's built-in).

  Verified by decompiling `TrebuchetQuickStep.apk`: Overview task geometry
  branches on the `DeviceProfile.isTablet` field, not on
  `RecentsView.showAsGrid()`, and `isTablet` is derived in the
  `DeviceProfile` constructor from
  `DisplayController.Info.isTablet(WindowBounds)`. The hook forces that
  method to return `true` while the toggle is on, so every downstream metric
  is computed on the tablet path. It also clears `isTaskbarPresent` /
  `taskbarHeight` right after `DeviceProfile` construction to drop the
  floating tablet nav bar that would otherwise come with it (the home
  screen / hotseat may still shift slightly, since they share the profile).
  `RecentsView.showAsGrid()` is pinned too, mainly to make the off state
  deterministic. Includes an Overview background-transparency slider that
  scales the scrim colour.

  Config: two world-readable `Settings.Global` keys
  (`key2_recents_layout_mode`, `key2_recents_scrim_alpha`) written with root,
  read by the hook with no permission. Every hook logs to
  `Key2Toolbox-Xposed`.

  Not done: a real "masonry" varied-height mosaic. That layout does not
  exist in AOSP Launcher3 (it was bespoke to BlackBerry's launcher), so it
  would mean injecting a custom `TaskView` layout pass at runtime. Left for
  a later pass.

## [5.0] - 2026-08-27

Adds eleven modules, splits the bottom navigation, and localizes the whole
app into seven languages. versionCode 1 → 31. Debug build tested on a KEY2
(LineageOS 22.2 / Android 15, 4.19 kernel).

### Added — modules

- **Calculator Keys**: routes physical keys to the on-screen buttons of the
  AOSP/Google Calculator (digits Q W E R / S D F / Z X C, operators, Sym
  toggles scientific mode, Backspace deletes). Accessibility service only,
  no root.
- **IME Suggestion Shortcuts**: Ctrl+W / Ctrl+E / Ctrl+R pick candidate
  1/2/3 from the physical-keyboard candidate strip (BlackBerry Keyboard and
  similar). Only fires while a suggestion is showing, so the shortcuts
  behave normally elsewhere. Requires a key remapped to Ctrl. No root.
- **Chat Enter-to-Send**: Enter sends, Alt+Enter / Shift+Enter inserts a
  newline, in ~15 messaging apps (Messages, WhatsApp, Telegram, Signal,
  Element, Mattermost, ChatGPT, Perplexity, …). Accessibility service only.
- **Call Shortcuts**: on the Google Phone in-call screen, M mutes, the
  Currency key (or Ctrl if remapped) toggles speaker, and Q W E R / S D F /
  Z X C open the dialpad and send DTMF. Per-locale button-label matching.
  No root.
- **Auto-Focus**: in selected apps, focuses and types into the first text
  field as soon as a printable key is pressed with nothing focused. No root.
- **Extra Dim**: dims below the system minimum brightness via an overlay,
  with an optional boot-persisted night schedule.
- **Battery Usage**: per-app battery estimate read from the platform's
  native power model; adds an Info-tab row and a detail screen.
- **Global Telemetry Block**: disables Firebase Crashlytics system-wide.
  Root, boot-persisted.
- **Auto-disable Bluetooth**: turns Bluetooth off after a configurable idle
  period with nothing connected. Root daemon from service.d; multi-signal
  connection detection (adapter ACL state, A2DP/HFP active device, playback,
  AVRCP) so it never turns off under a device in use; wall-clock deadline so
  suspended time counts.
- **Auto-disable Location**: same design as Auto-disable Bluetooth, for
  Location. Passive / low-power Play-services location checks do not reset
  the timer.
- **Ticker Notifications**: scrolling status-bar banner for new
  notifications instead of a heads-up popup, and turns heads-up off
  system-wide while enabled. Uses a `NotificationListenerService` plus a
  `TYPE_ACCESSIBILITY_OVERLAY` window. Per-app and per-category blocklist;
  fixed / app-icon / Monet colour modes. Adds an `androidx.palette`
  dependency.

### Added — localization

- Every user-facing string (~499) moved from Kotlin literals into resources.
  `Screen` titles/subtitles, `AppTab` labels and `AccessType` labels are now
  `@StringRes`; `SettingsBackup.BackupModule` labels are string resources.
- Translations for **Catalan, German, Spanish, French, Italian, Dutch,
  Portuguese**. The 326 previously-translated strings for the older
  overlapping modules are carried over verbatim; ~173 new strings per
  language cover the new modules and Ticker. Key parity and
  printf-specifier parity with the English source verified for all seven
  files.

### Changed

- **Navigation**: the bottom bar is split into Keyboard / Display / System /
  Network tabs (plus Info and Settings) instead of one flat list.
- **ZRAM screen**: seeds its controls from the live device state and marks
  which values come from ROM defaults.
- **Status bar**: icon and background colour set explicitly per light/dark
  scheme rather than relying on the framework default.

### Fixed

- **Home menu**: the per-module access badges (`[root]` / `[accessibility]`
  / `[notification]`) shared an unweighted row with the subtitle, so a long
  subtitle squeezed them to near-zero width and each badge wrapped one
  character per line (surfaced by the longer translated subtitles). The
  subtitle now yields space and wraps itself; badges stay on one line.
- **5GHz Hotspot Workaround**: the boot script broke out of its retry loop
  on the first successful `force-country-code` call, so the telephony
  stack's SIM-country detection (~30–60 s into boot) silently reverted it.
  It now re-applies every 3 s for ~4 minutes after boot, then runs a 60 s
  drift watchdog, and stops as soon as the feature is toggled off.

## [4.8-beta9] - 2026-08-21

### Fixed
- **Play Store Tagger reporting the wrong installer for every app**: two
  bugs in installer detection. `getInstaller()` shelled out to
  `cmd package get-install-source`, which doesn't exist on this ROM and
  silently returned null, so the post-tag status refresh never reflected
  reality. Separately, `loadApps()` read each app's installer via
  `PackageManager.getInstallSourceInfo()`/`getInstallerPackageName()`
  in-process, which returned wrong data on this ROM (e.g. F-Droid itself
  showing as Play Store-installed) even though the equivalent shell read
  was correct. Both are replaced with `dumpsys`-based reads:
  `getInstaller()` now parses `dumpsys package <pkg>`, and a new
  `getAllInstallers()` parses one `dumpsys package -a` dump for the whole
  app list in a single root shell call instead of one `PackageManager`
  call per app.
- **Accessibility service status always showing disabled**: both
  `Settings.Secure` and `AccessibilityManager` returned incorrect/empty
  results when read in-process on this ROM, even though the service was
  genuinely enabled and actively bound. `Key2AccessibilityService` now
  reports its own state via a companion `isRunning` flag, set in
  `onServiceConnected()` and cleared in `onUnbind()`/`onDestroy()`; both
  status checks read that flag directly instead.

## [4.8-beta7] - 2026-08-20

### Fixed
- **ZRAM swappiness reverting to default after reboot**: LineageOS/AOSP's
  `init.rc` unconditionally writes `swappiness=60` on its "on boot"
  trigger, which fires after `/data/adb/service.d/zram_size.sh` has
  already run at the late_start service stage - silently reverting any
  persisted swappiness value back to 60 on every boot (size and
  comp_algorithm were unaffected). Added `ZramBootCompletedReceiver`, a
  `BOOT_COMPLETED` receiver that re-applies the persisted swappiness
  after boot fully completes, guaranteeing it runs after the ROM's own
  write rather than racing it.

## [4.8-beta5] - 2026-08-15

### Added
- **LED Notify - Respect Battery Saver** (default on): suppresses the LED
  whenever `PowerManager.isPowerSaveMode` is true, however it was
  triggered (manual, schedule, or automatic low-battery). Same shape as
  the existing Respect DND check, with its own broadcast receiver for
  `ACTION_POWER_SAVE_MODE_CHANGED`.
- **LED Notify - Notification Acknowledgement** (default off): replicates
  factory 8.1 KEY2 behavior. Once the screen is turned on, a notification
  is seen on the lock screen, and the screen is turned back off with the
  power button, that notification's LED won't re-trigger. A screen
  timeout does not count as acknowledgement. Screen-off reason is read
  via `dumpsys power`'s `mLastSleepReason` field over root shell (same
  approach as the existing DND fallback).

## [4.8-beta4] - 2026-08-13

### Added
- **LED Notify - minimum importance threshold**: `recompute()` now checks
  each notification's ranking importance against a configurable floor
  (default: Default and above) before assigning it a color, filtering out
  low-importance notifications - e.g. an app that posts and immediately
  self-retracts a low-priority notification - before the LED ever lights.
  Adds a "Minimum importance to light the LED" chip row in Settings (Any
  importance / Low and above / Default and above / High only). Unknown
  importance always passes the filter rather than silently suppressing
  the LED.

### Fixed
- **LED Notify settings chip row**: the longest importance-preset label
  could get squeezed into a near-zero-width chip and wrap one character
  per line. Labels no longer wrap, and the row scrolls horizontally
  instead of forcing all four presets into one screen width.

## [4.8-beta3] - 2026-08-13

### Added
- **LED Notify Colors now respects Do Not Disturb**: `recompute()` checks
  `NotificationManager.getCurrentInterruptionFilter()` before blinking, so
  any DND-style suppression - manual toggle, schedule, or a LOS Mode
  configured to enable DND - stops the LED, regardless of what triggered it.
  A `BroadcastReceiver` on `ACTION_INTERRUPTION_FILTER_CHANGED` stops an
  in-progress blink as soon as DND engages rather than waiting for the next
  notification event. New "Respect Do Not Disturb" toggle (on by default)
  lets users opt out if they want the LED to keep flashing during DND.

## [4.8-beta2] - 2026-08-09

### Added
- **Denylist Manager**: unified, opt-in control for Magisk's DenyList and
  Zygisk-Hide's `config.json`, plus a launch shortcut into HMA-OSS. Adding
  an app denies its full declared process set via `PackageManager`, not
  just the base package. Master toggle defaults off so setups already using
  FolkPatch/APatch/HMA independently are left untouched.

## [4.7-beta1] - 2026-08-09

### Added
- **AdBlock module**: ports the standalone systemless-hosts module into
  K2TB as `k2tb_adblock`, replacing its WebUI with a native Compose screen.
  `AdBlockController` deploys and drives the module via `hosts_ctl.sh`
  (install, enable/disable, add/remove entries, whitelist, sources, update,
  reset); live edits apply immediately post-install via `rebuild()`, with
  only the initial install requiring a reboot. Bundles a default blacklist
  as an asset for offline-ready filtering out of the box.
- AdBlock added to selective settings backup/restore, round-tripping
  sources/user-added/wildcard-added/user-removed/whitelist entries;
  restoring installs the module if it isn't already present.

## [4.6-beta7] - 2026-08-02

### Added
- **Independent SYM key fix**: SYM and Ctrl are now independent toggles on
  one shared Magisk module file (read-modify-write instead of a pre-patched
  asset), so toggling one no longer disturbs the other. Hidden/no-op on
  older-kernel devices where SYM already works natively.

### Changed
- Renamed the "Convenience Key → Ctrl" card to **Physical Keyboard Fixes**
  to reflect it now covers both keys.

## [4.6-beta5] - 2026-08-02

### Added
- **Device auto-detection for the Ctrl key fix**: routes 4.19-kernel devices
  through the old sed+boot-script path and 4.4-kernel devices through a
  Magisk module, auto-detected via `/proc/bus/input/devices`; surfaces a
  reboot-required message on the newer path.
- **Selective module backup/restore**: `SettingsBackup` gains a
  `BackupModule` enum so individual modules (PinKeyboard, NavLock,
  ImeBlock, LedNotify, ZRAM) can be included or excluded per backup instead
  of all-or-nothing.

## [4.6-beta3] / [4.6-beta2] - 2026-07-18

### Added
- **Settings backup/restore**: export/import of `key2tweaks` and
  `led_notify` preferences to/from JSON via the Storage Access Framework,
  with typed values for a safe round-trip.
- **Live status indicators** on the Settings screen: Accessibility,
  Notification, and Root rows now show live green/red status, refreshing
  on resume.

### Changed
- Updated the repo remote reference.

### Fixed
- Settings screen wasn't scrollable; content below Quick Access was
  clipped.

## [4.5-beta3] - 2026-07-14

### Added
- **Settings tab**: GitHub Releases update checker with in-app
  download-and-root-install via libsu, a live contributors list, and
  quick-access shortcuts to Accessibility and Notification Listener
  settings. Version comparison correctly handles beta suffixes (e.g.
  4.5-beta2 vs 4.4-beta4).

### Fixed
- Contributors fetch was running on the main thread
  (`NetworkOnMainThreadException`); now wrapped in `Dispatchers.IO`.

## [4.4-beta4] - 2026-07-11

### Fixed
- **Uneven LED blink timing**: root-shell write latency was confirmed fast
  and steady via new per-write timing logs, ruling it out as the cause -
  the actual culprit was Doze mode. Screen off + on battery + idle
  suspends CPU timing precision, so the blink loop's `delay()` calls fired
  late and in bursts once Doze kicked in (and Doze explicitly doesn't
  engage while charging, which is why the bug was invisible plugged in). A
  partial wake lock is now held for the duration of an active blink,
  released the moment blinking stops, with a 10-minute safety timeout that
  renews every 5 minutes so a long-unread notification doesn't lose it
  partway through.

## [4.4-beta2] - 2026-07-06

### Fixed
- **LED blink concurrency race** causing intermittent stuck-on/stuck-off/
  flicker patterns: the blink loop ran on a multi-threaded dispatcher while
  LED writes are blocking, not suspending, so cancelling an old blink job
  couldn't interrupt it mid-write and two loops could briefly race on the
  same LED. Every LED write now funnels through one dedicated
  single-thread executor regardless of caller, and the listener service
  uses one unified single-thread dispatcher for both `recompute()` and the
  blink loop.
- **Cycle mode** was swapping directly between colors with no gap; each
  color now gets its own on/off blink in turn, matching single-color
  behavior.

### Changed
- The "already running" check for the blink loop now compares colors as a
  set instead of an ordered list, so notification reordering alone doesn't
  needlessly restart the loop and reopen the race window.

## [4.3-beta7] - 2026-07-05

### Added
- Access-type tags (`[root]`/`[accessibility]`/`[notification]`) on module
  cards.

## [4.3-beta6] - 2026-07-05

### Fixed
- **LED blink didn't actually blink**: this device's LED driver has no
  kernel `timer` trigger - only fixed hardware triggers are listed, and
  every `echo timer > trigger` was silently rejected. Blinking is now done
  in software instead: `LedNotifyListenerService` alternates `setColor()`/
  `off()` via a coroutine, for both the single-color and cycle-mode cases.

## [4.3-beta5] - 2026-07-04

### Added
- **LED Notify Colors module**: per-app notification LED colors driven via
  root sysfs writes, bypassing LineageOS's own per-app light-color picker
  (whose color quantization doesn't match this device's LED hardware).
  Configurable flash length, screen-on suppression toggle, and a
  cycle-through-colors option for multiple active notifications.

## [4.3-beta1] - 2026-06-28

### Added
- **BBProdFix** companion page.

## [4.2-beta2] - 2026-06-25

### Added
- Untag mode for Play Store Tagger.

## [4.2-beta1] - 2026-06-25

### Added
- **Play Store Tagger module**: retags (or untags) installed apps as Play
  Store-installed.

## [4.1-beta5] - 2026-06-22

### Added
- **Bottom navigation** restructured into Info / Keyboard / System tabs,
  with Info as the landing page (device + battery + access status).
- **Per-App Keyboard Block** reworked to switch to a bundled do-nothing
  passthrough IME (`Key2PassthroughIme`) while a selected app is
  foreground, so physical keys reach the app raw instead of being
  intercepted by the BlackBerry IME - replaces the previous (ineffective)
  `show_ime_with_hard_keyboard` toggle.
- **5GHz Hotspot Workaround**: forces the WiFi region to US (live +
  persisted boot script) so 5GHz SoftAP works, since every EU regdomain on
  this build exposes zero 5GHz AP channels.
- Full **Material You** theming that follows the system light/dark
  setting (previously forced pure-black).

### Changed
- Fixed scrolling glitches by letting the `Scaffold` own the system-bar
  insets instead of each screen re-applying them.

### Removed
- **Audio FX** (system-wide EQ/BassBoost/LoudnessEnhancer) in favor of
  NLSound.

## [4.1-beta4] - 2026-06-22

### Added
- **Bottom navigation** with three sections: **Info / Keyboard / System**.
- **Info** landing screen: device (model, Android, LineageOS, security patch,
  kernel, build), battery (level, status, health, temperature, voltage,
  technology, capacity-health % and charge cycles from sysfs), and live root +
  accessibility-service status.
- **Per-App Keyboard Block**: in selected apps, physical key presses reach the
  app directly instead of the BlackBerry IME, by switching to a bundled
  do-nothing passthrough IME (`Key2PassthroughIme`) while the app is foreground
  and restoring the previous IME on exit.
- **5GHz Hotspot Workaround**: forces the WiFi region to US (live + persisted
  boot script) so 5GHz SoftAP works, since EU regdomains expose no 5GHz AP
  channels on this build.
- **Material You (Monet)** theming that follows the system light/dark setting.

### Changed
- Per-app keyboard block now switches IME instead of toggling
  `show_ime_with_hard_keyboard` (which didn't actually stop the BlackBerry IME
  from intercepting keys).
- Fixed scrolling glitches by letting the `Scaffold` own the system-bar insets
  instead of each screen re-applying them.

### Removed
- **Audio FX** (system-wide EQ / BassBoost / LoudnessEnhancer) and its
  `MODIFY_AUDIO_SETTINGS` permission. The in-app, userspace `AudioEffect`
  approach was always a compromise (the EQ ate headroom and the makeup-gain
  compressor pumped). **NLSound** does the job better by operating at the audio
  HAL level, so the in-app audio mods are dropped in its favour.

### Notes
- WiFi hotspot on this build only starts with **WPA2** (WPA3/SAE fails with
  `UNSUPPORTED_CONFIGURATION`); the empty EU 5GHz AP regdomain and the SAE
  failure are ROM/driver-level and tracked upstream.
