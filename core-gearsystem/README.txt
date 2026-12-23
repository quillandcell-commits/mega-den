core-gearsystem
===============
Builds libgearsystem_libretro.so (Master System / Game Gear / SG-1000 emulator, GPLv3) from
third_party/gearsystem-libretro (upstream Gearsystem, commit 090621c, Dec 21 2026).

Mega Den change: upstream's YM2413 FM sound emulator (taken from Genesis Plus GX, whose license
forbids commercial use) is removed. src/audio/emu2413/ now holds a small adapter
(ym2413_shim.c, emu2413.h) that implements the same functions on Okazaki's emu2413 (MIT,
third_party/emu2413). See third_party/patches/gearsystem and third_party/README.txt.

The app keeps both cores and opens one at a time: ClownMDEmu for 16-bit games, Gearsystem for
8-bit ones (EmulatorSession / LibretroHost::openCore). Host tests: native-tests (den_host_tests_8bit)
with the homebrew games from tools/homebrew8.
