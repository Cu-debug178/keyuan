import java.io.File
import java.io.FileOutputStream
import java.util.jar.Attributes
import java.util.jar.JarOutputStream
import java.util.jar.Manifest

buildscript {
    repositories {
        maven("https://maven.aliyun.com/repository/public")
        mavenCentral()
        google()
    }
    dependencies {
        classpath("com.google.devtools.ksp:symbol-processing-gradle-plugin:2.2.21-2.0.4")
    }
}

plugins {
    alias(libs.plugins.android.application) apply false
    alias(libs.plugins.android.library) apply false
    alias(libs.plugins.kotlin.android) apply false
    alias(libs.plugins.kotlin.compose) apply false
}

subprojects {
    tasks.withType<JavaCompile>().configureEach {
        options.encoding = "UTF-8"
    }
    tasks.withType<Test>().configureEach {
        jvmArgs("-Dfile.encoding=UTF-8")
        // Windows + 中文工程路径下，Gradle 8.13 用 UTF-8 写 @gradle-worker-classpath argfile，
        // 而 JDK 17/21 的 java.exe 按系统代码页（CP936）读 @argfile，会导致项目内 build/ 目录
        // 类路径被解析乱码（ClassNotFoundException）。仅当 classpath 含非 ASCII 路径时，
        // 把非 ASCII 条目用 RFC 3986 百分号编码写入临时目录的纯 ASCII pathing JAR 的 Manifest Class-Path。
        doFirst {
            val isWindows = System.getProperty("os.name").orEmpty().lowercase().contains("win")
            if (!isWindows) return@doFirst
            val files = classpath.files
            val nonAscii = files.filter { f -> f.absolutePath.any { it.code > 127 } }
            if (nonAscii.isEmpty()) return@doFirst
            val ascii = files.filter { f -> f.absolutePath.all { it.code <= 127 } }
            val jarDir = File(System.getProperty("java.io.tmpdir"), "campus-gradle-pathing")
            jarDir.mkdirs()
            val safeName = (project.path + "_" + name).replace(Regex("[^A-Za-z0-9._-]"), "_")
            val pathingJar = File(jarDir, "$safeName.jar")
            val manifest = Manifest()
            manifest.mainAttributes[Attributes.Name.MANIFEST_VERSION] = "1.0"
            manifest.mainAttributes[Attributes.Name.CLASS_PATH] = nonAscii.joinToString(" ") { f ->
                val uri = f.toURI().toASCIIString()
                if (f.isDirectory && !uri.endsWith("/")) "$uri/" else uri
            }
            JarOutputStream(FileOutputStream(pathingJar), manifest).use { }
            classpath = files(ascii + pathingJar)
        }
    }
}
