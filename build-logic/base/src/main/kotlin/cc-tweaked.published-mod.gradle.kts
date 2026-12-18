// SPDX-FileCopyrightText: 2023 The CC: Tweaked Developers
// SPDX-FileCopyrightText: 2026 Vinícius Pontin
//
// SPDX-License-Identifier: MPL-2.0

import cc.tweaked.gradle.ExternalProjectArtifacts
import cc.tweaked.gradle.VerifyJavaCompile
import net.ltgt.gradle.errorprone.CheckSeverity
import net.ltgt.gradle.errorprone.errorprone

plugins {
    id("cc-tweaked.java-convention")
    id("cc-tweaked.publishing")
}

// Create a new "minecraftEmbeddedProject" configuration that the main embeddedProject extends from, which just contains
// Minecraft specific classes. We use this to recompile all Minecraft-facing code.
val minecraftEmbeddedProject = configurations.dependencyScope("minecraftEmbeddedProject")
configurations.named("embeddedProjectResolved") { extendsFrom(minecraftEmbeddedProject) }
val minecraftEmbeddedProjectResolved = configurations.resolvable("minecraftEmbeddedProjectResolved") {
    extendsFrom(minecraftEmbeddedProject)
    isTransitive = false
    ExternalProjectArtifacts.configure(this)
}

val verifyClassesMatch = tasks.register<VerifyJavaCompile>("verifyClassesMatch") {
    group = LifecycleBasePlugin.VERIFICATION_GROUP
    description = "Verify compiling common sources against the loader produces the same classes"

    val clientSources = sourceSets["client"]

    destinationDirectory = layout.buildDirectory.dir(name)
    classpath = clientSources.compileClasspath
    options.annotationProcessorPath = clientSources.annotationProcessorPath

    options.errorprone {
        isEnabled = true
        // Check loader override in the common code.
        check("MissingOverride", CheckSeverity.OFF)
        check("LoaderOverride", CheckSeverity.DEFAULT)
        check("MissingLoaderOverride", CheckSeverity.DEFAULT)
    }

    source = minecraftEmbeddedProjectResolved.map {
        (ExternalProjectArtifacts.sources(it) + sourceSets.main.get().allJava + clientSources.allJava).asFileTree
    }.get()
    referenceDirectories.from(minecraftEmbeddedProjectResolved.map(ExternalProjectArtifacts::classes))
    referenceDirectories.from(sourceSets.main.get().output.classesDirs)
    referenceDirectories.from(clientSources.output.classesDirs)
}

tasks.check { dependsOn(verifyClassesMatch) }
