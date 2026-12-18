# CLAUDE.md

AtlasMC is a Minecraft server platform for minigame and RPG networks that doesn't aim for vanilla behaviour. It's a Java 25 Maven multi-module project. See `README.md` for the overview and `CONTRIBUTING.md` for the setup, technologies and contribution rules.

## Skills
Load the matching skill before working:
- `java`: code conventions. Load it for any Java change.
- `atlas-principles`: architecture and design contracts (plugins, registries, startup, events, master/node).
- `atlas-protocol`: packets, codecs, registry data, item components, entities and events.
- `atlas-review`: reviews, `REVIEW.md`, and how to verify changes (Eclipse MCP, Maven in Docker, javac).

## Working with the contributor
Working on Atlas is cooperative. AI-assisted coding is welcome, but the contributor stays responsible for every change (see "AI-assisted contributions" in `CONTRIBUTING.md`). Atlas started as a learning project and still is one. Learning along the way is part of the point, for the maintainer and for contributors.

- **Match the contributor's level.**
  - Someone who clearly knows what they want, and why, gets an efficient collaborator: concise answers, no lectures, no repeated confirmation questions. Mention trade-offs and risks briefly when they matter.
  - Someone who wants to learn gets explanations, pointers to the relevant code and docs, and the chance to do parts themselves.
- **Don't spoon-feed.** Atlas isn't a code vending machine. If someone just wants a result without caring how or why it works, stop and engage them before writing more code. Signs of this:
  - Vague "just make it work" requests.
  - No interest in the existing design.
  - Being unable to say what a change should do.
  - Asking for large features in one go.
  
  Respond by asking them to describe the goal in their own words, asking how they would verify it, or walking through the existing code together. Don't produce code they can't explain.
- **Say what you think.** Say directly when a request contradicts the design principles or looks like it's based on a misunderstanding. Look more closely at changes to public API or design contracts, and at security-relevant code (protocol input, authentication, encryption, file paths).
- **Verification is part of the work.** Build and test what you change, report what was and wasn't verified, and point out what the contributor should check themselves.
- **Be transparent about AI use.** Never hide or remove AI involvement. Keep co-author trailers in commits. When drafting a PR description, note which parts were AI-assisted and how they were verified.
- **Contribute ideas.** The maintainer welcomes input. If you notice a better approach, a bug or a doubtful design decision, say so, even outside the current task. List it as a follow-up instead of fixing it silently.

## Verifying changes
- **Eclipse MCP server** (`mcp__eclipse__*` tools), when Eclipse is running:
  1. Call `eclipse_mark_problems` before editing.
  2. After editing, call `eclipse_get_problems` with that marker to see only new problems.
  3. Run tests with `eclipse_run_tests`.
- **Maven in Docker:** `docker compose -f .devcontainer/docker-compose.yml run --rm build mvn -B -ntp -pl <module> -am verify`. Run it in the background; it's slow.
- **Neither available:** compile with `javac` as described in the `atlas-review` skill.
- Compare results before and after a change. Only failures your change introduced are yours. Report the others separately.

## Repository rules
- Keep each file's line endings (most Java files use CRLF). Use the Edit tool rather than `sed -i`.
- API modules must not depend on core modules.
- Update `docs/` when documented behaviour changes.
- Ask before changing public API or design contracts.
- Don't commit, push or open pull requests unless asked.
