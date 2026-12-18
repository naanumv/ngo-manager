#!/usr/bin/env python3
"""Makes the maintenance rules from the real ones: every read stays exactly as it is, every write is refused.

Installed for a release or a repair (see docs/RELEASE_PLAN.md): people keep reading everything they may read, and
nothing can be changed by anyone using the app until the real rules are installed again. Made from the real rules each
time, so the two never drift apart.

    python3 maintenance_rules.py firestore.rules > maintenance.rules
"""
import re
import sys

READS = {"read", "get", "list"}
WRITES = {"write", "create", "update", "delete"}
ALLOW = re.compile(r"allow\s+([a-z, ]+?)\s*:")


def statement_end(text, start):
    """Index just after the ';' ending the allow statement that starts at [start], skipping comments and strings."""
    i, quote = start, None
    while i < len(text):
        c = text[i]
        if quote:
            if c == "\\":
                i += 2
                continue
            if c == quote:
                quote = None
        elif c in "'\"":
            quote = c
        elif text.startswith("//", i):
            i = text.index("\n", i)
            continue
        elif c == ";":
            return i + 1
        i += 1
    raise ValueError("an allow statement without its ';'")


def maintenance(rules):
    out, i = [], 0
    while True:
        m = ALLOW.search(rules, i)
        if not m:
            out.append(rules[i:])
            return "".join(out)
        # An "allow" inside a comment is left alone.
        line_start = rules.rfind("\n", 0, m.start()) + 1
        if "//" in rules[line_start:m.start()]:
            out.append(rules[i:m.end()])
            i = m.end()
            continue
        end = statement_end(rules, m.end())
        verbs = [v.strip() for v in m.group(1).split(",")]
        unknown = set(verbs) - READS - WRITES
        if unknown:
            raise ValueError(f"unknown verbs {unknown}")
        reads = [v for v in verbs if v in READS]
        out.append(rules[i:m.start()])
        if reads:
            out.append(f"allow {', '.join(reads)}:" + rules[m.end():end])
        else:
            out.append("allow " + ", ".join(verbs) + ": if false;")
        i = end


if __name__ == "__main__":
    text = open(sys.argv[1]).read()
    result = maintenance(text)
    # Proof it did its work: no write is allowed by anything but "if false".
    for m in ALLOW.finditer(result):
        verbs = {v.strip() for v in m.group(1).split(",")}
        if verbs & WRITES and not result.startswith(": if false;", m.end() - 1):
            line_start = result.rfind("\n", 0, m.start()) + 1
            if "//" not in result[line_start:m.start()]:
                raise SystemExit(f"a write left open near: {result[m.start():m.start() + 80]}")
    sys.stdout.write("// MAINTENANCE RULES, made by firebase/tools/maintenance_rules.py: reads as usual, no writes.\n" + result)
