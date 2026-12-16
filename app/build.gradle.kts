import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
}

android {
    namespace = "cn.edu.haust.campusassistant"
    compileSdk = libs.versions.compileSdk.get().toInt()
    buildToolsVersion = "36.0.0"

    defaultConfig {
        applicationId = "cn.edu.haust.campusassistant"
        minSdk = libs.versions.minSdk.get().toInt()
        targetSdk = libs.versions.targetSdk.get().toInt()
        val updateUrl = providers.gradleProperty("campusUpdateManifestUrl").orNull.orEmpty()
        require(updateUrl.isEmpty() || (updateUrl.startsWith("https://") && updateUrl.none { it.isWhitespace() || it == '\\' || it == '"' }))
        buildConfigField("String", "UPDATE_MANIFEST_URL", "\"$updateUrl\"")
        buildConfigField("String", "CHARGE_BASE", "\"https://charge.qianze.top/api/v1/\"")
        versionCode = 42
        versionName = "0.3.6"
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        // 分发包保留 ARM64 和 ARMv7 的 MapLibre 原生库。
        ndk {
            abiFilters += listOf("arm64-v8a", "armeabi-v7a")
        }
    }

    signingConfigs {
        val keystoreFile = rootProject.file("keystore.properties")
        if (keystoreFile.isFile) {
            val props = Properties().apply { keystoreFile.inputStream().use(::load) }
            val storePath = props.getProperty("storeFile")?.trim().orEmpty()
            if (storePath.isNotEmpty()) {
                create("release") {
                    storeFile = rootProject.file(storePath)
                    storePassword = props.getProperty("storePassword").orEmpty()
                    keyAlias = props.getProperty("keyAlias").orEmpty()
                    keyPassword = props.getProperty("keyPassword").orEmpty()
                }
            }
        }
    }

    buildTypes {
        release {
            signingConfigs.findByName("release")?.let { signingConfig = it }
            isMinifyEnabled = false
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
        }
    }
    if (providers.gradleProperty("campusLocal").orNull == "true") {
        buildTypes.getByName("debug")
            .buildConfigField("String", "CHARGE_BASE", "\"http://127.0.0.1:18870/api/v1/\"")
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }
    buildFeatures {
        compose = true
        buildConfig = true
    }
    sourceSets {
        getByName("test") {
            kotlin.srcDir("src/test/kotlin")
        }
    }
    packaging {
        resources.excludes += "/META-INF/{AL2.0,LGPL2.1}"
    }
}

dependencies {
    implementation(project(":core:datastore"))
    implementation(project(":core:network"))
    implementation(project(":core:database"))
    implementation(project(":core:common"))
    implementation(project(":core:design"))
    implementation(project(":core:model"))
    implementation(project(":core:capability"))
    implementation(project(":feature:study"))
    implementation(project(":feature:notices"))
    implementation(project(":feature:hekehui"))
    implementation(project(":widget"))

    implementation(libs.androidx.work.runtime.ktx)
    implementation(libs.androidx.glance.appwidget)
    implementation(libs.jsoup)
    // 3D 校园矢量地图（Stage 2）：1:1 复刻 kexiaomiao 的 buildOfflineStyle 图层与光照。
    implementation(libs.maplibre.android)

    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.core.splashscreen)
    implementation(libs.androidx.webkit)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.navigation.compose)

    implementation(platform(libs.compose.bom))
    implementation(libs.compose.ui)
    implementation(libs.compose.ui.graphics)
    implementation(libs.compose.material3)
    implementation(libs.compose.foundation)
    implementation(libs.compose.material.icons.extended)
    implementation(libs.compose.ui.tooling.preview)
    debugImplementation(libs.compose.ui.tooling)
    debugImplementation(libs.compose.ui.test.manifest)

    testImplementation(libs.junit)
}
