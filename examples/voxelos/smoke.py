"""Exercise a real VoxelOS boot and second-boot recovery, using temporary disks only.

Run with Python 3.10+ and Pillow, passing the path to qemu-system-x86_64.
The generated PNG evidence lives in build/voxelos-smoke.
"""
from pathlib import Path
from subprocess import Popen, PIPE, DEVNULL
import sys
import tempfile
import time
from PIL import Image

root = Path(__file__).resolve().parents[2]
out = root / "build/voxelos-smoke"
boot = root / "src/main/resources/voxelpc/voxelos.img"
out.mkdir(exist_ok=True, parents=True)
qemu = Path(sys.argv[1]).resolve()


class Machine:
    def __init__(self, data=None):
        args = [str(qemu), "-m", "128", "-cpu", "max", "-vga", "std", "-display", "none",
                "-monitor", "stdio", "-usb", "-device", "usb-tablet", "-boot", "a",
                "-drive", f"if=floppy,format=raw,readonly=on,file={boot}",
                "-drive", f"if=ide,index=0,format=raw,snapshot=on,file={master}",
                "-nic", "user,model=e1000"]
        if data:
            args.extend(["-drive", f"if=ide,index=1,format=raw,file={data}"])
        self.p = Popen(args, cwd=out, stdin=PIPE, stdout=DEVNULL, text=True)

    def __enter__(self):
        time.sleep(3)
        try:
            for _ in range(40):
                if self.snap("boot").getpixel((0, 440)) == (224, 237, 252):
                    return self
        except Exception:
            self.__exit__()
            raise
        self.__exit__()
        raise AssertionError("Desktop did not boot")

    def __exit__(self, *args):
        if self.p.poll() is None:
            self.cmd("quit")
        self.p.wait(timeout=8)
        assert self.p.returncode == 0

    def cmd(self, command, delay=0.32):
        self.p.stdin.write(command + "\n")
        self.p.stdin.flush()
        time.sleep(delay)

    def keys(self, *keys):
        for key in keys:
            self.cmd("sendkey " + key + " 40")

    def snap(self, name):
        if name != "boot":
            time.sleep(1.4)
        file = out / (name + ".png")
        if file.exists():
            file.unlink()
        self.cmd(f"screendump {file.name} -f png", 0.22)
        for _ in range(20):
            try:
                with Image.open(file) as img:
                    if img.height > 440:
                        return img.convert("RGB")
                    return Image.new("RGB", (640, 480))
            except OSError:
                time.sleep(0.05)
        raise AssertionError(f"Screenshot {name} failed")


with tempfile.TemporaryDirectory(dir=out) as tmp:
    disk = Path(tmp) / "data.raw"
    master = Path(tmp) / "master.raw"
    if master.exists():
        raise RuntimeError(f"Remove leftover smoke-test fixture {master} first")
    try:
        master.write_bytes(bytes(1 << 20))
        disk.write_bytes(b"VOXELDATA04".ljust(1 << 20, b"\x00"))
        with Machine(disk) as vm:
            vm.snap("home")
            for i, name in enumerate(("start", "files", "lan", "notes"), start=1):
                vm.keys(f"f{i}")
                vm.snap(name)
            vm.keys("shift-v", "o", "x", "e", "l", "left", "backspace", "e", "ctrl-s", "home")
            vm.snap("edited")
            vm.keys("f5", "1", "2", "slash", "5", "ret")
            vm.snap("calc")
            vm.keys("slash", "0", "ret")
            vm.snap("zero")
            vm.keys("f6")
            vm.cmd("mouse_button 1")
            vm.cmd("mouse_move 72 -50")
            vm.cmd("mouse_move 60 73")
            vm.cmd("mouse_button 0")
            vm.keys("ctrl-s")
            vm.snap("paint")
            vm.keys("ctrl-z")
            vm.snap("undo")
            vm.keys("ctrl-z", "ctrl-s", "f1", "right", "ret", "esc", "esc")
            time.sleep(3)
            vm.snap("night")
        raw = disk.read_bytes()
        assert raw.startswith(b"VOXELDATA04".ljust(512, b"\x00"))
        assert b"Voxel" in raw, "No note data"
        for slot in (1, 129, 257):
            assert any(raw[i*512:i*512+4] == b"VS04" for i in (slot, slot+64)), "Missing saved object"
        with Machine(disk) as vm:
            vm.snap("restored")
            vm.keys("f4")
            vm.snap("restored-notes")
            vm.keys("f6")
            vm.snap("restored-paint")
        def crop(name, rect):
            with Image.open(out / (name + ".png")) as img:
                return img.crop(rect).tobytes()
        assert crop("edited", (135, 126, 189, 154)) == crop("restored-notes", (135, 126, 189, 154))
        assert crop("night", (350, 70, 440, 175)) == crop("restored", (350, 70, 440, 175))
        assert crop("night", (350, 70, 440, 175)) != crop("home", (350, 70, 440, 175))
        assert crop("paint", (350, 145, 429, 260)) == crop("restored-paint", (350, 145, 429, 260))
        assert crop("paint", (350, 145, 429, 260)) != crop("undo", (350, 145, 429, 260))
        with Machine() as vm:
            vm.keys("f4", "r", "a", "m", "ctrl-s")
            vm.snap("ram")
        print(f"Boot, local storage and standalone checks passed. See {out}")
    finally:
        master.unlink(missing_ok=True)
