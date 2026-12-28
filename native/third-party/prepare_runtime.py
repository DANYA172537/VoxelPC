"""Stage VoxelPC's bundled runtime from a local, checksum-verified QEMU installer."""
import argparse
from pathlib import Path
import shutil
import tempfile

from verify import check, parse_index, sha, unpack_vendor


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--installer", type=Path, required=True)
    parser.add_argument("--sevenzip", default="7z", help="Path to 7-Zip CLI")
    args = parser.parse_args()
    repo = Path(__file__).resolve().parents[2]
    dest = repo / "src/main/resources/voxelpc/runtime"
    check(not dest.exists(), f"Destination already exists: {dest}")
    notice = (repo / "docs/QEMU-SOURCES.txt").read_bytes()
    index = (repo / "docs/win64.index").read_bytes()
    check(sha(index) == "2e69d95e97f9f5ca264b8eacca333768a812875c5ec4a6e6d631f7aa6b2eb67a",
          "Release index changed")
    with tempfile.TemporaryDirectory(prefix="vpc-", dir=repo / "native") as tmp:
        vendor, files = unpack_vendor(args, Path(tmp))
        check(parse_index(index) == {**files, "SOURCES.txt": (sha(notice), len(notice))},
              "Vendor manifest or source notice differs from the release index")
        staging = Path(tmp) / "runtime"
        for name in files:
            output = staging / "win64" / name
            output.parent.mkdir(parents=True, exist_ok=True)
            shutil.copyfile(vendor / name, output)
        (staging / "win64/SOURCES.txt").write_bytes(notice)
        (staging / "win64.index").write_bytes(index)
        staging.rename(dest)
    print(f"Prepared 186 QEMU files, source notice and runtime index in {dest}")


if __name__ == "__main__":
    main()
