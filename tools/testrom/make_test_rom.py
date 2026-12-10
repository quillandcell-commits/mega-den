#!/usr/bin/env python3
"""
"Den Test Pattern" for Mega Den: a tiny homebrew Mega Drive / Genesis program, written from
scratch for this project and released as CC0 (public domain). It is assembled here by a
minimal 68000 encoder (only the handful of instructions it needs), so no toolchain is required.

What it does (each item is checked by native-tests and the app's instrumented test):
  * valid reset vectors and a standard SEGA header at $100 (TMSS-safe: writes "SEGA" to $A14000)
  * sets up the VDP (H40 320x224, plane A), writes 16 CRAM colours and 15 solid-colour tiles,
    and fills plane A with vertical colour bars        -> non-blank framebuffer
  * starts a PSG square wave (~440 Hz) on channel 0      -> non-silent, valid PCM
  * declares 16 KB of battery SRAM ("RA" at $200001-$203FFF); every frame the A button is
    held, the byte at $200001 is incremented             -> an "in-game save"
  * holding B turns the background (seen through the transparent bars) pure red -> input works
  * counts frames in work RAM at $FF0000 and scrolls plane A by that count (moving picture;
    a RAM cheat on $FF0001 freezes it)

Usage: python3 make_test_rom.py [out.gen]   (default: app/src/main/assets/testrom/den_test_pattern.gen)
"""
import os
import struct
import sys

ROM_SIZE = 0x20000  # 128 KB


class Asm:
    def __init__(self, origin):
        self.origin = origin
        self.code = bytearray()
        self.labels = {}
        self.fixups = []  # (offset, label, kind)

    @property
    def pc(self):
        return self.origin + len(self.code)

    def label(self, name):
        self.labels[name] = self.pc

    def w(self, *words):
        for x in words:
            self.code += struct.pack(">H", x & 0xFFFF)

    def l(self, *longs):
        for x in longs:
            self.code += struct.pack(">I", x & 0xFFFFFFFF)

    # --- instructions (only what the program needs) ---
    def move_w_sr(self, imm):          self.w(0x46FC, imm)                       # move.w #imm,sr
    def move_b_abs_d(self, addr, d):   self.w(0x1039 | (d << 9)); self.l(addr)   # move.b (addr).l,dN
    def move_b_imm_abs(self, imm, a):  self.w(0x13FC, imm & 0xFF); self.l(a)     # move.b #imm,(a).l
    def move_l_imm_abs(self, imm, a):  self.w(0x23FC); self.l(imm, a)           # move.l #imm,(a).l
    def lea_abs(self, addr, an):       self.w(0x41F9 | (an << 9)); self.l(addr)  # lea (addr).l,aN
    def move_w_imm_ind(self, imm, an): self.w(0x30BC | (an << 9), imm)           # move.w #imm,(aN)
    def move_l_imm_ind(self, imm, an): self.w(0x20BC | (an << 9)); self.l(imm)   # move.l #imm,(aN)
    def move_w_ind_d(self, an, d):     self.w(0x3010 | (d << 9) | an)            # move.w (aN),dN
    def move_w_postinc_ind(self, src, dst): self.w(0x3098 | (dst << 9) | src)    # move.w (aS)+,(aD)
    def move_w_abs_ind(self, addr, an): self.w(0x30B9 | (an << 9)); self.l(addr)  # move.w (addr).l,(aN)
    def move_w_imm_d(self, imm, d):    self.w(0x303C | (d << 9), imm)            # move.w #imm,dN
    def andi_b_d(self, imm, d):        self.w(0x0200 | d, imm & 0xFF)            # andi.b #imm,dN
    def btst_d(self, bit, d):          self.w(0x0800 | d, bit)                   # btst #bit,dN
    def addq_b_abs(self, q, a):        self.w(0x5039 | ((q & 7) << 9)); self.l(a)  # addq.b #q,(a).l
    def addq_w_abs(self, q, a):        self.w(0x5079 | ((q & 7) << 9)); self.l(a)  # addq.w #q,(a).l
    def move_b_d_abs(self, d, a):      self.w(0x13C0 | d); self.l(a)             # move.b dN,(a).l
    def nop(self):                     self.w(0x4E71)
    def rte(self):                     self.w(0x4E73)

    def _branch(self, cond, target):
        self.w(0x6000 | (cond << 8))           # 16-bit displacement form (low byte 0)
        self.fixups.append((len(self.code), target, "b16"))
        self.w(0)

    def bra(self, t): self._branch(0x0, t)
    def bne(self, t): self._branch(0x6, t)
    def beq(self, t): self._branch(0x7, t)

    def dbra(self, d, target):
        self.w(0x51C8 | d)
        self.fixups.append((len(self.code), target, "b16"))
        self.w(0)

    def resolve(self):
        for off, name, kind in self.fixups:
            # displacement is relative to the address of the extension word
            disp = self.labels[name] - (self.origin + off)
            assert -32768 <= disp < 32768, name
            self.code[off:off + 2] = struct.pack(">h", disp)


