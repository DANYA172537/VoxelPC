# VoxelPC third-party binary origins

The Windows executables and libraries in VoxelPC 1.7.3 and 1.8.0 come from **Stefan Weil’s QEMU for Windows 11.2.0 build of 18 December 2026**. The two JARs contain the same 186 files from that installer. Each file was compared byte for byte with a fresh extraction of the checksum-verified installer. The mod distributes the selected files inside its JAR and leaves out the installer.

| VoxelPC releases examined | Third-party files |
| --- | --- |
| 1.0.0, 1.1.0, 1.2.0, 1.3.0, 1.4.0, 1.4.1, 1.5.0, 1.6.0, 1.7.0, 1.7.1, 1.7.2 | EDK II variable-store template and its notices. Players supply QEMU locally. |
| 1.7.3 and 1.8.0 | Same template and notices, plus the portable Windows x64 runtime listed below. |

## Windows x64 runtime

- [Original installer, qemu-w64-setup-20261218.exe](https://qemu.weilnetz.de/w64/qemu-w64-setup-20261218.exe) · 199,224,856 bytes
- [Publisher’s SHA-512 file](https://qemu.weilnetz.de/w64/qemu-w64-setup-20261218.sha512)
- [Publisher’s release directory and build notes](https://qemu.weilnetz.de/w64/)
- [Publisher’s current QEMU source branch](https://github.com/stweil/qemu/tree/ar7) and [Windows build script](https://raw.githubusercontent.com/stweil/qemu/ar7/make-installers-all)

The SHA-512 of the original installer matches the publisher’s checksum.

```text
ce9e978ccf715a9cb987c7097ce7e99eb60567af771672eb215895943e89e3e0fa86dafa21394cd4dcfcb9b3f796515c43daa3dd1bef8983917bcc0466a6d2c8
```

The emulator identifies itself as `11.2.0 (v11.2.0-12142-g6a538989ad)`. The source link in the original bundled `SOURCES.txt` uses an incorrect GitHub account. The publisher links to `stweil/qemu`, branch `ar7`. That branch moves over time and the abbreviated commit in the executable could not be resolved there during review. The exact binary reference is the dated installer above. This verification establishes identity with its contents and makes no claim of a reproducible build from a particular source revision.

### Matching files to the installer

Remove the JAR prefix `voxelpc/runtime/win64/` to obtain each original installer path. [qemu-files.txt](qemu-files.txt) lists SHA-256, length in bytes and relative path for every upstream file, including **114 DLLs**, two executables, 32 firmware and boot files, 34 keyboard layouts and four documentation or license files. All 186 files total 184,218,682 bytes.

| File within the runtime | SHA-256 |
| --- | --- |
| `qemu-system-x86_64.exe` | `c685be563d0e139596a8aa9ddb6be7236e205ab104b89a69a7798d1b319d11bc` |
| `qemu-img.exe` | `d248c5850385c93e74eeb6d33b86052733d03f4c73c89513757998de0ca00f9a` |
| `share/edk2-x86_64-code.fd` | `3c50ff1f61152d1d859c091714b2eb491fcaba53aefdb6449714de12cc31dfae` |

The VoxelPC project adds a source note at `voxelpc/runtime/win64/SOURCES.txt`. The project-generated `voxelpc/runtime/win64.index` therefore has 187 entries. The original license material in the runtime includes `COPYING`, `COPYING.LIB`, `README.rst` and `share/edk2-licenses.txt`. The third-party files retain their own licenses.

On Windows x64 the client can unpack the runtime under the game's `voxelpc/runtime/` folder when a local QEMU installation is unavailable. When the player starts a PC, the mod can use `qemu-img.exe` to create its virtual disk and launches `qemu-system-x86_64.exe` as a separate process. The verifier below does neither.

## Separate EDK II variable-store template

The fallback template in `voxelpc/edk2-i386-vars.fd` comes from the [QEMU v9.2.0 firmware distribution](https://github.com/qemu/qemu/tree/v9.2.0/pc-bios). Decompressing the upstream file once with bzip2 reproduces the complete template in each of the 13 JARs. The template is separate from the UEFI executable firmware in the Windows installer.

| Reference | Bytes | SHA-256 |
| --- | ---: | --- |
| [Original edk2-i386-vars.fd.bz2](https://raw.githubusercontent.com/qemu/qemu/v9.2.0/pc-bios/edk2-i386-vars.fd.bz2) | 190 | `83470f393b9a200838b2292a65ca5708a109005d65a6422f3fa23cb21c8179b9` |
| `voxelpc/edk2-i386-vars.fd` after decompression | 540,672 | `5d2ac383371b408398accee7ec27c8c09ea5b74a0de0ceea6513388b15be5d1e` |
| [Original edk2-licenses.txt](https://raw.githubusercontent.com/qemu/qemu/v9.2.0/pc-bios/edk2-licenses.txt) matching `voxelpc/edk2-licenses.txt` | 42,903 | `1ddeaed2e7d2e9ecb960bdfc1b8ee45387aff70d056d985d145949af3951657c` |

## Repeat the comparison offline

1. Download the exact installer and the compressed EDK II template linked above. Leave the installer unopened.
2. Use Python 3.11 or newer and a trusted [7-Zip](https://www.7-zip.org/) command-line executable with NSIS extraction support. The Windows check used 7-Zip 26.06 and Python 3.12.
3. Put the downloaded files, [verify.py](verify.py), [qemu-files.txt](qemu-files.txt) and a VoxelPC JAR in one folder. Run this command in that folder. Adjust the 7-Zip path and JAR filename as needed.

```powershell
python verify.py --sevenzip "C:\Program Files\7-Zip\7z.exe" --installer qemu-w64-setup-20261218.exe --template edk2-i386-vars.fd.bz2 VoxelPC-1.20.1-forge-1.7.3.jar
```

The last argument can also be a directory containing `VoxelPC-*.jar` releases or a source tree's `src/main/resources` directory. Multiple targets are accepted. On systems using the standalone 7-Zip CLI, use `--sevenzip 7zz`.

The script checks the compressed and decompressed template, checks the complete installer against its SHA-512, extracts only the listed paths into a temporary directory, verifies their SHA-256 hashes and compares the bytes to the supplied JARs or resource tree. It checks that the runtime index matches the upstream files and the project’s own source note. The script performs no downloads or uploads and never executes the mod, the installer or the bundled programs. Success exits with status 0. A mismatch exits with a nonzero status.

This comparison covers third-party files. The VoxelPC Java code and the guest images `voxelpc/bootlab.img` and `voxelpc/voxelos.img` are project components and fall outside this check.
