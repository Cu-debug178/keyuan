plugins {
    alias(libs.plugins.android.library)
    alias(libs.plugins.kotlin.android)
}

android {
    namespace = "cn.edu.haust.campusassistant.core.capability"
    compileSdk = libs.versions.compileSdk.get().toInt()
    buildToolsVersion = "36.0.0"
    defaultConfig {
        minSdk = libs.versions.minSdk.get().toInt()
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }
    // Kotlin 测试源目录显式注册。
    // AGP 默认只把 src/test/java 当测试源集；.kt 放在那里会被编译但
    // 不会进 testDebugUnitTest 的 runtime classpath（实际踩到：
    // ClassNotFoundException，class 文件在 kotlin-classes/debugUnitTest 里躺着）。
    sourceSets {
        getByName("test") {
            kotlin.srcDir("src/test/kotlin")
        }
    }
}

dependencies {
    implementation(libs.androidx.core.ktx)
    implementation(platform(libs.compose.bom))
    implementation(libs.compose.ui.graphics)
    testImplementation(libs.junit)
    testImplementation(libs.robolectric)
}
