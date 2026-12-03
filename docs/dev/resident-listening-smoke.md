# Resident listening smoke test (P6-4, 2026-11-30; P6-5, 2026-12-01; P6-6, 2026-12-03)

Roadmap section 10, P6-4 (D15, D27, D28, D30 - D32, D39, D202, D203, D207, D210, D214, D234 - D237): the
switch on the voice settings page, the resident service with a background wake session of 3-Macaw Speech
(speech contract v3), the settings (wake words, sensitivity, listening time, only while charging), the
exclusion with other resident listeners, the settings alias and the resume reminder. The conversation after a hit
(P6-5) has a section of its own at the end.

## Commands

```powershell
py .python/device_resident_check.py --serial <serial> --only listener
py .python/device_resident_check.py --serial <serial> --only pause kill
py .python/device_resident_check.py --serial <serial> --only hits --level high medium low
py .python/device_resident_check.py --serial <serial> --only recorder
py .python/device_resident_check.py --serial <serial> --only idle --minutes 30
py .python/device_resident_check.py --serial <serial> --only idle --minutes 30 --baseline
```

`listener` (`ResidentListenerDeviceTest`) uses a scripted 3-Macaw Speech: no microphone, no sound. It simulates
the power with `dumpsys battery` and always resets it, and restores the settings file and the switch. It is
skipped on a phone where another app's resident listener is on. The other cases need the real 3-Macaw Speech
1.6.0 or later with a wake word and a recognition model; `hits` and `recorder` play sound, `idle` keeps the
screen off for `--minutes`, so the maintainer is asked first. Recognized text is neither stored nor logged.

## Scripted listener (`ResidentListenerDeviceTest`, 16 tests)

Checked: the switch is the component state (the service runs, the session asks for contract v3,
`background: true`, the keywords with no threshold at "medium", and a round of 1.2 s / 30 s / 8 s); every
unavailable reason disables the switch and is shown, with "Open 3-Macaw Speech" where it helps; the conflict
dialog names the other app and opens its settings screen; an enabled listener of another app keeps ours from
starting on a visible screen; a hit is reported, its round ends and the session waits again; the notification
and the row follow paused / blocked / yielded; new wake words and another sensitivity reopen the session; a
word that cannot be spelled stops the listener and is named in the note and in the "Wake words" row; an ended
or outdated session stops it with a note; a start that arrives while the service stops begins again instead of
crashing the process; the listening time turns the switch off; "only while charging"
pauses when unplugged and continues when plugged; the resume receiver reminds when on, stays silent when off
and turns an expired listener off; opening the app resumes an enabled listener; "Turn off" in the notification
turns the switch off; the settings alias opens the page at the listener.

| Device | API | Result |
|---|---|---|
| AVD_API_24 (x86, worker) | 24 | 15/15 (before the stop/start case was added) |
| AVD_API_27 (x86, worker) | 27 | 16/16 |
| AVD_API_33 (x86_64, worker) | 33 | 15/15 (before the stop/start case was added) |

## Real 3-Macaw Speech

Devices: XQ-AT72 (API 31, 3-Macaw Speech 1.6.1), XQ-DQ72 (API 33, 1.6.3), OnePlus OPD2413 (API 35, ColorOS,
1.6.3), Xiaomi Pad 23046RP50C (API 35, HyperOS, 1.6.3 build 200). Debug APK 396. The notification permission and the overlay
permission were answered by the maintainer on OnePlus and on the Xiaomi Pad.

### Scripted listener on the phones

| Device | Result |
|---|---|
| XQ-AT72 | 16/16 |
| XQ-DQ72, OnePlus, Xiaomi Pad | 15/16, 1 skipped (the notification permission was not granted yet) |

On OnePlus and the Xiaomi Pad the maintainer then turned the switch on by hand: the service is in the foreground
(`foregroundId=641`, type `specialUse`) and the notification 641 is posted. `RUN_ANY_IN_BACKGROUND` of the Xiaomi
Pad read `ignore` in the afternoon and `allow` in the evening (not changed by this check); the service was in the
foreground both times.

