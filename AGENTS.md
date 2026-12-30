# Vouchers coding guide

Paths are relative to the repository root. Follow the nearest implementation,
callers and tests. Local checkouts under `references/` are useful for inspecting
dependencies. Keep builds independent of those checkouts.

## Preserve the plugin and API contracts

- Target Java 21 without preview features and Paper 1.21.4. The root Maven
  reactor builds `api/` and `plugin/`. Keep public contracts, events and data
  interfaces in `api/`. Keep implementations, server integration and shaded
  dependencies in `plugin/`. Document ownership, mutability, callback thread
  and cancellation semantics when changing public APIs.
- `Vouchers` owns startup, shutdown, service registration and reload.
  Register Brigadier commands through Paper's command lifecycle. Keep listener
  and task registration independent of configuration reloads.
- Keep `plugin/src/main/resources/paper-plugin.yml` consistent with the Maven
  dependencies. PlaceholderAPI is required at runtime. Paper, Adventure,
  Guava and PlaceholderAPI come from the server. Preserve the Maven Shade
  relocations for bundled libraries and keep relocated names out of saved data.

## Check Paper compatibility and ownership

Use public Paper and Adventure APIs. Check exact signatures against the
baseline before using newer symbols. Java's `--release` controls Java APIs and
bytecode. The Paper dependency determines which server symbols compile.

- Use `$bukkit-api-diff` for availability and signature changes, including
  inherited members on their declaring types. Use `$paper-safety` for thread,
  ownership and mutation contracts when editing Bukkit or Paper code.
  Use `$paper-search` to trace unclear behavior on the affected build.
  If unavailable, check versioned Javadocs or source and report coverage gaps.
- Isolate optional newer APIs in the feature that needs them. Keep absent
  types out of eagerly loaded signatures and static initialization. Resolve
  capabilities before mutation and define what happens when unavailable.
  Never retry a partially executed reward through a fallback.
- Preserve Folia support. Use the entity scheduler for a player or entity,
  the region scheduler for a fixed location, and the global region scheduler
  for global work. Check `RewardExecutor` for command and recipient dispatch.
  Handle retired entities, rejected scheduling and disconnects.
- Use workers for blocking I/O on detached snapshots. A future may complete
  on any thread. Recheck plugin and session state on the owner before applying
  results. Avoid holding locks across callbacks or waiting on futures on a tick.

## Preserve redemption and saved data

- Trace redemption through `PlayerListener`, `VouchersManager` and
  `RewardExecutor`. Preserve the persistent item keys `voucher`, `physical-id`
  and `exclusive-player` so existing items remain usable.
- Distinguish requested bulk size from the amount actually allowed. Respect
  `VoucherRedeemEvent` cancellation before claiming uses, consuming items or
  executing rewards. Keep physical ID and global limit enforcement together
  in `ServerDataImpl.claim`. A preliminary check can become stale across regions.
- Keep the gzip save format separate from user-facing YAML. Preserve
  `dataVersion`, existing camelCase keys and historical player and server
  records. Reject unreadable saves before they can be overwritten with defaults.
  Save detached snapshots and preserve dirty state after a failed write.

## Load configuration and generate docs

- Keep Java fields in camelCase. `ConfigHelper.settingsBuilder()` applies
  kebab-case and Ghe adapters to user settings. Preserve user-defined voucher
  IDs and map keys. Update matching defaults in `plugin/src/main/resources/config/`.
- Keep `custom-item-schema` dispatch in `SettingsLoader`. Omission selects
  `LEGACY`. Apply legacy item normalization only to that shape. Test both item
  formats and distinguish omitted settings from invalid or explicit empty values.
- Prepare settings, messages and vouchers together before publishing a reload.
  Keep the previous configuration on failure and preserve the overlapping
  reload guard. Include file and property context in validation errors.
- Follow [the ConfigDoc workflow](configdoc/README.md) after schema changes.
  The CLI reads compiled classes. The test-only `ConfigDocFactory` registers
  voucher shapes without accessing live sound registries. Update
  `configdoc/configdoc.export.json` for new roots. Keep `filter-material.mjs`
  scoped to `org.bukkit.Material` constants and verify other enum lists remain
  visible. Regenerate `configdoc.json` and `dist/` locally without committing them.

## Version bumps and releases

- Use `Bump version x.y.z` to update the root, API and plugin POMs early.
  Leave this commit untagged.
- Use `Release version x.y.z` when releasing. Update all three POMs in that
  commit if needed, then tag the same commit `vx.y.z` (for example, `v1.2.1`).
  No separate bump commit is required.
- When reviewing a release, flag a missing tag or a mismatch between the tag,
  release commit and Maven version. Only create or push tags when requested.

## Verify the affected behavior

- After editing Java sources or tests, run `mvn spotless:apply` from the
  repository root. Both modules use Google Java Format with the Google style.
  Run `mvn spotless:check` for a read-only formatting check. The existing
  `mvn verify` build also runs this check in CI.
- Run `mvn verify` from the root for Java changes. For GitHub Packages access,
  see [CI](.github/workflows/ci.yml) and [Maven settings](.github/settings.xml).
  For packaging changes, inspect `plugin/target/Vouchers-*.jar` for the descriptor,
  entry point and relocated dependencies. Use that shaded JAR for runtime checks.
- For storage changes, run `MigrationTest` with the original 1.1.3 fixtures
  `Server.gz` and `Player.gz` under `plugin/src/test/resources/legacy/`.
  Generating them with the current writer would defeat the compatibility check.
- For redemption changes, exercise cancelled events, partial bulk redemption,
  competing claims for the last use, duplicate physical IDs and disconnects
  during delayed rewards. Check counts, consumed items and delivered rewards.
- For server compatibility or scheduling changes, exercise the affected flow
  on the minimum Paper runtime and relevant Folia or newer runtime. Report
  which versions and behaviors were actually checked.

<!-- gitbook-agent-instructions:start -->

## GitBook Documentation Editing

This repository contains documentation synced with GitBook via Git Sync.

Before editing GitBook-synced Markdown, YAML, or asset files, make sure the GitBook skill is available and up to date in your local agent environment. Prefer installing or updating it with:

```bash
npx skills add gitbookio/gitbook-skills
```

This command may add or update local agent skill files. Use them only as local agent instructions; do not commit those installed skill files or any tool-generated agent configuration unless the user explicitly asks for it.

If `npx` is unavailable, load the skill from:

https://gitbook.com/docs/skill.md

When making changes, preserve GitBook sync metadata such as frontmatter, `SUMMARY.md`, `gitbook-docs.yaml`, `.gitbook/`, and asset links unless the requested edit explicitly requires changing them.

<!-- gitbook-agent-instructions:end -->
