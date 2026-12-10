# Mega Den — overnight build report (Dec 9 → 10, 2026)

## Summary
| | |
|---|---|
| App name | **Mega Den** (rename: `res/values/strings.xml` + `Brand.kt`) |
| Package | `com.quillandcell.megaden` |
| Native core | **ClownMDEmu** libretro port, upstream commit `a4e557c` (Dec 5 2026) + 2 small patches, in `:core-clownmdemu` |
| License | Whole app **AGPLv3+** (combined work with the core; commercial sale allowed, source must be public). Genesis Plus GX and PicoDrive rejected (non-commercial clauses). Audit: `docs/DECISIONS.md` D2, `third_party/README.txt`. |
| Base | Forked from 16-Bit Den (same frontend, library, saves, rewind, billing flavors, Den family) |
| Icon | Original adaptive vector: Den house in console black, red roof + speed stripes, 3-button pad in the window |

## Milestones
- [x] **Phase 1 – Study the Den suite.** 16-Bit Den chosen as the base (most complete libretro frontend); Disc Den / Den64 / Cartridge Den / DS Den conventions checked (SDK 26/36/36, AGP 9.0.1, Gradle 9.1, Kotlin 2.2.21, Compose BOM 2026.04.01, Room 2.8.5, Oboe from source, NDK CMake 3.22.1, Den family files).
- [x] **Phase 2 – License-audited core & bridge.** Core isolated in `:core-clownmdemu`; app `dlopen`s it. Upstream URL, commits (incl. submodules), patches and licenses documented; Licenses screen shows AGPLv3/GPLv3/Apache + NOTICES + both source links.
- [x] **Phase 3 – Video, audio, runtime.** H32/H40, 224/240, interlace, widescreen widths; 4:3 / square pixels / stretch + integer scaling; Crisp, Sharp bilinear, CRT scanlines, LCD grid; hide-left-border crop. Audio: core's 223.7 kHz → 48 kHz windowed-sinc resampler on the emulation thread, Oboe low latency, audio-driven pacing at 59.94/50 Hz. NTSC/PAL + region from the header with Auto/USA/Europe/Japan override. Frontend **run-ahead** (1 frame).
- [x] **Phase 4 – 3-button & 6-button controls.** Touch A B C (+ X Y Z + Mode), roll zones, layout editor, opacity/size, haptics, diagonal assist, turbo, **tilt to steer**; controller defaults for Xbox/PlayStation/8BitDo, remapping, hotkeys, auto-hide touch with a pad, Team Player / EA 4 Way Play (4 players).
- [x] **Phase 5 – Library & formats.** .md .gen .bin .smd (.smd/MGD/byte-swapped/copier dumps converted) in .zip/.7z; RAR refused with an explanation (license, D9). Header parser ($100-$1FF incl. 6-button flag, SRAM, regions, SSF2/SVP/32X/EEPROM). SAF folders, Room library, search/favorites/recent.
- [x] **Mega CD (bonus)** — .cue+.bin / .iso / .chd boot with the core's own open-source boot ROM: **no BIOS needed**. Discs linked via /proc/self/fd symlinks, never copied.
- [x] **Phase 6 – Saves, states, cheats.** Host-written atomic .srm (load on start, flush on pause/background/exit + within ~5 s), save guard, unlimited thumbnail states + auto-save slot (atomic), 2×/4× FF, rewind (benchmarked: 1.13 MB state, ~0.4 ms capture), Game Genie + PAR decoder matching the core, .cht/.pat import, IPS/BPS/UPS patches.
- [x] **Phase 7 – Play polish & compliance.** Adaptive icon, splash/window colour, edge-to-edge (inherited), no ads/analytics/permissions, ProGuard/R8 rules (JNI kept), `docs/STORE_LISTING.md`, `docs/privacy-mega-den.html`.
- [x] **Phase 8 – Tests & verification.** See below.
- [x] Competitor research and gap analysis: `docs/COMPETITORS.md`.

