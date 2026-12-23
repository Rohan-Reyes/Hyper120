<div align="center">

<img src="docs/images/icon-512.png" width="96" alt="Hyper120 icon">

# Hyper120

**Play at 90, 120 or 144Hz on Xiaomi, Redmi and POCO. No root, no PC, no battery trade-off.**

[![Latest release](https://img.shields.io/github/v/release/Rohan-Reyes/Hyper120?label=download&color=38BDF8)](https://github.com/Rohan-Reyes/Hyper120/releases/latest)
[![Android 8.0+](https://img.shields.io/badge/Android-8.0%2B-3DDC84?logo=android&logoColor=white)](https://github.com/Rohan-Reyes/Hyper120/releases/latest)
[![HyperOS / MIUI](https://img.shields.io/badge/HyperOS%20%2F%20MIUI-Xiaomi%20%C2%B7%20Redmi%20%C2%B7%20POCO-FF6900?logo=xiaomi&logoColor=white)](#does-it-work-on-my-phone)
[![No root](https://img.shields.io/badge/root-not%20needed-2DD4BF)](#how-it-works)
[![Google Play](https://img.shields.io/badge/Google%20Play-Coming%20Soon-414141?logo=googleplay&logoColor=white)](#install)
[![License: GPL-3.0](https://img.shields.io/badge/License-GPL--3.0-blue.svg)](LICENSE)

[**Download the APK**](https://github.com/Rohan-Reyes/Hyper120/releases/latest) · [Website](https://hyper120.aten-systems.site) · [Add to Obtainium](https://apps.obtainium.imranr.dev/redirect.html?r=obtainium://app/%7B%22id%22%3A%22com.custom.game120hz%22%2C%22url%22%3A%22https%3A%2F%2Fgithub.com%2FRohan-Reyes%2FHyper120%22%2C%22author%22%3A%22Rohan-Reyes%22%2C%22name%22%3A%22Hyper120%22%7D) · [Report your device](https://github.com/Rohan-Reyes/Hyper120/issues/new/choose)

<img src="docs/images/banner.png" alt="Hyper120 on a Xiaomi 14: home screen, app picker and Check override">

</div>

## Why Hyper120

HyperOS and MIUI quietly cap many games at **60Hz**, even when your screen is set to 120Hz. The usual fixes cost you something: disabling PowerKeeper drains the battery, root voids your warranty, and ADB tricks reset on reboot.

- **Only your games go fast.** Hyper120 asks PowerKeeper (the system service that sets the cap) to unlock the rate you pick for the apps you pick. Everything else keeps adaptive refresh and drops to 60Hz or lower as usual.
- **Set it once.** It starts on boot, adds new games when you install them, and re-sends the override every 15 seconds while the screen is on, so the cap doesn't creep back.
- **Display test and game checks.** Apply shows the requested rate, observed display mode and FPS measured in Hyper120. Use **Check this game** to see whether a selected game has a recent request and report gameplay FPS.

## Screenshots

<table>
  <tr>
    <td align="center"><img src="docs/images/home.png" width="200"><br><sub><b>Home</b><br>Pick 60 / 90 / 120 / 144Hz</sub></td>
    <td align="center"><img src="docs/images/apps.png" width="200"><br><sub><b>Apps</b><br>Games are found automatically</sub></td>
    <td align="center"><img src="docs/images/tester.png" width="200"><br><sub><b>Check override</b><br>Live check with a verdict</sub></td>
    <td align="center"><img src="docs/images/about.png" width="200"><br><sub><b>About</b><br>Updates, setup help, support</sub></td>
  </tr>
</table>

<details>
<summary><b>In-game screenshots</b> (Xiaomi 14, HyperOS, PowerKeeper on)</summary>
<br>

| Mobile Legends: Bang Bang | Call of Duty: Mobile |
| :---: | :---: |
| <img src="assets/game-mlbb.jpg" width="420" alt="Mobile Legends"> | <img src="assets/game-codm.jpg" width="420" alt="Call of Duty Mobile"> |
| **Minecraft** | **Archero 2** |
| <img src="assets/game-minecraft.jpg" width="420" alt="Minecraft"> | <img src="assets/game-archero2.jpg" width="420" alt="Archero 2"> |

</details>

## Features

| | |
|---|---|
| **Per-app refresh rate** | Choose any rate your panel supports (detected from the display: 60, 90, 120, 144Hz). Only the apps you tick get it. |
| **Auto-add games** | Installed games are ticked on first launch, and new ones are added the moment you install them. Untick a game and it stays unticked. |
| **Smart-add apps** | Optional toggle to auto-enable general apps that benefit from 120Hz (browsers, social, messaging, video, music, maps, readers) while skipping core system utilities. Tagged `120HZ APP`. |
| **Background override** | A small foreground service re-sends the override every 15 s while the screen is on and again after every reboot. |
| **Live FPS overlay** | Real game FPS, frame time and 1% low with [Shizuku](https://shizuku.rikka.app). Without it, the overlay shows the display rate and says so. Drag, snap, touch lock, hide outside your games. |
| **Device & Device Check** | ROM build and region, panel modes, battery watts, thermal state, and a scored audit with a measured 60 → 90 → 120Hz sweep. |
| **HyperOS tools** | Hidden settings your ROM actually has, an activity explorer, a debloater that only does reversible user-0 changes, ADB tweaks with reset, and feature flags. Without Shizuku, each action gives you the `adb` command to copy. |
| **Community results** | A game's page shows what other players reported, by phone model. Built from GitHub issues with `tools/merge_results.py`. |
| **Tasker / MacroDroid** | Turn on **About → Automation**, then broadcast `com.custom.game120hz.SET` with `rate`, `game`, `background` or `overlay`. |
| **Check override** | Apply checks itself automatically. The full screen points the override at Hyper120 itself, asks for the matching display mode and counts real frames. Test 60, 90 and 120Hz one after another to see exactly where your ROM stops. |
| **Game limit tags** | Known games are tagged `UP TO 120`, `90 MAX` or `60 MAX`, so you can tell when the game itself is the limit. The list updates itself daily from the website, no app update needed. |
| **Rate per game** | Long-press a game to give it its own rate, e.g. 120 for MLBB and 90 for Free Fire. |
| **Report a game** | Long-press → *Check this game* → *Report* opens a GitHub issue with the game version, your phone, ROM version and region filled in. |
| **Setup guide & health check** | A first-launch guide explains game limits and walks you through Autostart and battery settings. The home screen warns you if HyperOS stopped Hyper120 in the background. |
| **Home-screen widget** | Shows the current rate and lets you switch it or turn Hyper120 on/off. Add it from **About → Add home-screen widget**, or long-press your home screen → **Widgets** → **Hyper120** (with preview). On HyperOS, first allow **App info → Other permissions → Home screen shortcuts**; the app walks you through it. |
| **Languages** | English, Español, Português (Brasil), Bahasa Indonesia, हिन्दी, Tiếng Việt, Filipino. |
| **Quick Settings tile** | Turn the background override on or off from Control Center. The tile shows the current rate and app count. |
| **Activity log** | See each broadcast sent to PowerKeeper, with timestamps. |
| **Bug & device reports** | One tap opens a GitHub issue pre-filled with your device, Android version, panel max and tester result. |
| **Updates** | **About → Check for updates** looks at GitHub Releases. Obtainium works too. |

## Install

> **Coming soon to Google Play** — Hyper120 is heading to the Play Store for effortless one-tap installs and updates (no more sideloading warnings). **[Sign up to test it first](https://hyper120.aten-systems.site/beta/).** The open-source GitHub APK stays free, with no locked features. The Play version adds optional paid extras (session recording, automatic game profiles, themes) whose code is not in this repo. If you'd like to help cover the $25 Play Developer registration fee, you can [buy me a coffee](https://buymeacoffee.com/rohan_reyes).

1. Download **Hyper120.apk** from the [latest release](https://github.com/Rohan-Reyes/Hyper120/releases/latest) on your phone, or add it to [Obtainium](https://apps.obtainium.imranr.dev/redirect.html?r=obtainium://app/%7B%22id%22%3A%22com.custom.game120hz%22%2C%22url%22%3A%22https%3A%2F%2Fgithub.com%2FRohan-Reyes%2FHyper120%22%2C%22author%22%3A%22Rohan-Reyes%22%2C%22name%22%3A%22Hyper120%22%7D) for automatic updates.
2. Open it and allow installs from unknown sources if asked.
3. Launch **Hyper120**. Your games are detected and unlocked straight away.
4. **Set your phone to 120Hz:** Settings → Display → Refresh rate → **120Hz (High)**. Hyper120 can't make games faster than this setting. The app warns you if it's on 60Hz.
5. **Important on HyperOS:** open **About → Open App info**, turn on **Autostart** and set **Battery saver** to **No restrictions**. Otherwise HyperOS may stop the background service.

To go back to normal for a game, untick it (or pick 60Hz and tap Apply). PowerKeeper keeps the last value in memory until it restarts.

### "App not secure" or "blocked" while installing?

Hyper120 isn't on the Play Store, so your phone shows a warning for it like it does for any app installed from a download. It's safe to continue:

- **Google Play Protect** (*"Unsafe app blocked"* / *"App scan recommended"*): tap **More details → Install anyway**. Newer Android asks for your fingerprint or PIN to confirm.
- **Xiaomi / HyperOS security scan** (*"This app may be risky"*): tap **Continue installation** / **Install anyway** (some phones make you wait a few seconds).
- **"App not installed"**: you probably have an old copy from another source. Uninstall it, then install again.

Since v4.2.1 the app is signed with a proper release key and asks for fewer permissions, which avoids most of these warnings. To check your download is genuine, compare the APK's SHA-256 with the one in the [release notes](https://github.com/Rohan-Reyes/Hyper120/releases/latest). The signing certificate SHA-256 is `B1:01:F1:83:C5:8F:3C:F8:4A:30:76:23:84:E5:E7:B5:A6:CD:0B:37:46:E4:33:B3:EA:E6:00:C5:E9:4B:C1:80`.

<details>
<summary>Optional: install and whitelist with ADB</summary>

```bash
adb install -r Hyper120.apk
adb shell dumpsys deviceidle whitelist +com.custom.game120hz
adb shell appops set com.custom.game120hz RUN_ANY_IN_BACKGROUND allow
```
</details>

## Does it work on my phone?

Tap **Apply**. Hyper120 shows the requested rate, the active display mode and the FPS measured on its own screen. For full details, open **Check** on the home screen.

| Status | Devices |
|---|---|
| ✅ **Verified** | Xiaomi 14 (`houji`), HyperOS / Android 16 & 17, China ROM: 60, 90 and 120Hz all confirmed |
| ✅ **Reported working** | Xiaomi 17 (`pudding`, [#1](https://github.com/Rohan-Reyes/Hyper120/issues/1)), Xiaomi 15T Pro, Xiaomi 12T · POCO X8 Pro (`klee`, [#2](https://github.com/Rohan-Reyes/Hyper120/issues/2)), POCO X7 Pro, POCO F7, POCO F6 Pro, POCO X6 Pro 5G, POCO X4 GT · Redmi Note 17 / 17 Pro 5G, Note 15, Note 14 / 14 Pro 5G, Note 10 Pro, Redmi 15 5G, 15C, 14C, 13C, 13x, 10 |
| ✅ **Expected to work** | Any Xiaomi, Redmi or POCO phone with HyperOS or MIUI and a 90Hz+ screen, including the Xiaomi 15 / 14 / 13 / 12 series (incl. T and Ultra), Redmi K80 / K70 / K60 / K50 and Note 14 / 13 / 12 Pro & Turbo, POCO F / X / M series, and Xiaomi Pad 6 / 7 |

<details>
<summary><b>Community-reported working games & devices</b> (349 reports across 59 games via GitHub Issues)</summary>
<br>

| Game | Working Reports |
|---|---|
| Free Fire | 80 |
| Free Fire MAX | 51 |
| RoV | 22 |
| Standoff 2 | 15 |
| Fortnite | 11 |
| Blood Strike | 10 |
| Free Fire VN | 10 |
| PUBG MOBILE | 10 |
| eFootball™ | 10 |
| Mobile Legends: Bang Bang | 9 |
| Call of Duty: Mobile | 8 |
| Wild Rift | 6 |
| Car Parking | 5 |
| EA SPORTS FC Mobile | 5 |
| Minecraft | 4 |
| Brawl Stars · Free Fire India · UFL · War Robots | 3 each |

> *Note: Counts reflect user-submitted GitHub issue reports (`Works above 60 / 90 / 120 / 144`) on Xiaomi / Redmi / POCO devices. Individual FPS limits still apply per game and device (e.g. Roblox is capped at 60 FPS on the official Android client despite some user reports).*

**Most-reported working devices:** POCO X7 Pro (Global: 28) · POCO X8 Pro (Global: 21) · POCO F6 Pro (EEA: 10) · POCO F7 (Global: 9) · Redmi 13C (Global: 9) · REDMI 15C (Global: 8) · Redmi Note 14 (Global: 7) · POCO X4 GT (Global: 6) · POCO X6 Pro 5G (EEA: 6) · REDMI Note 17 Pro 5G (Global: 6) · Redmi 14C (Global: 5) · REDMI Note 15 (Global: 5) · Redmi Note 14 Pro 5G (Global: 5) · Redmi 10 (Global: 5) · Xiaomi 12T (Global: 5).

</details>

If the tester says **works** but a game still runs at 60, the game itself is the limit (see the [game list](#game-list-which-games-can-actually-go-above-60)). If the tester says **Clamped**, tap **Report** so we can look into your ROM.

## Game list: which games can actually go above 60?

Hyper120 removes the **phone's** 60Hz cap. Every game also has **its own** limit, and no app can push a game past it. If a game stops at 60, the screen runs at 120 but the game only draws 60 new frames. Many games also show their 90/120 option **only on phones the developer has approved**.

The app tags these games in its list (`UP TO 120`, `90 MAX`, `60 MAX`) and downloads this list once a day, so new entries reach you without an update. Long-press a game for tips, its own rate, or to report how it runs.

<!-- games:table -->
| ✅ Up to 120 (turn it on in the game) | 🔵 90 max | 🟠 60 max (game's own limit) |
|---|---|---|
| **Mobile Legends: Bang Bang**: HyperOS 4 working report on Redmi K90 Pro Max | **Free Fire / Free Fire MAX / India / VN**: Free Fire decides which phones go above 60 FPS | **PUBGM FLASH**: Self-capped at ~50–60 FPS |
| **Call of Duty: Mobile**: FPS varies by device, regional build and game mode |  | **Roblox**: Capped at 60. Measured: 60 FPS while the screen ran at 120Hz |
| **PUBG Mobile / BGMI**: Graphics: Smooth → Frame Rate: Ultra Extreme |  | **Genshin Impact**: 120 is iPhone / iPad only |
| **Honor of Kings**: Settings → Graphics → 120 FPS |  | **Honkai: Star Rail**: 120 is iPhone / iPad only |
| **League of Legends: Wild Rift**: Graphics → 90 / 120 on supported phones |  | **Zenless Zone Zero**: Locked to 60 on phones |
| **Delta Force**: Up to 90 / 120 on supported phones |  | **Wuthering Waves**: The 120 option was removed |
| **Standoff 2**: Settings → Video → Target frame rate 120 |  | **Pokémon UNITE**: High frame rate mode = 60 |
| **Brawl Stars**: Up to 120 on supported devices; POCO F5 Pro EEA report stayed at 60 |  | **PPSSPP (PSP games)**: PSP games run at their original 60 / 30 |
| **Clash of Clans**: Above 60 reported on POCO F6 India; mixed across devices |  | **Bus Simulator Indonesia**: In-game frame-rate setting tops out at 60 |
| **Clash Royale**: 120 FPS reported by a POCO X7 Pro player |  | **Truckers of Europe 3**: In-game frame-rate setting tops out at 60 |
| **Minecraft**: Xiaomi 14: 60 → 119 FPS in Game Turbo |  | **eFootball**: Graphics → Frame Rate tops out at 60 |
| **Asphalt Legends**: High FPS varies by device; POCO F6 report stayed at 60 |  | **Monster Hunter Now**: 30 on the map, 60 in hunts |
| **CSR 2**: Up to 120 |  | **Archero 2**: Measured: 60 FPS in the lobby on a Xiaomi 14 |
| **Top Drives**: Settings → High FPS (120 if supported) |  |  |
| **Pokémon GO**: Settings → Advanced → Native refresh rate |  |  |
| **EA SPORTS FC Mobile**: 90 / 120 only on some phones |  |  |
| **World of Tanks Blitz**: 120 FPS reported on POCO F8 Ultra with HyperOS 4 |  |  |
| **Block Blast!**: Measured: 120 FPS on a Xiaomi 14 with Hyper120 |  |  |
| **Spaceflight Simulator**: Measured: 120 FPS on a Xiaomi 14 with Hyper120 |  |  |
| **8 Ball Pool**: 120 FPS in 2020 high-refresh game lists (untested) |  |  |
| **Subway Surfers**: 120 FPS in 2020 high-refresh game lists (untested) |  |  |
| **Shadow Fight 2**: 120 FPS in 2020 high-refresh game lists (untested) |  |  |
| **Shadow Fight 3**: 120 FPS in 2020 high-refresh game lists (untested) |  |  |
| **Shadowgun Legends**: 120 FPS in 2020 high-refresh game lists (untested) |  |  |
| **Dead Trigger 2**: 120 FPS in 2020 high-refresh game lists (untested) |  |  |
| **Pixel Gun 3D**: 120 FPS in 2020 high-refresh game lists (untested) |  |  |
| **Plants vs Zombies 2**: 120 FPS in 2020 high-refresh game lists (untested) |  |  |
| **Soul Knight**: 120 FPS in 2020 high-refresh game lists (untested) |  |  |
| **Hill Climb Racing 2**: 120 FPS in 2020 high-refresh game lists (untested) |  |  |
| **Temple Run 2**: 120 FPS in 2020 high-refresh game lists (untested) |  |  |
| **Sonic Dash**: 120 FPS in 2020 high-refresh game lists (untested) |  |  |
| **Marvel Contest of Champions**: 120 FPS in 2020 high-refresh game lists (untested) |  |  |
| **Mortal Kombat**: 120 FPS in 2020 high-refresh game lists (untested) |  |  |
| **Injustice 2**: 120 FPS in 2020 high-refresh game lists (untested) |  |  |
| **Summoners War**: 120 FPS in 2020 high-refresh game lists (untested) |  |  |
| **Toon Blast**: 120 FPS in 2020 high-refresh game lists (untested) |  |  |
| **Tank Stars**: 120 FPS in 2020 high-refresh game lists (untested) |  |  |
| **Stick War: Legacy**: 120 FPS in 2020 high-refresh game lists (untested) |  |  |
| **Traffic Rider**: 120 FPS in 2020 high-refresh game lists (untested) |  |  |
| **Bullet Force**: 120 FPS in 2020 high-refresh game lists (untested) |  |  |
| **Mini Metro**: 120 FPS in 2020 high-refresh game lists (untested) |  |  |
| **Alto's Odyssey**: 120 FPS in 2020 high-refresh game lists (untested) |  |  |
| **Grimvalor**: 120 FPS in 2020 high-refresh game lists (untested) |  |  |
| **Super Mario Run**: 120 FPS in 2020 high-refresh game lists (untested) |  |  |
| **Dragon Ball Legends**: 120 FPS in 2020 high-refresh game lists (untested) |  |  |
| **Old School RuneScape**: 120 FPS in 2020 high-refresh game lists (untested) |  |  |
| **RoV / Arena of Valor**: 22+ community working reports above 60 FPS |  |  |
| **Blood Strike**: 10+ community working reports above 60 FPS |  |  |
| **Car Parking Multiplayer**: 5+ community working reports above 60 FPS |  |  |
| **Fortnite**: Xiaomi Pad 8 Pro: 120 FPS initially; 60 FPS after warming up |  |  |
<!-- /games:table -->

<sub>Compiled from developer pages, patch coverage and player reports as of November 2026. Games change their limits in updates. Know a game that belongs here? <a href="https://github.com/Rohan-Reyes/Hyper120/issues/new/choose">Open an issue</a>.</sub>

## FAQ

**The tester says "Clamped at 60". What now?**
First check **Settings → Display → Refresh rate** is set to **120Hz (High)**. On 60Hz (Standard) the phone itself stays at 60 and nothing can go higher. This fixed it on a Xiaomi 17 ([#1](https://github.com/Rohan-Reyes/Hyper120/issues/1)).

**It works in the tester, but my game still runs at 60. Why?**
The game has its own limit. The tester proves the phone's cap is gone; games like Roblox and Genshin Impact are built to stop at 60 on Android. Check the [game list](#game-list-which-games-can-actually-go-above-60).

**Which popular games are stuck at 60?**
<!-- games:names60 -->PUBGM FLASH, Roblox, Genshin Impact, Honkai: Star Rail, Zenless Zone Zero, Wuthering Waves, Pokémon UNITE, PPSSPP (PSP games), Bus Simulator Indonesia, Truckers of Europe 3, eFootball, Monster Hunter Now and Archero 2<!-- /games:names60 -->. They limit themselves, so they stay at 60 even with Hyper120 on. The app tags them `60 MAX`.

**Which games can go above 60?**
<!-- games:names120 -->Mobile Legends: Bang Bang, Call of Duty: Mobile, PUBG Mobile / BGMI, Honor of Kings, League of Legends: Wild Rift, Delta Force, Standoff 2, Brawl Stars, Clash of Clans, Clash Royale, Minecraft, Asphalt Legends, CSR 2, Top Drives, Pokémon GO, EA SPORTS FC Mobile, World of Tanks Blitz, Block Blast!, Spaceflight Simulator, 8 Ball Pool, Subway Surfers, Shadow Fight 2, Shadow Fight 3, Shadowgun Legends, Dead Trigger 2, Pixel Gun 3D, Plants vs Zombies 2, Soul Knight, Hill Climb Racing 2, Temple Run 2, Sonic Dash, Marvel Contest of Champions, Mortal Kombat, Injustice 2, Summoners War, Toon Blast, Tank Stars, Stick War: Legacy, Traffic Rider, Bullet Force, Mini Metro, Alto's Odyssey, Grimvalor, Super Mario Run, Dragon Ball Legends, Old School RuneScape, RoV / Arena of Valor, Blood Strike, Car Parking Multiplayer and Fortnite<!-- /games:names120 -->, once you turn on the high frame rate in the game's settings. Many only show that option on phones the developer has approved. <!-- games:names90 -->Free Fire / Free Fire MAX / India / VN<!-- /games:names90 --> top out at 90.

**My game isn't on the list. How do I know?**
Look in the game's graphics settings for a frame-rate option. If the highest choice is 60 (or there's none), the game is most likely capped at 60. Confirm with Game Turbo's FPS counter, then long-press the game in Hyper120 and tap **Report how it runs** so it can be added.

**My game has no 120 FPS option. Can Hyper120 add it?**
No. Games such as Mobile Legends, PUBG Mobile and Call of Duty: Mobile decide which phones see their 90/120 option. Hyper120 makes sure the screen isn't the bottleneck once the game asks for more.

**How do I see a game's real FPS?**
Use the FPS counter in Game Turbo's performance overlay. Developer options → *Show refresh rate* shows the **screen** rate, not the game's: in a 60-capped game it can say 120 while the game still draws 60.

**Which rate should I pick?**
The highest your game supports. Choosing 120 for a game that tops out at 90 does no harm. Picking 60 sends games back to normal.

**How do I turn it off for a game?**
Untick it. PowerKeeper keeps the last value until it restarts, so to switch back right away pick 60 and tap Apply, or reboot.

**Does it drain my battery?**
Only ticked games run faster, and only while they're open. PowerKeeper and adaptive refresh stay on for everything else.

## How it works

On HyperOS and MIUI, `com.miui.powerkeeper` (`DisplayFrameSetting`) decides each app's refresh rate when it comes to the foreground. Games it doesn't know are put in `mDefaultGameApp(60)` and capped at 60Hz.

Xiaomi's own game service (Joyose) lifts that cap with a broadcast. Hyper120 sends the same broadcast for the apps you choose:

```text
action   com.xiaomi.joyose.OVERRIDE_GAME_FRESHRATE
package  com.miui.powerkeeper
extras   override_pkg_name = com.mobile.legends
         override_freshrate = 120
```

PowerKeeper adds the app to `mPrivGames` and stops capping it. PowerKeeper itself and adaptive refresh (`is_smart_fps=1`) stay on.

<details>
<summary>Proof from <code>dumpsys</code> (Mobile Legends, Xiaomi 14)</summary>

Before: PowerKeeper clamps the game to the 60Hz mode.

```text
mDisplayModeSpecs={baseModeId=2 ... render: (0.0 60.0)}
mActiveRenderFrameRate=60.000004
```

With Hyper120, PowerKeeper and Smart FPS still enabled:

```text
mDisplayModeSpecs={baseModeId=1 allowGroupSwitching=false primary=physical: (0.0 Infinity) render: (0.0 120.0) ...}
mActiveRenderFrameRate=120.00001
fpsconfig mPrivGames={com.mobile.legends=120, com.garena.game.codm=120, com.mojang.minecraftpe=120, com.xq.archeroii=120, ...}
```
</details>

**Privacy:** no account, no ads, no analytics SDKs. **Anonymous usage** is always on (disclosed during setup and in **About**): the app sends a random install ID and app version at most once every 12 hours to `hyper120.aten-systems.site/api/ping` for the active-user count.

## Build from source

Built with Gradle (JDK 17+, build-tools 36.0.0, `platforms;android-36.1`). Without a release key the APK is signed with a local debug key.

```bash
git clone https://github.com/Rohan-Reyes/Hyper120.git
cd Hyper120
export ANDROID_HOME=/path/to/Android/Sdk   # defaults to %LOCALAPPDATA%\Android\Sdk on Windows
tools/build.sh             # build/Hyper120.apk
tools/build.sh --install   # build and adb install
```

<details>
<summary>Regenerating the icon and README images</summary>

- `python tools/make_icon.py` writes the adaptive launcher icon, Quick Settings tile and SVG logo from one geometry. `python tools/render_icon_png.py` exports the PNGs with headless Chrome.
- `python tools/make_ui_icons.py` writes the in-app line icons.
- **Game list:** edit `data/games.json` (bump `"version"`), then run `python tools/sync_games.py`. It updates the bundled copy, `web/games.json` (which installed apps download daily) and the tables in this README and on the website.
- `python tools/make_readme_images.py <dir>` builds `docs/images/` and the banner from `adb exec-out screencap -p` captures named `01_home.png`, `02_list.png`, `03_tester.png`, `04_about.png`.
</details>

## Project layout

```
src/        App source (plain Java, no AndroidX)
res/        Icons and drawables
web/        Landing page (hyper120.aten-systems.site)
tools/      Build script, icon and README image generators
docs/       README images
assets/     In-game screenshots
```

## Support

Hyper120 is free and open source ([GPL-3.0](LICENSE)). A **Google Play Store** release is coming soon for one-tap installs and updates (the GitHub APK stays free). If it made your games smoother — or you want to help cover the $25 Play Developer fee — you can [buy me a coffee](https://buymeacoffee.com/rohan_reyes) ☕. Bug reports and device results are just as welcome: [open an issue](https://github.com/Rohan-Reyes/Hyper120/issues/new/choose).

<sub>Made by Rohan Reyes · [ATEN Systems](https://aten-systems.site). Not affiliated with Xiaomi.</sub>
