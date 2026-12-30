package dev.peanuts.ui;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.widget.Toast;

import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.util.Enumeration;
import java.util.List;
import java.util.Locale;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

import dev.peanuts.PeanutsPrefs;
import dev.peanuts.build.Kits;
import dev.peanuts.build.OldKit;
import dev.peanuts.build.PnkFeedClient;
import dev.peanuts.build.PnkImporter;
import dev.peanuts.build.PnkStore;
import dev.peanuts.companion.CompanionFile;
import dev.peanuts.companion.CompanionImport;

/**
 * Import a file: a .pnk kit, an older .zip kit or a companion's .dsmod.zip from this device. What the file is, is read from what it holds, never from its name,
 * so a companion picked on the Build kits page is still installed. Each way ends in a dialog that says what is true now: in place, already here, or why the file
 * cannot be used. A kit nobody signed asks each time, and a signed one of the same game is offered first.
 */
final class KitFile {
    static final int REQ = 97;
    private static final long MAX_BYTES = 512L << 20;   // the largest companion is a few MB, a kit is refused above 64 MB by its own reader
    private static final String PREFS = "kit_file", TITLE = "title_id";
    private static Runnable after;

    private KitFile() {}

    /** Opens Android's file picker. titleId: only a kit or companion of that game (null: any); then: runs once something changed */
    static void pick(Activity a, boolean companions, String titleId, Runnable then) {
        after = then;
        a.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putString(TITLE, titleId).apply();   // Android may end the app while its picker shows
        Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("*/*")
                .putExtra(Intent.EXTRA_MIME_TYPES, companions ? new String[] {"application/zip", "application/x-zip-compressed", "application/x-zip", "application/octet-stream"}
                        : new String[] {"application/octet-stream", "application/zip", "*/*"});
        try { a.startActivityForResult(i, REQ); }
        catch (android.content.ActivityNotFoundException e) { Toasts.makeText(a, "此设备没有文件选择器。", Toast.LENGTH_LONG).show(); }
    }

    /** An activity's onActivityResult: true when the request was this picker's */
    static boolean result(Activity a, int request, int result, Intent data) {
        if (request != REQ) return false;
        Runnable then = after;
        after = null;
        String id = a.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(TITLE, null);
        if (result == Activity.RESULT_OK && data != null && data.getData() != null) new Import(a, id, then).read(data.getData());
        return true;
    }

    /** A picked file whose picker was another's (Use a kit file) */
    static void take(Activity a, Uri u, Runnable then) { new Import(a, null, then).read(u); }

    /** What a file holds */
    enum What { PNK, OLD_KIT, MOD_KIT, COMPANION, DAMAGED, OTHER }

    static What what(File f) {
        try {
            if (PnkStore.isRawProfileMagic(f)) return What.OTHER;
            if (!zip(f)) return What.OTHER;
        } catch (IOException e) { return What.DAMAGED; }
        try (ZipFile z = new ZipFile(f)) {
            boolean pnk = false, tsv = false, companion = false;
            for (Enumeration<? extends ZipEntry> en = z.entries(); en.hasMoreElements(); ) {
                String n = en.nextElement().getName();
                if (n.equals("kit.toml")) pnk = true;
                else if (n.equals("kit.tsv")) tsv = true;
                else if (n.equals("dualscreen/manifest.json")) companion = true;
            }
            return pnk ? What.PNK : companion ? What.COMPANION : !tsv ? What.OTHER : OldKit.titleId(f) != null ? What.OLD_KIT : What.MOD_KIT;
        } catch (IOException | RuntimeException e) { return What.DAMAGED; }   // RuntimeException: an entry name that is not UTF-8
    }

    private static boolean zip(File f) throws IOException {
        try (InputStream in = new java.io.FileInputStream(f)) { return in.read() == 'P' && in.read() == 'K'; }
    }

    /** One file on its way in */
    private static final class Import {
        private final Activity a;
        private final Context app;
        private final String wanted;
        private final Runnable then;
        private String fileName = "";
        private File file;
        private Steps steps;
        private volatile boolean stopped;

        Import(Activity a, String wanted, Runnable then) { this.a = a; app = a.getApplicationContext(); this.wanted = wanted; this.then = then; }

        // ---- The parts every way shares ----

