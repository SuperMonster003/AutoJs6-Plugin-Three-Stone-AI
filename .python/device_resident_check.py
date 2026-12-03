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
--only kill      enables the listener, opens the chat, shows that `am kill` spares it, then ends the process like the low
                 memory killer (`run-as kill -9`, else JDWP's VirtualMachine.Exit on the debug build, else `am crash`, which
                 finishes the screen on top; never `am force-stop`): within --restart-wait seconds the
                 system's restart posts "tap to resume" (643, D247) and stops; opening the chat (the tap) listens again (with
                 --words a wake word is played: sound). Then a listening time that ran out meanwhile and a listener the user
                 turned off: neither brings a reminder within --quiet-wait seconds (--kill-cases home). Then (D249) the
                 chat, and the voice settings page, left on top with the screen off when the process ends: the restarted
                 process may resume that screen behind the lock screen, and the listener waits for the user ("tap to
                 resume" stays --away-wait seconds, no listening notification, 3-Macaw Speech does not record); on a
                 phone without a lock password the screen is then turned on and unlocked, and the screen on top resumes
                 the listener without a tap (--kill-cases chat settings). With a lock password the maintainer unlocks the
                 phone before and after each of these cases (--unlock-wait seconds; 0 leaves the unlocking out).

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
--only timeline  one background wake conversation with an online service (--target-model, else the first ready one; one
                 request), read by a silent fake engine: when the pieces of the reply arrived and the sentences were queued,
                 suspension, Doze and standby bucket (--screen off: unplugged and the screen off first, then
                 --off-seconds, 3 by default, before asking). No sound.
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
import socket
import struct
import subprocess
import tempfile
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
    "timeline": ("aRemoteAnswerTimeline", "resident-timeline"),
    "takeover": ("macawTakesTheMicrophoneOver", "resident-takeover"),
    "command": ("aVoiceCommandWhileTheListenerWaits", "resident-command"),
    "busy": ("theAssistantWhileTheListenerRecords", "resident-busy"),
}
# Cases without sound among them.
SILENT = ("engine", "timeline")
SERVICE = PACKAGE + "/.speech.ResidentListenerService"
ACTION = "org.autojs.plugin.speech.action.RESIDENT_LISTENER"
STOVE_PACKAGE = "io.github.supermonster003.autojs6.plugin.three.stove.agent"
LISTENING_ID, STOPPED_ID, RESUME_ID = 641, 642, 643
LEVELS = ("high", "medium", "low")


