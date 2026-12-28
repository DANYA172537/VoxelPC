# VoxelPC 1.8.0

Build a computer in Minecraft, start the included VoxelOS desktop or boot your own x86 OS with QEMU. Carry files between computers on virtual USB drives.

**Windows x64 players only need one mod JAR.** It contains VoxelOS 0.4, Boot Lab and the complete QEMU 11.2.0 runtime needed to emulate an x86 PC on Windows x64.

## Getting started

1. Use Minecraft Java 1.20.1, Forge 47.2 or later in the 47.x series, and Java 17. Put VoxelPC 1.8.0 in `mods`. When upgrading, replace the 1.7.3 JAR and keep only one version. Multiplayer requires the same mod on each client and server. Dedicated servers do not need QEMU.
2. Place a tower and put both a monitor and a keyboard within one block of it. Right-click the tower to open setup.
3. The client checks for a local QEMU build first. If none is found on Windows x64, it unpacks the bundled runtime in the background on first use. It uses a versioned folder under `minecraft/voxelpc/runtime/`. This step works offline without an installer, administrator access or additional downloads.
4. Wait for **Start PC** to become available. A new tower defaults to `VoxelOS-0.4.img`, BIOS and TCG. The guest starts only when you click **Start PC**. Press **F8** to return to the world and right-click the computer to resume. Shut down the guest before leaving the world.

## Using another OS or QEMU build

With the guest powered off, choose **Open images folder**, copy your bootable x86 ISO into `minecraft/voxelpc/images/`, click **Refresh** and select the image. Choose BIOS or UEFI x64 to match it. Adjust CPU, memory, disk capacity and preferred resolution before starting. After installing an OS on the tower’s virtual disk, choose **Installed system · HDD**. You can also try the included `BootLab.img` with BIOS.

The bundled runtime targets Windows x64. Clients on other platforms need a compatible local [QEMU](https://www.qemu.org/download/) with `qemu-system-x86_64`, `qemu-img`, libraries and firmware. To use your own build, place it in `minecraft/voxelpc/qemu/` or set the JVM option `-Dvoxelpc.qemu=<absolute-path-to-qemu-system-x86_64>`.

## Controls and backups

Press M in setup to search by file name or media type. Press P for hardware presets. Select VoxelOS to switch an existing tower to 0.4. The other presets preserve your boot image. Press F5 to rescan.

In the running PC, F7 toggles the toolbar, F8 returns to Minecraft and F9 opens 27 shortcuts sent directly to the guest. Try Pixel mode for integer scaling. In Paint, drag to draw, right-click to erase and press Ctrl+Z to undo.

With the guest switched off, use **Disk tools** to back up the system disk, VoxelOS storage and UEFI variables. Restore checks file integrity and makes an automatic backup first. Keep free space for both copies. USB drives, external images, guest RAM and hardware settings are excluded. Files absent from an older backup stay unchanged. Backups are local to the tower and remain until manually removed.

## Virtual LAN (experimental)

Place a router and set the name, in-game PIN and subnet before joining. Each player should right-click their own powered-off tower, exit setup, then use the same router and select Wi-Fi or Cable. Hold an Ethernet cable for the wired option. Start a guest with E1000 support and DHCP. Use the assigned LAN IP and game port for direct connections. Internet NAT is a separate option. Connections are session-based and require loaded chunks.

LAN traffic travels through the Minecraft server. Use trusted peers and a unique game PIN, which is stored in the world. The network is limited to 16 connections per router with packet rate limits. Large transfers or latency-sensitive games may not work well.

## VoxelOS

Boot `VoxelOS-0.4.img` in BIOS mode with TCG and 128 MiB. This original 32-bit x86 kernel includes a fixed 640×480 VGA desktop, PS/2 input, a read-only FAT16 root directory preview on the primary IDE disk, E1000 DHCP and ping, and a persistent notebook. Click the centered taskbar icons or press F1 for Start. F2 opens Files, F3 Network, F4 Notes, F5 Calculator and F6 Paint. Use Ctrl+Tab to switch apps. Notes, drawings and the day/night theme autosave to a separate 1 MiB data disk per tower. Press Ctrl+S in Notes or Paint before switching off the PC. Move, minimize or maximize the active window. Try F3 and Enter on two freshly connected LAN guests using addresses .10 and .11. Use a full guest OS for games, USB storage and web browsing.

## USB drives (beta)

Craft a flash drive with an iron ingot in the top center, copper ingot / redstone / copper ingot across the middle and black dye in the bottom center. Shift-right-click air to cycle capacities from 4 MiB to 64 GiB. Use the drive on a powered-off PC to lock its capacity and attach it. Format the blank removable USB device inside the guest, keeping the system disk intact. Keep the item in your inventory until the guest shuts down. Give it to a friend in the same world to share files.

## Before you play

- This mod launches a separate QEMU process on the client. Use trusted media and an up-to-date runtime. The display and USB bridge use loopback sockets. Optional NAT permits access to the local network and internet. Windows WHPX is optional.
- One active VM per client. System disks and screen frames stay local. USB blocks travel through Forge and are stored in the server world. Administrators can read them. Only share content you have permission to distribute.
- Use on trusted servers with backups. Never mount duplicate copies of the same item concurrently. Large transfers can be slow. USB storage is subject to a shared world quota (64 GiB by default, configurable with `-Dvoxelpc.usbQuotaMiB=65536`). Deleting an item does not reclaim storage.
- Multiplayer USB transfers and high player counts still need playtesting. Please report the mod, Forge, host OS and QEMU versions when submitting issues.

## Licenses and sources

The mod and Boot Lab are MIT licensed. QEMU, its libraries and firmware retain their own licenses. The x86 emulator, `qemu-img`, dependencies, firmware, keymaps and notices are packaged under `voxelpc/runtime/win64/` inside the JAR. See `COPYING`, `COPYING.LIB`, `SOURCES.txt` and `share/edk2-licenses.txt` there. [Stefan Weil’s QEMU for Windows page](https://qemu.weilnetz.de/w64/) lists the 11.2.0 build, checksums, source repositories and build instructions. The JAR also includes the EDK II firmware template notices.
