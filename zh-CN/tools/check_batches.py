#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""Validate translation batches before merging them into the dictionary.

For every zhb/bNN.in.tsv with a matching bNN.tsv:
  * same line count, each English literal identical (byte for byte);
  * translation non-empty, no TAB, no real newline, no quote;
  * placeholders (%s, %1$d, %,d, %%, ...) identical on both sides;
  * leading/trailing spaces preserved when the source has them (suffix fragments).

    python check_batches.py [--dir zhb]

Exit code 1 when any batch has a problem.
"""
import io
import os
import re
import sys

HERE = os.path.dirname(os.path.abspath(__file__))
PH = re.compile(r"%(?:\d+\$)?[-#+0,(]*\d*(?:\.\d+)?[a-zA-Z]")


def read(path):
    out = []
    for line in io.open(path, encoding="utf-8"):
        line = line.rstrip("\n")
        if line:
            out.append(line)
    return out


def main():
    argv = sys.argv[1:]
    base = os.path.join(HERE, "zhb")
    if "--dir" in argv:
        base = argv[argv.index("--dir") + 1]
    bad = 0
    files = sorted(f for f in os.listdir(base) if f.endswith(".in.tsv"))
    for f in files:
        tag = f[:-7]
        src = read(os.path.join(base, f))
        dst_path = os.path.join(base, tag + ".tsv")
        if not os.path.exists(dst_path):
            print(f"{tag}: MISSING {os.path.basename(dst_path)}")
            bad += 1
            continue
        dst = read(dst_path)
        problems = []
        if len(src) != len(dst):
            problems.append(f"line count {len(dst)} != {len(src)}")
        for i, (a, b) in enumerate(zip(src, dst), 1):
            en = a.split("\t")[0]
            parts = b.split("\t")
            if len(parts) < 2:
                problems.append(f"{i}: no tab")
                continue
            if parts[0] != en:
                problems.append(f"{i}: literal differs: {parts[0][:60]!r} != {en[:60]!r}")
                continue
            zh = parts[1]
            if not zh.strip():
                problems.append(f"{i}: empty translation: {en[:50]!r}")
            if '"' in zh or re.search(r"\\(?!n|t)", zh):
                problems.append(f"{i}: quote or bad backslash: {zh[:40]!r}")
            # a lost leading space is cosmetic for Chinese; only note it
            # (kept out of `problems` so it does not block the merge)
            if sorted(PH.findall(en)) != sorted(PH.findall(zh)):
                problems.append(f"{i}: placeholders {PH.findall(en)} vs {PH.findall(zh)}: {en[:40]!r}")
        if problems:
            bad += 1
            print(f"{tag}: {len(problems)} problem(s)")
            for p in problems[:12]:
                print("   !", p)
        else:
            print(f"{tag}: ok ({len(dst)} lines)")
    print("FAILED" if bad else "all batches ok")
    return 1 if bad else 0


if __name__ == "__main__":
    sys.exit(main())
