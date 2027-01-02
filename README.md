<div align="center">

<img src="docs/images/icon-512.png" width="88" alt="">

# Hyper120

**Your games at 90, 120 or 144 Hz on Xiaomi, Redmi and POCO.**<br>
Experimental on [13 more brands](#other-brands-experimental), including Samsung, OnePlus and Pixel.<br>
Free and open source. No root, no PC, no ads.

[![Latest release](https://img.shields.io/github/v/release/Rohan-Reyes/Hyper120?label=download&color=38BDF8)](https://github.com/Rohan-Reyes/Hyper120/releases/latest)
[![Downloads](https://img.shields.io/github/downloads/Rohan-Reyes/Hyper120/total?color=818CF8)](https://github.com/Rohan-Reyes/Hyper120/releases)
[![Android 8.0+](https://img.shields.io/badge/Android-8.0%2B-3DDC84?logo=android&logoColor=white)](#install)
[![License: GPL-3.0](https://img.shields.io/badge/license-GPL--3.0-blue)](LICENSE)

### [Download the APK](https://github.com/Rohan-Reyes/Hyper120/releases/latest)

[Website](https://hyper120.aten-systems.site) · [Add to Obtainium](https://apps.obtainium.imranr.dev/redirect.html?r=obtainium://app/%7B%22id%22%3A%22com.custom.game120hz%22%2C%22url%22%3A%22https%3A%2F%2Fgithub.com%2FRohan-Reyes%2FHyper120%22%2C%22author%22%3A%22Rohan-Reyes%22%2C%22name%22%3A%22Hyper120%22%7D) · [Report a phone or game](https://github.com/Rohan-Reyes/Hyper120/issues/new/choose) · [Buy me a coffee](https://buymeacoffee.com/rohan_reyes)

<img src="docs/images/banner.png" alt="Hyper120 5.0 on a phone: the game list, the home screen at 120 Hz and the light theme">

</div>

## The problem, and the fix

Your screen can do 120 Hz, but HyperOS and MIUI hold many games at **60**, even when the phone is set to 120.

Hyper120 asks PowerKeeper, the system service that sets this limit, to lift it **only for the games you pick**. PowerKeeper stays on, and everything else on your phone works as before. Other brands need [a different method](#other-brands-experimental), which is still experimental.

1. **Pick your games.** They are found and ticked for you.
2. **Tap Apply.** The request is re-sent while the screen is on (every 15 seconds, or the time you choose) and after a restart.
3. **See it work.** Check measures the real rate of your screen.

## New in 5.3

- **5.3.5:** the coffee button in the app is now a link to my free Roblox game, [Worst Paramedic Ever](https://worstparamedic.aten-systems.site) (ages 16+ for now), and the FAQ and game tips are in Czech
- **5.3.4:** pages scroll even when your thumb starts on a button, Apply asks again by itself when the phone misses the first request, you choose how often the request is re-sent (Home → Background override), and Czech
- **5.3.3:** a new flat [Material style](#features) (About → Appearance → Style; liquid glass stays the default), an overlay crash fix, checks and reports that no longer say "works" when it didn't, and a longer wait for Shizuku on phones with little memory
- **5.3.2:** about 60 fixes from a full review. Shizuku works after a restart without opening the app, vivo and iQOO rates are really applied, a check no longer passes when the phone ignored the request, and the debloater reads the phone again before it switches anything off
- **5.3.1:** Japanese, a Free Fire button on Home for its players, a retry when another brand's phone turns a request down, Android's own 60 FPS limit on games lifted even when the screen settings can't be read, and reports that never include the name you gave your phone
- **First steps beyond Xiaomi:** experimental support for Samsung, OnePlus, Oppo, Realme, Pixel, Nothing, Motorola, Honor, Huawei, Tecno, Infinix, vivo and iQOO. A OnePlus 13 owner [reports it working](https://github.com/Rohan-Reyes/Hyper120/issues/1399) and the vivo method was tested on an iQOO tablet. The other brands have no confirmed result yet, so [please report what happens on yours](https://github.com/Rohan-Reyes/Hyper120/issues/new/choose)
- **New debloater page:** search, filters, and several apps at once
- **Safer debloater:** apps your phone is using are locked, and only built-in apps that can be restored are removed. [How it stays safe](#debloater)
- **Honest check:** a request your phone refused never counts as a pass

## New in 5.0

- **Liquid Glass** look: Lite, Simple or Max. Lite is the smoothest on slower phones
- **Light theme**
- **Features** and **Device** tabs, with Device Check, game profiles and HyperOS tools
- **Clearer results:** if 144 Hz fails but 120 works, it says so
- **Less work in the background** while the screen is off
- Portuguese (Brazil), Hindi, Vietnamese and Filipino

Everything from 4.6 is still free. [Full release notes](https://github.com/Rohan-Reyes/Hyper120/releases/latest)

<table>
  <tr>
    <td align="center"><img src="docs/images/home.png" width="240" alt="Home screen"><br><b>Home</b><br><sub>Pick a rate, tap Apply</sub></td>
    <td align="center"><img src="docs/images/apps.png" width="240" alt="Game list"><br><b>Games</b><br><sub>Each game shows its own limit</sub></td>
    <td align="center"><img src="docs/images/check.png" width="240" alt="Check override screen"><br><b>Check</b><br><sub>Measured, not guessed</sub></td>
  </tr>
  <tr>
    <td align="center"><img src="docs/images/features.png" width="240" alt="Features tab"><br><b>Features</b><br><sub>Overlay, profiles, HyperOS tools</sub></td>
    <td align="center"><img src="docs/images/device.png" width="240" alt="Device tab"><br><b>Device</b><br><sub>Screen, battery and heat</sub></td>
    <td align="center"><img src="docs/images/light.png" width="240" alt="Light theme"><br><b>Light theme</b><br><sub>Free for everyone</sub></td>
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

## Install

1. On your phone, download **Hyper120.apk** from the [latest release](https://github.com/Rohan-Reyes/Hyper120/releases/latest) and open it. For automatic updates, use [Obtainium](https://apps.obtainium.imranr.dev/redirect.html?r=obtainium://app/%7B%22id%22%3A%22com.custom.game120hz%22%2C%22url%22%3A%22https%3A%2F%2Fgithub.com%2FRohan-Reyes%2FHyper120%22%2C%22author%22%3A%22Rohan-Reyes%22%2C%22name%22%3A%22Hyper120%22%7D).
2. Set your screen to its top rate: **Settings → Display → Refresh rate**. Hyper120 can't go above this setting.
3. Open **Hyper120** and tap **Apply**. Your games are already ticked.
4. **Keep it running:** in Hyper120, open **About → App info · Autostart**. Turn on **Autostart** and set **Battery saver** to **No restrictions**. Without this, HyperOS may stop it.

5. **Not a Xiaomi, Redmi or POCO?** Home shows an "Experimental on this phone" card. If your phone needs a permission, the card asks for it.

Updating from an older version? Install over it. Your games and settings stay.

<details>
<summary><b>Your phone shows a warning?</b> That is normal for apps outside the Play Store</summary>
<br>

- **Google Play Protect:** tap **More details → Install anyway**. Newer Android asks for your fingerprint or PIN.
- **Xiaomi security scan:** tap **Continue installation** or **Install anyway**. Some phones make you wait a few seconds.
- **"App not installed":** you probably have a copy from another source. Uninstall it, then try again.

To check that your download is genuine, compare its SHA-256 with the one in the [release notes](https://github.com/Rohan-Reyes/Hyper120/releases/latest). The signing certificate SHA-256 is `B1:01:F1:83:C5:8F:3C:F8:4A:30:76:23:84:E5:E7:B5:A6:CD:0B:37:46:E4:33:B3:EA:E6:00:C5:E9:4B:C1:80`.
</details>

<details>
<summary>Optional: install and whitelist with ADB</summary>

```bash
adb install -r Hyper120.apk
adb shell dumpsys deviceidle whitelist +com.custom.game120hz
adb shell appops set com.custom.game120hz RUN_ANY_IN_BACKGROUND allow
```
</details>

> **Coming to Google Play.** Tester sign-up is open: [sign up to test it first](https://hyper120.aten-systems.site/beta/). The GitHub version stays free with nothing locked. The Play version will add optional paid extras, such as photo themes and session history, and their code is not in this repo.

## Will it work for you?

You need a **Xiaomi, Redmi or POCO** phone with HyperOS or MIUI, a screen **above 60 Hz**, and a **game that allows it**. Other brands are experimental: see the last row.

| Status | Devices |
|---|---|
| ✅ **Verified** | Xiaomi 14 (`houji`), HyperOS / Android 16 and 17, China ROM. Tested by me at 60, 90 and 120 Hz |
| ✅ **Reported working** | Xiaomi 17 (`pudding`, [#1](https://github.com/Rohan-Reyes/Hyper120/issues/1)), Xiaomi 15T Pro, Xiaomi 12T · POCO X8 Pro (`klee`, [#2](https://github.com/Rohan-Reyes/Hyper120/issues/2)), POCO X7 Pro, POCO F7, POCO F6 Pro, POCO X6 Pro 5G, POCO X4 GT · Redmi Note 17 / 17 Pro 5G, Note 15, Note 14 / 14 Pro 5G, Note 10 Pro, Redmi 15 5G, 15C, 14C, 13C, 13x, 10 |
| ✅ **Expected to work** | Any Xiaomi, Redmi or POCO phone with HyperOS or MIUI and a 90Hz+ screen, including the Xiaomi 15 / 14 / 13 / 12 series (incl. T and Ultra), Redmi K80 / K70 / K60 / K50 and Note 14 / 13 / 12 Pro & Turbo, POCO F / X / M series, and Xiaomi Pad 6 / 7 |
| 🧪 **Experimental** | Samsung, OnePlus, Oppo, Realme, vivo, iQOO, Pixel, Nothing, Motorola, Honor, Huawei, Tecno, Infinix. One good report from a OnePlus 13, and tested on an iQOO tablet. See [Other brands](#other-brands-experimental) |

<details>
<summary><b>Community-reported working games & devices</b> (349 reports across 59 games via GitHub Issues)</summary>
<br>

| Game | Reports above 60 |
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

> *Free Fire is reported working on many phones, but it stayed at 60 on my Xiaomi 14. Counts reflect user-submitted GitHub issue reports (`Works above 60 / 90 / 120 / 144`) on Xiaomi / Redmi / POCO devices. Individual FPS limits still apply per game and device (e.g. Roblox is capped at 60 FPS on the official Android client despite some user reports).*

**Most-reported working devices:** POCO X7 Pro (Global: 28) · POCO X8 Pro (Global: 21) · POCO F6 Pro (EEA: 10) · POCO F7 (Global: 9) · Redmi 13C (Global: 9) · REDMI 15C (Global: 8) · Redmi Note 14 (Global: 7) · POCO X4 GT (Global: 6) · POCO X6 Pro 5G (EEA: 6) · REDMI Note 17 Pro 5G (Global: 6) · Redmi 14C (Global: 5) · REDMI Note 15 (Global: 5) · Redmi Note 14 Pro 5G (Global: 5) · Redmi 10 (Global: 5) · Xiaomi 12T (Global: 5).

</details>

### Which games go above 60?

Hyper120 removes the **phone's** limit. A game can also have **its own** limit, and no app can push past that. **Roblox** and **Genshin Impact** stay at 60. **Free Fire** may stay at 60 too. Some games show their 90 or 120 option only on phones the developer has approved.

The app marks each known game `UP TO 120`, `90 MAX`, `60 MAX` or `MAY STAY AT 60`, and updates the list daily.

<details>
<summary><b>See all games on the list</b></summary>
<br>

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
</details>

Your game or phone is missing? [Tell me how it runs](https://github.com/Rohan-Reyes/Hyper120/issues/new/choose).

## Other brands (experimental)

No root on any of them. Hyper120 picks the method for your phone by itself, and Home shows what it still needs.

| Brand | How it asks for the rate | What you need |
|---|---|---|
| **OnePlus, Oppo, Realme** | The phone's own display service, per game | Nothing extra |
| **vivo, iQOO** | The phone's own refresh-rate service, while the game is open | Usage access or [Shizuku](https://shizuku.rikka.app/), and the background override |
| **Samsung** | One UI's refresh-rate settings, while the game is open | Shizuku and the background override |
| **Pixel, Nothing, Motorola, Honor, Huawei, Tecno, Infinix** | Android's refresh-rate settings and game mode with Shizuku, or an invisible one-pixel window without it. Android 15 and later hold many games at 60 FPS, and only Shizuku can lift that | Shizuku, or "display over other apps" and usage access. Also the background override |

- **Your settings come back.** Where Hyper120 changes a phone setting, it saves your value first and puts it back when you leave the game.
- **A refusal is shown.** If your phone says no, the check says so and never counts it as a pass.
- **The game still decides its own FPS.** The one-pixel window can only raise the screen's rate.

Tried it? [Tell me your phone model, the game and what Check said](https://github.com/Rohan-Reyes/Hyper120/issues/new/choose), also when it didn't work.

## Features

**For your games**

| | |
|---|---|
| **Rate per game** | Long-press a game to give it its own rate |
| **Auto-add games** | New games are ticked when you install them. Untick one and it stays unticked |
| **Smart-add apps** | Optional: also adds browsers, social, video and music apps |
| **Game profiles** | When a game opens, its rate is sent again and the overlay can show, hide or change style |
| **Live FPS overlay** | Real game FPS, frame time and 1% low with [Shizuku](https://shizuku.rikka.app). Without it, the overlay shows the screen rate and says so |
| **Widget and tile** | Switch rates from your home screen or Control Center |
| **Material style** | A flat look instead of liquid glass, in **About → Appearance → Style**. On Android 12+ it uses your wallpaper's colours. Liquid glass stays the default |

**For your phone**

| | |
|---|---|
| **Check** | Measures the rate your screen really reaches, and tells you if your phone refused the request |
| **Device Check** | Screen, battery and heat in one report, with a measured test |
| **Debloater** | Remove or disable ads, telemetry and extras, several at once. [How it stays safe](#debloater) |
| **HyperOS tools** | Hidden settings, activity explorer, ADB tweaks with reset, and feature flags. Without Shizuku you get the `adb` command to copy |
| **Player reports** | See what others measured on the same game, by phone model |
| **Tasker and MacroDroid** | Turn on **About → Automation**, then send a broadcast to package `com.custom.game120hz`, class `com.custom.game120hz.AutomationReceiver`, with action `com.custom.game120hz.SET` and the extras `rate`, `game`, `background` or `overlay`. Android drops it without the package and class. Example: `adb shell am broadcast -n com.custom.game120hz/.AutomationReceiver -a com.custom.game120hz.SET --ei rate 120` |

Languages: English, Español, Português (Brasil), Bahasa Indonesia, हिन्दी, 日本語, Tiếng Việt, Filipino.

### Debloater

Search the list, filter it by **Safe**, **Advanced** or **Protected**, tick the apps and choose **Remove** or **Disable**. The **Removed** tab brings them back.

- **Only built-in apps can be removed**, because only those can be restored. Others can only be disabled.
- **Apps in use are locked:** your home screen, keyboard, phone, SMS, browser and accessibility apps.
- **Security and Find Device are always locked**, because phones can fail to start without them.
- **It checks afterwards** and names any app your phone refused to change.
- **Not a Xiaomi, Redmi or POCO?** The list was made for HyperOS, so you only see apps that are the same on every brand.

Without [Shizuku](https://shizuku.rikka.app/) you get the `adb` command to copy.

## FAQ

**Check says "Clamped at 60". What now?**
First check **Settings → Display → Refresh rate** is set to **120Hz (High)**. On 60Hz (Standard) the phone itself stays at 60 and nothing can go higher. This fixed it on a Xiaomi 17 ([#1](https://github.com/Rohan-Reyes/Hyper120/issues/1)).

**Check says it works, but my game still runs at 60. Why?**
The game has its own limit. Check proves the phone's cap is gone. Games like Roblox and Genshin Impact are built to stop at 60 on Android. Check the [game list](#which-games-go-above-60).

**Which popular games are stuck at 60?**
These limit themselves: <!-- games:names60 -->PUBGM FLASH, Roblox, Genshin Impact, Honkai: Star Rail, Zenless Zone Zero, Wuthering Waves, Pokémon UNITE, PPSSPP (PSP games), Bus Simulator Indonesia, Truckers of Europe 3, eFootball, Monster Hunter Now and Archero 2<!-- /games:names60 -->. They stay at 60 even with Hyper120 on. The app tags them `60 MAX`.

**Which games can go above 60?**
About 50 on the list, including Mobile Legends, Call of Duty: Mobile, PUBG Mobile and Minecraft, once you turn on the high frame rate in the game's settings. Many only show that option on phones the developer has approved. At most 90: <!-- games:names90 -->Free Fire / Free Fire MAX / India / VN<!-- /games:names90 -->, and these may stay at 60, because Free Fire decides which phones get more.

<details>
<summary>Full list</summary>
<br>

Up to 120: <!-- games:names120 -->Mobile Legends: Bang Bang, Call of Duty: Mobile, PUBG Mobile / BGMI, Honor of Kings, League of Legends: Wild Rift, Delta Force, Standoff 2, Brawl Stars, Clash of Clans, Clash Royale, Minecraft, Asphalt Legends, CSR 2, Top Drives, Pokémon GO, EA SPORTS FC Mobile, World of Tanks Blitz, Block Blast!, Spaceflight Simulator, 8 Ball Pool, Subway Surfers, Shadow Fight 2, Shadow Fight 3, Shadowgun Legends, Dead Trigger 2, Pixel Gun 3D, Plants vs Zombies 2, Soul Knight, Hill Climb Racing 2, Temple Run 2, Sonic Dash, Marvel Contest of Champions, Mortal Kombat, Injustice 2, Summoners War, Toon Blast, Tank Stars, Stick War: Legacy, Traffic Rider, Bullet Force, Mini Metro, Alto's Odyssey, Grimvalor, Super Mario Run, Dragon Ball Legends, Old School RuneScape, RoV / Arena of Valor, Blood Strike, Car Parking Multiplayer and Fortnite<!-- /games:names120 -->.
</details>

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
A higher rate uses more battery, but only in the games you tick and only while they're open. On Xiaomi, Redmi and POCO, PowerKeeper and adaptive refresh stay on for everything else. If a game drains too much, long-press it and pick 90.

**I removed an app in 5.1 and it can't be restored. What now?**
That could happen with apps that aren't built in, such as Notes or Calculator on some phones. You can usually reinstall them from GetApps or Google Play. Since 5.3 such apps can only be disabled.

## How it works

This is the method for Xiaomi, Redmi and POCO. The others are under [Other brands](#other-brands-experimental).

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

Built with Gradle (JDK 17+, Python 3, build-tools 36.0.0, `platforms;android-36.1`). Without a release key the APK is signed with a local debug key.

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
- `python tools/make_readme_images.py <dir>` builds `docs/images/` and the banner from `adb exec-out screencap -p` captures named `home.png`, `apps.png`, `check.png`, `features.png`, `device.png` and `light.png`.
</details>

## Project layout

```
src/        App source (plain Java, no AndroidX)
src-github/ Parts used only by the GitHub build
test/       Tests
res/        Icons and drawables
web/        Landing page (hyper120.aten-systems.site)
tools/      Build script, icon and README image generators
docs/       README images
assets/     In-game screenshots
```

## Credits

vivo and iQOO support is adapted from [vivo-HighRefresh-NoRoot](https://github.com/AndroPlus-org/vivo-HighRefresh-NoRoot) by AndroPlus, used under the MIT License.

<details>
<summary>License text</summary>

```
MIT License

Copyright (c) 2026 AndroPlus

Permission is hereby granted, free of charge, to any person obtaining a copy
of this software and associated documentation files (the "Software"), to deal
in the Software without restriction, including without limitation the rights
to use, copy, modify, merge, publish, distribute, sublicense, and/or sell
copies of the Software, and to permit persons to whom the Software is
furnished to do so, subject to the following conditions:

The above copyright notice and this permission notice shall be included in all
copies or substantial portions of the Software.

THE SOFTWARE IS PROVIDED "AS IS", WITHOUT WARRANTY OF ANY KIND, EXPRESS OR
IMPLIED, INCLUDING BUT NOT LIMITED TO THE WARRANTIES OF MERCHANTABILITY,
FITNESS FOR A PARTICULAR PURPOSE AND NONINFRINGEMENT. IN NO EVENT SHALL THE
AUTHORS OR COPYRIGHT HOLDERS BE LIABLE FOR ANY CLAIM, DAMAGES OR OTHER
LIABILITY, WHETHER IN AN ACTION OF CONTRACT, TORT OR OTHERWISE, ARISING FROM,
OUT OF OR IN CONNECTION WITH THE SOFTWARE OR THE USE OR OTHER DEALINGS IN THE
SOFTWARE.
```

</details>

### Supporters

Thank you to the people who paid to keep Hyper120 going:

- **farofapleys** · Founder #2, Super Supporter

## Support

Hyper120 is free, open source ([GPL-3.0](LICENSE)) and built by a student in their spare time. If it made your games smoother, even a $1 coffee keeps the updates coming.

[<img src="https://img.shields.io/badge/Buy%20me%20a%20coffee-FFDD00?style=for-the-badge&logo=buymeacoffee&logoColor=black" alt="Buy me a coffee">](https://buymeacoffee.com/rohan_reyes)

A star, a [bug report or a device result](https://github.com/Rohan-Reyes/Hyper120/issues/new/choose) helps just as much.

<sub>Made by Rohan Reyes · [ATEN Systems](https://aten-systems.site). Not affiliated with Xiaomi or any other brand named here.</sub>
