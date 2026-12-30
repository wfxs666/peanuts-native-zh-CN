package dev.peanuts.online;

/**
 * Every word Peanuts shows about online play on Nextendo Network, in one place (as LocalText is Peanuts Local's): Settings › Users' Online account row, the
 * question after Add a user, Nextendo's notice, the sign-in's page and its failure. The UI text rules hold for all of it (NextendoTextJvmTest): no dash or
 * separator glyph between values, no exclamation mark, no emoji, player words only. Plain Java.
 */
public final class NextendoText {
    private NextendoText() {}

    // ---- Settings › Users: the chosen user's Online account row ----
    public static final String ROW = "在线账号";
    public static final String NOT_CONNECTED = "Nextendo，未连接。用于游戏自身的在线模式。";
    public static final String PEANUTS_ONLINE = "Peanuts Online", NOT_CONNECTED_SHORT = "Nextendo，未连接";   // a phone: the user's Peanuts Online button
    public static final String NO_APPLICATION = "此版本的 Peanuts 无法登录 Nextendo。";
    public static final String CONNECT = "连接", DISCONNECT = "断开连接", SIGN_IN_AGAIN = "重新登录";
    /** While the browser has the sign-in: the player's own way out of it */
    public static final String CANCEL = "取消", CANCEL_SPOKEN = "取消登录";

    /** The row's line for a connected account: its Nextendo name (blank while not known yet) */
    public static String connected(String username) { return username == null || username.isEmpty() ? "Nextendo，已连接" : "Nextendo, " + username; }

    /** The row's line when the sign-in ran out (Nextendo.expired) */
    public static String expired(String username) { return connected(username) + "。登录已过期。"; }

    /** The row's second line for a refusal Nextendo gave the account or this application (Nextendo.refused); null for none */
    /** The button that opens nextendo.network (an account matter Peanuts cannot fix) */
    public static final String NEXTENDO = "打开 nextendo.network";

    /** Whether the player fixes Nextendo's refusal on nextendo.network (the account page's NEXTENDO button) */
    public static boolean fixedOnNextendo(OnlineStatus.Reason r) {
        return r == OnlineStatus.Reason.APP_BLOCKED || r == OnlineStatus.Reason.EMAIL_NOT_VERIFIED || r == OnlineStatus.Reason.DISCORD_NOT_LINKED
                || r == OnlineStatus.Reason.ACCOUNT_SUSPENDED || r == OnlineStatus.Reason.ACCOUNT_REFUSED;
    }

    public static String refused(OnlineStatus.Reason r) {
        if (r == null) return null;
        switch (r) {
            case APP_SUSPENDED: return "Nextendo 暂时拒绝了这个版本的 Peanuts。";
            case APP_BLOCKED: return "此 Nextendo 账户已屏蔽 Peanuts。请在 nextendo.network 上该账户的应用中重新允许。";
            case EMAIL_NOT_VERIFIED: return "Nextendo 需要已确认的电子邮件地址。请在 nextendo.network 上确认。";
            case DISCORD_NOT_LINKED: return "Nextendo 需要已关联的 Discord 账号。请在 nextendo.network 上关联。";
            case ACCOUNT_SUSPENDED: return "Nextendo 已暂停此账号。nextendo.network 有更多说明。";
            case ACCOUNT_CLOSED: return "此 Nextendo 账户已关闭。请连接另一个账户。";
            case ACCOUNT_UNKNOWN: return "Nextendo 已不认识此账号。请重新登录。";
            case ONLINE_ELSEWHERE: return "此 Nextendo 账户当前正在另一台设备上在线游玩。在此设备上，要等那局游戏结束几分钟后才能使用。";
            case ACCOUNT_REFUSED: return "Nextendo 目前阻止此账号进行在线游玩。nextendo.network 说明了原因。";
            default: return null;
        }
    }

    /** The connected row opens the account's page */
    public static final String OPEN_ACCOUNT = "打开该账户的页面";

