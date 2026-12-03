#!/usr/bin/env python3
"""Run the 3-Stone AI speech device tests (roadmap section 10, P5 and P6) on one device.

Installs the debug APK for the device ABI and the androidTest APK, runs the selected
instrumentation classes one after another, pulls receipts and screenshots into
build/verification/speech/<serial>/ and prints one line per class plus the key values
of each receipt. Recognized and spoken text is never printed or stored.

Dialogs that need a person (system chooser, permissions) are left to the maintainer;
these tests use fake recognizers and engines unless a class says otherwise.

P6 (live dictation through 3-Macaw Speech's session): `macaw` probes the real 3-Macaw Speech
(the emulator checks the two fallbacks, a phone with it opens, cancels and finishes a session),
`live` drives the chat with a fake session source; on request `live-acoustic` plays en.wav twice
through the phone's speaker (media volume raised to --min-volume percent only when lower, restored),
`live-permission` needs 3-Macaw Speech's microphone permission revoked (--revoke-macaw-microphone
does it) and the maintainer to allow it in the dialog, `live-busy` needs another app's resident
listener holding 3-Macaw Speech's microphone with a foreground session (3-Stove Agent 1.4.x, or 3-Macaw
Speech 1.5.x); 3-Stove Agent 1.5.0+ with 3-Macaw Speech 1.6.0+ yields the microphone, so the case is
skipped with otherListenerYielded in its receipt.

P6-3 (the voice conversation on that session): `live-conversation` runs the voice conversation cases with a fake
session source; on request `conversation-local-live` talks ten rounds with the device's own LiteRT model through the
real session, the phone playing the first sentence of en.wav through its speaker each round (media volume raised to
--min-volume percent only while it plays), the replies read at the phone's own volume.

P6-3b (3-stone-voice-1c, A1): `conversation-local-summary` talks rounds of three with the device's own LiteRT model,
with a maximum output of 4096 tokens (the budget "unlimited" had before D230, so the session is rebuilt every round),
and idles between them until a local context summary has taken the engine and finished; `conversation-local-memory`
(Q95 / D230) talks six rounds with a fact said in round 1 and asked in rounds 3 and 6, idling after rounds 3 and 6,
and records first-sound times, session rebuilds, summaries and the PSS of both processes; --maximum-output-tokens 4096
repeats it with the budget from before D230. In both the recognizer is the scripted fake and a silent engine reads the
replies, so they make no sound; they are skipped on a phone without a ready local model. The engine handover between
the chat and the script provider (D227) needs AutoJs6 and runs with device_engine_handover.py.
"""

import argparse
import json
from pathlib import Path
import re
import shlex
import subprocess
import sys
import time

ROOT = Path(__file__).resolve().parents[1]
PACKAGE = "io.github.supermonster003.autojs6.plugin.threestoneai"
RUNNER = PACKAGE + ".test/androidx.test.runner.AndroidJUnitRunner"
REMOTE = f"/sdcard/Android/data/{PACKAGE}/files/speech-check"
CLASSES = {
    "settings": PACKAGE + ".speech.SpeechSettingsDeviceTest",
    "dictation": PACKAGE + ".speech.SpeechDictationDeviceTest",
    "reading": PACKAGE + ".speech.SpeechReadingDeviceTest",
    "conversation": PACKAGE + ".speech.SpeechConversationDeviceTest",
    "voice-command": PACKAGE + ".speech.SpeechVoiceCommandDeviceTest",
    "engine": PACKAGE + ".speech.SpeechEngineLatencyDeviceTest",
    "conversation-local": PACKAGE + ".speech.SpeechConversationRealDeviceTest#localTargetTenRounds",
    "conversation-online": PACKAGE + ".speech.SpeechConversationRealDeviceTest#onlineTargetTenRounds",
    "macaw": PACKAGE + ".speech.MacawSpeechDeviceTest",
    "live": PACKAGE + ".speech.SpeechLiveDictationDeviceTest",
    "live-acoustic": PACKAGE + ".speech.LiveDictationRealDeviceTest#twoSentencesThroughTheSpeaker",
    "live-conversation": PACKAGE + ".speech.SpeechLiveConversationDeviceTest",
    "conversation-local-live": PACKAGE + ".speech.SpeechConversationRealDeviceTest#localTargetTenRoundsThroughTheSession",
    "conversation-local-summary": PACKAGE + ".speech.SpeechConversationRealDeviceTest#localTargetRoundsAcrossASummary",
    "conversation-local-memory": PACKAGE + ".speech.SpeechConversationRealDeviceTest#localTargetRemembersAFactAcrossRounds",
    "reading-language": PACKAGE + ".speech.SpeechReadingLanguageRealDeviceTest",
}
MACAW_PACKAGE = "io.github.supermonster003.autojs6.plugin.three.macaw.speech"
# These play sound through the speaker at the device's media volume: never on adjacent phones at once.
ACOUSTIC = {"engine", "conversation-local", "conversation-online", "live-acoustic", "conversation-local-live",
            "reading-language"}
