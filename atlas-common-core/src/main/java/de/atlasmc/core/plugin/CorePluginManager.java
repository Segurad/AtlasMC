package de.atlasmc.core.plugin;

import java.io.File;
import java.io.InputStream;
import java.lang.ref.ReferenceQueue;
import java.net.URL;
import java.util.AbstractCollection;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Function;

import de.atlasmc.Atlas;
import de.atlasmc.NamespacedKey;
import de.atlasmc.log.Log;
import de.atlasmc.plugin.Plugin;
import de.atlasmc.plugin.PluginConfiguration;
import de.atlasmc.plugin.PluginException;
import de.atlasmc.plugin.PluginHandle;
import de.atlasmc.plugin.PluginLoader;
import de.atlasmc.plugin.PluginManager;
import de.atlasmc.plugin.PluginState;
import de.atlasmc.plugin.PrototypePlugin;
import de.atlasmc.plugin.Version;
import de.atlasmc.util.annotation.NotNull;
import de.atlasmc.util.annotation.Nullable;
import de.atlasmc.util.concurrent.future.CompletableFuture;
import de.atlasmc.util.concurrent.future.CompleteFuture;
import de.atlasmc.util.concurrent.future.Future;
import de.atlasmc.util.iterator.UnboxingIterator;

public class CorePluginManager implements PluginManager {
	
	public static final Plugin SYSTEM = new AtlasSystemPlugin();
	
	final ReferenceQueue<Object> lockQueue;
	private final Log logger;
	private final Map<String, CoreRegisteredPlugin> plugins;
	@NotNull
	private final List<PluginLoader> loaders;
	@NotNull
	private final Set<NamespacedKey> features;
	@NotNull
	private final Values values;
	private final CorePluginManagerWorker worker;
	private final CorePluginLockMonitor lockMonitor;

	public CorePluginManager(Log logger) {
		this.logger = Objects.requireNonNull(logger, "logger");
		this.plugins = new ConcurrentHashMap<>();
		this.loaders = new CopyOnWriteArrayList<>();
		this.lockQueue = new ReferenceQueue<>();
		this.features = ConcurrentHashMap.newKeySet();
		this.values = new Values();
		this.lockMonitor = new CorePluginLockMonitor(lockQueue, logger);
		lockMonitor.start();
		this.worker = new CorePluginManagerWorker(logger);
		worker.start();
	}

	/**
	 * Stops the worker and lock monitor threads of this manager.
	 * Queued tasks will not be executed.
	 */
	public void shutdown() {
		worker.shutdown();
		lockMonitor.shutdown();
	}

	@Override
	public Future<Boolean> unloadPlugin(Plugin plugin, boolean force) {
		CoreRegisteredPlugin registered = getRegistered(plugin);
		if (registered == null)
			return CompleteFuture.getBooleanFuture(true);
		CompletableFuture<Boolean> future = new CompletableFuture<>();
		worker.queueTask(new CoreUnloadPluginTask(this, future, registered, force));
		return future;
	}
	
	@Override
	public Future<Plugin> loadPlugin(File file, Object lock) {
		if (!file.exists())
			throw new IllegalArgumentException("File does not exist: " + file.getPath());
		return internalLoadPlugins(List.of(file), lock, false).get(0);
	}
	
	@Override
	public Future<Plugin> loadRepoPlugin(NamespacedKey entry, Object lock) {
		Objects.requireNonNull(entry, "entry");
		List<Future<Plugin>> futures = internalLoadRepoPlugins(List.of(entry), lock);
		if (futures.isEmpty())
			return CompleteFuture.getNullFuture();
		return futures.get(0);
	}
	
	@Override
	public List<Future<Plugin>> loadPlugins(Collection<File> files, Object lock) {
		return internalLoadPlugins(files, lock, false);
	}
	