    // ---- The account's page (Settings › Users › a connected user's Online account) ----
    public static String accountOf(String name) { return "Nextendo 账号，属于 " + name; }
    public static final String READY_STATE = "已就绪，可在线游玩", STATE_HELD = "被 Nextendo 阻止", FLAG_NONE_SHORT = "还没有";
    public static final String ACCOUNT = "账号", NEXTENDO_NAME = "Nextendo 名称", FRIEND_CODE = "好友码";
    public static final String ONLINE_PLAY = "在线游玩", GAMES = "支持在线游玩的游戏", GAMES_NONE = "库中没有";
    public static final String FRIENDS_AND_ACTIVITY = "好友与动态", FRIENDS = "好友", SHOW_PLAYING = "向好友展示我在玩什么", PLAY_HISTORY = "游玩记录";
    public static final String CHANGE_FLAG = "更换旗帜", PHONE_OWN = "使用手机自带的";
    public static String flagHelp(String name) { return "显示在旁边： " + name + "在在线对局中的名称。可以选择任意国家，或保留手机自身的。"; }
    public static String onNextendoLine(String account) { return (account == null || account.isEmpty() ? "已连接" : account) + " 在 Nextendo 上"; }
    public static String disconnectTitle(String account, String name) { return "断开连接 " + (account == null || account.isEmpty() ? "Nextendo" : account) + " from " + name + "?"; }
    public static String disconnectText(String name, boolean shared) {
        return shared ? "登录已从此设备移除。此处的另一位用户使用同一 Nextendo 账号游玩，因此在 Nextendo 仍保持登录。 "
                        + name + " 在重新连接之前一直离线运行。"
                      : "登录已从此设备移除，并在 Nextendo 结束。 " + name + " 在重新连接之前一直离线运行。Nextendo 账号本身保持不变。";
    }

    /** TalkBack: the row in one sentence */
    public static String rowSpoken(String line, String action) { return ROW + ". " + line + (action == null ? "" : ". " + action); }

    // ---- After Add a user, once ----
    public static String askTitle(String name) { return "以 " + name + "?"; }
    public static String askText(String name) {
        return "连接 " + name + "的 Nextendo 账号来玩各游戏自己的在线模式，比如全球比赛。登录会在浏览器中打开。";
    }
    public static final String ASK_SMALL = "与朋友本地游玩无需账号。之后可在用户中连接。";
    public static final String LATER = "稍后";
    // ---- Friends (the account's page › Friends) ----
    public static final String FRIENDS_REQUESTS = "好友请求", FRIENDS_SENT = "等待回答", FRIENDS_BLOCKED = "已屏蔽";
    public static final String ADD_FRIEND = "添加好友", SEND_REQUEST = "发送请求", ACCEPT = "接受", DECLINE = "拒绝", UNBLOCK = "取消屏蔽";
    public static final String FAVORITE = "收藏", MAKE_FAVORITE = "设为收藏", NOT_FAVORITE = "已不再是收藏", REMOVE_FRIEND = "移除好友", BLOCK = "屏蔽";
    public static final String WANTS_TO_BE_FRIENDS = "想成为好友", WAITING_FOR_ANSWER = "尚未响应", ONLINE_NOW = "在线", OFFLINE_NOW = "离线";
    public static String playing(String game) { return game == null || game.isEmpty() ? "正在游玩" : "正在游玩 " + game; }
    public static String yourCode(String code) { return "你的好友码： " + code; }
    public static final String NO_FRIENDS = "Nextendo 上还没有好友。用对方的好友代码添加。";
    public static final String LIST_CUT = "Nextendo 发送了超过 300 条。这里显示前 300 条。";
    public static final String FRIEND_CODE_HINT = "SW-1234-5678-9012";
    public static final String FRIEND_CODE_LINE = "你好友的代码在其 Peanuts 账号页面上，或在 nextendo.network 上。";
    public static final String CODE_FORM = "好友代码有两个字母和十二位数字，例如 SW-1234-5678-9012。";
    public static String sendTitle(String code) { return "发送好友请求给： " + code + "?"; }
    public static String acceptTitle(String name) { return "接受 " + name + " 加为好友？"; }
    public static String declineTitle(String name) { return "拒绝 " + name + "的请求？"; }
    public static String unblockTitle(String name) { return "取消阻止 " + name + "?"; }
    public static String favoriteTitle(String name, boolean on) { return on ? "Make " + name + " 加入收藏？" : "移除 " + name + " 从收藏中移除？"; }
    public static String removeTitle(String name) { return "移除 " + name + " 加为好友？"; }
    public static String removeText(String name) { return name + " 在 Nextendo 上已不再是你的好友，所有游戏中都是如此。你们任一方之后都可以重新发送请求。"; }
    public static String blockTitle(String name) { return "方块 " + name + "?"; }
    public static String blockText(String name) { return "屏蔽会结束你与 " + name + " 并将它们移到「已屏蔽」。你可以在那里解除屏蔽。"; }
    public static final String NEEDS_SIGN_IN = "这需要再登录一次";
    public static final String SIGN_IN_RAN_OUT = "Nextendo 登录已过期。请重新登录以查看此内容。";
    public static final String NOT_KEPT = "Peanuts 无法保存该内容。请重试。";
    public static final String NEEDS_SIGN_IN_TEXT = "此登录早于 Peanuts 显示好友和游玩历史。请再登录一次，并在 Nextendo 页面上允许它们。";

