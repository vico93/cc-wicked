<!--
SPDX-FileCopyrightText: 2026 Vinícius Pontin

SPDX-License-Identifier: MPL-2.0
-->

# Brief: repository cleanup (first CC:Wicked slice)

## Context

CC:Wicked is a new, private, AI-assisted fork of CC:Tweaked. This repository was created from scratch
(no GitHub fork link) by importing only upstream's `mc-26.3` branch, renamed to `26.4`, which is the
default and only branch. The import point is tagged `import/cc-tweaked-mc-26.3`.

This slice is repository housekeeping only: remove upstream's publishing/community infrastructure and
rewrite the front-door documents for this fork. The port to Minecraft 26.4.x is the **next** slice and
is explicitly out of scope here — after this slice the project must still build against Minecraft 26.3
exactly as imported.

Before editing anything, load the project skill `@reuse-headers`
(`.opencode/skills/reuse-headers/SKILL.md`) and follow it for every file you create, modify, or delete.

## Remove

1. **Modrinth upload.** In `build-logic/base/src/main/kotlin/cc-tweaked.published-mod.gradle.kts`:
   remove the `com.modrinth.minotaur` plugin, the whole `modrinth { ... }` block, the
   `tasks.publish { dependsOn(tasks.modrinth) }` line, and the now-unused `ModPublishingExtension` /
   `modPublishing` extension. Keep everything else in that file, especially `verifyClassesMatch` and
   the `minecraftEmbeddedProject` configuration — those are build verification, not publishing.
   Then remove the `modPublishing { ... }` blocks from `projects/fabric/build.gradle.kts` and
   `projects/forge/build.gradle.kts`, plus the `modrinth { required.project("fabric-api") }` block in
   the Fabric build file. Delete `doc/mod-page.md` (it only existed to sync the Modrinth page).
   Also remove the Minotaur declarations: `implementation(libs.minotaur)` in
   `build-logic/base/build.gradle.kts`, and the `minotaur` version and library entries in
   `gradle/libs.versions.toml`. The `maven.modrinth:...` external-mod dependencies in the catalog
   (Iris, Complementary) are build-time dependencies and stay.
2. **Crowdin.** Delete `crowdin.yml`.
3. **GitHub Actions and templates.** Delete the entire `.github/` directory (both workflows, issue
   templates, PR template, problem matchers). The repository is private; builds and tests run locally.
   The pre-commit config at the root stays — it is local linting, not CI.
4. **Code of conduct.** Delete `CODE_OF_CONDUCT.md`.

## Maven publishing: local only

Model this on how the CC: Polyglot fork handles it: nothing is published to a remote Maven repository;
consumers build from source and publish to their local Maven repository.

- In `build-logic/base/src/main/kotlin/cc-tweaked.publishing.gradle.kts`: remove the `repositories`
  block that points at `https://maven.squiddev.cc` (with its credentials). Keep the `maven-publish`
  plugin and the publication itself, so `./gradlew publishToMavenLocal` keeps working.
- Update the POM metadata in that file: name `CC: Wicked`, a description matching the README line
  below, `url`, SCM url, and issue-management url pointing at
  `https://github.com/vico93/cc-wicked` (and its `/issues`). Fix the license url to point at a file
  that exists in this repo: `https://github.com/vico93/cc-wicked/blob/HEAD/LICENSES/LicenseRef-CCPL.txt`.
- Do **not** remove the `maven.squiddev.cc` mirror or the Illuaminate download elsewhere in the build
  logic — those are build-time dependencies, not publishing.
- Artifact coordinates stay `cc.tweaked:...` for now. Renaming the mod id, packages, and coordinates
  is a later slice; do not start it here.

## Rewrite

### README.md

Keep the existing SPDX header. Replace the body:

- Title as plain text `# CC: Wicked` for now (custom artwork comes later; do not reuse the upstream
  logo images).
- No badges (no Actions badge, no Modrinth badge).
- Description, using this wording: "Fork of CC:Tweaked (made with AI, so that's why it's wicked :P)
  with QoL changes and some changes to be more aligned with modern Minecraft."
- State plainly that it is an independent fork, not affiliated with or endorsed by the CC: Tweaked or
  ComputerCraft teams, and that it is a work in progress being ported to Minecraft 26.4.x.
