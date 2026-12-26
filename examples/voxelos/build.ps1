$ErrorActionPreference='Stop'
Push-Location $PSScriptRoot
try {
    gcc -m32 -Os -ffreestanding -fno-stack-protector -fno-asynchronous-unwind-tables -fno-ident -Wall -Werror -c kernel.c -o kernel.o
    if ($LASTEXITCODE) {throw 'compile failed'}
    ld.exe -mi386pe --image-base 0 --disable-reloc-section -T link.ld kernel.o -o kernel.pe
    if ($LASTEXITCODE) {throw 'link failed'}
    objcopy -O binary -j .text kernel.pe kernel.bin
    if ($LASTEXITCODE) {throw 'objcopy failed'}
    nasm -f bin boot.asm -o ../../src/main/resources/voxelpc/voxelos.img
    if ($LASTEXITCODE) {throw 'boot image failed'}
    Remove-Item kernel.o,kernel.pe,kernel.bin
} finally { Pop-Location }
