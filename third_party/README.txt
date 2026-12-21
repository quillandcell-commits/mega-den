third_party/clownmdemu-libretro
-------------------------------
ClownMDEmu, a Sega Mega Drive / Genesis (+ Mega CD) emulator, libretro port.
GNU Affero General Public License v3 or later (AGPLv3+).

  Upstream:  https://github.com/Clownacy/clownmdemu-libretro
  Commit:    a4e557c73258e890fd94542d88c6249d8d98ed75 (Dec 5, 2026), "v1.6.13.1"
  Submodules (as checked out with --recurse-submodules at that commit):
    common                                         4309aea5abc27e82ec296759f190dab5e75c2cb2
    common/core (clownmdemu-core)                  f6af78d392f0068f4fb5ac066a7df0c1fb081e48
    common/core/libraries/clown68000               d1fc5e36e47cf2e288d8eda4e82a1e500e8a0f92
    common/core/libraries/clownz80                 8217d3ff41dc180e10d38f9902ff13ba71000d61
    common/clowncd                                 0b0b562f1f0a00b87403e59db665512f788bb752
    common/clowncd/libraries/chd/libchdr           27fe0dd828710e4259f04e33aefd19acb512c80c
    common/clowncd/libraries/clownresampler        916b7a7f8d9cf77d2910d9b36988bec07f25d4d3
    libretro-common                                e9a4ccc4a6b05f136ef5358218a5a94ebeccb7cb
  Included:  everything except .git folders, CI files and clownresampler/examples.
  Patched (already applied to the copy here):
    patches/0001-three-button-pad.patch  core option "clownmdemu_controller_type" (3button /
                                         6button): a 3-button pad for the games that misread
                                         the 6-button pad's extra strobes.
    patches/0002-refresh-palette.patch   re-sends the whole palette when the pixel format is
                                         chosen and after loading a state (colours written
                                         before the first scanline were otherwise wrong).

  Licenses inside: ClownMDEmu, clown68000, clownz80 (AGPLv3+); clowncommon, clowncd,
  clownresampler (0BSD); libchdr (BSD 3-clause); LZMA SDK (public domain); miniz (MIT);
  dr_libs, stb_vorbis (public domain / MIT-0); libretro-common (MIT).

  We chose ClownMDEmu after checking licenses: Genesis Plus GX (non-commercial clause) and
  PicoDrive (MAME-derived, non-commercial) cannot be sold on Google Play; see docs/DECISIONS.md.

  It must stay in the project: the app is built from it, and the AGPL requires the complete
  corresponding source to be offered with the app.

  To update: clone upstream with --recurse-submodules, replace the folder (minus .git), re-apply
  the patches, run native-tests, and update the commits here and in
  app/src/main/assets/licenses/NOTICES.txt.

third_party/clownresampler
--------------------------
clownresampler (Lanczos windowed-sinc resampler), Zero-Clause BSD. Same file as
clownmdemu-libretro/common/clowncd/libraries/clownresampler (commit 916b7a7), used by the app's
own frontend to convert the core's ~223.7 kHz audio to 48 kHz.

third_party/oboe
----------------
Google's Oboe audio library, Apache License 2.0.

  Upstream:  https://github.com/google/oboe
  Version:   1.10.0 (commit a81bb9f87d4105b84b682685d3bfbb5beca371d1)
  Included:  CMakeLists.txt, include/, src/, LICENSE (unmodified).

Built from source by app/src/main/cpp/CMakeLists.txt instead of the com.google.oboe AAR,
because AGP's Prefab tool fails under Android Studio's bundled JDK 25.

third_party/lz4
---------------
LZ4 compression (rewind history), BSD 2-Clause.

  Upstream:  https://github.com/lz4/lz4
  Version:   1.10.0 (commit ebb370ca83af193212df4dcbadcc5d87bc0de2f0)
  Included:  lib/lz4.c, lib/lz4.h, LICENSE (unmodified).

  Cheat codes (checked Dec 21, 2026; NOT a bug, do not "fix"): a Pro Action Replay RAM code
  whose value is under 0x100 (e.g. FF1234:0009) writes ONE byte at that address; 0x100 and up
  writes a whole word. On the 68000 the byte at an even address is the high half of the word.
  Genesis Plus GX does exactly the same (RAMCheatUpdate: "byte patch" when data & 0xFF00 == 0),
  and RetroArch .cht files are written for that rule, so changing it would break imported cheats.
