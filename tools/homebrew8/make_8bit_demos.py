#!/usr/bin/env python3
"""
Builds Mega Den's original 8-bit homebrew demo games (Master System, Game Gear, SG-1000 /
SC-3000 / Othello Multivision) used for testing and store screenshots. Everything here is
original work by Quill and Cell LLC (code, graphics, font, sound): no commercial data.

  python3 tools/homebrew8/make_8bit_demos.py out_dir

Needs z80asm (GNU z80asm 1.8, `apt install z80asm`). Writes:
  lantern_hop.sms     Master System: d-pad, 1 = hop + beep, 2 = FM note (FM unit) / noise,
                      Pause = pause. Shows "FM UNIT: ON/OFF".
  lantern_hop.bin     the same game with a .bin name (header "TMR SEGA" -> Master System)
  target_den.sms      Master System Light Phaser game: shoot the targets.
  pocket_lantern.gg   Game Gear: 160x144 screen, Start = pause, 1 = beep, 2 = noise.
  brick_garden.sg     SG-1000: 1 = plant a flower + beep, 2 = noise.
  brick_garden.sc     the same for SC-3000 (.sc)
  brick_garden.mv     the same for Othello Multivision (.mv)
  den_test_bios.sms   a tiny test BIOS (shows "DEN TEST BIOS", then starts the cartridge),
                      to test the optional user-supplied BIOS feature without Sega's BIOS.
"""
import os, subprocess, sys, tempfile
sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
from font import FONT, CHARS, glyph_rows

OUT = sys.argv[1] if len(sys.argv) > 1 else "out"
os.makedirs(OUT, exist_ok=True)

def assemble(src, name):
    with tempfile.TemporaryDirectory() as d:
        a = os.path.join(d, "g.asm"); b = os.path.join(d, "g.bin")
        open(a, "w").write(src)
        r = subprocess.run(["z80asm", "-o", b, a], capture_output=True, text=True)
        if r.returncode != 0 or r.stderr.strip():
            print(src[:0]); print(r.stderr); raise SystemExit("assemble failed: " + name)
        return bytearray(open(b, "rb").read())

def db(data, per=16):
    data = list(data)
    lines = []
    for i in range(0, len(data), per):
        lines.append("  defb " + ",".join("0x%02x" % x for x in data[i:i+per]))
    return "\n".join(lines) if lines else "  ; (empty)"

def pad(rom, size):
    if len(rom) > size: raise SystemExit("ROM too big: %d" % len(rom))
    return rom + bytearray([0xFF] * (size - len(rom)))

def sms_header(rom, region_size, product=0x1234, version=0):
    """TMR SEGA header at 0x7FF0 with checksum over 0x0000-0x7FEF (32 KB size code 0xC)."""
    rom[0x7FF0:0x7FF8] = b"TMR SEGA"
    rom[0x7FF8:0x7FFA] = b"\x00\x00"
    cs = sum(rom[0:0x7FF0]) & 0xFFFF
    rom[0x7FFA] = cs & 0xFF; rom[0x7FFB] = cs >> 8
    rom[0x7FFC] = product & 0xFF; rom[0x7FFD] = (product >> 8) & 0xFF
    rom[0x7FFE] = ((product >> 12) & 0xF0) | (version & 0x0F)
    rom[0x7FFF] = region_size
    return rom

# ------------------------------------------------------------------ tiles (mode 4) -------
def m4_tile(rows8):
    """rows8: 8 lists of 8 colour indices (0-15) -> 32 bytes, 4 bitplanes per row."""
    out = []
    for row in rows8:
        for plane in range(4):
            b = 0
            for x, c in enumerate(row):
                if (c >> plane) & 1: b |= 0x80 >> x
            out.append(b)
    return out

def m4_font(color):
    tiles = []
    for ch in CHARS:
        g = glyph_rows(ch)
        tiles.append(m4_tile([[color if (g[r] & (0x80 >> x)) else 0 for x in range(8)] for r in range(8)]))
    return tiles

def solid(c): return m4_tile([[c]*8 for _ in range(8)])

def pattern(strs, cmap):
    return m4_tile([[cmap.get(ch, 0) for ch in s] for s in strs])

FONT_W = 1                       # tile index of the first white font glyph
FONT_Y = FONT_W + len(CHARS)     # yellow font
GFX = FONT_Y + len(CHARS)        # first graphics tile

def txt(s, yellow=False):
    base = FONT_Y if yellow else FONT_W
    return [base + CHARS.index(c) for c in s.upper()]

def name_addr(col, row): return 0x3800 + (row * 32 + col) * 2

