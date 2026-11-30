#!/usr/bin/env python3
"""Resident listener checks on one device (roadmap P6-4, D31, D210, D214).

--only listener  ResidentListenerDeviceTest with a scripted 3-Macaw Speech (no sound, no microphone; simulates the power
                 with `dumpsys battery` and always resets it)
--only pause     the real 3-Macaw Speech: three dictations pause the listener and it resumes (no sound)
--only hits      the real 3-Macaw Speech: spoken default wake words through the phone's speaker, --count times each, for
                 every --level, and ten other sentences that must not wake it. Plays sound and raises the media volume to
                 --min-volume percent while it plays: ask the maintainer first.
--only recorder  the real 3-Macaw Speech: the first wake word --count times (at most 5) before, while and after another app
                 (an activity of the test APK, which gets RECORD_AUDIO for the run) records in front. Plays sound: ask first.
--only idle      enables the listener, opens the chat, switches the screen off and measures --minutes: wake words heard,
                 the listener's process, battery statistics (`dumpsys batterystats` after a reset, power simulated as
                 unplugged and reset afterwards). Ask the maintainer first; --baseline measures the same without it.
--only kill      enables the listener, opens the chat, kills the background process with `am kill` (and --force-stop
                 nothing else) and checks that opening the chat resumes it.

The debug APK must be installed already (--install installs it over the app, data kept); the test APK is installed for
the run and uninstalled afterwards. Only counts, times and states are printed, never recognized text. The settings and
the switch of the listener are restored: off, unless --keep.
"""

import argparse
import json
import re
import subprocess
import sys
import time
from pathlib import Path

from device_speech_check import MACAW_PACKAGE, PACKAGE, REMOTE, ROOT, RUNNER, apk_from_metadata

CLASS = PACKAGE + ".speech.ResidentListener"
SERVICE = PACKAGE + "/.speech.ResidentListenerService"
ACTION = "org.autojs.plugin.speech.action.RESIDENT_LISTENER"
STOVE_PACKAGE = "io.github.supermonster003.autojs6.plugin.three.stove.agent"
LISTENING_ID, STOPPED_ID, RESUME_ID = 641, 642, 643
LEVELS = ("high", "medium", "low")


class Device:
    def __init__(self, adb, serial):
        self.prefix = [adb, "-s", serial]

    def adb(self, *command, timeout=900):
        result = subprocess.run(self.prefix + [str(part) for part in command], stdout=subprocess.PIPE,
                                stderr=subprocess.STDOUT, timeout=timeout)
        return result.stdout.decode("utf-8", errors="replace")

    def shell(self, command, timeout=900):
        return self.adb("shell", command, timeout=timeout)

    def version(self, package):
        found = re.search(r"versionCode=(\d+)", self.shell(f"dumpsys package {package}"))
        return found.group(1) if found else "none"

    def volume(self):
        found = re.search(r"volume is (\d+) in range \[0\.\.(\d+)\]",
                          self.shell("cmd media_session volume --stream 3 --get"))
        return f"{found.group(1)}/{found.group(2)}" if found else "unknown"

    def output(self):
        found = re.search(r"- STREAM_MUSIC:.*?Devices: (\w+)", self.shell("dumpsys audio"), re.S)
        return found.group(1) if found else "unknown"

    def running(self):
        dump = self.shell(f"dumpsys activity services {SERVICE}")
        return "ResidentListenerService" in dump and "app=ProcessRecord" in dump

    def notifications(self):
        # Records only: the dump also lists an archive of dismissed ones.
        found = re.findall(rf"NotificationRecord\(\S+ pkg={re.escape(PACKAGE)} (?:user=\S+ )?id=(\d+)",
                           self.shell("dumpsys notification --noredact"))
        return sorted(set(map(int, found)) & {LISTENING_ID, STOPPED_ID, RESUME_ID})

    def listeners(self):
        lines = self.shell(f"cmd package query-services --brief -a {ACTION}").splitlines()
        return sorted({line.strip().split("/")[0] for line in lines if "/" in line})

    def recording(self):
        """Whether 3-Macaw Speech records right now (its app op is running)."""
        return bool(re.search(r"RECORD_AUDIO.*running", self.shell(f"appops get {MACAW_PACKAGE} RECORD_AUDIO")))

    def instrument(self, methods, **arguments):
        extras = " ".join(f"-e {key} {value}" for key, value in arguments.items())
        output = self.shell(f"am instrument -w -r {extras} -e class {methods} {RUNNER}", timeout=3600)
        results, current, reasons = {}, None, {}
        for line in output.splitlines():
            if line.startswith("INSTRUMENTATION_STATUS: test="):
                current = line.split("=", 1)[1].strip()
            elif line.startswith("INSTRUMENTATION_STATUS: stack=") and current:
                reasons[current] = line.split("=", 1)[1].strip()[:240]
            elif line.startswith("INSTRUMENTATION_STATUS_CODE:") and current:
                code = int(line.split(":", 1)[1])
                if code != 1:
                    results[current] = {0: "PASS", -3: "SKIP", -4: "SKIP"}.get(code, "FAIL")
        if not results:
            print("FAIL no test ran: " + " ".join(output.split())[-300:])
        for name, status in results.items():
            print(f"{status} {name}" + (f" ({reasons.get(name, '')})" if status != "PASS" else ""))
        return bool(results) and all(status in ("PASS", "SKIP") for status in results.values())

    def receipt(self, name):
        text = self.shell(f"cat {REMOTE}/{name}.json")
        try:
            return json.loads(text)
        except ValueError:
            return {"missing": text.strip()[:120]}

    def wake_screen(self, on):
        awake = "mWakefulness=Awake" in self.shell("dumpsys power")
        if awake != on:
            self.shell("input keyevent " + ("KEYCODE_WAKEUP" if on else "KEYCODE_SLEEP"))
            time.sleep(1)

    def open_chat(self):
        self.shell(f"am start -W -n {PACKAGE}/.ChatActivity")
        time.sleep(3)


