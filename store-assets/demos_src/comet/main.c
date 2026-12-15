/* Comet Den: a small side-scrolling shooter for Mega Den's store screenshots (CC0) */
#include "md.h"
#include "assets.h"
#include "sine.inc"
#define NB 16
#define NE 12
#define NO 12
#define NX 10
typedef struct { s16 x, y, dy, on; } Bolt;
typedef struct { s16 x, y, base, t, type, hp, on, fire; } Enemy;
typedef struct { s16 x, y, dx, dy, on; } Orb;
typedef struct { s16 x, y, t; } Boom;
static Bolt bolts[NB]; static Enemy en[NE]; static Orb orbs[NO]; static Boom booms[NX];
static s16 sx = 48, sy = 100, power = 1, lives = 3, inv, cool, speed = 2;
static s16 pux, puy, puon;
static u32 score, hiscore = 50000; static u16 frame, idle, kills, wave;

static u16 pad6(u16 *extra) {
    volatile u8 *d = (volatile u8*)0xA10003;
    u16 p = pad_read();
    *d = 0x00; *d = 0x40; *d = 0x00; *d = 0x40; __asm__ volatile ("nop\n nop");
    u8 x = *d; *d = 0x00; *d = 0x40;
    *extra = (u16)(~x & 0x0F);   /* Z Y X MODE */
    return p;
}
static void boom(s16 x, s16 y) { for (u16 i = 0; i < NX; i++) if (!booms[i].t) { booms[i].x = x; booms[i].y = y; booms[i].t = 24; return; } }
static void spawn_wave(void) {
    s16 base = 40 + (rnd() % 130), type = wave & 1;
    for (u16 i = 0, n = 0; i < NE && n < 5; i++) if (!en[i].on) {
        en[i].on = 1; en[i].x = 330 + n * 26; en[i].base = base; en[i].t = n * 10; en[i].type = type; en[i].hp = type ? 1 : 2;
        en[i].fire = 40 + (rnd() & 63); en[i].y = base; n++;
    }
    wave++;
}
static void fire_orb(s16 x, s16 y) {
    for (u16 i = 0; i < NO; i++) if (!orbs[i].on) {
        s16 dx = sx + 16 - x, dy = sy + 8 - y; s16 ax = dx < 0 ? -dx : dx, ay = dy < 0 ? -dy : dy;
        s16 m = ax > ay ? ax : ay; if (m == 0) m = 1;
        orbs[i].x = x << 4; orbs[i].y = y << 4; orbs[i].dx = dx * 28 / m; orbs[i].dy = dy * 28 / m; orbs[i].on = 1; return;
    }
}
static void hud(void) {
    text(PLANE_W, 1, 1, "SCORE", 3); text_num(PLANE_W, 7, 1, score, 7, 3);
    text(PLANE_W, 16, 1, "HI", 3); text_num(PLANE_W, 19, 1, hiscore, 7, 3);
    text(PLANE_W, 33, 1, "SPD", 3); text_num(PLANE_W, 37, 1, speed, 1, 3);
}
void main(void) {
    vdp_init();
    vram_write(32, tiles, tiles_words); font_load();
    cram_load(0, pal0); cram_load(1, pal1); cram_load(2, pal2); cram_load(3, pal3);
    plane_rect(PLANE_B, 0, 0, 64, 32, mapB, 0);
    plane_rect(PLANE_A, 0, 0, 64, 32, mapA, 0);
    vdp_reg(18, 0x02);
    vdp_reg(1, 0x74);
    u16 lastx = 0;
    for (;;) {
        u16 xyz; u16 pad = pad6(&xyz);
        frame++;
        if (pad || xyz) idle = 0; else if (idle < 1000) idle++;
        if ((xyz & 8) && !(lastx & 8)) speed = 1; if ((xyz & 4) && !(lastx & 4)) speed = 2; if ((xyz & 2) && !(lastx & 2)) speed = 3;
        lastx = xyz;
        if (idle > 90) {   /* attract mode */
            s16 ty = 100, best = 999;
            for (u16 i = 0; i < NE; i++) if (en[i].on && en[i].x > sx && en[i].x < 300) { s16 d = en[i].x - sx; if (d < best) { best = d; ty = en[i].y; } }
            for (u16 i = 0; i < NO; i++) if (orbs[i].on) { s16 ox = orbs[i].x >> 4, oy = orbs[i].y >> 4; if (ox > sx - 8 && ox < sx + 60 && oy > sy - 20 && oy < sy + 28) ty = oy < sy + 8 ? sy + 30 : sy - 30; }
            if (puon) ty = puy;
            pad = PAD_A;
            if (ty > sy + 4) pad |= PAD_DOWN; else if (ty < sy - 4) pad |= PAD_UP;
            s16 tx = 56 + (sine[(frame >> 2) & 63] >> 3);
            if (sx < tx - 2) pad |= PAD_RIGHT; else if (sx > tx + 2) pad |= PAD_LEFT;
        }
        s16 sp = speed + 1;
        if (pad & PAD_UP) sy -= sp; if (pad & PAD_DOWN) sy += sp; if (pad & PAD_LEFT) sx -= sp; if (pad & PAD_RIGHT) sx += sp;
        if (sy < 18) sy = 18; if (sy > 206) sy = 206; if (sx < 4) sx = 4; if (sx > 280) sx = 280;
        if (cool) cool--;
        if ((pad & (PAD_A | PAD_B | PAD_C)) && !cool) {
            cool = 6;
            for (s16 k = 0; k < power; k++) for (u16 i = 0; i < NB; i++) if (!bolts[i].on) {
                bolts[i].on = 1; bolts[i].x = sx + 26; bolts[i].y = sy + 4 + (power == 2 ? (k ? 5 : -5) : 0);
                bolts[i].dy = power == 3 ? (k - 1) : 0; break;
            }
        }
        for (u16 i = 0; i < NB; i++) if (bolts[i].on) { bolts[i].x += 8; bolts[i].y += bolts[i].dy; if (bolts[i].x > 320) bolts[i].on = 0; }
        if ((frame % 80) == 0) spawn_wave();
        for (u16 i = 0; i < NE; i++) if (en[i].on) {
            Enemy *e = &en[i];
            e->x -= (frame & 1) ? 2 : 1; e->t++;
            e->y = e->base + (sine[(e->t * 2) & 63] * (e->type ? 40 : 22) >> 7);
            if (e->x < -20) { e->on = 0; continue; }
            if (--e->fire == 0) { e->fire = 70 + (rnd() & 63); if (e->x < 300) fire_orb(e->x + 4, e->y + 6); }
            for (u16 j = 0; j < NB; j++) if (bolts[j].on) {
                s16 dx = bolts[j].x + 12 - e->x, dy = bolts[j].y + 4 - e->y;
                if (dx > 0 && dx < 18 && dy > 0 && dy < 16) {
                    bolts[j].on = 0;
                    if (--e->hp <= 0) {
                        e->on = 0; boom(e->x, e->y); score += e->type ? 150 : 100; if (score > hiscore) hiscore = score;
                        if (++kills % 12 == 0 && !puon) { puon = 1; pux = e->x; puy = e->y; }
                    }
                    break;
                }
            }
        }
        for (u16 i = 0; i < NO; i++) if (orbs[i].on) {
            orbs[i].x += orbs[i].dx; orbs[i].y += orbs[i].dy;
            s16 ox = orbs[i].x >> 4, oy = orbs[i].y >> 4;
            if (ox < -8 || ox > 320 || oy < 8 || oy > 224) { orbs[i].on = 0; continue; }
            if (!inv && ox > sx + 10 && ox < sx + 22 && oy > sy + 3 && oy < sy + 11) { orbs[i].on = 0; boom(sx + 8, sy); inv = 120; if (--lives == 0) lives = 3; if (power > 1) power--; }
        }
        if (puon) { pux--; if (pux < -16) puon = 0; if (pux > sx - 8 && pux < sx + 28 && puy > sy - 12 && puy < sy + 14) { puon = 0; if (power < 3) power++; score += 500; } }
        if (inv) inv--;
        vdp_wait();
        scroll_h(-(s16)frame, -(s16)(frame >> 2));
        hud();
        spr_clear();
        for (u16 i = 0; i < 3; i++) if (i < lives) spr_add(222 + i * 10, 8, SPR_SIZE(1, 1), TILE(LIFE_TILE, 2, 1, 0, 0));
        for (u16 i = 0; i < NX; i++) if (booms[i].t) { booms[i].t--; booms[i].x--; spr_add(booms[i].x, booms[i].y, SPR_SIZE(2, 2), TILE(BOOM_TILE + ((24 - booms[i].t) / 6) * 4, 3, 1, 0, 0)); }
        for (u16 i = 0; i < NO; i++) if (orbs[i].on) spr_add((orbs[i].x >> 4) - 4, (orbs[i].y >> 4) - 4, SPR_SIZE(1, 1), TILE(ORB_TILE + ((frame >> 2) & 1), 3, 1, 0, 0));
        if (puon) spr_add(pux, puy, SPR_SIZE(2, 2), TILE(POWER_TILE, 3, 1, 0, 0));
        if (!(inv & 4)) spr_add(sx, sy, SPR_SIZE(4, 2), TILE(SHIP_TILE + ((frame >> 2) % 3) * 8, 2, 1, 0, 0));
        for (u16 i = 0; i < NB; i++) if (bolts[i].on) spr_add(bolts[i].x, bolts[i].y, SPR_SIZE(2, 1), TILE(BOLT_TILE, 3, 1, 0, 0));
        for (u16 i = 0; i < NE; i++) if (en[i].on && en[i].x < 320)
            spr_add(en[i].x, en[i].y, SPR_SIZE(2, 2), en[i].type ? TILE(BUG_TILE + ((frame >> 3) & 1) * 4, 3, 1, 0, 0) : TILE(SAUCER_TILE + ((frame >> 3) % 3) * 4, 3, 1, 0, 0));
        spr_flush();
    }
}
