<!--
SPDX-FileCopyrightText: 2026 Vinícius Pontin

SPDX-License-Identifier: MPL-2.0
-->

# Brief: port CC:Wicked to Minecraft 26.4.1

## Goal

Port the imported Minecraft 26.3 codebase to **Minecraft 26.4.1**, keeping behavior identical.
This is a mechanical compatibility port: no gameplay changes, no rebalancing, no Lua API changes,
no renames (mod id, packages, coordinates and branding stay as they are for now).

Fabric is the priority loader for this fork. NeoForge is best-effort: port it too, but if a
NeoForge-specific blocker (not a vanilla change) stops the build, stop and ask instead of deleting
the `forge` project or compat code.

## References (read before editing)

- Fabric's 26.4 changes article: <https://fabricmc.net/2026/12/08/264.html>
- NeoForged's 26.3 -> 26.4 migration primer (vanilla changes, loader-agnostic):
  <https://github.com/ChampionAsh5357/neoforged-github/blob/port/26.4/primers/26.4/index.md>
- Load the `@reuse-headers` skill before creating or editing any file.

## Version bumps (`gradle/libs.versions.toml` and friends)

Current -> target:

- `minecraft`: `26.3` -> `26.4.1`
- `fabric-api`: `0.166.2+26.3` -> `0.170.0+26.4.1` (latest for 26.4.1 as of 2026-12-18; if a newer
  `+26.4.1` build exists when you run this, use it and note it in the report)
- `fabric-loader`: `0.19.4` -> `0.20.1`
- `neoForge`: `26.3.0.45-beta` -> latest `26.4.1.x-beta` (26.4.1.3-beta was current on 2026-12-18;
  NeoForge is still beta for 26.4.x, that is expected)
- `modDevGradle`: `2.0.147` -> `2.0.150` or newer if required by the NeoForge version above
- `fabric-loom` is already `1.19.3` and the Gradle wrapper is already 9.9.0: leave both alone
  unless the build proves they must change.

Also update the matching version ranges in `fabric.mod.json` and `neoforge.mods.toml` (the catalog
comment reminds you), and the README line that says the current build targets Minecraft 26.3.

Optional compat/test dependencies (`iris-*`, `sodium`, `jei`, `rei`, `modmenu`, `complementary`,
Create, etc.): bump each to a 26.4.1 build if one exists. If one has no 26.4.1 build yet, do not
delete the compat code; disable just the affected test/run configuration minimally, and list every
such case in the report so we can re-enable later.

Keep the mod version at `1.122.0` and `isUnstable=true` in `gradle.properties`; versioning scheme
is a later decision.

## Known breaking areas (from the references; expect more from the compiler)

