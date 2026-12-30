#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""Merge reviewed translations into the dictionary (the single source of truth).

Input: a TSV with two or more columns, the first being the exact English literal as
it appears between the Java quotes and the second the Chinese text. Extra columns
(dex_count, locations) are ignored, so `audit_todo.tsv` can be filled in directly.

    literal<TAB>译文<TAB>dex_count<TAB>locations

Rows with an empty 译文 and lines starting with '#' are skipped, so a half-filled
file is safe to apply. Existing entries are updated in place; a backup is written
next to the dictionary. After this, run localize_loop.ps1 to re-patch and build.

    python apply_dict.py audit_todo.tsv [--dict dict_final.tsv] [--dry]

Guards (a wrong entry breaks the build):
  * the English side must not contain CJK;
  * the translation must not contain a TAB or a newline;
  * translations containing a double quote or backslash are refused (they break
    Java literals — such strings are edited in code, see localize_fixups.py);
  * placeholders (%s, %1$d, %.2f, %%) must match exactly on both sides.
"""
import io
import os
import re
import shutil
import sys

HERE = os.path.dirname(os.path.abspath(__file__))
CJK = re.compile(r"[\u3400-\u9fff]")
PH = re.compile(r"%(?:\d+\$)?[-#+0,(]*\d*(?:\.\d+)?[a-zA-Z]")


def main():
    argv = sys.argv[1:]
    if not argv:
        print(__doc__)
        return 2
    src = argv[0]
    dict_path = os.path.join(HERE, "dict_final.tsv")
    dry = "--dry" in argv
    for i, a in enumerate(argv):
        if a == "--dict":
            dict_path = argv[i + 1]

    d = {}
    order = []
    for line in io.open(dict_path, encoding="utf-8"):
        if "\t" in line:
            k, v = line.rstrip("\n").split("\t", 1)
            if k and v:
                d[k] = v
                order.append(k)

    added = updated = refused = 0
    problems = []
    for lineno, line in enumerate(io.open(src, encoding="utf-8"), 1):
        line = line.rstrip("\n")
        if not line.strip() or line.startswith("#"):
            continue
        parts = line.split("\t")
        if len(parts) < 2:
            continue
        en, zh = parts[0], parts[1].rstrip("\r")   # keep leading/trailing spaces: they join fragments
        if parts[0] == "literal" and parts[1] == "译文":
            continue
        if not en or not zh:
            continue
        if CJK.search(en):
            problems.append(f"{lineno}: 英文侧含中文: {en[:40]!r}")
            refused += 1
            continue
        if '"' in zh or re.search(r"\\\\(?!n|t)", zh):
            problems.append(f"{lineno}: 译文含引号/非法反斜杠，需改代码: {en[:40]!r}")
            refused += 1
            continue
        if "\t" in zh or "\n" in zh:
            problems.append(f"{lineno}: 译文含制表符/换行: {en[:40]!r}")
            refused += 1
            continue
        if sorted(PH.findall(en)) != sorted(PH.findall(zh)):
            problems.append(
                f"{lineno}: 占位符不一致 {PH.findall(en)} vs {PH.findall(zh)}: {en[:40]!r}")
            refused += 1
            continue
        if en in d:
            if d[en] != zh:
                updated += 1
                d[en] = zh
        else:
            added += 1
            d[en] = zh
            order.append(en)

    print(f"added {added}, updated {updated}, refused {refused}, dict {len(d)}")
    for p in problems[:20]:
        print("  !", p)
    if dry:
        print("dry run: dictionary not written")
        return 0
    if not (added or updated):
        print("nothing to write")
        return 0
    backup = dict_path + ".bak"
    shutil.copyfile(dict_path, backup)
    with io.open(dict_path, "w", encoding="utf-8", newline="\n") as f:
        for k in order:
            f.write(k + "\t" + d[k] + "\n")
    print(f"written {dict_path} (backup {os.path.basename(backup)})")
    return 0


if __name__ == "__main__":
    sys.exit(main())
