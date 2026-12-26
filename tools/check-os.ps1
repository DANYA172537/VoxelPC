param([string]$Qemu)
$ErrorActionPreference='Stop'
$root=(Resolve-Path "$PSScriptRoot/..").Path
$test=Join-Path $root 'build/os-check'
New-Item -ItemType Directory -Path $test -Force | Out-Null
$file=[IO.File]::Create("$test/test.raw")
try {
    $file.SetLength(8388608)
    $writer=New-Object IO.BinaryWriter($file)
    function put($at,$bytes) { $file.Position=$at; $writer.Write([byte[]]$bytes) }
    put 0 @(235,60,144)
    put 11 @(0,2,1,1,0,1,0,2,0,64,248,64,0)
    put 510 @(85,170)
    put 512 @(248,255,255,255,255,255)
    put 33280 ([Text.Encoding]::ASCII.GetBytes('HELLO   TXT'))
    put 33306 @(2,0,17,0,0,0)
    put 49664 ([Text.Encoding]::ASCII.GetBytes('Hello from FAT16!'))
} finally { $file.Close() }
$p=New-Object Diagnostics.Process
$p.StartInfo.FileName=$Qemu
$p.StartInfo.Arguments='-m 128 -cpu max -vga std -display none -monitor stdio -usb -device usb-tablet -drive if=floppy,format=raw,readonly=on,file=src/main/resources/voxelpc/voxelos.img -boot a -drive if=ide,format=raw,snapshot=on,file=build/os-check/test.raw -nic user,model=e1000'
$p.StartInfo.WorkingDirectory=$root
$p.StartInfo.UseShellExecute=$false
$p.StartInfo.RedirectStandardInput=$true
$p.StartInfo.RedirectStandardOutput=$true
$p.Start() | Out-Null
$log=$p.StandardOutput.ReadToEndAsync()
function cmd($s){ $p.StandardInput.WriteLine($s); Start-Sleep -Milliseconds 350 }
function snap($name){cmd "screendump build/os-check/$name.png -f png"}
try {
    cmd ''
    Start-Sleep -Seconds 3
    snap home
    cmd 'sendkey f1'
    snap start
    cmd 'sendkey f2'
    snap files
    cmd 'sendkey f3'
    snap lan
    cmd 'info mice'
    cmd 'mouse_move -90 -90'
    cmd 'mouse_move 0 -90'
    cmd 'mouse_button 1'
    cmd 'mouse_move 40 30'
    cmd 'mouse_button 0'
    snap mouse
    cmd 'mouse_move 30 90'
    cmd 'mouse_move 30 90'
    cmd 'mouse_move 30 90'
    cmd 'mouse_move 30 90'
    cmd 'mouse_button 1'
    cmd 'mouse_button 0'
    cmd 'sendkey h'
    cmd 'sendkey i'
    snap notes
    cmd 'quit'
    ($log.Result -split "`n") | Where-Object {$_ -match 'Mouse|Tablet'} | ForEach-Object { $_.Substring([Math]::Max(0,$_.Length-90)) }
} finally {if(!$p.HasExited){$p.Kill()}}
