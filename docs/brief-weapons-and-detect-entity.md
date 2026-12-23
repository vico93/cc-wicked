<!--
SPDX-FileCopyrightText: 2026 Vinícius Pontin

SPDX-License-Identifier: MPL-2.0
-->

# Brief: vanilla weapon upgrades + `detectEntity` (sprint plan, review first)

## Context

CC:Wicked is an AI-assisted fork of CC:Tweaked for Minecraft 26.4.1 (Fabric
priority, NeoForge best effort). Version 1.130.1 shipped opt-in chunk
loading. This sprint expands robot (turtle) upgrades to vanilla weapons and
adds entity detection. It is the owner's own long-standing request (2023
addon post, 2025 fork thread), now being implemented in his fork.

**Provider constraint:** the executor model may have a 100-turn session cap
(this already bit the chunk-loading slice). This sprint is therefore sliced
so each slice fits comfortably in one session, with its own acceptance run
and commit. Write progress/report notes early and often; if you approach
the cap, stop at a clean checkpoint and report state instead of pushing on.

## Workflow (review first — do not skip)

1. **Slice 0 (review) is done** (2026-12-22, Xingchi Astra). Its findings
   were adjudicated by the owner and Muse; the decisions below are final.
2. Each implementation slice: implement, run the acceptance list, append an
   execution report to this brief, leave everything **uncommitted/unpushed**
   for Muse's diff review. One slice per session.

## Decisions (owner-approved 2026-12-22; do not relitigate)

- **Options-table API** for parameterized actions, keeping today's
  one-argument shortcut for compatibility:

  ```lua
  turtle.use()                                       -- defaults
  turtle.use("right")                                -- current shortcut
  turtle.use({ side = "right", power = 1, elevation = 15 })
  ```

  Contract: `side` ∈ `"left" | "right" | "inventory"` (omitted = automatic
  left-then-right, first success wins, as today); `power` finite, 0.1–1,
  default 1; `elevation` finite degrees, −90–90, default 0, **positive =
  up**. `useUp()`/`useDown()` keep fixed vertical direction and reject an
  explicit `elevation`; `power` allowed where applicable. Invalid types/
  ranges raise Lua errors; operational failures (no ammo etc.) return
  `false, reason`. A tool that cannot honor explicit aiming options fails
  without acting, so automatic dispatch can try the other side.
- **Ranged actions live in `use()`, melee in `attack()`.** Bow/crossbow:
  `use()` only. Trident: melee `attack()`, throw `use()`. Spear/mace:
  `attack()` only. Shears: `use()` plus `dig()` restricted by the vanilla
  shears breaking-speed tags, melee rejected (owner decision 2026-12-22,
  superseding the original use-only line).
- **Ammo comes from the selected inventory slot only.** No scanning other
  slots; the Lua script manages swapping. Implementation: weapon in the
  fake player's main hand, only the selected stack in the offhand; use
  vanilla projectile selection/consumption (Infinity, tipped/spectral
  arrows, rockets), sync the remainder back, never decrement twice.
- **Bow timing:** one turtle action (8-tick animation) simulates the draw
  at the requested `power` (nearest valid vanilla draw duration via
  `BowItem.getPowerForTime()` curve). Robots therefore shoot faster than a
  player's 20-tick full draw — accepted, document it. A successful call
  means a shot was fired, hit or miss.
- **Crossbow:** two `use()` calls — load from selected slot, then fire
  (second call works even if the selected slot changed). No `power`. Use
  vanilla `CHARGED_PROJECTILES` state (26.4.1 loads in
  `CrossbowItem.onUseTick()`, not `releaseUsing()`). Support arrows and
  firework rockets; preserve Multishot/Piercing via vanilla firing.
  Expose `charged` boolean in `getEquippedLeft()`/`getEquippedRight()`.
- **Trident throwing is its own slice (5).** Melee ships in slice 3.
  Throw semantics (slice 5): successful throw removes the upgrade and
  transfers the actual item to the projectile; Loyalty return restores
  the original side if free, else inventory, else drop; never duplicate
  or overwrite a replacement; Riptide throws rejected initially.
- **Spear:** base-damage jab via `attack()` first, five material tiers
  (copper/iron/golden/diamond/netherite), existing turtle reach (document
  the simplification vs. vanilla spear range). No kinetic charge bonus.
- **Mace:** ordinary melee damage only, no smash bonus. Configure/test
  damage explicitly — generic multiplier defaults to 3.0.
- **Shears in, fishing rod deferred** (bobber dies when the fake player
  inventory is cleared; needs its own ownership slice later).
- **Durability:** spears inherit material `TOOL_SETS` rules; shears follow
  iron-tier rules; bow/crossbow/mace/trident are enchantable with
  `WHEN_ENCHANTED` consumption.
