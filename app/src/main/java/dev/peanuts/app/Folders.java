package dev.peanuts.app;

import android.app.AlertDialog;
import android.content.Context;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.List;

/**
 * Folders… of one game (its Manage sheet, or Settings › Folders, which asks which game when there are several): the game folder, the pack folder (pack.tsv and
 * shaders/) and the save folder, each picked with the system folder picker and kept per title ID in the app's preferences (Prefs.folder), so an APK update keeps them
 * and the user never has to pick or pack again. Unset = the defaults: the best pack PackFind finds (the app's storage, packs/<id>, AppStorage, first, then
 * beside the game, then <id>-work/<any name> in the game's folder and up to three folders above it); the save in the app's storage (saves/<id>), into which an older version's save beside the game
 * (<Switch2 root>/saves(-test)/<id>) is copied at the game's next start (SaveMigrate; until then that folder is the save). A picked save folder is given to the
 * host as it is (GameActivity.saveDir); when it is empty and the current one has a save, the user is asked before anything is copied, and nothing is ever deleted
 * or moved.
 */
final class Folders {
    static final int PICK_PACK = 20, PICK_SAVE = 21;

    /** The game whose folders the dialog shows: the pickers' results (activityResult) are for it */
    private static Game current;

    private Folders() {}

    /** The pack folder the user picked for a title (null: none). The older single-game key "pack" still counts for the title whose pack it holds */
    static String pickedPack(Context a, String id) {
        String p = Prefs.folder(a, "pack_" + id);
        if (p != null) return p;
        String old = Prefs.folder(a, "pack");
        try {
            if (old != null && Pack.read(new File(old)).titleId.equals(id)) return old;
        } catch (IOException e) {
            // no longer a pack
        }
        return null;
    }

    static void pickedPack(Context a, String id, String path) { Prefs.folder(a, "pack_" + id, path); }

    /**
     * The pack folder for a game folder: the best pack PackFind finds (the picked folder, the app's packs/&lt;id&gt;, beside and inside the game, then &lt;id&gt;-work/&lt;any&gt;
     * in the game's folder and its ancestors) that plays now or after the automatic shader update; else, as before, the picked one when it is a pack of this title,
     * else the app's, else Pack.find's (Prepare then redoes what does not fit there). null when there is no pack of this title at all. Reads pack.tsv files and the
     * game's module headers: call it off the main thread
     */
    static File packFor(Context a, File game, String id) {
        String p = pickedPack(a, id);
        File picked = p != null && isPackOf(new File(p), id) ? new File(p) : null;   // a picked folder that lost its pack is not looked at
        PackFind.Found f = find(a, picked, game, id);
        if (f != null) return f.dir;
        return picked != null ? picked : oldDefault(a, game, id);
    }

    /**
     * A card whose remembered pack folder is gone (GameFile.packFix): the pack the usual search finds instead (app storage first), else the app's packs/&lt;id&gt;; a
     * picked pack folder that is gone is forgotten. The list entry is updated; returns the card as it is now. Reads packs: off the main thread
     */
    static Game repack(Context a, Game g) {
        File pd = new File(g.packDir);
        boolean there = new File(pd, "pack.tsv").isFile();
        if (there || !android.os.Environment.isExternalStorageManager() && !CopyPlan.inApp(AppStorage.root(a), g.packDir)) return g;   // there, or not to be told without access
        String picked = Prefs.folder(a, "pack_" + g.titleId);
        if (picked != null && !new File(picked).exists()) pickedPack(a, g.titleId, null);   // a picked pack folder that is gone: the search below takes over
        File found = packFor(a, new File(g.gameDir), g.titleId);
        String fix = GameFile.packFix(g.packDir, false, found != null && isPackOf(found, g.titleId) ? found.getPath() : null, AppStorage.pack(a, g.titleId).getPath());
        if (fix == null) return g;
        android.util.Log.i("nxnative", g.titleId + ": the pack folder " + g.packDir + " is gone; using " + fix);
        Game n = new Game(g.titleId, g.name, g.gameDir, fix, g.used);
        synchronized (Game.class) {
            List<Game> list = Game.load(a);
            int i = GameFile.index(list, g.gameDir);
            if (i >= 0 && list.get(i).packDir.equals(g.packDir)) { list.set(i, new Game(g.titleId, g.name, g.gameDir, fix, list.get(i).used)); Game.save(a, list); }
        }
        return n;
    }