- It runs on Fabric and NeoForge.
- A short "Using" section in the CC: Polyglot style: not published to a Maven repository yet; build
  from source and run `./gradlew publishToMavenLocal`, then depend on it via `mavenLocal()` with the
  current `cc.tweaked:...` coordinates (common-api, forge-api/forge, fabric-api/fabric), adapted from
  the coordinate examples already in the old README.
- Link to https://tweaked.cc/ as the upstream CC: Tweaked documentation, making clear it describes
  upstream. No IRC, no GitHub Discussions, no "install from Modrinth" text.

### CONTRIBUTING.md

Keep the existing SPDX header. Rewrite it short:

- Opening line to the effect of: all constructive contributions are welcome.
- Keep only two sections, adapted from the current file to this fork: **Testing** (Lua test-rom suite
  via `./gradlew :core:test`, gametests via `./gradlew runGametest`, per-loader variants) and
  **Writing documentation** (`./gradlew docWebsite`, output in `./projects/web/build/site`, the
  `:web:assemble -x :web:compileTeaVM -t` iteration command, illuaminate/ldoc notes, long-form guides
  in `doc/guides`). Make the documentation section self-contained instead of referring to a setup
  section that no longer exists.
- Everything else goes: issue-reporting guidance, translations/Crowdin, environment setup, the
  "discuss first" process text, and the generative-AI ban (this fork is proudly AI-assisted).
- Fix any links that pointed at upstream issues/discussions/Crowdin.

### REUSE.toml

Update only the package metadata at the top: `SPDX-PackageName = "CC: Wicked"`,
`SPDX-PackageSupplier = "Vinícius Pontin"`, and
`SPDX-PackageDownloadLocation = "https://github.com/vico93/cc-wicked"`. Leave every `[[annotations]]`
block untouched, except: if an annotation exists solely for `.github/**`, remove that path entry (and
its comment) since `.github/` is being deleted; keep the rest of that annotation block.

### AGENTS.md (new file)

Create `AGENTS.md` at the repository root with the standard new-file SPDX header (see the
`@reuse-headers` skill), documenting for future agents:

- What CC:Wicked is (AI-assisted fork of CC:Tweaked, QoL + modern-Minecraft alignment), current focus:
  porting the imported 26.3 codebase to 26.4.x, then improvements.
- Branch scheme: the branch is named after the Minecraft version (`26.4` is default and the working
  branch; no `main`/`develop`); short `feature/...` or `fix/...` branches only for risky work.
- Provenance: imported from upstream `mc-26.3` at tag `import/cc-tweaked-mc-26.3`; `upstream` is a
  fetch-only local remote for cherry-picking upstream fixes; never push to it.
- Workflow: work happens in slices. Muse writes a brief under `docs/`, OpenCode executes exactly one
  slice, appends its report to the brief, and leaves everything uncommitted and unpushed for review.
  Prompts and briefs for OpenCode are always in English.
- Always load `@reuse-headers` before creating or editing files.
- No GitHub Actions, no Modrinth/CurseForge upload, no remote Maven publishing — builds, tests, and
  jars are local.

### Package-info header template

`build-logic/base/src/main/kotlin/cc/tweaked/gradle/EnsurePackageInfo.kt` generates `package-info.java`
files with a `The CC: Tweaked Developers` copyright line. Change the generated attribution to
`Vinícius Pontin` (keeping the current-year logic and the MPL-2.0 identifier), so newly generated files
are attributed to this fork. Do not regenerate or edit existing `package-info.java` files.

## Out of scope

- The Minecraft 26.4.x port itself, any version bumps (mod, Minecraft, loader, dependencies).
- Renaming the mod id, Java packages, artifact coordinates, or in-game branding.
- Deleting the `projects/web` documentation project or the `doc/` guides.
- Touching game code, Lua ROM, assets, or translations.
- Committing or pushing. Leave the working tree dirty for review.

## Acceptance

- `./gradlew assemble` succeeds (still against Minecraft 26.3).
- `./gradlew :core:test` succeeds.
- `pipx run pre-commit run reuse --all-files` passes.
- No Modrinth publishing configuration remains: no Minotaur plugin/dependency, no `modrinth {}` block,
  no `modPublishing` extension. (`maven.modrinth:...` dependency coordinates and mentions in this
  brief or AGENTS.md are fine.)
- `.github/`, `crowdin.yml`, `CODE_OF_CONDUCT.md`, and `doc/mod-page.md` are gone.

## Report

Append a `## Report` section to the end of this brief file describing: files deleted, files created,
files modified, the exact commands you ran with their results, and anything you were unsure about or
deviated on. Then give the same summary as your final message.

