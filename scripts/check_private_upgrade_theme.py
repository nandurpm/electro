#!/usr/bin/env python3
"""Exercise a real saved Dark preference across a signed in-place upgrade."""
import argparse
import re
import subprocess
import tempfile
import time
from pathlib import Path

from verify_signed_upgrade import BASELINE_500, BASELINE_501, BASELINE_502, BASELINE_CODE
from verify_upgrade_ui_fixture import BASELINE_HOME, INTEGRATED_HOME, PACKAGE, app_nodes, exact, text

ACTIVITY = f"{PACKAGE}/.MainActivity"
ELECTRO_FIRST_HOME = ("Home", "CircuitScope", "Tools", "Learn", "Profile", "YOUR POCKET ELECTRONICS LAB")


class CheckError(Exception):
    """A device or UI assertion failed."""


def run(serial, *args):
    result = subprocess.run(
        ["adb", "-s", serial, *args], capture_output=True, timeout=120
    )
    if result.returncode:
        if args[0] == "install":
            detail = install_status(result.stdout + b"\n" + result.stderr)
            raise CheckError(f"ADB install exited {result.returncode}: {detail}")
        if args[:2] == ("shell", "ip"):
            diagnostic = " ".join(result.stderr.decode(errors="replace").split())[:240]
            raise CheckError(f"Emulator ip {' '.join(args[2:])} failed ({result.returncode}): {diagnostic!r}")
        raise CheckError(f"ADB step failed: {args[0]}")
    # Some adb builds print package-manager status to stderr even on exit 0.
    return result.stdout + b"\n" + result.stderr if args[0] == "install" else result.stdout


def default_routes(routes):
    """Recognize usable default routes in all policy tables; unreachable ones stay inert."""
    return re.search(rb"^\s*(?:unicast\s+)?(?:default|0\.0\.0\.0/0|::/0)(?=\s|$)", routes, re.M)


def active_links(serial):
    """Read and validate non-loopback interface names before sending any link command."""
    output = run(serial, "shell", "ip", "link", "show")
    names = []
    loopback = False
    for line in output.splitlines():
        # Standard output has indented link-layer metadata on separate lines.
        if not line.strip() or line[:1].isspace():
            continue
        match = re.match(rb"^\d+: ([A-Za-z][A-Za-z0-9_.-]{0,14})(?:@[^ :]+)?: <([^>]*)>", line)
        if not match:
            raise CheckError("Emulator network: unrecognized interface listing")
        name = match[1].decode("ascii")
        if name == "lo":
            loopback = True
        elif b"UP" in match[2].split(b","):
            names.append(name)
    if not loopback:
        raise CheckError("Emulator network: interface listing is missing loopback")
    return names


def isolate_disposable(serial):
    """Disable emulated Ethernet too, then return ADB to ordinary shell before APK handling."""
    if not re.fullmatch(r"emulator-\d+", serial):
        raise CheckError("Use the disposable local CI emulator, not a physical device")
    avd = run(serial, "emu", "avd", "name").splitlines()
    if (not avd or avd[0].strip() != b"electro-smoke"
            or run(serial, "shell", "getprop", "ro.kernel.qemu").strip() != b"1"
            or run(serial, "shell", "getprop", "ro.debuggable").strip() != b"1"
            or identity(serial)):
        raise CheckError("Expected the fresh debuggable CI test emulator")
    run(serial, "shell", "cmd", "connectivity", "airplane-mode", "enable")
    run(serial, "shell", "svc", "wifi", "disable")
    run(serial, "shell", "svc", "data", "disable")
    run(serial, "root")
    try:
        run(serial, "wait-for-device")
        if run(serial, "shell", "id", "-u").strip() != b"0":
            raise CheckError("Emulator network: debug root not available to disable virtual Ethernet")
        # The API 35 virtual Ethernet route can survive airplane mode, unlike Wi-Fi/cellular.
        for name in active_links(serial):
            run(serial, "shell", "ip", "link", "set", "dev", name, "down")
        for family in ("-4", "-6"):
            if default_routes(run(serial, "shell", "ip", family, "route", "show", "table", "all")):
                run(serial, "shell", "ip", family, "route", "flush", "table", "all", "exact", "default")
        # Android 15 denies RTM_GETLINK to the ordinary shell. Verify this
        # while privileged, then independently prove no routes as shell below.
        if active_links(serial):
            raise CheckError("Emulator network: a non-loopback interface is still up")
    finally:
        run(serial, "unroot")
        run(serial, "wait-for-device")
    if run(serial, "shell", "id", "-u").strip() != b"2000":
        raise CheckError("Emulator network: ADB did not return to ordinary shell")
    wait_offline(serial)


