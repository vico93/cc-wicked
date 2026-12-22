<!--
SPDX-FileCopyrightText: 2017 The CC: Tweaked Developers
SPDX-FileCopyrightText: 2026 Vinícius Pontin

SPDX-License-Identifier: MPL-2.0
-->

# CC: Wicked

Fork of CC:Tweaked (made with AI, so that's why it's wicked :P) with QoL changes and some changes to be more aligned with modern Minecraft. Check [in the wiki](https://github.com/vico93/cc-wicked/wiki) what are the main differences and changes.

CC: Wicked is an independent fork. It is not affiliated with or endorsed by the CC: Tweaked or
ComputerCraft teams. It runs on Fabric and NeoForge. The port to Minecraft 26.4.x is a work in
progress. The current build targets Minecraft 26.4.1.

[The CC: Tweaked documentation](https://tweaked.cc/) describes the upstream mod.

## WARNING

Since this is a vibecoded fork of CC:Tweaked, **expect things to break!** Don't use it at production!

## Using

CC: Wicked isn't published to a remote Maven repository yet. Build from source by running
`./gradlew publishToMavenLocal` in this repository. In your project's Gradle build, set `mcVersion`
and `cctVersion` to the Minecraft and mod versions you built, then use the dependencies for your loader:

```groovy
repositories {
  mavenLocal()
}

dependencies {
  // Shared code in a multi-loader project
  compileOnly("cc.tweaked:cc-wicked-$mcVersion-common-api:$cctVersion")

  // NeoForge
  compileOnly("cc.tweaked:cc-wicked-$mcVersion-forge-api:$cctVersion")
  runtimeOnly("cc.tweaked:cc-wicked-$mcVersion-forge:$cctVersion")

  // Fabric
  compileOnly("cc.tweaked:cc-wicked-$mcVersion-fabric-api:$cctVersion")
  runtimeOnly("cc.tweaked:cc-wicked-$mcVersion-fabric:$cctVersion")
}
```
----

*Made with virtual* 💓 *by [Muse.ai](https://ai.meta.com/muse/) and [GPT 6.3 Astra](https://openai.com/index/introducing-gpt-6-3-astra/)* 🤖🤖
