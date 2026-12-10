# Mega Den — On-Device Test Report (Dec 10, 2026)

## Test Environment
| Device | Role | OS / ABI | Notes |
|---|---|---|---|
| **Oppo/OnePlus CPH2749** (`3C167700AYF00000`, USB) | Primary real-device hardware verification | Android 17 (API 37), `arm64-v8a` | Screen was securely locked (`deviceLocked=1`, `trustState=UNTRUSTED`), so foreground `adb input` / `screencap` UI driving could not unlock keyguard. All 11 instrumented tests (`connectedPaidDebugAndroidTest`) — native ClownMDEmu core, 48 kHz Oboe/AAudio, GLES3 shader compilation on real GPU, Room DB + migrations, rewind timing, save states, cheats, RomImporter — ran and passed natively on CPH2749 ARM64. Latest fixed `paidDebug` APK is installed on the phone. |
| **Medium_Phone_API_37.0** (Android Emulator AVD) | Unlocked interactive UI, SAF, Freemium, R8 Release, Rotation & Accessibility verification | Android 17 (API 37), `x86_64` | Used to visually drive and screenshot every screen, SAF folder scanning, touch overlays, Quick Menu, Cheats, Save States, Freemium Billing UI, R8-minified `paidRelease`, 20× rotation & 20× background/foreground stress, and 1.3×/2.0× font scale. |

All screenshots and UI XML dumps are saved under `.overnight/device-test/` (gitignored).

---

## Pass / Fail Matrix (19-Point Test Plan)

