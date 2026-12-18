package de.atlasmc.core.plugin;

import java.io.File;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Map.Entry;
import java.util.Set;

import de.atlasmc.log.Log;
import de.atlasmc.plugin.Dependency;
import de.atlasmc.plugin.Dependency.Order;
import de.atlasmc.plugin.Dependency.Type;
import de.atlasmc.plugin.Plugin;
import de.atlasmc.plugin.PluginException;
import de.atlasmc.plugin.PrototypePlugin;
import de.atlasmc.util.concurrent.future.CompletableFuture;

final class CoreLoadPluginTask implements CorePluginManagerTask {

	private final CorePluginManager manager;
	private final Log log;
	private final Map<File, CompletableFuture<Plugin>> fileFutures;
	private final Object pluginLock;
	private Map<String, CoreRegisteredPlugin> plugins;
	private List<CoreRegisteredPlugin> loadOrder;
	/**
	 * Names of the plugins of this load that failed
	 */
	private final Set<String> failed = new HashSet<>();
	/**
	 * Plugins of this load that were dropped after they may have been created and need to be destroyed
	 */
	private final Set<CoreRegisteredPlugin> dropped = new HashSet<>();
	/**
	 * Load order as resolved before any plugin was dropped
	 */
	private List<CoreRegisteredPlugin> resolvedOrder = List.of();

	public CoreLoadPluginTask(CorePluginManager manager, Map<File, CompletableFuture<Plugin>> fileFutures, Object pluginLock) {
		this.manager = manager;
		this.fileFutures = fileFutures;
		this.pluginLock = pluginLock;
		log = manager.getLogger();
	}

	@Override
	public void run() {
		try {
			process();
		} catch (RuntimeException e) {
			if (loadOrder != null) { // plugins left in load order will not be registered
				for (CoreRegisteredPlugin plugin : loadOrder) {
					if (manager.getRegisteredPlugin(plugin.prototype.getName()) == plugin)
						continue;
					plugin.clearDependencies();
					plugin.clearDepending();
					dropped.add(plugin);
				}
			}
			failPending(e);
			throw e;
		} finally {
			destroyDropped();
		}
		failPending(null);
	}

	@Override
	public void abort(Throwable cause) {
		failPending(cause);
	}

	private void process() {
		// prepare
		plugins = preparePlugins();
		if (plugins.isEmpty())
			return;
		// resolve dependencies
		loadOrder = resolveDependencies();
		resolvedOrder = List.copyOf(loadOrder);
		if (loadOrder.isEmpty())
			return;
		// create
		createPlugins();
		if (loadOrder.isEmpty())
			return;
		// load
		loadPlugins();
		if (loadOrder.isEmpty())
			return;
		// enable
		enablePlugins();
		if (loadOrder.isEmpty())
			return;
		// register
		registerPlugins();
	}
	
	private void createPlugins() {
		for (int i = 0; i < loadOrder.size(); i++) {
			CoreRegisteredPlugin plugin = loadOrder.get(i);
			PrototypePlugin prototype = plugin.prototype;
			if (prototype.getPlugin() != null)
				continue;
			if (dropIfDependencyFailed(i)) {
				i--;
				continue;
			}
			try {
				plugin.prototype.create();
				log.debug("Plugin created: {}", prototype);
			} catch (Exception e) {
				drop(i--, "Error while creating plugin: " + prototype, e);
			}
		}
	}

	private void loadPlugins() {
		for (int i = 0; i < loadOrder.size(); i++) {
			CoreRegisteredPlugin plugin = loadOrder.get(i);
			PrototypePlugin prototype = plugin.prototype;
			Plugin pl = prototype.getPlugin();
			if (pl.getState().isLoaded())
				continue;
			if (dropIfDependencyFailed(i)) {
				i--;
				continue;
			}
			try {
				pl.load();
				log.debug("Plugin loaded: {}", prototype);
			} catch (Exception e) {
				drop(i--, "Error while loading plugin: " + prototype, e);
			}
		}
	}

	private void enablePlugins() {
		for (int i = 0; i < loadOrder.size(); i++) {
			CoreRegisteredPlugin plugin = loadOrder.get(i);
			PrototypePlugin prototype = plugin.prototype;
			Plugin pl = prototype.getPlugin();
			if (pl.getState().isEnabled())
				continue;
			if (dropIfDependencyFailed(i)) {
				i--;
				continue;
			}
			try {
				pl.enable();
				log.debug("Plugin enabled: {}", prototype);
			} catch (Exception e) {
				drop(i--, "Error while enabling plugin: " + prototype, e);
			}
		}
	}

