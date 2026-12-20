// SPDX-FileCopyrightText: 2022 The CC: Tweaked Developers
//
// SPDX-License-Identifier: MPL-2.0

plugins {
    `java-gradle-plugin`
    `kotlin-dsl`
}

dependencies {
    implementation(libs.errorProne.plugin)
    implementation(libs.kotlin.plugin)
    implementation(libs.spotless)

    implementation(libs.fabric.loom)
    implementation(libs.ideaExt)
    implementation(libs.modDevGradle)
    implementation(libs.vanillaExtract)
}

gradlePlugin {
    plugins {
        register("cc-wicked.illuaminate") {
            id = "cc-wicked.illuaminate"
            implementationClass = "cc.tweaked.gradle.IlluaminatePlugin"
        }

        register("cc-wicked.node") {
            id = "cc-wicked.node"
            implementationClass = "cc.tweaked.gradle.NodePlugin"
        }
    }
}
