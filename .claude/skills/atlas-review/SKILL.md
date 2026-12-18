---
name: atlas-review
description: How to review an Atlas (atlas-mc) module and maintain its REVIEW.md, and how to verify fixes through the Eclipse MCP server (problems, builds, JUnit), the Maven build in the devcontainer's Docker compose, or javac. Use when asked to review, re-review, validate a review, or fix review findings in this repository.
---

# Reviewing Atlas modules

## Scope and reading
- When asked to review a module, read **every** source file in it, plus `src/main/resources` and `pom.xml`. Don't sample.
- Read package by package, starting with the area that changed most recently.
- Check suspicious calls against the real API in `atlas-common-api`, for example `ConcurrentLinkedList` iterator semantics, `AbstractFuture` (double completion throws), `FileUtils` secure paths, `NamespacedKey.equals`, `JavaPlugin`/`PluginState` and the codec classes. Don't guess API behaviour.
- For protocol, codec, registry data, entity or event code, check it against the patterns in the `atlas-protocol` skill and the vanilla data in `testresources/minecraft`.
- Recurring finding types in this codebase, worth checking on every pass:
  - A future that isn't completed on some path (early return, duplicate, abort, shutdown).
  - A `context.fail()` or error log that isn't followed by `return`, so the code goes on with null or invalid state.
  - Client-supplied sizes and IDs that are used without bounds checks.
  - Typos in registry keys or other string keys (for example `altas:` instead of `atlas:`). Unlike API method names, a key typo is a bug, because lookups by the correct key fail.
  - State that is read across threads without `volatile` or a lock.
  - Tests that scan package names that no longer exist.
- Check how other modules use the code under review, for example the bootstrap `Main` and the node codecs, when a contract crosses modules.
- Apply the `atlas-principles` skill. Behaviour that is documented as by design is not a finding. If unsure, ask instead of "fixing" it. For example: registry `CharSequence` lookups, first-claim protocol IDs, the frozen master-down mode.

## Severity scale
- **CRITICAL:** always or almost always broken on a core path.
- **HIGH:** wrong results, data corruption, a crash or a hang in normal use.
- **MEDIUM:** a realistic edge case, race or contract violation.
- **LOW:** a rare edge case, cleanup, consistency or naming.

Give every finding a `path:line`, the failure scenario (concrete input or state leading to the wrong outcome), and a fix direction.

## REVIEW.md layout
The file sits in the module root (for example `atlas-common-core/REVIEW.md`):
1. **Header:** the scope (file count, line count), the state reviewed (commit plus "uncommitted working tree" and the date), the method ("read statically", what was compiled or run), and the path convention.
2. **Resolved since the previous review**, when one exists.
3. **Findings** by severity. Use tables (`# | Location | Problem`) for High and Medium, and grouped bullets for Low.
4. **Still open from earlier reviews.**
5. **Suggested fix order.**

When fixing findings, add a **"Fix status (date)"** section after the severity line. It lists what was fixed by the user and what was fixed in this pass, and a "Not changed" list with a reason for each item (by design, deliberate trade-off, still open).

When validating a review, strike resolved points with `~~...~~` and a short note on what fixed them. Don't delete them silently.

A fresh "redo the review" replaces the file with a new pass (second, third, …) and doesn't diff the old one.

Use real dates (absolute, `YYYY-MM-DD`).

## Verifying with Eclipse (preferred)
The maintainer's Eclipse workspace (`C:\Dev\eclipse_works\atlas`) runs the vogella Eclipse MCP Server, exposed as the `eclipse` MCP server (`mcp__eclipse__*` tools). Its diagnostics come from the workspace's own compiler settings, so its null analysis, warnings and errors are exactly what the maintainer sees. Prefer it over `javac` whenever its tools are available.

