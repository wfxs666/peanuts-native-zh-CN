package dev.peanuts.folders;

import android.app.Activity;
import android.content.Context;

import dev.peanuts.PeanutsPrefs;
import dev.peanuts.launch.FrontendFolder;
import dev.peanuts.ui.PUi;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

/**
 * Every kind of folder, in the order Settings › Library lists them (issue #546: several of each). The picker's request codes are the ones these folders had
 * before (LibrarySettings: 61 the game folder, 62 the update folder, 68 a build folder), so a picker still open across an app update lands where it did.
 */
public final class FolderKinds {
    private FolderKinds() {}

    private static FolderKind.Hooks libraryHooks(String key, String label) {
        return new FolderKind.Hooks() {
            @Override public void added(Activity a, String path, Runnable done) {
                String why = dev.peanuts.app.DefaultSaves.refuseLibraryDir(a, path, label);
                if (why != null) {
                    FolderKind k = of(key);
                    if (k != null) k.save(a, FolderList.remove(k.list(a), path));
                    PUi.explain(a, "与存档文件夹重叠", why, path).setPositiveButton("确定", null).setOnDismissListener(x -> done.run()).show();
                    return;
                }
                done.run();
            }
        };
    }

    public static final FolderKind GAMES = new FolderKind("games", "游戏文件夹", "游戏", "folder-games",
            "NSP、NSZ、XCI、XCZ、.nup 文件和备份文件夹",
            "应用会在主页显示其中的每个游戏。",
            "选择包含你的游戏的文件夹", 61, 0, false,
            new FolderKind.Store() {
                @Override public List<String> read(android.content.Context c) { return PeanutsPrefs.gameDirs(c); }
                @Override public void write(android.content.Context c, List<String> dirs) { PeanutsPrefs.gameDirs(c, dirs); }
            }, libraryHooks("games", "games"));

    public static final FolderKind ADDONS = new FolderKind("addons", "更新和 DLC 文件夹", "更新和 DLC", "addons",
            "按标题 ID 匹配到对应游戏",
            "其中的更新和 DLC 会按标题 ID 匹配到对应游戏。",
            "选择包含更新或 DLC 的文件夹", 62, 0, false,
            new FolderKind.Store() {
                @Override public List<String> read(android.content.Context c) { return PeanutsPrefs.addonDirs(c); }
                @Override public void write(android.content.Context c, List<String> dirs) { PeanutsPrefs.addonDirs(c, dirs); }
            }, libraryHooks("addons", "add-ons"));

    public static final FolderKind BUILDS = new FolderKind("builds", "构建文件夹", "构建", "folder-build",
            "新构建的去处，每个游戏一个文件夹",
            "新构建会存入默认文件夹。游戏页面可以选择其他文件夹。",
            "选择构建文件夹", 68, 0, true,
            new FolderKind.Store() {
                @Override public List<String> read(android.content.Context c) { return PeanutsPrefs.buildDirs(c); }
                @Override public void write(android.content.Context c, List<String> dirs) { PeanutsPrefs.buildDirs(c, dirs); }
            }, libraryHooks("builds", "builds"));

    /** The saves folder before the store's last write: what Pick another replaced (null: the app's storage), for the copy that follows (SAVES' added) */
    private static String savesBefore;

