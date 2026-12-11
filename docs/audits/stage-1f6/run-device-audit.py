#!/usr/bin/env python3
"""Reproduce the Stage 1F.6 device sampling on the isolated API 37 AVD."""

import argparse
import csv
import os
from pathlib import Path
import re
import runpy
import statistics
import subprocess
import time


PACKAGE = "io.github.grzesiekkedzior.tunescape"
COMPONENT = f"{PACKAGE}/.MainActivity"
RUNNER = f"{PACKAGE}.test/{PACKAGE}.PlaybackTestRunner"
UNSTABLE_TESTS = (
    "playback.PlaybackSessionAndroidTest#removingTaskAndTurningOffScreenKeepTheActiveService",
    "ui.DiscoverPopularAndroidTest#navigationCancelsPendingHttpsCallAndReturnStartsOneNewRequest",
    "ui.CatalogPaginationAndroidTest#searchAppendsAndReplacingTheQueryCancelsItsNextWindow",
    "playback.CatalogPlaybackAndroidTest#explicitPlaySharesServiceStateAcrossCatalogMiniPlayerAndSystemControls",
    "playback.CatalogPlaybackAndroidTest#paginationKeepsPlaybackAndStopRetiresAPendingStationSwitch",
)


class Device:
    def __init__(self, serial):
        executable = "adb.exe" if os.name == "nt" else "adb"
        self.command = [str(Path(os.environ["ANDROID_HOME"]) / "platform-tools" / executable), "-s", serial]
        if "TuneScape_Stage1F4" not in self.adb("emu", "avd", "name"):
            raise RuntimeError("The audit requires the dedicated TuneScape AVD.")
        if self.adb("shell", "getprop", "ro.build.version.sdk").strip() != "37":
            raise RuntimeError("The dedicated AVD must use API 37.")

    def adb(self, *args, timeout=30, check=True):
        result = subprocess.run(
            [*self.command, *args], stdout=subprocess.PIPE, stderr=subprocess.STDOUT,
            encoding="utf-8", errors="replace", timeout=timeout, check=check,
        )
        return result.stdout

    def setup(self):
        self.adb("shell", "input", "keyevent", "KEYCODE_WAKEUP")
        self.adb("shell", "wm", "dismiss-keyguard")
        self.adb("shell", "wm", "size", "1095x2190")
        self.adb("shell", "wm", "density", "480")
        for setting in ("window_animation_scale", "transition_animation_scale", "animator_duration_scale"):
            self.adb("shell", "settings", "put", "global", setting, "0")

    def pid(self):
        return self.adb("shell", "pidof", PACKAGE, check=False).strip()

    def services(self):
        dump = self.adb("shell", "dumpsys", "activity", "services", PACKAGE)
        return len(re.findall(r"ServiceRecord[^\r\n]*PlaybackSessionService", dump))


def table(path, header, rows):
    with path.open("w", encoding="utf-8", newline="") as stream:
        writer = csv.writer(stream, delimiter="\t", lineterminator="\n")
        writer.writerow(header)
        writer.writerows(rows)


