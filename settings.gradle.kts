pluginManagement {
    repositories {
        google {
            content {
                includeGroupByRegex("com\\.android.*")
                includeGroupByRegex("com\\.google.*")
                includeGroupByRegex("androidx.*")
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

rootProject.name = "EVP3_ProyectoIntegrador"
include(":app")
include(":core:domain", ":core:data")
include(":core:network", ":core:security")
include(":core:ui", ":feature:catalog")
include(":feature:auth", ":feature:orders")