    /**
     * The Saves folder (issue #1270: PeanutsPrefs.saveDir, dev.peanuts.app.DefaultSaves): one folder, where each game's save goes in a folder named after
     * its title ID, so a sync app such as Syncthing can reach them. Setting it, picking another or turning it off copies every game's save across first (never
     * deleting, and never over a save unasked: two different saves are asked about); a game that runs, a copy that fails, or the old folder out of reach leaves
     * the setting as it was. A game with a save folder of its own (Folders) keeps that one.
     */
    public static final FolderKind SAVES = new FolderKind("saves", "存档文件夹", "存档", "folder-saves",
            "每个游戏存档的存放位置，供 Syncthing 等同步应用使用",
            "每个游戏的存档都放在这里一个以 title ID 命名的文件夹中，其设备存档和其他用户的存档就在旁边。拥有自己存档文件夹的游戏则保留原文件夹。",
            "选择存档文件夹", 76, 1, false,
            new FolderKind.Store() {
                @Override public List<String> read(Context c) {
                    List<String> dirs = new ArrayList<>();
                    String d = PeanutsPrefs.saveDir(c);
                    if (d != null) dirs.add(d);
                    return dirs;
                }
                @Override public void write(Context c, List<String> dirs) {
                    savesBefore = PeanutsPrefs.saveDir(c);
                    PeanutsPrefs.saveDir(c, dirs.isEmpty() ? null : dirs.get(0));
                }
            },
            new FolderKind.Hooks() {
                @Override public void added(Activity a, String path, Runnable done) {
                    String before = savesBefore;
                    String why = dev.peanuts.app.DefaultSaves.refuse(a, path);
                    if (why != null) {
                        PeanutsPrefs.saveDir(a, before);
                        PUi.explain(a, "不是存档文件夹", why, path).setPositiveButton("确定", null).setOnDismissListener(x -> done.run()).show();
                        return;
                    }
                    // LibraryFolders.picked stored the new folder before this hook: the old one is put back until the last answer, so a game started meanwhile
                    // plays where it did (DefaultSaves.changed); the new one is stored only once the saves are in place
                    PeanutsPrefs.saveDir(a, before);
                    dev.peanuts.app.DefaultSaves.changed(a, before, path, ok -> { PeanutsPrefs.saveDir(a, ok ? path : before); done.run(); });
                }
                @Override public void removing(Activity a, String path, Runnable remove) {
                    // out of reach: nothing can be copied back, so it stops, as a game's start does. The folder itself gone or no All files access (unreachable): a
                    // folder gone for good can still be turned off, after a warning that the app's older copies play then. Only one game's folder in it gone:
                    // that game's card fixes it (Fix the saves folder); turning off without a copy would leave every other game on its older copy
                    String gone = dev.peanuts.app.DefaultSaves.outOfReach(a, path);
                    if (gone != null) {
                        boolean folder = dev.peanuts.app.DefaultSaves.unreachable(a, path) != null;
                        android.app.AlertDialog.Builder b = PUi.explain(a, folder ? "存档文件夹无法访问" : "某个游戏的存档文件夹不见了",
                                gone + (folder ? "" : " Its card on Home has \"Fix the saves folder\", which puts its save back first.") + " " + dev.peanuts.app.DefaultSaves.NOT_CHANGED, path)
                                .setPositiveButton("确定", null);
                        if (folder) b.setNeutralButton("仍然关闭", (d, w) -> PUi.confirmDanger(a, "关闭且不复制？",
                                        "The saves in " + path + " cannot be read now, so none is copied back. Each game then plays its copy in the app's storage, which may be "
                                        + "older, or a new empty save. Nothing is deleted: once the folder is back, set it again, and each game with two different saves is asked about.",
                                        "仍然关闭", () -> { dev.peanuts.app.DefaultSaves.forget(a, path); remove.run(); }));
                        b.show();
                        return;
                    }
                    PUi.confirmDanger(a, "关闭存档文件夹？", "Each game's save is copied back into the app's storage and plays from there. A game with a different "
                            + "save in each place asks which one to keep. The saves in " + path + " 保持原样：不会删除任何内容。", "关闭",
                            () -> dev.peanuts.app.DefaultSaves.changed(a, path, null, ok -> { if (ok) remove.run(); }));
                }
                @Override public CharSequence state(Context c, String path) {
                    int n = dev.peanuts.app.DefaultSaves.count(path);
                    return n == 0 ? "里面还没有存档" : n == 1 ? "1 个游戏的存档" : "Saves of " + n + " 个游戏";
                }
                @Override public String removeLabel() { return "关闭"; }
                @Override public CharSequence removeNote() { return "关闭后会把每个游戏的存档复制回应用的存储，并询问有两个不同存档的游戏。此文件夹中的存档仍会保留。"; }
                @Override public CharSequence sheetLine(Context c, String path) { return SAVES.about; }
                @Override public CharSequence accessNeed(String path) { return "应用需要“所有文件访问权限”才能将存档保存在 " + path + "。请允许，然后重新选择文件夹。"; }
            });

