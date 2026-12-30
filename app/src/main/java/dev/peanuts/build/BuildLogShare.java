package dev.peanuts.build;

import android.app.ActivityManager;
import android.app.ApplicationExitInfo;
import android.content.Context;
import android.content.SharedPreferences;
import android.os.Build;

import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.Deque;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.TimeUnit;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Share build log, the Android half ({@link BuildLogBundle} is the pure one): {@link #make} writes one game's bundle,
 * build-log-&lt;title ID&gt;-&lt;time&gt;.zip, with
 * <ul>
 * <li>build/: the game's build log ({@link BuildLog}: what the build services did, the import included);</li>
 * <li>job/&lt;work folder&gt;/ and mods/&lt;work folder&gt;/: each on-device job's job.json, its env.txt (secrets' values hidden) and logs/*.log;</li>
 * <li>logcat.txt: the app's own lines of the build's tags and of crashes (Android gives an app only its own);</li>
 * <li>exits/: the newest "not responding" trace of each of the app's processes, when Android kept one;</li>
 * <li>summary.txt: the app, the phone, the build's and the jobs' states, the worker plan, free space, how each of the app's processes ended last
 *     (ApplicationExitInfo: low memory, a crash, not responding), and what was cut.</li>
 * </ul>
 * Never in it: keys, game files, .nup files, saves, packs or the split's outputs (only the files named above are read; {@link BuildLogBundle#allowed}
 * refuses anything else). The jobs are found the way Prepare finds them (DumpCheck.workOf of the game file), from the launcher's list, the job the panel
 * remembers, the folders each build of this app noted ({@link #remember}) and the build folder; see {@link BuildLogBundle#jobs}.
 */
public final class BuildLogShare {
    private static final String TAG = Prepare.TAG, PREFS = "peanuts_buildlog";
    /** The tags whose lines go into logcat.txt: the build's, the packer's, the launcher's, and the platform's crash reports of the app's processes */
    private static final Set<String> TAGS = new LinkedHashSet<>(Arrays.asList("peanuts.build", "nxpack", "peanuts", "peanuts-ctl", "AndroidRuntime", "DEBUG", "libc", "System.err"));
    private static final Pattern LOGCAT = Pattern.compile("^\\S+ \\S+\\s+\\d+\\s+\\d+ [VDIWEF] ([^:]*?)\\s*: .*");
    static final int LOGCAT_LINES = 3000, EXITS_PER_PROCESS = 5;

    private BuildLogShare() {}

    /** Where the build logs are: &lt;app files&gt;/build-logs on shared storage (adb reads it), the app's private files when that is not there */
    public static File dir(Context c) {
        File ext = c.getExternalFilesDir(null);
        return new File(ext != null ? ext : c.getFilesDir(), "build-logs");
    }

    /** Where bundles for sharing are written (the provider serves this folder only) */
    public static File outDir(Context c) { return new File(c.getCacheDir(), "build-log"); }

    /** One line in the game's build log (no logcat line: the caller has its own) */
    public static void line(Context c, String titleId, String text) { BuildLog.append(dir(c), titleId, text); }

    /** A work folder a build of this game used, for {@link #make} to look in later (the job may be forgotten, the game not listed) */
    public static void remember(Context c, String titleId, File work) {
        String t = BuildLog.title(titleId);
        if (t == null || work == null) return;
        SharedPreferences p = c.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        List<String> l = new ArrayList<>(Arrays.asList(p.getString(t, "").split("\n")));
        l.remove("");
        l.remove(work.getPath());
        l.add(0, work.getPath());
        while (l.size() > 8) l.remove(l.size() - 1);
        p.edit().putString(t, String.join("\n", l)).apply();
    }

    private static List<File> remembered(Context c, String t) {
        List<File> out = new ArrayList<>();
        for (String s : c.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(t, "").split("\n")) if (!s.isEmpty()) out.add(new File(s));
        return out;
    }

    /** What {@link #make} made */
    public static final class Made {
        public File zip;
        /** false: nothing of a build of this game was found (no build log, no job): no zip */
        public boolean anything;
        public int files, jobs, modJobs;
        public long bytes, raw;
        public boolean cut;
        public String name = "";
    }

    /**
     * Writes the game's bundle into outDir (made on a worker thread: it reads files and asks logcat). name: the game's name for the summary, or null.
     * Throws with a sentence when it cannot be written; a part that cannot be read is said in the summary instead.
     */
    public static Made make(Context c, String titleId, String name, File outDir) throws IOException {
        String t = BuildLog.title(titleId);
        if (t == null) throw new IOException("没有 Title ID。");
        long now = System.currentTimeMillis();
        BuildLogBundle.clean(outDir, now, BuildLogBundle.MAX_AGE, BuildLogBundle.KEEP - 1);
        Made m = new Made();
        File logDir = dir(c);
        File log = BuildLog.file(logDir, t), older = BuildLog.older(logDir, t);
        List<String> where = new ArrayList<>();
        List<BuildLogBundle.Job> jobs = BuildLogBundle.jobs(t, workDirs(c, t, where), jobFiles(c));
        for (BuildLogBundle.Job j : jobs) if (j.mods) m.modJobs++; else m.jobs++;
        m.anything = log.isFile() || older.isFile() || !jobs.isEmpty();
        m.name = name != null && !name.isEmpty() ? name : nameOf(jobs, log, t);
        if (!m.anything) return m;
        File out = new File(outDir, BuildLogBundle.zipName(t, now));
        try (BuildLogBundle.Zip z = new BuildLogBundle.Zip(out)) {
            z.file("build/" + older.getName(), older);
            z.file("build/" + log.getName(), log);
            for (BuildLogBundle.Job j : jobs) {
                String p = (j.mods ? "mods/" : "job/") + j.label + "/";
                z.file(p + "job.json", j.file);
                File env = new File(j.dir, "env.txt");
                if (env.isFile()) {
                    String e = BuildLogBundle.head(env, 64 << 10);
                    if (e != null) z.text(p + "env.txt", BuildLogBundle.redactEnvText(e));
                }
                File[] logs = j.logs().listFiles((d, n) -> n.endsWith(".log"));
                if (logs != null) {
                    Arrays.sort(logs, Comparator.comparingLong(File::lastModified).reversed());   // the newest step first: when the bundle is full, the oldest steps are left out
                    for (File f : logs) z.file(p + "logs/" + f.getName(), f);
                }
            }
            String lc = logcat();
            z.text("logcat.txt", lc);
            List<String> exits = new ArrayList<>();
            Map<String, String> traces = new LinkedHashMap<>();
            exits(c, exits, traces);
            for (Map.Entry<String, String> e : traces.entrySet()) z.text("exits/" + e.getKey(), e.getValue());
            z.text("summary.txt", summary(c, t, m.name, log, older, jobs, where, exits, z));
            File done = z.finish();
            m.zip = done;
            m.files = z.files;
            m.raw = z.raw;
            m.bytes = done.length();
            m.cut = !z.cut.isEmpty() || !z.left.isEmpty();
        }
        android.util.Log.i(TAG, "build log of " + t + ": " + m.zip + " (" + m.files + " files, " + m.bytes + " 字节)");
        return m;
    }

    /** The work folders to look in, and in where a line for each kind of place (the summary says where it looked) */
    private static List<File> workDirs(Context c, String t, List<String> where) {
        Set<File> w = new LinkedHashSet<>();
        for (File f : remembered(c, t)) w.add(f);
        if (!w.isEmpty()) where.add("此应用的构建所记录的工作文件夹：" + w.size());
        try {
            for (String[] g : Upstream.listedGames(c, t)) {
                File game = new File(g[1]);
                w.add(Upstream.workOf(game, t));
                where.add("启动器的列表： " + g[1]);
            }
        } catch (ReflectiveOperationException | RuntimeException e) { where.add("无法读取启动器的列表：" + e); }
        for (File b : dev.peanuts.PeanutsPrefs.buildGameDirs(c, t)) {
            w.add(new File(b, t + "-work"));
            where.add("一个构建文件夹： " + b);
        }
        // a .nup the build imported beside the game (<game folder>/<name>/<name>.nup) before any of the above knew it: one level of each game folder
        for (String gd : dev.peanuts.PeanutsPrefs.gameDirs(c)) {
            File root = new File(gd);
            w.add(new File(root, t + "-work"));
            File[] sub = root.listFiles(File::isDirectory);
            if (sub != null) for (File s : sub) { File x = new File(s, t + "-work"); if (x.isDirectory()) w.add(x); }
            where.add("一个游戏文件夹及其中的文件夹：" + gd);
        }
        return new ArrayList<>(w);
    }

