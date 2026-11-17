"""
Puts a translator's corrections into the app: reads the "Corrected Dhivehi" column of the CSV files made by
export_translations.py and writes each filled one into app/src/main/res/values-dv/strings.xml (owner, 2026-11-16).
Only filled cells change; a correction that drops or changes a %1$s-style place is refused and listed, so nothing
breaks on screen. The same files as text (.txt) or Word (.docx), for translators whose tools take no CSV
(owner, 2026-11-17): each text is a block of "KEY: ...", "ENGLISH: ...", "DHIVEHI NOW: ...", "CORRECTED DHIVEHI: ..."
lines ending with a line of dashes.
Usage: python3 tools/translations/apply_translations.py file.csv|file.txt|file.docx [...]
"""
import csv, html, os, re, sys

REPO = os.path.abspath(os.path.join(os.path.dirname(__file__), '..', '..'))
DV = os.path.join(REPO, 'app', 'src', 'main', 'res', 'values-dv', 'strings.xml')
PLACE = re.compile(r'%\d\$[sd]|%[sd]')

def xml_text(t):
    return html.escape(t, quote=False).replace("'", "\\'").replace('"', '\\"').replace('\n', '\\n')

FIELD = re.compile(r'^(KEY|WHERE|WHAT IT IS|STATUS|ENGLISH|DHIVEHI NOW|MEANING|CORRECTED DHIVEHI): ?(.*)$')

def blocks(lines):
    """(key, english, now, corrected) from the text form; a field's words may go on over several lines."""
    out, cur, field = [], {}, None
    for line in lines + ['-----']:
        if re.match(r'^-{5,}\s*$', line):
            if 'KEY' in cur:
                out.append((cur['KEY'].strip(), cur.get('ENGLISH', '').strip(), cur.get('DHIVEHI NOW', '').strip(),
                            cur.get('CORRECTED DHIVEHI', '').strip()))
            cur, field = {}, None
            continue
        m = FIELD.match(line)
        if m:
            field = m.group(1)
            cur[field] = m.group(2)
        elif field:
            cur[field] += '\n' + line
    return out

def rows(path):
    if path.lower().endswith('.txt'):
        return blocks(open(path, encoding='utf-8-sig').read().split('\n'))
    if path.lower().endswith('.docx'):
        import docx  # python-docx
        return blocks([p.text for p in docx.Document(path).paragraphs])
    return [(r[0], r[3], r[4], r[6].strip()) for r in list(csv.reader(open(path, encoding='utf-8-sig')))[1:]]

def main(paths):
    s = open(DV, encoding='utf-8').read()
    done, refused = 0, []
    for path in paths:
        for key, english, now, new in rows(path):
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
