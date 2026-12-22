<!--
SPDX-FileCopyrightText: 2026 Vinícius Pontin

SPDX-License-Identifier: MPL-2.0
-->

# Brief: adopt upstream's turtle upgrade model registry API

## Context

CC:Wicked is a fork of CC:Tweaked, ported to Minecraft 26.4.1 before upstream
published its own port. Upstream has since published branch `mc-26.4`
(single commit `1fd8cd2d9`, "Update to Minecraft 26.4"), which is fetched
locally as `upstream/mc-26.4`. This slice adopts ONE piece of that commit:
the new turtle upgrade model registration API. Everything else from upstream
stays out.

## Outcome

Replace our current turtle upgrade model registration (the
`RegisterTurtleUpgradeModel` / Fabric entrypoint / NeoForge
`RegisterTurtleModelEvent` mechanism) with upstream's design from
`1fd8cd2d9`:

- `TurtleUpgradeModel.typeRegistry()` exposes a
  `ResourceKey<Registry<MapCodec<? extends TurtleUpgradeModel.Unbaked>>>`,
  backed by `ComputerCraftAPIClientService.getTurtleModelRegistry()`.
- Custom models register their codec into that registry instead of using
  loader-specific registration entrypoints/events.
- Built-in models (basic, item, select, shulker, bundle) keep rendering
  exactly as before on both loaders, including the native vanilla tool
  upgrade sets and the parrot-dance disk drive (unrelated, must not regress).

Use the upstream commit as the reference implementation:
`git diff HEAD upstream/mc-26.4 -- <path>` shows how upstream did it for each
file. Adapt, do not blindly copy: our tree has diverged (branding rename to
CC: Wicked, native tool upgrade sets, JEI removed, REI runtime). Where our
code and upstream's differ only by the port mechanics, prefer upstream's
shape; where ours carries a Wicked feature, keep ours.

Files upstream touched for this API (starting point, verify against the
actual diff):

- `projects/common-api/src/client/java/dan200/computercraft/api/client/turtle/TurtleUpgradeModel.java`
- `projects/common-api/src/client/java/dan200/computercraft/api/client/turtle/RegisterTurtleUpgradeModel.java` (removed upstream)
- `projects/common-api/src/client/java/dan200/computercraft/impl/client/ComputerCraftAPIClientService.java`
- `projects/common/src/client/java/dan200/computercraft/client/ClientRegistry.java`
- `projects/common/src/client/java/dan200/computercraft/impl/client/AbstractComputerCraftAPIClient.java`
- `projects/fabric-api/.../FabricComputerCraftAPIClient.java` and service/impl counterparts
- `projects/forge/src/client/java/.../RegisterTurtleModelEvent.java` (removed upstream), `ForgeClientRegistry.java`, `ForgeComputerCraftAPIClientImpl.java`
- `projects/forge-api/src/client/java/dan200/computercraft/api/client/turtle/` (check what upstream did there)

## Guardrails

- Fabric is the priority loader; NeoForge is best-effort but must still build
  and pass its GameTests.
- Do not pull in any other part of the upstream commit: no permission/command
  refactor, no NeoForge version bump (stay on 26.4.1.3-beta), no screen/GUI
  changes, no dependency changes.
- Mod id stays `computercraft`, packages stay `dan200.computercraft.*`,
  display name stays "CC: Wicked". Do not re-add JEI or any upstream
  publishing/CI/Crowdin files.
- REUSE/SPDX: never alter existing SPDX lines. New files get
  `SPDX-FileCopyrightText: 2026 Vinícius Pontin` + `SPDX-License-Identifier: MPL-2.0`
  in the file's comment syntax. Substantively modified existing files gain a
  second `SPDX-FileCopyrightText: 2026 Vinícius Pontin` line. See
  `.opencode/skills/reuse-headers/SKILL.md`.
- Never edit gitignored personal files: `opencode.json`, `opencode.jsonc`,
  and `.opencode/` content other than the versioned
  `.opencode/skills/reuse-headers/`. Do not add SPDX headers or REUSE.toml
  annotations to them.
- Existing tests must not be weakened or deleted to make things pass. If a
  test genuinely targets the removed registration mechanism, say so in the
  report instead of silently changing it.

## Acceptance

All of these green, run from the repo root:

```text
./gradlew assemble
./gradlew :core:test
./gradlew :fabric:runGametest
./gradlew :forge:runGametest
git diff --check
```

Plus REUSE lint scoped to tracked files plus the new versioned files from
this slice only (state the exact command in the report).

## Stop condition and report

Stop only when acceptance passes, or when you hit a genuine blocker you name
exactly. A progress summary with errors remaining is not completion.