    /** The job the Prepare card shows (Job.remembered: the "ondevice" prefs' "job") */
    private static List<File> jobFiles(Context c) {
        List<File> out = new ArrayList<>();
        String p = Upstream.prefs(c, "ondevice").getString("job", null);
        if (p != null) out.add(new File(p));
        return out;
    }

    private static String nameOf(List<BuildLogBundle.Job> jobs, File log, String t) {
        for (BuildLogBundle.Job j : jobs) {
            String json = BuildLogBundle.head(j.file, 1 << 20);
            String n = json == null ? null : BuildLogBundle.field(json, "name");
            if (n != null && !n.isEmpty()) return n;
        }
        String s = BuildLog.lastStart(BuildLog.tail(log, 256 << 10));
        Matcher m = s == null ? null : Pattern.compile("build of (.*) \\(" + t + "\\)").matcher(s);
        return m != null && m.find() ? m.group(1) : t;
    }

    // ---- logcat ----

    /** The app's own logcat lines of the build's tags and of crashes, the newest LOGCAT_LINES; a sentence when logcat cannot be read */
    static String logcat() {
        Process p = null;
        try {
            p = new ProcessBuilder("logcat", "-d", "-v", "threadtime").redirectErrorStream(true).start();
            Deque<String> keep = new ArrayDeque<>();
            long all = 0;
            Process fp = p;
            Thread killer = new Thread(() -> { try { if (!fp.waitFor(10, TimeUnit.SECONDS)) fp.destroy(); } catch (InterruptedException e) { fp.destroy(); } }, "peanuts-logcat-limit");
            killer.start();
            try (BufferedReader r = new BufferedReader(new InputStreamReader(p.getInputStream(), StandardCharsets.UTF_8))) {
                for (String l; (l = r.readLine()) != null; ) {
                    all++;
                    Matcher m = LOGCAT.matcher(l);
                    if (!(m.matches() ? TAGS.contains(m.group(1).trim()) : l.startsWith("--------- beginning of crash"))) continue;
                    keep.addLast(l);
                    if (keep.size() > LOGCAT_LINES) keep.removeFirst();
                }
            }
            StringBuilder b = new StringBuilder("# The app's own logcat lines (Android shows an app only its own) of the tags " + String.join(", ", TAGS)
                    + ": the newest " + keep.size() + " of " + all + " lines read. Android's buffer is shared by every app and on a busy phone reaches back only minutes;"
                    + " the build's own log (build/) is the full record.\n");
            for (String l : keep) b.append(l).append('\n');
            return b.toString();
        } catch (IOException | RuntimeException e) {
            return "# logcat could not be read: " + e + "\n";
        } finally {
            if (p != null) p.destroy();
        }
    }

    // ---- How the app's processes ended ----

    /** The newest exits of each of the app's processes into lines, and the newest ANR trace of each into traces (file name, text) */
    static void exits(Context c, List<String> lines, Map<String, String> traces) {
        ActivityManager am = c.getSystemService(ActivityManager.class);
        List<ApplicationExitInfo> l;
        try { l = am == null ? null : am.getHistoricalProcessExitReasons(c.getPackageName(), 0, 0); }
        catch (RuntimeException e) { lines.add("Android 未说明： " + e); return; }
        if (l == null || l.isEmpty()) { lines.add("Android 没有此应用已结束进程的记录。"); return; }
        Map<String, List<ApplicationExitInfo>> by = new LinkedHashMap<>();
        for (ApplicationExitInfo e : l) by.computeIfAbsent(e.getProcessName() == null ? "?" : e.getProcessName(), k -> new ArrayList<>()).add(e);
        for (Map.Entry<String, List<ApplicationExitInfo>> p : by.entrySet()) {
            List<ApplicationExitInfo> es = new ArrayList<>(p.getValue());
            es.sort(Comparator.comparingLong(ApplicationExitInfo::getTimestamp).reversed());
            String proc = p.getKey(), shortName = proc.startsWith(c.getPackageName()) ? proc.substring(c.getPackageName().length()) : proc;
            lines.add((shortName.isEmpty() ? "main" : shortName) + " (" + proc + "), " + es.size() + " Android 保留的：");
            boolean traced = false;
            for (int i = 0; i < Math.min(EXITS_PER_PROCESS, es.size()); i++) {
                ApplicationExitInfo e = es.get(i);
                String meaning = BuildLogBundle.meaning(e.getReason(), e.getStatus());
                lines.add("  " + BuildLogBundle.time(e.getTimestamp()) + ": " + BuildLogBundle.reason(e.getReason()) + (meaning.isEmpty() ? "" : " (" + meaning + ")")
                        + " status " + e.getStatus() + ", importance " + BuildLogBundle.importance(e.getImportance()) + ", pss " + e.getPss() / 1024 + " MB, rss " + e.getRss() / 1024
                        + " MB, pid " + e.getPid() + (e.getDescription() == null || e.getDescription().isEmpty() ? "" : ", \"" + e.getDescription().replace('\n', ' ') + "\""));
                if (!traced && e.getReason() == ApplicationExitInfo.REASON_ANR) {
                    traced = true;
                    try (InputStream in = e.getTraceInputStream()) {
                        if (in != null) {
                            byte[] b = new byte[512 << 10];
                            int n = 0;
                            for (int r; n < b.length && (r = in.read(b, n, b.length - n)) > 0; ) n += r;
                            traces.put("anr-" + (shortName.isEmpty() ? "main" : shortName.replace(":", "")) + ".txt", new String(b, 0, n, StandardCharsets.UTF_8));
                        }
                    } catch (IOException | RuntimeException x) { lines.add("    无法读取其跟踪记录：" + x.getMessage()); }
                }
            }
        }
    }

    // ---- summary.txt ----

