"""Feed the controller's published frames into the local emulator camera."""
import fcntl
from pathlib import Path
import subprocess
import tempfile
import time

SDK = Path.home() / "Library/Android/sdk"
ADB = [str(SDK / "platform-tools/adb"), "-s", "emulator-5564"]
CACHE = Path.home() / "Library/Caches/FrameCamera"
PACKAGE = "personal.framecamera"


def adb(*args):
    return subprocess.run(ADB + list(args), stdout=subprocess.PIPE,
                          stderr=subprocess.DEVNULL, timeout=8, check=True).stdout


def varint(n):
    encoded = bytearray()
    while n >= 128:
        encoded.append(128 | (n & 127))
        n >>= 7
    encoded.append(n)
    return bytes(encoded)


def reload_scene(discovery, scene_mode):
    config = f"version = 1\nscene.mode = {scene_mode}\n".encode()
    message = b"\x0a" + varint(len(config)) + config
    packet = b"\x00" + len(message).to_bytes(4, "big") + message
    url = ("http://127.0.0.1:" + discovery["grpc.port"]
           + "/android.emulation.control.incubating.VirtualSceneService/reloadEnvironment")
    with tempfile.NamedTemporaryFile(dir=CACHE) as request:
        request.write(packet)
        request.flush()
        cmd = ["/usr/bin/curl", "--noproxy", "*", "--http2-prior-knowledge",
               "--silent", "--show-error", "--fail", "--max-time", "5",
               "-H", "content-type: application/grpc", "-H", "te: trailers",
               "-K", "-", "--data-binary", "@" + request.name, url]
        auth = 'header = "authorization: Bearer ' + discovery["grpc.token"] + '"\n'
        result = subprocess.run(cmd, input=auth.encode(), capture_output=True, check=True)
        if result.stdout != b"\0\0\0\0\2\x08\x01":
            raise RuntimeError("Emulator rejected the camera frame")


def reload_frame(discovery, frame):
    reload_scene(discovery, f"imagefile:{frame}")


def set_orientation(mode):
    # Rotate the virtual handset itself so Camera records the requested JPEG orientation.
    for _ in range(5):
        line = adb("emu", "sensor", "get", "acceleration").decode().splitlines()[0]
        x, y, _ = map(float, line.split("=")[1].split(":"))
        if (mode == b"P" and y > 8) or (mode == b"L" and x < -8):
            return
        adb("emu", "rotate")
        time.sleep(0.35)
    raise RuntimeError("Camera orientation did not settle")


def main():
    CACHE.mkdir(mode=0o700, parents=True, exist_ok=True)
    lock = (CACHE / "bridge.lock").open("w")
    try:
        fcntl.flock(lock, fcntl.LOCK_EX | fcntl.LOCK_NB)
    except BlockingIOError:
        return
    ini = Path(adb("emu", "avd", "discoverypath").decode().splitlines()[0])
    discovery = dict(line.split("=", 1) for line in ini.read_text().splitlines() if "=" in line)
    if "grpc.token" not in discovery:
        raise SystemExit("Close the emulator and start it with start-emulator.command.")
    last = None
    orientation = None
    slot = 0
    while ini.exists():
        try:
            version = adb("exec-out", "run-as", PACKAGE, "cat", "files/revision").strip()
            parts = version.split()
            mode = parts[0] if len(parts) >= 2 else b"L"
            if mode in (b"L", b"P") and parts and parts[-1].isdigit() and last != version:
                if mode != orientation:
                    set_orientation(mode)
                    orientation = mode
                if len(parts) == 3 and parts[1] == b"off":
                    # Feed off: hand the back camera back to the emulator's own
                    # live virtual scene instead of injecting a still frame.
                    reload_scene(discovery, "default")
                    last = version
                    continue
                data = adb("exec-out", "run-as", PACKAGE, "cat", "files/frame.jpg")
                if data.startswith(b"\xff\xd8") and data.endswith(b"\xff\xd9"):
                    frame = CACHE / f"frame-{slot}.jpg"
                    frame.write_bytes(data)
                    reload_frame(discovery, frame)
                    last = version
                    slot ^= 1
        except (subprocess.SubprocessError, OSError, RuntimeError) as error:
            if isinstance(error, RuntimeError):
                print(error, flush=True)
        time.sleep(0.08)


if __name__ == "__main__":
    main()