# These wait for the maintainer on the phone (roadmap 10.5 E4); run one at a time on request.
MANUAL = {
    "manual-dictation": "tap the microphone once and say a sentence",
    "manual-conversation": "long press the microphone, talk a few rounds, then cancel the recognizer",
    "manual-assistant": "hold the power button, speak, then tap \"3-Stone AI\"",
    "live-permission": "allow 3-Macaw Speech to use the microphone in the dialog that opens",
    "live-busy": "keep 3-Stove Agent's resident listener on during the run (1.4.x, or 3-Macaw Speech 1.5.x)",
}
CLASSES.update({
    "manual-dictation": PACKAGE + ".speech.SpeechManualDeviceTest#dictateOnce",
    "manual-conversation": PACKAGE + ".speech.SpeechManualDeviceTest#voiceConversation",
    "manual-assistant": PACKAGE + ".speech.SpeechManualDeviceTest#voiceCommandFromTheAssistant",
    "live-permission": PACKAGE + ".speech.LiveDictationRealDeviceTest#deniedMicrophoneOpensMacawsDialog",
    "live-busy": PACKAGE + ".speech.LiveDictationRealDeviceTest#busyMicrophoneFallsBackToTheSheet",
})
# Instrumentation arguments that switch on the cases of a shared class.
ARGUMENTS = {
    "live-acoustic": ["-e", "acoustic", "true"],
    "conversation-local-live": ["-e", "acoustic", "true"],
    "live-permission": ["-e", "permission", "true"],
    "live-busy": ["-e", "busy", "true"],
    "conversation-local-memory": ["-e", "contextMemory", "true"],
}


def apk_from_metadata(directory, abi=None):
    metadata = json.loads((directory / "output-metadata.json").read_text(encoding="utf-8"))
    elements = metadata["elements"]
    matching = [item for item in elements if any(
        entry.get("filterType") == "ABI" and entry.get("value") == abi
        for entry in item["filters"]
    )] if abi else []
    candidates = matching or [item for item in elements if not item["filters"]]
    if len(candidates) != 1:
        raise ValueError(f"Expected one compatible APK in {directory}")
    return directory / candidates[0]["outputFile"]


def summarize(output):
    """Returns (passed, tests, failures) from `am instrument -r` output."""
    tests = len(re.findall(r"^INSTRUMENTATION_STATUS_CODE: 1\s*$", output, re.MULTILINE))
    failed = len(re.findall(r"^INSTRUMENTATION_STATUS_CODE: -2\s*$", output, re.MULTILINE))
    errors = len(re.findall(r"^INSTRUMENTATION_STATUS_CODE: -1\s*$", output, re.MULTILINE))
    crashed = bool(re.search(r"INSTRUMENTATION_FAILED|Process crashed", output))
    passed = tests > 0 and failed == 0 and errors == 0 and not crashed
    return passed, tests, failed + errors + int(crashed)


