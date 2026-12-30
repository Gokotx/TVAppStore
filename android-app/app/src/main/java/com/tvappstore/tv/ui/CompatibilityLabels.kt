package com.tvappstore.tv.ui

import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import com.tvappstore.tv.data.model.CompatibilityLevel
import com.tvappstore.tv.ui.i18n.AppLanguage
import com.tvappstore.tv.ui.theme.TvColors

object CompatibilityLabels {
    fun title(level: CompatibilityLevel, language: AppLanguage): String = when (language) {
        AppLanguage.ZH -> when (level) {
            CompatibilityLevel.T1 -> "专为 Android TV 设计"
            CompatibilityLevel.T2 -> "已针对电视界面优化"
            CompatibilityLevel.T3 -> "可在电视运行（部分依赖鼠标或触摸）"
            CompatibilityLevel.T4 -> "尚未经过真实设备验证"
            CompatibilityLevel.T5 -> "当前设备不兼容"
        }
        AppLanguage.EN -> when (level) {
            CompatibilityLevel.T1 -> "Designed for Android TV"
            CompatibilityLevel.T2 -> "Optimized for TV screens"
            CompatibilityLevel.T3 -> "Runs on TV (may need a mouse or touch)"
            CompatibilityLevel.T4 -> "Not yet verified on a real device"
            CompatibilityLevel.T5 -> "Not compatible with this device"
        }
    }

    fun shortLabel(level: CompatibilityLevel, language: AppLanguage): String = when (language) {
        AppLanguage.ZH -> when (level) {
            CompatibilityLevel.T1 -> "原生电视"
            CompatibilityLevel.T2 -> "电视优化"
            CompatibilityLevel.T3 -> "基础可用"
            CompatibilityLevel.T4 -> "待验证"
            CompatibilityLevel.T5 -> "不兼容"
        }
        AppLanguage.EN -> when (level) {
            CompatibilityLevel.T1 -> "Native TV"
            CompatibilityLevel.T2 -> "TV Optimized"
            CompatibilityLevel.T3 -> "Runs on TV"
            CompatibilityLevel.T4 -> "Unverified"
            CompatibilityLevel.T5 -> "Incompatible"
        }
    }

    fun badge(level: CompatibilityLevel, language: AppLanguage): String = when (language) {
        AppLanguage.ZH -> when (level) {
            CompatibilityLevel.T1 -> "T1 · 原生电视"
            CompatibilityLevel.T2 -> "T2 · 电视优化"
            CompatibilityLevel.T3 -> "T3 · 基本可运行"
            CompatibilityLevel.T4 -> "T4 · 待验证"
            CompatibilityLevel.T5 -> "T5 · 不兼容"
        }
        AppLanguage.EN -> when (level) {
            CompatibilityLevel.T1 -> "T1 · Native TV"
            CompatibilityLevel.T2 -> "T2 · TV Optimized"
            CompatibilityLevel.T3 -> "T3 · Runs on TV"
            CompatibilityLevel.T4 -> "T4 · Unverified"
            CompatibilityLevel.T5 -> "T5 · Incompatible"
        }
    }

    data class LevelSpec(
        val level: CompatibilityLevel,
        val name: String,
        val detail: String,
        val basis: String,
    )

