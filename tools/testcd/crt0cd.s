| Den CD Test Disc: main-CPU start-up (CC0). The boot ROM jumps here (0xFF0000).
    .section .text.start,"ax"
    .globl _start
_start:
    move.w #0x2700,%sr
    lea 0xFFFD00,%sp
    move.w #0x4EF9,0xFFFD06          | V-INT jump slot -> _vint
    move.l #_vint,0xFFFD08
    lea _bss_start,%a0
    lea _bss_end,%a1
1:  cmpa.l %a1,%a0
    bhs.s 2f
    clr.w (%a0)+
    bra.s 1b
2:  move.b #0x9F,0xC00011
    move.b #0xBF,0xC00011
    move.b #0xDF,0xC00011
    move.b #0xFF,0xC00011
    jsr main
3:  bra.s 3b
_vint:
    addq.l #1,vblank_count
    rte