def engine_events(shell, receipt):
    """D248, D249: the language each reading reached the engine with, from the engine's own `tts_speak_success` events
    (engine, caller_uid, caller_pid, length, locale, rate, pitch, engine_latency, engine_total, audio_length) of this
    app's uid within each reading's window, with the characters spoken and the milliseconds of audio per character (a
    voice that skips the words of another script reads 81 characters of English in 249 ms, about 3 ms each; spoken
    English takes some 60 ms per character)."""
    found = re.search(r"(?:userId|appId)=(\d+)", shell("dumpsys", "package", PACKAGE, check=False))
    if not found:
        return
    uid = found.group(1)
    events = []
    for line in shell("logcat", "-b", "events", "-d", "-v", "epoch", "-s", "tts_speak_success", check=False).splitlines():
        match = re.match(r"\s*(\d+\.\d+).*tts_speak_success: \[(.*)\]", line)
        if match:
            fields = match.group(2).split(",")
            if len(fields) >= 6 and fields[1] == uid:
                events.append((float(match.group(1)) * 1000, fields))
    starts = sorted(value for key, value in receipt.items() if key.endswith(".startedAt"))
    for name in sorted({key.split(".")[0] for key in receipt if key.endswith(".startedAt")}):
        start = receipt[f"{name}.startedAt"]
        # Up to 2 s after the reading, but not into the next one.
        end = min([receipt[f"{name}.endedAt"] + 2000] + [later for later in starts if later > start])
        spoken = [fields for at, fields in events if start <= at <= end]
        locales = sorted({fields[4] for fields in spoken})
        engines = sorted({fields[0] for fields in spoken})
        characters = sum(int(fields[3]) for fields in spoken if fields[3].strip().isdigit())
        audio = [int(fields[9]) for fields in spoken if len(fields) >= 10 and fields[9].strip().lstrip("-").isdigit()]
        per_character = round(sum(audio) / characters, 1) if audio and characters else None
        print(f"  {name}: interface={receipt.get(name + '.interface')} applied={receipt.get(name + '.applied')} "
              f"ttsSpeakSuccess={len(spoken)} locale={','.join(locales) or 'none'} engine={','.join(engines) or 'none'} "
              f"rate={','.join(sorted({fields[5] for fields in spoken})) or 'none'} characters={characters} "
              f"audioMillis={sum(audio) if audio else 'none'} millisPerCharacter={per_character}")


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--serial", required=True)
    parser.add_argument("--adb", default="adb")
    parser.add_argument("--only", default=",".join(name for name in CLASSES if name not in ACOUSTIC | set(MANUAL)),
                        help="comma-separated: " + ", ".join(CLASSES) + "; acoustic and manual ones only on request")
    parser.add_argument("--no-install", action="store_true")
    parser.add_argument("--keep-test-apk", action="store_true",
                        help="leave the test APK (and its fake recognizer) installed")
    parser.add_argument("--force", action="store_true",
                        help="run even when another app is in the foreground")
    parser.add_argument("--prefer-macaw", choices=["true", "false"],
                        help="manual tests: set \"Prefer 3-Macaw Speech\" for this run only")
    parser.add_argument("--target-model", help="real-target conversations: the exact model ID to use")
    parser.add_argument("--list-targets", action="store_true",
                        help="real-target conversations: only list the ready targets (model and provider)")
    parser.add_argument("--maximum-output-tokens", type=int,
                        help="conversation-local-memory: a configured maximum output (default: unlimited); "
                             "4096 gives the budget unlimited had before D230")
    parser.add_argument("--min-volume", type=int, default=70,
                        help="live-acoustic, conversation-local-live: lowest media volume in percent while the test "
                             "audio plays (raised only when lower, then restored)")
    parser.add_argument("--revoke-macaw-microphone", action="store_true",
                        help="live-permission: revoke 3-Macaw Speech's RECORD_AUDIO first (the maintainer allows it again)")
    parser.add_argument("--output", type=Path, default=ROOT / "build/verification/speech")
    args = parser.parse_args()
    selected = [name.strip() for name in args.only.split(",") if name.strip()]
    unknown = [name for name in selected if name not in CLASSES]
    if unknown:
        parser.error("unknown test: " + ", ".join(unknown))
    output = args.output / args.serial
    output.mkdir(parents=True, exist_ok=True)

    def adb(*command, check=True, timeout=900):
        result = subprocess.run([args.adb, "-s", args.serial, *map(str, command)],
                                stdout=subprocess.PIPE, stderr=subprocess.PIPE, timeout=timeout)
        if check and result.returncode != 0:
            detail = (result.stderr or result.stdout).decode("utf-8", errors="replace").strip()
            raise RuntimeError(f"adb {command[0]} failed: {detail[-400:]}")
        return result.stdout.decode("utf-8", errors="replace")

    def shell(*command, **kwargs):
        return adb("shell", shlex.join(map(str, command)), **kwargs)

    sdk = shell("getprop", "ro.build.version.sdk").strip()
    model = shell("getprop", "ro.product.model").strip()
    abi = shell("getprop", "ro.product.cpu.abi").strip()
    print(f"device {args.serial} model={model} api={sdk} abi={abi}")
    # The tests open the chat in front; do not take the screen from someone using the phone.
    home = shell("cmd", "package", "resolve-activity", "--brief", "-a", "android.intent.action.MAIN",
                 "-c", "android.intent.category.HOME", check=False).strip().splitlines()
    home_package = home[-1].split("/")[0] if home else ""
    activities = shell("dumpsys", "activity", "activities", check=False)
    front = re.search(r"(?:topResumedActivity|mResumedActivity)[=:] ?ActivityRecord\{\S+ u\d+ ([^/ ]+)/", activities)
    front_package = front.group(1) if front else ""
    allowed = {home_package, PACKAGE, PACKAGE + ".test", ""}
    if front_package not in allowed and not front_package.endswith(".launcher") and not args.force:
        print(f"BUSY {front_package} is in the foreground; rerun with --force when the phone is free")
        return 2
    if not args.no_install:
        adb("install", "-r", "-t", apk_from_metadata(ROOT / "app/build/outputs/apk/debug", abi))
        adb("install", "-r", "-t", apk_from_metadata(ROOT / "app/build/outputs/apk/androidTest/debug"))
    shell("rm", "-rf", REMOTE, check=False)
    macaw = re.search(r"versionName=(\S+)", shell("dumpsys", "package", MACAW_PACKAGE, check=False))
    print(f"  3-Macaw Speech {macaw.group(1) if macaw else 'not installed'}")

    all_passed = True
    try:
        for name in selected:
            if name in MANUAL:
                print(f"  {name}: waiting for the maintainer to {MANUAL[name]}", flush=True)
            if name in ACOUSTIC:
                volume = shell("cmd", "media_session", "volume", "--stream", "3", "--get", check=False)
                if "volume is" not in volume:
                    # API 28 has no media_session shell command.
                    volume = shell("media", "volume", "--stream", "3", "--get", check=False)
                level = re.search(r"volume is (\d+) in range \[(\d+)\.\.(\d+)\]", volume)
                print(f"  {name} plays sound; media volume {level.group(1) + '/' + level.group(3) if level else 'unknown'}")
            extra = ["-e", "preferMacaw", args.prefer_macaw] if args.prefer_macaw else []
            if args.target_model:
                extra += ["-e", "targetModel", args.target_model]
            if args.list_targets:
                extra += ["-e", "listTargets", "true"]
            extra += ARGUMENTS.get(name, [])
            if name == "conversation-local-memory" and args.maximum_output_tokens:
                extra += ["-e", "maximumOutputTokens", str(args.maximum_output_tokens)]
            if name in ("live-acoustic", "conversation-local-live"):
                extra += ["-e", "minVolume", str(args.min_volume)]
            if name == "live-permission" and args.revoke_macaw_microphone:
                shell("pm", "revoke", MACAW_PACKAGE, "android.permission.RECORD_AUDIO", check=False)
                print("  revoked 3-Macaw Speech's microphone permission")
            result = shell("am", "instrument", "-w", "-r", *extra, "-e", "class", CLASSES[name], RUNNER, timeout=1800)
            (output / f"{name}-instrumentation.txt").write_text(result, encoding="utf-8")
            passed, tests, failures = summarize(result)
            all_passed &= passed
            print(f"{'PASS' if passed else 'FAIL'} {name}: {tests} tests, {failures} failures")
            for failure in re.findall(r"^INSTRUMENTATION_STATUS: stack=(.*)$", result, re.MULTILINE):
                print("  " + failure[:300])
    finally:
        if not args.keep_test_apk:
            # The test APK carries an exported fake recognizer; never leave it in system choosers.
            adb("uninstall", PACKAGE + ".test", check=False)

    listing = shell("ls", REMOTE, check=False).split()
    for file in listing:
        # A pull occasionally fails on some phones; retry, and report a receipt that never arrives.
        for _ in range(3):
            adb("pull", f"{REMOTE}/{file}", output / file, check=False)
            if (output / file).is_file():
                break
            time.sleep(1)
        else:
            print(f"  {file}: could not be pulled")
            continue
        if file.endswith(".json"):
            receipt = json.loads((output / file).read_text(encoding="utf-8"))
            values = " ".join(f"{key}={value}" for key, value in receipt.items())
            print(f"  {file[:-5]}: {values}")
    if "reading-language.json" in listing and (output / "reading-language.json").is_file():
        engine_events(shell, json.loads((output / "reading-language.json").read_text(encoding="utf-8")))
    shots = sorted(file for file in listing if file.endswith(".png"))
    if shots:
        print(f"  screenshots: {', '.join(shots)} -> {output}")
    return 0 if all_passed else 1


if __name__ == "__main__":
    sys.exit(main())
