PHDRS { texto PT_LOAD FLAGS(5); dados PT_LOAD FLAGS(6); param 0x60000001 FLAGS(4); prx 0x60000002 FLAGS(4); }
ENTRY(descritor_inicio)
SECTIONS {
  . = 0x10000 + SIZEOF_HEADERS;
  .text : { *(.text*) } :texto
  .rodata : { *(.rodata*) *(.importa) }
  .parametros : { *(.parametros) } :texto :param
  .prx : { *(.prx) } :texto :prx
  . = ALIGN(0x10000);
  .data : { *(.opd32) *(.data*) } :dados
  .got : { *(.got*) *(.toc*) }
  .bss : { *(.bss*) *(COMMON) }
  /DISCARD/ : { *(.comment) *(.note*) *(.eh_frame*) *(.gnu*) *(.dynamic) *(.dyn*) *(.hash) *(.rela*) }
}