def startup(device, output):
    device.adb("logcat", "-c")
    timings = []
    raw = []
    for pair in range(1, 21):
        device.adb("shell", "am", "force-stop", PACKAGE)
        for kind, flags in (
            ("cold", ()),
            # Start a new Activity in the resident process with NEW_TASK | CLEAR_TASK.
            ("warm", ("-f", "0x10008000")),
        ):
            before = device.pid()
            started = time.monotonic()
            launch = device.adb("shell", "am", "start", "-W", *flags, "-n", COMPONENT, timeout=45, check=False)
            host_ms = round((time.monotonic() - started) * 1000)
            fields = dict(re.findall(r"(?m)^(\w+):\s*(.*?)\s*$", launch))
            after = device.pid()
            owner = "same" if before and before == after else ("new" if after else "absent")
            timings.append((pair, kind, fields.get("LaunchState", "unknown"), fields.get("Status", "unknown"),
                            fields.get("TotalTime", ""), fields.get("WaitTime", ""), host_ms, owner, device.services()))
            raw.append(f"{pair} {kind}\n{launch}")
    table(output / "startup-measurements.tsv",
          ("Pair", "Requested", "Android launch state", "Status", "Total ms", "Wait ms", "Host ms", "Process", "Services"),
          timings)
    stats = []
    for kind in ("COLD", "WARM", "HOT"):
        samples = sorted(int(row[4]) for row in timings if row[2] == kind and row[3] == "ok" and row[4].isdigit())
        if samples:
            p95 = samples[(len(samples) * 95 + 99) // 100 - 1]
            stats.append((kind, len(samples), min(samples), statistics.median(samples), p95, max(samples)))
    table(output / "startup-summary.tsv", ("State", "Count", "Min ms", "Median ms", "P95 ms", "Max ms"), stats)
    (output / "am-start.raw.txt").write_text("\n".join(raw), encoding="utf-8")
    events = device.adb("logcat", "-b", "events", "-d", "-s", "am_anr", "am_crash")
    (output / "startup-app-events.log").write_text(
        "\n".join(line for line in events.splitlines() if PACKAGE in line), encoding="utf-8")

    device.adb("shell", "input", "keyevent", "KEYCODE_HOME")
    before = device.pid()
    returned = device.adb("shell", "am", "start", "-W", "--activity-clear-top", "--activity-single-top", "-n", COMPONENT)
    table(output / "startup-return.tsv", ("Same process", "Playback services"),
          [(bool(before and device.pid() == before), device.services())])
    (output / "am-return.raw.txt").write_text(returned, encoding="utf-8")


def flaky(device, output, repeats, cases):
    rows = []
    for attempt in range(1, repeats + 1):
        for case in cases:
            device.adb("shell", "input", "keyevent", "KEYCODE_WAKEUP")
            device.adb("shell", "wm", "dismiss-keyguard")
            start = time.monotonic()
            try:
                details = device.adb("shell", "am", "instrument", "-w", "-r", "-e", "class", f"{PACKAGE}.{case}",
                                     RUNNER, timeout=120, check=False)
                result = "PASS" if "OK (1 test)" in details else "FAIL"
            except subprocess.TimeoutExpired as failure:
                result = "TIMEOUT"
                details = (failure.stdout or b"").decode("utf-8", errors="replace")
                device.adb("shell", "am", "force-stop", PACKAGE)
            (output / f"flaky-{attempt:02}-{case.split('#')[1]}.log").write_text(details, encoding="utf-8")
            rows.append((attempt, case, round(time.monotonic() - start, 2), result))
            table(output / "flaky-test-attempts.tsv", ("Attempt", "Case", "Elapsed s", "Result"), rows)
            print(*rows[-1], flush=True)


def process_death(serial, output):
    source = Path(__file__).resolve().parents[1] / "stage-1e" / "run-device-probes.py"
    device = runpy.run_path(str(source))["Device"](serial, output)
    rows = []
    for phase in ("Idle", "CatalogLoading", "ArtworkLoading", "Connecting", "Buffering", "Playing", "Paused", "Reconnect"):
        device.adb("logcat", "-c")
        try:
            row = device.verify_process_death(phase)
        except (RuntimeError, subprocess.TimeoutExpired) as failure:
            row = (phase, "SIGKILL via same-UID run-as", "", "", "", "", "", type(failure).__name__)
            print(phase, type(failure).__name__, flush=True)
        rows.append(row)
        table(output / "process-death.tsv",
              ("Phase", "Termination", "Gone", "New process", "No playback service after relaunch",
               "Relaunch RX delta", "Relaunch TX delta", "Result"), rows)
        print(phase, row[-1], flush=True)


def trace_startup(device, output):
    listed = device.adb("shell", "atrace", "--list_categories")
    available = set(re.findall(r"(?m)^\s*(\w+)\s+-", listed))
    categories = [name for name in ("sched", "gfx", "view", "wm", "am", "binder_driver") if name in available]
    if "view" not in categories or "am" not in categories:
        raise RuntimeError("The AVD does not expose the app and Activity trace categories.")
    device.adb("shell", "am", "force-stop", PACKAGE)
    device.adb("shell", "atrace", "--async_start", "-b", "16384", *categories)
    try:
        launch = device.adb("shell", "am", "start", "-W", "-n", COMPONENT)
        (output / "traced-launch.log").write_text(launch, encoding="utf-8")
    finally:
        trace = device.adb("shell", "atrace", "--async_stop", *categories, timeout=60, check=False)
        (output / "startup-atrace.raw.txt").write_text(trace, encoding="utf-8")


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("serial")
    parser.add_argument("output", type=Path)
    parser.add_argument("mode", choices=("startup", "flaky", "process", "trace"))
    parser.add_argument("--repeats", type=int, default=10)
    parser.add_argument("--case", action="append", choices=UNSTABLE_TESTS)
    args = parser.parse_args()
    args.output.mkdir(parents=True, exist_ok=True)
    device = Device(args.serial)
    device.setup()
    if args.mode == "startup":
        startup(device, args.output)
    elif args.mode == "flaky":
        flaky(device, args.output, args.repeats, args.case or UNSTABLE_TESTS)
    elif args.mode == "process":
        process_death(args.serial, args.output)
    else:
        trace_startup(device, args.output)


if __name__ == "__main__":
    main()
