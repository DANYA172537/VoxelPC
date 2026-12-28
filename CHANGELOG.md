# VoxelPC 1.8.0 — Alpha

Minecraft Java 1.20.1 · Forge 47.2–47.x · Java 17

- VoxelOS 0.4 ships with a new desktop, a day/night theme, a decimal calculator and a 16-color drawing app. Notes, drawings and the theme can survive shutdown. Each tower gets its own 1 MiB data volume when booting the included 0.4 image.
- Press M in setup to filter boot media by name or type. P opens four hardware presets. F5 refreshes the list. Existing towers keep their boot selection. Choose the VoxelOS preset to switch to 0.4.
- Disk tools creates offline backups. Restore checks every incoming file, backs up the current disk and requires confirmation. Keep enough free space for two full copies.
- F7 hides the toolbar, F8 releases input, F9 sends special keys to the guest. Choose Fit or Pixel scaling. Releasing focus also releases held guest keys and mouse buttons.
- Keep just the 1.8.0 JAR in mods. Windows x64 includes the portable QEMU runtime. Other client platforms require local QEMU. Back up worlds and the voxelpc folder before updating.

# VoxelPC 1.7.3 — Alpha

Minecraft Java 1.20.1 · Forge 47.2 or later in the 47.x series · Java 17

- Windows x64 clients can now use a single JAR containing VoxelOS 0.3, Boot Lab and the complete QEMU 11.2.0 runtime for x86 guests.
- Opening the first tower checks for a local QEMU build. If none is found on Windows x64, the client extracts the bundled runtime in the background into a versioned directory under `minecraft/voxelpc/runtime/`. This works offline without downloads, an installer or administrator privileges.
- A new tower defaults to `VoxelOS-0.3.img` with BIOS and TCG. The guest starts only after you click **Start PC**. You can still choose your own bootable ISO in `minecraft/voxelpc/images/`.
- External QEMU builds remain supported through `minecraft/voxelpc/qemu/` and the `-Dvoxelpc.qemu` JVM option. Clients on other platforms need a compatible local QEMU. Dedicated servers do not need QEMU.
- QEMU and its dependencies retain their own licenses. The Windows bundle and notices are in `voxelpc/runtime/win64/` inside the JAR. [QEMU for Windows](https://qemu.weilnetz.de/w64/) provides the Windows build and links to its sources.

## Upgrading to 1.7.3

Shut down all guests and back up your world and local `minecraft/voxelpc/machines/` folder. Replace the 1.7.2 JAR with 1.7.3 in `mods` on each client and server. Keep only one VoxelPC JAR. Existing system disks remain local. The server needs write access to its world folder.

## VoxelPC 1.7.2 — Alpha

Align the initial relative PS/2 pointer with the VoxelOS 0.3 desktop. Hide the host pointer over the guest display and restore it on exit or when moving over the controls.

## VoxelPC 1.7.1 — Alpha

Right-click RAM, vCPU, new disk capacity or the boot image to cycle backwards. Left-click cycles forwards.

## VoxelPC 1.7.0 — Alpha

VoxelOS 0.3 brings a centered taskbar, Start menu, desktop shortcuts, clock, network indicator and movable windows. One window is visible at a time. Boot the new floppy with BIOS and TCG.

## VoxelPC 1.6.0 — Alpha

Adds VoxelOS 0.2, a graphical 32-bit x86 guest with PS/2 input, read-only IDE FAT16 previews, E1000 DHCP and ICMP, and RAM-only notes. Boot the new image with BIOS and TCG. Existing disks and VoxelOS 0.1 images are left intact.

## VoxelPC 1.5.0 — Alpha

Adds an in-game router panel, Wi-Fi and Ethernet links, per-router DHCP, and VoxelOS 0.1 with a custom BIOS loader and real-mode kernel. Multiplayer LAN gameplay is experimental. Back up your world before testing.

## VoxelPC 1.4.1 — Beta

Minecraft Java 1.20.1 · Forge 47.4.28 · Java 17 · Client and server required

- Craft a USB drive, choose its capacity from 4 MiB to 64 GiB and use it on a powered-off PC. The first connection fixes its size.
- USB data stays in the world. Move the item between machines or give it to a friend after shutting down the guest.
- Server storage uses 1 MiB segments, a shared quota and a background I/O worker. A request that would exceed the quota at a segment boundary is rejected before writing either segment.
- Select a preferred guest resolution, including custom dimensions. The guest display driver chooses the active mode.

## Known limitations

Use trusted servers and trusted disk images. A blank USB device needs a filesystem. USB hot-plug and simultaneous access to duplicate drives are unsupported. The shared storage quota does not shrink when an item is lost. A dropped item, server disconnect or quota error during writes can cause filesystem errors. Keep separate backups. Large transfers can be slow.
