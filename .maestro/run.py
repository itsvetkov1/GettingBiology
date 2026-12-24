#!/usr/bin/env python3
"""Runs the Maestro suite of the debug build com.znam.app.debug on one or more devices.

    python .maestro/run.py --apk new.apk --device SERIAL [--device SERIAL2] [--old-apk old.apk]
                           [--maestro PATH] [--adb PATH] [--out DIR] [--only 04_perfect_quiz ...]
                           [--all] [--group-timeout MINUTES]

Groups: core, repeat (13), consent (19), killed (16-18), offline, font (09: text sizes, screen sizes), update
(10, 11), days (15). The clock and the screen size are changed on emulators only.

Python 3.10+, standard library only. It never touches the real app com.znam.app.
"""
import argparse
import datetime
import html
import io
import json
import os
import re
import shutil
import signal
import struct
import subprocess
import sys
import threading
import time
import zipfile
import xml.etree.ElementTree as ET
from pathlib import Path

PACKAGE = "com.znam.app.debug"
MAESTRO_PACKAGES = ("dev.mobile.maestro", "dev.mobile.maestro.test")
REAL_PACKAGE = "com.znam.app"
HERE = Path(__file__).resolve().parent
FLOWS = HERE / "flows"
SPECIAL_TAGS = {
    "offline": "offline",
    "font": "font",
    "update_before": "update",
    "update_after": "update",
    "repeat": "repeat",
    "consent": "consent",
    "killed": "killed",
    "days": "days",
}
GROUPS = ("core", "repeat", "consent", "killed", "offline", "font", "update", "days")
FONT_SCALES = ("1.3", "2.0")
SIZE_FLOW = "09_large_text"
# (unit suffix, name in the report, wm size, wm density)
SIZES = (("small", "small screen", "640x1136", "320"), ("tablet", "tablet", "1600x2560", "320"))
KILLED_FLOWS = ("16_killed_quiz", "17_killed_after", "18_killed_results")
# flow 15: (device clock, expected streak after that day's test). 5-9 June are missed; on day 4 the tests of
# day 1 and 2 are more than 7 days old, that of day 3 is not.
DAYS = (
    (datetime.datetime(2027, 6, 2, 10, 0), 1),
    (datetime.datetime(2027, 6, 3, 11, 0), 2),
    (datetime.datetime(2027, 6, 4, 12, 0), 3),
    (datetime.datetime(2027, 6, 10, 13, 0), 1),
)
# the order of DailyChallengeManager.kt
CHALLENGES = (
    ("class9.db", "Предизвикателство за 9. клас"),
    ("class10.db", "Предизвикателство за 10. клас"),
    ("db_entrance_exam.db", "Кандидатстудентско предизвикателство"),
)
CLOCK_TOLERANCE = 120  # seconds between the restored device clock and this computer
RATING_PREFS = "shared_prefs/RatingPrompt.xml"
QUIZ_PREFS = "shared_prefs/QuizPrefs.xml"
# the different ids flow 13 must have left answered: 15 each of its two class 8 tests, plus those of the entrance
# exam (one set for all databases). An app that forgets between tests holds 15; that c) repeats nothing is checked in the flow
MIN_ANSWERED = 30
# how much earlier than the start of the third test (computer clock) lastRequestMillis (device clock) may be
RATING_SLACK_MS = 30_000
THIRD_LINE = re.compile(r"ZNAM_THIRD ms=(\d+)")
THIRD_SHOT = re.compile(r"13_third_ms(\d+)")
DAY_LINE = re.compile(r"ZNAM_DAY xp=(\d+)")
DAY_SHOT = re.compile(r"15_day_xp_x(\d+)")
RATING_WARNING = re.compile(
    r"^(\d\d-\d\d \d\d:\d\d:\d\d)\.\d+\s.*\sW\s+RatingPrompt\s*:\s*Rating (request|window) failed")
# a line of `logcat -v threadtime`: time, pid, tag, message
LOG_LINE = re.compile(r"^(\d\d-\d\d \d\d:\d\d:\d\d)\.\d+\s+(\d+)\s+\d+\s+[VDIWEF]\s+(\S+?)\s*:\s?(.*)$")
# the tags only this app writes; a process that wrote one of them is a process of the app
APP_TAGS = ("AdConsent", "ComposeQuizActivity")
AD_RESULT = re.compile(r"Interstitial (loaded|failed to load)")
AD_SKIPPED = "Interstitial skipped"
AD_SKIPPED_NO_CONSENT = "Interstitial skipped: no consent yet"
# the real app, also inside a shell command line
REAL_IN_COMMAND = re.compile(re.escape("com.znam.app") + r"(?![.\w])")
KILLED_LINE = re.compile(r"ZNAM_KILLED xp=(\d+)")
KILLED_SHOT = re.compile(r"killed_result_x(\d+)")
UPDATE_LINE = re.compile(r"ZNAM_UPDATE score=(\d+) xp=(\d+) level=(\d+)")
UPDATE_SHOT = re.compile(r"update_result_s(\d+)_x(\d+)_l(\d+)")
CREATE_NO_WINDOW = 0x08000000
# (namespace, key): everything a flow or this script may change on a phone
SETTINGS = [
    ("system", "font_scale"),
    ("system", "accelerometer_rotation"),
    ("system", "user_rotation"),
    ("global", "airplane_mode_on"),
    ("global", "hide_error_dialogs"),
]
# what a flow may change and the next group must not inherit
FLOW_SETTINGS = [
    ("global", "airplane_mode_on"),
    ("system", "accelerometer_rotation"),
    ("system", "user_rotation"),
]

print_lock = threading.Lock()
running = set()
running_lock = threading.Lock()
# Set (under running_lock) when the run is interrupted: from then on only the main thread may start a child.
stopping = threading.Event()


def use_utf8_output():
    """Standard output and error are UTF-8 with replacement, whatever the console or a redirect uses."""
    for stream in (sys.stdout, sys.stderr):
        reconfigure = getattr(stream, "reconfigure", None)
        if reconfigure is not None:
            try:
                reconfigure(encoding="utf-8", errors="replace")
            except (OSError, ValueError):
                pass


def say(message):
    with print_lock:
        print(message, flush=True)


class Refusal(Exception):
    """A plain one-sentence reason why the run does not start."""


# ---------------------------------------------------------------------------------------------
# decisions that need no device

def expected_challenge(day):
    """(database, name) of the daily challenge on a date."""
    return CHALLENGES[(day.timetuple().tm_yday - 1) % len(CHALLENGES)]


def as_selector(text):
    """The text as a regex of \\uXXXX escapes: plain ASCII, so no console code page can spoil it."""
    return "".join(f"\\u{ord(c):04x}" for c in text)


def clock_argument(moment):
    """The argument of `date` that sets a clock: MMDDhhmmYYYY.ss."""
    return moment.strftime("%m%d%H%M%Y.%S")


def parse_rating_prefs(text):
    """(finishedTests, lastRequestMillis or 0) from RatingPrompt.xml, or None when it cannot be read."""
    if text is None:
        return None
    try:
        root = ET.fromstring(text.strip().encode("utf-8"))
        values = {e.get("name"): int(e.get("value")) for e in root if e.get("name") and e.get("value")}
    except (ET.ParseError, ValueError, TypeError):
        return None
    if root.tag != "map" or "finishedTests" not in values:
        return None
    return values["finishedTests"], values.get("lastRequestMillis", 0)


