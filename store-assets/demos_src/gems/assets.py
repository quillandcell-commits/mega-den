"""Gem Burrow: graphics drawn in code (CC0)"""
import sys, math, random
sys.path.insert(0, '../common')
import kit
from PIL import Image, ImageDraw
R = random.Random(9)
P0 = [(0,0,0), (25,15,20), (45,28,30), (65,40,40), (90,58,50), (120,80,60), (150,105,75), (60,40,80),
      (90,60,130), (130,90,180), (180,140,230), (40,90,100), (60,140,140), (110,200,190), (200,250,240), (15,10,15)]
P1 = [(0,0,0), (20,15,25), (200,30,50), (250,90,100), (40,150,60), (120,220,100), (40,80,200), (110,170,255),
      (230,170,20), (255,230,100), (140,50,190), (210,130,255), (200,200,215), (255,255,255), (80,60,70), (130,100,90)]
P2 = [(0,0,0), (30,20,25), (90,60,50), (140,100,70), (190,150,110), (240,210,170), (255,255,255), (20,20,30),
      (240,130,140), (60,50,60), (110,95,110), (160,145,160), (200,190,205), (255,200,60), (250,90,80), (255,250,230)]
P3 = [(0,0,0), (20,15,25), (255,255,255), (255,240,150), (255,200,60), (120,220,255), (255,120,160), (60,40,60),
      (100,80,100), (150,130,150), (200,180,200), (240,90,90), (90,200,110), (0,0,0), (0,0,0), (255,250,230)]
ts = kit.TileSet(1)
W, H = 512, 256
tex = Image.new('P', (128, 128), 2); td = ImageDraw.Draw(tex)
for i in range(60):
    x, y = R.randrange(128), R.randrange(128); r = R.randrange(3, 10)
    for ox in (-128, 0, 128):
        for oy in (-128, 0, 128):
            td.ellipse((x - r + ox, y - r * 0.7 + oy, x + r + ox, y + r * 0.7 + oy), fill=R.choice([1, 3, 3]) if False else [1, 3, 3, 4][i % 4])
            td.arc((x - r + ox, y - r * 0.7 + oy, x + r + ox, y + r * 0.7 + oy), 200, 330, fill=5)
b = Image.new('P', (W, H), 2)
for ty in range(0, H, 128):
    for tx in range(0, W, 128): b.paste(tex, (tx, ty))
