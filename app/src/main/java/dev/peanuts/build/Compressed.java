package dev.peanuts.build;

import java.io.File;
import java.util.Locale;

/**
 * Compressed game files, .nsz and .xcz (issue #149): what the build says about them. The importer (engine/peanuts/import, nx_ncz.c) does the work: it unpacks a
 * solid file into a temporary file beside the .nup and checks every compressed NCA against its SHA-256 before it writes, reporting those as the steps
 * "unpack/&lt;file&gt;" and "check/&lt;file&gt;" ahead of the writer's own. Plain Java (JVM-tested: tests/test_compressed.py).
 */
public final class Compressed {
    private Compressed() {}

    /** An .nsz or .xcz file: imported like an .nsp or .xci, rebuilt and checked on the way */
    public static boolean is(File f) {
        if (f == null) return false;
        String n = f.getName().toLowerCase(Locale.ROOT);
        return n.endsWith(".nsz") || n.endsWith(".xcz");
    }

    /** The type in the game sheet's words: "NSZ", "XCZ", "XCI", or "" for an NSP */
    public static String kind(File f) {
        String n = f == null ? "" : f.getName().toLowerCase(Locale.ROOT);
        return n.endsWith(".nsz") ? "NSZ" : n.endsWith(".xcz") ? "XCZ" : n.endsWith(".xci") ? "XCI" : "";
    }

    static boolean prep(String step) { return step != null && (step.startsWith("unpack/") || step.startsWith("check/")); }

    /**
     * The card's detail for an importer step: "Unpacking Game.nsz: 37 %", "Checking Game.xcz: 12 %", "Reading the game files" (probe), else "Importing the game
     * files: 25 %". The writer's own steps (base/romfs, update/&lt;v&gt;/exefs, addon/&lt;id&gt;/romfs, toc) take turns as it writes, so they share one sentence
     */
    public static String stepText(String step, long done, long total) {
        String pct = total > 0 ? String.format(Locale.ROOT, ": %d %%", Math.min(100, done * 100 / total)) : "";
        if (step != null && step.startsWith("unpack/")) return "Unpacking " + step.substring(7) + pct;
        if (step != null && step.startsWith("check/")) return "正在检查 " + step.substring(6) + pct;
        if ("probe".equals(step)) return "正在读取游戏文件" + pct;
        return "正在导入游戏文件" + pct;
    }

    /**
     * Where the import is on the bar (0 to end - 1): unpacking and checking first, in proportion to their bytes against the .nup's (nupBytes, the probe's
     * size; 0 unknown: they then take a third), then the writer. The writer's own done/total count only its bytes, so the two parts never meet in the middle.
     */
    public static int percent(String step, long done, long total, long prepBytes, long nupBytes, int end) {
        int last = end - 1;
        int share = prepBytes <= 0 ? 0 : nupBytes <= 0 ? last / 3 : (int) Math.min(last - 1, Math.max(1, last * prepBytes / (prepBytes + nupBytes)));
        long frac = total > 0 ? Math.max(0, Math.min(total, done)) : 0, of = Math.max(1, total);
        if (prep(step)) return (int) (share * frac / of);
        if ("probe".equals(step)) return 0;   // before anything: the bar starts at its start
        if (total <= 0) return share;
        return share + (int) ((last - share) * frac / of);
    }

    /** What the importer's messages about a game file whose bytes do not match its own checksums say after the file and its part (nx_verify.c, nximport.c) */
    static final String DAMAGED = " 已损坏： ";

    /**
     * An importer error about a compressed file, or about a game file that was cut off, is damaged or is no dump at all, in a player's words (what did not finish, that nothing
     * changed when unchanged, what to do), or null when it is not one. The importer's own message goes to the log as it is.
     */
    public static String failure(String message, String name, boolean unchanged) {
        if (message == null) return null;
        String m = message.toLowerCase(Locale.ROOT), file = fileIn(message);
        String game = name == null || name.isEmpty() ? "游戏" : name, same = unchanged ? " 未更改任何内容。" : "";
        // any game file shorter than the contents its own table lists (nx_nca.c): Retry cannot help, a new copy does (issues #488, #674)
        if (m.contains("超出其文件范围"))
            return fileIn(message, "一个游戏文件") + " 被截断，因此 " + game + " 未被导入。" + same
                    + " 文件比其自身内容所声明的更短，说明没有完整复制或下载。请重新复制该文件，然后重新构建游戏。";
        // #1524: a file that does not begin as a dump does (nx_nca.c: no PFS0, XCI or NCA header, "<path>: not an NSP, XCI or NCA"): the same file
        // stops the same way at every Retry, and the card said only "Tap Retry". The importer names the file by its path; the card by its name
        if (m.contains("：不是 nsp、xci 或 nca")) {
            return fileIn(message, "一个游戏文件") + " 不是应用可读取的游戏转储，因此 " + game + " 未被导入。" + same
                    + " It does not begin as an NSP, XCI or NCA file does: it may be another kind of file with a game's name, or a download that has not finished."
                    + " Copy the file from your own dump again, then build the game again.";
        }
        // #1662, #2559, #2682: an NCA with a rights id whose ticket the file does not have (nx_nca.c, nx_direct.c): the same file stops the same way at
        // every Retry, and only a dump with its ticket helps. A personalized one is the console's own, which no other device can use
        if (m.contains("personalized"))
            return fileIn(message, "一个游戏文件") + " 的 ticket 只能用于制作它的主机，因此 " + game + " 未被导入。" + same
                    + " 使用通用 ticket 从你的主机重新转储该文件，然后重新构建游戏。";
        if (m.contains("no ticket for its rights id"))
            return fileIn(message, "一个游戏文件") + " 中没有 ticket，因此 " + game + " 未被导入。" + same
                    + " The app needs the ticket to read the game's data, and it was left out when the file was made. Dump that file again from your console with its"
                    + " ticket, then build the game again.";
        boolean compressed = m.contains(".ncz") || m.contains(".nsz") || m.contains(".xcz") || m.contains("compressed");
        // an uncompressed game file whose bytes do not match the checksums its own hash layers hold ("<file>: the update v<n> is damaged: <why>", issue #561):
        // the same file stops the same way at every Retry
        if (!compressed && m.contains(DAMAGED))
            return fileIn(message, "一个游戏文件") + " 已损坏，因此 " + game + " 未被导入。" + same
                    + " Its contents do not match the checksums inside it, so it changed when it was copied or downloaded. Copy the file again, or dump it again from"
                    + " your console, then build the game again.";
        // #1697, #1745, #1750: a title's meta NCA that does not read as an NCA, which the importer tells apart by the file's other NCAs (nx_nca.c
        // meta_not_nca). The card said "Tap Retry", which never helps; one whose keys read none of the file's NCAs is Compressed.keys'
        if (m.contains("无法读取为 nca") && m.contains("使用相同密钥读取的其他 nca"))
            return fileIn(message, "一个游戏文件") + " 已损坏，因此 " + game + " 未被导入。" + same + " One part of it does not read as game data, while its"
                    + " other parts read with your keys, so your keys are fine. It likely changed when it was copied or downloaded. Copy the file again, or dump it again"
                    + " from your console, then build the game again.";
        if (m.contains("无法读取为 nca") && m.contains("头部未加密"))
            return fileIn(message, "一个游戏文件") + " 在转储之后被某个工具改动过，因此 " + game + " 未被导入。" + same + " Its parts are stored"
                    + " decrypted, and the app reads game files only as the console dumps them. Dump the game again from your console, then build the game again.";
        if (!compressed) return null;
        if (m.contains("keys inside"))
            return file + " 与你的密钥不匹配，因此 " + game + " 未被导入。" + same + " 请用你自己的转储重新压缩游戏，或从未压缩的文件构建。";
        if (m.contains("zstd window") || m.contains("ncz layout") || m.contains("block layout") || m.contains("个块，多于"))
            return file + " 使用了应用无法读取的压缩设置，因此 " + game + " 未被导入。" + same + " 请用 nsz 的默认设置重新压缩，或从未压缩的文件构建。";
        if (m.contains("checksum") || m.contains("cut off") || m.contains("damaged") || m.contains("无法解压") || m.contains("不是压缩的 nca"))
            return file + " 已损坏或不完整，因此 " + game + " 未被导入。" + same + " 请重新复制或压缩该文件，或从未压缩的文件构建。";
        return null;
    }

