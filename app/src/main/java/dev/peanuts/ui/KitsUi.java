package dev.peanuts.ui;

import android.animation.ObjectAnimator;
import android.animation.ValueAnimator;
import android.app.Activity;
import android.content.Context;
import android.graphics.drawable.Drawable;
import android.os.Handler;
import android.os.Looper;
import android.view.View;
import android.view.animation.LinearInterpolator;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import java.io.File;
import java.lang.ref.WeakReference;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.WeakHashMap;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.Consumer;

import dev.peanuts.PeanutsPrefs;
import dev.peanuts.app.R;
import dev.peanuts.build.BuildLogBundle;
import dev.peanuts.build.KitNotes;
import dev.peanuts.build.Kits;
import dev.peanuts.build.KitsAhead;
import dev.peanuts.build.ModKits;
import dev.peanuts.build.PnkFeedClient;
import dev.peanuts.build.PnkMigration;
import dev.peanuts.build.PnkStore;
import dev.peanuts.build.PnkTrust;

/**
 * Settings › App › Updates › Build kits (peanuts-docs/development/BUILD-KITS.md): remote .pnk kit feed controls, trust status,
 * legacy migration, local .pnk import, and (on APKs with legacy remote kits) KitsAhead controls.
 */
final class KitsUi {
    private KitsUi() {}

    private static final Object CACHE_LOCK = new Object();
    private static volatile Map<String, PnkFeedClient.FeedEntry> cachedEntries = Collections.emptyMap();
    private static volatile Map<String, Long> cachedAt = Collections.emptyMap();
    private static final Map<String, List<Consumer<PnkFeedClient.FeedEntry>>> inFlightEntries = new HashMap<>();
    private static volatile PnkFeedClient.FeedSnapshot cachedSnapshot, lastFetched;   // lastFetched stays when a kit changes: only its time is read
    private static volatile java.util.Set<String> cachedMine = java.util.Collections.emptySet();   // the library's title IDs, also of games the scan did not see
    private static final long ENTRY_CACHE_TTL_MS = 15_000L;
    private static final Handler UI = new Handler(Looper.getMainLooper());
    private static final List<WeakReference<HomeBar.Item>> syncButtons = new ArrayList<>();
    private static final WeakHashMap<HomeBar.Item, ObjectAnimator> syncSpinners = new WeakHashMap<>();
    private static final AtomicBoolean manualSyncing = new AtomicBoolean();
    private static boolean promptShownThisProcess;
    private static boolean promptActive;

    /** Whether the first-start kit feed prompt is currently on screen. */
    static boolean asking() { return promptActive; }

    /** The setup's last question, for an app that was set up before the setup asked it (shown at most once per process, never stacked over LayoutChoice or SmallerApp). */
    static void offerFeedOnFirstStart(Activity a) {
        if (a == null || a.isFinishing() || a.isDestroyed()) return;
        if (!PeanutsPrefs.setupDone(a)) return;
        if (promptShownThisProcess || promptActive || LayoutChoice.asking() || SmallerApp.asking()) return;
        if (!PnkFeedClient.feedPromptNeeded(a)) return;
        promptShownThisProcess = true;
        promptActive = true;
        new Sheet(a)
                .setTitle("要让游戏保持最新吗？")
                .setMessage("新游戏和修复以小型的构建套件形式提供，无需更新应用：每天一次，通过 Wi-Fi 从 GitHub 上的 peanuts-kits 获取。每个套件都经过签名，应用在更改游戏前会先询问。")
                .setPositiveButton("查找新套件", (d, w) -> {
                    KitsAhead.allow(a, true);
                    updateSyncButtons();
                    syncPnkFeed(a, null);
                })
                .setNegativeButton("暂不", (d, w) -> {
                    PnkFeedClient.markFeedPromptSeen(a);
                    updateSyncButtons();
                })
                .setOnCancelListener(d -> {
                    PnkFeedClient.markFeedPromptSeen(a);
                    updateSyncButtons();
                })
                .setOnDismissListener(d -> promptActive = false)
                .show();
    }

    /** Updates visibility of every live Home top-right Sync button based on whether automatic feed sync is off. */
    static void updateSyncButtons() {
        if (Looper.myLooper() != Looper.getMainLooper()) {
            UI.post(KitsUi::updateSyncButtons);
            return;
        }
        synchronized (syncButtons) {
            Iterator<WeakReference<HomeBar.Item>> it = syncButtons.iterator();
            while (it.hasNext()) {
                HomeBar.Item b = it.next().get();
                if (b == null || isActivityGone(b.getContext())) {
                    it.remove();
                    continue;
                }
                b.setVisibility(PnkFeedClient.feedAllowed(b.getContext()) ? View.GONE : View.VISIBLE);
            }
        }
    }

    private static boolean isActivityGone(Context c) {
        if (!(c instanceof Activity)) return false;
        Activity a = (Activity) c;
        return a.isFinishing() || a.isDestroyed();
    }

    private static void stopSyncSpinner(HomeBar.Item b, ImageView icon) {
        if (b != null) {
            ObjectAnimator spin = syncSpinners.remove(b);
            if (spin != null) spin.cancel();
            b.setEnabled(true);
        }
        if (icon != null) icon.setRotation(0f);
    }

