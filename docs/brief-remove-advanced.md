<!--
SPDX-FileCopyrightText: 2026 Vinícius Pontin

SPDX-License-Identifier: MPL-2.0
-->

# Brief: remove advanced computers/robots, adopt new recipes

## Context

CC:Wicked is a fork of CC:Tweaked (Minecraft 26.4.1, Fabric priority,
NeoForge best-effort). The "advanced" (golden) computer/robot split exists
upstream for historical save-compatibility reasons that do not apply here.
The owner decided (2026-12-22) to eliminate it: one computer, one pocket
computer, one robot, all with the advanced functionality (color terminal,
mouse, etc.). Display names already say "Robot"/"Robô" (commit e4062c8c8);
internal ids keep the word `turtle`.

## Outcome

1. **Remove the advanced variants**: `computer_advanced`,
   `pocket_computer_advanced`, `turtle_advanced` blocks/items, their
   recipes (including the `*_advanced_upgrade` recipes), models, lang
   entries, creative tab entries, and the `advanced` flag plumbing
   (`ComputerFamily` or equivalent) wherever it only distinguishes
   normal vs advanced.
2. **The surviving computer/robot/pocket get the advanced behavior**:
   color terminal, mouse support, advanced fuel limit for robots (keep a
   single fuel-limit config entry; drop the normal/advanced pair).
3. **Keep the surviving ids unchanged** (`computer_normal`,
   `pocket_computer_normal`, `turtle_normal`) to minimize churn in
   datapacks, tags and code. Display names become plain "Computer",
   "Pocket Computer", "Robot" (pt-BR: "Computador", "Computador de Bolso"
   if that is the current translation, "Robô").
4. **Out of scope, do not touch**: advanced monitor, advanced (ender)
   wireless modem, command computer. Those are separate decisions for
   later slices. If removing the advanced flag forces touching shared
   code they use, keep their behavior identical and say so in the report.

## Recipes (owner's design, vanilla-ized)

Replace the datagen recipes for these items with the owner's shapes below.
Ingredients are exact; use common tags (`#c:...`) where shown.

- **Computer** (`computer_normal`), shaped:
  ```
  iQi
  cRc
  gGg
  ```
  i = `#c:ingots/iron`, Q = `minecraft:quartz`, c = `minecraft:copper_ingot`,
  R = `#c:dusts/redstone`, g = `#c:ingots/gold`, G = `#c:glass_panes`
- **Pocket computer** (`pocket_computer_normal`), same shape in nuggets:
  i = `minecraft:iron_nugget`, Q = `minecraft:quartz`,
  c = `minecraft:copper_nugget`, R = `#c:dusts/redstone`,
  g = `minecraft:gold_nugget`, G = `#c:glass_panes`
- **Robot** (`turtle_normal`), transform_shaped copying components from the
  computer, as today:
  ```
  ###
  #I#
  #C#
  ```
  # = `minecraft:iron_nugget`, I = `computercraft:computer_normal`,
  C = chest-like container. The owner's datapack used a custom tag
  (`#vicocraft:cc_turtle_containers`); use a sensible vanilla equivalent
  (e.g. `#minecraft:chests` plus barrels if the tag system allows, or
  plain `minecraft:chest`) and state the choice in the report.
- **Wireless modem** (`wireless_modem_normal`): 8× `minecraft:iron_nugget`
  around `minecraft:ender_pearl`.
- **Advanced wireless modem**: 8× `#c:nuggets/gold` around
  `minecraft:ender_eye`. (Recipe only; item stays.)
- **Wired modem**: 8× `minecraft:iron_nugget` around `#c:dusts/redstone`.
- **Monitor** (`monitor_normal`): 8× `minecraft:iron_ingot` around
  `#c:glass_panes`. (Advanced monitor recipe unchanged.)
- **Disk drive**: `### / #N# / #R#`, # = `minecraft:iron_nugget`,
  N = `minecraft:jukebox`, R = `#c:dusts/redstone`.
- **Speaker**: same shape, N = `minecraft:note_block`.
- **Printer**: `### / #R# / #D#`, # = `minecraft:iron_ingot`,
  R = `#c:dusts/redstone`, D = `#c:dyes`.
- **Command computer**: shapeless `minecraft:command_block` +
  `computercraft:computer_normal` (was advanced; item itself stays for now).

Recipes live in datagen; regenerate data (`:common:runData` merges into
`src/generated/resources`) and include the generated changes. Advancements
that referenced removed recipes/items must be updated or removed
consistently.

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
- Existing tests must not be weakened. Tests that specifically target the
  removed advanced variants should be adapted to the surviving variant or
  removed, each listed in the report with the reason.
