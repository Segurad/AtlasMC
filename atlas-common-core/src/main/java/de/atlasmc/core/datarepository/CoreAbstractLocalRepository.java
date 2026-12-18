package de.atlasmc.core.datarepository;
import java.io.File;
import java.io.IOException;
import java.lang.ref.ReferenceQueue;
import java.lang.ref.WeakReference;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

import de.atlasmc.Atlas;
import de.atlasmc.NamespacedKey;
import de.atlasmc.cache.CacheHolder;
import de.atlasmc.cache.Caching;
import de.atlasmc.datarepository.EntryFile;
import de.atlasmc.datarepository.LocalRepository;
import de.atlasmc.datarepository.RepositoryEntry;
import de.atlasmc.datarepository.RepositoryEntryUpdate;
import de.atlasmc.datarepository.RepositoryException;
import de.atlasmc.datarepository.RepositoryNamespace;
import de.atlasmc.util.FileUtils;
import de.atlasmc.util.concurrent.future.CompleteFuture;
import de.atlasmc.util.concurrent.future.Future;
import de.atlasmc.util.configuration.ConfigurationSection;
import de.atlasmc.util.configuration.file.YamlConfiguration;
import de.atlasmc.util.configuration.file.YamlConfigurationFactory;

public abstract class CoreAbstractLocalRepository extends CoreAbstractRepository implements LocalRepository, CacheHolder {
	
	protected final File metaDir;
	private final File namespaceFile;
	protected final Path dirPath; 
	protected final Map<String, CoreLocalNamespace> namespaces;
	protected final Map<NamespacedKey, CachedEntry> entryCache;
	private final ReferenceQueue<Object> refQueue = new ReferenceQueue<Object>();
	
	private YamlConfiguration namespacesConfig;
	
	public CoreAbstractLocalRepository(String name, UUID uuid, File dir, boolean readonly) {
		super(name, uuid, readonly);
		Objects.requireNonNull(dir, "dir");
		FileUtils.ensureDir(dir);
		// normalize for secure path checks
		this.dirPath = dir.toPath().toAbsolutePath().normalize();
		this.namespaces = new ConcurrentHashMap<>();
		this.entryCache = new ConcurrentHashMap<>();
		// init meta dir
		this.metaDir = dirPath.resolve(".datarepo").toFile();
		this.namespaceFile = new  File(metaDir, "namespaces.yml");
		init();
		Caching.register(this);
	}

	private synchronized void init() {
		// create meta dir
		FileUtils.ensureDir(metaDir);
		// load existing namespaces
		if (namespaceFile.exists()) {
			try {
				namespacesConfig = YamlConfigurationFactory.INSTANCE.load(namespaceFile);
			} catch (IOException e) {
				throw new IllegalStateException("Error while loading namespaces.yml", e);
			}
			for (String key : namespacesConfig.getKeys()) {
				registerNamespace(key, namespacesConfig.getString(key), false);
			}
		} else {
			namespacesConfig = new YamlConfiguration();
		}
	}

	@Override
	public boolean registerNamespace(String namespace, String path) {
		return registerNamespace(namespace, path, true);
	}

	/**
	 * Registers a namespace for this repository.
	 * @param namespace
	 * @param path
	 * @param write true if register new namespace. false if loading existing namespace
	 */
	private synchronized boolean registerNamespace(String namespace, String path, boolean write) {
		Objects.requireNonNull(namespace, "namespace");
		Objects.requireNonNull(path, "path");
		if (!NamespacedKey.NAMESPACE_PATTERN.matcher(namespace).matches())
			throw new IllegalArgumentException("Invalid namespace: " + namespace);
		if (namespaces.containsKey(namespace))
			return false;
		if (write)
			ensureWritable();
		Path namespacePath = FileUtils.getSecurePath(dirPath, path);
		if (namespacePath == null)
			throw new IllegalArgumentException("Path can not access files outside of this repository: " + namespace);
		Path metaPath = metaDir.toPath();
		if (namespacePath.startsWith(metaPath) || metaPath.startsWith(namespacePath))
			throw new IllegalArgumentException("Path can not access the meta directory of this repository: " + namespace);
		for (CoreLocalNamespace present : namespaces.values()) {
			Path presentPath = present.getPath();
			if (!namespacePath.startsWith(presentPath) && !presentPath.startsWith(namespacePath))
				continue;
			String msg = "Path of namespace: " + namespace + " overlaps with namespace: " + present.getNamespace();
			if (write)
				throw new IllegalArgumentException(msg);
			// keep loading existing namespaces to not lose access to their entries
			Atlas.getLogger().warn(msg + " in repository: " + this + ", entries may be visible in both namespaces");
		}
		Path namespaceMetaDir = FileUtils.ensureSecurePath(metaPath, path);
		FileUtils.ensureDir(namespacePath);
		FileUtils.ensureDir(namespaceMetaDir);
		namespaces.put(namespace, new CoreLocalNamespace(this, namespace, namespacePath, namespaceMetaDir));
		// persist new namespace in meta dir
		if (write) {
			namespacesConfig.set(namespace, path);
			try {
				namespacesConfig.save(namespaceFile);
			} catch (IOException e) {
				throw new IllegalStateException("Error while writing namespaces.yml", e);
			}
		}
		return true;
	}

