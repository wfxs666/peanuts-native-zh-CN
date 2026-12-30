package dev.peanuts.mods;

import java.util.Locale;

/**
 * Why a cheat does not run on a build its file has no code for (MncfBuild's reasons: Mistel's spec, Appendix B, and Peanuts' own runtime: and own-only), in
 * the player's words for the page and the in-game tab: what stops it here, in a sentence, without the format's terms (UI-RULES.md 5). The reason itself goes to
 * the log. No Android classes: CheatLoaderJvmTest reads them.
 */
public final class MncfWords {
    private MncfWords() {}

    /** The reason a player keeps a cheat to the version its file is for (CheatSources.ownOnly); "own-only:&lt;that version&gt;" names it */
    public static final String OWN_ONLY = "own-only";

    /** Why a cheat does not run here */
    public static String reason(String reason) {
        String r = reason == null ? "" : reason, token = r.contains(":") ? r.substring(0, r.indexOf(':')) : r, detail = r.contains(":") ? r.substring(r.indexOf(':') + 1) : "";
        switch (token) {
            case OWN_ONLY: return "你将其保持在它原本对应的版本" + (detail.isEmpty() ? "" : ", " + detail) + ".";
            case "pattern-not-found": return "在游戏的此版本中未找到它的位置。";
            case "pattern-ambiguous": return "在游戏的此版本中，它的位置被找到不止一次，因此无法确定是哪一个。";
            case "expect-mismatch": return "其他代码在此版本游戏中的对应位置，并非其制作时所针对的代码。";
            case "build-unknown": return "它只为其文件所属的版本制作：在其他版本中无法再找到其位置。";
            case "outside": return "它的位置在游戏之外。";
            case "module-unknown": return "它更改了此版本中不存在的一部分游戏内容。";
            case "region-unknown": return "它写入了 Peanuts 不认识的游戏内存的一部分。";
            case "invalid": return "它不执行任何操作：它没有要进行的更改。";
            case "runtime": return runtime(detail);
            default: return "它无法在此版本的游戏里运行。";
        }
    }

    /** The runtime's reasons: runtime:rewritten (section 11.3), and Peanuts' own (MncfBuild.runtimeReason) */
    static String runtime(String why) {
        switch (why.toLowerCase(Locale.ROOT)) {
            case "rewritten": return "Peanuts 在构建时重写了游戏代码中的这个位置，因此此作弊无法更改它。";
            case "module": return "它更改了游戏主代码以外的部分，Peanuts 目前还无法做到。";
            case "region": return "它写入了 Peanuts 目前还无法访问的游戏内存区域。";
            case "address": return "它写入了一个固定地址，而 Switch 没有这个地址。";
            case "too-long": return "它的代码超出了 Peanuts 目前能运行的长度。";
            default: return "它无法在此版本的游戏里运行。";
        }
    }
}
