"""
Makes the translation files: one CSV per part of the app, every text with its English, its Dhivehi now, where it
appears and what it does, and an empty "Corrected Dhivehi" column for the translator (owner, 2026-11-16).
Usage: python3 tools/translations/export_translations.py [folder]   (default: build/translations)
Corrections come back with apply_translations.py.
"""
import re, os, csv, html, collections
import sys
REPO=os.path.abspath(os.path.join(os.path.dirname(__file__), '..', '..'))
ROOT=os.path.join(REPO, 'app', 'src', 'main')
def parse(path):
    s=open(path,encoding='utf-8').read()
    out=collections.OrderedDict()
    for m in re.finditer(r'<string name="([^"]+)"[^>]*>(.*?)</string>',s,re.S): out[m.group(1)]=('string',{'':m.group(2)})
    for m in re.finditer(r'<plurals name="([^"]+)">(.*?)</plurals>',s,re.S):
        items={q:t for q,t in re.findall(r'<item quantity="(\w+)">(.*?)</item>',m.group(2),re.S)}
        out[m.group(1)]=('plural',items)
    return out
def clean(t): return html.unescape(t.replace("\\'","'").replace('\\"','"').replace('\\n','\n')).strip()
en=parse(ROOT+'/res/values/strings.xml'); dv=parse(ROOT+'/res/values-dv/strings.xml')
# where each key is used: file and the function around it
uses=collections.defaultdict(list)
for dp,_,fs in os.walk(ROOT+'/java'):
    for f in fs:
        if not f.endswith('.kt'): continue
        p=os.path.join(dp,f); lines=open(p,encoding='utf-8').read().split('\n')
        fn=''
        for i,l in enumerate(lines):
            m=re.search(r'\bfun\s+(?:[A-Za-z_.<>]+\.)?([A-Za-z_][A-Za-z0-9_]*)\s*\(',l)
            if m: fn=m.group(1)
            for k in re.findall(r'R\.(?:string|plurals)\.([A-Za-z0-9_]+)',l):
                uses[k].append((os.path.relpath(p,ROOT+'/java/mv/mns/ngo'),fn))
AREAS=[('1-start-home-settings-access-platform',('welcome','account','home','platform','access','Choices','Components','ClassicList','Display','LanguageChoice','TextInput','ShareFile','data/Platform','MainActivity','Notifications','data/Access','data/MyOrg')),
       ('2-members-and-activities',('members','activities','data/People','data/Member','data/Activit','data/Import','data/Contact')),
       ('3-finance',('finance','data/Finance','data/Budget','data/Money','data/Split','data/Requests')),
       ('4-meetings-committees',('meetings','data/Meeting','data/Group','data/Minutes','data/Attend','data/Vot','data/Clash')),
       ('5-notices-policies-notes-reports-history',('notices','policies','notes','reports','history','data/Notice','data/Polic','data/Note','data/Annual','data/Report','data/History','data/Test'))]
PREFIX={'finance':3,'budget':3,'member':2,'members':2,'activity':2,'activities':2,'import':2,'export':2,'meeting':4,'meetings':4,'group':4,'groups':4,'vote':4,'minutes':4,'notice':5,'notices':5,'policy':5,'policies':5,'note':5,'notes':5,'report':5,'reports':5,'choose':5,'history':5,'platform':1,'access':1,'perm':1,'feature':1,'setup':2,'field':2,'org':1,'home':1,'welcome':1,'sign':1,'account':1,'settings':1,'tests':1,'paper':3}
def area_of(f):
    for i,(name,keys) in enumerate(AREAS):
        if any(f.startswith(x) or ('/'+x) in '/'+f for x in keys): return i
    return None
def area(k):
    files=[u[0] for u in uses.get(k,[])]
    # Words used in several parts of the app (Cancel, Please wait...) go with the common ones, file 1.
    if len({area_of(f) for f in files if area_of(f) is not None})>=3: return AREAS[0][0]
    score=collections.Counter()
    for f in files:
        for i,(name,keys) in enumerate(AREAS):
            if any(f.startswith(x) or ('/'+x) in '/'+f or f.startswith(x.replace('data/','data/')) for x in keys): score[i]+=1; break
    if score: return AREAS[score.most_common(1)[0][0]][0]
    p=k.split('_')[0]
    return AREAS[PREFIX.get(p,1)-1][0]