        /** A question about the file: whichever way it closes without a yes, the file is dropped */
        private KitAsk ask(String icon, String title, String sub) { return new KitAsk(a, icon, title, sub).gone(this::drop); }
        private void ui(Runnable r) { a.runOnUiThread(() -> { if (a.isFinishing() || a.isDestroyed()) drop(); else r.run(); }); }
        private void drop() { File f = file; file = null; if (f != null) new Thread(() -> PnkStore.deleteQuietly(f), "kit-file-drop").start(); }
        private void step(int n) { ui(() -> { if (steps != null && !steps.closed()) steps.to(n); }); }
        private void work(Work w) {
            new Thread(() -> {
                try { w.run(); }
                catch (PnkImporter.PnkException e) { ui(() -> cannot(e)); }
                catch (IOException | RuntimeException | LinkageError e) {
                    android.util.Log.w("peanuts", "kit file " + fileName + ": " + e);
                    if (!stopped) ui(() -> { closeSteps(); drop(); Feel.refused(a); ask("warning", "未使用此文件", fileName).say(KitWork.words(e)).note(NOTHING).show("确定", null, null, null, null, null); });
                }
            }, "kit-file").start();
        }
        private interface Work { void run() throws IOException, PnkImporter.PnkException; }
        private void closeSteps() { if (steps != null) steps.close(); steps = null; }
        private void open(String icon, String title, String sub, String note, boolean cancel, String... s) { closeSteps(); steps = new Steps(a, icon, title, sub, note, cancel ? () -> { stopped = true; drop(); } : null, s); }

        private static final String NOTHING = "此设备上的内容未发生任何更改。";

        private void no(String title, String sub, String say) {
            closeSteps();
            drop();
            Feel.refused(a);
            ask("warning", title, sub).say(say).note(NOTHING).show("确定", null, null, null, null, null);
        }

        /** The file itself is no good: another one can be picked at once */
        private void pickAnother(String title, String say) {
            closeSteps();
            drop();
            Feel.refused(a);
            ask("warning", title, fileName).say(say).note(NOTHING).show("选择其他文件", () -> pick(a, false, wanted, then), null, null, "确定", null);
        }

        private void cannot(PnkImporter.PnkException e) {
            android.util.Log.w("peanuts", "kit file " + fileName + " [" + e.code + "]: " + e.getMessage());
            if (stopped) return;
            if ("code".equals(e.code)) no("无法使用此套件", fileName, "它包含代码。套件只能提供数据表和设置。");
            else no("无法使用此文件", fileName, KitImportUi.userErrorMessage(e.code, e.getMessage(), e));
        }

        /** The kit or companion is in place: Home, the pages and the feed's answers are read again */
        private void changed(boolean kit) {
            if (kit) { KitsUi.kitChanged(); Library.rescan(a, then); } else if (then != null) then.run();
        }

        // ---- Reading ----

        void read(Uri u) {
            String shown = CompanionImport.displayName(a, u);
            fileName = shown == null ? "所选文件" : shown;
            open("folder", "正在检查文件", fileName, null, true, "正在读取文件", "正在检查它的各个部分", "正在为此游戏寻找已签名套件");
            work(() -> {
                File f = new File(PnkStore.stagingDir(app), "import-" + System.nanoTime() + ".tmp");
                file = f;
                try (InputStream in = app.getContentResolver().openInputStream(u)) {
                    if (in == null) throw new IOException("The file could not be opened.");
                    PnkStore.stageStream(in, f, MAX_BYTES);
                } catch (SecurityException e) { throw new IOException("The app may not read this file."); }
                if (stopped) { drop(); return; }
                step(1);
                What w = what(f);
                switch (w) {
                    case PNK: kit(f); break;
                    case OLD_KIT: older(f, OldKit.titleId(f)); break;
                    case MOD_KIT: mod(f); break;
                    case COMPANION: companion(f, false); break;
                    case DAMAGED: ui(() -> pickAnother("此文件已损坏", "无法读到文件末尾。请重新复制或下载。")); break;
                    default: ui(() -> pickAnother("这不是套件或伴侣", "构建套件使用 .pnk 扩展名，旧版使用 .zip，伴侣使用 .dsmod.zip。"));
                }
            });
        }

        private boolean another(String id, String name) {
            if (wanted == null || wanted.equalsIgnoreCase(id)) return false;
            String want = name(wanted);
            ui(() -> no("这是用于另一个游戏的", fileName, "它属于 " + name + "，不适用于 " + want + "."));
            return true;
        }

