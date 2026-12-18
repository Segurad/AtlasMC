---
name: java
description: Java code conventions of the Atlas (atlas-mc) codebase. Use whenever writing, editing or reviewing Java code in this repository, so new code reads like the surrounding code.
---

# Java conventions in Atlas

These conventions were observed in the codebase and confirmed while working with the maintainer.
Match the surrounding file first. Use this list where the file gives no example.

## Language level and syntax
- Java 25. Use modern features where they fit:
  - records
  - pattern matching (`if (x instanceof Foo foo)`)
  - switch expressions and multi-label cases (`case A, B ->`)
  - `var` for obvious local types
  - unnamed lambda parameters (`(_) -> ...`, `(_, e) -> ...`)
- Indent with tabs. Braces follow K&R style.
- A single-statement `if`/`for` body is usually written without braces on the next line.
- Comments explain *why*, mostly as short trailing `// ...` comments.
- Javadoc is short:
  - "Returns whether or not …"
  - "@return x or null if …"
  - `<br>` for line breaks
  - `{@link ...}` for references

## Class layout idioms
- Constants that hold a built object put the type on one line and the name on the next, with the builder chain indented below:
  ```java
  @NotNull
  public static final StreamCodec<RecipeDisplay>
  STREAM_CODEC = StreamCodec.builder(RecipeDisplay.class)
  				.enumVarIntConstructor(...)
  				.build();
  ```
  Several related constants share one declaration (`public static final RegistryValueKey<X> A = ..., B = ...;`).
- Interface constants and methods keep explicit `public static final` / `public static` modifiers as in the existing files.
- API interfaces provide `default` methods for boilerplate that only returns a constant (`getNBTCodec()`, `getStreamCodec()`).
- `clone()` overrides are covariant (`CoreDamageComponent clone()`), and `OpenCloneable` is used where clone must be public on an interface.
- Constructors only for internal use (codec construction) are `private` with a `// for internal use` comment.
- Enum constructors are `private`; names are interned (`name().toLowerCase().intern()`) or validated with `requireNonNull`.
- `equals`/`hashCode` follow the Eclipse-generated style (`final int prime = 31;`).
- `final` locals are common in long handler lambdas to mark values that must not be reassigned.
- Packets are data carriers with public fields; other classes use private fields with getters and setters.

## Line endings
- Most files use CRLF, some use LF. Keep the existing line endings of each file.
- New files should use the line ending of their neighbors.
- Plain `sed -i` on Windows/Git Bash has converted files to LF before. Prefer the Edit tool, or a Python edit that normalizes to `\n` and restores `\r\n` when the file used CRLF.
- Verify with `python -c "d=open(p,'rb').read(); print(d.count(b'\r\n'), d.count(b'\n'))"`.

## Null handling and validation
- Use the annotations from `de.atlasmc.util.annotation`:
  - `@NotNull` and `@Nullable`
  - `@ThreadSafe`
  - `@InternalAPI`: the method may only be called by the system it was made for.
  - `@UnsafeAPI`: copy-free performance access that can cause desyncs if misused.
- Validate parameters with `Objects.requireNonNull(value, "name")`.
- Throw `IllegalArgumentException` for invalid arguments and `IllegalStateException` for a wrong lifecycle state.
- Structure code so null analysis can follow it. For example, branch on the variable that is used afterwards (`if (format == null) {...}`) rather than on a correlated one.

## API / core split and facades
- Interfaces live in `atlas-common-api` (`de.atlasmc.*`). Implementations live in `atlas-common-core` (`de.atlasmc.core.*`) and are named `Core<Interface>`, for example `CoreLogHandler implements LogHandler`.
- Services are reached through static facades: `Logging`, `Caching`, `Registries`, `ChatUtil`, `ResourceLeaks`, `Atlas`.
- A facade has an `@InternalAPI static init(handler)`:
  - It throws `IllegalArgumentException` for a null handler.
  - It throws `IllegalStateException` if already initialized, with a double check inside `synchronized (Facade.class)`.
- `atlas-node-bootstrap` `Main` wires the core implementations into the facades.
- Optional subsystems can make their facade calls no-ops until initialized (`ResourceLeaks`). Don't do this for required ones.
- **Data formats:** read and write configurations through the configuration API (`de.atlasmc.util.configuration`, `ConfigurationSection`), not with SnakeYAML directly. Use Gson for streaming JSON. Jackson is only there for Log4j's configuration in `atlas-common-core`; don't use it in code.
- Don't introduce a new type for purely internal use when an existing one fits. For example, use `de.atlasmc.util.Pair` as a composite map key instead of a key record.
- Fix typos in new names before they reach a release. Renaming public API later breaks plugins, so it's only done on purpose, and pre-1.0. For larger renames of public API, ask the contributor to do the rename themselves in Eclipse. Only if they tell you to do it, use `eclipse_rename` with a dry run first (see the `atlas-review` skill). Never rename by text replacement. Afterwards, fix strings and docs by hand.