- **`detectEntity[Up/Down]`** returns `true, { name, distance, isPlayer,
  tamed }` on success, `false` otherwise. Optional range: default 1.5
  blocks, max 16, finite > 0. Same origin/orientation as `attack()`,
  nearest intersected alive/pickable entity, block shapes obstruct (fluids
  don't), never load chunks. Reuse `WorldUtil.clip()` and
  `VanillaDetailRegistries.ENTITY`; `TamableAnimal.isTame()` for `tamed`.
  Health/display names wait for a future `inspectEntity()`.
- **Guarded attack** (`attack({ guard = true })`) is a **follow-up**, not
  this sprint. Note the known limitation: detect and attack are separate
  commands, so detection alone cannot guarantee friendly-fire safety.
- Command-computer retirement remains deferred; not part of this sprint.

## Codebase findings the implementation must respect (from slice 0)

- **Item-state persistence bug:** `TurtleTool.setToolStack()` early-returns
  when durability is not consumed, blocking *all* write-back of the
  equipped item. Separate durability consumption from state persistence:
  preserve the damage value when the tier prevents wear, but persist
  legitimate component changes and item transfers (crossbow charged state,
  thrown trident). `MutableUpgradeHandle.setItem()` already supports this.
- **Verb capabilities:** `TurtleToolBuilder`/`TurtleToolSpec` default to
  damage multiplier 3.0, unrestricted block breaking, no enchantments,
  `NEVER` durability, and `useTool()` dispatches ATTACK/DIG/USE to every
  tool. Add explicit per-upgrade verb capabilities (spec or extensible
  mechanism) so a bow gains no digging/melee. Preserve datapack defaults.
- **Dispatch:** parse string-or-table via `IArguments`/`ObjectLuaTable`
  (HTTP precedent), convert to an immutable Java value before queuing,
  carry it through `TurtleToolCommand`. Keep the public
  `ITurtleUpgrade.useTool(...)` signature compatible for third parties
  (optional extension or overload). Six Kotlin GameTest calls pass
  `Optional` directly to `use()`/`useDown()` — adapt or keep a helper.
- **Charged-item cleanup:** `TurtleTool.withEquippedItem()` clears the fake
  player inventory but does not stop an ongoing item use. Charged handling
  must leave the cached fake player clean on success and failure; never
  hold fake-player inventory state across ticks.
- **Datagen per slice:** upgrade registration + generated JSON, model
  registration + resource JSON, adjective translations (datagen fails
  without them), tags, durability, turtle module docs. `ItemUpgradeModel`
  is the starting point. Ranged kills drop loot at impact, not captured by
  the melee `DropConsumer` — document.

## Slicing (one slice per session; commit between slices)

1. **Slice 1 — options-table plumbing + bow.** Parse
   `{ side, power, elevation }` alongside the shortcut; verb capabilities;
   item-state persistence fix; isolated selected-slot ammo; bow upgrade
   (draw-and-fire in one action). Everything else reuses this.
2. **Slice 2 — crossbow.** Load/fire state machine, `charged` detail,
   ammo variants (arrows + rockets), Multishot/Piercing, persistence
   across unequip/re-equip.
3. **Slice 3 — mace, spear (5 tiers), melee trident, shears.**
4. **Slice 4 — `detectEntity[Up/Down]`.** Independent; may run earlier.
5. **Slice 5 — trident throwing** (ownership, Loyalty return, recovery).
Later, separate briefs: fishing rod, kinetic spear, guarded attack.

## Acceptance criteria (every implementation slice)

Run and report, in order:

1. `:common:runData` as a **separate invocation first** whenever
   registrations/models/tags/translations change; never in the same
   invocation as `assemble` (implicit-dependency failure).
2. `./gradlew assemble` (both loaders)
3. `./gradlew :core:test`
4. Fabric and NeoForge `runGametest` — all required GameTests pass; known
   optional failures are the baseline (`loot_test.chest_contains_disk`,
   `turtle_test.place_use_reach_limit`, NeoForge-only
   `inventory_test.brewing_stand_item_limit`), anything beyond is a
   regression.
5. `git diff --check`
6. REUSE lint scoped to tracked + newly added files (never the gitignored
   personal OpenCode files). New files: MPL-2.0, copyright
   "Vinícius Pontin". Substantively modified files gain a second
   `SPDX-FileCopyrightText: 2026 Vinícius Pontin` line. Never alter
   existing SPDX lines.

Required GameTest coverage per slice, following the `turtle.use()` slice's
patterns. Slice 1 at minimum: shortcut/`"inventory"`/automatic/explicit
side compatibility, options table parsing, invalid values (NaN, infinity,
bad side, malformed table), bow fires consuming from the selected slot,
empty/wrong selected slot fails even with arrows elsewhere, elevation and
power affect trajectory, enchanted-bow ammo consumption (Infinity),
unenchanted bow state persistence. For projectiles assert spawn, initial
trajectory and inventory changes promptly — no flaky long-distance impact
assertions.

## Guardrails

- Do not change Minecraft/NeoForge/Fabric versions (NeoForge stays
  26.4.1.3-beta; the .4 permission refactor is a separate slice).
- Do not commit or push. Leave everything in the working tree for review.
- Append an execution report to this brief after each slice: file-by-file
  summary, decisions taken, acceptance results. Write it early.
- Existing scripts must keep working: `turtle.use()`, `turtle.use("left")`,
  `turtle.attack()`, `turtle.attack("left")` unchanged in behavior.
- Update `@LuaFunction` javadoc and turtle module docs for every API
  change.

## Slice 1 execution report — 2026-12-22

Work started on branch `26.4` with the brief as the only untracked file.
Scope: `use` options and dispatch, tool capabilities, item write-back,
selected-slot ammunition, and the bow. Later slices are excluded. Changes
stay local, uncommitted and unpushed for review.

### Changes and decisions

- `TurtleAPI.java` (including module and Lua function docs) reads the side
  shortcut or a table while the arguments are live. Unknown fields, invalid
  numbers and vertical elevation raise Lua errors. Explicit aiming with
  `side = "inventory"` returns a failure before using the item.
- `TurtleUseOptions.java`, `ITurtleUpgrade.java`, `TurtleToolCommand.java`:
  immutable optional numbers preserve the distinction between omitted
  options and explicit defaults. A default overload protects existing
  upgrades from unsupported aiming requests and delegates ordinary calls.
- `TurtleVerb.java`, `TurtleToolBuilder.java`, `TurtleToolSpec.java`: added
  optional `verbs` to tool data. Omitting it retains all three actions.
- `TurtleUpgradeProvider.java` and `LanguageProvider.java`: registered
  `minecraft:bow` as a use-only, enchantable `when_enchanted` tool with
  an item model and the English adjective “Archery”. Vanilla checks the
  `minecraft:arrows` tag, so the bow needs no custom ammo or digging tag.
- `TurtleTool.java` checks verb support, separates item write-back from
  wear, and stops active use and clears the cached player in `finally`.
  The item's live component view distinguishes a tool that used its final
  point of durability from one transferred to another inventory or entity.
  Transferred items keep their original components.
  Ranged use copies only the selected stack to the offhand and writes back
  the vanilla remainder. `TurtleBow.java` starts use through the game mode,
  rounds power using `BowItem.getPowerForTime`, and releases immediately.
- Generated `data/minecraft/computercraft/turtle_upgrade/bow.json` and
  `assets/minecraft/computercraft/turtle_upgrade/bow.json` define the tool
  and model. `data/computercraft/{recipe,advancement/recipes/redstone}/turtle_normal/minecraft/bow.json`
  supplies the recipe and unlock. `assets/computercraft/lang/en_us.json`
  includes the new adjective. No generated file was edited by hand.
- `Turtle_Test.kt` migrates the six direct calls and adds immediate checks
  of spawn, velocity, slot isolation, cleanup, Infinity, arrow variants,
  damage and unequipping. Separate tests check an item-frame transfer and
  melee dispatch with a bow and sword. `turtle_test.use_options.lua` runs
  in CraftOS to check the public calls, invalid Lua values and which tool acts.
  Test-only `cctest/computercraft/turtle_upgrade/compass.json` exercises
  write-back by binding an ordinary non-wearing tool to a lodestone.
- `TurtlePlayer.java`: the first Fabric trajectory test showed `useUp`
  launching downward. In 26.4.1 `Entity.setXRot` clamps the old 270° pitch
  to +90°. The fake player now uses -90° for up and +90° for down.

SOURCE-VERIFIED: the local 26.4.1 Minecraft classes confirm offhand-first
projectile selection, the minimum firing power, and the boolean release
result on `BowItem`. The external documentation index ends at 26.3.

### Acceptance

After the first Fabric run caught the upward pitch issue, the full list
was repeated in order. Minecraft and loader versions are unchanged.

| Check | Final result |
| --- | --- |
| `./gradlew :common:runData` | Passed separately. The repeat generated no further changes on either loader. |
| `./gradlew assemble` | Passed for both loaders. Verified the bow classes and all four bow JSONs in both local jars. |
| `./gradlew :core:test` | Passed. 1,643 tests reported, 15 skipped, zero errors or failures. The repeat was up to date. |
| `./gradlew :fabric:runGametest` | Passed. All required tests passed in the 133-test run. Only `loot_test.chest_contains_disk` failed (optional). |
| `./gradlew :forge:runGametest` | Passed on NeoForge 26.4.1.3-beta. All required tests passed in the 133-test run. Optional failures: `loot_test.chest_contains_disk` and `inventory_test.brewing_stand_item_limit`. |
| `git diff --check` | Passed. Git warned about LF/CRLF conversion for generated `en_us.json`. Untracked files were checked separately for whitespace and JSON syntax. |
| Scoped REUSE | Passed for 2,505 files. Used `git ls-files -z --cached --others --exclude-standard`, copied the working files to a temporary Git repository and ran `pipx run pre-commit run reuse --all-files` there. Only the temporary copy was indexed. Generated files and test upgrade JSON use the existing `REUSE.toml` annotations. |

Both XML reports mark `bow_trajectory`, `bow_infinity`, `bow_preserves_item`,
`bow_cannot_attack`, `use_options`, `use_persists_tool_components` and
`use_transfers_tool` successful. The optional `turtle_test.place_use_reach_limit`
also passed on both final runs. Tests inspect arrows on the firing tick;
long-distance hits and in-client model appearance were not tested.

Extra checks: `:common:luaJavadoc`, `:common-api:checkstyleMain` and
`:common:compileTestModKotlin` passed. The generated turtle docs include
the new parameters, example and bow behavior. `:common:checkstyleMain`
still reports four existing findings in
`CommandPermission.java` and `PermissionRegistry.java`; `:common:spotlessKotlinCheck`
still reports `Computer_Test.kt`. These match the earlier chunk-loading
report and the three files are untouched.

## Slice 2 execution report — 2026-12-22

Started on `26.4` with Slice 1 committed and a clean working tree. Scope:
the crossbow upgrade, its equipped `charged` detail, docs, generated data
and GameTests. Changes stay local, uncommitted and unpushed for review.

### Changes and decisions

Use the crossbow stack's vanilla `CHARGED_PROJECTILES` component as the
source of truth. Loading uses the selected slot; firing uses the stored
projectiles even if the selection changes. Explicit `power` is unsupported.

- `TurtleUpgradeProvider.java` and `LanguageProvider.java`: registered
  `minecraft:crossbow` with the item model, English adjective “Crossbow”,
  `use` only, enchantments allowed and `when_enchanted` durability.
- Datagen produced `data/minecraft/computercraft/turtle_upgrade/crossbow.json`
  and `assets/minecraft/computercraft/turtle_upgrade/crossbow.json` for
  the tool and model, `data/computercraft/{recipe,advancement/recipes/redstone}/turtle_normal/minecraft/crossbow.json`
  for the recipe and unlock, and updated `assets/computercraft/lang/en_us.json`.
- `TurtleTool.java`: reject explicit power before either action, let
  automatic dispatch try the next tool, and populate the fake player's
  offhand only for loading. Slice 1 handles item write-back and cleanup.
- `TurtleCrossbow.java`: start use through the game mode, simulate the
  fully charged tick using the stack's charge duration, then check the
  component. Firing goes through vanilla item use with the firing call's
  aim. The held-projectile predicate accepts arrows and rockets; no new
  item or block tag is needed.
- `TurtleAPI.java`: both equipped-item queries add a boolean `charged`
  for crossbows. Updated the turtle module, use functions and equipped
  item docs, including a Lua example.
- `Turtle_Test.kt` and `turtle_test.crossbow_use.lua`: added immediate
  projectile, component, durability, inventory and cleanup assertions,
  plus a CraftOS test of power rejection, automatic fallback and firing
  after a slot change.

SOURCE-VERIFIED: in the local Minecraft 26.4.1 classes, `onUseTick`
loads at full charge and `use` fires the stored projectiles and clears
them. The external documentation index currently ends at 26.3.

### Acceptance

Ran in order, with Minecraft and loader versions unchanged:

| Check | Result |
| --- | --- |
| `./gradlew :common:runData` | Passed separately. Four new JSON files and one translation update. The repeat wrote zero files on both loaders. |
| `./gradlew assemble` | Passed for both loaders, including the Lua docs. Verified `TurtleCrossbow.class`, all four JSONs and the English adjective in both local jars. |
| `./gradlew :core:test` | Passed (up to date). XML reports: 1,643 tests, 15 skipped, zero errors or failures. |
| `./gradlew :fabric:runGametest` | All required tests passed. Of 140 tests, 139 succeeded and only the optional `loot_test.chest_contains_disk` failed. |
| `./gradlew :forge:runGametest` | All required tests passed on NeoForge 26.4.1.3-beta. Of 140 tests, 138 succeeded. Optional failures: `loot_test.chest_contains_disk` and `inventory_test.brewing_stand_item_limit`. |
| `git diff --check` | Passed with an LF/CRLF warning for generated `en_us.json`. Separately checked all six new files for whitespace and parsed the new JSONs. |
| Scoped REUSE | Passed. Copied all 2,511 paths from `git ls-files -z --cached --others --exclude-standard` into a temporary Git repository and ran `pipx run pre-commit run reuse --all-files` there. Ignored personal files were excluded; only the temporary copy was indexed. |

Both GameTest XML reports mark `crossbow_load`, `crossbow_fire`,
`crossbow_preloaded`, `crossbow_reequip`, `crossbow_multishot`,
`crossbow_rockets` and `crossbow_use` successful. Coverage includes a
preloaded Piercing II crossbow, an unenchanted crossbow with one point of
durability left, and a named rocket fired with Quick Charge III. The
optional `turtle_test.place_use_reach_limit` passed on both loaders.
Projectile checks cover spawn and initial motion. Long-distance impacts
and in-client model appearance were not tested.

Extra checks: corrected the existing import order in `TurtleUpgradeProvider.java`
and clarified the module docs, then repeated acceptance (including an explicit
`--rerun` of the NeoForge tests). `:common:spotlessJavaCheck` and
`:common:spotlessKotlinCheck` still fail on three untouched files:
`RecipeProvider.java`, `PermissionRegistry.java` and `Computer_Test.kt`.
Neither check reported a remaining violation in a Slice 2 file.

## Slice 3 execution report — 2026-12-22

Started on `26.4` with Slices 1–2 committed and a clean working tree.
Scope: the mace, copper/iron/golden/diamond/netherite spears, melee trident,
and shears, including generated resources, turtle documentation and GameTests.
Trident throwing remains in Slice 5. Changes stay local, uncommitted and
unpushed for review.

### Changes and decisions

- **Owner clarification for Slice 3:** equipped shears support `use()` and
  restricted `dig()`, with no `attack()`. This supersedes the use-only line
  above. `ComputerCraftTags.java` and `TagProvider.java` define
  `computercraft:turtle_shears_harvestable` as the union of Minecraft's
  extreme, major and minor shears breaking-speed tags. The standard turtle
  instant-break and always-breakable exceptions still apply.
- `TurtleUpgradeProvider.java` registers the eight upgrades and item models.
  Spears use `TOOL_SETS` for enchantments, wear and jab damage. Maces,
  tridents and shears use the same enchantable `when_enchanted` rule as
  iron tools. `LanguageProvider.java` adds “Mace”, “Trident”, “Shearing” and
  the shared “Spear” adjective.
- `TurtleTool.java` clears cached fall distance before vanilla checks for
  mace smash damage or knockback. The existing attack path hits one target
  at normal turtle reach. None of the seven weapons accepts `dig` or `use`.
- `TurtleAPI.java` documents reach, base damage, actions, wool collection
  and durability in the turtle module and Lua function comments.
- Datagen wrote `data/minecraft/computercraft/turtle_upgrade/` and
  `assets/minecraft/computercraft/turtle_upgrade/` definitions and models,
  `data/computercraft/{recipe,advancement/recipes/redstone}/turtle_normal/minecraft/`
  recipes and unlocks for all eight items, `data/computercraft/tags/block/turtle_shears_harvestable.json`
  and `assets/computercraft/lang/en_us.json`. Iron spear damage is set to
  3.0 in Java. The codec omits values equal to its default from JSON.
- `Turtle_Test.kt` adds a required test per weapon for health loss, range,
  disallowed actions, damaged item acceptance and wear before and after
  enchanting. Additional tests exercise bow and crossbow verb restrictions,
  shearing with plain and enchanted upgrades, selected-slot wool collection
  and restricted digging with shears.

SOURCE-VERIFIED: the local Minecraft 26.4.1 `MaceItem`, `TridentItem`,
`Item.Properties.spear` and `ToolMaterial` give ordinary attack damage of
6 (mace), 9 (trident) and 2/3/1/4/5 (copper/iron/golden/diamond/netherite
spears) including the player's base point. `ShearsItem` uses the three
speed tags and lists cobweb separately. The upgrade includes only the
requested tags and normal turtle exceptions. The external documentation
index ends at 26.3.

### Acceptance

Separate datagen, assembly and core tests passed. The first Fabric test
compile caught old wool constants in the new tests; switched to 26.4.1's
`Items.WOOL` and `Blocks.WOOL` colour collections. All ten new tests then
passed on both loaders. Added damaged-weapon and enchanted-shearing checks
and clarified the tool rules in the docs before repeating acceptance.

| Check | Final result |
| --- | --- |
| `./gradlew :common:runData` | Passed separately. The first run added 33 JSONs and updated English translations. Both loaders wrote zero files on the repeat. |
| `./gradlew assemble` | Passed for both loaders. Verified all 33 new JSONs and the four adjectives in both jars, and checked the generated `turtle.lua` docs. |
| `./gradlew :core:test --rerun` | Passed. XML reports: 1,643 tests, 15 skipped, zero errors or failures. |
| `./gradlew :fabric:runGametest --rerun` | All required tests passed. Of 150 tests, 149 succeeded and only the optional `loot_test.chest_contains_disk` failed. |
| `./gradlew :forge:runGametest --rerun` | All required tests passed on NeoForge 26.4.1.3-beta. Of 150 tests, 148 succeeded. Optional failures: `loot_test.chest_contains_disk` and `inventory_test.brewing_stand_item_limit`. |
| `git diff --check` | Passed with an LF/CRLF warning for generated `en_us.json`. All 33 untracked files passed separate whitespace and JSON syntax checks. |
| Scoped REUSE | Passed for 2,544 files. Copied exactly `git ls-files -z --cached --others --exclude-standard` to a temporary repository and ran `pipx run pre-commit run reuse --all-files` there. Only that copy was indexed. Generated JSONs use the existing `REUSE.toml` annotation. |

Both GameTest XML reports mark `mace_melee`, `trident_melee`, `copper_spear`,
`iron_spear`, `golden_spear`, `diamond_spear`, `netherite_spear`,
`use_only_tools`, `shears_equipped` and `shears_dig` successful. The
optional `turtle_test.place_use_reach_limit` passed on both. Tests cover
an eight-block fall distance on the cached mace wielder, rejection of
enchanted copper and damaged netherite spears, blue wool collection,
harvesting leaves, wool and vines, and refusal to dig stone. In-client
model appearance was not tested. Minecraft and loader versions are unchanged.

Extra checks: `:common-api:checkstyleMain` and `:common-api:spotlessJavaCheck`
passed. `:common:spotlessJavaCheck` and `:common:spotlessKotlinCheck` still
report the same three untouched files as Slice 2 (`RecipeProvider.java`,
`PermissionRegistry.java` and `Computer_Test.kt`). No changed file was flagged.

## Slice 4 execution report — 2026-12-22 to 2026-12-23

Started on `26.4` with Slices 1–3 committed and a clean working tree.
Scope: `turtle.detectEntity`, `detectEntityUp` and `detectEntityDown`, Lua
documentation and required GameTests. Detection and attack remain separate
commands. Changes stay local, uncommitted and unpushed for review.

### Changes and decisions

- `TurtleAPI.java` runs all three read-only queries on the server thread.
  The shared implementation validates the range, uses the same positioned
  turtle player and view vector as `attack()`, and adds `distance`,
  `isPlayer` and `tamed` to `VanillaDetailRegistries.ENTITY`'s basic `name`.
  Returning the Lua values directly keeps a miss to exactly one `false`;
  the existing turtle command queue sends an additional nil error slot on
  failure. The module and function docs cover reach and friendly fire.
- `WorldUtil.java` reuses `clip()` with a `BlockGetter` backed by
  `getChunkNow`. Missing chunks act as solid barriers, including for
  neighbour reads during collision checks. Existing callers keep the
  original level view. Detection extends the ray slightly and checks the
  actual hit against the requested range to include an exact endpoint.
- ROM `help/turtle.txt` lists the three functions. The existing `REUSE.toml`
  annotation covers this help file.
- `Turtle_Test.kt` and `turtle_test.detect_entity.lua` exercise the public
  Lua functions and their server-side hit and detail handling.

SOURCE-VERIFIED: the local Minecraft 26.4.1 classes confirm
`TamableAnimal.isTame()`, `ServerChunkCache.getChunkNow`, and vanilla
block traversal's block and fluid lookups. The external documentation
index currently ends at 26.3.

### Acceptance

Initial Java, Kotlin and Lua doc builds, `assemble` and `:core:test` passed.
The first Fabric run passed eight of the nine detection tests. The isolated
Nether fixture kept its neighbour unloaded, but the cow in the source chunk
was not yet visible. Updated the fixture to wait for entity tracking in the
source chunk and verify the server can see the cow before running detection.
NeoForge then ran through the test timeout during asynchronous generation.
The fixture now generates only the source chunk synchronously before waiting
for entity tracking. Both the hit and miss check that the neighbouring chunk
stays unloaded. A vertical ray above the Nether roof checks the 16-block
endpoint. The temporary source ticket is removed during cleanup.

Repeated acceptance in order with Minecraft and loader versions unchanged:

| Check | Final result |
| --- | --- |
| `./gradlew :common:runData` | Not applicable. No registrations, models, tags or translations changed. |
| `./gradlew assemble` | Passed for both loaders. Verified the three API names, loaded-chunk reader and ROM help in both jars, and all three optional `range` signatures in the generated HTML. |
| `./gradlew :core:test --rerun` | Passed. XML reports: 1,643 tests, 15 skipped, zero errors or failures. |
| `./gradlew :fabric:runGametest --rerun` | All required tests passed. Of 159 tests, 158 succeeded. Only the optional `loot_test.chest_contains_disk` failed. |
| `./gradlew :forge:runGametest --rerun` | All required tests passed on NeoForge 26.4.1.3-beta. Of 159 tests, 157 succeeded. Optional failures: `loot_test.chest_contains_disk` and `inventory_test.brewing_stand_item_limit`. |
| `git diff --check` | Passed. Also checked the new Lua file separately for trailing whitespace and a final newline. |
| Scoped REUSE | Passed for all 2,545 paths from `git ls-files -z --cached --others --exclude-standard`. Ran `pipx run pre-commit run reuse --all-files` in a temporary Git repository containing those working files. Only the temporary copy was indexed. |

Both GameTest XML reports mark all nine new tests successful. `detect_entity`
runs in CraftOS and checks return counts, defaults, fractional ranges and Lua
errors on all three functions, including NaN, infinities, incorrect types
and out-of-bounds numbers. The other eight tests cover the nearest live
target, an off-axis entity, a dead mob, stone, open and closed trapdoors,
water, inclusive range boundaries, both vertical directions, a player,
a wolf before and after taming, dropped items and an unloaded neighbour.
The optional `turtle_test.place_use_reach_limit` passed on both loaders.

Extra checks: `:common:compileTestModKotlin`, `:common:luaJavadoc` and
`:common:lintLua` passed. After adding the missing `WorldUtil` Javadoc tags,
`:common:checkstyleMain` reports only four existing findings in
`CommandPermission.java` and `PermissionRegistry.java`. The two common
Spotless checks report existing issues in `RecipeProvider.java`,
`PermissionRegistry.java` and `Computer_Test.kt`. None of these files changed.

## Slice 5 execution report — deferred by owner decision 2026-12-23; 1.131.0 ships slices 1-4, trident throwing resumes later (candidate split: 5a non-Loyalty throw, 5b Loyalty return)

Started on `26.4` with Slices 1–4 committed and a clean working tree. Scope:
trident throwing, item ownership and Loyalty recovery, behavior documentation,
and the required GameTests. Changes remain uncommitted and unpushed.

### Changes and decisions

Implementation and acceptance results will be recorded here as the slice proceeds.

### Slice 5a progress — 2026-12-23

Implementation started from the approved Slice 5a design. The scope is limited to
non-Loyalty trident throwing through `turtle.use()` with transactional transfer,
failed-throw rollback, Riptide/Loyalty rejection, and vanilla Channeling
processing. No version files, Loyalty recovery, or unrelated weapon behavior are
being changed. Acceptance checks and the file-by-file report will be filled in
below as implementation and validation complete.

The local 26.4.1 classes confirm that `TridentItem.releaseUsing()` mutates the
held stack and synchronously adds a `ThrownTrident`; the implementation will
capture newly added entities by UUID before generic write-back. `ThrownTrident`
will remain vanilla-owned so its pickup stack and Channeling processing are
preserved.

### Progress checkpoint — initial validation

- `:common:compileJava`, `:common:compileTestModKotlin` and `:common:luaJavadoc`
  passed. `assemble` and `:core:test` passed.
- The first Fabric GameTest run exposed one new required failure in
  `trident_throw_transfers_upgrade`: the use action returned false. The other
  160 tests passed; `loot_test.chest_contains_disk` was the sole optional
  failure. Investigating the test report and vanilla throw preconditions before
  proceeding to the NeoForge acceptance run.

- Root cause was the generated trident verb list retaining attack-only
  behavior. Updated the registered definition to allow use and regenerated
  resources. The follow-up run confirmed this dispatch change requires updating
  the shared melee capability test to expect trident use. Full validation is
  continuing after that test correction.


## Slice 5 design (approved 2026-12-23, split into 5a/5b)

Design review by Astra (OmniAI), adjudicated and approved by the owner.
Verified: `TurtleTool` writes the fake player's main-hand stack back
immediately after `use()`; `stopUsingItem()` in `finally` only clears use
state, it does not call `releaseUsing()`. `TridentItem.releaseUsing()`
requires 10 ticks, damages and consumes the hand stack, then creates a
`ThrownTrident` with a one-count copy. `ThrownTrident` persists its pickup
stack and Loyalty level; vanilla return depends on a live entity owner.

### Throw transaction (5a)

1. Trident-specific use path. Reject Riptide before starting use, leaving
   the upgrade untouched.
2. Start vanilla use, invoke `TridentItem.releaseUsing()` at the 10-tick
   threshold before any turtle write-back. Capture the actual spawned
   `ThrownTrident`; the boolean alone is insufficient.
3. On confirmed spawn, the projectile's pickup stack is the sole physical
   trident; remove the upgrade. Generic `setToolStack()` receives a
   `TRANSFERRED` result and skips restoration/write-back.
4. On failure, discard any partial projectile and restore the original
   upgrade exactly once. No pending record is created.
5. **5a hands Loyalty throws to the 5b recovery path.** Riptide remains rejected.
   Channeling is preserved via vanilla hit processing.

### Loyalty ownership (5b)

- Persistent turtle UUID in `TurtleBrain` (`writeToNBT`/`readFromNBT`);
  pending-flight record { flight UUID, projectile UUID, original side,
  state OUT/RETURNING } — metadata only, never a second recoverable stack.
- Ownership marker component (turtle UUID, flight UUID, original side) on
  the projectile's pickup stack; survives entity/chunk unloading via
  `AbstractArrow` saving. Fake-player owner stays for damage attribution
  and Channeling.
- Server-side `ThrownTrident` hook: detect return phase, direct toward the
  turtle's current original-side position, claim before vanilla pickup,
  protect marked projectiles from unrelated pickup while the turtle is
  unloaded, preserve RETURNING across projectile unload.
- On claim: discard projectile first, strip marker, equip original side if
  empty, else inventory-store/drop path. Replacement never overwritten.
- Movement: `teleportTo()` transfers the same brain, UUID and records
  travel. Chunk unload: retain record and marker, recovery waits. Actual
  removal (distinguished via `hasMoved()`): orphan pending flights, claim
  and drop loaded projectiles immediately, persistent tombstone keyed by
  projectile UUID for unloaded ones, dropped on next load.

### Slicing

- **5a — throw transaction:** transactional write-back, projectile
  transfer, failed-throw rollback, and Riptide rejection,
  Channeling coverage.
- **5b — Loyalty recovery:** turtle identity, flight metadata, marker,
  return interception, replacement handling, movement/unload/removal.

## Slice 5a execution report — 2026-12-23

Implemented only the approved non-Loyalty throw slice. Changes remain local
and uncommitted on branch `26.4`; Minecraft remains 26.4.1 and NeoForge
remains 26.4.1.3-beta.

### Files and decisions

- `TurtleTrident.java` runs the vanilla `use()` and release path at the
  trident threshold. Riptide and Loyalty are rejected before item use, and
  explicit `power` is rejected. It snapshots existing trident projectile
  UUIDs, captures the newly spawned `ThrownTrident`, and only reports a
  transfer when exactly one new projectile exists. Failure discards partial
  projectiles and restores the saved upgrade stack once; success removes the
  upgrade and leaves the projectile pickup stack as the sole trident.
- `TurtleTool.java` adds the `TRANSFERRED` action outcome and skips generic
  item restoration for it. Existing `finally` cleanup still stops fake-player
  use state and clears the cached inventory.
- `TurtleUpgradeProvider.java` now enables `USE` alongside `ATTACK` for the
  trident. Datagen updated the generated trident upgrade JSON.
- `TurtleAPI.java` and ROM `help/turtle.txt` document throwing, transfer,
  unsupported Loyalty/Riptide behavior and Channeling. Vanilla projectile hit
  processing remains responsible for Channeling.
- `Turtle_Test.kt` covers one-projectile transfer, projectile-owned wear and
  Channeling enchantment preservation, upward elevation, Loyalty/Riptide and
  unsupported-power rejection, failed-release rollback, cleanup, and melee
  behavior. The shared melee helper now recognizes trident `use()` as a
  transfer action.

### Acceptance

| Check | Result |
| --- | --- |
| `./gradlew :common:runData` | Passed separately; regenerated the trident upgrade definition. |
| `./gradlew assemble` | Passed for Fabric and NeoForge. |
| `./gradlew :core:test --rerun` | Passed; 1,643 tests, 15 skipped, no failures. |
| `./gradlew :fabric:runGametest --rerun` | All 163 required tests passed. Optional baseline failure: `loot_test.chest_contains_disk`. |
| `./gradlew :forge:runGametest --rerun` | All 163 required tests passed on NeoForge 26.4.1.3-beta. Optional baseline failures: `loot_test.chest_contains_disk` and `inventory_test.brewing_stand_item_limit`. |
| `git diff --check` | Passed; Git printed only line-ending conversion warnings for the brief and generated trident JSON. |
| Scoped REUSE lint | Passed using `git ls-files -z --cached --others --exclude-standard` copied into a temporary repository, then `pipx run pre-commit run reuse --all-files`. |

No version files were changed. No Loyalty return/recovery behavior was
implemented; it remains Slice 5b.

## Slice 5b execution report — 2026-12-23

Started on `26.4` from `df6aca131` with a clean working tree. Scope: Loyalty
return, ownership across movement and unload, orphan recovery on removal, and
the corresponding documentation and GameTests. Minecraft and loader versions
will stay unchanged. Changes will remain uncommitted and unpushed for review.

### Implementation progress

The approved design keeps the only physical trident in the projectile until
claim. The turtle will persist the identity and flight metadata needed to
recognize it. Implementation and acceptance results will be recorded below.

### Changes and decisions

- `TurtleBrain` now persists a UUID generated for the turtle and a metadata-only
  list of pending flights (`flight`, projectile UUID, original side and
  `OUT`/`RETURNING`). `transferStateFrom` keeps the same brain, identity and
  records while a turtle moves.
- `TridentOwnership` is a persistent, network-synchronised item component. A
  Loyalty throw marks the projectile pickup stack with the turtle UUID, flight
  UUID and original side, then removes the upgrade. The projectile remains the
  sole physical trident.
- `TurtleTridentRecovery` runs server-side. Marked projectiles transition to
  `RETURNING`, steer toward the current original-side position, and are claimed
  before ordinary pickup. Claim discards the projectile first, strips the
  marker from the recovered copy, equips the original side when empty, then
  stores in inventory or drops without overwriting a replacement.
- `AbstractArrowMixin` protects marked tridents from unrelated player pickup.
  Recovery waits while the turtle is unavailable and retains the flight record
  and marker through entity saving/chunk unloading. `hasMoved()` prevents a
  move from being treated as removal; genuine removal records projectile UUIDs
  in the world-level `turtle_trident_orphans` SavedData record. A marked
  projectile is dropped with its marker stripped as soon as it loads, and its
  tombstone is then cleared.
- `TurtleAPI` and the Slice 5 tests now describe Loyalty as supported and keep
  Riptide rejected. The Loyalty GameTest verifies transfer, marker ownership
  and pending metadata; the existing non-Loyalty, Channeling and rollback tests
  remain in place.

### Acceptance

| Check | Result |
| --- | --- |
| `./gradlew :common:runData` | Not applicable. Slice 5b adds a registered data component but no datagen registrations, models, tags or translations. |
| `./gradlew assemble` | Passed for Fabric and NeoForge. |
| `./gradlew :core:test --rerun` | Passed; 1,643 tests, 15 skipped, no failures. |
| `./gradlew :fabric:runGametest --rerun` | All required tests passed. Optional baseline failure: `loot_test.chest_contains_disk`. |
| `./gradlew :forge:runGametest --rerun` | All required tests passed on NeoForge 26.4.1.3-beta. Optional baseline failures: `loot_test.chest_contains_disk` and `inventory_test.brewing_stand_item_limit`. |
| `git diff --check` | Passed; only the repository's existing line-ending conversion warnings were printed. |
| Scoped REUSE lint | Passed with `pipx run pre-commit run reuse --all-files`; no touched file reported a license error. |

The implementation deliberately leaves all changes uncommitted and unpushed.
The tombstone round-trip is implemented with `SavedData`; a restart is not
simulated by GameTest, so runtime coverage exercises the load-time drop path
and compilation/serialization covers the SavedData codec and persistence hook.
