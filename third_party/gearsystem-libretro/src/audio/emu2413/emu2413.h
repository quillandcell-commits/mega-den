/*
 * Mega Den change (Quill and Cell LLC, 2026): replaces Gearsystem's YM2413 emulator.
 *
 * Upstream Gearsystem ships the YM2413 (OPLL) emulator from Genesis Plus GX here, whose
 * license forbids commercial use. Mega Den is sold, so that file is removed and these same
 * functions are implemented instead by ym2413_shim.c on top of Mitsutaka Okazaki's emu2413
 * (MIT license, third_party/emu2413). Gearsystem's own YM2413.cpp is unchanged apart from
 * GetSelectedRegister() (see third_party/patches/gearsystem/0001-ym2413-emu2413.patch).
 * This header and the shim are GPLv3-or-later, like the rest of Gearsystem.
 */
#ifndef DEN_YM2413_SHIM_H
#define DEN_YM2413_SHIM_H

#ifdef __cplusplus
extern "C" {
#endif

extern void YM2413Init(void);
extern void YM2413ResetChip(void);
/* One sample at clock/72 Hz (the chip's native rate, ~49.7 kHz). */
extern int YM2413Update(void);
/* a bit 1 clear: bit 0 = 0 address port, 1 data port. a bit 1 set: FM enable latch (port $F2). */
extern void YM2413Write(unsigned int a, unsigned int v);
extern unsigned int YM2413Read(void);
extern unsigned char YM2413GetAddress(void);
/* Save states: GetContextPtr() snapshots the chip into a fixed-size buffer and returns it;
   after the buffer is overwritten (state load), ValidateContext() loads it back into the chip. */
extern unsigned char *YM2413GetContextPtr(void);
extern unsigned int YM2413GetContextSize(void);
extern void YM2413ValidateContext(void);

#ifdef __cplusplus
}
#endif

#endif