def wait(condition, seconds):
    end = time.time() + seconds
    while time.time() < end:
        if condition():
            return True
        time.sleep(0.5)
    return condition()


def idle(device, options):
    """Screen off for --minutes with the listener on (or --baseline: off), on simulated battery power."""
    if not options.baseline:
        if not device.instrument(CLASS + "RealDeviceTest#enable", residentCase="enable", level=options.level[0]):
            return False
        device.wake_screen(True)
        device.open_chat()
        started = wait(device.running, 10)
        time.sleep(3)
        print(f"  listenerRunning={started} recording={device.recording()} notifications={device.notifications()}")
        if not started:
            return False
    device.shell("input keyevent KEYCODE_HOME")
    device.adb("logcat", "-c")
    device.shell("dumpsys batterystats --reset")
    device.shell("dumpsys battery unplug")
    begin = time.time()
    level_before = re.search(r"level: (\d+)", device.shell("dumpsys battery")).group(1)
    try:
        device.wake_screen(False)
        alive = []
        while time.time() - begin < options.minutes * 60:
            time.sleep(min(60, max(1, options.minutes * 60 - (time.time() - begin))))
            alive.append(device.running())
            if not options.baseline and not alive[-1]:
                print(f"  the listener was gone after {int(time.time() - begin)} s")
                break
        seconds = int(time.time() - begin)
        stats = device.shell("dumpsys batterystats --charged " + PACKAGE)
        macaw = device.shell("dumpsys batterystats --charged " + MACAW_PACKAGE)
        level_after = re.search(r"level: (\d+)", device.shell("dumpsys battery")).group(1)
    finally:
        device.shell("dumpsys battery reset")
        device.wake_screen(True)
    log = device.adb("logcat", "-d", "-v", "brief", "-s", "StoneResidentListener:I")
    print(f"  seconds={seconds} aliveChecks={sum(alive)}/{len(alive)} wakes={log.count('Wake word heard')} "
          f"recording={device.recording()} level={level_before}->{level_after}")
    for name, text in (("stone", stats), ("macaw", macaw)):
        total = re.search(r"Estimated power use \(mAh\):.*?UID (\w+): ([\d.]+)", text, re.S)
        cpu = re.search(r"Total cpu time: u=(\S+) s=(\S+)", text)
        wakelocks = re.findall(r"Wake lock (\S+) realtime|Wake lock (\S+) (\d+\S*)", text)
        print(f"  {name}: estimatedMah={total.group(2) if total else 'n/a'} "
              f"cpu={'+'.join(cpu.groups()) if cpu else 'n/a'} wakelocks={len(wakelocks)}")
        estimate = re.search(r"Capacity: (\d+), Computed drain: ([\d.]+), actual drain: ([\d.-]+)", text)
        if estimate:
            print(f"  {name}: capacity={estimate.group(1)} computedDrain={estimate.group(2)} actualDrain={estimate.group(3)}")
    path = ROOT / "build/verification/resident" / options.serial
    path.mkdir(parents=True, exist_ok=True)
    label = "baseline" if options.baseline else "listening"
    (path / f"batterystats-{label}-stone.txt").write_text(stats, encoding="utf-8")
    (path / f"batterystats-{label}-macaw.txt").write_text(macaw, encoding="utf-8")
    return options.baseline or all(alive)


def kill(device, options):
    if not device.instrument(CLASS + "RealDeviceTest#enable", residentCase="enable", level=options.level[0]):
        return False
    device.wake_screen(True)
    device.open_chat()
    if not wait(device.running, 10):
        print("FAIL the listener did not start with the chat")
        return False
    device.shell("input keyevent KEYCODE_HOME")
    time.sleep(2)
    # `am kill` spares a process with a foreground service: the listener survives what ends a cached process.
    device.shell(f"am kill {PACKAGE}")
    time.sleep(3)
    survived = device.running()
    # The debug build's process can be ended like a crash or the system's low memory killer would.
    pid = device.shell(f"pidof {PACKAGE}").strip()
    device.shell(f"run-as {PACKAGE} kill -9 {pid}")
    time.sleep(4)
    gone = not device.running()
    left = device.notifications()
    enabled = PACKAGE in device.listeners()
    device.open_chat()
    resumed = wait(device.running, 10)
    time.sleep(3)
    print(f"  survivesAmKill={survived} goneAfterKill={gone} notificationsAfterKill={left} switchStaysOn={enabled} "
          f"resumedWithTheChat={resumed} recording={device.recording()}")
    return survived and gone and enabled and resumed