    private static String summary(Context c, String t, String name, File log, File older, List<BuildLogBundle.Job> jobs, List<String> where, List<String> exits, BuildLogBundle.Zip z) {
        long now = System.currentTimeMillis();
        String meminfo = BuildMemory.readMeminfo();
        long total = BuildMemory.meminfoMb(meminfo, "MemTotal"), avail = BuildMemory.meminfoMb(meminfo, "MemAvailable");
        BuildLogBundle.Text s = new BuildLogBundle.Text();
        s.line("Peanuts Native 构建日志： " + name + " (" + t + ")");
        s.kv("made", BuildLogBundle.time(now));
        s.line("将此 .zip 原样附加到问题中。它只包含日志和此摘要：没有密钥、游戏文件、存档或游戏包。");
        String logText = BuildLog.tail(log, 256 << 10);
        for (BuildLogBundle.Job j : jobs) {   // the first failed job's error first: its id, step and technical line, before the app and the phone
            String json = BuildLogBundle.head(j.file, 1 << 20);
            if (json != null && "failed".equals(BuildLogBundle.field(json, "state"))) { BuildLogBundle.errorBlock(s, json, logText); break; }
        }

        s.head("应用");
        s.kv("package", c.getPackageName());
        s.kv("version", dev.peanuts.app.BuildConfig.VERSION_NAME + " (" + dev.peanuts.app.BuildConfig.VERSION_CODE + ")");
        s.kv("构建标签", Upstream.buildTag(c));
        s.kv("commit", dev.peanuts.app.BuildConfig.NX_COMMIT + dev.peanuts.app.BuildConfig.NX_DIRTY + " (" + dev.peanuts.app.BuildConfig.NX_BRANCH + ")");
        s.kv("打包引擎", dev.peanuts.app.BuildConfig.NX_PACK_ENGINE + ("fake".equals(dev.peanuts.app.BuildConfig.NX_PACK_ENGINE) ? " (simulated: a test build, its step logs are made up)" : ""));
        s.kv("着色器链", dev.peanuts.app.BuildConfig.NX_DMSH_CHAIN + " / " + dev.peanuts.app.BuildConfig.NX_DMSH_VK_CHAIN + ", translator " + dev.peanuts.app.BuildConfig.NX_XLATE_SOURCE);
        try { s.kv("installed", BuildLogBundle.time(c.getPackageManager().getPackageInfo(c.getPackageName(), 0).lastUpdateTime)); } catch (Exception e) { s.kv("installed", "?"); }

        s.kv("个构建套件", Kits.shareLine(c, t, pack(c, t)));   // an issue from an unsigned build kit is told apart here (Kits.mark)

        s.head("手机");
        s.kv("model", Build.MANUFACTURER + " " + Build.MODEL + " (" + Build.DEVICE + ")");
        s.kv("chip", Build.SOC_MANUFACTURER + " " + Build.SOC_MODEL);
        s.kv("android", Build.VERSION.RELEASE + " (API " + Build.VERSION.SDK_INT + ")");
        s.kv("memory", "total " + total + " MB, available " + avail + " MB, swap " + BuildMemory.meminfoMb(meminfo, "SwapFree") + " of " + BuildMemory.meminfoMb(meminfo, "SwapTotal") + " MB 可用");
        ActivityManager am = c.getSystemService(ActivityManager.class);
        if (am != null) {
            ActivityManager.MemoryInfo mi = new ActivityManager.MemoryInfo();
            am.getMemoryInfo(mi);
            s.kv("现在内存不足", mi.lowMemory + " (Android's threshold " + mi.threshold / 1048576 + " MB)");
            boolean pack = false, game = false;
            List<ActivityManager.RunningAppProcessInfo> rp = am.getRunningAppProcesses();
            if (rp != null) for (ActivityManager.RunningAppProcessInfo p : rp) { if (p.processName.endsWith(":pack")) pack = true; if (p.processName.endsWith(":game")) game = true; }
            s.kv("当前进程", "main" + (pack ? ", :pack (the packer)" : "") + (game ? ", :game" : ""));
        }

        s.head("在此应用进程中构建");
        Map<String, Object> snap = BuildPipeline.snapshot();
        if (snap == null) s.line("自应用启动以来没有（在此之前的构建随应用进程一起结束，或发生在应用的更早一次启动中）。");
        else for (Map.Entry<String, Object> e : snap.entrySet()) s.kv(e.getKey(), e.getKey().equals("started") || e.getKey().equals("ended") ? BuildLogBundle.time(((Number) e.getValue()).longValue()) : e.getValue());

        s.head("构建日志");
        String text = BuildLog.tail(log, 256 << 10);
        s.kv("file", log.isFile() ? log.getName() + ", " + BuildLogBundle.size(log.length()) + (older.isFile() ? "; older runs in " + older.getName() : "") : "无（自应用有构建日志以来，此游戏没有构建）");
        String start = BuildLog.lastStart(text), end = BuildLog.lastEnd(text);
        if (start != null) {
            s.kv("最新运行", start);
            boolean runs = snap != null && Boolean.TRUE.equals(snap.get("running")) && t.equalsIgnoreCase(String.valueOf(snap.get("title_id")));
            s.kv("它的结尾", end != null ? end : runs ? "尚无：它现在正在运行" : "无：应用进程在此次构建期间结束（见下方的进程退出）");
        }

        s.head("Jobs (" + jobs.size() + ")");
        s.kv("查找位置", where.isEmpty() ? "-" : String.join("\n", where));
        if (jobs.isEmpty()) s.line("未找到作业文件夹：构建在准备阶段之前停止，或者作业的工作文件已被删除。");
        int memLevel = 0;
        for (BuildLogBundle.Job j : jobs) {
            s.line("");
            s.kv((j.mods ? "带模组的作业" : "job") + " in zip", (j.mods ? "mods/" : "job/") + j.label);
            s.kv("folder", j.dir);
            String json = BuildLogBundle.head(j.file, 1 << 20);
            if (json == null) { s.kv("job.json", j.file.isFile() ? "无法读取" : "缺失（只有它的日志还在）"); continue; }
            try {
                JSONObject o = new JSONObject(json);
                s.kv("game", o.optString("name") + "，版本 " + o.optLong("version") + (o.optBoolean("try_anyway") ? ", Try anyway" : ""));
                s.kv("state", o.optString("state") + (o.optString("reason").isEmpty() ? "" : " (" + o.optString("reason") + ")") + "，步骤 " + o.optString("step"));
                if (!o.optString("error").isEmpty()) s.kv("error", o.optString("error"));
                if (!o.optString("error_detail").isEmpty()) s.kv("错误详情", o.optString("error_detail"));
                if (o.has("fix")) s.kv("建议修复", o.optString("fix"));
                if (o.has("cause")) s.kv("cause", o.optString("cause"));
                if (!o.optString("reason_detail").isEmpty()) s.kv("暂停读数", o.optString("reason_detail"));
                s.kv("内存级别", o.optInt("mem_level") + " (each time Android ended the job's process the workers were halved)");
                memLevel = Math.max(memLevel, o.optInt("mem_level"));
                JSONObject steps = o.optJSONObject("steps");
                if (steps != null) for (String st : new String[] {"identify", "rewrite", "split", "shaders", "pack"}) {
                    JSONObject x = steps.optJSONObject(st);
                    if (x != null) s.kv("  " + st, x.optString("state") + ", " + x.optLong("done") + " of " + x.optLong("total") + (x.optInt("starts") > 1 ? ", started " + x.optInt("starts") + " times" : ""));
                }
                JSONObject apk = o.optJSONObject("apk");
                boolean other = apk == null || !dev.peanuts.app.BuildConfig.NX_PACK_ENGINE.equals(apk.optString("engine")) || !dev.peanuts.app.BuildConfig.NX_DMSH_VK_CHAIN.equals(apk.optString("dmsh_vk_chain"))
                        || !dev.peanuts.app.BuildConfig.NX_DMSH_CHAIN.equals(apk.optString("dmsh_chain")) || !dev.peanuts.app.BuildConfig.NX_XLATE_SOURCE.equals(apk.optString("xlate_source"));
                s.kv("制作者", apk == null ? "较旧的应用" : "engine " + apk.optString("engine") + ", version code " + apk.optInt("version_code") + (other ? " (ANOTHER app version: its shaders are made again)" : " (this app version)"));
                s.kv("created", BuildLogBundle.time(o.optLong("created")));
                s.kv("updated", BuildLogBundle.time(o.optLong("updated")) + " (" + Math.max(0, (now - o.optLong("updated")) / 60000) + " min ago)");
                if (!o.optString("mod_args").isEmpty()) s.kv("模组参数", o.optString("mod_args").split("\n").length + " (the job's own job.json has them)");
                s.kv("游戏文件", o.optString("dump"));
                s.kv("pack", o.optString("pack"));
            } catch (org.json.JSONException e) {
                s.kv("job.json", "damaged: " + e.getMessage());
            }
            File env = new File(j.dir, "env.txt");
            if (env.isFile()) s.kv("env.txt", "在 zip 中 job.json 旁边（其中的行会更改打包器的设置）");
        }

        s.head("当前的工作进程计划");
        long ram = total;
        for (BuildLogBundle.Job j : jobs) {
            String e = BuildLogBundle.head(new File(j.dir, "env.txt"), 64 << 10);
            if (e != null) for (String l : e.split("\n")) if (l.startsWith("BUILD_RAM_MB=")) { try { ram = Long.parseLong(l.substring(13).trim()); s.kv("BUILD_RAM_MB", ram + " (env.txt stands in for the phone's memory)"); } catch (NumberFormatException x) { /* as the packer: ignored */ } }
        }
        s.kv("plan", BuildMemory.plan(ram, avail, memLevel, Upstream.cpuWorkers()).why);

        s.head("可用空间");
        for (String d : dev.peanuts.PeanutsPrefs.gameDirs(c)) free(s, "游戏文件夹", d);
        for (String d : dev.peanuts.PeanutsPrefs.buildDirs(c)) free(s, "构建文件夹", d);
        File ext = c.getExternalFilesDir(null);
        free(s, "应用存储", ext == null ? null : ext.getPath());
        free(s, "应用私有存储", c.getFilesDir().getPath());
        for (BuildLogBundle.Job j : jobs) free(s, "工作文件夹 " + j.label, j.dir.getParent());

        s.head("进程退出（最新在前）");
        for (String l : exits) s.line(l);

        s.head("在此 zip 中");
        s.kv("files", (z.files + 1) + ", " + BuildLogBundle.size(z.raw) + " before compression");
        if (!z.cut.isEmpty()) s.kv("cut", String.join("\n", z.cut));
        if (!z.left.isEmpty()) s.kv("未纳入", String.join("\n", z.left));
        if (!z.unreadable.isEmpty()) s.kv("无法读取", String.join("\n", z.unreadable));
        return s.toString();
    }

