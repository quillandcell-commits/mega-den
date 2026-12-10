# Mega Den — competitor analysis and gap check

Researched Dec 9, 2026 (store listings, roundups and review summaries). Goal from the brief:
no gaps against competitors except ones that are technically infeasible right now.

## Who we compete with on Google Play

| App | Price | Engine | Systems | Notes |
|---|---|---|---|---|
| **MD.emu** (Robert Broglia) | $4.99 | own (Genesis Plus / Gens / PicoDrive / Mednafen parts) | Genesis, Sega CD, Master System / Mark III | The paid benchmark: ~134K installs, 4.2★ / 3.7K ratings. |
| **RetroArch** | free | Genesis Plus GX / PicoDrive cores | everything | Powerful but complex; recurring "crackling audio / bad video" threads. |
| **Lemuroid** | free | Genesis Plus GX | many systems incl. Sega CD, SMS, GG | Clean UI, auto-save/resume, cloud save sync, no ads. |
| **ClassicBoy** | free / $5.99 | libretro | many | All-in-one. |
| **MasterEmu** | free / $2.99 | own | SMS, Game Gear, Genesis | |
| **Sega Forever** (official, per game) | free + ads | official emulation | single games | Notorious for input lag, frame drops, audio glitches, ads, Comix Zone without 6-button pad. |
| Ad-funded "Genesis Emulator"/"Retro Games 90s" clones | free + ads / subscriptions | usually Genesis Plus GX | Genesis | Reviews dominated by forced ads and paywalls. |

## What reviewers complain about (and what Mega Den does)

| Complaint (source: review summaries) | Mega Den |
|---|---|
| Ads that freeze or crash the app; forced subscriptions (clones, Sega Forever) | No ads, no account, no internet permission; one-time Pro or paid edition. |
| Input lag, choppy frame rate, audio out of sync (Sega Forever) | Audio-driven pacing locked to the console's real rate (59.94 / 50 Hz), Oboe low-latency output, host-resampled 48 kHz; fast-forward mutes cleanly. |
| Crackling audio (RetroArch threads) | Pacing falls back to a timer if the audio device stalls; Bluetooth-headphones buffer mode; resampler runs off the real-time thread. |
| Mistouches in beat-'em-ups; "the button layout can be an issue" (Lemuroid) | Real Genesis layout (A B C rising row), overlap zones for B+C rolls without A+C accidents, drag-to-reposition, size, opacity, haptics, diagonal assist. |
| "Played Comix Zone without the 6-button pad" (Sega Forever) | 6-button touch layout with X Y Z + Mode, auto-picked from the cartridge header, per-game override. |
| Lost saves after updates / crashes (roundups, AD Boy reviews) | .srm written atomically within ~5 s of an in-game save; auto-save slot on background; rewind/state loads can't overwrite a newer battery save. |
| Crash or freeze when switching apps (AD Boy, SuperMDS) | Emulation thread pauses on background, GL surface re-uploads the last frame, audio stream reopens on device changes (inherited from 16-Bit Den). |
| ROMs on SD card not recognised, black screens (MD.emu) | Android folder picker (SAF) works for SD cards and USB drives; clear per-file errors; .smd/.md interleaved and byte-swapped dumps converted automatically. |
| Hard setup (MD.emu, RetroArch) | Welcome cards, one folder pick, everything else has sensible defaults. |

## Feature matrix

✅ = has it, ⚠️ = partial, ❌ = missing. "Mega Den" column = this build.