        private static String name(String id) {
            String[] s = Library.scannedGame(id.toUpperCase(Locale.ROOT));
            return s != null && s.length > 0 && !s[0].isEmpty() ? s[0] : Upstream.profiles().getOrDefault(id.toUpperCase(Locale.ROOT), id);
        }

        // ---- A .pnk kit ----

        private void kit(File f) throws IOException, PnkImporter.PnkException {
            if (f.length() > PnkStore.MAX_PNK_BYTES) throw new IOException("It is larger than any kit can be.");
            PnkImporter.ProbeResult p = new PnkImporter().probeKit(f);
            String id = p.titleId.toUpperCase(Locale.ROOT);
            if (another(id, p.name)) return;
            boolean signed = p.tier.level < 2;
            if (!signed) {
                String why = Kits.pnkCodeProblem(app, f, id, p.tier.level);
                if (why != null) {
                    android.util.Log.w("peanuts", "kit file " + fileName + ": " + why);
                    ui(() -> no("无法使用此套件", p.name + ", build kit " + p.version, "它会更改游戏代码。只有已签名套件才能这样做。"));
                    return;
                }
            }
            step(2);
            PnkStore.InstalledKit now = PnkStore.installedMeta(app, id);
            PnkFeedClient.FeedEntry e = PnkFeedClient.entryFor(app, id);
            String sha = PnkStore.sha256File(f);
            ui(() -> { closeSteps(); ask(p, signed, now, e, sha); });
        }

        private void ask(PnkImporter.ProbeResult p, boolean signed, PnkStore.InstalledKit now, PnkFeedClient.FeedEntry e, String sha) {
            String sub = p.name + ", build kit " + p.version;
            if (now != null && sha.equalsIgnoreCase(now.archiveSha256)) {
                drop();
                ask("check", "你已有此构建套件", sub).say("此文件与正在使用的套件相同。未做任何更改。").show("确定", null, null, null, null, null);
            } else if (!p.missing.isEmpty()) {
                PnkFeedClient.KitVersion w = e == null ? null : e.waiting();
                String app = w != null && w.version.equals(p.version) ? w.minAppVersion : null;
                boolean keep = w != null && w.version.equals(p.version);
                ask("warning", "此套件需要更新版本的应用", sub).say(app == null || app.isEmpty() ? "它使用了此应用尚不支持的功能。" : "它需要应用 " + app + " 或更高版本。")
                        .note(keep ? "已留待稍后，它会保存在此设备上，并在应用更新后使用。" : NOTHING)
                        .show("更新应用", () -> { drop(); UpdatePage.open(a); }, keep ? "稍后保留" : null, () -> { drop(); KitWork.ahead(a, e.titleId, w); if (then != null) then.run(); }, "取消", null);
            } else if (signed && now != null && now.tierLevel < 2 && PnkStore.compareVersions(p.version, now.version) < 0) {
                ask("kit", "此套件版本较旧", p.name).say("你使用的是 " + now.version + "，文件版本为 " + p.version + ".")
                        .note(now.version + " 仍会留在此设备上，你可以在它的版本列表中切换回它。")
                        .show("使用 " + p.version, () -> put(p, false, now.version), null, null, "取消", null);
            } else if (signed) {
                ask("kit", p.name, "构建套件 " + p.version).say("它的签名正确。")
                        .card(true, "由 peanuts-kits 签名", "已由项目方检查，此后未改动。").show("使用此套件", () -> put(p, false, null), null, null, "取消", null);
            } else if (e != null && e.newest() != null) {
                PnkFeedClient.KitVersion v = e.newest();
                ask("kit", "有已签名套件可用", p.name + "，你的文件版本为 " + p.version).say("你的文件未签名。peanuts-kits 有已签名的套件 " + v.version + " 适用于同一游戏。")
                        .card(true, "已签名套件 " + v.version, "已由项目方检查，并会自动获取更新。")
                        .show("获取 " + v.version, () -> signedInstead(p.name, e.titleId, v), "使用我的文件", () -> unsigned(p, "使用你的文件？", "已签名套件是更安全的选择。你可以随时切换过去。", v.version), "取消", null);
            } else unsigned(p, "此套件未签名", e == null && nothingRead() ? "没有互联网连接，因此应用无法查看是否有已签名套件。只有信任此文件的提供者时才使用此文件。"
                    : "此游戏尚无已签名套件，因此项目成员尚未检查此文件。只有信任此文件的提供者时才使用此文件。", null);
        }