    // ---- A new flag, on Nextendo's profile too (the profil scope) ----
    public static String profileFlagTitle(String country) { return "显示 " + country + " 也显示在你的 Nextendo 配置上？"; }
    public static final String PROFILE_FLAG_LINE = "其他玩家会在 nextendo.network 上看到你配置中的旗帜。「暂不」会保留当前显示的旗帜。";
    public static final String SHOW_ON_NEXTENDO = "在 Nextendo 上显示";
    public static String profileFlagDone(String country) { return "你的 Nextendo 配置显示 " + country + " 现在。"; }

    // ---- A game's page: the friends who play it now ----
    public static final String FRIENDS_PLAYING = "正在游玩的好友", PLAYING_NOW = "正在游玩";
    public static final String NO_FRIENDS_PLAYING = "你的好友目前没有人在玩此游戏。";

    // ---- Play history (the account's page › Play history) ----
    public static final String NO_HISTORY = "Nextendo 在此账号的游玩历史中还没有游戏。";
    /** A game's line: the hours played, then when last (lastPlayed's words, or null when Nextendo did not say) */
    public static String playedLine(long seconds, String when) {
        long h = seconds / 3600;
        String hours = h < 1 ? "不到一小时" : h == 1 ? "1 小时" : h + " hours";
        return when == null ? hours : hours + "，上次游玩 " + when;
    }
    /** When a game was last played: days ago (0 today), and the date for a week and longer (the phone's own form of it) */
    public static String lastPlayed(long days, String date) { return days <= 0 ? "today" : days == 1 ? "yesterday" : days < 7 ? days + " 天前" : "on " + date; }

    /** trouble's kinds: a list that did not load, a change the player asked for, a friend request */
    static final int TROUBLE_LIST = 0, TROUBLE_CHANGE = 1, TROUBLE_REQUEST = 2;

    /**
     * Why a friends or profile call did not go through, in the player's words: outcome is NextendoAccount.Outcome's name (this class compiles alone for its
     * test), code the answer's HTTP status, kind one of TROUBLE_LIST, TROUBLE_CHANGE, TROUBLE_REQUEST
     */
    static String trouble(String outcome, int code, int kind) {
        switch (outcome) {
            case "NETWORK": case "UNAVAILABLE": return "Nextendo 没有响应。请检查连接后重试。";
            case "WAITING": return "Nextendo 要求 Peanuts 稍等片刻。请稍后重试。";
            case "NOT_GRANTED": return NEEDS_SIGN_IN + ".";
            case "SIGNED_OUT": case "SIGN_IN_AGAIN": return "登录 Nextendo 的会话已过期。请在用户页面中重新登录。";
            case "APP_SUSPENDED": return "Nextendo 暂时拒绝了这个版本的 Peanuts。";
            default:
                if (kind == TROUBLE_REQUEST && code == 404) return "Nextendo 找不到使用此好友代码的玩家。";
                if (kind == TROUBLE_REQUEST && code == 400) return "那是你自己的好友码。";
                if (kind == TROUBLE_REQUEST && code == 409) return "好友列表最多 300 位好友，已经满了。";
                return kind == TROUBLE_LIST ? "Nextendo 没有发送列表。" : "Nextendo 未接受该更改。";
        }
    }

