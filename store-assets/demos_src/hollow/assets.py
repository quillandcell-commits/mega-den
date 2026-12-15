"""Hollow Run: all graphics and the level, drawn in code (CC0)"""
import sys, math, random
sys.path.insert(0, '../common')
import kit
from PIL import Image, ImageDraw
random.seed(11)

# ---------------- palettes
P0 = [(0,0,0), (40,60,140), (60,100,190), (90,150,230), (140,200,250), (190,230,255), (255,255,255),
      (120,110,190), (150,140,210), (90,80,150), (40,110,80), (60,150,90), (90,190,100), (30,80,60), (230,240,255), (20,40,70)]
P1 = [(0,0,0), (30,20,20), (70,45,30), (110,70,40), (150,100,60), (190,140,90), (60,140,50), (100,190,60),
      (150,230,90), (120,120,130), (170,170,180), (210,210,220), (160,100,50), (210,150,80), (250,210,90), (255,250,220)]
P2 = [(0,0,0), (40,25,35), (120,70,60), (170,110,80), (210,160,110), (245,215,170), (255,255,255), (20,20,30),
      (240,130,140), (230,70,60), (150,40,40), (90,60,140), (130,100,200), (255,200,60), (200,140,30), (255,250,230)]
P3 = [(0,0,0), (20,15,25), (120,30,40), (200,50,60), (250,110,90), (60,40,90), (110,80,160), (160,130,220),
      (200,130,20), (250,190,40), (255,240,140), (255,255,255), (30,90,60), (60,160,90), (255,140,40), (255,250,230)]

ts = TS = kit.TileSet(1)

# ---------------- plane B: sky, mountains, clouds, hills (512 x 256, tileable horizontally)
W, H = 512, 256
b = Image.new('P', (W, H), 0); d = ImageDraw.Draw(b)
bands = [(0, 15), (36, 1), (70, 2), (104, 3), (132, 4), (156, 5)]
for i, (y, c) in enumerate(bands):
    d.rectangle((0, y, W, H), fill=c)
# dithered band edges
for i, (y, c) in enumerate(bands[1:]):
    prev = bands[i][1]
    for x in range(0, W, 2):
        b.putpixel((x + (0 if True else 1), y), prev); b.putpixel((x + 1, y + 1), prev)
def tile_poly(pts):  # draw shape at x and x-W for seamless wrap
    for off in (0, -W, W):
        yield [(x + off, y) for x, y in pts]
# far mountains (purple)
pts = [(0, 200)]; x = 0
while x <= W:
    pts.append((x, 118 + int(26 * math.sin(x / 41.0) + 14 * math.sin(x / 13.0 + 1))))
    x += 8
pts += [(W, 200)]
for p in tile_poly(pts): d.polygon(p, fill=8)
for xx in range(0, W):  # snow / shading on peaks
    pass
pts2 = [(0, 210)]; x = 0
while x <= W:
    pts2.append((x, 140 + int(18 * math.sin(x / 29.0 + 2) + 9 * math.sin(x / 9.0))))
    x += 8
pts2 += [(W, 210)]
for p in tile_poly(pts2): d.polygon(p, fill=7)
# clouds
for cx, cy, s in [(60, 50, 1.0), (230, 34, 1.3), (400, 64, 0.9), (330, 92, 0.6), (150, 96, 0.7)]:
    for dx, dy, r in [(-22, 4, 12), (-8, -4, 15), (10, -6, 17), (26, 2, 12), (0, 6, 14)]:
        for off in (0, -W, W):
            x0, y0 = cx + dx * s + off, cy + dy * s
            d.ellipse((x0 - r * s, y0 - r * s, x0 + r * s, y0 + r * s), fill=14)
    for off in (0, -W, W):
        d.rectangle((cx - 30 * s + off, cy + 6 * s, cx + 34 * s + off, cy + 14 * s), fill=14)
        d.line((cx - 28 * s + off, cy + 14 * s, cx + 32 * s + off, cy + 14 * s), fill=5)
# near hills (green) with trees
pts3 = [(0, 256)]; x = 0
while x <= W:
    pts3.append((x, 172 + int(14 * math.sin(x / 37.0) + 6 * math.sin(x / 11.0 + 3))))
    x += 4
