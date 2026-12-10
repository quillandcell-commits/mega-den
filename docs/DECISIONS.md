# Mega Den — engineering decisions

Made overnight on Dec 9-10, 2026 without the owner available. Each entry says what was decided,
why, and how to undo it.

## D1. Name and package: **Mega Den**, `com.quillandcell.megaden`
* Fits the family (16-Bit Den, Disc Den, Den64, DS Den, Cartridge Den) and says "the big 16-bit
  Sega console" without using a Sega trademark ("Mega Drive", "Genesis", "Sega" are trademarks;
  "Mega" alone is an ordinary English word). Alternative considered: *Blast Den* (from "blast
  processing", a Sega marketing phrase — riskier and less obvious).
* The name lives in two places only: `app/src/main/res/values/strings.xml` (`app_name`) and
  `app/src/main/java/com/quillandcell/megaden/Brand.kt`. The applicationId is permanent once
  published, so rename the *name* freely but keep the package.
* Icon: original artwork — the Den house in console black with a red roof, speed stripes and a
  curvy three-button pad in the window. No Sega logos or trade dress.

## D2. Emulator core: **ClownMDEmu** (libretro port), AGPLv3+
Every candidate's LICENSE was read before anything was vendored:

| Core | License | Verdict |
|---|---|---|
| Genesis Plus GX | custom, **non-commercial** clause | ❌ can't be sold on Google Play |
| PicoDrive | MAME-derived parts, **non-commercial** | ❌ |
| BlastEm | GPLv3 | ❌ for now: its 68000 core is an x86/x86-64 JIT; no maintained ARM path |
| ares (MD core) | ISC | ⚠️ license ideal, but the core is tied to ares' large nall/C++ framework; weeks to extract and keep updated |
| jgenesis | MIT | ⚠️ excellent accuracy, but Rust: needs a Rust + NDK toolchain we don't have locally |
| **ClownMDEmu** | **AGPLv3+** (helper libs 0BSD/BSD/public domain) | ✅ portable C89, builds for arm64/armv7/x86_64 as one unity file, save states, cheats, 3/6-button pads, Team Player + EA 4 Way Play, SSF2 mapper, Mega CD, active upstream (commit a4e557c, Dec 5 2026) |

* **AGPL + commercial sale:** allowed. Like 16-Bit Den (GPLv3) and Disc Den (GPLv2), the whole app
  becomes a combined work under the core's license (AGPLv3 here: GPLv3 §13 lets our own GPLv3-style
  code combine with it). Duties: publish the complete source (repo link in the app's Licenses screen
  and store listing) and keep the license texts in the app. The AGPL's network clause only matters
  for software used over a network; Mega Den has no network code at all.
* Upstream gaps (documented, see COMPETITORS.md): no Master System / Game Gear, no SVP (Virtua
  Racing), no 32X, no serial EEPROM saves (≈20 sports games keep progress in save states only),
  no light guns / mouse. If one of these becomes important, ares' core (ISC) is the upgrade path.
* Patches (in `third_party/patches`, already applied): **0001** a `clownmdemu_controller_type`
  option to plug in a 3-button pad (upstream always emulates a 6-button pad, which a few old games
  misread); **0002** re-sends the palette when the pixel format is chosen and after loading a
  state (found by our own test ROM: colours written before the first scanline came out wrong).

## D3. Architecture: fork of 16-Bit Den, not a rewrite
16-Bit Den is the family's most complete libretro frontend (rewind with save guard, thumbnailed
states, save sync, patches, cheats import, layouts, controller mapping, billing flavors, Den
family cross-links). Mega Den starts from its tree, swaps `:core-bsnes` for `:core-clownmdemu`,
and replaces every SNES-specific piece (header, formats, pad, cheats, ports, texts, theme).
Shared code stays recognisably the same so fixes can move between the apps.

