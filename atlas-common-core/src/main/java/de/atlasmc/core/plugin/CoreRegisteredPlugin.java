package de.atlasmc.core.plugin;

import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;

import de.atlasmc.plugin.PrototypePlugin;
import de.atlasmc.util.annotation.NotNull;

final class CoreRegisteredPlugin {
	
	@NotNull
	public final PrototypePlugin prototype;
	@NotNull
	private final CorePluginManager manager;
	/**
	 * Plugins this Plugins depends on
	 */
	@NotNull
	private final Set<CoreRegisteredPlugin> dependencies;
	/**
	 * Plugins that depend on this plugin
	 */
	@NotNull
	private final Set<CoreRegisteredPlugin> depending;
	/**
	 * Objects that lock this Plugin
	 */
	@NotNull
	private final List<CorePluginLock> locks;
	
	private volatile boolean keepLoaded;
	/**
	 * Whether or not this plugin is currently unloaded, new locks are rejected while unloading.
	 * Guarded by this.
	 */
	private boolean unloading;

	public CoreRegisteredPlugin(CorePluginManager manager, PrototypePlugin prototype) {
		this.manager = Objects.requireNonNull(manager, "manager");
		this.prototype = Objects.requireNonNull(prototype, "prototype");
		this.dependencies = ConcurrentHashMap.newKeySet();
		this.depending = ConcurrentHashMap.newKeySet();
		this.locks = new CopyOnWriteArrayList<>();
	}
	
	public void addDependency(CoreRegisteredPlugin plugin) {
		if (plugin == this)
			return;
		dependencies.add(plugin);
		plugin.depending.add(this);
	}
	
	public void removeDependency(CoreRegisteredPlugin plugin) {
		if (plugin == this)
			return;
		if (!dependencies.remove(plugin))
			return;
		if (plugin.depending.remove(this))
			plugin.checkPluginDeath();
	}
	
	public void clearDependencies() {
		for (CoreRegisteredPlugin plugin : this.dependencies) {
			removeDependency(plugin);
		}
	}

	public void clearDepending() {
		for (CoreRegisteredPlugin plugin : this.depending) {
			plugin.removeDependency(this);
		}
		checkPluginDeath();
	}

	/**
	 * Marks this plugin as unloading if it is not alive or the unload is forced.
	 * While unloading new locks are rejected.
	 * @param force whether or not the unload is forced
	 * @return true if the unload may proceed
	 */
	synchronized boolean beginUnload(boolean force) {
		if (!force && isAlive())
			return false;
		unloading = true;
		return true;
	}

	/**
	 * Called if a unload failed and the plugin remains registered
	 */
	synchronized void endUnload() {
		unloading = false;
	}

	/**
	 * Locks this plugin with the given lock
	 * @param lock to add
	 * @return true if locked, false if the plugin is unloading
	 */
	public synchronized boolean lock(Object lock) {
		if (unloading)
			return false;
		final int size = locks.size();
		for (int i = 0; i < size; i++) {
			CorePluginLock pluginLock = locks.get(i);
			if (pluginLock.refersTo(lock))
				return true;
		}
		locks.add(new CorePluginLock(this, lock, manager.lockQueue));
		checkPluginDeath();
		return true;
	}

	public synchronized boolean unlock(Object lock) {
		final int size = locks.size();
		for (int i = 0; i < size; i++) {
			CorePluginLock pluginLock = locks.get(i);
			if (!pluginLock.refersTo(lock))
				continue;
			locks.remove(i);
			pluginLock.clear();
			checkPluginDeath();
			return true;
		}
		return false;
	}
	
	/**
	 * Called by the lock monitor thread when a reference has died
	 * @param lock
	 */
	synchronized void clearLock(CorePluginLock lock) {
		locks.remove(lock);
		checkPluginDeath();
	}
	
	/**
	 * Returns a snapshot of the plugins that depend on this plugin
	 * @return depending plugins
	 */
	public List<CoreRegisteredPlugin> getDepending() {
		return List.copyOf(depending);
	}

	public boolean hasDependingPlugins() {
		return !depending.isEmpty();
	}
	
	public boolean isAlive() {
		return keepLoaded || !locks.isEmpty() || !depending.isEmpty();
	}
	
	private void checkPluginDeath() {
		if (isAlive())
			return;
		manager.tryUnloadPlugin(this);
	}

	public synchronized int clearLocks() {
		final int size = locks.size();
		locks.clear();
		checkPluginDeath();
		return size;
	}

	public boolean isLocked() {
		return !locks.isEmpty();
	}
	
	public boolean isLocked(Object lock) {
		if (locks.isEmpty())
			return false;
		for (var pluginLock : locks) {
			if (pluginLock.refersTo(lock))
				return true;
		}
		return false;
	}

	public int lockCount() {
		return locks.size();
	}
	
	/**
	 * Whether or not this plugin will be keeped loaded without a depending server
	 * @return true if keep loaded
	 */
	public boolean isKeepLoaded() {
		return keepLoaded;
	}
	
	public void setKeepLoaded(boolean keeploaded) {
		this.keepLoaded = keeploaded;
		if (!keeploaded)
			checkPluginDeath();
	}
	
}