    /**
     * An importer error about a game file the player's prod.keys cannot open ("&lt;file&gt;: &lt;nca&gt;: prod.keys has no key_area_key_application_0c", issue #1427) in a
     * player's words, or null when it is not one. The same keys stop the same way at every Retry: new keys mend it, then Retry
     */
    public static String keys(String message, String name, boolean unchanged) {
        if (message == null) return null;
        // #1697, #1745, #1750: no NCA of the file reads with the keys' header key (nx_nca.c meta_not_nca): the keys, or a file that is no dump.
        // A player whose keys build other games has the second; new keys mend the first, then Retry
        if (message.contains("(wrong header key, or not a dump?)")) {
            String game = name == null || name.isEmpty() ? "游戏" : name;
            return fileIn(message, "一个游戏文件") + " 无法用你的密钥打开，因此 " + game + " 未被导入。" + (unchanged ? " 未更改任何内容。" : "")
                    + " None of its parts read with your keys. If those keys build your other games, the file is not a dump the app can"
                    + " read, so dump the game again from your console. If no game builds, dump the keys again from your console, pick them in Settings › Console ›"
                    + " Keys, then tap Retry.";
        }
        int k = message.indexOf("prod.keys 中没有 ");
        if (k < 0) return null;
        String key = message.substring(k + 17).split("[\\s(]", 2)[0], game = name == null || name.isEmpty() ? "游戏" : name;
        return fileIn(message, "一个游戏文件") + " 需要 prod.keys 中没有的密钥（" + key + "），因此未导入游戏。 " + game + " 未被导入。" + (unchanged ? " 未更改任何内容。" : "")
                + " Your keys come from an older firmware than this file needs. Dump the keys again from your console after updating it, pick them in Settings › Console › Keys,"
                + " then tap Retry.";
    }

    /**
     * The importer's "the update v262144 that was picked is not in the game's files" in a player's words, or null when it is another message (GitHub issue #2816).
     * No Retry mends it: the picked file holds another title's update (another region's), or was replaced since it was picked
     */
    public static String notItsUpdate(String message, String name, boolean unchanged) {
        if (message == null || !message.contains("that was picked is not in the game's files")) return null;
        String game = name == null || name.isEmpty() ? "游戏" : name;
        return "为以下游戏选定的更新： " + game + " 不是此游戏的更新，因此 " + game + " 未被导入。" + (unchanged ? " 未更改任何内容。" : "")
                + " Its file may hold the update of another region or edition, which has another title ID, or it was replaced since. On the game's page, tap Update and pick"
                + " this game's own update, or No update, then build again.";
    }

    /** The file an importer message names first (its messages start "<file name>: " or "<file name> is"), else "The compressed game file" */
    static String fileIn(String message) { return fileIn(message, "压缩后的游戏文件"); }

    /** The same, with another name for a file it cannot name. "<nca> in <path>: ..." (nximport.c) names the file by its path: its own name is taken */
    static String fileIn(String message, String otherwise) {
        int c = message.indexOf(": "), s = message.indexOf(" is ");
        int end = c < 0 ? s : s < 0 ? c : Math.min(c, s);
        String f = end > 0 ? message.substring(0, end).trim() : "";
        f = f.substring(Math.max(f.lastIndexOf('/'), f.lastIndexOf('\\')) + 1);
        String l = f.toLowerCase(Locale.ROOT);
        return l.endsWith(".nsz") || l.endsWith(".xcz") || l.endsWith(".nsp") || l.endsWith(".xci") ? f : otherwise;
    }
}
