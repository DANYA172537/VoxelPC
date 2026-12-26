"""Build the Boot Lab disk images. Requires Python 3.9+, NASM, pycdlib 1.23.0.

    python -m pip install --target tools pycdlib==1.23.0
    python build.py

Place NASM on PATH, or unpack the Windows NASM 2.16.03 archive into tools/.
"""
import hashlib
import io
import os
from pathlib import Path
import shutil
import subprocess
import sys
import time
from unittest.mock import patch

HERE = Path(__file__).resolve().parent
TOOLS = HERE / "tools"
sys.path.insert(0, str(TOOLS))


def main():
    nasm = os.environ.get("NASM") or shutil.which("nasm")
    if not nasm:
        nasm = TOOLS / "nasm-2.16.03" / "nasm.exe"
    subprocess.run([nasm, "-f", "bin", "bootlab.asm", "-o", "bootlab.bin"],
                   cwd=HERE, check=True)
    sector = (HERE / "bootlab.bin").read_bytes()
    if len(sector) != 512 or sector[-2:] != b"\x55\xaa":
        raise ValueError("Invalid x86 boot sector")
    img = HERE / "bootlab.img"
    img.write_bytes(sector.ljust(1440 * 1024, b"\0"))

    import pycdlib
    cd = HERE / "bootlab.iso"
    # Fixed timestamps make the ISO independent of local time and file dates.
    with patch("time.time", return_value=1704067200), patch("time.localtime", time.gmtime):
        disc = pycdlib.PyCdlib()
        disc.new(vol_ident="VOXELPC_BOOT")
        disc.add_fp(io.BytesIO(sector), len(sector), iso_path="/BOOT.BIN;1")
        disc.add_eltorito("/BOOT.BIN;1", media_name="noemul", boot_load_size=1)
        disc.write(str(cd))
        disc.close()

    # Check the x86 El Torito entry, its checksum, and the actual payload.
    data = cd.read_bytes()
    toc = 17 * 2048
    assert data[toc:toc + 7] == b"\0CD001\x01"
    base = 2048 * int.from_bytes(data[toc + 71:toc + 75], "little")
    catalog = data[base:base + 64]
    assert catalog[:2] == b"\x01\0" and catalog[30:34] == b"\x55\xaa\x88\0"
    assert sum(int.from_bytes(catalog[i:i+2], "little") for i in range(0, 32, 2)) % 65536 == 0
    assert catalog[38:40] == b"\x01\0"
    offset = 2048 * int.from_bytes(catalog[40:44], "little")
    assert data[offset:offset + 512] == sector

    for file in (img, cd):
        print(file.name, file.stat().st_size, hashlib.sha256(file.read_bytes()).hexdigest())


if __name__ == "__main__":
    main()