pts3 += [(W, 256)]
for p in tile_poly(pts3): d.polygon(p, fill=11)
for x in range(0, W, 2):
    y = 172 + int(14 * math.sin(x / 37.0) + 6 * math.sin(x / 11.0 + 3))
    d.line((x, y, x, y + 1), fill=12)
for tx in range(12, W, 34):
    y = 172 + int(14 * math.sin(tx / 37.0) + 6 * math.sin(tx / 11.0 + 3)) + 4
    h = 18 + (tx * 7) % 14
    for off in (0, -W, W):
        d.polygon([(tx + off, y - h), (tx - 7 + off, y), (tx + 7 + off, y)], fill=13)
        d.polygon([(tx + off, y - h), (tx + off, y), (tx + 7 + off, y)], fill=10)
d.rectangle((0, 200, W, 256), fill=10)
for x in range(0, W, 3):
    d.point((x, 200 + (x * 13) % 40), fill=13)
mapB, bw, bh = ts.add_map(b, 0, blank0=False)

# ---------------- metatiles (16x16) for plane A, palette 1
def mt(fn):
    im = Image.new('P', (16, 16), 0); fn(ImageDraw.Draw(im), im); return im
def dirt(d, im, top=0):
    d.rectangle((0, top, 15, 15), fill=3)
    r = random.Random(5 + top)
    for i in range(10):
        x, y = r.randrange(16), r.randrange(top, 16)
        d.point((x, y), fill=r.choice([2, 4, 2]))
    for i in range(3):
        x, y = r.randrange(1, 14), r.randrange(max(top, 1), 14)
        d.rectangle((x, y, x + 1, y), fill=5); d.point((x, y + 1), fill=2)
def grass(d, im):
    dirt(d, im, 0)
    d.rectangle((0, 0, 15, 4), fill=7)
    for x in range(16):
        h = [5, 6, 4, 7, 5, 6, 5, 4][x % 8]
        d.line((x, 4, x, h), fill=7)
        if x % 3 == 0: d.point((x, h), fill=6)
    d.line((0, 0, 15, 0), fill=8)
    for x in range(0, 16, 4): d.point((x + 1, 1), fill=8)
def stone(d, im):
    d.rectangle((0, 0, 15, 15), fill=10)
    d.line((0, 0, 15, 0), fill=11); d.line((0, 0, 0, 15), fill=11)
    d.line((0, 15, 15, 15), fill=9); d.line((15, 0, 15, 15), fill=9)
    d.line((0, 7, 15, 7), fill=9); d.line((7, 0, 7, 7), fill=9); d.line((3, 8, 3, 15), fill=9); d.line((11, 8, 11, 15), fill=9)
    d.line((0, 8, 15, 8), fill=11)
def wood(d, im):
    d.rectangle((0, 0, 15, 7), fill=13)
    d.line((0, 0, 15, 0), fill=14); d.line((0, 7, 15, 7), fill=12)
    d.line((0, 3, 15, 3), fill=12)
    for x in (1, 14): d.point((x, 1), fill=2); d.point((x, 5), fill=2)
def coin(d, im):
    d.ellipse((3, 2, 12, 13), fill=13); d.ellipse((4, 3, 11, 12), fill=14)
    d.line((7, 4, 7, 11), fill=13); d.line((8, 4, 8, 11), fill=15); d.point((5, 5), fill=15)
def flower(d, im):
    d.line((7, 8, 7, 15), fill=6); d.point((6, 12), fill=7); d.point((8, 11), fill=7)
    for dx, dy in [(-2, 0), (2, 0), (0, -2), (0, 2)]: d.ellipse((7 + dx - 1, 6 + dy - 1, 7 + dx + 1, 6 + dy + 1), fill=15)
    d.point((7, 6), fill=14)
def bush(d, im):
    d.ellipse((0, 6, 9, 16), fill=6); d.ellipse((6, 4, 15, 16), fill=6)
    d.ellipse((2, 8, 7, 13), fill=7); d.ellipse((8, 6, 13, 11), fill=7); d.point((10, 7), fill=8); d.point((4, 9), fill=8)
MT = {'.': None, 'g': mt(grass), 'd': mt(dirt), 's': mt(stone), 'w': mt(wood), 'o': mt(coin), 'f': mt(flower), 'b': mt(bush)}
SOLID = {'g': 1, 'd': 1, 's': 1, 'w': 2}   # 2 = jump-through platform
mt_keys = '.gdswofb'
mt_words = []
for k in mt_keys:
    if MT[k] is None: mt_words += [0, 0, 0, 0]; continue
    m, _, _ = ts.add_map(MT[k], 1, pri=0)
    mt_words += m
