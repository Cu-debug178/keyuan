package cn.edu.haust.campusassistant.core.datastore

internal const val ONBOARDING_V3 = "haust:onboarding_v3"
internal const val ONBOARDING_V2 = "haust:onboarding_v2"

internal data class OnboardingVersion(val completed: Boolean, val previous: Boolean)

internal fun readOnboardingVersion(values: Map<String, Any>): OnboardingVersion {
    fun marked(key: String): Boolean = values[key].let { it == true || it == "1" || it == 1 }
    return OnboardingVersion(
        completed = marked(ONBOARDING_V3),
        previous = marked(ONBOARDING_V2) || marked("onboarding_completed"),
    )
}
