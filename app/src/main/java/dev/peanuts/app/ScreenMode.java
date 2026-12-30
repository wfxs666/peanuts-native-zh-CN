package dev.peanuts.app;
// new file. Console mode (docked / handheld) for the games whose Resolution does not already set the operation mode: every Switch 1 game.
// The host has both modes (hle_oe.c dm_opmode: DM_OPMODE, else the profile's op_mode), but the Android launcher had no row for it outside the
// graphics_scale games, so a game started as its profile says: docked, a 1080p picture, for nearly all of them. It lives in this package because
// Ui.Setting, Prefs.of and Profile are package-private; the hooks are one line each (Prefs.GAME_SETTINGS, GameActivity.settingsEnv, GameSettings' Picture,
// MainActivity's Settings, the card Performance and picture: "Game defaults" before Banana Native v0.3.22).

import android.content.Context;
import android.view.InputDevice;   // builtInPad (the Handheld default skips handhelds)

import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

final class ScreenMode {
    private ScreenMode() {}

    static final String KEY = "console_mode";   // int: 0 docked, 1 handheld; absent: the default (the game's own key: Prefs.gameKey)
    static final String[] NAMES = {"底座：电视画面，最高 1080p", "掌机：最高 720p，对 GPU 负担更轻"};
    static final String[] SHORT = {"底座模式", "掌机"};
    /** Title IDs whose profile says op_mode handheld (build.gradle handheldGames) */
    private static final Set<String> HANDHELD = new HashSet<>(Arrays.asList(BuildConfig.NX_PEANUTS_HANDHELD.split(" ")));
    /** op_mode handheld: an APK game by HANDHELD, as before; a game a build kit added (not compiled into NX_PEANUTS_HANDHELD) by its index row (Profile.kitHandheld) */
    static boolean handheld(String id) { return HANDHELD.contains(id) || Profile.kitHandheld(id); }
    // The rest of a game's row comes from its profile (game.tsv screen_mode_free, screen_mode_handheld, screen_mode_note; games/README.md)
    /** Handheld in the profile for speed only, not because the game needs it: the player may choose (screen_mode_free 1) */
    private static boolean free(String id) { Profile p = Profile.of(id); return p != null && p.screenModeFree; }
    /** What a mode costs in a game, said under its row (screen_mode_note), null without one */
    private static String note(String id) { Profile p = Profile.of(id); return p == null || p.screenModeNote.isEmpty() ? null : p.screenModeNote; }
    /** Handheld by default although the profile says docked (screen_mode_handheld always), or only on a phone of 12 GB or less without a built-in gamepad
     *  (screen_mode_handheld low_ram: Prefs.lowRam, builtInPad; a 12 GB handheld reports about the same total memory as a 12 GB phone, so no RAM cutoff tells them apart) */
    private static boolean preferHandheld(String id, String when) { Profile p = Profile.of(id); return p != null && p.screenModeHandheld.equals(when); }
    private static int ownMode(Context c, String id) { return own(id) == 1 || preferHandheld(id, "low_ram") && Prefs.lowRam(c) && !builtInPad() ? 1 : 0; }
    /** A gamepad that is part of the device (InputDevice.isExternal false): a handheld such as the AYN Thor; a phone has none */
    static boolean builtInPad() {
        for (int id : InputDevice.getDeviceIds()) {
            InputDevice d = InputDevice.getDevice(id);
            if (d != null && !d.isExternal() && (d.getSources() & InputDevice.SOURCE_GAMEPAD) == InputDevice.SOURCE_GAMEPAD) return true;
        }
        return false;
    }

    /** The mode the host starts the game in without a line (its profile's op_mode) */
    static int profile(String id) { return handheld(id) ? 1 : 0; }

    /** The mode a game has when nothing is chosen for it */
    static int own(String id) { return handheld(id) || preferHandheld(id, "always") ? 1 : 0; }

