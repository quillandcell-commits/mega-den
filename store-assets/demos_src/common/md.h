/* Mega Den demo games: tiny Mega Drive helper library (CC0) */
#ifndef MD_H
#define MD_H
typedef unsigned char u8; typedef signed char s8;
typedef unsigned short u16; typedef signed short s16;
typedef unsigned long u32; typedef signed long s32;
#define VDP_DATA (*(volatile u16*)0xC00000)
#define VDP_CTRL (*(volatile u16*)0xC00004)
#define VDP_CTRL32 (*(volatile u32*)0xC00004)
#define PLANE_A 0xC000
#define PLANE_B 0xE000
#define PLANE_W 0xF000
#define SPR_TABLE 0xD800
#define HSCROLL 0xFC00
#define TILE(i, pal, pri, hf, vf) ((u16)((i) | ((pal) << 13) | ((pri) << 15) | ((hf) << 11) | ((vf) << 12)))
#define SPR_SIZE(w, h) (((w) - 1) << 2 | ((h) - 1))
#define PAD_UP 1
#define PAD_DOWN 2
#define PAD_LEFT 4
#define PAD_RIGHT 8
#define PAD_B 0x10
#define PAD_C 0x20
#define PAD_A 0x40
#define PAD_START 0x80
#define FONT_BASE 1400
extern volatile u32 vblank_count;
void vdp_init(void);
void vdp_reg(u16 r, u16 v);
void vdp_wait(void);
void vram_addr(u16 addr);
void vram_write(u16 addr, const u16 *data, u16 words);
void vram_fill(u16 addr, u16 value, u16 words);
void cram_load(u16 pal, const u16 *colors);
void cram_set(u16 index, u16 color);
void plane_put(u16 base, u16 x, u16 y, u16 entry);
void plane_rect(u16 base, u16 x, u16 y, u16 w, u16 h, const u16 *map, u16 add);
void plane_clear(u16 base);
void scroll_h(s16 a, s16 b);
void scroll_v(s16 a, s16 b);
void spr_clear(void);
void spr_add(s16 x, s16 y, u16 size, u16 attr);
void spr_flush(void);
u16 pad_read(void);
u16 rnd(void);
void font_load(void);
void text(u16 base, u16 x, u16 y, const char *s, u16 pal);
void text_num(u16 base, u16 x, u16 y, u32 n, u16 digits, u16 pal);
void *memset(void *d, int c, unsigned long n);
void *memcpy(void *d, const void *s, unsigned long n);
#endif