    /** Home bar button (visible only while automatic feed sync is off): runs an explicit HTTPS kit catalog sync. */
    static View syncButton(Activity a) {
        HomeBar.Item b = HomeBar.item(a, R.drawable.ic_build, "同步构建套件", "同步构建套件", null, null);
        Drawable d = Icons.get(a, "sync", Icons.Ink.NORMAL);
        ImageView icon = (ImageView) b.getChildAt(0);
        if (d != null) icon.setImageDrawable(d);
        android.content.res.Configuration cf = a.getResources().getConfiguration();
        b.word.setVisibility(HomeViews.dock(cf.screenWidthDp, cf.screenHeightDp, cf.smallestScreenWidthDp) ? View.GONE : View.VISIBLE);
        b.word.setText("Sync");
        b.setVisibility(PnkFeedClient.feedAllowed(a) ? View.GONE : View.VISIBLE);
        b.setEnabled(!manualSyncing.get());
        synchronized (syncButtons) {
            syncButtons.add(new WeakReference<>(b));
        }
        b.addOnAttachStateChangeListener(new View.OnAttachStateChangeListener() {
            @Override public void onViewAttachedToWindow(View v) {
                v.setVisibility(PnkFeedClient.feedAllowed(v.getContext()) ? View.GONE : View.VISIBLE);
                v.setEnabled(!manualSyncing.get());
            }
            @Override public void onViewDetachedFromWindow(View v) {
                stopSyncSpinner(b, icon);
            }
        });
        b.setOnClickListener(Haptics.on(Haptics.Word.CLICK, v -> startManualSync(a, b, icon)));
        return b;
    }

    private static void startManualSync(Activity a, HomeBar.Item b, ImageView icon) {
        if (a == null || a.isFinishing() || a.isDestroyed()) return;
        if (!manualSyncing.compareAndSet(false, true)) return;
        stopSyncSpinner(b, icon);
        b.setEnabled(false);
        ObjectAnimator spin = ObjectAnimator.ofFloat(icon, "rotation", 0f, 360f);
        spin.setDuration(800L);
        spin.setRepeatCount(ValueAnimator.INFINITE);
        spin.setInterpolator(new LinearInterpolator());
        syncSpinners.put(b, spin);
        spin.start();
        Context app = a.getApplicationContext();
        WeakReference<Activity> aRef = new WeakReference<>(a);
        WeakReference<HomeBar.Item> bRef = new WeakReference<>(b);
        WeakReference<ImageView> iconRef = new WeakReference<>(icon);
        new Thread(() -> {
            PnkFeedClient.FeedSnapshot res = null;
            try {
                res = PnkFeedClient.syncFeedManual(app, null);
            } catch (RuntimeException e) {
                res = new PnkFeedClient.FeedSnapshot(false, "", "", 0L, 0L, Collections.emptyList(),
                        e.getMessage() != null ? e.getMessage() : "无法连接 peanuts-kits。");
            } finally {
                PnkFeedClient.FeedSnapshot snap = res;
                UI.post(() -> {
                    manualSyncing.set(false);
                    stopSyncSpinner(bRef.get(), iconRef.get());
                    synchronized (syncButtons) {
                        Iterator<WeakReference<HomeBar.Item>> it = syncButtons.iterator();
                        while (it.hasNext()) {
                            HomeBar.Item item = it.next().get();
                            if (item == null || isActivityGone(item.getContext())) {
                                it.remove();
                            } else {
                                item.setEnabled(true);
                            }
                        }
                    }
                    if (snap != null && snap.signatureVerified && snap.error == null) {
                        cacheSnapshot(snap);
                        Library.kitsChanged();
                    }
                    Activity act = aRef.get();
                    if (act == null || act.isFinishing() || act.isDestroyed()) return;
                    if (snap != null && snap.signatureVerified && snap.error == null) {
                        int total = snap.entries.size();
                        int ready = 0;
                        int newerApp = 0;
                        for (PnkFeedClient.FeedEntry e : snap.entries) {
                            if (!e.compatible) {
                                newerApp++;
                            } else if (e.hasUpdate || (e.impact == PnkFeedClient.UpdateImpact.FRESH_INSTALL && pnkCanDownload(e))) {
                                ready++;
                            }
                        }
                        StringBuilder msg = new StringBuilder();
                        msg.append("Checked ").append(total).append(total == 1 ? " kit." : " kits.");
                        if (ready > 0) {
                            msg.append(" ").append(ready).append(ready == 1 ? " 个套件已准备好，可以安装或更新。" : " 个套件已准备好，可以安装或更新。");
                        } else {
                            msg.append(" 一切均为最新。");
                        }
                        if (newerApp > 0) {
                            msg.append(" ").append(newerApp).append(newerApp == 1 ? " 个需要更高版本的应用。" : " 个需要更高版本的应用。");
                        }
                        new Sheet(act)
                                .setTitle("构建套件目录已同步")
                                .setMessage(msg.toString())
                                .setPositiveButton("确定", null)
                                .setNegativeButton("启用自动同步", (d, w) -> {
                                    KitsAhead.allow(act, true);
                                    updateSyncButtons();
                                    Library.kitsChanged();
                                })
                                .show();
                    } else {
                        String err = (snap != null && snap.error != null) ? snap.error : "无法连接 peanuts-kits。";
                        new Sheet(act)
                                .setTitle("构建套件同步失败")
                                .setMessage(err)
                                .setPositiveButton("确定", null)
                                .show();
                    }
                });
            }
        }, "pnk-manual-sync").start();
    }

    static View row(Activity a) {
        PUi.Setting r = new PUi.Setting(a, "", "构建套件", null).chevron(a);
        r.value(cachedRowLine(a));
        r.view.setMinimumHeight(PUi.dp(a, 48));
        r.view.setOnClickListener(Haptics.on(Haptics.Word.TICK, v -> KitsPage.open(a, false)));
        refreshSummaryAsync(a, () -> {
            if (r.view.isAttachedToWindow()) r.value(cachedRowLine(a));
        });
        return r.view;
    }

    /** In-memory row text (zero disk I/O or JSON parsing on the UI thread). */
    private static String cachedRowLine(Activity a) {
        PnkFeedClient.FeedSnapshot snap = cachedSnapshot;
        int updates = 0, signed = 0;
        if (snap != null) for (PnkFeedClient.FeedEntry e : snap.entries)
            if (e.hasUpdate && (GameSheet.titleOf(e.titleId) != null || cachedMine.contains(e.titleId))) { if (e.fromFile) signed++; else updates++; }
        String s = updates == 0 ? "" : updates == 1 ? "1 个更新" : updates + " updates";
        if (signed > 0) s += (s.isEmpty() ? "" : "，以及 ") + (signed == 1 ? "一个适用于你文件的已签名套件" : signed + " 个用于你的文件的已签名套件");
        if (!s.isEmpty()) return s;
        return PnkFeedClient.feedAllowed(a) ? "构建游戏所需内容，保持最新" : "构建游戏所需内容。不会查找新的。";
    }

