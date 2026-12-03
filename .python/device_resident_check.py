#!/usr/bin/env python3
"""Resident listener checks on one device (roadmap P6-4, P6-5, D31, D210 - D214).

--only listener  ResidentListenerDeviceTest with a scripted 3-Macaw Speech (no sound, no microphone; simulates the power
                 with `dumpsys battery` and always resets it)
--only pause     the real 3-Macaw Speech: three dictations pause the listener and it resumes (no sound)
--only hits      the real 3-Macaw Speech: spoken default wake words through the phone's speaker, --count times each, for
                 every --level, and ten other sentences that must not wake it. Plays sound and raises the media volume to
                 --min-volume percent while it plays: ask the maintainer first.
--only tune      the real 3-Macaw Speech: the same words in wake sessions of their own for each boost:threshold of --grid
                 (d is its default), to choose the sensitivities. Plays sound: ask first.
--only recorder  the real 3-Macaw Speech: the first wake word --count times (at most 5) before, while and after another app
                 (an activity of the test APK, which gets RECORD_AUDIO for the run) records in front. Plays sound: ask first.
--only idle      enables the listener, opens the chat, switches the screen off and measures --minutes: wake words heard,
                 the listener's process, battery statistics (`dumpsys batterystats` after a reset, power simulated as
                 unplugged and reset afterwards). Ask the maintainer first; --baseline measures the same without it.
--only kill      enables the listener, opens the chat, kills the background process with `am kill` (and --force-stop
                 nothing else) and checks that opening the chat resumes it.

--only conversation  ResidentConversationDeviceTest with a scripted 3-Macaw Speech, target and speech engine (no sound)
--only background, chat, interrupt, echo, ignored
                 the real 3-Macaw Speech and speech engine with a scripted target (no request leaves the phone), needs --words:
                 five rounds without a screen (--screen off: behind the lock screen), five rounds in the chat that the wake
                 word opens, wake words that interrupt the waiting and the reading, twenty answers read at --read-volume
                 percent that must not interrupt themselves, and answers that say a wake word. Plays sound: ask first.
--only rest      the screen off for --minutes on simulated battery power in the instrumented app with the scripted target, then
                 one wake word, needs --words: for phones with an online service, where --only idle could send what is said
                 in the room after a hit.
--only engine    a model on the phone: the first answer with the engine in memory and after its release (Q101). No sound.
--only open      enables the listener and leaves the chat; a wake word played by the test APK's own process, without
                 instrumentation, must open the chat over the launcher (--count times). Nothing is said and sent. Plays
                 sound: ask first.

--only takeover  the real 3-Macaw Speech takes the microphone over while the listener waits (P6-6, D210, D245), needs --words:
                 --takeover sheet (its voice input sheet), assistant (its assistant sheet, needs it as the default assistant;
                 the text goes to the button of 3-Stone AI, one chat asks the scripted target)
                 or recognizer (an activity of the test APK, which gets RECORD_AUDIO for the run, recognizing through its
                 RecognitionService) or chat (the microphone button of the chat, a live dictation through its session);
                 a wake word and a sentence played into it must be recognized there, not by the
                 listener, which shows that it is paused and waits again afterwards. Plays sound: ask first.
--only command   a VOICE_COMMAND like the one 3-Macaw Speech's assistant sends (D35) while the listener waits: one chat,
                 the scripted target gets the text, the listener waits again and hears one wake word afterwards, needs
                 --words. Plays sound: ask first.
--only busy      3-Macaw Speech's assistant (the default assistant) opened while the listener records the question after
                 a wake word: the sheet says the microphone is in use (SESSION_BUSY), the listener is not paused and
                 hears the wake word afterwards (P6-6), needs --words. Plays sound: ask first.
--only rival     the real other app's resident listener (--rival stove or macaw), turned on by the maintainer: the switch
                 names it, stays off, explains it and opens that app's settings (P6-6). No sound.

--only reboot    enables the listener, opens the chat (unless locked) and reboots the phone; after the user unlocked it (waits up to 15
                 minutes) the resume reminder is there, the listener is not, and opening the chat resumes it. Ask first.

--words DIR plays the files word0-*.wav and word1-*.wav of DIR as the two default wake words (several voices each, in
turn) instead of a text-to-speech engine of the phone, and other*-*.wav, if there are any, as the sentences that must not
wake it; they are copied into the app's cache and removed again. With --words, --only idle plays one wake word after the
measurement, with the screen still off, and says whether it was heard.

The debug APK must be installed already (--install installs it over the app, data kept); the test APK is installed for
the run (unless the same one is there already) and uninstalled afterwards, or kept with --keep-test for the next run on a
phone that asks the user about every installation. Only counts, times and states are printed, never recognized text. The settings and
the switch of the listener are restored: off, unless --keep.
"""

