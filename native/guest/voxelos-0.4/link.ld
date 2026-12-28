OUTPUT_FORMAT(pei-i386)
ENTRY(_start)
SECTIONS {
  . = 0x10000;
  .text : { *(.entry) *(.text*) *(.rdata*) *(.data*) }
  . = 0x18000;
  .bss : { *(.bss*) *(COMMON) }
  ASSERT(SIZEOF(.text) <= 32768, "Kernel exceeds boot sectors")
  ASSERT(. <= 0x80000, "Data overlaps protected stack")
  /DISCARD/ : { *(.eh_frame*) *(.comment*) *(.drectve*) *(.reloc*) }
}
