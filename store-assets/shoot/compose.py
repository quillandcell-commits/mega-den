"""Mega Den store screenshots: composes 1080x1920 PNGs from raw captures (adapted from Cartridge Den's)."""
from PIL import Image, ImageDraw, ImageFont, ImageFilter
import os, sys
RAW = sys.argv[1] if len(sys.argv) > 1 else '/mnt/user-data/uploads/AndroidStudioProjects/Mega Drive Emulator/store-assets/screenshots/raw/'
OUT = sys.argv[2] if len(sys.argv) > 2 else '/home/claude/md_shots/out/'
os.makedirs(OUT, exist_ok=True)
W, H = 1080, 1920
FD = '/usr/share/fonts/opentype/inter/'
def font(w, s): return ImageFont.truetype(FD + f'Inter-{w}.otf', s)
# Mega Den brand (ui/theme/Theme.kt): Night #121218, Charcoal #2B2B33, ArcadeRed #FF6B5E, Cream #FFF4E0, chrome blue #9FB7FF
TOP = (18, 18, 24)
BOT = (46, 40, 52)
RED = (255, 107, 94)
BLUE = (159, 183, 255)
WHITE = (255, 244, 224)
DIM = (190, 182, 196)
def background():
    bg = Image.new('RGB', (1, H))
    for y in range(H):
        t = y / (H - 1)
        bg.putpixel((0, y), tuple(int(TOP[i] + (BOT[i] - TOP[i]) * t) for i in range(3)))
    bg = bg.resize((W, H))
    glow = Image.new('L', (W // 4, H // 4), 0)
    ImageDraw.Draw(glow).ellipse((W // 4 * 0.08, H // 4 * 0.3, W // 4 * 0.92, H // 4 * 0.97), fill=80)
    glow = glow.filter(ImageFilter.GaussianBlur(40)).resize((W, H))
    return Image.composite(Image.new('RGB', (W, H), (110, 38, 40)), bg, glow)
def rmask(size, r, ss=3):
    w, h = size
    m = Image.new('L', (w * ss, h * ss), 0)
    ImageDraw.Draw(m).rounded_rectangle((0, 0, w * ss - 1, h * ss - 1), r * ss, fill=255)
    return m.resize(size, Image.LANCZOS)
def fit_line(text, maxw, start=96, weight='ExtraBold'):
    s = start
    while s > 40:
        if font(weight, s).getlength(text) <= maxw: return font(weight, s)
        s -= 2
    return font(weight, s)
def caption(img, l1, l2, y=78, maxw=990):
    d = ImageDraw.Draw(img)
    s = min(fit_line(l1, maxw).size, fit_line(l2, maxw).size); f = font('ExtraBold', s)
    for i, (t, c) in enumerate(((l1, WHITE), (l2, RED))):
        d.text(((W - f.getlength(t)) / 2, y + i * (s * 1.18)), t, font=f, fill=c)
    return y + 2 * s * 1.18
def crop_shot(name, top=105, bottom=63, left=0, right=0):
    im = Image.open(RAW + name).convert('RGB')
    return im.crop((left, top, im.width - right, im.height - bottom))
def phone(img, shot, cx, top, maxh, maxw=None, bezel=18, radius=58):
    sw, sh = shot.size
    h = int(maxh - 2 * bezel); w = round(sw * h / sh)
    if maxw and w + 2 * bezel > maxw:
        w = maxw - 2 * bezel; h = round(sh * w / sw)
    fw, fh = w + 2 * bezel, h + 2 * bezel
    x0 = int(cx - fw / 2); y0 = int(top)
    sh_l = Image.new('L', (W // 4, H // 4), 0)
    ImageDraw.Draw(sh_l).rounded_rectangle(((x0 + 6) / 4, (y0 + 30) / 4, (x0 + fw - 6) / 4, (y0 + fh + 24) / 4), radius / 4, fill=150)
    sh_l = sh_l.filter(ImageFilter.GaussianBlur(9)).resize((W, H))
    img.paste(Image.new('RGB', (W, H), (6, 5, 9)), (0, 0), sh_l)
    img.paste(Image.new('RGB', (fw, fh), (10, 10, 14)), (x0, y0), rmask((fw, fh), radius))
    img.paste(Image.new('RGB', (fw - 4, fh - 4), (74, 66, 80)), (x0 + 2, y0 + 2), rmask((fw - 4, fh - 4), radius - 2))
    img.paste(Image.new('RGB', (fw - 8, fh - 8), (10, 10, 14)), (x0 + 4, y0 + 4), rmask((fw - 8, fh - 8), radius - 4))
    img.paste(shot.resize((w, h), Image.LANCZOS), (x0 + bezel, y0 + bezel), rmask((w, h), max(8, radius - bezel + 4)))
    return (x0 + bezel, y0 + bezel, w / sw, fh)
def ring(img, cx, cy, r, color=RED, width=7):
    ss = 3; r = int(r); pad = r + width + 4
    m = Image.new('L', (pad * 2 * ss, pad * 2 * ss), 0)
    ImageDraw.Draw(m).ellipse(((pad - r) * ss, (pad - r) * ss, (pad + r) * ss, (pad + r) * ss), outline=255, width=width * ss)
    m = m.resize((pad * 2, pad * 2), Image.LANCZOS)
    img.paste(Image.new('RGB', m.size, color), (int(cx - pad), int(cy - pad)), m)
def pill(img, x, y, text, f, fill, fg, padx=30, h=70):
    w = int(f.getlength(text) + 2 * padx)
    img.paste(Image.new('RGB', (w, h), fill), (int(x), int(y)), rmask((w, h), h // 2))
    ImageDraw.Draw(img).text((x + padx, y + h / 2), text, font=f, fill=fg, anchor='lm')
    return w
def feature_shot(n, l1, l2, raw, top=105, bottom=63, marks=()):
    img = background(); cy = caption(img, l1, l2)
    shot = crop_shot(raw, top, bottom)
    ptop = cy + 40
    ox, oy, sc, _ = phone(img, shot, W / 2, ptop, H - ptop - 60)
    for (x, y, r) in marks: ring(img, ox + x * sc, oy + (y - top) * sc, r * sc)
    img.save(OUT + n, 'PNG')
# ---------- 1: hero
def icon(raw, box, size=80, circle=False, round_r=None):
    im = Image.open(RAW + raw).convert('RGB').crop(box)
    w, h = im.size; s = size / max(w, h); im = im.resize((max(1, round(w * s)), max(1, round(h * s))), Image.LANCZOS)
    if circle:
        m = Image.new('L', (im.width * 3, im.height * 3), 0); ImageDraw.Draw(m).ellipse((0, 0, im.width * 3 - 1, im.height * 3 - 1), fill=255)
        return im, m.resize(im.size, Image.LANCZOS)
    return im, rmask(im.size, round_r if round_r is not None else min(im.size) // 4)
def hero():
    img = background()
    cy = caption(img, 'Your 16-bit classics', 'all in one den', y=124)
    shot = crop_shot('l01_home.png', 105, 63)
    ptop = cy + 70; ph = 1130
    phone(img, shot, 40 + 300, ptop, ph, maxw=600)
    feats = [
        (('e01_rewind.png', (325, 1302, 457, 1434)), dict(circle=True), 'Rewind', 'Undo any mistake'),
        (('h02_ff.png', (625, 1302, 757, 1434)), dict(circle=True), 'Fast-forward', '2x or 4x speed'),
        (('c09_states.png', (129, 1206, 450, 1434)), dict(round_r=8), 'Save states', 'Unlimited slots'),
        (('g09_cheats.png', (886, 2150, 1030, 2240)), dict(round_r=0), 'Cheats', 'Saved per game'),
        (('l01_home.png', (89, 1664, 208, 1786)), dict(round_r=22), 'ROM hacks', '.ips .bps .ups'),
        (('h01_comet.png', (560, 1590, 1050, 2015)), dict(round_r=10), '6-button pads', 'and up to 4 players'),
        (('f01_crt.png', (385, 470, 535, 620)), dict(round_r=18), 'CRT look', 'Old-TV scanlines'),
        (('l01_home.png', (592, 1664, 711, 1786)), dict(round_r=22), 'Save sync', 'Your saves, any folder'),
    ]
    x_icon, x_text = 664, 768
    rowh = ph / len(feats)
    d = ImageDraw.Draw(img); ft, fs = font('Bold', 36), font('Medium', 27)
    for i, ((raw, box), kw, t, s) in enumerate(feats):
        yc = ptop + rowh * (i + 0.5)
        ic, m = icon(raw, box, 80, **kw)
        img.paste(ic, (int(x_icon + (80 - ic.width) / 2), int(yc - ic.height / 2)), m)
        d.text((x_text, yc - 4), t, font=ft, fill=WHITE, anchor='ls')
        d.text((x_text, yc + 6), s, font=fs, fill=DIM, anchor='lt')
    fc = font('Bold', 31)
    chips = [('No ads', RED, TOP), ('One-time purchase', BLUE, TOP), ('Your games, your files', (70, 62, 82), WHITE)]
    widths = [fc.getlength(c[0]) + 56 for c in chips]; gap = 18
    x = (W - sum(widths) - gap * 2) / 2; y = ptop + ph + 70
    for (t, bg, fg), w in zip(chips, widths): pill(img, x, y, t, fc, bg, fg, padx=28, h=72); x += w + gap
    line = 'Plays your .md .gen .bin .smd  ·  .zip .7z  ·  CD: .cue .chd .iso'
    fl = fit_line(line, 1000, 34, 'SemiBold')
    d.text((W / 2, y + 72 + 90), line, font=fl, fill=DIM, anchor='mm')
    img.save(OUT + '01_hero.png', 'PNG')
# ---------- 7: CRT (big picture + zoomed detail)
def crt():
    img = background(); cy = caption(img, 'That old TV glow', 'CRT scanlines in one tap')
    game = Image.open(RAW + 'f01_crt.png').convert('RGB').crop((0, 0, 1080, 756))
    ptop = cy + 60
    ox, oy, sc, fh = phone(img, game, W / 2, ptop, 10000, maxw=1000, radius=40)
    # zoomed detail of the scanlines
    zx, zy, zs = 330, 440, 250
    z = game.crop((zx, zy, zx + zs, zy + zs)).resize((560, 560), Image.NEAREST)
    zt = oy + fh + 70
    zo = phone(img, z, W / 2, zt, 600, radius=46)
    ring(img, ox + (zx + zs / 2) * sc, oy + (zy + zs / 2) * sc, zs * sc * 0.72)
    d = ImageDraw.Draw(img); f = font('SemiBold', 34)
    d.text((W / 2, zt + 600 + 50), 'Also: crisp pixels, smooth pixels or an LCD grid', font=f, fill=DIM, anchor='mm')
    img.save(OUT + '07_crt.png', 'PNG')

hero()
feature_shot('02_rewind.png', 'Missed a jump?', 'Just rewind.', 'e01_rewind.png', top=0, bottom=70, marks=[(391, 1368, 96)])
feature_shot('03_save_states.png', 'Save anywhere', 'unlimited save slots', 'c09_states.png', top=105, bottom=63)
feature_shot('04_fast_forward.png', 'Skip the slow parts', '2x or 4x fast-forward', 'h02_ff.png', top=0, bottom=70, marks=[(691, 1368, 96)])
feature_shot('05_cheats.png', 'Cheats built in', 'saved for every game', 'g09_cheats.png', top=105, bottom=63)
feature_shot('06_controls.png', 'Controls your way', '3 or 6 buttons, any layout', 'h01_comet.png', top=0, bottom=70)
crt()
feature_shot('08_rom_hacks.png', 'ROM hacks in one tap', '.ips · .bps · .ups', 'k03_details.png', top=105, bottom=63)
files = sorted(f for f in os.listdir(OUT) if f[0].isdigit())
tw, th = 270, 480
sheet = Image.new('RGB', (4 * tw + 5 * 16, 2 * th + 3 * 16), (230, 230, 236))
for i, f in enumerate(files):
    sheet.paste(Image.open(OUT + f).resize((tw, th), Image.LANCZOS), (16 + (i % 4) * (tw + 16), 16 + (i // 4) * (th + 16)))
sheet.save(os.path.join(os.path.dirname(OUT.rstrip('/')), 'contact_sheet.png'))
print(files)