    private static void free(BuildLogBundle.Text s, String what, String path) {
        if (path == null) { s.kv(what, "未设置"); return; }
        File f = new File(path);
        s.kv(what, path + ": " + (f.isDirectory() ? BuildLogBundle.size(f.getUsableSpace()) + " free of " + BuildLogBundle.size(f.getTotalSpace()) : "现在无法读取（不存在、所在卷已卸载，或没有访问权限）"));
    }

    /** The game's name for a sheet's title: the launcher's list, else the newest build's start line, else the title ID */
    public static String gameName(Context c, String titleId) {
        String t = BuildLog.title(titleId);
        if (t == null) return String.valueOf(titleId);
        try { for (String[] g : Upstream.listedGames(c, t)) if (!g[0].isEmpty()) return g[0]; } catch (ReflectiveOperationException | RuntimeException e) { /* the log's */ }
        return nameOf(new ArrayList<>(), BuildLog.file(dir(c), t), t);
    }

    /** The game's pack folder as the launcher's list has it (its kit record says which build kit it was built with), null when it is not listed */
    private static File pack(Context c, String t) {
        try { for (String[] g : Upstream.listedGames(c, t)) if (!g[2].isEmpty()) return new File(g[2]); } catch (ReflectiveOperationException | RuntimeException e) { /* not listed */ }
        return null;
    }

