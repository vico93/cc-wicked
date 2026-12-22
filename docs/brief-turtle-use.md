<!--
SPDX-FileCopyrightText: 2026 Vinícius Pontin

SPDX-License-Identifier: MPL-2.0
-->

# Brief: turtle.use() — right-click action for robots

## Context

CC:Wicked is a fork of CC:Tweaked (Minecraft 26.4.1, Fabric priority,
NeoForge best-effort). Robots are still `turtle` internally; display name
is "Robot"/"Robô".

Historical problem (owner's requests from 2018: CC-Tweaked#58,
ComputerCraft#564): `turtle.dig()` with a shovel on grass creates a grass
path instead of breaking the block, and with a hoe it tills instead of
breaking. The dig action ambiguously mixes left-click (attack/break) and
right-click (use) behavior depending on the tool. This slice separates
them, as the owner designed on 2026-12-22.

## Outcome

1. **New Lua functions** `turtle.use([side])`, `turtle.useUp([side])`,
   `turtle.useDown([side])` performing a right-click interaction with the
   block (or entity, where the item supports it) in that direction, as a
   player holding the item would:
   - shovel on grass/dirt → grass path; hoe → till; axe on log → strip;
     shears-like tools, buckets, bottles etc. behave as in a player's hand.
   - `side` is `"left"` or `"right"` (equipped upgrade tool, mirroring
     `dig([side])`), or `"inventory"` (item in the currently selected
     inventory slot). With no argument, pick an equipped tool that can
     perform a use action, preferring the same selection logic `dig` uses.
   - Return `true` on success, `false` + reason string on failure,
     consistent with `dig`/`place`.
   - Durability consumption follows the existing turtle tool rules
     (`TurtleToolDurability` tiers); inventory items are consumed/transformed
     as they would be in a player's hand (e.g. bucket fills).
2. **`dig`/`digUp`/`digDown` become pure left-click**: they only break
   blocks, never perform use actions (no grass path, no tilling, no
   stripping). If the equipped tool cannot break the block, fail with a
   reason instead of falling back to use behavior.
3. **`place`/`placeUp`/`placeDown` keep existing** for script
   compatibility. When the selected inventory item has a use action but
   cannot be placed as a block, `place` behaves as `use("inventory")`
   (much of this may already work today via bucket handling; make it
   consistent and cover it with tests).

## Implementation guidance

- Find where the current dig use-fallback lives (tool upgrade code,
  likely `TurtleTool` and the dig verb in the turtle API) and move that
  behavior behind the new use verb rather than duplicating it.
- Reuse the existing fake-player / interaction machinery that `place`
  uses for inventory items; equipped tools should go through the same
  item `useOn` path a player would.
- This opens the door to future tool upgrades (shears etc.) — do not add
  new upgrades in this slice, but do not hardcode a list of usable tools
  either; any tool upgrade whose item has a use action should work.
- Update the in-repo Lua API documentation/comments for the turtle module
  (the `@LuaFunction` javadoc) for the new functions and the changed
  `dig` semantics.

## Guardrails

- Fabric priority; NeoForge must still build and pass GameTests. Stay on
  NeoForge 26.4.1.3-beta; no permission/command refactor.
- Mod id `computercraft`, packages `dan200.computercraft.*`, display name
  "CC: Wicked". No JEI, no upstream publishing/CI/Crowdin files.
- REUSE/SPDX: never alter existing SPDX lines; new files MPL-2.0 attributed
  `Vinícius Pontin`; substantively modified files gain a second
  `SPDX-FileCopyrightText: 2026 Vinícius Pontin` line. See
  `.opencode/skills/reuse-headers/SKILL.md`.
- Never edit gitignored personal files: `opencode.json`, `opencode.jsonc`,
  `.opencode/` other than the versioned `.opencode/skills/reuse-headers/`.
- Existing tests must not be weakened. Tests that assert the old
  dig-performs-use behavior should be updated to the new semantics and
  listed in the report. Add GameTests covering at least: shovel `use`
  makes grass path, shovel `dig` breaks grass block, hoe `use` tills,
  axe `use` strips log, `use("inventory")` with a bucket, and `place`
  falling back to use for a non-placeable usable item.

## Acceptance

All green from repo root:

```text
./gradlew assemble
./gradlew :core:test
./gradlew :fabric:runGametest
./gradlew :forge:runGametest
git diff --check
```

Plus scoped REUSE lint (tracked + new versioned files only; state the exact
command).

## Stop condition and report

Stop only when acceptance passes or you hit a genuine blocker you name
exactly. Append your report to the end of this brief: file-by-file summary,
every deviation, every test updated and why, and acceptance results.
Leave everything **uncommitted and unpushed**; Muse reviews first.

## Execution report

### File-by-file summary

- `projects/common/src/main/java/dan200/computercraft/shared/turtle/apis/TurtleAPI.java`: added `use`, `useUp`, and `useDown`, parsed the `left`, `right`, and `inventory` values, and documented the new right-click behavior and pure `dig` semantics.
- `projects/common/src/main/java/dan200/computercraft/shared/turtle/core/TurtleUseCommand.java`: added the shared block and entity interaction path for equipped tools and selected inventory items, including inventory transformations and entity drops.
- `projects/common/src/main/java/dan200/computercraft/shared/turtle/upgrades/TurtleTool.java`: removed right-click behavior from `dig` and routed the new use verb through the existing equipped-tool durability handling.
- `projects/common/src/main/java/dan200/computercraft/shared/turtle/core/TurtleToolCommand.java`: added equipped-tool dispatch for the use verb.
- `projects/common/src/main/java/dan200/computercraft/shared/turtle/core/TurtlePlaceCommand.java`: delegated failed placement of non-placeable items to the inventory use path.
- `projects/common-api/src/main/java/dan200/computercraft/api/turtle/TurtleVerb.java`, `ITurtleUpgrade.java`, and `TurtleUpgradeType.java`: added the `USE` verb and updated tool upgrade documentation.
- `projects/common/src/main/java/dan200/computercraft/shared/platform/PlatformHelper.java`, `projects/fabric/src/main/java/dan200/computercraft/shared/platform/PlatformHelperImpl.java`, `projects/forge/src/main/java/dan200/computercraft/shared/platform/PlatformHelperImpl.java`, and `projects/common/src/test/java/dan200/computercraft/TestPlatformHelper.java`: removed the obsolete shovel/hoe-only usage check and kept loader implementations and the test double aligned.
- `projects/common/src/testMod/kotlin/dan200/computercraft/gametest/Turtle_Test.kt`: updated the hoe tests and added the required GameTests.
- `projects/common/src/testMod/resources/data/cctest/structure/turtle_test.use_shovel.snbt`: added the grass block and equipped shovel fixture.
- `projects/common/src/testMod/resources/data/cctest/structure/turtle_test.dig_breaks_grass.snbt`: added the grass block and equipped shovel fixture for left-click breaking.
- `projects/common/src/testMod/resources/data/cctest/structure/turtle_test.use_axe.snbt`: added the log and equipped axe fixture.
- `projects/common/src/testMod/resources/data/cctest/structure/turtle_test.use_inventory_bucket.snbt`: added a source water block and selected empty bucket fixture.
- `projects/common/src/testMod/resources/data/cctest/structure/turtle_test.place_falls_back_to_use.snbt`: added a selected ender pearl fixture for the `place` fallback.
- `docs/brief-turtle-use.md`: appended this report.

### Tests updated

- `Hoe_dirt`: changed from `dig` to `use` so the farmland assertion tests right-click tilling.
- `Hoe_dirt_below`: changed from `digDown` to `useDown` to test tilling with a gap beneath the turtle.
- `Hoe_dirt_distant`: changed from `dig` to `use` and now checks the use failure while the distant dirt remains unchanged.
- `Use_shovel`: added coverage that shovel use turns grass into a dirt path.
- `Dig_breaks_grass`: added coverage that shovel dig breaks the grass block and collects dirt.
- `Use_axe`: added coverage that axe use strips an oak log.
- `Use_inventory_bucket`: added coverage that `use("inventory")` fills an empty bucket from a water source.
- `Place_falls_back_to_use`: added coverage that `place` invokes an ender pearl's item use action.

### Deviations and limitations

- No feature-scope deviation. No tool upgrades, build version changes, or personal OpenCode files were added or changed.
- `PlatformHelper.hasToolUsage` and its loader implementations were removed because they hard-coded shovels and hoes and became unused after the interaction moved to the use verb.
- Both loader GameTest commands exited successfully and passed all 125 required tests. Fabric reported two optional failures: `loot_test.chest_contains_disk` and `turtle_test.place_use_reach_limit`. NeoForge reported those same two plus `inventory_test.brewing_stand_item_limit`. These tests are marked optional in the suite.

### Acceptance results

- `./gradlew assemble` — PASS.
- `./gradlew :core:test` — PASS.
- `./gradlew :fabric:runGametest` — PASS; all 125 required tests passed, with the two optional failures listed above.
- `./gradlew :forge:runGametest` — PASS; all 125 required tests passed, with the three optional failures listed above.
- `git diff --check` — PASS.
- Scoped REUSE lint — PASS with this exact command:

```text
pipx run pre-commit run reuse --files docs/brief-turtle-use.md projects/common-api/src/main/java/dan200/computercraft/api/turtle/ITurtleUpgrade.java projects/common-api/src/main/java/dan200/computercraft/api/turtle/TurtleUpgradeType.java projects/common-api/src/main/java/dan200/computercraft/api/turtle/TurtleVerb.java projects/common/src/main/java/dan200/computercraft/shared/platform/PlatformHelper.java projects/common/src/main/java/dan200/computercraft/shared/turtle/apis/TurtleAPI.java projects/common/src/main/java/dan200/computercraft/shared/turtle/core/TurtlePlaceCommand.java projects/common/src/main/java/dan200/computercraft/shared/turtle/core/TurtleToolCommand.java projects/common/src/main/java/dan200/computercraft/shared/turtle/core/TurtleUseCommand.java projects/common/src/main/java/dan200/computercraft/shared/turtle/upgrades/TurtleTool.java projects/common/src/test/java/dan200/computercraft/TestPlatformHelper.java projects/common/src/testMod/kotlin/dan200/computercraft/gametest/Turtle_Test.kt projects/common/src/testMod/resources/data/cctest/structure/turtle_test.dig_breaks_grass.snbt projects/common/src/testMod/resources/data/cctest/structure/turtle_test.place_falls_back_to_use.snbt projects/common/src/testMod/resources/data/cctest/structure/turtle_test.use_axe.snbt projects/common/src/testMod/resources/data/cctest/structure/turtle_test.use_inventory_bucket.snbt projects/common/src/testMod/resources/data/cctest/structure/turtle_test.use_shovel.snbt projects/fabric/src/main/java/dan200/computercraft/shared/platform/PlatformHelperImpl.java projects/forge/src/main/java/dan200/computercraft/shared/platform/PlatformHelperImpl.java
```

All changes remain uncommitted and unpushed.
