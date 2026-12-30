package dev.peanuts.ui;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.net.Uri;
import android.os.Environment;
import android.os.Handler;
import android.os.Looper;
import android.provider.DocumentsContract;
import android.provider.Settings;
import android.widget.LinearLayout;
import android.widget.Toast;

import dev.peanuts.PeanutsPrefs;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.List;

/**
 * Settings › Library (SPEC.md), the first section of Banana's Settings: every folder the app uses (LibraryFolders: the game folders, the update and DLC folders,
 * the build folders, each a row, and Add folder), the keys (prod.keys, copied into files/keys and checked by the importer), the firmware fonts (the importer
 * extracts them into files/firmware/fonts), Rescan, and the Companions catalog. The pickers are the system's; their results come back through
 * MainActivity.onActivityResult to {@link #result} (requests 60 to 70, also the game sheet's Choose/Add). The same pickers serve the first-run setup (SetupPage) and the
 * sheet's Add keys….
 */
public final class LibrarySettings {
    static final String KEYS_FIRMWARE_GUIDANCE = "固件与密钥应为同一版本。";
    /** 61, 62 and 68 are the folder pickers of FolderKinds (games, updates and DLC, builds); 63 was the DLC folder's, a kind of its own before issue #546 */
    static final int REQ_KEYS = 60, REQ_FIRMWARE = 64, REQ_SHEET_UPDATE = 65, REQ_SHEET_DLC = 66, REQ_FIRMWARE_ZIP = 67;
    /** dev.peanuts.settings.ModsSection's "Install mod…" (ACTION_OPEN_DOCUMENT_TREE / ACTION_OPEN_DOCUMENT), public: the section lives in another
     *  package and only needs these two request codes, not any other picker here */
    public static final int REQ_MOD_FOLDER = 69, REQ_MOD_ZIP = 70;
    private static final Handler UI = new Handler(Looper.getMainLooper());
    private static String fontsState;   // "Reading the firmware…" and what came of it, while the rows show
    private static PUi.Setting keysRow, fontsRow, directNspRow, companionsRow, themeRow, hapticsRow, motionRow, soundsRow, swapRow, tvRow, tvCompanionRow, besideRow, bottomRow, gamesRow, smoothRow, mixAudioRow, devRow, homeViewRow, rescanRow;
    private static Activity rowsOf;
    private static boolean rescanAsked;   // Rescan was tapped: its row says what the scan found

    private LibrarySettings() {}