    /** Whether a build log of this game exists (the entry points show their row for any game; this only picks words) */
    public static boolean has(Context c, String titleId) {
        String t = BuildLog.title(titleId);
        return t != null && (BuildLog.file(dir(c), t).isFile() || BuildLog.older(dir(c), t).isFile());
    }

    /** What Share log's choice tells of a game's builds ({@link #found}): the end of its build log, and its newest job (job.json) */
    public static final class Found {
        public String titleId;
        /** The build log's last 64 KB (its newest run is there), null without a build log */
        public String log;
        public long logChanged;
        /** A job folder of the game is there (its .zip has its logs); the facts of the newest job.json, when one can be read */
        public boolean job;
        public String jobState, jobStep;
        public long jobCreated, jobUpdated;
    }

    /**
     * The game's build log and jobs, as {@link #make} would find them, for Share log's choice; null when there is neither (the .zip would have nothing of a
     * build). titleId null: the game whose build changed last (its build log, or the Prepare card's job when that is newer)
     */
    public static Found found(Context c, String titleId) {
        String t = titleId != null ? BuildLog.title(titleId) : newestTitle(c);
        if (t == null) return null;
        Found f = new Found();
        f.titleId = t;
        File log = BuildLog.file(dir(c), t), older = BuildLog.older(dir(c), t);
        File use = log.isFile() ? log : older.isFile() ? older : null;
        if (use != null) { f.log = BuildLog.tail(use, 64 << 10); f.logChanged = use.lastModified(); }
        long best = -1;
        for (BuildLogBundle.Job j : BuildLogBundle.jobs(t, workDirs(c, t, new ArrayList<>()), jobFiles(c))) {
            f.job = true;
            String json = BuildLogBundle.head(j.file, 1 << 20);
            if (json == null) continue;
            try {
                JSONObject o = new JSONObject(json);
                long u = Math.max(o.optLong("updated"), o.optLong("created"));
                if (u <= best) continue;
                best = u;
                f.jobState = o.optString("state");
                f.jobStep = o.optString("step");
                f.jobCreated = o.optLong("created");
                f.jobUpdated = o.optLong("updated");
            } catch (org.json.JSONException e) { /* its logs still go into the .zip */ }
        }
        return f.log == null && !f.job ? null : f;
    }

    /** The game whose build changed last: the newest build log's, or the Prepare card's job's when it changed after it */
    private static String newestTitle(Context c) {
        String t = BuildLog.newest(dir(c));
        long at = t == null ? -1 : BuildLog.file(dir(c), t).lastModified();
        for (File jf : jobFiles(c)) {
            String json = BuildLogBundle.head(jf, 1 << 20);
            if (json == null) continue;
            try {
                JSONObject o = new JSONObject(json);
                String id = BuildLog.title(o.optString("title_id"));
                long u = Math.max(o.optLong("updated"), o.optLong("created"));
                if (id != null && u > at) { t = id; at = u; }
            } catch (org.json.JSONException e) { /* not a job to name */ }
        }
        return t;
    }
}
