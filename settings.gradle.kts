pluginManagement {
    repositories {
        maven("https://maven.aliyun.com/repository/gradle-plugin")
        maven("https://maven.aliyun.com/repository/google")
        maven("https://maven.aliyun.com/repository/public")
        google()
        mavenCentral()
        gradlePluginPortal()
    }
}

dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        maven("https://maven.aliyun.com/repository/google")
        maven("https://maven.aliyun.com/repository/public")
        google()
        mavenCentral()
    }
}

rootProject.name = "CampusCharge"

include(":app")
include(":core:design")
include(":core:model")
include(":core:capability")
include(":core:datastore")
include(":core:network")
include(":core:database")
include(":core:common")
include(":feature:study")
include(":feature:notices")
include(":feature:hekehui")
include(":widget")
