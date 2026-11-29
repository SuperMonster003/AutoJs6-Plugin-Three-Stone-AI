# P6-3b: fixes after the first voice hand test (2026-11-28)

The maintainer's hand test of the voice release candidate (2026-11-28 10:16 - 13:02, XQ-DQ72, debug build vc 385)
found five problems, F1 - F5. This records how each was traced and verified (roadmap 10.5 P6-3b, decisions D222 - D229,
pending items Q94 - Q96, decided 2026-11-29; D230 for Q95). Device: XQ-AT72 (QV710AF65F, Android 12 / API 31), Gemma 4 E2B IT downloaded on the device,
3-Macaw Speech 1.6.1, AutoJs6 6.8.1. XQ-DQ72 (Gemma 4 E4B) was offline on 11-28; its checks are at the end (2026-11-29).

## A1: "Resource cache already has an active lease" with a local model (F2)

Cause (read in the code, reproduced in JVM tests): the process keeps one on-device engine and lends it to one session
at a time. When a turn has to rebuild its session (hard watermark, recall change, another conversation), the replaced
session closes on the cancel thread while the new one asks for the engine at once on the backend thread, before the old
lease is returned. A local target with "maximum output tokens" left unlimited (the default) rebuilds every turn (Q95),
so a voice conversation met this race almost every round.

Fixes: D222 (the cache waits for the lease, at most 60 s, then `LOCAL_BUSY` with a readable message), D223 (a local
summary only after the next turn would rebuild anyway and after 30 s of idle chat; it closes the idle chat session
first and yields to a new turn), D228 (the summary schema no longer uses `uniqueItems`, which LiteRT-LM's LLGuidance
rejects with `Unimplemented keys: ["uniqueItems"]`), D229 (a summary is kept when only some of its memory items break
the rules; the rules themselves stay).

| Check | Result |
|---|---|
| `LocalEngineHandoffTest` F2 and D223 cases on an export of HEAD `4824468` (before the fix) | fail: `IllegalStateException: Resource cache already has an active lease`, "the summary got the engine once the idle chat session returned it" |
| Same tests after the fix | pass (3 / 3 with the D227 case) |
| `SpeechConversationRealDeviceTest#localTargetRoundsAcrossASummary` (default settings, fake recognizer, muted reading) | 6 rounds, 6 complete replies, 4 session rebuilds, 1 summary completed after round 3 (2 attempts, 199 s, 1 memory item set aside), 0 failed |

The device case took five runs to get there; the earlier runs are the evidence for D228 and D229:

| Run | Settings | Result |
|---|---|---|
| 1 | budget 800, output 64 | no summary started within 30 rounds |
| 2 | budget 1500, output 64 | 30 rounds complete, no summary started (recall rebuilds kept the context near 500 tokens) |
| 3 | defaults | summary started after round 3, both attempts failed: `Failed to create LLGuidance constraint: Unimplemented keys: ["uniqueItems"]` |
| 4 | defaults, D228 | both attempts generated (about 90 s each), both rejected: "Only a user message may confirm working memory" |
| 5 | defaults, D228, D229 | PASS |

## A2 (b): two copies of the model, one per process (F3)

Measured on XQ-AT72 with E2B before D227: after one local chat turn and then the README voice example run in AutoJs6,
the main process (adj 700, process state 15) and `:provider` (adj 100) each had a PSS of about 1.55 GB. The chat
keeps its idle session (and the engine) while the conversation stays open; a script's engine stays cached for five
minutes. D227: before loading, a process asks the app's other process with an ordered broadcast inside the package to
give back an engine it does not use (at most 4 s); the chat closes an idle local session and cancels a local summary,
a reply in progress keeps its engine.

`.python/device_engine_handover.py --serial QV710AF65F` (drives `SpeechConversationRealDeviceTest#localEngineGivenBackToAScript`
and `device_script_voice_example.py --question ... --no-speak --memory`; no sound, no recording):

| Step | Main PSS | `:provider` PSS | Handover |
|---|---|---|---|
| After a local voice round | 2074 MB | not running | - |
| After the script answered | 240 MB | 1976 MB | main answered `free` in 128 ms |
| After a second voice round | 2096 MB | 166 MB | `:provider` answered `free` in 148 ms (1810 MB freed) |

Both voice replies were complete; the script's answer was correct.

## A3: dark or light jump of the starting window (F5)

D224 hands the resolved night mode to `UiModeManager.setApplicationNightMode` on API 31+; D226 stores the last accepted
AutoJs6 appearance so a cold start's first frame uses it (language, night mode and theme color).

| Check | Result |
|---|---|
| `ApplicationNightModeDeviceTest` with the system dark | 5 / 5 (one case runs only for the splash script) |
| `ApplicationNightModeDeviceTest` with the system light | 5 / 5, including "dark recorded, then follow the system: the screen is light" |
| `HostSnapshotCopyDeviceTest` | 1 / 1 |
| `device_splash_night_mode.py --instrumentation`, system dark + app light, 2 cold starts | 92 / 88 frames, 0 inverted |
| Same, system light + app dark, 2 cold starts | 63 / 62 frames, 0 inverted |

