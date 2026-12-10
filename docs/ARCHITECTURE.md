# Mega Den — architecture

Mega Drive / Genesis emulator for Android, part of Quill and Cell's Den family. Application ID
`com.quillandcell.megaden` (no Sega trademark in the name or ID). Forked from 16-Bit Den, so the
two apps share most of their frontend; see `DECISIONS.md` for why and for every judgement call.

## 1. Modules

```
Mega Drive Emulator/
├─ core-clownmdemu/          AGPLv3 emulator core ONLY → libclownmdemu_libretro.so (no app code)
│   └─ src/main/cpp/CMakeLists.txt   unity build of third_party/clownmdemu-libretro (like upstream's Makefile)
├─ third_party/clownmdemu-libretro/  vendored upstream @ a4e557c + patches/0001-0002 (applied)
├─ third_party/clownresampler/       0BSD Lanczos resampler (223.7 kHz → 48 kHz)
├─ third_party/oboe/                 Oboe 1.10.0 (Apache 2.0), built from source
├─ third_party/lz4/                  LZ4 (BSD-2), rewind history
├─ app/                      the app (Kotlin + Compose) and its own native frontend
│   ├─ src/main/cpp/frontend/   portable C++ libretro frontend (host-tested on Linux)
│   ├─ src/main/cpp/android/    Oboe audio, GLES 3 renderer, JNI bridge → libdenfrontend.so
│   └─ src/main/java/...        MVVM: emu/, rom/, input/, cheats/, saves/, data/db/, ui/
├─ native-tests/             desktop CMake project: core + frontend + homebrew ROM (202 checks)
└─ tools/testrom/            generator for "Den Test Pattern", our CC0 Mega Drive test program
```

