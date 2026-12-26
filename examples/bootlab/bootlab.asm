; VoxelPC / BOOT LAB
; A standalone 512-byte BIOS boot sector. Assemble with NASM -f bin.
; Uses only the video text buffer and BIOS, and never writes to disk.

bits 16
org 0x7c00

%define cell(row,col) (2*((row)*80+(col)))
%define ink 0x1b
%define white 0x1f
%define yellow 0x1e

    cli
    xor ax,ax
    mov ss,ax
    mov sp,0x7c00
    mov ds,ax
    sti
    cld
    mov ax,3                 ; VGA 80 x 25, page zero
    int 0x10
    mov ah,1
    mov ch,0x20              ; hide hardware cursor
    int 0x10
    mov ax,0xb800
    mov es,ax

    xor di,di
    mov ax,0x1120
    mov cx,80*25
    rep stosw
    mov di,cell(3,10)
    mov ax,0x3020
    mov cx,60
    rep stosw
    mov di,cell(3,13)
    mov si,title
    mov ah,0x3f
    call puts
    mov di,cell(3,59)
    mov si,arch
    call puts

    mov di,cell(6,13)
    mov si,status
    mov ah,ink
    call puts
    mov di,cell(6,53)
    mov si,clock_label
    call puts

    mov di,cell(9,13)
    mov si,keyboard
    mov ah,white
    call puts
    mov di,cell(9,45)
    mov si,ascii
    mov ah,ink
    call puts
    mov di,cell(9,58)
    mov si,scan
    call puts

    mov di,cell(18,21)
    mov si,keys
    mov ah,white
    call puts
    mov di,cell(20,10)
    mov ax,0x1bc4
    mov cx,60
    rep stosw
    call clock

clear:
    mov di,cell(11,10)
    mov bx,4
.row:
    mov ax,0x0720
    mov cx,60
    rep stosw
    add di,40
    dec bx
    jnz .row
    mov di,cell(11,10)

waitkey:
    mov word [es:di],0x0bdb
    xor ah,ah
    int 0x16
    mov bx,ax
    push di
    mov di,cell(9,52)
    call hex
    mov di,cell(9,64)
    mov al,bh
    call hex
    pop di
    mov word [es:di],0x0720

    mov al,bl
    or al,32
    cmp al,'t'
    je refresh
    cmp al,'c'
    je clear
    cmp al,'r'
    je reboot
    cmp bl,8
    je erase
    cmp bl,32
    jb waitkey
    cmp bl,127
    jae waitkey
    mov ax,bx
    and ah,3
    or ah,12
    stosw
    cmp di,cell(11,70)
    je next
    cmp di,cell(12,70)
    je next
    cmp di,cell(13,70)
    je next
    cmp di,cell(14,70)
    je clear
    jmp waitkey

next:
    add di,40
    jmp waitkey

erase:
    cmp di,cell(11,10)
    je waitkey
    cmp di,cell(12,10)
    je .prev
    cmp di,cell(13,10)
    je .prev
    cmp di,cell(14,10)
    jne .one
.prev:
    sub di,40
.one:
    sub di,2
    jmp waitkey

reboot:
    int 0x19

refresh:
    call clock
    jmp waitkey

clock:
    push di
    mov ah,2                 ; BIOS RTC returns packed BCD
    clc
    int 0x1a
    jc .done
    mov di,cell(6,59)
    mov al,ch
    call hex
    mov al,':'
    stosw
    mov al,cl
    call hex
    mov al,':'
    stosw
    mov al,dh
    call hex
.done:
    pop di
    ret

hex:
    push ax
    shr al,4
    call digit
    pop ax
digit:
    and al,15
    cmp al,10
    sbb al,0x69
    das
    mov ah,yellow
    stosw
    ret

puts:
    lodsb
    test al,al
    jz .done
    stosw
    jmp puts
.done:
    ret

title       db 'VoxelPC / BOOT LAB',0
arch        db 'x86 BIOS',0
status      db 'READY  /  16-bit real mode',0
clock_label db 'TIME  --:--:--',0
keyboard    db 'KEYBOARD TEST',0
ascii       db 'ASCII',0
scan        db 'SCAN',0
keys        db '[T] Clock     [C] Clear     [R] Reboot',0

times 510-($-$$) db 0
dw 0xaa55
