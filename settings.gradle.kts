rootProject.name = "ComedorApp"
enableFeaturePreview("TYPESAFE_PROJECT_ACCESSORS")

val serverOnly = providers.gradleProperty("serverOnly").orNull?.toBoolean() == true

pluginManagement {
    repositories {
        google {
            mavenContent {
                includeGroupAndSubgroups("androidx")
                includeGroupAndSubgroups("com.android")
                includeGroupAndSubgroups("com.google")
            }
        }
        mavenCentral()
        gradlePluginPortal()
    }
}

dependencyResolutionManagement {
    repositories {
        google {
            mavenContent {
                includeGroupAndSubgroups("androidx")
                includeGroupAndSubgroups("com.android")
                includeGroupAndSubgroups("com.google")
            }
        }
        mavenCentral()
    }
}

include(":shared")
include(":server")
if (!serverOnly) {
    include(":composeApp")
    include(":androidApp")
}

