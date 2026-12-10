core-clownmdemu
===============

This module builds ONE thing: libclownmdemu_libretro.so, the ClownMDEmu Mega Drive / Genesis
(+ Mega CD) emulator core (libretro port), from the source in ../third_party/clownmdemu-libretro.

* License: GNU Affero General Public License v3 or later (see ../LICENSE and
  ../third_party/clownmdemu-libretro/LICENCE.txt). Bundled helper libraries are 0BSD / BSD /
  public domain (see ../third_party/README.txt).
* Upstream: https://github.com/Clownacy/clownmdemu-libretro  (commit a4e557c73258e890fd94542d88c6249d8d98ed75)
* Our only change: ../third_party/patches/0001-three-button-pad.patch (adds a core option to
  plug in a 3-button pad instead of the 6-button pad, for the few games that need it).
* No Genesis Plus GX or PicoDrive code (both carry non-commercial clauses), no ROMs, no BIOS
  files and no box art are in this repository.

The app never links against this library. Its JNI frontend (app/src/main/cpp) opens it with
dlopen() and uses only the public libretro C API.