def main():
    parser = argparse.ArgumentParser(description=__doc__.splitlines()[0])
    parser.add_argument("--serial", required=True)
    parser.add_argument("--adb", default="adb")
    parser.add_argument("--only", nargs="+", choices=("listener", "pause", "hits", "recorder", "idle", "kill"), default=["listener"])
    parser.add_argument("--install", action="store_true", help="install the debug APK over the app (data kept)")
    parser.add_argument("--tests", default="", help="listener: comma separated method names")
    parser.add_argument("--level", nargs="+", choices=LEVELS, default=["medium"], help="sensitivity")
    parser.add_argument("--count", type=int, default=20)
    parser.add_argument("--min-volume", type=int, default=70)
    parser.add_argument("--tts-engine", default=MACAW_PACKAGE)
    parser.add_argument("--rate", default="1.0")
    parser.add_argument("--minutes", type=float, default=30)
    parser.add_argument("--baseline", action="store_true", help="idle: the same without the listener")
    parser.add_argument("--keep", action="store_true", help="idle, kill: leave the listener on")
    parser.add_argument("--grant-notifications", action="store_true", help="emulators only: pm grant POST_NOTIFICATIONS")
    options = parser.parse_args()
    device = Device(options.adb, options.serial)
    outputs = ROOT / "app/build/outputs/apk"
    abi = device.shell("getprop ro.product.cpu.abi").strip()
    api = device.shell("getprop ro.build.version.sdk").strip()
    if options.install:
        print("install app: " + device.adb("install", "-r", "-t", apk_from_metadata(outputs / "debug", abi)).split()[-1])
    print("install test: " + device.adb("install", "-r", "-t", apk_from_metadata(outputs / "androidTest/debug")).split()[-1])
    if options.grant_notifications and int(api) >= 33:
        device.shell(f"pm grant {PACKAGE} android.permission.POST_NOTIFICATIONS")
    before = device.volume()
    print(f"DEVICE api={api} model={device.shell('getprop ro.product.model').strip()} stone={device.version(PACKAGE)} "
          f"macaw={device.version(MACAW_PACKAGE)} stove={device.version(STOVE_PACKAGE)} volume={before} "
          f"output={device.output()} listeners={device.listeners() or 'none'}")
    device.shell(f"rm -rf {REMOTE}")
    passed = True
    try:
        for case in options.only:
            print(f"== {case}")
            if case == "listener":
                tests = [name for name in options.tests.split(",") if name]
                methods = ",".join(f"{CLASS}DeviceTest#{name}" for name in tests) or CLASS + "DeviceTest"
                passed &= device.instrument(methods)
            elif case == "pause":
                passed &= device.instrument(CLASS + "RealDeviceTest#dictationPausesAndResumes", residentCase="pause")
                print("  " + json.dumps(device.receipt("resident-pause")))
            elif case == "hits":
                if device.output() != "speaker":
                    print(f"FAIL the media stream plays on {device.output()}, not the phone's speaker")
                    passed = False
                    continue
                for level in options.level:
                    passed &= device.instrument(
                        CLASS + "RealDeviceTest#wakeWordHits", residentCase="hits", level=level, count=options.count,
                        minVolume=options.min_volume, ttsEngine=options.tts_engine, rate=options.rate)
                    print("  " + json.dumps(device.receipt(f"resident-hits-{level}")))
            elif case == "recorder":
                device.shell(f"pm grant {PACKAGE}.test android.permission.RECORD_AUDIO")
                passed &= device.instrument(
                    CLASS + "RealDeviceTest#anotherAppRecordingSilencesTheListener", residentCase="recorder",
                    count=min(options.count, 5), minVolume=options.min_volume, ttsEngine=options.tts_engine)
                print("  " + json.dumps(device.receipt("resident-recorder")))
            elif case == "idle":
                passed &= idle(device, options)
            elif case == "kill":
                passed &= kill(device, options)
    finally:
        device.shell("dumpsys battery reset")
        if not options.keep and any(case in options.only for case in ("idle", "kill")):
            device.instrument(CLASS + "RealDeviceTest#disable", residentCase="disable")
        evidence = ROOT / "build/verification/resident" / options.serial
        evidence.mkdir(parents=True, exist_ok=True)
        device.adb("pull", REMOTE, evidence)
        device.shell(f"rm -rf {REMOTE}")
        device.adb("uninstall", PACKAGE + ".test")
    after = device.volume()
    print(f"AFTER volume={after} volumeUnchanged={before == after} running={device.running()} "
          f"listeners={device.listeners() or 'none'} notifications={device.notifications()}")
    print("PASS" if passed else "FAIL")
    return 0 if passed else 1


if __name__ == "__main__":
    sys.exit(main())
