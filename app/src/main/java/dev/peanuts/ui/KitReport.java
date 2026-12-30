package dev.peanuts.ui;

import android.app.Activity;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.widget.Toast;

import dev.peanuts.app.BuildConfig;
import dev.peanuts.app.GpuHere;
import dev.peanuts.build.KitRun;
import dev.peanuts.build.KitTestReport;
import dev.peanuts.build.PnkStore;
import dev.peanuts.launch.PlayLedger;
import dev.peanuts.launch.PlayTime;

/** "Report how it runs…" in a game's Help: one question, and the app writes the test report for the game's build kit. The player sends it; the app sends nothing itself */
public final class KitReport {
    private KitReport() {}

    /** peanuts-kits' form for it; the report's text goes into its field "report" */
    private static final String FORM = "https://github.com/davdxpx/peanuts-kits/issues/new?template=8_test_report.yml";

    public static void open(Activity a, String titleId, String name) {
        String[] words = new String[KitTestReport.ANSWERS.length];
        for (int i = 0; i < words.length; i++) words[i] = KitTestReport.ANSWERS[i][0];
        new Sheet(a).setTitle("运行情况如何？").setItems(words, (d, k) -> {
            Context c = a.getApplicationContext();
            new Thread(() -> {
                String text = text(c, titleId, name, KitTestReport.ANSWERS[k][1]);
                a.runOnUiThread(() -> { if (!a.isFinishing() && !a.isDestroyed()) show(a, name, text); });
            }, "kit-report").start();
        }).setNegativeButton("取消", null).show();
    }

    private static String text(Context c, String titleId, String name, String status) {
        LibraryScanner.Title t = KitShelf.titleOf(c, titleId);
        KitRun.Phone me = KitPhone.of(c, titleId);
        PlayLedger.Entry played = PlayTime.of(c, titleId);
        return KitTestReport.block(name, titleId, GpuHere.device(), me.gpu, KitTestReport.driver(me.driver, GpuHere.label(c, titleId)), KitShelf.gameVersion(t),
                KitTestReport.kitVersion(PnkStore.builtWith(t == null ? null : t.packDir)), BuildConfig.VERSION_NAME, status, played == null ? 0 : played.lastRun,
                new java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.ROOT).format(new java.util.Date(played == null || played.last <= 0 ? System.currentTimeMillis() : played.last)));
    }

    private static void show(Activity a, String name, String text) {
        new Sheet(a).icon("share").setTitle("你的测试报告").setMessage("它与你上一次运行有关。如果你之后更改过驱动，请更正相关信息。表单还会要求提供日志：点按「分享日志…」即可保存。"
                        + (text.contains("status = \"playable\"") ? "" : " 请在备注中说明出了什么问题。") + "\n\n" + text)
                .setPositiveButton("打开表单", (d, w) -> {
                    copy(a, text);
                    Uri u = Uri.parse(FORM).buildUpon().appendQueryParameter("title", "测试报告： " + name).appendQueryParameter("report", text).build();
                    try { a.startActivity(new Intent(Intent.ACTION_VIEW, u)); }
                    catch (android.content.ActivityNotFoundException e) { Toasts.makeText(a, "此处没有浏览器。报告已复制。", Toast.LENGTH_LONG).show(); }
                })
                .setNeutralButton("复制", (d, w) -> { copy(a, text); Toasts.makeText(a, "Copied", Toast.LENGTH_SHORT).show(); })
                .setNegativeButton("关闭", null).show();
    }

    private static void copy(Context c, String text) { c.getSystemService(ClipboardManager.class).setPrimaryClip(ClipData.newPlainText("测试报告", text)); }
}