    /** A switch's state, as TalkBack says it */
    public static final String ON = "开", OFF = "关闭";

    // ---- Nextendo's notice, once on this device before the first sign-in (Nextendo.CONSENT in the text rules) ----
    public static final String NOTICE_TITLE = "使用 Nextendo 在线游玩";
    public static final String NOTICE_SUBTITLE = "在此设备上仅显示一次";
    public static final String[] NOTICE = {
        "在线游玩会将游戏连接到 Nextendo Network（nextendo.network），这是一个独立的社区服务。它不属于 Peanuts Native 或 Nintendo。",
        "Nextendo 会获取你的 Nextendo 账号、游戏及其版本，以及你的网络地址。",
        "在对局中，其他玩家的主机和手机会直接连接到你的设备，并看到你的名称和网络地址。",
        "只有在你于设置 › 用户 中的在线账户里开启“向好友显示我在玩的游戏”后，你在 Nextendo 上的好友才能看到你在玩哪款游戏。",
        "那里适用 Nextendo 自己的规则和隐私政策。只有经过在线游玩测试的游戏才能联机，且只能在没有模组和作弊的情况下联机。",
        "你在 nextendo.network 上登录。Peanuts 绝不会向你索取密码。",
    };
    public static final String NOT_NOW = "暂不", CONTINUE = "继续";

    // ---- After the sign-in ----
    /** The note after a sign-in that finished, over the account page it opens */
    public static String connectedNote(String name, String username) {
        return name + " 已连接到 Nextendo" + (username == null || username.isEmpty() ? "." : " as " + username + ".");
    }
    public static String flagTitle(String country) { return "你在游戏中的旗帜： " + country; }
    public static final String FLAG_NONE = "你在游戏中的旗帜：尚未设置";
    public static final String CHANGE = "更改";
    public static final String TESTED = "已测试", NOT_TESTED = "尚未测试";

    // ---- The flag picker ----
    public static final String FLAG_PICK = "你在游戏中的旗帜";
    public static String phoneFlag(String country) { return country == null ? "手机自带的" : "手机自带的（" + country + ")"; }

    // ---- When the sign-in did not finish ----
    public static String failTitle(String name) { return name + " 尚未连接"; }
    public static final String TRY_AGAIN = "重试", BACK = "返回";

    /**
     * The failure's line from Nextendo.signIn's answer (its own words go to the log; these are the player's): the browser's sign-in turned down or not
     * matching, no answer in time, signed in without a game pass (with Nextendo's reason when it gave one), another sign-in open, Nextendo's request to
     * wait, no application in this build, or no connection. Nothing changed in each case but the game pass one
     */
    public static String failLine(String why) {
        String w = why == null ? "" : why;
        if (w.equals("timeout")) return "浏览器在 5 分钟内没有响应。未做任何更改。";
        if (w.startsWith("no_game_token")) {
            String line = null;
            try { line = refused(OnlineStatus.Reason.valueOf(w.substring(w.indexOf(':') + 1))); } catch (IllegalArgumentException e) { /* no reason of Nextendo's */ }
            return line != null ? line : "已登录，但 Nextendo 尚未发放在线通行证。请稍后重试。";
        }
        if (w.equals("wait")) return "Nextendo 要求 Peanuts 稍等片刻。请在一分钟后重试。未做任何更改。";
        if (w.equals("busy")) return "另一个登录流程尚未结束。请先在浏览器中完成它。";
        if (w.equals("denied") || w.equals("mismatch") || w.equals("no_tokens")) return "登录未在浏览器中完成。未做任何更改。";
        if (w.equals("no_application")) return NO_APPLICATION;
        return "登录未完成。没有任何更改。请检查网络连接后重试。";
    }

    // ---- A game's page: Peanuts Online's tile and area (online play with Nextendo is one of its sections), and the quick menu's card ----
    public static final String SECTION = "使用 Nextendo 在线游玩";
    public static final String SWITCH = "在线游玩";
    public static final String SWITCH_LINE = "游戏自带的在线菜单通过 Nextendo 与全球玩家一起游玩。关闭：此游戏保持离线。";
    /** The tile while the page reads the game's version for the first time (the area shows a ring) */
    public static final String READING_VERSION = "正在检查游戏版本";
    public static String playingAs(String name) { return "正在游玩，身份： " + name; }
    public static String playingLine(String account) { return "Nextendo 账号 " + account + "。由谁游玩在主页选择。"; }
    public static String noAccount(String name) { return name + " 没有在线账号。"; }
    public static String version(String required, String installed) {
        if (installed == null) return "Nextendo 运行的版本是 " + required + ".";
        return "Nextendo 运行的版本是 " + required + ". " + (required.equals(installed) ? "你的是相同的。" : "你的是 " + installed + ".");
    }
    public static final String VERSION = "游戏版本";
    public static String intro(String game) { return game + "的在线模式在 Nextendo Network 上运行，可与全球玩家一起游玩。"; }

    // ---- The quick menu's Online card (Players tab) ----
    public static final String CARD_ON = "使用 Nextendo 在线";
    public static final String CARD_OFF = "本次启动的在线游玩已关闭";
    public static String cardAccount(String account) { return account == null || account.isEmpty() ? "使用你的 Nextendo 账号游玩" : "正在游玩，身份： " + account; }
    public static String cardFlag(String country) { return country == null ? "你的名字旁没有旗帜" : country + "的旗帜，显示在你的名字旁"; }
    public static final String RESTART = "重启在线";
    public static final String RESTART_LINE = "现在可以在线了。重启游戏即可上线：上次保存后的进度会丢失。";
    public static final String SIGN_IN_FIRST = "请在「设置」>「用户」中登录，然后返回并重新启动游戏。";

    /** How the running game's connection to Nextendo stands: a pill's word and one line */
    public enum Connection {
        WAITING("尚未连接", "在游戏菜单中选择「在线」即可连接。"),
        CONNECTED("已连接", "已连接到 Nextendo Network。"),
        PLAYING("正在在线游玩", "正在 Nextendo Network 上在线游玩。"),
        NO_ANSWER("无响应", "Nextendo 没有响应。请检查网络连接，然后在游戏中重试。");
        public final String pill, line;
        Connection(String pill, String line) { this.pill = pill; this.line = line; }
    }

    /**
     * The host's counters (Bridge.onlineState: "tls_ok N tls_failed N connect_failed N session 0|1"; "" without a host) as the connection: the game's online
     * play open is playing online, one finished handshake is connected
     */
    public static Connection connection(String state) {
        if (playingOnline(state)) return Connection.PLAYING;
        int ok = count(state, "tls_ok"), failed = count(state, "tls_failed") + count(state, "connect_failed");
        return ok > 0 ? Connection.CONNECTED : failed > 0 ? Connection.NO_ANSWER : Connection.WAITING;
    }

    /** Whether the game has its online play open now (the host's "session 1") */
    public static boolean playingOnline(String state) { return count(state, "session") > 0; }

    /** Whether the game is in its online play now: in its online menus (a connection to Nextendo open, "tls_open N") or in an online session */
    public static boolean onlineNow(String state) { return count(state, "tls_open") > 0 || playingOnline(state); }

