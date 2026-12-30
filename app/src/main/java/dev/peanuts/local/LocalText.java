package dev.peanuts.local;

/**
 * Peanuts Local's texts (CONTRACT C8, DESIGN 6, the canvas boards P1 to P10, T3 and T4), in one place for the Play together sheet, its pages, the rooms list and
 * the in-game Players tab. Where the shown words differ from the reach sentence's, the shown ones are used. Plain Java: LocalTextJvmTest.
 */
public final class LocalText {
    private LocalText() {}

    public static final String PLAY_TOGETHER = "一起游玩";
    /** The game page's tile (GamePage), after the game's areas, and what the bottom screen says about it */
    public static final String TILE = "Peanuts Local", TILE_LINE = "在此 Wi-Fi 上一起游玩",
            TILE_TEXT = "与同一 Wi-Fi 上的其他人一起玩此游戏。用开始启动它并使用游戏自带的本地游玩，或在此创建或加入房间。 "
                    + "每台设备用自己的存档玩各自的副本。";
    public static final String HOST = "创建房间", HOST_LINE = "同一 Wi-Fi 上的其他人会加入你";
    public static final String JOIN = "加入房间";
    public static final String START = "开始游戏";
    public static final String IN_GAME = "在游戏中，打开其本地游玩。其他所有人从各自设备上的 Peanuts 加入。";
    public static final String NO_ROOMS = "此 Wi-Fi 上还没有房间";
    public static final String HOTSPOT = "有些 Wi-Fi 网络会把设备隔开，通常是访客网络和公共网络。手机热点可行：一名玩家打开它，然后 "
            + "其他所有人都会连接到它。";
    public static final String REACH = "两台设备需要连接同一个 Wi-Fi。有些 Wi-Fi 网络会隔离设备，常见于访客网络。手机热点也可以正常工作。";
    public static final String UNREACHABLE = "无法连接到房间。 " + REACH;
    public static final String FULL = "房间已满（8 名玩家）。";
    public static final String REMOVED = "已被主机移除。";

    /** A room of the list that cannot be reached: "Couldn't reach Lena's room" (C3) */
    public static String unreachable(String hostName) { return "无法连接 " + room(hostName); }

    /** "Lena's room" */
    public static String room(String hostName) { return hostName + "的房间"; }

    // ---- P1: the sheet ----

    /** Under the sheet's title: "Mario Kart 8 Deluxe, on this Wi-Fi" */
    public static String where(String game) { return game + "，在此 Wi-Fi 上"; }

    public static final String READY_NOTE = "每台设备都需要备好游戏和自己的存档。通过互联网游玩稍后支持。";
    public static final String LINK_PLAY = "从此处启动的游戏，Link Play 始终保持关闭。";

    /** Under the sheet's rows: Play alone is enough (a ready start, LocalGame); not said while Link Play is set, which then keeps the start */
    public static final String PLAY_ALONE = "或直接按开始，然后在游戏中创建或加入房间。";
    public static final String CLOSE = "关闭", BACK = "返回", TRY_AGAIN = "重试";

    /** The Join row's line: this title's rooms on the network (RoomBrowser.nearby), null for none */
    public static String nearby(int rooms) { return rooms <= 0 ? null : rooms == 1 ? "附近有 1 个房间" : rooms + " 附近的房间"; }

    // ---- P2 and T4: Host a room ----

    public static final String ROOM_CODE = "房间代码";
    public static final String CODE_LINE = "其他人在「加入房间」中选择你的房间，或输入此代码。仅限同一 Wi-Fi。";
    public static final String CODE_LINE_WIDE = "其他人在「加入房间」中选择你的房间，或输入此代码。";
    public static final String YOUR_NAME = "你的名字", CHANGE = "更改", RENAME = "重命名";
    public static final String GAME_VERSION = "游戏版本", MODS = "模组", PLAYERS = "玩家", UP_TO = "最多 8";
    public static final String SAME_NEEDED = "其他人需要相同的游戏版本和相同的模组。";
    public static final String READY_TO_HOST = "已就绪，可主持";
    public static final String KEEP_ON = "其他人在游玩时保持屏幕常亮。此游戏停止时，所有人的房间都会结束。";

    /** "Address " and the host's LAN address (small, under the code) */
    public static String address(String host) { return "地址 " + host; }

    /** The mods and cheats on for a start: "None on", "2 on" */
    public static String modsOn(int n) { return n <= 0 ? "上没有" : n + " 于"; }

    /**
     * How a game names its local play, for the steps: {its short name, the mode, where the player's name shows}, e.g. {"Mario Kart", "Wireless Play",
     * "race"} (LdnGames.play); null: the general words
     */
    private static String mode(String[] play) { return play == null ? "其本地游玩" : play[1]; }

