# Resident listening smoke test (P6-4, 2026-11-30)

Roadmap section 10, P6-4 (D15, D27, D28, D30 - D32, D39, D202, D203, D207, D210, D214, D234 - D237): the
switch on the voice settings page, the resident service with a background wake session of 3-Macaw Speech
(speech contract v3), the settings (wake words, sensitivity, listening time, only while charging), the
exclusion with other resident listeners, the settings alias and the resume reminder. A hit only updates the
notification; the conversation after it is P6-5.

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

Not measured yet.