    /** A picked save folder that is gone (GameFile.saveGone), else null */
    static File goneSave(Context a, Game g) {
        String s = Prefs.folder(a, "save_" + g.titleId);
        boolean readable = android.os.Environment.isExternalStorageManager() || (s != null && CopyPlan.inApp(AppStorage.root(a), s));
        return GameFile.saveGone(s, s != null && new File(s).isDirectory(), readable) ? new File(s) : null;
    }

    /** why the saves folder of Settings › Library cannot be used for this game now (AppStorage.saveFolderProblem), null when it can or the game has
     *  a save folder of its own: the card says it before Play, as for a picked save folder that is gone */
    static String savesFolderProblem(Context a, Game g) {
        if (g == null || Prefs.folder(a, "save_" + g.titleId) != null) return null;
        return AppStorage.saveFolderProblem(a, saveId(g));
    }

    /** the saves folder out of reach (savesFolderProblem): try again once it is back; for a game whose own folder in it is gone, the app's own copy
     *  (or a new save) put there instead, the player's choice */
    static void savesFolderDialog(MainActivity a, Game g, String why) {
        String root = dev.peanuts.PeanutsPrefs.saveDir(a);
        if (DefaultSaves.unreachable(a, root) != null) {
            Ui.explain(a, "存档文件夹无法访问", why, root).setPositiveButton("重试", (x, w) -> a.refresh()).setNegativeButton("取消", null).show();
            return;
        }
        File app = AppStorage.appSave(a, saveId(g));
        boolean has = SavesFolder.holds(app);
        String more = has ? "或游玩应用自己的副本，已保存 " + DefaultSaves.when(SaveCompare.newest(app)) + ", from before the saves folder was set or last "
                + "turned off: it is copied into the saves folder, and the game plays it from there. The copy in the app stays as it is."
                : "或在其中新建存档：游戏将以无存档状态启动。";
        Ui.explain(a, "游戏的存档文件夹不见了", why + "\n\n" + more, root)
                .setPositiveButton("重试", (x, w) -> a.refresh())
                .setNeutralButton(has ? "使用应用的副本" : "开始新存档", (x, w) -> DefaultSaves.refill(a, saveId(g), a::refresh))
                .setNegativeButton("取消", null).show();
    }

    /** The picked save folder that is gone: the app's own save from now on (the picked one is forgotten), or the folder picker */
    static void saveGoneDialog(MainActivity a, Game g, File gone) {
        Ui.explain(a, "存档文件夹已丢失", GameFile.saveGoneText(gone.getName()), gone.getPath())
                .setPositiveButton("使用应用的存档", (x, w) -> { Prefs.folder(a, "save_" + g.titleId, null); a.refresh(); })
                .setNeutralButton("选择文件夹", (x, w) -> { current = g; a.pickFolder(PICK_SAVE, "选择文件夹：" + g.name + "的存档"); })
                .setNegativeButton("取消", null).show();
    }

    /** The default pack folder (the Folders "Default" button): packFor without the picked folder */
    static File defaultPack(Context a, File game, String id) {
        PackFind.Found f = find(a, null, game, id);
        return f != null ? f.dir : oldDefault(a, game, id);
    }

    /** PackFind over this game's candidates, with PackCheck.blocking as the judge of the code */
    static PackFind.Found find(Context a, File picked, File game, String id) {
        List<File> c = PackFind.candidates(picked, AppStorage.pack(a, id), game, id, PackFind.volumeRoot(game));
        for (File dir : dev.peanuts.PeanutsPrefs.buildGameDirs(a, id)) {   // look for existing packs in all configured Build folders
            File pack = new File(dir, "pack");
            if (!c.contains(pack) && new File(pack, "pack.tsv").isFile()) c.add(pack);
        }
        return PackFind.best(c, id, Pack.isDump(game), p -> PackCheck.blocking(a, p, game));
    }

    /** The app's packs/&lt;id&gt; when it holds this title's pack, else the older places beside the game (Pack.find) */
    private static File oldDefault(Context a, File game, String id) {
        File app = AppStorage.pack(a, id);
        return isPackOf(app, id) ? app : Pack.find(game, id);
    }

    private static boolean isPackOf(File dir, String id) {
        try {
            return Pack.read(dir).titleId.equals(id);
        } catch (IOException e) {
            return false;
        }
    }

    /**
     * The save folder the next start of the game uses (the host's DM_SAVE: GameActivity.saveDir): the picked one, else the app's saves/<id>, except while an older
     * version's save beside the game waits to be copied in (SaveMigrate.needed): then that one, which the next start copies, and which Back up / Restore use until then
     */
    static File save(Context a, Game g) { return g == null ? null : save(a, g.titleId, g.gameDir, g.packDir); }