## Exceptions
- Use the domain runtime exceptions: `PluginException`, `RepositoryException`, `SchedulerException`, `ConfigurationException`, `NBTException`. Protocol reads throw `ProtocolException`.
- Wrap checked exceptions with a message that includes the subject, for example `"Error while loading plugin: " + prototype`.
- Restore the interrupt flag when catching `InterruptedException` and not rethrowing it.

## Futures (`de.atlasmc.util.concurrent.future`)
- Atlas has its own futures: `Future`, `CompletableFuture`, `CompleteFuture` and `CumulativeFuture`.
  - `complete(value)` and `complete(null, cause)` complete a future.
  - `CompleteFuture.of(x)`, `CompleteFuture.getNullFuture()`, `CompleteFuture.getBooleanFuture(b)` and `new CompleteFuture<>(throwable)` create already completed ones.
- Completing a future twice throws. Guard with `if (!future.isDone())`.
- `setListener` fires immediately if the future is already done.
- Never leave a future uncompleted:
  - Every early return, exception path, duplicate key and shutdown must complete it.
  - Use `computeIfAbsent` when building keyed future maps.
  - Use a `failPending(cause)`/`abort(cause)` sweep at the end of a task.
- Methods that return a `Future` should catch `RuntimeException` and return a failed future, not throw.

## Concurrency
- Prefer `ConcurrentHashMap` (`newKeySet()`), `CopyOnWriteArrayList`, `ConcurrentLinkedList` (atlas util) and atomics.
- Call `lock.lock()` before `try { ... } finally { lock.unlock(); }`, never inside the `try`.
- Use double-checked creation under a lock for registries and caches.
- For caches of shared instances, use a `putIfAbsent`/`replace` loop so concurrent loaders end up sharing one instance.
- Use weak references with a `ReferenceQueue` for caches and lookups that must not keep objects alive, for example loggers, class loaders, plugin locks and cache holders. Poll the queue to remove stale entries. Call `ref.clear()` on references you remove yourself, so they are not enqueued.
- Daemon threads:
  - Use platform threads named `Atlas-<Name>-Daemon` with `setDaemon(true)`.
  - Use virtual threads only for many short or blocking tasks, such as scheduler async tasks.
  - Ticking, watchdog and plugin-code-running threads stay platform threads.
- Stop worker threads with a sentinel task or by interrupting only an idle thread. Don't interrupt arbitrary plugin code.
- Don't start threads in constructors in new code. Some existing code still does.

## Logging
- Get loggers with `Logging.getLogger(name, group)`. The group is the log4j logger (`Atlas`, `Plugin`, `Socket`, `Server`, `Atlas-Master`). Loggers are cached per group and name.
- Use `{}` placeholders: `log.debug("Plugin loaded: {}", prototype)`. Use `log.error(msg, cause)` for errors.
- `log.sendToConsole(true)` routes a logger to the console through `CoreAtlasConsoleFilter`.

## Configuration through system properties
- Read properties in `static final` fields:
  - Naming: `de.atlasmc.<area>.<name>`, or `atlas.<name>` for bootstrap and config.
  - Use `Integer.getInteger`/`Long.getLong`/`Boolean.getBoolean`, or `NumberConversion`.
  - Clamp invalid values (`Math.max(0, ...)`).
- Choose units that are easy for admins, such as minutes or seconds, and convert internally.
- Document every property in `docs/admin/properties.md` (name, type, description, default).

## Tests
- JUnit 5 (Jupiter, `org.junit.jupiter.api.Assertions`), declared once in the root `pom.xml`.
- Tests live in `src/test/java` under a `test` package (`de.atlasmc.test.*`, `de.atlasmc.node.test.*`, `de.atlasmc.core.node.test.*`).
- Shared helpers are in the `atlas-test` module: `AtlasTest` (JSON test resources, `RANDOM_TEST_STRING`), `ReflectionUtil.getClassesInPacket` (iterates the classes of a package) and `PacketIOUtils`.
- Vanilla reference data is in the root `testresources/` and copied into the test classpath by `maven-resources-plugin` in the module poms.
- Many tests are consistency checks over whole packages (packet IDs, static `getHandlerList`, metadata fields, registry enums). Collect failures with `Assertions.assertAll` so one run reports every inconsistency.
- `ReflectionUtil.getClassesInPacket` fails when a package doesn't exist, and it only finds packages in the module's own `target/classes`, not inside jars. It loads classes without initializing them, because static initializers can need facades such as `Registries` that tests don't set up. Invoking a static method initializes the class, so tests that call one need those facades. When packages are moved, update the package strings in these tests (`de.atlasmc.node.*` for node API, `de.atlasmc.core.node.*` for node core).
## Verifying changes
- See the `atlas-review` skill for how to compile changed modules with `javac` without a full Maven build.
- State what was compiled or run, and what was not.
