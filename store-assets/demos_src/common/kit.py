"""Mega Den demo games: art -> Mega Drive tiles, C emit, ROM header (CC0)"""
from PIL import Image

def md_color(rgb):
    r, g, b = [min(7, max(0, round(c / 255 * 7))) for c in rgb[:3]]
    return (b << 9) | (g << 5) | (r << 1)

def md_rgb(rgb):
    """The colour the console will really show (for previews)."""
    return tuple(min(7, max(0, round(c / 255 * 7))) * 36 for c in rgb[:3])

def tile_bytes(px):  # px: 64 palette indices
    out = []
    for r in range(8):
        row = px[r * 8:(r + 1) * 8]
        for i in range(0, 8, 2):
            out.append(((row[i] & 15) << 4) | (row[i + 1] & 15))
    return bytes(out)

def tile_px(img, tx, ty):
    return [img.getpixel((tx * 8 + x, ty * 8 + y)) for y in range(8) for x in range(8)]

class TileSet:
    def __init__(self, base):
        self.base = base; self.tiles = []; self.index = {}
    def add(self, px, dedupe=True):
        b = tile_bytes(px)
        if dedupe:
            if b in self.index: return self.index[b], 0, 0
            hf = tile_bytes([px[y * 8 + 7 - x] for y in range(8) for x in range(8)])
            if hf in self.index: return self.index[hf], 1, 0
            vf = tile_bytes([px[(7 - y) * 8 + x] for y in range(8) for x in range(8)])
            if vf in self.index: return self.index[vf], 0, 1
        i = self.base + len(self.tiles); self.tiles.append(b); self.index.setdefault(b, i)
        return i, 0, 0
    def add_map(self, img, pal, pri=0, blank0=True):
        """Cut a 'P' image (indices 0..15) into tiles; returns map words (w*h)."""
        w, h = img.width // 8, img.height // 8; m = []
        for ty in range(h):
            for tx in range(w):
                px = tile_px(img, tx, ty)
                if blank0 and not any(px): m.append(0); continue
                i, hf, vf = self.add(px)
                m.append(i | (pal << 13) | (pri << 15) | (hf << 11) | (vf << 12))
        return m, w, h
    def add_sprite(self, img):
        """Sprite tiles column-major (MD order). Returns first tile index."""
        w, h = img.width // 8, img.height // 8; first = self.base + len(self.tiles)
        for tx in range(w):
            for ty in range(h):
                b = tile_bytes(tile_px(img, tx, ty)); self.tiles.append(b)
        return first
    def data(self): return b''.join(self.tiles)

def c_words(name, words):
    s = 'const unsigned short %s[%d] = {\n' % (name, len(words))
    for i in range(0, len(words), 16):
        s += '  ' + ','.join('0x%04X' % (w & 0xFFFF) for w in words[i:i + 16]) + ',\n'
    return s + '};\n'

def c_bytes_as_words(name, data):
    if len(data) % 2: data += b'\0'
    return c_words(name, [(data[i] << 8) | data[i + 1] for i in range(0, len(data), 2)]) + \
        'const unsigned short %s_words = %d;\n' % (name, len(data) // 2)

def palette_words(cols):
    cols = list(cols) + [(0, 0, 0)] * (16 - len(cols))
    return [md_color(c) for c in cols]

# ---------------------------------------------------------------- 5x7 font
FONT = {
 '0': ["01110","10001","10011","10101","11001","10001","01110"],
 '1': ["00100","01100","00100","00100","00100","00100","01110"],
 '2': ["01110","10001","00001","00110","01000","10000","11111"],
 '3': ["11110","00001","00001","01110","00001","00001","11110"],
 '4': ["00010","00110","01010","10010","11111","00010","00010"],
 '5': ["11111","10000","11110","00001","00001","10001","01110"],
 '6': ["00110","01000","10000","11110","10001","10001","01110"],
 '7': ["11111","00001","00010","00100","01000","01000","01000"],
 '8': ["01110","10001","10001","01110","10001","10001","01110"],
 '9': ["01110","10001","10001","01111","00001","00010","01100"],
 'A': ["01110","10001","10001","11111","10001","10001","10001"],
 'B': ["11110","10001","10001","11110","10001","10001","11110"],
 'C': ["01110","10001","10000","10000","10000","10001","01110"],
 'D': ["11100","10010","10001","10001","10001","10010","11100"],
 'E': ["11111","10000","10000","11110","10000","10000","11111"],
 'F': ["11111","10000","10000","11110","10000","10000","10000"],
 'G': ["01110","10001","10000","10111","10001","10001","01111"],
 'H': ["10001","10001","10001","11111","10001","10001","10001"],
 'I': ["01110","00100","00100","00100","00100","00100","01110"],
 'J': ["00111","00010","00010","00010","00010","10010","01100"],
 'K': ["10001","10010","10100","11000","10100","10010","10001"],
 'L': ["10000","10000","10000","10000","10000","10000","11111"],
 'M': ["10001","11011","10101","10101","10001","10001","10001"],
 'N': ["10001","10001","11001","10101","10011","10001","10001"],
 'O': ["01110","10001","10001","10001","10001","10001","01110"],
 'P': ["11110","10001","10001","11110","10000","10000","10000"],
 'Q': ["01110","10001","10001","10001","10101","10010","01101"],
 'R': ["11110","10001","10001","11110","10100","10010","10001"],
 'S': ["01111","10000","10000","01110","00001","00001","11110"],
 'T': ["11111","00100","00100","00100","00100","00100","00100"],
 'U': ["10001","10001","10001","10001","10001","10001","01110"],
 'V': ["10001","10001","10001","10001","10001","01010","00100"],
 'W': ["10001","10001","10001","10101","10101","10101","01010"],
 'X': ["10001","10001","01010","00100","01010","10001","10001"],
 'Y': ["10001","10001","01010","00100","00100","00100","00100"],
 'Z': ["11111","00001","00010","00100","01000","10000","11111"],
 ':': ["00000","00100","00100","00000","00100","00100","00000"],
 '!': ["00100","00100","00100","00100","00100","00000","00100"],
 '-': ["00000","00000","00000","11111","00000","00000","00000"],
 '.': ["00000","00000","00000","00000","00000","01100","01100"],
 'x': ["00000","00000","10001","01010","00100","01010","10001"],
}
FONT_ORDER = '0123456789ABCDEFGHIJKLMNOPQRSTUVWXYZ:!-.x'

def font_c(fg=15, shadow=1):
    """Font tiles: index 0 blank, then FONT_ORDER. Glyph in colour fg with a drop shadow."""
    tiles = [bytes(32)]
    for ch in FONT_ORDER:
        g = FONT[ch]; px = [0] * 64
        for y in range(7):
            for x in range(5):
                if g[y][x] == '1':
                    if x + 2 < 8 and y + 1 < 8 and px[(y + 1) * 8 + x + 2] == 0: px[(y + 1) * 8 + x + 2] = shadow
        for y in range(7):
            for x in range(5):
                if g[y][x] == '1': px[y * 8 + x + 1] = fg
        tiles.append(tile_bytes(px))
    return c_bytes_as_words('font_tiles', b''.join(tiles)).replace('font_tiles_words', 'font_tile_words')

# ---------------------------------------------------------------- ROM header
def fix_header(path, title, serial, io='J', sram=None):
    rom = bytearray(open(path, 'rb').read())
    while len(rom) % 0x20000: rom += b'\xff'
    def put(off, s, n): rom[off:off + n] = s.encode('ascii').ljust(n)[:n]
    put(0x100, 'SEGA MEGA DRIVE', 16)
    put(0x110, '(C)QCLL 2026.DEC', 16)
    put(0x120, title.upper(), 48); put(0x150, title.upper(), 48)
    put(0x180, 'GM %s-00' % serial, 14)
    put(0x190, io, 16)
    rom[0x1A0:0x1A8] = (0).to_bytes(4, 'big') + (len(rom) - 1).to_bytes(4, 'big')
    rom[0x1A8:0x1B0] = (0xFF0000).to_bytes(4, 'big') + (0xFFFFFF).to_bytes(4, 'big')
    if sram:
        rom[0x1B0:0x1BC] = b'RA\xf8\x20' + sram[0].to_bytes(4, 'big') + sram[1].to_bytes(4, 'big')
    else:
        put(0x1B0, '', 12)
    put(0x1BC, '', 12)
    put(0x1C8, 'MEGA DEN DEMO GAME - CC0 PUBLIC DOMAIN', 40)
    put(0x1F0, 'JUE', 16)
    s = 0
    for i in range(0x200, len(rom), 2): s = (s + (rom[i] << 8 | rom[i + 1])) & 0xFFFF
    rom[0x18E:0x190] = s.to_bytes(2, 'big')
    open(path, 'wb').write(rom)
