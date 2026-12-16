package cn.edu.haust.campusassistant.ui.screen

import kotlin.math.abs
import cn.edu.haust.campusassistant.feature.notices.CollegeSource
import cn.edu.haust.campusassistant.feature.notices.NoticeRegistry

internal const val ONBOARDING_COLLEGE_LIMIT = NoticeRegistry.MAX_SUBSCRIBED_COLLEGES
internal val ONBOARDING_STEPS = listOf(
    "你好，科小喵" to "河南科技大学校园助手，先挑一个顺眼的外观和常驻校区。",
    "校园日常，一屏搞定" to "从查课表、找充电桩到下复习资料、取快递，全都就手好用。",
    "订阅你的学院通知" to "勾选所属学院（最多 $ONBOARDING_COLLEGE_LIMIT 个），全校与学院重要通知第一时间直达。",
    "开启有条不紊的校园生活" to "绑定校园账号同步真实课表、电费与成绩，也可以先体验示例数据。",
)

internal data class OnboardingCampus(val id: String, val label: String, val subtitle: String)
internal val ONBOARDING_CAMPUSES = listOf(
    OnboardingCampus("kaiyuan", "开元校区", "公教 / 图书馆 / 乾嘉菁德生活区"),
    OnboardingCampus("xiyuan", "西苑校区", "1–11 号楼 / 天桥操场 / 南北苑"),
)

internal data class OnboardingFeature(val title: String, val description: String)
internal val CORE_CARDS = listOf(
    OnboardingFeature("双校区 3D 地图 + 取件快码", "离线查建筑、空教室、快递点与澡堂；淘宝/拼多多/京东等驿站一键亮身份码。"),
    OnboardingFeature("四平台充电桩 + 灵动岛", "聚合双新/乐摇摇/大功率快充实时插口明细、步行测距、后台空闲提醒与实况胶囊。"),
    OnboardingFeature("学习通 + 河科汇资料库", "作业考试提醒合一，内置 9 大学科 PDF/DOCX 在线预览、AI 专区与 GPA 计算器。"),
    OnboardingFeature("原生课程实况窗与推送", "课前倒计时、上课实时进度条、自动勿扰与每日 12:00 校园通知汇总。"),
)
internal val ONBOARDING_TRUST = listOf(
    OnboardingFeature("凭据本机加密", "使用 Android Keystore 硬件加密存储，随时可一键清除。"),
    OnboardingFeature("双电费与校园卡", "空调/宿舍电费、校园卡余额与低电预警一屏掌握。"),
    OnboardingFeature("零广告纯净体验", "本地离线优先，弱网或断网时依旧秒开课表与地图。"),
)

internal fun onboardingStep(value: Int) = value.coerceIn(0, ONBOARDING_STEPS.lastIndex)

internal fun onboardingSwipe(current: Int, dx: Float, dy: Float): Int =
    if (abs(dx) < 56f || abs(dx) <= abs(dy) * 1.4f) onboardingStep(current)
    else onboardingStep(current + if (dx < 0f) 1 else -1)

internal fun onboardingColleges(ids: Collection<String>, valid: Set<String>): List<String> =
    ids.map(String::trim).filter { it in valid }.distinct().take(ONBOARDING_COLLEGE_LIMIT)

internal fun toggleOnboardingCollege(current: List<String>, id: String, valid: Set<String>): List<String> {
    val selected = onboardingColleges(current, valid)
    if (id !in valid) return selected
    if (id in selected) return selected - id
    if (selected.size >= ONBOARDING_COLLEGE_LIMIT) return selected
    return selected + id
}

internal fun filterOnboardingColleges(colleges: List<CollegeSource>, query: String): List<CollegeSource> {
    val needle = query.trim()
    return if (needle.isEmpty()) colleges else colleges.filter {
        it.shortName.contains(needle) || it.id.contains(needle, ignoreCase = true)
    }
}

internal enum class OnboardingExit { CONTINUE, ACCOUNT, DEMO }

internal fun onboardingExit(replay: Boolean, bindAccount: Boolean): OnboardingExit = when {
    replay -> OnboardingExit.CONTINUE
    bindAccount -> OnboardingExit.ACCOUNT
    else -> OnboardingExit.DEMO
}