        /** Whether the feed was never read: a signed kit may be there all the same */
        private static boolean nothingRead() { return KitsUi.fetchedAt() <= 0; }

        private void unsigned(PnkImporter.ProbeResult p, String title, String say, String keepOver) {
            ask("warning", title, p.name + ", build kit " + p.version).say(say).card(false, "它可以做什么", KitAsk.UNSIGNED).trust()
                    .show("使用此套件", () -> put(p, true, keepOver), null, null, "取消", null);
        }

        private void signedInstead(String name, String id, PnkFeedClient.KitVersion v) {
            drop();
            KitWork.kit(a, id, v, x -> {
                if (a.isFinishing() || a.isDestroyed() || x instanceof KitWork.Stopped) return;
                if (x == null) done(name, id, v.version, false); else ask("warning", "套件未下载", name + ", build kit " + v.version).say(KitWork.words(x)).show("确定", null, null, null, null, null);
                if (then != null) then.run();
            });
            KitAsk.fetching(a, "正在获取已签名套件", name + ", build kit " + v.version, "k:" + id);
        }

        /** held: the version that is not offered again now, because the player just chose this file over it */
        private void put(PnkImporter.ProbeResult p, boolean unsigned, String held) {
            File f = file;
            if (f == null) return;
            open("kit", "正在安装套件", p.name + ", build kit " + p.version, "当前套件会继续使用，直到此套件处理完成。", false, "正在解包套件", "正在准备其设置");
            work(() -> {
                String id = p.titleId.toUpperCase(Locale.ROOT);
                KitWork.put(app, f, p, unsigned);
                step(1);
                PnkFeedClient.hold(app, id, held);
                ui(() -> { closeSteps(); drop(); Feel.accepted(a); changed(true); done(p.name, id, p.version, unsigned); });
            });
        }

        private void done(String name, String id, String version, boolean file) {
            LibraryScanner.Title t = KitShelf.titleOf(app, id);
            String sub = "0.0.0".equals(version) ? "来自旧版 .zip 的构建套件" : "构建套件 " + version + (file ? "，来自文件" : "");
            if (t == null) {
                ask("check", "套件正在等待其游戏", name + ", " + sub.toLowerCase(Locale.ROOT)).say(name + " 尚未加入你的游戏库。添加游戏后就会使用此套件。").show("确定", null, null, null, null, null);
                return;
            }
            KitAsk q = ask("check", "套件已就绪", sub).say("下一次构建的 " + name + (file ? " 将使用该文件中的构建套件。" : " 将使用套件 " + version + "."));
            if (file) q.note("应用会继续查找已签名套件，找到后会通知你。它绝不会未经询问就替换你的文件。");
            q.show("构建游戏", () -> KitAsk.build(a, id), null, null, "稍后", null);
        }

        // ---- An older .zip kit, and a mod kit ----

        private void older(File f, String id) {
            String name = name(id);
            if (another(id, name)) return;
            step(2);
            PnkFeedClient.FeedEntry e = PnkFeedClient.entryFor(app, id);
            PnkFeedClient.KitVersion v = e == null ? null : e.newest();
            ui(() -> {
                closeSteps();
                KitAsk q = ask("kit", "较旧的套件文件", name);
                if (v != null) q.say("Peanuts Native 现已使用 .pnk 套件，而且此游戏已有已签名的套件。").card(true, "更好的选择：已签名套件 " + v.version, "已由项目方检查，并包含此后完成的修复。")
                        .show("获取 " + v.version, () -> signedInstead(e.name, id, v), "更换旧文件", () -> trust(f, name, v.version), "取消", null);
                else if (nothingRead()) q.say("没有互联网连接，因此应用无法查看是否有已签名套件。你可以立即重试或更换此文件。")
                        .show("重试", () -> lookAgain(f, id, name), "更换文件", () -> trust(f, name, null), "取消", null);
                else q.say("此游戏尚无已签名套件。应用可在此设备上将这个文件转换为 .pnk。").card(false, "那么它未经签名", KitAsk.UNSIGNED).trust()
                        .note("你的 .zip 文件会留在原处。有已签名的套件发布时，应用会通知你。").show("转换并使用它", () -> convert(f, name, null), null, null, "取消", null);
            });
        }

