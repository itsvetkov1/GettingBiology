"""Tests of run.py that need no device and no Maestro: python tools/test_run.py"""
import argparse
import datetime
import re
import sys
import tempfile
import threading
import time
import unittest
from pathlib import Path
from unittest import mock

sys.path.insert(0, str(Path(__file__).resolve().parent.parent))
import run  # noqa: E402

PREFS = ("<?xml version='1.0' encoding='utf-8' standalone='yes' ?>\n<map>\n"
         '    <int name="finishedTests" value="{}" />\n{}</map>\n')
ASKED = '    <long name="lastRequestMillis" value="1766400000000" />\n'
THIRD = 1766399990000  # start of the third test, 10 s before that request
WARNING = "{} 1 2 W RatingPrompt: Rating request failed\n"


def log_line(tag, message, pid=7, stamp="{now}"):
    return f"{stamp} {pid} {pid} D {tag}: {message}\n"


ASK = log_line("AdConsent", "status=2 canRequestAds=false privacyOptions=true")
ANSWERED = log_line("AdConsent", "status=3 canRequestAds=true privacyOptions=true")
SKIPPED = log_line("ComposeQuizActivity", "Interstitial skipped: no consent yet")
LOADED = log_line("ComposeQuizActivity", "Interstitial loaded")
FAILED_LOAD = log_line("ComposeQuizActivity", "Interstitial failed to load: No fill.")
ADS_REQUEST = log_line("Ads", "This request is sent from a test device.")
UPDATE_FAILED = log_line("AdConsent", "Consent update failed: 2 no network")
GOOD_CONSENT = ASK + ANSWERED + ADS_REQUEST + LOADED
GOOD_OFFLINE = UPDATE_FAILED + SKIPPED
BAD_CONSENT = (
    (ANSWERED + LOADED, "no canRequestAds=false"),
    (ASK + LOADED + ANSWERED, "requested before"),
    (ASK + FAILED_LOAD + ANSWERED, "requested before"),
    (ASK + ADS_REQUEST + ANSWERED, "requested before"),
    (ASK, "no canRequestAds=true"),
    (ASK + ANSWERED + SKIPPED, "skipped after consent"),
    (ASK + ANSWERED + ADS_REQUEST, "no interstitial was requested after"),
)
BAD_OFFLINE = (
    (UPDATE_FAILED, "no 'Interstitial skipped: no consent yet'"),
    (GOOD_OFFLINE + ANSWERED, "canRequestAds=true line"),
    (GOOD_OFFLINE + LOADED, "requested without consent"),
    (GOOD_OFFLINE + FAILED_LOAD, "requested without consent"),
)


def answered(count):
    ids = "".join(f"        <string>{n}</string>\n" for n in range(count))
    return ("<?xml version='1.0' encoding='utf-8' standalone='yes' ?>\n<map>\n"
            f'    <set name="AnsweredQuestionIds">\n{ids}    </set>\n</map>\n')


