/* Mega Den demo games: tiny Mega Drive helper library (CC0) */
#include "md.h"
volatile u32 vblank_count;
static u16 spr_buf[80 * 4];
static u16 spr_n;
static u16 rnd_state = 0xACE1;
extern const u16 font_tiles[];
extern const u16 font_tile_words;

void vdp_reg(u16 r, u16 v) { VDP_CTRL = 0x8000 | (r << 8) | (v & 0xFF); }
void vram_addr(u16 addr) { VDP_CTRL32 = 0x40000000UL | ((u32)(addr & 0x3FFF) << 16) | (addr >> 14); }
void vram_write(u16 addr, const u16 *data, u16 words) { vram_addr(addr); while (words--) VDP_DATA = *data++; }
void vram_fill(u16 addr, u16 value, u16 words) { vram_addr(addr); while (words--) VDP_DATA = value; }
void cram_load(u16 pal, const u16 *colors) {
    VDP_CTRL32 = 0xC0000000UL | ((u32)(pal * 32) << 16);
    for (u16 i = 0; i < 16; i++) VDP_DATA = colors[i];
}
void cram_set(u16 index, u16 color) { VDP_CTRL32 = 0xC0000000UL | ((u32)(index * 2) << 16); VDP_DATA = color; }
void vdp_init(void) {
    static const u8 regs[24] = { 0x04, 0x34, 0x30, 0x3C, 0x07, 0x6C, 0x00, 0x00, 0x00, 0x00, 0xFF, 0x00,
                                 0x81, 0x3F, 0x00, 0x02, 0x01, 0x00, 0x00, 0xFF, 0xFF, 0x00, 0x00, 0x80 };
    for (u16 i = 0; i < 19; i++) vdp_reg(i, regs[i]);
    vram_fill(0, 0, 0x8000);
    VDP_CTRL32 = 0xC0000000UL; for (u16 i = 0; i < 64; i++) VDP_DATA = 0;
    VDP_CTRL32 = 0x40000010UL; for (u16 i = 0; i < 40; i++) VDP_DATA = 0;
    *(volatile u8*)0xA10009 = 0x40;
    spr_clear(); spr_flush();
    __asm__ volatile ("move.w #0x2000,%sr");
}
void vdp_wait(void) { u32 v = vblank_count; while (v == vblank_count) {} }
void vdp_display(int on) { vdp_reg(1, on ? 0x74 : 0x34); }
void plane_put(u16 base, u16 x, u16 y, u16 entry) { vram_addr(base + ((y & 31) * 64 + (x & 63)) * 2); VDP_DATA = entry; }
void plane_rect(u16 base, u16 x, u16 y, u16 w, u16 h, const u16 *map, u16 add) {
    for (u16 j = 0; j < h; j++) { vram_addr(base + (((y + j) & 31) * 64 + x) * 2); for (u16 i = 0; i < w; i++) VDP_DATA = *map++ + add; }
}
void plane_clear(u16 base) { vram_fill(base, 0, 64 * 32); }
void scroll_h(s16 a, s16 b) { vram_addr(HSCROLL); VDP_DATA = a; VDP_DATA = b; }
void scroll_v(s16 a, s16 b) { VDP_CTRL32 = 0x40000010UL; VDP_DATA = a; VDP_DATA = b; }
void spr_clear(void) { spr_n = 0; }
void spr_add(s16 x, s16 y, u16 size, u16 attr) {
    if (spr_n >= 79) return;
    u16 *s = spr_buf + spr_n * 4;
    s[0] = (y + 128) & 0x3FF; s[1] = (size << 8) | (spr_n + 1); s[2] = attr; s[3] = (x + 128) & 0x1FF;
    spr_n++;
}
void spr_flush(void) {
    if (spr_n == 0) { spr_buf[0] = 0; spr_buf[1] = 0; spr_buf[2] = 0; spr_buf[3] = 0; vram_write(SPR_TABLE, spr_buf, 4); return; }
    spr_buf[(spr_n - 1) * 4 + 1] &= 0xFF00;
    vram_write(SPR_TABLE, spr_buf, spr_n * 4);
}
u16 pad_read(void) {
    volatile u8 *d = (volatile u8*)0xA10003;
    *d = 0x40; __asm__ volatile ("nop\n nop");
    u8 a = *d & 0x3F;
    *d = 0x00; __asm__ volatile ("nop\n nop");
    u8 b = *d;
    u16 r = (u16)(~a & 0x3F);              /* U D L R B C */
    r |= (u16)((~b & 0x30) << 2);          /* A START */
    *d = 0x40;
    return r;
}
u16 rnd(void) { u16 l = rnd_state; l ^= l << 7; l ^= l >> 9; l ^= l << 8; rnd_state = l; return l; }
void font_load(void) { vram_write(FONT_BASE * 32, font_tiles, font_tile_words); }
static u16 font_index(char c) {
    if (c >= '0' && c <= '9') return 1 + c - '0';
    if (c >= 'A' && c <= 'Z') return 11 + c - 'A';
    if (c >= 'a' && c <= 'z') return 11 + c - 'a';
    if (c == ':') return 37; if (c == '!') return 38; if (c == '-') return 39; if (c == '.') return 40; if (c == 'x') return 41;
    return 0;
}
void text(u16 base, u16 x, u16 y, const char *s, u16 pal) {
    vram_addr(base + (y * 64 + x) * 2);
    while (*s) { u16 i = font_index(*s++); VDP_DATA = i ? TILE(FONT_BASE + i, pal, 1, 0, 0) : 0; }
}
void text_num(u16 base, u16 x, u16 y, u32 n, u16 digits, u16 pal) {
    char buf[12]; buf[digits] = 0;
    for (s16 i = digits - 1; i >= 0; i--) { buf[i] = '0' + (char)(n % 10); n /= 10; }
    text(base, x, y, buf, pal);
}
void *memset(void *d, int c, unsigned long n) { u8 *p = d; while (n--) *p++ = (u8)c; return d; }
void *memcpy(void *d, const void *s, unsigned long n) { u8 *p = d; const u8 *q = s; while (n--) *p++ = *q++; return d; }
/* 32-bit helpers gcc calls on a plain 68000 */
u32 __mulsi3(u32 a, u32 b) { u32 r = 0; while (b) { if (b & 1) r += a; a <<= 1; b >>= 1; } return r; }
u32 __udivsi3(u32 n, u32 d) { u32 q = 0, r = 0; for (s16 i = 31; i >= 0; i--) { r = (r << 1) | ((n >> i) & 1); if (r >= d) { r -= d; q |= 1UL << i; } } return q; }
u32 __umodsi3(u32 n, u32 d) { return n - __udivsi3(n, d) * d; }
s32 __divsi3(s32 a, s32 b) { int neg = (a < 0) ^ (b < 0); u32 q = __udivsi3(a < 0 ? -a : a, b < 0 ? -b : b); return neg ? -(s32)q : (s32)q; }
s32 __modsi3(s32 a, s32 b) { return a - __divsi3(a, b) * b; }