	/**
	 * Removes the plugin at the given index from the load order if one of its required dependencies failed in a previous step.
	 * @param index of the plugin in the load order
	 * @return true if the plugin was removed
	 */
	private boolean dropIfDependencyFailed(int index) {
		CoreRegisteredPlugin plugin = loadOrder.get(index);
		for (Dependency dependency : plugin.prototype.getDependencies()) {
			if (dependency.type != Type.REQUIRED || !failed.contains(dependency.name))
				continue;
			drop(index, "Required dependency failed to load: " + dependency + " for plugin: " + plugin.prototype, null);
			return true;
		}
		return false;
	}

	/**
	 * Removes the plugin at the given index from the load order and fails its future
	 * @param index of the plugin in the load order
	 * @param msg error message
	 * @param cause the cause or null
	 */
	private void drop(int index, String msg, Exception cause) {
		CoreRegisteredPlugin plugin = loadOrder.remove(index);
		if (plugins.get(plugin.prototype.getName()) == plugin && manager.getRegisteredPlugin(plugin.prototype.getName()) != plugin) { // only full clear on loading plugins
			plugin.clearDependencies();
			plugin.clearDepending();
			dropped.add(plugin); // destroyed after processing so depending plugins can be destroyed first
		}
		failed.add(plugin.prototype.getName());
		if (cause == null) {
			log.error(msg);
			fail(plugin, new PluginException(msg));
		} else {
			log.error(msg, cause);
			fail(plugin, new PluginException(msg, cause));
		}
	}

	/**
	 * Destroys all dropped plugins in reverse load order so depending plugins are destroyed before their dependencies.
	 * Reverts the steps already done for each plugin before destroying it.
	 */
	private void destroyDropped() {
		if (dropped.isEmpty())
			return;
		for (int i = resolvedOrder.size() - 1; i >= 0; i--) {
			CoreRegisteredPlugin plugin = resolvedOrder.get(i);
			if (dropped.contains(plugin))
				destroy(plugin);
		}
		dropped.clear();
	}

	private void destroy(CoreRegisteredPlugin plugin) {
		PrototypePlugin prototype = plugin.prototype;
		Plugin pl = prototype.getPlugin();
		if (pl == null)
			return; // never created
		try {
			pl.disable();
		} catch (Exception e) {
			log.error("Error while disabling dropped plugin: " + prototype, e);
		}
		try {
			pl.unload();
		} catch (Exception e) {
			log.error("Error while unloading dropped plugin: " + prototype, e);
		}
		try {
			prototype.destroy();
			log.debug("Plugin destroyed: {}", prototype);
		} catch (Exception e) {
			log.error("Error while destroying dropped plugin: " + prototype, e);
		}
	}

	private void registerPlugins() {
		for (int i = 0; i < loadOrder.size(); i++) {
			CoreRegisteredPlugin plugin = loadOrder.get(i);
			if (pluginLock == null) {
				plugin.setKeepLoaded(true);
			} else {
				plugin.lock(pluginLock);
			}
			manager.internalRegisterPlugin(plugin);
			success(plugin);
		}
	}

	private Map<String, CoreRegisteredPlugin> preparePlugins() {
		Map<String, CoreRegisteredPlugin> plugins = new HashMap<>(fileFutures.size());
		for (Entry<File, CompletableFuture<Plugin>> entry : fileFutures.entrySet()) {
			final File file = entry.getKey();
			final CompletableFuture<Plugin> future = entry.getValue();
			CoreRegisteredPlugin plugin = manager.getRegisteredPlugin(file);
			if (plugin != null) {
				addPrepared(plugins, plugin, future);
				continue;
			}
			PrototypePlugin prototype = manager.preparePlugin(file);
			if (prototype == null) {
				String msg = "Unable to load plugin (no loader?): " + file;
				log.error(msg);
				future.complete(null, new PluginException(msg));
				continue;
			}
			CoreRegisteredPlugin registered = manager.getRegisteredPlugin(prototype.getName());
			if (registered != null) {
				String msg = "Unable to load plugin: " + prototype + " a plugin with the same name is already loaded from: " + registered.prototype.getFile();
				log.error(msg);
				future.complete(null, new PluginException(msg));
				continue;
			}
			boolean satisfied = true;
			for (var feature : prototype.getRequiredFeatures()) {
				if (!manager.hasFeature(feature)) {
					satisfied = false;
					String msg = "Required feature: " + feature + " is unsatisfied in plugin: " + prototype;
					log.error(msg);
					future.complete(null, new PluginException(msg));
					break;
				}
			}
			if (!satisfied)
				continue;
			var softDependencies = prototype.getSoftRequiredFeatures();
			satisfied = softDependencies.isEmpty();
			for (var feature : softDependencies) {
				if (manager.hasFeature(feature)) {
					satisfied = true;
					break;
				}
			}
			if (!satisfied) {
				String msg = "None of the soft required features are satisfied in plugin: " + prototype;
				log.error(msg);
				future.complete(null, new PluginException(msg));
				continue;
			}
			addPrepared(plugins, new CoreRegisteredPlugin(manager, prototype), future);
		}
		return plugins;
	}