## Report

### Changes

- Deleted `.github/` (two workflows, four issue-template files, the PR template and three problem
  matchers), `crowdin.yml`, `CODE_OF_CONDUCT.md` and `doc/mod-page.md`.
- Created `AGENTS.md` with the fork's provenance, branch scheme, slice workflow and local build rules.
- Rewrote `README.md` and `CONTRIBUTING.md`. Updated the package metadata in `REUSE.toml` and
  removed only the obsolete `.github/**` path and its comment from the annotations.
- Removed Minotaur and upload configuration from `gradle/libs.versions.toml`,
  `build-logic/base/build.gradle.kts`, `projects/fabric/build.gradle.kts`,
  `projects/forge/build.gradle.kts` and `build-logic/base/src/main/kotlin/cc-tweaked.published-mod.gradle.kts`.
  Removed the upload-only import and version variables. Kept class verification and build dependencies.
- Updated the POM and removed the remote publish destination in
  `build-logic/base/src/main/kotlin/cc-tweaked.publishing.gradle.kts`. Kept the local Maven publication.
- Changed the attribution for future files in `build-logic/base/src/main/kotlin/cc/tweaked/gradle/EnsurePackageInfo.kt`.
  Existing `package-info.java` files remain unchanged. Appended this report to `docs/brief-repo-cleanup.md`.

### Verification

- `./gradlew assemble` initially failed at `:common-api:javadoc` on Windows: the second line of
  the HTML footer was parsed as a package named `<script`. With approval, changed one expression in
  `projects/common-api/build.gradle.kts` to join the footer lines with spaces.
- `./gradlew :core:test` passed in 1m 26s with 15 skipped tests.
- `git diff --check` passed. Git warned about line-ending conversion for `REUSE.toml`.
- `git grep -inE 'minotaur|modPublishing|modrinth[[:space:]]*\{|tasks\.modrinth' -- '*.kts' '*.toml' '*.kt'`
  returned no matches.
- `Test-Path .github,crowdin.yml,CODE_OF_CONDUCT.md,doc/mod-page.md,LICENSES/LicenseRef-CCPL.txt`
  confirmed all four removals and the presence of the POM's license file.
- `git grep -n 'CC-BY-4.0' HEAD -- ':!LICENSES/*'` found only `CODE_OF_CONDUCT.md`.
  With explicit authorization, deleted the now-unused `LICENSES/CC-BY-4.0.txt`.
- `pipx run pre-commit run reuse --all-files` initially flagged that license and 16 personal
  OpenCode files. After the deletion, only the personal files remained. `git check-ignore -v`
  confirmed the ignore rules. The hook passed with a temporary index containing the project skill
  and in a clean copy of tracked and non-ignored files. No personal files or annotations were changed.

**REUSE passed** (`reuse lint ... Passed`). Exact PowerShell command for the requested scope
(existing tracked files at working-tree content
plus the three named files, using a disposable Git repository):

```powershell
$env:Path += ';' + [Environment]::GetEnvironmentVariable('Path','User')
@'
from pathlib import Path
from subprocess import check_output, run
from tempfile import TemporaryDirectory
from shutil import copyfile
paths = set(check_output(['git','ls-files','-z']).decode().split('\0'))
paths.update(['AGENTS.md','docs/brief-repo-cleanup.md','.opencode/skills/reuse-headers/SKILL.md'])
with TemporaryDirectory(dir=Path.home()/'AppData/Local/Temp/opencode') as d:
    for p in paths:
        if not Path(p).is_file() or p in ('opencode.json','opencode.jsonc'): continue
        dst = Path(d)/p
        dst.parent.mkdir(parents=True,exist_ok=True)
        copyfile(p,dst)
    for cmd in ['git init -q','git -c core.autocrlf=false add -f --all','pipx run pre-commit run reuse --all-files']:
        run(cmd.split(),cwd=d,check=True)
'@ | python -
```

### Final results

After the approved Javadoc fix, `./gradlew assemble` passed against Minecraft 26.3 in 41s,
including Fabric, NeoForge and the documentation site. `./gradlew :core:test` passed again in 6s
with up-to-date tasks. The scoped REUSE command above passed again. Gradle reported deprecations,
and npm reported one moderate vulnerability. No versions were changed.

`git status --short -uall` showed no changes to game code, assets or existing package-info files.
The pre-existing `.gitignore` edits and project skill were preserved. No changes were staged in
the working repository, committed or pushed.