Append your report to the end of this brief: what changed file by file, every
deviation from this brief (forced changes, behavior changes made to get code
compiling, anything upstream did that you chose not to adopt and why), and the
exact acceptance commands with their results.

Leave all work **uncommitted and unpushed**. Muse reviews the diff before
any commit.

## Implementation report (2026-12-21)

Adopted the client registry `computercraft:turtle_model_type` from `1fd8cd2d9`
on Wicked's `26.4` branch. Add-ons with custom model types must register their
`MapCodec` under `TurtleUpgradeModel.typeRegistry()` during client registration.
Each upgrade still needs a model JSON at the corresponding resource-pack path.

### Changes by file

Paths below start at `projects/<module>/src/client/java/dan200/computercraft/`
except for the two shared utilities under `src/main/java`.

| Module | File | Change |
| --- | --- | --- |
| common-api | `api/client/turtle/TurtleUpgradeModel.java` | Exposed `typeRegistry()` and documented custom codec registration. Kept the lazy public `CODEC`. |
| common-api | `impl/client/ComputerCraftAPIClientService.java` | Added `getTurtleModelRegistry()` to the service contract. |
| common-api | `api/client/turtle/RegisterTurtleUpgradeModel.java` | Removed the old registration callback. |
| common | `impl/client/AbstractComputerCraftAPIClient.java` | Added the shared key under the client root and safe dispatch by `Unbaked.type()` using `BuiltInClientRegistries.REGISTRY`. |
| common | `client/ClientRegistry.java` | Supplies the existing basic (`sided`), `item`, `select` and `shulker` codecs to both loaders. |
| common | `shared/util/RegistryHelper.java` | Added an overload that looks up a registry in a specified root. |
| common | `shared/util/SafeDispatchCodec.java` | Added the explicit-root overload, including upstream's root check and lazy by-name lookup. |
| fabric-api | `api/client/FabricComputerCraftAPIClient.java` | Removed the Fabric-only registration method and its enclosing class. |
| fabric-api | `impl/client/FabricComputerCraftAPIClientService.java` | Removed the Fabric-only service extension. |
| fabric | `impl/client/FabricComputerCraftAPIClientImpl.java` | Creates the registry with `FabricClientRegistryBuilder` when the shared service loads. Removed the private ID mapper. |
| fabric | `client/ComputerCraftClient.java` | Looks up the registry once and registers the built-in codecs with `Registry.register`. |
| forge-api | `api/client/turtle/RegisterTurtleModelEvent.java` | Removed the custom event. This was its only location in the checkout. |
| forge | `impl/client/ForgeComputerCraftAPIClientImpl.java` | Uses the shared implementation. Removed event posting and the private ID mapper. |
| forge | `client/ForgeClientRegistry.java` | Creates the registry in `NewClientRegistryEvent` and registers the codecs in `RegisterEvent`. |

### Scope and adaptations

- No guardrail exceptions or compile workarounds. The Fabric API `0.170.0+26.4.1`
  and NeoForge `26.4.1.3-beta` source jars both provide the required client APIs.
- Upstream combines all client registration into `RegistryWriter`. Wicked keeps
  its existing per-registry methods and uses a `BiConsumer` internally for the
  four built-ins. This isolates the change from screens, renderers, debug entries,
  tints and item properties. The public extension point is the registry.
- The two shared utilities were needed beyond the starting file list to select
  the client root. Keeping the original overloads preserves the existing lazy
  lookup in `UpgradeManager` and `RecipeFunction`. Left the unrelated stream
  codec and NeoForge datagen changes out.
- Kept Wicked's native tools, disk-drive behavior, branding, mod ID, packages
  and REI runtime. Excluded the rest of the upstream port, including permissions,
  commands, GUI and rendering changes, metadata, dependencies, JEI, test and
  build changes. No generated assets, publishing, CI, Crowdin or personal
  OpenCode files changed. No test references the removed API; no test changed.
- Preserved existing SPDX lines, including upstream's attribution on the new
  shared class, and added the 2026 Vinícius Pontin line wherever absent.

### Acceptance and additional checks

Commands ran from the repository root on Java 25, Minecraft 26.4.1. Counts
come from the XML reports, excluding the GameTest suite entry.