### Wake words through the speaker

20 plays of each word per sensitivity at 70 % media volume, from the phone's own speaker into its own microphone.
The cases report counts and assert none of them: a PASS of `hits` or `recorder` only says that the case ran.

The sound source was changed after the first results were seen. Four were tried:

| Source of the words | Device | "小石小石" | "Hey Stone" |
|---|---|---|---|
| 3-Macaw Speech's default Chinese voice (the source planned) | XQ-DQ72, high | 8/20, repeated 15/20 | 20/20, 20/20 |
| | XQ-DQ72, medium | 13/20 | 20/20 |
| | XQ-DQ72, low | 15/20 | 16/20 |
| | OnePlus, medium | 0/10 | 10/10 |
| `com.google.android.tts` | XQ-DQ72, high | no sound file, case failed | |
| `com.yuemeng.speechsuite` | OnePlus, medium | no sound file, case failed | |
| Three Chinese and three English Windows voices in turn | all three | below | below |

How long the case waits for a hit was changed between the two runs at "high", so their difference is not only the
spread of the measurement. With the Windows voices on the same phones, app and settings, one run each:

| Device | High (0.15) | Medium (0.25) | Low (0.35) |
|---|---|---|---|
| XQ-AT72, API 31 | 20/20 + 20/20 | 20/20 + 19/20 | 20/20 + 14/20 |
| XQ-DQ72, API 33 | 20/20 + 20/20 | 20/20 + 19/20 | 20/20 + 19/20 |
| OnePlus, API 35 | 20/20 + 20/20 | 20/20 + 18/20 | 20/20 + 15/20 |

First number: "小石小石", second: "Hey Stone". A hit comes 1.4 - 2.0 s (median) after the play starts, the
files are 1.4 - 1.9 s long. Most misses at "low" are of one voice: Mark was heard 1 of 6 times on OnePlus and 2 of 6
on XQ-AT72 (there Zira 5 of 7).

What this says and does not say:

- On XQ-DQ72 and OnePlus only the sound differs between the sources, so the low counts of the first one go with the
  sound. Which property of it (level, sample rate, articulation) was not separated. No person spoke the words: the
  hit rate for a human voice across a room is not known.
- "小石小石" is at the ceiling at every sensitivity, so these counts do not choose the three thresholds; they
  only show "Hey Stone" falling with a higher one. The initial values of D210 stay because nothing speaks against
  them. `wakeWordTuning` on XQ-DQ72 (15 + 15 plays per setting): default 15 + 14, 0.15: 15 + 15, 0.35: 15 + 13,
  boost 2.5: 15 + 15, boost 2.5 with 0.15: 15 + 15. One play of 30 is no reason to set a boost.
- False wakes: 0 of 30 on each phone, but the ten other sentences were read by 3-Macaw Speech's default voice in
  every run, the one in which even the wake word is often missed. This is weak evidence; a run with the Windows
  voices or recorded speech is still to be done.

### Another app records

A recorder (an activity of the test APK in front, real `AudioRecord`) runs during the second of three times five
plays of the first Windows voice. A call was not tried.

| Device | Before | While recording | After |
|---|---|---|---|
| XQ-AT72 | 5/5 | 0/5 (recorder peak 28559) | 5/5 |
| XQ-DQ72 | 5/5 | 0/5 (recorder peak 5640) | 5/5 |
| OnePlus | 5/5 | 0/5 (recorder peak 2144) | 5/5 |

The wake session does not fail: the state stays WAITING while nothing is heard. With 3-Macaw Speech's default
voice XQ-DQ72 had 4/5, 0/5, 4/5.

### Dictation pauses the listener

Three dictations with a session of 3-Macaw Speech's own (no sound), pause and resume in milliseconds:

| Device | Pause | Resume |
|---|---|---|
| XQ-AT72 | 209, 203, 183 | 83, 103, 124 |
| XQ-DQ72 | 228, 184, 184 | 84, 110, 103 |
| OnePlus | 204, 185, 182 | 62, 82, 63 |
| Xiaomi Pad | 228, 224, 242 | 146, 125, 167 |

