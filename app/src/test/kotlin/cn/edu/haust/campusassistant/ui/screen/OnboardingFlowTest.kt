package cn.edu.haust.campusassistant.ui.screen

import org.junit.Assert.*
import org.junit.Test
import cn.edu.haust.campusassistant.feature.notices.NoticeRegistry

class OnboardingFlowTest {
    @Test
    fun fourStepsUseTheReferenceTextInOrder() {
        assertEquals(listOf(
            "你好，科小喵" to "河南科技大学校园助手，先挑一个顺眼的外观和常驻校区。",
            "校园日常，一屏搞定" to "从查课表、找充电桩到取快递、查空教室，全都就手好用。",
            "订阅你的学院通知" to "勾选所属学院（最多 5 个），全校与学院重要通知第一时间直达。",
            "开启有条不紊的校园生活" to "绑定校园账号同步真实课表、电费与成绩，也可以先体验示例数据。",
        ), ONBOARDING_STEPS)
        // 全局默认西苑：引导页校区顺序西苑在前，开元需用户显式选择
        assertEquals(listOf("xiyuan", "kaiyuan"), ONBOARDING_CAMPUSES.map { it.id })
        assertEquals(4, CORE_CARDS.size)
        assertEquals(3, ONBOARDING_TRUST.size)
    }

    @Test
    fun swipeRequiresTheReferenceDistanceAndDirection() {
        assertEquals(2, onboardingSwipe(1, -57f, 15f))
        assertEquals(0, onboardingSwipe(1, 88f, 15f))
        assertEquals(1, onboardingSwipe(1, -55f, 0f))
        assertEquals(1, onboardingSwipe(1, -100f, 90f))
        assertEquals(3, onboardingSwipe(3, -120f, 0f))
        assertEquals(0, onboardingSwipe(0, 120f, 0f))
    }

    @Test
    fun selectionKeepsOrderFiltersInvalidIdsAndAllowsFiveColleges() {
        val valid = NoticeRegistry.COLLEGES.map { it.id }.toSet()
        assertEquals(5, ONBOARDING_COLLEGE_LIMIT)
        val picked = listOf("dx", "jd", "cl", "rj", "cd")
        val unfiltered = listOf(" dx ", "jd", "missing", "dx", "cl", "rj", "cd", "math")
        assertEquals(picked, onboardingColleges(unfiltered, valid))
        assertEquals(picked, toggleOnboardingCollege(picked, "math", valid))
        assertEquals(picked - "jd", toggleOnboardingCollege(picked, "jd", valid))
        assertEquals(picked, toggleOnboardingCollege(picked.dropLast(1), "cd", valid))
        assertEquals(listOf("dx"), filterOnboardingColleges(NoticeRegistry.COLLEGES, "DX").map { it.id })
    }

    @Test
    fun replayKeepsRealDataWhileFirstRunAccountAndDemoAreDistinct() {
        assertEquals(OnboardingExit.CONTINUE, onboardingExit(replay = true, bindAccount = false))
        assertEquals(OnboardingExit.ACCOUNT, onboardingExit(replay = false, bindAccount = true))
        assertEquals(OnboardingExit.DEMO, onboardingExit(replay = false, bindAccount = false))
    }
}
