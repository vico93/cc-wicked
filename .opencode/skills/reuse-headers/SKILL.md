---
name: REUSE Headers
description: Use whenever creating or editing any file in this repository, to keep the REUSE/SPDX license headers intact and add correct headers to new files.
---

<!--
SPDX-FileCopyrightText: 2026 Vinícius Pontin

SPDX-License-Identifier: MPL-2.0
-->

# REUSE license headers in CC:Wicked

This repository follows the [REUSE specification](https://reuse.software/): every file carries its
copyright and license as SPDX tags, either in a header comment, in a `.license` sidecar file, or via
an annotation in `REUSE.toml` at the repository root. The full license texts live in `LICENSES/`.

Most of the codebase was imported from CC:Tweaked. Its files are mostly `MPL-2.0` with a header like:

```java
// SPDX-FileCopyrightText: 2018 The CC: Tweaked Developers
//
// SPDX-License-Identifier: MPL-2.0
```

Some imported files have other holders or licenses (for example the original ComputerCraft Lua ROM is
`LicenseRef-CCPL` by Daniel Ratcliffe). That variety is intentional and must be preserved.

## Golden rules

1. **Never remove, reword, or "update" an existing SPDX line.** The year is the year the file was
   created, not the year it was last edited. Do not bump it, do not change the holder, and do not
   change the license identifier — even when the file's contents change a lot.
2. **Never relicense anything.** In particular, `LicenseRef-CCPL` assets (textures, models, sounds,
   the Lua ROM, help files, some translations) stay `LicenseRef-CCPL`. Do not touch `LICENSES/`.
3. When you **substantively modify** an existing file, keep its original header exactly as it is and
   add one more copyright line for this fork's contribution, directly under the existing one:

   ```java
   // SPDX-FileCopyrightText: 2018 The CC: Tweaked Developers
   // SPDX-FileCopyrightText: 2026 Vinícius Pontin
   //
   // SPDX-License-Identifier: MPL-2.0
   ```

   Use the current year. If a `Vinícius Pontin` line is already present, leave it alone (do not add a
   second one, do not change its year). Trivial or mechanical edits (formatting, renaming a variable,
   fixing a typo) do not need the extra line.
4. **New files** created for CC:Wicked are `MPL-2.0` and attributed to Vinícius Pontin:

   ```
   SPDX-FileCopyrightText: <current year> Vinícius Pontin

   SPDX-License-Identifier: MPL-2.0
   ```

## Comment syntax by file type

Wrap the two tags in the file's native comment syntax, at the very top of the file, followed by a
blank line:

| Files | Header form |
| --- | --- |
| `.java`, `.kt`, `.kts`, `.gradle`, `.js`, `.ts` | `// SPDX-FileCopyrightText: ...` then `//` then `// SPDX-License-Identifier: MPL-2.0` |
| `.lua` | Same, with `--` instead of `//` |
| `.md`, `.xml`, `.html` | `<!--` block: copyright line, blank line, license line, `-->` |
| `.yml`, `.yaml`, `.toml`, `.properties`, shell scripts | Same as Java, with `#` instead of `//` (keep a `#!` shebang first if present) |

For a Markdown file that starts with YAML frontmatter (like this skill), put the HTML-comment header
immediately after the frontmatter instead, so the frontmatter stays first.

## Files without headers

Before adding a header to a file that has none, check `REUSE.toml`: several paths are already covered
by bulk annotations there (generated files, some assets, language files, Gradle wrapper, and similar).
Files covered by an annotation must **not** get an inline header added just for uniformity.

- JSON and other formats with no comment syntax: rely on a `REUSE.toml` annotation or a sidecar file
  named `<file>.license` containing the two SPDX lines as plain text. Never invent a comment syntax.
- Binary assets (images, sounds): use a `.license` sidecar or a `REUSE.toml` annotation, following
  whatever the neighbouring assets already do.
- Generated files: never hand-edit them or their headers; fix the generator instead.

## Verify before finishing

The REUSE linter is wired into the pre-commit config. Before reporting a slice as done, run it and
make sure it passes:

```sh
pipx run pre-commit run reuse --all-files
```

If it complains about a file you touched, fix the header — do not silence it by adding broad
annotations to `REUSE.toml` unless the brief for the slice explicitly says so.