    /** "In Mario Kart, open Wireless Play"; "In the game, open its local play" */
    private static String open(String[] play) { return play == null ? "在游戏中，打开其本地游玩" : "In " + play[0] + "，打开 " + play[1]; }

    /** P2: what the host does after Start game */
    public static String hostSteps(String[] play) {
        return "游戏启动后，打开它的本地联机。" + (play == null ? "" : " In " + play[0] + ": " + play[1] + ".")
                + " 游戏运行期间房间保持开放。如果此屏幕关闭，所有人都会离开房间。";
    }

    /** T4: the same beside the code on a wide screen */
    public static String hostNow(String[] play) {
        return "游戏启动后，打开 " + mode(play) + " 并创建一个房间。游戏一运行，玩家就能在 Peanuts 中看到它。";
    }

    // ---- P3, P4 and T3: Join a room ----

    public static final String JOIN_SUB = "此 Wi-Fi 上的房间";
    public static final String OTHER_GAMES = "其他游戏";
    public static final String LOOKING = "正在查找更多房间";
    public static final String CODE_FIELD = "房间码或地址";
    public static final String CODE_HINT = "主机在游戏快捷菜单的「玩家」下以及「主持房间」下看到该代码。";
    public static final String JOIN_BUTTON = "Join", CODE_BUTTON = "用代码或地址加入", CODE_SHORT = "Code";
    public static final String NOT_OPEN = "房间尚未开放";

    /** Under "No rooms on this Wi-Fi yet" */
    public static String empty(String game) { return "当有人主持时 " + game + " 连到同一个 Wi-Fi 时，他们的房间会显示在这里。"; }

    /** A room's players: "2 of 8 players"; "Room not open yet" while the host's game has not opened it */
    public static String players(int count, int max) { return max <= 0 ? NOT_OPEN : count + " of " + max + " players"; }

    /** The list's state for another version: "Other version: 4.0.0. Yours: 4.0.1" when both are known and differ, else "Other version" */
    public static String otherVersion(String theirs, String ours) {
        return theirs != null && ours != null && !theirs.equals(ours) ? "其他版本： " + theirs + ". 你的： " + ours : "其他版本";
    }

    /** Why a room of the list cannot be joined, for its tap (P6): what stands in the way, and what to do */
    public static final class Why {
        public final String title, text;
        public final boolean again;   // a failed reach: Try again
        Why(String title, String text, boolean again) { this.title = title; this.text = text; this.again = again; }
    }

    /**
     * The explanation of a room's state. compat: RoomCompat's; host: the host's name; game: the room's game by name (null when not known); inLibrary and
     * built: that game here; theirs and ours: the display versions (null when not known); count and max: its players; newer: the room speaks a newer
     * protocol. Null when nothing stands in the way
     */
    public static Why why(RoomCompat compat, String host, String game, boolean inLibrary, boolean built, String theirs, String ours, int count, int max,
                          boolean newer) {
        String room = room(host), what = game != null ? game : "该游戏";
        switch (compat) {
            case OTHER_PROTOCOL:
                return newer ? new Why(room + " 需要更新版本的 Peanuts", "请在此设备上更新 Peanuts，然后加入。", false)
                        : new Why(room + " 运行的是旧版 Peanuts", "主机需要先更新 Peanuts。", false);
            case OTHER_GAME:
                if (!inLibrary) return new Why(game != null ? game + " 不在你的游戏中" : room + " 玩你没有的游戏",
                        "房间里的每个人都需要该游戏。将它添加到你的游戏并构建，然后加入。", false);
                if (!built) return notBuilt(room, what);
                return new Why(room + " plays " + what, "Open " + what + "的「一起玩」来加入这个房间。", false);
            case NOT_BUILT:
                return notBuilt(room, what);
            case OTHER_VERSION: {
                boolean both = theirs != null && ours != null && !theirs.equals(ours);
                return new Why(both ? room + " 玩版本 " + theirs : room + " 玩另一个版本",
                        (both ? "你的是 " + ours + ". " : "") + "房间里的每个人都需要相同版本的游戏。在两台设备上导入相同的更新， "
                                + "然后重新构建。", false);
            }
            case OTHER_MODS:
                return new Why(room + " 还开启了其他模组", "房间里的每个人都需要相同的模组和金手指。开启与主机相同的项，或将它们 "
                        + "在两台设备上都已关闭。", false);
            default:
                return max > 0 && count >= max ? new Why(room + " 已满", count + " of " + max + " 名玩家。有人离开后，房间会重新显示为开放。",
                        false) : null;
        }
    }