No `SESSION_BUSY` in any of them.

### The process ends, the phone restarts

`am kill` spares the process (a foreground service). When the process is ended (kill -9, or `am crash` on XQ-AT72
and XQ-DQ72, which refuse `run-as` the signal): the service and its notification are gone, the switch stays on, opening
the chat resumes the listener (recording again): XQ-AT72, XQ-DQ72, OnePlus and Xiaomi Pad.

Restart of XQ-AT72, two runs. The first failed: the phone was locked, so the listener had not run, and `adb reboot`
came about a second after the switch was turned on. After the unlock the switch was off and there was no reminder.
The second (unlocked, the listener running, 15 s of waiting, `svc power reboot`) passed: the reminder 643 is posted,
the listener does not run, the switch stays on, opening the chat resumes it and withdraws the reminder. Three things
differ between the runs. The likely reason is that the package manager stores a component state about ten seconds
late and `adb reboot` skips the orderly shutdown, but that was not checked on its own; if so, a phone that loses
power within those seconds loses the switch too.

### Screen off for 30 minutes

`dumpsys batterystats --charged` after a reset, power simulated as unplugged (USB stayed connected), the listener on
at "medium", then the same without it (baseline). One run each. How much was spoken in the room is not known.

| Device | Alive | Wakes logged | 3-Macaw Speech | 3-Stone AI | Baseline of 3-Macaw Speech |
|---|---|---|---|---|---|
| XQ-AT72 | 30/30 | 0 | 17.1 mAh (cpu 2.41, audio 11.7, wake lock 2.97), CPU 722 s | 0.0002 mAh, CPU 24 ms | 0.0024 mAh, CPU 0.5 s |
| XQ-DQ72 | 30/30 | 0 | 18.1 mAh (cpu 4.83, audio 10.9, wake lock 2.43), CPU 542 s | 0.003 mAh, CPU 103 ms | 0.0055 mAh, CPU 0.4 s |
| OnePlus | 30/30 | 0 | 32.5 mAh (cpu 2.22, audio 27.1, wake lock 3.21), CPU 422 s | 0.004 mAh, CPU 85 ms | 0.0013 mAh, CPU 0.04 s |
| Xiaomi Pad | 30/30 | 0 | 2.82 mAh (all wake lock; cpu and audio count as 0), CPU 1094 s | n/a, CPU 0.16 s | n/a, CPU 0.2 s |

- These are the estimates of each phone's own power model, not measured energy, and cannot be compared between
  phones: the Xiaomi Pad charges neither the CPU time nor the audio. The battery level says nothing, the phones were
  charging.
- "Alive" is one check of the service per minute. 3-Macaw Speech recorded for the whole half hour on all four
  (batterystats `Audio` 30 min, `AudioIn` actual 1800 s) and still did at the end, but no word was played afterwards:
  that it would still have heard one is not shown.
- Wakes are counted from the app's log. On the Xiaomi Pad that log is known to work (it showed the hits while another
  phone played the words). On OnePlus, which drops log lines, it showed nothing in that situation: its 0 is not a
  reliable count. For the two Sony phones the log was not checked against a known hit.
- Repeated for P6-5 with a word at the end and a count from the listener itself: see "Screen off, then a word" below.

### Runs that do not count

- XQ-AT72, the first acoustic round: behind a lock screen with a password, all counts 0 (recorder peak 0), then the
  process ended. The cases reported PASS. The script now refuses a locked phone.
- OnePlus, the first final round: the test APK waited for an installation prompt and timed out.
- XQ-AT72, the first `kill` round: `run-as` was not allowed to signal the process, so nothing had been ended.
- XQ-AT72, the first restart (above).

## Known limits

- The listener hears nothing while another app records; it waits and hears again afterwards. A call is expected to
  do the same and was not tried.