import argparse
import hashlib
import json
import re
import subprocess
import sys
import time
from pathlib import Path

from device_speech_check import MACAW_PACKAGE, PACKAGE, REMOTE, ROOT, RUNNER, apk_from_metadata

CLASS = PACKAGE + ".speech.ResidentListener"
CONVERSATION = PACKAGE + ".speech.ResidentConversation"
PLAYER = PACKAGE + ".test/" + PACKAGE + ".speech.ResidentPlayerReceiver"
# Cases of ResidentConversationRealDeviceTest: the method and the receipt.
REAL = {
    "background": ("roundsWithoutAScreen", "resident-background"),
    "chat": ("roundsInTheChat", "resident-chat"),
    "interrupt": ("wakeWordsInterrupt", "resident-interrupt"),
    "echo": ("answersDoNotInterruptThemselves", "resident-echo"),
    "ignored": ("answersWithTheWakeWordAreNotInterrupted", "resident-ignored"),
    "rest": ("aWordAfterTheScreenWasOff", "resident-rest"),
    "engine": ("theFirstAnswerAfterTheEngineWasReleased", "resident-engine"),
    "takeover": ("macawTakesTheMicrophoneOver", "resident-takeover"),
    "command": ("aVoiceCommandWhileTheListenerWaits", "resident-command"),
    "busy": ("theAssistantWhileTheListenerRecords", "resident-busy"),
}
# Cases without sound among them.
SILENT = ("engine",)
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

    def set_volume(self, index):
        self.shell(f"cmd media_session volume --stream 3 --set {index}")
        if not self.volume().startswith(f"{index}/"):
            self.shell(f"cmd audio set-volume 3 {index}")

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

    def monitor(self):
        """What the running listener says of itself (ResidentListenerService.dump): states and counts, no text."""
        found = re.search(r"resident (state=.*)", self.shell(f"dumpsys activity service {SERVICE}"))
        return dict(part.split("=", 1) for part in found.group(1).split()) if found else {}

    def wakes(self):
        return int(self.monitor().get("wakes", 0))

    def play(self, name, volume):
        """Plays a pushed file in the test APK's own process; returns when it ended."""
        try:
            return "result=1" in self.shell(f"am broadcast -n {PLAYER} --es file {name} --ei volume {volume}", timeout=60)
        except subprocess.TimeoutExpired:
            return False

    def resumed(self):
        found = re.search(r"(?:topResumedActivity|mResumedActivity|ResumedActivity)[:=].*?(\S+/\S+)",
                          self.shell("dumpsys activity activities"))
        return found.group(1) if found else "none"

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
        # A process that dies, or a connection that breaks, leaves the rest of the tests out without a failure.
        complete = "INSTRUMENTATION_CODE: -1" in output
        if results and not complete:
            print("FAIL the run ended early: " + " ".join(output.split())[-300:])
        return bool(results) and complete and all(status in ("PASS", "SKIP") for status in results.values())

    def receipt(self, name):
        text = self.shell(f"cat {REMOTE}/{name}.json")
        try:
            return json.loads(text)
        except ValueError:
            return {"missing": text.strip()[:120]}

    def install_test(self, apk):
        path = re.search(r"package:(\S+)", self.shell(f"pm path {PACKAGE}.test"))
        if path and hashlib.sha256(Path(apk).read_bytes()).hexdigest() in self.shell(f"sha256sum {path.group(1)}"):
            print("install test: the same one is installed")
        else:
            print("install test: " + self.adb("install", "-r", "-t", apk).split()[-1])

    def uninstall_test(self, keep):
        if not keep:
            self.adb("uninstall", PACKAGE + ".test")

    def wake_screen(self, on):
        awake = "mWakefulness=Awake" in self.shell("dumpsys power")
        if awake != on:
            self.shell("input keyevent " + ("KEYCODE_WAKEUP" if on else "KEYCODE_SLEEP"))
            time.sleep(1)
        if on:
            # A lock screen without a password; behind one no screen is visible and Android gives the microphone to nobody.
            self.shell("wm dismiss-keyguard")
            time.sleep(1)

    def locked(self):
        return "isKeyguardShowing=true" in self.shell("dumpsys window") or "mDreamingLockscreen=true" in self.shell("dumpsys window")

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