    fun levelSpecs(language: AppLanguage): List<LevelSpec> = when (language) {
        AppLanguage.ZH -> listOf(
            LevelSpec(
                level = CompatibilityLevel.T1,
                name = "原生电视（T1）",
                detail = "专为大屏与遥控器设计，方向键与桌面入口体验完整。",
                basis = "配置声明支持电视桌面且不依赖触摸屏",
            ),
            LevelSpec(
                level = CompatibilityLevel.T2,
                name = "电视优化（T2）",
                detail = "已针对电视界面做过适配，常规遥控器即可顺畅操作。",
                basis = "包含电视界面适配标识或横幅图标声明",
            ),
            LevelSpec(
                level = CompatibilityLevel.T3,
                name = "基础可用（T3）",
                detail = "可以在电视上安装运行，但部分页面可能需要鼠标辅助。",
                basis = "面向通用安卓设备，电视专属声明不完整",
            ),
            LevelSpec(
                level = CompatibilityLevel.T4,
                name = "待验证（T4）",
                detail = "暂无足够的公开适配信息，建议按需安装并自行测试。",
                basis = "未检测到明确的电视支持配置或真机记录",
            ),
            LevelSpec(
                level = CompatibilityLevel.T5,
                name = "不兼容（T5）",
                detail = "暂不适合在电视上运行，可能无法启动或无法操作。",
                basis = "检测到强依赖触摸、手机硬件或架构不匹配",
            ),
        )
        AppLanguage.EN -> listOf(
            LevelSpec(
                level = CompatibilityLevel.T1,
                name = "Native TV (T1)",
                detail = "Built for large screens and remotes, with full D-pad and home-screen support.",
                basis = "Declares a TV launcher entry and does not require a touchscreen",
            ),
            LevelSpec(
                level = CompatibilityLevel.T2,
                name = "TV Optimized (T2)",
                detail = "Adapted for TV interfaces and usable with a standard remote.",
                basis = "Includes TV interface flags or a banner declaration",
            ),
            LevelSpec(
                level = CompatibilityLevel.T3,
                name = "Runs on TV (T3)",
                detail = "Can be installed on a TV, but some screens may need a mouse.",
                basis = "Built for generic Android devices; TV-specific declarations are incomplete",
            ),
            LevelSpec(
                level = CompatibilityLevel.T4,
                name = "Unverified (T4)",
                detail = "Not enough public compatibility information; test it yourself if needed.",
                basis = "No clear TV support configuration or device report detected",
            ),
            LevelSpec(
                level = CompatibilityLevel.T5,
                name = "Incompatible (T5)",
                detail = "Not suitable for TV yet; it may not launch or respond to input.",
                basis = "Heavily relies on touch or phone hardware, or targets an unsupported ABI",
            ),
        )
    }

    fun friendlySummary(level: CompatibilityLevel, language: AppLanguage): String = when (language) {
        AppLanguage.ZH -> when (level) {
            CompatibilityLevel.T1 -> "适合电视大屏直接安装，遥控器操作体验完整。"
            CompatibilityLevel.T2 -> "已针对大屏显示做过优化，常规遥控器即可顺畅使用。"
            CompatibilityLevel.T3 -> "可以在电视上运行，但部分页面或按钮可能需要外接鼠标辅助。"
            CompatibilityLevel.T4 -> "暂未收集到足够的电视适配信息，建议安装后自行测试。"
            CompatibilityLevel.T5 -> "暂不适配当前电视设备，可能无法正常启动或操作。"
        }
        AppLanguage.EN -> when (level) {
            CompatibilityLevel.T1 -> "Ready for the big screen, with a complete remote-control experience."
            CompatibilityLevel.T2 -> "Optimized for large displays and comfortable with a standard remote."
            CompatibilityLevel.T3 -> "Runs on TV, but some screens or buttons may need a mouse."
            CompatibilityLevel.T4 -> "Not enough TV compatibility data yet; test it on your device after installing."
            CompatibilityLevel.T5 -> "Not compatible with this TV yet; it may not launch or respond."
        }
    }

    fun friendlyEvidence(raw: String, language: AppLanguage): String {
        val text = raw.lowercase()
        return when (language) {
            AppLanguage.ZH -> when {
                "leanback_launcher" in text -> "支持在电视桌面直接显示并启动，无需额外工具。"
                "leanback" in text && "required" in text -> "官方明确标记支持 Android TV 大屏设备。"
                "leanback" in text -> "检测到电视大屏适配声明，界面更适合远距离观看。"
                "touchscreen" in text -> "不依赖触摸屏，普通遥控器就能完成主要操作。"
                "banner" in text -> "提供电视桌面横幅图标，大屏视觉展示更清晰。"
                "apk" in text && "arm" in text -> "提供常见电视芯片架构安装包，可直接安装。"
                else -> raw
                    .replace(Regex("https?://\\S+"), "")
                    .replace(Regex("[()（）]\\s*"), "")
                    .replace("AndroidManifest.xml", "应用配置")
                    .replace("Manifest", "应用配置")
                    .trim()
                    .ifBlank { "已完成基础兼容性检测。" }
            }
            AppLanguage.EN -> when {
                "leanback_launcher" in text -> "Shows up and launches directly from the TV home screen."
                "leanback" in text && "required" in text -> "Officially marked as supporting Android TV devices."
                "leanback" in text -> "Declares TV screen support for easier viewing from a distance."
                "touchscreen" in text -> "Does not require a touchscreen; a standard remote is enough."
                "banner" in text -> "Provides a TV home-screen banner for clearer large-screen presentation."
                "apk" in text && "arm" in text -> "Provides an APK for common TV chip architectures."
                else -> raw
                    .replace(Regex("https?://\\S+"), "")
                    .replace(Regex("\\(\\)\\s*"), "")
                    .replace("AndroidManifest.xml", "app configuration")
                    .replace("Manifest", "app configuration")
                    .trim()
                    .ifBlank { "Basic compatibility checks completed." }
            }
        }
    }

    @Composable
    fun color(level: CompatibilityLevel): Color = when (level) {
        CompatibilityLevel.T1, CompatibilityLevel.T2 -> TvColors.CompatGood
        CompatibilityLevel.T3, CompatibilityLevel.T4 -> TvColors.CompatWarn
        CompatibilityLevel.T5 -> TvColors.CompatBad
    }

    /**
     * Permissions worth calling out on the detail page (privacy / install / device
     * control). Everything else is tucked into the "More" popup so the card stays short
     * and D-pad navigation never gets stuck in a long list.
     */
    private val sensitivePermissions = setOf(
        "RECORD_AUDIO",
        "CAMERA",
        "ACCESS_FINE_LOCATION",
        "ACCESS_COARSE_LOCATION",
        "ACCESS_BACKGROUND_LOCATION",
        "READ_CONTACTS",
        "READ_SMS",
        "READ_PHONE_STATE",
        "READ_CALL_LOG",
        "CALL_PHONE",
        "READ_EXTERNAL_STORAGE",
        "WRITE_EXTERNAL_STORAGE",
        "MANAGE_EXTERNAL_STORAGE",
        "READ_MEDIA_VIDEO",
        "READ_MEDIA_AUDIO",
        "READ_MEDIA_IMAGES",
        "READ_MEDIA_VISUAL_USER_SELECTED",
        "REQUEST_INSTALL_PACKAGES",
        "SYSTEM_ALERT_WINDOW",
        "QUERY_ALL_PACKAGES",
        "POST_NOTIFICATIONS",
        "BLUETOOTH",
        "BLUETOOTH_CONNECT",
        "BLUETOOTH_SCAN",
        "CAPTURE_AUDIO_OUTPUT",
        "CAPTURE_VIDEO_OUTPUT",
    )

    fun isSensitivePermission(raw: String): Boolean =
        raw.substringAfterLast('.').uppercase() in sensitivePermissions

    private data class PermissionCopy(val zhTitle: String, val zhDesc: String, val enTitle: String, val enDesc: String)

