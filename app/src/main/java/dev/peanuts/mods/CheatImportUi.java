package dev.peanuts.mods;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.net.Uri;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.IOException;
import java.io.OutputStream;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import dev.peanuts.app.CheatsBridge;
import dev.peanuts.app.R;
import dev.peanuts.ui.Feel;
import dev.peanuts.ui.Icons;
import dev.peanuts.ui.PUi;
import dev.peanuts.ui.Sheet;

/**
 * Mods &amp; Cheats › Add (SPEC-mod-menu.md, Package B 2): a file (.zip or .txt) or a folder from this device, read off the UI thread
 * (CheatImport), then one dialog in the app's AlertDialog look: the cheats for the game's version ("Add cheats"), or why not (another version, another game, no
 * build named, nothing found). A pick with romfs or exefs folders, or with files and no cheats at all, is a mod: it goes to the mod import (ModsSection) on the page's Mods tab. Nothing is downloaded.
 * The pickers' results come back through MainActivity.onActivityResult → dev.peanuts.ui.LibrarySettings.result → {@link #result}.
 */
public final class CheatImportUi {
    private CheatImportUi() {}

    public static final int REQ_FILE = CheatsBridge.REQ_FILE, REQ_FOLDER = CheatsBridge.REQ_FOLDER;   // the cheat rows' codes: this page replaces those rows
    private static final int REQ_SAVE = 93;
    private static boolean waiting;   // a pick of this page is open (the rows' sheet uses the same codes)
    private static String saving;     // the source whose zip the open picker is for

    /** Add: a file or a folder */
    public static void add(Activity a, String titleId) {
        Sheet.Body box = new Sheet.Body(a);
        AlertDialog[] d = new AlertDialog[1];
        box.text("来自此设备的此游戏的金手指或模组。Peanuts 从不会下载任何内容。");
        PUi.Setting file = new PUi.Setting(a, "", "一个文件", Feel.row(v -> { d[0].dismiss(); pick(a, false); })).value(".zip 或 .txt 文件").chevron(a);
        Icons.tile((TextView) file.view.getChildAt(0), "list");
        box.row(file.view);
        PUi.Setting folder = new PUi.Setting(a, "", "一个文件夹", Feel.row(v -> { d[0].dismiss(); pick(a, true); })).value("使用 Atmosphère、Eden 或 Ryujinx 文件夹，或某个模组的").chevron(a);
        Icons.tile((TextView) folder.view.getChildAt(0), "folder");
        box.row(folder.view);
        d[0] = PUi.sheet(a, "添加作弊或模组", box).setNegativeButton("取消", null).create();
        Feel.dialog(d[0]);
        d[0].show();
    }

    private static void pick(Activity a, boolean folder) {
        Intent i = folder ? new Intent(Intent.ACTION_OPEN_DOCUMENT_TREE) : new Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("*/*")
                .putExtra(Intent.EXTRA_MIME_TYPES, new String[] {"application/zip", "application/x-zip-compressed", "text/plain", "application/octet-stream"});
        i.putExtra(android.provider.DocumentsContract.EXTRA_INITIAL_URI, Uri.parse("content://com.android.externalstorage.documents/document/primary%3A"));
        try { waiting = true; a.startActivityForResult(i, folder ? REQ_FOLDER : REQ_FILE); }
        catch (android.content.ActivityNotFoundException e) { dev.peanuts.ui.Toasts.makeText(a, "此设备没有文件选择器。", Toast.LENGTH_LONG).show(); }
    }