1. **Before editing:** call `eclipse_mark_problems` to get a baseline marker. The workspace can already contain problems that aren't yours.
2. Make the edits with the normal Edit tool. Don't use the server's `eclipse_edit_file`, `eclipse_write_file` or `eclipse_delete`. Renames are the exception, see "Renaming through Eclipse" below.
3. Run `eclipse_get_problems` with `marker` set to the baseline and `severity: "all"`. It reads changes made outside the IDE and waits for a build that is already running, so no separate refresh is needed. It never starts a build: with auto-build off (`autoBuild: false` / `upToDate: false` in the answer), run `eclipse_build` first. Report only the problems your change introduced. Fix new errors, and new null analysis warnings in the code you touched.
4. **Tests:** run `eclipse_refresh` and `eclipse_wait_until_quiet` first, because the test runner doesn't refresh by itself. Then `eclipse_run_tests` runs JUnit through the IDE's runner, and `eclipse_get_test_results` reads the outcome. This is the only way to run tests here without Maven. It asks for approval each time; say which tests ran.
5. **Navigation:** `eclipse_find_references`, `eclipse_get_call_hierarchy` and `eclipse_get_type_hierarchy` help to check how other modules use the code under review. They are more reliable than grep for overloads and subtypes.

### Renaming through Eclipse
Use `eclipse_rename` for a typo or bad name in a Java element that is used in many places: a type, method, field, enum constant, package or compilation unit. It goes through JDT's refactoring engine, like *Refactor > Rename*. Every reference in the workspace is updated, overrides and implementations follow, and a rename whose preconditions fail is refused rather than half applied.

1. **The contributor renames public API.** A larger rename of public API (in an `*-api` module, or with many callers) breaks plugins and is a decision about the API (see `atlas-principles`, Evolution). Point out the typo or the better name, and ask the contributor to do the rename themselves with *Refactor > Rename* in Eclipse. Use `eclipse_rename` only if they tell you to do it. Smaller renames in core, in tests or in names you just introduced don't need this step.
2. **Dry run.** Call it with `dryRun` left at its default (`true`), with `typeName` (fully qualified), `memberName` for a method or field, and `newName`. Show the maintainer the list of affected files.
3. **Apply.** Call it again with `dryRun: false`. This call asks for approval every time, and the maintainer approves it in the prompt.
4. **Verify.** Run `eclipse_get_problems` against the marker, check `git diff --stat` against the dry run's list, and check line endings in a few touched files.
5. **Fix the rest by text.** The refactoring doesn't cover:
   - Local variables.
   - Overloaded methods. It refuses those; rename each overload in Eclipse, or with Edit.
   - Names inside strings: messages, registry keys, system property names, YAML and JSON data.
   - Docs and skills.
   - Closed projects.
   
   Find them with `eclipse_search_text` or `git grep -i <old>` and fix them with the Edit tool. A renamed system property or data key is a behaviour change, so mention it in the commit.

Notes:
- The server only runs while Eclipse is open and the server is enabled in its preferences. If the tools are missing or the call fails, say so and fall back to Maven in Docker or to `javac` (below). Don't start Eclipse yourself.
- Don't use the state-changing tools: shell, git, install/update, preferences, project removal, restart/exit, hot code replace. Most of them are denied in `.claude/settings.json`.
- Eclipse only sees the projects that are imported and open in the workspace, and uses m2e for classpaths. Problems in a missing or closed project don't show up (`eclipse_list_projects` shows which are closed). Mention it when the change touches such a module, and verify that module with `javac`.

## Verifying with Maven in Docker
Maven isn't on the PATH of the agent shell, but the `build` service in `.devcontainer/docker-compose.yml` has Maven and JDK 25. It runs the real build, including Atlas' annotation processors and the JUnit tests:

```bash
docker compose -f .devcontainer/docker-compose.yml run --rm build mvn -B -ntp -fae verify
```

