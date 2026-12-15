"""Brick Den: graphics drawn in code (CC0)"""
import sys, math, random
sys.path.insert(0, '../common')
import kit
from PIL import Image, ImageDraw
P0 = [(0,0,0), (14,20,40), (20,30,60), (30,44,84), (44,62,110), (64,86,140), (90,116,170), (20,26,50),
      (0,0,0), (0,0,0), (0,0,0), (0,0,0), (0,0,0), (0,0,0), (0,0,0), (8,10,24)]
P1 = [(0,0,0), (20,15,25), (230,60,70), (255,130,120), (250,150,40), (255,210,110), (240,220,60), (255,250,170),
      (60,190,90), (150,240,150), (60,150,230), (150,210,255), (160,90,220), (220,170,255), (120,130,150), (200,210,225)]
P2 = [(0,0,0), (20,20,30), (90,100,120), (150,160,180), (210,220,235), (255,255,255), (240,80,80), (255,170,90),
      (80,200,255), (200,240,255), (0,0,0), (0,0,0), (0,0,0), (0,0,0), (0,0,0), (255,250,230)]
P3 = [(0,0,0), (20,15,25), (255,255,255), (255,240,150), (255,200,60), (120,220,255), (255,120,160), (0,0,0),
      (0,0,0), (0,0,0), (0,0,0), (0,0,0), (0,0,0), (0,0,0), (0,0,0), (255,250,230)]
ts = kit.TileSet(1)
W, H = 512, 256
b = Image.new('P', (W, H), 1); d = ImageDraw.Draw(b)
for y in range(H):
    band = [1, 2, 3, 4, 3, 2][min(5, y // 44)]
    for x in range(W):
        u = (x + y) % 32
        b.putpixel((x, y), band if u < 16 else max(1, band - 1))
for x in range(0, W, 64):
    for y in range(0, H, 64):
        d.ellipse((x + 28, y + 28, x + 36, y + 36), fill=5); d.ellipse((x + 30, y + 30, x + 34, y + 34), fill=6)
mapB, _, _ = ts.add_map(b, 0, blank0=False)
def brick(c1, c2):
    im = Image.new('P', (16, 8), 0); d = ImageDraw.Draw(im)
    d.rectangle((0, 0, 15, 7), fill=1); d.rectangle((0, 0, 14, 6), fill=c1)
    d.line((0, 0, 14, 0), fill=c2); d.line((0, 0, 0, 6), fill=c2); d.point((2, 2), fill=c2); d.point((3, 2), fill=c2)
    return im
brick_words = []
for c1, c2 in [(2, 3), (4, 5), (6, 7), (8, 9), (10, 11), (12, 13), (14, 15)]:
    m, _, _ = ts.add_map(brick(c1, c2), 1, pri=1); brick_words += m
wall = Image.new('P', (8, 8), 14); wd = ImageDraw.Draw(wall); wd.line((0, 0, 7, 0), fill=15); wd.line((0, 4, 7, 4), fill=1); wd.line((3, 0, 3, 4), fill=1); wd.line((7, 4, 7, 7), fill=1)
wall_words, _, _ = ts.add_map(wall, 1, pri=1)
def paddle():
    im = Image.new('P', (32, 8), 0); d = ImageDraw.Draw(im)
    d.rounded_rectangle((0, 0, 31, 7), 3, fill=1); d.rounded_rectangle((1, 1, 30, 6), 2, fill=3)
    d.rectangle((2, 1, 6, 6), fill=6); d.rectangle((25, 1, 29, 6), fill=6); d.line((7, 2, 24, 2), fill=4); d.line((3, 2, 5, 2), fill=7); d.line((26, 2, 28, 2), fill=7)
    return im
paddle_tile = ts.add_sprite(paddle())
ball = Image.new('P', (8, 8), 0); bd = ImageDraw.Draw(ball); bd.ellipse((0, 0, 6, 6), fill=8); bd.ellipse((1, 1, 4, 4), fill=9); bd.point((2, 2), fill=5)
ball_tile = ts.add_sprite(ball)
def chip(f):
    im = Image.new('P', (8, 8), 0); d = ImageDraw.Draw(im)
    pts = [(1, 1), (6, 2), (3, 5), (5, 6)][f:] + [(1, 1), (6, 2), (3, 5), (5, 6)][:f]
    for (x, y) in pts[:3]: d.point((x, y), fill=3); d.point((x + 1, y), fill=4)
    return im
chip_tile = ts.add_sprite(chip(0)); ts.add_sprite(chip(1))
life = Image.new('P', (8, 8), 0); ld = ImageDraw.Draw(life); ld.rounded_rectangle((0, 2, 7, 5), 1, fill=3); ld.rectangle((0, 2, 1, 5), fill=6); ld.rectangle((6, 2, 7, 5), fill=6)
life_tile = ts.add_sprite(life)
out = kit.font_c()
for i, p in enumerate((P0, P1, P2, P3)): out += kit.c_words('pal%d' % i, kit.palette_words(p))
out += kit.c_bytes_as_words('tiles', ts.data()) + kit.c_words('mapB', mapB) + kit.c_words('brick_words', brick_words) + kit.c_words('wall_words', wall_words)
open('assets.c', 'w').write(out)
open('assets.h', 'w').write('''#define PADDLE_TILE %d
#define BALL_TILE %d
#define CHIP_TILE %d
#define LIFE_TILE %d
extern const unsigned short pal0[16], pal1[16], pal2[16], pal3[16], tiles[], tiles_words, mapB[], brick_words[], wall_words[];
''' % (paddle_tile, ball_tile, chip_tile, life_tile))
print('tiles', len(ts.tiles))
