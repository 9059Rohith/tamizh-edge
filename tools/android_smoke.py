"""Exercise an isolated, unlinked Android emulator with a clean practice route."""

import subprocess as sp
import time
import sys
import re
import os
import xml.etree.ElementTree as ET
from pathlib import Path

p = Path(os.environ["EDGE_QA_DIR"]).resolve()
serial = os.environ.get("ANDROID_SERIAL", "emulator-5580")
pkg = "org.tamizhedge.app"


def adb(*a, timeout=100):
    return sp.check_output(["adb", "-s", serial, *map(str, a)], timeout=timeout)


def sh(*a):
    return adb("shell", *a).decode("utf8", errors="replace").strip()


def launch():
    sh("am", "start", "-W", "-n", pkg + "/.MainActivity")
    time.sleep(1.6)


def snap(name):
    f = p / (name + ".png")
    f.write_bytes(adb("exec-out", "screencap", "-p"))


def nodes():
    for _ in range(5):
        try:
            sh("uiautomator", "dump", "/sdcard/edge.xml")
            return [
                n.attrib
                for n in ET.fromstring(adb("exec-out", "cat", "/sdcard/edge.xml")).iter(
                    "node"
                )
            ]
        except (ET.ParseError, sp.CalledProcessError):
            time.sleep(0.6)
    raise ValueError("No UI dump")


def get(label, limit=90):
    t = time.monotonic()
    while time.monotonic() - t < limit:
        items = nodes()
        for n in items:
            if (
                n["text"] == label
                or n["content-desc"] == label
                or (label.startswith("~") and label[1:] in n["text"])
            ) and n["enabled"] == "true":
                return n
        time.sleep(0.6)
    snap("unexpected")
    print([n["text"] for n in items if n["text"] and n.get("password") != "true"])
    raise ValueError(label)


def tap(n):
    x, y, u, v = map(int, re.findall(r"\d+", n["bounds"]))
    sh("input", "tap", (x + u) // 2, (y + v) // 2)
    time.sleep(0.5)


def click(label):
    tap(get(label))


def clip(label, name, expected):
    click("Try Tamil")
    click(label)
    get("~" + expected)
    get("Tap to speak")
    snap(name)
    print(name, "PASS", flush=True)


def offline(y=True):
    sh("cmd", "connectivity", "airplane-mode", "enable" if y else "disable")
    sh("svc", "wifi", "disable" if y else "enable")
    sh("svc", "data", "disable" if y else "enable")
    time.sleep(1.3)


sys.stdout.reconfigure(encoding="utf8")
if (
    not serial.startswith("emulator-")
    or "TamizhEdgeQA" not in adb("emu", "avd", "name").decode()
):
    raise RuntimeError("Use an isolated TamizhEdgeQA AVD")
if os.environ.get("EDGE_DISPOSABLE_AVD") != "1":
    raise RuntimeError(
        "This test changes practice orders and connectivity. Use a disposable AVD."
    )
print(adb("install", "-r", p / "Tamizh-Edge-Compact.apk", timeout=300))


def exercise():
    offline()
    for i in range(6):
        result = sh("am", "start", "-S", "-W", "-n", pkg + "/.MainActivity")
        pid = sh("pidof", pkg)
        for _ in range(30):
            logs = adb("logcat", "-d", "--pid=" + pid, "-s", "Tamizh:I").decode(
                errors="ignore"
            )
            if "routeReadyMs=" in logs:
                break
            time.sleep(0.5)
        time.sleep(1)
        focus = sh("dumpsys window | grep mCurrentFocus")
        print(
            i + 1,
            re.search("TotalTime: (.*)", result)[0].strip(),
            logs.strip().splitlines()[-1:] or "no ready",
            focus,
            flush=True,
        )
        assert pkg + "/" in focus and "routeReadyMs=" in logs
    get("Offline demo")
    snap("releaseHome")
    clip("Next address", "releaseAddress", "Kumar, Gandhipuram")
    click("Hear again")
    get("repeat")
    get("Tap to speak")
    print("repeat PASS", flush=True)
    clip("How many remain?", "releaseCount", "3 assigned stops left")
    clip("Move #42 to tomorrow", "release42", "Move #42")
    clip("Correction · #24", "release24", "Move #24")
    clip("Don’t change it", "releaseCancel", "No changes made")
    clip("Move #42 to tomorrow", "releaseNew", "Move #42")
    click("Confirm")
    get("~Practice saved")
    get("Tap to speak")
    clip("How many remain?", "releaseLess", "2 assigned stops left")
    sh("am", "force-stop", pkg)
    launch()
    get("Offline demo")
    click("Route")
    get("Rescheduled")
    snap("releasePersist")
    print("process restart PASS", flush=True)
    click("Sync")
    click("Reset practice route")
    get("Activity · 0")
    click("Voice")
    clip("How many remain?", "releaseReset", "3 assigned stops left")
    print("all offline tasks passed", flush=True)


try:
    exercise()
finally:
    offline(False)
