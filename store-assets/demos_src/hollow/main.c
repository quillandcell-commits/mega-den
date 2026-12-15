/* Hollow Run: a small side-scrolling platformer for Mega Den's store screenshots (CC0) */
#include "md.h"
#include "assets.h"

static u8 lvl[LW * LH];
static s16 px, py, vx, vy;           /* 1/16 px */
static u8 ground, facing, anim, hurt, hearts;
static s16 camx, drawn;
static u32 score; static u16 coins;
static u16 idle, frame;
static s16 bx[NBEETLES], bdir[NBEETLES], bdead[NBEETLES];
static s16 spx[4], spy[4], spt[4];

static u8 mt_at(s16 x, s16 y) {
    if (x < 0 || x >= LW * 16) return 2;
    if (y < 0 || y >= LH * 16) return 0;
    return lvl[(x >> 4) * LH + (y >> 4)];
}
static u8 solid(s16 x, s16 y) { u8 m = mt_at(x, y); if (x < 0 || x >= LW * 16) return 1; return mt_solid[m]; }

static void draw_col(s16 c) {
    if (c < 0 || c >= LW) return;
    u16 pxl = (c * 2) & 63;
    for (u16 y = 0; y < LH; y++) {
        const u16 *w = mt_words + lvl[c * LH + y] * 4;
        vram_addr(PLANE_A + ((y * 2) * 64 + pxl) * 2); VDP_DATA = w[0]; VDP_DATA = w[1];
        vram_addr(PLANE_A + ((y * 2 + 1) * 64 + pxl) * 2); VDP_DATA = w[2]; VDP_DATA = w[3];
    }
}
static void reset_level(void) {
    memcpy(lvl, level, sizeof lvl);
    px = 40 << 4; py = (ground_y[2] * 16 - 24) << 4; vx = vy = 0; facing = 0; hurt = 0;
    camx = 0; for (s16 c = 0; c < 22; c++) draw_col(c); drawn = 21;
    for (u16 i = 0; i < NBEETLES; i++) { bx[i] = beetle_x[i]; bdir[i] = -1; bdead[i] = 0; }
}
static void spark(s16 x, s16 y) { for (u16 i = 0; i < 4; i++) if (!spt[i]) { spx[i] = x; spy[i] = y; spt[i] = 18; return; } }

static void hud(void) {
    text(PLANE_W, 1, 1, "SCORE", 3); text_num(PLANE_W, 7, 1, score, 6, 3);
    text(PLANE_W, 18, 1, "x", 3); text_num(PLANE_W, 19, 1, coins, 2, 3);
    text(PLANE_W, 34, 1, "1-2", 3);
}