def rating_verdict(prefs_text, warnings, third_ms):
    """(ok, message) of flow 13: three tests counted and the rating asked for after the third, not before.
    `warnings` counts the RatingPrompt warnings since the start of the group; `third_ms` is the moment
    the third test started (None: the flow did not report it)."""
    values = parse_rating_prefs(prefs_text)
    if values is None:
        return False, f"rating: {RATING_PREFS} could not be read"
    finished, last = values
    if finished != 3:
        return False, f"rating: finishedTests is {finished}, not 3"
    if third_ms is None:
        return False, "rating: flow 13 reported no ZNAM_THIRD (the start of the third test)"
    if last > 0:
        if last <= third_ms - RATING_SLACK_MS:
            return False, (f"rating: lastRequestMillis is {(third_ms - last) // 1000} s older than the start of "
                           "the third test (rule: the request comes after the third test)")
    elif warnings == 0:
        return False, "rating: no lastRequestMillis and no RatingPrompt warning, so no request is proven"
    elif warnings != 1:
        return False, (f"rating: {warnings} RatingPrompt warnings and no lastRequestMillis (rule: exactly one "
                       "request, after the third test)")
    return True, ""


def rating_warnings(log_text, since, now):
    """The number of RatingPrompt warnings (first lines) between the two device times ('MM-DD HH:MM:SS.000').
    An emulator's log may hold lines of a moved clock, so there is an upper end too."""
    if since is None or now is None:
        return 0
    start, end = since[:14], now[:14]
    count = 0
    for line in log_text.splitlines():
        match = RATING_WARNING.match(line)
        if match:
            stamp = match.group(1)
            count += start <= stamp <= end if start <= end else stamp >= start or stamp <= end
    return count


def ad_lines(log_text, since, now):
    """(tag, message) of the app's lines about consent and ads between the two device times, in log order.
    None when the log or the device clock could not be read. Lines of tag Ads count only when their process
    also wrote one of APP_TAGS: other apps on a phone use that tag too."""
    if log_text is None or since is None or now is None:
        return None
    start, end = since[:14], now[:14]
    found = []
    for line in log_text.splitlines():
        match = LOG_LINE.match(line)
        if match:
            stamp, pid, tag, message = match.groups()
            if start <= stamp <= end if start <= end else stamp >= start or stamp <= end:
                found.append((pid, tag, message))
    ours = {pid for pid, tag, _ in found if tag in APP_TAGS}
    return [(tag, message) for pid, tag, message in found if tag in (*APP_TAGS, "Ads") and pid in ours]


def consent_verdict(log_text, since, now):
    """(ok, message) of flow 19: asked for consent, no ad before the answer, ads allowed after it."""
    lines = ad_lines(log_text, since, now)
    if lines is None:
        return False, "consent: logcat could not be read"
    allowed = [i for i, (tag, message) in enumerate(lines) if tag == "AdConsent" and "canRequestAds=true" in message]
    first = allowed[0] if allowed else len(lines)
    faults = []
    if not any(tag == "AdConsent" and "canRequestAds=false" in message for tag, message in lines):
        faults.append("no canRequestAds=false line (the app never knew that it had to ask)")
    if any((tag == "ComposeQuizActivity" and AD_RESULT.search(message)) or (tag == "Ads" and "request" in message)
           for tag, message in lines[:first]):
        faults.append("an ad was requested before the first canRequestAds=true line")
    if not allowed:
        faults.append("no canRequestAds=true line (ads were not allowed after the answer)")
    if any(tag == "ComposeQuizActivity" and AD_SKIPPED in message for tag, message in lines[first:]):
        faults.append("an interstitial was skipped after consent was given")
    if allowed and not any(tag == "ComposeQuizActivity" and AD_RESULT.search(message) for tag, message in lines[first:]):
        faults.append("no interstitial was requested after consent was given")
    return not faults, "; ".join("consent: " + f for f in faults)


def offline_verdict(log_text, since, now):
    """(ok, message) of flow 08: without consent a test skips its ad and nothing is requested."""
    lines = ad_lines(log_text, since, now)
    if lines is None:
        return False, "offline ads: logcat could not be read"
    faults = []
    if not any(tag == "ComposeQuizActivity" and AD_SKIPPED_NO_CONSENT in message for tag, message in lines):
        faults.append(f"no '{AD_SKIPPED_NO_CONSENT}' line")
    if any(tag == "AdConsent" and "canRequestAds=true" in message for tag, message in lines):
        faults.append("a canRequestAds=true line, although the phone was offline")
    if any(tag == "ComposeQuizActivity" and AD_RESULT.search(message) for tag, message in lines):
        faults.append("an interstitial was requested without consent")
    return not faults, "; ".join("offline ads: " + f for f in faults)


AD_VERDICTS = {"consent": consent_verdict, "offline": offline_verdict}


def answered_verdict(prefs_text):
    """(ok, message) of flow 13: QuizPrefs.xml still knows the questions answered in the earlier tests."""
    unreadable = False, f"repeated questions: AnsweredQuestionIds could not be read from {QUIZ_PREFS}"
    if prefs_text is None:
        return unreadable
    try:
        root = ET.fromstring(prefs_text.strip().encode("utf-8"))
    except (ET.ParseError, ValueError):
        return unreadable
    stored = root.find("set[@name='AnsweredQuestionIds']")
    if root.tag != "map" or stored is None:
        return unreadable
    count = len({e.text for e in stored.findall("string") if e.text})
    if count < MIN_ANSWERED:
        return False, (f"repeated questions: AnsweredQuestionIds holds {count} different ids, at least "
                       f"{MIN_ANSWERED} expected (the app forgets what was answered)")
    return True, ""


def parse_pids(text):
    """The answer of `pidof app || echo none`: a list of pids, [] for none, None for anything else."""
    text = text.strip()
    if text == "none":
        return []
    return text.split() if re.fullmatch(r"\d+( \d+)*", text) else None


def pause(seconds):
    time.sleep(seconds)


# ---------------------------------------------------------------------------------------------
# child processes

def popen_flags():
    if os.name == "nt":
        return {"creationflags": CREATE_NO_WINDOW}
    return {"start_new_session": True}


def kill_tree(proc):
    """Stops the process we started and its children, nothing else."""
    if proc.poll() is not None:
        return
    try:
        if os.name == "nt":
            subprocess.run(
                ["taskkill", "/PID", str(proc.pid), "/T", "/F"],
                stdout=subprocess.DEVNULL, stderr=subprocess.DEVNULL, creationflags=CREATE_NO_WINDOW,
            )
        else:
            os.killpg(proc.pid, signal.SIGKILL)
    except OSError:
        pass
    try:
        proc.kill()
    except OSError:
        pass


def kill_all_children():
    with running_lock:
        for proc in list(running):
            kill_tree(proc)


class Result:
    def __init__(self, code, text, timed_out):
        self.code = code
        self.text = text
        self.timed_out = timed_out

    @property
    def ok(self):
        return self.code == 0 and not self.timed_out


def run_child(args, timeout=None, log_path=None):
    """Runs a command, reads its output as UTF-8 (bad bytes replaced); kills it after `timeout` seconds."""
    args = [str(a) for a in args]
    if REAL_PACKAGE in args or ("shell" in args and any(REAL_IN_COMMAND.search(a) for a in args)):
        raise RuntimeError("refusing to run a command on the real app " + REAL_PACKAGE)
    try:
        # The check, the start and the registration are one step under the lock, so a child cannot
        # slip in between "Ctrl+C was pressed" and "all children are killed".
        with running_lock:
            if stopping.is_set() and threading.current_thread() is not threading.main_thread():
                return Result(130, "not started: the run was interrupted", False)
            proc = subprocess.Popen(
                args, stdin=subprocess.DEVNULL, stdout=subprocess.PIPE, stderr=subprocess.STDOUT, **popen_flags()
            )
            running.add(proc)
    except OSError as error:
        return Result(127, f"cannot start {args[0]}: {error}", False)
    chunks = []
    log = open(log_path, "w", encoding="utf-8", errors="replace") if log_path else None

    def read():
        for line in io.TextIOWrapper(proc.stdout, encoding="utf-8", errors="replace"):
            chunks.append(line)
            if log:
                log.write(line)
                log.flush()

    reader = threading.Thread(target=read, daemon=True)
    reader.start()
    timed_out = False
    try:
        proc.wait(timeout=timeout)
    except subprocess.TimeoutExpired:
        timed_out = True
        kill_tree(proc)
        proc.wait()
    except BaseException:
        kill_tree(proc)
        raise
    finally:
        reader.join(timeout=10)
        with running_lock:
            running.discard(proc)
        if log:
            log.close()
    return Result(proc.returncode, "".join(chunks), timed_out)