- Lua API surface (`term.isColor()` etc.) keeps working; it now always
  reports color. Do not remove API functions in this slice.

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
command) and a grep proving no `computer_advanced`, `turtle_advanced` or
`pocket_computer_advanced` references remain outside this brief and
historical docs.

## Stop condition and report

Stop only when acceptance passes or you hit a genuine blocker you name
exactly. Append your report to the end of this brief: file-by-file summary,
every deviation, every test adapted/removed and why, and acceptance
results. Leave everything **uncommitted and unpushed**; Muse reviews first.

## Implementation report (2026-12-22)

### File-by-file summary

| Files | Change |
| --- | --- |
| `projects/common-api/src/main/java/dan200/computercraft/api/ComputerCraftBlockIds.java`, `ComputerCraftBlockItemIds.java`, `ComputerCraftItemIds.java` | Removed the computer, robot and pocket advanced ID constants. The `_normal` keys remain unchanged. |
| `projects/common-api/src/main/java/dan200/computercraft/api/ComputerCraftTags.java` | Updated public tag documentation for the single computer and robot variants. |
| `projects/common/src/main/java/dan200/computercraft/shared/ModRegistry.java` | Removed advanced registrations, block entities, creative entries, peripheral registrations and media entries. Kept the normal IDs, command computer, advanced monitor and both wireless modems. |
| `projects/common/src/main/java/dan200/computercraft/shared/computer/core/ComputerFamily.java`, `ServerComputer.java` | Removed `ADVANCED`. Every computer terminal is now colour-capable; command terminal behavior remains as before. Command permissions and save-folder behavior are unchanged. |
| `projects/common/src/main/java/dan200/computercraft/shared/pocket/items/PocketComputerItem.java`, `projects/common/src/main/java/dan200/computercraft/shared/turtle/blocks/TurtleBlockEntity.java` | Removed the pocket item's constant family field and constructor argument, and the turtle block entity's variant-family constructor argument. Pocket creation uses `NORMAL`; turtle creation supplies `NORMAL` internally. |
| `projects/common/src/main/java/dan200/computercraft/shared/config/Config.java`, `ConfigSpec.java`; `projects/common/src/main/java/dan200/computercraft/shared/turtle/apis/TurtleAPI.java` | Replaced the two robot fuel limits with `turtle.fuel_limit`, defaulting to 100,000, and updated the API documentation. |
| `projects/common/src/main/java/dan200/computercraft/shared/datafix/ComponentizationFixers.java`, `TurtleOwnerFix.java`; `projects/common/src/main/java/dan200/computercraft/mixin/V1460Mixin.java` | Removed data-fixer handling of the deleted advanced IDs and kept the surviving computer, robot and pocket paths. |
| `projects/common/src/main/java/dan200/computercraft/shared/integration/RecipeModHelpers.java`; `projects/fabric/src/main/java/dan200/computercraft/shared/integration/rei/REIComputerCraft.java`; `projects/fabric/src/client/java/dan200/computercraft/client/integration/rei/REIComputerCraftClient.java` | Updated recipe-mod usage and collapsed-entry lists to the single robot and pocket computer. |
| `projects/common/src/main/java/dan200/computercraft/shared/computer/blocks/ComputerPeripheral.java`, `projects/common/src/main/java/dan200/computercraft/shared/pocket/apis/PocketAPI.java`, `projects/common/src/main/java/dan200/computercraft/shared/turtle/apis/TurtleAPI.java` | Removed documentation links to deleted recipes and corrected the robot fuel description. |
| `projects/common/src/main/java/dan200/computercraft/shared/turtle/blocks/TurtleBlock.java` | Made the surviving robot use the former advanced explosion resistance. |
| `projects/common/src/client/java/dan200/computercraft/client/ClientRegistry.java`, `gui/GuiSprites.java`, `gui/LookingAtBlockEntityDebugEntry.java`, `gui/TurtleScreen.java`, `model/LecternPocketModel.java`, `render/CustomLecternRenderer.java`, `render/PocketItemRenderer.java`, `render/TurtleBlockEntityRenderer.java` | Removed advanced model/sprite selection and renderer registration. Surviving normal-ID items use the existing normal textures and GUI layouts. |
| `projects/common/src/datagen/java/dan200/computercraft/data/RecipeProvider.java`, `DataProviders.java`, `LanguageProvider.java`, `LootTableProvider.java`, `ResourceMetadataProvider.java`, `TagProvider.java`, `data/client/BlockModelProvider.java`, `data/client/ItemModelProvider.java` | Replaced the listed recipe designs, removed advanced variant recipes, advancements, models, metadata and tags, and generated the surviving resources. |
| `projects/common/src/test/java/dan200/computercraft/shared/command/arguments/ComputerSelectorTest.java`; `projects/common/src/testMod/kotlin/dan200/computercraft/gametest/Component_Test.kt`, `Computer_Test.kt`, `Disk_Drive_Test.kt`, `Pocket_Computer_Test.kt`, `Recipe_Test.kt`, `Turtle_Test.kt` | Adapted variant-specific tests, added colour/fuel assertions, and verified mouse events and explosion resistance. Details are listed below. |
| `projects/common/src/testMod/resources/data/cctest/structure/*.snbt` (23 fixtures) | Replaced removed item/block IDs with surviving `_normal` IDs. The explosion fixtures now use one palette entry for both robot positions. |
| `projects/common/src/testMod/resources/assets/cctest/computercraft/turtle_upgrade/stone_pickaxe.json.license`, `wooden_pickaxe.json.license` | Added MPL-2.0 sidecars to the two existing test model assets so the full scoped REUSE check passes. The JSON files themselves are unchanged. |
| `projects/common/src/main/resources/assets/computercraft/lang/*.json` (20 locales); `projects/common/src/generated/resources/assets/computercraft/lang/en_us.json` | Removed advanced device names and translated-key variants; retained the normal IDs' plain display names and consolidated the robot fuel-limit key. |
| `projects/common/src/generated/resources/assets/**`, `data/computercraft/**`, `data/minecraft/**` | Regenerated item/block models, atlases, tags, loot tables, recipes and recipe advancements. Obsolete advanced computer/robot/pocket outputs are deleted; monitor and modem outputs remain. |
| `projects/common/src/main/resources/assets/computercraft/textures/{block,entity,gui,item}/...advanced*` (17 files) | Deleted the computer, robot and pocket advanced-variant textures. Monitor and wireless-modem textures were not removed. |
| `projects/common/src/main/java/dan200/computercraft/core/apis/TermAPI.java`, `projects/core/src/main/java/dan200/computercraft/core/input/UserComputerInput.java` | Updated documentation to describe colour-capable terminals; retained the Lua colour and mouse APIs. |
| `projects/core/src/main/resources/data/computercraft/lua/rom/apis/colors.lua`, `help/{bg,events,fg,multishell,paint,redirection,settings,shellapi}.txt`, `motd.txt`, `programs/fun/advanced/paint.lua`, `programs/shell.lua`; `doc/events/mouse_click.md` | Updated user-facing help and API descriptions so computers, robots and pocket computers are documented as colour/mouse capable. Historical changelog entries were left intact. |
| `projects/forge/src/main/java/dan200/computercraft/ComputerCraft.java` | Removed registration of the deleted robot block entity from NeoForge inventory capabilities. NeoForge version remains `26.4.1.3-beta`. |
| `projects/web/src/htmlTransform/export/index.json` | Removed advanced-device recipes/names and updated recipe previews, names and ingredients. |
| `projects/web/src/htmlTransform/export/items/computercraft/computer_advanced.png`, `pocket_computer_advanced.png`, `turtle_advanced.png` | Deleted advanced item preview images. |
| `projects/web/src/htmlTransform/export/items/minecraft/{copper_ingot,copper_nugget,gold_nugget,iron_nugget,jukebox,quartz}.png` | Added icons for the new recipe ingredients from the locally cached Minecraft 26.4.1 assets. `jukebox.png` uses the vanilla jukebox side texture. |

