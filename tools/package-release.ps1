param([Parameter(Mandatory=$true)][string]$OutputDirectory)
$ErrorActionPreference = 'Stop'
Push-Location (Join-Path $PSScriptRoot '..')
try {
    $version = (Select-String -Path 'src/main/resources/META-INF/mods.toml' -Pattern '^version="([0-9.]+)"').Matches[0].Groups[1].Value
    $jar = "build/libs/VoxelPC-1.20.1-forge-$version.jar"
    $entries = & jar tf $jar
    if ($LASTEXITCODE -or ($entries -match 'VoxelTests.class|Smoke.class|\.iso$|\.qcow2$')) { throw 'Invalid release archive' }
    $binaries=@('voxelpc/runtime/win64/qemu-system-x86_64.exe','voxelpc/runtime/win64/qemu-img.exe')
    if (Compare-Object $binaries @($entries | Where-Object { $_ -match '\.exe$' })) { throw 'Unexpected runtime executables' }
    foreach ($entry in 'voxelpc/runtime/win64.index','voxelpc/runtime/win64/SOURCES.txt','voxelpc/runtime/win64/COPYING','voxelpc/voxelos.img','ua/voxelpc/client/PackagedRuntime.class') {
        if ($entries -notcontains $entry) { throw "Missing $entry" }
    }
    foreach ($entry in 'LICENSE','ua/voxelpc/FlashNetwork.class','ua/voxelpc/client/UsbBridge.class','data/voxelpc/recipes/usb.json','assets/voxelpc/textures/item/usb.png','voxelpc/edk2-licenses.txt') {
        if ($entries -notcontains $entry) { throw "Missing $entry" }
    }
    $out = (New-Item -ItemType Directory -Force -Path $OutputDirectory).FullName
    Copy-Item $jar,MODRINTH.md,README.md,LICENSE,CHANGELOG.md $out
    $zip = Join-Path $out "VoxelPC-Source-$version.zip"
    & tar.exe -a -cf $zip src examples gradle tools gradlew gradlew.bat LICENSE README.md CHANGELOG.md MODRINTH.md build.gradle gradle.properties settings.gradle
    if ($LASTEXITCODE) { throw 'Source archive failed' }
    Get-ChildItem $out -File | Where-Object Extension -in '.jar','.zip' | ForEach-Object {
        "$((Get-FileHash $_.FullName).Hash.ToLowerInvariant())  $($_.Name)"
    } | Set-Content -Encoding ascii (Join-Path $out 'SHA256SUMS')
    Get-Content (Join-Path $out 'SHA256SUMS')
} finally { Pop-Location }
