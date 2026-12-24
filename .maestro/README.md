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
| 08_offline (`offline`) | a whole test in airplane mode; no consent window, Home has "Поверителност" but no "Избор за рекламите" |
| 09_large_text (`font`) | the consent window, Home and its two links, choice, two answers, a hint, statistics at text size 1.3 and 2.0 |
| 10_update_before / 11_update_after | old version -> new version installed over it keeps level, XP and statistics |
| 12_leave_halfway | a test and a daily challenge left before the end count nowhere (statistics empty after each); the next test starts from zero |
| 13_three_tests (`repeat`) | three tests in a row (15, 7, 13): rewards, badges shown once, rotated results, no repeated question, XP, level, streak, all statistics, the rating request after the third test |
| 14_all_wrong | 0/15: +0 line, streak, first badge only, no level line, share text, statistics |
| 15_next_days (`days`) | the daily challenge on 2, 3, 4 and 10 June 2027: the right one each day, streak 1, 2, 3, 1, XP kept overnight, "В серия" on day 3, the level 5 and 1000 XP badges on day 4, statistics ("Тази седмица" against all time, ages of the tests, 6 or 7 badges) |
| 19_consent (`consent`) | the consent window on a fresh start: still there after Back, rotation and the Home button; no consent ("Do not consent", or "Manage options" and "Confirm choices" when Google leaves that button out); no window after a restart; "Избор за рекламите" opens it again, "Consent"; "Поверителност" leaves the app and Back returns; a test opens |
| 16_killed_quiz / 17_killed_after / 18_killed_results (`killed`) | the app process killed during a test (it starts again) and on the results (they stay, one test counted) |

Answers come from `js/answers.js`, made from the question databases. A flow never guesses: it
reads the question from the screen, looks the right letter up, and judges right or wrong by the
header score.

**Internet:** every flow that clears the data now needs it (all but 08), because the app asks for consent on
the first start and `sub/consent.yaml`, run by `sub/start.yaml`, waits up to 30 s for the window. A flow sets
`output.consent` before `start.yaml` when it expects something else (`'none'` in 08, `'maybe'` in 15); flow 10
(the old version) never asks, flow 19 answers the window itself. After the last question a Google test ad may cover the results; the flow closes it
(never taps it) and takes a screenshot `ad`.

## How to run
```
python .maestro/run.py --apk app-debug.apk --device emulator-5554
python .maestro/run.py --apk new.apk --old-apk old.apk --device SERIAL --device SERIAL2
python .maestro/run.py --apk new.apk --device SERIAL --only 04_perfect_quiz
```
Options: `--maestro PATH`, `--adb PATH`, `--out DIR`, `--all` (offline and font groups on a real
phone), `--group-timeout MINUTES` (default 25, per group; the four days of 15 share one). Python 3.10+, no packages. The phone must be
awake and unlocked. The APK must be `com.znam.app.debug`; the real app is never touched.
Do not start a run shortly before midnight: the daily challenge (06) and the streak and
"this week" figures change with the date, and a run that crosses midnight can fail for that reason.
An emulator must be set to English (the flows read the status bar, e.g. `Airplane mode.`); `run.py`
refuses any other language. A real phone may speak any language: it is written in the notes of the
report, and on a Bulgarian phone the language checks prove nothing. `--out` must be a new or empty
folder (flow 11 gets its values from the run just made).

Groups (each is one unit, or several, with its own report lines):

| Group | Flows | Emulator | Phone |
|---|---|---|---|
| core | all flows without a special tag | yes | yes |
| repeat | 13 | yes | yes |
| consent | 19 | yes | yes |
| killed | 16, 17, 18 (only together) | yes | yes |
| offline | 08 | yes | with `--all` |
| font: text size 1.3 and 2.0 | 09 | yes | with `--all` |
| font: screen 640x1136 ("small screen") and 1600x2560 ("tablet"), density 320 | 09 | yes | never |
| update (needs `--old-apk`) | 10, 11 (only together) | yes | yes |
| days | 15, four times | yes | never |

With two devices the core group is sharded over both and the other units are shared out, never two on
one device at once. `--only` takes flow names: 13 or 15 alone work; of 10/11 and of 16/17/18 all must
be named. A skipped group is listed in the notes.

- **repeat:** after flow 13 `run.py` reads `shared_prefs/RatingPrompt.xml` (`run-as`). `finishedTests`
  must be 3. A `lastRequestMillis` must be later than the start of the third test (`ZNAM_THIRD`, printed
  by the flow) minus 30 s; without it there must be exactly one `RatingPrompt` warning in logcat since the
  start of the group. It also reads `shared_prefs/QuizPrefs.xml`: `AnsweredQuestionIds` must hold at
  least 30 different ids.