    static File save(Context a, String titleId, String gameDir) { return save(a, titleId, gameDir, null); }   // the control interface's status file names it too (GamePagePort.saveFolder)

    private static File save(Context a, String titleId, String gameDir, String packDir) {
        String id = saveId(titleId, packDir), s = SavePick.picked(k -> Prefs.folder(a, k), titleId, id);
        if (s != null) return new File(s);
        File app = AppStorage.save(a, id), old = Prefs.oldSaveDefault(new File(gameDir), id);
        return Prefs.migratedFrom(a, id) == null && SaveMigrate.needed(old, app) ? old : app;
    }

    /**
     * The title ID whose save the card's game plays, as GameActivity takes it: its own, or the application's for a program of a collection (Kingdom Hearts HD
     * 1.5+2.5 ReMIX's games). Without a pack to read (not built yet) a collection is told by its application having no profile, as Pack.nupMembers does
     */
    static String saveId(Game g) { return saveId(g.titleId, g.packDir); }

    private static String saveId(String titleId, String packDir) {
        if (Profile.program(titleId) == 0) return titleId;
        if (packDir != null) try { return SavePick.saveId(titleId, Pack.read(new File(packDir)).application); } catch (IOException e) { /* no pack: below */ }
        String app = SavePick.collection(titleId);
        return app != null && Profile.of(app) == null ? app : titleId;
    }

    /** What a question that changes the save adds for a game of a collection: its other games play the same save. "" for every other game, and for a save folder picked for this one */
    static String sharedNote(Context a, Game g) {
        String app = saveId(g);
        if (Prefs.folder(a, "save_" + g.titleId) != null || !app.equals(SavePick.collection(g.titleId))) return "";
        List<String> others = new ArrayList<>();
        for (Profile p : Profile.all()) if (!p.titleId.equals(g.titleId) && app.equals(SavePick.collection(p.titleId))) others.add(p.name);
        return SavePick.sharedNote(others);
    }

    /** Why this game's save folder overlaps its game or pack files, null when it does not: shown as a warning on the launcher, never blocks Play */
    static String saveOverlap(Context a, Game g) {
        if (g == null) return null;
        File save = save(a, g);
        if (save == null) return null;
        File gameFile = g.gameDir != null && !g.gameDir.isEmpty() ? new File(g.gameDir) : null;
        File packFile = g.packDir != null && !g.packDir.isEmpty() ? new File(g.packDir) : null;
        String why = SavesFolder.gameOverlap(save, gameFile);
        if (why == null) why = SavesFolder.gameOverlap(save, packFile);
        return why;
    }

    /** The default save folder's state in words: in app storage (and copied there from where), or still beside the game until the next start copies it */
    static String saveState(Context a, Game g, File save) {
        File app = AppStorage.save(a, saveId(g));
        if (!SaveStore.same(save, app)) return " （默认：你较早版本的存档，在游戏旁边。游戏下次启动时会将它复制到应用的存储中， "
                + app + "，并从那里游玩；此文件夹永远不会被更改）";
        if (!SaveStore.same(app, AppStorage.appSave(a, saveId(g))))   // Settings › Library › Saves folder (DefaultSaves)
            return " (default: in the saves folder set in Settings › Library)";
        String from = Prefs.migratedFrom(a, saveId(g));
        if (dev.peanuts.PeanutsPrefs.saveDir(a) != null)
            return " (default: in the app's storage. A saves folder is set in Settings › Library, but this game's save stays here until it is copied there: "
                    + "设置 › 资料库 › 存档文件夹 › 选择其他位置，再选择同一文件夹，即可复制它。）";
        return " （默认：应用的存储中" + (from != null ? "; 复制自 " + from + "，保持原样" : "")
                + ")." + (SaveUi.exports(a, g) ? " 备份存档会在你选择的位置生成一个 .zip，因此卸载应用后它仍会保留。"
                : " 备份存档会将副本放入 " + SaveUi.backups(g) + "，位于共享存储：卸载应用后它们会保留。");
    }

    /** Settings › Folders: the only game's folders, else the user picks the game first */
    static void dialog(MainActivity a) {
        List<Game> list = Game.load(a);
        if (list.isEmpty()) { a.error("还没有游戏：请先点 + 添加游戏。每个游戏都有自己的文件夹（点按它的卡片，然后进入 存储 › 文件夹…）。"); return; }
        if (list.size() == 1) { dialog(a, list.get(0)); return; }
        String[] names = new String[list.size()];
        for (int i = 0; i < names.length; i++) names[i] = list.get(i).name + "  (" + list.get(i).titleId + ")";
        new dev.peanuts.ui.Sheet(a).setTitle("哪个游戏的文件夹？").setItems(names, (d, w) -> dialog(a, list.get(w))).setNegativeButton("取消", null).show();
    }

