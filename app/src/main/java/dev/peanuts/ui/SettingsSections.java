package dev.peanuts.ui;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * The ten sections of Settings (in place of one long page), as data: each section's label, icon,
 * line under its title and groups, and in each group the rows by their title as Settings builds them (upstream's MainActivity.buildSettings and
 * LibrarySettings.add), each with the Peanuts icon of its tile. SettingsPage puts the rows Settings built into these places. A row this table does not
 * know (upstream added one) goes to the section of the heading it was built under, in a group "More", so nothing is lost after an update.
 * Plain Java, no Android: tests/test_settings_sections.py runs SettingsSectionsJvmTest on it.
 */
public final class SettingsSections {
    private SettingsSections() {}

    /** A row: its title as Settings builds it, and its tile's icon (a pi_* drawable's name) */
    public static final class Row {
        public final String title, icon;
        Row(String title, String icon) { this.title = title; this.icon = icon; }
    }

    /** A group of rows under its label, in one card */
    public static final class Group {
        public final String label;
        public final List<Row> rows;
        Group(String label, Row... rows) { this.label = label; this.rows = Collections.unmodifiableList(java.util.Arrays.asList(rows)); }
    }

    /** A section: a page of its own, an entry of the sidebar, a tablet's tile or a phone's card of it */
    public static final class Section {
        public final String key, label, icon, line;
        public final List<Group> groups;
        Section(String key, String label, String icon, String line, Group... groups) {
            this.key = key; this.label = label; this.icon = icon; this.line = line;
            this.groups = Collections.unmodifiableList(java.util.Arrays.asList(groups));
        }
    }

    /** Where a row goes: its section and its group's label ("More" for a row the table does not know) */
    public static final class Place {
        public final Section section;
        public final String group;
        public final String icon;   // the tile's icon, null when the table does not know the row
        Place(Section s, String group, String icon) { section = s; this.group = group; this.icon = icon; }
        @Override public String toString() { return section.key + "/" + group; }
    }

    public static final String MORE = "更多";
    private static final String DEFAULTS = "对所有游戏生效。游戏自身的设置优先。";

    private static Row r(String title, String icon) { return new Row(title, icon); }