	private boolean addPrepared(Map<String, CoreRegisteredPlugin> plugins, CoreRegisteredPlugin plugin, CompletableFuture<Plugin> future) {
		CoreRegisteredPlugin present = plugins.putIfAbsent(plugin.prototype.getName(), plugin);
		if (present == null)
			return true;
		String msg = "Duplicate plugin name: " + plugin.prototype + " in file: " + plugin.prototype.getFile() + " and " + present.prototype.getFile();
		log.error(msg);
		future.complete(null, new PluginException(msg));
		return false;
	}

	/**
	 * Validates the dependencies of all prepared plugins and returns them in load order.
	 * Plugins with unsatisfied dependencies, plugins depending on them and plugins with cyclic order dependencies will fail.
	 * Already registered plugins are treated as resolved dependencies.
	 * Dependencies are only linked for plugins that are part of the load order.
	 * @return load order
	 */
	private List<CoreRegisteredPlugin> resolveDependencies() {
		// validate until no further plugin fails because one of its dependencies failed
		final Map<String, CoreRegisteredPlugin> candidates = new HashMap<>(plugins);
		boolean changed = true;
		while (changed) {
			changed = false;
			var iter = candidates.values().iterator();
			while (iter.hasNext()) {
				CoreRegisteredPlugin plugin = iter.next();
				String error = validateDependencies(plugin, candidates);
				if (error == null)
					continue;
				iter.remove();
				failed.add(plugin.prototype.getName());
				log.error(error);
				fail(plugin, new PluginException(error));
				changed = true;
			}
		}
		// collect the plugins of this load that need to be loaded before each plugin
		final Map<CoreRegisteredPlugin, Set<CoreRegisteredPlugin>> loadAfter = new LinkedHashMap<>();
		for (CoreRegisteredPlugin plugin : candidates.values())
			loadAfter.put(plugin, new HashSet<>());
		for (CoreRegisteredPlugin plugin : candidates.values()) {
			for (Dependency dependency : plugin.prototype.getDependencies()) {
				if (dependency.type == Type.INCOMPATIBLE)
					continue;
				CoreRegisteredPlugin dependencyPlugin = candidates.get(dependency.name);
				if (dependencyPlugin == null || dependencyPlugin == plugin || !dependency.matches(dependencyPlugin.prototype.getVersion()))
					continue; // not part of this load or already registered
				switch (dependency.order) {
				case AFTER:
					loadAfter.get(plugin).add(dependencyPlugin);
					break;
				case BEFORE:
					loadAfter.get(dependencyPlugin).add(plugin);
					break;
				default:
					break;
				}
			}
		}
		// topological sort
		final List<CoreRegisteredPlugin> order = new ArrayList<>(loadAfter.size());
		final Set<CoreRegisteredPlugin> ordered = new HashSet<>();
		boolean progress = true;
		while (progress && !loadAfter.isEmpty()) {
			progress = false;
			var iter = loadAfter.entrySet().iterator();
			while (iter.hasNext()) {
				var entry = iter.next();
				if (!ordered.containsAll(entry.getValue())) // add to order where all load after entries are loaded
					continue;
				order.add(entry.getKey());
				ordered.add(entry.getKey());
				iter.remove();
				progress = true;
			}
		}
		for (CoreRegisteredPlugin plugin : loadAfter.keySet()) {
			failed.add(plugin.prototype.getName());
			String msg = "Unable to resolve load order (cyclic dependency?) for plugin: " + plugin.prototype;
			log.error(msg);
			fail(plugin, new PluginException(msg));
		}
		// link dependencies
		for (CoreRegisteredPlugin plugin : order) {
			for (Dependency dependency : plugin.prototype.getDependencies()) {
				if (dependency.type == Type.INCOMPATIBLE)
					continue;
				CoreRegisteredPlugin dependencyPlugin = findDependency(dependency.name, ordered);
				if (dependencyPlugin == null || dependencyPlugin == plugin || !dependency.matches(dependencyPlugin.prototype.getVersion()))
					continue;
				if (dependency.order == Order.BEFORE) {
					dependencyPlugin.addDependency(plugin);
				} else {
					plugin.addDependency(dependencyPlugin);
				}
			}
		}
		return order;
	}

