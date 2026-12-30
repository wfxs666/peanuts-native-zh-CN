#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""Post-patch fixups for the Peanuts Native Chinese build (0.2.0-zh.6).

Run AFTER patch_java.py + patch_xml.py, on the upstream checkout:

    python localize_fixups.py <src/main/java root>

It repairs strings that must NOT be translated (resource keys) and rewrites
composed UI text that a literal-by-literal dictionary cannot reorder:
  * Themes.style(): PeanutsColors style names must stay English (translated
    names made every theme's colour style resolve to 0: the app fell back to
    a purple/magenta palette).
  * Themes.colours(): the custom accent style name ends in Light/Dark, not
    浅色/Dark.
  * HomeViews.playLine(): "已游玩 18 分钟 · 上次 不到一分钟" order.
  * Library.playText(): bold follows the numbers (odd segments now).
  * CheatsPage: "已开启 3/10 金手指" instead of "3 of 10 cheats 于".
  * A handful of full sentences the dictionary left in English.
Every replacement is a no-op when its source text is absent, so re-running
it after a new patch pass is safe.
"""
import io
import os
import re
import sys

root = sys.argv[1] if len(sys.argv) > 1 else os.path.normpath(os.path.join(os.path.dirname(os.path.abspath(__file__)), "..", "..", "app", "src", "main", "java"))


def read(rel):
    return io.open(os.path.join(root, rel), encoding="utf-8").read()


def write(rel, text):
    io.open(os.path.join(root, rel), "w", encoding="utf-8", newline="\n").write(text)


def sub(rel, pattern, repl, flags=0, count=0):
    t = read(rel)
    new, n = re.subn(pattern, repl, t, count=count, flags=flags)
    if n:
        write(rel, new)
    return n

def lit(rel, pairs):
    t = read(rel)
    n = 0
    for old, new in pairs:
        if old in t:
            t = t.replace(old, new)
            n += 1
    if n:
        write(rel, t)
    return n


# ---- 1. Theme colour styles must use their PeanutsColors resource names ----
STYLE_BLOCK = '''    static String style(String k) {
        switch (known(k)) {
            case BLACK: return "Black";
            case AURORA: return "Aurora";
            case CONTOURS: return "Contours";
            case HORIZON: return "Horizon";
            case PAPER: return "Paper";
            case MONO: return "Monochrome";
            case FROST: return "Frost";
            case IRIDESCENT: return "Iridescent";
            case GLASS: return "Glass";
            case GAMEART: return "GameArt";
            case WINTER: return "Winter";
            case CUSTOM: return "Custom";
            default: return "Classic";
        }
    }'''

t = read("dev/peanuts/ui/Themes.java")
m = re.search(r"    static String style\(String k\) \{.*?\n    \}", t, re.S)
if m and m.group(0) != STYLE_BLOCK:
    write("dev/peanuts/ui/Themes.java", t[:m.start()] + STYLE_BLOCK + t[m.end():])
lit("dev/peanuts/ui/Themes.java", [
    ('? "浅色" : "Dark"', '? "Light" : "Dark"'),
])

# ---- 2. HomeViews.playLine: label first, numbers bold (consumers updated) ----
t = read("dev/peanuts/ui/HomeViews.java")
m = re.search(r"    static String\[\] playLine\(long ms, long lastRun\) \{.*?\n    \}", t, re.S)
PLAY = '''    static String[] playLine(long ms, long lastRun) {
        if (ms <= 0) return new String[] {"", "", "", ""};
        return new String[] {"已游玩 ", PlayLedger.text(ms), lastRun > 0 ? "上次 " : "", lastRun > 0 ? PlayLedger.text(lastRun) : ""};
    }'''
if m and m.group(0) != PLAY:
    write("dev/peanuts/ui/HomeViews.java", t[:m.start()] + PLAY + t[m.end():])

# Library: bold/colour follow odd segments, and the compact row joins label+number
lib = "dev/peanuts/ui/Library.java"
sub(lib, r"i % 2 == 0 \? R\.color\.bn_text : R\.color\.bn_text_2", "i % 2 == 1 ? R.color.bn_text : R.color.bn_text_2", count=1)
sub(lib, r"if \(i % 2 == 0\) sb\.setSpan", "if (i % 2 == 1) sb.setSpan", count=1)
lit(lib, [
    ('HomeViews.playLine(e.ms, e.lastRun)[0] + "游玩"',
     'HomeViews.playLine(e.ms, e.lastRun)[0] + HomeViews.playLine(e.ms, e.lastRun)[1]'),
])

# ---- 3. Cheats summary row: "已开启 3/10 金手指", "2 个模组" ----
t = read("dev/peanuts/mods/CheatsPage.java")
line = 'return PUi.joined(n == 0 ? null : on > 0 ? "已开启 " + on + "/" + n + " 金手指" : n + " 个金手指", mods == 0 ? null : mods + " 个模组");'
new, n = re.subn(r"return PUi\.joined\(n == 0 \? null : .*?\);\n", line + "\n", t, count=1)
if n:
    write("dev/peanuts/mods/CheatsPage.java", new)

# ---- 4. Full sentences the dictionary did not reach ----
lit("dev/peanuts/ui/ThemePage.java", [(
    '"A tap uses the theme at once; Custom opens its own page. Classic is the app\'s own look."',
    '"点一下即立即应用主题；自定义会打开它自己的页面。经典就是应用本身的外观。"',
)])
lit("dev/peanuts/app/AdvancedPage.java", [(
    '"Every switch starts at Auto: nothing is written and the app decides. A change applies at the next start; a line in env.txt or Extra environment wins."',
    '"每个开关默认为自动：不写入任何东西，由应用自己决定。改动在下次启动时生效；env.txt 或“额外环境变量”中的一行优先。"',
)])
for rel in ("dev/peanuts/app/GameSettings.java", "dev/peanuts/app/MainActivity.java"):
    lit(rel, [('"Search every switch; each starts at Auto"', '"搜索全部开关；每个默认为自动"')])
lit("dev/peanuts/app/MainActivity.java", [
    ('"Remove leftovers and old files; never saves"', '"清除残留和旧文件；绝不动存档"'),
    ('"Needs no game"', '"无需游戏"'),
    ('"Ported from Eden (GPL-3.0-or-later). Lossless.dll is yours; it is never part of the app."',
     '"移植自 Eden（GPL-3.0-or-later）。Lossless.dll 是你自己的文件，从不属于本应用。"'),
])

# ---- 5. Hard-coded character offsets that a translated prefix would break ----
# Library: the build chip's count was coloured from index 9 ("Building " is nine
# characters).  "构建中 " is four, so setSpan(9, s.length()) threw
# IndexOutOfBoundsException: setSpan (9 ... 5) has end before start -> the app
# crashed in MainActivity.onCreate (0.2.0-zh.6-remote).  Derive the offset.
lib = "dev/peanuts/ui/Library.java"
t = read(lib)
if "String buildPref =" not in t:
    m = re.search(r'SpannableString s = new SpannableString\(("(?:[^"\\]|\\.)*")\s*\+\s*building\);', t)
    if m:
        pref = m.group(1)
        t = (t[:m.start()]
             + "String buildPref = " + pref + ";\n            SpannableString s = new SpannableString(buildPref + building);"
             + t[m.end():])
if "String buildPref =" in t:
    # 0.2.3 upstream renamed the colour resource (bn_banana -> pn_primary): match any R.color name
    t, _n = re.subn(r'(setSpan\(new ForegroundColorSpan\(PUi\.col\(a, R\.color\.\w+\)\)),\s*\d+,\s*s\.length\(\)',
                    r'\1, buildPref.length(), s.length()', t, count=1)
    write(lib, t)

# ---- 6. "Space" is storage, not whitespace; and the space card's wording ----
lit("dev/peanuts/ui/GameSheet.java", [
    ('"空格"', '"存储空间"'),
    ('"构建的去处：它的 .nup 和它的包。默认是设置 › 游戏库的第一个构建 "',
     '"构建的去处：它导入的 .nup 和它生成的包。默认是「设置 › 游戏库」里的第一个构建"'),
    ('"folder; Add folder there adds another."', '"文件夹；在那里点「添加文件夹」可以再加一个。"'),
    ('". " + SpaceEstimate.words(free) + " 在那里可用。"',
     '"；当前可用 " + SpaceEstimate.words(free) + "。"'),
    ('"构建需要什么：它导入的 .nup 和它生成的包，一个粗略的 "',
     '"构建需要什么：它导入的 .nup 以及生成的包，只是粗略估计。"'),
    ('"估计值。警告从不会阻止「构建」：构建会在导入前自行检查空间。"',
     '"警告不会阻止「构建」：构建开始前会自己检查可用空间。"'),
])
lit("dev/peanuts/ui/SettingsSections.java", [
    ('"空格"', '"存储空间"'),
    ('new Group("图片", r("主机模式"', 'new Group("画面", r("主机模式"'),
])

# ---- 7. Leftovers seen on the 0.2.1 device build (zh.3) ----
lit("dev/peanuts/app/GameSettings.java", [
    ('"How far the phone\'s gyro turns the aim; from the next start"',
     '"手机陀螺仪控制瞄准的幅度；下次启动生效"'),
    ('"The game\'s own frames only"', '"仅使用游戏自身的帧"'),
])
lit("dev/peanuts/app/PadMap.java", [
    ('return own ? s : "As in Settings: " + (s.equals("默认") ? "no buttons moved" : s);',
     'return own ? s : "同设置：" + (s.equals("默认") ? "未改动按键" : s);'),
    ('return changed == 0 ? "自定义（同默认）" : "自定义（" + changed + " button" + (changed == 1 ? "" : "s") + " 已移动）";',
     'return changed == 0 ? "自定义（同默认）" : "自定义（已改 " + changed + " 个按键）";'),
    ('return b.length() > 0 ? b.toString() : "nothing";', 'return b.length() > 0 ? b.toString() : "无";'),
])
# The peanuts flavor overrides main's strings.xml: this one was still English.
p = os.path.abspath(os.path.join(root, *[".."] * 4,
                               "app/src/main/res/values/peanuts_ingame.xml"))
if os.path.exists(p):
    t = io.open(p, encoding="utf-8").read()
    t2 = t.replace(
        "Cheat list in the quick menu (Cheats tab). Cheated values are stored when the game saves",
        "游戏内快捷菜单（金手指标签页）里的金手指列表。存档时被修改的数值会被保存")
    if t2 != t:
        io.open(p, "w", encoding="utf-8", newline="\n").write(t2)
        print("peanuts_ingame.xml: cheats_on")


# ---- 8. The 53 strings audit_todo still listed after zh.4 (zh.5) ----
# Every sentence here was half English because the dictionary translated the
# pieces around a literal that could not stand alone.  The [RED] lines keep
# their prefix: the game panel and LogDigest read it to colour the line.

# 8a. A count or a name inside a sentence: move the Chinese around it.
lit("dev/peanuts/app/EmulatorSave.java", [
    ('(f.files == 1 ? " file, " : " files, ")', '" 个文件，"'),
    ('"User " + f.user.substring(0, 8).toUpperCase(Locale.ROOT) + "…"',
     '"用户 " + f.user.substring(0, 8).toUpperCase(Locale.ROOT) + "…"'),
])
lit("dev/peanuts/ui/HomeViews.java", [
    ('lastRun > 0 ? "上次 " : ""', 'lastRun > 0 ? "上次游玩 " : ""'),
])
lit("dev/peanuts/ui/GameSheet.java", [
    ('"One .nup for all of its games first, " + forAll',
     '"先为它的所有游戏生成一个 .nup，" + forAll'),
])
lit("dev/peanuts/pack/FirstImport.java", [
    ('"Choose " + made + " under Update, then import the pack again."',
     '"在「更新」下选择 " + made + "，然后重新导入套件。"'),
    ('"导入由以下内容制作的包 " + uses + "."', '"请导入由 " + uses + " 制作的套件。"'),
    ('"导入由以下内容制作的包 " + uses + "，或添加 " + made + " 到你的更新文件夹。"',
     '"请导入由 " + uses + " 制作的套件，或把 " + made + " 添加到你的更新文件夹。"'),
    ('"该包来自 " + made + " of " + g.name + "，而构建会使用 " + uses + " 在此处。 "',
     '"该套件由 " + made + " 制作（游戏 " + g.name + "），构建会使用 " + uses + "。 "'),
])
lit("dev/peanuts/companion/CompanionImport.java", [
    ('" version " + result.version + " 已经安装，适用于 "',
     '" 版本 " + result.version + " 已安装，用于 "'),
    ('"已更新 " + info.label() + " to version " + result.version + "，用于 " + game + "."',
     '"已将 " + info.label() + " 更新到版本 " + result.version + "，用于 " + game + "。"'),
    ('"已更新 " + info.label() + " 从版本 " + result.was + " to " + result.version + "，用于 " + game + "."',
     '"已将 " + info.label() + " 从版本 " + result.was + " 更新到 " + result.version + "，用于 " + game + "。"'),
    ('"已安装较旧的版本 " + result.version + " of " + info.label() + " for " + game + "。',
     '"已为 " + game + " 安装 " + info.label() + " 的较旧版本 " + result.version + "。'),
    ('"，版本 " + result.version + "，用于 " + game + "."',
     '"，版本 " + result.version + "，用于 " + game + "。"'),
])

# 8b. Dialogs and toasts.
lit("dev/peanuts/app/DefaultSaves.java", [
    ('"The save was not copied: " + e', '"存档未复制：" + e'),
    ('r.stop = label(e) + " is running, or a backup or restore of its save is: stop it first. " + NOT_CHANGED;',
     'r.stop = label(e) + " 正在运行，或者它的存档正在备份/恢复：请先停止。 " + NOT_CHANGED;'),
    ('r.stop = label(e) + "\'s two saves could not be compared (" + x.getMessage() + "). " + NOT_CHANGED;',
     'r.stop = "无法比较 " + label(e) + " 的两个存档（" + x.getMessage() + "）。 " + NOT_CHANGED;'),
    ('r.stop = "正在复制 " + label(e) + "\'s save failed (" + x.getMessage() + "). " + NOT_CHANGED + " What was copied stays in " + dst.getParent() + ".";',
     'r.stop = "复制 " + label(e) + " 的存档失败（" + x.getMessage() + "）。 " + NOT_CHANGED + " 已复制的内容仍在 " + dst.getParent() + "。";'),
])
lit("dev/peanuts/app/GameActivity.java", [
    ('"已从以下位置复制一次 " + old + " (" + r.copied.files + " files, " + SaveStore.size(r.copied.bytes) + ", checked); that folder is kept as it was"',
     '"已从 " + old + " 复制一次（" + r.copied.files + " 个文件，" + SaveStore.size(r.copied.bytes) + "，已校验）；该文件夹保持原样"'),
    ('"Your save was copied into " + into + " (" + app + " )。旧文件夹 " + old + " 保持原样。"',
     '"存档已复制到 " + into + "（" + app + "）。旧文件夹 " + old + " 保持原样。"'),
    ('"not copied into " + into + " (" + r.message + "）：本次启动会游玩 " + old + "; the next start tries again"',
     '"未能复制到 " + into + "（" + r.message + "）：本次启动会游玩 " + old + "；下次启动会再试"'),
    ('"Your save could not be copied into " + into + " (" + r.message + " )。本次启动会原地运行它，" + old + "."',
     '"存档无法复制到 " + into + "（" + r.message + "）。本次启动会原地运行它：" + old + "。"'),
    ('"图片： " + (stretch ? "stretched" : "fitted") + " at " + sz + " %（游戏内面板）"',
     '"画面：" + (stretch ? "拉伸" : "适应") + " " + sz + " %（游戏内面板）"'),
])
lit("dev/peanuts/app/TouchSkins.java", [
    ('setTitle("替换 " + old.name + "?")', 'setTitle("替换 " + old.name + "？")'),
    ('"The skin " + old.name + (old.version != null ? " " + old.version : "") + " on this device becomes " + s.name',
     '"此设备上的皮肤 " + old.name + (old.version != null ? " " + old.version : "") + " 将变为 " + s.name'),
    ('s.name + " imported and in use"', 's.name + " 已导入并使用中"'),
])
lit("dev/peanuts/app/TouchPage.java", [
    ('"The skin " + key + " 无法使用： "', '"皮肤 " + key + " 无法使用："'),
])
lit("dev/peanuts/app/TouchControls.java", [
    ('"Remove the layout " + s.active.name + "?"', '"移除布局 " + s.active.name + "？"'),
    ('"This game uses its layout " + Presets.remove(s).active.name + " instead."',
     '"此游戏将改用布局 " + Presets.remove(s).active.name + "。"'),
    ('note("on-screen controls: this game\'s layout " + (s.active == null ? "(none)" : s.active.name) + ", " + s.others.size() + " more kept");',
     'note("屏幕控件：此游戏的布局 " + (s.active == null ? "（无）" : s.active.name) + "，另保留 " + s.others.size() + " 个");'),
    ('body.note("Color: " + (c.color == null ? "同其他" : c.color));',
     'body.note("颜色：" + (c.color == null ? "同其他" : c.color));'),
    ('setTitle(title + ": look")', 'setTitle(title + "：外观")'),
    ('TouchColors.pick(getContext(), title + ": color",', 'TouchColors.pick(getContext(), title + "：颜色",'),
])
lit("dev/peanuts/ui/ModCatalogUi.java", [
    ('"No app here opens web pages. Open " + link + " on another device."',
     '"此设备上没有应用能打开网页。请在另一台设备上打开 " + link + "。"'),
])
lit("dev/peanuts/touch/Pnc.java", [
    ('damaged("its controls.json is not readable")', 'damaged("其 controls.json 无法读取")'),
])
lit("dev/peanuts/ui/SettingsPage.java", [
    ('"，Peanuts Native。 "', '"，花生壳。"'),
])

# 8c. Panel notes ([RED] prefix kept: it is what colours the line).
lit("dev/peanuts/app/GameActivity.java", [
    ('"[RED] env.txt: "', '"[RED] env.txt："'),
    ('"[RED] env: " + msg', '"[RED] env：" + msg'),
    ('"[RED] picture: the setting could not be sent to the game ("', '"[RED] 画面：设置无法发送到游戏（"'),
    ('"); it applies at the next start"', '"），将在下次启动时生效"'),
    ('"; DM_SAVE is taken from env-<title ID>.txt only"', '"；DM_SAVE 只从 env-<title ID>.txt 读取"'),
])
lit("dev/peanuts/app/CrtFilter.java", [
    ('"[RED] CRT filter: the setting could not be sent to the game ("', '"[RED] CRT 滤镜：设置无法发送到游戏（"'),
])
lit("dev/peanuts/app/GameUpscaler.java", [
    ('"[RED] game upscaler: the setting could not be sent to the game ("', '"[RED] 超分：设置无法发送到游戏（"'),
])
lit("dev/peanuts/app/SceneRes.java", [
    ('"[RED] [nxlaunch] scene resolution "', '"[RED] [nxlaunch] 场景分辨率 "'),
    ('"[nxlaunch] scene resolution " + p.name', '"[nxlaunch] 场景分辨率 " + p.name'),
])
lit("dev/peanuts/app/InGamePanel.java", [
    ('"[RED] [peanuts] in-game save backup: "', '"[RED] [peanuts] 游戏内存档备份："'),
    ('"从游戏菜单备份的存档： " + done.files + " files, " + done.bytes + " bytes"',
     '"从游戏菜单备份的存档：" + done.files + " 个文件，" + done.bytes + " 字节"'),
    ('"[RED] [peanuts] the bottom screen\'s menu could not open: "', '"[RED] [peanuts] 下屏菜单无法打开："'),
])
lit("dev/peanuts/app/SaveGuard.java", [
    ('"存档保护：游戏已保存，已备份（" + b.files + " files, " + b.bytes + " 字节)"',
     '"存档保护：游戏已保存，已备份（" + b.files + " 个文件，" + b.bytes + " 字节）"'),
    ('"[RED] [peanuts] save guard: "', '"[RED] [peanuts] 存档保护："'),
])
lit("dev/peanuts/app/TextInput.java", [
    ('"[RED] keyboard: minimum length "', '"[RED] 键盘：最小长度 "'),
    ('"[RED] keyboard: the game\'s screen closed while its input box was up: the game gets a cancel"',
     '"[RED] 键盘：游戏画面在输入框显示期间关闭，游戏将收到取消"'),
])
lit("dev/peanuts/app/UserPicker.java", [
    ('"[RED] user selector: the game\'s screen closed while it was up: the game gets a cancel"',
     '"[RED] 用户选择器：游戏画面在其显示期间关闭，游戏将收到取消"'),
])
lit("dev/peanuts/app/CtrlScreen.java", [
    ('"[RED] controller applet: the game\'s screen closed while it was up: the game gets a cancel"',
     '"[RED] 手柄小程序：游戏画面在其显示期间关闭，游戏将收到取消"'),
])

# 8d. The advanced page's "try this if" line: "请尝试 模型…" read as one run-on.
lit("dev/peanuts/app/AdvancedPage.java", [
    ('"如果出现以下情况，请尝试 " + r.tryIf + "."', '"如果出现以下情况：" + r.tryIf + "。"'),
    ('"For " + name + " only; these win over Settings > Advanced. Auto writes nothing. A change applies at the next start."',
     '"仅对 " + name + " 生效；这些会覆盖「设置 › 高级」里的值。自动不写入任何内容，改动在下次启动时生效。"'),
    ('"自动： " + r.deflt + (glob != null ? "。设置： " + r.optionLabel(glob) + "." : ".")',
     '"自动：" + r.deflt + (glob != null ? "。设置：" + r.optionLabel(glob) + "。" : "。")'),
    ('"自动" + (r.deflt.isEmpty() ? "" : ": " + r.deflt)', '"自动" + (r.deflt.isEmpty() ? "" : "：" + r.deflt)'),
])
# 8e. Mixed-count units and the cheat-source failure sentence.
lit("dev/peanuts/app/SaveUi.java", [
    ('b.files + " files, " + SaveStore.size(b.bytes)', 'b.files + " 个文件，" + SaveStore.size(b.bytes)'),
])
lit("dev/peanuts/mods/CheatsPage.java", [
    ('"无法切换 " + name + (on ? " 关闭" : " 于") + "。其文件保持原样。"',
     '"无法" + (on ? "关闭 " : "开启 ") + name + "。其文件保持原样。"'),
])


print("localize_fixups: done")


# ---- 12. short connectors a literal dictionary cannot translate ----
FIX = [
    ("dev/peanuts/launch/PlayTime.java", [
        ('" across "', '"\uff0c\u5171 "'),
    ]),
    ("dev/peanuts/build/BuildQueue.java", [
        ('":00 to "', '":00 \u81f3 "'),
        ('"Overnight is on. The next build starts at " + NIGHT_FROM + ":00."',
         '"\u591c\u95f4\u6784\u5efa\u5df2\u5f00\u542f\u3002\u4e0b\u4e00\u6b21\u6784\u5efa\u5c06\u5728 " + NIGHT_FROM + ":00 \u5f00\u59cb\u3002"'),
    ]),
    ("dev/peanuts/ctl/CompanionCmd.java", [
        (' + " to " + ', ' + " \u81f3 " + '),
    ]),
]
for rel, pairs in FIX:
    n = lit(rel, pairs)
    print(rel, "fixed", n)


n = sub("dev/peanuts/ctl/CompanionCmd.java", r'" to "', '" \u81f3 "', count=1)
print("CompanionCmd to ->", n)


# ---- 13. 0.2.2.1: HTTP header names were translated by the dictionary; restore the real ones ----
HEADER_FIX = [
    ("dev/peanuts/app/DriverFetch.java", [('setRequestProperty("接受"', 'setRequestProperty("Accept"')]),
    ("dev/peanuts/app/ReleaseImages.java", [('setRequestProperty("接受"', 'setRequestProperty("Accept"')]),
    ("dev/peanuts/app/Updater.java", [('setRequestProperty("接受"', 'setRequestProperty("Accept"')]),
    ("dev/peanuts/companion/Catalog.java", [('setRequestProperty("接受"', 'setRequestProperty("Accept"')]),
    ("dev/peanuts/online/NextendoApi.java", [('setRequestProperty("接受"', 'setRequestProperty("Accept"')]),
    ("dev/peanuts/ui/DriverActivity.java", [('setRequestProperty("接受"', 'setRequestProperty("Accept"')]),
    ("dev/peanuts/update/HttpWeb.java", [('setRequestProperty("接受"', 'setRequestProperty("Accept"'),
                                          ('setRequestProperty("范围"', 'setRequestProperty("Range"')]),
]
for rel, pairs in HEADER_FIX:
    n = lit(rel, pairs)
    print(rel, "header fixed", n)

# ---- 14. names shown only in one screen; the dictionary cannot tell them apart ----
lit("dev/peanuts/mii/MiiActivity.java", [
    ('"Red", "橙色", "黄色", "浅绿色", "绿色", "Blue", "浅蓝色", "Pink", "紫色", "棕色", "白色", "黑色"',
     '"红色", "橙色", "黄色", "浅绿色", "绿色", "蓝色", "浅蓝色", "粉色", "紫色", "棕色", "白色", "黑色"'),
])
lit("dev/peanuts/users/UserPictures.java", [
    ('{"Blue", "绿色", "Rose", "琥珀", "紫罗兰", "棕色", "Teal", "Rust"}',
     '{"蓝色", "绿色", "玫瑰", "琥珀", "紫罗兰", "棕色", "青色", "铁锈"}'),
])
lit("dev/peanuts/ui/CustomTheme.java", [
    ('{"石板色", "Teal", "Pine", "青铜", "砖块", "Plum", "Iris", "石墨色", "Mist", "Sand", "Sage", "Rose"}',
     '{"石板色", "青色", "松绿", "青铜", "砖块", "梅紫", "鸢尾", "石墨色", "薄雾", "沙色", "鼠尾草绿", "玫瑰"}'),
])
lit("dev/peanuts/ui/StatsView.java", [
    ('String[] names = {"简单", "Full"};', 'String[] names = {"简单", "完整"};'),
])
lit("dev/peanuts/overlay/HudSettings.java", [
    ('new String[] {"最小", "正常", "Full", "自定义"}', 'new String[] {"最小", "正常", "完整", "自定义"}'),
])
lit("dev/peanuts/local/RoomsView.java", [
    ('return room.joinable() ? null : "Full";', 'return room.joinable() ? null : "满员";'),
])
lit("dev/peanuts/local/LocalText.java", [
    ('MARK_FULL = "Full"', 'MARK_FULL = "满员"'),
])

# ---- 15. 0.2.2.1: visible leftover English connector " from " in two lines ----
lit("dev/peanuts/ui/LibrarySettings.java", [
    ('" from " + fw', '"，来自 " + fw'),
])
lit("dev/peanuts/ui/UpdatePage.java", [
    ('+ " from " + o.sourceName + ". 游戏、', '+ " 来自 " + o.sourceName + "。游戏、'),
])