    public static final List<Section> ALL = Collections.unmodifiableList(java.util.Arrays.asList(
            new Section("library", "游戏库", "library", "应用在哪里找到你的游戏、它们占用的空间以及你的游玩时间。",
                    new Group("文件夹", r("游戏文件夹", "folder-games"), r("更新和 DLC 文件夹", "addons"), r("构建文件夹", "folder-build"), r("存档文件夹", "folder-saves"), r("前端图片", "picture"), r("前端文件夹", "external"), r("添加文件夹", "add"),
                            r("文件夹", "folder"), r("重新扫描", "search")),
                    new Group("构建", r("仅在充电时", "battery"), r("隔夜", "sleep")),
                    new Group("PC", r("忽略 PC", "link")),
                    new Group("存储空间", r("直接加载 NSP / XCI", "storage"), r("释放空间", "trash"), r("存储", "storage")),
                    new Group("游玩时间", r("已游玩", "clock"))),
            new Section("console", "主机", "console", "游戏在自有主机上能找到的内容：密钥、固件、语言与时钟。",
                    new Group("密钥和固件", r("密钥", "key"), r("固件", "firmware")),
                    new Group("语言", r("主机语言", "language")),
                    new Group("时钟", r("一天中的时间", "clock"))),
            new Section("graphics", "图形", "driver", DEFAULTS,
                    new Group("驱动", r("GPU 驱动", "driver")),
                    new Group("图片", r("控制台模式", "docked"), r("分辨率", "resolution"), r("分辨率缩放", "scale"), r("放大算法", "upscale"),
                            r("FSR 锐度", "sharpness"), r("CRT 滤镜", "crt"), r("下屏的 CRT 滤镜", "crt"), r("动态分辨率", "dynamic")),
                    new Group("速度", r("帧率上限", "gauge"), r("帧生成", "frame-gen"), r("帧生成选项", "frame-gen"), r("使用快速核心", "cores"), r("游玩时学习着色器", "shader-learn"), r("覆盖层", "overlay"))),
            new Section("controls", "操作", "controller", DEFAULTS,
                    new Group("手柄", r("手柄", "controller")),
                    new Group("触摸", r("屏幕虚拟手柄", "touch-controls")),
                    new Group("游戏内", r("手柄：游戏内面板", "controller"), r("快捷菜单按钮", "menu"))),
            // Screens: a device without a second screen builds no row of Second screen (LibrarySettings), so the group is not there (ScreensCard names its rows)
            new Section("screens", "屏幕", "companion", "每个屏幕显示什么、伴屏去哪里，以及屏幕何时保持常亮。",
                    new Group("第二屏幕", r("下屏", "companion"), r("没有伴生内容的游戏", "screens-cover"), r("交换屏幕", "swap-off"),
                            r("匹配主屏幕亮度", "sun")),
                    new Group("伴侣", r("游戏旁的配套应用", "beside"), r("电视上的配套应用", "tv-companion")),
                    new Group("TV", r("电视和显示器", "tv")),
                    new Group("显示", r("屏幕旋转", "screen-landscape"), r("排列屏幕", "picture"), r("准备时保持屏幕常亮", "awake"))),
            new Section("users", "用户", "user", "谁在玩，以及游戏可以使用的 Mii 和 amiibo。",
                    new Group("用户", r("用户", "user")),
                    new Group("Mii", r("Mii", "mii")),
                    new Group("amiibo", r("amiibo", "amiibo"), r("amiibo 图片", "amiibo"))),
            new Section("app", "应用", "settings", "应用的外观与手感、其弹窗、游戏内面板以及更新。",
                    new Group("适用于你的游戏", r("构建套件", "kit"), r("Companions", "companion")),
                    new Group("外观", r("主页视图", "library"), r("主题", "contrast")),
                    new Group("手感", r("触感", "haptics"), r("体感", "motion"), r("音效", "sound")),
                    new Group("弹窗", r("弹窗", "info"), r("在游戏中放置", "aim"), r("弹窗时长", "clock"), r("弹窗大小", "resize"),
                            r("同时弹窗数量", "layers"), r("弹窗声音", "sound")),
                    new Group("游戏内面板", r("模组标签页", "mods")),
                    new Group("更新", r("应用更新", "download"), r("检查更新", "update"), r("更新日志", "log"), r("测试版更新", "update"), r("Mod 套件", "kit")),
                    new Group("账号", r("peanuts-native.dev", "user"), r("我的报告", "list"), r("报告更新", "update")),
                    new Group("附加内容", r("流畅体验", "peanut"), r("开始画面", "play"), r("准备图形提示", "hourglass"),
                            r("图形驱动提示", "driver"), r("与其他应用的声音一起播放", "audio"))),
            new Section("help", "帮助", "info", "针对此设备的检查、日志以及常见问题解答。",
                    new Group("检查", r("就绪检查", "check"), r("图形自检", "self-test")),
                    new Group("问题与日志", r("问答", "question"), r("分享日志", "share"), r("发送日志", "share"))),
            new Section("developer", "开发者", "developer", "用于测试和 adb。除非有人要求你更改，否则请保持原样。",
                    new Group("测试中", r("高级", "settings"), r("测试员设置", "flask"), r("ADB 控制（调试）", "usb"), r("开发者视图", "terminal"))),
            new Section("about", "关于", "peanut", "应用、其中的游戏以及制作它的人。")));

    /** What each section holds, in a few words: a tablet's tile of it (SettingsPage's hub) */
    private static final String[][] SUMMARY = {
            {"library", "游戏、更新与 DLC 文件夹，构建、空间与游玩时间"}, {"console", "密钥、固件、语言与时钟"},
            {"graphics", "GPU 驱动、画面与速度"}, {"controls", "按钮、触摸控制和手柄"},
            {"screens", "双屏、配套应用、电视、旋转、保持屏幕常亮"}, {"users", "用户、Mii 和 amiibo"},
            {"app", "主界面视图、主题、触感、动效、声音、弹窗、游戏内面板、更新、流畅体验以及其他应用的声音"},
            {"help", "就绪检查、自检、日志与解答"}, {"developer", "高级、测试者设置、adb 和开发者视图"},
            {"about", "应用、其游戏、致谢、许可和 Peanuts cracked"}};