    // ---- In-memory .pnk feed cache (zero UI-thread disk/JSON I/O) ----

    static PnkFeedClient.FeedEntry cachedEntry(String titleId) {
        if (titleId == null || titleId.isEmpty()) return null;
        return cachedEntries.get(titleId.toUpperCase(Locale.ROOT));
    }

    static void cacheFeedEntry(String titleId, PnkFeedClient.FeedEntry entry) {
        if (titleId == null || titleId.isEmpty()) return;
        String key = titleId.toUpperCase(Locale.ROOT);
        synchronized (CACHE_LOCK) {
            Map<String, PnkFeedClient.FeedEntry> nextEntries = new HashMap<>(cachedEntries);
            Map<String, Long> nextAt = new HashMap<>(cachedAt);
            if (entry == null) {
                nextEntries.remove(key);
            } else {
                nextEntries.put(key, entry);
            }
            nextAt.put(key, System.currentTimeMillis());
            cachedEntries = Collections.unmodifiableMap(nextEntries);
            cachedAt = Collections.unmodifiableMap(nextAt);
        }
    }

    static void cacheSnapshot(PnkFeedClient.FeedSnapshot snap) {
        if (snap == null) return;
        long now = System.currentTimeMillis();
        Map<String, PnkFeedClient.FeedEntry> nextEntries = new HashMap<>();
        Map<String, Long> nextAt = new HashMap<>();
        for (PnkFeedClient.FeedEntry e : snap.entries) {
            if (e.titleId == null || e.titleId.isEmpty() || "fixes".equalsIgnoreCase(e.titleId)) continue;
            String key = e.titleId.toUpperCase(Locale.ROOT);
            nextEntries.put(key, e);
            nextAt.put(key, now);
        }
        synchronized (CACHE_LOCK) {
            cachedSnapshot = snap;
            lastFetched = snap;
            cachedEntries = Collections.unmodifiableMap(nextEntries);
            cachedAt = Collections.unmodifiableMap(nextAt);
        }
    }

    static void invalidateFeedCache() {
        synchronized (CACHE_LOCK) {
            cachedEntries = Collections.emptyMap();
            cachedAt = Collections.emptyMap();
            cachedSnapshot = null;
        }
    }

    private static void refreshSummaryAsync(Activity a, Runnable onDone) {
        Context app = a.getApplicationContext();
        new Thread(() -> {
            PnkFeedClient.FeedSnapshot snap = PnkFeedClient.readCachedSnapshot(app);
            cacheSnapshot(snap);
            java.util.Set<String> mine = new java.util.HashSet<>();
            for (LibraryScanner.Title t : KitShelf.library(app)) mine.add(t.titleId.toUpperCase(Locale.ROOT));
            cachedMine = mine;
            if (onDone != null) {
                a.runOnUiThread(() -> {
                    if (a.isFinishing() || a.isDestroyed()) return;
                    onDone.run();
                });
            }
        }, "pnk-ui-summary").start();
    }

    /** Coalesces concurrent refreshes for the same titleId off the UI thread and delivers back on the UI thread. */
    static void refreshFeedEntryAsync(Activity a, String titleId, Consumer<PnkFeedClient.FeedEntry> onReady) {
        if (a == null || titleId == null || titleId.isEmpty()) return;
        String key = titleId.toUpperCase(Locale.ROOT);
        Long at;
        PnkFeedClient.FeedEntry existing;
        boolean startWorker = false;
        synchronized (CACHE_LOCK) {
            at = cachedAt.get(key);
            existing = cachedEntries.get(key);
            if (at == null || (System.currentTimeMillis() - at) >= ENTRY_CACHE_TTL_MS) {
                List<Consumer<PnkFeedClient.FeedEntry>> waiters = inFlightEntries.get(key);
                if (waiters == null) {
                    waiters = new ArrayList<>();
                    inFlightEntries.put(key, waiters);
                    startWorker = true;
                }
                if (onReady != null) waiters.add(onReady);
            }
        }
        if (at != null && (System.currentTimeMillis() - at) < ENTRY_CACHE_TTL_MS) {
            if (onReady != null) onReady.accept(existing);
            return;
        }
        if (!startWorker) return;
        Context app = a.getApplicationContext();
        new Thread(() -> {
            PnkFeedClient.FeedEntry entry = PnkFeedClient.entryFor(app, key);
            List<Consumer<PnkFeedClient.FeedEntry>> waiters;
            synchronized (CACHE_LOCK) {
                cacheFeedEntry(key, entry);
                waiters = inFlightEntries.remove(key);
            }
            if (waiters != null && !waiters.isEmpty()) {
                a.runOnUiThread(() -> {
                    if (a.isFinishing() || a.isDestroyed()) return;
                    for (Consumer<PnkFeedClient.FeedEntry> w : waiters) w.accept(entry);
                });
            }
        }, "pnk-entry").start();
    }

    private static void safeDismiss(Activity a, android.app.AlertDialog d) {
        if (d == null || a.isFinishing() || a.isDestroyed()) return;
        try {
            if (d.isShowing()) d.dismiss();
        } catch (IllegalArgumentException ignored) {
        }
    }

    static boolean pnkHasUpdateNotice(PnkFeedClient.FeedEntry e) {
        return e != null && (e.hasUpdate || !e.compatible || e.impact == PnkFeedClient.UpdateImpact.NEEDS_NEWER_APP);
    }

    static boolean pnkHasLibraryNotice(PnkFeedClient.FeedEntry e) {
        return e != null && (pnkHasUpdateNotice(e)
                || (e.impact == PnkFeedClient.UpdateImpact.FRESH_INSTALL && pnkCanDownload(e)));
    }

    static boolean pnkCanDownload(PnkFeedClient.FeedEntry e) {
        return e != null
                && e.compatible
                && e.impact != PnkFeedClient.UpdateImpact.NEEDS_NEWER_APP
                && (e.hasUpdate || e.impact == PnkFeedClient.UpdateImpact.FRESH_INSTALL)
                && e.downloadUrl != null
                && !e.downloadUrl.isEmpty();
    }

    static boolean pnkIsPlayOnly(PnkFeedClient.FeedEntry e) {
        return e != null && (e.impact == PnkFeedClient.UpdateImpact.PLAY_ONLY
                || e.impact == PnkFeedClient.UpdateImpact.META_ONLY);
    }

    static String pnkImpactBadge(PnkFeedClient.FeedEntry e) {
        if (e == null) return null;
        if (!e.compatible || e.impact == PnkFeedClient.UpdateImpact.NEEDS_NEWER_APP) {
            String app = appFor(e);
            return app == null ? "需要更新版应用" : "需要应用 " + app;
        }
        if (e.fromFile && e.hasUpdate) return "已签名套件已可用";
        switch (e.impact) {
            case PLAY_ONLY:
            case META_ONLY:
                return "更新已就绪，无需重新构建";
            case UPDATE:
                return "有可用更新";
            case REBUILD_CONTENT:
            case REBUILD_SHADERS:
            case REBUILD_CODE:
                return "有可用更新，需重新构建";
            case FRESH_INSTALL:
                return "套件可用";
            default:
                return null;
        }
    }

    static String pnkImpactDetail(PnkFeedClient.FeedEntry e) {
        if (e == null) return "未找到套件更新。";
        String ver = (e.version == null || e.version.isEmpty()) ? "新版本" : "版本 " + e.version;
        if (!e.compatible || e.impact == PnkFeedClient.UpdateImpact.NEEDS_NEWER_APP) {
            String app = appFor(e);
            return app == null ? "需要更新版应用。" : "需要应用版本 " + app + " 或更高版本。";
        }
        if (e.fromFile && e.hasUpdate) return "你使用的是来自文件的套件。已签名的套件现已在此。";
        switch (e.impact) {
            case PLAY_ONLY:
                return ver + " 已就绪，无需重新构建。";
            case META_ONLY:
                return ver + " 仅更新元数据。无需重新构建。";
            case UPDATE:
                return ver + " 可用。下载完成后，应用会说明是否需要重新构建游戏。";
            case REBUILD_SHADERS:
                return ver + " 可用。需要重新构建着色器。";
            case REBUILD_CODE:
                return ver + " 可用。需要重新构建游戏代码。";
            case REBUILD_CONTENT:
                return ver + " 可用。需要重新构建。";
            case FRESH_INSTALL:
                return ver + " 可供安装。";
            default:
                return "已是最新。";
        }
    }

    /** The release the waiting version needs, or null when the feed does not say */
    private static String appFor(PnkFeedClient.FeedEntry e) {
        PnkFeedClient.KitVersion w = e.waiting();
        return w == null || w.minAppVersion == null || w.minAppVersion.isEmpty() ? null : w.minAppVersion;
    }

    /** Takes the newest signed kit this app can use, with its progress in a dialog; afterInstalled runs once it is in place */
    static void downloadPnkUpdate(Activity a, PnkFeedClient.FeedEntry entry, Runnable afterInstalled) {
        if (a == null || entry == null) return;
        PnkFeedClient.KitVersion v = entry.newest();
        if (!entry.compatible || v == null) {
            new Sheet(a).setTitle("需要更新版应用")
                    .setMessage(pnkImpactDetail(entry))
                    .setPositiveButton("确定", null)
                    .show();
            return;
        }
        if (!pnkCanDownload(entry)) return;
        if (entry.fromFile) {   // the player's own file is in use: it never goes without a question
            KitShelf.Item i = new KitShelf.Item(false, entry.titleId, entry.name, true);
            i.entry = entry;
            i.have = entry.installedVersion;
            i.next = v.version;
            i.state = KitShelf.State.SIGNED;
            KitAsk.signed(a, i, afterInstalled);
            return;
        }
        KitShelf.Item i = new KitShelf.Item(false, entry.titleId, entry.name, true);
        KitAsk.get(a, i, entry.installed ? null : v.says(null, KitPhone.of(a, entry.titleId)), v.version, () -> fetch(a, entry, v, afterInstalled));
    }

    private static void fetch(Activity a, PnkFeedClient.FeedEntry entry, PnkFeedClient.KitVersion v, Runnable afterInstalled) {
        String key = "k:" + entry.titleId;
        Sheet.Body box = new Sheet.Body(a);
        box.group(PUi.small(a, entry.name + ", build kit " + v.version));
        TextView line = box.text("");
        android.widget.ProgressBar bar = Strip.card(a);
        bar.setMax(1000);
        box.add(bar, 10);
        android.app.AlertDialog d = new Sheet(a).icon("kit").setTitle("正在获取套件").setView(box)
                .setNegativeButton("取消", (x, w) -> { KitWork.Step s = KitWork.of(key); if (s != null) s.stop = true; }).show();
        d.setCanceledOnTouchOutside(false);
        Runnable tick = () -> {
            KitWork.Step s = KitWork.of(key);
            if (s == null) { safeDismiss(a, d); return; }   // another place had asked for the same kit, and it is in place
            if (!s.runs()) return;
            line.setText(s.waiting ? "排在下一个" : s.checking ? "正在校验签名" : "正在下载， " + BuildLogBundle.size(s.done) + " of " + BuildLogBundle.size(Math.max(s.total, v.sizeBytes)));
            bar.setProgress(s.permille());
        };
        KitWork.listen(tick);
        d.setOnDismissListener(x -> KitWork.unlisten(tick));
        KitWork.kit(a, entry.titleId, v, e -> {
            if (a.isFinishing() || a.isDestroyed()) return;
            safeDismiss(a, d);
            if (e instanceof KitWork.Stopped) return;
            if (e != null) {
                Feel.refused(a);
                new Sheet(a).setTitle("套件下载失败").setMessage(KitWork.words(e)).setPositiveButton("确定", null).show();
                return;
            }
            Feel.accepted(a);
            Library.rescan(a, () -> { if (!a.isFinishing() && !a.isDestroyed() && afterInstalled != null) afterInstalled.run(); });
        });
        tick.run();
    }

    /** A game's kit was installed, removed or changed: what was read of the feed is read again, and Home with it */
    static void kitChanged() {
        invalidateFeedCache();
        Library.kitsChanged();
    }

    /** When the feed was fetched last, 0 for never */
    static long fetchedAt() { PnkFeedClient.FeedSnapshot s = lastFetched; return s == null ? 0 : s.fetchedAtMs; }

    /**
     * The game sheet's row (GameSheet): which build kit the game builds with and, when its pack was built with an older one, that a newer one is there;
     * a tap shows What's new. null in a bundled APK and for a game with no kit
     */
    static View sheetRow(Activity a, String titleId, String name, java.io.File pack) {
        if (!Kits.remote()) return null;
        String now = Kits.version(a, titleId);
        String mark = Kits.mark(a, titleId, pack);
        if (mark != null) {   // an unsigned kit: no release names it, so no version and no What's new
            PUi.Setting r = new PUi.Setting(a, "", "构建套件", null).value(mark.equals(Kits.MARK)
                    ? "未签名的套件，未经项目检查" : "使用未签名套件构建。请用已签名套件重新构建");
            Icons.tile((TextView) r.view.getChildAt(0), "kit");
            return r.view;
        }
        if (now.isEmpty()) return null;
        String built = Kits.keptVersion(pack);
        java.util.List<KitNotes.Version> h = Kits.history(a, titleId);
        String date = h.isEmpty() || !h.get(0).version.equals(now) ? null : day(h.get(0).date);
        String value = !built.isEmpty() && KitNotes.compare(built, now) < 0 ? "构建使用 " + built + "。版本 " + now + " 已就绪，重新构建即可使用。"
                : Kits.isUnchecked(a, titleId) ? "未检查，你自己的文件" : now + (date == null ? "" : ", " + date) + (h.isEmpty() ? "" : ". 新内容");
        PUi.Setting r = new PUi.Setting(a, "", "构建套件", null).value(value);
        if (!h.isEmpty()) { r.chevron(a); r.view.setOnClickListener(Haptics.on(Haptics.Word.TICK, v -> history(a, titleId, name, built))); }
        Icons.tile((TextView) r.view.getChildAt(0), "kit");
        return r.view;
    }

    /** What's new in the build kit: the game's versions, newest first, the one its pack was built with marked in use. Three show, the older ones on a tap */
    static void history(Activity a, String titleId, String name, String inUse) {
        java.util.List<KitNotes.Version> h = Kits.history(a, titleId);
        String now = Kits.version(a, titleId);
        Sheet.Body wrap = new Sheet.Body(a);
        wrap.text(name);
        Sheet.Body older = new Sheet.Body(a);
        int n = 0;
        for (KitNotes.Version v : h) {
            String d = day(v.date);
            View e = version(a, v.version + (v.version.equals(inUse) ? "，使用中" : v.version.equals(now) && !inUse.isEmpty() && KitNotes.compare(inUse, now) < 0 ? "，就绪" : ""),
                    (d == null ? "" : d + ", ") + "since " + v.app, v.notes, false);
            (n++ < SHOWN ? wrap : older).group(e);
        }
        if (n > SHOWN) {
            android.widget.Button more = PUi.button(a, n == SHOWN + 1 ? "显示旧版本" : "显示 " + (n - SHOWN) + " 旧版本", PUi.Kind.QUIET, null);
            more.setOnClickListener(Haptics.on(Haptics.Word.TICK, v -> {
                more.setVisibility(View.GONE);
                older.setVisibility(View.VISIBLE);
                older.requestFocus();   // a controller goes on reading where the button was
            }));
            more.setLayoutParams(PUi.wrap());
            wrap.add(more, Sheet.NOTE);   // a quiet line of the list above
            older.setVisibility(View.GONE);
            older.setFocusable(true);
            wrap.group(older);
        }
        if (h.isEmpty()) wrap.text("此游戏的构建套件还没有历史记录。");
        PUi.sheet(a, "构建套件更新内容", wrap).setPositiveButton("关闭", null).show();
    }

    private static final int SHOWN = 3;

    /**
     * A version as What's new shows it, of a build kit or a mod kit: its number and the line below it (null: without), where it comes from, then each kind's heading
     * with its sentences, and who made it, once below the sentences of the same people
     */
    static LinearLayout version(Activity a, String title, String below, java.util.List<KitNotes.Note> notes, boolean mod) {
        LinearLayout e = new LinearLayout(a);
        e.setOrientation(LinearLayout.VERTICAL);
        e.setBackground(PUi.round(PUi.col(a, dev.peanuts.app.R.color.pn_tint), PUi.dp(a, 16), 0, 0));
        e.setPadding(PUi.dp(a, 16), PUi.dp(a, 12), PUi.dp(a, 16), PUi.dp(a, 12));
        if (title != null) e.addView(PUi.text(a, title, 15, dev.peanuts.app.R.color.pn_text, 700), PUi.wrap());
        if (below != null) e.addView(PUi.small(a, below), PUi.wrap());
        java.util.List<KitNotes.Note> told = new java.util.ArrayList<>();
        for (KitNotes.Note n : notes) if (n.kind.equals(KitNotes.ABOUT)) PUi.add(e, PUi.text(a, n.text, 15, dev.peanuts.app.R.color.pn_text_2, 400), 3); else told.add(n);
        String kind = "";
        for (int i = 0; i < told.size(); i++) {
            KitNotes.Note n = told.get(i);
            String head = heading(n.kind, mod);
            if (!n.kind.equals(kind) && !head.isEmpty()) PUi.add(e, PUi.text(a, head, 13, dev.peanuts.app.R.color.pn_accent, 700), 8);
            kind = n.kind;
            PUi.add(e, PUi.body(a, n.text), head.isEmpty() ? 8 : 3);
            String by = KitNotes.by(n.authors);
            if (!by.isEmpty() && (i + 1 == told.size() || !told.get(i + 1).authors.equals(n.authors))) PUi.add(e, PUi.small(a, by), 3);
        }
        return e;
    }

    /** A kind's heading; "" for a kind this app does not know: its sentences stand without one */
    private static String heading(String kind, boolean mod) {
        switch (kind) {
            case KitNotes.NEW: return "New";
            case KitNotes.GAME: return "游戏版本";
            case KitNotes.FIXED: return "固定";
            case KitNotes.CHANGED: return "已更改";
            case KitNotes.SHADERS: return "着色器";
            case KitNotes.NOT: return mod ? "不在其中" : "已不在其中";
            default: return "";
        }
    }

    /** "2026-11-30" as "30 November" (this year) or "30 November 2025" */
    static String day(String iso) {
        try {
            java.time.LocalDate d = java.time.LocalDate.parse(iso);
            String f = d.getYear() == java.time.LocalDate.now().getYear() ? "d MMMM" : "d MMMM yyyy";
            return d.format(java.time.format.DateTimeFormatter.ofPattern(f, java.util.Locale.ENGLISH));
        } catch (RuntimeException e) { return null; }
    }

    /** Settings › App › Updates › Mod kits, in an APK that brings its build kits: downloads of newer mod kits, a check now, and Use a kit file… */
    static View modRow(Activity a) {
        PUi.Setting r = new PUi.Setting(a, "", "Mod 套件", null).chevron(a);
        Runnable line = () -> r.value(Kits.allowed(a) ? "较新的会通过 Wi-Fi 下载" : "关闭，不下载任何内容");
        line.run();
        r.view.setOnClickListener(Haptics.on(Haptics.Word.TICK, v -> modSheet(a, line)));
        return r.view;
    }

    private static void modSheet(Activity a, Runnable changed) {
        Sheet.Body wrap = new Sheet.Body(a);
        wrap.text("模组套件会把整个模组（例如 CTGP Deluxe）转换为适合你的游戏版本。应用会提供模组套件。更新的版本会下载 "
                + "仅在你允许时才会，而已安装的模组只有在游戏的「模组和金手指」中更新时才会改变。");
        android.widget.Switch allow = new android.widget.Switch(a);
        allow.setText(PUi.joined("下载 Mod 套件", "来自 GitHub 上 Peanuts Native 的发布页。关闭则不下载任何内容"));
        allow.setChecked(Kits.allowed(a));
        allow.setMinHeight(PUi.dp(a, 48));
        wrap.group(allow);
        TextView state = PUi.body(a, "");
        state.setVisibility(View.GONE);
        wrap.add(state, Sheet.NOTE);
        PUi.Setting check = new PUi.Setting(a, "", "立即检查", null).chevron(a);
        Runnable show = () -> { boolean on = Kits.allowed(a); check.view.setEnabled(on); check.view.setAlpha(on ? 1f : 0.4f); };
        Runnable look = () -> {
            state.setText("检查中。");
            state.setVisibility(View.VISIBLE);
            android.content.Context app = a.getApplicationContext();
            new Thread(() -> {
                int before = ModKits.count(app);
                boolean ok = ModKits.refresh(app, s -> android.util.Log.i("peanuts", s));
                boolean more = ModKits.count(app) > before;
                a.runOnUiThread(() -> state.setText(!ok ? "无法下载模组套件列表。本设备上的模组套件保持原样。"
                        : more ? "已检查。存在更新的模组套件。游戏的“模组与作弊”中会显示。" : "已检查。没有更新的模组套件。"));
            }, "mod-kits").start();
        };
        check.view.setOnClickListener(Haptics.on(Haptics.Word.TICK, v -> look.run()));
        show.run();
        allow.setOnCheckedChangeListener((x, on) -> {
            Haptics.play(x, Haptics.Word.CLICK);
            boolean now = Kits.allow(a, on);
            KitsAhead.schedule(a);   // off: cancels the checks
            if (now) look.run(); else state.setVisibility(View.GONE);
            show.run(); changed.run();
        });
        Icons.tile((TextView) check.view.getChildAt(0), "update");
        wrap.row(check.view);
        PUi.Setting file = new PUi.Setting(a, "", "使用套件文件…", Haptics.on(Haptics.Word.TICK, v -> KitImportUi.pick(a, null)))
                .value("在另一台设备上下载的模组包").chevron(a);
        Icons.tile((TextView) file.view.getChildAt(0), "folder");
        wrap.row(file.view);
        PUi.sheet(a, "Mod 套件", wrap).setPositiveButton("完成", null).show();
    }

    private static void syncPnkFeed(Activity a, Runnable onDone) {
        AtomicBoolean cancelled = new AtomicBoolean(false);
        android.app.AlertDialog d = new Sheet(a)
                .setTitle("正在检查套件源")
                .setMessage("正在连接已签名的 .pnk 套件源。")
                .setNegativeButton("取消", (x, w) -> cancelled.set(true))
                .setOnCancelListener(x -> cancelled.set(true))
                .show();
        Context app = a.getApplicationContext();
        new Thread(() -> {
            PnkFeedClient.FeedSnapshot snap = PnkFeedClient.syncFeed(app, new PnkFeedClient.Progress() {
                @Override public void at(long done, long total) {
                    a.runOnUiThread(() -> {
                        if (a.isFinishing() || a.isDestroyed() || !d.isShowing()) return;
                        String msg = total > 0
                                ? "Downloaded " + BuildLogBundle.size(done) + " of " + BuildLogBundle.size(total) + "."
                                : "Downloaded " + BuildLogBundle.size(done) + ".";
                        Sheet.message(d, msg);
                    });
                }

                @Override public boolean stopped() {
                    return cancelled.get();
                }
            });
            if (snap.signatureVerified) {
                cacheSnapshot(snap);
            } else {
                invalidateFeedCache();
            }
            a.runOnUiThread(() -> {
                if (a.isFinishing() || a.isDestroyed()) return;
                safeDismiss(a, d);
                if (cancelled.get()) return;
                Library.kitsChanged();
                if (snap.signatureVerified && snap.error == null) {
                    Toasts.makeText(a, "套件源已更新（序列号 " + snap.feedSerial + ").", Toast.LENGTH_SHORT).show();
                } else {
                    new Sheet(a).setTitle("套件源检查")
                            .setMessage(snap.error != null ? snap.error : "无法验证更新源。")
                            .setPositiveButton("确定", null)
                            .show();
                }
                if (onDone != null) onDone.run();
            });
        }, "pnk-feed-sync").start();
    }

    /** What an unsigned build kit means, in the question about one (KitImportUi) */
    static final String UNSIGNED_WARNING = "未签名构建包是 Peanuts Native 任何发布版本都未列出的包文件，来自他人或由你制作。项目并未检查过它。 "
            + "它可能导致该游戏构建或运行出错。它不能带来代码或代码补丁，但可以改变应用自身挂钩在该游戏代码中的位置， "
            + "仅对该游戏有效。每个套件文件在使用前都会询问， "
            + "使用它的游戏会在卡片、页面和日志中显示「未签名套件」。";

    /**
     * Allow unsigned build kits (BUILD-KITS.md, "Unsigned kits"): off by default; on asks once more with the warning. Off again deletes nothing: the kits stay,
     * unused. Remove unsigned kits when there are any. Only here and in Use a kit file…'s question: the control interface has no way to either
     */
    private static void unsignedRows(Activity a, Sheet.Body wrap, Runnable changed) {
        android.widget.Switch sw = new android.widget.Switch(a);
        sw.setText(PUi.joined("允许未签名构建套件", "关闭：仅使用发布页指名的套件。" + UNSIGNED_WARNING));
        sw.setChecked(Kits.unsignedAllowed(a));
        sw.setMinHeight(PUi.dp(a, 48));
        wrap.group(sw);
        java.util.List<String> games = Kits.unsignedGames(a);
        PUi.Setting remove = new PUi.Setting(a, "", "移除未签名的套件", null).chevron(a)
                .value(games.size() == 1 ? "1 个游戏有 1 个" : games.size() + " 个游戏使用它");
        Icons.tile((TextView) remove.view.getChildAt(0), "close");
        remove.view.setVisibility(games.isEmpty() ? View.GONE : View.VISIBLE);
        remove.view.setOnClickListener(Haptics.on(Haptics.Word.TICK, v -> new Sheet(a).setTitle("移除未签名的套件？")
                .setMessage("使用某个套件构建的游戏会再次取用其已签名的套件。仅由未签名套件添加的游戏，从下次启动起不再列出。构建会保留。")
                .setPositiveButton("移除", (d, w) -> { Kits.removeUnsigned(a); remove.view.setVisibility(View.GONE); changed.run(); Library.kitsChanged(); })
                .setNegativeButton("取消", null).show()));
        wrap.row(remove.view);
        boolean[] quiet = {false};
        sw.setOnCheckedChangeListener((x, on) -> {
            if (quiet[0]) return;
            Haptics.play(x, Haptics.Word.CLICK);
            if (!on) {
                Kits.allowUnsigned(a, false);
                if (!Kits.unsignedGames(a).isEmpty())
                    new Sheet(a).setTitle("未签名的构建套件已关闭")
                            .setMessage("未签名套件仍留在此手机上，但不会使用。用它构建过的游戏需要已签名套件：请重新构建。只有未签名套件"
                                    + "添加的游戏从下次启动应用起将不再受支持。").setPositiveButton("确定", null).show();
                changed.run();
                Library.kitsChanged();
                return;
            }
            new Sheet(a).setTitle("允许未签名的构建套件？").setMessage(UNSIGNED_WARNING)
                    .setPositiveButton("允许", (d, w) -> { Kits.allowUnsigned(a, true); changed.run(); Library.kitsChanged(); })
                    .setNegativeButton("取消", null)
                    .setOnDismissListener(d -> { quiet[0] = true; sw.setChecked(Kits.unsignedAllowed(a)); quiet[0] = false; })
                    .show();
        });
    }

    /** The player's download (KitsAhead.start; the run going on when there is one), in its dialog; after (or null): when the dialog closes. Every tap that starts
     * kit downloads comes here (this sheet, SmallerApp's yes); the daily check and a library scan stay in the background */
    static void download(Activity a, Runnable after) {
        start(a, false);
        progress(a, after);
    }

    /** The player's run: what it brings for games without a kit is put in place at its end, also when the page is closed */
    static void start(Activity a, boolean mobile) {
        Context app = a.getApplicationContext();
        KitsAhead.start(app, mobile, () -> KitWork.place(app));
    }

    private static android.app.AlertDialog shown;   // the download's dialog while it shows: one at a time

