<!--
SPDX-FileCopyrightText: 2026 Vinícius Pontin

SPDX-License-Identifier: MPL-2.0
-->

# Working on CC: Wicked

CC: Wicked is an AI-assisted fork of CC:Tweaked focused on quality of life and closer alignment
with modern Minecraft. The first goal is to port the imported Minecraft 26.3 codebase to 26.4.x.
Improvements follow the port.

## Branches and history

Branches follow Minecraft versions. `26.4` is the default and working branch. There is no `main`
or `develop`. Use short-lived `feature/...` or `fix/...` branches only for risky changes.

The tag `import/cc-tweaked-mc-26.3` marks the import from upstream's `mc-26.3` branch.
The local `upstream` remote is fetch-only for cherry-picking fixes. Never push to it.

## Workflow

1. Muse writes a brief in `docs/`. Always write OpenCode prompts and briefs in English.
2. Load `@reuse-headers` before creating or editing any file. OpenCode executes exactly one slice
   as specified in the brief.
3. Run the requested checks and append a report to the brief. Leave all changes uncommitted and
   unpushed for review.

Keep builds, tests, and jars local. Do not add GitHub Actions, Modrinth or CurseForge uploads,
or remote Maven publishing.
