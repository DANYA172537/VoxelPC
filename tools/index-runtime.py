from pathlib import Path
import hashlib
resources=Path(__file__).resolve().parent.parent/"src/main/resources/voxelpc/runtime"
root=resources/"win64"
entries=[]
for file in sorted(root.rglob("*")):
    if not file.is_file(): continue
    path=file.relative_to(root).as_posix()
    checksum=hashlib.sha256(file.read_bytes()).hexdigest()
    entries.append(f"{checksum} {file.stat().st_size} {path}\n")
assert len(entries)>=180
(resources/"win64.index").write_bytes("".join(entries).encode("ascii"))
print("Bundled files",len(entries))
