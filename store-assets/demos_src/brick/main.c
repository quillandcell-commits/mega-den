/* Brick Den: a small brick breaker for Mega Den's store screenshots (CC0) */
#include "md.h"
#include "assets.h"
#define ROWS 7
#define COLS 19
#define TOP 4
static u8 br[ROWS][COLS]; static u16 left;
static s16 bx, by, vx, vy, padx = 144, stuck = 60; static u16 frame, idle, lives = 3, round = 1;
static u32 score;
static s16 chx[8], chy[8], cht[8];
static void draw_brick(u16 r, u16 c) {
    u16 x = 1 + c * 2, y = TOP + r;
    vram_addr(PLANE_A + (y * 64 + x) * 2);
    if (br[r][c]) { VDP_DATA = brick_words[(r % 7) * 2]; VDP_DATA = brick_words[(r % 7) * 2 + 1]; } else { VDP_DATA = 0; VDP_DATA = 0; }
}
static void setup(void) {
    left = 0;
    for (u16 r = 0; r < ROWS; r++) for (u16 c = 0; c < COLS; c++) {
        u8 on = !((r == 3 || r == 5) && (c % 6 == 2 || c % 6 == 3)); br[r][c] = on; left += on; draw_brick(r, c);
    }
}
static void chip(s16 x, s16 y) { for (u16 i = 0; i < 8; i++) if (!cht[i]) { chx[i] = x; chy[i] = y; cht[i] = 20; return; } }
void main(void) {
    vdp_init();
    vram_write(32, tiles, tiles_words); font_load();
    cram_load(0, pal0); cram_load(1, pal1); cram_load(2, pal2); cram_load(3, pal3);
    plane_rect(PLANE_B, 0, 0, 64, 32, mapB, 0);
    for (u16 y = 2; y < 28; y++) { plane_put(PLANE_A, 0, y, wall_words[0]); plane_put(PLANE_A, 39, y, wall_words[0]); }
    for (u16 x = 0; x < 40; x++) plane_put(PLANE_A, x, 2, wall_words[0]);
    setup();
    vdp_reg(18, 0x02);
    vdp_reg(1, 0x74);
    for (;;) {
        u16 pad = pad_read(); frame++;
        if (pad) idle = 0; else if (idle < 1000) idle++;
        if (idle > 90) {
            s16 target = (bx >> 4) - 12 + ((frame >> 6) % 3) * 4 - 4;
            if (vy < 0) target = 144;
            pad = 0;
            if (padx < target - 2) pad = PAD_RIGHT; else if (padx > target + 2) pad = PAD_LEFT;
            if (stuck && stuck < 30) pad |= PAD_A;
        }
        if (pad & PAD_LEFT) padx -= 4; if (pad & PAD_RIGHT) padx += 4;
        if (padx < 8) padx = 8; if (padx > 280) padx = 280;
        if (stuck) { bx = (padx + 12) << 4; by = 192 << 4; if ((pad & (PAD_A | PAD_B | PAD_C)) || --stuck == 0) { stuck = 0; vx = 28; vy = -40; } }
        else {
            bx += vx; s16 x = bx >> 4, y = by >> 4;
            if (x < 8) { bx = 8 << 4; vx = -vx; } if (x > 304) { bx = 304 << 4; vx = -vx; }
            u16 tx = (x + 3) >> 3, ty = (y + 3) >> 3;
            if (ty >= TOP && ty < TOP + ROWS && tx >= 1 && tx <= 38) { u16 c = (tx - 1) >> 1, r = ty - TOP; if (br[r][c]) { br[r][c] = 0; left--; draw_brick(r, c); vx = -vx; bx += vx; score += 10 * (ROWS - r); chip(x, y); } }
            by += vy; x = bx >> 4; y = by >> 4;
            if (y < 24) { by = 24 << 4; vy = -vy; }
            tx = (x + 3) >> 3; ty = (y + 3) >> 3;
            if (ty >= TOP && ty < TOP + ROWS && tx >= 1 && tx <= 38) { u16 c = (tx - 1) >> 1, r = ty - TOP; if (br[r][c]) { br[r][c] = 0; left--; draw_brick(r, c); vy = -vy; by += vy; score += 10 * (ROWS - r); chip(x, y); } }
            if (vy > 0 && y + 7 >= 200 && y < 206 && x + 7 >= padx && x <= padx + 31) {
                s16 off = x + 4 - (padx + 16); vy = -40 - (frame & 3); vx = off * 3; if (vx > 50) vx = 50; if (vx < -50) vx = -50; if (vx > -8 && vx < 8) vx = vx < 0 ? -12 : 12;
            }
            if (y > 230) { stuck = 60; if (--lives == 0) lives = 3; }
            if (left == 0) { setup(); round++; stuck = 60; }
        }
        vdp_wait();
        text(PLANE_W, 1, 1, "SCORE", 3); text_num(PLANE_W, 7, 1, score, 6, 3);
        text(PLANE_W, 16, 1, "ROUND", 3); text_num(PLANE_W, 22, 1, round, 2, 3);
        spr_clear();
        for (u16 i = 0; i < 3; i++) if (i < lives) spr_add(264 + i * 12, 8, SPR_SIZE(1, 1), TILE(LIFE_TILE, 2, 1, 0, 0));
        for (u16 i = 0; i < 8; i++) if (cht[i]) { cht[i]--; chy[i]++; spr_add(chx[i], chy[i], SPR_SIZE(1, 1), TILE(CHIP_TILE + ((frame >> 2) & 1), 3, 1, 0, 0)); }
        spr_add(bx >> 4, by >> 4, SPR_SIZE(1, 1), TILE(BALL_TILE, 2, 1, 0, 0));
        spr_add(padx, 200, SPR_SIZE(4, 1), TILE(PADDLE_TILE, 2, 1, 0, 0));
        spr_flush();
    }
}
