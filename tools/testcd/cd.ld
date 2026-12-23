OUTPUT_FORMAT("elf32-m68k")
ENTRY(_start)
MEMORY { ram (rwx) : ORIGIN = 0xFF0000, LENGTH = 0x7000 }
SECTIONS {
  .text : { KEEP(*(.text.start)) *(.text .text.*) *(.rodata .rodata.*) *(.data .data.*) . = ALIGN(4); } > ram
  .bss (NOLOAD) : { _bss_start = .; *(.bss .bss.* COMMON) . = ALIGN(4); _bss_end = .; } > ram
  /DISCARD/ : { *(.comment) *(.note*) *(.eh_frame*) }
}
