"""Comet Den: graphics drawn in code (CC0)"""
import sys, math, random
sys.path.insert(0, '../common')
import kit
from PIL import Image, ImageDraw
R = random.Random(3)
P0 = [(0,0,0), (6,6,20), (20,16,50), (50,30,90), (100,50,130), (170,70,150), (230,120,170), (40,90,150),
      (70,150,200), (130,210,230), (220,250,255), (120,120,160), (200,200,230), (255,255,255), (255,200,120), (12,10,32)]
P1 = [(0,0,0), (255,255,255), (180,200,255), (120,140,200), (255,230,150), (90,80,110), (140,120,150), (190,170,190),
      (60,50,80), (0,0,0), (0,0,0), (0,0,0), (0,0,0), (0,0,0), (0,0,0), (0,0,0)]
P2 = [(0,0,0), (20,20,35), (70,80,110), (130,140,170), (190,200,220), (240,245,255), (200,40,60), (250,90,90),
      (40,160,220), (150,230,255), (255,140,30), (255,220,80), (255,255,200), (90,30,50), (60,200,120), (255,250,230)]
P3 = [(0,0,0), (25,15,30), (60,140,70), (110,200,90), (190,240,120), (110,50,150), (170,90,210), (230,160,250),
      (255,120,40), (255,200,60), (255,250,190), (240,60,80), (90,220,255), (230,230,240), (120,120,140), (255,250,230)]
ts = kit.TileSet(1)
# ---- plane B: nebula + planet + dim stars (512x256 tileable)
W, H = 512, 256
b = Image.new('P', (W, H), 1); d = ImageDraw.Draw(b)
def blob(cx, cy, rx, ry, c):
    for off in (0, -W, W): d.ellipse((cx - rx + off, cy - ry, cx + rx + off, cy + ry), fill=c)
for (cx, cy, s) in [(120, 120, 1.0), (380, 60, 0.7), (300, 190, 0.6)]:
    for i in range(26):
        a = R.uniform(0, 6.28); r = R.uniform(0, 60) * s
        blob(cx + r * math.cos(a) * 1.6, cy + r * math.sin(a), R.uniform(14, 30) * s, R.uniform(8, 18) * s, 2)
    for i in range(18):
        a = R.uniform(0, 6.28); r = R.uniform(0, 40) * s
        blob(cx + r * math.cos(a) * 1.6, cy + r * math.sin(a), R.uniform(8, 20) * s, R.uniform(5, 12) * s, 3)
    for i in range(10):
        a = R.uniform(0, 6.28); r = R.uniform(0, 24) * s
        blob(cx + r * math.cos(a) * 1.5, cy + r * math.sin(a), R.uniform(5, 12) * s, R.uniform(3, 8) * s, 4)
    for i in range(4):
        blob(cx + R.uniform(-15, 15) * s, cy + R.uniform(-8, 8) * s, R.uniform(3, 7) * s, R.uniform(2, 4) * s, 5)
# checker-dither the nebula edges
px = b.load()
for y in range(1, H - 1):
    for x in range(W):
        c = px[x, y]; e = px[(x + 1) % W, y]
        if c != e and (x + y) % 2 == 0: px[x, y] = e
