package de.atlasmc.core.datarepository;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.Objects;
import java.util.UUID;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;

import de.atlasmc.Atlas;
import de.atlasmc.NamespacedKey;
import de.atlasmc.datarepository.CacheRepository;
import de.atlasmc.datarepository.RepositoryEntry;
import de.atlasmc.datarepository.RepositoryException;
import de.atlasmc.scheduler.Scheduler;
import de.atlasmc.util.FileUtils;

/**
 * Local repository that stores copies of entries of other repositories.
 * Each namespace of a cached entry is stored in a directory with the namespaces name.
 */
public class CoreCacheRepository extends CoreAbstractLocalRepository implements CacheRepository {

	/**
	 * Max time in milliseconds since an entry was cached or last updated before it is expired or -1 if entries do not expire.
	 * Configured in minutes.
	 */
	private static final long MAX_AGE;

	static {
		long maxAgeMinutes = Long.getLong("de.atlasmc.datarepository.cache.maxAge", TimeUnit.DAYS.toMinutes(7));
		MAX_AGE = maxAgeMinutes < 0 ? -1 : TimeUnit.MINUTES.toMillis(maxAgeMinutes);
	}
	/**
	 * Whether or not a clean up of expired entries is running
	 */
	private final AtomicBoolean clearing = new AtomicBoolean();
	
	private static final UUID CACHE_UUID = UUID.nameUUIDFromBytes("atlas:datarepository/cache".getBytes(StandardCharsets.UTF_8));

	public CoreCacheRepository(File dir) {
		super("cache", CACHE_UUID, dir, false);
	}

	@Override
	public boolean remove(RepositoryEntry entry) throws IOException {
		Objects.requireNonNull(entry, "entry");
		return remove(entry.getNamespacedKey());
	}

	@Override
	public synchronized boolean remove(NamespacedKey key) throws IOException {
		Objects.requireNonNull(key, "key");
		CoreLocalNamespace namespace = namespaces.get(key.namespace());
		if (namespace == null)
			return false;
		return namespace.delete(key.key()); // also evicts the entry
	}

	@Override
	public synchronized void clear() throws IOException {
		for (CoreLocalNamespace namespace : namespaces.values()) {
			for (String key : namespace.getEntryKeys())
				namespace.delete(key);
		}
		entryCache.clear();
	}

	@Override
	public synchronized RepositoryEntry add(RepositoryEntry entry) {
		Objects.requireNonNull(entry, "entry");
		if (entry.getRepository() == this)
			return entry; // already cached
		final NamespacedKey key = entry.getNamespacedKey();
		final String root = entry.getRoot();
		if (!namespaces.containsKey(key.namespace()))
			registerNamespace(key.namespace(), key.namespace());
		final CoreLocalNamespace namespace = namespaces.get(key.namespace());
		try {
			remove(key); // replace present entry
			File namespaceDir = namespace.getPath().toFile();
			entry.copyTo(namespaceDir, true);
			if (entry.isDirectory()) // ensure root exists for empty directories
				FileUtils.ensureDir(FileUtils.ensureSecurePath(namespace.getPath(), root));
		} catch (IOException e) {
			throw new RepositoryException("Failed to copy entry to cache: " + key, e);
		}
		return namespace.track(key.key(), root);
	}

	@Override
	public synchronized void clearExpired() throws IOException {
		if (MAX_AGE < 0)
			return;
		final long now = System.currentTimeMillis();
		for (CoreLocalNamespace namespace : namespaces.values()) {
			for (String key : namespace.getEntryKeys()) {
				File meta = namespace.getEntryMetaFile(key);
				if (now - meta.lastModified() <= MAX_AGE)
					continue;
				namespace.delete(key); // also evicts the entry
			}
		}
	}

	@Override
	public void cleanUp() {
		super.cleanUp();
		if (MAX_AGE < 0 || !clearing.compareAndSet(false, true))
			return; // disabled or previous run still active
		// file deletion may take a while so it is not run on the watched cache thread
		Scheduler scheduler = Atlas.getScheduler();
		if (scheduler == null || scheduler.isDead()) {
			runClearExpired();
		} else {
			scheduler.runAsyncTask(Atlas.getSystem(), this::runClearExpired);
		}
	}
	
	private void runClearExpired() {
		try {
			clearExpired();
		} catch (IOException | RuntimeException e) {
			Atlas.getLogger().error("Error while clearing expired cache entries!", e);
		} finally {
			clearing.set(false);
		}
	}

}