	/**
	 * Validates the dependencies of the given plugin
	 * @param plugin to validate
	 * @param candidates plugins of this load that did not fail
	 * @return error message or null if valid
	 */
	private String validateDependencies(CoreRegisteredPlugin plugin, Map<String, CoreRegisteredPlugin> candidates) {
		for (Dependency dependency : plugin.prototype.getDependencies()) {
			CoreRegisteredPlugin dependencyPlugin = candidates.get(dependency.name);
			if (dependencyPlugin == null)
				dependencyPlugin = manager.getRegisteredPlugin(dependency.name);
			if (dependency.type == Type.INCOMPATIBLE) {
				if (dependencyPlugin != null && dependency.matches(dependencyPlugin.prototype.getVersion()))
					return "Incompatible Plugin found: " + dependencyPlugin.prototype + " for plugin: " + plugin.prototype;
				continue;
			}
			if (dependency.type != Type.REQUIRED)
				continue;
			if (dependencyPlugin == null) {
				if (plugins.containsKey(dependency.name))
					return "Required dependency failed to load: " + dependency + " for plugin: " + plugin.prototype;
				return "Missing required dependency: " + dependency + " for plugin: " + plugin.prototype;
			}
			if (!dependency.matches(dependencyPlugin.prototype.getVersion()))
				return "Unsatisfied dependency " + dependency + " for plugin: " + plugin.prototype;
		}
		// registered plugins declaring this plugin incompatible
		if (manager.getRegisteredPlugin(plugin.prototype.getName()) == plugin)
			return null; // already coexisting with the registered plugins
		for (CoreRegisteredPlugin registered : manager.getRegisteredPlugins()) {
			for (Dependency dependency : registered.prototype.getDependencies()) {
				if (dependency.type == Type.INCOMPATIBLE
						&& dependency.name.equals(plugin.prototype.getName())
						&& dependency.matches(plugin.prototype.getVersion()))
					return "Plugin: " + plugin.prototype + " is incompatible with loaded plugin: " + registered.prototype;
			}
		}
		return null;
	}

	/**
	 * Returns the ordered plugin of this load with the given name or the registered plugin
	 * @param name of the plugin
	 * @param ordered plugins of this load that are part of the load order
	 * @return plugin or null
	 */
	private CoreRegisteredPlugin findDependency(String name, Set<CoreRegisteredPlugin> ordered) {
		CoreRegisteredPlugin plugin = plugins.get(name);
		if (plugin != null && ordered.contains(plugin))
			return plugin;
		return manager.getRegisteredPlugin(name);
	}

	private void success(CoreRegisteredPlugin plugin) {
		CompletableFuture<Plugin> future = fileFutures.get(plugin.prototype.getFile());
		if (future != null && !future.isDone())
			future.complete(plugin.prototype.getPlugin());
	}
	
	
	/**
	 * Completes all futures that are still pending after processing.
	 * Ensures no future is left incomplete e.g. by early returns or plugins dropped while resolving dependencies.
	 * @param cause the exception that aborted processing or null
	 */
	private void failPending(Throwable cause) {
		for (Entry<File, CompletableFuture<Plugin>> entry : fileFutures.entrySet()) {
			CompletableFuture<Plugin> future = entry.getValue();
			if (future == null || future.isDone())
				continue;
			future.complete(null, new PluginException("Plugin was not loaded: " + entry.getKey(), cause));
		}
	}

	private void fail(CoreRegisteredPlugin plugin, Exception cause) {
		CompletableFuture<Plugin> future = fileFutures.get(plugin.prototype.getFile());
		if (future != null && !future.isDone())
			future.complete(null, cause);
	}

}