    /** null: the player chooses; "": no row (the game's Resolution sets the mode); else the text of a row that cannot be changed */
    static String fixed(String id) {
        Profile p = Profile.of(id);
        if (p != null && p.resolution.startsWith("scale:")) return "";
        if (handheld(id) && !free(id)) return "掌机：此游戏需要它（触摸或指针）";
        return null;
    }

    /** The default for every game: 0 docked, 1 handheld, -1 each game's own */
    static int global(Context c) { int v = Prefs.of(c).getInt(KEY, -1); return v == 0 || v == 1 ? v : -1; }

    static void global(Context c, int v) {
        if (v < 0) Prefs.of(c).edit().remove(KEY).commit();
        else Prefs.of(c).edit().putInt(KEY, v).commit();
    }

    static boolean own(Context c, String id) { return Prefs.of(c).contains(Prefs.gameKey(KEY, id)); }

    static int mode(Context c, String id) {
        int g = global(c);
        return Prefs.of(c).getInt(Prefs.gameKey(KEY, id), g < 0 ? ownMode(c, id) : g) == 1 ? 1 : 0;   // ownMode (12 GB or less)
    }

    static void set(Context c, String id, Integer v) {
        if (v == null) Prefs.of(c).edit().remove(Prefs.gameKey(KEY, id)).commit();
        else Prefs.of(c).edit().putInt(Prefs.gameKey(KEY, id), v).commit();
    }

    /** The host's line (DM_OPMODE: 1 console, 0 handheld): none for a fixed game, nor when the choice is the profile's own mode */
    static void env(Context c, String id, List<String> env) {
        if (fixed(id) != null) return;
        int m = mode(c, id);
        if (m != profile(id)) env.add("DM_OPMODE=" + (1 - m));
    }

    static String globalLabel(Context c) { int g = global(c); return g < 0 ? "每个游戏自己的（多数：底座模式）" : SHORT[g]; }

    /** The game's row in Picture, or null for a game without one */
    static Ui.Setting row(MainActivity a, Game g, Runnable done) {
        String id = g.titleId, fx = fixed(id);
        if (fx != null && fx.isEmpty()) return null;
        if (fx != null) return new Ui.Setting(a, "📺", "控制台模式", null).value(fx);
        Ui.Setting s = new Ui.Setting(a, "📺", "控制台模式", v -> {
            String[] labels = {"默认（" + (global(a) < 0 ? "此游戏：" + SHORT[ownMode(a, id)] /* ownMode */ : "设置： " + SHORT[global(a)]) + ")", NAMES[0], NAMES[1]};
            new dev.peanuts.ui.Sheet(a).setTitle("Console mode \u00b7 " + g.name).setSingleChoiceItems(labels, own(a, id) ? mode(a, id) + 1 : 0, (x, w) -> {
                set(a, id, w == 0 ? null : w - 1);
                x.dismiss();
                done.run();
            }).setNegativeButton("取消", null).show();
        }).value(SHORT[mode(a, id)] + (own(a, id) ? "" : " （默认）")).chevron(a);
        String n = note(id);
        return s.note((n != null ? n + " " : "游戏绘制画面的尺寸，与 Switch 上相同。「掌机」还会开启游戏的触摸屏。 ") + "从下次启动开始；游戏运行时，其游戏内面板会立即更改。");
    }

    /** Settings › Performance and picture */
    static Ui.Setting defaultRow(MainActivity a) {
        Ui.Setting[] s = new Ui.Setting[1];
        s[0] = new Ui.Setting(a, "📺", "控制台模式", v -> new dev.peanuts.ui.Sheet(a).setTitle("控制台模式")
                .setSingleChoiceItems(new String[] {"每个游戏自己的", NAMES[0], NAMES[1]}, global(a) + 1, (d, w) -> {
                    global(a, w - 1);
                    s[0].value(globalLabel(a));
                    d.dismiss();
                }).setNegativeButton("取消", null).show()).chevron(a);
        return s[0].value(globalLabel(a));
    }
}