The app never links against the core. `libdenfrontend.so` `dlopen()`s `libclownmdemu_libretro.so`
and uses only the public libretro API (`frontend/core_api.h`), so the core can be swapped (e.g.
for ares' MD core) without touching app code. Running in one process makes the app a combined
work, so the whole app is AGPLv3 with public source (as 16-Bit Den is GPLv3). ABIs: arm64-v8a,
armeabi-v7a, x86_64; 16 KB page alignment for Android 15+.

## 2. Native bridge (JNI ⇄ libretro)

```
 Kotlin (main thread)          libdenfrontend.so                          libclownmdemu_libretro.so
 ─────────────────────         ──────────────────────────────────────     ─────────────────────────
 EmulatorSession ──JNI──▶ jni_bridge.cpp ──▶ EmuLoop (1 thread) ──calls──▶ retro_run() …
   launch/pause/stop              │            │  task queue (reset, states,     │
   setButtons ──────────▶ LibretroHost.buttons (atomic) ◀── input_state ────────┤
                                  │            │                                  │
 GLSurfaceView (GL thread)        │   FrameBuffer (triple, RGB565) ◀── video_refresh (crop-left option)
   onDrawFrame ──JNI──▶ GlRenderer.draw() ◀───┘                                  │
                                  │                                               │
 Oboe callback (audio RT thread)  AudioRing (SPSC, int16 stereo 48 kHz) ◀── AudioResampler ◀── audio_sample_batch (223.7 kHz)
```

* **One emulation thread** (`EmuLoop`); everything that touches the core runs there between frames.
* **Pacing is audio-driven** (keep ~64 ms queued, 128 ms in Bluetooth mode), locked to the
  console's real rate: 59.94 Hz NTSC / 50 Hz PAL. Timer fallback when the audio device stalls.
* **Video**: RGB565 from the core into a triple buffer; GL uploads the newest frame per vsync.
  H32 (256) / H40 (320) widths, 224/240 lines, interlace mode 2 (448/480 lines, shown at half
  height), widescreen-hack widths up to 512. `picture_rect.h` (pure, host-tested): square pixels,
  4:3 TV (widescreen extends sideways), stretch; integer scaling; size 50-100 %; position.
* **Shaders** (`gl_renderer.cpp`): Crisp pixels, Sharp bilinear (default), CRT scanlines, LCD grid.
* **Audio**: the core outputs at the PSG clock; `AudioResampler` (clownresampler, windowed sinc)
  converts to 48 kHz on the emulation thread, so the real-time callback only copies + applies volume.
* **Battery saves**: `RETRO_MEMORY_SAVE_RAM`, loaded after `retro_load_game`, written atomically
  by the host (pause, background, exit, and ~5 s after the game changes it). No .srm for games
  that never save. Rewind and save-state loads never overwrite a newer save ("save guard").
* **Core options set by the app**: `clownmdemu_tv_standard` + `clownmdemu_overseas_region`
  (region), `clownmdemu_controller_type` (patch 0001: 3/6-button), `clownmdemu_input_protocol`
  (multitap), `clownmdemu_lowpass_filter`, `clownmdemu_widescreen_tiles`. Undeclared keys used by
  our patches are answered from the override map.

## 3. Mega Drive specifics (Kotlin, pure + JVM-tested)

| File | What |
|---|---|
| `rom/MdHeader.kt` | $100-$1FF header: console, domestic/overseas title, serial, checksum (+ computed), I/O devices ('6' = 6-button, '4' multitap, M mouse, L/G gun), ROM/RAM/SRAM ranges ("RA" + type byte: battery, odd/even bytes), region codes old (JUE) and new (hex flags), auto region, cart type (SSF2 mapper / SVP / 32X / EEPROM) |
| `rom/RomNormalizer.kt` | .smd (512-byte header + 16 KB interleaved blocks), MGD .md (odd half / even half), byte-swapped dumps, stray copier header; each only kept if it yields "SEGA" at $100 |
| `rom/RomFormats.kt`, `RomReader.kt` | .md .gen .bin .smd .68k .sgd, inside .zip / .7z; .rar explained (license); 10 MB limit; .bin disc images skipped by size |
| `input/TouchResolver.kt` | `PadBits` (Mega Drive buttons on libretro bits: Y=A, B=B, A=C, L=X, X=Y, R=Z, Select=Mode), 3-button and 6-button face layouts with roll zones |
| `input/Players.kt` | per-game console setup: `PadType` (Auto/3/6), `Multitap` (Team Player / EA 4 Way Play), `ConsoleRegion` (Auto/USA/Europe/Japan) |
| `input/ControllerMapping.kt` | physical pads: A/B/C = left/bottom/right, Y top, X/Z shoulders, Select = Mode, L2/R2 rewind/FF, Home = menu, L3/R3 hold = quick load/save |
| `cheats/CheatCodes.kt` | Game Genie (Genesis alphabet) + Pro Action Replay (AAAAAA:VVVV, 10-digit, device 5+5 form) decode/validate/normalise, matching the core's decoder bit for bit |
| `cheats/CheatFiles.kt` | RetroArch .cht and Gens/Kega/GPGX/MD.emu .pat import |
| `rom/MegaCd.kt` + `RomImporter.prepareDisc` | Mega CD discs (.cue+.bin, .iso, .chd): "SEGADISCSYSTEM" detection, disc header, cue track list / flattening, CHD folder-name rule; files linked into cache/run/disc as symlinks to /proc/self/fd/N (never copied). The core boots them with its own open-source boot ROM: no BIOS. |

## 4. Inherited from 16-Bit Den (unchanged design)

Library (SAF folders, background scanner, CRC-keyed save names, favourites, recent, search,
play time, covers from your own screenshots), home screen with Continue card, thumbnailed save
states (slot 0 = auto-save, unlimited in Pro), rewind ring buffer (LZ4 XOR-delta, 32 MB, hold
to scrub, save guard), 2×/4× fast-forward, IPS/BPS/UPS patches applied in memory, save-sync
folder, .srm export/import/backup, controller manager with per-device mappings and hotkeys,
2+ players, touch layout editor (portrait/landscape, per game), touch themes, audio focus,
Bluetooth audio mode, Play Billing flavors (`freemium` with one-time Pro, `paid` with no billing
library), Den family cross-links, backup rules, release hygiene (no logs in release).

Room schema is the family's v2, unchanged (Mega Den data fits the existing columns:
`games.region` = display region, `map_mode` = cart type, `chip` = badge feature,
`game_settings.crop_overscan` = hide left border). Pad type / multitap / region per game are in
SharedPreferences next to the family's per-game "ports" (DECISIONS D7).

## 5. Tests

| Layer | Command | Count |
|---|---|---|
| Native core + frontend on a desktop | `cmake -S native-tests -B build/nt && cmake --build build/nt -j && ctest --test-dir build/nt` | 202 checks |
| Kotlin JVM | `./gradlew :app:testFreemiumDebugUnitTest` | 86 tests |
| On-device (needs a phone/emulator) | `./gradlew :app:connectedFreemiumDebugAndroidTest` | boot, video 320x224, 48 kHz audio, SRAM, rewind timing, states, cheats, shaders, Room |

The native tests boot the CC0 test ROM for 130+ frames and check: non-blank 320x224 picture
that scrolls; a ~440 Hz PSG tone at 48 kHz with the right level and pitch; B turns the background
red (and turbo flickers it); A writes battery RAM → atomic .srm → reloaded on restart; no .srm
for unsaved games; deterministic save-state round trip; rewind replays identically; save guard;
3-button pad / multitap options; NTSC↔PAL frame rates; PAR RAM cheat freezes the scroll; GG ROM
cheat applies and resets cleanly.
