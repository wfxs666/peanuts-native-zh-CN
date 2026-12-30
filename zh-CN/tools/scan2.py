import os, re, io, sys
from collections import Counter, OrderedDict

ROOT = r"D:\Download\peanuts-native\android\app\src"
OUT = r"D:\Android2\zh\cand.tsv"
SKIP_DIRS = ('jvmtest', 'variant-test', 'build', 'out')

lit_re = re.compile(r'"((?:[^"\\\n]|\\.)*)"')
UI_CTX = re.compile(r"""setText\(|setTitle\(|setMessage\(|setPositiveButton\(|setNegativeButton\(|setNeutralButton\(|Toast\.makeText|Toast\.show|setHint\(|setContentDescription\(|setLabel\(|setSummary\(|setInitialValue\(|addItem\(|addPreference\(|new AlertDialog|setButtonText|setTextSize|addView\(|new TextView|new Button|new ImageButton|setError\(|setsubtitle|setSubtitle|addHeader\(|addHint|DropdownList|setDropDown|createButton|createRow|createText|createTitle|setPillText|setBadge|label\(|text\(""")
LOG_CTX = re.compile(r'Log\.[vdiew]\(|System\.(out|err)\.print|printStackTrace|throw new|Exception\(|IllegalStateException|IllegalArgumentException|assert')
SKIP_LINE = re.compile(r'getSharedPreferences|putString\(|putLong\(|putBoolean\(|putInt\(|putFloat\(|getString\(\s*"|putExtra\(|getExtra|getSerializableExtra|setAction\(|new Intent\(|startActivity|setClassName|setPackage\(|case\s+"|\.equals\(\s*"|\.startsWith\(\s*"|\.endsWith\(\s*"|getIdentifier\(|getSystemService|setTag\(|findViewById|R\.id\.|System\.getenv|getenv\(|setProperty\(|Properties\(|load\(|getResourceAsStream|Class\.forName|getDeclaredField|getMethod\(|@Intent|@Nullable|import ')

def looks_ui(s):
    s = s.strip()
    if not s:
        return False
    if not re.search(r'[A-Za-z]{2,}', s):
        return False
    if re.match(r'^(?:https?|content|file|android|java|dev\.|android\.[a-z])[A-Za-z0-9_.\-/:]*$', s):
        return False
    if ' ' not in s and not re.search(r"[:。.!?…—–()（）、，；']", s):
        if not (re.match(r'^[A-Z][A-Za-z0-9\'’\-]{3,}$', s) and len(s) >= 5):
            return False
    if re.search(r'\.(so|apk|zip|json|tsv|bin|log|txt|png|xml|jar|nup|nsp|xci|nca|romfs|py|sh|gradle|properties|cfg|ini|dat|db|ttf|otf)$', s, re.I):
        return False
    if re.match(r'^[\w./\\-]+/[\w./\\-]+$', s) and ' ' not in s:
        return False
    if re.match(r'^[A-Z][A-Z0-9_]{2,}$', s):
        return False
    if re.search(r'^[A-Za-z0-9+/=]{20,}$', s):
        return False
    if re.match(r'^[a-z]+(?:_[a-z0-9]+)+$', s):
        return False
    if re.match(r'^%[0-9$]*[sdf]$', s):
        return False
    return True

rows = []
for dirpath, dirnames, filenames in os.walk(ROOT):
    dirnames[:] = [d for d in dirnames if d not in SKIP_DIRS]
    for fn in filenames:
        if not fn.endswith('.java'):
            continue
        p = os.path.join(dirpath, fn)
        text = io.open(p, encoding='utf-8', errors='replace').read()
        in_block = False
        for i, line in enumerate(text.splitlines(), 1):
            if in_block:
                if '*/' in line:
                    in_block = False
                    line = line.split('*/', 1)[1]
                else:
                    continue
            s2 = line
            if '/*' in s2:
                before, rest = s2.split('/*', 1)
                if '*/' in rest:
                    s2 = before + rest.split('*/', 1)[1]
                else:
                    in_block = True
                    s2 = before
            code = s2.split('//', 1)[0]
            if not code.strip() or SKIP_LINE.search(code):
                continue
            kind = 'ui' if UI_CTX.search(code) else ('log' if LOG_CTX.search(code) else 'plain')
            for m in lit_re.finditer(code):
                lit = m.group(1)
                if not looks_ui(lit):
                    continue
                rows.append((os.path.relpath(p, ROOT), i, kind, lit))

with io.open(OUT, 'w', encoding='utf-8', newline='\n') as f:
    for r in rows:
        f.write('\t'.join(str(x).replace('\t', '\\t') for x in r) + '\n')

uniq = OrderedDict()
for r in rows:
    uniq.setdefault(r[3], set()).add(r[2])
print('rows', len(rows), 'unique', len(uniq))
kinds = Counter()
for lit, ks in uniq.items():
    kinds['ui' if 'ui' in ks else ('log' if ks == {'log'} else 'plain')] += 1
print(dict(kinds))
print('out', OUT)
