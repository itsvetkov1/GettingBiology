#!/usr/bin/env python3
"""Builds js/answers.js: for every question of the four databases, the letter of the right answer.

    python tools/make_answers.py            write js/answers.js
    python tools/make_answers.py --check    write nothing; exit 1 when the file is not up to date

The flows look a question up by the text they read from the screen, so the key is normalised the
same way in the flows (js/lookup.js): whitespace runs become one space, U+2011 becomes "-".
"""
import argparse
import json
import re
import sqlite3
import sys
from pathlib import Path

MAESTRO_DIR = Path(__file__).resolve().parent.parent
ASSETS = MAESTRO_DIR.parent / "app" / "src" / "main" / "assets"
TARGET = MAESTRO_DIR / "js" / "answers.js"
DATABASES = ["class8.db", "class9.db", "class10.db", "db_entrance_exam.db"]
# А Б В Г Д Е, built from code points so the file does not depend on how it was saved
LETTERS = "".join(chr(c) for c in (0x0410, 0x0411, 0x0412, 0x0413, 0x0414, 0x0415))
NON_BREAKING_HYPHEN = chr(0x2011)


class DataError(Exception):
    pass


def normalise(text):
    return re.sub(r"\s+", " ", text.replace(NON_BREAKING_HYPHEN, "-")).strip()


def parsed_options(options):
    """Same as Question.getParsedOptions: split on ';', make a whitespace run one space, drop a space
    before a comma, trim, drop empties and repeats."""
    result = []
    for part in options.split(";"):
        part = re.sub(r"\s+", " ", part).replace(" ,", ",").strip()
        if part and part not in result:
            result.append(part)
    return result


def right_letter(db, row_id, options, correct):
    wanted = correct.strip().lower()
    for index, option in enumerate(options):
        if option.lower() == wanted:
            if index >= len(LETTERS):
                raise DataError(f"{db} question id {row_id}: more than {len(LETTERS)} options")
            return LETTERS[index]
    raise DataError(f"{db} question id {row_id}: no option equals the right answer {correct!r}")


def read_database(name):
    path = ASSETS / name
    if not path.is_file():
        raise DataError(f"database not found: {path}")
    connection = sqlite3.connect(f"{path.as_uri()}?mode=ro", uri=True)
    try:
        rows = connection.execute(
            "SELECT id, questionText, options, correctAnswer FROM questions ORDER BY id"
        ).fetchall()
    except sqlite3.Error as error:
        raise DataError(f"{name}: cannot read table questions: {error}")
    finally:
        connection.close()

    answers = {}
    for row_id, text, options, correct in rows:
        key = normalise(text)
        letter = right_letter(name, row_id, parsed_options(options), correct)
        if answers.setdefault(key, letter) != letter:
            raise DataError(
                f"{name}: the question {key!r} appears twice with different right letters "
                f"({answers[key]} and {letter}); the flows could not tell them apart"
            )
    return answers


def render():
    answers = {name: read_database(name) for name in DATABASES}
    lines = []
    for db in sorted(answers):
        entries = ",\n".join(
            f"{json.dumps(question, ensure_ascii=False)}: {json.dumps(letter, ensure_ascii=False)}"
            for question, letter in sorted(answers[db].items())
        )
        lines.append(f"{json.dumps(db)}: {{\n{entries}\n}}")
    text = "output.answers = {\n" + ",\n".join(lines) + "\n};\n"
    # raw U+2028/2029 end a line inside a JavaScript string
    text = text.replace(chr(0x2028), chr(92) + "u2028").replace(chr(0x2029), chr(92) + "u2029")
    return text.encode("utf-8")


def use_utf8_output():
    """Standard output and error are UTF-8 with replacement, whatever the console or a redirect uses."""
    for stream in (sys.stdout, sys.stderr):
        reconfigure = getattr(stream, "reconfigure", None)
        if reconfigure is not None:
            try:
                reconfigure(encoding="utf-8", errors="replace")
            except (OSError, ValueError):
                pass


def unix_lines(data):
    """Line endings normalised: a Windows checkout may have CRLF."""
    return data.replace(b"\r\n", b"\n").replace(b"\r", b"\n")


def main():
    use_utf8_output()
    parser = argparse.ArgumentParser(description=__doc__.split("\n")[0])
    parser.add_argument("--check", action="store_true", help="write nothing; exit 1 if answers.js is out of date")
    args = parser.parse_args()
    try:
        content = render()
    except DataError as error:
        print(f"make_answers: {error}", file=sys.stderr)
        return 2
    if args.check:
        if not TARGET.is_file() or unix_lines(TARGET.read_bytes()) != unix_lines(content):
            print(
                f"make_answers: {TARGET} is out of date; run: python {Path(__file__).name} "
                "and commit the result",
                file=sys.stderr,
            )
            return 1
        print("answers.js is up to date")
        return 0
    TARGET.parent.mkdir(parents=True, exist_ok=True)
    TARGET.write_bytes(content)
    print(f"wrote {TARGET} ({len(content)} bytes)")
    return 0


if __name__ == "__main__":
    sys.exit(main())
