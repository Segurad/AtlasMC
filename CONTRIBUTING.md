# Contributing to AtlasMC

Contributions are welcome! Atlas is a project I'm building while learning, and I'm not an expert in every area it touches. Input of any kind helps: bug reports, design discussions, reviews, questions, documentation and code. If you think something is done wrong or could be done better, please say so. An issue or a discussion is a perfectly good contribution. Atlas is a learning project, and I'm happy if you learn something along the way too.

---

- [Technologies](#technologies)
- [Getting started](#getting-started)
- [Docker setup (Rancher Desktop)](#docker-setup-rancher-desktop)
- [Eclipse setup](#eclipse-setup)
- [Code style](#code-style)
- [Tests and verification](#tests-and-verification)
- [Pull requests](#pull-requests)
- [AI-assisted contributions](#ai-assisted-contributions)

---

## Technologies

- **Java 25** and **Maven** (multi-module build).
- **Netty** for networking (with native epoll and io_uring transports).
- **fastutil** for primitive collections and **JOML** for math.
- **Atlas' configuration API** (`de.atlasmc.util.configuration`, `ConfigurationSection`) for configurations.
- **Log4j 2** (with SLF4J) for logging.
- **Bouncy Castle** for cryptography.
- **MariaDB** as the master's database, through `mariadb-java-client`.
- **JUnit 5** for tests, with vanilla reference data in `testresources/`.
- **[Zensical](https://zensical.org/)**, the successor of Material for MkDocs, for the documentation in `docs/`. It reads the existing `mkdocs.yml`.
- **Docker** (Docker Compose) for the build container and the local database.
- **Eclipse IDE** is the main development environment. Other IDEs work too, but the formatter and the null analysis settings come from Eclipse.

> **About the data format libraries:** the project includes SnakeYAML, Gson and Jackson, but they aren't meant to be used directly in most cases:
> - Use the configuration API for configurations. SnakeYAML is used through it, not directly.
> - Gson is fine for streaming JSON (`JsonReader`/`JsonWriter`).
> - Jackson is only included in `atlas-common-core` for the Log4j configuration and isn't meant for other uses.

The modules follow an api/core split:
- `atlas-common-*`: shared contracts and implementations.
- `atlas-node-*`: the node (server) side. `atlas-node-bootstrap` contains the entry point.
- `atlas-master-*`: the master.
- `atlas-network-*`: shared network types.
- `atlas-packaging`: builds the shaded jar.
- `atlas-test`: shared test helpers.

API modules define interfaces and static facades. Core modules contain the `Core*` implementations. API code must not depend on core code.

## Getting started

1. Clone the repository.
2. Install a JDK 25 and either Maven or Docker (see below).
3. Build: `mvn verify`, or use the Docker build container.
4. Read the [docs](docs/index.md), especially `docs/dev/`, for the plugin, registry, event, thread and startup concepts.

**Running Atlas:**
- The runnable jar is built by `atlas-packaging`. Its main class is `de.atlasmc.bootstrap.Main`.
- Pass the working directory as a program argument: `atlas.workDir=<path>`, without `-D`. See `docs/admin/jvm_args.md`.
- A master node needs a MariaDB database. The default configuration expects user `atlas`, password `atlas` and database `atlas` on `localhost:3306`. The Docker setup below provides exactly that.

## Docker setup (Rancher Desktop)

Any Docker engine with Compose works. On Windows and macOS, [Rancher Desktop](https://rancherdesktop.io/) is a free option:

1. Install Rancher Desktop.
2. In *Preferences > Container Engine*, select **dockerd (moby)**, so the `docker` and `docker compose` commands are available.
3. Give the VM enough memory, 4 GB or more for the Maven build. On macOS and Linux, set it in *Preferences > Virtual Machine*. On Windows, Rancher Desktop runs in WSL 2, and the memory is set in `%UserProfile%\.wslconfig`.
4. Check it works: `docker version` and `docker compose version`.

The compose file is in `.devcontainer/docker-compose.yml`. Run these commands from the repository root:

```bash
# start the local MariaDB for the master (bound to 127.0.0.1:3306)
docker compose -f .devcontainer/docker-compose.yml up -d mariadb

# full build with tests in the build container (JDK 25 + Maven)
docker compose -f .devcontainer/docker-compose.yml run --rm build mvn -B -ntp verify

# a single module and its dependencies
docker compose -f .devcontainer/docker-compose.yml run --rm build mvn -B -ntp -pl atlas-node-api -am verify

# stop everything (add -v to also delete the database volume)
docker compose -f .devcontainer/docker-compose.yml down
```

- The first build creates the image and downloads all dependencies into the `m2` volume. Later builds are much faster.
- The build writes `target/` into your checkout, so your IDE will rebuild afterwards.
- Run `clean verify` after deleting or moving classes, so stale classes in `target/` don't run.
- The `dev` service (`--profile dev`) is a long-running container with the same tools, which you can attach your editor to.

## Eclipse setup

- Import the repository as *Existing Maven Projects*.
- **Formatter:** the built-in Eclipse profile. Indent with tabs.
- **Null analysis:** null references are errors. The project's own annotations `de.atlasmc.util.annotation.NotNull` and `Nullable` are used.
- `.project`, `.classpath` and `.settings` are not tracked. Each developer keeps their own.

### Eclipse MCP server (optional, for AI tools)

The [Eclipse MCP Server](https://vogellacompany.github.io/eclipse-mcp-server/) plugin by vogella lets AI coding tools such as Claude Code read Eclipse's problems, build the workspace, run JUnit tests and navigate the code base, using the same compiler settings as your IDE.

1. In Eclipse: *Help > Install New Software*, add `https://vogellacompany.github.io/eclipse-mcp-server/`, install *Eclipse MCP Server* and restart Eclipse.
2. Enable it in *Preferences > General > MCP Server*.
3. The URL and the access token are written to `<workspace>/.metadata/.plugins/com.vogella.eclipse.mcp.server/endpoint.json`. The token is a secret: don't commit it or share it.
4. Register it with Claude Code, in user scope, so the token stays out of the repository (PowerShell, adjust the workspace path):

   ```powershell
   $ep = Get-Content "<workspace>\.metadata\.plugins\com.vogella.eclipse.mcp.server\endpoint.json" -Raw | ConvertFrom-Json
   claude mcp add --transport http --scope user eclipse $ep.url --header "Authorization: Bearer $($ep.token)"
   ```

5. Start a new Claude Code session and run `/mcp`. The `eclipse` server should be listed as connected.

The repository's `.claude/settings.json` allows the read, build and navigation tools. It denies tools that would change files, git state, preferences or the IDE installation. The server only works while Eclipse is running.

## Code style

- Match the surrounding code first. The detailed conventions are in `.claude/skills/java/SKILL.md`, and the design principles are in `.claude/skills/atlas-principles/SKILL.md`. They are written for AI tools, but they're just as useful for people.
- **Line endings:** most files use CRLF and some use LF. Keep the line endings of the file you edit, and don't convert whole files.
- Use the project's annotations (`@NotNull`, `@Nullable`, `@InternalAPI`, `@UnsafeAPI`, `@ThreadSafe`) and domain exceptions (`PluginException`, `ProtocolException`, ...).
- **Documentation:** when you change documented behaviour, update `docs/`. New pages follow `docs/misc/page_template.md` and go into `docs/index.md` and the `nav` in `mkdocs.yml`.
- **Previewing the docs:** install Zensical with `pip install zensical` (in a virtual environment), then run `zensical serve` in the repository root, or `zensical build` to check that the site builds.

## Tests and verification

- Tests use JUnit 5 and live in `src/test/java` under a `test` package. Shared helpers are in `atlas-test`.
- The build may already contain failing tests. Compare the results before and after your change, and state in the pull request which failures are new and which were already there.
- Say how you verified your change: which modules you built, which tests you ran, and what you tested manually.

## Pull requests

- Keep pull requests focused: one topic per PR. Large changes are easier to discuss in an issue first.
- **Describe:**
  - **What** the change does.
  - **Why** it is needed.
  - **How** it works.
  - **Which trade-offs** you made, and which alternatives you considered.
- Public API changes and changes to design contracts should be discussed before they're implemented. Before 1.0, APIs may still break, but it should be on purpose.

## AI-assisted contributions

AI coding tools are welcome. They're powerful and I use them myself. These rules apply:

1. **You are responsible for your contribution.** It doesn't matter whether you wrote the code, an AI wrote it, or both. You submit it, and you answer for it.
2. **Understand what you submit.** Read and verify all generated code, tests and documentation before submitting. "The AI wrote it" is not an explanation for a bug.
3. **Be able to explain it.** You should be able to explain the *why*, the *how* and the *trade-offs* of your change in your own words, and answer review questions about it.
4. **Verify it.** Build it, run the tests and check the behaviour. AI output is often plausible and wrong.
5. **Disclose it.** Don't conceal the use of AI. Mention it in the pull request description: which tool you used, and for what (for example "generated the codec, I reviewed and tested it" or "used for the review only"). Co-author trailers in commits, as added by tools like Claude Code, are welcome.

Contributions that don't follow these rules may be closed. That's not because AI was used, but because nobody can take responsibility for the code.

The repository contains a `CLAUDE.md` and skills in `.claude/skills/` for Claude Code. They tell the assistant how this project works and ask it to support you in following these rules.
