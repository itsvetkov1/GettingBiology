# Maestro UI tests for ЗНАМ ЛИ? (`com.znam.app.debug`)

Run before each Google Play release. The app is Bulgarian only; the test phone may speak English.

## What it covers
| Flow | Checks |
|---|---|
| 01_first_start | Home on a fresh install (name, logo, buttons, no level row, no language button), empty statistics, Back |
| 02_every_test | all four tests: header, question 1 of 15, a right answer, system Back |
| 03_answers_and_hints | right/wrong scoring, marks, a second tap after the answer, the clock, two hints |
| 04_perfect_quiz | 15/15, reward lines and total, badge, Home level/XP, statistics, restart |
| 05_mixed_quiz | 12/15 with a hint and three wrong answers, no bonuses, wrong question in the list |
| 06_daily_challenge | today's challenge reward, "(готово)" on Home, a done challenge opens no quiz |
| 07_interruptions | rotation, double tap on „Напред“, Home button, app stop and start |
| 08_offline (`offline`) | a whole test in airplane mode |
| 09_large_text (`font`) | Home, choice, two answers, a hint, statistics at text size 1.3 and 2.0 |
| 10_update_before / 11_update_after | old version -> new version installed over it keeps level, XP and statistics |

Answers come from `js/answers.js`, made from the question databases. A flow never guesses: it
reads the question from the screen, looks the right letter up, and judges right or wrong by the
header score. After the last question a Google test ad may cover the results; the flow closes it
(never taps it) and takes a screenshot `ad`.

## How to run
```
python .maestro/run.py --apk app-debug.apk --device emulator-5554
python .maestro/run.py --apk new.apk --old-apk old.apk --device SERIAL --device SERIAL2
python .maestro/run.py --apk new.apk --device SERIAL --only 04_perfect_quiz
```
Options: `--maestro PATH`, `--adb PATH`, `--out DIR`, `--all` (offline and font groups on a real
phone), `--group-timeout MINUTES` (default 25). Python 3.10+, no packages. The phone must be
awake and unlocked. The APK must be `com.znam.app.debug`; the real app is never touched.
Do not start a run shortly before midnight: the daily challenge (06) and the streak and
"this week" figures change with the date, and a run that crosses midnight can fail for that reason.
An emulator must be set to English (the flows read the status bar, e.g. `Airplane mode.`); `run.py`
refuses any other language. A real phone may speak any language: it is written in the notes of the
report, and on a Bulgarian phone the language checks prove nothing. `--out` must be a new or empty
folder (flow 11 gets its values from the run just made).

Groups: core (all flows without a special tag), `offline` and `font` (emulators, or `--all`),
update (needs `--old-apk`). With two devices the core group is sharded over both and the other
groups are shared out. The runner puts back font scale, auto-rotate, rotation, airplane mode and
the error-dialog setting, installs the new version at the end, and fails the run on any crash or
"not responding" of the app (read from logcat, which is never cleared).

Results: `summary.json`, `report.html`, Maestro's own output and a console line per flow, ending
with `PASSED n of n` or `FAILED k of n`. Exit code 0 only for a full pass.

After a change to a question database run `python .maestro/tools/make_answers.py`
(`--check` tells whether `js/answers.js` is up to date; `run.py` refuses to start when it is not).

## Good to know
- A "not responding" on an emulator can come from the emulator's own graphics (the main thread waits in
  `syncAndDrawFrame`): run that flow again, and take it seriously when it repeats or happens on a real phone.
- A run erases the data of `com.znam.app.debug` on the phone it uses; the store app is not touched.
- Flow 04 presses Back twice because „Нов тест“ opens a second „Избери тест“ on top of the first: a small
  flaw of the app, not of the test.

## What it cannot see
- Looks: colours, spacing, clipped text, fades. Only texts and descriptions are read, so a wrong
  colour or a card cut off by the screen edge passes.
- Sound, TalkBack speech, vibration, real ad content; whether a test ad appears at all.
- A wrong explanation or hint text; only that hints appear and go away.
- Texts of the old version in flow 10 are matched loosely (score `x/15`, `x XP`, `Level n`); if the
  old screens differ, adjust `js/old_result.js` and the three `copyTextFrom` steps of flow 10.
- Reward lines: the amounts are read top to bottom and compared with the expected list, in the
  fixed order of the app (`GamificationManager.kt`); an amount is tied to its label by that order
  and not by looking at the row on screen.