class FakeDevice(run.Device):
    """An emulator or phone that only remembers its clock, screen and settings."""

    def __init__(self, serial="emulator-5554", auto_time="1"):
        super().__init__("adb", serial)
        self.settings = {("global", "auto_time"): auto_time, ("system", "font_scale"): "1.0"}
        self.offset = 0.0  # device time minus real time, seconds
        self.size = self.density = None
        self.commands = []
        self.pids = ["100"]
        self.prefs = PREFS.format(3, ASKED)
        self.quiz_prefs = answered(40)
        self.log = ""  # "{now}" in it becomes the device time of the reading
        self.crash = ""
        self.stuck_clock = False

    def now(self):
        return datetime.datetime.fromtimestamp(time.time() + self.offset)

    def run(self, *args, timeout=120):
        if args[0] == "shell" and len(args) > 2:
            self.commands.append(" ".join(args[1:]))
            if args[3] == "kill":
                self.pids = []
                return run.Result(0, "", False)
            text = self.quiz_prefs if args[-1] == run.QUIZ_PREFS else self.prefs
            return run.Result(0 if text is not None else 1, text or "No such file", False)
        return run.Result(0, "Success", False)

    def shell(self, command, timeout=60):
        self.commands.append(command)
        if self.log is None and command.startswith("logcat") and "-b " not in command:
            return run.Result(1, "logcat: error", False)
        return run.Result(0, "\n".join(self.answer(c.strip()) for c in command.split(";")), False)

    def answer(self, command):
        words = command.split()
        if words[0] == "settings":
            key = (words[2], words[3])
            if words[1] == "get":
                return self.settings.get(key) or "null"
            self.settings[key] = words[4] if words[1] == "put" else None
            if key == ("global", "auto_time") and self.settings[key] != "0" and not self.stuck_clock:
                self.offset = 0.0
        elif words[:2] == ["su", "0"]:
            if not self.stuck_clock and "-u" not in words:
                self.offset = datetime.datetime.strptime(words[-1], "%m%d%H%M%Y.%S").timestamp() - time.time()
        elif words[0] == "date":
            if words[1] == "+%s":
                return str(int(time.time() + self.offset))
            if words[1] == "+%Y-%m-%d":
                return self.now().date().isoformat()
            return self.now().strftime("%m-%d %H:%M:%S.000")
        elif words[:2] in (["wm", "size"], ["wm", "density"]):
            name = words[1]
            if len(words) == 3:
                setattr(self, name, None if words[2] == "reset" else words[2])
                return ""
            value = getattr(self, name)
            return f"Physical {name}: 1" + (f"\nOverride {name}: {value}" if value else "")
        elif words[0] == "pidof":
            return " ".join(self.pids) or "none"
        elif words[0] == "logcat":
            return self.crash if "-b crash" in command else self.log.replace("{now}", self.now().strftime("%m-%d %H:%M:%S.000")) \
                if "RatingPrompt" in command or "AdConsent" in command else ""
        return ""


def arguments(**changes):
    values = dict(only=None, old_apk=None, all=False, maestro="maestro", group_timeout=25, apk="new.apk")
    values.update(changes)
    return argparse.Namespace(**values)


def plan(devices, **changes):
    args = arguments(**changes)
    units, notes = run.plan_units(run.load_flows(args.only), args, devices)
    for unit in units:
        if unit.group == "core":
            unit.devices = list(devices)
    queues = run.assign_devices(units, devices, args.all)
    return units, notes, queues


def names(units):
    return [u.name for u in units]


EMULATOR_UNITS = ["core", "repeat", "consent", "killed", "offline", "font-1.3", "font-2.0", "size-small", "size-tablet", "days"]


class PlanTest(unittest.TestCase):
    def test_one_emulator(self):
        units, notes, queues = plan([FakeDevice()])
        self.assertEqual(names(units), EMULATOR_UNITS)
        self.assertEqual(names(queues["emulator-5554"]), EMULATOR_UNITS[1:])
        self.assertEqual(notes, ["skipped update: it needs --old-apk"])
        core = [f.name[:2] for f in units[0].flows]
        self.assertEqual(core, ["01", "02", "03", "04", "05", "06", "07", "12", "14"])

    def test_two_emulators(self):
        devices = [FakeDevice(), FakeDevice("emulator-5556")]
        units, _, queues = plan(devices, old_apk="old.apk")
        shared = [u for q in queues.values() for u in q]
        self.assertEqual(sorted(names(shared)), sorted(EMULATOR_UNITS[1:] + ["update"]))
        self.assertTrue(all(len(u.devices) == 1 for u in shared))
        # days is the last unit of its device
        self.assertEqual([q[-1].name for q in queues.values() if "days" in names(q)], ["days"])

    def test_phone(self):
        units, notes, queues = plan([FakeDevice("R58M")])
        self.assertEqual(names(units), ["core", "repeat", "consent", "killed"])
        text = " | ".join(notes)
        for skipped in ("offline", "font", "screen sizes", "days"):
            self.assertIn("skipped " + skipped, text)

    def test_phone_with_all(self):
        units, notes, _ = plan([FakeDevice("R58M")], all=True)
        self.assertEqual(names(units), ["core", "repeat", "consent", "killed", "offline", "font-1.3", "font-2.0"])
        self.assertIn("skipped days", " ".join(notes))
        self.assertIn("skipped screen sizes", " ".join(notes))

    def test_phone_and_emulator_with_all(self):
        _, _, queues = plan([FakeDevice("R58M"), FakeDevice()], all=True)
        for name in names(queues["R58M"]):
            self.assertFalse(name == "days" or name.startswith("size-"), name)

    def test_consent_group(self):
        for serial in ("emulator-5554", "R58M"):
            units, _, queues = plan([FakeDevice(serial)], only=["19_consent"])
            self.assertEqual(names(units), ["consent"])
            self.assertEqual(names(queues[serial]), ["consent"])
        core = next(u for u in plan([FakeDevice()])[0] if u.name == "core")
        self.assertNotIn("19_consent", [f.name for f in core.flows])

    def test_only(self):
        for flow, unit in (("13_three_tests", ["repeat"]), ("15_next_days", ["days"])):
            self.assertEqual(names(plan([FakeDevice()], only=[flow])[0]), unit)
        self.assertEqual(names(plan([FakeDevice("R58M")], only=["13_three_tests"])[0]), ["repeat"])
        self.assertEqual(names(plan([FakeDevice()], only=list(run.KILLED_FLOWS))[0]), ["killed"])
        for flow in run.KILLED_FLOWS:
            with self.assertRaisesRegex(run.Refusal, "only run together"):
                plan([FakeDevice()], only=[flow])
        with self.assertRaisesRegex(run.Refusal, "emulators only"):
            plan([FakeDevice("R58M")], only=["15_next_days"])


