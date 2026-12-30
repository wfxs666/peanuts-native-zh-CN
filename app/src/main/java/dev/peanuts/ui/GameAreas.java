package dev.peanuts.ui;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * The areas of a game's page (GamePage), as data: each area's label, icon
 * and line, and for every row upstream's GameSettings and MainActivity.gameTab build, the area, the group and the Peanuts icon it gets. Keyed by the
 * row's title as upstream builds it. A row this table does not know (upstream added one) goes to the area of the heading it was built under, in a
 * group "More", with its own emoji, so nothing is lost after an update. Plain Java, no Android: tests/test_game_page.py runs GameAreasJvmTest on it.
 */
public final class GameAreas {
    private GameAreas() {}

    public static final String GRAPHICS = "graphics", MODS = "mods", SAVES = "saves", OPTIONS = "options", CONTROLS = "controls", COMPANION = "companion",
            BUILD = "build", FILES = "files", HELP = "help", ADVANCED = "advanced", AMIIBO = "amiibo", ONLINE = "online";
    public static final String MORE = "更多";

    /** One area: its key, its label on its tile and over its page, its Peanuts icon, and the line the bottom screen and a phone's page show under its name */
    public static final class Area {
        public final String key, label, icon, line;
        Area(String key, String label, String icon, String line) { this.key = key; this.label = label; this.icon = icon; this.line = line; }
    }

    /** The areas in the order of their tiles; Advanced last, as a quieter tile: in the last row's empty places, else across the width */
    public static final List<Area> ALL = Collections.unmodifiableList(Arrays.asList(
            new Area(GRAPHICS, "图形", "picture", "游戏的绘制方式和运行速度。此处未设置的项遵循设置。"),
            new Area(MODS, "模组与作弊", "mods", "你从此设备添加的金手指和模组。金手指在游戏中立即生效，模组则从下次启动起生效。"),
            new Area(SAVES, "存档", "saves", "游戏存档：备份一个、恢复一个，或交给另一个用户。"),
            new Area(OPTIONS, "游戏选项", "game", "游戏自带的开关及其语言。大部分在下次启动时生效。"),
            new Area(CONTROLS, "操作", "controller", "此游戏的振动、按钮和体感。此处未设置的项跟随「设置」。"),
            new Area(AMIIBO, "amiibo", "amiibo", "你的 amiibo 以及此游戏用到的每一个：各自在这里的作用、上面该游戏的数据，以及导入。"),
            new Area(COMPANION, "伴侣", "companion", "为此游戏制作的第二屏幕页面，以及该屏幕在运行时显示的内容。"),
            new Area(BUILD, "构建", "build", "用你的文件制作游戏：本体、其更新和 DLC，以及存放位置和所需时间。"),
            new Area(FILES, "文件", "storage", "游戏的文件、其包、其文件夹及其快捷方式。"),
            new Area(HELP, "帮助", "info", "你的游玩时间、用于错误报告的最新日志，以及游戏的详细信息。"),
            new Area(ONLINE, "Peanuts Online", "peanuts_online", "关于通过互联网游玩此游戏的一切：使用 Nextendo 联机、谁在游玩，以及它可能关闭的原因。"),   // Peanuts Online, for a game Nextendo knows (dev.peanuts.online.OnlineArea); its tile sits beside Peanuts Local's
            new Area(ADVANCED, "高级", "settings", "用于测试与排查问题。每个开关初始为「自动」。")));

    public static Area area(String key) {
        for (Area a : ALL) if (a.key.equals(key)) return a;
        return null;
    }

    /** The area before (-1) or after (+1) this one, round, among those the page has */
    public static String step(List<String> shown, String key, int delta) {
        if (shown.isEmpty()) return key;
        int i = shown.indexOf(key);
        if (i < 0) return shown.get(0);
        return shown.get(Math.floorMod(i + delta, shown.size()));
    }

    /** Where a row goes: its area, its group, its icon (null: keep its emoji) and its place in the group */
    public static final class Place {
        public final String area, group, icon;
        public final int order;
        Place(String area, String group, String icon, int order) { this.area = area; this.group = group; this.icon = icon; this.order = order; }
        @Override public String toString() { return area + "/" + group + "/" + icon; }
    }

    private static final Map<String, Place> ROWS = new HashMap<>();
    private static final List<String> GROUP_ORDER = new ArrayList<>();

    private static void group(String area, String group, String... titlesAndIcons) {
        GROUP_ORDER.add(area + "/" + group);
        for (int i = 0; i < titlesAndIcons.length; i += 2) ROWS.put(titlesAndIcons[i], new Place(area, group, titlesAndIcons[i + 1], i / 2));
    }