    /** The section and its card, added to the Settings column before upstream's own sections */
    public static void add(Activity a, LinearLayout content) {
        rowsOf = a;
        BottomScreen.page(a);   // bottom screen: logo
        PUi.add(content, PUi.section(a, "游戏库"), 16);
        LinearLayout card = PUi.add(content, PUi.listCard(a), 8);
        // a row that opens a picker or another screen ticks; Rescan, which acts at once, clicks (Haptics)
        LibraryFolders.rows(a, card);   // each folder a row, then Add folder (issue #546)
        keysRow = new PUi.Setting(a, "🔑", "密钥", Haptics.on(Haptics.Word.TICK, v -> pickKeys(a))).chevron(a);
        card.addView(keysRow.view);
        fontsRow = new PUi.Setting(a, "🔤", "固件", Haptics.on(Haptics.Word.TICK, v -> pickFirmwareSource(a))).chevron(a);
        card.addView(fontsRow.view);
        PUi.add(card, PUi.body(a, KEYS_FIRMWARE_GUIDANCE), 12);
        rescanRow = new PUi.Setting(a, "🔄", "重新扫描", Haptics.on(Haptics.Word.CLICK, v -> { rescanAsked = true; Library.rescan(a); scanned(); })).value(rescanValue(a)).chevron(a);
        card.addView(rescanRow.view);
        // Builds (SettingsSections): when a new build of the queue may start (BuildService.waitFor); the game that builds goes on either way
        PUi.Setting charge = new PUi.Setting(a, "🔌", "仅在充电时", null).value("仅在手机充电时才会开始新的构建")
                .toggle(a, PeanutsPrefs.buildOnlyCharging(a), (b, on) -> { Feel.toggled(b, on); PeanutsPrefs.buildOnlyCharging(a, on); dev.peanuts.build.BuildPipeline.lookAgain(a); });
        charge.view.setOnClickListener(v -> charge.toggle.toggle());
        card.addView(charge.view);
        PUi.Setting night = new PUi.Setting(a, "🌙", "隔夜", null).value("构建起始于 " + dev.peanuts.build.BuildQueue.nightHours())
                .toggle(a, PeanutsPrefs.buildOvernight(a), (b, on) -> { Feel.toggled(b, on); PeanutsPrefs.buildOvernight(a, on); dev.peanuts.build.BuildPipeline.lookAgain(a); if (on) askAlarms(a); });
        night.view.setOnClickListener(v -> night.toggle.toggle());
        card.addView(night.view);
        directNspRow = new PUi.Setting(a, "", "直接加载 NSP / XCI", null)
                .toggle(a, PeanutsPrefs.directNsp(a), (b, on) -> { Feel.toggled(b, on); PeanutsPrefs.directNsp(a, on); refreshRows(); });
        directNspRow.view.setOnClickListener(v -> directNspRow.toggle.toggle());
        card.addView(directNspRow.view);
        // PC: the builder on a computer may show what it does and what it can bring (PcBar); Ignore PCs leaves its file unread until it is off again
        PUi.Setting pcRow = new PUi.Setting(a, "", "忽略 PC", null).value(PcBar.lastLine(a))
                .toggle(a, dev.peanuts.ctl.PcWatch.ignore(a), (b, on) -> { Feel.toggled(b, on); dev.peanuts.ctl.PcWatch.ignore(a, on); });
        pcRow.view.setOnClickListener(v -> pcRow.toggle.toggle());
        card.addView(pcRow.view);
        card.addView(new PUi.Setting(a, "🧹", "释放空间", Haptics.on(Haptics.Word.TICK, v -> freeUpSpace(a)))
                .value("删除已构建游戏的原始备份").chevron(a).view);
        String played = dev.peanuts.launch.PlayTime.totalLine(a);   // the total play time of every game (dev.peanuts.launch.PlayTime), once one was played
        if (played != null) { PUi.Setting pr = new PUi.Setting(a, "⏱️", "已游玩", null).value(played); pr.view.setClickable(false); pr.view.setFocusable(false); card.addView(pr.view); }
        // Home view (Settings › App › Look): how Home shows the games; the five at once, as the View button held on Home (Library.chooseView)
        homeViewRow = new PUi.Setting(a, "", "主页视图", Haptics.on(Haptics.Word.TICK, v -> Library.chooseView(a, LibrarySettings::refreshRows))).chevron(a);   // no emoji: its tile is the "library" icon (SettingsSections)
        card.addView(homeViewRow.view);
        // Theme: the Theme page (dev.peanuts.ui.ThemePage), the chosen theme's name as the value
        themeRow = new PUi.Setting(a, "🎨", "主题", Haptics.on(Haptics.Word.TICK, v -> ThemePage.open(a))).chevron(a);
        card.addView(themeRow.view);
        // Haptics and Motion: each row is its own switch between two values, System (the default: what Android's settings say) and the quieter one
        hapticsRow = new PUi.Setting(a, "📳", "触感", v -> {
            boolean off = !PeanutsPrefs.hapticsOff(a);
            PeanutsPrefs.hapticsOff(a, off);
            Haptics.refresh(a);
            Haptics.play(v, Haptics.Word.CLICK);   // felt when it turns back on, nothing when it turns off
            refreshRows();
        });
        card.addView(hapticsRow.view);
        motionRow = new PUi.Setting(a, "🎞️", "体感", v -> {
            PeanutsPrefs.motionReduced(a, !PeanutsPrefs.motionReduced(a));
            Motion.refresh(a);
            Haptics.play(v, Haptics.Word.CLICK);
            refreshRows();
        });
        card.addView(motionRow.view);
        // Sounds: the app's feedback sounds (Sounds), the same switch as the in-game menu's Menu sounds
        soundsRow = new PUi.Setting(a, "", "音效", v -> {   // no emoji: its tile is Peanuts' "sound" icon (SettingsSections)
            Sounds.on(a, !Sounds.on(a));
            Haptics.refresh(a);
            Haptics.play(v, Haptics.Word.CLICK);   // heard when it turns on, nothing when it turns off
            refreshRows();
        });
        card.addView(soundsRow.view);
        Popups.rows(a, card);   // the pop-ups over the game (SettingsSections puts the rows under App › Pop-ups)
        // Swap screens: only where there is a second display to swap with (dev.peanuts.screens.Screens)
        swapRow = null;
        if (dev.peanuts.companion.Companion.hasSecondDisplay(a)) {
            swapRow = new PUi.Setting(a, "🔃", "交换屏幕", v -> {
                PeanutsPrefs.swapScreens(a, !PeanutsPrefs.swapScreens(a));
                Haptics.play(v, Haptics.Word.CLICK);
                refreshRows();
            });
            card.addView(swapRow.view);
        }
        // TV and monitors: the system decides what a TV shows (the default), or a game plays on it (dev.peanuts.screens.Screens, #358)
        tvRow = new PUi.Setting(a, "", "电视和显示器", v -> {   // no emoji: its tile is Peanuts' "tv" icon (SettingsSections, SettingsPage.rowIcon)
            PeanutsPrefs.tvPlay(a, !PeanutsPrefs.tvPlay(a));
            Haptics.play(v, Haptics.Word.CLICK);
            refreshRows();
        });
        card.addView(tvRow.view);
        // Bottom screen (BottomScreen) and Games without a companion: what a second screen shows, only where there is one (BottomScreen and the game's page
        // use the device's own second screen only, dev.peanuts.screens.Screens.deviceScreen); Settings › Screens names them in a line on any other device (ScreensCard)
        bottomRow = gamesRow = null;
        if (dev.peanuts.companion.Companion.hasSecondDisplay(a)) {
            bottomRow = new PUi.Setting(a, "📱", "下屏", v -> {
                PeanutsPrefs.bottomScreen(a, !PeanutsPrefs.bottomScreen(a));
                BottomScreen.settingChanged();
                Haptics.play(v, Haptics.Word.CLICK);
                refreshRows();
            });
            card.addView(bottomRow.view);
            gamesRow = new PUi.Setting(a, "🎮", "没有伴生内容的游戏", v -> {
                if (!PeanutsPrefs.bottomScreen(a)) { Haptics.play(v, Haptics.Word.REJECT); return; }
                // Android, then Stats, then Cover, then Android again
                boolean in = PeanutsPrefs.bottomScreenInGames(a);
                boolean stats = PeanutsPrefs.bottomScreenGamesPage(a).equals(PeanutsPrefs.GAMES_STATS);
                if (!in) { PeanutsPrefs.bottomScreenInGames(a, true); PeanutsPrefs.bottomScreenGamesPage(a, PeanutsPrefs.GAMES_STATS); }
                else if (stats) PeanutsPrefs.bottomScreenGamesPage(a, PeanutsPrefs.GAMES_COVER);
                else PeanutsPrefs.bottomScreenInGames(a, false);
                Haptics.play(v, Haptics.Word.CLICK);
                refreshRows();
            });
            card.addView(gamesRow.view);
            // Match main screen brightness (#1666): off by default, so the second screen keeps its own brightness; on, the companion follows the main
            // screen's slider (dev.peanuts.companion.CompanionPage). From the next game start
            PUi.Setting bright = new PUi.Setting(a, "", "匹配主屏幕亮度", null).value("伴侣屏幕跟随主屏幕的亮度")
                    .toggle(a, PeanutsPrefs.companionBrightness(a), (b, on) -> { Feel.toggled(b, on); PeanutsPrefs.companionBrightness(a, on); });
            bright.view.setOnClickListener(v -> bright.toggle.toggle());
            card.addView(bright.view);
        }
        // Companion on a TV (#1087): while a game plays on this device, a connected TV or monitor shows its companion (dev.peanuts.companion.Companion.companionDisplay).
        // No emoji: its tile is Peanuts' "tv-companion" icon, "tv" while it is off (SettingsSections)
        tvCompanionRow = new PUi.Setting(a, "", "电视上的配套应用", null).toggle(a, PeanutsPrefs.tvCompanion(a), (b, on) -> { Feel.toggled(b, on); PeanutsPrefs.tvCompanion(a, on); refreshRows(); });
        tvCompanionRow.view.setOnClickListener(v -> { if (tvCompanionRow.toggle.isEnabled()) tvCompanionRow.toggle.toggle(); });
        card.addView(tvCompanionRow.view);
        // Companion beside the game (dev.peanuts.companion.CompanionBeside): only on a device without a second screen, where it shares the one screen with the game.
        // No emoji: its tile is Peanuts' "beside" icon, "screen-landscape" while it is off (SettingsSections)
        besideRow = null;
        if (!dev.peanuts.companion.Companion.hasSecondDisplay(a)) {
            besideRow = new PUi.Setting(a, "", "游戏旁的配套应用", null).toggle(a, PeanutsPrefs.beside(a), (b, on) -> { Feel.toggled(b, on); PeanutsPrefs.beside(a, on); refreshRows(); });
            besideRow.view.setOnClickListener(v -> besideRow.toggle.toggle());
            card.addView(besideRow.view);
        }
        companionsRow = new PUi.Setting(a, "", "Companions", Haptics.on(Haptics.Word.TICK, v -> KitsPage.open(a, true)))
                .chevron(a);
        card.addView(companionsRow.view);
        // Companions (KitsPage; SettingsSections puts the row under App › For your games, beside Build kits)
        // Your own Miis, which games list as the console's (dev.peanuts.mii.MiiActivity, DM_MII_DB)
        card.addView(new PUi.Setting(a, "🙂", "Mii", Haptics.on(Haptics.Word.TICK, v -> a.startActivity(new Intent().setClassName(a.getPackageName(), "dev.peanuts.mii.MiiActivity"))))
                .value("为游戏创建你自己的 Mii").chevron(a).view);
        // Developer-only, no row of its own (PeanutsPrefs.developerReadout): a long press flips whether a title with no companion package shows the raw
        // chains/scan readout on the second display instead of leaving it free for Android's own launcher. The row's own value says so when it's on, so
        // it can't be left on by accident when the device is handed back.
        companionsRow.view.setOnLongClickListener(v -> {
            boolean on = !PeanutsPrefs.developerReadout(a);
            PeanutsPrefs.developerReadout(a, on);
            Toasts.makeText(a, "开发者第二屏读数：" + (on ? "on" : "off"), Toast.LENGTH_SHORT).show();
            refreshRows();
            return true;
        });
        // The in-game panel's Mods tab for every game (dev.peanuts.mods.ModsTab; SettingsSections puts the row under App › In-game panel)
        PUi.Setting modsTab = new PUi.Setting(a, "", "模组标签页", null).value("快捷菜单中的金手指和模组")
                .toggle(a, PeanutsPrefs.modsTabAll(a), (b, on) -> { Feel.toggled(b, on); PeanutsPrefs.modsTabAll(a, on); });
        modsTab.view.setOnClickListener(v -> modsTab.toggle.toggle());
        card.addView(modsTab.view);
        // The player's own button for the in-game quick menu (QuickButton; SettingsSections puts the row under Controls › Controller)
        PUi.Setting quick = new PUi.Setting(a, "", "快捷菜单按钮", null).chevron(a).value(QuickButton.label(a));
        quick.view.setOnClickListener(v -> QuickButton.row(a, () -> quick.value(QuickButton.label(a))));
        card.addView(quick.view);
        // The app's own update (dev.peanuts.update.Updates; SettingsSections puts the rows under App › Updates): a newer version that is known, and what this one brought
        if (dev.peanuts.update.Updates.offer() != null) {
            PUi.Setting up = new PUi.Setting(a, "", "应用更新", Haptics.on(Haptics.Word.TICK, v -> UpdatePage.open(a))).chevron(a);
            UpdateHint.follow(up.view, () -> up.value(UpdateHint.line()));
            card.addView(up.view);
        }
        card.addView(new PUi.Setting(a, "", "更新日志", Haptics.on(Haptics.Word.TICK, v -> UpdatePage.openNotes(a))).chevron(a)
                .value("新内容 " + dev.peanuts.update.Shown.version(dev.peanuts.app.BuildConfig.VERSION_NAME)).view);
        PUi.Setting beta = new PUi.Setting(a, "", "测试版更新", null).value("新版本在成为正式版之前的第一天也提供")
                .toggle(a, PeanutsPrefs.betaUpdates(a), (b, on) -> { Feel.toggled(b, on); PeanutsPrefs.betaUpdates(a, on); UpdatePage.betaChanged(a, on); });
        beta.view.setOnClickListener(v -> beta.toggle.toggle());
        card.addView(beta.view);
        // Build kits (dev.peanuts.build.Kits, PnkFeedClient; SettingsSections puts the row under App › Updates):
        // always show Build kits for the .pnk feed and local imports, while keeping Mod kits intact on bundled builds
        if (dev.peanuts.build.ModKits.fetches()) card.addView(KitsUi.modRow(a));
        card.addView(KitsUi.row(a));
        // Smooth Experience (dev.peanuts.smooth; SettingsSections puts the row under App › Extras): its switch (on by default), and right under it, while it is on, one switch
        // per thing it takes away (SmoothItems, all on by default), in a tinted block set in under the switch's title, so they read as its parts. The block
        // is not a row of its own: SettingsPage carries it with the row it follows
        smoothRow = new PUi.Setting(a, "", "流畅体验", null)
                .toggle(a, dev.peanuts.smooth.Smooth.on(a), (b, on) -> { Feel.toggled(b, on); PeanutsPrefs.smooth(a, on); refreshRows(); });
        smoothRow.view.setOnClickListener(v -> smoothRow.toggle.toggle());
        card.addView(smoothRow.view);
        smoothBox = new LinearLayout(a);
        smoothBox.setOrientation(LinearLayout.VERTICAL);
        smoothBox.setBackground(PUi.round(PUi.col(a, dev.peanuts.app.R.color.pn_tint), PUi.dp(a, 14), 0, 0));
        LinearLayout.LayoutParams bp = new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        bp.leftMargin = PUi.dp(a, 52); bp.rightMargin = PUi.dp(a, 6); bp.bottomMargin = PUi.dp(a, 6);   // under the switch's title, not its tile
        card.addView(smoothBox, bp);
        smoothPart(a, smoothBox, new PUi.Setting(a, "", "开始画面", null), dev.peanuts.smooth.SmoothItems.START_LOG);
        smoothPart(a, smoothBox, new PUi.Setting(a, "", "准备图形提示", null), dev.peanuts.smooth.SmoothItems.WARM);
        smoothPart(a, smoothBox, new PUi.Setting(a, "", "图形驱动提示", null), dev.peanuts.smooth.SmoothItems.SKIP);
        // Play with other apps' sound (#819; SettingsSections puts the row under App › Extras): off, a game asks for the audio focus as before; on, it plays beside
        // a video in picture-in-picture or music, and only a phone call interrupts its sound (GameActivity.hostSetup, AudioFocus). From the next game start
        mixAudioRow = new PUi.Setting(a, "", "与其他应用的声音一起播放", null)
                .toggle(a, PeanutsPrefs.mixAudio(a), (b, on) -> {
                    Feel.toggled(b, on);
                    PeanutsPrefs.mixAudio(a, on);
                    refreshRows();
                });
        mixAudioRow.view.setOnClickListener(v -> mixAudioRow.toggle.toggle());
        card.addView(mixAudioRow.view);
        // Developer view (dev.peanuts.smooth.DevView; under Developer › Testing): the testers' toasts and the in-game menu's tool words, or neither
        devRow = new PUi.Setting(a, "", "开发者视图", null)
                .toggle(a, dev.peanuts.smooth.DevView.on(a), (b, on) -> { Feel.toggled(b, on); dev.peanuts.smooth.DevView.on(a, on); refreshRows(); });
        devRow.view.setOnClickListener(v -> devRow.toggle.toggle());
        card.addView(devRow.view);
        // amiibo for every game (dev.peanuts.amiibo.AmiiboSwitch; SettingsSections puts the row under Users › amiibo): off by default, a game's own switch
        // in its Game options comes first
        PUi.Setting amiibo = new PUi.Setting(a, "", "amiibo", null).value("游戏会从下次启动起在 Peanuts 的底座上查找你的 amiibo。关闭：游戏不会找到任何 amiibo，与之前相同。")
                .toggle(a, dev.peanuts.amiibo.AmiiboSwitch.all(a), (b, on) -> { Feel.toggled(b, on); dev.peanuts.amiibo.AmiiboSwitch.all(a, on); });
        amiibo.view.setOnClickListener(v -> amiibo.toggle.toggle());
        card.addView(amiibo.view);
        // amiibo pictures (dev.peanuts.amiibo.AmiiboPictures, under Users › amiibo with amiibo): off by default, says where the pictures are downloaded
        // from, nothing downloaded until on (and while amiibo is off everywhere: AmiiboSwitch.picturesOn)
        PUi.Setting pics = new PUi.Setting(a, "", "amiibo 图片", null)
                .value("开启后，当页面显示时，会从 GitHub 上的 AmiiboAPI（raw.githubusercontent.com）下载每个 amiibo 的图片。关闭：显示 Peanuts 自带的卡片，不下载任何内容。")
                .toggle(a, dev.peanuts.amiibo.AmiiboSwitch.pictures(a), (b, on) -> { Feel.toggled(b, on); dev.peanuts.amiibo.AmiiboSwitch.pictures(a, on); });
        pics.view.setOnClickListener(v -> pics.toggle.toggle());
        card.addView(pics.view);
        refreshRows();
    }