    /**
     * The players the game met online (Bridge.onlinePlayers: a name a line) as plain names: control and format marks out, line breaks out, blank-looking
     * spaces as spaces, trimmed, at most 32 characters; empty and repeated ones left out, at most 12
     */
    public static java.util.List<String> players(String lines) {
        java.util.List<String> out = new java.util.ArrayList<>();
        if (lines == null) return out;
        for (String l : lines.split("\n")) {
            StringBuilder b = new StringBuilder();
            for (int i = 0; i < l.length(); ) {
                int cp = l.codePointAt(i), t = Character.getType(cp);
                i += Character.charCount(cp);
                if (t == Character.CONTROL || t == Character.FORMAT || t == Character.UNASSIGNED || t == Character.PRIVATE_USE || t == Character.SURROGATE
                        || t == Character.LINE_SEPARATOR || t == Character.PARAGRAPH_SEPARATOR) continue;
                if (t == Character.SPACE_SEPARATOR || cp == 0x115F || cp == 0x1160 || cp == 0x2800 || cp == 0x3164 || cp == 0xFFA0) b.append(' ');
                else b.appendCodePoint(cp);
            }
            String n = b.toString().trim();
            if (n.codePointCount(0, n.length()) > 32) n = n.substring(0, n.offsetByCodePoints(0, 32)).trim();
            if (!n.isEmpty() && !out.contains(n) && out.size() < 12) out.add(n);
        }
        return out;
    }
    private static int count(String state, String key) {
        if (state == null) return 0;
        String[] w = state.trim().split("\\s+");
        for (int i = 0; i + 1 < w.length; i++) if (w[i].equals(key)) try { return Math.max(0, Integer.parseInt(w[i + 1])); } catch (NumberFormatException e) { return 0; }
        return 0;
    }

    /** Whether online play can reach Nextendo now: the words for a ready state when it cannot (the Online account page, a game's page, the Players tab) */
    public enum Reach {
        OK(READY_STATE, null),
        NO_NETWORK("无网络连接", "在线游玩需要互联网连接。离线游玩仍可正常进行。"),
        NO_ANSWER("无法连接 Nextendo", "目前无法连接 Nextendo。离线游玩仍可用。");
        public final String pill, line;
        Reach(String pill, String line) { this.pill = pill; this.line = line; }
    }

    /** How long a request without an answer keeps "not reachable": a page laid again meanwhile still says it (its own request renews it), and it never sticks */
    public static final long NO_ANSWER_MS = 5 * 60_000;

    /** network: the device has one (ConnectivityManager); unansweredAt: when the last Nextendo request got no answer (0: it got one); now: the same clock */
    public static Reach reach(boolean network, long unansweredAt, long now) {
        if (!network) return Reach.NO_NETWORK;
        return unansweredAt > 0 && now >= unansweredAt && now - unansweredAt < NO_ANSWER_MS ? Reach.NO_ANSWER : Reach.OK;
    }

    /** say's mods when some are on and how many is not known (a start's own mods value) */
    public static final int SOME = Integer.MAX_VALUE;

    /** The way out of a reason: what its button does */
    public enum Way { NONE, CONNECT, SIGN_IN_AGAIN, BUILD, MODS, NEXTENDO, TURN_ON }

    /** What a game's online state says: the tile's short line, the page's one calm sentence, and its way out (a button's words, or null) */
    public static final class Say {
        public final String tile, sentence, action;
        public final Way way;
        Say(String tile, String sentence, Way way, String action) { this.tile = tile; this.sentence = sentence; this.way = way; this.action = action; }
    }

