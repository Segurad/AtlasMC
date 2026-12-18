package de.atlasmc.plugin;

import java.io.File;
import java.io.InputStream;
import java.net.URL;
import java.util.Collection;
import java.util.List;
import java.util.Objects;

import de.atlasmc.NamespacedKey;
import de.atlasmc.event.Listener;
import de.atlasmc.log.Log;
import de.atlasmc.util.annotation.InternalAPI;

public class JavaPlugin implements Plugin {

	private PrototypePlugin prototype;
	private Log logger;
	private List<String> author;
	private String description;
	private volatile PluginState state = PluginState.CREATED;
	
	protected JavaPlugin() {
		// override as needed
	}
	
	@Override
	public final synchronized void load() {
		switch (state) {
		case CREATED, UNLOADED:
			break;
		case LOADING, UNLOADING, DESTROYED:
			throw new IllegalStateException("Plugin can not be loaded in state: " + state);
		default: // already loaded
			return;
		}
		state = PluginState.LOADING;
		var handlers = PluginLifecycleHandler.REGISTRY_KEY.get().entries();
		for (var entry : handlers) {
			try {
				entry.value().onLoad(this);
			} catch(Exception e) {
				logger.error("Error in lifecyclehandler onLoad: " + entry.key(), e);
			}
		}
		onLoad();
		state = PluginState.LOADED;
	}

	@Override
	public final synchronized void enable() {
		switch (state) {
		case LOADED, DISABLED:
			break;
		case ENABLED:
			return;
		default:
			throw new IllegalStateException("Plugin can not be enabled in state: " + state);
		}
		state = PluginState.ENABLING;
		var handlers = PluginLifecycleHandler.REGISTRY_KEY.get().entries();
		for (var entry : handlers) {
			try {
				entry.value().onEnable(this);
			} catch(Exception e) {
				logger.error("Error in lifecyclehandler onEnable: " + entry.key(), e);
			}
		}
		onEnable();
		state = PluginState.ENABLED;
	}

	@Override
	public final synchronized void disable() {
		switch (state) {
		case ENABLING, ENABLED, DISABLING: // also cleans up failed transitions
			break;
		case DESTROYED:
			throw new IllegalStateException("Plugin can not be disabled in state: " + state);
		default: // not enabled
			return;
		}
		state = PluginState.DISABLING;
		onDisable();
		var handlers = PluginLifecycleHandler.REGISTRY_KEY.get().entries();
		for (var entry : handlers) {
			try {
				entry.value().onDisable(this);
			} catch(Exception e) {
				logger.error("Error in lifecyclehandler onDisable: " + entry.key(), e);
			}
		}
		state = PluginState.DISABLED;
	}

	@Override
	public final synchronized void unload() {
		switch (state) {
		case LOADING, LOADED, DISABLING, DISABLED, UNLOADING: // also cleans up failed transitions
			break;
		case CREATED, UNLOADED: // not loaded
			return;
		default:
			throw new IllegalStateException("Plugin can not be unloaded in state: " + state + " (disable first)");
		}
		state = PluginState.UNLOADING;
		onUnload();
		var handlers = PluginLifecycleHandler.REGISTRY_KEY.get().entries();
		for (var entry : handlers) {
			try {
				entry.value().onUnload(this);
			} catch(Exception e) {
				logger.error("Error in lifecyclehandler onUnload: " + entry.key(), e);
			}
		}
		state = PluginState.UNLOADED;
	}

	@Override
	public final synchronized void destroy() {
		switch (state) {
		case CREATED, LOADING, UNLOADING, UNLOADED:
			break;
		case DESTROYED:
			return;
		default:
			throw new IllegalStateException("Plugin can not be destroyed in state: " + state + " (unload first)");
		}
		state = PluginState.DESTROYED;
	}

	/**
	 * Override to get notified when this Plugin should perform a internal reload.
	 */
	@Override
	public void reload() {
		// override as needed
	}
	
	/**
	 * Override this to get notified when this Plugin should be loaded.
	 * During load all necessary systems should be created.
	 */
	protected void onLoad() {
		// override as needed
	}

	/**
	 * Override this to get notified when this Plugin should be enabled.
	 * During enable all systems like {@link Listener}s should be registered and set enabled.
	 */
	protected void onEnable() {
		// override as needed
	}

	/**
	 * Override this to get notified when this Plugin should be disabled.
	 * During disable all systems like {@link Listener}s should be unregistered and set disabled.
	 */
	protected void onDisable() {
		// override as needed
	}

	/**
	 * Override this to get notified when this Plugin should be unloaded.
	 * During unload all systems and resources should be freed for GC.
	 */
	protected void onUnload() {
		// override as needed
	}

	@Override
	public final Version getVersion() {
		return prototype.getVersion();
	}

	@Override
	public final List<String> getAuthor() {
		return author;
	}

	@Override
	public final String getName() {
		return prototype.getName();
	}

	@Override
	public final String getDescription() {
		return description;
	}

	@Override
	public final PluginState getState() {
		return state;
	}

	@InternalAPI
	public final synchronized void init(PrototypePlugin prototype, Log logger) {
		this.prototype = Objects.requireNonNull(prototype, "prototype");
		this.logger = Objects.requireNonNull(logger, "logger");
	}

	@Override
	public final PluginLoader getPluginLoader() {
		return prototype.getLoader();
	}

	@Override
	public final File getFile() {
		return prototype.getFile();
	}
	
	@Override
	public final Log getLogger() {
		return logger;
	}
	
	@Override
	public PrototypePlugin getPrototype() {
		return prototype;
	}

	@Override
	public void loadConfiguration(PluginConfiguration config) {
		loadConfiguration(config, this);
	}

	@Override
	public void unloadConfiguration(NamespacedKey config) {
		unloadConfiguration(config, this);
	}

	@Override
	public void reloadConfiguration(NamespacedKey config) {
		// override as needed
	}
	
	@Override
	public void loadConfiguration(PluginConfiguration config, Object context) {
		// override as needed
	}

	@Override
	public void unloadConfiguration(NamespacedKey config, Object context) {
		// override as needed
	}

	@Override
	public void reloadConfigurations() {
		for (PluginConfiguration cfg : getConfigurations()) {
			reloadConfiguration(cfg.getNamespacedKey());
		}
	}
	
	@Override
	public Collection<PluginConfiguration> getConfigurations() {
		return List.of();
	}

	@Override
	public Plugin getPlugin() {
		return this;
	}
	
	protected void unloadHandle(PluginHandle handle) {
		var handlers = PluginLifecycleHandler.REGISTRY_KEY.get().entries();
		for (var entry : handlers) {
			try {
				entry.value().onUnloadHandle(handle);
			} catch(Exception e) {
				logger.error("Error in lifecyclehandler onUnloadHandle: " + entry.key(), e);
			}
		}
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
	public String toString() {
		return getName() + " " + getVersion();
	}

}
