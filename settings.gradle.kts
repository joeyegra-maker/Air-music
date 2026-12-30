pluginManagement {
    repositories {
        google()
        mavenCentral()
        gradlePluginPortal()
    }
}
dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        google()
        mavenCentral()
        // NewPipeExtractor is published via JitPack.
        maven("https://jitpack.io")
    }
}

rootProject.name = "Zenith"

// Build speed: reuse task outputs from earlier builds and run modules in parallel.
// Needs ~/.gradle/caches/build-cache-1 persisted between CI runs (see workflow).
gradle.startParameter.isBuildCacheEnabled = true
gradle.startParameter.isParallelProjectExecutionEnabled = true
include(":shared")
include(":sharedUi")

// Closed-source renderer: a git submodule on a private repo.
if (file("private/applemusicblur/build.gradle.kts").exists()) {
    include(":applemusicblur")
    project(":applemusicblur").projectDir = file("private/applemusicblur")
}

include(":app")
