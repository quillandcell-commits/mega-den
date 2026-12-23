| Den CD Test Disc: sub-CPU program (CC0). Counts in the sub status word so the main CPU can see it run.
    .text
sp:
    .ascii "MAIN-SUBCPU"
    .byte 0
    .word 0x0100, 0
    .long 0, sp_end-sp, table-sp, 0
table:
    .word sp_init-table, sp_main-table, sp_int2-table, sp_user-table, 0
sp_init:
    rts
sp_main:
1:  addq.w #1,0xFF8020
    move.w #2000,%d0
2:  dbra %d0,2b
    bra.s 1b
sp_int2:
    rts
sp_user:
    rts
    .align 4
sp_end:
