pluginManagement {
    repositories { google(); mavenCentral(); gradlePluginPortal() }
}
dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories { google(); mavenCentral() }
}
rootProject.name = "TreeDAW"
include(":app")
// Desktop-сборка (Compose Multiplatform). Отключить, если нужен только Android:  ./gradlew -Ptreedaw.noDesktop assembleDebug
if (!providers.gradleProperty("treedaw.noDesktop").isPresent) include(":desktop-app")