class Device:
    def __init__(self, adb, serial):
        self.serial = serial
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
        found = re.search(r"(?:topResumedActivity|mResumedActivity|ResumedActivity)[:=].*?(\S+/[^\s}]+)",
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

    def write_settings(self, text):
        """Replaces the listener's settings file of the app (run-as cannot read files of the shell)."""
        with tempfile.NamedTemporaryFile("w", suffix=".json", delete=False, encoding="utf-8") as file:
            file.write(text)
        try:
            self.adb("push", file.name, "/data/local/tmp/resident-listener.json")
        finally:
            Path(file.name).unlink()
        self.shell(f"run-as {PACKAGE} sh -c 'cat /data/local/tmp/resident-listener.json > files/resident-listener.json'")
        self.shell("rm /data/local/tmp/resident-listener.json")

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


# When `am crash` last ended the app on each phone; see end_process.
CRASHED = {}
CRASH_SPACING = 125

# Logged where a visible screen notes that the system ended the last listening process (D247).
ENDED_NOTE = "was ended by the system in the background"


def jdwp_exit(device, pid):
    """Ends the debug build's process with JDWP's VirtualMachine.Exit (command set 1, command 10): it exits as the low
    memory killer would end it, the system keeps its screens and restarts its sticky service, which a crash does not (the
    system finishes the crashed app's screen on top, so nothing is recreated behind the lock screen)."""
    with socket.socket() as probe:
        probe.bind(("127.0.0.1", 0))
        port = probe.getsockname()[1]
    if "error" in device.adb("forward", f"tcp:{port}", f"jdwp:{pid}").lower():
        return False
    try:
        with socket.create_connection(("127.0.0.1", port), timeout=10) as connection:
            connection.sendall(b"JDWP-Handshake")
            reply = b""
            while len(reply) < 14:
                part = connection.recv(14 - len(reply))
                if not part:
                    return False
                reply += part
            if reply != b"JDWP-Handshake":
                return False
            connection.sendall(struct.pack(">IIBBBi", 15, 1, 0, 1, 10, 0))
            try:
                connection.recv(64)
            except OSError:
                pass
    except OSError:
        return False
    finally:
        device.adb("forward", "--remove", f"tcp:{port}")
    return wait(lambda: pid not in device.shell(f"pidof {PACKAGE}").split(), 10)


def end_process(device):
    """Ends the app's process the way the low memory killer would (never `am force-stop`, after which the system restarts
    nothing); returns how: kill (run-as), exit (JDWP, where SELinux denies run-as a signal to the app: XQ-AT72 and
    XQ-DQ72), else crash."""
    pid = device.shell(f"pidof {PACKAGE}").strip()
    if not pid:
        return "none"
    device.shell(f"run-as {PACKAGE} kill -9 {pid}")
    time.sleep(1)
    if pid in device.shell(f"pidof {PACKAGE}").split() and jdwp_exit(device, pid):
        return "exit"
    if pid in device.shell(f"pidof {PACKAGE}").split():
        # A second crash within two minutes counts as repeating: the crash dialog keeps the process alive and its services
        # are not restarted (XQ-AT72 and XQ-DQ72 at 10 s and at 65 s). Crashes are spaced by more than that.
        pause = CRASH_SPACING - (time.time() - CRASHED.get(device.serial, 0))
        if pause > 0:
            print(f"  waiting {pause:.0f} s between crashes", flush=True)
            time.sleep(pause)
        device.shell(f"am crash {PACKAGE}")
        CRASHED[device.serial] = time.time()
        return "crash"
    return "kill"


def reminded_within(device, seconds):
    """Seconds until the resume reminder (643) appeared, or None."""
    started = time.time()
    if wait(lambda: RESUME_ID in device.notifications(), seconds):
        return round(time.time() - started, 1)
    return None


def listening_again(device, options):
    """After the chat opened: the listener runs, shows 641 alone and waits with 3-Macaw Speech recording; with --words a
    played wake word is heard (sound), else the waiting session stands for it."""
    running = wait(device.running, 15)
    waiting = wait(lambda: device.monitor().get("state") == "WAITING", 20)
    recording = wait(device.recording, 10)
    heard = word_heard(device, options) if device.words else "not played"
    return running, waiting, recording, heard


def device_seconds(device):
    return int(device.shell("date +%s").strip())


def logged_since(device, since, text):
    """The listener logged [text] at or after the phone's time [since]."""
    for line in device.shell("logcat -d -v epoch -s StoneResidentListener:I").splitlines():
        fields = line.split()
        if fields and re.fullmatch(r"\d+\.\d+", fields[0]) and float(fields[0]) >= since and text in line:
            return True
    return False


def noted_since(device, since):
    """The one-time note of a visible screen (D247) was shown at or after the phone's time [since]."""
    return logged_since(device, since, ENDED_NOTE)


def kill(device, options):
    """D247: the system ends the process while the listener is on. Where it restarts the sticky service (AOSP, Sony), the
    service only posts "tap to resume" (643) and stops; tapping it (opening the chat) listens again. Where it does not
    (ColorOS 15), nothing appears until the chat opens, which listens again and notes once that the system ended it. No
    reminder and no note after a listening time ran out, nor after the user turned the listener off."""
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
    ended = end_process(device)
    reminded = reminded_within(device, options.restart_wait)
    restarts = reminded is not None
    after = device.notifications()
    running = device.running()
    enabled = PACKAGE in device.listeners()
    print(f"  1 on: survivesAmKill={survived} endedBy={ended} restarted={restarts} remindedAfterSeconds={reminded} "
          f"notifications={after} running={running} switchStaysOn={enabled}")
    first = survived and after == ([RESUME_ID] if restarts else []) and not running and enabled
    # The tap opens the chat (the reminder's content intent), which resumes the listener; without a restart the chat is
    # opened from the launcher and notes the end once.
    since = device_seconds(device)
    device.open_chat()
    running, waiting, recording, heard = listening_again(device, options)
    shown = device.notifications()
    noted = noted_since(device, since)
    print(f"  1 tap: running={running} waiting={waiting} recording={recording} heard={heard} notifications={shown} "
          f"noted={noted}")
    first &= running and waiting and recording and heard is not False and shown == [LISTENING_ID] and noted != restarts

    # 2. The listening time ran out while the process was gone: the restart, else the next visible screen, turns the
    # switch off without a reminder or a note.
    device.shell("input keyevent KEYCODE_HOME")
    time.sleep(2)
    now = int(device.shell("date +%s").strip()) * 1000
    settings = json.loads(device.shell(f"run-as {PACKAGE} cat files/resident-listener.json"))
    settings.update(duration="10", deadline=now - 60_000)
    device.write_settings(json.dumps(settings, ensure_ascii=True))
    ended = end_process(device)
    quiet = not wait(lambda: RESUME_ID in device.notifications(), options.quiet_wait)
    off_before = PACKAGE not in device.listeners()
    since = device_seconds(device)
    device.open_chat()
    time.sleep(2)
    enabled = PACKAGE in device.listeners()
    noted = noted_since(device, since)
    print(f"  2 timed out: endedBy={ended} noReminder={quiet} switchOffBeforeTheChat={off_before} "
          f"switchTurnedOff={not enabled} noted={noted} running={device.running()} notifications={device.notifications()}")
    second = (quiet and (off_before or not restarts) and not enabled and not noted and not device.running()
              and device.notifications() == [])

    # 3. The user turned it off (Turn off of the notification, the same command), then the process ended: nothing comes back.
    device.shell("input keyevent KEYCODE_HOME")
    time.sleep(2)
    if not device.instrument(CLASS + "RealDeviceTest#enable", residentCase="enable", level=options.level[0]):
        return False
    device.wake_screen(True)
    device.open_chat()
    started = wait(device.running, 10)
    # The notification's Turn off starts the service with this action; run-as sends it as the app itself (user 0: the
    # app may not address the "current" user).
    device.shell(f"run-as {PACKAGE} am startservice --user 0 -n {SERVICE} -a {PACKAGE}.RESIDENT_TURN_OFF")
    off = wait(lambda: PACKAGE not in device.listeners() and not device.running(), 10)
    device.shell("input keyevent KEYCODE_HOME")
    time.sleep(2)
    ended = end_process(device)
    quiet = not wait(lambda: RESUME_ID in device.notifications(), options.quiet_wait)
    since = device_seconds(device)
    device.open_chat()
    time.sleep(2)
    noted = noted_since(device, since)
    print(f"  3 turned off: startedWithTheChat={started} turnedOff={off} endedBy={ended} noReminder={quiet} noted={noted} "
          f"running={device.running()} notifications={device.notifications()}")
    third = started and off and quiet and not noted and not device.running() and device.notifications() == []
    device.shell("input keyevent KEYCODE_HOME")
    return first and second and third


# The screens of this app that resume the listener (D30). The voice settings page is private, and its alias for other
# apps needs org.autojs.permission.PLUGIN, a signature permission of AutoJs6: neither the shell nor run-as may open it.
PAGES = {"chat": ".ChatActivity", "settings": ".SpeechSettingsActivity"}

# Logged where a screen resumed without the user and the listener waits (D249).
AWAY_NOTE = "while the user is away"


def unlocked_by_the_maintainer(device, options, when):
    """Behind a lock screen with a password: waits up to --unlock-wait seconds for the maintainer to unlock the phone."""
    if not device.locked():
        return True
    if options.unlock_wait <= 0:
        return False
    print(f"  waiting up to {options.unlock_wait} s for the maintainer to unlock the phone {when}", flush=True)
    return wait(lambda: not device.locked(), options.unlock_wait)


def kill_on_top(device, options, page):
    """D249: the system ends the process while [page] is on top with the screen off. Where it restarts the sticky service
    (Sony) it may recreate that screen behind the lock screen and resume it briefly: on XQ-DQ72 at 19:46:43 (P6-6b) "tap to
    resume" went after 171 ms and the listener listened again with the screen off. Now the listener waits for the user:
    643 stays --away-wait seconds (where the system restarts the service), 641 and the service stay away and 3-Macaw Speech
    does not record. Then, on a phone without a lock password, the screen is turned on and the lock screen dismissed: the
    screen on top resumes the listener without a tap."""
    device.wake_screen(True)
    if not unlocked_by_the_maintainer(device, options, f"before the {page} case"):
        print(f"FAIL the lock screen needs a password before the {page} case")
        return False
    if not device.instrument(CLASS + "RealDeviceTest#enable", residentCase="enable", level=options.level[0]):
        return False
    device.wake_screen(True)
    if page == "chat" or not device.resumed().endswith(PAGES[page]):
        device.open_chat()
    if page != "chat":
        # The maintainer opens the page from the chat (Settings > Voice); the chat has started the listener already.
        print(f"  waiting up to {options.unlock_wait} s for the maintainer to open Settings > Voice from the chat", flush=True)
        if not wait(lambda: device.resumed().endswith(PAGES[page]), options.unlock_wait):
            print(f"FAIL the {page} page was not opened")
            return False
        time.sleep(3)
    if not wait(device.running, 10):
        print(f"FAIL the listener did not start with the {page}")
        return False
    top = device.resumed().rstrip("}").strip()
    device.wake_screen(False)
    time.sleep(3)
    since = device_seconds(device)
    ended = end_process(device)
    reminded = reminded_within(device, options.restart_wait)
    restarts = reminded is not None
    # The restarted process, the screen on top resumed behind the lock screen or not: nothing listens without the user.
    held, listening, recording, checks = restarts, False, False, 0
    end = time.time() + options.away_wait
    while time.time() < end:
        shown = device.notifications()
        held &= RESUME_ID in shown
        listening |= LISTENING_ID in shown or device.running()
        recording |= device.recording()
        checks += 1
        time.sleep(1)
    away = logged_since(device, since, AWAY_NOTE)
    print(f"  {page} on top, screen off: top={top.rsplit('.', 1)[-1]} endedBy={ended} restarted={restarts} "
          f"remindedAfterSeconds={reminded} reminderHeldSeconds={options.away_wait if held else 'no'} "
          f"listeningAgain={listening} macawRecorded={recording} checks={checks} screenResumedAway={away} "
          f"notifications={device.notifications()}")
    waited = (held or not restarts) and not listening and not recording
    # The user unlocks the phone: the screen on top resumes the listener (D30, D249).
    since = device_seconds(device)
    device.wake_screen(True)
    if not unlocked_by_the_maintainer(device, options, f"after the {page} case"):
        print(f"  {page} unlocked: the lock screen needs a password; left to the maintainer")
        device.shell("input keyevent KEYCODE_SLEEP")
        return waited
    running, waiting, recording, heard = listening_again(device, options)
    shown = device.notifications()
    noted = noted_since(device, since)
    print(f"  {page} unlocked: top={device.resumed().rstrip('}').strip().rsplit('.', 1)[-1]} running={running} waiting={waiting} "
          f"recording={recording} heard={heard} notifications={shown} noted={noted}")
    resumed = running and waiting and recording and heard is not False and shown == [LISTENING_ID] and noted != restarts
    device.shell("input keyevent KEYCODE_HOME")
    time.sleep(2)
    return waited and resumed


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
    parser.add_argument("--screen", choices=("on", "off"), default="off", help="background, timeline: the screen")
    parser.add_argument("--takeover", nargs="+", choices=("sheet", "assistant", "recognizer", "chat"), default=["sheet"],
                        help="takeover: how 3-Macaw Speech takes the microphone")
    parser.add_argument("--rival", nargs="+", choices=("stove", "macaw"), default=["stove"], help="rival: the other app")
    parser.add_argument("--target-model", help="engine, timeline: the model's id, else the first one that is ready")
    parser.add_argument("--off-seconds", type=int, help="timeline with --screen off: how long the screen stays off before asking")
    parser.add_argument("--tts-engine", default=MACAW_PACKAGE)
    parser.add_argument("--rate", default="1.0")
    parser.add_argument("--words", type=Path, help="hits, tune, recorder: a directory of recorded wake words")
    parser.add_argument("--grid", default="d:d,2:d,3:d", help="tune: comma separated boost:threshold pairs")
    parser.add_argument("--minutes", type=float, default=30)
    parser.add_argument("--baseline", action="store_true", help="idle: the same without the listener")
    parser.add_argument("--restart-wait", type=int, default=120, help="kill: seconds to wait for the system's restart")
    parser.add_argument("--quiet-wait", type=int, default=45, help="kill: seconds in which no reminder may appear")
    parser.add_argument("--kill-cases", nargs="+", choices=("home", "chat", "settings"), default=["home", "chat", "settings"],
                        help="kill: the home screen on top (cases 1 - 3), the chat or the voice settings page on top (D249)")
    parser.add_argument("--unlock-wait", type=int, default=0,
                        help="kill: seconds to wait for the maintainer to unlock a phone with a lock password before and "
                             "after each of the chat and settings cases (0: do not wait)")
    parser.add_argument("--away-wait", type=int, default=60,
                        help="kill with the chat or the settings on top: seconds the reminder must stay without the user")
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
    if (options.only != ["reboot"] and not options.baseline
            and not unlocked_by_the_maintainer(device, options, "before the first case")):
        print("FAIL the phone is locked: unlock it first")
        device.uninstall_test(options.keep_test)
        return 1
    stored = "resident-listener.json" in device.shell(f"run-as {PACKAGE} ls files")
    # The cases that turn the listener on and off leave the maintainer's switch and settings as they found them.
    saved = device.shell(f"run-as {PACKAGE} cat files/resident-listener.json") if stored else None
    was_on = PACKAGE in device.listeners()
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
                if case in ("background", "timeline"):
                    extra["screen"] = options.screen
                    receipt += "-" + options.screen
                if case == "timeline" and options.off_seconds is not None:
                    extra["offSeconds"] = options.off_seconds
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
                if "home" in options.kill_cases:
                    passed &= kill(device, options)
                for page in ("chat", "settings"):
                    if page in options.kill_cases:
                        passed &= kill_on_top(device, options, page)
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
            if was_on:
                device.instrument(CLASS + "RealDeviceTest#enable", residentCase="enable")
            if saved is not None:
                device.write_settings(saved)
            print(f"  restored: switch={'on' if PACKAGE in device.listeners() else 'off'} (was {'on' if was_on else 'off'}) "
                  f"settings={'restored' if saved is not None else 'none'}")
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
