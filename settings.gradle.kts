// SPDX-License-Identifier: GPL-3.0-or-later OR LicenseRef-AlwaysPossible-Commercial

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
    }
}

rootProject.name = "AeroDesk"

include(
    ":app",
    ":core-profiler",
    ":privilege-bridge",
    ":host-bridge",
    ":backend-api",
    ":runtime-manifests",
    ":x11-engine"
)