# planet
pcx, pcy, pr = 400, 150, 46
d.ellipse((pcx - pr, pcy - pr, pcx + pr, pcy + pr), fill=7)
d.ellipse((pcx - pr + 8, pcy - pr + 4, pcx + pr - 4, pcy + pr - 10), fill=8)
d.ellipse((pcx - pr + 18, pcy - pr + 8, pcx + 8, pcy - 4), fill=9)
for y in range(pcy - pr, pcy + pr, 7):
    for x in range(pcx - pr, pcx + pr):
        if (x - pcx) ** 2 + (y - pcy) ** 2 < pr * pr and px[x, y] in (8, 9) and (x // 3) % 3 == 0: px[x, y] = 7
d.arc((pcx - pr - 26, pcy - 12, pcx + pr + 26, pcy + 16), 200, 340, fill=11, width=2)
d.arc((pcx - pr - 26, pcy - 12, pcx + pr + 26, pcy + 16), 0, 160, fill=12, width=2)
for i in range(140):
    x, y = R.randrange(W), R.randrange(H)
    if px[x, y] in (1, 2): px[x, y] = R.choice([11, 11, 12, 15 if False else 11])
mapB, _, _ = ts.add_map(b, 0, blank0=False)
# ---- plane A: bright near stars (sparse), palette 1
a = Image.new('P', (W, H), 0); pa = a.load()
for i in range(70):
    x, y = R.randrange(2, W - 2), R.randrange(2, H - 2); c = R.choice([1, 2, 3, 4])
    pa[x, y] = c
    if R.random() < 0.3:
        for dx, dy in ((1, 0), (-1, 0), (0, 1), (0, -1)): pa[x + dx, y + dy] = 3
mapA, _, _ = ts.add_map(a, 1, pri=0)
# ---- sprites
def outline(im, col):
    w, h = im.size; p = im.load(); add = []
    for y in range(h):
        for x in range(w):
            if p[x, y] == 0 and any(0 <= x + dx < w and 0 <= y + dy < h and p[x + dx, y + dy] not in (0, col) for dx, dy in ((1, 0), (-1, 0), (0, 1), (0, -1))): add.append((x, y))
    for q in add: p[q] = col
    return im
def ship(f):
    im = Image.new('P', (32, 16), 0); d = ImageDraw.Draw(im)
    fl = [4, 7, 5][f]
    d.polygon([(8 - fl, 8), (9, 5), (9, 11)], fill=10); d.polygon([(9 - fl // 2, 8), (10, 6), (10, 10)], fill=11)
    d.polygon([(9, 3), (24, 6), (30, 8), (24, 10), (9, 13)], fill=3)
    d.polygon([(9, 3), (24, 6), (24, 8), (9, 8)], fill=4)
    d.line((12, 8, 28, 8), fill=2)
    d.polygon([(12, 1), (19, 5), (12, 6)], fill=6); d.polygon([(12, 15), (19, 11), (12, 10)], fill=6)
    d.line((12, 1, 18, 5), fill=7)
    d.ellipse((16, 5, 23, 9), fill=8); d.line((18, 6, 21, 6), fill=9)
    d.point((29, 8), fill=5)
    return outline(im, 1)
ship_tile = ts.add_sprite(ship(0)); ts.add_sprite(ship(1)); ts.add_sprite(ship(2))
def saucer(f):
    im = Image.new('P', (16, 16), 0); d = ImageDraw.Draw(im)
    d.ellipse((1, 6, 15, 12), fill=5); d.ellipse((2, 6, 14, 10), fill=6)
    d.ellipse((5, 2, 11, 9), fill=12); d.point((7, 4), fill=13)
    for i, x in enumerate((3, 7, 11)): d.point((x + 1, 9), fill=[9, 10, 9][(i + f) % 3])
    return outline(im, 1)
saucer_tile = ts.add_sprite(saucer(0)); ts.add_sprite(saucer(1)); ts.add_sprite(saucer(2))
def bug(f):
    im = Image.new('P', (16, 16), 0); d = ImageDraw.Draw(im)
    w = [3, 1][f]
    d.ellipse((2, 4 - w, 9, 8), fill=7); d.ellipse((2, 8, 9, 12 + w), fill=7)
    d.ellipse((4, 4, 14, 12), fill=3); d.ellipse((5, 5, 11, 9), fill=4)
    d.ellipse((1, 6, 6, 10), fill=2); d.point((2, 7), fill=11); d.point((2, 9), fill=11)
    return outline(im, 1)
bug_tile = ts.add_sprite(bug(0)); ts.add_sprite(bug(1))
def bolt():
    im = Image.new('P', (16, 8), 0); d = ImageDraw.Draw(im)
    d.rectangle((0, 3, 13, 4), fill=12); d.line((4, 3, 15, 3), fill=13); d.line((4, 4, 15, 4), fill=13)
    d.point((0, 2), fill=12); d.point((0, 5), fill=12)
    return im
bolt_tile = ts.add_sprite(bolt())
def orb(f):
    im = Image.new('P', (8, 8), 0); d = ImageDraw.Draw(im)
    d.ellipse((1, 1, 6, 6), fill=[11, 8][f]); d.ellipse((2, 2, 5, 5), fill=9); d.point((3, 3), fill=10)
    return im
orb_tile = ts.add_sprite(orb(0)); ts.add_sprite(orb(1))
def boom(f):
    im = Image.new('P', (16, 16), 0); d = ImageDraw.Draw(im); r = [3, 6, 7, 7][f]
    if f < 3:
        d.ellipse((8 - r, 8 - r, 8 + r, 8 + r), fill=8); d.ellipse((8 - r + 2, 8 - r + 2, 8 + r - 2, 8 + r - 2), fill=9)
        if r > 4: d.ellipse((6, 6, 10, 10), fill=10)
    for a in range(0, 360, 60):
        rr = r + 1 + f
        x, y = 8 + rr * math.cos(math.radians(a + f * 20)), 8 + rr * math.sin(math.radians(a + f * 20))
        d.rectangle((x - 1, y - 1, x, y), fill=9 if f < 3 else 14)
    return im
boom_tile = ts.add_sprite(boom(0))
for i in range(1, 4): ts.add_sprite(boom(i))
def power():
    im = Image.new('P', (16, 16), 0); d = ImageDraw.Draw(im)
    d.ellipse((1, 1, 14, 14), fill=12); d.ellipse((3, 3, 12, 12), fill=13); d.ellipse((4, 3, 8, 7), fill=15)
    d.text((5, 3), "P", fill=11)
    return outline(im, 1)
power_tile = ts.add_sprite(power())
life = Image.new('P', (8, 8), 0); ld = ImageDraw.Draw(life)
ld.polygon([(0, 1), (7, 4), (0, 7)], fill=3); ld.line((0, 4, 5, 4), fill=6)
life_tile = ts.add_sprite(life)
out = kit.font_c()
for i, p in enumerate((P0, P1, P2, P3)): out += kit.c_words('pal%d' % i, kit.palette_words(p))
out += kit.c_bytes_as_words('tiles', ts.data()) + kit.c_words('mapB', mapB) + kit.c_words('mapA', mapA)
open('assets.c', 'w').write(out)
open('assets.h', 'w').write('''#define SHIP_TILE %d
#define SAUCER_TILE %d
#define BUG_TILE %d
#define BOLT_TILE %d
#define ORB_TILE %d
#define BOOM_TILE %d
#define POWER_TILE %d
#define LIFE_TILE %d
extern const unsigned short pal0[16], pal1[16], pal2[16], pal3[16], tiles[], tiles_words, mapB[], mapA[];
''' % (ship_tile, saucer_tile, bug_tile, bolt_tile, orb_tile, boom_tile, power_tile, life_tile))
print('tiles', len(ts.tiles))
