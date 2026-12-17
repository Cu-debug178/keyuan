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
    ndkVersion = "28.2.13676358"

    externalNativeBuild {
        ndkBuild { path = file("src/main/cpp/Android.mk") }
    }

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
        externalNativeBuild {
            ndkBuild {
                if (System.getProperty("os.name").startsWith("Windows")) {
                    arguments("HOST_OS=windows")
                }
            }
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

// Windows 中文工程路径下，NDK make 按系统 ANSI 代码页（GBK）输出 dry-run 命令，
// 而 AGP 8.13 的 NdkBuildExternalNativeJsonGenerator 固定按 UTF-8 读取，导致
// android_gradle_build*.json 中项目根路径被替换为 U+FFFD，构建阶段随即找不到 .so。
// 在 AGP 生成元数据后、构建原生库前按同一编码还原路径，保持普通 Gradle 入口可用。
tasks.matching { it.name.startsWith("configureNdkBuild") }.configureEach {
    doLast {
        val root = rootProject.projectDir.absolutePath
        if (root.all { it.code <= 0x7f }) return@doLast
        val gbk = charset("GBK")
        val mangled = String(root.toByteArray(gbk), Charsets.UTF_8)
        if (mangled == root) return@doLast
        val from = mangled.replace("\\", "\\\\")
        val to = root.replace("\\", "\\\\")
        val cxxRoot = layout.buildDirectory.dir(".cxx").get().asFile
        cxxRoot.walkTopDown().filter {
            it.isFile && (it.name == "android_gradle_build.json" || it.name == "android_gradle_build_mini.json")
        }.forEach { file ->
            val text = file.readText(Charsets.UTF_8)
            if (text.contains(from)) file.writeText(text.replace(from, to), Charsets.UTF_8)
        }
    }
}