    private static Why notBuilt(String room, String game) {
        return new Why("构建 " + game + " first", room + " plays " + game + ". 在其游戏页面构建它，然后加入。", false);
    }

    /** A room the probe could not reach (P6's join failed): Try again */
    public static Why unreached(String host) { return new Why(host == null ? "无法连接到房间" : unreachable(host), REACH, true); }

    // ---- P7 and T3: a room ----

    public static final String SAME_GAME = "相同游戏", READY = "就绪", SAME_VERSION = "相同版本", SAME_MODS = "相同模组";
    public static final String REACHED = "已到达房间", JUST_NOW = "刚刚";

    /** In place of "Room reached" for a room the host's game has not opened: nothing answers there yet, and the start does not wait for it */
    public static String notOpen(String[] play, String host) {
        return host + " 尚未在以下位置创建房间： " + (play == null ? "游戏的本地游玩" : play[1]) + " 尚未完成。你可以现在开始：它会显示在你的 "
                + "游戏，一旦 " + host + " 有。";
    }
    public static final String START_AND_JOIN = "开始游戏并加入";
    public static final String CHECKED_AT_JOIN = "游戏会在你加入时检查版本和模组。";
    public static final String HERE = "在此开始游戏。";

    /** A room joined by its code, before the list knows it: "Room C1CH2" */
    public static String codeRoom(String code) { return "Room " + code; }

    /** P7's second and third steps; host: the host's name (null: a room joined by its code); me: the player's name */
    public static String[] joinSteps(String[] play, String host, String me) {
        String where = play == null ? "game" : play[2];
        return new String[] {
            HERE,
            open(play) + " 并查找房间。",
            "Pick " + (host == null ? "主机" : host) + "的会话。你的名字在 " + where + " is " + me + "."};
    }

    /** T3: the same in one sentence beside the list */
    public static String joinNow(String[] play, String host) {
        return "游戏启动后，打开 " + mode(play) + " 并选择 " + (host == null ? "主机" : host) + "的会话。";
    }

    // ---- The quick menu's Players tab before a room, in a run started without choosing (LocalGame) ----

    /** The start's toast while it reads the mods' files (the first start after a mod changed): local play compares them between the devices */
    public static final String CHECKING_MODS = "正在检查此游戏用于本地游玩的模组";

    /** The card on top: ready, nothing to choose first; the game's own local play makes the room or finds one */
    public static final String READY_TITLE = "已就绪，可本地游玩", READY_LINE = "在游戏的本地联机中创建或加入房间。";
    public static final String NO_WIFI_TITLE_SHORT = "无 Wi-Fi";
    public static final String ROOMS_NEARBY = "附近的房间";
    public static final String CODE_SUB = "列表未显示的房间";
    public static final String SAME_WIFI = "每个人都需要连接同一 Wi-Fi。如果房间没有显示，手机热点也可以。";

    /** A room's mark in the list: it shows up in the game (Open), or why not */
    public static final String MARK_OPEN = "打开", MARK_FULL = "满员", MARK_NOT_OPEN = "未开放";

    /** The mark of a room this device cannot join (RoomCompat other than OK) */
    public static String mark(RoomCompat k) {
        switch (k) {
            case OTHER_MODS: return "其他模组";
            case OTHER_VERSION: return "其他版本";
            case OTHER_PROTOCOL: return "其他 Peanuts";
            case OTHER_GAME: return "其他游戏";
            case NOT_BUILT: return "先构建";
            default: return null;
        }
    }

    /** A room typed as its code or address: the game's room list shows it from now on */
    public static String codeAdded(String code) { return codeRoom(code) + " 已添加。游戏查找房间时它就会出现。"; }

    /** The host's room code in the tab: what it is for */
    public static final String CODE_FOR = "你的房间代码。其他人在“加入房间”中输入它。";

    // ---- P10: Play without Wi-Fi ----

    public static final String NO_WIFI_TITLE = "无 Wi-Fi 游玩";
    public static final String NO_WIFI_INTRO = "在火车上或朋友家：一台手机开启热点，其他手机连接它。不使用互联网。";
    public static final String[][] NO_WIFI_STEPS = {
        {"一名玩家开启热点", "Android 设置、网络、热点。移动数据可以保持关闭。"},
        {"其他所有人都会连接到它", "和任何 Wi-Fi 一样，使用其名称和密码。"},
        {"任何人都可以创建房间", "热点手机或任何其他设备。如果房间未显示，请输入其代码。"}};
    public static final String NO_WIFI_NOTE = "热点更耗电。如果主机的手机同时也是热点，长时间游玩请插上电源。";
}