    private val permissionCopy: Map<String, PermissionCopy> = buildMap {
        fun addPerm(
            short: String,
            zhTitle: String,
            zhDesc: String,
            enTitle: String,
            enDesc: String,
        ) = put(short, PermissionCopy(zhTitle, zhDesc, enTitle, enDesc))

        addPerm("INTERNET", "访问网络", "加载在线内容与更新应用数据", "Access the internet", "Load online content and update app data")
        addPerm("ACCESS_NETWORK_STATE", "查看网络状态", "检测网络连接是否可用", "View network status", "Check whether a network connection is available")
        addPerm("CHANGE_NETWORK_STATE", "切换网络状态", "管理网络连接的切换", "Change network state", "Manage network connection changes")
        addPerm("ACCESS_WIFI_STATE", "查看 Wi‑Fi 状态", "识别当前局域网连接信息", "View Wi‑Fi status", "Identify the current local network connection")
        addPerm("CHANGE_WIFI_STATE", "切换 Wi‑Fi 状态", "开启或关闭 Wi‑Fi 连接", "Change Wi‑Fi state", "Turn Wi‑Fi on or off")
        addPerm("CHANGE_WIFI_MULTICAST_STATE", "接收局域网组播", "发现局域网内的投屏与媒体设备", "Receive local multicast", "Discover cast and media devices on the local network")
        addPerm("ACCESS_LOCAL_NETWORK", "访问本地网络", "连接同一局域网内的设备", "Access local network", "Connect to devices on the same local network")
        addPerm("NEARBY_WIFI_DEVICES", "发现附近设备", "连接附近的投屏或网络设备", "Discover nearby devices", "Connect to nearby cast or network devices")
        addPerm("WAKE_LOCK", "保持屏幕常亮", "播放视频或串流时防止自动休眠", "Keep screen awake", "Prevent sleep during video playback or streaming")
        addPerm("RECEIVE_BOOT_COMPLETED", "开机自启动", "电视重启后恢复桌面或后台服务", "Start on boot", "Restore the launcher or background services after TV restart")
        addPerm("READ_EXTERNAL_STORAGE", "读取本地文件", "浏览并播放 U 盘或本地存储的媒体", "Read local files", "Browse and play media from USB drives or local storage")
        addPerm("READ_MEDIA_VIDEO", "读取本地文件", "浏览并播放 U 盘或本地存储的媒体", "Read local files", "Browse and play media from USB drives or local storage")
        addPerm("READ_MEDIA_AUDIO", "读取本地文件", "浏览并播放 U 盘或本地存储的媒体", "Read local files", "Browse and play media from USB drives or local storage")
        addPerm("READ_MEDIA_IMAGES", "读取本地文件", "浏览并播放 U 盘或本地存储的媒体", "Read local files", "Browse and play media from USB drives or local storage")
        addPerm("READ_MEDIA_VISUAL_USER_SELECTED", "读取本地文件", "浏览并播放 U 盘或本地存储的媒体", "Read local files", "Browse and play media from USB drives or local storage")
        addPerm("WRITE_EXTERNAL_STORAGE", "管理本地文件", "保存缓存、字幕或管理本地目录", "Manage local files", "Save caches, subtitles, or manage local folders")
        addPerm("MANAGE_EXTERNAL_STORAGE", "管理本地文件", "保存缓存、字幕或管理本地目录", "Manage local files", "Save caches, subtitles, or manage local folders")
        addPerm("FOREGROUND_SERVICE", "后台运行服务", "切换应用时保持播放或连接不断开", "Run background services", "Keep playback or connections alive when switching apps")
        addPerm("FOREGROUND_SERVICE_MEDIA_PLAYBACK", "后台运行服务", "切换应用时保持播放或连接不断开", "Run background services", "Keep playback or connections alive when switching apps")
        addPerm("FOREGROUND_SERVICE_DATA_SYNC", "后台同步数据", "在后台同步应用数据", "Sync data in background", "Sync app data while running in the background")
        addPerm("FOREGROUND_SERVICE_SPECIAL_USE", "后台特殊用途服务", "为特定功能保持后台运行", "Run special foreground service", "Keep a specialized feature running in the background")
        addPerm("FOREGROUND_SERVICE_CONNECTED_DEVICE", "连接设备后台服务", "保持与遥控器、手柄等设备的连接", "Connected device service", "Stay connected to remotes, gamepads, or other devices")
        addPerm("FOREGROUND_SERVICE_MICROPHONE", "后台使用麦克风", "在后台持续接收语音输入", "Background microphone", "Receive voice input while running in the background")
        addPerm("FOREGROUND_SERVICE_MEDIA_PROJECTION", "后台录制屏幕", "在后台进行投屏或屏幕采集", "Background screen capture", "Cast or capture the screen in the background")
        addPerm("RECORD_AUDIO", "使用麦克风", "用于语音搜索或音频输入", "Use microphone", "Used for voice search or audio input")
        addPerm("MODIFY_AUDIO_SETTINGS", "调节音频设置", "适配外接音响、蓝牙或音轨输出", "Adjust audio settings", "Support external speakers, Bluetooth, or audio track output")
        addPerm("BLUETOOTH", "蓝牙连接", "连接手柄、耳机或遥控器等外设", "Bluetooth access", "Connect gamepads, headphones, remotes, and other accessories")
        addPerm("BLUETOOTH_CONNECT", "蓝牙连接", "连接手柄、耳机或遥控器等外设", "Bluetooth access", "Connect gamepads, headphones, remotes, and other accessories")
        addPerm("BLUETOOTH_SCAN", "蓝牙连接", "连接手柄、耳机或遥控器等外设", "Bluetooth access", "Connect gamepads, headphones, remotes, and other accessories")
        addPerm("BLUETOOTH_ADMIN", "蓝牙连接", "连接手柄、耳机或遥控器等外设", "Bluetooth access", "Connect gamepads, headphones, remotes, and other accessories")
        addPerm("BLUETOOTH_ADVERTISE", "蓝牙广播", "向附近蓝牙设备广播本机", "Advertise over Bluetooth", "Make this device visible to nearby Bluetooth devices")
        addPerm("REQUEST_INSTALL_PACKAGES", "安装应用包", "允许从应用内发起 APK 安装", "Install app packages", "Allow launching APK installation from within the app")
        addPerm("REQUEST_DELETE_PACKAGES", "请求卸载应用", "卸载应用时向系统发起请求", "Request app removal", "Ask the system to uninstall apps")
        addPerm("INSTALL_PACKAGES", "安装应用包", "允许从应用内发起 APK 安装", "Install app packages", "Allow launching APK installation from within the app")
        addPerm("UPDATE_PACKAGES_WITHOUT_USER_ACTION", "静默更新应用", "无需确认即可更新应用包", "Update apps silently", "Update app packages without user confirmation")
        addPerm("SYSTEM_ALERT_WINDOW", "悬浮窗显示", "在画面上层显示状态或快捷控制", "Display overlays", "Show status or quick controls over other apps")
        addPerm("POST_NOTIFICATIONS", "显示通知", "提示更新或任务完成状态", "Show notifications", "Notify about updates or completed tasks")
        addPerm("VIBRATE", "震动反馈", "提供按键或交互震动提示", "Haptic feedback", "Provide vibration feedback for keys or interactions")
        addPerm("QUERY_ALL_PACKAGES", "读取已安装应用", "用于桌面启动器展示应用列表", "Read installed apps", "Let launchers list installed applications")
        addPerm("PACKAGE_USAGE_STATS", "读取应用使用情况", "用于统计或展示应用使用记录", "Read app usage data", "Used for usage stats or app history")
        addPerm("KILL_BACKGROUND_PROCESSES", "结束后台进程", "释放内存或关闭后台应用", "Stop background processes", "Free memory or close background apps")
        addPerm("WRITE_SECURE_SETTINGS", "修改系统设置", "调整电视系统的安全设置项", "Modify system settings", "Change protected system settings on the TV")
        addPerm("WRITE_SETTINGS", "修改系统设置", "调整亮度、音量等系统选项", "Modify system settings", "Change system options such as brightness or volume")
        addPerm("WRITE_EPG_DATA", "写入节目单数据", "保存电子节目指南（EPG）信息", "Write EPG data", "Save electronic program guide information")
        addPerm("READ_EPG_DATA", "读取节目单数据", "读取电子节目指南（EPG）信息", "Read EPG data", "Read electronic program guide information")
        addPerm("ACCESS_VIDEO_DATA", "读取视频数据", "读取节目与视频的附加信息", "Read video data", "Read extra information about programs and videos")
        addPerm("READ_TV_LISTINGS", "读取电视节目单", "访问电视直播频道与节目信息", "Read TV listings", "Access live TV channels and program info")
        addPerm("ACCESS_FINE_LOCATION", "获取位置信息", "用于地区内容、天气或附近设备功能", "Access location", "Used for regional content, weather, or nearby devices")
        addPerm("ACCESS_COARSE_LOCATION", "获取位置信息", "用于地区内容、天气或附近设备功能", "Access location", "Used for regional content, weather, or nearby devices")
        addPerm("ACCESS_BACKGROUND_LOCATION", "后台获取位置", "在后台访问位置信息", "Background location", "Access location while running in the background")
        addPerm("SCHEDULE_EXACT_ALARM", "定时提醒", "用于节目提醒或定时任务", "Schedule exact alarms", "Used for program reminders or scheduled tasks")
        addPerm("USE_EXACT_ALARM", "定时提醒", "用于节目提醒或定时任务", "Schedule exact alarms", "Used for program reminders or scheduled tasks")
        addPerm("USE_FULL_SCREEN_INTENT", "全屏通知", "提醒或来电时显示全屏界面", "Full-screen notifications", "Show full-screen alerts for reminders or calls")
        addPerm("REQUEST_IGNORE_BATTERY_OPTIMIZATIONS", "忽略电池优化", "避免后台播放或服务被系统中断", "Ignore battery optimization", "Prevent playback or background services from being interrupted")
        addPerm("CAMERA", "使用摄像头", "用于视频通话、扫码或拍摄", "Use camera", "Used for video calls, scanning, or capture")
        addPerm("READ_CONTACTS", "读取联系人", "用于账号同步或联系人相关功能", "Read contacts", "Used for account sync or contacts features")
        addPerm("READ_PHONE_STATE", "读取设备状态", "识别设备信息与通话状态", "Read device status", "Identify device and call state")
        addPerm("READ_CALENDAR", "读取日历", "用于节目提醒或日程展示", "Read calendar", "Used for reminders or schedule display")
        addPerm("GET_ACCOUNTS", "读取账号", "用于登录或同步账号", "Read accounts", "Used for sign-in or account sync")
        addPerm("USE_BIOMETRIC", "生物识别", "用于指纹或人脸验证", "Biometric authentication", "Used for fingerprint or face verification")
        addPerm("USE_FINGERPRINT", "生物识别", "用于指纹验证", "Fingerprint authentication", "Used for fingerprint verification")
        addPerm("EXPAND_STATUS_BAR", "展开状态栏", "用于快速查看系统通知", "Expand status bar", "Quickly view system notifications")
        addPerm("BIND_ACCESSIBILITY_SERVICE", "无障碍服务", "用于辅助操作电视界面", "Accessibility service", "Used to assist with TV interface control")
        addPerm("BIND_DREAM_SERVICE", "屏保服务", "作为电视屏保或待机画面运行", "Screensaver service", "Run as a TV screensaver or ambient display")
        addPerm("SET_WALLPAPER", "设置壁纸", "更改电视主屏幕背景", "Set wallpaper", "Change the home screen background")
        addPerm("SET_WALLPAPER_HINTS", "设置壁纸尺寸", "调整壁纸在大屏上的显示尺寸", "Set wallpaper size", "Adjust how wallpapers fit the TV screen")
        addPerm("INSTALL_SHORTCUT", "创建桌面快捷方式", "在主屏幕添加快捷入口", "Add home shortcuts", "Add shortcuts to the home screen")
        addPerm("AD_ID", "广告标识符", "用于广告归因与统计", "Advertising ID", "Used for ad attribution and measurement")
        addPerm("FOREGROUND_SERVICE", "后台运行服务", "切换应用时保持播放或连接不断开", "Run background services", "Keep playback or connections alive when switching apps")
    }

    fun friendlyPermission(raw: String, language: AppLanguage): Pair<String, String> {
        val short = raw.substringAfterLast('.').uppercase()
        val copy = permissionCopy[short]
        if (copy != null) {
            return if (language == AppLanguage.ZH) copy.zhTitle to copy.zhDesc else copy.enTitle to copy.enDesc
        }
        val pretty = short.replace('_', ' ').lowercase().replaceFirstChar { it.uppercase() }
        val fallbackDesc = if (language == AppLanguage.ZH) "系统运行所需权限" else "Required for system operation"
        return pretty to fallbackDesc
    }
}