VDP_DATA, VDP_CTRL = 0xC00000, 0xC00004
PSG = 0xC00011
PAD1_DATA, PAD1_CTRL = 0xA10003, 0xA10009
SRAM_BYTE = 0x200001
FRAME_COUNTER = 0xFF0000

# CRAM (format 0000 BBB0 GGG0 RRR0). Palette 0: black + a rainbow (no pure red) + greys
CRAM = [0x000, 0x02E, 0x04E, 0x08E, 0x0EE, 0x0E8, 0x0E0, 0x4E0,
        0xEE0, 0xE80, 0xE00, 0xE08, 0xE0E, 0x80E, 0xEEE, 0x888,
        # palette 1: colour 0 is pure red, used only as the "B held" background
        0x00E] + [0x000] * 15


def build():
    a = Asm(0x200)
    a.label("start")
    a.move_w_sr(0x2700)
    # TMSS: consoles with a version number > 0 need "SEGA" written to $A14000.
    a.move_b_abs_d(0xA10001, 0)
    a.andi_b_d(0x0F, 0)
    a.beq("no_tmss")
    a.move_l_imm_abs(0x53454741, 0xA14000)
    a.label("no_tmss")
    a.lea_abs(VDP_DATA, 0)   # a0 = data port
    a.lea_abs(VDP_CTRL, 1)   # a1 = control port
    for reg in (0x8004,  # mode 1: no H-int
                0x8144,  # mode 2: display on, mode 5 (no V-int: the program polls)
                0x8230,  # plane A name table at $C000
                0x8407,  # plane B name table at $E000
                0x8578,  # sprite table at $F000
                0x8700,  # background = palette 0 colour 0
                0x8B00,  # full-screen scroll
                0x8C81,  # H40 (320 wide), no interlace, no shadow/highlight
                0x8D3F,  # H-scroll table at $FC00
                0x8F02,  # auto-increment 2
                0x9001,  # planes 64x32 cells
                0x9100, 0x9200):  # window off
        a.move_w_imm_ind(reg, 1)
    # CRAM: 32 colours from address 0
    a.move_l_imm_ind(0xC0000000, 1)
    for c in CRAM:
        a.move_w_imm_ind(c, 0)
    # VRAM $0020: tiles 1..15, each a solid block of colour n
    a.move_l_imm_ind(0x40200000, 1)
    for n in range(1, 16):
        for _ in range(8):
            a.move_l_imm_ind(int(("%X" % n) * 8, 16), 0)
    # Plane A ($C000): 32 rows of the same 64-cell row (vertical colour bars)
    a.move_l_imm_ind(0x40000003, 1)
    a.move_w_imm_d(31, 4)
    a.label("row")
    a.lea_abs(0, 2)               # patched below to point at row_data
    lea_row_off = len(a.code) - 4
    a.move_w_imm_d(63, 1)
    a.label("cell")
    a.move_w_postinc_ind(2, 0)
    a.dbra(1, "cell")
    a.dbra(4, "row")
    # PSG channel 0: tone ~440 Hz (3579545 / 32 / 254), volume -4 dB
    a.move_b_imm_abs(0x8E, PSG)
    a.move_b_imm_abs(0x0F, PSG)
    a.move_b_imm_abs(0x92, PSG)
    for ch in (0xBF, 0xDF, 0xFF):  # silence channels 1-3
        a.move_b_imm_abs(ch, PSG)
    # Pad port 1: TH is an output
    a.move_b_imm_abs(0x40, PAD1_CTRL)
    a.move_b_imm_abs(0x40, PAD1_DATA)

    a.label("main")
    a.label("wait_vblank")          # wait for the vertical blank to start...
    a.move_w_ind_d(1, 0)
    a.btst_d(3, 0)
    a.beq("wait_vblank")
    # scroll plane A sideways by the frame counter (H-scroll table at $FC00): the picture moves
    a.move_l_imm_ind(0x7C000003, 1)
    a.move_w_abs_ind(FRAME_COUNTER, 0)
    # read the pad: TH=1 -> C B R L D U, TH=0 -> Start A 0 0 D U (all active low)
    a.move_b_imm_abs(0x40, PAD1_DATA)
    a.nop(); a.nop()
    a.move_b_abs_d(PAD1_DATA, 5)
    a.move_b_imm_abs(0x00, PAD1_DATA)
    a.nop(); a.nop()
    a.move_b_abs_d(PAD1_DATA, 6)
    a.move_b_imm_abs(0x40, PAD1_DATA)
    a.move_b_d_abs(5, 0xFF0002)     # raw pad bytes, for debugging (TH=1 / TH=0)
    a.move_b_d_abs(6, 0xFF0003)
    # A held -> "in-game save": increment the battery-backed byte
    a.btst_d(4, 6)
    a.bne("no_a")
    a.addq_b_abs(1, SRAM_BYTE)
    a.label("no_a")
    # B held -> red background, else black
    a.btst_d(4, 5)
    a.bne("no_b")
    a.move_w_imm_ind(0x8710, 1)     # background = palette 1 colour 0 (pure red)
    a.bra("b_done")
    a.label("no_b")
    a.move_w_imm_ind(0x8700, 1)
    a.label("b_done")
    a.addq_w_abs(1, FRAME_COUNTER)
    a.label("wait_active")          # ...and for it to end, so the loop runs once per frame
    a.move_w_ind_d(1, 0)
    a.btst_d(3, 0)
    a.bne("wait_active")
    a.bra("main")

    a.label("exception")
    a.rte()

    # row data: bars 3 cells wide; tile 0 (transparent: the background shows) every 16th bar
    a.label("row_data")
    row_data_addr = a.pc
    for col in range(64):
        a.w((col // 3) % 16)
    a.resolve()
    a.code[lea_row_off:lea_row_off + 4] = struct.pack(">I", row_data_addr)
    return a


def header_field(text, size):
    b = text.encode("ascii")
    assert len(b) <= size, text
    return b + b" " * (size - len(b))


def make_rom():
    a = build()
    rom = bytearray(ROM_SIZE)
    exception = a.labels["exception"]
    vectors = [0x00FFFE00, a.labels["start"]] + [exception] * 62
    rom[0:0x100] = b"".join(struct.pack(">I", v) for v in vectors)
    h = bytearray()
    h += header_field("SEGA MEGA DRIVE", 16)
    h += header_field("(C)QCLL 2026.DEC", 16)
    h += header_field("DEN TEST PATTERN", 48)
    h += header_field("DEN TEST PATTERN", 48)
    h += header_field("GM DENTEST-00", 14)
    h += b"\x00\x00"                                        # checksum, filled in below
    h += header_field("J6", 16)                             # 3-button pad, 6-button pad
    h += struct.pack(">II", 0, ROM_SIZE - 1)               # ROM range
    h += struct.pack(">II", 0xFF0000, 0xFFFFFF)             # work RAM range
    h += b"RA" + bytes([0xF8, 0x20]) + struct.pack(">II", 0x200001, 0x203FFF)  # battery SRAM, odd bytes
    h += header_field("", 12)                              # modem
    h += header_field("CC0 homebrew test pattern for Mega Den", 40)
    h += header_field("JUE", 16)
    assert len(h) == 0x100, hex(len(h))
    rom[0x100:0x200] = h
    rom[0x200:0x200 + len(a.code)] = a.code
    checksum = sum(struct.unpack(">%dH" % ((ROM_SIZE - 0x200) // 2), bytes(rom[0x200:]))) & 0xFFFF
    rom[0x18E:0x190] = struct.pack(">H", checksum)
    return bytes(rom)


def interleave_smd(rom):
    """The same ROM as a .smd copier dump (512-byte header + interleaved 16 KB blocks), for tests."""
    out = bytearray(512)
    out[0] = len(rom) // 16384
    out[1] = 3
    out[8], out[9] = 0xAA, 0xBB
    for blk in range(0, len(rom), 16384):
        block = rom[blk:blk + 16384]
        odd, even = block[1::2], block[0::2]
        out += odd + even
    return bytes(out)


if __name__ == "__main__":
    here = os.path.dirname(os.path.abspath(__file__))
    out = sys.argv[1] if len(sys.argv) > 1 else os.path.join(here, "..", "..", "app", "src", "main", "assets", "testrom", "den_test_pattern.gen")
    rom = make_rom()
    os.makedirs(os.path.dirname(os.path.abspath(out)), exist_ok=True)
    with open(out, "wb") as f:
        f.write(rom)
    if len(sys.argv) > 2:
        with open(sys.argv[2], "wb") as f:
            f.write(interleave_smd(rom))
    print("wrote %s (%d bytes, checksum %04X)" % (out, len(rom), struct.unpack(">H", rom[0x18E:0x190])[0]))