        private void lookAgain(File f, String id, String name) {
            open("folder", "较旧的套件文件", name, null, true, "正在寻找此游戏的已签名套件");
            work(() -> {
                PnkFeedClient.syncFeedManual(app, null);
                if (stopped) { drop(); return; }
                older(f, id);
            });
        }

        private void trust(File f, String name, String held) {
            ask("warning", "更换旧文件？", name).say("应用会在此设备上将其转换为 .pnk。你的 .zip 会留在原处。").card(false, "那么它未经签名", KitAsk.UNSIGNED).trust()
                    .show("转换并使用它", () -> convert(f, name, held), null, null, "取消", null);
        }

        private void convert(File zip, String name, String held) {
            open("folder", "正在转换旧版套件", name, null, true, "正在读取其设置和着色器列表", "正在检查新 .pnk", "正在应用更改");
            work(() -> {
                File pnk;
                try { pnk = OldKit.toPnk(zip, PnkStore.stagingDir(app)); } finally { PnkStore.deleteQuietly(zip); }
                file = pnk;
                if (stopped) { drop(); return; }
                step(1);
                PnkImporter.ProbeResult p = new PnkImporter().probeKit(pnk);
                String id = p.titleId.toUpperCase(Locale.ROOT), why = Kits.pnkCodeProblem(app, pnk, id, p.tier.level);
                if (why != null) {
                    android.util.Log.w("peanuts", "kit file " + fileName + ": " + why);
                    ui(() -> {
                        closeSteps();
                        drop();
                        Feel.refused(a);
                        ask("warning", "无法使用此旧版套件", name).say("它会更改游戏代码。只有已签名套件才能这样做。").note("On peanuts-kits you can ask for a signed kit. " + NOTHING)
                                .show("确定", null, "打开 peanuts-kits", () -> page(), null, null);
                    });
                    return;
                }
                step(2);
                KitWork.put(app, pnk, p, true);
                PnkFeedClient.hold(app, id, held);
                ui(() -> { closeSteps(); drop(); Feel.accepted(a); changed(true); done(name, id, p.version, true); });
            });
        }

