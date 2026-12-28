package com.tvappstore.tv.ui

import androidx.compose.ui.graphics.Color
import com.tvappstore.tv.data.model.CompatibilityLevel
import com.tvappstore.tv.ui.theme.TvColors

object CompatibilityLabels {
    fun title(level: CompatibilityLevel): String = when (level) {
        CompatibilityLevel.T1 -> "专为 Android TV 设计"
        CompatibilityLevel.T2 -> "已针对电视界面优化"
        CompatibilityLevel.T3 -> "可在电视运行（部分依赖鼠标或触摸）"
        CompatibilityLevel.T4 -> "尚未经过真实设备验证"
        CompatibilityLevel.T5 -> "当前设备不兼容"
    }

    fun shortLabel(level: CompatibilityLevel): String = when (level) {
        CompatibilityLevel.T1 -> "原生电视"
        CompatibilityLevel.T2 -> "电视优化"
        CompatibilityLevel.T3 -> "基础可用"
        CompatibilityLevel.T4 -> "待验证"
        CompatibilityLevel.T5 -> "不兼容"
    }

    fun badge(level: CompatibilityLevel): String = when (level) {
        CompatibilityLevel.T1 -> "T1 · 原生电视"
        CompatibilityLevel.T2 -> "T2 · 电视优化"
        CompatibilityLevel.T3 -> "T3 · 基本可运行"
        CompatibilityLevel.T4 -> "T4 · 待验证"
        CompatibilityLevel.T5 -> "T5 · 不兼容"
    }

    data class LevelSpec(
        val level: CompatibilityLevel,
        val name: String,
        val detail: String,
        val basis: String,
    )

    val levelSpecs: List<LevelSpec> = listOf(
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

    fun friendlySummary(level: CompatibilityLevel): String = when (level) {
        CompatibilityLevel.T1 -> "适合电视大屏直接安装，遥控器操作体验完整。"
        CompatibilityLevel.T2 -> "已针对大屏显示做过优化，常规遥控器即可顺畅使用。"
        CompatibilityLevel.T3 -> "可以在电视上运行，但部分页面或按钮可能需要外接鼠标辅助。"
        CompatibilityLevel.T4 -> "暂未收集到足够的电视适配信息，建议安装后自行测试。"
        CompatibilityLevel.T5 -> "暂不适配当前电视设备，可能无法正常启动或操作。"
    }

    fun friendlyEvidence(raw: String): String {
        val text = raw.lowercase()
        return when {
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
    }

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

    fun friendlyPermission(raw: String): Pair<String, String> {
        val short = raw.substringAfterLast('.').uppercase()
        return when (short) {
            "INTERNET" -> "访问网络" to "加载在线内容与更新应用数据"
            "ACCESS_NETWORK_STATE" -> "查看网络状态" to "检测网络连接是否可用"
            "ACCESS_WIFI_STATE" -> "查看 Wi‑Fi 状态" to "识别当前局域网连接信息"
            "WAKE_LOCK" -> "保持屏幕常亮" to "播放视频或串流时防止自动休眠"
            "RECEIVE_BOOT_COMPLETED" -> "开机自启动" to "电视重启后恢复桌面或后台服务"
            "READ_EXTERNAL_STORAGE", "READ_MEDIA_VIDEO", "READ_MEDIA_AUDIO", "READ_MEDIA_IMAGES" ->
                "读取本地文件" to "浏览并播放 U 盘或本地存储的媒体"
            "WRITE_EXTERNAL_STORAGE", "MANAGE_EXTERNAL_STORAGE" ->
                "管理本地文件" to "保存缓存、字幕或管理本地目录"
            "FOREGROUND_SERVICE", "FOREGROUND_SERVICE_MEDIA_PLAYBACK" ->
                "后台运行服务" to "切换应用时保持播放或连接不断开"
            "RECORD_AUDIO" -> "使用麦克风" to "用于语音搜索或音频输入"
            "MODIFY_AUDIO_SETTINGS" -> "调节音频设置" to "适配外接音响、蓝牙或音轨输出"
            "BLUETOOTH", "BLUETOOTH_CONNECT", "BLUETOOTH_SCAN" ->
                "蓝牙连接" to "连接手柄、耳机或遥控器等外设"
            "REQUEST_INSTALL_PACKAGES" -> "安装应用包" to "允许从应用内发起 APK 安装"
            "SYSTEM_ALERT_WINDOW" -> "悬浮窗显示" to "在画面上层显示状态或快捷控制"
            "POST_NOTIFICATIONS" -> "显示通知" to "提示更新或任务完成状态"
            "VIBRATE" -> "震动反馈" to "提供按键或交互震动提示"
            "QUERY_ALL_PACKAGES" -> "读取已安装应用" to "用于桌面启动器展示应用列表"
            else -> short.replace('_', ' ').lowercase().replaceFirstChar { it.uppercase() } to "系统运行所需权限"
        }
    }}