    static void dialog(MainActivity a, Game g) {
        current = g;
        dev.peanuts.ui.Sheet.Body box = new dev.peanuts.ui.Sheet.Body(a);
        AlertDialog[] d = new AlertDialog[1];

        String pack = pickedPack(a, g.titleId);
        String lp = Pack.libraryProblem(new File(g.packDir), g.titleId);
        String packState = "\n" + (lp == null ? "着色器库 " + BuildConfig.NX_DMSH_VK_CHAIN + "：存在。" : lp);
        File save = save(a, g);
        String saveKey = "save_" + g.titleId;

        row(a, box, Nup.isNup(new File(g.gameDir)) ? "游戏（.nup 文件）" : "游戏文件夹", g.gameDir, "选择…", v -> { d[0].dismiss(); a.addGame(); }, null, null);
        boolean inApp = SaveStore.inside(new File(g.packDir), AppStorage.packs(a));
        row(a, box, "包和着色器文件夹（pack.tsv、shaders/）", g.packDir + (pack != null ? " （已选择）" : inApp ? " （默认：应用的存储中）" : " （默认：游戏旁边）") + packState,
                "选择…", v -> { d[0].dismiss(); a.pickFolder(PICK_PACK, "选择包文件夹（含 pack.tsv 和 shaders/ 的那个）"); },
                pack == null ? null : "默认", v -> {
                    d[0].dismiss();
                    pickedPack(a, g.titleId, null);
                    if (pack.equals(Prefs.folder(a, "pack"))) Prefs.folder(a, "pack", null);   // the older single-game key, when it was this game's
                    File f = defaultPack(a, new File(g.gameDir), g.titleId);
                    if (f != null) setPack(a, g.titleId, f);
                    dialog(a, g);
                });
        boolean savePicked = Prefs.folder(a, saveKey) != null;
        String overlap = saveOverlap(a, g);
        row(a, box, "存档文件夹", save.getPath() + (savePicked ? " （已选择）" : saveState(a, g, save)) + (overlap != null ? "\n" + overlap : ""),
                "选择…", v -> { d[0].dismiss(); a.pickFolder(PICK_SAVE, "选择文件夹：" + g.name + "的存档"); },
                savePicked ? "默认" : null, v -> { d[0].dismiss(); Prefs.folder(a, saveKey, null); dialog(a, g); });
        box.note("应用更新时会保留这些。选择文件夹绝不会在未经询问的情况下移动、复制或删除任何内容。");
        d[0] = Ui.sheet(a, "文件夹 · " + g.name, box).setPositiveButton("完成", null).show();
    }

    /** One folder: a soft card with its name, its path (selectable) and its buttons */
    private static void row(MainActivity a, dev.peanuts.ui.Sheet.Body box, String title, String value, String b1, View.OnClickListener l1, String b2, View.OnClickListener l2) {
        LinearLayout c = Ui.inner(a, R.color.pn_tint);
        c.addView(Ui.text(a, title, 16, R.color.pn_text, 700));
        TextView v = Ui.small(a, value);
        v.setTextIsSelectable(true);
        Ui.add(c, v, 4);
        LinearLayout r = Ui.row(a);
        r.addView(Ui.button(a, b1, Ui.Kind.PRIMARY, l1));
        if (b2 != null) {
            LinearLayout.LayoutParams lp = Ui.wrap();
            lp.leftMargin = Ui.dp(a, 10);
            r.addView(Ui.button(a, b2, Ui.Kind.QUIET, l2), lp);
        }
        Ui.add(c, r, 10);
        box.group(c);
    }

    /** Every list entry of this title uses the pack folder from now on */
    static void setPack(MainActivity a, String id, File pack) {
        List<Game> list = Game.load(a);
        for (int i = 0; i < list.size(); i++) {
            Game x = list.get(i);
            if (x.titleId.equals(id)) list.set(i, new Game(x.titleId, x.name, x.gameDir, pack.getPath()));
        }
        Game.save(a, list);
        a.refresh();
    }

    /** Pick a pack folder for whichever game it holds (Prepare's "Pick another pack folder"), not for the game the dialog showed last */
    static void pickPack(MainActivity a) {
        current = null;
        a.pickFolder(PICK_PACK, "选择包文件夹（含 pack.tsv 和 shaders/ 的那个）");
    }