        private void page() {
            try { a.startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse("https://github.com/davdxpx/peanuts-kits"))); }
            catch (android.content.ActivityNotFoundException e) { Toasts.makeText(a, "此设备上没有能打开网页的应用。", Toast.LENGTH_LONG).show(); }
        }

        private void mod(File f) {
            ui(() -> {
                closeSteps();
                ask("folder", "这是模组套件", fileName).say("它属于某个模组，而非游戏。应用会将它随模组一起放置。")
                        .show("添加到模组", () -> work(() -> addMod(f)), null, null, "取消", null);
            });
        }

        private void addMod(File f) throws IOException {
            Kits.Taken t;
            try (InputStream in = new java.io.FileInputStream(f)) { t = Kits.importFile(app, in); }
            ui(() -> {
                closeSteps();
                drop();
                if (t.mod == null) return;
                ask("check", "已添加模组套件", fileName).say("版本 " + t.mod.version + " 现已包含其模组。游戏的模组与金手指中会提供它。").show("确定", null, null, null, null, null);
                if (then != null) then.run();
            });
        }

        // ---- A companion ----

        private void companion(File f, boolean allowOlder) throws IOException {
            CompanionFile.Info info;
            try { info = CompanionFile.read(f, fileName); }
            catch (CompanionFile.Refused e) {
                boolean damaged = CompanionFile.Refused.DAMAGED.equals(e.code);
                ui(() -> { if (damaged) pickAnother("此文件已损坏", e.getMessage()); else if (CompanionFile.Refused.NEEDS_NEWER_APP.equals(e.code)) newerApp(fileName, e.getMessage()); else no("无法使用此伴侣", fileName, e.getMessage()); });
                return;
            }
            String id = info.titleId.toUpperCase(Locale.ROOT);
            CompanionImport.Target t = CompanionImport.target(app, id);
            String name = t.inLibrary ? t.name : name(id);
            if (another(id, name)) return;
            step(2);
            String sha = PnkStore.sha256File(f);
            java.util.Map<String, List<CompanionPort.Item>> all = KitShelf.catalog(false);
            List<CompanionPort.Item> releases = all == null ? null : all.get(id);
            CompanionPort.Item same = null;
            if (releases != null) for (CompanionPort.Item r : releases) if (sha.equalsIgnoreCase(r.sha256)) same = r;
            CompanionPort.Item known = same;
            String newest = releases == null || releases.isEmpty() ? null : releases.get(0).version;
            ui(() -> {
                closeSteps();
                String sub = name + "，伴侣 " + info.version;
                if (known != null) ask("companion", name, "配套应用 " + info.version).say("此文件与目录中的文件相同。").card(true, "Checked", "每个部分都与目录中的校验和相符。")
                        .show("安装", () -> install(f, name, info.version, newest, false, known), null, null, "取消", null);
                else ask("warning", "此伴侣未经检查", sub).say("目录中没有此文件。伴侣会作为应用的一部分运行，因此仅当信任提供该文件的人时才安装。").trust()
                        .show("安装", () -> install(f, name, info.version, newest, false, null), null, null, "取消", null);
            });
        }

        private void newerApp(String sub, String say) {
            closeSteps();
            drop();
            Feel.refused(a);
            ask("warning", "此伴侣需要更新版本的应用", sub).say(say).note(NOTHING).show("更新应用", () -> UpdatePage.open(a), null, null, "取消", null);
        }

        /** A running game keeps its companion's files open: installed as soon as it is closed */
        private void waitForGame(Runnable then) {
            ask("warning", "请先关闭游戏", fileName).say("游戏正在运行。关闭游戏后才能更改伴侣。").show("关闭后安装", () -> {
                open("companion", "请先关闭游戏", fileName, "在此之前请保持应用开启。", true, "正在等待游戏关闭");
                work(() -> {
                    while (!stopped && dev.peanuts.companion.Installer.gameRunning(app)) try { Thread.sleep(1000); } catch (InterruptedException e) { stopped = true; }
                    if (stopped) drop(); else ui(then);
                });
            }, null, null, "取消", null);
        }

        private void install(File f, String name, String version, String newest, boolean older, CompanionPort.Item known) {
            if (dev.peanuts.companion.Installer.gameRunning(app)) { waitForGame(() -> install(f, name, version, newest, older, known)); return; }
            open("companion", "正在安装配套应用", name + "，伴侣 " + version, "现有伴侣会保留，直到新伴侣处理完成。", false, "正在检查各个部分", "正在将其放到游戏旁");
            work(() -> {
                CompanionImport.Done d;
                if (known != null) {   // the catalog's own release: installed as the catalog does, so it counts as checked and gets its updates
                    CompanionImport.Target t = CompanionImport.target(app, known.titleId);
                    CompanionPort.install(known, t.root, app.getCacheDir(), (what, n, total) -> { if ("extract".equals(what)) step(1); }, null, app);
                    ui(() -> installed(name, version, true, t));
                    return;
                }
                try { d = CompanionImport.install(app, f, fileName, wanted, older, (what, n, total) -> { if (!"verify".equals(what)) step(1); }); }
                catch (CompanionFile.Refused e) {
                    ui(() -> {
                        if (CompanionFile.Refused.OLDER.equals(e.code)) {
                            closeSteps();
                            ask("companion", "此伴侣版本较旧", name).say(e.getMessage()).note("现有版本会保留在此设备上，你可以在版本列表中返回它。")
                                    .show("安装 " + version, () -> install(f, name, version, newest, true, known), null, null, "取消", null);
                        } else if (CompanionFile.Refused.NEEDS_NEWER_APP.equals(e.code)) newerApp(name + "，伴侣 " + version, e.getMessage());
                        else no("无法使用此伴侣", name + "，伴侣 " + version, e.getMessage());
                    });
                    return;
                }
                if (newest != null) PeanutsPrefs.companionKept(app, d.info.titleId.toUpperCase(Locale.ROOT), newest);   // the player just chose the file over it
                ui(() -> installed(name, version, d.result.changed(), d.target));
            });
        }

        private void installed(String name, String version, boolean changed, CompanionImport.Target t) {
            closeSteps();
            drop();
            Feel.accepted(a);
            changed(false);
            ask("check", !changed ? "你已有此伴侣" : t.inLibrary && t.built ? "伴侣已安装" : "伴侣正在等待其游戏", name + "，伴侣 " + version)
                    .say(!changed ? "未更改任何内容。" : !t.inLibrary ? "该游戏尚不在你的游戏库中。添加并构建后，伴侣就会出现。"
                            : !t.built ? name + " 尚未构建。构建游戏后，伴侣就会显示。" : "游戏下次启动时它会显示在第二屏幕上。")
                    .show("确定", null, null, null, null, null);
        }
    }
}