The running process's application configuration keeps the system's night mode after `setApplicationNightMode` until
the next process start (XQ-AT72), so the tests check the recorded value and what a newly opened screen is drawn with,
and the recording checks the starting window. Recipe for the other plugins:
`.claude/boards/notes/3-stone/splash-night-mode-recipe.md` (workspace notes, not in this repository).

## A4 and A5

- "Preparing the microphone" before the session is ready (D225): `SpeechLiveDictationDeviceTest` 7 / 7,
  `SpeechLiveConversationDeviceTest` 13 / 13 (including `theExitButtonEndsARoundThatIsStillPreparing` with a delayed
  fake ready), `MacawSpeechDeviceTest#theFirstRoundAfterAColdStartPreparesUntilTheSessionIsReady` on the real
  3-Macaw Speech after a cold start: PREPARING then LISTENING after 1930 ms.
- Busy microphone in every round (F1): `SpeechLiveConversationDeviceTest#aMicrophoneBusyEveryRoundUsesTheSheetEveryRound`
  (4 sheets, 3 sentences sent). Hand test item 9 keeps its expectation (Q89).

## Q95 / D230: the local context budget when "maximum output tokens" is unlimited (2026-11-29)

Cause: LiteRT-LM's window is 4096 tokens shared by input and output. With "maximum output tokens" unlimited (the
default), `ContextBudgetCalculator` reserved the default 4096 tokens for the answer, minus the 8% safety margin left
nothing, and the effective input was clamped to 1 token. Every chat round therefore rebuilt the session with only the
last two rounds, a summary was due after every pause (D223), and a script's persistent `ai.session` on a local model
without `maxTokens` failed on its first turn. D230 (Q95 = B, maintainer 2026-11-29 17:47): unlimited output on a target
with a known window reserves a quarter of it (1024 tokens on the local window, at most the old 4096 default); the
effective input is 2744 tokens (soft 1783, hard 2195, absolute 2469, compaction target 1234). A configured maximum is
used as it is, so 4096 gives the old budget: the device comparison uses that in one build for "before".

| Check | Result |
|---|---|
| `ContextBudgetTest` (+3: the quarter reserve, configured values unchanged, large windows and target caps) and `PersistentSessionContextTest#aLocalTargetWithoutAnOutputLimitContinuesItsSession` | pass; `:app:testDebugUnitTest` 823 / 0 |
| `.python/device_script_session_memory.py` (the plugin_instruction `ai.session` example, local E2B, XQ-AT72): build of `5bc7a63` (before D230), no `maxTokens` | 2 / 2 failed on the first turn (`PROVIDER_FAILED` from AutoJs6) |
| Same with this build and `maxTokens` 4096 | 2 / 2 failed on the first turn (the old budget) |
| Same with this build, no `maxTokens` | 3 / 3 named the code in the second turn; first turn 1.0 - 1.9 s, second about 1.0 s |

Device comparison: `SpeechConversationRealDeviceTest#localTargetRemembersAFactAcrossRounds`
(`device_speech_check.py --only conversation-local-memory`, with `--maximum-output-tokens 4096` for "before"; fake
recognizer, silent reading, no sound). Six rounds: a fact in round 1, asked in rounds 3 and 6, an idle pause of 40 s
after rounds 3 and 6 (a due local summary starts after 30 s). First sound is the time from the recognized question to
the first sentence read; the PSS is the chat (main) process after rounds 3 and 6 and the peak; `:provider` was not
running in either case.

| | XQ-AT72 + E2B, before | XQ-AT72 + E2B, after | XQ-DQ72 + E4B, before | XQ-DQ72 + E4B, after |
|---|---|---|---|---|
| Effective input tokens | 1 | 2744 | 1 | 2744 |
| Session rebuilds in 6 rounds | 4 | 0 | 4 | 0 |
| Summaries (time) | 2 (180 s, 258 s) | 0 | 2 (14 s, 25 s) | 0 |
| Fact named in round 3 / round 6 | yes / no | yes / yes | yes / no | yes / yes |
| First sound, rounds 1 - 6 (ms) | 2618, 1329, 1340, 4010, 1823, 3402 | 2649, 1326, 1343, 2806, 1238, 1325 | 3812, 3669, 3543, 7648, 4917, 6084 | 6360, 2219, 2327, 3478, 2024, 2084 |
| Main PSS after round 3 / 6, peak (MB) | 2111 / 2351, 3254 | 2113 / 2137, 2136 | 4475 / 4504, 5442 | 4335 / 4300, 4593 |

