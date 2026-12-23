/*
 * Mega Den change (Quill and Cell LLC, 2026): Gearsystem's YM2413 functions implemented on
 * Mitsutaka Okazaki's emu2413 (MIT, third_party/emu2413) instead of the non-commercial
 * Genesis Plus GX code. GPLv3-or-later, like the rest of Gearsystem.
 */
#include <stdlib.h>
#include <string.h>
#include "emu2413.h"
#include "../../../../emu2413/emu2413.h"

/* NTSC Master System clock. The YM2413 runs from the same 3.58 MHz crystal; emu2413 only
   needs clk/72 == rate so it skips its own resampler (Gearsystem resamples itself). */
#define DEN_OPLL_CLOCK 3579545u

static OPLL *chip;
static unsigned char address_latch;
static unsigned char fm_status;   /* bit 0: FM enable latch (port $F2) */

/* Header + emu2413's own state. Fixed size for one build. */
#define DEN_CTX_MAGIC 0x324C504Fu /* "OPL2" */
typedef struct {
    unsigned int magic;
    unsigned char address;
    unsigned char status;
    unsigned char pad[2];
} den_ctx_header;

static unsigned char *context;
static unsigned int context_size;

static void ensure_chip(void)
{
    if (!chip)
    {
        chip = OPLL_new(DEN_OPLL_CLOCK, DEN_OPLL_CLOCK / 72);
        OPLL_setChipType(chip, OPLL_YM2413);
        OPLL_resetPatch(chip, OPLL_YM2413);
        context_size = (unsigned int)(sizeof(den_ctx_header) + OPLL_save_state(chip, NULL));
        context = (unsigned char *)calloc(1, context_size);
    }
}

void YM2413Init(void)
{
    ensure_chip();
    YM2413ResetChip();
}

void YM2413ResetChip(void)
{
    ensure_chip();
    OPLL_reset(chip);
    address_latch = 0;
    fm_status = 0;
}

int YM2413Update(void)
{
    /* emu2413 peaks around +/-4096 per channel; Genesis Plus GX's output (what Gearsystem's
       mixer and FM volume were tuned for) is about twice as loud. */
    int out = OPLL_calc(chip) * 2;
    if (out > 32767) out = 32767;
    if (out < -32768) out = -32768;
    return out;
}

void YM2413Write(unsigned int a, unsigned int v)
{
    if (!(a & 2))
    {
        if (!(a & 1))
            address_latch = (unsigned char)v;
        OPLL_writeIO(chip, a & 1, (uint8_t)v);
    }
    else
    {
        fm_status = v & 0x01;
    }
}

unsigned int YM2413Read(void)
{
    /* bit 0 returns the latched FM enable status; bits 1-2 read zero (FM unit specific) */
    return 0xF8 | fm_status;
}

unsigned char YM2413GetAddress(void)
{
    return address_latch;
}

unsigned char *YM2413GetContextPtr(void)
{
    den_ctx_header h;
    ensure_chip();
    memset(&h, 0, sizeof(h));
    h.magic = DEN_CTX_MAGIC;
    h.address = address_latch;
    h.status = fm_status;
    memcpy(context, &h, sizeof(h));
    OPLL_save_state(chip, context + sizeof(h));
    return context;
}

unsigned int YM2413GetContextSize(void)
{
    ensure_chip();
    return context_size;
}

void YM2413ValidateContext(void)
{
    den_ctx_header h;
    ensure_chip();
    memcpy(&h, context, sizeof(h));
    if (h.magic != DEN_CTX_MAGIC)
    {
        /* Not ours (e.g. a state from upstream Gearsystem): start the chip clean. */
        YM2413ResetChip();
        return;
    }
    address_latch = h.address;
    fm_status = h.status & 1;
    OPLL_load_state(chip, context + sizeof(h), (int)(context_size - sizeof(h)));
}