    /** Smooth Experience's parts, in their block under its row, shown while it is on (refreshRows) */
    private static LinearLayout smoothBox;

    /** One of Smooth Experience's parts in its block: no tile, a little smaller than a row of its own; its switch (the row turns it, one focus stop) and its line */
    private static void smoothPart(Activity a, LinearLayout box, PUi.Setting r, String key) {
        r.value(dev.peanuts.smooth.SmoothItems.of(key).line).toggle(a, PeanutsPrefs.smoothItem(a, key), (b, on) -> { Feel.toggled(b, on); PeanutsPrefs.smoothItem(a, key, on); refreshRows(); });
        r.view.setOnClickListener(v -> r.toggle.toggle());
        r.view.getChildAt(0).setVisibility(android.view.View.GONE);   // the tile: the switch above has the icon
        r.view.setMinimumHeight(PUi.dp(a, 52));
        r.view.setPadding(PUi.dp(a, 4), PUi.dp(a, 6), PUi.dp(a, 12), PUi.dp(a, 6));
        ((android.widget.TextView) ((LinearLayout) r.view.getChildAt(1)).getChildAt(0)).setTextSize(15);
        box.addView(r.view);
    }

    private static CharSequence companionsValue(Activity a) {
        String base = dev.peanuts.companion.Companion.hasSecondDisplay(a) ? "在第二屏幕上显示你的游戏页面" : "为你的游戏提供页面，显示在游戏旁或游戏内菜单中";
        return PeanutsPrefs.developerReadout(a) ? PUi.joined(base, "开发者读数已开启（长按关闭）") : base;
    }

