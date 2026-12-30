#!/usr/bin/env python3
"""Replay the zh-CN localization on top of the upstream source tree.

Run from anywhere; paths resolve relative to this repository root.
    python zh-CN/tools/replay_localization.py

It runs, in order:
    patch_java.py dict_final.tsv   dictionary -> Java literals
    patch_xml.py                   strings.xml + AndroidManifest activity labels
    localize_advanced.py           advanced_settings.tsv player-facing rows
    localize_fixups.py             order/concatenation/resource-name/HTTP fixes

To re-localize a newer upstream, first restore the upstream files:
    git checkout <upstream-tag> -- app/src peanuts-docs/reference/advanced_settings.tsv
"""
import os
import subprocess
import sys

here = os.path.dirname(os.path.abspath(__file__))
steps = [
    ["patch_java.py", os.path.join(here, "dict_final.tsv")],
    ["patch_xml.py"],
    ["localize_advanced.py"],
    ["localize_fixups.py"],
]
for step in steps:
    script = os.path.join(here, step[0])
    print("==>", step[0])
    rc = subprocess.call([sys.executable, script] + step[1:])
    if rc != 0:
        raise SystemExit("%s failed (exit %d)" % (step[0], rc))
print("localization replayed")
