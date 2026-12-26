OUTPUT_FORMAT(pei-i386)
ENTRY(_start)
SECTIONS {
  . = 0x10000;
  .text : { *(.entry) *(.text*) *(.rdata*) *(.data*) }
  . = 0x18000;
  .bss : { *(.bss*) *(COMMON) }
  /DISCARD/ : { *(.eh_frame*) *(.comment*) *(.drectve*) *(.reloc*) }
}
