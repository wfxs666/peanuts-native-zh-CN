package dev.peanuts.ui;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Context;
import android.content.SharedPreferences;

import java.io.File;
import java.util.Collection;
import java.util.List;
import java.util.Map;

import dev.peanuts.PeanutsPrefs;
import dev.peanuts.build.BuildLogBundle;
import dev.peanuts.build.Kits;
import dev.peanuts.build.KitsAhead;

/**
 * The first start after an update from an app that carried every game's tables to one that downloads them (peanuts-docs/development/BUILD-KITS.md, From a bundled app): games
 * that are built play as before, and a new build needs its build kit. Asked once, only when such games are there and the player has not answered yet; nothing is
 * downloaded before the yes, and without one each build asks (the build card).
 */
final class SmallerApp {
    private SmallerApp() {}

    /** Closed without an answer, it asks once more at the next start, then no more */
    static final int TIMES = 2;
    private static boolean asked;

    /** Whether this start asks (its sizes are counted off the main thread first): the menu layout question waits for the next start (LayoutChoice.offer) */
    static boolean asking() { return asked; }

    /** Whether to ask: built games that kept no build kit's files, downloads not allowed, not answered and not asked too often */
    static boolean due(boolean remote, boolean allowed, boolean answered, int times, Collection<File> packs) {
        if (!remote || allowed || answered || times >= TIMES) return false;
        for (File p : packs) if (Kits.kept(p, Kits.RECORD) == null) return true;
        return false;
    }

    private static SharedPreferences prefs(Context c) { return c.getSharedPreferences("peanuts_smaller_app", Context.MODE_PRIVATE); }

    /** Home's scan (Library.kits): the library's games and the packs of the built ones */
    static void offer(Activity a, List<String> titleIds, Map<String, File> packs) {
        if (asked || !Kits.remote() || !PeanutsPrefs.setupDone(a) || LayoutChoice.asking() || KitsUi.asking()) return;   // one question a start
        int times = prefs(a).getInt("asked", 0);
        if (!due(true, Kits.allowed(a), prefs(a).getBoolean("answered", false), times, packs.values())) return;
        asked = true;
        Context app = a.getApplicationContext();
        new Thread(() -> {
            long[] s;
            try { s = Kits.status(app, titleIds); } catch (RuntimeException e) { return; }
            long bytes = s[3] - s[2];
            if (s[1] == s[0]) return;   // every kit is on the phone already
            a.runOnUiThread(() -> {
                if (a.isFinishing() || a.isDestroyed()) return;
                prefs(a).edit().putInt("asked", times + 1).apply();
                ask(a, packs.size(), bytes);
            });
        }, "smaller-app").start();
    }

    private static void ask(Activity a, int built, long bytes) {
        Sheet.Body box = new Sheet.Body(a);
        box.text((built == 1 ? "你构建的游戏可以游玩" : "Your " + built + " 已构建的游戏可游玩") + " 与之前一样，没有网络也可以。");
        box.text("应用现在更小了：它不再携带所有游戏的着色器列表。新的构建需要该游戏的构建套件，一个来自 Peanuts Native 的 "
                + "GitHub 上的发布版本。");
        box.note("仅在 Wi-Fi 下下载。可在 设置 › 应用 › 构建工具包 中更改。");
        AlertDialog.Builder b = PUi.sheet(a, "你的游戏保持原样", box)
                .setPositiveButton("为我的游戏下载，" + BuildLogBundle.size(bytes), (d, w) -> {
                    prefs(a).edit().putBoolean("answered", true).apply();
                    PeanutsPrefs.kitsAhead(a, "mine");
                    KitsAhead.allow(a, true);
                    KitsUi.download(a, null);   // the download in its dialog, not unseen (KitsUi.progress)
                })
                .setNegativeButton("构建时询问我", (d, w) -> prefs(a).edit().putBoolean("answered", true).apply());
        b.show();
    }
}