def battery(device, package, text):
    """The app's own lines of a `dumpsys batterystats --charged` report: estimated use, CPU time, held wake locks."""
    found = re.search(r"(?:userId|appId)=(\d+)", device.shell(f"dumpsys package {package}"))
    uid = f"u0a{int(found.group(1)) % 100000 - 10000}" if found else "none"
    power = re.search(rf"UID {uid}: ([\d.]+)[^(]*(\([^)]*\))?", text)
    block = re.search(rf"^  {uid}:\n((?:    .*\n)+)", text.replace("\r", ""), re.M)
    cpu = re.search(r"Total cpu time: u=(.*?) s=(.*)", block.group(1)) if block else None
    locks = re.findall(r"Wake lock (\S+): (.*?) (?:partial|realtime)", block.group(1)) if block else []
    return (f"estimatedMah={power.group(1) if power else 'n/a'} {power.group(2) or '' if power else ''} "
            f"cpu=u {cpu.group(1).strip()} s {cpu.group(2).strip()}" if cpu else
            f"estimatedMah={power.group(1) if power else 'n/a'} cpu=n/a") + f" wakeLocks={locks or 'none'}"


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
    # Read along: a flood of other lines can push these few out of the phone's log within the half hour.
    log = subprocess.Popen(device.prefix + ["logcat", "-v", "brief", "-s", "StoneResidentListener:I"], stdout=subprocess.PIPE)
    level_before = re.search(r"level: (\d+)", device.shell("dumpsys battery")).group(1)
    try:
        device.wake_screen(False)
        alive, counted = [], []
        while time.time() - begin < options.minutes * 60:
            time.sleep(min(60, max(1, options.minutes * 60 - (time.time() - begin))))
            alive.append(device.running())
            counted.append(device.wakes())
            if not options.baseline and not alive[-1]:
                print(f"  the listener was gone after {int(time.time() - begin)} s")
                break
        seconds = int(time.time() - begin)
        stats = device.shell("dumpsys batterystats --charged " + PACKAGE)
        macaw = device.shell("dumpsys batterystats --charged " + MACAW_PACKAGE)
        level_after = re.search(r"level: (\d+)", device.shell("dumpsys battery")).group(1)
        wakes_during = device.wakes()
        # One word after the measurement, with the screen still off.
        heard = word_heard(device, options) if options.words and not options.baseline else None
    finally:
        recording = device.recording()
        device.shell("dumpsys battery reset")
        device.wake_screen(True)
        log.terminate()
    log = log.communicate()[0].decode("utf-8", errors="replace")
    print(f"  seconds={seconds} aliveChecks={sum(alive)}/{len(alive)} wakes={log.count('Wake word heard')} "
          f"recording={recording} level={level_before}->{level_after} wakesDuring={wakes_during} heardAfterwards={heard} "
          f"minutesWithAWake={[minute + 1 for minute, n in enumerate(counted) if n > (counted[minute - 1] if minute else 0)] or 'none'}")
    for name, package, text in (("stone", PACKAGE, stats), ("macaw", MACAW_PACKAGE, macaw)):
        print(f"  {name}: {battery(device, package, text)}")
    estimate = re.search(r"Capacity: ([\d.]+), Computed drain: ([\d.]+), actual drain: ([\d.-]+)", stats)
    if estimate:
        print(f"  capacity={estimate.group(1)} computedDrain={estimate.group(2)} actualDrain={estimate.group(3)}")
    path = ROOT / "build/verification/resident" / options.serial
    path.mkdir(parents=True, exist_ok=True)
    label = "baseline" if options.baseline else "listening"
    (path / f"batterystats-{label}-stone.txt").write_text(stats, encoding="utf-8")
    (path / f"batterystats-{label}-macaw.txt").write_text(macaw, encoding="utf-8")
    return options.baseline or (all(alive) and heard is not False)


def word_heard(device, options):
    """Plays the pushed wake words in turn, at most four, until the listener counts a hit."""
    for attempt in range(4):
        before = device.wakes()
        name = device.words[attempt % len(device.words)]
        if not device.play(name, options.min_volume):
            return f"{name} could not be played"
        if wait(lambda: device.wakes() > before, 4):
            return f"play {attempt + 1}"
        time.sleep(1)
    return False