# ---------------------------------------------------------------------------------------------
# APK check: the package name inside the binary AndroidManifest.xml

def read_string_pool(data, start):
    _, header_size, _, count, _, flags, strings_start, _ = struct.unpack_from("<HHIIIIII", data, start)
    utf8 = bool(flags & 0x100)
    offsets = struct.unpack_from(f"<{count}I", data, start + header_size)
    result = []
    for offset in offsets:
        pos = start + strings_start + offset
        if utf8:
            for _ in range(2):  # length in characters, then in bytes; one or two bytes each
                pos += 2 if data[pos] & 0x80 else 1
            end = data.index(b"\0", pos)
            result.append(data[pos:end].decode("utf-8", "replace"))
        else:
            length = struct.unpack_from("<H", data, pos)[0]
            pos += 2
            if length & 0x8000:
                length = ((length & 0x7FFF) << 16) | struct.unpack_from("<H", data, pos)[0]
                pos += 2
            result.append(data[pos:pos + 2 * length].decode("utf-16-le", "replace"))
    return result


def manifest_package(apk_path):
    """The `package` attribute of <manifest> in the APK; ValueError when it cannot be read."""
    try:
        with zipfile.ZipFile(apk_path) as apk:
            data = apk.read("AndroidManifest.xml")
    except (zipfile.BadZipFile, KeyError, OSError) as error:
        raise ValueError(f"not an APK ({error})")
    if len(data) < 8 or struct.unpack_from("<H", data, 0)[0] != 0x0003:
        raise ValueError("AndroidManifest.xml is not in the binary format")
    strings = []
    pos = struct.unpack_from("<H", data, 2)[0]
    while pos + 8 <= len(data):
        chunk_type, _, size = struct.unpack_from("<HHI", data, pos)
        if size < 8:
            break
        if chunk_type == 0x0001:
            strings = read_string_pool(data, pos)
        elif chunk_type == 0x0102:
            _, name, attr_start, attr_size, attr_count = struct.unpack_from("<iiHHH", data, pos + 16)
            if strings[name] == "manifest":
                for i in range(attr_count):
                    at = pos + 16 + attr_start + i * attr_size
                    _, attr_name, raw, _, _, data_type, value = struct.unpack_from("<iiiHBBI", data, at)
                    if strings[attr_name] == "package":
                        return strings[raw] if raw >= 0 else strings[value]
                raise ValueError("the manifest has no package")
        pos += size
    raise ValueError("no <manifest> element found")


def check_apk(path, what):
    if not Path(path).is_file():
        raise Refusal(f"The {what} APK {path} does not exist.")
    try:
        package = manifest_package(path)
    except ValueError as error:
        raise Refusal(f"Cannot read the package of the {what} APK {path}: {error}.")
    if package != PACKAGE:
        raise Refusal(f"The {what} APK {path} is for {package}, not {PACKAGE}; nothing was touched.")


# ---------------------------------------------------------------------------------------------
# devices

