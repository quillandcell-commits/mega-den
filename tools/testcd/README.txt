Den CD Test Disc - a tiny Mega CD homebrew disc for testing Mega Den (CC0, Quill and Cell LLC, Dec 2026).
Written from scratch: no Sega code, no BIOS, no security block. It boots on ClownMDEmu's own
open-source boot ROM (which jumps to the disc's Initial Program at $FF0000).

Shows: title, a frame counter, the buttons held (U D L R B C A S) and a dot you move with Left/Right.

Build (Linux): m68k-linux-gnu-gcc + Python 3, reusing store-assets/demos_src/common (md.c, md.h, kit.py):
  python3 -c "import kit; open('font.c','w').write(kit.font_c())"
  compile crt0cd.s main.c md.c font.c with -m68000 -O2 -ffreestanding -nostdlib, link with cd.ld,
  objcopy -O binary -j .text ip.elf ip.bin ; m68k-linux-gnu-as sp.s ; objcopy -> sp.bin
  python3 make_disc.py            -> den_cd_test.iso, den_cd_test.bin + .cue
  chdman createcd -i den_cd_test.cue -o den_cd_test.chd
Ready-made images: app/src/test/resources/formats/