d = ImageDraw.Draw(b); px = b.load()
for i in range(12):
    x, y = R.randrange(10, W - 10), R.randrange(30, H - 10); s = R.randrange(6, 12)
    c1, c2, c3 = R.choice([(8, 9, 10), (11, 12, 13)])
    d.polygon([(x, y - s * 2), (x - s // 2, y), (x + s // 2, y)], fill=c2)
    d.polygon([(x, y - s * 2), (x, y), (x + s // 2, y)], fill=c1)
    d.line((x - 1, y - s * 2 + 3, x - 1, y - 3), fill=c3)
mapB, _, _ = ts.add_map(b, 0, blank0=False)
def gem(k):
    im = Image.new('P', (16, 16), 0); d = ImageDraw.Draw(im)
    if k == 0:   # ruby circle
        d.ellipse((1, 1, 14, 14), fill=1); d.ellipse((2, 2, 13, 13), fill=2); d.ellipse((4, 3, 10, 8), fill=3); d.point((5, 4), fill=13)
    elif k == 1:  # emerald square
        d.rectangle((2, 2, 13, 13), fill=1); d.rectangle((3, 3, 12, 12), fill=4); d.polygon([(3, 3), (12, 3), (9, 6), (6, 6)], fill=5); d.rectangle((6, 6, 9, 9), fill=5); d.point((4, 4), fill=13)
    elif k == 2:  # sapphire diamond
        d.polygon([(8, 0), (15, 8), (8, 15), (1, 8)], fill=1); d.polygon([(8, 2), (13, 8), (8, 13), (3, 8)], fill=6); d.polygon([(8, 2), (8, 8), (3, 8)], fill=7); d.point((6, 5), fill=13)
    elif k == 3:  # topaz triangle
        d.polygon([(8, 1), (15, 14), (1, 14)], fill=1); d.polygon([(8, 3), (13, 13), (3, 13)], fill=8); d.polygon([(8, 3), (8, 13), (3, 13)], fill=9); d.point((7, 6), fill=13)
    elif k == 4:  # amethyst hexagon
        d.polygon([(4, 1), (11, 1), (15, 8), (11, 14), (4, 14), (0, 8)], fill=1); d.polygon([(5, 2), (10, 2), (13, 8), (10, 13), (5, 13), (2, 8)], fill=10); d.polygon([(5, 2), (10, 2), (8, 8), (2, 8)], fill=11); d.point((5, 4), fill=13)
    else:         # pearl
        d.ellipse((2, 2, 13, 13), fill=1); d.ellipse((3, 3, 12, 12), fill=12); d.ellipse((4, 4, 9, 9), fill=13); d.point((10, 10), fill=15)
    return im
gem_words = []
for k in range(6):
    m, _, _ = ts.add_map(gem(k), 1, pri=1); gem_words += m
cell = Image.new('P', (16, 16), 0); cdd = ImageDraw.Draw(cell)   # board cell backdrop (pal 1)
cdd.rectangle((0, 0, 15, 15), fill=14); cdd.rectangle((1, 1, 15, 15), fill=1)
cell2 = Image.new('P', (16, 16), 0); c2 = ImageDraw.Draw(cell2); c2.rectangle((0, 0, 15, 15), fill=1); c2.rectangle((1, 1, 15, 15), fill=14); 
cell_words, _, _ = ts.add_map(cell, 1, blank0=False)
cell2_words, _, _ = ts.add_map(cell2, 1, blank0=False)
# frame pieces (pal 1): 8x8 border tiles
fr = Image.new('P', (24, 24), 0); fd = ImageDraw.Draw(fr)
fd.rectangle((0, 0, 23, 23), fill=15); fd.rectangle((2, 2, 21, 21), fill=9); fd.rectangle((4, 4, 19, 19), fill=8); fd.rectangle((6, 6, 17, 17), fill=1)
frame_words, _, _ = ts.add_map(fr, 1, blank0=False)
# panel background (pal 2) 8x8
pn = Image.new('P', (8, 8), 9); pd = ImageDraw.Draw(pn); pd.point((3, 3), fill=10)
panel_words, _, _ = ts.add_map(pn, 2, blank0=False)
def outline(im, col):
    w, h = im.size; p = im.load(); add = []
    for y in range(h):
        for x in range(w):
            if p[x, y] == 0 and any(0 <= x + dx < w and 0 <= y + dy < h and p[x + dx, y + dy] not in (0, col) for dx, dy in ((1, 0), (-1, 0), (0, 1), (0, -1))): add.append((x, y))
    for q in add: p[q] = col
    return im
def mole(f):
    im = Image.new('P', (32, 32), 0); d = ImageDraw.Draw(im)
    d.ellipse((4, 6, 28, 31), fill=2); d.ellipse((8, 14, 24, 31), fill=3)
    d.ellipse((6, 3, 26, 22), fill=2)
    d.ellipse((11, 13, 21, 21), fill=4); d.ellipse((14, 12, 18, 15), fill=8)
    if f == 0: d.rectangle((10, 9, 12, 11), fill=7); d.rectangle((20, 9, 22, 11), fill=7); d.point((10, 9), fill=6); d.point((20, 9), fill=6)
    else: d.line((9, 10, 13, 10), fill=7); d.line((19, 10, 23, 10), fill=7)
    d.ellipse((2, 22, 9, 28), fill=4); d.ellipse((23, 22, 30, 28), fill=4)
    d.polygon([(8, 4), (16, -2), (24, 4)], fill=13); d.rectangle((9, 3, 23, 5), fill=13); d.ellipse((14, 0, 18, 4), fill=6)
    return outline(im, 1)
mole_tile = ts.add_sprite(mole(0)); ts.add_sprite(mole(1))
def cursor(f):
    im = Image.new('P', (24, 24), 0); d = ImageDraw.Draw(im); o = f
    for (x, y, dx, dy) in [(o, o, 1, 1), (23 - o, o, -1, 1), (o, 23 - o, 1, -1), (23 - o, 23 - o, -1, -1)]:
        d.line((x, y, x + 6 * dx, y), fill=2); d.line((x, y, x, y + 6 * dy), fill=2)
        d.line((x + dx, y + dy, x + 6 * dx, y + dy), fill=4); d.line((x + dx, y + dy, x + dx, y + 6 * dy), fill=4)
    return im
cursor_tile = ts.add_sprite(cursor(0)); ts.add_sprite(cursor(1))
def star(f):
    im = Image.new('P', (16, 16), 0); d = ImageDraw.Draw(im); r = [2, 5, 7][f]
    d.line((8 - r, 8, 8 + r, 8), fill=3); d.line((8, 8 - r, 8, 8 + r), fill=3)
    d.line((8 - r // 2, 8 - r // 2, 8 + r // 2, 8 + r // 2), fill=2); d.line((8 - r // 2, 8 + r // 2, 8 + r // 2, 8 - r // 2), fill=2)
    d.point((8, 8), fill=2)
    return im
star_tile = ts.add_sprite(star(0)); ts.add_sprite(star(1)); ts.add_sprite(star(2))
bar = Image.new('P', (8, 8), 0); bd = ImageDraw.Draw(bar); bd.rectangle((0, 1, 7, 6), fill=12); bd.line((0, 2, 7, 2), fill=2)
bar_tile = ts.add_sprite(bar)
out = kit.font_c()
for i, p in enumerate((P0, P1, P2, P3)): out += kit.c_words('pal%d' % i, kit.palette_words(p))
out += kit.c_bytes_as_words('tiles', ts.data()) + kit.c_words('mapB', mapB) + kit.c_words('gem_words', gem_words)
out += kit.c_words('cell_words', cell_words + cell2_words) + kit.c_words('frame_words', frame_words) + kit.c_words('panel_words', panel_words)
open('assets.c', 'w').write(out)
open('assets.h', 'w').write('''#define MOLE_TILE %d
#define CURSOR_TILE %d
#define STAR_TILE %d
#define BAR_TILE %d
extern const unsigned short pal0[16], pal1[16], pal2[16], pal3[16], tiles[], tiles_words, mapB[], gem_words[], cell_words[], frame_words[], panel_words[];
''' % (mole_tile, cursor_tile, star_tile, bar_tile))
print('tiles', len(ts.tiles))