# ---------------- level (metatile grid, 14 rows; screen rows 1..13, row 0 under HUD)
LW, LH = 112, 14
grid = [['.'] * LW for _ in range(LH)]
ground = [11] * LW
gaps = set(list(range(22, 25)) + list(range(47, 50)) + list(range(80, 83)))
x = 0; h = 11
for x in range(LW):
    if x in (14, 30, 58, 70, 92): h = max(8, h - 1)
    if x in (20, 40, 64, 76, 100): h = min(11, h + 1)
    ground[x] = h
for x in range(LW):
    if x in gaps: continue
    for y in range(ground[x], LH):
        grid[y][x] = 'g' if y == ground[x] else 'd'
for (x0, x1, y) in [(9, 12, 7), (22, 25, 7), (33, 36, 5), (46, 50, 6), (60, 63, 4), (80, 83, 6), (96, 99, 5)]:
    for xx in range(x0, x1): grid[y][xx] = 'w'
    for xx in range(x0, x1): grid[y - 1][xx] = 'o'
for (x, y, n) in [(17, 0, 2), (41, 0, 1), (66, 0, 3), (88, 0, 2), (106, 0, 2)]:
    gy = ground[x]
    for i in range(n): grid[gy - 1 - i][x] = 's'
for x in range(4, LW, 7):
    if x in gaps or grid[ground[x] - 1][x] != '.': continue
    grid[ground[x] - 1][x] = 'f' if x % 2 else 'b'
for x0 in (26, 52, 72, 102):  # coin arcs over open ground
    for i in range(4):
        y = ground[x0 + i] - 3 - (1 if i in (1, 2) else 0)
        if grid[y][x0 + i] == '.': grid[y][x0 + i] = 'o'
level = [mt_keys.index(grid[y][x]) for x in range(LW) for y in range(LH)]  # column-major
solid = [SOLID.get(k, 0) for k in mt_keys]
beetles = [16, 38, 56, 75, 94, 108]

# ---------------- sprites (palette 2 hero, palette 3 others)
def outline(im, col):
    w, h = im.size; px = im.load(); add = []
    for y in range(h):
        for x in range(w):
            if px[x, y] == 0 and any(0 <= x + dx < w and 0 <= y + dy < h and px[x + dx, y + dy] not in (0, col)
                                     for dx, dy in ((1, 0), (-1, 0), (0, 1), (0, -1))):
                add.append((x, y))
    for p in add: px[p] = col
    return im
def hero(frame):
    im = Image.new('P', (24, 24), 0); d = ImageDraw.Draw(im)
    bob = [0, -1, 0, -1, -2][frame]
    # tail
    d.ellipse((1, 9 + bob, 8, 15 + bob), fill=3); d.ellipse((2, 10 + bob, 6, 13 + bob), fill=4)
    # feet
    feet = [((7, 20), (13, 20)), ((5, 19), (14, 21)), ((8, 21), (12, 19)), ((10, 20), (6, 21)), ((6, 18), (14, 19))][frame]
    for (fx, fy) in feet: d.ellipse((fx, fy, fx + 5, fy + 3), fill=10)
    # body
    d.ellipse((5, 6 + bob, 19, 21 + bob), fill=3)
    d.ellipse((8, 12 + bob, 17, 20 + bob), fill=5)
    # ears
    d.polygon([(9, 8 + bob), (11, 1 + bob), (14, 7 + bob)], fill=3); d.polygon([(11, 4 + bob), (12, 3 + bob), (13, 7 + bob)], fill=8)
    d.polygon([(14, 7 + bob), (17, 1 + bob), (19, 8 + bob)], fill=3); d.polygon([(16, 5 + bob), (17, 3 + bob), (18, 7 + bob)], fill=8)
    # face
    d.ellipse((15, 8 + bob, 22, 15 + bob), fill=4); d.ellipse((19, 10 + bob, 23, 14 + bob), fill=5)
    d.point((22, 11 + bob), fill=7); d.point((23, 11 + bob), fill=7)
    d.rectangle((16, 9 + bob, 17, 11 + bob), fill=7); d.point((16, 9 + bob), fill=6)
    d.point((14, 13 + bob), fill=8); d.point((15, 13 + bob), fill=8)
    # scarf
    d.rectangle((10, 13 + bob, 16, 14 + bob), fill=9); d.polygon([(10, 13 + bob), (6, 16 + bob), (8, 17 + bob), (11, 15 + bob)], fill=9)
    d.point((12, 13 + bob), fill=10)
    return outline(im, 1)