## D4. Audio: resample 223.7 kHz → 48 kHz in the frontend
ClownMDEmu outputs at the PSG clock (~223.7 kHz NTSC). Feeding that to Oboe would make the
ring buffer hold only ~70 ms and cost resampling in the real-time callback. The host now runs
clownresampler (0BSD, Lanczos windowed-sinc, already part of the core's sources) on the
emulation thread and hands 48 kHz to the ring; pacing and Bluetooth mode work unchanged.
Host test: a 440 Hz sine keeps its pitch (±1 %) and level through the resampler in uneven chunks.

## D5. Battery saves are written by the host
bsnes writes its own .srm (with a patch); ClownMDEmu exposes battery RAM as
`RETRO_MEMORY_SAVE_RAM`. The host loads `<save name>.srm` after `retro_load_game`, writes it
atomically (.tmp + rename) on pause / background / exit and within ~5 s of the game changing it,
and never creates a .srm for a game that didn't save. The rewind / save-state "save guard" works
the same as in 16-Bit Den. Files are the raw 64 KB buffer RetroArch's ClownMDEmu core uses.

## D6. Rewind: kept, benchmarked first
State size 1.13 MB. Host benchmark (x86-64): serialize + XOR + LZ4 ≈ 0.38 ms per snapshot;
the existing 32 MB budget, one snapshot every 2nd frame, gives ~10 s of history. The on-device
instrumented test keeps the old < 4 ms per-snapshot limit.

## D7. Pad type and region are per-game "console setup", not database columns
Stored next to 16-Bit Den's per-game "ports" (SharedPreferences, keyed by save name): pad
Auto/3/6, multitap Off/Team Player/EA 4 Way Play, region Auto/USA/Europe/Japan. No Room schema
change, so the family's schema and migration tests stay identical.
* **Auto pad:** 6-button when the header's I/O field lists '6', else 3-button. This avoids the
  known 6-button incompatibilities in older games and keeps the touch pad uncluttered.
* **Auto region:** 60 Hz whenever the cartridge allows it (USA, then Japan); Europe (50 Hz)
  only for Europe-only games. Changing the region resets the game (games read it at power-on).

## D8. Touch controls
A B C in a row rising to the right (like the real pad), X Y Z above it on the 6-button layout
(smaller, as on the real pad), Mode only on the 6-button layout, Start. Neighbouring buttons
overlap so a thumb rolls A→A+B→B→B+C; A and C can never be pressed by one thumb. Physical
controller default: A/B/C on left/bottom/right face buttons, Y top, X/Z on the shoulders (the
common Genesis-on-modern-pad layout), Select = Mode; L2/R2 rewind/fast-forward as in the family.

## D9. Archives: .zip and .7z yes, **.rar no**
Every Java RAR reader (junrar) is derived from unRAR, whose license forbids using it to build
RAR-compatible software and is widely considered incompatible with the GPL family. Mega Den is an
AGPL combined work, so .rar is not opened; instead the library explains "RAR archives can't be
opened: extract the game or re-pack it as .zip or .7z". Cartridge Den (not GPL) can keep junrar.

## D10. Mega CD: added, with no BIOS needed
* ClownMDEmu ships Clownacy's own open-source Mega CD boot ROM (clownmdemu-mcd-boot) inside
  the core, so CD games boot **without a Sega BIOS** (MD.emu, RetroArch and Lemuroid all require
  the player to find one).
* Discs are never copied: `RomImporter.prepareDisc` opens each file through the SAF grant and
  links it into `cache/run/disc/` as a symlink to `/proc/self/fd/N` (the fds stay open while the
  game runs). A .cue is copied (tiny) with its FILE lines flattened to plain names; its tracks are
  found next to it in the library folder (`LibraryRepository.discTracks`).
* Scanner: .iso and .cue+.bin are recognised by "SEGADISCSYSTEM" in the first sector, and read
  the disc's Mega Drive-style header (title, region). .chd is compressed, so in a folder scan it
  counts as a CD game only when its folder path says so ("Sega CD", "Mega CD", "SCD", "MCD"...);
  other discs are counted for Disc Den ("Found N games for ..."). A .chd/.iso opened on its own
  is always accepted; a lone .cue asks for its folder. CD in-game saves (backup RAM) are written
  by the core itself into the saves folder.
* Not yet verified on a device with real discs (no commercial discs here); JVM tests cover
  detection, cue parsing and the scanner. Symlinks to /proc/self/fd work for local storage and
  SD cards; cloud-only providers that give pipe fds won't work (clear error message).

## D11. Things deliberately not done tonight
* **Run-ahead**: bsnes did it as a core option; ClownMDEmu has none. A frontend run-ahead
  (serialize / run / restore each frame) is feasible with the 0.4 ms state cost; switch hidden.
* **Real-device testing**: everything is verified with host tests, JVM tests and Gradle builds;
  the instrumented tests are compiled but need a phone or emulator to run.
