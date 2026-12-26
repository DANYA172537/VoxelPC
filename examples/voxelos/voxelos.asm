; VoxelOS 0.1 - standalone real-mode kernel and BIOS floppy loader (NASM)
bits 16
org 0x7c00
    jmp 0:start
start:
    cli
    xor ax,ax
    mov ss,ax
    mov sp,0x7c00
    mov ds,ax
    mov es,ax
    cld
    sti
    mov bx,0x7e00
    mov ax,0x0208
    mov cx,2
    xor dh,dh
    int 0x13
    jc $
    jmp kernel
times 510-($-$$) db 0
dw 0xaa55
kernel:
    mov ax,3
    int 0x10
    mov si,title
    call puts
prompt:
    mov si,ps
    call puts
    mov di,line
read:
    xor ah,ah
    int 0x16
    cmp al,13
    je run
    cmp al,8
    je erase
    cmp al,32
    jb read
    cmp al,126
    ja read
    cmp di,line+63
    jae read
    stosb
    call emit
    jmp read
erase:
    cmp di,line
    je read
    dec di
    mov si,bs
    call puts
    jmp read
run:
    mov byte [di],0
    mov si,nl
    call puts
    cmp byte [line],0
    je prompt
    mov bx,commands
next:
    mov si,[bx]
    test si,si
    jz unknown
    mov di,line
compare:
    lodsb
    scasb
    jne skip
    test al,al
    jnz compare
    jmp word [bx+2]
skip:
    add bx,4
    jmp next
unknown:
    mov si,bad
    call puts
    jmp prompt
help:
    mov si,guide
    call puts
    jmp prompt
memory:
    int 0x12
    mov bx,10
    xor cx,cx
.divide:
    xor dx,dx
    div bx
    push dx
    inc cx
    test ax,ax
    jnz .divide
.print:
    pop ax
    add al,48
    call emit
    loop .print
    mov si,unit
    call puts
    jmp prompt
restart:
    jmp 0xffff:0
puts:
    lodsb
    test al,al
    jz .done
    call emit
    jmp puts
.done:
    ret
emit:
    pusha
    mov ah,0x0e
    mov bx,7
    int 0x10
    popa
    ret
commands dw cmd1,help,cmd2,kernel,cmd3,memory,cmd4,restart,0
cmd1 db 'help',0
cmd2 db 'clear',0
cmd3 db 'mem',0
cmd4 db 'reboot',0
title db 'VoxelOS 0.1 | x86 kernel | Type help',13,10,0
guide db 'help    clear    mem    reboot',13,10,0
unit db ' KiB conventional memory',13,10,0
bad db 'Unknown command. Try help.',13,10,0
ps db 'voxel> ',0
bs db 8,32,8,0
nl db 13,10,0
line times 64 db 0
times 4608-($-$$) db 0
times 1474560-($-$$) db 0