class DecisionTest(unittest.TestCase):
    def test_rating(self):
        verdict = run.rating_verdict
        self.assertEqual(verdict(PREFS.format(3, ASKED), 0, THIRD), (True, ""))
        self.assertEqual(verdict(PREFS.format(3, ""), 1, THIRD), (True, ""))
        self.assertIn("finishedTests is 2", verdict(PREFS.format(2, ASKED), 1, THIRD)[1])
        self.assertIn("no request is proven", verdict(PREFS.format(3, ""), 0, THIRD)[1])
        for unreadable in (None, "", "cat: No such file or directory", "<map></map>"):
            ok, message = verdict(unreadable, 1, THIRD)
            self.assertFalse(ok)
            self.assertIn("could not be read", message)

    def test_rating_comes_after_the_third_test(self):
        verdict = run.rating_verdict
        prefs = PREFS.format(3, ASKED)
        asked = 1766400000000
        self.assertTrue(verdict(prefs, 0, asked + 29_000)[0])  # inside the slack of the two clocks
        ok, message = verdict(prefs, 0, asked + 120_000)  # asked after the first test
        self.assertFalse(ok)
        self.assertIn("after the third test", message)
        ok, message = verdict(PREFS.format(3, ""), 3, THIRD)  # asks after every test
        self.assertFalse(ok)
        self.assertIn("exactly one", message)
        for prefs in (PREFS.format(3, ASKED), PREFS.format(3, "")):
            self.assertIn("ZNAM_THIRD", verdict(prefs, 1, None)[1])

    def test_answered_ids(self):
        self.assertEqual(run.answered_verdict(answered(30)), (True, ""))
        self.assertIn("holds 15", run.answered_verdict(answered(15))[1])
        twice = answered(15).replace("    </set>", "<string>0</string>" * 20 + "</set>")
        self.assertIn("holds 15", run.answered_verdict(twice)[1])
        for unreadable in (None, "", "No such file", "<map />"):
            self.assertIn("could not be read", run.answered_verdict(unreadable)[1])

    def test_reported_values(self):
        with tempfile.TemporaryDirectory() as folder:
            folder = Path(folder)
            for line, shot, text, name in (
                    (run.THIRD_LINE, run.THIRD_SHOT, "ZNAM_THIRD ms=1766399990000", "13_third_ms1766399990000"),
                    (run.DAY_LINE, run.DAY_SHOT, "ZNAM_DAY xp=565", "15_day_xp_x565")):
                wanted = (text.split("=")[1],)
                self.assertEqual(run.read_values(run.Result(0, text, False), folder, line, shot), wanted)
                empty = run.Result(0, "", False)
                self.assertIsNone(run.read_values(empty, folder, line, shot))
                (folder / f"{name}.png").write_bytes(b"")
                self.assertEqual(run.read_values(empty, folder, line, shot), wanted)

    def test_warnings_are_counted_in_their_window(self):
        count = lambda *stamps: run.rating_warnings("".join(WARNING.format(s) for s in stamps),
                                                    "12-23 10:00:00.000", "12-23 10:20:00.000")
        self.assertEqual(count("12-23 10:05:00.123"), 1)
        self.assertEqual(count("12-23 10:05:00.123", "12-23 10:09:00.000"), 2)
        self.assertEqual(count("06-04 12:00:00.000"), 0)  # left over from a moved clock
        self.assertEqual(count("12-23 09:59:59.000"), 0)
        stack = "12-23 10:05:00.123 1 2 W RatingPrompt: java.lang.Exception: x\n"
        self.assertEqual(run.rating_warnings(WARNING.format("12-23 10:05:00.123") + stack,
                                             "12-23 10:00:00.000", "12-23 10:20:00.000"), 1)

    def verdict(self, check, text, since="12-23 10:00:00.000", now="12-23 10:20:00.000"):
        return check(None if text is None else text.replace("{now}", "12-23 10:05:00.123"), since, now)

    def test_consent_log(self):
        self.assertEqual(self.verdict(run.consent_verdict, GOOD_CONSENT), (True, ""))
        for log, reason in BAD_CONSENT:
            ok, message = self.verdict(run.consent_verdict, log)
            self.assertFalse(ok, reason)
            self.assertIn(reason, message)

    def test_offline_log(self):
        self.assertEqual(self.verdict(run.offline_verdict, GOOD_OFFLINE), (True, ""))
        for log, reason in BAD_OFFLINE:
            ok, message = self.verdict(run.offline_verdict, log)
            self.assertFalse(ok, reason)
            self.assertIn(reason, message)

    def test_unreadable_ad_log_is_a_failure(self):
        for check, good in ((run.consent_verdict, GOOD_CONSENT), (run.offline_verdict, GOOD_OFFLINE)):
            for arguments_of_check in ((None,), (good, None), (good, "12-23 10:00:00.000", None)):
                ok, message = self.verdict(check, *arguments_of_check)
                self.assertFalse(ok)
                self.assertIn("could not be read", message)
            self.assertFalse(self.verdict(check, "")[0])

    def test_ad_lines_of_the_group_and_of_the_app_only(self):
        old = log_line("ComposeQuizActivity", "Interstitial loaded", stamp="12-23 09:00:00.000")
        later = log_line("AdConsent", "canRequestAds=true", stamp="06-04 12:00:00.000")
        other_app = log_line("Ads", "Sending an ad request", pid=99)
        self.assertEqual(self.verdict(run.consent_verdict, old + other_app + GOOD_CONSENT), (True, ""))
        self.assertEqual(self.verdict(run.offline_verdict, old + later + GOOD_OFFLINE), (True, ""))
        # as `logcat -v threadtime` pads it
        padded = "12-23 10:05:00.123  1234  1250 I Ads     : request\n"
        app = log_line("AdConsent", "canRequestAds=false", pid=1234)
        self.assertIn(("Ads", "request"), run.ad_lines(padded + app.replace("{now}", "12-23 10:05:00.000"),
                                                      "12-23 10:00:00.000", "12-23 10:20:00.000"))

    def test_challenge_of_the_four_dates(self):
        got = [run.expected_challenge(moment.date())[0] for moment, _ in run.DAYS]
        self.assertEqual(got, ["db_entrance_exam.db", "class9.db", "class10.db", "class10.db"])
        self.assertEqual([m.strftime("%d %H") for m, _ in run.DAYS], ["02 10", "03 11", "04 12", "10 13"])
        self.assertEqual([s for _, s in run.DAYS], [1, 2, 3, 1])
        self.assertEqual(run.clock_argument(run.DAYS[0][0]), "060210002027.00")
        name = run.expected_challenge(run.DAYS[0][0].date())[1]
        self.assertTrue(run.as_selector(name).isascii())
        self.assertIsNotNone(re.fullmatch(run.as_selector(name), name))

    def test_pids(self):
        self.assertEqual(run.parse_pids("12 13\n"), ["12", "13"])
        self.assertEqual(run.parse_pids("none"), [])
        self.assertIsNone(run.parse_pids("error: device offline"))

    def test_real_app_is_refused(self):
        for args in (["adb", "uninstall", "com.znam.app"], ["adb", "shell", "am force-stop com.znam.app"],
                     ["adb", "shell", "run-as", "com.znam.app", "ls"]):
            with self.assertRaises(RuntimeError):
                run.run_child(args)


