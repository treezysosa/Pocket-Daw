"""Verify Android packages without depending on a connected device or a signing key."""
import os
from pathlib import Path
import struct
import subprocess
import zipfile

tools = Path(os.environ["ANDROID_HOME"]) / "build-tools/35.0.0"
root = Path("app/build/outputs")
apk = root / "apk/release/app-release-unsigned.apk"
if not apk.exists():
    apk = apk.with_name("app-release.apk")
bundle = root / "bundle/release/app-release.aab"


def check_elf(data):
    assert data[:6] == b"\x7fELF\x02\x01", "expected ELF64 little endian"
    offset, = struct.unpack_from("<Q", data, 32)
    stride, count = struct.unpack_from("<HH", data, 54)
    loads = []
    for i in range(count):
        header = offset + stride * i
        kind, = struct.unpack_from("<I", data, header)
        if kind == 1:
            address, virtual = struct.unpack_from("<QQ", data, header + 8)
            align, = struct.unpack_from("<Q", data, header + 48)
            loads.append(align)
            assert align >= 16384 and (address - virtual) % 16384 == 0, loads
    assert loads


def verify(package, prefix):
    with zipfile.ZipFile(package) as archive:
        assert archive.testzip() is None
        names = archive.namelist()
        assert not any(n.endswith((".jks", ".keystore", ".p12", ".psdaw")) for n in names)
        for notice in ("runtime.txt", "LLVM-runtime.txt", "signalsmith-stretch.txt", "signalsmith-linear.txt"):
            assert prefix + "assets/licenses/" + notice in names
        assert prefix + "assets/licenses/jump3r-1.0.5-sources.zip" in names
        libs = {}
        for name in names:
            if name.startswith(prefix + "lib/") and name.endswith(".so"):
                data = archive.read(name)
                check_elf(data)
                libs[name[len(prefix):]] = data
        for abi in ("arm64-v8a", "x86_64"):
            assert f"lib/{abi}/libpocket.so" in libs
        print(package.name, package.stat().st_size, "bytes,", len(libs), "aligned libraries")
        return libs


assert verify(apk, "") == verify(bundle, "base/")
subprocess.run([tools / "zipalign", "-c", "-P", "16", "4", apk], check=True)
metadata = subprocess.check_output([tools / "aapt", "dump", "badging", apk], text=True)
for item in ("package: name='studio.pocket.daw'", "sdkVersion:'29'", "targetSdkVersion:'35'",
             "launchable-activity: name='studio.pocket.MainActivity'"):
    assert item in metadata, item
assert "application-debuggable" not in metadata
print(metadata.splitlines()[0])

# Both distribution packages must contain the complete, unchanged factory kit.
import re
factory = Path("app/src/main/assets/drums")
expected = {f"{n}.wav" for n in range(250)}
assert {path.name for path in factory.glob("*.wav")} == expected
for package, prefix in ((apk, ""), (bundle, "base/")):
    with zipfile.ZipFile(package) as archive:
        for filename in expected:
            assert archive.read(prefix + "assets/drums/" + filename) == (factory / filename).read_bytes(), filename

config = Path("app/build.gradle.kts").read_text()
code = re.search(r'versionCode\s*=\s*(\d+)', config)[1]
version = re.search(r'versionName\s*=\s*"([^"]+)"', config)[1]
assert f"versionCode='{code}'" in metadata and f"versionName='{version}'" in metadata
permissions = set(re.findall(r"uses-permission(?:-sdk-\d+)?: name='([^']+)'", metadata))
assert {"android.permission.INTERNET", "android.permission.RECORD_AUDIO"} <= permissions
assert not permissions & {
    "android.permission.MANAGE_EXTERNAL_STORAGE", "android.permission.READ_EXTERNAL_STORAGE",
    "android.permission.WRITE_EXTERNAL_STORAGE", "android.permission.READ_MEDIA_AUDIO",
}, permissions
print("Factory WAVs, version and Android storage permission checks passed.")