    static void refreshRows() {
        Activity a = rowsOf;
        if (a == null || keysRow == null) return;
        keysRow.value(keysValue(a));
        fontsRow.value(fontsValue(a, "供游戏和伴屏使用。Android 字体缺少字符可能导致游戏无法启动。"));
        if (directNspRow != null) directNspRow.value(PeanutsPrefs.directNsp(a)
                ? "开启：NSP 和 XCI 不生成 .nup 副本"
                : "关闭：导入为 .nup 副本");
        if (companionsRow != null) companionsRow.value(companionsValue(a));
        if (homeViewRow != null) homeViewRow.value(HomeViews.NAMES[HomeViews.of(PeanutsPrefs.homeView(a))]);
        if (themeRow != null) themeRow.value(Themes.name(Themes.current(a)));
        if (hapticsRow != null) hapticsRow.value(PeanutsPrefs.hapticsOff(a) ? "关闭。点按以重新跟随系统的触摸反馈设置。"
                : "系统：跟随 Android 的触摸反馈设置。轻点可关闭应用自身的触感反馈。");
        if (motionRow != null) motionRow.value(PeanutsPrefs.motionReduced(a) ? "减弱：仅淡入淡出和进度动画。点按可重新跟随系统的动画设置。"
                : "系统：跟随 Android 的动画设置。轻点可改为减弱动效（仅淡入淡出和进度）。");
        if (soundsRow != null) soundsRow.value(Sounds.on(a) ? "开启：每一步、每次选择和按开始时都有轻柔音效。当 Android 触摸音效关闭或手机处于静音时无声。"
                : "关闭。点按后，此处和游戏内菜单里的每一步、每次选择和按开始都会发出轻柔音效。");
        if (smoothRow != null) {
            boolean on = dev.peanuts.smooth.Smooth.on(a);
            smoothRow.value(dev.peanuts.smooth.SmoothItems.rowLine(on, dev.peanuts.smooth.Smooth.picked(a)));
            if (smoothBox != null) smoothBox.setVisibility(on ? android.view.View.VISIBLE : android.view.View.GONE);   // the page grows under the switch while it is on
        }
        if (mixAudioRow != null) mixAudioRow.value(PeanutsPrefs.mixAudio(a)
                ? "开启：音乐或视频会在游戏旁继续播放。"
                : "关闭：启动游戏会暂停音乐或视频。");
        if (devRow != null) devRow.value(dev.peanuts.smooth.DevView.on(a) ? "开启：会显示测试者消息和游戏内菜单的工具用语。点按以关闭。"
                : "关闭：不显示测试者消息，游戏内菜单使用通俗用语。日志会保留它们。点按以显示。");
        if (swapRow != null) swapRow.value(PeanutsPrefs.swapScreens(a)
                ? "开启：游戏在另一块屏幕启动，伴侣应用在这块屏幕上。点按可换回。从下次启动游戏起生效。"
                : "关闭：游戏在此屏幕启动，伴侣应用在另一块屏幕上。点按可交换，适用于夹式上屏。从下次启动游戏起生效。");
        if (tvRow != null) tvRow.value(PeanutsPrefs.tvPlay(a)
                ? "在电视上开始：游戏在电视或显示器上全屏启动。点按以跟随系统。"
                : "系统：电视或显示器显示 Android 发送给它的内容。轻点可改为在电视上开始游戏。");
        if (bottomRow != null) bottomRow.value(PeanutsPrefs.bottomScreen(a) ? "开启：第二块屏幕显示当前游戏，含开始按钮及其页面。点按可将该屏幕交给 Android。"
                : "关闭：你在这里时，第二块屏幕会显示 Android 自带的启动器。点按以开启。");
        if (besideRow != null) besideRow.value(PeanutsPrefs.beside(a)
                ? "开启：连接手柄后，游戏与其伴侣应用共享此屏幕。游戏内菜单中的「排列屏幕」可移动它们。"
                : "关：游戏保留整个屏幕；游戏内菜单中的 Companion 会在其上层打开伴侣界面。");
        if (tvCompanionRow != null) {   // Play on the TV has the game there, and the companion on this device
            boolean play = PeanutsPrefs.tvPlay(a);
            tvCompanionRow.view.setAlpha(play ? 0.5f : 1f);
            tvCompanionRow.toggle.setEnabled(!play);
            tvCompanionRow.value(play ? "电视游玩已开启：游戏会输出到电视，其伴侣应用留在此设备上。"
                    : PeanutsPrefs.tvCompanion(a) ? "开启：在此设备上游玩时，连接的电视或显示器会显示伴侣应用。"
                    : "关闭：伴侣应用留在此设备上。");
        }
        if (gamesRow != null) {
            boolean on = PeanutsPrefs.bottomScreen(a);
            gamesRow.view.setAlpha(on ? 1f : 0.5f);
            gamesRow.value(!on ? "需要开启下屏。"
                    : !PeanutsPrefs.bottomScreenInGames(a) ? "游玩时显示 Android 自身的界面。点按可在那里查看游戏的实时统计。"
                    : PeanutsPrefs.bottomScreenGamesPage(a).equals(PeanutsPrefs.GAMES_STATS)
                    ? "统计：游玩时的帧率、帧时间、GPU、CPU、温度、电池以及游戏占用的 RAM。在游戏上四指轻点可隐藏或显示它。轻点可改为显示游戏封面。"
                    : "你游玩时游戏封面会留在第二块屏幕上。在游戏上四指轻点可隐藏或显示它。轻点可交给 Android。");
        }
        ScreensCard.refresh();   // Settings › Screens' picture of the device follows these rows
    }

