"""Patch android/app/src/main/res/values/strings.xml and AndroidManifest.xml.

Run after patch_java.py; paths resolve relative to this repository root.
"""
import io, os, re

_ROOT = os.path.normpath(os.path.join(os.path.dirname(os.path.abspath(__file__)), '..', '..'))
RES = os.path.join(_ROOT, 'app', 'src', 'main', 'res', 'values', 'strings.xml')
MAN = os.path.join(_ROOT, 'app', 'src', 'main', 'AndroidManifest.xml')

STRINGS = {
    'not_supported_yet': '暂不支持',
    'cheats_title': '金手指',
    'cheats_caution': '游戏存档时，被修改的数值会被保存。',
    'cheats_on': '在游戏内面板（通用）显示金手指列表。存档时被修改的数值会被保存',
    'cheats_off': '无金手指',
    'cheats_files_title': '金手指文件',
    'cheats_files_note': '游戏自带的文件，以及你为本游戏的版本导入的 Atmosphère 格式文件',
    'cheats_shipped': '%1$s（随应用提供）',
    'cheats_shipped_missing': '游戏自带的文件：重新执行「准备」以加入本游戏的包',
    'cheats_import_file': '导入金手指文件…',
    'cheats_export': '导出金手指…',
    'cheats_import_zip': '导入金手指…',
    'cheats_remove': '移除',
    'cheats_imported': '已导入 %1$s。其金手指将在下次启动后列在游戏内面板中。',
    'cheats_refused': '未导入：%1$s',
    'cheats_zip_done': '已导入 %1$d 个金手指文件及金手指开关。',
    'cheats_exported': '金手指已导出。',
}

LABELS = [
    ('Peanuts Miis', 'Peanuts Mii'),
    ('android:label="Picture"', 'android:label="头像"'),
    ("android:label=\"Who's playing?\"", 'android:label="谁在游玩？"'),
    ('android:label="Mii editor"', 'android:label="Mii 编辑器"'),
    ('android:label="Dual-screen companions"', 'android:label="双屏伴侣"'),
    ('android:label="Theme"', 'android:label="主题"'),
    ('android:label="Update"', 'android:label="更新"'),
    ('android:label="Game"', 'android:label="游戏"'),
    ('android:label="GPU driver"', 'android:label="GPU 驱动"'),
    ('android:label="Controllers"', 'android:label="手柄"'),
    ('android:label="Peanuts Native storage"', 'android:label="Peanuts Native 存储"'),
    ('android:label="Add mod"', 'android:label="添加模组"'),
    ('android:label="On-screen controller"', 'android:label="屏幕手柄"'),
    ('android:label="Colors"', 'android:label="颜色"'),
    ('android:label="Edit layout"', 'android:label="编辑布局"'),
]

t = io.open(RES, encoding='utf-8').read()
n = 0
for k, v in STRINGS.items():
    pat = re.compile(r'(<string name="%s">)(.*?)(</string>)' % re.escape(k), re.S)
    def repl(m, v=v):
        return m.group(1) + v + m.group(3)
    t2, c = pat.subn(repl, t)
    if c == 0:
        print('MISSING string', k)
    t = t2
    n += c
io.open(RES, 'w', encoding='utf-8', newline='').write(t)
print('strings.xml replacements', n)

m = io.open(MAN, encoding='utf-8').read()
c2 = 0
for old, new in LABELS:
    if old in m:
        m = m.replace(old, new)
        c2 += 1
    else:
        print('MISSING label', old)
io.open(MAN, 'w', encoding='utf-8', newline='').write(m)
print('manifest labels replaced', c2)