    /** A section's few words of what it holds; its line when there are none. Screens' on a device without a second screen speaks of one screen */
    public static String summary(Section s, DeviceScreens.Kind kind) {
        if (s.key.equals("screens") && kind != DeviceScreens.Kind.TWO_SCREENS) return "游戏旁的伴侣屏、电视输出、屏幕旋转、保持屏幕常亮";
        for (String[] x : SUMMARY) if (x[0].equals(s.key)) return x[1];
        return s.line;
    }

    /** A section's icon on this device: Screens shows this kind of device (two screens, a phone, a tablet, a foldable, a handheld) */
    public static String icon(Section s, DeviceScreens.Kind kind) {
        return s.key.equals("screens") ? kind.icon : s.icon;
    }

    /** The rows whose values a phone's card of a section shows (SettingsPage's overview), each as its row's title then the word it is shown under */
    private static final String[][] GLANCE = {
            {"library", "已游玩", "已游玩"}, {"graphics", "GPU 驱动", "驱动", "帧率上限", "帧率"},
            {"screens", "下屏", "下屏"}, {"app", "主题", "主题", "主页视图", "主页"}};

    /** A longer value is a sentence about its row (what it does, what to pick), not what it is set to */
    static final int GLANCE_LONGEST = 26;

    /**
     * What a phone's card of the section says it is set to: [word, value] for each of its GLANCE rows whose value (by the row's title, null for a row that
     * shows none) is short enough to read at a glance. Empty: the card says brief(s)
     */
    public static List<String[]> glance(Section s, java.util.function.Function<String, CharSequence> value) {
        List<String[]> out = new ArrayList<>();
        for (String[] g : GLANCE) {
            if (!g[0].equals(s.key)) continue;
            for (int i = 1; i + 1 < g.length; i += 2) {
                CharSequence v = shorten(g[i], value.apply(g[i]));
                if (v != null && v.length() > 0 && v.length() <= GLANCE_LONGEST) out.add(new String[] {g[i + 1], v.toString()});
            }
        }
        return out;
    }

    /**
     * A row's value as its card shows it: Played the time alone ("12 h 40 min", not "12 h 40 min across 10 games"), GPU driver its name without the Vulkan
     * version in brackets, cut to fit when the name is still long; the page itself keeps the full value. Other values as they are
     */
    static CharSequence shorten(String title, CharSequence v) {
        if (v == null) return null;
        String t = v.toString();
        if (title.equals("已游玩")) {
            int at = t.indexOf(" across ");
            return at > 0 ? t.substring(0, at) : t;
        }
        if (title.equals("GPU 驱动")) {
            int at = t.indexOf(" (");
            if (at > 0 && t.endsWith(")")) t = t.substring(0, at);
            return t.length() > GLANCE_LONGEST ? t.substring(0, GLANCE_LONGEST - 1).trim() + "\u2026" : t;
        }
        return v;
    }

    /** What each section holds in the fewest words: a phone's card of it when it has no value to show */
    private static final String[][] BRIEF = {
            {"library", "文件夹、构建与空间"}, {"console", "密钥、固件和时钟"}, {"graphics", "驱动、画面与速度"},
            {"controls", "按钮、触摸和手柄"}, {"screens", "配套应用、电视和旋转"}, {"users", "用户、Mii 和 amiibo"},
            {"app", "外观、手感与更新"}, {"help", "检查、日志和解答"}, {"developer", "高级与测试"},
            {"about", "应用、致谢和许可"}};

    public static String brief(Section s) {
        for (String[] x : BRIEF) if (x[0].equals(s.key)) return x[1];
        return s.line;
    }

    /**
     * The rows whose icon shows what they are set to now: the row's title, then pairs of how its value line starts (a whole word or more) and the icon
     * for it. A row with a switch has the pairs "on" and "off" instead. A value that starts otherwise (upstream changed its text) keeps the table's icon
     */
    static final String[][] BY_VALUE = {
            {"下屏", "开", "companion", "关闭", "screens-android"},
            {"没有伴生内容的游戏", "游戏封面", "screens-cover", "统计", "gauge", "Android 的", "screens-android", "需要", "screens-android"},
            {"交换屏幕", "开", "swap-on", "关闭", "swap-off"},
            {"游戏旁的配套应用", "on", "beside", "off", "screen-landscape"},
            {"电视上的配套应用", "on", "tv-companion", "off", "tv"},
            {"屏幕旋转", "自动", "screen-rotate", "横屏", "screen-landscape", "反向", "screen-landscape-reverse"},
            {"准备时保持屏幕常亮", "on", "awake", "off", "sleep"},
            {"控制台模式", "底座模式", "docked", "掌机", "console"}};