def open_case(device, options):
    """The chat opens over the launcher with nothing but the app's own permissions."""
    if not device.instrument(CLASS + "RealDeviceTest#enable", residentCase="enable", level=options.level[0]):
        return False
    device.wake_screen(True)
    device.open_chat()
    if not wait(device.running, 10):
        print("FAIL the listener did not start with the chat")
        return False
    results, opened = [], 0
    count = min(options.count, 5)
    for _ in range(count):
        device.shell("input keyevent KEYCODE_HOME")
        time.sleep(3)
        heard = word_heard(device, options)
        chat = wait(lambda: f"{PACKAGE}/.ChatActivity" in device.resumed(), 6)
        opened += chat
        results.append(f"heard={heard} route={device.monitor().get('route')} chat={chat}")
        # Nobody says anything: the round and the conversation end after 8 s.
        wait(lambda: device.monitor().get("state") == "WAITING", 15)
        time.sleep(2)
    overlay = device.shell(f"appops get {PACKAGE} SYSTEM_ALERT_WINDOW").strip().splitlines()[:1]
    print(f"  overlay={overlay} opened={opened}/{count}")
    for result in results:
        print("  " + result)
    return opened == count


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
    time.sleep(1)
    crashed = pid in device.shell(f"pidof {PACKAGE}").split()
    if crashed:
        # Some phones (XQ-AT72, Android 12) do not let run-as signal the app.
        device.shell(f"am crash {PACKAGE}")
    time.sleep(4)
    gone = not device.running()
    left = device.notifications()
    enabled = PACKAGE in device.listeners()
    device.open_chat()
    resumed = wait(device.running, 10)
    time.sleep(3)
    print(f"  survivesAmKill={survived} endedBy={'crash' if crashed else 'kill'} goneAfterKill={gone} notificationsAfterKill={left} switchStaysOn={enabled} "
          f"resumedWithTheChat={resumed} recording={device.recording()}")
    return survived and gone and enabled and resumed


def reboot(device, options):
    if not device.instrument(CLASS + "RealDeviceTest#enable", residentCase="enable", level=options.level[0]):
        return False
    # Behind a lock screen with a password no screen is visible and the listener cannot start; the switch is what counts.
    before = False
    if not device.locked():
        device.open_chat()
        before = wait(device.running, 10)
        device.shell("input keyevent KEYCODE_HOME")
    # The package manager writes the component state some ten seconds late; `adb reboot` skips the orderly shutdown.
    time.sleep(15)
    device.shell("svc power reboot", timeout=60)
    print("  rebooting; unlock the phone", flush=True)
    time.sleep(20)
    if not wait(lambda: "true" in device.shell("getprop sys.user.0.ce_available") and
                device.shell("getprop sys.boot_completed").strip() == "1" and not device.locked(), 900):
        print("FAIL the phone was not unlocked")
        return False
    reminded = wait(lambda: RESUME_ID in device.notifications(), 120)
    running, after, enabled = device.running(), device.notifications(), PACKAGE in device.listeners()
    device.wake_screen(True)
    device.open_chat()
    resumed = wait(device.running, 15)
    time.sleep(3)
    print(f"  runningBefore={before} reminded={reminded} runningAfterBoot={running} notificationsAfterBoot={after} switchStaysOn={enabled} "
          f"resumedWithTheChat={resumed} recording={device.recording()} notifications={device.notifications()}")
    return reminded and not running and enabled and resumed and device.notifications() == [LISTENING_ID]


