#!/usr/bin/env python3
"""Run the plugin_instruction ai.session example in AutoJs6 with a local model (roadmap P6-3b, Q95 / D230).

The script is the "persistent session" example of plugin_instruction (remember a code, then ask for it) with the
device's own LiteRT model as the exact target and its console.log replaced by a result file: whether each turn
answered, whether the second answer named the code, the error code and message, and the times. Before D230 a local
target without a maximum output left one input token (the 4096-token window minus the 4096-token default reserve), so
the first turn already failed as an exhausted context; --max-tokens 4096 gives that budget again.

It runs through AutoJs6's RunIntentActivity with AutoJs6 brought to the front first, --runs times for each --model (a
substring of the local target's model or id; E2B and E4B name the two recommended Gemma 4 models by their digest).
Nothing taps the screen, nothing is spoken or recorded. The answers stay in the local result file
build/verification/script-session/<serial>/<label>.json, never in logcat.
"""

import argparse
import json
from pathlib import Path
import shlex
import subprocess
import sys
import time

ROOT = Path(__file__).resolve().parents[1]
HOST = "org.autojs.autojs6"
RUN_INTENT = f"{HOST}/org.autojs.autojs.external.open.RunIntentActivity"
REMOTE = "/sdcard/Download/3-stone-script-session"
ALIASES = {
    "E2B": "ab7838cdfc8f77e5",
    "E4B": "f335f2bfd1b758dc",
}
CODE = "Orion"

SCRIPT = r"""
const OUT = @@OUT@@;
const MODEL = @@MODEL@@;
const MAX_TOKENS = @@MAX_TOKENS@@;
const result = { startedAt: Date.now() };
const keep = setInterval(() => {}, 1000);
let finished = false;

function finish(extra) {
    if (finished) return;
    finished = true;
    Object.assign(result, extra || {}, { endedAt: Date.now() });
    files.write(OUT, JSON.stringify(result));
    clearInterval(keep);
}

function failure(error) {
    return { code: error && error.code ? String(error.code) : 'SCRIPT', message: String(error && error.message || error) };
}

ai.catalog().then((catalog) => {
    const wanted = MODEL.toLowerCase();
    const target = catalog.targets.find((item) => item.available && item.locality === 'local' &&
        (String(item.model) + ' ' + String(item.id)).toLowerCase().indexOf(wanted) >= 0);
    if (!target) return finish({ error: { code: 'NO_TARGET', message: 'no available local target matches ' + MODEL } });
    result.target = String(target.model);
    const options = { system: 'Keep every answer short.', target: target.id };
    if (MAX_TOKENS) options.maxTokens = MAX_TOKENS;
    return ai.session(options).then((session) => {
        result.firstAskedAt = Date.now();
        return session.ask('Remember this code: Orion.')
            .then((first) => {
                result.firstAnsweredAt = Date.now();
                result.firstAnswer = String(first);
                return session.ask('What code should you remember?');
            })
            .then((second) => {
                result.secondAnsweredAt = Date.now();
                result.secondAnswer = String(second);
                session.close();
                finish({});
            }, (error) => {
                session.close();
                finish({ error: failure(error) });
            });
    });
}).catch((error) => finish({ error: failure(error) }));
"""