- **consent:** after flow 19 `run.py` reads logcat since the start of the group (tags `AdConsent`,
  `ComposeQuizActivity`, `Ads`): at least one `canRequestAds=false`; no `Interstitial loaded` / `failed to load`
  and no `Ads` line with `request` before the first `canRequestAds=true`; at least one `canRequestAds=true`;
  after it no `Interstitial skipped` and at least one `Interstitial loaded` / `failed to load`. A log that
  cannot be read fails the flow.
- **offline:** after flow 08 the same log must hold `Interstitial skipped: no consent yet` and neither
  `canRequestAds=true` nor `Interstitial loaded` / `failed to load`.
- **killed:** after flows 16 and 17 `run.py` kills the app process (`run-as ... kill -9`) and checks
  that it is gone. If it cannot, the flow fails and the later ones are not run.
- **days:** `run.py` moves the clock of the emulator (`su 0 date`), so the emulator image must allow
  `su`. The data is cleared on day 1 only; after a failed day the later ones are not run. Each day prints
  the XP Home shows (`ZNAM_DAY`), which the next day must still show; without it that day is not run. It runs last.
- **Restore:** the runner puts back font scale, auto-rotate, rotation, airplane mode, the error-dialog
  setting, the screen size and density (`wm ... reset`, also if there was an override before), and the
  clock with `auto_time`, verified against the computer (2 minutes). This also happens after a failure,
  a timeout or Ctrl+C. A clock or size that cannot be restored is warned about loudly and fails the run.
  Killing `run.py` itself (kill -9, closing the machine) skips all this: then run
  `adb shell settings put global auto_time 1`, `adb shell wm size reset`, `adb shell wm density reset`.

It installs the new version at the end and fails the run on any crash or "not responding" of the app
(read from logcat, which is never cleared). After a `days` run the log of that emulator holds lines dated
June 2027; an old crash among them can be reported again by a later run (restart the emulator).

Results: `summary.json`, `report.html`, Maestro's own output and a console line per flow, ending
with `PASSED n of n` or `FAILED k of n`. Exit code 0 only for a full pass.

The tests of `run.py` itself need no device: `python .maestro/tools/test_run.py`.

After a change to a question database run `python .maestro/tools/make_answers.py`
(`--check` tells whether `js/answers.js` is up to date; `run.py` refuses to start when it is not).

## Good to know
- A "not responding" on an emulator can come from the emulator's own graphics (the main thread waits in
  `syncAndDrawFrame`): run that flow again, and take it seriously when it repeats or happens on a real phone.
- A run erases the data of `com.znam.app.debug` on the phone it uses; the store app is not touched.

## What it cannot see
- Consent: flow 19 sees Google's test window ("Publisher Test Ads", English). It cannot see the real AdMob
  message of the app or its Bulgarian text, nor whether an ad appears (logcat shows only what was asked for).
- Whether Google's rating window really appears: flow 13 proves only that the app counted three tests
  and asked (or logged that Google refused).
- The time of the request is the clock of the phone, the start of the third test that of the computer: a
  phone more than 30 s off can fail flow 13 wrongly, or let an early request pass. When Google answers, an app
  that asks again after every test (no 90-day pause) keeps only the latest time and passes.
- The 80 % rule of the rating request: the third test of flow 13 is above it (`RatingPromptTest` checks the rule).
- "Рекорд" is also the score of the first test, and "Самостоятелен гений" cannot come again at 13/15, so an app
  that shows the first score or that badge twice passes. In landscape on a tablet flow 13 can fail wrongly
  (the share button may fit on the screen).
- A kill by Android itself for lack of memory is imitated with `kill -9`.
- Days: only the four dates; no time zone change, no midnight during a test, no clock set back.
- Screen sizes are imitated with `wm size` on one emulator, only for the screens flow 09 visits.
- Badge and level checks look for texts in the reward card, not at their icons.
- Looks: colours, spacing, clipped text, fades. Only texts and descriptions are read, so a wrong
  colour or a card cut off by the screen edge passes.
- Sound, TalkBack speech, vibration, real ad content; whether a test ad appears at all.
- A wrong explanation or hint text; only that hints appear and go away.
- Texts of the old version in flow 10 are matched loosely (score `x/15`, `x XP`, `Level n`); if the
  old screens differ, adjust `js/old_result.js` and the three `copyTextFrom` steps of flow 10.
- Reward lines: the amounts are read top to bottom and compared with the expected list, in the
  fixed order of the app (`GamificationManager.kt`); an amount is tied to its label by that order
  and not by looking at the row on screen.