def offline(serial):
    if not re.fullmatch(r"emulator-\d+", serial):
        raise CheckError("Use a disposable local emulator, never a physical device")
    if run(serial, "shell", "cmd", "connectivity", "airplane-mode").strip() != b"enabled":
        raise CheckError("Emulator network: airplane mode is not confirmed")
    wifi = run(serial, "shell", "cmd", "wifi", "status").splitlines()
    if not wifi or wifi[0].strip() != b"Wifi is disabled":
        raise CheckError("Emulator network: Wi-Fi disabled state is not confirmed")
    # Android can install routes outside the main table. The legacy mobile_data
    # setting is not proof of connectivity or radio state on every system image.
    for family in ("-4", "-6"):
        routes = run(serial, "shell", "ip", family, "route", "show", "table", "all")
        if default_routes(routes):
            raise CheckError(f"Emulator network: an IPv{family[1]} default route remains")


def wait_offline(serial, seconds=20):
    deadline = time.monotonic() + seconds
    while True:
        try:
            offline(serial)
            return
        except CheckError:
            if time.monotonic() >= deadline:
                raise
        time.sleep(1)


def identity(serial):
    output = run(
        serial, "shell", "cmd", "package", "list", "packages", "-U", "--user", "0", PACKAGE
    ).decode()
    return re.findall(rf"^package:{re.escape(PACKAGE)}[ \t]+uid:(\d+)\s*$", output, re.M)


def install_status(output):
    """Report only known installer codes, never raw output or local paths."""
    code = re.search(rb"\b(INSTALL_(?:(?:FAILED|PARSE_FAILED)_[A-Z0-9_]+)|INSTALL_CANCELED_BY_USER)\b", output)
    if code:
        return code[1].decode("ascii")
    if re.search(rb"(?im)^\s*(?:adb:\s*)?(?:error:|failed\b|failure\s*\[)", output):
        return "installer reported an error"
    if sum(line.strip() == b"Success" for line in output.splitlines()) == 1:
        return "Success"
    return "missing unambiguous Success line"


def install(serial, apk, code, expected_uid=None):
    offline(serial)
    phase = "in-place replacement" if expected_uid is not None else "initial baseline install"
    arguments = ["-r"] if expected_uid is not None else []
    # Push directly over ADB rather than relying on streamed package install.
    try:
        output = run(serial, "install", "--no-streaming", *arguments, apk)
    except CheckError as exc:
        raise CheckError(f"{phase}: {exc}") from None
    status = install_status(output)
    if status != "Success":
        raise CheckError(f"{phase}: {status}")
    print(f"OK: {phase} reported Success (expected versionCode {code}).", flush=True)
    uids = identity(serial)
    if len(uids) != 1 or (expected_uid is not None and uids[0] != expected_uid):
        raise CheckError("Wrong package or app UID after installation")
    dump = run(serial, "shell", "dumpsys", "package", PACKAGE).decode()
    if not re.search(rf"^\s*versionCode={code}(?:\s|$)", dump, re.M):
        raise CheckError("Wrong installed version code")
    return uids[0]


def restart(serial):
    run(serial, "shell", "am", "force-stop", PACKAGE)
    if b"Status: ok" not in run(serial, "shell", "am", "start", "-W", "-n", ACTIVITY):
        raise CheckError("Cold launch failed")


def selected(nodes, label):
    return any(
        (node.get("selected") == "true" or node.get("checked") == "true")
        and {text(child) for child in node.iter("node") if text(child)} == {label}
        for node in nodes
    )


