package dev.peanuts.update;

import java.io.IOException;
import java.net.ConnectException;
import java.net.NoRouteToHostException;
import java.net.SocketException;
import java.net.SocketTimeoutException;
import java.net.UnknownHostException;
import java.util.Locale;

import javax.net.ssl.SSLException;

/**
 * Why an app update did not go on, in the player's words: what did not finish, what is left as it was, and what to do next. The raw reason is for the log
 * ({@link #detail}). Whatever it is, the installed app stays as it is. No Android classes (UpdateJvmTest).
 */
public final class Problem extends IOException {
    private static final long serialVersionUID = 1L;

    /** What the player can do about it: the page's main button */
    public enum Next {
        /** Try the same step again */ RETRY,
        /** Start the download from its beginning */ AGAIN,
        /** Get the APK from the release page in the browser */ PAGE,
        /** Android's storage settings */ STORAGE,
        /** Download although the network is metered */ ANYWAY
    }

    public enum Why {
        OFFLINE("无网络", "再次联网后，下载会从停止处继续。", Next.RETRY),
        CHECK_OFFLINE("无网络", "应用无法向 GitHub 查询较新版本。请连接后重试。", Next.RETRY),
        SLOW("GitHub 没有响应", "连接太慢或 GitHub 繁忙。下载会从停止处继续。", Next.RETRY),
        SECURE("无安全连接", "请先在浏览器中打开一个页面：该 Wi-Fi 可能需要登录。也请检查此设备的日期和时间。", Next.RETRY),
        HOST("此网络将下载重定向到了别处", "没有从那里取走任何内容。该 Wi-Fi 可能需要登录：在浏览器中打开一个页面，然后重试。", Next.RETRY),
        BUSY("GitHub 限制从此网络下载", "请稍后重试，或使用其他网络。", Next.RETRY),
        SERVER("GitHub 出现问题", "目前已下载的内容会被保留。请过几分钟再试。", Next.RETRY),
        GONE("此版本已不在了", "再次检查更新，或打开发布页面。", Next.PAGE),
        LIST("无法读取回应", "此网络可能代替 GitHub 作出了响应，例如 Wi-Fi 登录页。请在浏览器中打开一个页面，然后再次检查。", Next.RETRY),
        METERED("此网络可能产生费用", "下载内容不会丢失。连接 Wi-Fi 后继续，或立即下载。", Next.ANYWAY),
        NO_SPACE("空间不足", "释放空间后继续。", Next.STORAGE),
        NOT_WRITTEN("下载无法保存", "如果再次出现，请重启设备。", Next.RETRY),
        MISMATCH("下载已损坏", "它不是发布页列出的文件，因此已被删除且未安装。", Next.AGAIN),
        NO_CHECKSUM("无法检查此版本", "它没有列出校验和，因此应用不会安装它。请从发布页面获取。", Next.PAGE),
        TOO_BIG("此版本太大", "应用最多下载 1 GB。请从发布页面获取。", Next.PAGE),
        CANCELLED("下载已停止", "目前已下载的内容会被保留。", Next.RETRY),

        OTHER_APP("这不是 Peanuts Native", "该文件是另一个应用，因此未安装。", Next.PAGE),
        OTHER_SIGNER("由他人签名", "此文件没有此应用签名所用的密钥，因此未被安装。您的应用、游戏和存档保持原样。", Next.PAGE),
        OLDER("这不是更新的版本", "Android 不会用较旧的版本覆盖较新的版本。你的应用保持原样。", Next.PAGE),
        ANDROID("此版本无法在此运行", "它需要更新的 Android 版本或另一台设备。你的应用保持原样。", Next.PAGE),
        GAME_RUNS("有游戏正在运行", "安装会关闭应用。请在游戏中保存并关闭，然后安装。", Next.RETRY),
        BUILD_RUNS("正在构建", "安装会关闭应用。请等构建完成，或在构建中暂停，然后安装。", Next.RETRY),
        NOT_ALLOWED("尚不允许安装", "Android 只会询问一次：允许 Peanuts Native 安装应用。下载内容会保留。", Next.RETRY),
        ABORTED("未安装", "你或 Android 关闭了该询问。下载内容会保留，因此你可以随时安装。", Next.RETRY),
        BLOCKED("Android 阻止了安装", "Play Protect、其他安全应用或此设备的所有者阻止了它。下载内容已保留。", Next.PAGE),
        CONFLICT("它与已安装的应用不匹配", "你的应用、游戏和存档保持原样。不要通过卸载应用来绕过此问题：那可能会删除它们。请在发布页面报告。", Next.PAGE),
        INVALID("Android 无法读取该文件", "它未被安装。请重新下载。", Next.AGAIN),
        TIMEOUT("Android 未及时完成", "下载已保留。请重试。", Next.RETRY),
        INSTALLER("未安装", "Android 未给出原因。下载内容会保留。请重试，或先重启设备。", Next.RETRY);

        public final String title, text;
        public final Next next;
        Why(String title, String text, Next next) { this.title = title; this.text = text; this.next = next; }
    }

    public final Why why;
    /** The sentence for the player: the Why's own, with a number or a time where one is known */
    public final String text;
    /** For the log only */
    public final String detail;

    public Problem(Why why, String detail) { this(why, why.text, detail); }

    Problem(Why why, String text, String detail) {
        super(why + (detail == null || detail.isEmpty() ? "" : ": " + detail));
        this.why = why; this.text = text; this.detail = detail;
    }

    /** NO_SPACE, with how much is missing */
    static Problem space(long need, long free) {
        return new Problem(Why.NO_SPACE, "该更新需要 " + mb(need) + " 可用，且 " + mb(free) + " 有这么多。请释放 " + mb(Math.max(1 << 20, need - free)) + "，然后继续。", need + " needed, " + free + " free");
    }

    /** BUSY, with the time GitHub allows the next request ("X-RateLimit-Reset" or "Retry-After", as Unix seconds; 0 when it did not say) */
    static Problem busy(long until, long now, String detail) {
        long min = until <= 0 ? 0 : Math.max(1, (until - now + 59) / 60);
        return min == 0 || min > 24 * 60 ? new Problem(Why.BUSY, detail)
                : new Problem(Why.BUSY, "重试于 " + (min == 1 ? "一分钟" : min < 60 ? min + " minutes" : min < 90 ? "一小时" : (min + 30) / 60 + " hours") + "，或使用其他网络。", detail);
    }

    /** A network failure as a Problem; check: while asking for the list (nothing is being downloaded) */
    public static Problem of(Throwable e, boolean check) {
        if (e instanceof Problem) return (Problem) e;
        String d = e.getClass().getSimpleName() + (e.getMessage() == null ? "" : ": " + e.getMessage());
        if (e instanceof SSLException) return new Problem(Why.SECURE, d);
        if (e instanceof SocketTimeoutException) return check ? new Problem(Why.CHECK_OFFLINE, d) : new Problem(Why.SLOW, d);
        if (e instanceof UnknownHostException || e instanceof ConnectException || e instanceof NoRouteToHostException || e instanceof SocketException || e instanceof IOException && !check)
            return new Problem(check ? Why.CHECK_OFFLINE : Why.OFFLINE, d);
        if (check) return new Problem(e instanceof IOException ? Why.CHECK_OFFLINE : Why.LIST, d);
        return new Problem(Why.NOT_WRITTEN, d);
    }

    public static String mb(long bytes) { return bytes >= 1L << 30 ? String.format(Locale.US, "%.1f GB", bytes / 1073741824.0) : Math.max(1, Math.round(bytes / 1048576.0)) + " MB"; }
}
