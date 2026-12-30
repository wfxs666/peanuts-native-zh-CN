package dev.peanuts.ui;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Context;
import android.widget.Button;
import android.widget.LinearLayout;

import dev.peanuts.PeanutsPrefs;
import dev.peanuts.app.R;
import dev.peanuts.build.PnkFeedClient;
import dev.peanuts.build.PnkStore;

/**
 * The questions about a build kit or a companion, all of one shape: an icon and a title, the game and version it is about, a sentence, a card for what matters
 * most, a switch where the player vouches for a file, and up to three buttons with the safe choice in yellow.
 */
final class KitAsk {
    private final Activity a;
    private final Sheet sheet;
    private final Sheet.Body box;
    private PUi.Setting trust;
    private Runnable gone;

    KitAsk(Activity a, String icon, String title, CharSequence sub) {
        this.a = a;
        box = new Sheet.Body(a);
        if (sub != null) box.group(PUi.small(a, sub));
        sheet = new Sheet(a).icon(icon).setTitle(title).setView(box);
    }

    KitAsk say(CharSequence s) { box.add(PUi.body(a, s), 8); return this; }
    KitAsk note(CharSequence s) { box.add(PUi.small(a, s), 12); return this; }

    /** good: a head in green, else a warning's in yellow on the warning tint */
    KitAsk card(boolean good, String head, CharSequence text) {
        LinearLayout c = PUi.inner(a, good ? R.color.pn_tint : R.color.pn_warn_tint);
        c.addView(PUi.text(a, head, 13, good ? R.color.pn_leaf : R.color.pn_accent, 700));
        PUi.add(c, PUi.body(a, text), 2);
        box.add(c, 12);
        return this;
    }

    /** What the versions after `from` changed, newest first, each kind under its heading */
    KitAsk changes(PnkFeedClient.FeedEntry e, String from) {
        java.util.List<dev.peanuts.build.KitNotes.Note> notes = new java.util.ArrayList<>();
        for (PnkFeedClient.KitVersion v : e.versions)
            if (v.usable && (from == null || PnkStore.compareVersions(v.version, from) > 0)) notes.addAll(v.notes);
        if (!notes.isEmpty()) box.add(KitsUi.version(a, null, null, notes, false), 12);
        return this;
    }

    /** The player vouches for the file: the yes stays off until this is on */
    KitAsk trust() {
        trust = new PUi.Setting(a, "", "我信任此文件", null).value("仅此文件。每份文件都会单独询问").toggle(a, false, (b, on) -> Feel.toggled(b, on));
        trust.view.setOnClickListener(v -> trust.toggle.toggle());
        Icons.tile((android.widget.TextView) trust.view.getChildAt(0), "info");
        box.row(trust.view);
        return this;
    }

    /** Runs when the dialog goes without its yes or its middle button: by the no, by Back or a tap beside it */
    KitAsk gone(Runnable r) { gone = r; return this; }

    /** Each button's word and what it does (null: only closes). Back and a tap beside the dialog do nothing but close it */
    AlertDialog show(String yes, Runnable r, String mid, Runnable m, String no, Runnable n) {
        boolean[] answered = {false};
        sheet.setPositiveButton(yes, (d, w) -> { answered[0] = true; if (r != null) r.run(); });
        if (mid != null) sheet.setNeutralButton(mid, (d, w) -> { answered[0] = true; if (m != null) m.run(); });
        if (no != null) sheet.setNegativeButton(no, n == null ? null : (d, w) -> n.run());
        sheet.setOnDismissListener(d -> { if (!answered[0] && gone != null) gone.run(); });
        AlertDialog d = sheet.show();
        if (trust != null) {
            Button b = d.getButton(AlertDialog.BUTTON_POSITIVE);
            enable(b, false);
            trust.toggle.setOnCheckedChangeListener((x, on) -> { Feel.toggled(x, on); enable(b, on); });
        }
        return d;
    }

    private static void enable(Button b, boolean on) { b.setEnabled(on); b.setAlpha(on ? 1f : 0.42f); }

    static final String UNSIGNED = "它可以更改此游戏的设置和着色器列表，但不能更改游戏代码，没有签名时应用会拒绝。";

    /** A kit that was hardly tried says so before it is put in place; go runs at once for any other */
    static void get(Activity a, KitShelf.Item i, dev.peanuts.build.KitRun.Says says, String version, Runnable go) {
        if (i.companion || says == null || !says.asks()) { go.run(); return; }
        dev.peanuts.build.KitStage stage = says.stage;
        boolean broken = stage == dev.peanuts.build.KitStage.BROKEN;
        new KitAsk(a, "kit", broken ? says.here() ? "此游戏尚无法在此运行" : "此游戏尚无法运行" : stage == dev.peanuts.build.KitStage.UNTESTED ? "此套件未经测试" : "此套件为实验性版本", i.name + ", build kit " + version)
                .say(broken && says.here() ? "它曾在 " + says.run.where() + "，与你的一样，但未能运行。" + (says.instead == null ? "" : " 可配合以下驱动运行： " + dev.peanuts.build.KitRun.driverWord(says.instead.driver) + "：请先为游戏选择该驱动。") : stage.words)
                .card(false, "可能发生的情况", "游戏可能无法构建、无法启动或显示异常。你可以随时再次移除套件。")
                .show("暂不", null, null, null, "仍然获取", go);
    }

    // ---- A file's kit or companion, and the project's own is there now ----

