OUTPUT_FORMAT("elf32-m68k")
ENTRY(_start)
MEMORY { rom (rx) : ORIGIN = 0, LENGTH = 4M  ram (rwx) : ORIGIN = 0xFF0000, LENGTH = 0xFE00 }
SECTIONS {
  .text : { KEEP(*(.text.vectors)) KEEP(*(.text.header)) *(.text .text.*) *(.rodata .rodata.*) . = ALIGN(4); } > rom
  _data_load = LOADADDR(.data);
  .data : { _data_start = .; *(.data .data.*) . = ALIGN(4); _data_end = .; } > ram AT > rom
  .bss (NOLOAD) : { *(.bss .bss.* COMMON) } > ram
  /DISCARD/ : { *(.comment) *(.note*) *(.eh_frame*) }
}
