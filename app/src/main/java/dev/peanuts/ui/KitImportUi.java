package dev.peanuts.ui;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.widget.Toast;

import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.Locale;

import dev.peanuts.build.Kits;
import dev.peanuts.build.PnkStore;

/**
 * Use a kit file… (peanuts-docs/development/BUILD-KITS.md): the system's file picker for a `.pnk` kit archive or legacy build/mod kit `.zip`,
 * for a phone without internet. A `.pnk` kit goes the way of Import a file ({@link KitFile}); a `.zip` one through `Kits.importFile`. The pick comes back through MainActivity.onActivityResult → LibrarySettings.result → {@link #result}.
 */
public final class KitImportUi {
    private KitImportUi() {}

    static final int REQ_KIT = 91;
    private static Runnable after;   // what a kit that was taken goes on with (the build card's: build the game)
    private static Runnable ended;   // the end of the pick, taken or not (an install that waits for it: ModKitGet)

    public static void pick(Activity a, Runnable afterTaken) { pick(a, afterTaken, null); }

    static void pick(Activity a, Runnable afterTaken, Runnable atEnd) {
        ended = atEnd;
        Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("*/*")
                .putExtra(Intent.EXTRA_MIME_TYPES, new String[] {"application/zip", "application/x-zip-compressed", "application/octet-stream"});
        try { after = afterTaken; a.startActivityForResult(i, REQ_KIT); }
        catch (android.content.ActivityNotFoundException e) { after = null; Toasts.makeText(a, "此设备没有文件选择器。", Toast.LENGTH_LONG).show(); end(); }
    }

    /** Opens the file picker for a kit of one game (null: of any): Import a file's own way (KitFile) */
    public static void pickPnk(Activity a, String expectedTitleId, Runnable afterInstalled) { KitFile.pick(a, false, expectedTitleId, afterInstalled); }

    private static void end() { Runnable r = ended; ended = null; if (r != null) r.run(); }

    /** LibrarySettings.result: true when the request was this picker's */
    static boolean result(Activity a, int request, int result, Intent data) {
        if (request != REQ_KIT) return false;
        Runnable then = after;
        after = null;
        if (result != Activity.RESULT_OK || data == null || data.getData() == null) { end(); return true; }
        Uri u = data.getData();
        String file = displayName(a, u);
        if (PnkStore.isRejectedRawProfileName(file)) {
            showRawProfileRejected(a, KitImportUi::end);
            return true;
        }
        if (PnkStore.isPnkFileName(file)) {
            KitFile.take(a, u, () -> { if (then != null) then.run(); end(); });
            return true;
        }
        boolean explicitZip = file != null && file.toLowerCase(Locale.ROOT).endsWith(".zip");
        new Thread(() -> {
            String error = null;
            Kits.Taken taken = null;
            if (!explicitZip) {
                Context app = a.getApplicationContext();
                File staged = new File(PnkStore.stagingDir(app), "import-" + System.nanoTime() + ".tmp");
                try {
                    try (InputStream in = a.getContentResolver().openInputStream(u)) {
                        if (in == null) throw new IOException("This file could not be opened.");
                        PnkStore.stageStream(in, staged, PnkStore.MAX_PNK_BYTES);
                    }
                    if (PnkStore.isRawProfileMagic(staged)) {
                        PnkStore.deleteQuietly(staged);
                        a.runOnUiThread(() -> {
                            if (a.isFinishing() || a.isDestroyed()) { end(); return; }
                            showRawProfileRejected(a, KitImportUi::end);
                        });
                        return;
                    }
                    if (PnkStore.isPnkArchive(staged)) {
                        a.runOnUiThread(() -> KitFile.take(a, u, () -> { if (then != null) then.run(); end(); }));   // a .pnk under another name
                        return;
                    }
                    try (InputStream in = new FileInputStream(staged)) {
                        taken = Kits.importFile(a, in);
                    }
                } catch (IOException | SecurityException e) {
                    android.util.Log.w("peanuts", "kit import failed: " + e);
                    error = e.getMessage() == null ? "无法读取此文件。" : e.getMessage();
                } catch (RuntimeException e) {   // a provider's or a broken file's own failure: said, never the end of the app
                    android.util.Log.w("peanuts", "kit import failed: " + e);
                    error = "无法读取此文件。";
                } finally {
                    PnkStore.deleteQuietly(staged);
                }
            } else {
                try (InputStream in = a.getContentResolver().openInputStream(u)) {
                    if (in == null) throw new IOException("This file could not be opened.");
                    taken = Kits.importFile(a, in);
                } catch (IOException | SecurityException e) {
                    error = e.getMessage() == null ? "无法读取此文件。" : e.getMessage();
                } catch (RuntimeException e) {   // a provider's or a broken file's own failure: said, never the end of the app
                    error = "无法读取此文件。";
                }
            }
            String why = error;
            boolean checked = taken != null && taken.checked;
            Kits.Taken got = taken;
            dev.peanuts.build.ModKits.Kit mod = taken == null ? null : taken.mod;
            a.runOnUiThread(() -> {
                if (a.isFinishing() || a.isDestroyed()) { end(); return; }
                if (why != null) { Feel.refused(a); new Sheet(a).setTitle("未使用套件文件").setMessage(why).setPositiveButton("确定", null).setOnDismissListener(d -> end()).show(); return; }
                if (got != null && got.ask != null) { ask(a, got.ask, file, then); return; }   // an unsigned kit: the player's yes first, then (end) the rest
                if (got != null && mod == null) Library.kitsChanged();   // an unsigned kit used, or a checked one that ended it: the cover's mark at once
                if (mod != null) Toasts.makeText(a, "Mod 套件 " + mod.version + " 已校验。该游戏的“Mod 与金手指”会为该 Mod 提供它。", Toast.LENGTH_LONG).show();
                else if (got != null && got.unsigned) Toasts.makeText(a, "使用了未签名的构建套件。你之前已对该文件选择同意。", Toast.LENGTH_LONG).show();
                else if (checked) Toasts.makeText(a, "构建套件已校验。此游戏的构建会使用它。", Toast.LENGTH_LONG).show();
                else new Sheet(a).setTitle("未检查")
                        .setMessage("没有发布页指名此构建套件，因此应用无法核验其来源。它不含代码，只更改游戏的 "
                                + "表，因此游戏的构建会使用它，其卡片和日志也会注明。设置 › 应用 › 构建工具包可停止使用它。")
                        .setPositiveButton("确定", null).show();
                if (then != null) then.run();
                end();
            });
        }, "kit-import").start();
        return true;
    }