| Command | Result |
| --- | --- |
| `./gradlew assemble` | Passed, including both loader jars and API Javadoc. |
| `./gradlew :core:test` | Passed, up to date. `./gradlew :core:test --rerun` also passed: 1,628 successful, 15 skipped, zero failures or errors. |
| `./gradlew :fabric:runGametest` | Passed: 118 successful, 2 optional aborts, zero required failures. |
| `./gradlew :forge:runGametest` | Passed: 117 successful, 3 optional aborts, zero required failures. |
| `git diff --check` | Passed, no output. |
| Scoped REUSE command below | Passed. |
| `./gradlew :fabric:runGametestClient --rerun :forge:runGametestClient --rerun --continue` | Extra check: 12/12 passed on each loader, including turtle item and block rendering, mouse equip and `disk_drive_test.parrot_dance`. |
| `./gradlew :fabric:runData --rerun :forge:runData --rerun --continue` | Extra check: both passed. All 31 generated upgrade model JSONs per loader matched the checked-in JSON values. |

The optional aborts match cases documented in `brief-port-26.4.1.md`:
`loot_test.chest_contains_disk` and `turtle_test.place_use_reach_limit` on both,
plus `inventory_test.brewing_stand_item_limit` on NeoForge. Fabric also logged
REI display errors for vanilla brewing recipes. No turtle model parsing errors
appeared in either client log.

Both assembled Wicked jars contain the correct client service provider and
all 31 upgrade/model pairs, with the four retired API classes absent. All 25
native tools (copper, iron, gold, diamond and netherite) and the bundle use
`computercraft:item`. The bundle has no separate model type in either tree.

### Rendering check on 26.4.1

The model requirement in [CC:Tweaked #2358](https://github.com/cc-tweaked/CC-Tweaked/issues/2358#issuecomment-3726969966)
still applies. In both `upstream/mc-26.4` and Wicked, `ITurtleUpgrade` documents
the two JSON files. `TurtleUpgradeModelManager` loads the model by upgrade ID
and falls back to `MissingCuboidModel` if the resource is absent.

The stock client tests capture screenshots without asserting their pixels.
The screenshots show the diamond pickaxe and a checkerboard for the test-only
`cctest:stone_pickaxe`. The fixture defines its `data/` entry but lacks
`assets/cctest/computercraft/turtle_upgrade/stone_pickaxe.json`. Older local
screenshots also showed checkerboards. They predate `b549455a1`, which changed
the test ID from `cctest:netherite_pickaxe` to `cctest:stone_pickaxe`. The old
ID also appears in warnings when reopening the saved test worlds. Wicked's
native `minecraft:netherite_pickaxe` has its own model.

I verified the cause in fresh 26.4.1 test worlds outside the checkout. A
temporary resource pack supplied just the missing stone model, using the
same `{"type":"computercraft:item"}` JSON as the shipped copper pickaxe.
On both loaders the block and item screenshots then showed the enchanted
stone pickaxes in place of the checkerboards. The diamond pickaxes still
rendered, and all 12 client tests passed on each loader. The saved-world
warnings about `cctest:netherite_pickaxe` were absent in both fresh worlds.
The standard fixtures remain unchanged; adding that test asset to the
repository would go beyond the registry migration.

For this extra visual check I used a temporary Gradle init script. Its first
attempts stopped before game launch: the task's report provider is read-only
and JaCoCo needed an output path on the same drive as the test world. I set
the test report system property and JaCoCo destination in the temporary
directory, leaving the project's build and test settings intact. The command
that passed was:

```powershell
./gradlew -I "$env:LOCALAPPDATA/Temp/opencode/ccwicked-models-1fd8cd2d9/verify.gradle" :fabric:runGametestClient --rerun :forge:runGametestClient --rerun --no-configuration-cache --continue
```

### Scoped REUSE lint

This PowerShell command copies working-tree contents for the 2,590 surviving
tracked files and the two new paths below. Only the disposable copy gets a
temporary Git index. The working tree remains unstaged, uncommitted and unpushed.

```powershell
@'
from pathlib import Path
from shutil import copyfile
from subprocess import check_output, run
from tempfile import TemporaryDirectory

def tracked(*args):
    return set(check_output(['git', 'ls-files', '-z', *args]).decode().split('\0')) - {''}

paths = tracked() - tracked('--deleted')
paths.update([
    'docs/brief-turtle-model-api.md',
    'projects/common/src/client/java/dan200/computercraft/impl/client/AbstractComputerCraftAPIClient.java',
])
with TemporaryDirectory(dir=Path.home()/'AppData/Local/Temp/opencode') as d:
    for p in paths:
        dst = Path(d)/p
        dst.parent.mkdir(parents=True, exist_ok=True)
        copyfile(p, dst)
    for cmd in ['git init -q', 'git -c core.autocrlf=false -c core.safecrlf=false add -f --all',
                'pipx run pre-commit run reuse --all-files']:
        run(cmd.split(), cwd=d, check=True)
'@ | python -
```
