# VoxelPC guest image sources

Boot Lab and VoxelOS are bootable x86 guest programs for the emulated PC. These sources are licensed under the [MIT License](LICENSE). The host emulator, its libraries and firmware have separate origins and licenses.

These five source trees reproduce all 20 guest floppy image entries across 13 VoxelPC releases. Each image is exactly 1,474,560 bytes. [RELEASES.tsv](RELEASES.tsv) records the JAR filename, resource path, build output and SHA-256 digest of each image. [SHA256SUMS](SHA256SUMS) lists the five distinct image hashes.

| Guest | VoxelPC releases | Original source archive | Entry point |
| --- | --- | --- | --- |
| Boot Lab | All 13 versions from 1.0.0 through 1.8.0 | VoxelPC-Source.zip | [bootlab.asm](bootlab/bootlab.asm) |
| VoxelOS 0.1 | 1.5.0 | VoxelPC-Source-1.5.0.zip | [voxelos.asm](voxelos-0.1/voxelos.asm) |
| VoxelOS 0.2 | 1.6.0 | VoxelPC-Source-1.6.0.zip | [boot.asm](voxelos-0.2/boot.asm) and [kernel.c](voxelos-0.2/kernel.c) |
| VoxelOS 0.3 | 1.7.0, 1.7.1, 1.7.2, 1.7.3 | VoxelPC-Source-1.7.2.zip | [boot.asm](voxelos-0.3/boot.asm) and [kernel.c](voxelos-0.3/kernel.c) |
| VoxelOS 0.4 | 1.8.0 | VoxelPC-Source-1.8.0.zip | [boot.asm](voxelos-0.4/boot.asm) and [kernel.c](voxelos-0.4/kernel.c) |

The source files came from the original archives' `examples/bootlab` and `examples/voxelos` directories. The screenshots, Minecraft mod, Java, Gradle, QEMU and original archives are all optional for rebuilding these images. The Python script uses only the standard library and the local build tools. It does not download or execute a guest image.

## Reproduce the release bytes

Use the following toolchain on Windows x64. Other compiler versions may emit different machine code.

| Tool | Version used for the verified build |
| --- | --- |
| Python | 3.12.10 |
| NASM | 2.16.03, Windows x64 |
| GCC | MSYS2 UCRT64 `mingw-w64-ucrt-x86_64-gcc` 16.2.0-6 |
| GNU ld and objcopy | MSYS2 UCRT64 `mingw-w64-ucrt-x86_64-binutils` 2.47-4, reporting 2.47.20260726 |

From this directory, with those tools on PATH, run the following command in PowerShell.

```powershell
python .\build.py
```

You can also supply the tool locations explicitly and keep the outputs. Replace the NASM location with the path to your local copy.

```powershell
python .\build.py --toolchain C:\msys64\ucrt64\bin --nasm C:\Tools\nasm.exe --out .\images
```

Each image is built in a fresh temporary directory. The script exits with an error on any unexpected image size, SHA-256 mismatch or tool failure. The default run prints five verified digests and discards all temporary files.

## Compare directly with a release

Pass a single original JAR or a directory containing all 13 JARs with the filenames in [RELEASES.tsv](RELEASES.tsv). These examples assume the tools are on PATH.

```powershell
python .\build.py --jars .\releases\VoxelPC-1.20.1-forge-1.8.0.jar
python .\build.py --jars .\releases
```

The comparison reads uncompressed JAR entries, checks the expected set of image names and compares every byte with the freshly built output. The full comparison was verified against all 13 local release JARs.

## How the images are constructed

* NASM builds Boot Lab's 512-byte BIOS sector. The builder pads the remainder of the floppy with zeroes.
* NASM assembles VoxelOS 0.1's BIOS loader and real-mode shell as one flat image, including padding.
* For VoxelOS 0.2 through 0.4, GCC compiles the freestanding 32-bit C kernel. GNU ld links it using that version's `link.ld`. GNU objcopy extracts the linked section as `kernel.bin`. NASM embeds those bytes into the flat floppy using `boot.asm`. The intermediate PE file stays in the temporary build directory. [build.py](build.py) records the exact command lines.
