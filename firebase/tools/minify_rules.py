"""Makes the installed copy of the security rules: the same rules, without comments and with short private names.

Google refuses rules whose compiled form is larger than 256,000 bytes (2026-12-28: ours had reached 274,019). The
compiled form keeps every name, so the readable firestore.rules in the repository stays as it is, and the install
shortens only names the rules themselves choose: function names, their inputs, `let` names and the {wildcards} of
the match paths. Field names, collection names, Google's own functions and everything inside quotes are never
touched, so the meaning is exactly the same. The most repeated phrases, request.resource.data (the record as it would
be saved), resource.data (as it is now) and the list of fields a change touches, become one small function each,
as Firebase's own guide does. The rules tests run on this copy, so what is tested is what is installed.

    python3 minify_rules.py firestore.rules > firestore.min.rules
"""
import itertools
import re
import string
import sys

TOKEN = re.compile(
    r"""(?P<comment>//[^\n]*)"""
    r"""|(?P<string>'(?:\\.|[^'\\])*'|"(?:\\.|[^"\\])*")"""
    r"""|(?P<name>[A-Za-z_][A-Za-z0-9_]*)"""
    r"""|(?P<space>\s+)"""
    r"""|(?P<other>.)""",
    re.S,
)


def strip_comments(text):
    """Comments out first, so a phrase written in a comment is never mistaken for code."""
    return "".join(t for k, t in tokens(text) if k != "comment")


def tokens(text):
    return [(m.lastgroup, m.group()) for m in TOKEN.finditer(text)]


# Google's own names and types: `let path = ...` or an input called `number` must keep path() and `is number` working.
GOOGLE = {"path", "string", "int", "float", "number", "bool", "bytes", "constraint", "list", "map", "set", "duration",
          "timestamp", "latlng", "math", "hashing", "debug", "exists", "existsAfter", "get", "getAfter", "request", "resource", "database", "true",
          "false", "null"}


def chosen_names(toks):
    """The names the rules choose themselves: functions, their inputs, lets and path wildcards."""
    names = set()
    solid = [t for t in toks if t[0] not in ("space", "comment")]
    for i, (kind, text) in enumerate(solid):
        if kind != "name":
            continue
        before = solid[i - 1][1] if i else ""
        if before in ("function", "let"):
            names.add(text)
            if before == "function":
                # The inputs: names between the brackets that follow.
                j = i + 2
                while solid[j][1] != ")":
                    if solid[j][0] == "name":
                        names.add(solid[j][1])
                    j += 1
        elif before == "{" and i >= 2 and solid[i - 2][1] == "/":
            names.add(text)  # a match path wildcard, {org} or {rest=**}
    return names - GOOGLE


def short_names(taken):
    """A letter and then digits (a0, b7, a12...): never a word of the rules language such as `do` or `in`."""
    for size in itertools.count(1):
        for letter in string.ascii_lowercase:
            for digits in itertools.product(string.digits, repeat=size):
                name = letter + "".join(digits)
                if name not in taken:
                    yield name


ANCHOR = "match /databases/{database}/documents {"
SHARED = (
    ("changedKeys", r"\brequest\.resource\.data\.diff\(resource\.data\)\.affectedKeys\(\)",
     "request.resource.data.diff(resource.data).affectedKeys()"),
    ("newData", r"\brequest\.resource\.data\b", "request.resource.data"),
    ("oldData", r"(?<![.\w])resource\.data\b", "resource.data"),
)


def share_phrases(text):
    """Each repeated phrase becomes a call to one function defined once, at the top of the documents."""
    defined = []
    for name, phrase, body in SHARED:
        if re.search(r"\b%s\b" % name, text):
            raise SystemExit(f"{name} is already used in the rules; choose another name in minify_rules.py")
        text = re.sub(phrase, name + "()", text)
        defined.append(f"function {name}() {{ return {body}; }}")
    if ANCHOR not in text:
        raise SystemExit("the rules no longer start their documents with: " + ANCHOR)
    return text.replace(ANCHOR, ANCHOR + "\n" + "\n".join(defined), 1)


def minify(text):
    toks = tokens(share_phrases(strip_comments(text)))
    chosen = chosen_names(toks)
    used = {t for k, t in toks if k == "name"}
    fresh = short_names(used)
    # The most used names get the shortest replacements.
    counts = {}
    for k, t in toks:
        if k == "name" and t in chosen:
            counts[t] = counts.get(t, 0) + 1
    renamed = {name: next(fresh) for name in sorted(chosen, key=lambda n: (-counts[n], n))}

    out = []
    previous = ""  # the last non-space token written
    for kind, t in toks:
        if kind == "comment":
            continue
        if kind == "space":
            if out and out[-1] != " " and out[-1] != "\n":
                out.append("\n" if "\n" in t else " ")
            continue
        if kind == "name" and t in renamed and previous not in (".", "/"):
            # After "." it is a field or Google's method; after "/" a fixed part of a path. Both stay.
            t = renamed[t]
        out.append(t)
        previous = t
    result = "".join(out)
    return re.sub(r"\n\s*\n+", "\n", result).strip() + "\n"


if __name__ == "__main__":
    with open(sys.argv[1], encoding="utf-8") as f:
        sys.stdout.write(minify(f.read()))