class UnitTest(unittest.TestCase):
    """run_unit with a fake device and a fake Maestro."""

    def setUp(self):
        folder = tempfile.TemporaryDirectory()
        self.addCleanup(folder.cleanup)
        self.out = Path(folder.name)
        self.commands = []
        self.failing = set()  # numbers of the Maestro runs that fail
        # the lines the flows print
        self.output = ["ZNAM_KILLED xp=230", f"ZNAM_THIRD ms={THIRD}", "ZNAM_DAY xp=310"]
        for patch in (mock.patch.object(run, "pause", lambda s: None), mock.patch.object(run, "say", lambda m: None),
                      mock.patch.object(run, "run_child", self.maestro)):
            patch.start()
            self.addCleanup(patch.stop)

    def maestro(self, command, timeout=None, log_path=None):
        command = [str(c) for c in command]
        self.commands.append(command)
        flows = [Path(c).stem for c in command if c.endswith(".yaml")]
        if not flows:  # the folder was given: the flows the tags choose
            tags = lambda option: set(command[command.index(option) + 1].split(",")) if option in command else set()
            include, exclude = tags("--include-tags"), tags("--exclude-tags")
            flows = [f.name for f in run.load_flows(None)
                     if (not include or include & set(f.tags)) and not exclude & set(f.tags)]
        bad = len(self.commands) in self.failing
        cases = "".join(f'<testcase name="{f}" status="{"ERROR" if bad else "SUCCESS"}"/>' for f in flows)
        Path(command[command.index("--output") + 1]).write_text(f"<testsuite>{cases}</testsuite>")
        return run.Result(1 if bad else 0, "\n".join(self.output), False)

    def unit(self, name, device, **changes):
        unit = next(u for u in plan([FakeDevice()], **changes)[0] if u.name == name)
        unit.devices = [device]
        device.snapshot()
        return unit

    def queue(self, unit):
        run.run_queue([unit], arguments(), self.out, threading.Event())
        return [unit.results[key] for key, _, _ in unit.lines()]

    def test_four_days(self):
        device = FakeDevice()
        rows = self.queue(self.unit("days", device))
        self.assertEqual([r["passed"] for r in rows], [True] * 4)
        self.assertEqual(rows[1]["name"], "15_next_days (day 2)")
        self.assertIn("STREAK=2", self.commands[1])
        self.assertIn("XP_BEFORE=0", self.commands[0])
        for command in self.commands[1:]:
            self.assertIn("XP_BEFORE=310", command)
        self.assertFalse(device.clock_moved)
        self.assertLess(abs(device.offset), 120)

    def test_no_xp_stops_the_days(self):
        self.output = []
        rows = self.queue(self.unit("days", FakeDevice()))
        self.assertEqual([r["passed"] for r in rows], [True, False, False, False])
        self.assertIn("not run: day 1 reported no XP", rows[1]["message"])
        self.assertEqual(len(self.commands), 1)

    def test_later_days_are_not_run(self):
        self.failing = {2}
        rows = self.queue(self.unit("days", FakeDevice()))
        self.assertEqual([r["passed"] for r in rows], [True, False, False, False])
        self.assertTrue(rows[2]["message"].startswith("not run"))
        self.assertEqual(len(self.commands), 2)

    def test_crash_fails_that_day(self):
        device = FakeDevice()
        device.crash = "06-02 10:00:01.000  7  7 E AndroidRuntime: Process: com.znam.app.debug"
        rows = self.queue(self.unit("days", device))
        self.assertEqual([r["passed"] for r in rows], [False] * 4)
        self.assertIn("crash", rows[0]["message"])

    def test_clock_is_restored_after_a_unit_that_raises(self):
        for error in (RuntimeError("boom"), KeyboardInterrupt()):
            for auto_time in ("1", "0", None):
                device = FakeDevice(auto_time=auto_time)
                unit = self.unit("days", device)
                with mock.patch.object(run, "run_child", side_effect=error), self.assertRaises(type(error)):
                    run.run_unit(unit, arguments(), self.out, threading.Event())
                self.assertFalse(device.clock_moved)
                self.assertLess(abs(device.offset), 120)
                self.assertEqual(device.settings[("global", "auto_time")], auto_time)

    def summary(self, unit, device):
        return run.write_reports(self.out, [unit], [], datetime.datetime.now(), datetime.datetime.now(),
                                 failures=device.restore_failures)

    def test_clock_that_stays_wrong_is_reported(self):
        for stuck in (False, True):
            device = FakeDevice()
            device.set_clock(run.DAYS[0][0])
            device.stuck_clock = stuck
            device.restore_clock()
            self.assertEqual(device.clock_moved, stuck)
            self.assertEqual(any("CLOCK" in f for f in device.restore_failures), stuck)
            unit = self.unit("repeat", FakeDevice())
            self.assertTrue(self.queue(unit)[0]["passed"])  # only the clock can spoil the run
            self.assertEqual(self.summary(unit, device)["ok"], not stuck)

    def test_size_is_reset_after_a_unit_that_raises(self):
        device = FakeDevice()
        unit = self.unit("size-small", device)
        with mock.patch.object(run, "run_child", side_effect=RuntimeError("boom")):
            rows = self.queue(unit)
        self.assertIn("wm size 640x1136; wm density 320", device.commands)
        self.assertEqual((device.size, device.density, device.size_changed), (None, None, False))
        self.assertFalse(rows[0]["passed"])
        self.assertEqual(rows[0]["name"], "09_large_text (small screen)")

    def test_phone_is_never_changed(self):
        phone = FakeDevice("R58M")
        with self.assertRaises(run.Refusal):
            phone.set_clock(run.DAYS[0][0])
        with self.assertRaises(run.Refusal):
            phone.set_size("640x1136", "320")
        self.assertEqual(phone.commands, [])

    def repeat_row(self, **state):
        device = FakeDevice("R58M")
        for key, value in state.items():
            setattr(device, key, value)
        return self.queue(self.unit("repeat", device))[0]

    def test_flow_13_passes_with_good_prefs(self):
        for state in ({}, {"prefs": PREFS.format(3, ""), "log": WARNING.format("{now}")},
                      {"quiz_prefs": answered(30)}):
            row = self.repeat_row(**state)
            self.assertEqual((row["passed"], row["message"]), (True, ""), state)

    def test_rating_fails_flow_13(self):
        early = ASKED.replace("1766400000000", str(THIRD - 600_000))
        for state, reason in (
                ({"prefs": PREFS.format(2, ASKED)}, "finishedTests is 2"),
                ({"prefs": None}, "could not be read"),
                ({"prefs": PREFS.format(3, "")}, "no request is proven"),
                ({"prefs": PREFS.format(3, early)}, "after the third test"),
                ({"prefs": PREFS.format(3, ""), "log": WARNING.format("{now}") * 3}, "exactly one"),
                ({"quiz_prefs": answered(15)}, "holds 15"),
                ({"quiz_prefs": None}, "AnsweredQuestionIds could not be read")):
            row = self.repeat_row(**state)
            self.assertFalse(row["passed"], reason)
            self.assertIn(reason, row["message"])
            self.assertNotIn("missing from the JUnit", row["message"])

    def test_flow_13_without_the_start_of_the_third_test(self):
        self.output = []
        row = self.repeat_row()
        self.assertFalse(row["passed"])
        self.assertIn("ZNAM_THIRD", row["message"])

    def ad_row(self, group, log):
        device = FakeDevice()
        device.log = log
        return self.queue(self.unit(group, device))[0]

    def test_ad_log_decides_flows_19_and_08(self):
        for group, good, bad in (("consent", GOOD_CONSENT, BAD_CONSENT), ("offline", GOOD_OFFLINE, BAD_OFFLINE)):
            row = self.ad_row(group, good)
            self.assertEqual((row["passed"], row["message"]), (True, ""), group)
            for log, reason in (*bad, (None, "could not be read")):
                row = self.ad_row(group, log)
                self.assertFalse(row["passed"], reason)
                self.assertIn(reason, row["message"])

    def test_killed(self):
        device = FakeDevice("R58M")
        unit = self.unit("killed", device)
        original = self.maestro

        def alive(command, **kwargs):
            device.pids = [str(200 + len(self.commands))]  # each flow leaves a running app
            return original(command, **kwargs)

        with mock.patch.object(run, "run_child", alive):
            rows = self.queue(unit)
        self.assertEqual([r["passed"] for r in rows], [True] * 3)
        self.assertIn("XP=230", self.commands[2])
        self.assertEqual(sum("kill -9" in c for c in device.commands), 2)

    def test_nothing_to_kill_is_a_failure(self):
        device = FakeDevice()
        device.pids = []
        rows = self.queue(self.unit("killed", device))
        self.assertEqual([r["passed"] for r in rows], [False] * 3)
        self.assertEqual(len(self.commands), 1)


if __name__ == "__main__":
    unittest.main()