All 24 rounds got a complete reply. Before D230 the round after each summary was slower (it rebuilds the session that
the summary had closed to take the engine, D223) and the peak PSS was 0.9 - 1.1 GB higher; after
D230 the rounds stay on one session and the memory stays flat, so E4B is not closer to `LOW_MEMORY`. The first round of
the E4B "after" run includes building the XNNPack weight cache after the install (the "before" run came second). In
the "before" runs the fact had left the last two rounds by round 6 and the summaries kept no memory item for it
(XQ-AT72 log of the first run: `workingMemoryItems=0 memoryItemsSetAside=3`), so round 6 could not name it. The first E4B run (18:06) sent 10 rounds instead of 6: the test package's
process was ended between two recognizer requests (E4B holds about 4.3 GB) and the fake recognizer kept its script
position in memory; it is kept in preferences now and the receipt checks that the questions went out once, in order.

## A2 (b) and (c) on XQ-DQ72 (2026-11-29)

Device: XQ-DQ72 (QV770340J7, Android 13 / API 33, 12 GB), this build (vc 388) installed over vc 385 with its data
(the maintainer agreed), Gemma 4 E4B IT on the device, Gemma 4 E2B IT downloaded for (c), 3-Macaw Speech debug build
vc 200 (card C), AutoJs6 6.8.1. PSS and MemAvailable are sampled about every 2 s, so the peaks are lower bounds.

(b) `.python/device_engine_handover.py --serial QV770340J7 --model E4B` three times (a local voice round, then the
README example in AutoJs6 with a fixed question and no sound, then another voice round), and the example alone three
times (`device_script_voice_example.py --model E4B --runs 3 --question ... --no-speak --memory`):

| Run | The chat gives its engine back | Main PSS | `:provider` peak PSS | Lowest MemAvailable | Script |
|---|---|---|---|---|---|
| After a voice round, 1 | `free` in 561 ms | 4306 -> 637 MB | 3472 MB | 3066 MB | `BINDER_DIED` |
| After a voice round, 2 | `free` in 653 ms | 4360 -> 641 MB | 1798 MB | 3721 MB | `BINDER_DIED` |
| After a voice round, 3 | `free` in 295 ms | 4380 -> 651 MB | 2168 MB | 3750 MB | answered in 3712 ms |
| Example alone, 3 runs | nothing held | not loaded | 1925 - 2320 MB | 4400 - 4779 MB | 3 / 3, answered in 2.9 - 3.9 s |

Both failures are `:provider` exits with reason 3 (`LOW_MEMORY`) at importance 100: it was a visible process answering
AutoJs6 while it loaded the model, swap was nearly full, and lmkd ended the input method and other visible apps in the
same seconds. D227 did its part (the chat's copy was gone in under 0.7 s), and the hand test of 11-28 before D227 had
recorded the same `LOW_MEMORY` at importance 100, so what is left is this device's limit for loading the 4.4 GB model
while other apps are visible, not two copies of it. As the card asks: `BINDER_DIED` stays (AutoJs6 writes its text),
and the README voice FAQ has an eighth entry in ten languages (the lack of memory; E4B about 4.4 GB, E2B about 2 GB;
close some apps and try again, or use a smaller model). Generating script answers in the process that already holds
the engine is pending item Q97 (A, the FAQ, taken ahead).

(c) `.python/device_script_voice_example.py --serial QV770340J7 --model E4B|E2B --runs 5 --play q-zh-padded.wav
--expected 三加五等于几 --memory`: the README example listens, asks the local model and speaks the answer, while the
script itself plays a recording of "三加五等于几?" (a Windows text-to-speech voice, 16 kHz, 0.5 s of silence before and
1 s after) through the phone's speaker as soon as the session is ready. Media volume 21 / 30 (70 %) during the runs,
restored to 9 / 30; the maintainer confirmed the room was quiet (19:10).

| | E4B | E2B |
|---|---|---|
| Runs answered | 4 / 5 | 5 / 5 |
| Heard | "3加5等于几。" every time (CER 0.333, only the digits differ) | "3加5等于几。" in runs 1 - 4; run 5 also took in about 5 s of unrelated speech after the question (31 characters, CER 3.5) |
| Answer | "3加5等于 **8**。" (correct) | "3加5等于 **8**。" in runs 1 - 4; run 5 answered both parts (439 characters) |
| Ready -> heard | 3.7 - 4.2 s | 3.7 - 3.9 s (run 5: 9.1 s) |
| Asked -> answered | 4.1 - 4.8 s | 1.2 - 2.3 s (run 5: 14.0 s) |
| Answered -> spoken | 2.8 - 4.3 s | 2.7 - 4.0 s (run 5: 97.5 s) |
| `:provider` peak PSS, lowest MemAvailable | 4347 MB, 3207 MB | 2155 MB, 3654 MB |
| Failures | run 1 `BINDER_DIED`: `:provider` `LOW_MEMORY` at importance 100 while loading (2252 MB); the chat held no engine (main 112 MB) | none, and no `:provider` exit |

In E2B run 5 the session went on listening after the recording ended because more speech followed (a session ends only after a pause); the recording, silence included, is under 4 s long, so this was most likely someone talking near the phone, not the plugin. A cached `:provider` (importance 400) was also ended for memory after an E4B run, with no effect on
the results. Observation, not changed: the answer's Markdown (`**8**`; the long E2B answer also had headings and a LaTeX
formula) goes to `speech.speak` as it is; the example does not strip it.