## Verification (all run tonight)
Builds run on your PC through `run.bat` → `tools/job.bat` (Android Studio's JBR 25, Gradle 9.1);
native tests built with CMake/Clang on Linux.

| Command | Result |
|---|---|
| `cmake -S native-tests -B build/nt && cmake --build build/nt && ctest --test-dir build/nt` | **211 checks, 0 failures** (boot 320x224, PSG tone at 48 kHz, input, SRAM→.srm→reload, no-clutter, states, rewind, save guard, 3-button/multitap, NTSC↔PAL, crop, run-ahead, cheats) |
| `gradlew :app:testFreemiumDebugUnitTest :app:testPaidDebugUnitTest` | **95 tests × 2 flavors, 0 failures** |
| `gradlew :app:assembleFreemiumDebug :app:assemblePaidDebug` | **BUILD SUCCESSFUL** (APKs for arm64-v8a, armeabi-v7a, x86_64) |
| `gradlew :app:assembleFreemiumDebugAndroidTest` (instrumented tests compile) | **BUILD SUCCESSFUL** |
| `gradlew :app:lintFreemiumDebug :app:lintPaidDebug` | **0 errors**, 21 warnings each (inherited, none serious — see TODO 5) |
| `gradlew :app:assembleFreemiumRelease :app:assemblePaidRelease :app:bundlePaidRelease` (R8 + NDK release, unsigned) | **BUILD SUCCESSFUL** — `app-paid-release.aab` 9.9 MB, release APKs 8.7 / 9.0 MB |

Release APK contents checked: `libclownmdemu_libretro.so` + `libdenfrontend.so` for arm64-v8a,
armeabi-v7a and x86_64; the CC0 test ROM; no INTERNET permission.

## Git log
* `fea8aad` 21:03 — Run-ahead, tilt to steer, crop test; lint cleanup; PROGRESS report
* `fadd85d` 20:10 — Mega CD support (no BIOS needed), docs, lint fix, Mega Den theme
* `f377423` 19:47 — Port the app to the Mega Drive: header parser, ROM formats, controls, cheats, console setup
* (this report's final commit follows)

The scaffold milestone (core module + native tests, 202 checks at the time) went into the first commit together with the Kotlin port.

## Edge cases, TODOs and next steps
1. **Test on a real phone** (nothing could run on a device overnight): `gradlew :app:connectedPaidDebugAndroidTest`,
   then play: Sonic 1/2/3, Streets of Rage 2, Gunstar Heroes, Comix Zone / SF2 Special Champion (6-button),
   Phantasy Star IV / Shining Force (battery saves), Super Street Fighter II (5 MB mapper), a European game (50 Hz),
   Gauntlet IV / an EA sports game (multitap), Sonic CD / Lunar (CD, .cue+.bin and .chd).
2. Check the **tilt** directions feel right in portrait and landscape (sign conventions reasoned, not device-tested).
3. **Den family:** Mega Den was added to both shared family files (`den/DenFamily.kt`, `family/DenFamily.kt`)
   with `listed = false`, plus `den_icon_megaden_bg/fg.xml`. Copy those two files + the two icon drawables to the
   sister apps (and add `com.quillandcell.megaden` to their `<queries>`) in their next update. I did not touch the
   other projects. Note the second file also fixes 16-Bit Den's own package entry in the family list.
4. **Known core gaps** (no fix without a second core, see COMPETITORS.md): Master System / Game Gear, SVP
   (Virtua Racing), 32X, light guns, EEPROM battery saves (≈20 sports games keep progress in save states only;
   the library badge says so).
5. Lint warnings left (none serious): dependency-update notices (Compose BOM pinned for compileSdk 36, same as
   the family), `UseKtx` and resource reflection inside the two **shared** Den family files (must stay identical
   across apps), `mipmap-anydpi-v26` folder name, target-SDK notice — all inherited from 16-Bit Den.
6. Before release: create `D:\Keys\megaden.jks` + `keystore.properties`, push the repo public
   (`github.com/quillandcell-commits/mega-den`, AGPL), host the privacy page at quillandcell.com/privacy/mega-den/.
7. Ideas after v1.0: optional user BIOS for the rare CD game the open boot ROM can't start; per-game core
   accuracy toggles; achievements (the core exposes memory maps).

## For Antigravity (coach / tester / critic)
Where to look first, and what would most likely be wrong:
* `rom/MdHeader.kt`, `rom/RomNormalizer.kt`, `rom/MegaCd.kt` — parsing rules vs. real dumps (region edge cases,
  odd SRAM types, unusual cue sheets).
* `input/TouchResolver.kt` (`PadMath.face`), `ui/emulator/TouchOverlay.kt` — 3/6-button geometry and roll zones on
  small phones and tablets; `input/ControllerMapping.kt` defaults on an 8BitDo M30 (Genesis-style pad).
* `emu/EmulatorSession.kt` (`applyPorts`, `setPortDevices`) — region / pad-type changes mid-game.
* `rom/RomImporter.prepareDisc` + `data/library/LibraryRepository.discTracks` — the /proc/self/fd symlink trick
  on different storage providers (internal, SD card, USB OTG, cloud).
* `app/src/main/cpp/frontend/libretro_host.cpp` — run-ahead, crop, host-written .srm, resampler.
* Run `native-tests` (Linux/macOS/WSL) and both flavors' unit tests after any change; the overnight runner was
  `run.bat` → `tools/job.bat` (delete both whenever you like; they are not part of the app).

## Device testing (Dec 10, 2026)
Full report: `docs/DEVICE_TEST_REPORT.md`.
- **CPH2749 (Android 17, ARM64):** All 11 instrumented tests (`connectedPaidDebugAndroidTest`) passed natively (**345 µs** rewind capture, 4/4 GLES3 shaders, 48 kHz Oboe). Follow-up live pass on unlocked OnePlus 15 verified dark-mode status bar, untruncated tiles, `16-Bit Den → Open` badge, SAF scan (7 ROMs), touch B/A + 64 KB `.srm`, landscape camera cutout, **AAudio 48 kHz / 192-frame low-latency burst (0 underruns)**, R8 `paidRelease` (**157 ms** cold start, **54.1 MB PSS**), and 20× rotation + 20× bg/fg stress (0 crashes).
- **Bugs found & fixed (6 commits):** missing `com.quillandcell.bitden` in `<queries>` (`dc5d6c4`), dark status bar icons in dark mode (`843d7d5`), leftover SNES cheat examples in `CheatsSheet.kt` (`f53ab18`), Home screen tile truncation at 1.0×/1.3×/2.0× font scales (`fb61ebe`), leftover `16BitDen` native logcat tag (`48189aa`), and Pro rewind duration copy (`2464d04`).
- **Release build (R8/ProGuard):** `paidRelease` (locally debug-signed for test) booted, auto-resumed, saved/loaded states, and survived 20× rotations + 20× bg/fg cycles (52.3 MB PSS) with zero crashes.
- **Verdict:** **Conditional GO** (pending Craig's short manual checklist on unlocked CPH2749 + release keystore + public AGPL repo/privacy URL).
