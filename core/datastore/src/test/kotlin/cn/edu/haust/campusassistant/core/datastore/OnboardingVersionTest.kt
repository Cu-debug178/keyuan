package cn.edu.haust.campusassistant.core.datastore

import org.junit.Assert.assertEquals
import org.junit.Test

class OnboardingVersionTest {
    @Test fun freshInstallationRequiresNewOnboarding() {
        assertEquals(OnboardingVersion(false, false), readOnboardingVersion(emptyMap()))
    }

    @Test fun bothLegacyFlagsPermitNonDestructiveReplay() {
        assertEquals(OnboardingVersion(false, true), readOnboardingVersion(mapOf("onboarding_completed" to true)))
        assertEquals(OnboardingVersion(false, true), readOnboardingVersion(mapOf("haust:onboarding_v2" to "1")))
    }

    @Test fun onlyV3FlagCompletesNewOnboarding() {
        assertEquals(OnboardingVersion(true, false), readOnboardingVersion(mapOf("haust:onboarding_v3" to true)))
        assertEquals(OnboardingVersion(true, true), readOnboardingVersion(mapOf(
            "haust:onboarding_v3" to "1", "haust:onboarding_v2" to "1", "read_notice_keys" to setOf("jwc:a"),
        )))
    }
}
