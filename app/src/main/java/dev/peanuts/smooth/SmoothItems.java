package dev.peanuts.smooth;

import java.util.Collections;
import java.util.List;

/**
 * Smooth Experience (Settings › App › Extras): a game that starts and plays as on a console. One switch, on by default, and, while it is on, one switch
 * per thing it takes away right under it on the same page, all on: the start's log lines (a peanut and the game's cover instead) and the notices about
 * graphics work over the game. With the switch off nothing changes. A notice it hides still goes to the log (Native.note), so a bug report keeps its
 * facts. Crashes, failures with Share log, anything about the player's save and the answers to the player's own gestures always show. The overlay has
 * its own switches (Settings › Graphics › Overlay); the testers' toasts and the in-game menu's tool words are Developer view's (DevView).
 * Plain Java, no Android: tests/test_smooth_experience.py runs SmoothJvmTest on it.
 */
public final class SmoothItems {
    private SmoothItems() {}

    /** The setting's name, the one place the Smooth classes take it from (SettingsSections, SettingsHelp and LibrarySettings spell it too; the test holds them to it) */
    public static final String NAME = "流畅体验";

    /** The defaults with nothing stored (PeanutsPrefs "smooth", "smooth_<key>"): the switch on and each part on, so a new player starts without log
     *  lines and notices; a choice the player made is stored and wins */
    public static final boolean ON_BY_DEFAULT = true, PART_ON_BY_DEFAULT = true;

    /** Whether a part is taken away: the switch on and the part picked (Smooth.hides) */
    public static boolean hides(boolean on, boolean part) { return on && part; }

    // The items' keys (PeanutsPrefs: "smooth_<key>")
    public static final String START_LOG = "start_log", WARM = "warm", SKIP = "skip";

    /** One switch under Smooth Experience: its key, its row's title (as Settings spells it) and the line under it (what goes, and what shows instead) */
    public static final class Item {
        public final String key, title, line;
        Item(String key, String title, String line) { this.key = key; this.title = title; this.line = line; }
    }

    public static final List<Item> ALL = Collections.unmodifiableList(java.util.Arrays.asList(
            new Item(START_LOG, "开始画面", "游戏封面和一个花生，代替日志行，直到游戏显示。"),
            new Item(WARM, "准备图形提示", "游戏在后台生成图形时不提示。首次运行时，画面可能有片刻缺失。"),
            new Item(SKIP, "图形驱动提示", "图形驱动遗漏画面部分时不提示。")));

    public static Item of(String key) {
        for (Item it : ALL) if (it.key.equals(key)) return it;
        return null;
    }

    /** The settings row's line: off, or on with how many of the switches under it are on */
    public static String rowLine(boolean on, int picked) {
        if (!on) return "关闭。开启它，启动和游玩时便没有日志和提示。";
        if (picked == ALL.size()) return "开启。启动更平静，游戏上方不会出现提示。在下方选择各项。";
        if (picked == 0) return "开启，但下面未选择任何内容。";
        return "开启。 " + picked + " of " + ALL.size() + " 选择了下方的部分。";
    }
}