    /**
     * The state in the player's words, in the order a player fixes things (OnlineRun's): turned off for the game, Nextendo's reason (null: available), then
     * the mods. user: who plays (Settings › Users' name); account: their Nextendo name (null or blank: not known); expired: their sign-in ran out; mods: how
     * many mods and cheats are on (0: none, below 0: not known yet); required and installed: the versions (null: not known). reach: whether Nextendo can be
     * reached now; it changes only the ready state (every other reason holds without a network too)
     */
    public static Say say(Reach reach, boolean turnedOff, OnlineStatus.Reason reason, int mods, boolean expired, String user, String account, String required, String installed) {
        if (turnedOff) return new Say("此游戏已关闭", "此游戏的在线游玩已关闭。", Way.TURN_ON, "开启");
        if (reason != null && reason != OnlineStatus.Reason.AVAILABLE) switch (reason) {
            case NO_APPLICATION: return new Say("不在此版本的 Peanuts 中", NO_APPLICATION, Way.NONE, null);
            case SIGNED_OUT:
                return expired ? new Say("重新登录", user + "的 Nextendo 登录已过期。", Way.SIGN_IN_AGAIN, SIGN_IN_AGAIN)
                               : new Say("连接在线账号", noAccount(user), Way.CONNECT, CONNECT);
            case NOT_VERIFIED: return new Say("当前不在 Nextendo 上", "Nextendo 目前不为此游戏提供在线游玩。", Way.NONE, null);
            case CATALOG_UNKNOWN: return new Say("正在检查 Nextendo 的游戏列表", "Peanuts 尚未读取 Nextendo 的游戏和版本列表。连接互联网后即可读取。", Way.NONE, null);
            case NEEDS_UPDATE:
                return new Say(required == null ? "需要其他版本" : "需要版本 " + required,
                        (required == null ? "Nextendo 运行的是此游戏的另一版本。" : version(required, installed)) + " 导入更新，然后重新构建游戏。",
                        Way.BUILD, "构建");
            case BUILD_UNKNOWN: return new Say("请先构建游戏", "Peanuts 还不知道此游戏的构建。构建一次后即可在线。", Way.BUILD, "构建");
            case APP_SUSPENDED: return new Say("被 Nextendo 拒绝", refused(reason), Way.NONE, null);
            case APP_BLOCKED: return new Say("Peanuts 在 Nextendo 上已被封禁", user + "的 Nextendo 账号屏蔽了 Peanuts。请在该账号的应用列表中再次允许它。", Way.NEXTENDO, NEXTENDO);
            case EMAIL_NOT_VERIFIED: return new Say("在 Nextendo 上验证你的电子邮件", "在线游玩前，Nextendo 需要已确认的电子邮件地址。", Way.NEXTENDO, NEXTENDO);
            case DISCORD_NOT_LINKED: return new Say("Nextendo 需要关联你的 Discord", "在线游玩前，Nextendo 需要已关联的 Discord 账号。", Way.NEXTENDO, NEXTENDO);
            case ACCOUNT_SUSPENDED: return new Say("Nextendo 上的账号已被停用", "Nextendo 已暂停 " + user + "的账号。nextendo.network 有更多说明。", Way.NEXTENDO, NEXTENDO);
            case ACCOUNT_CLOSED: return new Say("Nextendo 上的账号已关闭", user + "的 Nextendo 账号已注销。请在「设置，用户」中连接另一个账号。", Way.NONE, null);
            case ACCOUNT_UNKNOWN: return new Say("重新登录", "Nextendo 不认识 " + user + "的账号了。", Way.SIGN_IN_AGAIN, SIGN_IN_AGAIN);
            case ONLINE_ELSEWHERE: return new Say("在另一台设备上在线", user + "的 Nextendo 账号目前正在别处在线游玩。在这里，那局游戏结束后几分钟就能用。", Way.NONE, null);
            case ACCOUNT_REFUSED: return new Say("被 Nextendo 阻止", "Nextendo 持有 " + user + "的账号现在从在线游玩中恢复。nextendo.network 说明了原因。", Way.NEXTENDO, NEXTENDO);
            case NO_GAME_TOKEN: return new Say("正在续期在线通行证", user + "的在线通行证需要续期。Peanuts 在联网时会自动续期，之后游戏就能在线游玩了。", Way.NONE, null);
            default: break;
        }
        if (mods > 0) return new Say("开启模组或金手指时关闭",
                "在线游玩要求游戏不带模组和金手指。" + (mods == SOME ? "" : mods == 1 ? " 1 已开启。" : " " + mods + " 已开启。"), Way.MODS, "模组与作弊");
        if (reach != Reach.OK) return new Say(reach.pill, reach.line, Way.NONE, null);
        boolean named = account != null && !account.isEmpty();
        return new Say(named ? "在线游玩，身份： " + account : "可在线游玩", "已就绪，可在线游玩" + (named ? " as " + account : "") + ".", Way.NONE, null);
    }
}
