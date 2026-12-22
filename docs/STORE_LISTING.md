# Mega Den — Play Store listing & release checklist

Draft for review. Publisher: Quill and Cell LLC. Package: `com.quillandcell.megaden`.
Recommended edition for v1.0: **paid** (`bundlePaidRelease`, no billing SDK) at **$3.99** with a 90-minute
Google Play free trial (create it as a **Game**), cheaper than MD.emu with more features (see COMPETITORS.md).

## Listing text

**App name (30):** `Mega Den: Genesis Emulator`

**Short description (80):**
`Genesis / Mega Drive emulator with a real 6-button pad. Bring your own games.`  (live text may differ slightly; rule: no "no ads", "free", "sale", price or "limited time" in title or short description)

**Full description:**

> Mega Den plays your own 16-bit console game files, powered by the open-source ClownMDEmu engine,
> with the comfort features modern players expect.
>
> **Made for the 16-bit era's 3- and 6-button pads.** The touch pad has the classic rising row of
> A B C, plus X Y Z and Mode when a game uses the 6-button pad (picked automatically from the game
> file, or set per game). Roll your thumb from B to B+C without lifting; A and C never get hit by
> accident. Drag every control where you want it, change size and see-through, turn on haptics and
> diagonal assist, or turbo any button.
>
> **Controllers and friends.** Bluetooth and USB controllers are detected, with sensible layouts for
> Xbox, PlayStation and 8BitDo pads and full remapping. Two players, or up to four with the Team Player
> or 4 Way Play multitap. Quick save / load and rewind on controller buttons.
>
> **CD games too, no BIOS hunting.** Plays games for the console's CD add-on (.cue + .bin, .iso or
> .chd) with the engine's own open-source boot program, so you don't need a console BIOS file.
>
> **Every region.** Auto-detects the region from the game (60 Hz whenever possible), or force USA,
> Europe (50 Hz) or Japan per game.
>
> **Your files, as they are.** Plays .md, .gen, .bin and .smd game files (copier dumps are converted
> automatically), also inside .zip or .7z archives. Cheat files from RetroArch (.cht) and the classic
> PC emulators (.pat) import in one tap; Game Genie and Pro Action Replay codes are checked as you type.
>
> **Translations and ROM hacks.** Add a .ips, .bps or .ups patch to any game; it's applied as the game
> starts and your original file is never changed.
>
> **Saves you can trust.** In-game saves reach your phone's storage within seconds, written safely so a
> dead battery can't corrupt them, and are never overwritten by rewinds or save states. Auto-save keeps
> your exact spot whenever you leave. Battery saves move to and from PC emulators, and a sync folder
> (Syncthing, FolderSync or your cloud-drive app) keeps them in step between devices.
>
> **Everything included, one price.** No in-app purchases, no subscription. Rewind, 2×/4× fast-forward,
> CRT and LCD shaders, 4:3 / square-pixel / stretch with integer scaling, picture size and position for
> clip-on controllers and foldables, an experimental widescreen mode, unlimited save states with
> thumbnails, game volume and a Bluetooth-headphones mode.
>
> **Optional cover art download; no ads, no tracking, no accounts.** Only a game's name is sent, to fetch its picture. (Current full text: store/english_full_description_1.1.0.txt)
>
> Mega Den comes with **no games**. Play only game files you own and made yourself from your own
> cartridges. You choose a folder with Android's file picker, so no storage permission is needed.
>
> Free software: the app is AGPLv3. Full source code: github.com/quillandcell-commits/mega-den.
>
> **Part of the Den family** of emulators from Quill and Cell: no ads, no tracking, bring your own games.
>
> Mega Den is not affiliated with, endorsed by, or sponsored by Sega. Trademarks belong to their owners.

### Trademark rules (avoid takedowns)
* Don't use "Sega", "Genesis", "Mega Drive" or "Sonic" in the **title, icon, or screenshots**.
* The description above avoids those terms except the required non-affiliation line; that is the safest choice.
  (If you want discoverability, one factual mention such as "plays Genesis / Mega Drive game files you own" is the
  most you should add — check with a lawyer first.)
* Screenshots: show only the **CC0 Den Test Pattern ROM**, homebrew you have rights to, the library with generic
  names, the Quick Menu, the layout editor (3- and 6-button pads) and the console-setup section.
  **No commercial game footage and no box art.**
* The touch pad and icon are our own designs (house + generic three-button pad), not Sega's controller artwork.

## Policy forms
* **Data safety (1.1.0+):** see store/data-safety-1.1.0.txt (Files and docs: collected, optional, ephemeral, for app functionality; not shared). The only permissions are INTERNET + ACCESS_NETWORK_STATE, used for optional cover art only.
* **Content rating (IARC):** utility/emulator with no built-in content → Everyone / PEGI 3.
* **Ads:** "No, my app does not contain ads."
* **Target audience:** 13+.
* **App access:** no login.
* **Privacy policy URL:** https://quillandcell.com/mega-den/privacy/ (page: `docs/privacy-mega-den.html`).

## Release steps
1. `keystore.properties` next to `settings.gradle.kts` (never committed) pointing at e.g. `D:\Keys\megaden.jks`,
   alias `megaden` (same scheme as Cartridge Den's `cartden.jks`).
2. Bump `versionCode` / `versionName` in `app/build.gradle.kts`.
3. `gradlew bundlePaidRelease` → `app/build/outputs/bundle/paidRelease/app-paid-release.aab`.
4. Upload to Internal testing, then Production. Native debug symbols are already inside the AAB.

## AGPLv3 compliance checklist (each release)
* [ ] Push and tag the exact release commit in `github.com/quillandcell-commits/mega-den` (public).
* [ ] Repository includes `third_party/` (ClownMDEmu at a4e557c + patches 0001/0002, clownresampler, Oboe, LZ4),
      build files, `LICENSE` (AGPLv3) and build instructions (`./gradlew bundlePaidRelease` needs no secrets).
* [ ] In-app: ⋮ → **Open source licenses** shows AGPLv3, GPLv3, Apache-2.0, NOTICES and both source links.
* [ ] Store description has the source link.
* [ ] `keystore.properties` and `*.jks` are not in the repo (`.gitignore` covers both).

### Open question for a lawyer (not legal advice)
The **freemium** flavor links Google's proprietary Play Billing library; with an AGPL core this is at least as
debatable as with 16-Bit Den's GPLv3 bsnes. The **paid** flavor has no proprietary SDK. Recommendation: ship paid.

Signing: Mega Den Google Play upload key = D:\Keys\segaden.jks, alias segaden, SHA1 A2:3C:02:5B:2C:CB:D7:57:97:E2:42:2C:11:CA:31:D9:B3:5E:18:55 (created in Android Studio Dec 19, 2026). megaden.jks is NOT registered with Play; do not use it.
