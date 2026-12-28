bits 16
org 0x7c00
    jmp 0:start
start:
    cli
    xor ax,ax
    mov ds,ax
    mov es,ax
    mov ss,ax
    mov sp,0x7c00
    sti
    mov [disk],dl
    mov ax,0x1000
    mov es,ax
    xor bx,bx
    mov si,1
.load:
    mov ax,si
    mov dl,18
    div dl
    mov cl,ah
    inc cl
    mov dh,al
    and dh,1
    shr al,1
    mov ch,al
    mov dl,[disk]
    mov ax,0x0201
    int 0x13
    jc fail
    add bx,512
    inc si
    cmp si,65
    jne .load
    mov ax,0x1130
    mov bh,6
    int 0x10
    mov si,bp
    push es
    pop ds
    xor ax,ax
    mov es,ax
    mov di,0x5000
    mov cx,2048
    cld
    rep movsw
    mov ds,ax
    cli
    in al,0x92
    or al,2
    out 0x92,al
    lgdt [gdtr]
    mov eax,cr0
    or al,1
    mov cr0,eax
    jmp 8:protected
fail:
    mov ax,0x0e45
    int 0x10
    jmp $
disk db 0
align 8
gdt dq 0,0x00cf9a000000ffff,0x00cf92000000ffff
gdtr dw 23
     dd gdt
bits 32
protected:
    mov ax,16
    mov ds,ax
    mov es,ax
    mov ss,ax
    mov fs,ax
    mov gs,ax
    mov esp,0x90000
    xor eax,eax
    mov edi,0x18000
    mov ecx,(0x80000-0x18000)/4
    rep stosd
    jmp 0x10000
times 510-($-$$) db 0
dw 0xaa55
incbin "kernel.bin"
times 65*512-($-$$) db 0
times 1474560-($-$$) db 0