class Device:
    def __init__(self, adb, serial):
        self.adb = adb
        self.serial = serial
        self.emulator = serial.startswith("emulator-")
        self.saved = {}
        self.locale = ""
        self.new_apk_installed = True
        self.maestro_before = None  # Maestro's own packages found at the start (real phone only)
        self.clock_moved = False
        self.auto_time_before = None
        self.size_changed = False
        self.restore_failures = []  # what could not be put back

    def run(self, *args, timeout=120):
        return run_child([self.adb, "-s", self.serial, *args], timeout=timeout)

    def shell(self, command, timeout=60):
        return self.run("shell", command, timeout=timeout)

    def get_setting(self, namespace, key):
        value = self.shell(f"settings get {namespace} {key}").text.strip()
        return None if value in ("", "null") else value

    def put_setting(self, namespace, key, value):
        if value is None:
            self.shell(f"settings delete {namespace} {key}")
        else:
            self.shell(f"settings put {namespace} {key} {value}")
        if key == "airplane_mode_on":
            self.shell("cmd connectivity airplane-mode " + ("enable" if value == "1" else "disable"))

    def snapshot(self):
        self.saved = {(ns, key): self.get_setting(ns, key) for ns, key in SETTINGS}

    def set_clock(self, moment):
        """Moves the clock of an EMULATOR and checks that it shows that date."""
        if not self.emulator:
            raise Refusal(f"{self.serial} is a real phone; its clock is never touched.")
        if not self.clock_moved:
            result = self.shell("settings get global auto_time")
            value = result.text.strip()
            if not result.ok or value not in ("0", "1", "null"):
                raise Refusal(f"auto_time of {self.serial} could not be read; the clock was not moved.")
            self.auto_time_before = None if value == "null" else value
            self.clock_moved = True
        result = self.shell(f"settings put global auto_time 0; su 0 date {clock_argument(moment)}")
        shown = self.shell("date +%Y-%m-%d").text.strip()
        if not result.ok or shown != moment.date().isoformat():
            raise Refusal(f"The clock of {self.serial} could not be set to {moment.date().isoformat()} "
                          f"(it shows {shown or 'nothing'}).")

    def wait_real_time(self, seconds):
        for attempt in range(int(seconds // 2) + 1):
            if attempt:
                pause(2)
            result = self.shell("date +%s")
            text = result.text.strip()
            if result.ok and text.isdigit() and abs(int(text) - time.time()) <= CLOCK_TOLERANCE:
                return True
        return False

    def restore_clock(self):
        """The real time and auto_time as before; verified, with a loud warning otherwise."""
        if not self.clock_moved or blocked():
            return
        self.put_setting("global", "auto_time", "1")
        if not self.wait_real_time(30):
            now = datetime.datetime.now(datetime.timezone.utc)
            self.shell(f"su 0 date -u {clock_argument(now)}")
        self.put_setting("global", "auto_time", self.auto_time_before)
        if self.wait_real_time(10) and self.get_setting("global", "auto_time") == self.auto_time_before:
            self.clock_moved = False
            self.restore_failures = [f for f in self.restore_failures if "CLOCK" not in f]
        else:
            self.fail_restore(f"THE CLOCK of {self.serial} is NOT restored: check `adb shell date` and run "
                              "`adb shell settings put global auto_time 1`")

    def set_size(self, size, density):
        if not self.emulator:
            raise Refusal(f"{self.serial} is a real phone; its screen size is never changed.")
        self.size_changed = True
        self.shell(f"wm size {size}; wm density {density}")
        if (f"Override size: {size}" not in self.shell("wm size").text
                or f"Override density: {density}" not in self.shell("wm density").text):
            raise Refusal(f"The screen of {self.serial} could not be set to {size}, density {density}.")

    def reset_size(self):
        if not self.size_changed or blocked():
            return
        self.shell("wm size reset; wm density reset")
        answers = [self.shell("wm size"), self.shell("wm density")]
        if all(a.ok and "Physical" in a.text and "Override" not in a.text for a in answers):
            self.size_changed = False
            self.restore_failures = [f for f in self.restore_failures if "SCREEN" not in f]
        else:
            self.fail_restore(f"THE SCREEN SIZE of {self.serial} is NOT reset: run "
                              "`adb shell wm size reset` and `adb shell wm density reset`")

    def fail_restore(self, message):
        say("!!! WARNING: " + message)
        if message not in self.restore_failures:
            self.restore_failures.append(message)

    def app_pids(self):
        result = self.shell(f"pidof {PACKAGE} || echo none")
        return parse_pids(result.text) if result.ok else None

    def restore(self):
        self.restore_clock()
        self.reset_size()
        for (ns, key), value in self.saved.items():
            if self.get_setting(ns, key) != value:
                self.put_setting(ns, key, value)

    def restore_flow_settings(self):
        """Airplane mode and rotation as they were at the start; a flow may have changed them."""
        for ns, key in FLOW_SETTINGS:
            if (ns, key) not in self.saved:
                continue
            if self.get_setting(ns, key) != self.saved[(ns, key)]:
                self.put_setting(ns, key, self.saved[(ns, key)])

    def device_time(self):
        """The device clock as 'MM-DD HH:MM:SS.000', or None when it cannot be read."""
        result = self.shell("date '+%m-%d %H:%M:%S.000'")
        text = result.text.strip()
        if not result.ok or not re.fullmatch(r"\d\d-\d\d \d\d:\d\d:\d\d\.\d+", text):
            return None
        return text

    def language(self):
        """The first language of the device: system_locales, else persist.sys.locale, else ro.product.locale."""
        locales = self.get_setting("system", "system_locales")
        for prop in ("persist.sys.locale", "ro.product.locale"):
            if locales:
                break
            locales = self.shell(f"getprop {prop}").text.strip() or None
        return (locales or "").split(",")[0].strip()

    def maestro_packages(self):
        """Maestro's driver packages installed now, or None when the list cannot be read."""
        result = self.shell("pm list packages dev.mobile.maestro")
        if not result.ok:
            return None
        found = {line.strip()[len("package:"):] for line in result.text.splitlines()
                 if line.strip().startswith("package:")}
        return found & set(MAESTRO_PACKAGES)

    def remove_maestro_packages(self):
        """A real phone only: removes the Maestro packages that were not there at the start."""
        if self.emulator or self.maestro_before is None:
            return
        now = self.maestro_packages()
        if now is None:
            raise RuntimeError("the package list could not be read")
        for package in MAESTRO_PACKAGES:
            if package in now and package not in self.maestro_before:
                result = self.run("uninstall", package)
                if not result.ok or "Success" not in result.text:
                    say(f"WARNING: {package} may still be on {self.serial}: uninstall failed ({last_line(result.text)})")

    def install(self, apk):
        result = self.run("install", "-r", "-t", "-d", apk, timeout=300)
        if not result.ok or "Success" not in result.text:
            raise Refusal(f"Installing {apk} on {self.serial} failed: {last_line(result.text)}")


def blocked():
    """After Ctrl+C only the main thread can still run commands."""
    return stopping.is_set() and threading.current_thread() is not threading.main_thread()


def last_line(text):
    lines = [line.strip() for line in text.splitlines() if line.strip()]
    return lines[-1] if lines else "no output"


def check_device(adb, serial):
    listing = run_child([adb, "devices"], timeout=30)
    if listing.code == 127:
        raise Refusal(f"Cannot run adb ({listing.text.strip()}).")
    state = None
    for line in listing.text.splitlines():
        parts = line.split()
        if len(parts) == 2 and parts[0] == serial:
            state = parts[1]
    if state is None:
        raise Refusal(f"Device {serial} is not connected.")
    if state == "unauthorized":
        raise Refusal(f"Device {serial} has not authorised this computer; accept the USB debugging prompt on it.")
    if state != "device":
        raise Refusal(f"Device {serial} is {state}, not ready.")
    device = Device(adb, serial)
    power = device.shell("dumpsys power").text
    wake = re.search(r"mWakefulness=(\w+)", power)
    if wake and wake.group(1) != "Awake":
        raise Refusal(f"Device {serial} is asleep; wake it up and unlock it.")
    windows = device.shell("dumpsys window").text
    if re.search(r"(mDreamingLockscreen|isKeyguardShowing|mKeyguardShowing|mShowingLockscreen)=true", windows):
        raise Refusal(f"Device {serial} is locked; unlock it first.")
    device.locale = device.language()
    if device.emulator and not device.locale.lower().replace("_", "-").split("-")[0] == "en":
        shown = device.locale or "unknown"
        raise Refusal(f"Emulator {serial} must be set to English (its language is {shown}); "
                      "the flows read the status bar in English.")
    return device


# ---------------------------------------------------------------------------------------------
# flows and groups

class Flow:
    def __init__(self, path):
        self.path = path
        self.name = path.stem
        self.tags = read_tags(path)
        groups = [SPECIAL_TAGS[t] for t in self.tags if t in SPECIAL_TAGS]
        self.group = groups[0] if groups else "core"


def read_tags(path):
    """Tags from the config part (before the first `---`) of a flow file; no YAML library needed."""
    tags, in_tags = [], False
    for line in path.read_text(encoding="utf-8").splitlines():
        if line.strip() == "---":
            break
        inline = re.match(r"\s*tags:\s*\[(.*)\]", line)
        if inline:
            tags += [t.strip().strip("'\"") for t in inline.group(1).split(",") if t.strip()]
        elif re.match(r"tags:\s*$", line):
            in_tags = True
        elif in_tags and re.match(r"\s+-\s+\S", line):
            tags.append(line.split("-", 1)[1].strip().strip("'\""))
        elif line.strip() and not line.lstrip().startswith("#"):
            in_tags = False
    return tags


def load_flows(only):
    flows = [Flow(p) for p in sorted(FLOWS.glob("*.yaml"))]
    if only:
        by_name = {f.name: f for f in flows}
        chosen = []
        for name in only:
            key = name[:-5] if name.endswith(".yaml") else name
            if key not in by_name:
                raise Refusal(f"There is no flow named {name}; known: {', '.join(sorted(by_name))}.")
            if by_name[key] not in chosen:  # a name given twice counts once
                chosen.append(by_name[key])
        flows = chosen
    return flows


class Unit:
    """One Maestro run (two for the update group) on a set of devices."""

    def __init__(self, name, group, flows, font_scale=None, size=None):
        self.name = name
        self.group = group
        self.flows = flows
        self.font_scale = font_scale
        self.size = size  # an entry of SIZES
        self.devices = []
        self.problems = []
        self.results = {}  # flow name -> dict
        self.seconds = 0.0

    def lines(self):
        """The report lines of the unit: (key in results, flow, name in the report)."""
        if self.group == "days":
            return [(f"{f.name}#{n}", f, f"{f.name} (day {n})")
                    for f in self.flows for n in range(1, len(DAYS) + 1)]
        return [(f.name, f, display_name(self, f)) for f in self.flows]

    def may_run(self, device, all_flag):
        if self.group == "days" or self.size:
            return device.emulator
        if self.group in ("offline", "font"):
            return device.emulator or all_flag
        return True


def plan_units(flows, args, devices):
    """The units that will run and notes about what is skipped."""
    notes = []
    units = []
    by_group = {g: [f for f in flows if f.group == g] for g in GROUPS}
    emulators = [d for d in devices if d.emulator]
    if by_group["core"]:
        units.append(Unit("core", "core", by_group["core"]))
    if by_group["repeat"]:
        units.append(Unit("repeat", "repeat", by_group["repeat"]))
    if by_group["consent"]:
        units.append(Unit("consent", "consent", by_group["consent"]))
    killed = sorted(by_group["killed"], key=lambda f: f.name)
    if killed:
        if tuple(f.name for f in killed) != KILLED_FLOWS:
            raise Refusal(f"The flows {', '.join(KILLED_FLOWS)} only run together.")
        units.append(Unit("killed", "killed", killed))
    for group in ("offline", "font"):
        if not by_group[group]:
            continue
        sized = [f for f in by_group[group] if f.name == SIZE_FLOW]
        if not (emulators or args.all):
            notes.append(f"skipped {group}: it runs on emulators, or on a phone with --all")
        elif group == "offline":
            units.append(Unit("offline", group, by_group[group]))
        else:
            units += [Unit(f"font-{scale}", group, by_group[group], scale) for scale in FONT_SCALES]
        if sized and emulators:
            units += [Unit(f"size-{size[0]}", group, sized, size=size) for size in SIZES]
        elif sized:
            notes.append("skipped screen sizes: they run on emulators only")
    update = by_group["update"]
    if update:
        names = {f.name for f in update}
        if args.old_apk is None:
            if args.only:
                raise Refusal("The update flows need --old-apk.")
            notes.append("skipped update: it needs --old-apk")
        elif len(names) != 2:
            raise Refusal("The update flows 10_update_before and 11_update_after only run together.")
        else:
            units.append(Unit("update", "update", sorted(update, key=lambda f: f.name)))
    # last: the log of a device keeps the times of the moved clock
    if by_group["days"]:
        if emulators:
            units.append(Unit("days", "days", by_group["days"]))
        elif args.only:
            raise Refusal("15_next_days moves the clock, so it runs on emulators only.")
        else:
            notes.append("skipped days: it moves the clock, so it runs on emulators only")
    return units, notes


def assign_devices(units, devices, all_flag):
    """Core runs on every device (sharded); other units are spread over the devices that may run them."""
    others = [u for u in units if u.group != "core"]
    queues = {d.serial: [] for d in devices}
    for index, unit in enumerate(others):
        eligible = [d for d in devices if unit.may_run(d, all_flag)]
        if not eligible:
            unit.problems.append("no device may run this group")
            continue
        # the least loaded device, so that the devices work side by side
        target = min(eligible, key=lambda d: len(queues[d.serial]))
        unit.devices = [target]
        queues[target.serial].append(unit)
    return queues


# ---------------------------------------------------------------------------------------------
# Maestro output

def parse_junit(path, exit_code):
    """{flow name: {"ok": bool, "message": str, "seconds": float}} from Maestro's JUnit file.
    A testcase without a status passed only when it has no failure, error or skipped child and
    Maestro itself exited with 0."""
    found = {}
    try:
        root = ET.parse(path).getroot()
    except (ET.ParseError, OSError):
        return None
    for case in root.iter("testcase"):
        names = {case.get(k) for k in ("id", "name", "classname") if case.get(k)}
        status = (case.get("status") or "").upper()
        message = ""
        ok = status in ("SUCCESS", "PASSED") or (status == "" and exit_code == 0)
        for tag in ("failure", "error", "skipped"):
            for child in case.findall(tag):
                ok = False
                message = (child.get("message") or child.text or tag).strip() or tag
        if not ok and not message:
            message = f"status {status}" if status else f"no status in the JUnit file and Maestro exited with code {exit_code}"
        try:
            seconds = float(case.get("time") or 0)
        except ValueError:
            seconds = 0.0
        for name in names:
            name = name[:-5] if name.endswith(".yaml") else name
            old = found.get(name)
            if old and not old["ok"]:
                continue
            found[name] = {"ok": ok, "message": message, "seconds": seconds}
    return found


def log_reason(log_path, shard):
    """The real reason of a failed flow from its maestro.log: the step that failed (the `... FAILED`
    line right before the last `CommandFailed:` line) + ": " + the text of `CommandFailed:`. Lines of
    another shard (`[shard N]`) are ignored. None when the log has no such group."""
    try:
        lines = log_path.read_text(encoding="utf-8", errors="replace").splitlines()
    except OSError:
        return None
    mine = []
    for line in lines:
        marked = re.search(r"\[shard (\d+)\]", line)
        if marked and marked.group(1) != shard:
            continue
        mine.append(line)
    for i in range(len(mine) - 1, -1, -1):
        failed = re.search(r"CommandFailed:\s*(.*)$", mine[i])
        if not failed:
            continue
        reason = re.sub(r"^(\[shard \d+\]\s*)?(Error:\s*)?", "", failed.group(1).strip())
        for j in range(i - 1, -1, -1):
            step = re.search(r"onCommandFinished:\s*(.*?)\s+FAILED\s*$", mine[j])
            if step:
                text = re.sub(r"^\[shard \d+\]\s*", "", step.group(1)).strip()
                return " ".join(f"{text}: {reason}".split())
        return None
    return None


def log_reasons(flow, out_dir):
    """The reason from the maestro.log of a flow's own folder (`<flow>[-shard-N]/logs/maestro.log`), or None."""
    names = {p.stem for p in FLOWS.glob("*.yaml")} | {flow.name}
    for log in sorted(out_dir.rglob("maestro.log"), reverse=True):
        folder = log.parent.parent.name
        if flow_folder_owner(folder, names) != flow.name:
            continue
        shard = re.search(r"-shard-(\d+)$", folder)
        reason = log_reason(log, shard.group(1) if shard else None)
        if reason:
            return reason
    return None


def flow_folder_owner(folder, names):
    """The flow a folder name belongs to: the flow name itself or `<flow>-shard-N`; else None."""
    for name in names:
        if folder == name or folder.startswith(name + "-shard-"):
            return name
    return None


def screenshots_for(flow, out_dir, root):
    """Screenshots of one flow. A picture inside a folder of a flow (any parent folder, e.g.
    `<flow>[-shard-N]/screenshots/step-1.png`) belongs to that flow only. Otherwise: named with the
    flow's number (04_results), carrying its name (Maestro's failure shots), or without any number
    (the shared "ad" shot), which belongs to every flow."""
    prefix = flow.name.split("_", 1)[0] + "_"
    names = {p.stem for p in FLOWS.glob("*.yaml")} | {flow.name}
    shots = []
    for png in sorted(out_dir.rglob("*.png")):
        owners = {flow_folder_owner(part, names) for part in png.relative_to(out_dir).parts[:-1]} - {None}
        if owners:
            mine = flow.name in owners
        else:
            numbered = re.match(r"\d\d_", png.stem)
            mine = png.stem.startswith(prefix) or flow.name in png.name \
                or (not numbered and "screenshot" not in png.stem)
        if mine:
            shots.append(png.relative_to(root).as_posix())
    return shots


def maestro_command(args, unit_dir, devices, flows_arg, tags=(), exclude=(), env=None, shard=False):
    command = [args.maestro, "test", "--device", ",".join(d.serial for d in devices),
               "--format", "junit", "--output", unit_dir / "junit.xml",
               "--test-output-dir", unit_dir / "output", "--debug-output", unit_dir / "debug"]
    if shard and len(devices) > 1:
        command += ["--shard-split", len(devices)]
    if tags:
        command += ["--include-tags", ",".join(tags)]
    if exclude:
        command += ["--exclude-tags", ",".join(exclude)]
    for key, value in (env or {}).items():
        command += ["-e", f"{key}={value}"]
    return command + list(flows_arg)


def judge(unit, expected, run, junit_path):
    """Fills unit.results for the `expected` flows from one Maestro run; unit-wide faults go to unit.problems."""
    parsed = parse_junit(junit_path, run.code)
    for flow in expected:
        entry = parsed.get(flow.name) if parsed is not None else None
        if parsed is None:
            message = "Maestro wrote no readable JUnit file"
        elif entry is None:
            message = "the flow is missing from the JUnit file"
        else:
            message = entry["message"]
            if not entry["ok"]:
                try:
                    message = log_reasons(flow, junit_path.parent) or message
                except OSError:
                    pass
        unit.results[flow.name] = {
            "name": flow.name, "unit": unit.name, "passed": bool(entry and entry["ok"]),
            "message": message, "seconds": entry["seconds"] if entry else 0.0,
        }
    if run.timed_out:
        unit.problems.append("the group ran into its time limit and was stopped")
    elif run.code != 0 and all(unit.results[f.name]["passed"] for f in expected):
        tail = " | ".join(run.text.strip().splitlines()[-3:])
        unit.problems.append(f"Maestro exited with code {run.code} although every flow passed: {tail}")


def crash_lines(device, since):
    """Crashes and ANRs of the debug app on the device since the time `since` (device clock).
    Never fails open: when the clock or the log cannot be read, that is a problem too."""
    if since is None:
        return [f"{device.serial}: the clock of the device could not be read, so crashes could not be checked."]
    problems = []
    crash = device.shell(f"logcat -b crash -v threadtime -d -t '{since}'", timeout=120)
    events = device.shell(f"logcat -b events -v threadtime -d -t '{since}' am_anr:I '*:S'", timeout=120)
    for name, result in (("crash", crash), ("events", events)):
        if not result.ok:
            why = "it timed out" if result.timed_out else last_line(result.text)
            problems.append(f"{device.serial}: the {name} log could not be read ({why}), so crashes could not be checked.")
    blocks = {}
    for line in crash.text.splitlines() if crash.ok else []:
        match = re.match(r"\d\d-\d\d \d\d:\d\d:\d\d\.\d+\s+(\d+)\s+\d+\s+[A-Z]\s", line)
        if match:
            blocks.setdefault(match.group(1), []).append(line)
    for lines in blocks.values():
        if any(PACKAGE in line for line in lines):
            problems.append(f"{device.serial}: crash of {PACKAGE}:\n    " + "\n    ".join(lines[:12]))
    for line in events.text.splitlines() if events.ok else []:
        if "am_anr" in line and PACKAGE in line:
            problems.append(f"{device.serial}: {PACKAGE} not responding: {line.strip()}")
    return problems


def read_values(run, out_dir, line, shot):
    """Numbers a flow reports to this script: a line in the output, else a screenshot name."""
    texts = [run.text]
    for log in out_dir.rglob("maestro.log"):
        texts.append(log.read_text(encoding="utf-8", errors="replace"))
    for text in texts:
        match = line.search(text)
        if match:
            return match.groups()
    for png in out_dir.rglob("*.png"):
        match = shot.search(png.name)
        if match:
            return match.groups()
    return None


# ---------------------------------------------------------------------------------------------
# running a unit

def run_unit(unit, args, out_root, stop):
    started = time.time()
    unit_dir = out_root / unit.name
    unit_dir.mkdir(parents=True, exist_ok=True)
    limit = args.group_timeout * 60
    deadline = time.monotonic() + limit  # one limit for the whole group
    say(f"== {unit.name}: {len(unit.flows)} flow(s) on {', '.join(d.serial for d in unit.devices)}")
    since = {d.serial: d.device_time() for d in unit.devices}
    try:
        if unit.font_scale:
            for d in unit.devices:
                d.put_setting("system", "font_scale", unit.font_scale)
                if not same_number(d.get_setting("system", "font_scale"), unit.font_scale):
                    raise Refusal(f"The text size of {d.serial} could not be set to {unit.font_scale} "
                                  f"(it reads {d.get_setting('system', 'font_scale')}).")
        if unit.size:
            for d in unit.devices:
                d.set_size(unit.size[2], unit.size[3])
        if unit.group == "update":
            run_update(unit, args, unit_dir, deadline)
        elif unit.group == "killed":
            run_killed(unit, args, unit_dir, deadline)
        elif unit.group == "days":
            run_days(unit, args, unit_dir, deadline)
        else:
            if args.only or unit.size:
                target = [f.path for f in unit.flows]
                run = run_child(maestro_command(args, unit_dir, unit.devices, target, shard=True),
                                timeout=remaining(deadline), log_path=unit_dir / "console.log")
            elif unit.group == "core":
                run = run_child(maestro_command(args, unit_dir, unit.devices, [HERE],
                                                exclude=sorted(SPECIAL_TAGS), shard=True),
                                timeout=remaining(deadline), log_path=unit_dir / "console.log")
            else:
                run = run_child(maestro_command(args, unit_dir, unit.devices, [HERE], tags=[unit.group]),
                                timeout=remaining(deadline), log_path=unit_dir / "console.log")
            judge(unit, unit.flows, run, unit_dir / "junit.xml")
            if unit.group == "repeat":
                # now, before the next unit clears the data
                values = read_values(run, unit_dir, THIRD_LINE, THIRD_SHOT)
                check_repeat(unit, unit.devices[0], since[unit.devices[0].serial],
                             int(values[0]) if values else None)
            if unit.group in AD_VERDICTS:
                check_ads(unit, unit.devices[0], since[unit.devices[0].serial])
    finally:
        for d in unit.devices:
            if unit.size:
                d.reset_size()
            if unit.font_scale:
                original = d.saved.get(("system", "font_scale"))
                d.put_setting("system", "font_scale", original)
            d.restore_flow_settings()  # the next group must not inherit airplane mode or rotation
    if unit.group != "days":  # days looks for crashes day by day, while the clock is moved
        for d in unit.devices:
            unit.problems += crash_lines(d, since[d.serial])
        if unit.problems:
            fail_passed(unit, "; ".join(p.splitlines()[0] for p in unit.problems))
    for key, flow, _ in unit.lines():
        folder = unit_dir / f"day{key.split('#')[1]}" if unit.group == "days" else unit_dir
        unit.results[key]["screenshots"] = screenshots_for(flow, folder, out_root)
    unit.seconds = time.time() - started


def fail_passed(unit, message):
    """A fault of the whole unit: no line of it counts as passed."""
    for key, _, name in unit.lines():
        result = unit.results.setdefault(key, {"name": name, "unit": unit.name, "passed": False,
                                               "message": "", "seconds": 0.0})
        if result["passed"]:
            result["passed"] = False
            result["message"] = message


def line_result(unit, name, message):
    return {"name": name, "unit": unit.name, "passed": False, "message": message, "seconds": 0.0}


def check_repeat(unit, device, since, third_ms):
    """Flow 13: what the app stored (and logged) about the rating request and the answered questions."""
    def read(path):
        result = device.run("shell", "run-as", PACKAGE, "cat", path)
        return result.text if result.ok else None

    rating, answered = read(RATING_PREFS), read(QUIZ_PREFS)
    warnings = 0
    if since is not None:
        log = device.shell(f"logcat -v threadtime -d -t '{since}' RatingPrompt:W '*:S'", timeout=120)
        if log.ok:
            warnings = rating_warnings(log.text, since, device.device_time())
    faults = [message for ok, message in (rating_verdict(rating, warnings, third_ms), answered_verdict(answered))
              if not ok]
    result = unit.results.get("13_three_tests")
    if faults and result:
        result["passed"] = False
        result["message"] = "; ".join(m for m in [result["message"], *faults] if m)


def check_ads(unit, device, since):
    """Flows 19 and 08: what the app logged about consent and ads since the start of the group."""
    log_text = None
    if since is not None:
        log = device.shell(f"logcat -v threadtime -d -t '{since}' AdConsent:D ComposeQuizActivity:D Ads:V '*:S'",
                           timeout=120)
        if log.ok:
            log_text = log.text
    ok, message = AD_VERDICTS[unit.group](log_text, since, device.device_time())
    if ok:
        return
    for result in unit.results.values():
        result["passed"] = False
        result["message"] = "; ".join(m for m in (result["message"], message) if m)


def kill_app(device):
    """Kills the process of the debug app in the background, as Android would. None, or why it failed."""
    pause(3)  # after the Home key the app needs a moment in the background
    pids = device.app_pids()
    if pids is None:
        return "the app was not killed: its process id could not be read"
    if not pids:
        return "the app was not running after the Home key, so nothing was killed"
    for pid in pids:
        device.run("shell", "run-as", PACKAGE, "kill", "-9", pid)
    for _ in range(10):
        pause(1)
        now = device.app_pids()
        if now is not None and not set(now) & set(pids):
            return None
    return f"the app process {' '.join(pids)} could not be killed"


def run_killed(unit, args, unit_dir, deadline):
    """Flows 16, 17, 18 with a kill of the app process after 16 and after 17."""
    device = unit.devices[0]
    env = {}
    broken = None
    for flow in unit.flows:
        if broken is None and time.monotonic() >= deadline:
            unit.problems.append("the group ran into its time limit and was stopped")
            broken = "the time limit of the group was used up"
        if broken:
            unit.results[flow.name] = line_result(unit, flow.name, "not run: " + broken)
            continue
        folder = unit_dir / flow.name
        folder.mkdir(exist_ok=True)
        run = run_child(maestro_command(args, folder, [device], [flow.path], env=env),
                        timeout=remaining(deadline), log_path=folder / "console.log")
        judge(unit, [flow], run, folder / "junit.xml")
        result = unit.results[flow.name]
        if not result["passed"]:
            broken = f"{flow.name} failed"
            continue
        error = None
        if flow.name == "17_killed_after":
            values = read_values(run, folder, KILLED_LINE, KILLED_SHOT)
            if values is None:
                error = "no ZNAM_KILLED line (XP) in the output of flow 17"
            else:
                env = {"XP": values[0]}
        if error is None and flow.name != KILLED_FLOWS[-1]:
            error = kill_app(device)
        if error:
            result.update(passed=False, message=error)
            broken = error


def run_day(unit, args, unit_dir, deadline, number, xp_before):
    """One day of flow 15: (the result line of that day, the XP Home showed at its end or None)."""
    device, flow = unit.devices[0], unit.flows[0]
    name = f"{flow.name} (day {number})"
    moment, streak = DAYS[number - 1]
    if time.monotonic() >= deadline:
        unit.problems.append("the group ran into its time limit and was stopped")
        return line_result(unit, name, "not run: the time limit of the group was used up"), None
    try:
        device.set_clock(moment)
    except Refusal as error:
        unit.problems.append(f"day {number}: {error}")
        return line_result(unit, name, str(error)), None
    since = device.device_time()
    folder = unit_dir / f"day{number}"
    folder.mkdir(exist_ok=True)
    env = {"DAY": number, "CHALLENGE": as_selector(expected_challenge(moment.date())[1]), "STREAK": streak,
           "XP_BEFORE": xp_before}
    run = run_child(maestro_command(args, folder, [device], [flow.path], env=env),
                    timeout=remaining(deadline), log_path=folder / "console.log")
    before = len(unit.problems)
    judge(unit, [flow], run, folder / "junit.xml")
    result = unit.results.pop(flow.name)
    unit.problems += crash_lines(device, since)
    faults = unit.problems[before:]
    if faults and result["passed"]:
        result.update(passed=False, message="; ".join(p.splitlines()[0] for p in faults))
    result["name"] = name
    values = read_values(run, folder, DAY_LINE, DAY_SHOT)
    return result, int(values[0]) if values else None


def run_days(unit, args, unit_dir, deadline):
    """Flow 15 on four days of a moved clock; the data is kept from day to day."""
    broken = None
    xp = 0
    try:
        for key, _, name in unit.lines():
            number = int(key.split("#")[1])
            if broken:
                unit.results[key] = line_result(unit, name, "not run: " + broken)
                continue
            unit.results[key], xp = run_day(unit, args, unit_dir, deadline, number, xp)
            if not unit.results[key]["passed"]:
                broken = f"day {number} failed"
            elif xp is None:
                broken = f"day {number} reported no XP (ZNAM_DAY), so the XP kept overnight cannot be checked"
    finally:
        unit.devices[0].restore_clock()


def remaining(deadline):
    """Seconds left of the group's time limit (never zero, so a timeout stays a timeout)."""
    return max(deadline - time.monotonic(), 1.0)


def same_number(value, wanted):
    try:
        return value is not None and float(value) == float(wanted)
    except ValueError:
        return False


def run_update(unit, args, unit_dir, deadline):
    """Old version -> flow 10 -> new version installed over it -> flow 11 with the values of flow 10."""
    device = unit.devices[0]
    before = next(f for f in unit.flows if f.name == "10_update_before")
    after = next(f for f in unit.flows if f.name == "11_update_after")

    def not_run(reason):
        unit.results[after.name] = {"name": after.name, "unit": unit.name, "passed": False,
                                    "seconds": 0.0, "message": "not run: " + reason}

    device.new_apk_installed = False
    device.run("uninstall", PACKAGE)
    device.install(args.old_apk)
    (unit_dir / "before").mkdir(exist_ok=True)
    first = run_child(maestro_command(args, unit_dir / "before", [device], [before.path]),
                      timeout=remaining(deadline), log_path=unit_dir / "before" / "console.log")
    judge(unit, [before], first, unit_dir / "before" / "junit.xml")
    values = read_values(first, unit_dir / "before", UPDATE_LINE, UPDATE_SHOT)
    device.install(args.apk)  # install -r: over the old version, data kept
    device.new_apk_installed = True
    if not unit.results[before.name]["passed"]:
        return not_run("flow 10 failed")
    if values is None:
        unit.results[before.name].update(
            passed=False, message="no ZNAM_UPDATE line (score, XP, level) in the output of flow 10")
        return not_run("the values of flow 10 are missing")
    env = dict(zip(("SCORE", "XP", "LEVEL"), values))
    say(f"update: the old version showed score {env['SCORE']}, XP {env['XP']}, level {env['LEVEL']}")
    if time.monotonic() >= deadline:
        unit.problems.append("the group ran into its time limit and was stopped")
        return not_run("the time limit of the group was used up")
    (unit_dir / "after").mkdir(exist_ok=True)
    second = run_child(maestro_command(args, unit_dir / "after", [device], [after.path], env=env),
                       timeout=remaining(deadline), log_path=unit_dir / "after" / "console.log")
    judge(unit, [after], second, unit_dir / "after" / "junit.xml")


def display_name(unit, flow):
    if unit.size:
        return f"{flow.name} ({unit.size[1]})"
    return f"{flow.name} (text size {unit.font_scale})" if unit.font_scale else flow.name


def run_queue(queue, args, out_root, stop):
    for unit in queue:
        if stop.is_set():
            return
        try:
            run_unit(unit, args, out_root, stop)
        except Refusal as error:
            broken_unit(unit, str(error))
        except Exception as error:  # a broken unit must not hide the others
            broken_unit(unit, f"internal error: {error!r}")


def broken_unit(unit, message):
    unit.problems.append(message)
    # a finished day has had its own checks; any other line passed so far was not fully checked
    if unit.group != "days":
        fail_passed(unit, message)
    fail_all(unit, message)


def fail_all(unit, message):
    for key, _, name in unit.lines():
        unit.results.setdefault(key, dict(line_result(unit, name, message), screenshots=[]))


# ---------------------------------------------------------------------------------------------
# reports

def write_reports(out_root, units, notes, started, finished, failures=()):
    rows = []
    for unit in units:
        rows += [dict(unit.results[key], name=name) for key, _, name in unit.lines() if key in unit.results]
    rows.sort(key=lambda r: r["name"])
    passed = sum(1 for r in rows if r["passed"])
    summary = {
        "started": started.isoformat(timespec="seconds"),
        "finished": finished.isoformat(timespec="seconds"),
        "passed": passed, "total": len(rows), "ok": bool(rows) and passed == len(rows) and not failures,
        "notes": notes,
        "problems": [p for u in units for p in u.problems] + list(failures),
        "flows": [{"name": r["name"], "result": "passed" if r["passed"] else "failed",
                   "seconds": round(r["seconds"], 1), "message": r["message"], "unit": r["unit"],
                   "screenshots": r.get("screenshots", [])} for r in rows],
    }
    (out_root / "summary.json").write_text(json.dumps(summary, indent=2, ensure_ascii=False), encoding="utf-8")

    esc = html.escape
    body = []
    for r in summary["flows"]:
        shots = "".join(f'<a href="{esc(s)}"><img src="{esc(s)}" height="160" alt="{esc(s)}"></a> ' for s in r["screenshots"])
        body.append(
            f'<tr class="{r["result"]}"><td>{esc(r["name"])}</td><td>{r["result"]}</td><td>{r["seconds"]}</td>'
            f'<td><pre>{esc(r["message"])}</pre></td><td>{shots}</td></tr>'
        )
    extra = "".join(f"<li><pre>{esc(p)}</pre></li>" for p in summary["problems"])
    extra += "".join(f"<li>{esc(n)}</li>" for n in notes)
    verdict = f'PASSED {passed} of {len(rows)}' if summary["ok"] else f'FAILED {len(rows) - passed} of {len(rows)}'
    page = (
        '<!doctype html><html><head><meta charset="utf-8"><title>Maestro report</title><style>'
        'body{font:14px sans-serif;margin:20px}table{border-collapse:collapse}td,th{border:1px solid #bbb;'
        'padding:4px 8px;vertical-align:top}tr.passed td:nth-child(2){color:#080}tr.failed td:nth-child(2){color:#b00;'
        'font-weight:bold}pre{margin:0;white-space:pre-wrap}</style></head><body>'
        f'<h1>{esc(verdict)}</h1><p>{esc(summary["started"])} - {esc(summary["finished"])}</p>'
        '<table><tr><th>Flow</th><th>Result</th><th>Seconds</th><th>Failing step</th><th>Screenshots</th></tr>'
        + "".join(body) + "</table>" + (f"<h2>Problems and notes</h2><ul>{extra}</ul>" if extra else "")
        + "</body></html>"
    )
    (out_root / "report.html").write_text(page, encoding="utf-8")
    return summary


# ---------------------------------------------------------------------------------------------
# main

def parse_args(argv):
    parser = argparse.ArgumentParser(description="Runs the Maestro UI tests of com.znam.app.debug.")
    parser.add_argument("--apk", required=True, help="the new debug APK")
    parser.add_argument("--device", action="append", required=True, help="adb serial; give it twice for two devices")
    parser.add_argument("--old-apk", help="the previous debug APK; switches the update group on")
    parser.add_argument("--maestro", default=shutil.which("maestro") or "maestro")
    parser.add_argument("--adb", default=shutil.which("adb") or "adb")
    parser.add_argument("--out", help="output directory (default: maestro-out/<date time> in the current folder)")
    parser.add_argument("--only", nargs="+", help="run only these flows, e.g. 04_perfect_quiz")
    parser.add_argument("--all", action="store_true", help="also run the offline and font (text size) groups on a real phone")
    parser.add_argument("--group-timeout", type=float, default=25, help="minutes per group (default 25)")
    return parser.parse_args(argv)


def preflight(args):
    check_apk(args.apk, "new")
    if args.old_apk:
        check_apk(args.old_apk, "old")
    devices = []
    for serial in dict.fromkeys(args.device):
        devices.append(check_device(args.adb, serial))
    answers = run_child([sys.executable, HERE / "tools" / "make_answers.py", "--check"], timeout=120)
    if not answers.ok:
        raise Refusal("js/answers.js is out of date or cannot be checked: run python tools/make_answers.py. "
                      + last_line(answers.text))
    return devices


def main(argv=None):
    use_utf8_output()
    args = parse_args(argv)
    out_root = Path(args.out) if args.out else Path("maestro-out") / datetime.datetime.now().strftime("%Y%m%d-%H%M%S")
    try:
        # The values of flow 10 are read from the output folder: only from the run just made.
        if out_root.exists() and (not out_root.is_dir() or any(out_root.iterdir())):
            raise Refusal(f"The output folder {out_root} already exists and is not empty; "
                          "give a new folder or an empty one with --out.")
        flows = load_flows(args.only)
        devices = preflight(args)
        units, notes = plan_units(flows, args, devices)
        for d in devices:
            if not d.emulator:
                notes.append(f"{d.serial} is a real phone; its language is {d.locale or 'unknown'}. "
                             "On a Bulgarian phone the language checks prove nothing.")
    except Refusal as error:
        print(error, file=sys.stderr)
        return 2
    out_root.mkdir(parents=True, exist_ok=True)
    started = datetime.datetime.now()
    stop = stopping

    def on_terminate(*_):
        raise KeyboardInterrupt()

    if hasattr(signal, "SIGTERM"):
        signal.signal(signal.SIGTERM, on_terminate)
    interrupted = False
    setup_error = None
    try:
        for d in devices:
            d.snapshot()
            if not d.emulator:
                d.maestro_before = d.maestro_packages()
                if d.maestro_before is None:
                    say(f"WARNING: could not read the package list of {d.serial}; "
                        f"{' and '.join(MAESTRO_PACKAGES)} may still be on the phone after the run")
        for d in devices:
            if d.emulator:
                d.put_setting("global", "hide_error_dialogs", "1")  # an ANR dialog would cover the app
            d.install(args.apk)
        core = [u for u in units if u.group == "core"]
        for unit in core:
            unit.devices = list(devices)
            run_queue([unit], args, out_root, stop)
        queues = assign_devices(units, devices, args.all)
        threads = [threading.Thread(target=run_queue, args=(q, args, out_root, stop), daemon=True)
                   for q in queues.values() if q]
        for t in threads:
            t.start()
        while any(t.is_alive() for t in threads):
            for t in threads:
                t.join(timeout=0.5)
    except Refusal as error:
        setup_error = str(error)
    except KeyboardInterrupt:
        interrupted = True
        with running_lock:
            stopping.set()
        kill_all_children()
    finally:
        with running_lock:
            stopping.set()  # no worker thread may start a command while things are put back
        # a second Ctrl+C must not leave a device with a wrong clock or screen
        signal.signal(signal.SIGINT, signal.SIG_IGN)
        if hasattr(signal, "SIGTERM"):
            signal.signal(signal.SIGTERM, signal.SIG_IGN)
        kill_all_children()
        for d in devices:
            try:
                d.restore_clock()  # first: everything else can wait
                d.reset_size()
            except Exception as error:
                d.fail_restore(f"THE CLOCK or SCREEN SIZE of {d.serial} may not be restored: {error}")
            try:
                if not d.new_apk_installed:
                    d.install(args.apk)
                    d.new_apk_installed = True
            except Refusal as error:
                say(f"WARNING: could not put the new version back on {d.serial}: {error}")
            try:
                d.restore()
            except Exception as error:
                say(f"WARNING: could not restore the settings of {d.serial}: {error}")
            try:
                d.remove_maestro_packages()
            except Exception as error:
                say(f"WARNING: could not remove Maestro's packages from {d.serial}: {error}")
    for unit in units:
        fail_all(unit, setup_error or ("interrupted" if interrupted else "the flow did not run"))
    summary = write_reports(out_root, units, notes + ([setup_error] if setup_error else []),
                            started, datetime.datetime.now(),
                            failures=[f for d in devices for f in d.restore_failures])
    for r in summary["flows"]:
        say(f"{'PASS' if r['result'] == 'passed' else 'FAIL'}  {r['name']}  {r['seconds']}s"
            + (f"  - {r['message'].splitlines()[0]}" if r["message"] else ""))
    for problem in summary["problems"] + notes + ([setup_error] if setup_error else []):
        say(problem)
    total, passed = summary["total"], summary["passed"]
    say(f"report: {out_root / 'report.html'}")
    say(f"PASSED {passed} of {total}" if summary["ok"] else f"FAILED {total - passed} of {total}")
    return 0 if summary["ok"] and not interrupted else 1


if __name__ == "__main__":
    sys.exit(main())
