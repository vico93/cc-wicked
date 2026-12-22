<!--
SPDX-FileCopyrightText: 2026 Vinícius Pontin

SPDX-License-Identifier: MPL-2.0
-->

# Brief: chunk-loading toggles for computers and robots

## Context

CC:Wicked is an AI-assisted fork of CC:Tweaked for Minecraft 26.4.1 (Fabric priority, NeoForge best effort). This slice adds opt-in chunk loading: server operators can allow normal block computers and robots to keep their current chunk loaded. **Off by default** — vanilla CC:Tweaked behavior is unchanged until enabled.

## Decisions

- Add two separate values to the existing common server config: `computer.chunk_loading` and `turtle.chunk_loading`. Both default to `false`. Do not add gamerules or a second source of truth.
- Pocket computers are excluded because they are carried by players. Command computers are excluded by checking `ComputerFamily.NORMAL`.
- Activation is lazy. A device registers when its block entity ticks after placement or chunk load. Do not scan or load the world to discover devices in unloaded chunks. Existing devices in unloaded chunks begin using the feature on their next load.
- Each eligible device keeps the single chunk it occupies loaded. A moving robot updates its registration only after successful state transfer. Its destination must already be loaded; this feature does not change turtle movement rules.
- Turning a setting off at runtime releases all corresponding CC-owned chunk tickets. Computers and robots sharing a chunk must not release the ticket until the last enabled device there is gone.
- Persist the chunks owned by CC and reconcile them on server startup. If the setting is off, release stale CC-owned tickets. If it is on, retain only owned chunks that still contain an eligible device. Do not clear a chunk which was already force-loaded before CC claimed it.
- Vanilla's forced-chunk state does not attribute a ticket to its caller. Preserve pre-existing forced chunks and document the limitation for an external force request that overlaps a CC-owned chunk after CC claims it.

## Implementation guidance

- The current code has no computer/robot-by-chunk index. `ServerComputerRegistry` is server-wide; `TickScheduler` has an unrelated per-chunk delayed-tick map. Add a common server-side controller keyed by dimension and chunk, with counts for normal computers and turtles.
- Register eligible block entities from their server lifecycle, unregister on actual removal, and reconcile on the server thread after config reload. Keep the controller idempotent across repeated lifecycle callbacks.
- Turtle movement transfers its live brain and computer identity. Do not rely on the source block entity's `setRemoved()` to release a ticket during movement. Transfer the registration after `TurtleBlockEntity.transferStateFrom` succeeds.
- Prefer `ServerLevel.setChunkForced` and persist the set of chunks CC owns. Use the same common implementation for Fabric and NeoForge unless the target APIs require a small platform abstraction.
- Tests should inspect the forced-chunk ticket state. GameTest itself keeps test chunks loaded, so physical unloading is not a reliable assertion there. Do not count neighboring chunks loaded as vanilla ticket dependencies as additional forced chunks.
- This is a server-side feature; no client changes, new blocks/items, or Lua API changes.

## Acceptance criteria

Run and report, in order:

1. `./gradlew assemble` (both loaders)
2. `./gradlew :core:test`
3. `./gradlew :fabric:runGametest`
4. `./gradlew :forge:runGametest`
   - All required GameTests must pass. The three known optional failures (`loot_test.chest_contains_disk`, `turtle_test.place_use_reach_limit`, NeoForge-only `inventory_test.brewing_stand_item_limit`) are the baseline; anything beyond that is a regression.
5. `git diff --check`
6. REUSE lint scoped to tracked + newly added files (never the gitignored personal OpenCode files). New files: MPL-2.0, copyright `Vinícius Pontin`. Substantively modified files gain a second `SPDX-FileCopyrightText: 2026 Vinícius Pontin` line. Never alter existing SPDX lines.

Add GameTests where feasible for: both defaults off; computer toggle forces a normal computer chunk; command computer remains unforced; turtle toggle forces a turtle chunk; removing the last device releases its chunk; multiple eligible devices in one chunk retain a shared ticket until the last is removed; runtime disable releases the corresponding ticket; and a successful turtle move across a preloaded chunk border transfers its ticket. If GameTests cannot observe a case reliably, explain why in the report and cover what can be asserted.

