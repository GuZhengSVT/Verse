"""Check APK ZIP and ELF alignment using the Android SDK and NDK installed on the host."""

from pathlib import Path
import argparse
import os
import re
import shutil
import subprocess
import tempfile
import zipfile


def tool(name, sdk, pattern):
    path = shutil.which(name)
    if path:
        return path
    choices = sorted(sdk.glob(pattern))
    if not choices:
        raise SystemExit(f"Cannot locate {name}. Check ANDROID_HOME, the NDK and PATH.")
    return choices[-1]


def check_apk(apk):
    sdk = Path(os.environ.get("ANDROID_HOME") or os.environ.get("ANDROID_SDK_ROOT", ""))
    zipalign = tool("zipalign", sdk, "build-tools/*/zipalign")
    readelf = tool("llvm-readelf", sdk, "ndk/*/toolchains/llvm/prebuilt/*/bin/llvm-readelf")
    subprocess.run([zipalign, "-c", "-P", "16", "4", apk], check=True)
    print(f"{apk} ({apk.stat().st_size:,} bytes) · ZIP alignment OK")
    with zipfile.ZipFile(apk) as archive, tempfile.TemporaryDirectory() as folder:
        libs = [name for name in archive.namelist() if name.endswith(".so")]
        if not any(name.endswith("/libsqliteJni.so") for name in libs):
            raise SystemExit("Missing bundled SQLite")
        for name in libs:
            path = Path(folder) / "library.so"
            path.write_bytes(archive.read(name))
            headers = subprocess.check_output([readelf, "-lW", path], text=True)
            alignments = [int(line.split()[-1], 0) for line in headers.splitlines() if re.match(r"^\s*LOAD\s", line)]
            if not alignments or min(alignments) < 16384:
                raise SystemExit(f"Invalid ELF alignment for {name}: {alignments}")
            print(f"  {name} · minimum LOAD alignment {min(alignments)}")


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("apk", type=Path, nargs="+")
    for file in parser.parse_args().apk:
        check_apk(file)
