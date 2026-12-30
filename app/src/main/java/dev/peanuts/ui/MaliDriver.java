package dev.peanuts.ui;

import java.util.Map;

/**
 * Placed memory maps on an Arm GPU (Mali, Immortalis; GitHub issues #20 and #262). Arm's own driver has neither VK_KHR_map_memory2 nor
 * VK_EXT_map_memory_placed, so on these phones System is no way out of a missing placed map: only a PanVK build that has them is, and not every
 * PanVK build does (on Arm's kbase kernel driver a build needs its own way to place memory). The start-up notice (GameActivity.readinessDecide) and
 * the GPU driver page take their words from here. No Android classes, so it runs on the JVM.
 */
public final class MaliDriver {
    private MaliDriver() {}

    /** Arm's PCI vendor ID, as VkPhysicalDeviceProperties.vendorID reports it (gpu.vendor); PanVK reports it too */
    static final long VENDOR_ARM = 0x13b5;

    /** Whether the readiness facts are an Arm GPU's: its vendor ID, else its name */
    public static boolean arm(Map<String, String> f) {
        if (f == null) return false;
        String v = f.get("gpu.vendor");
        if (v != null && !v.trim().isEmpty()) {
            try { return Long.decode(v.trim()) == VENDOR_ARM; } catch (NumberFormatException e) { /* the name decides */ }
        }
        return DriverMatch.MALI.equals(DriverMatch.family(f.get("gpu.name")));
    }

    /**
     * The start-up notice's words after "Missing: ..." when placed memory maps are missing on an Arm GPU. driver: the picked driver's name, null for
     * System; f: the check's facts, whose driver.custom names the custom driver that really ran (empty: it did not load, and Android's driver ran).
     * Never "Pick System": the phone's own driver lacks them as well.
     */
    public static String advice(String driver, Map<String, String> f) {
        String where = "设置 › GPU 驱动 › 添加驱动";
        if (driver == null)
            return ".\n\n手机自带的 Mali 驱动没有已放置的内存映射，因此不会绘制任何内容：游戏运行时屏幕保持黑屏。 "
                    + "安装包含它们的 PanVK 驱动（" + where + "），在那里选择它，或在此游戏的游戏设置中选择。";
        boolean loaded = f != null && f.containsKey("gpu.name") && !f.getOrDefault("driver.custom", "").isEmpty();
        if (!loaded && f != null && f.containsKey("gpu.name"))
            return "。\n\n所选的 GPU 驱动（" + driver + "）未加载，因此运行了手机自带的 Mali 驱动，而它没有已放置的内存映射： "
                    + "游戏运行时屏幕保持黑屏。请尝试其他 PanVK 构建（" + where + "），在那里或在此游戏的游戏设置中。";
        return "。\n\n使用此 GPU 驱动（" + driver + ") 不绘制任何内容：游戏运行时屏幕保持全黑。 "
                + "手机自带的 Mali 驱动也没有可放置的内存映射。请选择带有它们的 PanVK 构建（" + where + "), "
                + "那里，或在此游戏的游戏设置中。";
    }

    /** The GPU driver page's hint under Add a driver on a Mali or Immortalis phone */
    static String hint() {
        return "游戏需要带已放置内存映射的 PanVK 构建，并非每个构建都有。请查看适用于你的 GPU 机型的发行说明。";
    }
}
