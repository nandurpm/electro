// Central repository policy prevents modules from silently adding dependency sources.
pluginManagement {
    resolutionStrategy {
        eachPlugin {
            if (requested.id.id == "org.jetbrains.kotlin.plugin.compose") {
                // Use the official implementation from the published marker POM.
                val version = checkNotNull(requested.version)
                useModule("org.jetbrains.kotlin:compose-compiler-gradle-plugin:$version")
            }
        }
    }
    repositories {
        google {
            content {
                excludeModule("org.jetbrains.kotlin", "compose-compiler-gradle-plugin")
            }
        }
        mavenCentral()
        gradlePluginPortal()
    }
}

dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        google()
        mavenCentral()
    }
}

rootProject.name = "ElectroKit"

include(":app")
