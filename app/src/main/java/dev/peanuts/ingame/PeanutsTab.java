package dev.peanuts.ingame;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.graphics.Typeface;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import java.io.File;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import dev.peanuts.shaders.ShaderWatch;
import dev.peanuts.ui.GameStats;

/**
 * The quick menu's Peanuts tab: what only Peanuts does, for the running game. From the top: where the player left off (the last picture and their note), this session
 * (time, frame rate, power, battery and time left, heat, and how it compares with the last one), Right now (what holds the game back and what helps, Doctor; a picture
 * of the game), the Save timeline (SaveTimeline; the copies are SaveGuard's), Battery target (three profiles and a play-time goal, Power), the bottom screen chosen
 * live, and the session report (FpsLine, the numbers, the session card, Export and Share). Built of the menu's cards (Cards). Its live lines refresh once a second,
 * only while the tab is in sight. dev.peanuts.app.ModsPanel puts it first on the rail and hands it the panel's box (InGamePeanuts.build).
 */
public final class PeanutsTab extends LinearLayout {

    /** What the tab needs from the game's side (dev.peanuts.app.InGamePeanuts) */
    public interface Host extends SaveTimeline.Port {
        String titleId();
        boolean guardOn();
        void guard(boolean on);
        int guardCount();
        long guardLast();
        void guardListen(Runnable r);
        /** Why the last backup did not finish, null when it did */
        String guardNote();
        /** The menu's other tab of this name */
        void go(String tab);
        /** A picture of the game alone into Pictures/Peanuts; done(whether it was saved) on the UI thread */
        void capture(java.util.function.Consumer<Boolean> done);
        /** When this game was last played before this start, null for never (or for less than an hour ago) */
        LastTime lastTime();
        /** The player's note for this game, "" for none */
        String note();
        void note(String s);
        /** The running save's backups, newest first, told on the UI thread */
        void saves(java.util.function.Consumer<List<SaveTimeline.Save>> to);
        /** The game's picture of now, at most side px wide, and its cover; told on the UI thread, not at all when there is none */
        void picture(int side, java.util.function.Consumer<android.graphics.Bitmap> to);
        void cover(java.util.function.Consumer<android.graphics.Bitmap> to);
        /** b into Pictures/Peanuts */
        void savePicture(android.graphics.Bitmap b, String name, java.util.function.Consumer<Boolean> done);
        /** The menu's look for the rows (Cards): the text's scale, a row's height, the room beside the rail, the foot's line */
        float text();
        int rowPx();
        int width();
        void help(String line);
    }

    /** The session before this one: when it ended, how long it was and the game's last picture (null: none kept) */
    public static final class LastTime {
        final long at, played;
        final android.graphics.Bitmap picture;
        public LastTime(long at, long played, android.graphics.Bitmap picture) { this.at = at; this.played = played; this.picture = picture; }
    }

    static final long REFRESH_MS = 1000;
    private static final int LABEL = 0xFF9AA0A6;
    private static final String NONE = "-";

    private final List<Runnable> live = new ArrayList<>();
    private final Runnable tick = this::tick;
    private boolean visible;
    private float[] earlier;   // the session before (Session.last)
    private List<SaveTimeline.Save> saves = new ArrayList<>();

