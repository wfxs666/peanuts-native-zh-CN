#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""Find English UI text still in the APK and point it back at its source line.

The build keeps every translatable Java literal in `dist/tools/dict_final.tsv`
(`patch_java.py` rewrites exactly those literals). This tool closes the loop:

    audit  ->  translate  ->  apply_dict.py  ->  localize_loop.ps1  ->  build

1. Reads all classes*.dex of the APK and counts its strings.
2. Indexes the Java sources so every literal knows its `File.java:line` and whether
   the line is a UI call (`setText`, `says`, `label`, `Toast`, ...) or a log/technical
   call (`Log.*`, `[tag]`, exceptions).
3. Writes:
     audit_all.tsv   literal, dex_count, in_dict, verdict, ui_hits, log_hits, locations
     audit_todo.tsv  only "translate" rows that are NOT in the dictionary, ready to fill:
                     <literal>\t<译文>\t<dex_count>\t<locations>
     audit_log.tsv   "log" rows (deliberately left English, for reference)

A literal that is in the dictionary is skipped: it is already translated, the dex just
keeps both the original and the translation for the same call site.

    python localize_audit.py <apk> [--repo REPO] [--dict DICT] [--out DIR] [--min 4]
"""
import io
import os
import re
import struct
import sys
import zipfile
from collections import defaultdict

HERE = os.path.dirname(os.path.abspath(__file__))
DEFAULT_REPO = os.path.normpath(os.path.join(HERE, "..", ".."))
CJK = re.compile(r"[\u3400-\u9fff\uf900-\ufaff]")

lit_re = re.compile(r'"((?:[^"\\\n]|\\.)*)"')
ESC = {"n": "\n", "t": "\t", "r": "\r", '"': '"', "'": "'", "\\": "\\", "0": "\0"}
UI_CTX = re.compile(
    r"setText\(|setTitle\(|setMessage\(|Toast\.|setHint\(|setContentDescription\(|"
    r"setLabel\(|setSummary\(|new AlertDialog|setPositiveButton|setNegativeButton|"
    r"says\(|label\(|title\(|head\(|note\(|hint\(|text\(|words\(|"
    r"Ui\.(?:explain|note|title|small|para|text|head|words)|explain\(|show\(\)|"
    r"PUi\.(?:Text|Setting)\(|Toast\b")
LOG_CTX = re.compile(
    r"Log\.[vdiew]\(|System\.(?:out|err)\.print|printStackTrace|"
    r"throw new [A-Z]|\bTAG\b|\[dm\]|\[vk\]|\[RED\]|dmLog|logLine")

KEEP = [
    re.compile(r"^\[[a-z0-9_]+\]"),                  # [dm] / [vk] log prefixes
    re.compile(r"^[A-Z][A-Z0-9_]{2,}$"),             # CONSTANTS
    re.compile(r"^[a-z0-9_.]+(\.[a-z0-9_.]+)*$"),    # dotted ids
    re.compile(r"^(https?|content|file)://"),
    re.compile(r"^[\w.-]+\.(so|apk|zip|json|tsv|bin|log|txt|png|xml|jar|nup|nsp|xci)$", re.I),
    re.compile(r"^(BUTTON_|DM_|NX_|PN_)[A-Z0-9_]+"),
    re.compile(r"^[A-Za-z0-9+/=]{24,}$"),
]
SIG = re.compile(r"^[\[(]*L?[\w/$<>.]*;$|Ljava/|Landroid/|Ldev/|^\([^)]*\)")


def read_dex_strings(data):
    if data[:4] != b"dex\n":
        return []
    (size,) = struct.unpack_from("<I", data, 0x38)
    (off,) = struct.unpack_from("<I", data, 0x3C)
    out = []
    for i in range(size):
        (p,) = struct.unpack_from("<I", data, off + 4 * i)
        while data[p] & 0x80:            # uleb128 utf16 length
            p += 1
        p += 1
        end = data.index(b"\x00", p)
        out.append(data[p:end].decode("utf-8", "replace"))
    return out


def printable_ratio(s):
    ok = sum(1 for c in s if c.isprintable())
    return ok / max(1, len(s))


MIME = re.compile(r"^[a-z][a-z0-9.+-]*/[a-z0-9.+-]+$")
IDENT = re.compile(r"^[A-Za-z_$][\w$.]*$")
FONT = re.compile(r"^(sans-serif|serif|monospace|system-ui|default)", re.I)


def candidate(s, minlen):
    s = s.strip()
    if len(s) < minlen or len(s) > 600 or CJK.search(s):
        return False
    if " " not in s and len(s) < 5:
        return False
    if not re.search(r"[A-Za-z]{2,}", s):
        return False
    if not printable_ratio(s) > 0.92:
        return False
    if "\\u" in s:
        return False
    if s.strip() == "" or s.strip().replace("\n", "").strip() == "":
        return False
    if SIG.search(s):
        return False
    if any(k.search(s) for k in KEEP):
        return False
    if MIME.match(s) or FONT.match(s):
        return False
    if IDENT.match(s) and ("." in s or not s[0].isupper()):
        return False
    return True


def unescape(s):
    """Java literal body -> the text it denotes."""
    out = []
    i = 0
    n = len(s)
    while i < n:
        c = s[i]
        if c == "\\" and i + 1 < n:
            e = s[i + 1]
            if e == "u" and i + 5 < n:
                try:
                    out.append(chr(int(s[i + 2:i + 6], 16)))
                    i += 6
                    continue
                except ValueError:
                    pass
            out.append(ESC.get(e, e))
            i += 2
            continue
        out.append(c)
        i += 1
    return "".join(out)


def index_sources(src_root):
    """literal -> [ (relpath, line, 'ui'|'log'|'?') ] from the Java sources."""
    idx = defaultdict(list)
    for dirpath, dirnames, filenames in os.walk(src_root):
        # dev/peanuts/build is a package; only Gradle output at app/build is skipped
        if os.path.basename(dirpath) in ("app", "android"):
            dirnames[:] = [d for d in dirnames if d not in ("build", "out", ".gradle")]
        for fn in filenames:
            if not fn.endswith(".java"):
                continue
            path = os.path.join(dirpath, fn)
            rel = os.path.relpath(path, src_root)
            try:
                lines = io.open(path, encoding="utf-8", errors="replace").read().split("\n")
            except OSError:
                continue
            for lineno, line in enumerate(lines, 1):
                if line.lstrip().startswith(("//", "*", "/*")) or '"' not in line:
                    continue
                ctx = lines[lineno - 2] if lineno > 1 else ""
                for m in lit_re.finditer(line):
                    lit = m.group(1)
                    if not lit:
                        continue
                    kind = "?"
                    if UI_CTX.search(line) or UI_CTX.search(ctx):
                        kind = "ui"
                    elif LOG_CTX.search(line):
                        kind = "log"
                    idx[lit].append((rel, lineno, kind))
                    idx[unescape(lit)].append((rel, lineno, kind, lit))
    return idx


def load_dict(path):
    d = {}
    if path and os.path.exists(path):
        for line in io.open(path, encoding="utf-8"):
            if "\t" in line:
                k, v = line.rstrip("\n").split("\t", 1)
                if k and v:
                    d[k] = v
    return d


def main():
    argv = sys.argv[1:]
    if not argv:
        print(__doc__)
        return 2
    apk = argv[0]
    repo = DEFAULT_REPO
    dict_path = os.path.join(HERE, "dict_final.tsv")
    outdir = HERE
    minlen = 4
    i = 1
    while i < len(argv):
        a = argv[i]
        if a == "--repo":
            repo = argv[i + 1]; i += 2
        elif a == "--dict":
            dict_path = argv[i + 1]; i += 2
        elif a == "--out":
            outdir = argv[i + 1]; i += 2
        elif a == "--min":
            minlen = int(argv[i + 1]); i += 2
        else:
            i += 1
    os.makedirs(outdir, exist_ok=True)

    counts = defaultdict(int)
    z = zipfile.ZipFile(apk)
    for name in z.namelist():
        if re.match(r"^classes\d*\.dex$", name):
            for s in read_dex_strings(z.read(name)):
                if candidate(s, minlen):
                    counts[s] += 1
    src = index_sources(os.path.join(repo, "app", "src"))
    d = load_dict(dict_path)

    rows = []
    for lit, n in counts.items():
        hits = src.get(lit, []) or src.get(lit.strip(), [])
        raw = next((h[3] for h in hits if len(h) > 3), "")
        ui = sum(1 for h in hits if h[2] == "ui")
        lg = sum(1 for h in hits if h[2] == "log")
        # a single token is a label or an identifier: check by hand, never bulk-translate
        phrase = " " in lit or lit.endswith(("...", "…", ".", "?", "!"))
        words = len(lit.split())
        verdict = ("translate" if ui and ui >= lg else ("log" if lg > ui else "check")) if phrase else "check"
        if verdict == "check" and lg == 0 and words >= 2:
            verdict = "translate"      # help/paragraph text assembled without a UI call next to it
        if not phrase and lg and lg > ui:
            verdict = "log"
        locs = "; ".join(f"{h[0]}:{h[1]}" for h in hits[:2])
        seen = (raw if raw else lit).replace("\n", "\\n").replace("\t", "\\t").replace("\r", "\\r")
        rows.append((seen, n, "yes" if (raw in d or lit in d or lit.strip() in d) else "no", verdict, ui, lg, locs))
    rows.sort(key=lambda r: ({"translate": 0, "check": 1, "log": 2}[r[3]], -r[1], r[0]))

    def dump(name, sel, head):
        p = os.path.join(outdir, name)
        with io.open(p, "w", encoding="utf-8", newline="\n") as f:
            f.write(head + "\n")
            for r in sel:
                f.write("\t".join(str(x) for x in r) + "\n")
        return p, len(sel)

    p_all, n_all = dump("audit_all.tsv", rows,
                        "literal\tdex_count\tin_dict\tverdict\tui_hits\tlog_hits\tlocations")
    todo = [r for r in rows if r[3] == "translate" and r[2] == "no"]
    p_todo, n_todo = dump("audit_todo.tsv",
                          [(r[0], "", r[1], r[6]) for r in todo],
                          "literal\t译文\tdex_count\tlocations")
    logs = [r for r in rows if r[3] == "log"]
    p_log, n_log = dump("audit_log.tsv", logs,
                        "literal\tdex_count\tin_dict\tverdict\tui_hits\tlog_hits\tlocations")

    print(f"dex candidates      : {len(rows)}")
    print(f"  translate (missing): {n_todo}  -> {p_todo}")
    print(f"  log (keep English) : {n_log}  -> {p_log}")
    print(f"  all                : {n_all}  -> {p_all}")
    if todo:
        print("\ntop untranslated UI strings:")
        for r in todo[:15]:
            print(f"  {r[1]:>3}x  {r[0][:96]}")
    return 0


if __name__ == "__main__":
    sys.exit(main())
