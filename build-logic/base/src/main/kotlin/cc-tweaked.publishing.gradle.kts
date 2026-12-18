// SPDX-FileCopyrightText: 2022 The CC: Tweaked Developers
// SPDX-FileCopyrightText: 2026 Vinícius Pontin
//
// SPDX-License-Identifier: MPL-2.0

plugins {
    `java-library`
    `maven-publish`
}

publishing {
    publications {
        register<MavenPublication>("maven") {
            artifactId = base.archivesName.get()
            from(components["java"])
            suppressAllPomMetadataWarnings()

            pom {
                name = "CC: Wicked"
                description = "Fork of CC:Tweaked (made with AI, so that's why it's wicked :P) with QoL changes and some changes to be more aligned with modern Minecraft."
                url = "https://github.com/vico93/cc-wicked"

                scm {
                    url = "https://github.com/vico93/cc-wicked"
                }

                issueManagement {
                    system = "github"
                    url = "https://github.com/vico93/cc-wicked/issues"
                }

                licenses {
                    license {
                        name = "ComputerCraft Public License, Version 1.0"
                        url = "https://github.com/vico93/cc-wicked/blob/HEAD/LICENSES/LicenseRef-CCPL.txt"
                    }
                }
            }
        }
    }
}
