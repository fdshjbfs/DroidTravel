// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 Dr.Red

import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    alias(libs.plugins.kotlin.jvm)
    application
}

java {
    sourceCompatibility = JavaVersion.VERSION_17
    targetCompatibility = JavaVersion.VERSION_17
}

kotlin {
    compilerOptions {
        jvmTarget.set(JvmTarget.JVM_17)
    }
}

dependencies {
    api(libs.kotlinx.coroutines.core)
    api(libs.kotlinx.serialization.json)

    testImplementation(libs.junit)
}

val catalogDir: String = rootProject.file("catalog").path

tasks.test {
    useJUnit()
    systemProperty("catalog.dir", catalogDir)
}

// Command-line checker:  ./gradlew :core:run --args="shiba"   or   --args="SM-G973F"
application {
    mainClass.set("org.droidtravel.core.cli.MainKt")
}

tasks.named<JavaExec>("run") {
    systemProperty("catalog.dir", catalogDir)
}
