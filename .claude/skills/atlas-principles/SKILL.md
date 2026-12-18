---
name: atlas-principles
description: Design philosophy and architectural contracts of Atlas (atlas-mc), a Minecraft server platform. Use before designing features, changing APIs, reviewing architecture, or deciding how a subsystem (plugins, registries, protocol, data repository, scheduler, master/node) should behave, including startup stages, features and event levels.
---

# Atlas design principles

## Product goal
- Atlas aims to be the best base for rich minigame and RPG environments that don't depend on vanilla behaviour.
- Admins and developers get full control through rich configuration and abstraction.
- In hot spots, `@UnsafeAPI` gives copy-free direct access. Misuse is accepted as able to cause errors or desyncs.
- Base data structures and default player input handling ship with Atlas. Other game logic belongs in per-server plugins.
- Atlas controls its own networking and protocol tooling. There is no external messaging stack.

## Architecture
- Modules:
  - `atlas-common-api` and `atlas-common-core` hold shared contracts and their implementations.
  - `atlas-node-*` is the node/server side, with `atlas-node-bootstrap` `Main` as the entry point.
  - `atlas-master-*` is the master.
  - `atlas-network-*` holds the shared network types.
- The API defines interfaces and static facades. Core provides `Core*` implementations, and the bootstrap wires them together. Keep this split: API code must not depend on core.
- **Master and node:**
  - The first release has a single master.
  - If the master is down, nodes keep running frozen: no new joins, deployments or changes, and no failover. Don't flag the master as a single point of failure.
  - Check degraded-mode behaviour and resync on reconnect.
- **Master/node data:**
  - Data is exchanged through generic `NetworkType`s (request, subscribe, update by key) instead of per-type packets.
  - The codec lives in the `NetworkType`.
  - `NetworkType` versions are independent of the Atlas protocol version.
- **Entities:** the entity rework towards components (ECS) lives on the `ecs` branch.
- **Runtime model:** a node runs "servers" as internal servers, which are threads sharing one JVM. Deployed servers (third-party processes started by the node) are planned. Admin content comes as plugins and contentpacks (configuration-only extensions).
- **Bukkit-like, not Bukkit-compatible:** the API is modelled on Bukkit so plugins are easy to port, but Atlas deliberately differs where its design needs it (event levels, `MONITOR` semantics, unsafe and protocol access). Don't add Bukkit compatibility shims, and don't copy Bukkit behaviour that conflicts with these principles.
- **Vanilla data, not vanilla behaviour:** the protocol, registries and NBT formats match vanilla so the client and vanilla data work unchanged. Gameplay behaviour does not have to match vanilla. See the `atlas-protocol` skill.

## Startup
- Bootstrap only provides a minimal system that loads `AtlasCorePlugin`s (modules). Everything else is added through startup stages, so an implementation can be replaced by swapping a module without recompiling Atlas.
- Default stages: `load-extra-plugins`, `init-stages`, `init-master`, `load-master-data`, `finish-master-startup`, `connect-master`, `init-node`, `load-node-data`, `finish-node-startup`, `finalize-startup` (constants in `StartupContext`). Each stage has the phases prepare, handle and finalize, and its context map is cleared between stages.
- Stage handlers implement `StartupStageHandler` and are registered with `@StartupHandlerRegister({ StartupContext.X })` or `META-INF/atlas/startup-handlers.yml`. A failing handler logs the cause, calls `context.fail(...)` and returns.
- Features come from `bootstrap.yml` (`atlas:master`, `atlas:node`) and are registered with the plugin manager. `atlas:master` inserts the master stages after `init-stages` and adds `atlas:node-master`; otherwise the node gets `atlas:node-minion`. Plugins select themselves with `required-features`/`soft-required-features` in `atlas-plugin.yml`, so features are how a module limits itself to master or minion nodes.

## Events
- Listeners can register at different levels: global (all events), and for server events per server group or per server, through `ServerHandlerList`. Custom event groups can add their own levels.
- `MONITOR` executors run *after* the system has handled the event. `PRE_MONITOR` replaces Bukkit's `MONITOR`. Neither may modify the event.
- Packet handlers turn packets into events and apply the outcome. Game logic is plugin code reacting to events, not code in packet handlers.