	@Override
	public List<Future<Plugin>> loadPlugins(File directory, Object lock) {
		if (!directory.isDirectory())
			throw new IllegalArgumentException("Directory does not exist: ".concat(directory.getPath()));
		File[] files = directory.listFiles();
		if (files == null)
			throw new IllegalArgumentException("Unable to list files of directory: " + directory.getPath());
		logger.debug("Loading plugins from directory: {}", directory.getPath());
		return internalLoadPlugins(List.of(files), lock, true);
	}
	
	@Override
	public List<Future<Plugin>> loadRepoPlugins(Collection<NamespacedKey> entries, Object lock) {
		if (entries == null)
			throw new IllegalArgumentException("Entries can not be null!");
		return internalLoadRepoPlugins(entries, lock);
	}
	
	/**
	 * Queues the given files for loading
	 * @param files to load
	 * @param pluginLock lock or null
	 * @param skipUnloadable if true files no loader can load are skipped, otherwise a failed future is returned for them
	 * @return futures in order of the given files (excluding skipped files)
	 */
	@NotNull
	private List<Future<Plugin>> internalLoadPlugins(Collection<File> files, Object pluginLock, boolean skipUnloadable) {
		List<Future<Plugin>> futures = new ArrayList<>(files.size());
		final Map<File, CompletableFuture<Plugin>> keyedFutures = new HashMap<>(files.size());
		for (File file : files) {
			boolean canLoad = false;
			for (var loader : loaders) {
				if (loader.canLoad(file)) {
					canLoad = true;
					break;
				}
			}
			if (!canLoad) {
				if (!skipUnloadable)
					futures.add(new CompleteFuture<>(new PluginException("No loader is able to load file: " + file.getPath())));
				continue;
			}
			CompletableFuture<Plugin> future = keyedFutures.computeIfAbsent(file, (_) -> new CompletableFuture<>());
			futures.add(future);
		}
		if (!keyedFutures.isEmpty())
			worker.queueTask(new CoreLoadPluginTask(this, keyedFutures, pluginLock));
		return futures;
	}
	
	@NotNull
	private List<Future<Plugin>> internalLoadRepoPlugins(Collection<NamespacedKey> entries, Object pluginLock) {
		List<Future<Plugin>> futures = new ArrayList<>(entries.size());
		final Map<NamespacedKey, CompletableFuture<Plugin>> keyedFutures = new HashMap<>(futures.size());
		for (NamespacedKey entry : entries) {
			CompletableFuture<Plugin> future = keyedFutures.computeIfAbsent(entry, (_) -> new CompletableFuture<>());
			futures.add(future);
		}
		worker.queueTask(new CoreLoadRepoPluginTask(this, keyedFutures, pluginLock));
		return futures;
	}
	
	void internalRegisterPlugin(CoreRegisteredPlugin plugin) {
		plugins.put(plugin.prototype.getName(), plugin);
	}
	
	/**
	 * Returns the file as PreparedPlugin or null if unable to load or already loaded
	 * @param file
	 * @return PreparedPlugin or null
	 */
	@Nullable
	PrototypePlugin preparePlugin(File file) {
		for (PluginLoader loader : loaders) {
			if (!loader.canLoad(file))
				continue;
			try {
				PrototypePlugin plugin = loader.preparePlugin(file);
				if (plugin == null) 
					continue;
				return plugin;
			} catch (Exception e) {
				logger.error("Error while preparing plugin: " + file.getPath(), e);
			}
		}
		return null;
	}

	@Override
	public Collection<Plugin> getPlugins() {
		return values;
	}
	
	@Override
	public int getPluginCount() {
		return plugins.size();
	}

	@Override
	public Plugin getPlugin(String name) {
		Objects.requireNonNull(name, "name");
		CoreRegisteredPlugin plugin = plugins.get(name);
		return plugin != null ? plugin.prototype.getPlugin() : null;
	}

	@Override
	public List<PluginLoader> getLoaders() {
		return List.copyOf(loaders);
	}

	@Override
	public synchronized boolean addLoader(PluginLoader loader) {
		if (loaders.contains(loader)) 
			return false;
		loaders.add(loader);
		return true;
	}