- A dead 3-Macaw Speech process ends the session and stops the listener with a note; the switch stays on.
- XQ-DQ72 has no notification permission for 3-Stone AI: the listener ran there without a visible notification.
- When AutoJs6's own process dies while 3-Stone AI holds a stable reference to its provider, Android ends 3-Stone AI too
  ("depends on provider ... in dying proc"), and the listener with it (existing behavior, 1.9.0 as well).

# The conversation after a wake word (P6-5, 2026-12-01)

D33, D206, D211 - D213, D238 - D243, Q101: a hit opens the chat or is answered by the service without a screen, the
next one within five minutes continues the conversation, a wake word during the answer interrupts it, and a local
engine that nobody uses is given back while the listener runs.

## Commands

```powershell
py .python/device_resident_check.py --serial <serial> --only conversation
py .python/device_resident_check.py --serial <serial> --only background --screen off --words <directory>
py .python/device_resident_check.py --serial <serial> --only background --screen on --words <directory>
py .python/device_resident_check.py --serial <serial> --only chat interrupt echo ignored --words <directory>
py .python/device_resident_check.py --serial <serial> --only open --count 5 --words <directory>
py .python/device_resident_check.py --serial <serial> --only rest --minutes 30 --words <directory>
py .python/device_resident_check.py --serial <serial> --only engine
```

`conversation` (`ResidentConversationDeviceTest`) and `engine` make no sound; the others play through the speaker, so
the maintainer is asked first. `--words` is a directory of recorded wake words (`word0-*.wav`, `word1-*.wav`) and,
for `hits`, of sentences that must not wake it (`other*-*.wav`). Except in `engine` the target is a scripted one: no
request leaves the phone and no model is needed. Hits are counted in the process (the case) or read from
`dumpsys activity service` of the listener (`open`, `idle`), not from the log. `rest` is `idle` in the instrumented app:
on a phone with an online service `idle` and `open` would send what is said in the room after a hit.

## Scripted conversation (`ResidentConversationDeviceTest`, 17 tests)

A scripted 3-Macaw Speech, a scripted target and a silent reading engine. Without a screen: the sentence is sent and
read, the next hit continues the same conversation; an unlocked phone without the overlay permission takes this
path too; a wake word interrupts the waiting and the reading, the stopped reply is kept as stopped; a sentence being
read that says the wake word does not interrupt itself; a chat that opens takes the answer over; nothing is sent
while another reply is generated or without a target, and the notification says why; "Stop" ends the turn only and
"Open" opens its conversation; neither the notification nor its public version holds the sentence or the answer; the
listening time ends after the conversation. In the chat: it opens, takes the sentence and goes on as a voice
conversation; a draft and another conversation that is shown are kept; a recreated activity keeps the round without
repeating text; a wake word interrupts the voice conversation it began; a conversation from the microphone button
and an answer that says the word ignore it; while another reply is generated the sentence stays in the input box;
leaving the round keeps its text and drops the rest. The idle engine is given back once and loaded again. A chat whose
query for the appearance of AutoJs6 does not return goes on after a second.

| Device | API | Result |
|---|---|---|
| AVD_API_24 (x86, worker) | 24 | 16/16 (399, before the frozen AutoJs6 case was added) |
| AVD_API_33 (x86_64, worker) | 33 | 16/16 (399) |
| AVD_API_35_16K (x86_64, 16 KB pages, worker) | 35 | 16/16 (399) |
| XQ-AT72 | 31 | 17/17 (400) |
| XQ-DQ72 | 33 | 16/17, 1 skipped (400; the notification permission is not granted) |
| OnePlus OPD2413 (ColorOS) | 35 | 16/17, 1 skipped (400; the same) |
| Xiaomi Pad 23046RP50C (HyperOS) | 35 | 16/17, 1 skipped (400; the same), four runs |

`ResidentListenerDeviceTest` passed 16/16 on the three emulators and on XQ-AT72, 15/16 with 1 skipped (the same reason)
on the other phones. The instrumentation gate on AVD_API_33 with 400, with the dictation, 3-Macaw Speech and appearance
classes added: 31 classes, 166 passed, 0 failed, 4 skipped. One early run of `ResidentListenerDeviceTest` on AVD_API_24
ended after 13 tests without a failure, a crash or a drop box entry; six more runs were complete, the cause is not
known. The script now counts such a run as failed.