### Decisions and deviations

- The robot recipe uses plain `minecraft:chest`, one of the vanilla choices allowed by the brief. It transforms and copies components from `computercraft:computer_normal`.
- The advanced wireless modem recipe uses a locally declared `c:nuggets/gold` tag key so the common datagen code emits the requested common tag on both loaders. Its behavior and item are unchanged.
- The one fuel setting is named `turtle.fuel_limit` and defaults to the former advanced limit of 100,000. The obsolete `normal_fuel_limit` and `advanced_fuel_limit` config values are removed.
- The existing normal textures are kept for surviving `_normal` IDs; only the capabilities were unified. The brief did not request recoloring those assets.
- PT-BR retains its current pocket-computer translation, “Computador Portátil”; the robot is “Robô”.
- Historical migration handling for the deleted advanced registry IDs was removed with those IDs. Old saved references to `computer_advanced`, `turtle_advanced` and `pocket_computer_advanced` are not migrated by this slice, consistent with the brief's decision to drop the historical split.
- No complete test case was removed. The advanced selector completion was dropped while `normal` and `command` coverage remains. Two REUSE sidecars were added for existing test assets as lint-required ancillary files.
- Existing generated local test worlds can contain the retired IDs. The extra Fabric client run logged unknown-registry warnings while loading such an ignored saved world; all 12 required client tests still passed. No ignored OpenCode personal files were edited.
- No advanced monitor behavior or recipe, wireless/ender modem behavior or registration, command permissions, command handling, Gradle/Minecraft versions, personal OpenCode files, publishing configuration or CI files were changed. The advanced wireless modem recipe changed only as explicitly requested.

