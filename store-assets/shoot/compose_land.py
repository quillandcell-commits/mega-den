"""Mega Den landscape store screenshots (1920x1080) from landscape captures."""
import sys, os
sys.argv = sys.argv[:1]
from compose import background as _bg, rmask, font, ring, RED, WHITE, DIM, TOP
from PIL import Image, ImageDraw, ImageFilter
RAW = '/mnt/user-data/uploads/AndroidStudioProjects/Mega Drive Emulator/store-assets/screenshots/raw/'
OUT = '/home/claude/md_shots/land/'; os.makedirs(OUT, exist_ok=True)
W, H = 1920, 1080
BOT = (46, 40, 52)
def background():
    bg = Image.new('RGB', (1, H))
    for y in range(H):
        t = y / (H - 1); bg.putpixel((0, y), tuple(int(TOP[i] + (BOT[i] - TOP[i]) * t) for i in range(3)))
    bg = bg.resize((W, H))
    glow = Image.new('L', (W // 4, H // 4), 0)
    ImageDraw.Draw(glow).ellipse((W / 4 * 0.1, H / 4 * 0.25, W / 4 * 0.9, H / 4 * 1.05), fill=80)
    glow = glow.filter(ImageFilter.GaussianBlur(30)).resize((W, H))
    return Image.composite(Image.new('RGB', (W, H), (110, 38, 40)), bg, glow)
def shot(n, l1, l2, raw, crop=(0, 0, 0, 0), marks=(), zoom=None):
    img = background(); d = ImageDraw.Draw(img)
    f = font('ExtraBold', 76)
    w1, w2 = f.getlength(l1 + ' '), f.getlength(l2)
    x = (W - w1 - w2) / 2
    d.text((x, 60), l1 + ' ', font=f, fill=WHITE); d.text((x + w1, 60), l2, font=f, fill=RED)
    im = Image.open(RAW + raw).convert('RGB'); l, t, r, b = crop
    im = im.crop((l, t, im.width - r, im.height - b))
    bezel, radius = 18, 56
    maxh, maxw = H - 210 - 50, W - 120
    h = maxh - 2 * bezel; w = round(im.width * h / im.height)
    if w + 2 * bezel > maxw: w = maxw - 2 * bezel; h = round(im.height * w / im.width)
    fw, fh = w + 2 * bezel, h + 2 * bezel; x0, y0 = (W - fw) // 2, 200
    sh = Image.new('L', (W // 4, H // 4), 0)
    ImageDraw.Draw(sh).rounded_rectangle(((x0 + 6) / 4, (y0 + 26) / 4, (x0 + fw - 6) / 4, (y0 + fh + 20) / 4), radius / 4, fill=150)
    img.paste(Image.new('RGB', (W, H), (6, 5, 9)), (0, 0), sh.filter(ImageFilter.GaussianBlur(8)).resize((W, H)))
    img.paste(Image.new('RGB', (fw, fh), (10, 10, 14)), (x0, y0), rmask((fw, fh), radius))
    img.paste(Image.new('RGB', (fw - 4, fh - 4), (74, 66, 80)), (x0 + 2, y0 + 2), rmask((fw - 4, fh - 4), radius - 2))
    img.paste(Image.new('RGB', (fw - 8, fh - 8), (10, 10, 14)), (x0 + 4, y0 + 4), rmask((fw - 8, fh - 8), radius - 4))
    img.paste(im.resize((w, h), Image.LANCZOS), (x0 + bezel, y0 + bezel), rmask((w, h), radius - bezel + 4))
    sc = w / im.width
    for (mx, my, mr) in marks:
        cx, cy, rr = x0 + bezel + (mx - l) * sc, y0 + bezel + (my - t) * sc, mr * sc
        pad = int(rr + 12); m = Image.new('L', (pad * 6, pad * 6), 0)
        ImageDraw.Draw(m).ellipse(((pad - rr) * 3, (pad - rr) * 3, (pad + rr) * 3, (pad + rr) * 3), outline=255, width=21)
        m = m.resize((pad * 2, pad * 2), Image.LANCZOS); img.paste(Image.new('RGB', m.size, RED), (int(cx - pad), int(cy - pad)), m)
    if zoom:
        zx, zy, zs = zoom; Z = 430
        z = im.crop((zx - l, zy - t, zx - l + zs, zy - t + zs)).resize((Z, Z), Image.NEAREST)
        bx, by = x0 + fw - Z - 70, y0 + fh - Z - 40
        img.paste(Image.new('RGB', (Z + 16, Z + 16), (10, 10, 14)), (bx - 8, by - 8), rmask((Z + 16, Z + 16), 30))
        img.paste(Image.new('RGB', (Z + 8, Z + 8), RED), (bx - 4, by - 4), rmask((Z + 8, Z + 8), 26))
        img.paste(z, (bx, by), rmask((Z, Z), 22))
        cx, cy, rr = x0 + bezel + (zx - l + zs / 2) * sc, y0 + bezel + (zy - t + zs / 2) * sc, zs * sc * 0.75
        pad = int(rr + 12); m = Image.new('L', (pad * 6, pad * 6), 0)
        ImageDraw.Draw(m).ellipse(((pad - rr) * 3, (pad - rr) * 3, (pad + rr) * 3, (pad + rr) * 3), outline=255, width=21)
        m = m.resize((pad * 2, pad * 2), Image.LANCZOS); img.paste(Image.new('RGB', m.size, RED), (int(cx - pad), int(cy - pad)), m)
    img.save(OUT + n, 'PNG')
if __name__ == '__main__':
    import json
    for s in json.load(open('/home/claude/md_shots/land_plan.json')):
        shot(s['n'], s['l1'], s['l2'], s['raw'], tuple(s.get('crop', (0, 0, 0, 0))), [tuple(m) for m in s.get('marks', [])], s.get('zoom'))
    files = sorted(os.listdir(OUT)); tw, th = 480, 270
    sheet = Image.new('RGB', (2 * tw + 3 * 16, ((len(files) + 1) // 2) * (th + 16) + 16), (230, 230, 236))
    for i, f in enumerate(files): sheet.paste(Image.open(OUT + f).resize((tw, th), Image.LANCZOS), (16 + (i % 2) * (tw + 16), 16 + (i // 2) * (th + 16)))
    sheet.save('/home/claude/md_shots/contact_sheet_landscape.png'); print(files)
