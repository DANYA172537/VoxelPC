"""Rebuild VoxelPC's first-party guest floppy images from source, then verify them."""
import argparse
import csv
from hashlib import sha256
import os
from pathlib import Path
import shutil
import subprocess
from tempfile import TemporaryDirectory
from zipfile import ZipFile


ROOT = Path(__file__).resolve().parent
FLOPPY_SIZE = 1474560


def compile_image(name, directory, nasm):
    source = ROOT / Path(name).stem
    for path in source.iterdir():
        if path.suffix in {".c", ".asm", ".ld", ".h"}:
            shutil.copyfile(path, directory / path.name)

    def run(*args):
        subprocess.run(args, cwd=directory, check=True)

    if name == "bootlab.img":
        run(nasm, "-f", "bin", "bootlab.asm", "-o", "sector.bin")
        sector = (directory / "sector.bin").read_bytes()
        if len(sector) != 512:
            raise ValueError("Expected a single Boot Lab boot sector")
        return sector.ljust(FLOPPY_SIZE, b"\x00")
    if name == "voxelos-0.1.img":
        run(nasm, "-f", "bin", "voxelos.asm", "-o", name)
    else:
        run("gcc", "-m32", "-Os", "-ffreestanding", "-fno-stack-protector",
            "-fno-asynchronous-unwind-tables", "-fno-ident", "-Wall", "-Werror",
            "-c", "kernel.c", "-o", "kernel.o")
        run("ld", "-mi386pe", "--image-base", "0", "--disable-reloc-section",
            "-T", "link.ld", "kernel.o", "-o", "kernel.pe")
        run("objcopy", "-O", "binary", "-j", ".text", "kernel.pe", "kernel.bin")
        run(nasm, "-f", "bin", "boot.asm", "-o", name)
    return (directory / name).read_bytes()


def verify_jars(folder, images):
    expected = {}
    with (ROOT / "RELEASES.tsv").open(encoding="ascii", newline="") as table:
        for row in csv.DictReader(table, delimiter="\t"):
            image = images[row["image"]]
            if sha256(image).hexdigest() != row["sha256"]:
                raise ValueError(f"Inconsistent release manifest for {row['image']}")
            expected.setdefault(row["jar"], {})[row["entry"]] = image
    selected = {folder.name: folder} if folder.is_file() else {
        jar: folder / jar for jar in expected
    }
    for jar, path in selected.items():
        with ZipFile(path) as archive:
            names = [n for n in archive.namelist() if n.lower().endswith(".img")]
            if sorted(names) != sorted(expected[jar]):
                raise ValueError(f"{jar} has unexpected guest images")
            for name, data in expected[jar].items():
                if archive.read(name) != data:
                    raise ValueError(f"Mismatch in {jar} for {name}")
            print(f"OK {jar} ({len(names)} guest images)")


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--toolchain", type=Path, help="MSYS2 UCRT64 bin directory")
    parser.add_argument("--nasm", type=Path, help="Path to NASM, otherwise use PATH")
    parser.add_argument("--out", type=Path, help="Also write the five verified images here")
    parser.add_argument("--jars", type=Path, help="Compare a named JAR or a folder with all 13 releases")
    args = parser.parse_args()
    if args.toolchain:
        os.environ["PATH"] = str(args.toolchain.resolve()) + os.pathsep + os.environ["PATH"]
    nasm = str(args.nasm.resolve()) if args.nasm else "nasm"
    images = {}
    for line in (ROOT / "SHA256SUMS").read_text(encoding="ascii").splitlines():
        digest, name = line.split()
        with TemporaryDirectory() as temp:
            image = compile_image(name, Path(temp), nasm)
        actual = sha256(image).hexdigest()
        if len(image) != FLOPPY_SIZE or digest != actual:
            raise ValueError(f"{name}: expected {digest}, got {actual} ({len(image)} bytes)")
        print(f"OK {actual}  {name}")
        images[name] = image
    if args.jars:
        verify_jars(args.jars, images)
    if args.out:
        args.out.mkdir(parents=True, exist_ok=True)
        for name, image in images.items():
            (args.out / name).write_bytes(image)


if __name__ == "__main__":
    main()