void main(void) {
    vdp_init();
    vram_write(32, tiles, tiles_words); font_load();
    cram_load(0, pal0); cram_load(1, pal1); cram_load(2, pal2); cram_load(3, pal3);
    plane_rect(PLANE_B, 0, 0, 64, 32, mapB, 0);
    vdp_reg(11, 0x03);          /* line scroll */
    vdp_reg(18, 0x02);          /* window: top 16 lines */
    hearts = 3; reset_level(); hud();
    vdp_reg(1, 0x74);
    for (;;) {
        u16 pad = pad_read();
        frame++;
        if (pad) idle = 0; else if (idle < 1000) idle++;
        u8 ai = idle > 90;
        if (ai) {
            pad = PAD_RIGHT;
            s16 fx = (px >> 4) + 20, fy = (py >> 4);
            u8 wall = solid(fx + 8, fy + 12) == 1 || solid(fx + 8, fy + 2) == 1;
            u8 gap = !solid(fx + 14, fy + 30) && !solid(fx + 22, fy + 46) && !solid(fx + 14, fy + 46);
            u8 bug = 0;
            for (u16 i = 0; i < NBEETLES; i++) if (!bdead[i]) { s16 d = bx[i] - (px >> 4); if (d > 4 && d < 44) bug = 1; }
            static u16 hold;
            if (ground && (wall || gap || bug || (rnd() & 255) < 3)) hold = 18;
            if (hold) { hold--; pad |= PAD_C; }
        }
        /* movement */
        s16 tvx = 0;
        if (pad & PAD_RIGHT) { tvx = 34; facing = 0; }
        if (pad & PAD_LEFT) { tvx = -34; facing = 1; }
        if (vx < tvx) vx += 3; else if (vx > tvx) vx -= 3;
        if (vx > -3 && vx < 3 && !tvx) vx = 0;
        static u16 lastpad;
        if ((pad & (PAD_C | PAD_B | PAD_A)) && !(lastpad & (PAD_C | PAD_B | PAD_A)) && ground) { vy = -100; ground = 0; }
        if (!(pad & (PAD_C | PAD_B | PAD_A)) && vy < -40) vy = -40;
        lastpad = pad;
        /* horizontal */
        s16 nx = px + vx, x = nx >> 4, y = py >> 4;
        if (vx > 0 && (solid(x + 18, y + 4) == 1 || solid(x + 18, y + 20) == 1)) { nx = (((x + 18) & ~15) - 19) << 4; vx = 0; }
        if (vx < 0 && (solid(x + 5, y + 4) == 1 || solid(x + 5, y + 20) == 1)) { nx = (((x + 5) | 15) - 4) << 4; vx = 0; }
        px = nx; x = px >> 4;
        /* vertical */
        vy += 6; if (vy > 110) vy = 110;
        s16 ny = py + vy; s16 oy = py >> 4; y = ny >> 4;
        ground = 0;
        if (vy >= 0) {
            s16 feet = y + 24;
            u8 a = solid(x + 7, feet), b = solid(x + 16, feet);
            s16 top = feet & ~15;
            if (a == 1 || b == 1 || ((a == 2 || b == 2) && oy + 24 <= top + 4)) { ny = (top - 24) << 4; vy = 0; ground = 1; }
        } else if (solid(x + 8, y + 3) == 1 || solid(x + 15, y + 3) == 1) { ny = ((y + 3) | 15) - 2; ny <<= 4; vy = 0; }
        py = ny; y = py >> 4;
        /* coins */
        for (s16 cy = y + 6; cy <= y + 18; cy += 12) for (s16 cx = x + 8; cx <= x + 16; cx += 8)
            if (mt_at(cx, cy) == MT_COIN) {
                lvl[(cx >> 4) * LH + (cy >> 4)] = 0; draw_col(cx >> 4);
                score += 10; coins++; spark(cx & ~15, cy & ~15);
            }
        /* fell in a pit / reached the end */
        if (y > 240) { if (--hearts == 0) hearts = 3; reset_level(); }
        if (x > LW * 16 - 60) { score += 500; reset_level(); }
        /* beetles */
        for (u16 i = 0; i < NBEETLES; i++) {
            if (bdead[i]) { if (++bdead[i] > 240) bdead[i] = 0; continue; }
            if ((frame & 1) == 0) bx[i] += bdir[i];
            if (bx[i] < beetle_x[i] - 40 || bx[i] > beetle_x[i] + 24) bdir[i] = -bdir[i];
            s16 by = ground_y[(bx[i] + 8) >> 4] * 16 - 16;
            s16 dx = bx[i] - (x + 4), dy = by - y;
            if (dx > -16 && dx < 12 && dy > 0 && dy < 24) {
                if (vy > 0 && dy > 10) { bdead[i] = 1; vy = -70; score += 100; spark(bx[i], by); }
                else if (!hurt) { hurt = 90; if (--hearts == 0) hearts = 3; vx = facing ? 40 : -40; vy = -50; }
            }
        }
        if (hurt) hurt--;
        /* camera */
        s16 target = x - 120; if (target < 0) target = 0; if (target > LW * 16 - 320) target = LW * 16 - 320;
        camx = target;
        while (drawn < (camx >> 4) + 21) draw_col(++drawn);
        /* animation */
        if (!ground) anim = 4; else if (vx) anim = 1 + ((frame >> 3) % 3); else anim = 0;
        vdp_wait();
        /* scroll: plane A follows the camera, plane B in three parallax bands */
        vram_addr(HSCROLL);
        s16 a = -camx, cl = -(camx >> 3) - (s16)(frame >> 3), mo = -(camx >> 2), hi = -(camx >> 1);
        for (u16 l = 0; l < 224; l++) { VDP_DATA = a; VDP_DATA = l < 104 ? cl : l < 168 ? mo : hi; }
        hud();
        spr_clear();
        for (u16 i = 0; i < 3; i++) spr_add(232 + i * 10, 8, SPR_SIZE(1, 1), TILE(HEART_TILE, 3, 1, 0, 0) - (i >= hearts ? 0 : 0));
        spr_add(17 * 8 - 2, 8, SPR_SIZE(1, 1), TILE(COINICON_TILE, 3, 1, 0, 0));
        for (u16 i = 0; i < 4; i++) if (spt[i]) { spt[i]--; spr_add(spx[i] - camx, spy[i] - 4 - (18 - spt[i]) / 2, SPR_SIZE(2, 2), TILE(SPARK_TILE + ((18 - spt[i]) / 6) * 4, 3, 1, 0, 0)); }
        if (!(hurt & 4)) spr_add(x - camx, y, SPR_SIZE(3, 3), TILE(HERO_TILE + anim * 9, 2, 1, facing, 0));
        for (u16 i = 0; i < NBEETLES; i++) {
            s16 sx = bx[i] - camx; if (sx < -16 || sx > 320) continue;
            s16 by = ground_y[(bx[i] + 8) >> 4] * 16 - 16;
            if (bdead[i]) { if (bdead[i] < 20) spr_add(sx, by + 6, SPR_SIZE(2, 2), TILE(BEETLE_TILE, 3, 1, 0, 1)); continue; }
            spr_add(sx, by, SPR_SIZE(2, 2), TILE(BEETLE_TILE + ((frame >> 4) & 1) * 4, 3, 1, bdir[i] < 0, 0));
        }
        spr_flush();
    }
}
