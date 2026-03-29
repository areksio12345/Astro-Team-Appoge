pluginManagement {
    repositories {
        google()
        mavenCentral()
        gradlePluginPortal()
    }
}
dependencyResolutionManagement {
    // Daha esnek olan PREFER_SETTINGS moduna geçiyoruz
    repositoriesMode.set(RepositoriesMode.PREFER_SETTINGS)
    repositories {
        google()
        mavenCentral()
        // JitPack deposu - OSMBonusPack buradan indirilecek[cite: 4]
        maven { url = uri("https://jitpack.io") }
    }
}

rootProject.name = "AstroRota"
include(":app")