// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 Dr.Red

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

rootProject.name = "DroidTravel"

// :core — pure Kotlin/JVM: catalog, providers, compatibility logic. Testable without Android.
// :app  — Android UI (Jetpack Compose) on top of :core.
include(":core", ":app")