## Plugins are the unit of ownership
- Everything that is registered belongs to a `PluginHandle`, including listeners, registry entries, scheduler tasks and configurations. A `Plugin` is its own handle, and servers or groups can have further handles. The system itself is `Atlas.getSystem()`.
- **`PluginLifecycleHandler`s clean up after a plugin:** listeners, registry entries and scheduler tasks are removed on disable. New subsystems that accept registrations should add a lifecycle handler, so that unloading a plugin releases everything it owns.
- **Lifecycle (`PluginState`):** `CREATED → LOADING → LOADED → ENABLING → ENABLED → DISABLING → DISABLED → UNLOADING → UNLOADED → DESTROYED`.
  - A failed transition stays in its transit state. `disable()` and `unload()` accept transit states, so cleanup hooks still run for half-initialized plugins.
  - Disabled plugins can be enabled again, and unloaded plugins can be loaded again.
  - `DESTROYED` is final.
  - `destroy()` is `@InternalAPI` and is only called by the prototype that created the plugin.
- **The plugin manager:**
  - One worker thread runs all load and unload tasks one after another, which keeps lifecycle reasoning simple.
  - Dependencies are validated, ordered topologically and linked.
  - Plugins whose required dependency failed are dropped. Dropped plugins are rolled back and destroyed in reverse load order.
- Plugins stay loaded while they are kept loaded, locked (weakly referenced lock objects) or depended on. An unloaded plugin is destroyed: its class loader and jar are closed.
- **Leaks:** cleanup quality depends on plugin authors, so Atlas *detects* leaks instead of assuming they don't happen. `ResourceLeaks.monitor(obj, description)` reports objects that are still reachable after a timeout and a minimum number of GCs. Destroyed plugins and their class loaders are monitored. Prefer explicit cleanup, and use weak references only as a safety net.

## Registries
- Registry keys are stored as strings when an entry is created. Lookups accept any `CharSequence` that is equal to its `String` form (`String`, `NamespacedKey`, `CharKey`). That is the intended contract; don't "fix" lookups to call `toString()`.
- **Protocol registries (`Target.PROTOCOL`):**
  - Values also resolve by protocol ID.
  - The first entry registered with an ID claims it. Server-side overloads that mimic a base type on the client may share the ID, but never take it over.
  - Removing the claiming entry releases the ID without handing it to another entry.
  - A value's ID must not change while it is registered.
  - Use `getByIDSafe` when reading protocol data, so unknown IDs throw a `ProtocolException`.
- **Client and server identity:** values have a server key and a `clientKey`. Codecs use `context.clientSide` to decide which key to write, so overloads keep their identity on the server and appear as the base type on the client.

## Robustness rules
- **Futures always complete,** including on errors, duplicates, aborts and shutdown. A hung caller is treated as a bug.
- **Validate untrusted input** (client packets, plugin metadata, repository meta files) and fail with the domain exception, not with an NPE or IOOBE far away.
- **Don't overwrite resources that are in use,** such as the jar of a loaded plugin. Give each load its own location.
- **Explicit state over inferred state:** enums such as `PluginState`, and flags guarded by the object's monitor (such as "unloading", which rejects new locks).
- **Respect read-only:** a `readonly` repository rejects every write.
- **Keep shared mutable data consistent:** shared cached instances are updated while holding the instance's monitor, and their fields are volatile.

## Data repository
- Local repositories store entries in namespaces. Meta data (JSON with MD5 checksums) lives in the repository's `.datarepo` directory.
- Paths are resolved through `FileUtils.ensureSecurePath`/`getSecurePath` and must never escape the repository.
- Namespace paths must not overlap.
- The total checksum of an entry is computed over its files sorted by relative path.
- The cache repository copies entries in and expires them a fixed time after they were cached or last updated (`de.atlasmc.datarepository.cache.maxAge`, in minutes).

## Scheduler and threads
- Sync tasks run on the main tick. Async tasks run on virtual threads, limited by a semaphore (`de.atlasmc.scheduler.maxParallelAsyncTasks`).
- The sync and async tick counters are separate. Missed periods are skipped, not run in a burst. A repeating async task doesn't overlap itself, and a skip is logged once per overrun.
- `ThreadWatchdog` watches ticking threads, with a 60 s limit. Don't run long I/O on a watched thread; hand it to the scheduler.

## Evolution
- Before 1.0, minor versions may break APIs, but existing network types are kept for a few versions.
- Public API names are only renamed on purpose, never in passing.
- When behaviour is by design, document the contract in the API Javadoc. Don't add defensive code that contradicts it.