	@Override
	public boolean removeLoader(PluginLoader loader) {
		return loaders.remove(loader);
	}

	@Override
	public Set<NamespacedKey> getFeatures() {
		return features;
	}

	@Override
	public boolean hasFeature(NamespacedKey feature) {
		return features.contains(feature);
	}

	@Override
	public boolean addFeature(NamespacedKey feature) {
		return features.add(feature);
	}

	@Override
	public boolean removeFeature(NamespacedKey feature) {
		return features.remove(feature);
	}

	@Override
	public boolean lockPlugin(Plugin plugin, Object lock) {
		CoreRegisteredPlugin registered = getRegistered(plugin);
		if (registered == null)
			return false;
		Objects.requireNonNull(lock, "lock");
		return registered.lock(lock);
	}

	@Override
	public boolean unlockPlugin(Plugin plugin, Object lock) {
		CoreRegisteredPlugin registered = getRegistered(plugin);
		if (registered == null)
			return false;
		Objects.requireNonNull(lock, "lock");
		return registered.unlock(lock);
	}

	@Override
	public boolean isLocked(Plugin plugin) {
		Objects.requireNonNull(plugin, "plugin");
		CoreRegisteredPlugin registered = getRegistered(plugin);
		if (registered == null)
			return false;
		return registered.isLocked();
	}
	
	@Override
	public boolean isLocked(Plugin plugin, Object lock) {
		Objects.requireNonNull(plugin, "plugin");
		Objects.requireNonNull(lock, "lock");
		CoreRegisteredPlugin registered = getRegistered(plugin);
		if (registered == null)
			return false;
		return registered.isLocked(lock);
	}

	@Override
	public int clearLocks(Plugin plugin) {
		Objects.requireNonNull(plugin, "plugin");
		CoreRegisteredPlugin registered = getRegistered(plugin);
		if (registered == null)
			return 0;
		return registered.clearLocks();
	}

	@Override
	public int lockCount(Plugin plugin) {
		Objects.requireNonNull(plugin, "plugin");
		CoreRegisteredPlugin registered = getRegistered(plugin);
		if (registered == null)
			return 0;
		return registered.lockCount();
	}
	
	@Override
	public boolean isKeepLoaded(Plugin plugin) {
		CoreRegisteredPlugin pl = getRegistered(plugin);
		return pl != null ? pl.isKeepLoaded() : false;
	}
	
	@Override
	public void setKeepLoaded(Plugin plugin, boolean keepLoaded) {
		CoreRegisteredPlugin pl = getRegistered(plugin);
		if (pl == null)
			return;
		pl.setKeepLoaded(keepLoaded);
	}

	/**
	 * Returns the registration of the given plugin instance
	 * @param plugin to get
	 * @return registration or null if this instance is not registered
	 */
	@Nullable
	private CoreRegisteredPlugin getRegistered(Plugin plugin) {
		Objects.requireNonNull(plugin, "plugin");
		CoreRegisteredPlugin registered = plugins.get(plugin.getName());
		if (registered == null || registered.prototype.getPlugin() != plugin)
			return null; // not registered or a stale instance of a previous load
		return registered;
	}
	
	/**
	 * Returns all registered plugins
	 * @return registered plugins
	 */
	Collection<CoreRegisteredPlugin> getRegisteredPlugins() {
		return plugins.values();
	}

	Log getLogger() {
		return logger;		
	}
	
	@Nullable
	CoreRegisteredPlugin getRegisteredPlugin(File file) {
		for (var plugin : plugins.values()) {
			if (plugin.prototype.getFile().equals(file))
				return plugin;
		}
		return null;
	}
	
	@Nullable
	CoreRegisteredPlugin getRegisteredPlugin(String name) {
		return plugins.get(name);
	}
	
	void removePlugin(CoreRegisteredPlugin plugin) {
		plugins.remove(plugin.prototype.getName(), plugin);
	}