    /** A frontend's pictures (ES-DE, Cocoon: FrontendMedia): each game's cover and banner come from here, Game options › Pictures can still choose others */
    public static final FolderKind MEDIA = new FolderKind("media", "前端图片", "前端图片", "picture",
            "来自 ES-DE、Cocoon 等的封面和横幅",
            "每个游戏的封面和横幅取自前端抓取到此文件夹的图片。应用会复制它们，不会更改此处的任何内容。",
            "选择前端的 downloaded_media 文件夹", 75, 0, false,
            new FolderKind.Store() {
                @Override public List<String> read(android.content.Context c) { return PeanutsPrefs.mediaDirs(c); }
                @Override public void write(android.content.Context c, List<String> dirs) { PeanutsPrefs.mediaDirs(c, dirs); }
            },
            new FolderKind.Hooks() {
                @Override public CharSequence state(android.content.Context c, String path) {
                    String l = FrontendMedia.layout(FrontendMedia.systemDir(new java.io.File(path)));
                    if (l != null) return l;
                    return android.os.Environment.isExternalStorageManager() ? "其中没有用于 Switch 的 ES-DE 或 Cocoon 图片" : "允许访问所有文件以读取它";
                }
            });

    /**
     * The Frontend folder (issue #475, FrontendFolder): one folder where the app keeps a small entry file per game that is ready to play, which frontends
     * such as Cocoon list and start. Its store is FrontendFolder.set, so the entries move with Pick another and leave with Turn off (later, when that cannot
     * be done now); the row's line is what the last run did, and it follows each run.
     */
    public static final FolderKind FRONTEND = new FolderKind("frontend", "前端文件夹", "前端", "external",
            "每个可游玩的游戏都会在此得到一个小文件，Cocoon 等前端会列出并启动它们。",
            "每个可游玩的游戏在此都有一个以其命名的小文件。Cocoon 等前端会将这些文件列为游戏并在本应用中启动它们。应用会保持这些文件为最新，且只修改它自己写入的文件。",
            "选择前端列出游戏所用的文件夹", 74, 1, false,
            new FolderKind.Store() {
                @Override public List<String> read(Context c) {
                    String d = PeanutsPrefs.frontendDir(c);
                    List<String> dirs = new ArrayList<>();
                    if (d != null) dirs.add(d);
                    return dirs;
                }
                @Override public void write(Context c, List<String> dirs) { FrontendFolder.set(c, dirs.isEmpty() ? null : dirs.get(0), null); }
            },
            new FolderKind.Hooks() {
                @Override public void removing(Activity a, String path, Runnable remove) {
                    PUi.confirmDanger(a, "关闭前端文件夹？", "应用会移除它在以下位置写入的文件 " + path + "，因此前端在下一次重新扫描后将不再列出这些游戏。你的游戏、构建和存档都会保留。",
                            "关闭", remove);
                }
                @Override public CharSequence state(Context c, String path) { return FrontendFolder.state(c); }
                @Override public String removeLabel() { return "关闭"; }
                @Override public CharSequence removeNote() { return "关闭后会把应用写入的文件移出此文件夹。你的游戏、构建和存档仍会保留。"; }
                @Override public CharSequence sheetLine(Context c, String path) { return FRONTEND.about; }   // not what the library found in it
                @Override public void rows(Activity a, Runnable refresh) { FrontendFolder.onRun(refresh); }
                @Override public void resumed(Activity a) { FrontendFolder.resumed(a); }
                @Override public CharSequence accessNeed(String path) { return "应用需要所有文件访问权限才能将游戏文件写入 " + path + "。请允许，然后返回。"; }
            });

    public static final List<FolderKind> ALL = Collections.unmodifiableList(Arrays.asList(GAMES, ADDONS, BUILDS, SAVES, MEDIA, FRONTEND));

    /** The kind of this key, else null */
    public static FolderKind of(String key) {
        for (FolderKind k : ALL) if (k.key.equals(key)) return k;
        return null;
    }

    /** The kind whose picker this request code is, else null */
    public static FolderKind ofRequest(int request) {
        for (FolderKind k : ALL) if (k.request == request) return k;
        return null;
    }
}