WAIT_POLL = r"""
waitvbl:
  in a,(0xbf)
wv1:
  in a,(0xbf)
  and 0x80
  jr z,wv1
  ret
"""
# Frame interrupt version (like commercial games): the IRQ handler sets vblflag.
WAIT_IRQ = r"""
waitvbl:
  xor a
  ld (vblflag),a
wv1:
  ld a,(vblflag)
  or a
  jr z,wv1
  ret
"""
COMMON_M4 = r"""
; ---- shared mode-4 helpers ----
; hl -> {vram addr lo, hi, tiles..., 0xff}
print:
  ld a,(hl)
  out (0xbf),a
  inc hl
  ld a,(hl)
  or 0x40
  out (0xbf),a
  inc hl
pr1:
  ld a,(hl)
  cp 0xff
  ret z
  out (0xbe),a
  xor a
  out (0xbe),a
  inc hl
  jr pr1
; hl -> list of strings, terminated by 0x00 0x00
printall:
  ld a,(hl)
  inc hl
  or (hl)
  ret z
  dec hl
  call print
  inc hl
  jr printall
; de = vram address (write), set
setvram:
  ld a,e
  out (0xbf),a
  ld a,d
  or 0x40
  out (0xbf),a
  ret
; fill: de = vram addr, b = count (cells), c = tile
fillrow:
  call setvram
fr1:
  ld a,c
  out (0xbe),a
  xor a
  out (0xbe),a
  djnz fr1
  ret
; a = value 0-255 -> two hex digit tiles at vram de
hex2:
  push af
  call setvram
  pop af
  push af
  rrca
  rrca
  rrca
  rrca
  call hexdig
  pop af
hexdig:
  and 0x0f
  ld hl,hexmap
  add a,l
  ld l,a
  jr nc,hx1
  inc h
hx1:
  ld a,(hl)
  out (0xbe),a
  xor a
  out (0xbe),a
  ret
psg_beep:      ; a = tone divider low 4 bits | (high 6 bits in b) ch0, loud
  ld a,0x8e
  out (0x7f),a
  ld a,0x0f
  out (0x7f),a
  ld a,0x90
  out (0x7f),a
  ret
psg_beep2:
  ld a,0x85
  out (0x7f),a
  ld a,0x0a
  out (0x7f),a
  ld a,0x90
  out (0x7f),a
  ret
psg_noise:
  ld a,0xe4
  out (0x7f),a
  ld a,0xf2
  out (0x7f),a
  ret
psg_off:
  ld a,0x9f
  out (0x7f),a
  ld a,0xbf
  out (0x7f),a
  ld a,0xdf
  out (0x7f),a
  ld a,0xff
  out (0x7f),a
  ret
"""

def hexmap():
    return db(txt("0123456789ABCDEF"))

def strings_block(items):
    """items: (col,row,tiles) -> defb block for printall."""
    out = []
    for col, row, tiles in items:
        a = name_addr(col, row)
        out.append(db([a & 0xFF, (a >> 8) & 0xFF] + tiles + [0xFF], 40))
    out.append("  defb 0x00,0x00")
    return "\n".join(out)

