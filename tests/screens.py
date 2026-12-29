"""Exercise the installed build on a disposable CI emulator."""
from pathlib import Path
import re
import subprocess
import time
import xml.etree.ElementTree as ET

out = Path("screens")
out.mkdir(exist_ok=True)


def adb(*args):
    return subprocess.check_output(["adb", *args])


def layout(size):
    adb("shell", "wm", "size", size)
    time.sleep(2)


def capture(name):
    (out / (name + ".png")).write_bytes(adb("exec-out", "screencap", "-p"))


def find(label, retry=True):
    adb("shell", "uiautomator", "dump", "/sdcard/window.xml")
    xml = adb("exec-out", "cat", "/sdcard/window.xml")
    nodes = list(ET.fromstring(xml).iter("node"))
    if retry and any(n.get("package") == "android" and "Quickstep" in n.get("text", "") for n in nodes):
        tap("Wait", retry=False)
        time.sleep(2)
        return find(label, retry=False)
    for node in nodes:
        if label in (node.get("text"), node.get("content-desc")):
            return [int(x) for x in re.findall(r"\d+", node.get("bounds"))]
    raise AssertionError(f"Missing {label}: {xml!r}")


def tap(label, retry=True):
    x, y, right, bottom = find(label, retry)
    adb("shell", "input", "tap", str((x + right) // 2), str((y + bottom) // 2))
    time.sleep(.6)


adb("install", "-r", "app/build/outputs/apk/debug/app-debug.apk")
try:
    adb("shell", "wm", "density", "240")
    layout("600x1320")
    adb("shell", "am", "start", "-W", "-n", "studio.pocket.daw/studio.pocket.MainActivity")
    time.sleep(3)
    find("Increase tempo")
    capture("phone")
    tap("Increase tempo")
    find("121")
    tap("Simple")
    tap("Play")
    tap("Mixer")
    capture("mixer")
    tap("Mute")
    find("Unmute")
    tap("Pause")
    tap("Resume")
    find("Pause")
    tap("Settings")
    find("Advanced mode")
    tap("Home")
    find("121")
    layout("1320x600")
    capture("landscape")
    layout("1800x1200")
    find("Advanced")
    find("121")
    capture("tablet")
    layout("1050x1150")
    capture("foldable-size")
    layout("600x1320")
    tap("Projects")
    tap("Save")
    tap("OK")
    tap("Save as")
    tap("Confirm")
    tap("OK")
    find("Untitled copy")
    capture("projects")
    tap("Home")
    tap("Increase tempo")
    find("122")
    adb("shell", "am", "force-stop", "studio.pocket.daw")
    adb("shell", "am", "start", "-W", "-n", "studio.pocket.daw/studio.pocket.MainActivity")
    time.sleep(2)
    find("Untitled copy")
    find("122")
    tap("Projects")
    tap("Open")
    tap("Home")
    find("121")
    tap("Playlist")
    tap("+ Pattern")
    tap("Add pattern")
    tap("Duplicate")
    find("Timeline, 3 tracks, 2 clips")
    tap("Split")
    find("Timeline, 3 tracks, 3 clips")
    tap("Undo")
    find("Timeline, 3 tracks, 2 clips")
    tap("Redo")
    find("Timeline, 3 tracks, 3 clips")
    capture("playlist")
    tap("Play")
    find("Pause")
    capture("playing")
    tap("Pause")
    find("Resume")
    layout("1800x1500")
    find("Timeline, 3 tracks, 3 clips")
    tap("Marker")
    tap("Set marker")
    x, y, _, _ = find("Timeline, 3 tracks, 3 clips")
    # Place a second pattern on the second lane, at the first beat.
    adb("shell", "input", "tap", str(x + 125), str(y + 210))
    time.sleep(.5)
    tap("+ Pattern")
    tap("Add pattern")
    find("Timeline, 3 tracks, 4 clips")
    tap("Shorten")
    tap("Extend")
    capture("arrangement")
    tap("Piano roll")
    left, top, right, bottom = find("Note grid, 1 notes")
    # A few unconnected pitch targets check different keys and time columns.
    for col, row in [(2, 7), (4, 5), (4, 8), (8, 3), (11, 6)]:
        px = left + 72 + int((right - left - 72) * (col + .45) / 16)
        py = top + 39 + 36 * row + 18
        adb("shell", "input", "tap", str(px), str(py))
        time.sleep(.45)
    find("Note grid, 6 notes")
    tap("Longer")
    tap("Undo")
    tap("Redo")
    tap("C Major")
    tap("Scale lock")
    tap("Done")
    find("C Major · locked")
    # F sharp is outside C major. The attempted draw must leave the count unchanged.
    adb("shell", "input", "tap", str(left + 210), str(top + 39 + 4 * 36 + 18))
    time.sleep(.5)
    find("Note grid, 6 notes")
    adb("shell", "input", "tap", str(left + 76), str(bottom - 27))
    time.sleep(.5)
    tap("Tools")
    tap("Half time")
    tap("Undo")
    find("Note grid, 6 notes")
    capture("piano-tablet")
    layout("600x1440")
    find("Note grid, 6 notes")
    capture("piano")
    tap("MIDI")
    find("Export type 1")
    capture("midi")
    tap("Cancel")
    tap("‹ Playlist")
    tap("Piano roll")
    find("Note grid, 6 notes")
    tap("Play")
    find("Pause")
except Exception:
    capture("failure")
    print(adb("logcat", "-d", "-b", "crash").decode()[-4000:])
    raise
finally:
    adb("shell", "wm", "size", "reset")
    adb("shell", "wm", "density", "reset")