hero_frames = [hero(i) for i in range(5)]   # 0 stand, 1-3 run, 4 jump
hero_tile = ts.add_sprite(hero_frames[0])
for f in hero_frames[1:]: ts.add_sprite(f)
def beetle(frame):
    im = Image.new('P', (16, 16), 0); d = ImageDraw.Draw(im)
    for i, lx in enumerate((4, 8, 12)):
        dx = (1 if (frame + i) % 2 else -1)
        d.line((lx, 11, lx + dx, 14), fill=1)
    d.pieslice((1, 3, 15, 19), 180, 360, fill=3)
    d.line((8, 4, 8, 11), fill=2); d.ellipse((4, 5, 6, 7), fill=4); d.ellipse((10, 6, 11, 7), fill=4)
    d.ellipse((12, 7, 15, 11), fill=5); d.point((14, 8), fill=11)
    d.line((14, 7, 15, 4), fill=1)
    return outline(im, 1)
beetle_tile = ts.add_sprite(beetle(0)); ts.add_sprite(beetle(1))
def spark(f):
    im = Image.new('P', (16, 16), 0); d = ImageDraw.Draw(im)
    r = [3, 5, 7][f]
    for a in range(0, 360, 45):
        x, y = 8 + r * math.cos(math.radians(a)), 8 + r * math.sin(math.radians(a))
        d.point((x, y), fill=10); d.point((x + 1, y), fill=9)
    return im
spark_tile = ts.add_sprite(spark(0)); ts.add_sprite(spark(1)); ts.add_sprite(spark(2))
heart = Image.new('P', (8, 8), 0); hd = ImageDraw.Draw(heart)
hd.ellipse((0, 1, 4, 5), fill=3); hd.ellipse((3, 1, 7, 5), fill=3); hd.polygon([(0, 3), (7, 3), (4, 7)], fill=3); hd.point((2, 2), fill=11)
heart_tile = ts.add_sprite(heart)
coin_s = Image.new('P', (8, 8), 0); cd = ImageDraw.Draw(coin_s); cd.ellipse((0, 0, 7, 7), fill=9); cd.ellipse((1, 1, 6, 6), fill=10); cd.line((3, 2, 3, 5), fill=8)
coinicon_tile = ts.add_sprite(coin_s)

out = kit.font_c()
out += kit.c_words('pal0', kit.palette_words(P0)) + kit.c_words('pal1', kit.palette_words(P1))
out += kit.c_words('pal2', kit.palette_words(P2)) + kit.c_words('pal3', kit.palette_words(P3))
out += kit.c_bytes_as_words('tiles', ts.data())
out += kit.c_words('mapB', mapB)
out += kit.c_words('mt_words', mt_words)
out += 'const unsigned char level[%d] = {%s};\n' % (len(level), ','.join(map(str, level)))
out += 'const unsigned char mt_solid[%d] = {%s};\n' % (len(solid), ','.join(map(str, solid)))
out += 'const unsigned short beetle_x[%d] = {%s};\n' % (len(beetles), ','.join(str(x * 16) for x in beetles))
out += 'const unsigned char ground_y[%d] = {%s};\n' % (LW, ','.join(map(str, ground)))
open('assets.c', 'w').write(out)
open('assets.h', 'w').write('''#define LW %d
#define LH %d
#define HERO_TILE %d
#define BEETLE_TILE %d
#define SPARK_TILE %d
#define HEART_TILE %d
#define COINICON_TILE %d
#define NBEETLES %d
#define MT_COIN %d
extern const unsigned short pal0[16], pal1[16], pal2[16], pal3[16], tiles[], tiles_words, mapB[], mt_words[], beetle_x[];
extern const unsigned char level[], mt_solid[], ground_y[];
''' % (LW, LH, hero_tile, beetle_tile, spark_tile, heart_tile, coinicon_tile, len(beetles), mt_keys.index('o')))
print('tiles', len(ts.tiles))