Found on the Xiaomi Pad: with 399 two to four of the chat cases failed in each of four complete runs ("the chat listens",
"the chat thinks", nothing sent) and passed when run alone. HyperOS had frozen AutoJs6 in the background
(`cgroup.freeze` 1), so the query for its appearance (`ContentResolver.call`) did not return, and a chat shows and sends
a wake word's sentence only once the appearance is settled: a cold start may otherwise recreate it. Fixed in 7d6f2e1:
a resumed chat waits one second and goes on with the stored appearance. The new case blocks that query; it fails on 399
and passes on 400. With 400 and AutoJs6 frozen for the second half of the run the pad passed all of them.

## The local engine after five idle minutes (Q101)

Gemma 4 E2B, 48 output tokens, a scripted 3-Macaw Speech and a silent reading engine: milliseconds from the end of the
sentence to the first sentence read. The idle time is shortened to 4 s for the test, so the model file is still in the
page cache when it is loaded again; after real minutes it may not be, then "first" (a new process) is nearer.

| Device | First | Engine in memory | Released and loaded again | Median difference |
|---|---|---|---|---|
| XQ-DQ72 | 3151 | 1997, 1113, 1153 | 1743, 1739, 1820 | 590 |
| OnePlus | 2290 | 817, 776, 809 | 1387, 1376, 1164 | 567 |
| Xiaomi Pad | 4234 | 1253, 1256, 1294 | 2111, 2176, 2049 | 855 |

## Screen off, then a word

On simulated battery power, all three phones at the same time in one room, so each hears the words of the one that ends
before it: XQ-AT72 after 30 minutes (`idle`, the app without instrumentation, no model), XQ-DQ72 after 32 and OnePlus after
34 (`rest`). Windows voices at 70 %.

| Device | Hits while the screen was off | A word at the end | State at the end |
|---|---|---|---|
| XQ-AT72 | none in 1800 s | heard 2.2 s after the play (log), answered without a screen | dozing display |
| XQ-DQ72 | 1 at 1814 s: the word of XQ-AT72 | heard, play 1 | light doze IDLE, deep IDLE_PENDING |
| OnePlus | 1 at 1814 s and 1 at 1922 s: the words of the other two | heard, play 2 | deep doze IDLE |

No false wake in 30 minutes on any of the three, with nobody speaking to them; how much was spoken in the room is not
known. On XQ-AT72 the case itself reported an error: the player of the test APK had lost its completion callback, so
only the first word was played and the result was read from the log. The player was fixed afterwards.

## With sound (2026-12-02)

XQ-AT72 (API 31, 3-Macaw Speech 1.6.1 build 196), XQ-DQ72 (API 33, 1.6.3) and OnePlus (API 35, ColorOS, 1.6.3), debug APK
400, one phone at a time in a quiet room. The words are the Windows voices of the P6-4 table, played by the test APK at
70 % media volume; the sentence is the first one of `en.wav`. Answers are read by 3-Macaw Speech's engine on all three,
at 70 % where a case names a reading volume. The target is the scripted one except in `open`.

Rounds in a row (`background`, `chat`): every sentence was sent and read, all in one conversation.

| Device | Without a screen, screen on | Without a screen, locked | In the chat opened over the launcher |
|---|---|---|---|
| XQ-AT72 | 5/5 | 5/5 | 5/5 (opened 220 ms after the hit) |
| XQ-DQ72 | 5/5 | 5/5 | 5/5 (157 ms) |
| OnePlus | 5/5 | 5/5 | 5/5 (131 ms) |

From the end of the sentence the scripted answer was sent after 1.1 - 2.1 s (the end of the round: 3-Macaw Speech waits for
1.2 s of silence) and its first sentence sounded after 1.3 - 2.9 s; the first round of a run is the slowest. 26 of the 30
rounds without a screen needed one play of the wake word, the other four two or three (XQ-DQ72 and OnePlus).

