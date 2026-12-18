<!--
SPDX-FileCopyrightText: 2020 The CC: Tweaked Developers
SPDX-FileCopyrightText: 2026 Vinícius Pontin

SPDX-License-Identifier: MPL-2.0
-->

# Contributing to CC: Wicked

All constructive contributions are welcome!

## Testing

Run `./gradlew :core:test` to test CraftOS and its built-in APIs without launching Minecraft.
The Lua suite lives in `projects/core/src/test/resources/test-rom/` and uses mcfly's `describe`,
`it`, and `expect` functions.

Run `./gradlew runGametest` for in-game tests of blocks and items in `projects/common/src/testMod`.
To test one loader, run `./gradlew :fabric:runGametest` for Fabric or `./gradlew :forge:runGametest`
for NeoForge.

## Writing documentation

With JDK 25 and Node.js 20 or later installed, run `./gradlew docWebsite` from the repository root.
Open the generated HTML in `./projects/web/build/site` in a browser. While editing, run
`./gradlew :web:assemble -x :web:compileTeaVM -t` to rebuild the site when files change.

[illuaminate](https://github.com/SquidDev/illuaminate/) uses documentation comments similar to
[LDoc](https://stevedonovan.github.io/ldoc/). Write in Markdown and preview changes locally, as
some GitHub-specific formatting is unsupported. For long-form [guides](doc/guides), start with
what the reader wants to achieve and build up the example one step at a time.