    static {
        group(GRAPHICS, "驱动", "GPU 驱动", "driver");
        group(GRAPHICS, "图片", "分辨率", "resolution", "窗口", "window", "3D 场景", "scene", "控制台模式", "docked", "分辨率缩放", "scale", "放大算法", "upscale", "动态清晰度", "clarity", "锐度", "contrast",
                "时域锐度", "contrast", "FSR 锐度", "contrast", "显示", "display", "宽高比", "aspect");
        group(GRAPHICS, "速度", "帧率上限", "gauge", "保持 60 fps", "lock", "完整游戏速度", "fast-forward", "动态分辨率", "dynamic", "帧生成", "frame-gen");
        group(OPTIONS, "游戏选项", "Switch 2 Edition", "cartridge", "完整植被", "leaf", "隐藏图层关闭", "layers", "金手指", "mods",
                "金手指文件", "folder", "联机游玩", "link", "游戏语言", "language", "amiibo", "amiibo");
        group(CONTROLS, "操作", "震动", "rumble", "按键映射", "buttons", "屏幕虚拟手柄", "touch-controls", "控制器布局", "layers", "体感灵敏度", "aim");
        group(COMPANION, "伴侣", "伴侣", "companion", "显示伴侣", "tv-companion");
        group(SAVES, "存档", "备份存档", "save-up", "恢复存档", "history", "导入存档", "save-down", "复制到其他用户", "users",
                "删除存档数据", "trash");
        group(BUILD, "准备", "再次准备", "prism", "正在准备", "hourglass");
        group(FILES, "包", "导出包…", "pack-out", "导入包…", "pack-in");
        group(FILES, "在此设备上", "文件夹", "folder", "添加到主屏幕", "shortcut");
        group(HELP, "帮助", "已游玩", "clock", "重试", "update", "分享日志…", "share", "分享日志", "share", "分享构建日志", "log-build", "报告运行情况…", "check");
        group(ADVANCED, "高级", "GPU 计时", "timing", "实例化绘制", "copies", "经典渲染通道", "passes", "后台管线", "pipeline",
                "RAM 节省", "memory", "使用快速核心", "cores", "返回时暂停", "pause", "高级开关", "search", "额外环境变量", "terminal");
    }

    /** The headings upstream builds its rows under (its sections and the Saves and Storage tabs' labels), to the area a row it adds later goes to */
    private static final Map<String, String> HEADINGS = new HashMap<>();
    static {
        for (String h : new String[] {"picture", "speed"}) HEADINGS.put(h, GRAPHICS);
        for (String h : new String[] {"游戏选项", "模组和金手指", "mods"}) HEADINGS.put(h, OPTIONS);
        HEADINGS.put("controls", CONTROLS);
        HEADINGS.put("companion", COMPANION);
        HEADINGS.put("advanced", ADVANCED);
        HEADINGS.put("谁的存档", SAVES);
        HEADINGS.put("saves", SAVES);
        for (String h : new String[] {"游戏文件", "pack"}) HEADINGS.put(h, FILES);
        HEADINGS.put("more", HELP);
    }

    /** A profile option's switch (GameSettings.optionIcon: an emoji by what its name touches) to its Peanuts icon */
    private static final Map<String, String> OPTION_EMOJI = new HashMap<>();
    static {
        OPTION_EMOJI.put("🔭", "resolution");
        OPTION_EMOJI.put("🧠", "memory");
        OPTION_EMOJI.put("⏩", "fast-forward");
        OPTION_EMOJI.put("🎚️", "settings");
    }

    /** The place of a row by its title; heading is the label it was built under (null: none), emoji its tile's emoji (a profile option's icon) */
    public static Place place(String title, String heading, String emoji) {
        Place p = title == null ? null : ROWS.get(title.trim());
        if (p != null) return p;
        String area = heading == null ? null : HEADINGS.get(heading.trim().toLowerCase(Locale.ROOT));
        if (area == null) area = OPTIONS;
        String icon = emoji == null ? null : OPTION_EMOJI.get(emoji.trim());
        if (area.equals(OPTIONS) && icon != null) return new Place(OPTIONS, "游戏选项", icon, 2);   // a profile's own switch: after Full vegetation and Hidden layers off, as upstream has it
        return new Place(area, MORE, null, 1000);
    }

    /** The groups of an area in the order its page shows them (More last) */
    public static List<String> groups(String area) {
        List<String> out = new ArrayList<>();
        for (String g : GROUP_ORDER) if (g.startsWith(area + "/")) out.add(g.substring(area.length() + 1));
        out.add(MORE);
        return out;
    }

    /**
     * A row whose icon follows its value (as in Settings: SettingsSections.BY_VALUE): its title, then pairs of the value's first word and the icon; a row
     * with a switch has "on" and "off". The table's icon stays when the value says something else
     */
    static final String[][] BY_VALUE = {
            {"控制台模式", "底座模式", "docked", "掌机", "console"}};

    /** The icon of a row as it is set now: by its value or its switch where the row's icon follows them, else the table's (null: keep the emoji) */
    public static String icon(Place p, String title, CharSequence value, Boolean on) {
        if (p == null) return null;
        for (String[] r : BY_VALUE) {
            if (!r[0].equals(title)) continue;
            String v = on != null ? (on ? "on" : "off") : value == null ? "" : value.toString().trim();
            for (int i = 1; i + 1 < r.length; i += 2) if (v.regionMatches(true, 0, r[i], 0, r[i].length())) return r[i + 1];
        }
        return p.icon;
    }

    /** A value shortened for a tile's line: the words before a bracket or a colon (Fit (keep aspect) to Fit), at most 28 characters */
    public static String shortValue(CharSequence v) {
        if (v == null) return null;
        String s = v.toString().trim();
        int cut = s.length();
        for (String c : new String[] {" (", ": ", "; ", ". ", " " + (char) 0xB7 + " "}) { int i = s.indexOf(c); if (i > 0 && i < cut) cut = i; }   // and upstream's middle dot (spelled as a char: no dot in a string here)
        s = s.substring(0, cut).trim();
        if (s.length() > 28) s = s.substring(0, 27).trim() + "…";
        return s.isEmpty() ? null : s;
    }

    /** A tile's line from the values it names, in order, the empty ones left out, joined with commas */
    public static String line(String... values) {
        List<String> out = new ArrayList<>();
        for (String v : values) if (v != null && !v.trim().isEmpty() && !out.contains(v.trim())) out.add(v.trim());
        return String.join(", ", out);
    }

    /** Every title the table knows, for the test */
    static java.util.Set<String> titles() { return ROWS.keySet(); }
}