Interruptions (`interrupt`): a wake word while the answer is waited for, and while it is read, until three of each
interrupted or four times as many plays.

| Device | While waiting | While reading |
|---|---|---|
| XQ-AT72 | 3 of 3 plays | 2 of 12 plays |
| XQ-DQ72 | 3 of 3 plays | 3 of 4 plays |
| OnePlus | 3 of 3 plays | 3 of 6 plays |

Every hit stopped the reading and the reply and listened at once; a reply stopped while waited for is kept as stopped.
While reading, the word comes from the same speaker as the answer, mixed with it: worse than a person across the room,
and still the only setup that can be repeated. XQ-AT72 has the older 3-Macaw Speech. Registered as Q102.

The answer must not interrupt itself (D212): twenty answers without a wake word read at 70 %, and ten that say one.

| Device | False interruptions | Answers with a wake word: heard / interrupted | Mean reading time |
|---|---|---|---|
| XQ-AT72 | 0/20 | 3/10 / 0/10 | 10.2 s |
| XQ-DQ72 | 0/20 | 7/10 / 0/10 | 4.6 s |
| OnePlus | 0/20 | 4/10 / 0/10 | 3.1 s |

None above 1 of 20, so no decision is due for D212. "Heard" means the listener reported the word of the answer; each such
hit was ignored and its round ended at once.

False wakes with the Windows voices (`hits`, "medium", 20 plays of each wake word and 20 other sentences, two voices each):

| Device | "小石小石" | "Hey Stone" | Other sentences |
|---|---|---|---|
| XQ-AT72 | 20/20 | 20/20 | 0/20 |
| XQ-DQ72 | 20/20 | 18/20 | 0/20 |
| OnePlus | 20/20 | 19/20 | 0/20 |

