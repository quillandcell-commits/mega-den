/* Den CD Test Disc: a tiny Mega CD homebrew test for Mega Den (CC0, Quill and Cell LLC). */
#include "md.h"
static const u16 pal0[16] = { 0x0420, 0x0000, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0x0EEE };
static const u16 pal1[16] = { 0, 0x0000, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0x00EE };
static const u16 pal2[16] = { 0, 0x0000, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0x04E4 };
#define SUB_STATUS (*(volatile u16*)0xA12020)
void main(void) {
    vdp_init();
    font_load();
    cram_load(0, pal0); cram_load(1, pal1); cram_load(2, pal2);
    plane_clear(PLANE_A); plane_clear(PLANE_B);
    text(PLANE_A, 12, 3, "DEN CD TEST DISC", 1);
    text(PLANE_A, 9, 5, "MEGA CD HOMEBREW - CC0", 0);
    text(PLANE_A, 4, 9, "FRAME", 0);
    text(PLANE_A, 4, 13, "PAD", 0);
    text(PLANE_A, 4, 20, "PRESS ANY BUTTON", 0);
    vdp_reg(1, 0x74);
    s16 x = 152;
    for (;;) {
        vdp_wait();
        text_num(PLANE_A, 14, 9, vblank_count, 6, 2);
        u16 p = pad_read();
        char b[9]; const char *n = "UDLRBCAS";
        for (u16 i = 0; i < 8; i++) b[i] = (p & (1 << i)) ? n[i] : '-';
        b[8] = 0;
        text(PLANE_A, 14, 13, b, 2);
        if (p & PAD_LEFT) x -= 2;
        if (p & PAD_RIGHT) x += 2;
        if (x < 0) x = 0; if (x > 304) x = 304;
        vram_fill(PLANE_A + (16 * 64) * 2, 0, 40);
        text(PLANE_A, (u16)(x / 8), 16, "O", (p & (PAD_A | PAD_B | PAD_C)) ? 1 : 2);
    }
}
