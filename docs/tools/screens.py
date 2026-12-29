"""Writes docs/SCREENS.md: every screen of the app by area (each area's `Place` list) and the states all screens show.
Run from the repository's top folder: python3 docs/tools/screens.py"""
import glob
import os
import re

UI = "app/src/main/java/mv/mns/ngo/ui"
STATES = [
    "- Loading: \"Working\" said once (a live line) until the records are read.",
    "- Empty: a line saying there is nothing yet, and what to do (for example \"No quizzes yet. Make one\").",
    "- Error: the problem in plain words, in the error colour, said at once; typed words are kept.",
    "- Offline: changes are kept on the phone and sent when back online; saves that must be online say so.",
    "- No permission: the button is not offered, and the database refuses the change as well (rules tests).",
    "- Busy: buttons are held while a save runs, so nothing is sent twice.",
    "- Done: a short line saying what happened, said at once; focus returns to where the person was.",
]


def words(name):
    return re.sub(r"(?<!^)([A-Z])", r" \1", name).lower()


areas, total = [], 0
for path in sorted(glob.glob(f"{UI}/**/*.kt", recursive=True)):
    found = re.search(r"sealed (?:interface|class) Place[^{]*\{(.*?)\n\}", open(path, encoding="utf-8").read(), re.S)
    names = re.findall(r"data (?:object|class) (\w+)", found.group(1)) if found else []
    if names:
        total += len(names)
        area = os.path.relpath(os.path.dirname(path), UI)
        areas.append(f"- **{area}** ({os.path.basename(path)}): " + ", ".join(words(n) for n in names))

lines = ["# NGO Manager — every screen and its states", "",
         "Written from the code by docs/tools/screens.py (each area's list of places), so it stays true to the app.",
         f"{total} screens in areas with their own places; Home, sign-in and settings pages are in the code.", "",
         "## States every screen shows", *STATES, "", "## Screens by area", *areas]
with open("docs/SCREENS.md", "w", encoding="utf-8") as f:
    f.write("\n".join(lines) + "\n")
print(total)