The chat opened over the launcher by the app itself (`open`, no instrumentation, the overlay permission granted by the
maintainer, the phone's own targets; nothing was said after the word, so nothing was sent): 5/5 on each phone, every hit
routed to the chat at the first play. The notification cases with the permission granted on XQ-DQ72 and OnePlus:
`theNotificationStopsTheTurnAndShowsNoText` and `theSwitchIsTheComponentState` passed.

Runs that do not count: on OnePlus the first `interrupt`, `echo` and `ignored` read at 33 of 160 instead of 70 %:
ColorOS 15 ignores `setStreamVolume` and `cmd media_session volume` of an app without a screen, only `cmd audio
set-volume` is applied. The test and the script now fall back to it, and the script sets the volume back when a case
leaves it changed. The first `chat` run on XQ-DQ72 failed because the case had not allowed the instrumented app to open a
screen from the background.

The official 1.9.0 package declares neither the notification nor the overlay permission: installing it over a debug build
takes both grants away.

# 3-Macaw Speech takes the microphone over (P6-6, 2026-12-03)

D35, D210, D245: while the listener waits, 3-Macaw Speech's own uses of the microphone pause the background wake session
and resume it afterwards, without 3-Stone AI reopening it; a wake word during such a use is not heard. The ongoing
notification (641) shows "Paused" meanwhile and "Waiting for the wake word" afterwards; no other notification is posted.
While the listener records the question after a hit, 3-Macaw Speech refuses its assistant instead. Only one app may
listen: the switch names the other one.

## Commands

```powershell
py .python/device_resident_check.py --serial <serial> --only takeover --takeover sheet assistant recognizer chat --words <directory>
py .python/device_resident_check.py --serial <serial> --only busy command --words <directory>
py .python/device_resident_check.py --serial <serial> --only rival --rival stove
py .python/device_resident_check.py --serial <serial> --only rival --rival macaw
```

`takeover`, `busy` and `command` (`ResidentConversationRealDeviceTest`) play sound and need the real 3-Macaw Speech as
the default digital assistant; the target is a scripted one. `takeover` opens one of four things after a wake word whose
round has ended, then plays a wake word and the first sentence of `en.wav`, which must be recognized there and not by the
listener:

- `sheet`: the voice input sheet of 3-Macaw Speech (`RECOGNIZE_SPEECH`, explicit intent as in 3-Stove Agent's
  `--macaw-takeover`; roadmap (b)).
- `assistant`: its assistant sheet (`KEYCODE_ASSIST`); the text goes to the button of 3-Stone AI, so one chat sends it
  to the target (the long press of the power key, roadmap (a)).
- `recognizer`: an activity of the test APK recognizing through its `RecognitionService` (the test APK gets
  `RECORD_AUDIO` for the run).
- `chat`: the microphone button of the chat, a live dictation through its session (P6-2; roadmap (c)).

`busy` presses `KEYCODE_ASSIST` while the listener records after a hit, `command` sends a `VOICE_COMMAND` like the one the
assistant sends while the listener waits. `rival` (`ResidentListenerRealDeviceTest#anotherAppsListenerIsNamed`) needs the
other app's resident listener turned on by the maintainer; it makes no sound.

## XQ-DQ72 (API 33, debug 403, 3-Macaw Speech 1.6.3 (204) as the default assistant, 3-Stove Agent 475)

Media volume 9 of 30 raised to 70 % for the runs and set back after each; all four takeovers three times, the sheet once
more on its own:

| Takeover | Runs passed | Paused after (ms) | Resumed after the end (ms) | Dictation (ms) | Characters |
|---|---|---|---|---|---|
| sheet | 3 of 4 | 134 / 83 / 84 | 0 - 1 | 4098 - 4127 | 5 |
| assistant | 3 of 3 | 145 / 161 / 169 | 0 | 4123 - 4206 | 5 |
| recognizer | 3 of 3 | 115 / 128 / 123 | 0 - 1 | 4083 - 4087 | 5 |
| chat | 3 of 3 | 366 / 563 / 534 | 0 - 1 | 12040 - 12076 | 112 |

In every passed run: the wake word during the takeover spotted nothing (`duringHits` 0), the states were YIELDED and
then WAITING, 3-Macaw Speech logged one yield and one resume and 3-Stone AI one pause and one resume (reason `plugin`,
`listen` for the chat), the wake session was not reopened (`sessionsOpened` 0), only 641 was posted and it said
"Paused", and the wake word afterwards was heard at the first play. For the assistant the five characters became one
chat with one prompt to the target while the listener waited (`stateWithTheChat` WAITING). Afterwards the volume was
back at 9 of 30, no listener was running and no notification was left.

The failed sheet run (the first of the full reruns): the sheet never took the microphone, the listener was LISTENING
when the case gave up and its receipt was not written. The state means a wake was spotted right before the sheet
opened, so 3-Macaw Speech most likely refused the sheet as busy, which is what `busy` shows on purpose. Its log was not
kept; the sheet passed in the two runs after it, once with the log, which shows each takeover paused within 30 ms of
3-Macaw Speech's yield.

| Case | Result |
|---|---|
| busy | passed: `SESSION_BUSY` 114 ms after the key, the listener LISTENING and not paused, its round ended as before, the wake word heard afterwards at the first play, no session opened, nothing sent; the sheet showed "The microphone is in use" |
| command | passed: the chat open 208 ms and the text sent 248 ms after the intent, the listener WAITING with the chat, one conversation, the wake word heard afterwards at the first play, no session opened |
| rival stove | passed: with 3-Stove Agent's listener on, the row names it, the switch stays off, the dialog explains it and its button opens `ResidentListenerSettings` of 3-Stove Agent |
| rival macaw | passed: the same with 3-Macaw Speech's listener, its button opens `ResidentSettingsAlias` of 3-Macaw Speech |

The maintainer turned 3-Stove Agent's listener on, then off with 3-Macaw Speech's on, then that off as well.

Not tested: the test page of 3-Macaw Speech (listen and speak), a script's `speech.listen` while the listener waits
(P6-4's dictation pause covers the same pause), and the assistant reached with the real power key instead of
`KEYCODE_ASSIST`; that and the human voice are on the manual checklist.
