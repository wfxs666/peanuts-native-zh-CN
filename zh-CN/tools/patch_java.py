"""Replace Java string literals with translations from a dictionary.

Dictionary format (TSV): <source literal text exactly as it appears between the
surrounding double quotes><TAB><replacement text, also exactly as it should
appear between the quotes>

Only literals inside code are touched; comments and char literals are left
alone. Files are rewritten in place with the same encoding (UTF-8).

Guards keep protocol values intact: a literal used with equals()/case/putExtra
and similar, or a single token that looks like a key/path/mode (all lowercase,
underscores, dots, slashes) is never translated. Further guards below keep
values the runtime compares against system data, log lines carrying a
'[tag] ' prefix, the first argument of Pattern.compile and literals in lines
that read java.vendor or compare class names in English.
"""
import io, os, re, sys

_HERE = os.path.dirname(os.path.abspath(__file__))
ROOT = os.path.normpath(os.path.join(_HERE, '..', '..', 'app', 'src'))
DICT = sys.argv[1] if len(sys.argv) > 1 else os.path.join(_HERE, 'dict_final.tsv')
DRY = '--dry' in sys.argv
SKIP_FILES = {'ModPort.java'}   # ROWS is read by peanuts/scripts/kits.py: protocol, not UI
STATS = {}
SKIPPED = []

# values compared with system properties or reflection: must stay English
KEEP_LITERALS = {'The Android Project'}

LOG_TAG_RE = re.compile(r'^\[[A-Za-z][A-Za-z0-9_]{0,15}\]')
PATTERN_ARG_RE = re.compile(r'Pattern\.compile\(\s*$')
PROP_LINE_RE = re.compile(r'System\.(?:getProperty|getenv)\s*\(')
CLASS_CMP_RE = re.compile(r'(?:getSimpleName\(\)|getClass\(\))')

CTX_RE = re.compile(
    r'(?:equals|equalsIgnoreCase|startsWith|endsWith|contains|matches|compareTo|'
    r'putExtra|putString|putInt|putBoolean|getStringExtra|getIntExtra|getBooleanExtra|'
    r'getString|getBoolean|getInt|getLong|getFloat|setAction|Intent|setTag|getTag|'
    r'indexOf|lastIndexOf)\s*\(\s*"[^"]*$')
CASE_RE = re.compile(r'\bcase\s+"$')
KEY_RE = re.compile(r'[a-z0-9_.:/\\-]+')
LOWER_ID_RE = re.compile(r'[a-z][A-Za-z0-9_]*_[A-Za-z0-9_]*')


def load_dict(path):
    d = {}
    for line in io.open(path, encoding='utf-8'):
        line = line.rstrip('\n')
        if not line or '\t' not in line:
            continue
        src, dst = line.split('\t', 1)
        if src and dst:
            d[src] = dst
    return d


def accept(lit, text, i):
    ctx = text[max(0, i - 64):i]
    if CASE_RE.search(ctx) or CTX_RE.search(ctx):
        return False
    if lit in KEEP_LITERALS or LOG_TAG_RE.match(lit):
        return False
    if PATTERN_ARG_RE.search(text[max(0, i - 200):i]):
        return False
    ls = text.rfind('\n', 0, i) + 1
    le = text.find('\n', i)
    line = text[ls:le if le >= 0 else len(text)]
    if PROP_LINE_RE.search(line):
        return False
    if CLASS_CMP_RE.search(line) and '.equals(' in line:
        return False
    if KEY_RE.fullmatch(lit):
        return False
    if '/' in lit and ' ' not in lit:
        return False
    if LOWER_ID_RE.fullmatch(lit):
        return False
    # source code, GLSL, regexes, format patterns, JSON/TSV fragments
    if any(ch in lit for ch in '{}<>='):
        return False
    # a semicolon is prose too; only refuse it when the literal looks like code
    if ';' in lit and ('\\n' in lit or '\\t' in lit):
        return False
    if lit.startswith(('uniform ', 'void main', 'printf', 'package ', 'import ')):
        return False
    if '%' in lit and ' ' not in lit:
        return False
    if '"' in lit:
        return False
    # escapes the source already uses are fine; anything else is code
    if re.search(r"\\(?![nt])", lit):
        return False
    return True


def safe_replacement(zh):
    if '"' in zh or '\n' in zh or '\t' in zh:
        return False
    # backslashes only as the newline/tab escapes the source already used
    return not re.search(r'\\(?!n|t)', zh)


def patch_file(path, d):
    text = io.open(path, encoding='utf-8', newline='').read()
    out = []
    i = 0
    n = len(text)
    changed = 0
    while i < n:
        c = text[i]
        if c == '/' and i + 1 < n and text[i + 1] == '/':
            j = text.find('\n', i)
            if j < 0:
                out.append(text[i:])
                break
            out.append(text[i:j])
            i = j
            continue
        if c == '/' and i + 1 < n and text[i + 1] == '*':
            j = text.find('*/', i + 2)
            if j < 0:
                out.append(text[i:])
                break
            out.append(text[i:j + 2])
            i = j + 2
            continue
        if c == '"':
            j = i + 1
            while j < n:
                if text[j] == '\\':
                    j += 2
                    continue
                if text[j] == '"':
                    break
                if text[j] == '\n':
                    break
                j += 1
            if j < n and text[j] == '"':
                lit = text[i + 1:j]
                if lit in d:
                    if accept(lit, text, i) and safe_replacement(d[lit]):
                        out.append('"' + d[lit] + '"')
                        changed += 1
                        i = j + 1
                        continue
                    SKIPPED.append(lit)
            out.append(text[i:j + 1] if j < n else text[i:])
            i = j + 1
            continue
        if c == "'":
            j = i + 1
            while j < n and text[j] != "'":
                j += 2 if text[j] == '\\' else 1
            out.append(text[i:j + 1])
            i = j + 1
            continue
        out.append(c)
        i += 1
    new = ''.join(out)
    if changed and not DRY:
        io.open(path, 'w', encoding='utf-8', newline='').write(new)
    if changed:
        STATS[os.path.relpath(path, ROOT)] = changed
    return changed


def main():
    d = load_dict(DICT)
    total = 0
    files = 0
    for dirpath, dirnames, filenames in os.walk(ROOT):
        # dev/peanuts/build is a package (build service UI strings), not Gradle output
        if os.path.basename(dirpath) in ('main', 'src'):
            dirnames[:] = [x for x in dirnames if x not in ('build', 'out', 'jvmtest', 'variant-test')]
        else:
            dirnames[:] = [x for x in dirnames if x not in ('jvmtest', 'variant-test')]
        for fn in filenames:
            if fn.endswith('.java') and fn not in SKIP_FILES:
                p = os.path.join(dirpath, fn)
                c = patch_file(p, d)
                if c:
                    files += 1
                    total += c
    print('dict', len(d), 'literals replaced', total, 'files', files, 'dry' if DRY else '',
          'skipped', len(SKIPPED))
    seen = []
    for s in SKIPPED:
        if s not in seen:
            seen.append(s)
    print('skipped sample:', seen[:20])


if __name__ == '__main__':
    main()
