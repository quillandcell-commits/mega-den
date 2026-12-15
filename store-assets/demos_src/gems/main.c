/* Gem Burrow: a small match-3 puzzle for Mega Den's store screenshots (CC0) */
#include "md.h"
#include "assets.h"
#define BX 3
#define BY 6
static u8 g[8][8], mark[8][8];
static s16 cx = 3, cy = 3, tx = 3, ty = 3, ccx, ccy;
static u32 score; static u16 level = 3, moves = 24, frame, idle, combo, state, timer, best;
static s16 sel = -1;
static s16 stx[12], sty[12], stt[12];

static void draw_cell(u16 c, u16 r) {
    u16 x = BX + c * 2, y = BY + r * 2;
    if (g[r][c] > 5) { vram_addr(PLANE_A + (y * 64 + x) * 2); VDP_DATA = 0; VDP_DATA = 0; vram_addr(PLANE_A + ((y + 1) * 64 + x) * 2); VDP_DATA = 0; VDP_DATA = 0; return; }
    plane_rect(PLANE_A, x, y, 2, 2, gem_words + g[r][c] * 4, 0);
}
static void draw_board(void) { for (u16 r = 0; r < 8; r++) for (u16 c = 0; c < 8; c++) draw_cell(c, r); }
static u16 find(void) {
    u16 n = 0;
    memset(mark, 0, sizeof mark);
    for (u16 r = 0; r < 8; r++) for (u16 c = 0; c < 6; c++) { u8 k = g[r][c]; if (k < 6 && g[r][c + 1] == k && g[r][c + 2] == k) mark[r][c] = mark[r][c + 1] = mark[r][c + 2] = 1; }
    for (u16 c = 0; c < 8; c++) for (u16 r = 0; r < 6; r++) { u8 k = g[r][c]; if (k < 6 && g[r + 1][c] == k && g[r + 2][c] == k) mark[r][c] = mark[r + 1][c] = mark[r + 2][c] = 1; }
    for (u16 r = 0; r < 8; r++) for (u16 c = 0; c < 8; c++) n += mark[r][c];
    return n;
}
static void fill(void) {
    for (u16 r = 0; r < 8; r++) for (u16 c = 0; c < 8; c++) g[r][c] = rnd() % 6;
    while (find()) for (u16 r = 0; r < 8; r++) for (u16 c = 0; c < 8; c++) if (mark[r][c]) g[r][c] = rnd() % 6;
}
static void swap(s16 c1, s16 r1, s16 c2, s16 r2) { u8 t = g[r1][c1]; g[r1][c1] = g[r2][c2]; g[r2][c2] = t; }
static s16 swc, swr, swd;   /* chosen swap: cell + direction 0 right 1 down */
static u16 choose(void) {
    u16 start = rnd() & 63;
    for (u16 i = 0; i < 128; i++) {
        u16 k = (start + i) & 127, cell = k >> 1, dir = k & 1, c = cell & 7, r = cell >> 3;
        s16 c2 = c + (dir ? 0 : 1), r2 = r + (dir ? 1 : 0);
        if (c2 > 7 || r2 > 7) continue;
        swap(c, r, c2, r2); u16 n = find(); swap(c, r, c2, r2);
        if (n) { swc = c; swr = r; swd = dir; return 1; }
    }
    return 0;
}
static void star(s16 x, s16 y) { for (u16 i = 0; i < 12; i++) if (!stt[i]) { stx[i] = x; sty[i] = y; stt[i] = 18; return; } }
static void panel(void) {
    text(PLANE_A, 23, 3, "GEM BURROW", 3);
    text(PLANE_A, 23, 7, "SCORE", 3); text_num(PLANE_A, 23, 8, score, 7, 3);
    text(PLANE_A, 23, 11, "LEVEL", 3); text_num(PLANE_A, 29, 11, level, 2, 3);
    text(PLANE_A, 23, 13, "MOVES", 3); text_num(PLANE_A, 29, 13, moves, 2, 3);
    text(PLANE_A, 23, 15, "GOAL", 3);
    text(PLANE_A, 23, 20, "COMBO", 3); text_num(PLANE_A, 29, 20, best, 1, 3); text(PLANE_A, 30, 20, "x", 3);
}
void main(void) {
    vdp_init();
    vram_write(32, tiles, tiles_words); font_load();
    cram_load(0, pal0); cram_load(1, pal1); cram_load(2, pal2); cram_load(3, pal3);
    plane_rect(PLANE_B, 0, 0, 64, 32, mapB, 0);
    /* board frame + cell backdrop on plane B */
    for (u16 y = BY - 1; y <= BY + 16; y++) for (u16 x = BX - 1; x <= BX + 16; x++) {
        u16 fx = x == BX - 1 ? 0 : x == BX + 16 ? 2 : 1, fy = y == BY - 1 ? 0 : y == BY + 16 ? 2 : 1;
        if (fx == 1 && fy == 1) { u16 c = (x - BX) >> 1, r = (y - BY) >> 1, alt = (c + r) & 1; plane_put(PLANE_B, x, y, cell_words[alt * 4 + ((y - BY) & 1) * 2 + ((x - BX) & 1)]); }
        else plane_put(PLANE_B, x, y, frame_words[fy * 3 + fx]);
    }
    for (u16 y = 1; y <= 24; y++) for (u16 x = 21; x <= 38; x++) {
        u16 fx = x == 21 ? 0 : x == 38 ? 2 : 1, fy = y == 1 ? 0 : y == 24 ? 2 : 1;
        plane_put(PLANE_B, x, y, fx == 1 && fy == 1 ? panel_words[0] : frame_words[fy * 3 + fx]);
    }
    fill(); draw_board(); panel();
    vdp_reg(1, 0x74);
    u16 last = 0; ccx = BX * 8 + cx * 16 - 4; ccy = BY * 8 + cy * 16 - 4;
    for (;;) {
        u16 pad = pad_read(), edge = pad & ~last; last = pad; frame++;
        if (pad) idle = 0; else if (idle < 1000) idle++;
        if (state == 0) {   /* waiting for a move */
            if (idle > 90) {
                if (timer == 0) { if (!choose()) { fill(); draw_board(); } tx = swc; ty = swr; timer = 1; }
                else if (cx == tx && cy == ty && ++timer > 30) {
                    s16 c2 = swc + (swd ? 0 : 1), r2 = swr + (swd ? 1 : 0);
                    swap(swc, swr, c2, r2); draw_cell(swc, swr); draw_cell(c2, r2); timer = 0; state = 1; combo = 0; if (moves) moves--;
                } else if (frame % 6 == 0) { if (cx < tx) cx++; else if (cx > tx) cx--; else if (cy < ty) cy++; else if (cy > ty) cy--; }
            } else {
                if ((edge & PAD_LEFT) && cx > 0) cx--; if ((edge & PAD_RIGHT) && cx < 7) cx++;
                if ((edge & PAD_UP) && cy > 0) cy--; if ((edge & PAD_DOWN) && cy < 7) cy++;
                if (edge & (PAD_A | PAD_B | PAD_C)) {
                    if (sel < 0) sel = cy * 8 + cx;
                    else { s16 sc = sel & 7, sr = sel >> 3; s16 d = (sc - cx) * (sc - cx) + (sr - cy) * (sr - cy);
                        if (d == 1) { swap(sc, sr, cx, cy); if (find()) { draw_cell(sc, sr); draw_cell(cx, cy); state = 1; combo = 0; if (moves) moves--; } else swap(sc, sr, cx, cy); }
                        sel = -1; }
                }
            }
        } else if (state == 1) {   /* check matches */
            u16 n = find();
            if (!n) { state = 0; if (moves == 0) { moves = 24; level++; } }
            else { combo++; if (combo > best) best = combo; score += n * 10 * combo; timer = 0; state = 2;
                for (u16 r = 0; r < 8; r++) for (u16 c = 0; c < 8; c++) if (mark[r][c] && (rnd() & 1)) star(BX * 8 + c * 16, BY * 8 + r * 16); }
        } else if (state == 2) {   /* flash */
            timer++;
            for (u16 r = 0; r < 8; r++) for (u16 c = 0; c < 8; c++) if (mark[r][c]) {
                u8 k = g[r][c]; if ((timer >> 2) & 1) g[r][c] = 255; draw_cell(c, r); g[r][c] = k; }
            if (timer > 16) {
                for (u16 c = 0; c < 8; c++) { s16 w = 7; for (s16 r = 7; r >= 0; r--) if (!mark[r][c]) g[w--][c] = g[r][c]; while (w >= 0) g[w--][c] = rnd() % 6; }
                draw_board(); state = 1;
            }
        }
        s16 gx = BX * 8 + cx * 16 - 4, gy = BY * 8 + cy * 16 - 4;
        ccx += (gx - ccx) / 2; ccy += (gy - ccy) / 2;
        vdp_wait();
        panel();
        spr_clear();
        spr_add(ccx, ccy, SPR_SIZE(3, 3), TILE(CURSOR_TILE + ((frame >> 4) & 1) * 9, 3, 1, 0, 0));
        if (sel >= 0) spr_add(BX * 8 + (sel & 7) * 16 - 4, BY * 8 + (sel >> 3) * 16 - 4, SPR_SIZE(3, 3), TILE(CURSOR_TILE, 3, 1, 0, 0));
        for (u16 i = 0; i < 12; i++) if (stt[i]) { stt[i]--; spr_add(stx[i], sty[i] - (18 - stt[i]) / 3, SPR_SIZE(2, 2), TILE(STAR_TILE + ((18 - stt[i]) / 6) * 4, 3, 1, 0, 0)); }
        u16 bars = (score % 2000) * 12 / 2000;
        for (u16 i = 0; i < 12; i++) if (i <= bars) spr_add(23 * 8 + i * 8, 17 * 8, SPR_SIZE(1, 1), TILE(BAR_TILE, 3, 1, 0, 0));
        spr_add(29 * 8, 21 * 8 + 4 + ((frame >> 5) & 1), SPR_SIZE(4, 4), TILE(MOLE_TILE + ((frame & 127) < 6 ? 16 : 0), 2, 1, 0, 0));
        spr_flush();
    }
}
