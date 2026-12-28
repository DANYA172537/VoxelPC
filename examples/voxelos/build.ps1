param([string]$Toolchain, [string]$Nasm)
$ErrorActionPreference='Stop'
$oldPath=$env:PATH
Push-Location $PSScriptRoot
try {
    if (!$Toolchain) {
        $compiler = Get-Command gcc.exe -CommandType Application -ErrorAction SilentlyContinue | Select-Object -First 1
        if ($compiler) { $Toolchain = Split-Path -Parent $compiler.Source }
        elseif (Test-Path -LiteralPath 'C:\msys64\ucrt64\bin\gcc.exe') { $Toolchain = 'C:\msys64\ucrt64\bin' }
        else { throw 'Pass -Toolchain with the MinGW-w64 bin folder containing gcc.exe, ld.exe and objcopy.exe.' }
    }
    if (!$Nasm) { $Nasm = 'nasm.exe' }
    $env:PATH="$Toolchain;$oldPath"
    & (Join-Path $Toolchain gcc.exe) -m32 -Os -ffreestanding -fno-stack-protector -fno-asynchronous-unwind-tables -fno-ident -Wall -Werror -c kernel.c -o kernel.o
    if ($LASTEXITCODE) {throw 'compile failed'}
    & (Join-Path $Toolchain ld.exe) -mi386pe --image-base 0 --disable-reloc-section -T link.ld kernel.o -o kernel.pe
    if ($LASTEXITCODE) {throw 'link failed'}
    & (Join-Path $Toolchain objcopy.exe) -O binary -j .text kernel.pe kernel.bin
    if ($LASTEXITCODE) {throw 'objcopy failed'}
    & $Nasm -f bin boot.asm -o kernel.img
    if ($LASTEXITCODE) {throw 'boot image failed'}
    if ((Get-Item -LiteralPath kernel.img).Length -ne 1474560) { throw 'Expected a 1.44 MB boot floppy.' }
    $dest = '../../src/main/resources/voxelpc/voxelos.img'
    if (!(Test-Path -LiteralPath $dest) -or (Get-FileHash $dest).Hash -ne (Get-FileHash kernel.img).Hash) {
        Copy-Item -LiteralPath kernel.img -Destination $dest
    }
    Get-FileHash -LiteralPath $dest
} finally {
    $env:PATH=$oldPath
    Remove-Item -LiteralPath kernel.o,kernel.pe,kernel.bin,kernel.img -ErrorAction SilentlyContinue
    Pop-Location
}
