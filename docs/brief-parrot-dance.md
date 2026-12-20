<!--
SPDX-FileCopyrightText: 2026 Vinícius Pontin

SPDX-License-Identifier: MPL-2.0
-->

# Brief: parrots dance to the `dj` program

First CC:Wicked QoL slice after the 26.4.1 port (commit `c74249895`).

## Goal

When a computer runs the ROM `dj` program and a music disc is playing in an
adjacent disk drive, nearby parrots should dance (the vanilla party pose),
the same way they do around a playing jukebox. When the music stops, they
stop.

## Background

- The `dj` ROM program plays the disc in an adjacent disk drive via the
  drive peripheral's audio playback. Find how playback state is represented
  server-side and what the client already knows about it (block entity sync,
  sound instances, etc.) before designing anything.
- Vanilla parrot dancing is client-side: the parrot remembers a nearby
  playing jukebox position and the renderer picks the party pose from that.
  Render states are extracted fresh every frame, so mutating a render state
  once does not persist — do not build on that.
- A suggestion from the Fabric Discord was to loop entities, check distance,
  extract render state and set `ParrotModel.Pose` to party. Treat that as a
  hint about where the pose lives, not as the implementation.

## Investigation first, in this order

1. **Vanilla mechanism**: read the 26.4.1 sources for how a jukebox makes
   parrots dance (level/game events, parrot fields, renderer pose choice,
   radius, how it stops). Report the exact mechanism in the brief report.
2. **Route A — reuse the vanilla event**: if broadcasting the same
   record-playing event at the disk drive/computer position makes parrots
   dance without duplicating the disc audio (the `dj` playback already
   produces sound), prefer this. Verify no duplicate sound, no double
   now-playing toast, and that stopping works.
3. **Route B — client mixin**: if Route A duplicates audio or has other
   side effects, track playing disk drives client-side (from existing sync
   if available; add minimal sync only if necessary) and mark parrots in
   radius as dancing through the same field/mechanism vanilla uses, clearing
   it when playback stops or the parrot leaves the radius.

Pick the route based on evidence and document why. If both routes have a
genuine blocker, stop and report instead of forcing a hack.

## Scope and rules

- Trigger is disc playback from a disk drive (what `dj` uses). Do not hook
  the speaker peripheral or note-block sounds in this slice.
- Radius: match vanilla jukebox parrot radius unless the vanilla mechanism
  dictates otherwise; state the value used.
- Dancing must start when playback starts and stop when it stops (disc
  ejected, `dj` exited, computer shut down, drive broken). No stuck party
  parrots.
- Fabric priority, NeoForge best-effort, but this is common/client code —
  expect it to work on both. Flag any loader-specific divergence.
- No gameplay, balance, Lua API or ROM changes. No new config option unless
  the existing config structure makes it trivial; if added, default on.
- Load `@reuse-headers` before editing. Never alter existing SPDX lines.
  New files: MPL-2.0, attributed to Vinícius Pontin. Mixins must be
  registered in the correct mixin config(s) and pass `validateMixinNames`.

## Acceptance

- `./gradlew assemble` passes (both loader jars).
- `./gradlew :core:test` passes.
- `./gradlew :fabric:runGametest` and `./gradlew :forge:runGametest` pass
  (required tests; the known optional failures from the port brief are
  acceptable and must not grow).
- Add an automated test if feasible (client GameTest preferred: parrot near
  a playing drive gets the party pose / dancing state, and stops after).
  If a meaningful automated test is not feasible, say why in the report and
  describe the manual verification instead.
- REUSE lint on tracked + new versioned files, exact command reported.
- `git diff --check` passes.
- Append the full report to this brief: vanilla mechanism found, route
  chosen and why, radius, stop conditions verified, test results.
- Leave everything uncommitted and unpushed for review.

## Addendum 2026-12-20: Fabric Discord findings

Community answers confirmed the vanilla mechanism and corrected the first
suggestion:

- `extractRenderState` does not create a render state, and creating one
  would not accomplish this anyway (render states are ephemeral).
- Parrots track nearby jukeboxes via `setRecordPlayingNearby`. We can use
  the same call for the disk drive/computer position.
- But `Parrot.aiStep` validates the remembered position with
  `this.level().getBlockState(this.jukebox).is(Blocks.JUKEBOX)`, so a mixin
  into `aiStep` is needed to also accept our block (disk drive), otherwise
  the parrot forgets it immediately.
- General advice: read the vanilla implementation and copy its approach.

This makes Route B concrete: call `setRecordPlayingNearby` for parrots in
radius while a disc plays, plus the `aiStep` mixin accepting the disk drive
block. Still verify against the 26.4.1 sources (exact names/signatures may
differ) and check who calls `setRecordPlayingNearby` in vanilla, the radius
used there, and how stopping is signalled.

## Report (2026-12-20)

Implemented by Astra; the run ended incomplete (provider unavailable) before
acceptance, so Muse reviewed the diff, Vico playtested, and Muse ran
acceptance via the IDEA MCP shell.

- `DiskDriveMusic` (new, client) tracks disk drive playback from the
  existing packets: starts/stops the record sound, shows the now-playing
  toast, handles muted records by advertised duration, and cleans up when
  the drive block is gone.
- `ParrotMixin` (new, client) injects at the return of `Parrot.aiStep` and
  renews `setRecordPlayingNearby` via `DiskDriveMusic.notifyParrot` only
  while a drive is playing in vanilla jukebox radius, so vanilla itself
  clears the dance when the music stops. No stuck party parrots.
- Server side: `DiskDriveBlockEntity`/`DiskDrivePeripheral` advertise
  playback state; `ClientHooks`/`ClientNetworkContextImpl` route it to
  `DiskDriveMusic`. Mixin registered in `computercraft-client.mixins.json`.
- GameTest `disk_drive_test.parrot_dance` added (`Disk_Drive_Test.kt` +
  Lua script).
- Playtest approved by Vico 2026-12-20. Acceptance run by Muse the same
  day: `assemble` green, `:core:test` green (forced rerun),
  `:fabric:runGametest` green, `:forge:runGametest` green (forced rerun,
  55 tasks), `git diff --check` clean.
