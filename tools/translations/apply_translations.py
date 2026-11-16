"""
Puts a translator's corrections into the app: reads the "Corrected Dhivehi" column of the CSV files made by
export_translations.py and writes each filled one into app/src/main/res/values-dv/strings.xml (owner, 2026-11-16).
Only filled cells change; a correction that drops or changes a %1$s-style place is refused and listed, so nothing
breaks on screen. Usage: python3 tools/translations/apply_translations.py file.csv [file.csv ...]
"""
import csv, html, os, re, sys

REPO = os.path.abspath(os.path.join(os.path.dirname(__file__), '..', '..'))
DV = os.path.join(REPO, 'app', 'src', 'main', 'res', 'values-dv', 'strings.xml')
PLACE = re.compile(r'%\d\$[sd]|%[sd]')

def xml_text(t):
    return html.escape(t, quote=False).replace("'", "\\'").replace('"', '\\"').replace('\n', '\\n')

def main(paths):
    s = open(DV, encoding='utf-8').read()
    done, refused = 0, []
    for path in paths:
        for row in list(csv.reader(open(path, encoding='utf-8-sig')))[1:]:
            key, english, now, new = row[0], row[3], row[4], row[6].strip()
            if not new or new == now:
                continue
            if sorted(PLACE.findall(new)) != sorted(PLACE.findall(english)):
                refused.append((key, 'the %1$s-style places differ from the English'))
                continue
            m = re.match(r'^(.+) \[(\w+)\]$', key)
            if m:
                name, q = m.groups()
                pat = re.compile(r'(<plurals name="%s">.*?<item quantity="%s">)(.*?)(</item>)' % (re.escape(name), q), re.S)
            else:
                pat = re.compile(r'(<string name="%s"[^>]*>)(.*?)(</string>)' % re.escape(key), re.S)
            s2, n = pat.subn(lambda g: g.group(1) + xml_text(new) + g.group(3), s, count=1)
            if n == 0:
                refused.append((key, 'not found'))
                continue
            s, done = s2, done + 1
    open(DV, 'w', encoding='utf-8').write(s)
    print(f'{done} corrections applied')
    for key, why in refused:
        print(f'not applied: {key}: {why}')

if __name__ == '__main__':
    main(sys.argv[1:])
