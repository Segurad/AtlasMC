
# Properties

[Doc](../index.md) > [Administration](../index.md#administration) > [Properties](#properties)

---

To configure some behavior of Atlas you can use the following properties.

| Property Name                                         | Value   | Description                                                                             | Default |
|-------------------------------------------------------|---------|-----------------------------------------------------------------------------------------|---------|
| de.atlasmc.map.colorCache                             | String  | Cache used to convert RGB colors to map colors (images to maps): `none`, `quantized` or `full`. Invalid values use the default. See [Map color cache](#map-color-cache) | quantized |
| de.atlasmc.map.colorCacheGenerate                     | boolean | Whether or not a missing, outdated or corrupt map color cache file is written after the cache was built at runtime. See [Map color cache](#map-color-cache) | true |
| de.atlasmc.util.map.key.literalCacheSize              | int     | Defines the initial capacity of the CharKey literal cache                               | 512     |
| de.atlasmc.cache.defaultCleanupInterval              | int     | Time in ticks until a CacheHolder will be cleared                                       | 6000    |
| de.atlasmc.cache.defaultTTL                           | int     | Time in ticks until a Cache Entry will expire                                           | 6000    |
| de.atlasmc.chat.defaultLegacyPrefix                   | char    | Character used to identify chat format codes in legacy format                           | §       |
| atlas.config.override                                 | boolean | Whether or not all configuration should be overwritten                                  | false   |
| atlas.config.permission.reload                        | boolean | Whether or not all permission groups should be recreated                                | false   |
| atlas.keystore.file                                   | String  | Key store file used for secrets, relative to the work directory                         | secrets.jks |
| atlas.keystore.password                               | String  | Password of the key store used for secrets. Should be changed for production use        | atlas-secrets |
| de.atlasmc.namespacedkey.literalCacheSize             | int     | Defines the initial capacity of the NamespacedKey literal cache                         | 512     |
| de.atlasmc.util.sql.defaultConnectionPoolFetchTimeout | long    | Defines the default fetch timeout for a connection of a connection pool in milliseconds | 500     |
| de.atlasmc.datarepository.cache.maxAge                | long    | Time in minutes after an entry was cached or last updated until it expires from the cache repository (negative to never expire) | 10080 (7 days) |
| de.atlasmc.scheduler.maxParallelAsyncTasks            | int     | Max number of async scheduler tasks executed in parallel (0 for no limit)               | 10      |
| de.atlasmc.monitoring.leak.timeout                    | long    | Time in seconds a monitored resource (e.g. a destroyed plugin or its class loader) may remain reachable before it is reported as possible leak | 300 |
| de.atlasmc.monitoring.leak.minGCRuns                  | int     | Min number of garbage collections since monitoring before a resource is reported as possible leak | 3 |
| de.atlasmc.monitoring.leak.forceGC                    | boolean | Whether or not a garbage collection is requested before reporting a possible leak. Intended for debugging only, has no effect with -XX:+DisableExplicitGC | false |

## Map color cache

Maps can only show a fixed set of colors. When an image is converted to a map, every pixel is replaced by the nearest map color. `de.atlasmc.map.colorCache` selects how that lookup is done:

| Mode        | Memory  | Build time (first use, no cache file) | Result |
|-------------|---------|----------------------------------------|--------|
| `none`      | none    | none                                   | Exact. Searches all colors for every pixel, which takes a few milliseconds per 128×128 map. |
| `quantized` | 256 KiB | a few milliseconds                     | Uses 6 of 8 bits per channel. About 5% of colors get a neighbouring map color that is on average 1 RGB unit further away than the exact one (the nearest map color itself is on average 36 units away), which is not visible in practice. Fits into the CPU cache. |
| `full`      | 16 MiB  | several seconds                        | Exact, one entry per RGB color. The memory stays allocated for the lifetime of the server. |

After the cache is built, the lookup speed of `quantized` and `full` is about the same. The cache is created on the first image conversion, not at startup. If a cache file exists, it is loaded instead of built. Plugins can call `MapColor.initCache()` (for example asynchronously during startup) to move this delay out of the first conversion, and `MapColor.isCacheInitialized()` to check whether it is done.

### Generating the cache files

The cache files are read from `<work directory>/cache/map/`:

- `map_color_cache_quantized.bin` for `quantized`
- `map_color_cache_full.bin` for `full`

They are optional and only save the build time. Building the `full` cache at runtime logs a warning, because it blocks the converting thread for several seconds.

By default (`de.atlasmc.map.colorCacheGenerate=true`) the file of the selected mode is written to the directory above after the cache was built on the first image conversion, so only the first start pays the build time. Set it to `false` if the work directory is read-only or the files should only be created by hand.

To generate the files without starting the server, for example to ship them with a server image, run `MapColor` from the Atlas jar in the work directory:

```
java -cp atlas.jar de.atlasmc.node.map.MapColor [quantized|full|all] [output directory]
```

- The mode defaults to `all`.
- The output directory defaults to `<atlas.workDir>/cache/map`, or `./cache/map` if `atlas.workDir` is not set. Use `-Datlas.workDir=<path>` to target another work directory.

Each file stores a hash of the map color table. A file from an Atlas version with a different color table, or a damaged file, is ignored with a warning and the cache is built in memory instead. An error is logged if the file can not be read. With the default `de.atlasmc.map.colorCacheGenerate=true` such a file is replaced automatically. Otherwise regenerate the files after updating Atlas to avoid the build time.