	@SuppressWarnings("unchecked")
	@Override
	public Collection<RepositoryNamespace> getNamespaces() {
		Collection<?> namespaces = this.namespaces.values();
		return (Collection<RepositoryNamespace>) namespaces;
	}

	@Override
	public RepositoryNamespace getNamespace(String key) {
		return namespaces.get(key);
	}

	@Override
	public RepositoryNamespace getNamespace(NamespacedKey key) {
		return namespaces.get(key.namespace());
	}

	@Override
	public Future<RepositoryEntry> getEntry(NamespacedKey key) {
		Objects.requireNonNull(key, "key");
		CoreRepositoryEntry entry = getCachedEntry(key);
		if (entry != null)
			return CompleteFuture.of(entry);
		try {
			entry = loadEntry(key);
		} catch (IOException | RuntimeException e) {
			return new CompleteFuture<>(e);
		}
		if (entry == null)
			return CompleteFuture.getNullFuture();
		return CompleteFuture.of(cacheEntry(key, entry));
	}

	@Override
	public RepositoryEntry getLocalEntry(NamespacedKey key) {
		Objects.requireNonNull(key, "key");
		CoreRepositoryEntry entry = getCachedEntry(key);
		if (entry != null)
			return entry;
		try {
			entry = loadEntry(key);
		} catch (IOException e) {
			throw new RepositoryException("Error while loading entry: " + key, e);
		}
		if (entry == null)
			return null;
		return cacheEntry(key, entry);
	}

	protected CoreRepositoryEntry loadEntry(NamespacedKey key) throws IOException {
		CoreLocalNamespace namespace = namespaces.get(key.namespace());
		if (namespace == null)
			return null;
		ConfigurationSection rawEntry = namespace.loadEntry(key);
		if (rawEntry == null)
			return null;
		return createEntry(key, rawEntry);
	}

	protected CoreRepositoryEntry getCachedEntry(NamespacedKey key) {
		CachedEntry ref = entryCache.get(key);
		if (ref != null) {
			CoreRepositoryEntry entry = ref.get();
			if (entry != null)
				return entry;
			entryCache.remove(key, ref);
		}
		return null;
	}

	/**
	 * Caches the given loaded entry. If another thread cached the same entry concurrently the present entry is returned,
	 * so all callers share one instance per key.
	 * @param key of the entry
	 * @param entry loaded entry
	 * @return the cached entry
	 */
	private CoreRepositoryEntry cacheEntry(NamespacedKey key, CoreRepositoryEntry entry) {
		CachedEntry ref = new CachedEntry(entry, refQueue, key);
		while (true) {
			CachedEntry present = entryCache.putIfAbsent(key, ref);
			if (present == null)
				return entry;
			CoreRepositoryEntry presentEntry = present.get();
			if (presentEntry != null) {
				ref.clear(); // not cached no need to enqueue
				return presentEntry;
			}
			if (entryCache.replace(key, present, ref))
				return entry;
		}
	}
	
	/**
	 * Throws a exception if this repository is read only
	 * @throws RepositoryException if read only
	 */
	protected void ensureWritable() {
		if (readonly)
			throw new RepositoryException("Repository is read only: " + this);
	}
	
	/**
	 * Removes the entry with the given key from the entry cache
	 * @param key of the entry
	 */
	protected void evictEntry(NamespacedKey key) {
		CachedEntry ref = entryCache.remove(key);
		if (ref != null)
			ref.clear();
	}

	protected CoreRepositoryEntry createEntry(NamespacedKey key, ConfigurationSection config) {
		return new CoreRepositoryEntry(this, key, config);
	}
	