    /** Rescan's row follows the scan: Library calls this when one ends */
    static void scanned() {
        if (rescanRow != null && rowsOf != null) rescanRow.value(rescanValue(rowsOf));
        SettingsPage.glancesNow();   // a phone's Library card: the games count once the scan is done
    }

    /** What Rescan does; while the folders are read, Home's "Looking in 2 folders…"; after a Rescan, the games Home shows (its All) */
    private static String rescanValue(Activity a) {
        Library lib = Library.of(a);
        if (lib != null && lib.scanningNow()) { int n = PeanutsPrefs.roots(a).size(); return "正在查找 " + n + (n == 1 ? " 文件夹…" : " 文件夹…"); }
        if (!rescanAsked || lib == null) return "重新读取文件夹";
        int n = lib.gamesShown();
        return "完成： " + n + (n == 1 ? " 个游戏" : " 个游戏") + " 在你的游戏库中。点按以重新读取文件夹。";
    }

    static CharSequence keysValue(Activity a) {
        if (!PeanutsPrefs.hasKeys(a)) return "构建游戏时需要（构建会请求它们）。点按以从你自己的主机中选择 prod.keys。";
        return PUi.joined("prod.keys 位于应用中（" + PeanutsPrefs.keysFile(a).length() + " 字节)", ImporterPort.get().available() ? null : "此版本中没有导入器");
    }

    private static String firmwareTried;   // the firmware path a read was last started for by firmwareAfterAccess: once a path, not at every drawing of the row

    /** A firmware folder or zip that is set but not read (picked before All files access was given, or the read failed for want of it): read now that the
     * access is there. Called where the Firmware row gets its text, so coming back from Android's access page is enough */
    private static void firmwareAfterAccess(Activity a) {
        String fw = PeanutsPrefs.firmwareDir(a);
        if (fw == null || !fw.startsWith("/") || fw.equals(firmwareTried) || PeanutsPrefs.hasFonts(a) || !Environment.isExternalStorageManager()) return;
        if ("正在读取固件…".equals(fontsState) || !new File(fw).exists()) return;
        firmwareTried = fw;
        extractFonts(a, fw, null);
    }

    /** The launcher is in front again (MainActivity.onResume): coming back from Android's All files access page reads a firmware that waited for it */
    public static void resume(Activity a) {
        if (fontsState != null && fontsState.startsWith("正在等待文件访问权限") && Environment.isExternalStorageManager()) fontsState = null;
        firmwareAfterAccess(a);
        LibraryFolders.resumed(a);
        SetupPage.resumed(a);   // the setup on Home: upstream's file access card stays aside (its own games step asks for the access)
        refreshRows();
    }

    /** What a firmware read is doing or why it stopped ("Reading the firmware…", "Firmware not added: …", "Waiting for file access…"), null when nothing is (SetupPage) */
    static String firmwareState() { return fontsState; }

    static CharSequence fontsValue(Activity a, String none) {
        firmwareAfterAccess(a);
        String fw = PeanutsPrefs.firmwareDir(a);
        if (fontsState != null) return fontsState;
        if (PeanutsPrefs.hasFonts(a)) return "已添加固件" + (fw != null ? "，来自 " + fw : "");
        return fw != null ? PUi.joined(fw, "尚未添加") : none;
    }

    // ---- Pickers ----

    /** The keys picker (Settings › Console › Keys, the first-run setup, the sheet's Add keys…) */
    public static void pickKeys(Activity a) {
        Sheet.Body box = new Sheet.Body(a);
        box.text(KEYS_FIRMWARE_GUIDANCE);
        PUi.sheet(a, "固件与密钥", box)
                .setPositiveButton("选择密钥", (d, w) -> pickFile(a, REQ_KEYS, "选择你的 prod.keys"))
                .setNegativeButton("取消", null).show();
    }

    static void pickFile(Activity a, int request, String title) { pickFile(a, request, title, "*/*"); }

    private static final String[] ZIP_TYPES = {"application/zip", "application/x-zip-compressed", "application/x-zip", "multipart/x-zip", "application/octet-stream"};