### Tests adapted

- `ComputerSelectorTest.Complete_selector_family`: removed the `advanced` completion; `normal` and `command` suggestions are still asserted.
- `Component_Test.Peripheral`: removed the checks for deleted advanced computer and robot registrations; surviving computer, command computer, robot, monitor and modem checks remain.
- `Disk_Drive_Test`: its computer fixture now uses `computer_normal`.
- `Pocket_Computer_Test`: pocket helper and data-fixer fixture use `pocket_computer_normal`; the inventory test asserts its Lua terminal reports colour.
- `Recipe_Test`: NBT-bearing skull crafting uses the surviving computer. Expected speaker recipe usages changed from four to two because one pocket and one robot remain.
- `Turtle_Test.Resists_explosions` and `Resists_entity_explosions`: both former variant positions now use the same normal-ID robot, and both are asserted to survive.
- `Turtle_Test.Attack_entity_destroy` and `Breaks_exploding_block`: updated the old destruction expectations to confirm the robot survives the explosion while the action's target is destroyed. The latter also checks the 64 existing bone blocks plus the newly collected bone block remain in the robot inventory.
- `Turtle_Test.Unequip_refreshes_peripheral`: also asserts the robot Lua terminal supports colour. `Turtle_Test.Refuel_basic` asserts a default fuel limit of 100,000.
- `Computer_Test.Self_output_update` asserts colour support. `Computer_Test.Open_on_client` asserts colour and mouse-click/mouse-release events are received.
- The two affected explosion SNBT files retain both robots and deduplicate the now-identical block state in their palettes. Twenty-one other SNBT fixtures replace removed advanced IDs with the surviving IDs.

### Acceptance results

| Check | Result |
| --- | --- |
| `./gradlew.bat assemble --console=plain` | Passed. Fabric and NeoForge artifacts, APIs, website and documentation assembled. |
| `./gradlew.bat :core:test --console=plain` | Passed. Existing skipped tests remain skipped. |
| `./gradlew.bat :fabric:runGametest --console=plain` | Passed: all 120 required GameTests. Two optional existing failures: `loot_test.chest_contains_disk` and `turtle_test.place_use_reach_limit`. |
| `./gradlew.bat :forge:runGametest --console=plain` | Passed: all 120 required GameTests. Three optional existing failures: `inventory_test.brewing_stand_item_limit`, `loot_test.chest_contains_disk` and `turtle_test.place_use_reach_limit`. |
| `./gradlew.bat :fabric:runGametestClient --console=plain` (extra check) | Passed: all 12 required client tests, including mouse input and computer/robot/pocket rendering. The stale saved test world warning is described above. |
| `./gradlew.bat :common:runData --console=plain` | Passed on Fabric and NeoForge; generated outputs are included. |
| `git diff --check` | Passed. Git emitted its usual LF-to-CRLF notices for generated/resource files; no whitespace errors were found. |
| Scoped REUSE lint | Passed using the exact PowerShell/Python command below. It copied all surviving tracked files plus new non-ignored files into an approved temporary directory and ran the `reuse` pre-commit hook there. |
| Removed-ID grep | Passed with no matches outside docs and historical docs. |

Exact scoped REUSE command:

```powershell
@'
from pathlib import Path
from shutil import copyfile
from subprocess import check_output, run
from tempfile import TemporaryDirectory

def output(*args):
    return check_output(['git', *args]).decode().split('\0')

paths = set(output('ls-files', '-z')) - {''}
paths -= set(output('ls-files', '--deleted', '-z')) - {''}
paths |= set(output('ls-files', '--others', '--exclude-standard', '-z')) - {''}
with TemporaryDirectory(dir=Path.home()/'AppData/Local/Temp/opencode') as directory:
    root = Path(directory)
    for item in paths:
        target = root/item
        target.parent.mkdir(parents=True, exist_ok=True)
        copyfile(item, target)
    run(['git', 'init', '-q'], cwd=root, check=True)
    run(['git', '-c', 'core.autocrlf=false', '-c', 'core.safecrlf=false', 'add', '-f', '--all'], cwd=root, check=True)
    run(['pipx', 'run', 'pre-commit', 'run', 'reuse', '--all-files'], cwd=root, check=True)
'@ | python -
```

Grep proof command:

```powershell
$hits = rg -n -e 'computer_advanced|turtle_advanced|pocket_computer_advanced' . -g '!docs/**' -g '!doc/**' -g '!.git/**' -g '!build/**' -g '!**/build/**' -g '!**/run/**' -g '!opencode.json' -g '!opencode.jsonc'; if ($hits) { $hits; exit 1 } else { 'PASS: no removed IDs outside docs and historical docs.' }
```

No references were returned. Changes remain **uncommitted and unpushed** on branch `26.4` for review.