    public static void fill(Activity a, LinearLayout box, Host h) {
        box.addView(new PeanutsTab(a, h), new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
    }

    private PeanutsTab(Activity a, Host h) {
        super(a);
        setOrientation(VERTICAL);
        String tid = h.titleId();

        Cards k = new Cards(a, this, h.text(), h.rowPx(), h.width(), h::help);

        // Where you left off: the last picture and the player's own note
        LastTime before = h.lastTime();
        if (before != null || !h.note().isEmpty()) {
            k.section("上次玩到的位置");
            if (before != null) k.add(lastTime(a, before));
            noteRow(a, k, h);
        }

        k.section("本次会话");
        TextView against = text(a, 12, Look.TAN, false);
        k.add(sessionCard(a, against));
        Session.last(f -> {
            earlier = f;
            live.add(() -> {
                String line = Session.playedMs() < 2 * 60_000 ? null : Doctor.against(Session.fpsAverage(), f[0]);   // the first two minutes are menus and loading
                against.setText(line);
                against.setVisibility(line == null ? GONE : VISIBLE);
            });
        });

        // Right now: what holds the game back and what helps (Doctor)
        k.section("当前状态");
        Row now = k.open(ID, "gauge", Doctor.Finding.NOTHING_YET.says, "打开性能页面，帧率上限和分辨率都在那里。", "", () -> h.go("性能"));
        now.sub(Doctor.Finding.NOTHING_YET.helps).leads(false);
        Watch watch = new Watch(a);
        live.add(() -> { Doctor.Finding f = watch.look(tid); now.name(f.says).sub(f.helps).value(f.act() ? "Fix" : "").leads(f.act()); });
        Row pic = k.open(ID + 1, "picture", "截图", "仅游戏画面，不含菜单。会保存到 Pictures 中的 Peanuts 文件夹。", "", null);
        pic.leads(false).act(() -> { pic.value("Saving"); h.capture(ok -> pic.value(ok ? "已保存" : "未保存")); });
        if (before == null && h.note().isEmpty()) noteRow(a, k, h);

        // Saves: a copy each time the game saves (SaveGuard), and the way back to one
        k.section("存档");
        TextView[] guardLine = new TextView[1];
        Row[] back = new Row[1];
        Runnable[] load = new Runnable[1];
        k.toggle(ID + 5, "saves", "存档时间线", "每次游戏存档时都会保留一份副本，并附带画面。", h.guardOn(), on -> { h.guard(on); guardLine[0].setText(guardText(h)); });
        back[0] = k.open(ID + 6, "history", "回到某个存档", "游戏自身的存档。游戏会从你选择的存档重新开始。", "", () -> SaveTimeline.open(a, saves, h, load[0]));
        LinearLayout strip = new LinearLayout(a);
        strip.setPadding(Look.dp(a, 12), 0, Look.dp(a, 12), Look.dp(a, 6));
        k.add(strip);
        guardLine[0] = k.note(guardText(h));
        load[0] = () -> h.saves(l -> {
            saves = l;
            back[0].setVisibility(l.isEmpty() ? GONE : VISIBLE);
            back[0].value(l.size() == 1 ? "1 个存档" : l.size() + " saves");
            strip(a, strip, l, back[0]);
        });
        back[0].setVisibility(GONE);
        load[0].run();
        h.guardListen(() -> { guardLine[0].setText(guardText(h)); load[0].run(); });
        live.add(() -> guardLine[0].setText(guardText(h)));

        // Battery target (#477)
        k.section("电池目标");
        TextView[] notNow = new TextView[1];
        k.choice(ID + 2, "battery", "Aim", "与性能页面一样设置帧率上限，并为此游戏保留该设置。", Power.NAMES, Power.profile(a), i -> {
            String why = Power.profile(a, i);
            notNow[0].setText(why);
            notNow[0].setVisibility(why == null ? GONE : VISIBLE);
        });
        notNow[0] = k.note("");
        notNow[0].setVisibility(GONE);
        String[] hours = new String[Power.GOALS.length];
        int at = 0;
        for (int i = 0; i < hours.length; i++) {
            int m = Power.GOALS[i];
            hours[i] = m == 0 ? "关闭" : m == 60 || m >= 120 && m % 60 == 0 ? m / 60 + " 小时" : "";
            if (m == Power.goal()) at = i;
        }
        k.notches(ID + 3, "clock", "游玩时长", "每 30 秒将上限调整一档，使电量足够支撑到设定的时长。仅对本次会话生效。", hours, at, i -> goalText(Power.GOALS[i]), i -> Power.goal(Power.GOALS[i]));
        TextView powerLine = k.note(Power.line(a));
        live.add(() -> powerLine.setText(Power.line(a)));

        // Learn shaders while playing: this game's own choice over the one for all games (Settings, Graphics)
        k.section("下次启动更流畅");
        TextView[] learnLine = new TextView[1];
        k.toggle(ID + 8, "shader-learn", "游玩时学习着色器", "此游戏使用的内容会在下次启动前准备就绪，因此不会因它而延迟出现。仅限此游戏。", ShaderWatch.on(a, tid),
                on -> { ShaderWatch.on(a, tid, on); learnLine[0].setText(learnText(a, tid)); });
        learnLine[0] = k.note("");
        live.add(() -> { String s = learnText(a, tid); learnLine[0].setText(s); learnLine[0].setVisibility(s == null ? GONE : VISIBLE); });

        // The bottom screen, while the game shows Peanuts' own page there (no companion has it)
        if (dev.peanuts.ui.GameScreen.playing()) {
            String[] pages = {dev.peanuts.PeanutsPrefs.GAMES_STATS, dev.peanuts.PeanutsPrefs.GAMES_COVER, dev.peanuts.PeanutsPrefs.GAMES_OFF};
            k.section("下屏");
            k.choice(ID + 4, "companion", "Shows", "对此游戏立即生效，并在之后每次启动时继续生效。关闭后保持黑屏，可节省电量。", new String[] {"统计", "封面", "关闭"},
                    Math.max(0, java.util.Arrays.asList(pages).indexOf(dev.peanuts.ui.GameScreen.page(a))), i -> dev.peanuts.ui.GameScreen.page(a, pages[i]));
        }

        // The session report, with what shader learning did
        k.section("会话报告");
        k.add(report(a, tid, h));

        refresh();
    }

    // ---- Live lines: once a second, only while the tab is in sight ----

    @Override public void onVisibilityAggregated(boolean isVisible) {
        super.onVisibilityAggregated(isVisible);
        visible = isVisible;
        removeCallbacks(tick);
        if (isVisible) post(tick);
    }

    private void tick() {
        removeCallbacks(tick);
        if (!visible) return;
        refresh();
        postDelayed(tick, REFRESH_MS);
    }

    private void refresh() {
        for (Runnable r : live) { try { r.run(); } catch (RuntimeException e) { android.util.Log.w("peanuts", "peanuts tab: " + e); } }
    }

    // ---- Where you left off, and the saves' strip ----

    private static View lastTime(Activity a, LastTime l) {
        android.widget.FrameLayout f = new android.widget.FrameLayout(a);
        if (l.picture != null) {
            android.widget.ImageView v = Cards.picture(a, 14);
            v.setImageBitmap(l.picture);
            f.addView(v, new android.widget.FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, Look.dp(a, 112)));
            View shade = new View(a);
            shade.setBackground(new android.graphics.drawable.GradientDrawable(android.graphics.drawable.GradientDrawable.Orientation.BOTTOM_TOP, new int[] {0xE6141416, 0x00141416}));
            f.addView(shade, new android.widget.FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, Look.dp(a, 80), Gravity.BOTTOM));
        }
        LinearLayout w = new LinearLayout(a);
        w.setOrientation(VERTICAL);
        w.setPadding(Look.dp(a, 14), Look.dp(a, 10), Look.dp(a, 14), Look.dp(a, 9));
        java.time.LocalDateTime t = java.time.LocalDateTime.ofInstant(java.time.Instant.ofEpochMilli(l.at), java.time.ZoneId.systemDefault());
        TextView when = text(a, 14, Look.TEXT, true), long_ = text(a, 12, Look.TEXT, false);
        when.setText(SaveNames.day(t.toLocalDate(), java.time.LocalDate.now()) + ", " + SaveNames.time(t));
        long_.setText("你游玩了 " + GameStats.duration((int) (l.played / 60000)));
        long_.setPadding(0, Look.dp(a, 3), 0, 0);
        w.addView(when);
        if (l.played >= 60000) w.addView(long_);
        f.addView(w, new android.widget.FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.BOTTOM));
        return f;
    }

    private void noteRow(Activity a, Cards k, Host h) {
        Row[] r = new Row[1];
        java.util.function.Supplier<String> says = () -> h.note().isEmpty() ? "写条备注，下次查看" : h.note();
        r[0] = k.open(ID + 7, "edit", says.get(), "你为此游戏写的备注。回来时你会看到它。", "", () -> {
            android.widget.EditText e = new android.widget.EditText(a);
            e.setText(h.note());
            e.setHint("接下来想去哪里？");
            e.setTextColor(Look.TEXT);
            e.setHintTextColor(Look.QUIET);
            e.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15);
            e.setMinLines(2);
            e.setMaxLines(3);
            e.setGravity(Gravity.TOP);
            e.setFilters(new android.text.InputFilter[] {new android.text.InputFilter.LengthFilter(120)});
            e.setInputType(android.text.InputType.TYPE_CLASS_TEXT | android.text.InputType.TYPE_TEXT_FLAG_CAP_SENTENCES | android.text.InputType.TYPE_TEXT_FLAG_MULTI_LINE);
            e.setImeOptions(android.view.inputmethod.EditorInfo.IME_FLAG_NO_EXTRACT_UI);   // held sideways, the game's screen stays in view
            e.setBackground(Look.round(0xFF1B1C1F, Look.dp(a, 12)));
            e.setPadding(Look.dp(a, 13), Look.dp(a, 11), Look.dp(a, 13), Look.dp(a, 11));
            e.setSelection(e.length());
            dev.peanuts.ui.Sheet.Body b = new dev.peanuts.ui.Sheet.Body(a);
            b.group(e);
            dev.peanuts.ui.Sheet s = Pop.sheet(a, "edit", "你的备注").closes().setView(b);
            s.setPositiveButton("保存", (x, w) -> { h.note(e.getText().toString().trim().replace('\n', ' ')); r[0].name(says.get()); }).setNegativeButton("取消", null);
            Pop.show(a, s, 440, e);
        });
    }

    /** The newest four saves' pictures under the row, a tap opens the timeline as the row does */
    private static void strip(Activity a, LinearLayout strip, List<SaveTimeline.Save> l, Row open) {
        strip.removeAllViews();
        int n = Math.min(4, l.size());
        strip.setVisibility(n == 0 ? GONE : VISIBLE);
        List<android.widget.ImageView> views = new ArrayList<>();
        for (int i = 0; i < 4; i++) {
            LinearLayout cell = new LinearLayout(a);
            cell.setOrientation(VERTICAL);
            LayoutParams cl = new LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1);
            if (i > 0) cl.leftMargin = Look.dp(a, 6);
            strip.addView(cell, cl);
            if (i >= n) continue;   // an empty place: one save is no wider than four
            android.widget.ImageView v = Cards.picture(a, 8);
            views.add(v);
            cell.addView(v, new LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, Look.dp(a, 38)));
            TextView t = text(a, 11, Look.QUIET, false);
            t.setText(l.get(i).label());
            t.setSingleLine(true);
            t.setGravity(Gravity.CENTER);
            t.setPadding(0, Look.dp(a, 4), 0, 0);
            cell.addView(t);
            ((LayoutParams) t.getLayoutParams()).width = ViewGroup.LayoutParams.MATCH_PARENT;
            cell.setOnClickListener(x -> open.performClick());
            cell.setFocusable(false);
            cell.setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS);   // the row says it
        }
        new Thread(() -> {
            for (int i = 0; i < views.size(); i++) {
                android.graphics.BitmapFactory.Options o = new android.graphics.BitmapFactory.Options();
                o.inSampleSize = 2;
                android.graphics.Bitmap b = android.graphics.BitmapFactory.decodeFile(l.get(i).picture.getPath(), o);
                android.widget.ImageView v = views.get(i);
                if (b != null) v.post(() -> v.setImageBitmap(b));
            }
        }, "peanuts-save-strip").start();
    }

    // ---- The session card ----

    private static final int ID = 7100;   // the rows' ids: a rebuilt tab gives the focus back

    /** What the doctor looks at: the heat, the GPU's load, the pace of the last frames and the stutters of the last minute */
    private static final class Watch {
        private final android.os.PowerManager power;
        private final dev.peanuts.ui.DeviceStats device = new dev.peanuts.ui.DeviceStats(new File("/"));
        private final float[] ms = new float[240];
        private final java.util.ArrayDeque<int[]> seen = new java.util.ArrayDeque<>();   // {second, stutters so far}
        private final Context c;
        private Doctor.Finding says = Doctor.Finding.NOTHING_YET, next = says;
        private int held;
        Watch(Context c) { this.c = c; power = c.getSystemService(android.os.PowerManager.class); }

        /** A finding shows once it has held for three seconds: a single slow moment is no limit */
        Doctor.Finding look(String tid) {
            Doctor.Finding f = now(tid);
            held = f == next ? held + 1 : 1;
            next = f;
            if (held >= 3 || says == Doctor.Finding.NOTHING_YET) says = f;
            return says;
        }

        private Doctor.Finding now(String tid) {
            int n = 0;
            if (!Float.isNaN(Session.fps())) try { n = Math.min(dev.peanuts.Bridge.frameTimes(ms), ms.length); } catch (UnsatisfiedLinkError e) { n = 0; }
            int cap = Power.cap();
            float pace = n < 30 ? Float.NaN : GameStats.onPace(ms, n, 120, cap > 0 ? 1000f / cap : dev.peanuts.overlay.FrameStats.median(ms, n));   // against the limit; at the game's own rate against its own pace
            int now = (int) (android.os.SystemClock.elapsedRealtime() / 1000), all = ShaderWatch.status(c, tid).stutters;
            seen.add(new int[] {now, all});
            while (seen.size() > 1 && now - seen.peek()[0] > 60) seen.poll();
            return Doctor.find(GameStats.throttle(power == null ? -1 : power.getCurrentThermalStatus(), Float.NaN, Float.NaN), device.gpuBusy(), pace, all - seen.peek()[1]);
        }
    }

    private View sessionCard(Activity a, View line) {
        LinearLayout card = card(a);
        card.setBackground(null);
        TextView played = text(a, 20, Look.TEXT, true);
        card.addView(played);
        LinearLayout tiles = new LinearLayout(a);
        tiles.setOrientation(HORIZONTAL);
        tiles.setPadding(0, Look.dp(a, 8), 0, 0);
        TextView[] fps = tile(a, tiles, "FPS"), pow = tile(a, tiles, "POWER"), bat = tile(a, tiles, "BATTERY"), soc = tile(a, tiles, "SOC");
        card.addView(tiles);
        line.setPadding(0, Look.dp(a, 8), 0, 0);
        line.setVisibility(GONE);
        card.addView(line);
        live.add(() -> {
            int min = (int) (Session.playedMs() / 60000);
            played.setText(min < 1 ? "刚刚开始" : GameStats.duration(min));
            float f = Session.fps(), l = Session.low1(), w = Session.watts();
            fps[0].setText(Float.isNaN(f) ? NONE : String.format(Locale.ROOT, "%.0f", f));
            fps[1].setText(Float.isNaN(l) ? "" : String.format(Locale.ROOT, "1%% 低 %.0f", l));
            pow[0].setText(Session.charging() || Float.isNaN(w) ? NONE : String.format(Locale.ROOT, "%.1f W", w));
            float avg = Session.average(true, 150);   // the last five minutes
            pow[1].setText(Float.isNaN(avg) ? "" : String.format(Locale.ROOT, "%.1f W（平均）", avg));
            int lv = Session.level(), left = Session.minutesLeft();
            bat[0].setText(lv < 0 ? NONE : lv + "%");
            bat[1].setText(Session.charging() ? "charging" : left > 0 ? GameStats.duration(left) + " 剩余 " : "");   // here, not as the power: four narrow tiles have no room for the word at full size
            int s = Session.soc(), pk = Session.socPeak();
            soc[0].setText(s == dev.peanuts.overlay.SocTemp.NONE ? NONE : s + " °C");
            soc[1].setText(pk == Integer.MIN_VALUE ? "" : "峰值 " + pk);
        });
        return card;
    }

    private static TextView[] tile(Context c, LinearLayout row, String name) {
        LinearLayout t = new LinearLayout(c);
        t.setOrientation(VERTICAL);
        t.setPadding(0, 0, Look.dp(c, 6), 0);
        t.addView(label(c, name));
        TextView v = text(c, 17, Look.TEXT, true), s = text(c, 11, Look.QUIET, false);
        v.setMaxLines(1);   // four tiles side by side on a phone held upright: the value shrinks to one line ("Charging")
        v.setAutoSizeTextTypeUniformWithConfiguration(11, 17, 1, TypedValue.COMPLEX_UNIT_SP);
        s.setSingleLine(true);
        s.setEllipsize(android.text.TextUtils.TruncateAt.END);
        t.addView(v, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));   // a width of its own: auto-size needs one
        t.addView(s);
        row.addView(t, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
        return new TextView[] {v, s};
    }

    // ---- The report ----

    private View report(Activity a, String tid, Host h) {
        LinearLayout card = card(a);
        card.setBackground(null);
        FpsLine line = new FpsLine(a);
        card.addView(line, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, Look.dp(a, 92)));
        LinearLayout first = new LinearLayout(a), second = new LinearLayout(a);
        for (LinearLayout r : new LinearLayout[] {first, second}) { r.setOrientation(HORIZONTAL); r.setPadding(0, Look.dp(a, 10), 0, 0); }
        TextView[] avg = tile(a, first, "AVERAGE"), low = tile(a, first, "1% 低帧"), stut = tile(a, first, "STUTTERS"), pow = tile(a, second, "POWER"), wh = tile(a, second, "ENERGY"), peak = tile(a, second, "峰值发热");
        for (TextView[] t : new TextView[][] {avg, low, stut, pow, wh, peak}) t[1].setVisibility(GONE);
        card.addView(first);
        card.addView(second);
        View rule = new View(a);
        rule.setBackgroundColor(Look.HAIRLINE);
        LinearLayout.LayoutParams rl = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, Math.max(1, Look.dp(a, 1)));
        rl.topMargin = Look.dp(a, 12);
        card.addView(rule, rl);
        TextView[] last = fact(a, card, "上次"), driver = fact(a, card, "驱动"), settings = fact(a, card, "设置"), shaders = fact(a, card, "着色器");
        TextView image = button(a, "会话卡片", true);
        image.setOnClickListener(v -> SessionCard.open(a, facts(a, tid), h));
        LinearLayout.LayoutParams il = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, Look.dp(a, 40));
        il.topMargin = Look.dp(a, 14);
        il.bottomMargin = Look.dp(a, 8);
        card.addView(image, il);
        LinearLayout buttons = new LinearLayout(a);
        buttons.setOrientation(HORIZONTAL);
        TextView export = button(a, "导出", false), share = button(a, "分享文本", false);
        // Export: the report's file (JSON, for tools and an issue); Share: its text (a chat, a comment)
        export.setOnClickListener(v -> {
            File f = Session.save();
            if (f == null) { dev.peanuts.ui.Toasts.makeText(a, "无法写入报告。请稍后再试。", Toast.LENGTH_LONG).show(); return; }
            File j = new File(f.getParentFile(), f.getName().replace(".txt", ".json"));
            send(a, j, "application/json", "导出会话报告");
        });
        share.setOnClickListener(v -> {
            Session.save();
            Intent send = new Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, Session.text()).putExtra(Intent.EXTRA_SUBJECT, "Peanuts 会话报告");
            start(a, Intent.createChooser(send, "分享会话报告"));
        });
        LinearLayout.LayoutParams el = new LinearLayout.LayoutParams(0, Look.dp(a, 38), 1);
        LinearLayout.LayoutParams sl = new LinearLayout.LayoutParams(0, Look.dp(a, 38), 1);
        sl.leftMargin = Look.dp(a, 8);
        buttons.addView(export, el);
        buttons.addView(share, sl);
        // peanuts-native.dev (BuildConfig.NX_SITE_LINK): Send, a report from this session's own file (latest.json is rewritten every minute) and this run's log
        String uid = dev.peanuts.users.WhoPlays.uid(a.getIntent().getStringExtra(dev.peanuts.users.WhoPlays.EXTRA), dev.peanuts.users.UsersPort.defaultUid(a));
        if (dev.peanuts.app.SiteSend.offered(uid)) {   // an unlinked user links first (SiteSend.open)
            TextView send = button(a, "Send", false);
            send.setOnClickListener(v -> {
                File f = Session.save();
                dev.peanuts.app.SiteSend.Draft d = new dev.peanuts.app.SiteSend.Draft();
                d.uid = uid;
                d.titleId = tid;
                try {
                    org.json.JSONObject j = new org.json.JSONObject(new String(java.nio.file.Files.readAllBytes(new File(f.getParentFile(), f.getName().replace(".txt", ".json")).toPath()), java.nio.charset.StandardCharsets.UTF_8));
                    d.game = j.optString("name", null);   // game_version and fps: SiteSend.fill, from this run's log and session report
                } catch (java.io.IOException | org.json.JSONException | RuntimeException e) {
                    android.util.Log.w("peanuts", "session report for Send: " + e.getClass().getSimpleName());   // the report goes without the session's numbers
                }
                d.log = dev.peanuts.app.SiteSend.newestLog(a, tid);
                d.logName = d.log == null ? null : d.log.getName();
                dev.peanuts.app.SiteSend.open(a, d);
            });
            LinearLayout.LayoutParams nl = new LinearLayout.LayoutParams(0, Look.dp(a, 38), 1);
            nl.leftMargin = Look.dp(a, 8);
            buttons.addView(send, nl);
        }
        card.addView(buttons);
        live.add(() -> {
            line.set(Session.fpsHistory(120), Session.playedMs());
            String[] n = numbers(a, tid);
            TextView[][] to = {avg, low, stut, pow, wh, peak};
            for (int i = 0; i < n.length; i++) to[i][0].setText(n[i] == null ? NONE : n[i]);
            fact(last, earlier == null ? null : String.format(Locale.ROOT, "%.0f 帧", earlier[0]) + (earlier[1] > 0 ? String.format(Locale.ROOT, ", %.1f W", earlier[1]) : "") + (earlier[2] > 0 ? String.format(Locale.ROOT, ", %.0f °C", earlier[2]) : ""));
            fact(driver, Session.driverNow());
            fact(settings, Session.settingsNow());
            fact(shaders, learnText(a, tid));
        });
        return card;
    }

    /** The session's numbers: average, 1% low, stutters, power, energy, peak heat; null where nothing was measured */
    private static String[] numbers(Activity a, String tid) {
        float f = Session.fpsAverage(), l = Session.low1Session(), w = Session.wattsAverage();
        int pk = Session.socPeak();
        return new String[] {Float.isNaN(f) ? null : String.format(Locale.ROOT, "%.0f 帧", f), Float.isNaN(l) ? null : String.format(Locale.ROOT, "%.0f 帧", l), String.valueOf(ShaderWatch.status(a, tid).stutters),
                Float.isNaN(w) ? null : String.format(Locale.ROOT, "%.1f W", w), Session.whUsed() < 0.05 ? null : String.format(Locale.ROOT, "%.1f Wh", Session.whUsed()), pk == Integer.MIN_VALUE ? null : pk + " °C"};
    }

    private static SessionCard.Facts facts(Activity a, String tid) {
        SessionCard.Facts f = new SessionCard.Facts();
        String[] n = numbers(a, tid), names = {"Average", "1% 最低", "Stutters", "电源", "Energy", "峰值发热"};
        List<String[]> shown = new ArrayList<>();
        for (int i = 1; i < n.length; i++) if (n[i] != null) shown.add(new String[] {n[i], names[i]});
        f.numbers = shown.toArray(new String[0][]);
        f.game = Session.game();
        f.played = GameStats.duration((int) (Session.playedMs() / 60000));
        f.average = n[0] == null ? NONE : n[0].replace(" fps", "");
        f.line = FpsLine.known(Session.fpsHistory(120));
        String make = android.os.Build.MANUFACTURER, model = android.os.Build.MODEL.replace('_', ' ');
        f.device = model.toLowerCase(Locale.ROOT).startsWith(make.toLowerCase(Locale.ROOT)) ? model : make + " " + model;
        int cap = Power.cap();
        String d = Session.driverNow();
        f.how = (d == null ? "" : d) + (cap > 0 ? (d == null ? "" : ", ") + cap + " fps 上限" : "");
        return f;
    }

    /** A line of the report: its name in a column of its own; hidden while there is nothing to say */
    private static TextView[] fact(Activity a, LinearLayout card, String name) {
        LinearLayout r = new LinearLayout(a);
        r.setOrientation(HORIZONTAL);
        r.setPadding(0, Look.dp(a, 7), 0, 0);
        TextView n = text(a, 12, Look.QUIET, false), v = text(a, 12, Look.TEXT, false);
        n.setText(name);
        v.setLineSpacing(0, 1.12f);
        r.addView(n, new LinearLayout.LayoutParams(Look.dp(a, 70), ViewGroup.LayoutParams.WRAP_CONTENT));
        r.addView(v, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
        card.addView(r);
        return new TextView[] {n, v};
    }
    private static void fact(TextView[] f, String s) {
        ((View) f[1].getParent()).setVisibility(s == null || s.isEmpty() ? GONE : VISIBLE);
        if (s != null && !s.contentEquals(f[1].getText())) f[1].setText(s);
    }

    /** The share sheet with one of the reports folder's files (ReportProvider) */
    static void send(Activity a, File f, String type, String title) {
        android.net.Uri u = ReportProvider.uri(a, f);
        Intent send = new Intent(Intent.ACTION_SEND).setType(type).putExtra(Intent.EXTRA_STREAM, u).putExtra(Intent.EXTRA_SUBJECT, "Peanuts 会话报告").addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
        send.setClipData(android.content.ClipData.newRawUri(f.getName(), u));
        start(a, Intent.createChooser(send, title));
    }

    private static void start(Activity a, Intent i) {
        try { a.startActivity(i); } catch (RuntimeException e) { dev.peanuts.ui.Toasts.makeText(a, "此设备上没有应用接受它。", android.widget.Toast.LENGTH_LONG).show(); }
    }

    // ---- Lines ----

    private static String goalText(int minutes) { return minutes <= 0 ? "没有目标" : GameStats.duration(minutes); }

    private static String guardText(Host h) {
        String why = h.guardNote();
        if (h.guardOn() && why != null) return "上一次存档未保留： " + why;
        if (!h.guardOn()) return "已关闭。开启后，最新的 10 份备份会保留，你选择永久保留的也会一直保留。";
        int n = h.guardCount();
        if (n == 0) return "等待游戏保存。";
        long min = (android.os.SystemClock.elapsedRealtime() - h.guardLast()) / 60000;
        return n + (n == 1 ? " save" : " saves") + " 个存档已在本会话中保留，最近一次： " + (min < 1 ? "刚刚" : min + " 分钟前") + ".";
    }

    private static String learnText(Context c, String tid) {
        ShaderWatch.Status s = ShaderWatch.status(c, tid);
        if (!ShaderWatch.available(c, tid)) return null;
        if (!ShaderWatch.on(c, tid)) return "未启用学习";
        return (s.ahead > 0 ? s.ahead + " 个已在启动前准备好， " : "") + (s.learned >= 0 ? s.learned + " 个新着色器（游玩期间）" : "learning");
    }

    // ---- Small views in the panel's conventions (PanelPolish styles them) ----

    private static LinearLayout card(Context c) {
        LinearLayout card = new LinearLayout(c);
        card.setOrientation(VERTICAL);
        card.setBackground(Look.round(Look.ROW, Look.dp(c, 14)));
        card.setPadding(Look.dp(c, 12), Look.dp(c, 10), Look.dp(c, 12), Look.dp(c, 10));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.topMargin = Look.dp(c, 6);
        card.setLayoutParams(lp);
        return card;
    }

    static TextView button(Context c, String s, boolean primary) {
        TextView b = text(c, 14, primary ? Look.ON_YELLOW : Look.TEXT, primary);
        b.setText(s);
        b.setGravity(Gravity.CENTER);
        b.setBackground(Look.round(primary ? Look.YELLOW : Look.CHIP, Look.dp(c, 10)));
        b.setFocusable(true);
        b.setClickable(true);
        b.setAccessibilityDelegate(new View.AccessibilityDelegate() {   // read as a button
            @Override public void onInitializeAccessibilityNodeInfo(View host, android.view.accessibility.AccessibilityNodeInfo info) {
                super.onInitializeAccessibilityNodeInfo(host, info);
                info.setClassName(android.widget.Button.class.getName());
            }
        });
        return b;
    }

    private static TextView label(Context c, String s) {
        TextView t = text(c, 10, LABEL, true);
        t.setText(s);
        t.setLetterSpacing(0.08f);
        return t;
    }

    private static TextView text(Context c, float sp, int color, boolean bold) {
        TextView t = new TextView(c);
        t.setTextSize(TypedValue.COMPLEX_UNIT_SP, sp);
        t.setTextColor(color);
        t.setTypeface(bold ? Typeface.DEFAULT_BOLD : Typeface.DEFAULT);
        t.setIncludeFontPadding(false);
        return t;
    }
}
