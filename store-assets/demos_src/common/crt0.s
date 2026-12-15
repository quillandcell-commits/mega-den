| Mega Den demo games: startup code (CC0)
    .section .text.vectors,"ax"
    .globl _start
    .long 0x00FFFE00, _start
    .rept 22
    .long _exc
    .endr
    .long _exc, _exc, _exc, _exc        | 24..27
    .long _hint                         | 28 level 4 (H-INT)
    .long _exc                          | 29
    .long _vint                         | 30 level 6 (V-INT)
    .long _exc                          | 31
    .rept 32
    .long _exc
    .endr
    .section .text.header,"ax"
    .globl _rom_header
_rom_header:
    .space 256, 0x20
    .text
_start:
    move.w #0x2700,%sr
    move.b 0xA10001,%d0
    andi.b #0x0F,%d0
    beq.s 1f
    move.l #0x53454741,0xA14000
1:  move.w 0xC00004,%d0                 | clear pending VDP state
    lea 0xFF0000,%a0
    move.w #0x3F7F,%d1                  | clear RAM except top 512 bytes (stack)
2:  clr.l (%a0)+
    dbra %d1,2b
    lea _data_load,%a0
    lea _data_start,%a1
    lea _data_end,%a2
3:  cmpa.l %a2,%a1
    bhs.s 4f
    move.w (%a0)+,(%a1)+
    bra.s 3b
4:  move.b #0x9F,0xC00011
    move.b #0xBF,0xC00011
    move.b #0xDF,0xC00011
    move.b #0xFF,0xC00011
    jsr main
5:  bra.s 5b
_exc:
    rte
_hint:
    rte
_vint:
    addq.l #1,vblank_count
    rte
