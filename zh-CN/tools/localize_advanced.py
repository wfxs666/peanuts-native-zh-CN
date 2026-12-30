#!/usr/bin/env python
# -*- coding: utf-8 -*-
"""Translate the advanced-settings rows that players see (friendly + advanced).

`peanuts-docs/reference/advanced_settings.tsv` is copied into the APK as
assets/advanced/advanced_settings.tsv at every build (android/app/build.gradle), and
AdvancedTable.java shows its rows on Settings > Advanced. The developer/internal rows
stay English on purpose: they are diagnostics, hidden unless the Developer switch is on.

Idempotent: running it twice changes nothing. Verify with --check.

    python localize_advanced.py [--check]
"""
import io
import os
import sys

TSV = os.path.normpath(os.path.join(os.path.dirname(os.path.abspath(__file__)), "..", "..", "peanuts-docs", "reference", "advanced_settings.tsv"))
HEADER = "name\ttier\tarea\tlabel\ttry_if\ttype\tchoices\tdefault\tscope\twarn\towner\tprofile_key\tgames\tfixes\treason"

# name -> {column: Chinese}. Columns not named here are left as upstream wrote them.
T = {
    "DM_FPS_LIMIT": {"area": "性能", "label": "帧率上限"},
    "DM_FPS_TARGET": {"area": "性能", "label": "帧率上限"},
    "DM_LANG": {"area": "游戏", "label": "游戏语言"},
    "DM_LSFG_MIN_FPS": {
        "area": "性能", "label": "帧生成下限",
        "try_if": "游戏运行缓慢时生成的帧画面会变差（调高）；0 表示始终生成",
        "default": "30 fps",
    },
    "DM_MEM_FILEBACK": {"area": "内存", "label": "内存节省"},
    "DM_MOTION_SENS": {"area": "输入", "label": "体感灵敏度"},
    "DM_NVN_GPU_TS": {"area": "性能", "label": "GPU 时序"},
    "DM_RUMBLE": {"area": "输入", "label": "振动"},
    "DM_VK_CLASSIC_RP": {"area": "性能", "label": "经典渲染通道"},
    "DM_VK_DRIVER": {"area": "图形", "label": "GPU 驱动"},
    "DM_VK_IMG_LIMIT_MB": {
        "area": "内存", "label": "纹理缓存上限",
        "try_if": "游戏因内存不足被杀（调低），或纹理反复重载（调高）",
        "default": "按空闲内存推算",
        "warn": "上限过高会让 Android 杀掉游戏。",
    },
    "DM_VK_IMG_PSI": {
        "area": "内存", "label": "内存压力保护",
        "try_if": "手机仍有空闲内存却反复重载纹理、卡顿（关闭则恢复旧行为）",
        "choices": "关=0;开=1",
        "default": "开：Android 内存吃紧时收缩纹理缓存",
    },
    "DM_VK_INSTANCE": {"area": "性能", "label": "实例化绘制"},
    "DM_VK_MESH_PREPASS_SKIP": {
        "area": "图形", "label": "网格预通道变通方案",
        "try_if": "模型上出现尖刺或闪烁（针对高通驱动的变通方案）",
        "choices": "关=0;开=1",
        "default": "高通驱动且其网格着色器开启时开，否则关",
    },
    "DM_VK_PSO_ASYNC": {"area": "性能", "label": "后台管线"},
    "DM_VK_TEX_SOFT": {
        "area": "内存", "label": "柔和纹理",
        "try_if": "游戏内存不足；大纹理会丢失最细一级、略微变柔和",
        "choices": "关=0;开=1",
        "default": "由游戏配置决定",
        "warn": "纹理会略微变柔和。并非每款游戏都实测过。",
    },
    "DM_VK_TEX_SOFT_LEVELS": {
        "area": "内存", "label": "柔和纹理级别",
        "try_if": "开启柔和纹理后游戏仍然内存不足（级别越多省得越多，纹理也越柔和）",
        "choices": "1 级=1;2 级=2;3 级=3",
        "default": "1 级",
        "warn": "级别越多，纹理越柔和。",
    },
    "DM_VK_VEGETATION": {"area": "图形", "label": "完整植被"},
}

COLS = HEADER.split("\t")


def main():
    check = "--check" in sys.argv
    text = io.open(TSV, encoding="utf-8", newline="").read()
    lines = text.split("\n")
    hi = next(i for i, l in enumerate(lines) if not l.startswith("#") and l.strip())
    if lines[hi] != HEADER:
        print("header changed upstream:", lines[hi])
        return 2
    out, changed, unknown = [], 0, set()
    for i, l in enumerate(lines):
        if i <= hi or not l.strip():
            out.append(l)
            continue
        f = l.split("\t")
        if len(f) == len(COLS) and f[0] in T:
            for col, val in T[f[0]].items():
                j = COLS.index(col)
                if f[j] != val:
                    changed += 1
                    f[j] = val
            if f[1] not in ("friendly", "advanced"):
                print("unexpected tier for", f[0], f[1])
        out.append("\t".join(f))
    for name in T:
        if not any(l.split("\t")[0] == name for l in out[hi + 1:]):
            unknown.add(name)
    if unknown:
        print("rows missing upstream:", sorted(unknown))
    new = "\n".join(out)
    if check:
        print("changed cells:", changed)
    elif changed or new != text:
        io.open(TSV, "w", encoding="utf-8", newline="").write(new)
        print("changed cells:", changed)
    else:
        print("nothing to do")
    return 0


if __name__ == "__main__":
    sys.exit(main())
