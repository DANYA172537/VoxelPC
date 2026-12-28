# VoxelPC binary inventory

[Rebuild Boot Lab and VoxelOS](guest/README.md) · [Check QEMU, firmware and UEFI data](third-party/README.md) · [Release hashes](versions.json) · [Mod source](../src/main/java/ua/voxelpc)

The offline review covered all 13 Forge 1.20.1 JARs from 1.0.0 through 1.8.0. Every archive member was classified. The Java classes declare no native methods. Across the releases there are 154 distinct binary payloads besides ordinary Java and Minecraft assets.

| VoxelPC versions | Included guest floppies | Bundled Windows runtime |
|---|---|---|
| 1.0.0 through 1.4.1 | Boot Lab | No |
| 1.5.0 | Boot Lab and VoxelOS 0.1 | No |
| 1.6.0 | Boot Lab and VoxelOS 0.2 | No |
| 1.7.0 through 1.7.2 | Boot Lab and VoxelOS 0.3 | No |
| 1.7.3 | Boot Lab and VoxelOS 0.3 | Yes |
| 1.8.0 | Boot Lab and VoxelOS 0.4 | Yes |

**Guest code** runs on the emulated x86 CPU. All five 1,474,560-byte floppies were independently rebuilt from the project's NASM or C and NASM sources. Every byte matched. The [source trees and build script](guest/) reproduce all 20 entries. Some source files appear unchanged in multiple release archives. The release map pairs each guest with its corresponding release.

**UEFI settings** use the same 540,672-byte variable-store template in all 13 releases. It matches the decompressed [QEMU v9.2.0 EDK II data file](https://github.com/qemu/qemu/blob/v9.2.0/pc-bios/edk2-i386-vars.fd.bz2). The guest firmware executable has a separate filename.

**Windows x64 binaries** appear only in 1.7.3 and 1.8.0. The matching runtime contains 2 executables, 114 DLLs, 16 BIN files, 15 ROMs and 1 UEFI firmware FD, plus 39 text files. Of those 187 files, 186 matched the local extraction of [Stefan Weil’s Windows QEMU build](https://qemu.weilnetz.de/w64/qemu-w64-setup-20261218.exe). The mod adds SOURCES.txt and an adjacent win64.index manifest. The installer hash matched the locally saved SHA-512, and all indexed sizes and SHA-256 hashes matched both JARs. QEMU runs as a separate client process. QEMU's guest firmware files serve BIOS, UEFI, video, network and boot functions.

[versions.json](versions.json) lists exact hashes, source matches and rebuild commands. The inventory was generated offline without launching any bundled executable. The [runtime extraction code](../src/main/java/ua/voxelpc/client/PackagedRuntime.java) and [QEMU launch code](../src/main/java/ua/voxelpc/client/VirtualPC.java) are available for inspection. The archived [source notice](../docs/QEMU-SOURCES.txt) is byte-identical to the one inside the JAR. Its heading refers to 1.7.3 because 1.8.0 reuses that exact bundle. For the corrected publisher link, see [third-party origins](third-party/README.md).