    static void signed(Activity a, KitShelf.Item i, Runnable again) {
        Context c = a.getApplicationContext();
        if (i.companion) {
            new KitAsk(a, "companion", "目录现在已有此伴侣", i.name + "，伴侣 " + i.next)
                    .say("你使用的是文件中的套件。目录现已为此游戏提供伴侣，应用可以对其进行检查。")
                    .card(true, "如果切换", "你可以在此处查看它的更新。你的文件保留在此设备上，因此可以随时返回。")
                    .show("切换", () -> KitRow.start(a, i, null), null, null, "保留我的文件", () -> { PeanutsPrefs.companionKept(c, i.titleId, i.next); if (again != null) again.run(); });
            return;
        }
        boolean higher = i.have != null && PnkStore.compareVersions(i.have, i.next) > 0;
        new KitAsk(a, "kit", "已签名套件现已可用", i.name + ", build kit " + i.next)
                .say(higher ? "你的文件自称 " + i.have + "，签名套件为 " + i.next + "。文件套件的版本号由制作者自行决定，因此无法据此判断哪个更新。"
                        : "你使用的是来自文件的套件。项目现已为此游戏校验并签名了一个套件。")
                .card(true, "如果切换", "更新会自动推送。你的文件会留在此设备上，因此你可以返回。")
                .card(false, "如果你保留自己的文件", "只有出现更新的已签名套件时，应用才会再次询问。")
                .show("切换", () -> { KitRow.start(a, i, e -> { if (e == null) switched(a, i); }); fetching(a, "正在切换到已签名套件", i.name + ", build kit " + i.next, i.key()); }, null, null, "保留我的文件", () -> keep(a, i, again));
    }

    /** The steps of a signed kit on its way in, as KitWork says them; they close with it, and what comes after says how it ended */
    static void fetching(Activity a, String title, String sub, String key) {
        if (KitWork.of(key) == null) return;
        Steps s = new Steps(a, "kit", title, sub, "当前套件会继续使用，直到此套件处理完成。", () -> { KitWork.Step w = KitWork.of(key); if (w != null) w.stop = true; }, "正在下载已签名套件", "正在校验签名并安装到位");
        Runnable[] on = new Runnable[1];
        on[0] = () -> {
            KitWork.Step w = KitWork.of(key);
            if (w == null || !w.runs() || s.closed()) { KitWork.unlisten(on[0]); s.close(); } else if (w.checking) s.to(1);
        };
        KitWork.listen(on[0]);
        on[0].run();
    }

    private static void keep(Activity a, KitShelf.Item i, Runnable again) {
        Context c = a.getApplicationContext();
        new Thread(() -> {
            PnkFeedClient.hold(c, i.titleId, i.next);
            a.runOnUiThread(() -> { KitsUi.kitChanged(); if (again != null) again.run(); });
        }, "kit-keep").start();
    }

    /** After the switch: the build is asked for only when the signed kit is another than the file */
    private static void switched(Activity a, KitShelf.Item i) {
        if (a.isFinishing() || a.isDestroyed()) return;
        LibraryScanner.Title t = KitShelf.titleOf(a, i.titleId);
        boolean built = t != null && t.status == LibraryScanner.Status.READY && t.packDir != null, changed = built && PnkStore.changedSince(a, i.titleId, t.packDir);
        KitAsk q = new KitAsk(a, "check", built && !changed ? "你的套件现已签名" : "你现在使用的是已签名的套件", i.name + ", build kit " + i.next);
        if (!changed) q.say(built ? "已签名套件与你的文件相同，因此无需重新构建。" : "下一次构建会使用它。").show("确定", null, null, null, null, null);
        else q.say("它与你的文件不同，因此请重新构建游戏后再使用。你的存档会保留。").show("构建游戏", () -> build(a, i.titleId), null, null, "稍后", null);
    }

    /** The game's own page, at its Build area */
    static void build(Activity a, String titleId) {
        if (a instanceof KitsPage) ((KitsPage) a).build(titleId); else dev.peanuts.app.GamePagePort.openBuild(a, titleId);
    }

    // ---- Remove ----

    static void remove(Activity a, KitShelf.Item i, Runnable again) {
        Context c = a.getApplicationContext();
        KitAsk q = new KitAsk(a, "trash", i.companion ? "移除配套文件？" : "要移除此套件吗？", i.name + ", " + (i.companion ? "companion " : "构建套件 ") + KitShelf.number(i.have));
        if (i.companion) q.say("它会从此设备删除。游戏及其存档会保留。").note("目录可随时再次安装它。");
        else {
            boolean own = Upstream.profiles().containsKey(i.titleId) && ("\n" + dev.peanuts.app.BuildConfig.NX_PROFILES).contains("\n" + i.titleId + "\t");
            q.say("你构建的游戏仍可正常运行。 " + (own ? "下一次构建会使用应用自带的内容。" : "要重新构建，需要一个套件。"))
                    .note(i.file() ? "它已从应用中移除。你自己的文件副本不会被改动。" : "它可以随时重新下载。");
        }
        q.show("移除", () -> new Thread(() -> {
            String failed = null;
            try {
                if (i.companion) CompanionPort.remove(i.root, i.pack, c);
                else if (!KitWork.remove(c, i.titleId)) failed = "套件无法移除。";
            } catch (java.io.IOException | RuntimeException e) { failed = KitWork.words(e); }
            String why = failed;
            a.runOnUiThread(() -> {
                if (a.isFinishing() || a.isDestroyed()) return;
                if (why != null) { Feel.refused(a); new Sheet(a).setTitle("未移除").setMessage(why).setPositiveButton("确定", null).show(); }
                if (!i.companion) KitsUi.kitChanged();
                if (again != null) again.run();
            });
        }, "kit-remove").start(), null, null, "取消", null);
    }
}