    /**
     * The download as it is: the kits on the phone of the kits wanted, their megabytes, the game whose kit downloads now. Hide leaves it running (Build kits
     * shows it again while it runs), Cancel stops it. At its end what came, or what stopped it and the way on. after: when it closes
     */
    static void progress(Activity a, Runnable after) {
        if (shown != null && shown.isShowing() && shown.getWindow().getDecorView().isAttachedToWindow()) return;   // (not one of an activity Android made again)
        Sheet.Body box = new Sheet.Body(a);
        TextView head = box.text("");
        head.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        android.widget.ProgressBar bar = PUi.progress(a);
        bar.setMax(1000);
        box.group(bar);
        TextView amount = box.note(""), game = box.note("");
        android.app.AlertDialog d = PUi.sheet(a, "正在下载构建套件", box).setPositiveButton("隐藏", null).setNegativeButton("停止", null).show();
        shown = d;
        android.widget.Button yes = d.getButton(android.app.AlertDialog.BUTTON_POSITIVE), no = d.getButton(android.app.AlertDialog.BUTTON_NEGATIVE);
        yes.setFocusedByDefault(true);   // Hide, not Stop
        Runnable[] fill = new Runnable[1];
        fill[0] = () -> {
            Kits.Tally t = KitsAhead.run();
            if (a.isDestroyed() || t == null) { KitsAhead.unlisten(fill[0]); return; }
            boolean on = t.end == null;
            Sheet.title(d, on ? "正在下载构建套件" : t.end == Kits.Tally.End.METERED ? "正在等待 Wi-Fi" : t.end == Kits.Tally.End.SPACE ? "空间不足" : t.end == Kits.Tally.End.OFFLINE ? "无网络"
                    : t.end == Kits.Tally.End.ALL || t.end == Kits.Tally.End.STOPPED || t.end == Kits.Tally.End.OFF ? "构建套件" : t.failed == 1 ? "1 个构建套件无法下载" : t.failed + " 个套件无法下载");
            amount.setVisibility(on && t.of > 0 ? View.VISIBLE : View.GONE);
            game.setVisibility(on ? View.VISIBLE : View.GONE);
            bar.setIndeterminate(on && t.of == 0);
            bar.setProgress(t.permille());
            bar.setVisibility(on || t.end != Kits.Tally.End.OFF && t.of > 0 ? View.VISIBLE : View.GONE);
            if (on) {
                head.setText(t.stop ? "正在停止。" : t.of == 0 ? "正在检查缺少哪些构建套件。" : t.have + " of " + t.of + " kits");
                amount.setText(BuildLogBundle.size(t.bytes()) + " of " + BuildLogBundle.size(t.ofBytes));
                game.setText("离开此页面或关闭应用后，它会继续进行。顶部的卡片会显示进度。");
                button(yes, "隐藏", d::dismiss);
                button(no, "停止", t.stop ? null : () -> { KitsAhead.stop(a); fill[0].run(); });
            } else {
                long[] s = t.of > 0 ? new long[] {t.have, t.of, t.haveBytes, t.ofBytes} : Kits.status(a, KitsAhead.wanted(a));
                String here = s[0] + " of " + s[1] + " 个套件已在此设备上，可以直接使用。";
                Runnable again = () -> { start(a, false); fill[0].run(); };
                switch (t.end) {
                    case ALL:
                        head.setText(s[1] == 0 ? "你的游戏都还没有可下载的构建套件。" : "全部 " + s[1] + " 个套件已在此设备上（" + BuildLogBundle.size(s[2]) + ").");
                        button(yes, "完成", d::dismiss); button(no, null, null);
                        if (s[1] > 0) bar.postDelayed(() -> { if (!a.isDestroyed() && d.isShowing()) d.dismiss(); }, 1500);   // nothing left to decide: it closes itself
                        break;
                    case METERED:
                        head.setText("没有 Wi-Fi，且“使用移动数据”已关闭。 " + BuildLogBundle.size(t.ofBytes - t.haveBytes) + " 缺失。 " + here);
                        button(yes, "这次使用移动数据", () -> { start(a, true); fill[0].run(); });
                        button(no, "等待 Wi-Fi", () -> { KitsAhead.now(a); d.dismiss(); });
                        break;
                    case OFFLINE:
                        head.setText("无法连接 GitHub，因此未再下载。请检查网络后重试。 " + here);
                        button(yes, "重试", again); button(no, "关闭", d::dismiss);
                        break;
                    case STOPPED:
                        head.setText("已停止。" + here + " 正在下载的那个未被保留。");
                        button(yes, "继续", again); button(no, "关闭", d::dismiss);
                        break;
                    case SPACE:
                        head.setText("套件需要 " + BuildLogBundle.size(t.ofBytes - t.haveBytes) + " 超出了此设备的可用空间。 " + here);
                        if (PeanutsPrefs.kitsAhead(a).equals("all")) { button(yes, "仅我的游戏", () -> { PeanutsPrefs.kitsAhead(a, "mine"); again.run(); }); button(no, "关闭", d::dismiss); }
                        else { button(yes, "关闭", d::dismiss); button(no, null, null); }
                        break;
                    case OFF:
                        head.setText("下载已关闭，因此不会下载任何内容。");
                        button(yes, "关闭", d::dismiss); button(no, null, null);
                        break;
                    default:
                        head.setText("与 GitHub 的连接中断了。未完成的内容不会留在此设备上。 " + here);
                        button(yes, "重试", again); button(no, "关闭", d::dismiss);
                        break;
                }
            }
            View f = d.getCurrentFocus();
            if (f == null || !f.isShown() || !f.isEnabled()) yes.requestFocus();   // a controller keeps a button to press
        };
        KitsAhead.listen(fill[0]);
        d.setOnDismissListener(x -> { KitsAhead.unlisten(fill[0]); if (shown == d) shown = null; if (after != null) after.run(); });
        fill[0].run();
    }

    /** One of the dialog's buttons as the state wants it: its word and what it does; label null: hidden, r null: shown, not pressable */
    private static void button(android.widget.Button b, String label, Runnable r) {
        b.setVisibility(label == null ? View.GONE : View.VISIBLE);
        if (label != null) b.setText(label);
        b.setEnabled(r != null);
        b.setOnClickListener(r == null ? null : Haptics.on(Haptics.Word.TICK, v -> r.run()));
    }
}