- Run it in the background and write the log to the scratchpad. The first run builds the image and downloads the dependencies. Later runs reuse the `m2` volume, which is separate from the host's `~/.m2`.
- **Narrowing the run:** `-pl <module> -am` for one module and what it depends on, `-Dtest=<Class>` with `-Dsurefire.failIfNoSpecifiedTests=false` for single tests, `-DskipTests` for a compile-only check, and `-o` (offline) once the dependencies are cached. Plugins a run hasn't used yet, such as `maven-clean-plugin`, still need to be downloaded once.
- `-fae` keeps building the modules that don't depend on a failed one and skips the rest. Report skipped modules as not verified.
- The build writes `target/` into the bind-mounted checkout, the same folders m2e uses, so Eclipse rebuilds afterwards.
- Use `clean verify` after deleting or moving classes. Otherwise stale classes in `target/` still run.
- The build may already fail before your change. Run the affected modules before and after the change, and report only the failures your change introduced. List the ones that were already there separately.

## Verifying with javac (fallback)
When Docker isn't available, or for a quick check of a few files, compile the changed sources with `javac` against a classpath of jars from the local Maven repository:

```bash
javac -proc:none -nowarn -encoding UTF-8 --release 25 -d <scratch>/build -cp @<scratch>/cp.txt @<scratch>/sources.txt
```

- **`cp.txt`:** jars from `~/.m2/repository`, sorted newest version first (`sort -V -r`). Older Netty or fastutil jars otherwise shadow newer APIs.
- **`sources.txt`:** the api and core sources plus `atlas-node-bootstrap/.../Main.java`. Add new files to it.
- **Other modules:** to check a file from another module (for example `atlas-node-core`), put `<scratch>/build` in front of the classpath and compile that file only.
- **Generated resources:** `-proc:none` also skips Atlas' own annotation processors, so `META-INF/atlas/registry-entries.yml`, `startup-handlers.yml` and the listener/registry metadata are not generated. A compile check doesn't verify `@RegistryValue`, `@StartupHandlerRegister` or `@ListenerAutoregister` usage; check those by reading the processor.
- **Diagnostics:** with `-proc:none`, log4j's plugin index isn't generated. The `%al` "Unrecognized conversion specifier" errors in ad-hoc runs come from that and are expected.
- **Test harnesses:** keep throwaway test classes (for example a chat round trip or leak monitor timing) in the scratchpad, not in the repo.
- **Shell safety:** define path variables before using them, and guard deletes (`[ -d "$S/build" ] || exit 1`). An empty variable once turned `rm -rf $S/build/*` into `rm -rf /build/*`.
- **Line endings:** check them after scripted edits (see the `java` skill).

## Reporting
- Report outcomes faithfully. Say what compiled, what ran, and what was only read, and whether verification went through Eclipse, Maven in Docker or `javac`.
- Mention behaviour changes a maintainer must know about, such as renamed threads, checksum format changes or newly thrown exceptions.
- Update `docs/` when a fix changes documented behaviour: `docs/admin/properties.md`, `docs/admin/jvm_args.md` (startup arguments such as `atlas.workDir`; system properties read through `System.getProperty`/`Integer.getInteger` go into `properties.md`), and `docs/dev/*.md`.
- **Doc page layout** (`docs/misc/page_template.md`):
  - `# Title`.
  - A breadcrumb line `[Doc](../index.md) > [Section](../index.md#section) > [Title](#title)`.
  - `---`, an optional topic list, and for plugin-facing features a "Plugin Resourcepaths" list of the resource files involved.
  - `---`, then the content.
  - Add new pages to `docs/index.md` and to the `nav` in `mkdocs.yml`. The docs are built with Zensical, the successor of Material for MkDocs, which reads `mkdocs.yml`. Check with `zensical build` when it is installed.
- Document YAML formats with an annotated example, marking fields as `# <required>` or `# <optional>` with the default.
- Ask before acting on findings that change public API or a design contract. Fix the rest when asked to "fix the issues".
