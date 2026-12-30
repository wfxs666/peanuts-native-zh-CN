package dev.peanuts.smooth;

import java.util.HashMap;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Developer view off (DevView, Settings › Developer): the in-game menu's plain words, and which of the start's notes only testers need. Each function hands
 * back the menu's own line when it does not know it, so an upstream change of a line shows the old words, never a broken sentence. Plain Java, no Android
 * (SmoothJvmTest).
 */
public final class PlayerWords {
    private PlayerWords() {}

    // ---- The start's notes ----

    /** A note of the game's start only a tester needs: a switch nothing reads (Readiness.unknownLine), DM_TEST_CRASH outside the test app */
    public static boolean forTesters(String note) {
        return note != null && (note.contains(" 不是此构建中的开关：没有任何地方会读取它") || note.contains("DM_TEST_CRASH not taken"));
    }

    // ---- The in-game menu's words (Developer view off) ----

    private static final Map<String, String> PANEL = new HashMap<>();
    static {
        PANEL.put("下次启动时生效（本次运行不接受实时更改：DM_CTL 已关闭）。", "在下次启动时生效。");   // SidePanel
        PANEL.put("此构建没有帧率上限。", "此版本应用没有帧率上限。");                         // SidePanel.refresh
        PANEL.put("Not in this build (built with -PnxLsfg=false).", "不在此版本的应用中。");                           // Lsfg.rows
        PANEL.put("模式：性能（Eden 的 LSFG 唯一使用的着色器集）", "模式：性能。");                              // Lsfg.rows
    }

    /** A line of the in-game menu in player words; the line itself when there is none for it */
    public static String panel(String s) {
        String p = s == null ? null : PANEL.get(s);
        return p != null ? p : s;
    }

    private static final Pattern HZ = Pattern.compile("^on, the display runs at (\\d+) Hz");

    /**
     * Frame generation's "Now:" line from the host's status (Native.frameGenStatus: "<state> <reason>", vka_framegen.c), in player words. null when the reason
     * is not one of the host's known ones (the caller keeps its own line)
     */
    public static String frameGen(String status) {
        if (status == null) return null;
        int sp = status.indexOf(' ');
        String code = sp > 0 ? status.substring(0, sp) : status, why = sp > 0 ? status.substring(sp + 1).trim() : "";
        if (why.equals("generating")) return "现在：正在添加帧。";
        if (why.equals("已开启，正在等待稳定的帧率")) return "现在：正在等待稳定的帧率。";
        Matcher hz = HZ.matcher(why);
        if (hz.find()) return "当前：已暂停。在 " + hz.group(1) + " Hz，屏幕没有余量容纳额外帧。";
        if (why.equals("off")) return "现在：已关闭。";
        // DM_FG_BACKEND=auto (an env.txt line) with neither generator able to run: "lsfg: <why>; zerofg: <why>". ZeroFG was the last one tried: its reason is the one to say
        int zf = why.startsWith("lsfg: ") ? why.indexOf("; zerofg: ") : -1;
        if (zf > 0) { String z = frameGen("-1 " + why.substring(zf + "; zerofg: ".length())); return z != null ? z : "Now: could not start. Share log has the details."; }
        if (why.startsWith("DM_FG_BACKEND=") && why.endsWith("此构建中不可用")) return "现在：此应用版本中没有。";   // the generator chosen is not in this build
        if (why.startsWith("无 Lossless.dll")) return "现在：需要你的 Lossless.dll。请在设置 › 图形 › 帧生成中选择它。";
        if (why.startsWith("显卡缺少所需功能")) return "现在：这台手机的 GPU 无法运行它。";
        if (why.startsWith("无法建立帧生成链路")) return "Now: could not start. Share log has the details.";
        if (code.equals("-2") || why.startsWith("此构建中不可用") || why.startsWith("此主机上不可用")) return "现在：此应用版本中没有。";
        if (code.equals("-1") && why.contains("Lossless.dll")) return "现在：无法读取你的 Lossless.dll。请在设置中重新选择。";
        if (code.equals("0") && why.isEmpty()) return "现在：尚未运行。";
        return null;
    }
}