    static boolean activityResult(MainActivity a, int request, File dir) {
        if (request == PICK_PACK) { packPicked(a, dir); return true; }
        if (request == PICK_SAVE) { savePicked(a, dir); return true; }
        return false;
    }

    private static void packPicked(MainActivity a, File dir) {
        Pack p;
        try {
            p = Pack.read(dir);
        } catch (IOException e) {
            a.error("不是包文件夹： " + e.getMessage());
            return;
        }
        String why = Profile.missing(p.titleId, p.name);
        if (why != null) { a.error(why); return; }
        Game g = current;
        if (g != null && !p.titleId.equals(g.titleId)) { a.error("该包用于 " + p.titleId + "，而非 " + g.name + " (" + g.titleId + ")."); return; }
        pickedPack(a, p.titleId, dir.getPath());
        setPack(a, p.titleId, dir);
        String lp = Pack.libraryProblem(dir, p.titleId);
        // plain words first (build-text-style.md); the folder and the technical sentence behind Details
        Ui.explain(a, "已设置构建文件夹", lp == null ? "它拥有此应用版本的着色器。游戏可以开始游玩了。" : Pack.libraryText(dir, p.titleId),
                "构建文件夹： " + dir + (lp == null ? "\n着色器：v-" + BuildConfig.NX_DMSH_VK_CHAIN : "\n" + lp))
                .setPositiveButton("确定", (x, w) -> { if (g != null) dialog(a, g); }).show();
    }

    private static void savePicked(MainActivity a, File dir) {
        Game g = current;
        if (g == null) return;
        File gameFile = g.gameDir != null && !g.gameDir.isEmpty() ? new File(g.gameDir) : null;
        File packFile = g.packDir != null && !g.packDir.isEmpty() ? new File(g.packDir) : null;
        String why = SavesFolder.gameOverlap(dir, gameFile);
        if (why == null) why = SavesFolder.gameOverlap(dir, packFile);
        if (why == null && SavesFolder.holdsGameFiles(dir))
            why = "此文件夹包含游戏文件。请另选一个文件夹用于 " + g.name + "的存档，以免挂载存档时复制游戏文件。";
        if (why != null) {
            Ui.explain(a, "不是存档文件夹", why, dir.getPath()).setPositiveButton("确定", (x, w) -> dialog(a, g)).show();
            return;
        }
        String key = "save_" + g.titleId;
        File old = save(a, g);
        if (old != null && old.getAbsolutePath().equals(dir.getAbsolutePath())) { dialog(a, g); return; }
        boolean oldSafe = old != null && !SavesFolder.holdsGameFiles(old)
                && SavesFolder.gameOverlap(old, gameFile) == null
                && SavesFolder.gameOverlap(old, packFile) == null;
        if (isEmpty(dir) && oldSafe && !isEmpty(old)) {
            new dev.peanuts.ui.Sheet(a).setTitle("复制存档？")
                    .setMessage("你选择的文件夹是空的。当前存档位于 " + old + "。\n\n将它复制到 " + dir + "？当前文件夹保持原样：不会删除任何内容。")
                    .setPositiveButton("复制并使用", (x, w) -> new Thread(() -> {
                        String err = null;
                        try {
                            copyTree(old, dir);
                        } catch (IOException | RuntimeException e) {
                            err = e.getMessage();
                        }
                        String fe = err;
                        a.runOnUiThread(() -> {
                            if (fe != null) { a.error("复制失败（" + fe + "）；存档文件夹未更改。"); return; }
                            Prefs.folder(a, key, dir.getPath());
                            dialog(a, g);
                        });
                    }, "nx-save-copy").start())
                    .setNeutralButton("以空文件夹使用", (x, w) -> { Prefs.folder(a, key, dir.getPath()); dialog(a, g); })
                    .setNegativeButton("取消", null).show();
            return;
        }
        Prefs.folder(a, key, dir.getPath());
        dialog(a, g);
    }

    private static boolean isEmpty(File d) { String[] l = d.list(); return l == null || l.length == 0; }

    /** Copies, never overwrites: a file already in the target stays */
    private static void copyTree(File from, File to) throws IOException {
        if (from.isDirectory()) {
            if (!to.isDirectory() && !to.mkdirs()) throw new IOException("cannot create " + to);
            File[] l = from.listFiles();
            if (l != null) for (File f : l) copyTree(f, new File(to, f.getName()));
        } else if (!to.exists()) Files.copy(from.toPath(), to.toPath());   // no attributes: FUSE /sdcard has no xattrs
    }
}