## Guardrails

- Do not change Minecraft/NeoForge/Fabric versions.
- Do not commit or push. Leave all changes in the working tree for review.
- Append an execution report to this brief file: file-by-file summary, config choice, lazy activation semantics, restart/reload behavior, limitations, and acceptance results.

## Out of scope

- Per-computer/per-robot individual opt-in (Lua `settings` or GUI).
- Command computer chunk loading, weapon upgrades, and `detectEntity` — later slices.

## Execution report — 2026-12-22

Completed on `26.4` with Minecraft 26.4.1, Fabric API 0.170.0+26.4.1 and NeoForge
26.4.1.3-beta. The working tree is uncommitted and unpushed. Builds and tests stayed local.

### Configuration and lifecycle

`computer.chunk_loading` and `turtle.chunk_loading` are independent booleans in the existing
server config. Both default to `false`. A normal block computer or robot registers on its first
server tick, even when powered off. Repeated ticks do not increment the counts. Command computers
and pocket computers are excluded. Enabling a category applies to registered devices immediately
on server-thread reconciliation. Devices in unloaded chunks wait until those chunks load and tick.

Each dimension and chunk has separate computer and robot counts. CC requests one vanilla forced
ticket for the occupied chunk while either enabled count is positive. Removing a device or
disabling a category releases the ticket only when the last enabled device is gone. A successful
robot transfer registers the destination before dropping the source. Failed movement leaves the
source alone; the destination must already be loaded.

CC stores the packed positions it claimed in each level's `computercraft:chunk_loading` saved
data. Chunk unload forgets live references before vanilla removes the block entities, preserving
ownership across shutdown. At server start, disabling both settings releases all CC tickets.
Otherwise, the controller checks only saved positions, discards records with no vanilla ticket,
and validates available chunks with `getChunkNow`. A pending chunk keeps its ticket until the
full-chunk load callback. Validation includes packed block entities and counts both categories
before deciding whether to release the ticket. Ordinary chunk loads never search for devices.

**Restart fix:** a ticket-level notification cannot release ownership. It can only queue a check
on the next server tick for a missing force on a known, enabled device. This prevents early
callbacks from treating a still-empty registration map as proof that a saved chunk is stale.
The load and unload ordering was checked against the resolved Fabric lifecycle event sources
and NeoForge's patched 26.4.1 sources.

**Vanilla limitation:** CC leaves an already forced chunk unclaimed. Vanilla stores a single
forced flag per chunk. If another caller requests the same force *after* CC claims it, CC cannot
distinguish the later request and may clear it when the last enabled device leaves.

### Files

| File | Change |
| --- | --- |
| `common` · `shared/config/Config.java` | Added the two runtime flags, initially off. |
| `common` · `shared/config/ConfigSpec.java` | Defined both server keys and synchronized them before notifying the server context. |
| `common` · `data/LanguageProvider.java` | Added the computer config group and the two option labels to datagen. |
| `common` · `generated/resources/assets/computercraft/lang/en_us.json` | Generated the group name, labels and tooltips. |
| `common` · `shared/computer/core/ChunkLoadingManager.java` (new) | Tracks live devices and per-chunk counts, manages vanilla tickets and saved ownership, and handles startup, reload and movement. |
| `common` · `shared/computer/core/ServerContext.java` | Owns the controller for one server, forwards lifecycle callbacks, runs deferred checks and schedules config reconciliation on the server thread. |
| `common` · `shared/CommonHooks.java` | Connects server start, full chunk load, unload and ticket-level events to the controller. |
| `common` · `shared/computer/blocks/AbstractComputerBlockEntity.java` | Registers before the powered-off tick shortcut, checks `ComputerFamily.NORMAL` and unregisters on removal. |
| `common` · `shared/turtle/blocks/TurtleBlockEntity.java` | Classifies robots separately and transfers registration after copying the live state. |
| `fabric` · `shared/ComputerCraft.java` | Forwards Fabric's `ServerChunkEvents.CHUNK_LOAD`. |
| `forge` · `shared/ForgeCommonHooks.java` | Forwards NeoForge's server-side `ChunkEvent.Load`. |
| `common` · `gametest/core/TestHooks.kt` | Registers the new test class. |
| `common` · `gametest/Chunk_Loading_Test.kt` (new) | Exercises defaults, lazy activation, repeated ticks, command exclusion, shared tickets, removal, reload, restart ordering, existing forces and failed/successful movement. |
| `docs/brief-chunk-loading.md` | Preserved the review decisions and appended this report. |

