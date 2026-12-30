package dev.peanuts.ui;

import java.util.Collections;
import java.util.HashMap;
import java.util.Map;

/**
 * What each row of a game's page does, for the bottom screen's explanation of the row the focus is on (GamePage; the game's page in areas). Keyed by the
 * row's title as upstream builds it (GameAreas has the same titles). For this game only: a value set on the page wins over Settings for this game.
 * Plain Java, no Android: tests/test_game_page.py runs GameHelpJvmTest on it.
 */
public final class GameHelp {
    private GameHelp() {}

    private static final Map<String, String> ALL;

    static {
        Map<String, String> m = new HashMap<>();
        // Graphics
        m.put("GPU 驱动", "此游戏使用的 Vulkan 驱动。在此选择的驱动仅用于此游戏；“默认”跟随设置。");
        m.put("分辨率", "游戏绘制的尺寸。越高越清晰，但更耗 GPU。下次启动生效。");
        m.put("窗口", "游戏窗口的大小，与 3D 场景分开设置。供测试者使用。");
        m.put("3D 场景", "游戏 3D 场景在其窗口中的大小。菜单和文字保持清晰。下次启动生效。");
        m.put("控制台模式", "底座模式如同电视，最高 1080p。掌机模式如同 Switch 自身屏幕，更轻量，并启用其触摸屏。");
        m.put("分辨率缩放", "以游戏请求尺寸的倍数绘制画面。高于 1x 更锐利也更耗性能，低于 1x 更轻量。从下次启动起生效。");
        m.put("放大算法", "游戏画面如何放大到屏幕。FSR 和 SGSR 还会锐化。在运行中的游戏里会立即更改。");
        m.put("动态清晰度", "放大前保留多少帧。稳定可隐藏闪烁，清晰则残影更少。");
        m.put("锐度", "放大器锐化画面的强度。越高越清晰，但可能显出硬边。");
        m.put("时域锐度", "放大器锐化画面的强度。越高越清晰，但可能显出硬边。");
        m.put("FSR 锐度", "FSR 锐化画面的强度。越高越清晰，但可能显出硬边。");
        m.put("显示", "「适应」保持游戏原有形状，两侧留黑边，「拉伸」填满屏幕，「填充」则让能按此屏幕形状绘制的游戏填满屏幕。");
        m.put("宽高比", "在游戏可绘制时使用更宽的画面。从下次启动起生效。");
        m.put("帧率上限", "此游戏运行的最高帧率。上限越低越省电，设备也更凉。运行中的游戏会立即改变。");
        m.put("保持 60 fps", "帧迟到时让游戏保持 60，而不是降到 30。");
        m.put("完整游戏速度", "帧率下降时让游戏保持正常速度。关闭时，游戏会随帧率变慢，如同主机上那样。");
        m.put("动态分辨率", "场景繁重时让游戏以较小尺寸绘制，从而保持帧率。");
        m.put("帧生成", "在游戏自身帧之间插入画面，让运动更流畅，但会略微增加输入延迟。ZeroFG 已内置。LSFG 使用你自己的 Lossless.dll。默认跟随设置。");
        // Game options
        m.put("Switch 2 Edition", "开始启动哪个游戏：Switch 游戏还是它的 Switch 2 Edition。两者共用一个存档。");
        m.put("完整植被", "全部草与植被，或减少一些以减轻 GPU 负担。");
        m.put("隐藏图层关闭", "跳过被画面遮挡的图层。速度更快；如果画面中缺少内容，请关闭此选项。");
        m.put("联机游玩", "与托管游戏的 PC 一起游玩。");
        m.put("游戏语言", "游戏启动时使用的语言。默认跟随手机的语言（如果游戏支持）。");
        // Controls
        m.put("震动", "让此游戏使手柄振动，未连接手柄时则使手机振动。");
        m.put("按键映射", "在此游戏中，你手柄的哪个按钮对应哪个 Switch 按钮。默认跟随设置。");
        m.put("屏幕虚拟手柄", "此游戏的触摸按钮：其自身的显示、大小、摇杆和布局。此处未设置的遵循「设置」。");
        m.put("控制器布局", "此游戏使用哪种触控布局：所有游戏通用的布局、你为此游戏自定义的布局，或它的构建套件自带的布局。套件布局绝不会被更改；编辑后便会成为你自己的布局。");
        m.put("体感灵敏度", "手机陀螺仪转动瞄准的幅度。下次启动起生效。");
        m.put("amiibo", "让此游戏在 Peanuts 自带的台座上找到你的 amiibo。关闭时，它找不到任何 amiibo，与之前一样。默认遵循设置 › 用户 › amiibo。下次启动起生效。");
        // Companion
        m.put("伴侣", "为此游戏制作的页面，会在游戏运行时显示：可以安装、更新，或返回之前的版本。");
        m.put("显示伴侣", "伴侣是否显示在第二块屏幕（电视）上，或在游戏运行时显示在游戏旁边。");
        // Saves
        m.put("备份存档", "将存档复制到一个可恢复的备份中。游戏及其存档保持不变。");
        m.put("恢复存档", "恢复一个备份。当前存档会先被备份。");
        m.put("导入存档", "从 .zip 或文件夹中获取存档。当前存档会先备份。");
        m.put("复制到其他用户", "将此存档给予此设备的另一个用户。对方的存档会先备份。");
        m.put("删除存档数据", "备份存档后将其删除，使游戏从头开始。");
        // Build: the area's rows of upstream's Prepare
        m.put("再次准备", "用其备份重新制作游戏包，以处理不再适配的内容。");
        m.put("正在准备", "当前正在运行的此游戏准备项：忽略它，或删除其文件。");
        m.put("导出包…", "将游戏的包保存为一个 .zip，放在你选择的文件夹中。");
        m.put("导入包…", "从 .zip 或文件夹中获取包。它会在替换任何内容之前接受校验。");
        m.put("文件夹", "游戏的文件、它的包和它的存档所在的位置。");
        m.put("添加到主屏幕", "手机主屏幕上的快捷方式，用于启动此游戏。");
        // Help
        m.put("已游玩", "您在此应用中玩此游戏的时间，仅在运行时计时。");
        m.put("重试", "你关于此游戏的报告在你当前的版本中被标记为已修复：请游玩，然后选择“已修复”或“仍有问题”。");
        m.put("分享日志…", "发送此游戏一次运行或一次构建的最新日志，用于错误报告。");
        m.put("分享日志", "发送此游戏一次运行的最新日志，用于错误报告。");
        m.put("分享构建日志", "将此游戏构建的日志打包成一个 .zip 发送，用于错误报告。");
        m.put("报告运行情况…", "生成一份测试报告，包含你的手机、GPU、驱动和版本，供拥有相同 GPU 的其他人参考。由你自行发送。");
        // Advanced
        m.put("GPU 计时", "游戏的 GPU 时间戳测量什么。按分段可让其动态分辨率看到真实的 GPU 时间。");
        m.put("实例化绘制", "将重复的网格合并绘制：减轻 GPU 负担。用于测试。");
        m.put("经典渲染通道", "像动态渲染之前那样渲染通道：使用高通驱动时 CPU 工作量更少。仅供测试。");
        m.put("后台管线", "在后台生成游戏的管线：短暂的突现，而不是卡顿。");
        m.put("RAM 节省", "将纹理数据保存在文件中，而不是压缩内存中。需要数 GB 可用空间。");
        m.put("使用快速核心", "让游戏最繁忙的线程避开小核。更快，也稍热一些。");
        m.put("返回时暂停", "当你从其他应用回到游戏时，它会暂停等待点击。");
        m.put("高级开关", "本应用主机为此游戏提供的所有开关，按区域分类，可搜索。每个初始为「自动」。");
        m.put("额外环境变量", "用于游戏环境的行，供测试者使用。");
        ALL = Collections.unmodifiableMap(m);
    }

    /** Rows that do something (a backup, a build, a share), whose value line says what they do rather than how they are set: the second screen shows no "Now" for them */
    private static final java.util.Set<String> ACTIONS = new java.util.HashSet<>(java.util.Arrays.asList(
            "备份存档", "恢复存档", "导入存档", "复制到其他用户", "删除存档数据", "再次准备", "正在准备",
            "导出包…", "导入包…", "从文件安装", "文件夹", "添加到主屏幕", "重试", "分享日志…", "分享日志", "分享构建日志", "报告运行情况…"));

    /** Whether the row does something rather than hold a setting */
    public static boolean action(String title) { return title != null && ACTIONS.contains(title.trim()); }

    /** What the row does, null for a row this table does not know */
    public static String of(String title) { return title == null ? null : ALL.get(title.trim()); }

    /** Every title with help, for the test */
    static java.util.Set<String> titles() { return ALL.keySet(); }
}