# ------------------------------------------------------------------ Lantern Hop (SMS) ----
def lantern_hop(gg=False):
    # palette (SMS: --BBGGRR, 2 bits each). GG uses 12-bit, converted below.
    bg = [0x00, 0x3F, 0x0F, 0x10, 0x20, 0x24, 0x34, 0x15, 0x2A, 0x01, 0x06, 0x0B, 0x05, 0x14, 0x38, 0x3F]
    sp = [0x00, 0x0F, 0x0B, 0x3F, 0x06, 0x2A, 0x01, 0x30, 0x0C, 0x03, 0x3C, 0x33, 0x15, 0x2A, 0x3F, 0x00]
    tiles = [solid(0)] + m4_font(1) + m4_font(2)
    sky = [solid(c) for c in (3, 4, 5, 6)]                                   # GFX+0..3
    def star_on(bgc): return pattern(["........", "...7....", "..777...", "...7....", "........", "......7.", "........", "........"], {'7': 7, '.': bgc})
    star = star_on(3)                                                         # +4 (unused slot kept)
    ground = pattern(["88888888", "8999 999", "88888888", "99 9999 ", "88888888", "8999 999", "88888888", "99 9999 "], {'8': 10, '9': 11})  # +5
    grass = pattern(["  c   c ", " cc  cc ", "cccccccc", "cccccccc", "dddddddd", "8999 999", "88888888", "99 9999 "], {'c': 12, 'd': 13, '8': 10, '9': 11})  # +6
    moon = pattern(["..eeee..", ".eeeeee.", "eeeeee..", "eeeee...", "eeeee...", "eeeeee..", ".eeeeee.", "..eeee.."], {'e': 14, '.': 3})  # +7
    # lantern sprite 16x16 as 4 tiles (sprite palette: 1 yellow,2 orange,3 white,4 red, 6 dark)
    L = ["     6666     ", ]
    spr = [
        "      66        ",
        "     6  6       ",
        "    666666      ",
        "   61111116     ",
        "  6112332116    ",
        "  6123333216    ",
        "  6123333216    ",
        "  6112332116    ",
        "  6111221116    ",
        "   61111116     ",
        "    666666      ",
        "     4  4       ",
        "    44  44      ",
        "                ",
        "                ",
        "                ",
    ]
    spr = [r.ljust(16) for r in spr]
    cm = {'1': 1, '2': 2, '3': 3, '4': 4, '6': 6}
    def sub(x0, y0): return pattern([r[x0:x0+8] for r in spr[y0:y0+8]], cm)
    lant = [sub(0, 0), sub(8, 0), sub(0, 8), sub(8, 8)]                     # +8..11
    tiles += sky + [star, ground, grass, moon] + lant + [star_on(c) for c in (3, 4, 5, 6)]
    S = GFX
    LANT = S + 8
    STARB = S + 12   # star on band 0..3
    tiledata = [b for t in tiles for b in t]

    if gg:
        c0, c1, r0, r1 = 6, 25, 3, 20      # visible 20x18 cells
    else:
        c0, c1, r0, r1 = 0, 31, 0, 23
    cols = c1 - c0 + 1
    title = "LANTERN HOP" if not gg else "POCKET LANTERN"
    sysname = "MASTER SYSTEM" if not gg else "GAME GEAR"
    strs = [
        (c0 + (cols - len(title)) // 2, r0 + 1, txt(title, True)),
        (c0 + (cols - 15) // 2, r0 + 2, txt("A DEN DEMO GAME")),
        (c0 + (cols - len(sysname + " HOMEBREW")) // 2, r0 + 3, txt(sysname + " HOMEBREW")) if not gg else (c0 + 1, r0 + 3, txt("GAME GEAR HOMEBREW")),
    ]
    if not gg:
        strs += [(1, 19, txt("1 HOP   2 FM NOTE   PAUSE")), (1, 20, txt("FM UNIT:")), (21, 0, txt("FRAME"))]
    else:
        strs += [(c0 + 1, r1 - 1, txt("1 HOP 2 NOISE")), (c0 + 1, r1, txt("START PAUSE")), (c0 + 12, r0, txt("FR"))]
    # sky rows
    skyrows = []
    rows = list(range(r0, r1 + 1))
    ground_row = r1 - 3 if gg else 17
    asm_sky = []
    hud_top, hud_bot = (r0 + 3, ground_row + 2) if gg else (3, 19)
    def band_of(r): return min(3, max(0, (r - hud_top - 1) * 4 // max(1, ground_row - hud_top - 1)))
    for r in rows:
        if r <= hud_top or (r >= hud_bot and not gg):
            t = 0                     # black HUD bars behind the text
        elif r < ground_row:
            t = S + band_of(r)
        elif r == ground_row:
            t = S + 6
        else:
            t = S + 5
        a = name_addr(0, r)
        asm_sky.append(f"  ld de,0x{a:04x}\n  ld b,32\n  ld c,{t}\n  call fillrow")
    stars = [(4, 4), (11, 2), (19, 6), (26, 3), (29, 9), (7, 10), (15, 8), (23, 12)] if not gg else [(8, 6), (14, 9), (22, 7), (11, 11), (19, 12)]
    star_asm = []
    for (c, r) in stars:
        if hud_top < r < ground_row:
            a = name_addr(c, r)
            star_asm.append(f"  ld de,0x{a:04x}\n  call setvram\n  ld a,{STARB + band_of(r)}\n  out (0xbe),a\n  xor a\n  out (0xbe),a")
    mc, mr = (27, 5) if not gg else (23, 7)
    a = name_addr(mc, mr)
    star_asm.append(f"  ld de,0x{a:04x}\n  call setvram\n  ld a,{S+7}\n  out (0xbe),a\n  xor a\n  out (0xbe),a")

    ground_y = ground_row * 8 - 16
    xmin, xmax = (c0 * 8 + 2), (c1 * 8 - 14)
    fm_addr = name_addr(10, 20)
    frame_addr = name_addr(27, 0) if not gg else name_addr(c0 + 15, r0)
    pause_addr = name_addr(12, 12) if not gg else name_addr(c0 + 7, r0 + 7)

    if gg:
        pal_asm = """
  xor a
  out (0xbf),a
  ld a,0xc0
  out (0xbf),a
  ld hl,palette
  ld b,64
  ld c,0xbe
  otir"""
        def gg_col(c):
            r = (c & 3) * 5; g = ((c >> 2) & 3) * 5; b = ((c >> 4) & 3) * 5
            v = r | (g << 4) | (b << 8)
            return [v & 0xFF, v >> 8]
        paldata = db([x for c in bg + sp for x in gg_col(c)])
    else:
        pal_asm = """
  xor a
  out (0xbf),a
  ld a,0xc0
  out (0xbf),a
  ld hl,palette
  ld b,32
  ld c,0xbe
  otir"""
        paldata = db(bg + sp)

    pausetiles = txt("  PAUSED  ", True)
    blank = txt("          ")
    if gg:
        pad_read = """
  in a,(0xdc)
  cpl
  and 0x3f
  ld b,a
  in a,(0x00)
  cpl
  and 0x80
  or b"""
    else:
        pad_read = """
  in a,(0xdc)
  cpl
  and 0x3f"""

    src = f"""
; {title} - original Mega Den homebrew demo ({sysname}). (c) 2026 Quill and Cell LLC.
  org 0x0000
  di
  im 1
  jp start
  defs 0x38-$
  push af
  in a,(0xbf)
  ld a,1
  ld (vblflag),a
  pop af
  ei
  reti
  defs 0x66-$
nmi:
  push af
  ld a,(paused)
  xor 1
  ld (paused),a
  ld a,1
  ld (pausechg),a
  pop af
  retn

vblflag: equ 0xc00c
px:      equ 0xc000
py:      equ 0xc001
vy:      equ 0xc002
frame:   equ 0xc003
paused:  equ 0xc004
pausechg: equ 0xc005
prevpad: equ 0xc006
beep:    equ 0xc007
fmflag:  equ 0xc008
fmon:    equ 0xc009
glow:    equ 0xc00a
startprev: equ 0xc00b

start:
  ld sp,0xdff0
  ld hl,0xc000
  ld de,0xc001
  ld bc,0x0100
  ld (hl),0
  ldir
  ld hl,vdpregs
  ld b,22
  ld c,0xbf
  otir
  ; clear VRAM
  xor a
  out (0xbf),a
  ld a,0x40
  out (0xbf),a
  ld bc,0x4000
clr:
  xor a
  out (0xbe),a
  dec bc
  ld a,b
  or c
  jr nz,clr
{pal_asm}
  ; tiles
  xor a
  out (0xbf),a
  ld a,0x40
  out (0xbf),a
  ld hl,tiledata
  ld de,{len(tiledata)}
tl:
  ld a,(hl)
  out (0xbe),a
  inc hl
  dec de
  ld a,d
  or e
  jr nz,tl
{chr(10).join(asm_sky)}
{chr(10).join(star_asm)}
  ld hl,strings
  call printall
  ; FM unit present? (write the enable latch, read it back)
{"" if gg else '''  ld a,1
  out (0xf2),a
  in a,(0xf2)
  and 7
  cp 1
  jr nz,nofm
  ld a,1
  ld (fmflag),a
  ld hl,fm_on
  call print
  jr fmdone
nofm:
  xor a
  out (0xf2),a
  ld hl,fm_off
  call print
fmdone:'''}
  call psg_off
  ld a,{(xmin + xmax)//2}
  ld (px),a
  ld a,{ground_y}
  ld (py),a
  ; display on (mode 4) with the frame interrupt
  ld a,0xe0
  out (0xbf),a
  ld a,0x81
  out (0xbf),a
  ei

main:
  call waitvbl
  ; sprites: 4 x 8x8 for the 16x16 lantern
  ld de,0x3f00
  call setvram
  ld a,(py)
  dec a
  out (0xbe),a
  out (0xbe),a
  add a,8
  out (0xbe),a
  out (0xbe),a
  ld a,0xd0
  out (0xbe),a
  ld de,0x3f80
  call setvram
  ld a,(px)
  out (0xbe),a
  ld a,{LANT}
  out (0xbe),a
  ld a,(px)
  add a,8
  out (0xbe),a
  ld a,{LANT+1}
  out (0xbe),a
  ld a,(px)
  out (0xbe),a
  ld a,{LANT+2}
  out (0xbe),a
  ld a,(px)
  add a,8
  out (0xbe),a
  ld a,{LANT+3}
  out (0xbe),a
  ; frame counter
  ld a,(frame)
  ld de,0x{frame_addr:04x}
  call hex2
  ; pause banner
  ld a,(pausechg)
  or a
  jr z,nopch
  xor a
  ld (pausechg),a
  ld a,(paused)
  or a
  ld hl,ptext
  jr nz,pshow
  ld hl,pblank
pshow:
  call print
  call psg_off
nopch:
  ; read pad
{pad_read}
  ld b,a
  ld a,(prevpad)
  cpl
  and b
  ld c,a          ; c = newly pressed
  ld a,b
  ld (prevpad),a
{"" if not gg else '''  bit 7,c
  jr z,nostart
  ld a,(paused)
  xor 1
  ld (paused),a
  ld a,1
  ld (pausechg),a
nostart:'''}
  ld a,(paused)
  or a
  jp nz,main
  ld a,(frame)
  inc a
  ld (frame),a
  ; left / right
  bit 2,b
  jr z,nol
  ld a,(px)
  cp {xmin}
  jr c,nol
  sub 2
  ld (px),a
nol:
  bit 3,b
  jr z,nor
  ld a,(px)
  cp {xmax}
  jr nc,nor
  add a,2
  ld (px),a
nor:
  ; button 1: hop
  bit 4,c
  jr z,nohop
  ld a,(py)
  cp {ground_y}
  jr nz,nohop
  ld a,-7
  ld (vy),a
  call psg_beep
  ld a,8
  ld (beep),a
nohop:
  ; gravity (every other frame)
  ld a,(frame)
  and 1
  jr z,nograv
  ld a,(vy)
  cp 6
  jp p,nograv
  inc a
  ld (vy),a
nograv:
  ld a,(vy)
  ld e,a
  ld a,(py)
  add a,e
  cp {ground_y}
  jr c,inair
  ld a,{ground_y}
  ld (py),a
  xor a
  ld (vy),a
  jr landed
inair:
  ld (py),a
landed:
  ; beep timer
  ld a,(beep)
  or a
  jr z,nobeep
  dec a
  ld (beep),a
  jr nz,nobeep
  ld a,0x9f
  out (0x7f),a
  ld a,0xff
  out (0x7f),a
nobeep:
  ; button 2: FM note while held (or a noise burst without the FM unit)
  bit 5,c
  jr z,nob2
{"" if gg else '''  ld a,(fmflag)
  or a
  jr z,b2noise
  ld a,0x30
  out (0xf0),a
  ld a,0x10
  out (0xf1),a
  ld a,0x10
  out (0xf0),a
  ld a,0xac
  out (0xf1),a
  ld a,0x20
  out (0xf0),a
  ld a,0x18
  out (0xf1),a
  ld a,1
  ld (fmon),a
  jr nob2
b2noise:'''}
  call psg_noise
  ld a,10
  ld (beep),a
nob2:
{"" if gg else '''  ld a,(fmon)
  or a
  jr z,nofmoff
  bit 5,b
  jr nz,nofmoff
  xor a
  ld (fmon),a
  ld a,0x20
  out (0xf0),a
  ld a,0x08
  out (0xf1),a
nofmoff:'''}
  ; lantern glow: cycle sprite colour 1 every 16 frames
  ld a,(frame)
  and 0x0f
  jp nz,main
  ld a,(glow)
  xor 1
  ld (glow),a
  ld a,{0x22 if gg else 0x11}
  out (0xbf),a
  ld a,0xc0
  out (0xbf),a
  ld a,(glow)
  or a
  jr z,g0
{"  ld a,0x5f" + chr(10) + "  out (0xbe),a" + chr(10) + "  ld a,0x00" + chr(10) + "  out (0xbe),a" if gg else "  ld a,0x0b" + chr(10) + "  out (0xbe),a"}
  jp main
g0:
{"  ld a,0xff" + chr(10) + "  out (0xbe),a" + chr(10) + "  ld a,0x0a" + chr(10) + "  out (0xbe),a" if gg else "  ld a,0x0f" + chr(10) + "  out (0xbe),a"}
  jp main
{WAIT_IRQ}
{COMMON_M4}
vdpregs:
  defb 0x26,0x80, 0x80,0x81, 0xff,0x82, 0xff,0x83, 0xff,0x84, 0xff,0x85, 0xfb,0x86, 0x00,0x87, 0x00,0x88, 0x00,0x89, 0xff,0x8a
palette:
{paldata}
hexmap:
{hexmap()}
strings:
{strings_block(strs)}
fm_on:
{db([fm_addr & 0xFF, fm_addr >> 8] + txt("ON ", True) + [0xFF])}
fm_off:
{db([fm_addr & 0xFF, fm_addr >> 8] + txt("OFF") + [0xFF])}
ptext:
{db([pause_addr & 0xFF, pause_addr >> 8] + pausetiles + [0xFF])}
pblank:
{db([pause_addr & 0xFF, pause_addr >> 8] + blank + [0xFF])}
tiledata:
{db(tiledata)}
"""
    return src

# ------------------------------------------------------------------ Target Den (SMS, phaser)
PHASER_X_OFFSET = 0x10   # calibrated with the host test: x = (H - offset) * 2

def target_den():
    bg = [0x00, 0x3F, 0x0F, 0x15, 0x2A, 0x03, 0x0F, 0x30, 0x0C, 0x34, 0x08, 0x10, 0x14, 0x24, 0x38, 0x3F]
    sp = [0x00, 0x3F, 0x03, 0x0F, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0]
    tiles = [solid(0)] + m4_font(1) + m4_font(2)
    # target 16x16: rings red(5)/white(1)
    T = [
        "     555555     ",
        "   5511111155   ",
        "  511555555115  ",
        " 51155111155115 ",
        " 5155115511551 5",
        "511551155115515",
        "5155115225115515",
        "5155152222515515",
        "5155152222515515",
        "5155115225115515",
        "511551155115515",
        " 5155115511551 5",
        " 51155111155115 ",
        "  511555555115  ",
        "   5511111155   ",
        "     555555     ",
    ]
    T = [r.ljust(16)[:16] for r in T]
    cm = {'5': 5, '1': 1, '2': 2}
    def sub(x0, y0): return pattern([r[x0:x0+8] for r in T[y0:y0+8]], cm)
    tgt = [sub(0, 0), sub(8, 0), sub(0, 8), sub(8, 8)]
    grass = solid(10)
    cross = pattern(["   2    ", "   2    ", "   2    ", "222 222 ", "   2    ", "   2    ", "   2    ", "        "], {'2': 1})
    tiles += tgt + [grass, cross, solid(9)]
    S = GFX
    TG, GR, CR, SK = S, S + 4, S + 5, S + 6
    tiledata = [b for t in tiles for b in t]
    targets = [(4, 6), (14, 9), (24, 5), (9, 14), (21, 14)]
    t_asm = []
    for (c, r) in targets:
        for dy in range(2):
            a = name_addr(c, r + dy)
            t_asm.append(f"  ld de,0x{a:04x}\n  call setvram\n  ld a,{TG + dy*2}\n  out (0xbe),a\n  xor a\n  out (0xbe),a\n  ld a,{TG + dy*2 + 1}\n  out (0xbe),a\n  xor a\n  out (0xbe),a")
    fills = []
    for r in range(24):
        t = 0 if (r <= 2 or r >= 20) else (SK if r < 18 else GR)
        fills.append(f"  ld de,0x{name_addr(0, r):04x}\n  ld b,32\n  ld c,{t}\n  call fillrow")
    # hit test table: x0,x1,y0,y1 (pixels)
    hit = []
    for (c, r) in targets:
        hit += [c * 8, c * 8 + 16, r * 8, r * 8 + 16]
    strs = [(10, 1, txt("TARGET DEN", True)), (5, 2, txt("LIGHT PHASER HOMEBREW")), (2, 20, txt("TAP THE SCREEN TO SHOOT")), (2, 22, txt("HITS:")), (14, 22, txt("SHOTS:")), (2, 21, txt("LAST X:")), (14, 21, txt("Y:"))]
    hits_addr, shots_addr = name_addr(8, 22), name_addr(21, 22)
    lx_addr, ly_addr = name_addr(10, 21), name_addr(17, 21)
    msg_addr = name_addr(23, 21)
    src = f"""
; Target Den - original Mega Den homebrew Light Phaser demo. (c) 2026 Quill and Cell LLC.
  org 0
  di
  im 1
  jp start
  defs 0x38-$
  reti
  defs 0x66-$
  retn
hits:   equ 0xc000
shots:  equ 0xc001
cx:     equ 0xc002
cy:     equ 0xc003
trigp:  equ 0xc004
start:
  ld sp,0xdff0
  ld hl,0xc000
  ld de,0xc001
  ld bc,0x00ff
  ld (hl),0
  ldir
  ld hl,vdpregs
  ld b,22
  ld c,0xbf
  otir
  xor a
  out (0xbf),a
  ld a,0x40
  out (0xbf),a
  ld bc,0x4000
clr:
  xor a
  out (0xbe),a
  dec bc
  ld a,b
  or c
  jr nz,clr
  xor a
  out (0xbf),a
  ld a,0xc0
  out (0xbf),a
  ld hl,palette
  ld b,32
  ld c,0xbe
  otir
  xor a
  out (0xbf),a
  ld a,0x40
  out (0xbf),a
  ld hl,tiledata
  ld de,{len(tiledata)}
tl:
  ld a,(hl)
  out (0xbe),a
  inc hl
  dec de
  ld a,d
  or e
  jr nz,tl
{chr(10).join(fills)}
{chr(10).join(t_asm)}
  ld hl,strings
  call printall
  ld a,0xe0
  ld (cy),a
  ld a,0xc0
  out (0xbf),a
  ld a,0x81
  out (0xbf),a
main:
  call waitvbl
  ; crosshair sprite at the last shot
  ld de,0x3f00
  call setvram
  ld a,(cy)
  sub 4
  out (0xbe),a
  ld a,0xd0
  out (0xbe),a
  ld de,0x3f80
  call setvram
  ld a,(cx)
  sub 3
  out (0xbe),a
  ld a,{CR}
  out (0xbe),a
  ld a,(hits)
  ld de,0x{hits_addr:04x}
  call hex2
  ld a,(shots)
  ld de,0x{shots_addr:04x}
  call hex2
  ; trigger (port A button 1) pressed this frame?
  in a,(0xdc)
  cpl
  and 0x10
  ld b,a
  ld a,(trigp)
  cpl
  and b
  ld c,a
  ld a,b
  ld (trigp),a
  ld a,c
  or a
  jr z,main
  ; trigger pulled: watch the TH line for one whole frame
  ld a,(shots)
  inc a
  ld (shots),a
  ld bc,1400
scan:
  in a,(0xdd)
  and 0x40
  jr z,seen
  dec bc
  ld a,b
  or c
  jr nz,scan
  ld hl,miss_t
  call print
  jp main
seen:
  in a,(0x7f)
  sub {PHASER_X_OFFSET}
  add a,a
  ld (cx),a
  in a,(0x7e)
  ld (cy),a
  ld a,(cx)
  ld de,0x{lx_addr:04x}
  call hex2
  ld a,(cy)
  ld de,0x{ly_addr:04x}
  call hex2
  ; hit test
  ld hl,hittab
  ld b,{len(targets)}
ht:
  ld a,(cx)
  cp (hl)
  jr c,htn0
  inc hl
  cp (hl)
  jr nc,htn1
  inc hl
  ld a,(cy)
  cp (hl)
  jr c,htn2
  inc hl
  cp (hl)
  jr nc,htn3
  ld a,(hits)
  inc a
  ld (hits),a
  ld hl,hit_t
  call print
  ld a,0x8a
  out (0x7f),a
  ld a,0x04
  out (0x7f),a
  ld a,0x90
  out (0x7f),a
  jp main
htn0:
  inc hl
htn1:
  inc hl
htn2:
  inc hl
htn3:
  inc hl
  djnz ht
  ld hl,miss_t
  call print
  ld a,0x9f
  out (0x7f),a
  jp main
{WAIT_POLL}
{COMMON_M4}
vdpregs:
  defb 0x26,0x80, 0x80,0x81, 0xff,0x82, 0xff,0x83, 0xff,0x84, 0xff,0x85, 0xfb,0x86, 0x00,0x87, 0x00,0x88, 0x00,0x89, 0xff,0x8a
palette:
{db(bg + sp)}
hexmap:
{hexmap()}
hittab:
{db(hit)}
strings:
{strings_block(strs)}
hit_t:
{db([msg_addr & 0xFF, msg_addr >> 8] + txt("HIT! ", True) + [0xFF])}
miss_t:
{db([msg_addr & 0xFF, msg_addr >> 8] + txt("MISS ") + [0xFF])}
tiledata:
{db(tiledata)}
"""
    return src

# ------------------------------------------------------------------ Brick Garden (SG-1000)
def brick_garden(label):
    font = [glyph_rows(c) for c in CHARS]          # tiles 1..47
    pats = [[0]*8] + font
    while len(pats) < 48: pats.append([0]*8)
    def bits(strs): return [int(s.replace(' ', '0').replace('#', '1'), 2) for s in strs]
    brick = bits(["########", "#   #   ", "#   #   ", "########", "  #   # ", "  #   # ", "  #   # ", "########"])
    grass = bits(["  #   # ", " ## # ##", "########", "########", "########", "########", "########", "########"])
    flower = bits(["  ###   ", " ##### ", " ## ## ", " ##### ", "  ###   ", "   #    ", " # # #  ", "  ###   "])
    leaf = bits(["        ", "        ", "        ", "        ", "        ", "   #    ", " # # #  ", "  ###   "])
    cloud = bits(["        ", "  ###   ", " ##### #", "########", "########", " ###### ", "        ", "        "])
    pats += [brick] * 8 + [grass] * 8 + [flower] * 8 + [cloud] * 8        # 48,56,64,72
    BRICK, GRASS, FLOWER, CLOUD = 48, 56, 64, 72
    patdata = [b for p in pats for b in p]
    # colour table: one byte per 8 tiles: fg<<4 | bg
    colors = [0xF0] * 6 + [0x86, 0x2C, 0xB0, 0xF0] + [0xF0] * 22
    bee = bits(["  #  #  ", "   ##   ", " ###### ", "## ## ##", "########", " ###### ", "  #  #  ", "        "])
    strs = [(10, 1, "BRICK GARDEN"), (8, 2, "A DEN DEMO GAME"), (6, 3, label + " HOMEBREW"), (3, 21, "1 PLANT  2 NOISE  PAUSE"), (24, 0, "FR")]
    def nt(c, r): return 0x3800 + r * 32 + c
    def sgtxt(s): return [1 + CHARS.index(ch) for ch in s.upper()]
    sblock = []
    for c, r, s in strs:
        a = nt(c, r)
        sblock.append(db([a & 0xFF, a >> 8] + sgtxt(s) + [0xFF], 40))
    sblock.append("  defb 0x00,0x00")
    rows = []
    for r in range(18, 21):
        rows.append(f"  ld de,0x{nt(0, r):04x}\n  ld b,32\n  ld c,{GRASS if r == 18 else BRICK}\n  call fill")
    clouds = []
    for (c, r) in [(3, 6), (12, 5), (22, 7), (28, 4)]:
        clouds.append(f"  ld de,0x{nt(c, r):04x}\n  call setv\n  ld a,{CLOUD}\n  out (0xbe),a\n  out (0xbe),a")
    hexs = sgtxt("0123456789ABCDEF")
    src = f"""
; Brick Garden - original Mega Den homebrew demo ({label}). (c) 2026 Quill and Cell LLC.
  org 0
  di
  im 1
  jp start
  defs 0x38-$
  reti
  defs 0x66-$
nmi:
  push af
  ld a,(paused)
  xor 1
  ld (paused),a
  pop af
  retn
bx:     equ 0xc000
by:     equ 0xc001
frame:  equ 0xc002
paused: equ 0xc003
prev:   equ 0xc004
beep:   equ 0xc005
start:
  ld sp,0xc3f0
  ld hl,0xc000
  ld de,0xc001
  ld bc,0x0080
  ld (hl),0
  ldir
  ld hl,regs
  ld b,16
  ld c,0xbf
  otir
  ld de,0x0000
  call setv
  ld bc,0x4000
c1:
  xor a
  out (0xbe),a
  dec bc
  ld a,b
  or c
  jr nz,c1
  ld de,0x0000
  call setv
  ld hl,pats
  ld bc,{len(patdata)}
p1:
  ld a,(hl)
  out (0xbe),a
  inc hl
  dec bc
  ld a,b
  or c
  jr nz,p1
  ld de,0x2000
  call setv
  ld hl,cols
  ld b,32
  ld c,0xbe
  otir
  ld de,0x1800
  call setv
  ld hl,beepat
  ld b,8
  ld c,0xbe
  otir
{chr(10).join(rows)}
{chr(10).join(clouds)}
  ld hl,strs
sp1:
  ld a,(hl)
  inc hl
  or (hl)
  jr z,sp2
  dec hl
  ld e,(hl)
  inc hl
  ld d,(hl)
  inc hl
  call setv
sp3:
  ld a,(hl)
  inc hl
  cp 0xff
  jr z,sp1
  out (0xbe),a
  jr sp3
sp2:
  ld a,0x9f
  out (0x7f),a
  ld a,0xbf
  out (0x7f),a
  ld a,0xdf
  out (0x7f),a
  ld a,0xff
  out (0x7f),a
  ld a,120
  ld (bx),a
  ld a,100
  ld (by),a
  ld a,0xc0
  out (0xbf),a
  ld a,0x81
  out (0xbf),a
main:
  in a,(0xbf)
w1:
  in a,(0xbf)
  and 0x80
  jr z,w1
  ld de,0x3b00
  call setv
  ld a,(by)
  out (0xbe),a
  ld a,(bx)
  out (0xbe),a
  xor a
  out (0xbe),a
  ld a,0x0b
  out (0xbe),a
  ld a,0xd0
  out (0xbe),a
  ; frame counter
  ld de,0x{nt(27, 0):04x}
  call setv
  ld a,(frame)
  rrca
  rrca
  rrca
  rrca
  call hexd
  ld a,(frame)
  call hexd
  ld a,(paused)
  or a
  jr nz,main
  ld a,(frame)
  inc a
  ld (frame),a
  in a,(0xdc)
  cpl
  and 0x3f
  ld b,a
  ld a,(prev)
  cpl
  and b
  ld c,a
  ld a,b
  ld (prev),a
  bit 0,b
  jr z,nu
  ld a,(by)
  cp 40
  jr c,nu
  dec a
  ld (by),a
nu:
  bit 1,b
  jr z,nd
  ld a,(by)
  cp 134
  jr nc,nd
  inc a
  ld (by),a
nd:
  bit 2,b
  jr z,nl
  ld a,(bx)
  cp 4
  jr c,nl
  dec a
  ld (bx),a
nl:
  bit 3,b
  jr z,nr
  ld a,(bx)
  cp 244
  jr nc,nr
  inc a
  ld (bx),a
nr:
  bit 4,c
  jr z,nb1
  ; plant a flower on the grass under the bee
  ld a,(bx)
  add a,4
  rrca
  rrca
  rrca
  and 0x1f
  ld e,a
  ld d,0
  ld hl,0x{nt(0, 17):04x}
  add hl,de
  ex de,hl
  call setv
  ld a,{FLOWER}
  out (0xbe),a
  ld a,0x8c
  out (0x7f),a
  ld a,0x08
  out (0x7f),a
  ld a,0x90
  out (0x7f),a
  ld a,8
  ld (beep),a
nb1:
  bit 5,c
  jr z,nb2
  ld a,0xe5
  out (0x7f),a
  ld a,0xf2
  out (0x7f),a
  ld a,10
  ld (beep),a
nb2:
  ld a,(beep)
  or a
  jp z,main
  dec a
  ld (beep),a
  jp nz,main
  ld a,0x9f
  out (0x7f),a
  ld a,0xff
  out (0x7f),a
  jp main
setv:
  ld a,e
  out (0xbf),a
  ld a,d
  or 0x40
  out (0xbf),a
  ret
fill:
  call setv
f1:
  ld a,c
  out (0xbe),a
  djnz f1
  ret
hexd:
  and 0x0f
  ld hl,hexs
  add a,l
  ld l,a
  jr nc,hd1
  inc h
hd1:
  ld a,(hl)
  out (0xbe),a
  ret
regs:
  defb 0x00,0x80, 0x80,0x81, 0x0e,0x82, 0x80,0x83, 0x00,0x84, 0x76,0x85, 0x03,0x86, 0xf5,0x87
cols:
{db(colors)}
beepat:
{db(bee)}
hexs:
{db(hexs)}
strs:
{chr(10).join(sblock)}
pats:
{db(patdata)}
"""
    return src

# ------------------------------------------------------------------ test BIOS --------------
def test_bios():
    tiles = [solid(0)] + m4_font(1)
    tiledata = [b for t in tiles for b in t]
    strs = [(9, 10, txt("DEN TEST BIOS")), (6, 12, txt("NOT A REAL SEGA BIOS")), (8, 14, txt("STARTING GAME..."))]
    src = f"""
; Den Test BIOS - lets Mega Den test its optional BIOS support without Sega's BIOS.
; Original code, (c) 2026 Quill and Cell LLC.
  org 0
  di
  im 1
  ld sp,0xdff0
  jp start
  defs 0x38-$
  reti
  defs 0x66-$
  retn
start:
  ld hl,vdpregs
  ld b,22
  ld c,0xbf
  otir
  xor a
  out (0xbf),a
  ld a,0x40
  out (0xbf),a
  ld bc,0x4000
clr:
  xor a
  out (0xbe),a
  dec bc
  ld a,b
  or c
  jr nz,clr
  xor a
  out (0xbf),a
  ld a,0xc0
  out (0xbf),a
  ld a,0x10
  out (0xbe),a
  ld a,0x3f
  out (0xbe),a
  xor a
  out (0xbf),a
  ld a,0x40
  out (0xbf),a
  ld hl,tiledata
  ld de,{len(tiledata)}
tl:
  ld a,(hl)
  out (0xbe),a
  inc hl
  dec de
  ld a,d
  or e
  jr nz,tl
  ld hl,strings
  call printall
  ld a,0xc0
  out (0xbf),a
  ld a,0x81
  out (0xbf),a
  ld b,90
wait:
  call waitvbl
  djnz wait
  ; screen off, then hand over to the cartridge from RAM (this ROM disappears)
  ld a,0x80
  out (0xbf),a
  ld a,0x81
  out (0xbf),a
  ld hl,stub
  ld de,0xc700
  ld bc,stubend-stub
  ldir
  jp 0xc700
stub:
  ld a,0xab
  out (0x3e),a
  jp 0
stubend:
{WAIT_POLL}
{COMMON_M4}
vdpregs:
  defb 0x26,0x80, 0x80,0x81, 0xff,0x82, 0xff,0x83, 0xff,0x84, 0xff,0x85, 0xfb,0x86, 0x00,0x87, 0x00,0x88, 0x00,0x89, 0xff,0x8a
hexmap:
{hexmap()}
strings:
{strings_block(strs)}
tiledata:
{db(tiledata)}
"""
    return src

def write(name, data):
    p = os.path.join(OUT, name)
    open(p, "wb").write(bytes(data))
    print("%-22s %6d bytes" % (name, len(data)))

def main():
    lh = sms_header(pad(assemble(lantern_hop(False), "lantern_hop"), 0x8000), 0x4C, 0x7201)
    write("lantern_hop.sms", lh)
    write("lantern_hop.bin", lh)
    td = sms_header(pad(assemble(target_den(), "target_den"), 0x8000), 0x4C, 0x7202)
    write("target_den.sms", td)
    gg = sms_header(pad(assemble(lantern_hop(True), "pocket_lantern"), 0x8000), 0x7C, 0x7203)
    write("pocket_lantern.gg", gg)
    for ext, label in (("sg", "SG-1000"), ("sc", "SC-3000"), ("mv", "MULTIVISION")):
        write("brick_garden." + ext, pad(assemble(brick_garden(label), "brick_garden"), 0x8000))
    write("den_test_bios.sms", pad(assemble(test_bios(), "bios"), 0x2000))

main()