    /** Whether the row's icon follows its value (BY_VALUE) */
    public static boolean followsValue(String title) {
        for (String[] r : BY_VALUE) if (r[0].equals(title)) return true;
        return false;
    }

    /**
     * The icon of a row's tile as it is set now: from its value line, or from its switch (on: null when it has none); otherwise the table's icon (the
     * place's), null for a row the table does not know
     */
    public static String icon(Place p, String title, CharSequence value, Boolean on) {
        for (String[] r : BY_VALUE) {
            if (!r[0].equals(title)) continue;
            String now = on != null ? (on ? "on" : "off") : value == null ? "" : value.toString();
            for (int i = 1; i + 1 < r.length; i += 2) if (startsWord(now, r[i])) return r[i + 1];
        }
        return p == null ? null : p.icon;
    }

    private static boolean startsWord(String s, String start) {
        return s.startsWith(start) && (s.length() == start.length() || !Character.isLetter(s.charAt(start.length())));
    }

    /** Upstream's headings of the one long page, and the section their rows belong to now (for a row the table does not know, and for Ctl's old names) */
    private static final String[][] HEADINGS = {
            {"游戏库", "library"}, {"更新", "app"}, {"显示", "screens"}, {"操作", "controls"}, {"性能与画面", "graphics"},
            {"游戏默认值", "graphics"}, {"系统", "console"}, {"帮助", "help"}, {"关于", "about"}};

    public static Section section(String key) {
        for (Section s : ALL) if (s.key.equals(key)) return s;
        return null;
    }

    /** Where a row of this title goes; heading is the label it was built under on the long page (null: none, the first card) */
    public static Place place(String title, String heading) {
        for (Section s : ALL) for (Group g : s.groups) for (Row r : g.rows) if (r.title.equals(title)) return new Place(s, g.label, r.icon);
        return new Place(ofHeading(heading), MORE, null);
    }

    /** The section of one of upstream's headings; App for one this table does not know */
    static Section ofHeading(String heading) {
        if (heading != null) for (String[] h : HEADINGS) if (h[0].equalsIgnoreCase(heading.trim())) return section(h[1]);
        return section("app");
    }

    /** The place a name points at, for the control interface (`nav to=settings section=...`): a section's label or key, a group's label, or one of the
     *  long page's old headings (its section). Null when it is none of these */
    public static Place find(String name) {
        if (name == null) return null;
        String n = name.trim();
        for (Section s : ALL) if (s.label.equalsIgnoreCase(n) || s.key.equalsIgnoreCase(n)) return new Place(s, null, s.icon);
        for (Section s : ALL) for (Group g : s.groups) if (g.label.equalsIgnoreCase(n)) return new Place(s, g.label, s.icon);
        for (String[] h : HEADINGS) if (h[0].equalsIgnoreCase(n)) return new Place(section(h[1]), null, null);
        return null;
    }

    /** Every name find() takes, for the control interface's error line */
    public static List<String> names() {
        List<String> out = new ArrayList<>();
        for (Section s : ALL) out.add(s.label);
        return out;
    }

    /** The group order of a section, with "More" last for rows the table does not know */
    public static List<String> groupOrder(Section s) {
        List<String> out = new ArrayList<>();
        for (Group g : s.groups) out.add(g.label);
        out.add(MORE);
        return out;
    }

    /** The position of a row in its group (the table's order; a row it does not know after the others, in the order it was built) */
    public static int order(Section s, String group, String title) {
        for (Group g : s.groups) if (g.label.equals(group)) for (int i = 0; i < g.rows.size(); i++) if (g.rows.get(i).title.equals(title)) return i;
        return Integer.MAX_VALUE;
    }
}
