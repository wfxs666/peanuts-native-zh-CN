package dev.peanuts.app;

import android.app.Activity;
import android.content.Context;
import android.os.FileObserver;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Stream;

/**
 * Save guard (the quick menu's Peanuts tab, Save timeline): a backup each time the game saves, for a game whose own saving is not stable yet. The host writes a save
 * only at the game's Commit, by a swap journalled beside the save (SaveStore.pending: the .pend markers and the set file, named after the save), so a change
 * in the save's parent folder to a name that starts with the save's is a save. QUIET_MS after the last such change (and at least MIN_GAP_MS after the last
 * guard backup, for a game that saves every few seconds) the save is copied as the game menu's Back up the save copies it (SaveStore.backupRunning, under this
 * process's lock: InGamePanel.backup), named "<time>-guard" in the backups folder Restore saves reads, so a guard backup comes back the usual way. Only the
 * newest KEEP guard backups are kept; a backup the player made is never touched. It never fills the storage the game saves to: without room for two copies
 * of the save and SPARE_BYTES it skips. One backup at a time with the game menu's (InGamePanel.backingUp). Off by default, per game.
 * <p>
 * Watching starts once the game's start has locked its save (GameActivity, after saveDir), again when its screen is made anew (InGamePeanuts.attach) and
 * when the switch is turned on; a preparation boot locks no save, so it is never guarded.
 */
final class SaveGuard {
    private SaveGuard() {}

    static final int KEEP = 10;
    static final String SUFFIX = "-guard";
    static final long QUIET_MS = 3000, MIN_GAP_MS = 60_000;
    static final long SPARE_BYTES = 256L << 20;
    private static final Handler UI = new Handler(Looper.getMainLooper());
    private static FileObserver watch;
    private static File watched;
    private static int thisSession;
    private static long lastAt;
    private static String problem;
    private static Activity act;
    private static Runnable changed;
    private static android.graphics.Bitmap shot;   // the game when it saved, for the Save timeline (SaveBack)
    private static long shotAt;

    static boolean on(Context c, String titleId) { return c.getSharedPreferences("peanuts_panel", Context.MODE_PRIVATE).getBoolean("guard_" + titleId, false); }

    static void on(Activity a, String titleId, boolean on) {
        a.getSharedPreferences("peanuts_panel", Context.MODE_PRIVATE).edit().putBoolean("guard_" + titleId, on).apply();
        if (on) start(a); else stop(a);
    }

    static int thisSession() { return thisSession; }
    static long lastAt() { return lastAt; }
    /** Why the last guard backup did not finish (the tab's line), null when it did or none was tried */
    static String problem() { return problem; }

    /** The tab's line again after a backup */
    static void listen(Runnable r) { changed = r; }

    /** The save's folder watched, when the switch is on for this game and its save is locked (UI thread) */
    static void start(Activity a) {
        act = a;
        String tid = String.valueOf(a.getIntent().getStringExtra("title_id"));
        File save = GameActivity.runSave();
        if (!on(a, tid) || save == null || save.getParentFile() == null) return;
        if (watch != null && save.equals(watched)) return;   // the same save: the screen made anew
        if (watch != null) { watch.stopWatching(); thisSession = 0; lastAt = 0; problem = null; }   // another game's save in this process
        watched = save;
        String name = save.getName();
        watch = new FileObserver(save.getParentFile(), FileObserver.MOVED_TO | FileObserver.CREATE | FileObserver.CLOSE_WRITE | FileObserver.DELETE) {
            @Override public void onEvent(int event, String path) {
                if (path != null && path.startsWith(name)) UI.post(SaveGuard::saved);
            }
        };
        watch.startWatching();
    }

    /** The switch turned off, or this screen went (a newer screen of the game keeps the watch) */
    static void stop(Activity a) {
        if (act != a) return;
        if (watch != null) { watch.stopWatching(); watch = null; watched = null; }
        UI.removeCallbacks(BACKUP);
    }

    /** The game wrote its save: a backup once it has been quiet for QUIET_MS, and not sooner than MIN_GAP_MS after the last one */
    private static void saved() {
        if (watch == null) return;
        if (SystemClock.elapsedRealtime() - shotAt > 1000 && act instanceof GameActivity) {   // one save is several changes in the folder
            shotAt = SystemClock.elapsedRealtime();
            ((GameActivity) act).look(SaveBack.PICTURE_SIDE, b -> { if (b != null) shot = b; });
        }
        UI.removeCallbacks(BACKUP);
        long wait = lastAt == 0 ? QUIET_MS : Math.max(QUIET_MS, lastAt + MIN_GAP_MS - SystemClock.elapsedRealtime());
        UI.postDelayed(BACKUP, wait);
    }