| Feature | MD.emu | Lemuroid | RetroArch | **Mega Den** |
|---|---|---|---|---|
| No ads / no tracking | ✅ | ✅ | ✅ | ✅ |
| Genesis / Mega Drive | ✅ | ✅ | ✅ | ✅ |
| 6-button pad | ✅ | ✅ | ✅ | ✅ (auto per game) |
| 3-button pad option for picky games | ⚠️ | ⚠️ | ✅ | ✅ |
| Team Player / EA 4 Way Play multitap | ✅ | ❌ | ✅ | ✅ (up to 4 players) |
| Region override (USA/EU/JP, 50/60 Hz) | ✅ | ⚠️ | ✅ | ✅ |
| Super Street Fighter II (bank-switching mapper) | ✅ | ✅ | ✅ | ✅ |
| .zip / .7z | ✅ | ✅ (zip) | ✅ | ✅ |
| .rar | ✅ | ❌ | ❌ | ❌ (license, D9) |
| .smd / interleaved dumps | ✅ | ✅ | ✅ | ✅ |
| Save states + thumbnails | ✅ (10 slots) | ✅ | ✅ | ✅ (unlimited, thumbnails) |
| Auto-save / resume | ✅ | ✅ | ✅ | ✅ |
| Rewind | ❌ | ❌ | ✅ | ✅ (~10 s, save-safe) |
| Fast-forward | ✅ | ✅ | ✅ | ✅ (2×/4×, hold or toggle) |
| Cheats: Game Genie + PAR | ✅ (.pat) | ✅ | ✅ | ✅ (+ .pat and .cht import) |
| ROM patches (IPS/BPS/UPS) for hacks & translations | ❌ | ❌ | ✅ | ✅ |
| CRT / LCD / sharp shaders | ⚠️ | ✅ | ✅ | ✅ (4 presets) |
| Aspect: 4:3, square pixels, stretch, integer scale | ✅ | ⚠️ | ✅ | ✅ |
| Widescreen hack | ❌ | ❌ | ⚠️ (GPGX no) | ✅ (experimental) |
| Hide blank left column | ⚠️ | ❌ | ✅ | ✅ |
| Touch layout editor (drag, size, opacity) | ✅ | ✅ (size/pos) | ✅ | ✅ (per orientation, per game) |
| Controller remapping, hotkeys | ✅ | ✅ | ✅ | ✅ |
| Local multiplayer with several pads | ✅ | ✅ | ✅ | ✅ |
| Save sync between devices | ❌ | ✅ (Google Drive) | ⚠️ | ✅ (any synced folder, no internet permission) |
| .srm export / import / backup | ⚠️ | ❌ | ⚠️ | ✅ |
| Android TV / controller-only library | ⚠️ | ✅ | ✅ | ✅ (controller navigation) |
| Tilt to D-pad | ❌ | ✅ | ❌ | ❌ (next) |
| Sega CD / Mega CD | ✅ (beta, BIOS needed) | ✅ (BIOS needed) | ✅ (BIOS needed) | ✅ **no BIOS needed** (core's open boot ROM); .cue+.bin / .iso / .chd, discs linked not copied — needs device testing (D10) |
| Master System / Game Gear | ✅ | ✅ | ✅ | ❌ not in the core (infeasible without a second core) |
| SVP (Virtua Racing) | ✅ | ✅ | ✅ | ❌ not in the core |
| 32X | ❌ | ❌ | ✅ (PicoDrive) | ❌ not in the core |
| Light guns (Menacer / Justifier) | ✅ | ❌ | ✅ | ❌ not in the core |
| EEPROM battery saves (NBA Jam, Wonder Boy MW...) | ✅ | ✅ | ✅ | ⚠️ states only (core lacks EEPROM) — flagged in the library |

## Gap verdict
* **Closed tonight:** everything a Genesis player touches daily — pads (3/6), multitap, region,
  saves, states, rewind, FF, cheats (+file import), patches, shaders, layouts, controllers, sync.
* **Also closed:** Mega CD, without a BIOS (better than every competitor), pending real-disc testing.
* **Feasible next (app work):** tilt input; frontend run-ahead; optional "use my own BIOS" for
  the rare CD game the open boot ROM can't start.
* **Infeasible with the chosen core (needs ares MD core or similar, see DECISIONS D2):** Master
  System / Game Gear, SVP, 32X, light guns, EEPROM saves. None of the competitors that do these
  can be sold commercially with their engine except MD.emu, whose engine is its own.
