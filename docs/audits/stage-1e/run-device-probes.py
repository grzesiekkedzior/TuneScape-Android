"""Run the opt-in process and soak probes against an installed Stage 1E test APK pair."""

import argparse
import csv
import os
import re
import subprocess
import time
from pathlib import Path

PACKAGE = "io.github.grzesiekkedzior.tunescape"
RUNNER = f"{PACKAGE}.test/{PACKAGE}.PlaybackTestRunner"
TAG = "TuneScapeLifecycleProbe"
NO_WINDOW = getattr(subprocess, "CREATE_NO_WINDOW", 0)


def wait_until(read, accept, seconds):
    deadline = time.monotonic() + seconds
    while True:
        value = read()
        if accept(value):
            return value
        if time.monotonic() >= deadline:
            raise RuntimeError("Wait for the requested probe condition timed out")
        time.sleep(0.5)


def output_table(path, header, rows):
    with path.open("w", encoding="utf-8", newline="") as stream:
        writer = csv.writer(stream, delimiter="\t", lineterminator="\n")
        writer.writerow(header)
        writer.writerows(rows)


class Device:
    def __init__(self, serial, directory):
        if not re.fullmatch(r"emulator-\d+", serial):
            raise ValueError("An isolated emulator serial is required")
        sdk = Path(os.environ["ANDROID_HOME"])
        adb = sdk / "platform-tools" / ("adb.exe" if os.name == "nt" else "adb")
        self.command = [str(adb), "-s", serial]
        self.directory = directory
        sdk_version = self.adb("shell", "getprop", "ro.build.version.sdk").strip()
        if sdk_version != "37":
            raise ValueError("This probe was designed for the installed API 37 emulator")
        uid_line = self.adb("shell", "cmd", "package", "list", "packages", "-U", PACKAGE)
        self.uid = re.search(rf"^package:{re.escape(PACKAGE)} uid:(\d+)$", uid_line, re.M).group(1)

    def adb(self, *args, check=True, timeout=30):
        result = subprocess.run(self.command + list(args), stdout=subprocess.PIPE,
                                stderr=subprocess.STDOUT, text=True, encoding="utf-8",
                                errors="replace", timeout=timeout, creationflags=NO_WINDOW)
        if check and result.returncode:
            raise RuntimeError(f"ADB {args[0]} failed: {result.stdout.strip()[-280:]}")
        return result.stdout

    def pid(self):
        found = self.adb("shell", "pidof", PACKAGE, check=False).strip()
        return found if found.isdecimal() else ""

    def playback_service_present(self):
        dump = self.adb("shell", "dumpsys", "activity", "services", PACKAGE)
        return bool(re.search(r"ServiceRecord[^\r\n]*PlaybackSessionService", dump))

    def bytes(self):
        self.adb("shell", "dumpsys", "netstats", "--poll")
        dump = self.adb("shell", "dumpsys", "netstats", "detail")
        detail = re.search(r"^  mAppUidStatsMap:$([\s\S]+?)^  mStatsMap", dump, re.M)
        if detail is None:
            return None
        data = re.search(rf"^ +{self.uid} +(\d+) +\d+ +(\d+) +\d+$", detail[1], re.M)
        return tuple(map(int, data.groups())) if data else (0, 0)

    def markers(self):
        dump = self.adb("logcat", "-d", "-s", f"{TAG}:I")
        return {line.split(f"{TAG}:", 1)[-1].strip() for line in dump.splitlines() if f"{TAG}:" in line}

    def start_probe(self, phase, stream):
        self.adb("shell", "am", "force-stop", PACKAGE)
        return subprocess.Popen(self.command + ["shell", "am", "instrument", "-w", "-r", "-e",
                                                "playbackLifecycleProbe", phase, RUNNER],
                                stdout=stream, stderr=subprocess.STDOUT, creationflags=NO_WINDOW)

    def verify_process_death(self, phase):
        with (self.directory / f"process-{phase.lower()}.log").open("wb") as stream:
            proc = self.start_probe(phase, stream)
            try:
                marker = f"READY mode={phase} phase={phase}"
                wait_until(self.markers, lambda lines: marker in lines, 55)
                old_pid = self.pid()
                if not old_pid:
                    raise RuntimeError("Could not identify the instrumented process")
                self.adb("shell", "run-as", PACKAGE, "kill", "-9", old_pid)
                proc.wait(timeout=25)
                formerly_absent = not self.pid() and not self.playback_service_present()
                original = self.bytes()
                launch = self.adb("shell", "am", "start", "-W", "-n", f"{PACKAGE}/.MainActivity")
                new_pid = self.pid()
                # Sample the relaunched process after asynchronous startup has had time to run.
                observation_deadline = time.monotonic() + 10
                service_absent = True
                while time.monotonic() < observation_deadline and service_absent:
                    service_absent = not self.playback_service_present()
                    time.sleep(0.5)
                current = self.bytes()
                delta = tuple(z - a for a, z in zip(original, current)) if original and current else ("n/a", "n/a")
                passed = formerly_absent and bool(new_pid) and old_pid != new_pid and service_absent and "Status: ok" in launch
                return (phase, "SIGKILL via same-UID run-as", formerly_absent, bool(new_pid) and old_pid != new_pid,
                        service_absent, *delta, "PASS" if passed else "FAIL")
            finally:
                if proc.poll() is None:
                    self.adb("shell", "am", "force-stop", PACKAGE, check=False)
                    proc.wait(timeout=25)

    def verify_soak(self):
        samples = set()
        power = []
        start = time.monotonic()
        next_power = start + 75
        log = self.directory / "soak.log"
        with log.open("wb") as stream:
            proc = self.start_probe("Soak", stream)
            try:
                deadline = start + 1_940
                while True:
                    samples.update(self.markers())
                    now = time.monotonic()
                    if proc.poll() is not None:
                        break
                    if now >= deadline:
                        raise RuntimeError("Soak harness exceeded its host deadline")
                    if now >= next_power and any(line.startswith("READY mode=Soak") for line in samples):
                        power_dump = self.adb("shell", "dumpsys", "power")
                        idle_dump = self.adb("shell", "dumpsys", "deviceidle")
                        wakefulness = re.search(r"\bmWakefulness=(\w+)", power_dump)
                        deep = re.search(r"(?m)^\s*mState=(\w+)", idle_dump)
                        light = re.search(r"\bmLightState=(\w+)", idle_dump)
                        power.append((round(now - start), *(m.group(1) if m else "n/a" for m in (wakefulness, deep, light))))
                        next_power = now + 285
                    time.sleep(15)
            finally:
                if proc.poll() is None:
                    self.adb("shell", "am", "force-stop", PACKAGE, check=False)
                    proc.wait(timeout=25)
        progress = sorted((line for line in samples if line.startswith("SOAK seconds=")),
                          key=lambda line: int(re.search(r"seconds=(\d+)", line)[1]))
        recorded = sorted(line for line in samples if line.startswith("RESOURCE sample="))
        summaries = sorted(line for line in samples if line.startswith("SOAK_COMPLETE "))
        output_table(self.directory / "power.tsv", ("Host elapsed seconds", "Wakefulness", "Deep idle", "Light idle"), power)
        (self.directory / "probe-observations.txt").write_text("\n".join(recorded + progress + summaries) + "\n", encoding="utf-8")
        output = log.read_text(encoding="utf-8", errors="replace")
        return bool(summaries) and proc.returncode == 0 and bool(
            re.search(r"(?m)^INSTRUMENTATION_RESULT: playbackLifecycleProbe=PASS\s*$", output)
        )


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("serial")
    parser.add_argument("output", type=Path)
    parser.add_argument("--apk", type=Path, required=True)
    parser.add_argument("--test-apk", type=Path, required=True)
    parser.add_argument("--process-only", action="store_true")
    args = parser.parse_args()
    args.output.mkdir(parents=True, exist_ok=True)
    device = Device(args.serial, args.output)
    device.adb("install", "-r", str(args.apk), timeout=80)
    device.adb("install", "-t", "-r", str(args.test_apk), timeout=80)
    results = []
    labels = ("Phase", "Termination", "Absent before relaunch", "New process", "Playback service absent after relaunch",
              "Relaunch RX delta", "Relaunch TX delta", "Result")
    for phase in ("Connecting", "Buffering", "Playing", "Paused"):
        try:
            result = device.verify_process_death(phase)
        except (RuntimeError, subprocess.TimeoutExpired) as failure:
            print(f"{phase}: {type(failure).__name__}", flush=True)
            result = (phase, "n/a", "n/a", "n/a", "n/a", "n/a", "n/a", "NOT VERIFIED")
        results.append(result)
        print(f"{phase}: {result[-1]}", flush=True)
        output_table(args.output / "process-death.tsv", labels, results)
    if not args.process_only:
        soak = device.verify_soak()
        print("Screen-off soak:", "PASS" if soak else "FAIL", flush=True)
        if not soak:
            return 1
    return 0 if all(row[-1] == "PASS" for row in results) else 1


if __name__ == "__main__":
    raise SystemExit(main())