### Validation

Final acceptance checks, in order (Windows Gradle wrapper, `--console=plain`):

| Check | Result |
| --- | --- |
| `./gradlew.bat assemble` | Passed for Fabric and NeoForge. Both 1.130.0 jars contain the controller and English options; neither includes the test class. |
| `./gradlew.bat :core:test --rerun` | Passed: 1,643 cases, 1,628 successful, 15 skipped, zero failures or errors. |
| `./gradlew.bat :fabric:runGametest` | Passed all required tests. XML: 126 cases, 124 successful, 2 optional aborts. |
| `./gradlew.bat :forge:runGametest` | Passed all required tests. XML: 126 cases, 123 successful, 3 optional aborts. |
| `git diff --check` | Passed. Git issued its LF/CRLF working-copy warning for generated `en_us.json`. The three new files also passed a separate whitespace and header check. |
| Scoped REUSE lint below | Passed for the working copies of 2,496 tracked and new non-ignored files. Original SPDX lines were preserved. |

Both loaders reported `chunk_loading_test.device_tickets_follow_config_and_lifecycle` successful.
The only optional failures were `loot_test.chest_contains_disk` and
`turtle_test.place_use_reach_limit` on both loaders, plus `inventory_test.brewing_stand_item_limit`
on the final NeoForge run. The latter passed on an earlier NeoForge run.

The test uses isolated Nether positions outside GameTest's forced structures, invokes the actual
server block tickers, and inspects `getForceLoadedChunks()` for the specific source and destination.
It restores settings and cleans up in `finally`. It exercises `ServerContext.reloadConfig()` with
in-memory flag changes and simulates restart callback order with fresh controllers sharing the
level's saved data. A separate process restart, TOML file-watcher reload, and physical chunk
unloading were not tested.

Extra style checks: Fabric and NeoForge `checkstyleMain` passed. Common `checkstyleMain` still
reports four pre-existing Javadoc/import findings in `CommandPermission.java` and
`PermissionRegistry.java`; `:common:spotlessKotlinCheck` flags formatting in `Computer_Test.kt`.
These three files are unchanged. The final reports list no violations in the slice's files.

The REUSE hook ran in a temporary Git repository so personal ignored OpenCode files were excluded.
Only the temporary copy was indexed:

```powershell
@'
from pathlib import Path
from shutil import copyfile
from subprocess import check_output, run
from tempfile import TemporaryDirectory

paths = check_output(['git', 'ls-files', '-z', '--cached', '--others', '--exclude-standard']).decode().split('\0')
files = {Path(p) for p in paths if p and Path(p).is_file()}
print(len(files), 'files in scope', flush=True)
with TemporaryDirectory(dir=Path.home()/'AppData/Local/Temp/opencode') as directory:
    root = Path(directory)
    for p in files:
        (root/p).parent.mkdir(parents=True, exist_ok=True)
        copyfile(p, root/p)
    run(['git', 'init', '-q'], cwd=root, check=True)
    run(['git', '-c', 'core.autocrlf=false', '-c', 'core.safecrlf=false', 'add', '-f', '--all'], cwd=root, check=True)
    run(['pipx', 'run', 'pre-commit', 'run', 'reuse', '--all-files'], cwd=root, check=True)
'@ | python -
```
