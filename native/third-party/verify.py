"""Offline comparison of VoxelPC third-party resources with their upstream distributions.

Requires Python 3.11+ and a trusted 7-Zip CLI. No network requests. Does not run
the installer, extracted binaries, guest operating system, or mod.
"""
import argparse
import bz2
import hashlib
import os
from pathlib import Path
import shutil
import subprocess
import sys
import tempfile
import tomllib
import zipfile

SETUP_SHA512 = (
    "ce9e978ccf715a9cb987c7097ce7e99eb60567af771672eb215895943e89e3e0"
    "fa86dafa21394cd4dcfcb9b3f796515c43daa3dd1bef8983917bcc0466a6d2c8"
)
MANIFEST = "c5160afb81ec5c4cbd1b00d47fcc86f6f21c4c09214d2a506ee5204a1e3995e2"
TEMPLATE_BZ2 = "83470f393b9a200838b2292a65ca5708a109005d65a6422f3fa23cb21c8179b9"
TEMPLATE_FD = "5d2ac383371b408398accee7ec27c8c09ea5b74a0de0ceea6513388b15be5d1e"
EDK_NOTICE = "1ddeaed2e7d2e9ecb960bdfc1b8ee45387aff70d056d985d145949af3951657c"
ROOT = "voxelpc/runtime/win64/"
INDEX = "voxelpc/runtime/win64.index"
VARS = "voxelpc/edk2-i386-vars.fd"
LICENSE = "voxelpc/edk2-licenses.txt"
LEGACY = {"1.0.0", "1.1.0", "1.2.0", "1.3.0", "1.4.0", "1.4.1", "1.5.0",
          "1.6.0", "1.7.0", "1.7.1", "1.7.2"}
BUNDLED = {"1.7.3", "1.8.0"}


def check(ok, reason):
    if not ok:
        raise ValueError(reason)


def sha(data):
    return hashlib.sha256(data).hexdigest()


def parse_index(data):
    files = {}
    for line in data.decode("ascii").splitlines():
        digest, length, name = line.split(" ", 2)
        check(name not in files, f"Duplicate index name {name}")
        files[name] = (digest, int(length))
    return files


def unpack_vendor(args, tmp):
    with args.installer.open("rb") as f:
        digest = hashlib.file_digest(f, "sha512").hexdigest()
    check(digest == SETUP_SHA512, "Wrong QEMU installer SHA-512")
    print("PASS QEMU installer SHA-512")

    # The extraction list comes from this review package, never from the JAR.
    data = Path(__file__).with_name("qemu-files.txt").read_bytes().replace(b"\r\n", b"\n")
    check(sha(data) == MANIFEST, "qemu-files.txt changed")
    files = parse_index(data)
    check(len(files) == 186, "Wrong vendor file count")
    file_list = tmp / "paths.txt"
    file_list.write_text("".join(name.replace("/", os.sep) + "\n" for name in files),
                         encoding="ascii")
    out = tmp / "extracted"
    tool = shutil.which(args.sevenzip)
    check(tool, "7-Zip CLI missing. Supply --sevenzip PATH")
    subprocess.run([str(Path(tool).resolve()), "x", "-y", "-bd", "-bso0",
                    f"-o{out}", f"-i@{file_list}", str(args.installer.resolve())],
                   cwd=tmp, check=True)
    for name, (digest, length) in files.items():
        path = out / name
        check(path.stat().st_size == length and sha(path.read_bytes()) == digest,
              f"Unexpected extracted file {name}")
    print(f"PASS extracted {len(files)} original files from QEMU for Windows")
    return out, files


def verify(target, names, read, vendor, expected, template):
    check(len(names) == len(set(names)), "Duplicate file path")
    mod = tomllib.loads(read("META-INF/mods.toml").decode("utf-8"))["mods"][0]
    version = mod["version"]
    check(mod["modId"] == "voxelpc" and version in LEGACY | BUNDLED, "Unknown mod or version")
    check(read(VARS) == template, f"Different variable store in {target.name}")
    check(sha(read(LICENSE)) == EDK_NOTICE, "Different EDK II notices")
    runtime = {name for name in names if name.startswith("voxelpc/runtime/")}
    for name in names:
        if name.lower().endswith((".exe", ".dll", ".fd", ".bin", ".rom")):
            check(name == VARS or name in runtime, f"Unexpected native path {name}")
    if version in LEGACY:
        check(not runtime, f"Unexpected runtime in {version}")
        print(f"PASS {target.name} ({version}) EDK II template + notices, no bundled runtime")
        return

    allowed = {ROOT + name for name in expected} | {INDEX, ROOT + "SOURCES.txt"}
    check(runtime == allowed, f"Runtime paths differ: {sorted(runtime ^ allowed)}")
    entries = parse_index(read(INDEX))
    note = read(ROOT + "SOURCES.txt")
    check(entries.pop("SOURCES.txt") == (sha(note), len(note)), "SOURCES.txt index mismatch")
    check(entries == expected, "Bundled index does not match upstream manifest")
    for name in expected:
        check(read(ROOT + name) == (vendor / name).read_bytes(), f"Byte mismatch for {name}")
    print(f"PASS {target.name} ({version}) EDK II template + notices, "
          f"{len(expected)} QEMU files byte-identical, index consistent")


def main():
    p = argparse.ArgumentParser(description=__doc__)
    p.add_argument("--installer", type=Path, required=True, help="qemu-w64-setup-20261218.exe")
    p.add_argument("--template", type=Path, required=True, help="edk2-i386-vars.fd.bz2")
    p.add_argument("--sevenzip", default="7z", help="7z, 7zz or full path to the CLI executable")
    p.add_argument("targets", type=Path, nargs="+", help="JAR, JAR folder or src/main/resources")
    args = p.parse_args()
    compressed = args.template.read_bytes()
    check(sha(compressed) == TEMPLATE_BZ2, "Wrong compressed template")
    template = bz2.decompress(compressed)
    check(sha(template) == TEMPLATE_FD and len(template) == 540672, "Wrong template")
    print("PASS EDK II template SHA-256 before and after decompression")
    with tempfile.TemporaryDirectory(prefix="voxelpc-review-") as work:
        vendor, expected = unpack_vendor(args, Path(work))
        for target in args.targets:
            if target.is_dir() and (target / "META-INF/mods.toml").is_file():
                names = [f.relative_to(target).as_posix() for f in target.rglob("*") if f.is_file()]
                verify(target, names, lambda name: (target / name).read_bytes(),
                       vendor, expected, template)
                continue
            jars = sorted(target.glob("VoxelPC-*.jar")) if target.is_dir() else [target]
            check(jars, f"No VoxelPC JARs in {target}")
            for jar in jars:
                with zipfile.ZipFile(jar) as z:
                    names = [f.filename for f in z.infolist() if not f.is_dir()]
                    verify(jar, names, z.read, vendor, expected, template)


if __name__ == "__main__":
    try:
        main()
    except (ValueError, KeyError, IndexError, OSError, subprocess.CalledProcessError,
            zipfile.BadZipFile) as error:
        sys.exit(f"FAIL {error}")