def center(value):
    coordinates = re.fullmatch(r"\[(\d+),(\d+)\]\[(\d+),(\d+)\]", value)
    if not coordinates:
        return None
    left, top, right, bottom = map(int, coordinates.groups())
    return ((left + right) // 2, (top + bottom) // 2) if right > left and bottom > top else None


class Screen:
    def __init__(self, serial, local):
        self.serial = serial
        self.local = local
        self.remote = f"/data/local/tmp/electro-theme-{local.parent.name}.xml"

    def wait(self, predicate, checkpoint):
        deadline = time.monotonic() + 45
        while time.monotonic() < deadline:
            try:
                run(self.serial, "shell", "rm", "-f", self.remote)
                run(self.serial, "shell", "uiautomator", "dump", self.remote)
                self.local.write_bytes(run(self.serial, "exec-out", "cat", self.remote))
                nodes = app_nodes(self.local)
                if predicate(nodes):
                    return nodes
            except (CheckError, ValueError):
                pass
            time.sleep(1)
        raise CheckError(f"UI checkpoint not reached: {checkpoint}")

    def tap(self, label):
        nodes = self.wait(lambda ns: exact(ns, label), label)
        points = {center(n.get("bounds", "")) for n in nodes if text(n) == label}
        points.discard(None)
        if len(points) != 1:
            raise CheckError(f"UI control not uniquely visible: {label}")
        x, y = points.pop()
        run(self.serial, "shell", "input", "tap", str(x), str(y))

    def appearance(self, labels, stage):
        restart(self.serial)
        self.wait(lambda ns: all(exact(ns, x) for x in labels), stage)
        self.tap("Profile")
        self.tap("Appearance")
        self.wait(lambda ns: all(exact(ns, x) for x in ("Dark", "Light")), "Appearance choices")


def check(serial, baseline, candidate, code, *, rehearsal=False, baseline_474=False,
          baseline_475=False, baseline_500=False, baseline_501=False, baseline_502=False):
    if sum((baseline_474, baseline_475, baseline_500, baseline_501, baseline_502)) > 1:
        raise CheckError("Choose only one public upgrade baseline")
    baseline_code = (BASELINE_502[1] if baseline_502 else BASELINE_501[1] if baseline_501
                     else BASELINE_500[1] if baseline_500
                     else 41 if baseline_475 else 40 if baseline_474 else BASELINE_CODE)
    if baseline_502:
        baseline_labels = ELECTRO_FIRST_HOME
        baseline_stage = "public 5.0.2 home"
    elif baseline_501:
        baseline_labels = ELECTRO_FIRST_HOME
        baseline_stage = "public 5.0.1 home"
    elif baseline_500:
        baseline_labels = INTEGRATED_HOME
        baseline_stage = "public 5.0.0 home"
    elif baseline_475:
        baseline_labels = INTEGRATED_HOME
        baseline_stage = "public 4.7.5 home"
    elif baseline_474:
        baseline_labels = ("CircuitScope", "Electro", "Explore engineering", "Component library")
        baseline_stage = "public 4.7.4 home"
    else:
        baseline_labels = BASELINE_HOME
        baseline_stage = "public 4.7.3 home"
    if baseline_500 and (not rehearsal and code <= baseline_code):
        raise CheckError("5.0.0 baseline requires a newer production candidate")
    if baseline_502 and (rehearsal or code <= baseline_code):
        raise CheckError("5.0.2 baseline requires a newer production candidate")
    if baseline_501 and (rehearsal or code <= baseline_code):
        raise CheckError("5.0.1 baseline requires a newer production candidate")
    if baseline_475 and (rehearsal or code <= baseline_code):
        raise CheckError("4.7.5 baseline requires a newer production candidate")
    if baseline_474 and (rehearsal or code <= baseline_code):
        raise CheckError("4.7.4 baseline requires a newer candidate")
    if rehearsal and (baseline != candidate or code != baseline_code):
        raise CheckError("Rehearsal must replace the unchanged public baseline only")
    if not re.fullmatch(r"emulator-\d+", serial):
        raise CheckError("Use a disposable local emulator, never a physical device")
    if run(serial, "shell", "getprop", "ro.kernel.qemu").strip() != b"1" or identity(serial):
        raise CheckError("Expected a fresh emulator with no existing ELECTRO installation")
    with tempfile.TemporaryDirectory(prefix="electro-theme-") as directory:
        screen = Screen(serial, Path(directory) / "window.xml")
        try:
            uid = install(serial, baseline, baseline_code)
            screen.appearance(baseline_labels, baseline_stage)
            screen.tap("Dark")
            screen.wait(lambda ns: selected(ns, "Dark"), "Dark selected on baseline")
            screen.appearance(baseline_labels, baseline_stage)
            screen.wait(lambda ns: selected(ns, "Dark"), "Dark retained after baseline restart")
            install(serial, candidate, code, uid)
            if rehearsal:
                screen.appearance(baseline_labels, "rehearsal baseline home")
            elif baseline_500 or baseline_501 or baseline_502:
                screen.appearance(ELECTRO_FIRST_HOME, "native Electro Home and dedicated CircuitScope tab")
            else:
                screen.appearance(INTEGRATED_HOME, "integrated CircuitScope home")
            # No setting changes or data restore after replacement.
            screen.wait(lambda ns: selected(ns, "Dark"), "Dark retained after signed upgrade")
            offline(serial)
        finally:
            run(serial, "shell", "rm", "-f", screen.remote)
    if rehearsal:
        print("PASS: same-UID public baseline reinstall, offline startup and saved Dark theme.")
    else:
        print("PASS: same-UID signed upgrade, offline startup and saved Dark theme.")


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("serial")
    parser.add_argument("baseline")
    parser.add_argument("candidate")
    parser.add_argument("code", type=int)
    baseline_group = parser.add_mutually_exclusive_group()
    baseline_group.add_argument("--baseline-474", action="store_true")
    baseline_group.add_argument("--baseline-475", action="store_true")
    baseline_group.add_argument("--baseline-500", action="store_true")
    baseline_group.add_argument("--baseline-501", action="store_true")
    baseline_group.add_argument("--baseline-502", action="store_true")
    try:
        check(**vars(parser.parse_args()))
    except (CheckError, OSError, subprocess.TimeoutExpired) as exc:
        raise SystemExit(f"Private upgrade check failed: {exc}") from None