	@Override
	protected boolean copyEntry(CoreRepositoryEntry entry, File destination, boolean override) throws IOException {
		FileUtils.ensureDir(destination);
		CoreLocalNamespace namespace = namespaces.get(entry.getNamespacedKey().namespace());
		if (namespace == null)
			throw new IllegalArgumentException("Repository does not support the given namespace: " + entry.getNamespacedKey().namespace());
		Path nsPath = namespace.getPath();
		Path destPath = destination.toPath();
		if (!override) { // copy nothing if any file is present
			for (EntryFile file : entry.getFiles()) {
				if (Files.exists(FileUtils.ensureSecurePath(destPath, file.file())))
					return false;
			}
		}
		for (EntryFile file : entry.getFiles()) {
			String filePath = file.file();
			Path srcPath = FileUtils.ensureSecurePath(nsPath, filePath);
			Path path = FileUtils.ensureSecurePath(destPath, filePath);
			FileUtils.ensureDir(path.getParent());
			if (override) {
				Files.copy(srcPath, path, StandardCopyOption.COPY_ATTRIBUTES, StandardCopyOption.REPLACE_EXISTING);
			} else {
				Files.copy(srcPath, path, StandardCopyOption.COPY_ATTRIBUTES);
			}
		}
		return true;
	}

	@Override
	protected Future<Boolean> delete(CoreRepositoryEntry entry) {
		CoreLocalNamespace ns = namespaces.get(entry.getNamespacedKey().namespace());
		if (ns == null)
			return CompleteFuture.of(false);
		try {
			if (ns.delete(entry.getNamespacedKey().key())) // also evicts the entry
				return CompleteFuture.of(true);
		} catch (IOException | RuntimeException e) {
			return new CompleteFuture<>(e);
		}
		return CompleteFuture.of(false);
	}

	@Override
	protected boolean isTouched(CoreRepositoryEntry entry, boolean shallow) throws IOException {
		CoreLocalNamespace ns = namespaces.get(entry.getNamespacedKey().namespace());
		if (ns == null)
			return false;
		return ns.isTouched(entry, shallow);
	}

	@Override
	protected Future<RepositoryEntryUpdate> update(CoreRepositoryEntry entry) {
		CoreLocalNamespace ns = namespaces.get(entry.getNamespacedKey().namespace());
		if (ns == null)
			return CompleteFuture.getNullFuture();
		return ns.update(entry, true);
	}
	
	@Override
	public void cleanUp() {
		CachedEntry ref = null;
		while ((ref = (CachedEntry) refQueue.poll()) != null) {
			entryCache.remove(ref.key, ref);
		}
	}
	
	@Override
	public Collection<RepositoryEntryUpdate> update() {
		ensureWritable();
		ArrayList<RepositoryEntryUpdate> changes = new ArrayList<>();
		for (CoreLocalNamespace ns : namespaces.values()) {
			try {
				changes.addAll(ns.internalUpdate());
			} catch(IOException e) {
				Atlas.getLogger().error("Error while updating repository namespace: " + toString() + ":" + ns.getNamespace(), e);
			}
		}
		return changes;
	}
	
	@Override
	public synchronized Future<Boolean> delete() {
		try {
			ensureWritable();
			for (CoreLocalNamespace namespace : namespaces.values())
				namespace.internalDelete();
			FileUtils.deleteDir(metaDir);
			entryCache.clear();
			namespaces.clear();
			namespacesConfig = new YamlConfiguration();
			Caching.unregister(this);
		} catch(IOException | RuntimeException e) {
			return new CompleteFuture<>(e);
		}
		return CompleteFuture.of(true);
	}

	protected synchronized void removeNamespace(CoreLocalNamespace namespace) throws IOException {
		ensureWritable();
		namespaces.remove(namespace.getNamespace());
		entryCache.keySet().removeIf((key) -> key.namespace().equals(namespace.getNamespace()));
		namespacesConfig.remove(namespace.getNamespace());
		namespacesConfig.save(namespaceFile);
	}
	
	private static class CachedEntry extends WeakReference<CoreRepositoryEntry> {

		private final NamespacedKey key;
		
		public CachedEntry(CoreRepositoryEntry referent, ReferenceQueue<? super CoreRepositoryEntry> q, NamespacedKey key) {
			super(referent, q);
			this.key = key;
		}
		
	}
	
}