	void tryUnloadPlugin(CoreRegisteredPlugin plugin) {
		if (plugins.get(plugin.prototype.getName()) != plugin)
			return;
		worker.queueTask(new CoreUnloadPluginTask(this, new CompletableFuture<>(), plugin, false));
	}
	
	private static class AtlasSystemPlugin implements Plugin {

		@NotNull
		private final Version version = new Version("v0.0.0-dev");
		
		@Override
		public void load() {
			// not required
		}

		@Override
		public void enable() {
			// not required
		}

		@Override
		public void disable() {
			// not required
		}

		@Override
		public void unload() {
			// not required
		}

		@Override
		public void reload() {
			// not required
		}

		@Override
		public void loadConfiguration(PluginConfiguration config) {
			// not required
		}

		@Override
		public void unloadConfiguration(NamespacedKey config) {
			// not required
		}

		@Override
		public void reloadConfiguration(NamespacedKey config) {
			// not required
		}

		@Override
		public void reloadConfigurations() {
			// not required
		}

		@Override
		public Version getVersion() {
			return version;
		}

		@Override
		public List<String> getAuthor() {
			return List.of();
		}

		@Override
		public String getName() {
			return "Atlas-System";
		}

		@Override
		public String getDescription() {
			return "Atlas system internals";
		}

		@Override
		public void destroy() {
			// not required
		}

		@Override
		public PluginState getState() {
			return PluginState.ENABLED;
		}

		@Override
		public PluginLoader getPluginLoader() {
			return null;
		}

		@Override
		public File getFile() {
			return null;
		}

		@Override
		public Log getLogger() {
			return Atlas.getLogger();
		}

		@Override
		public Plugin getPlugin() {
			return this;
		}

		@Override
		public Collection<PluginHandle> getHandles() {
			return List.of();
		}

		@Override
		public InputStream getResourceAsStream(String name) {
			return getClass().getResourceAsStream(name);
		}

		@Override
		public URL getResource(String name) {
			return getClass().getResource(name);
		}

		@Override
		public void loadConfiguration(PluginConfiguration config, Object context) {
			// not required
		}

		@Override
		public void unloadConfiguration(NamespacedKey config, Object context) {
			// not required
		}

		@Override
		public Collection<PluginConfiguration> getConfigurations() {
			return List.of();
		}

		/**
		 * The system plugin is not loaded by a loader and has no prototype
		 * @return null
		 */
		@Nullable
		@Override
		public PrototypePlugin getPrototype() {
			return null;
		}
		
	}
	
	private final class Values extends AbstractCollection<Plugin> {
		
		private static final Function<CoreRegisteredPlugin, Plugin> UNBOX = (u) -> {
			return u.prototype.getPlugin();
		};

		@Override
		public Iterator<Plugin> iterator() {
			return new UnboxingIterator<>(plugins.values().iterator(), UNBOX, false);
		}

		@Override
		public int size() {
			return plugins.size();
		}

		@Override
		public boolean contains(Object o) {
			if (o instanceof Plugin plugin) {
				CoreRegisteredPlugin registered = getRegistered(plugin);
				if (registered == null)
					return false;
				if (registered.prototype.getPlugin() == plugin)
					return true;
			}
			return false;
		}

		@Override
		public boolean add(Plugin e) {
			throw new UnsupportedOperationException("Plugins can only be added by loading them");
		}

		@Override
		public boolean remove(Object o) {
			throw new UnsupportedOperationException("Plugins can only be removed by unloading them");
		}

		@Override
		public boolean addAll(Collection<? extends Plugin> c) {
			throw new UnsupportedOperationException("Plugins can only be added by loading them");
		}

		@Override
		public boolean removeAll(Collection<?> c) {
			throw new UnsupportedOperationException("Plugins can only be removed by unloading them");
		}

		@Override
		public boolean retainAll(Collection<?> c) {
			throw new UnsupportedOperationException("Plugins can only be removed by unloading them");
		}

		@Override
		public void clear() {
			throw new UnsupportedOperationException("Plugins can only be removed by unloading them");
		}
		
	}
	
}