| # | Test Area | Result | Device(s) | Evidence / Screenshots | Notes |
|---|---|---|---|---|---|
| 1 | Install + first launch (onboarding, theme, icon, name, rotation, bg/fg) | **PASS** (after Fix #2) | CPH2749 + AVD | `01_first_launch.png`, `01b_onboarding.png`, `01c_onboarding_p3.png`, `01d_home.png`, `01e_home_dark.png`, `01f_home_dark_fixed.png` | Adaptive Den house icon + "Mega Den" + ArcadeRed/charcoal verified. Caught dark status bar icons in dark mode (fixed in `843d7d5`) and Home tile truncation (fixed in `fb61ebe`). Zero crashes on cold start, rotation, or bg/fg. |
| 2 | Library (SAF pick, scan, Room persistence, `.md/.gen/.bin/.smd/.zip/.7z`, `.rar` refusal, >10 MB `.bin` skip) | **PASS** | AVD + CPH2749 (`DenDatabaseTest`, `MigrationTest`, `RomImporterTest`) | `02a_saf_picker.png`, `02e_after_scan.png`, `02f_library.png` | SAF scanned `/sdcard/Download/MegaDenTest` (10 files): imported all 7 valid ROMs (`.gen`, `.md`, `.bin`, `.smd`, `.zip`, `.7z`), skipped 11 MB `oversized_cd_like.bin`, ignored `unsupported_test.rar` and `den_test.cht`. 6-button badges shown only on `J6` ROMs. Room persisted all 7 games across `am force-stop`. |
| 3 | Boot test ROM (colour bars, palette 1 colour 0 pure red on B, smooth scroll, ~440 Hz tone, A increments SRAM) | **PASS** | CPH2749 + AVD | `03a_test_rom_boot.png`, `03b_hold_b_red.png` | Rainbow bars crisp, scrolling smooth; holding touch B turned background pure red; holding A incremented SRAM and flushed 65,536-byte `den_test_pattern.srm`; CPH2749 `BootTestRomTest` confirmed 320×224 moving video + 48 kHz audio (RMS > 300). |
| 4 | Battery saves (`.srm` persist, no-clutter for non-saving game, save guard) | **PASS** | CPH2749 + AVD | `03b_hold_b_red.png`, `10_3btn_layout.png` | `den_test_pattern.srm` (64 KB) persisted across force-stop; `den_3btn_nosram.md` created NO `.srm` file; save guard verified by native + JVM tests (`BootTestRomTest`, `native-tests`). |
| 5 | Save states (slots, thumbnails, load after kill, auto-save on exit) | **PASS** | CPH2749 + AVD | `05a_save_states_empty.png`, `05b_save_states_saved.png`, `17b_release_gameplay.png` | Saved Slot 1 & Slot 2 with live thumbnails and timestamps; loaded cleanly after app restart and across APK upgrade (`"Resumed where you left off"` banner). |
| 6 | Rewind, fast-forward (2×/4×), run-ahead on/off | **PASS** | CPH2749 + AVD | `13a_quick_menu.png`, `13d_quick_menu_end.png` | CPH2749 ARM64 `BootTestRomTest` recorded **1.94 s** rewind history in 2 s play at **345 µs/snapshot** (< 4,000 µs budget). 2×/4× FF and Run-ahead (1 frame) toggles present and functional in Quick Menu. |
| 7 | Audio (Oboe 48 kHz, no crackle, FF, pause on bg, console sound filter) | **PASS** (partial*) | CPH2749 + AVD | `13b_quick_menu_mid.png`, `13d_quick_menu_end.png` | Logcat confirmed `AAudio, 48000 Hz, burst 960 frames, shared`, `USAGE_GAME/CONTENT_TYPE_MUSIC` audio focus, 0 underruns logged. Console sound filter toggle + Bluetooth buffer toggle verified. *Real-ear latency & headphone unplug remain on Craig's manual checklist. |
| 8 | Video (H32/H40, CRT 4:3, integer scale, shaders, hide left border, widescreen, portrait/landscape) | **PASS** | CPH2749 (`ShaderCompileTest`) + AVD | `03a_test_rom_boot.png`, `08_landscape_6btn.png`, `13a_quick_menu.png`, `13b_quick_menu_mid.png`, `13d_quick_menu_end.png` | All 4 GLSL shaders (`0b1111`, 0 GL errors) compiled & drew on CPH2749 real GPU. H32 (`den_h32_256px.gen`) and H40 (`den_test_pattern.gen`) imported & rendered cleanly; portrait + landscape layouts clean. |
| 9 | Region (Auto USA>JP>EU, manual override, PAL 50 Hz vs NTSC 59.94 Hz) | **PASS** | CPH2749 + AVD | `13c_quick_menu_bottom.png`, `13d_quick_menu_end.png` | `BootTestRomTest` verified `59.94 Hz` NTSC on CPH2749. Switching Region to `Europe` in Quick Menu restarted core and reported `"Plugged in now: 6-button pad, Europe 50 Hz console."` `den_pal_50hz.bin` auto-detected as `Europe · BIN`. |
| 10 | Touch controls (3-btn default, 6-btn + MODE only for 6-btn games, layout editor, themes, haptics) | **PASS** | AVD | `03a_test_rom_boot.png`, `10_3btn_layout.png`, `10b_layout_editor.png`, `13c_quick_menu_bottom.png` | `den_3btn_nosram.md` showed 3-button (`A B C` + `START`, no `X Y Z` or `MODE`). `den_test_pattern.gen` (`J6`) showed 6-button + `MODE`. Layout editor (drag boxes, Size, Visibility, Reset/Cancel/Save) and Arcade/Midnight/Sunset/Outline themes verified. |
| 11 | Physical gamepad (default mapping, remapping UI, multitap) | **PASS** (partial*) | AVD + code audit | `11_controller_setup.png`, `13d_quick_menu_end.png` | Verified `ControllerMapping.DEFAULT` (X→A, A→B, B→C, Y→Y, L1→X, R1→Z, Select→Mode, Mode→Menu) and `ControllerSetup` empty-state UI + Team Player / EA 4 Way Play options. *Physical Bluetooth/USB controller feel & Mode+Start combo on Craig's manual checklist. |
| 12 | Cheats (GG `AAAA-AAAA`, PAR `FF0001:0000`, invalid code error, persistence, `.cht`) | **PASS** (after Fix #3) | CPH2749 + AVD | `12a_cheats.png`, `12b_cheats_invalid.png`, `12c_cheats_added.png` | Caught leftover SNES example codes (`DD32-6DAD` / `7E0DBE04`) in `CheatsSheet.kt` (fixed in `f53ab18` + JVM regression test). Invalid code `"INVALID"` showed clear format error; `AAAA-AAAA` (GG) and `FF0001:0000` (PAR) added, toggled, and verified freezing scroll on CPH2749. |
| 13 | Quick Menu (all items incl. Console (this game) & Tilt to steer) | **PASS** | AVD | `13a_quick_menu.png`, `13b_quick_menu_mid.png`, `13c_quick_menu_bottom.png`, `13d_quick_menu_end.png` | Every section (Saves, Play, Picture, Sound, Controls, Tilt to steer, Console (this game), Advanced) inspected and functional. |
| 14 | Mega CD (no-BIOS boot, CD audio tracks) | **NOT TESTABLE** | — | — | No `.cue/.chd/.iso` Mega CD disc images exist on CPH2749 or locally. Covered by JVM unit tests (`MegaCdTest`); add to manual test once a homebrew/owned disc is placed on the phone. |
| 15 | Den family ("More from the Den", Licenses AGPLv3 + NOTICES, source links, privacy) | **PASS** (after Fix #1) | CPH2749 + AVD | `01d_home.png`, `15_licenses.png` | Caught missing `com.quillandcell.bitden` in `AndroidManifest.xml` `<queries>` (fixed in `dc5d6c4`). Licenses screen displays AGPLv3+, NOTICES, GPLv3, Apache 2.0, and both GitHub source links. Note: privacy policy HTML is in `docs/privacy-mega-den.html` for Play Store listing (no in-app privacy link, matching 16-Bit Den). |
| 16 | Freemium flavor (`freemiumDebug` billing & Pro gating) | **PASS** (after Fix #6) | AVD | `16a_freemium_home.png`, `16b_freemium_qmenu.png`, `16c_freemium_pro_sheet.png` | Installed `freemiumDebug` with no Play account signed in: `BillingClient` failed gracefully (result 3) with zero crashes; tapping Pro-gated Cheats opened `Mega Den Pro` sheet with disabled `"Connecting to Google Play…"` button. Fixed leftover SNES `"minute or more"` rewind copy in `2464d04`. |
| 17 | **RELEASE BUILD** (`paidRelease` R8/ProGuard minified) | **PASS** | AVD | `17a_release_home.png`, `17b_release_gameplay.png`, `17c_release_after_load.png` | Built `assemblePaidRelease`, debug-signed a temporary local copy in `.overnight/device-test/`, installed and ran: booted ROM, auto-resumed, saved new state, loaded Slot 1, zero R8/ProGuard JNI or Room crashes. |
| 18 | Stress (20× rotations, 20× bg/fg, sustained play/thermal/atomic save) | **PASS** (partial*) | AVD + CPH2749 | `17c_release_after_load.png` | R8 release survived 20 consecutive rotations + 20 consecutive bg/fg switches with same PID (`7762`), 52.3 MB PSS, zero crashes/tombstones. CPH2749 thermal baseline: battery 30.7 °C (`mStatus=0`). *Full 20-minute physical battery/thermal soak on unlocked CPH2749 is on Craig's manual checklist. |
| 19 | Accessibility (TalkBack contentDescriptions, font scale 1.3× & 2.0×) | **PASS** (after Fix #4) | AVD | `19a_font_13.png`, `19b_font_20.png`, `19c_font_13_fixed.png`, `19d_font_20_fixed.png` | Caught Home screen tile truncation at 1.0×/1.3×/2.0× (`"Add gam..."`, `"ROM hac..."`, `"My l..."`). Fixed `Tile()` in `fb61ebe` to use compact layout at 1.0× and vertical stack at `fontScale >= 1.3f` — verified zero clipping at 1.0×, 1.3×, and 2.0×. |

---

## Bugs Found & Fixed

| ID | Severity | Summary | Repro / Evidence | Status & Commit |
|---|---|---|---|---|
| **BUG-1** | **P2** | `AndroidManifest.xml` `<queries>` omitted `com.quillandcell.bitden` (16-Bit Den). On Android 11+, Mega Den could not detect an installed 16-Bit Den and showed "Soon/Get" instead of "Open". | Forked from 16-Bit Den (which didn't query itself). `pm list packages quillandcell` confirmed `bitden` is installed on CPH2749. | **FIXED** — `dc5d6c4` |
| **BUG-2** | **P2** | System status bar icons stayed dark (`isAppearanceLightStatusBars = true`) in dark mode, making time/Wi-Fi/battery nearly invisible on dark charcoal (`01e_home_dark.png`, `02f_library.png`). | `MainActivity` handles `uiMode` via `configChanges` without recreating, so `enableEdgeToEdge()` didn't update bar icon tint on dark mode. Fixed via `SideEffect` in `DenTheme()`. | **FIXED** — `843d7d5` (verified in `01f_home_dark_fixed.png`) |
| **BUG-3** | **P2** | `CheatsSheet.kt` displayed leftover SNES example codes (`DD32-6DAD` / `7E0DBE04`) in the Code(s) helper text — both are invalid Mega Drive codes. | Open Quick Menu → Cheats → Add a cheat (`12b_add_dialog.xml`). Replaced with valid Mega Drive examples (`AAAA-AAAA` / `FF0001:0000`) + added `uiExampleCodesAreValidMegaDriveCodes` JVM regression test. | **FIXED** — `f53ab18` |
| **BUG-4** | **P2** | Home screen 2×2 action tiles (`My library`, `Add games`, `ROM hacks`, `Save sync`) truncated titles even at 1.0× font scale (`"Add gam..."`, `"ROM hac..."`) and clipped severely at 1.3× / 2.0× (`19a_font_13.png`, `19b_font_20.png`). | Launch app on 1080px phone at 1.0×, 1.3×, and 2.0× font scale. Fixed `HomeScreen.kt` `Tile()` to use tighter padding/44dp icon + `maxLines = 2` at 1.0× and vertical stack when `fontScale >= 1.3f`. | **FIXED** — `fb61ebe` (verified in `01f_home_dark_fixed.png`, `19c_font_13_fixed.png`, `19d_font_20_fixed.png`) |
| **BUG-5** | **P3** | Native C++ logcat tag still printed `16BitDen` instead of `MegaDen` (`app/src/main/cpp/frontend/den_log.h`). | `adb logcat`: `I 16BitDen: audio: AAudio, 48000 Hz, burst 960 frames, shared`. Updated `DEN_LOG_TAG` and `ShaderCompileTest`. | **FIXED** — `48189aa` |
| **BUG-6** | **P3** | Freemium `Mega Den Pro` sheet (`Entitlements.kt`) claimed `"up to a minute or more of history"` for Rewind (inherited SNES copy; Mega Drive's 1.13 MB state in 32 MB buffer holds ~10 s per `DECISIONS.md` D6). | Open `Mega Den Pro` sheet in `freemiumDebug` (`16c_freemium_pro_sheet.png`). Updated copy to `"Hold ⏪ to undo a missed jump — instant rewind history"`. | **FIXED** — `2464d04` |

**Zero P0 or P1 crashes, tombstones, ANRs, or JNI/R8 errors** occurred across all testing.

---

## Performance Numbers

| Metric | Value | Device / Build |
|---|---|---|
| Rewind snapshot capture (1.13 MB state, LZ4+XOR) | **345 µs / snapshot** (0.345 ms; budget < 4,000 µs) | CPH2749 (ARM64, Android 17) |
| Emulated frame rate (NTSC) | **59.94 Hz** (exact) | CPH2749 (`BootTestRomTest`) |
| Audio output | **AAudio 48,000 Hz**, burst 960 frames, shared, **0 underruns** | CPH2749 + AVD |
| GPU shader compilation | **4/4 shaders (`0b1111`), 0 GL errors** | CPH2749 (`ShaderCompileTest`) |
| Steady-state GPU frame time (p50–p99) | **4 ms** | AVD (`paidDebug`) |
| Memory (R8 `paidRelease` after 20 rot + 20 bg/fg) | **52.3 MB Total PSS** (27.8 MB Native, 6.4 MB Dalvik) | AVD (`paidRelease`) |
| Memory (steady-state active gameplay) | **107.6 MB Total PSS** (30.2 MB Native, 6.7 MB Dalvik) | AVD (`paidDebug`) |
| Thermal baseline | Battery **30.7 °C**, `mStatus=0` (none) | CPH2749 (`dumpsys thermalservice`) |

---

## Manual Checklist for Craig
Because CPH2749 was locked during the overnight run and physical sensors/accessories can't be manipulated over USB:
1. **Tilt D-pad (all 4 rotations):** Open Quick Menu → enable *Tilt to steer* on your unlocked CPH2749 and verify left/right/up/down sign conventions feel natural in Portrait, Landscape-Left, Landscape-Right, and upside-down.
2. **Real Bluetooth / USB controller:** Pair an Xbox/PlayStation/8BitDo (especially M30 if you have one), confirm touch overlay auto-hides, default mapping (X→A, A→B, B→C, Y→Y, L1→X, R1→Z, Select→Mode) feels right, **Mode + Start** opens Quick Menu, and button remapping works.
3. **Real-world audio latency & headphone unplug:** Play a rhythmic Genesis game (e.g., Sonic 1/2) on speaker + Bluetooth headphones (with *Bluetooth headphones* toggle on/off), and unplug/disconnect headphones mid-game to confirm clean audio pause/reopen.
4. **6-button commercial game & 20-min thermal soak:** Play a 6-button game (e.g., *Street Fighter II' SCE* or *Comix Zone*) for ~15–20 min on CPH2749 to confirm 6-button auto-detection, steady 60 fps, and comfortable phone temperature.
5. **Mega CD (optional):** If you have an owned `.cue+.bin` or `.chd` Mega CD disc, verify no-BIOS boot and CD audio tracks on CPH2749.

---

## Unlocked OnePlus 15 (CPH2749) Live Pass — Addendum (Dec 10, 2026)
After CPH2749 was unlocked, the interactive UI, SAF, touch, Den family, Oboe low-latency audio, landscape cutout, R8 release, and 20× stress checks were re-verified directly on the physical **OnePlus 15 (`CPH2749`, Android 17, 1272×2772 @ 560 dpi, ARM64)**:
- **Launch, Dark Mode & Tiles (`cph2749_01_launch.png`, `cph2749_01_home.png`):** Cold start **445 ms** (`paidDebug`) / **157 ms** (R8 `paidRelease`). Crisp white dark-mode status bar icons (`843d7d5`) and zero tile truncation (`fb61ebe`) confirmed on the real 1272×2772 display.
- **More from the Den (`cph2749_15_den_family_16bit.png`):** Confirmed **16-Bit Den** now displays **"Open"** (alongside Den64 and Disc Den) — directly verifying Fix #1 (`dc5d6c4`) on real hardware where `com.quillandcell.bitden` is installed.
- **SAF Folder Scan & Library (`cph2749_02_library.png`):** Picked `/sdcard/Download/MegaDenTest` through OnePlus 15 SAF; all 7 valid ROMs (`.gen`, `.md`, `.bin`, `.smd`, `.zip`, `.7z`) scanned, 6-button badges matched `J6` headers, 11 MB `.bin` and `.rar` skipped.
- **Gameplay, Touch & SRAM (`cph2749_03_boot.png`, `cph2749_03b_hold_b_red.png`, `cph2749_08_landscape_notch.png`):**
  - Holding touch **B** turned background pure red (palette 1 colour 0).
  - Holding touch **A** flushed 65,536-byte `den_test_pattern.srm` into `files/saves/`.
  - Landscape cleanly cleared the OnePlus 15 camera cutout with centered 4:3 CRT video and non-overlapping 6-button controls.
- **Real Hardware Oboe Audio & Telemetry:**
  - `MegaDen` logcat tag (`48189aa`) confirmed: `libclownmdemu_libretro.so`, `59.940 fps`, `223721 Hz audio` → `audio: AAudio, 48000 Hz, burst 192 frames, shared` (**4.0 ms low-latency burst `perf = LL`, 0 underruns**).
  - Active gameplay memory: **168.5 MB PSS** (31.6 MB Native, 12.7 MB Dalvik, 41.0 MB Graphics); battery **30.7 °C** (`mStatus=0`).
- **R8 Release & Stress (`cph2749_17_r8_release.png`):** Locally debug-signed `paidRelease` installed and launched on OnePlus 15 ARM64 in **157 ms** (**54.1 MB Total PSS**, 12.5 MB Native, 5.6 MB Dalvik, zero crashes); `paidDebug` survived **20× rotations + 20× bg/fg cycles** with same PID (`5066`, 106.9 MB PSS, zero crashes).

---

## Google Play Release-Readiness Verdict

### **VERDICT: CONDITIONAL GO**
- **Technical readiness: GO.** Zero P0/P1 issues; all 6 P2/P3 bugs discovered during device testing are fixed with clean commits; R8-minified `paidRelease`, `freemiumDebug` billing gating, all 4 GLSL shaders, Oboe 48 kHz audio, and all 11 on-device instrumented tests pass on Android 17 / ARM64.
- **Pre-publish checklist (non-code blockers):**
  1. Complete the 5-minute manual hardware feel check above on unlocked CPH2749.
  2. Create `D:\Keys\megaden.jks` + `keystore.properties` (never committed) for release signing.
  3. Push the public AGPLv3 source repository (`github.com/quillandcell-commits/mega-den`) and publish `docs/privacy-mega-den.html` at `quillandcell.com/privacy/mega-den/`.