def main():
    parser = argparse.ArgumentParser(description=__doc__.splitlines()[0])
    parser.add_argument("--serial", required=True)
    parser.add_argument("--adb", default="adb")
    parser.add_argument("--only", nargs="+", choices=("listener", "conversation", "pause", "hits", "tune", "recorder", "idle", "kill", "reboot",
                                                        "open", "rival", *REAL),
                        default=["listener"])
    parser.add_argument("--install", action="store_true", help="install the debug APK over the app (data kept)")
    parser.add_argument("--tests", default="", help="listener: comma separated method names")
    parser.add_argument("--level", nargs="+", choices=LEVELS, default=["medium"], help="sensitivity")
    parser.add_argument("--count", type=int, default=20)
    parser.add_argument("--min-volume", type=int, default=70)
    parser.add_argument("--rounds", type=int, help="background, chat, interrupt, echo, ignored, engine: how many")
    parser.add_argument("--read-volume", type=int, default=70, help="interrupt, echo, ignored: media volume while reading")
    parser.add_argument("--screen", choices=("on", "off"), default="off", help="background: the screen")
    parser.add_argument("--takeover", nargs="+", choices=("sheet", "assistant", "recognizer", "chat"), default=["sheet"],
                        help="takeover: how 3-Macaw Speech takes the microphone")
    parser.add_argument("--rival", nargs="+", choices=("stove", "macaw"), default=["stove"], help="rival: the other app")
    parser.add_argument("--target-model", help="engine: the model's id, else the first one that is ready")
    parser.add_argument("--tts-engine", default=MACAW_PACKAGE)
    parser.add_argument("--rate", default="1.0")
    parser.add_argument("--words", type=Path, help="hits, tune, recorder: a directory of recorded wake words")
    parser.add_argument("--grid", default="d:d,2:d,3:d", help="tune: comma separated boost:threshold pairs")
    parser.add_argument("--minutes", type=float, default=30)
    parser.add_argument("--baseline", action="store_true", help="idle: the same without the listener")
    parser.add_argument("--keep", action="store_true", help="idle, kill: leave the listener on")
    parser.add_argument("--keep-test", action="store_true", help="leave the test APK installed")
    parser.add_argument("--grant-notifications", action="store_true", help="emulators only: pm grant POST_NOTIFICATIONS")
    options = parser.parse_args()
    device = Device(options.adb, options.serial)
    outputs = ROOT / "app/build/outputs/apk"
    abi = device.shell("getprop ro.product.cpu.abi").strip()
    api = device.shell("getprop ro.build.version.sdk").strip()
    if options.install:
        print("install app: " + device.adb("install", "-r", "-t", apk_from_metadata(outputs / "debug", abi)).split()[-1])
    device.install_test(apk_from_metadata(outputs / "androidTest/debug"))
    if options.grant_notifications and int(api) >= 33:
        device.shell(f"pm grant {PACKAGE} android.permission.POST_NOTIFICATIONS")
    before = device.volume()
    print(f"DEVICE api={api} model={device.shell('getprop ro.product.model').strip()} stone={device.version(PACKAGE)} "
          f"macaw={device.version(MACAW_PACKAGE)} stove={device.version(STOVE_PACKAGE)} volume={before} "
          f"output={device.output()} listeners={device.listeners() or 'none'}")
    device.shell(f"rm -rf {REMOTE}")
    words = {"words": "pushed"} if options.words else {}
    files = [file for pattern in ("word[01]-*.wav", "other*-*.wav") for file in sorted(options.words.glob(pattern))] \
        if options.words else []
    device.words = [file.name for file in files if file.name.startswith("word")]
    for file in files:
        device.adb("push", file, f"/data/local/tmp/{file.name}")
        device.shell(f"run-as {PACKAGE} sh -c 'mkdir -p cache/resident-words; cat /data/local/tmp/{file.name} "
                     f"> cache/resident-words/{file.name}'")
        if file.name in device.words:
            # For the player in the test APK's own process.
            device.shell(f"run-as {PACKAGE}.test sh -c 'mkdir -p files; cat /data/local/tmp/{file.name} > files/{file.name}'")
        device.shell(f"rm /data/local/tmp/{file.name}")
    device.wake_screen(True)
    if device.locked() and not options.baseline and options.only != ["reboot"]:
        print("FAIL the phone is locked: unlock it first")
        device.uninstall_test(options.keep_test)
        return 1
    stored = "resident-listener.json" in device.shell(f"run-as {PACKAGE} ls files")
    passed = True
    try:
        for case in options.only:
            print(f"== {case}")
            if case == "listener":
                tests = [name for name in options.tests.split(",") if name]
                methods = ",".join(f"{CLASS}DeviceTest#{name}" for name in tests) or CLASS + "DeviceTest"
                passed &= device.instrument(methods)
            elif case == "conversation":
                tests = [name for name in options.tests.split(",") if name]
                methods = ",".join(f"{CONVERSATION}DeviceTest#{name}" for name in tests) or CONVERSATION + "DeviceTest"
                passed &= device.instrument(methods)
            elif case == "takeover":
                if device.output() != "speaker":
                    print(f"FAIL the media stream plays on {device.output()}, not the phone's speaker")
                    passed = False
                    continue
                if "recognizer" in options.takeover:
                    device.shell(f"pm grant {PACKAGE}.test android.permission.RECORD_AUDIO")
                for kind in options.takeover:
                    passed &= device.instrument(f"{CONVERSATION}RealDeviceTest#macawTakesTheMicrophoneOver", **words,
                                                residentCase="takeover", takeover=kind, minVolume=options.min_volume)
                    print("  " + json.dumps(device.receipt(f"resident-takeover-{kind}"), ensure_ascii=False))
                    device.wake_screen(True)
            elif case == "rival":
                for name in options.rival:
                    package = {"stove": STOVE_PACKAGE, "macaw": MACAW_PACKAGE}[name]
                    passed &= device.instrument(CLASS + "RealDeviceTest#anotherAppsListenerIsNamed", residentCase="rival",
                                                rival=package)
                    print("  " + json.dumps(device.receipt(f"resident-rival-{package.rsplit('.', 1)[-1]}")))
            elif case in REAL:
                if case not in SILENT and device.output() != "speaker":
                    print(f"FAIL the media stream plays on {device.output()}, not the phone's speaker")
                    passed = False
                    continue
                method, receipt = REAL[case]
                extra = dict(words, residentCase=case, minVolume=options.min_volume, readVolume=options.read_volume)
                if options.rounds:
                    extra["count"] = options.rounds
                if case == "rest":
                    extra["minutes"] = options.minutes
                if case == "background":
                    extra["screen"] = options.screen
                    receipt += "-" + options.screen
                if options.target_model:
                    extra["targetModel"] = options.target_model
                passed &= device.instrument(f"{CONVERSATION}RealDeviceTest#{method}", **extra)
                print("  " + json.dumps(device.receipt(receipt), ensure_ascii=False))
                device.wake_screen(True)
            elif case == "open":
                passed &= open_case(device, options)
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
                        minVolume=options.min_volume, ttsEngine=options.tts_engine, rate=options.rate, **words)
                    print("  " + json.dumps(device.receipt(f"resident-hits-{level}")))
            elif case == "tune":
                passed &= device.instrument(
                    CLASS + "RealDeviceTest#wakeWordTuning", residentCase="tune", grid=options.grid, count=options.count,
                    minVolume=options.min_volume, ttsEngine=options.tts_engine, rate=options.rate, **words)
                print("  " + json.dumps(device.receipt("resident-tune")))
            elif case == "recorder":
                device.shell(f"pm grant {PACKAGE}.test android.permission.RECORD_AUDIO")
                passed &= device.instrument(
                    CLASS + "RealDeviceTest#anotherAppRecordingSilencesTheListener", residentCase="recorder",
                    count=min(options.count, 5), minVolume=options.min_volume, ttsEngine=options.tts_engine, **words)
                print("  " + json.dumps(device.receipt("resident-recorder")))
            elif case == "idle":
                passed &= idle(device, options)
            elif case == "kill":
                passed &= kill(device, options)
            elif case == "reboot":
                passed &= reboot(device, options)
    finally:
        device.shell("dumpsys battery reset")
        # Spoken and pushed sound files; nothing deletes them when the instrumentation ends.
        device.shell(f"run-as {PACKAGE} sh -c 'rm -rf cache/resident-words; rm -f cache/resident-tts-*.wav'")
        if not stored and not options.keep:
            device.shell(f"run-as {PACKAGE} rm -f files/resident-listener.json")
        if not options.keep and any(case in options.only for case in ("idle", "kill", "reboot", "open")):
            device.instrument(CLASS + "RealDeviceTest#disable", residentCase="disable")
        evidence = ROOT / "build/verification/resident" / options.serial
        evidence.mkdir(parents=True, exist_ok=True)
        device.adb("pull", REMOTE, evidence)
        device.shell(f"rm -rf {REMOTE}")
        device.uninstall_test(options.keep_test)
    after = device.volume()
    if after != before and before != "unknown":
        # A speaker in the app could not lower it again without a screen (ColorOS 15).
        device.set_volume(int(before.split("/")[0]))
        print(f"  the volume was {after}, set back to {device.volume()}")
    print(f"AFTER volume={after} volumeUnchanged={before == after} running={device.running()} "
          f"listeners={device.listeners() or 'none'} notifications={device.notifications()}")
    print("PASS" if passed else "FAIL")
    return 0 if passed else 1


if __name__ == "__main__":
    sys.exit(main())
