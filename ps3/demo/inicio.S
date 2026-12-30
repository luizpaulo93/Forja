# Entrada do programa e chamadas ao sistema. O console chama por descritor: endereço da função e do TOC, de 32 bits cada.
    .machine "ppc64"
    .text
    .globl _inicio
_inicio:
    lis 2, .TOC.@ha
    addi 2, 2, .TOC.@l
    li 0, 0
    stdu 0, -128(1)
    bl principal
    nop
    li 11, 3
    li 3, 0
    sc
1:  b 1b
    .globl entrada_som
entrada_som:
    mflr 0
    std 0, 16(1)
    stdu 1, -128(1)
    lis 2, .TOC.@ha
    addi 2, 2, .TOC.@l
    bl som
    nop
    li 11, 41
    li 3, 0
    sc
2:  b 2b
# u64 chama(u32 descritor, a, b, c, d, e, f, g)
    .globl chama
    .type chama, @function
chama:
    mflr 0
    std 0, 16(1)
    std 2, 24(1)
    stdu 1, -160(1)
    mr 11, 3
    mr 3, 4
    mr 4, 5
    mr 5, 6
    mr 6, 7
    mr 7, 8
    mr 8, 9
    mr 9, 10
    lwz 0, 0(11)
    lwz 2, 4(11)
    mtctr 0
    bctrl
    addi 1, 1, 160
    ld 2, 24(1)
    ld 0, 16(1)
    mtlr 0
    blr
    .size chama, .-chama
    .globl dorme
    .type dorme, @function
dorme:
    li 11, 141
    sc
    blr
    .size dorme, .-dorme
    .globl sai
    .type sai, @function
sai:
    li 11, 3
    sc
    blr
    .size sai, .-sai

    .section .opd32, "aw"
    .globl descritor_inicio, descritor_som
descritor_inicio: .long _inicio, 0
descritor_som:    .long entrada_som, 0

    .section .parametros, "a"
    .long 64, 0x13BCC5F6, 0, 0x00360001, 1001, 0x100000, 0x100000, 0, 0, 0, 0, 0, 0, 0, 0, 0

# O que o programa pede ao sistema: por biblioteca, os números das funções e onde pôr cada endereço
    .macro lib nome, rot, n
    .byte 0x2C, 0
    .short 1, 9, \n
    .long 0, 0, \rot\()_nome, \rot\()_nids, \rot\()_pos, 0, 0, 0, 0
    .endm
    .section .importa, "a"
importa: 
    lib "cellGcmSys", gcm, 9
    lib "sys_io", io, 2
    lib "cellAudio", au, 4
    lib "cellSysutil", su, 5
    lib "sysPrxForUser", pr, 1
importa_fim:
    .section .prx, "a"
    .long 40, 0x1B434CEC, 1, 0, 0, 0, importa, importa_fim, 0, 0
    .section .rodata
gcm_nome: .asciz "cellGcmSys"
io_nome:  .asciz "sys_io"
au_nome:  .asciz "cellAudio"
su_nome:  .asciz "cellSysutil"
pr_nome:  .asciz "sysPrxForUser"
    .balign 4
gcm_nids: .long 0x15bae46b, 0xe315a0b2, 0xa53d12ae, 0xa547adde, 0x21ac3697, 0x4ae8d215, 0xdc09357e, 0x983fb9aa, 0x72a577ce
io_nids:  .long 0x1cf98800, 0x8b72cda1
au_nids:  .long 0x0b168f92, 0xcd7bc431, 0x89be28f2, 0x74a66af0
su_nids:  .long 0x9d98afa0, 0x189a74da, 0x887572d5, 0xe558748d, 0x0bae8772
pr_nids:  .long 0x24a1ea07
    .bss
    .balign 4
    .globl gcm_pos, io_pos, au_pos, su_pos, pr_pos
gcm_pos: .space 36
io_pos:  .space 8
au_pos:  .space 16
su_pos:  .space 20
pr_pos:  .space 4