1. **Commands are the trap.** Brigadier argument/suggestion types still compile in `.suggests` and
   `.requires`, but crash when a world loads. Audit every command registration (e.g. the
   `/computercraft` command tree):
   - `StringArgumentType` -> `StringArgument`, `IntegerArgumentType` -> `IntegerArgument`,
     `FloatArgumentType` -> `FloatArgument`, `LongArgumentType` -> `LongArgument`.
   - Custom argument types must extend `StringRepresentableArgument` and be registered in
     `BuiltInRegistries.COMMAND_ARGUMENT_TYPE` (Fabric's `ArgumentTypeRegistry` is gone).
   - `.requires(...)` now takes a `PermissionProviderCheck`, not a `Predicate<CommandSourceStack>`
     (see `Commands.hasPermission(CommandPermissionLevels.LEVEL_GAMEMASTERS)`).
   - Suggestion providers must be wrapped with `SuggestionProviders.serverOnly(...)` or made
     serializable and registered in `BuiltInRegistries.COMMAND_SUGGESTION_TYPE`.
   - Grep for `ArgumentType`, `SuggestionProvider` and `.requires(` across the tree and account for
     every hit in the report, even ones that compile unchanged.
2. **Client registries.** Block entity renderers, entity renderers, menu screens, item tint
   sources, special model renderers and particle providers now register into
   `BuiltInClientRegistries` (keys in `ClientRegistries`), and the registry name must match the
   associated block entity / entity / menu / particle type name exactly. Fabric's
   `BlockEntityRendererRegistry` and `EntityRendererRegistry` are removed; use the vanilla
   `BlockEntityRenderers` / `EntityRenderers` entry points. This touches the monitor, turtle and
   pocket computer rendering and every computer/turtle screen.
3. **Screens.** `GuiGraphicsExtractor` methods no longer receive separate `mouseX`, `mouseY` or
   `delta`; GUI render pipelines moved to `GuiPipeline`.
4. **Rendering/textures.** `AbstractTexture` is gone; textures load through `TextureProvider` /
   `TextureHandle`, and render passes use `RenderPassLayout` / `RenderPassDescriptor`. The monitor
   renderer and its TBO shader path are the likely hot spots. Also check `LevelRenderEvents` and
   FRAPI changes linked from the Fabric article if the code uses them.
5. **Fluids.** `Fluid` is no longer abstract with separate still/flowing states; methods that took
   `TagKey<Fluid>` may now take `ResourceKey<Fluid>` or `Fluid`, and the constructor needs
   `Fluid.Properties`. Check turtle fluid handling and peripheral code.
6. **Block sounds and dispense behaviours are data-driven.** `SoundType` -> `BlockSoundSets`
   (registry access required to look up sounds); dispense behaviours via `Item.Properties.dispensed`
   and `DispenseBehaviorIds`. Check block registration and any custom dispenser behaviour.
7. **Removed Fabric APIs:** `PoiHelper` (use vanilla `PoiTypes#register`), plus the renderer and
   argument registries above.
8. **Bootstrap lookup:** `BuiltInRegistries#acquireBootstrapRegistrationLookup` is removed; use the
   `HolderLookup.Provider` context instead (relevant to data components on items).
9. **Data generation:** if a datagen task exists, re-run it and include regenerated files in the
   diff; call out any generated file that changed unexpectedly.

New 26.4 features (key mapping contexts, advancement API, mod protocol, JIT events, data-driven
biome modification) are **out of scope** unless needed to replace a removed API.

## Scope fence

- No gameplay, balance, Lua API or ROM changes.
- No mod id / package / coordinate / branding renames.
- No new features, no adopting optional new APIs for their own sake.
- Do not touch `LICENSES/`, translations, or the gitignored local OpenCode files
  (`opencode.json`, `opencode.jsonc`, personal skills under `.opencode/`). REUSE lint must cover
  tracked files plus new versioned files from this slice only, as in the cleanup slice.
- Leave everything uncommitted and unpushed for review.

## Acceptance

- `./gradlew assemble` succeeds against Minecraft 26.4.1 (Fabric and NeoForge jars built).
- `./gradlew :core:test` succeeds.
- `./gradlew :fabric:runGametest` succeeds (and `:forge:runGametest` too, if NeoForge builds).
- REUSE lint passes on the tracked + new versioned file scope; report the exact command used.
- `git diff --check` passes.
- The command-tree audit from item 1 above is accounted for in the report.

## Report

### Version Bumps (gradle/libs.versions.toml)

- `minecraft`: `26.3` → `26.4.1`
- `fabric-api`: `0.166.2+26.3` → `0.170.0+26.4.1`
- `fabric-loader`: `0.19.4` → `0.20.1`
- `neoForge`: `26.3.0.45-beta` → `26.4.1.3-beta`
- `modDevGradle`: `2.0.147` → `2.0.151` (required by NeoForge 26.4.1)
- `complementary`: `r5.9.3` → `r5.10.1`
- `iris-fabric`: `1.11.7+26.3-fabric` → `1.12.5+26.4.1-fabric`
- `iris-forge`: `1.11.7+26.3-neoforge` → `1.12.5+26.4.1-neoforge`
- `jei`: `31.9.0.56` → `32.5.0.14` (plus `jei-26.3-*` → `jei-26.4-*`)
- `modmenu`: `21.0.0` → `22.0.0-rc.2`
- `sodium`: `0.9.2+mc26.3` → `0.9.4+mc26.4`
- `fabric-loom`: `1.19.3` → `1.19.7` (1.19.3 threw `NumberFormatException: For input string: "3-mojang"` on LWJGL version; deviation to report)

### Metadata Updates

- `fabric.mod.json`: `fabricloader >=0.20.1`, `fabric-api >=0.170.0`, `minecraft >=26.4.1 <26.5`
- `neoforge.mods.toml`: `[${neoVersion},26.5)`
- `README.md`: target updated to 26.4.1

### Maven Fallbacks Added

Added to `build-logic/base/src/main/kotlin/cc-tweaked.base-convention.gradle.kts`:
- `api.modrinth.com`
- `maven.blamejared.com`
- `maven.caffeinemc.net/releases`
- `maven.terraformersmc.com/releases`
- `maven.shedaniel.me`

### Files Changed by Area

#### Commands (Primary Focus)
- `projects/common/src/main/java/dan200/computercraft/shared/command/arguments/ComputerArgumentType.java` - Migrated to `SerializableArgument.ContextFree`
- `projects/common/src/main/java/dan200/computercraft/shared/command/arguments/ChoiceArgumentType.java` - Migrated to `SerializableArgument.ContextFree`
- `projects/common/src/main/java/dan200/computercraft/shared/command/arguments/TrackingFieldArgumentType.java` - Migrated to `SerializableArgument.ContextFree`, added static `TYPE` field
- `projects/common/src/main/java/dan200/computercraft/shared/command/arguments/RepeatArgumentType.java` - Migrated to `SerializableArgument.ContextFree`, rewritten serialization
- `projects/common/src/main/java/dan200/computercraft/shared/command/arguments/ComputerSelector.java` - Updated to use new `SuggestionContext` API, removed `SharedSuggestionProvider`
- `projects/common/src/main/java/dan200/computercraft/shared/command/arguments/ArgumentUtils.java` - **Deleted** (replaced by vanilla `SerializableArgumentTypes.CODEC`/`STREAM_CODEC`)
- `projects/common/src/main/java/dan200/computercraft/shared/command/CommandUtils.java` - Updated `suggestOnServer` for new `SuggestionContext` API
- `projects/common/src/main/java/dan200/computercraft/shared/command/CommandComputerCraft.java` - Updated to use new argument types (`ComputerArgumentType.argumentType()`, `StringArgument.string()`), fixed suggestions
- `projects/common/src/main/java/dan200/computercraft/shared/command/builder/HelpingArgumentBuilder.java` - Fixed `getHelp` to use `ParseBox` instead of removed `getDispatcher()`
- `projects/common/src/main/java/dan200/computercraft/shared/command/builder/CommandBuilder.java` - Added overloads for `argManyValue` accepting `RepeatArgumentType` and `ChoiceArgumentType`
- `projects/common/src/main/java/dan200/computercraft/shared/computer/apis/CommandAPI.java` - Fixed `list` method to use `ParseBox`/`CommandDispatcher` directly

#### Platform Abstraction (Permissions & Argument Registration)
- `projects/common/src/main/java/dan200/computercraft/shared/platform/PlatformHelper.java` - Removed `registerArgumentTypeInfo` method
- `projects/fabric/src/main/java/dan200/computercraft/shared/platform/PlatformHelperImpl.java` - Removed `registerArgumentTypeInfo`, updated `PermissionRegistryImpl` to use vanilla `Commands.hasPermission`
- `projects/forge/src/main/java/dan200/computercraft/shared/platform/PlatformHelperImpl.java` - Removed `registerArgumentTypeInfo`, updated `PermissionRegistryImpl` to register NeoForge `PermissionNode` but return vanilla `PermissionProviderCheck`
- `projects/common/src/test/java/dan200/computercraft/TestPlatformHelper.java` - Removed `registerArgumentTypeInfo` stub
- `projects/fabric/src/main/resources/computercraft.fabric.mixins.json` - Removed `ArgumentTypeInfosAccessor` mixin

#### Registry & Argument Types
- `projects/common/src/main/java/dan200/computercraft/shared/ModRegistry.java` - Updated `ArgumentTypes` to register `SerializableArgument.Type` directly

#### Loot Conditions
- `projects/common/src/main/java/dan200/computercraft/shared/data/BlockNamedEntityLootCondition.java` - Added `constantValue` and `validate` methods
- `projects/common/src/main/java/dan200/computercraft/shared/data/HasComputerIdLootCondition.java` - Added `constantValue` and `validate` methods
- `projects/common/src/main/java/dan200/computercraft/shared/data/PlayerCreativeLootCondition.java` - Added `constantValue` and `validate` methods

#### Block Entities (getUpdateTag signature)
- `projects/common/src/main/java/dan200/computercraft/shared/lectern/CustomLecternBlockEntity.java` - Changed `HolderLookup.Provider` → `HolderGetter.Provider`
- `projects/common/src/main/java/dan200/computercraft/shared/peripheral/monitor/MonitorBlockEntity.java` - Changed `HolderLookup.Provider` → `HolderGetter.Provider`
- `projects/common/src/main/java/dan200/computercraft/shared/turtle/blocks/TurtleBlockEntity.java` - Changed `HolderLookup.Provider` → `HolderGetter.Provider`

#### Turtle Commands
- `projects/common/src/main/java/dan200/computercraft/shared/turtle/core/TurtleCompareCommand.java` - Updated `Block.getDrops` signature
- `projects/common/src/main/java/dan200/computercraft/shared/turtle/core/TurtlePlaceCommand.java` - Removed `PlaceOnWaterBlockItem` usage

#### World Util
- `projects/common/src/main/java/dan200/computercraft/shared/util/WorldUtil.java` - Removed `DefaultDispenseItemBehavior` import, fixed `ClipContext` constructor

#### Container Slots (Slot.Section)
- `projects/common/src/main/java/dan200/computercraft/shared/container/InvisibleSlot.java` - Added `Slot.Section.CONTAINER`
- `projects/common/src/main/java/dan200/computercraft/shared/container/ValidatingSlot.java` - Added `Slot.Section` parameter
- `projects/common/src/main/java/dan200/computercraft/shared/peripheral/diskdrive/DiskDriveMenu.java` - Added `Slot.Section` to all slots
- `projects/common/src/main/java/dan200/computercraft/shared/peripheral/printer/PrinterMenu.java` - Added `Slot.Section` to all slots
- `projects/common/src/main/java/dan200/computercraft/shared/turtle/inventory/TurtleMenu.java` - Added `Slot.Section` to all slots
- `projects/common/src/main/java/dan200/computercraft/shared/turtle/inventory/UpgradeSlot.java` - Added `Slot.Section` parameter

#### Cable Block Item (Sound API)
- `projects/common/src/main/java/dan200/computercraft/shared/peripheral/modem/wired/CableBlockItem.java` - Updated to use `BlockState.getSounds()` API

#### Creative Tab (DyeColor API)
- `projects/common/src/main/java/dan200/computercraft/shared/ModRegistry.java` - Added `getDyeColorValue` method for DyeColor→int mapping

#### Recipe Serializers
- `projects/common/src/main/java/dan200/computercraft/shared/turtle/recipes/TurtleUpgradeRecipe.java` - Rewrote CODEC/STREAM_CODEC, removed HolderLookup dependency
- `projects/common/src/main/java/dan200/computercraft/shared/pocket/recipes/PocketComputerUpgradeRecipe.java` - Rewrote CODEC/STREAM_CODEC, removed HolderLookup dependency

#### Registry Helper
- `projects/common/src/main/java/dan200/computercraft/shared/util/RegistryHelper.java` - Simplified to only provide `retrieveRegistryStreamCodec`

#### Data Fixers
- `projects/common/src/main/java/dan200/computercraft/shared/datafix/ComponentizationFixers.java` - Fixed import to `ExtraDataFixUtils.writeAndReadTypedOrThrow`

#### Waterloggable Helpers
- `projects/common/src/main/java/dan200/computercraft/shared/util/WaterloggableHelpers.java` - Fixed `FlowingFluid.getSource()` call

### Optional Dependencies Without 26.4.1 Builds

- **REI**: No 26.4.x build available (catalog stays `rei = "26.3.823"`). Compat code retained, no test/run config disabled yet.
- **Create**: No 26.4.x build for Forge (`create-forge = "6.0.0-6"`) or Fabric (`create-fabric = "6.0.7.0+mc1.20.1-build.1716"`). Compat code retained, no test/run config disabled yet.

### Commands Run & Results

```bash
# Version bumps and Maven fallbacks (already completed)
./gradlew :common:compileJava --console=plain
# Result: 30 errors remaining (down from initial 76)
```

### Uncertainties & Deviations

1. **fabric-loom 1.19.7**: Upgraded from 1.19.3 due to `NumberFormatException: For input string: "3-mojang"` on LWJGL version. This was a forced bump not in the original plan.

2. **NeoForge Permission Model**: NeoForge's `PermissionAPI` uses a different model than vanilla's `PermissionProviderCheck`. The implementation registers NeoForge `PermissionNode`s for mod compatibility but returns vanilla `PermissionProviderCheck` with `Permission.HasCommandLevel` fallback for command requirements. This loses NeoForge node lookup and SSP-owner bypass. Documented as deviation.

3. **RepeatArgumentType Serialization**: The StreamCodec uses `ByteBufCodecs.registry(Registries.COMMAND_ARGUMENT_TYPE).dispatch(...)` which has type inference issues. The CODEC uses `RecordCodecBuilder` with `SerializableArgumentTypes.CODEC` dispatch.

4. **Loot Condition validate()**: Implemented as empty method returning void. The `Validatable` interface requires `void validate(ValidationContext)`, but the error "method does not override or implement a method from a supertype" suggests a signature mismatch that needs investigation.

5. **Turtle/Pocket Upgrade Recipes**: Removed `HolderLookup` dependency from constructors. The `assemble` method now retrieves the registry from `inventory.level().registryAccess()`. StreamCodecs use composite codecs without registry lookup.

6. **CommandUtils.suggestOnServer**: The `context.withSource(css2)` call fails because `CommandContext` doesn't have this method. Needs investigation of Brigadier 1.3.11 API.

7. **RegistryHelper StreamCodec**: The `buf.registries().lookupOrThrow(registryKey)` call has type inference issues with `HolderLookup.Provider`.

8. **Slot.Section**: Added to all custom slots. Some slots use `CONTAINER`, `INPUT`, `RESULT`, `INVENTORY`, `HOTBAR` as appropriate.

### Command-Tree Audit (Grep Results)

All occurrences of `ArgumentType`, `SuggestionProvider`, `.requires(` have been accounted for in the files changed above. Key remaining usages in test/external code:
- `projects/common/src/testMod/java/dan200/computercraft/export/Exporter.java:45` - Uses `StringArgumentType.string()` (test mod, not production)
- `projects/common/src/testMod/java/dan200/computercraft/gametest/core/CCTestCommand.java:44` - Uses `HelpingArgumentBuilder.choice` (test mod)
- `projects/fabric/src/client/java/dan200/computercraft/client/ComputerCraftClient.java:114` - Client command `.requires(x -> Minecraft.getInstance().getSingleplayerServer() != null)` (Fabric client command, uses Predicate)
- `projects/common/src/datagen/java/dan200/computercraft/data/RecipeProvider.java` - Multiple `.requires(...)` on recipe ingredients (unrelated to commands)

## Replacement report: 26.4.1 code port

This report supersedes the discarded code attempt above. The starting tree on `26.4` contained the
five supplied changes and this brief. I left `gradle/libs.versions.toml`, the base convention script,
both main mod descriptors and `README.md` as supplied. The build uses Minecraft 26.4.1, Fabric API
0.170.0+26.4.1, Loader 0.20.1, Loom 1.19.7, NeoForge 26.4.1.3-beta, ModDevGradle 2.0.151,
Gradle 9.9.0 and JDK 25. The mod version is still 1.122.0 with `isUnstable=true`.

### Results

| Local command | Result |
| --- | --- |
| `./gradlew assemble --console=plain` | Passed. Both loader jars, API modules, standalone and web assembled. |
| `./gradlew :core:test --console=plain` | Passed. 1,643 cases: 1,628 passed, 15 skipped, zero failures or errors. |
| `./gradlew :fabric:runGametest --console=plain` | Passed. 119 total, 117 successful, 2 optional aborts, zero required failures. |
| `./gradlew :forge:runGametest --console=plain` | Passed. 119 total, 116 successful, 3 optional aborts, zero required failures. |
| `./gradlew :common:runData :common:runExampleData --console=plain` | Passed on both loaders, including the merge tasks. |
| `./gradlew :common:test :fabric:validateMixinNames --continue --console=plain` | Passed. 47 common tests, including selector parsing and completion. |
| `./gradlew :fabric:runGametestClient :forge:runGametestClient --continue --console=plain` | Passed. 10 successful client cases per loader, including the vanilla control. |
| Scoped REUSE command below | Passed. |
| `git diff --check` | Passed. Git reports Windows line-ending conversion notices only. |

Minecraft prints the *total* case count in its “required tests passed” message. The counts here come
from the per-loader `build/test-results/runGametest.xml` files, excluding the suite result. Both
loaders passed all 116 required cases. Three tests are explicitly optional in the imported suite:

- Both loaders: `loot_test.chest_contains_disk` did not find the treasure disk in the seeded chest;
  `turtle_test.place_use_reach_limit` failed to place water. Both have existing test comments about
  unresolved behavior. Normal turtle placement, movement in water and waterlogging tests passed.
- NeoForge only: `inventory_test.brewing_stand_item_limit` reported an unexpected bottle slot limit.
  Fabric passed this case. No test was changed to optional, removed or given a weaker assertion.

The server logs also include `File not found` from the on-state `computer_test.no_through_signal`
fixture's ID 0 startup script. Its redstone assertions pass; there is no matching Lua test file in
the fixture directory. No ROM or Lua files were changed. The client logs warn about an absent
`particle` texture reference in the existing `turtle_elf_overlay` model. I left the asset alone.
The dev account's Realms request also returned 401; local login and world loading succeeded.
These observations have no 26.3 baseline run in this slice.

Local artifacts (inspected for command classes, mixins, client registry, pack metadata and absence
of the test mod):

- `projects/fabric/build/libs/cc-tweaked-26.4.1-fabric-1.122.0.jar`
- `projects/forge/build/libs/cc-tweaked-26.4.1-forge-1.122.0.jar`

### Implementation and evidence

**DOCUMENTED:** I read the Fabric article and the 26.4 migration primer linked above. The modding
index stopped at 26.3. **SOURCE-VERIFIED:** I used the local 26.4.1 Minecraft classes, generated
NeoForge sources, Fabric API sources, and the resolved Loom and ModDevGradle implementations to
check the actual signatures and execution paths. The Gradle builds and loader runs exercised the
result. The first fresh build reported 76 common errors; the client, loader, datagen and test
source sets exposed further changes once common compiled.

- Loot conditions implement `LootItemCondition.ContextUser`, declare the required block entity or
  entity key and inherit vanilla constant evaluation. The parameterless conditions have no nested
  values to validate, following `EnchantmentActiveCheck`. `validate` uses the loot package's
  `ValidationContext`. Update tags accept `HolderGetter.Provider` on lectern, monitor and turtle.
- Upgrade recipes keep their registry-backed constructors, map codecs and assembly rules. The
  shared stream decoder uses `buf.registries().lookupOrThrow` and checks for a listable
  `HolderLookup`. The new `recipe_test.upgrade_recipes_use_network_registries` test decodes both
  recipes and crafts with the decoded registries, checking turtle right and pocket top upgrades.
  The existing recipe and data-fixer tests also pass. Data fixers use `ExtraDataFixUtils` and
  optional string reads for absent data.
- Menus supply the new slot sections (including separate printer inputs and result slots, turtle
  equipment and containers). Vanilla's standard player slots preserve the previous indices and
  coordinates. NeoForge writes menu payloads through `SimpleMenuProvider.writeClientSideData`.
  Common disk colors use `CommonColors.TEXTURE_TINT_COLORS`. NeoForge's shared block/item tags
  supply the same glass pane, gold storage block and wooden chest item tags.
- Water source and flow now share a fluid type. Placement checks `isSourceOfType(Fluids.WATER)`
  to keep flowing water from becoming a source. Turtle movement retains its source-only tagged
  water check, including modded tagged water. Turtle placement recognizes `PlaceOnFluidBlockItem`;
  comparison requests drops with an empty tool and no breaker. Cable placement reads optional
  sounds from the level's block sound set. The dispenser reference was Javadoc only. No custom
  dispenser, POI helper or removed bootstrap lookup call needed replacing.
- Client registries use the common entry IDs for all five block entity renderers and all seven menu
  screens. Typed helpers pair factories with the matching registry entries. Fabric writes to
  `BuiltInClientRegistries` through `Registry.register`; NeoForge uses `RegisterEvent` with
  `ClientRegistries` keys. Item models, tint, select/conditional properties and debug entry use
  the same registry lifecycle. There were no custom entity renderer, particle or special model
  renderer registrations to migrate. The existing Fabric level-render events compiled and ran.
- Screens/widgets use extractor-only callbacks and `GuiPipeline`. Terminal rendering reads a
  texture handle; the monitor and Iris code use Blaze3D's `VertexFormat`. The monitor feature
  receives an existing `RenderPass`, so there was no pass creation or `AbstractTexture` subclass
  to replace. Updated outline passes, the debug group, hand submission methods and both loader
  access rules. The Fabric level-change injection targets the two-argument overload. The client
  suites opened a world and exercised terminal key events, pocket sync, monitor, turtle and
  printout rendering. I inspected the Fabric monitor and NeoForge pocket screenshots. Separate
  Iris/shader-pack and Sodium variants were not run.

### Command-tree audit

Search: `rg -n 'ArgumentType|SuggestionProvider|\.requires\(|\.suggests\(' -g '!docs/**'`.
The following groups cover the 12 matching source files, including imports and declarations, and
the original registrations whose old names disappeared:

- `ModRegistry`, `ComputerArgumentType`, `ChoiceArgumentType`, `TrackingFieldArgumentType`,
  `RepeatArgumentType`: the `computercraft:computer`, `tracking_field` and `repeat` IDs register
  `SerializableArgument.Type` in `Registries.COMMAND_ARGUMENT_TYPE` via the existing loader helpers.
  The selector and dynamic metric choices use `ContextFree` and singleton codecs. The primer's
  `StringRepresentableArgument` specialization is for enums; neither value is such an enum. Repeat
  forwards the parse context and delegates child serialization to `SerializableArgumentTypes.CODEC`
  and `STREAM_CODEC`. It always uses the existing `ARGUMENT_EXPECTED` error, the only one supplied
  by the old builder. The single generic cast is confined to the shared repeat type token.
- `CommandBuilder` accepts Brigadier wrapper types returned by `toBrigadier()`, unwraps the child
  for repeated values and wraps the result again. It requires `PermissionProviderCheck` for the
  built chain. `HelpingArgumentBuilder` copies each child's requirement to its help entry, including
  the redirect for nested help. A temporary dispatcher computes usage from the original nodes.
  `CommandAPI.list` reads the complete parse tree through `CommandBoxAccessor` for the same Lua
  listing semantics. NeoForge event dispatchers and Fabric registration callbacks remain valid.
- `CommandComputerCraft`: the root checks whether any child is available. `dump`, `shutdown`,
  `turn-on` and `track` default to operator or singleplayer owner; `tp` and `view` require operator;
  `queue` defaults to anyone. The queue selector's deliberate empty suggestions use
  `SuggestionProviders.serverOnly`. Quoted queue arguments use `StringArgument.string()`.
- `ComputerSelector`'s four `SuggestionProvider` hits are a private option callback interface,
  field, constructor and factory. Options/families use `SuggestionContext.suggest`; computer data
  comes from the server or `customSuggestion` when running on the client. UUID parsing uses
  `UuidArgument.INSTANCE`. This replaces the old `SharedSuggestionProvider` helper in `CommandUtils`.
- Fabric `PlatformHelperImpl` retains `StringArgumentType.escapeIfRequired` solely for escaping a
  local path. `ComputerCraftClient` uses the Minecraft string argument and retains the local
  singleplayer-only predicate for opening folders. Fabric's client dispatcher evaluates that
  predicate locally. The test `Exporter` uses the new string argument too; `CCTestCommand` uses
  the no-context `ItemArgument.item()` and default unrestricted Brigadier literals.
- `RecipeProvider`'s 21 matching lines declare recipe ingredients. The former `ArgumentTypeInfo`
  hook was removed from `PlatformHelper`, both implementations and `TestPlatformHelper`. Vanilla
  codecs replace the obsolete `ArgumentUtils` file and Fabric's `ArgumentTypeInfosAccessor`
  mixin and config entry. These were the only two source files removed. No integration was removed.

**Permissions:** The loader predicates still call Fabric `checkPermission` and NeoForge
`PermissionAPI.getPermission` with the original nodes and default resolvers. Each command and the
root have a registered `PermissionCheck` codec wrapped by `Commands.hasPermission`. Vanilla's
`ParseContext.of` drops the sender. A common mixin preserves it alongside the delegating permission
set, and a second handles direct and suggestion contexts only for these checks. Senderless contexts
use the original default command levels without granting ownership. The wrapper delegates ordinary
permission queries; a third-party parser relying on a concrete permission-set class or identity
could observe the wrapper. Third-party permission handlers were not installed for this run.

`command_test.owner_permissions_and_command_sync` passed on both servers. It checks report
serialization, quoted queue arguments, ordinary-player denial, the non-op owner path, repeated
selectors and metrics, nested help, operator-only denial and network round trips of the filtered
tree. The test-only server mixin implements an owner fixture and accounts for Fabric GameTest's
forced dedicated mode. The profile is restored in `finally`. The owner assertions run on
`GameTestServer`; a real integrated world is never assigned a test owner. No known loss of the
NeoForge owner bypass or intentional gameplay, Lua API, balancing or branding change.

### Dependencies, generation and test harness

- REI and Create have no matching builds in the supplied catalog. Their integrations and existing
  compile configurations remain in place. Neither was loaded for runtime verification.
- Both loaders rejected MezzConfig 0.7.3 and NeoForge also rejected JEI 32.5.0.14 for requiring
  exactly Minecraft 26.4. The loader build scripts constrain the local `clientRuntimeOnly` graph
  to MezzConfig 0.7.5 and its GUI module mc26.4-0.6.7 when present. NeoForge uses JEI 32.5.0.15
  at runtime; Fabric retains 32.5.0.14. Checked the published version ranges and confirmed JEI and
  MezzConfig in the loader logs. No optional integration or run task was disabled.
- NeoForge provides a combined registry lookup. Both its main and example generators filter out
  reloadable registries when building the world layer; the main generator uses the complete
  lookup for the reloadable layer. Provider constructors derive the mod ID from pack output.
  The only generated content changes are `projects/common/src/generated/resources/pack.mcmeta`
  (resource format 104.0) and `resourcepacks/turtle_storage/pack.mcmeta` below that directory
  (data format 129). No unexpected generated differences, including translations. Datagen and
  GameTests ran separately because Gradle flags an implicit JaCoCo input dependency in a combined
  invocation. Unchanged generated files were returned to their checked-out line endings.
- The test harness creates the report directory on a fresh build, tracks the server constructor
  and structure loader, and uses sound holders and SDL scancode/keycode/repeat fields. Random
  mock-player yaw could place a single chest facing away from the fixture. Placement now sets a
  deterministic direction and checks success before the original 54-slot checks. Pocket test
  computers explicitly select the managed test machine's ID. NeoForge also registers the client
  test environment codec for world synchronization.
- Copied client tasks use the classpath already provided by Loom and keep ModDev's JVM arguments.
  Explicit test tags override the interactive launch defaults. During diagnosis the copied client
  ran common tests in an integrated world, where the storage pack and hostile mob fixtures differed;
  the standalone server tasks run the complete common suite. The client tasks now run their declared
  client selection. I temporarily disabled the early window in the ignored NeoForge test directory
  to read a startup error and restored it. No local OpenCode configuration was changed.

### REUSE scope and review state

Loaded `reuse-headers` before editing. Existing SPDX lines in surviving files are unchanged. New
sources carry 2026 Vinícius Pontin / MPL-2.0. The following PowerShell command checks working-tree
contents for all tracked files still present and the listed new files. The temporary Git index
belongs to the disposable copy. Personal ignored files, caches, generated build output and other
untracked files are outside the lint scope.

```powershell
@'
from pathlib import Path
from shutil import copyfile
from subprocess import check_output, run
from tempfile import TemporaryDirectory
paths = set(check_output(['git', 'ls-files', '-z']).decode().split('\0'))
base = 'projects/common/src/main/java/dan200/computercraft/'
paths.update([
    'docs/brief-port-26.4.1.md',
    base + 'mixin/CommandBoxAccessor.java',
    base + 'mixin/ParseContextMixin.java',
    base + 'mixin/PermissionProviderCheckMixin.java',
    base + 'shared/platform/CommandPermission.java',
    'projects/common/src/testMod/kotlin/dan200/computercraft/gametest/Command_Test.kt',
])
with TemporaryDirectory(dir=Path.home()/'AppData/Local/Temp/opencode') as d:
    for p in paths:
        if not Path(p).is_file(): continue
        dst = Path(d)/p
        dst.parent.mkdir(parents=True, exist_ok=True)
        copyfile(p, dst)
    for cmd in ['git init -q', 'git -c core.autocrlf=false -c core.safecrlf=false add -f --all',
                'pipx run pre-commit run reuse --all-files']:
        run(cmd.split(), cwd=d, check=True)
'@ | python -
```

All builds, test results and jars remain local. Changes are unstaged, uncommitted and unpushed.

## Follow-up: turtle upgrade clicks and stuck cursor (2026-12-20)

**Reproduced on Fabric 26.4.1 and fixed in `AbstractComputerScreen`.** A left click picked up the
diamond pickaxe. The next click left it on the cursor even though the client accepted the item as
an upgrade. There was no related exception in the supplied playtest's local `latest.log`.

### Investigation

- `TurtleUpgradeProvider.register` supplies `minecraft:diamond_pickaxe` in the base data. The
  optional `computercraft:turtle_storage` pack adds `computercraft:bundle` and `computercraft:shulker`.
  Fabric registers the turtle upgrade registry for synchronization. In a separate, fresh Fabric
  client GameTest world I explicitly enabled the pack and logged the integrated server's selected
  packs and registry keys. The pack was selected and all three entries were present. The test
  world was under `build/gametest`; the temporary world selection and logging were removed.
- **Before the fix**, `turtle_test.equip_tool_in_menu` passed on the Fabric server. It checks the
  `TurtleUpgrades` lookup, `UpgradeSlot.mayPlace` for a fresh pickaxe and dirt, then uses real
  `TurtleMenu.clicked` pickup operations to equip, remove and return the item to the turtle.
  `turtle_test.equip_tool_with_mouse` passed the client's `mayPlace` and pickup checks but failed
  immediately after releasing on the upgrade slot: the carried stack was still nonempty.
- The [Fabric 26.4.1 widget guide](https://docs.fabricmc.net/develop/rendering/gui/custom-widgets)
  describes input listeners. The exact path was verified in the local Minecraft 26.4.1 classes
  and NeoForge sources. `AbstractContainerScreen` now adds `SlotGroup` children containing
  `SlotWidget`s. `Slot.Section` determines grouping, narration and navigation. Placement still
  uses slot indices and `mayPlace`. `EQUIPMENT` was retained on both sides.
- The previous screen override forwarded releases to the child under the pointer first. A slot
  group could consume the left release before `AbstractContainerScreen.mouseReleased` ran.
  Minecraft picks up on press, but uses release to place a carried stack and clear quick crafting.
  Skipping that step left the cursor occupied and subsequent presses in quick-craft mode. There
  was no evidence of a client/server registry mismatch or a rejected server click.

### Fix and verification

`AbstractComputerScreen` now lets the container handle release and drag first. It forwards extra
mouse buttons to the focused terminal because vanilla's focused-widget path handles the left button.
Scrolling uses the inherited widget dispatch. No slot type, upgrade eligibility, datapack, packet,
Lua or gameplay rule was changed. The client regression drives the open screen with pointer moves,
presses and releases, verifies server equip, moves the tool back through both inventories and checks
the final server cursor and inventory. Both regression tests are in `Turtle_Test.kt`.

| Check | Result |
| --- | --- |
| `./gradlew assemble --console=plain` | Passed; both local loader jars rebuilt. |
| `./gradlew :core:test --rerun --console=plain` | Passed; 1,628 successful, 15 skipped, zero failures or errors. |
| `./gradlew :core:test :fabric:runGametest :forge:runGametest --continue --console=plain` | Passed. Each server reported 120 cases in XML: 118 successful, 2 optional aborts, zero required failures. |
| `./gradlew :fabric:runGametestClient :forge:runGametestClient --continue --console=plain` | Passed; 11/11 client cases per loader, including the mouse regression. |
| `./gradlew :fabric:runGametestClient --console=plain` with the storage pack enabled in the separate test world | Passed; 11/11, including the same mouse regression. |
| Scoped REUSE command from the replacement report and `git diff --check` | Passed. No additional files to add to the lint scope. |

The optional server aborts were `loot_test.chest_contains_disk` and `turtle_test.place_use_reach_limit`
on both loaders. The optional brewing-stand case passed this time. The unrelated ID 0 redstone
fixture still logs `File not found` while its assertions pass. Verification used automated menus and
client screens; the user's save was untouched. All changes remain local and uncommitted.