    private static final Runnable BACKUP = () -> {
        Activity a = act;
        File save = GameActivity.runSave();
        if (a == null || save == null || !save.equals(watched)) return;
        if (InGamePanel.backingUp) { UI.postDelayed(SaveGuard.BACKUP, QUIET_MS); return; }   // the game menu's backup runs: after it
        InGamePanel.backingUp = true;
        File to = SaveUi.target(a, InGamePanel.game(a));
        String id = String.valueOf(a.getIntent().getStringExtra("title_id"));
        android.graphics.Bitmap picture = shot;
        shot = null;
        new Thread(() -> {
            SaveStore.Backup b = null;
            String err = null, why = null;
            long need = size(save) * 2 + SPARE_BYTES, free = usable(to);
            if (free >= 0 && free < need) {
                err = "可用空间不足： " + free + " 字节可用， " + need + " wanted";
                why = "没有足够的可用空间来复制存档。";
            } else {
                for (int i = 0; i < 3 && b == null; i++) {
                    try { b = SaveStore.backupRunning(save, to, SaveUi.stamp() + SUFFIX); err = null; }
                    catch (IOException | RuntimeException e) {
                        err = String.valueOf(e.getMessage());
                        if (err.contains("没有存档文件夹")) break;
                        try { Thread.sleep(400); } catch (InterruptedException ie) { break; }   // the game saved again during the copy (it only reads): again
                    }
                }
                if (b == null) why = err != null && err.contains("在……期间发生更改") ? "复制时游戏持续存档。将在其下次存档时重试。" : "该存档只被读取，从未被修改。";
            }
            if (b != null) {
                SaveBack.picture(a, id, b.name, picture);
                for (String gone : prune(to, SaveBack.kept(a, id))) SaveBack.forget(a, id, gone);
                Native.note("存档保护：游戏已保存，已备份（" + b.files + " 个文件，" + b.bytes + " 字节）");
            } else {
                Native.note("[RED] [peanuts] 存档保护：" + err);
            }
            boolean done = b != null;
            String note = why;
            UI.post(() -> {
                InGamePanel.backingUp = false;
                lastAt = SystemClock.elapsedRealtime();   // a failed try also waits MIN_GAP_MS: no retry storm on a full storage
                if (done) thisSession++;
                problem = done ? null : note;
                if (changed != null) changed.run();
            });
        }, "peanuts-save-guard").start();
    };

    /** The save's bytes (its device part beside it too); 0 when it cannot be read */
    static long size(File save) {
        long n = 0;
        for (File f : new File[] {save, new File(save.getPath() + SaveStore.DEVICE_SUFFIX)}) {
            if (!f.exists()) continue;
            try (Stream<Path> s = Files.walk(f.toPath())) {
                n += s.filter(Files::isRegularFile).mapToLong(p -> p.toFile().length()).sum();
            } catch (IOException | RuntimeException e) { /* counted as far as read */ }
        }
        return n;
    }

    /** The free bytes where the backups go (its nearest folder that exists); -1 unknown */
    private static long usable(File dir) {
        for (File d = dir; d != null; d = d.getParentFile()) if (d.isDirectory()) return d.getUsableSpace();
        return -1;
    }

    /** The newest KEEP guard backups stay; older guard backups go, their names returned (the player's own backups and those kept for good never) */
    static List<String> prune(File dir, java.util.Set<String> kept) {
        List<String> gone = new ArrayList<>();
        List<SaveStore.Backup> guard = new ArrayList<>();
        for (SaveStore.Backup b : SaveStore.list(dir)) if (b.name.endsWith(SUFFIX) && !kept.contains(b.name)) guard.add(b);   // newest first
        for (int i = KEEP; i < guard.size(); i++) {
            File d = guard.get(i).dir;
            SaveStore.deleteTree(d);
            new File(d.getParentFile(), d.getName() + SaveStore.MANIFEST).delete();
            gone.add(d.getName());
        }
        return gone;
    }
}