def kind(k):
    for suf,word in (('_heading','Heading of a page or section'),('_title','Title'),('_help','Help text shown under a choice or field'),('_description','Explanation shown under a choice'),
                     ('_detail','Second line under an item'),('_hint','Hint inside a field'),('_error','Error message'),('_problem','Problem message'),('_label','Label of a field'),
                     ('_button','Button'),('_save','Button that saves'),('_go','Button that starts the action'),('_cancel','Button that cancels'),('_saved','Message after saving'),
                     ('_done','Message after it is done'),('_none','Said when there is nothing to show'),('_file','Name given to a file')):
        if k.endswith(suf): return word
    if k.startswith('perm_'): return 'Permission (Access): what a person may do'
    if k.startswith('history_'): return 'A line in the History (who did what)'
    if k.startswith('feature_'): return 'Feature the platform turns on for an organisation'
    return 'Words on a screen (button, line, choice or message)'
PART={'ui/welcome':'Welcome and sign-in','ui/account':'Your account','ui/home':'Home and settings','ui/platform':'Platform (managing organisations)','ui/access':'People with access',
      'ui/members':'Members','ui/activities':'Activities','ui/finance':'Finance','ui/meetings':'Committees, teams and meetings','ui/notices':'Notice board','ui/policies':'Policies',
      'ui/notes':'Notes','ui/reports':'Annual report','ui/history':'History','data':'Messages from the app','ui':'Used on many screens'}
def words(name):
    name=re.sub(r'(Screens?|Area|Pages?)$','',name)
    return re.sub(r'(?<!^)(?=[A-Z])',' ',name).strip().lower()
def where(k):
    us=uses.get(k,[])
    if not us: return 'Not found in code (may be built from data)'
    out=[]
    for f,fn in us:
        folder='/'.join(f.split('/')[:2]) if f.startswith('ui/') and f.count('/')>=2 else f.split('/')[0]
        part=PART.get(folder,PART['ui'])
        screen=words(fn) if re.search(r'(Page|Screen|Area|Form|Dialog|Row|List)$',fn or '') else words(os.path.basename(f)[:-3])
        t=f"{part}: {screen}" if screen else part
        if t not in out: out.append(t)
    return '; '.join(out[:4])+(' …' if len(out)>4 else '')
def explain(k):
    parts=[]
    base=re.sub(r'_(help|description|detail)$','',k)
    stem=re.sub(r'_title$','',k)
    for cand in (k+'_help',k+'_description',k+'_detail',stem+'_description',stem+'_help'):
        if cand!=k and cand in en and en[cand][0]=='string': parts.append('Explained to the user as: '+clean(en[cand][1][''])); break
    if base==k and k.endswith('_description'):
        t=stem=re.sub(r'_description$','_title',k)
        if t in en: parts.append('Explains: "'+clean(en[t][1][''])+'"')
    if base!=k and base in en and en[base][0]=='string': parts.append('Explains: "'+clean(en[base][1][''])+'"')
    t=' '.join(en[k][1].values())
    if re.search(r'%\d\$[sd]|%[sd]',t): parts.append('Keep %1$s, %2$d … exactly: the app puts names, numbers or dates there.')
    return ' '.join(parts)
files=collections.defaultdict(list)
for k,(typ,items) in en.items():
    d=dv.get(k,('',{}))[1]
    qs=list(items.keys())
    for q in qs:
        key=k if typ=='string' else f'{k} [{q}]'
        note='' if typ=='string' else ('Plural: used when the number is 1' if q=='one' else 'Plural: used for other numbers')
        files[area(k)].append([key,where(k),kind(k),clean(items[q]),clean(d.get(q, d.get('other',''))),(note+' '+explain(k)).strip(),''])
out=sys.argv[1] if len(sys.argv) > 1 else os.path.join(REPO, 'build', 'translations'); os.makedirs(out, exist_ok=True)
H=['Key (do not change)','Where it appears (screen, file)','What it is','English','Dhivehi now','What it means and does','Corrected Dhivehi (fill only to change)']
for name,rows in sorted(files.items()):
    with open(f'{out}/NGO_Manager_translations_{name}.csv','w',encoding='utf-8-sig',newline='') as fh:
        w=csv.writer(fh); w.writerow(H); w.writerows(rows)
    print(name,len(rows))
print('total',sum(len(r) for r in files.values()))