    /** A source's sheet › Save as a ZIP: the system's file picker makes the file, named as the source so an import names it the same ({@link #save}) */
    static void saveZip(Activity a, CheatSources.Source s) {
        saving = s.id;
        Intent i = new Intent(Intent.ACTION_CREATE_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("application/zip")
                .putExtra(Intent.EXTRA_TITLE, s.name.replaceAll("[\\\\/:*?\"<>|\\p{Cntrl}]", "-") + ".zip");
        try { a.startActivityForResult(i, REQ_SAVE); }
        catch (android.content.ActivityNotFoundException e) { dev.peanuts.ui.Toasts.makeText(a, "此设备没有文件选择器。", Toast.LENGTH_LONG).show(); }
    }

    /** The zip is made whole before the picked file is opened, so a source that cannot be read leaves no half zip */
    private static void save(Activity a, Uri to) {
        CheatsPage.Game g = CheatsPage.shown();
        CheatSources.Source s = g == null || saving == null ? null : CheatSources.find(CheatsBridge.folder(a, g.titleId), saving);
        saving = null;
        if (s == null) { dev.peanuts.ui.Toasts.makeText(a, "未保存。请再次打开该游戏的“Mod 与金手指”并重新保存一次。", Toast.LENGTH_LONG).show(); return; }
        android.content.Context app = a.getApplicationContext();
        new Thread(() -> {
            String msg;
            ByteArrayOutputStream zip = new ByteArrayOutputStream();
            try {
                int n = CheatSources.exportSource(zip, g.titleId, s);
                try (OutputStream os = app.getContentResolver().openOutputStream(to, "wt")) {
                    if (os == null) throw new IOException("the folder took no file");
                    zip.writeTo(os);
                }
                msg = "已保存 " + CheatsPage.count(n, "file") + " of " + s.name + ".";
            } catch (IOException | RuntimeException e) {
                android.util.Log.w("peanuts", "cheats: save a source: " + e);
                msg = "未保存：无法写入文件。 " + s.name + " 保持原样。";
            }
            String fm = msg;
            new android.os.Handler(android.os.Looper.getMainLooper()).post(() -> dev.peanuts.ui.Toasts.makeText(app, fm, Toast.LENGTH_LONG).show());
        }, "peanuts-cheats-save").start();
    }

    /** LibrarySettings.result (Mods & Cheats' pickers, asked before CheatsBridge's): true when the request was Add's or Save's, the ones this page started */
    public static boolean result(Activity a, int request, int result, Intent data) {
        if (request == REQ_SAVE) {
            if (result == Activity.RESULT_OK && data != null && data.getData() != null) save(a, data.getData());
            return true;
        }
        if (request != REQ_FILE && request != REQ_FOLDER || !waiting) return false;
        waiting = false;
        if (result != Activity.RESULT_OK || data == null || data.getData() == null) return true;
        CheatsPage.Game g = CheatsPage.shown();
        if (g == null) { dev.peanuts.ui.Toasts.makeText(a, "再次打开游戏的模组与作弊以添加它们。", Toast.LENGTH_LONG).show(); return true; }
        Uri u = data.getData();
        boolean folder = request == REQ_FOLDER;
        CheatPick.read(a, u, folder, g.titleId, CheatsBridge.builds(g.titleId, g.packDir), "添加作弊或模组", r -> {
            if (r.error != null) { Feel.refused(a); message(a, "未添加", r.error); return; }
            decide(a, g, r.found, r.name == null ? "it" : r.name, r.from, u, r.display, folder);
        });
        return true;
    }

    /** One dialog for what the pick holds */
    static void decide(Activity a, CheatsPage.Game g, CheatImport.Found f, String what, String from, Uri u, String display, boolean folder) {
        String build = CheatsBridge.builds(g.titleId, g.packDir).stream().findFirst().orElse(null);
        String version = build == null ? null : CheatsBridge.version(g.titleId, build);
        String yours = version != null ? version : "你的版本";
        if (!CheatSources.FROM_FILE.equals(from) && f.noCheatsButFiles()) f.mod = true;   // the mod import says what it can take ("No cheats in it" did not, #3373)
        String kind = folder ? "folder" : CheatSources.FROM_ZIP.equals(from) ? "zip" : "file";
        if (f.mod) {   // romfs or exefs: the mod import, which takes a mod's cheats along
            if (!CheatsPage.showMods() || !dev.peanuts.settings.ModsSection.installPicked(a, u, display, folder)) dev.peanuts.ui.Toasts.makeText(a, "请再次打开该游戏的“Mod 与金手指”以安装该 Mod。", Toast.LENGTH_LONG).show();
            return;
        }
        if (build == null) { message(a, "请先构建游戏", "金手指是针对游戏的某个特定构建制作的，而此游戏的构建尚不清楚。请先准备好游戏，再添加它们。"); return; }
        File folderOf = CheatsBridge.folder(a, g.titleId);
        if (!f.forGame.isEmpty()) {
            for (CheatImport.Hit h : f.forGame) {
                CheatSources.Source same = CheatSources.sameAs(folderOf, h.bid, h.text);
                if (same != null && f.forGame.size() == 1) { message(a, "已添加", same.name + " 已有相同的金手指。未添加任何内容。"); return; }
            }
            int n = f.cheats();
            List<String[]> lines = new ArrayList<>();
            lines.add(new String[] {"check", CheatsPage.count(n, "cheat") + " 用于你的版本",
                    "构建 " + CheatsPage.shortBuild(build) + "，构建你的游戏所用的那个。" + (f.groups() > 0 ? " " + CheatsPage.count(f.groups(), "group") + "." : "")});
            if (f.unsupported() > 0) lines.add(new String[] {"info", f.unsupported() + " more " + (f.unsupported() == 1 ? "is" : "are") + " 不受支持",
                    "它们使用了 Peanuts 不运行的部分金手指格式。它们会被列出并保持关闭。"});
            if (f.restores()) lines.add(new String[] {"info", "未包含 Restore Code", "关闭金手指后，Peanuts 会自动恢复原始代码。"});
            if (!f.otherVersion.isEmpty()) lines.add(new String[] {"info", CheatsPage.count(f.otherVersion.size(), "file") + " 用于另一个版本",
                    "与它们一起保留：当游戏是该版本时它们会生效。"});
            if (!folder && CheatSources.FROM_ZIP.equals(from)) lines.add(new String[] {"info", "此 zip 中没有模组", "模组也以同样方式放入：包含 romfs 或 exefs 文件夹的 zip。"});
            dialog(a, "添加金手指", "From " + what + " for " + g.name + (version != null ? " " + version : "") + ".", lines,
                    "取消", null, "添加 " + CheatsPage.count(n, "cheat"), () -> take(a, f, from, n));
            return;
        }
        if (!f.otherVersion.isEmpty()) {
            List<String> theirs = new ArrayList<>();
            int n = 0;
            for (CheatImport.Hit h : f.otherVersion) { if (!theirs.contains(CheatsPage.shortBuild(h.bid))) theirs.add(CheatsPage.shortBuild(h.bid)); n += h.cheats(); }
            List<String[]> lines = new ArrayList<>();
            lines.add(new String[] {"warning", "在 " + kind + "：构建 " + String.join(", ", theirs),
                    "你的游戏： " + yours + "，构建 " + CheatsPage.shortBuild(build) + ". 没有任何 " + CheatsPage.count(n, "cheat") + " 会命中正确的位置。"});
            lines.add(new String[] {"info", "查找以下游戏的金手指： " + yours, "文件必须命名为 " + build + ".txt，或用该构建启动。"});
            dialog(a, "这些金手指属于另一个版本", "金手指只在其制作时对应的确切构建上生效。", lines,
                    "仍然保留", () -> take(a, f, from, 0), "确定", null);
            return;
        }
        if (!f.otherGame.isEmpty()) {
            message(a, "这些金手指属于另一个游戏", "The " + kind + " 它们在标题 ID 下 " + f.otherGame.get(0).tid + "，不是此游戏的。未添加任何内容。");
            return;
        }
        if (!f.noBuild.isEmpty()) {
            List<String[]> lines = new ArrayList<>();
            lines.add(new String[] {"info", "命名： " + build + ".txt", "或用命令行 build 启动它 " + build + "，如果它是为 " + yours + "."});
            dialog(a, "这些金手指未注明其版本", "金手指文件必须说明它是为游戏的哪个构建制作的。没有添加任何内容。", lines, null, null, "确定", null);
            return;
        }
        message(a, "其中没有金手指", "没有金手指文件，位于 " + kind + "。金手指是 Atmosphère、Eden 或 Ryujinx 文件夹中的文本文件；模组则是 zip 文件，或包含 romfs 或 exefs 子文件夹的文件夹。");
    }

    /** The pick's sources added (one per Eden or Ryujinx set, else one), on; n: the game's cheats, for the line after */
    private static void take(Activity a, CheatImport.Found f, String from, int n) {
        CheatsPage.Game g = CheatsPage.shown();
        if (g == null) return;
        File folder = CheatsBridge.folder(a, g.titleId);
        List<String> added = new ArrayList<>();
        try {
            long now = System.currentTimeMillis();
            for (Map.Entry<String, Map<String, String>> e : f.sources().entrySet()) added.add(CheatSources.add(folder, e.getKey(), from, e.getValue(), now++).name);
        } catch (IOException | RuntimeException e) {
            Feel.refused(a);
            android.util.Log.w("peanuts", "cheats: adding a source: " + e);
            message(a, "未添加", "金手指无法保存在应用存储中" + (added.isEmpty() ? "" : " (" + String.join(", ", added) + " 已…）") + ". 请释放一些空间后重新添加。");
            CheatsPage.rebuild();
            return;
        }
        Feel.accepted(a);
        dev.peanuts.ui.Toasts.makeText(a, n > 0 ? "已添加 " + CheatsPage.count(n, "cheat") + "。开启你想要的那些。" : "已为其他版本保留。", Toast.LENGTH_LONG).show();
        CheatsPage.rebuild();
    }

    // ---- The dialogs, in the app's AlertDialog look ----

    private static void message(Activity a, String title, String text) {
        AlertDialog d = new dev.peanuts.ui.Sheet(a).setTitle(title).setMessage(text).setPositiveButton("确定", null).create();
        Feel.dialog(d);
        d.show();
    }

    /** A dialog with a lead and lines of an icon, a heading and a line under it (icon: check, info, warning) */
    private static void dialog(Activity a, String title, String lead, List<String[]> lines, String negative, Runnable onNegative, String positive, Runnable onPositive) {
        Sheet.Body box = new Sheet.Body(a);
        box.text(lead).setLineSpacing(0, 1.15f);
        for (String[] line : lines) {
            LinearLayout r = PUi.row(a);
            r.setGravity(android.view.Gravity.TOP);
            TextView tile = PUi.text(a, "", 12, R.color.pn_text, 400);
            tile.setBackground(PUi.round(PUi.col(a, R.color.pn_tint), PUi.dp(a, 10), 0, 0));
            r.addView(tile, new LinearLayout.LayoutParams(PUi.dp(a, 32), PUi.dp(a, 32)));
            Icons.tile(tile, line[0]);
            LinearLayout col = new LinearLayout(a);
            col.setOrientation(LinearLayout.VERTICAL);
            col.setPadding(PUi.dp(a, 12), PUi.dp(a, 1), 0, 0);
            col.addView(PUi.text(a, line[1], 15, R.color.pn_text, 600));
            TextView sub = PUi.small(a, line[2]);
            sub.setLineSpacing(0, 1.1f);
            col.addView(sub);
            r.addView(col, PUi.weight());
            box.group(r);   // a line, not a pressable row: no inner room of its own to stand on
        }
        AlertDialog.Builder b = PUi.sheet(a, title, box);
        if (positive != null) b.setPositiveButton(positive, onPositive == null ? null : Feel.confirm((x, w) -> onPositive.run()));
        if (negative != null) b.setNegativeButton(negative, onNegative == null ? null : (x, w) -> onNegative.run());
        AlertDialog d = b.create();
        Feel.dialog(d);
        d.show();
    }

}