def main():
    parser = argparse.ArgumentParser(description=__doc__.splitlines()[0])
    parser.add_argument("--serial", required=True)
    parser.add_argument("--adb", default="adb")
    parser.add_argument("--model", action="append", required=True, help="substring of the local target (repeatable)")
    parser.add_argument("--runs", type=int, default=3)
    parser.add_argument("--max-tokens", type=int, help="the session's maxTokens (default: none)")
    parser.add_argument("--timeout", type=int, default=300, help="seconds to wait for one run")
    parser.add_argument("--label", default="runs")
    parser.add_argument("--output", type=Path, default=ROOT / "build/verification/script-session")
    args = parser.parse_args()
    output = args.output / args.serial
    output.mkdir(parents=True, exist_ok=True)

    def adb(*command, check=True, timeout=120):
        result = subprocess.run([args.adb, "-s", args.serial, *map(str, command)],
                                stdout=subprocess.PIPE, stderr=subprocess.PIPE, timeout=timeout)
        if check and result.returncode != 0:
            detail = (result.stderr or result.stdout).decode("utf-8", errors="replace").strip()
            raise RuntimeError(f"adb {command[0]} failed: {detail[-400:]}")
        return result.stdout.decode("utf-8", errors="replace")

    def shell(*command, **kwargs):
        return adb("shell", shlex.join(map(str, command)), **kwargs)

    def launcher():
        listed = shell("cmd", "package", "query-activities", "--brief", "-a", "android.intent.action.MAIN",
                       "-c", "android.intent.category.LAUNCHER", HOST, check=False)
        own = [line.strip() for line in listed.splitlines() if line.strip().startswith(HOST + "/") and "leakcanary" not in line]
        return own[0] if own else f"{HOST}/org.autojs.autojs.ui.splash.SplashActivity"

    shell("mkdir", "-p", REMOTE, check=False)
    entries = []
    all_passed = True
    try:
        for model in args.model:
            needle = ALIASES.get(model, model)
            for run in range(1, args.runs + 1):
                out = f"{REMOTE}/result-{run}.json"
                shell("rm", "-f", out, check=False)
                body = (SCRIPT.replace("@@OUT@@", json.dumps(out)).replace("@@MODEL@@", json.dumps(needle))
                        .replace("@@MAX_TOKENS@@", json.dumps(args.max_tokens)))
                local = output / "session-example.js"
                local.write_text(body, encoding="utf-8")
                adb("push", local, f"{REMOTE}/session-example.js")
                # A script started by RunIntentActivity while AutoJs6 is in the background may be frozen (API 35).
                shell("am", "start", "-n", launcher(), check=False)
                time.sleep(3)
                shell("am", "start", "-n", RUN_INTENT, "-e", "path", f"{REMOTE}/session-example.js", check=False)
                deadline = time.time() + args.timeout
                raw = ""
                while time.time() < deadline:
                    raw = shell("cat", out, check=False)
                    if raw.lstrip().startswith("{"):
                        break
                    time.sleep(2)
                value = json.loads(raw) if raw.lstrip().startswith("{") else {"error": {"code": "TIMEOUT", "message": "no result file"}}
                error = value.get("error")
                recalled = CODE.lower() in str(value.get("secondAnswer", "")).lower()
                passed = not error and recalled
                all_passed &= passed
                timing = {
                    "firstMillis": value["firstAnsweredAt"] - value["firstAskedAt"] if "firstAnsweredAt" in value else None,
                    "secondMillis": value["secondAnsweredAt"] - value["firstAnsweredAt"] if "secondAnsweredAt" in value else None,
                }
                entry = {"model": model, "run": run, "maxTokens": args.max_tokens, "target": value.get("target"),
                         "recalled": recalled, "error": error, **timing,
                         "firstAnswer": value.get("firstAnswer"), "secondAnswer": value.get("secondAnswer")}
                entries.append(entry)
                print(f"{'PASS' if passed else 'FAIL'} {model} run {run}: maxTokens={args.max_tokens} "
                      f"target={entry['target']} recalled={recalled} first={timing['firstMillis']} ms "
                      f"second={timing['secondMillis']} ms error={(error or {}).get('code')} "
                      f"{((error or {}).get('message') or '')[:160]}", flush=True)
    finally:
        shell("rm", "-rf", REMOTE, check=False)
        (output / f"{args.label}.json").write_text(json.dumps(entries, ensure_ascii=False, indent=2), encoding="utf-8")
        (output / "session-example.js").unlink(missing_ok=True)
    print(f"  results -> {output / (args.label + '.json')}")
    return 0 if all_passed else 1


if __name__ == "__main__":
    sys.exit(main())
