# P6-3b: fixes after the first voice hand test (2026-11-28)

The maintainer's hand test of the voice release candidate (2026-11-28 10:16 - 13:02, XQ-DQ72, debug build vc 385)
found five problems, F1 - F5. This records how each was traced and verified (roadmap 10.5 P6-3b, decisions D222 - D229,
pending items Q94 - Q96, decided 2026-11-29; D230 for Q95). Device: XQ-AT72 (QV710AF65F, Android 12 / API 31), Gemma 4 E2B IT downloaded on the device,
3-Macaw Speech 1.6.1, AutoJs6 6.8.1. XQ-DQ72 (Gemma 4 E4B) was offline; the checks that need it are listed at the end.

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

## Still open (XQ-DQ72)

- A2 (b): whether `LOW_MEMORY` (`BINDER_DIED`) of `:provider` with E4B is gone after D227; compare oom adj, process
  state, meminfo and the exit reasons. If it is still the device's memory limit: keep the error code, explain the lack
  of memory, add a README FAQ entry in ten languages.
- A2 (c): the README example five times each with E2B and E4B from a played recording
  (`device_script_voice_example.py --model E2B --model E4B --runs 5 --play <wav> --expected <text> --memory`).