    private static void showRawProfileRejected(Activity a, Runnable onDone) {
        Feel.refused(a);
        Sheet s = new Sheet(a).setTitle("未使用套件文件")
                .setMessage("选择 .pnk 套件压缩包。原始 profile.bin 文件会在应用内自动编译。")
                .setPositiveButton("确定", null);
        if (onDone != null) s.setOnDismissListener(d -> onDone.run());
        s.show();
    }

    /** What the player reads when a kit is not used: the library's own reason (pnk's error message), with a word of what to do for the few that need one */
    static String userErrorMessage(String code, String message, Throwable error) {
        if ("native_unavailable".equals(code)) return "此应用版本无法读取 .pnk 套件。";
        if ("tier_gate".equals(code)) return "此套件未签名。";
        if ("needs_newer_app".equals(code)) {
            java.util.regex.Matcher m = java.util.regex.Pattern.compile("newer app, (\\d[\\w.-]*) or later").matcher(message == null ? "" : message);   // (pnk-crates' sentence)
            return "此套件需要 " + (m.find() ? "Peanuts Native " + m.group(1) + " 或更高版本" : "较新的应用") + "。请更新应用后重试。";
        }
        if (message != null && !message.trim().isEmpty()) return "未使用此套件： " + message.trim();
        if (error instanceof SecurityException) return "应用无法读取所选文件。";
        if (error instanceof IOException) return "无法读取或打开此文件。";
        return "无法使用此套件文件。";
    }

    /**
     * Allow unsigned build kits is on and no release names this kit file: the question, naming the file, kit.tsv's version and source, and the game. Yes is
     * remembered for this exact file (its SHA-256, Kits.acceptUnsigned), never for every kit; No drops the file and changes nothing
     */
    private static void ask(Activity a, Kits.Unsigned u, String file, Runnable then) {
        String game = u.adds ? u.name : Upstream.profiles().getOrDefault(u.titleId, u.name);
        StringBuilder m = new StringBuilder();
        m.append("文件：").append(file == null ? "一个套件文件" : file).append('\n');
        if (!u.version.isEmpty()) m.append("版本： ").append(u.version).append('\n');
        if (!u.source.isEmpty()) m.append("来源： ").append(u.source).append('\n');
        m.append("游戏：").append(game).append(" (").append(u.titleId).append(")\n");
        m.append("SHA-256： ").append(u.sha256, 0, 12).append("…\n\n");
        m.append(u.adds ? "此应用版本不包含此游戏。套件会添加它，在应用下次启动时列出。 "
                : "此游戏的构建使用此套件而非已签名套件，可能会改变游戏的运行方式。 ");
        m.append(KitsUi.UNSIGNED_WARNING);
        android.content.Context app = a.getApplicationContext();
        new Sheet(a).setTitle("使用未签名构建套件？").setMessage(m)
                .setPositiveButton("使用此套件", (d, w) -> new Thread(() -> {
                    String err = null;
                    try { Kits.acceptUnsigned(app, u.sha256); } catch (IOException e) { err = e.getMessage(); }
                    String said = err;
                    a.runOnUiThread(() -> {
                        if (a.isFinishing() || a.isDestroyed()) { end(); return; }
                        if (said != null) { Feel.refused(a); new Sheet(a).setTitle("未使用套件文件").setMessage(said).setPositiveButton("确定", null).setOnDismissListener(x -> end()).show(); return; }
                        Library.kitsChanged();   // the game's cover says Unsigned kit at once
                        Toasts.makeText(a, u.adds ? "已使用未签名构建套件。请关闭并重新打开应用以查看 " + game + "." : "已使用未签名构建套件。以下游戏的构建：" + game + " 使用它。", Toast.LENGTH_LONG).show();
                        if (then != null) then.run();
                        end();
                    });
                }, "kit-yes").start())
                .setNegativeButton("取消", (d, w) -> { Kits.declineUnsigned(app, u.sha256); end(); })
                .setOnCancelListener(d -> { Kits.declineUnsigned(app, u.sha256); end(); })
                .show();
    }

    /** The picked file's name as the picker shows it, null when the provider gives none */
    private static String displayName(Activity a, Uri u) {
        try (android.database.Cursor c = a.getContentResolver().query(u, new String[] {android.provider.OpenableColumns.DISPLAY_NAME}, null, null, null)) {
            return c != null && c.moveToFirst() ? c.getString(0) : null;
        } catch (RuntimeException e) { return null; }
    }
}