    static void pickFile(Activity a, int request, String title, String mime) {
        Toasts.makeText(a, title, Toast.LENGTH_LONG).show();
        Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT).setType(mime).addCategory(Intent.CATEGORY_OPENABLE);
        // A zip is not application/zip on every phone: a file manager or a download can label it x-zip-compressed, x-zip or plain octet-stream, and the
        // picker then greys it out so it cannot be chosen at all (GitHub issue #42 may be this). The importer says what a wrong file is
        if ("application/zip".equals(mime)) i.setType("*/*").putExtra(Intent.EXTRA_MIME_TYPES, ZIP_TYPES);
        i.putExtra(DocumentsContract.EXTRA_INITIAL_URI, Uri.parse("content://com.android.externalstorage.documents/document/primary%3A"));
        a.startActivityForResult(i, request);
    }

    /** Settings › Console › Firmware: a folder of extracted NCAs (the old way), or a firmware .zip with the same NCAs flat inside it (stored
     * or deflated — users usually have firmware as a zip, not pre-extracted) */
    static void pickFirmwareSource(Activity a) {   // also the game sheet's and the first-run setup's firmware step
        Sheet.Body box = new Sheet.Body(a);
        AlertDialog[] d = new AlertDialog[1];
        box.text("选择固件解压到的文件夹，或选择固件 .zip（其中的 NCA 文件平铺存放，存储或压缩均可）。");
        box.text(KEYS_FIRMWARE_GUIDANCE);
        box.row(new PUi.Setting(a, "📁", "文件夹", v -> { d[0].dismiss(); pickFolder(a, REQ_FIRMWARE, "选择你的固件文件夹"); }).chevron(a).view);
        box.row(new PUi.Setting(a, "🗜️", "Zip 文件", v -> { d[0].dismiss(); pickFile(a, REQ_FIRMWARE_ZIP, "选择固件 zip", "application/zip"); }).chevron(a).view);
        d[0] = PUi.sheet(a, "固件", box).setPositiveButton("取消", null).show();
    }

    /** As upstream's MainActivity.pickFolder: the system folder picker opened at the shared storage's root */
    static void pickFolder(Activity a, int request, String title) {
        Toasts.makeText(a, title, Toast.LENGTH_LONG).show();
        Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT_TREE);
        i.putExtra(DocumentsContract.EXTRA_INITIAL_URI, Uri.parse("content://com.android.externalstorage.documents/document/primary%3A"));
        a.startActivityForResult(i, request);
    }

    /** The game sheet's Build destination › Add folder…: a build folder picked here is that game's destination too (result) */
    static void addBuildFolder(Activity a) { buildFolderFromSheet = true; LibraryFolders.pick(a, dev.peanuts.folders.FolderKinds.BUILDS, false); }

    private static boolean buildFolderFromSheet;   // the build folder picker was opened by a game's sheet

    /** MainActivity.onActivityResult's first line: true when the request was one of this package's (handled, whatever the result) */
    public static boolean result(Activity a, int request, int result, Intent data) {
        if (BuildLogUi.result(a, request, result, data)) return true;   // Share build log's Save to a folder (REQ_SAVE 71)
        if (PackImportUi.result(a, request, result, data)) return true;   // the game sheet's Import pack… (72, 73)
        if (KitFile.result(a, request, result, data)) return true;       // Import a file (97)
        if (KitImportUi.result(a, request, result, data)) return true;   // Use a kit file… (91)
        if (dev.peanuts.mods.CheatImportUi.result(a, request, result, data)) return true;   // Mods & Cheats' Add (83, 84 when it started the pick) and a source's Save as a ZIP (93)
        if (request == ThemePage.REQUEST) { if (result == Activity.RESULT_OK) ThemePage.recreate(a); return true; }   // a theme was chosen: Settings comes back in it (87)
        if (GamePictures.result(a, request, result, data)) return true;   // Game options › Pictures: a game's cover or banner (88, 89)
        if (dev.peanuts.app.CheatsBridge.result(a, request, result, data)) return true;   // Game settings › Cheat files: a cheat file, a folder, an export (83 to 86)
        if (dev.peanuts.amiibo.AmiiboPage.result(a, request, result, data)) return true;   // the game page's amiibo Import (94, 95)
        dev.peanuts.folders.FolderKind kind = dev.peanuts.folders.FolderKinds.ofRequest(request);   // a game, update and DLC, build, frontend pictures or Frontend folder (LibraryFolders)
        if (kind != null) {
            boolean none = result != Activity.RESULT_OK || data == null || data.getData() == null;
            String p = none ? null : Upstream.treeToPath(data.getData());
            boolean sheet = buildFolderFromSheet && kind == dev.peanuts.folders.FolderKinds.BUILDS;
            buildFolderFromSheet = false;
            LibraryFolders.picked(a, kind, p, none ? null : data.getData());
            if (sheet && p != null && GameSheet.current != null) GameSheet.current.chooseBuildFolder(dev.peanuts.folders.FolderList.clean(p));
            return true;
        }
        if (request < REQ_KEYS || request > REQ_MOD_ZIP) return false;
        if (result != Activity.RESULT_OK || data == null || data.getData() == null) return true;
        Uri u = data.getData();
        if (request == REQ_KEYS) { copyKeys(a, u); return true; }
        if (request == REQ_FIRMWARE_ZIP) { pickedFirmwareZip(a, u); return true; }
        if (request == REQ_MOD_FOLDER) { dev.peanuts.settings.ModsSection.pickedFolder(a, u); return true; }
        if (request == REQ_MOD_ZIP) { dev.peanuts.settings.ModsSection.pickedZip(a, u, displayName(a, u)); return true; }
        if (request == REQ_SHEET_UPDATE || request == REQ_SHEET_DLC) {
            String p = Upstream.documentToPath(u);
            if (p == null || !new File(p).isFile()) { error(a, "请从手机存储中选择文件（不要用「最近」或云服务提供方），以便应用能通过路径打开它。"); return true; }
            if (GameSheet.current != null) GameSheet.current.picked(request, new File(p));
            return true;
        }
        String p = Upstream.treeToPath(u);
        if (p == null) { error(a, Upstream.refused(u)); return true; }
        switch (request) {
            case REQ_FIRMWARE:
                PeanutsPrefs.firmwareDir(a, p);
                // The importer opens the folder by its path, which needs All files access. Without it the read failed here, the dialog below asked for the
                // access, and nothing read the firmware again once it was given: the row stayed at "not added" (GitHub issue #42). The read now waits for it
                if (Environment.isExternalStorageManager()) extractFonts(a, p, null);
                else { firmwareTried = null; fontsState = "正在等待文件访问权限：为应用允许所有文件访问，即可读取固件。"; }
                break;
            default: return true;
        }
        if (!Environment.isExternalStorageManager()) askAccess(a, "应用需要所有文件访问权限才能读取 " + p + "。请允许，然后返回。");
        refreshRows();
        Library.changed(a);
        return true;
    }

    /**
     * Overnight's alarm: Android 14+ does not allow the app exact alarms by itself (12 and 13 do). Without them the queue waits in the background all day, which
     * Android 15+ may stop before the night (BuildService.nightAlarm)
     */
    static void askAlarms(Activity a) {
        if (dev.peanuts.build.BuildPipeline.exactAlarms(a)) return;
        new Sheet(a).setTitle("允许闹钟和提醒")
                .setMessage("“夜间”会设置闹钟于 " + dev.peanuts.build.BuildQueue.NIGHT_FROM + ":00，以便构建按时开始。请为该应用允许“闹钟与提醒”。 "
                        + "没有它，应用会在后台等待，Android 可能会在夜间之前终止该等待。")
                .setPositiveButton("打开设置", (d, w) -> {
                    try { a.startActivity(new Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, Uri.parse("package:" + a.getPackageName()))); }
                    catch (RuntimeException e) { Toasts.makeText(a, "此处的 Android 没有「闹钟和提醒」页面", Toast.LENGTH_LONG).show(); }
                }).setNegativeButton("稍后", null).show();
    }

    /** "Allow file access": why, and the button to the app's All files access page */
    static void askAccess(Activity a, String why) {
        new Sheet(a).setTitle("允许访问文件").setMessage(why).setPositiveButton("打开设置", (d, w) -> openAccessSettings(a)).setNegativeButton("稍后", null).show();
    }

    /** As upstream's MainActivity.openAccessSettings: the app's own All files access page, else the list */
    static void openAccessSettings(Activity a) {
        try {
            a.startActivity(new Intent(Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION, Uri.parse("package:" + a.getPackageName())));
        } catch (Exception e) {
            a.startActivity(new Intent(Settings.ACTION_MANAGE_ALL_FILES_ACCESS_PERMISSION));
        }
    }

    /**
     * The picked document → files/keys/prod.keys (through the content resolver: no path needed). With the importer in the build, the file is checked beside the
     * keys in the app first and takes their place only when the importer accepts it: a wrong file (not a prod.keys) changes nothing, and the keys the app had
     * are loaded again (the importer's check of the wrong file replaced them in the importer). Before, the wrong file took their place and builds failed
     */
    private static void copyKeys(Activity a, Uri u) {
        File out = PeanutsPrefs.keysFile(a);
        out.getParentFile().mkdirs();
        File tmp = new File(out.getPath() + "." + System.nanoTime() + ".tmp");   // one per pick: two picks at once never share it
        ImporterPort imp = ImporterPort.get();
        // the read too: a provider (a cloud one) can take seconds for the file, on the UI thread an ANR
        new Thread(() -> {
            try (InputStream in = a.getContentResolver().openInputStream(u); OutputStream o = new FileOutputStream(tmp)) {
                if (in == null) throw new IOException("the picker gave no file");
                byte[] buf = new byte[65536]; int n; long total = 0;
                while ((n = in.read(buf)) > 0) { o.write(buf, 0, n); total += n; if (total > 1 << 20) throw new IOException("that file is too large for a prod.keys"); }
            } catch (IOException | SecurityException e) { tmp.delete(); String why = "键： " + e.getMessage(); UI.post(() -> keysRefused(a, why)); return; }   // SecurityException: a grant the provider refused
            if (!imp.available()) {
                boolean moved = tmp.renameTo(out);
                if (!moved) tmp.delete();
                UI.post(() -> {
                    if (!moved) { error(a, "无法将密钥放入 " + out); return; }
                    SetupPage.keysRejected = false;
                    keysLanded(a);
                });
                return;
            }
            int r = imp.keys(tmp.getPath());
            String err = imp.lastError();
            boolean placed = r == 0 && tmp.renameTo(out);
            if (!placed) {
                tmp.delete();
                ImporterPort.Holder.KEYS_OK = false;   // the importer holds the wrong file's keys now: the app's own again, when it has them
                ImporterPort.ensureKeys(a);
            } else ImporterPort.Holder.KEYS_OK = true;
            UI.post(() -> {
                if (!placed) { keysRefused(a, "导入器拒绝的键： " + err); return; }
                SetupPage.keysRejected = false;
                Haptics.play(a.getWindow().getDecorView(), Haptics.Word.CLICK);
                Toasts.makeText(a, "密钥已加载", Toast.LENGTH_LONG).show();
                keysLanded(a);
            });
        }, "peanuts-keys").start();
    }

    /** A picked file that is not a prod.keys the app can read: nothing changed. The setup says so on its Keys step; elsewhere a dialog */
    private static void keysRefused(Activity a, String why) {
        android.util.Log.w("peanuts", why);
        if (SetupPage.needed(a)) { SetupPage.keysRejected = true; Haptics.play(a.getWindow().getDecorView(), Haptics.Word.REJECT); keysLanded(a); return; }
        error(a, "该文件不是应用能读取的 prod.keys。你的密钥未被更改。请从你自己的主机中选择 prod.keys，版本与你的固件相同。");
    }

    private static void keysLanded(Activity a) {
        // A firmware picked before the keys said "add your prod.keys first" and stayed so after the keys came, until it was picked a second time (seen on a
        // fresh install; GitHub issue #42 reads like it): with keys in the app it is read now
        if (PeanutsPrefs.hasKeys(a) && fontsState != null && fontsState.startsWith("未添加固件：请添加你的 prod.keys")) { fontsState = null; firmwareTried = null; }
        firmwareAfterAccess(a);
        refreshRows();
        if (GameSheet.current != null) GameSheet.current.keysChanged();
        Library.changed(a);
    }

    /** The firmware's shared fonts → files/firmware/fonts (the importer; a note when it is not in the build). source is a folder or a firmware .zip
     * path (nximport_firmware_fonts takes either); deleteAfter is a temp copy (pickedFirmwareZip, when the picked zip was not on local storage) to
     * remove once the importer is done with it, whichever way the extraction went, or null when source is a real picked path that stays as it is. */
    private static void extractFonts(Activity a, String source, File deleteAfter) {
        ImporterPort imp = ImporterPort.get();
        if (!imp.available()) {
            fontsState = "此构建中没有导入器：有导入器时才会读取固件。";
            refreshRows();
            if (deleteAfter != null) deleteAfter.delete();
            return;
        }
        fontsState = "正在读取固件…";
        refreshRows();
        File out = PeanutsPrefs.fontsDir(a);
        out.mkdirs();
        new Thread(() -> {
            // The importer reads the firmware's files with the user's keys: loaded here when this process has not loaded them yet (GitHub issues #18, #22: "keys not
            // loaded" unless prod.keys had been picked in the same session), and a plain line when there are none
            if (!ImporterPort.ensureKeys(a)) {
                if (deleteAfter != null) deleteAfter.delete();
                UI.post(() -> { fontsState = "未添加固件：请先添加 prod.keys（Keys，见上方）。届时会读取固件；若没有读取到，请再次选择。"; fontsLanded(a); });
                return;
            }
            int r = imp.firmwareFonts(source, out.getPath());
            String err = imp.lastError();
            if (r == 0) PeanutsPrefs.firmwareRead(a, FIRMWARE_READ);   // read whole: what this firmware lacks is not looked for again (addMissingFonts)
            if (deleteAfter != null) deleteAfter.delete();
            UI.post(() -> { fontsState = r == 0 ? null : "未添加固件： " + err
                    + "\n" + KEYS_FIRMWARE_GUIDANCE; fontsLanded(a); });
        }, "peanuts-fonts").start();
    }

    private static boolean triedMoreFonts;

    /**
     * What the importer takes from a firmware, counted up when it learns to take more: 1 the two fonts the games need, 2 the Chinese and Korean fonts and MiiModel
     * too, 3 AvatarImage too (the console's profile pictures). Kept after each read that worked (PeanutsPrefs.firmwareRead)
     */
    static final int FIRMWARE_READ = 3;

    /**
     * A firmware added before the app read its Chinese and Korean fonts, MiiModel and AvatarImage too (cjk_sc.ttf and the others beside standard.ttf: a game in
     * those languages drew "?" without them): read once more from the folder or zip it came from, when that is still there. Once per app process; nothing is
     * asked, and a firmware that is gone leaves the two fonts as they are (choosing the firmware again adds the rest). A firmware this importer has read already
     * is not read again, even when it lacks one of them (a firmware without AvatarImage was read at every cold start)
     */
    public static void addMissingFonts(Activity a) {
        if (triedMoreFonts) return;
        triedMoreFonts = true;
        if (PeanutsPrefs.firmwareRead(a) >= FIRMWARE_READ) return;
        File d = PeanutsPrefs.fontsDir(a);
        String src = PeanutsPrefs.firmwareDir(a);
        boolean haveAll = new File(d, "cjk_sc.ttf").isFile() && new File(PeanutsPrefs.miiModelDir(a), "ShapeHigh.dat").isFile()   // MiiModel too (the importer writes it beside the fonts)
                && dev.peanuts.users.FirmwarePictures.dir(a).isDirectory();   // the console's profile pictures too (Settings › Users), which the importer reads since then
        if (src == null || !new File(d, "standard.ttf").isFile() || haveAll || !src.startsWith("/") || !new File(src).exists()) return;
        extractFonts(a, src, null);
    }

    private static void fontsLanded(Activity a) {
        refreshRows();
        if (GameSheet.current != null) GameSheet.current.keysChanged();
        Library.changed(a);
    }

    /** The firmware .zip picker's result: a path on the phone's own storage needs no copy (the importer, native code, reads the zip straight from
     * disk by that path, same as the folder path); anything else (a cloud provider, an archive app's content provider) is copied into the app's
     * cache first — about 300 MB for a full firmware zip, so this runs off the UI thread — and deleted again once the importer is done with it. */
    private static void pickedFirmwareZip(Activity a, Uri u) {
        String local = Upstream.documentToPath(u);
        if (local != null && new File(local).isFile()) {
            PeanutsPrefs.firmwareDir(a, local);
            extractFonts(a, local, null);
            return;
        }
        fontsState = "正在复制固件 zip…";
        refreshRows();
        new Thread(() -> {
            File tmp = new File(a.getCacheDir(), "firmware_import.zip");
            long size = sizeOf(a, u);   // 0: the provider does not say
            try (InputStream in = a.getContentResolver().openInputStream(u); OutputStream o = new FileOutputStream(tmp)) {
                if (in == null) throw new IOException("the picker gave no file");
                byte[] buf = new byte[1 << 20]; int n; long total = 0, shown = 0;
                while ((n = in.read(buf)) > 0) {
                    o.write(buf, 0, n); total += n;
                    if (total > 8L << 30) throw new IOException("that file is too large for a firmware zip");
                    long now = android.os.SystemClock.elapsedRealtime();
                    if (now - shown >= 500) {   // from a cloud app a zip of 300 MB takes a while: the row says how far, twice a second
                        shown = now;
                        String line = "正在复制固件 zip， " + (total >> 20) + (size > 0 ? " of " + (size >> 20) : "") + " MB";
                        UI.post(() -> { if (fontsState != null && fontsState.startsWith("正在复制固件压缩包")) { fontsState = line; refreshRows(); } });
                    }
                }
            } catch (IOException | RuntimeException e) {   // RuntimeException: a SecurityException or a provider's own failure, off the main thread
                tmp.delete();
                UI.post(() -> { fontsState = "未添加固件：无法复制该 zip（" + e.getMessage() + ")"; refreshRows(); });
                return;
            }
            String name = displayName(a, u);
            UI.post(() -> { PeanutsPrefs.firmwareDir(a, name != null ? name : "一个固件 zip 文件"); extractFonts(a, tmp.getPath(), tmp); });
        }, "peanuts-firmware-copy").start();
    }

    /** The picked file's size from its provider, 0 when it does not say */
    private static long sizeOf(Activity a, Uri u) {
        try (android.database.Cursor c = a.getContentResolver().query(u, new String[] {android.provider.OpenableColumns.SIZE}, null, null, null)) {
            if (c != null && c.moveToFirst() && !c.isNull(0)) return Math.max(0, c.getLong(0));
        } catch (Exception ignored) { /* no size: the line counts up without one */ }
        return 0;
    }

    private static String displayName(Activity a, Uri u) {
        try (android.database.Cursor c = a.getContentResolver().query(u, null, null, null, null)) {
            if (c != null && c.moveToFirst()) {
                int i = c.getColumnIndex(android.provider.OpenableColumns.DISPLAY_NAME);
                if (i >= 0) return c.getString(i);
            }
        } catch (Exception ignored) { /* no name: the generic label is fine */ }
        return null;
    }

    /**
     * Settings › Library › Free up space: the original NSP/XCI of every game already built into a .nup (LibraryScanner.Title.originals), which the game no
     * longer needs to play or to rebuild. Deleted one by one after a confirmation that says what is lost: a later game update needs the original again (its
     * patch reads the base NCA's raw bytes, which the .nup does not keep). Only a READY title whose .nup is there and not empty, and only plain files. Before an
     * original goes, the game's icon is made sure of with the .nup (LibraryScanner.icon: inside it, else the PNG beside it), as the original may be its last source.
     */
    static void freeUpSpace(Activity a) {
        java.util.Set<String> protectedDirect = new java.util.HashSet<>();
        for (LibraryScanner.Title t : Library.titlesNow()) {
            if (t.base != null && t.base.isDirect()) protectedDirect.addAll(dev.peanuts.build.NspDirect.referencedFiles(t.base.file));
        }
        java.util.List<LibraryScanner.Title> ready = new java.util.ArrayList<>();
        for (LibraryScanner.Title t : Library.titlesNow()) {
            if (t.status != LibraryScanner.Status.READY || t.base == null || !t.base.isNup() || !t.base.file.isFile() || t.base.file.length() == 0) continue;
            for (LibraryScanner.Source s : t.originals) {
                if (s.file.isFile() && !protectedDirect.contains(dev.peanuts.build.NspDirect.canon(s.file))) { ready.add(t); break; }
            }
        }
        Sheet.Body box = new Sheet.Body(a);
        AlertDialog[] d = new AlertDialog[1];
        if (ready.isEmpty()) box.text("没有可释放的内容：已构建的游戏都没有在文件夹中保留其原始游戏文件（或者游戏库仍在扫描）。");
        else box.text("这些游戏已构建，因此无需原始备份即可游玩和重新构建。如果你要添加后续的游戏更新，请保留原始文件：更新只能应用到原始文件。");
        for (LibraryScanner.Title t : ready) {
            for (LibraryScanner.Source s : t.originals) {
                if (!s.file.isFile() || protectedDirect.contains(dev.peanuts.build.NspDirect.canon(s.file))) continue;
                File f = s.file;
                String size = String.format(java.util.Locale.ROOT, "%.1f GB", f.length() / 1e9);
                PUi.Setting[] row = new PUi.Setting[1];
                row[0] = new PUi.Setting(a, "🗑️", t.name.isEmpty() ? t.titleId : t.name, v -> PUi.confirmDanger(a, "删除原始备份？",
                        f.getName() + " (" + size + "）已删除。 " + (t.name.isEmpty() ? "游戏" : t.name) + " 会继续用已构建的副本游玩，并保留其存档。 "
                                + "要添加后续的游戏更新，您将需要再次使用此文件。", "删除", () -> {
                            // seconds for a large file on an SD card: the row says so and takes no second tap, which asked again and then could not delete
                            row[0].value("正在删除 " + f.getName() + "…");
                            row[0].view.setEnabled(false);
                            row[0].view.setAlpha(0.6f);
                            new Thread(() -> {
                            LibraryScanner.icon(a, t);   // the icon with the .nup first, while its source is still there (a .nup made before issue #158 carries none)
                            boolean ok = f.isFile() && t.base.file.isFile() && t.base.file.length() > 0 && f.delete();   // the built copy checked again just before
                            UI.post(() -> {
                                if (a.isFinishing() || a.isDestroyed()) return;
                                Toasts.makeText(a, ok ? "已删除 " + f.getName() + ", " + size + " 已释放" : "无法删除 " + f.getName(), Toast.LENGTH_LONG).show();
                                if (d[0] != null) d[0].dismiss();
                                Library.rescan(a);
                            });
                        }, "peanuts-free-space").start();
                        }))
                        .value(PUi.joined("原始 " + size, f.getName()));
                box.row(row[0].view);
            }
        }
        d[0] = PUi.sheet(a, "释放空间", box).setPositiveButton("完成", null).show();
    }

    static void error(Activity a, String msg) { if (a.isFinishing() || a.isDestroyed()) return; Haptics.play(a.getWindow().getDecorView(), Haptics.Word.REJECT); new Sheet(a).setTitle("游戏库").setMessage(msg).setPositiveButton("确定", null).show(); }
}
