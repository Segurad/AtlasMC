package de.atlasmc.plugin;

import java.io.File;
import java.lang.ref.WeakReference;
import java.util.Collection;
import java.util.List;
import java.util.Set;

import de.atlasmc.NamespacedKey;
import de.atlasmc.util.annotation.NotNull;
import de.atlasmc.util.annotation.Nullable;
import de.atlasmc.util.concurrent.future.Future;

public interface PluginManager {
	
	/**
	 * Loads and returns the Plugin represented by the file or null if unable to load.<br>
	 * If the given lock is null {@link PluginManager#isKeepLoaded(Plugin)} is set to true.
	 * @param file file of the Plugin
	 * @param lock to keep the Plugin alive
	 * @return Plugin or null if not successful
	 */
	@NotNull
	Future<Plugin> loadPlugin(@NotNull File file, @Nullable Object lock);
	
	@NotNull
	Future<Plugin> loadRepoPlugin(@NotNull NamespacedKey entry, @Nullable Object lock);
	
	@NotNull
	default List<Future<Plugin>> loadPlugins(@NotNull File directory) {
		return loadPlugins(directory, null);
	}
	
	/**
	 * Loads all Plugins. Should only be called on startup.
	 * @param directory of Plugin files
	 * @param lock to keep the Plugin alive
	 * @return List of Plugins that are successfully loaded
	 * @see #loadPlugins(File)
	 */
	@NotNull
	List<Future<Plugin>> loadPlugins(@NotNull File directory, @Nullable Object lock);
	
	@NotNull
	List<Future<Plugin>> loadPlugins(@NotNull Collection<File> files, @Nullable Object lock);
	
	@NotNull
	List<Future<Plugin>> loadRepoPlugins(@NotNull Collection<NamespacedKey> entries, @Nullable Object lock);
	
	/**
	 * Unloads the given Plugin and removes it from this PluginManager.
	 * The future will be false if dependencies or locks still exist and force is false.
	 * @param plugin to unload
	 * @param force if the Plugin should be force unloaded
	 * @return true if success
	 */
	@NotNull
	Future<Boolean> unloadPlugin(@NotNull Plugin plugin, boolean force);
	
	/**
	 * Sets a lock to the Plugin to keep it alive.
	 * If a Plugin does have no remaining locks and is not {@link Plugin#isKeepLoaded()} the Plugin will be unloaded.
	 * The lock will not be used for synchronization purposes and keeped as {@link WeakReference}. 
	 * If the reference is no longer active the lock is released.
	 * @param plugin
	 * @param lock
	 */
	boolean lockPlugin(@NotNull Plugin plugin, @NotNull Object lock);
	
	boolean unlockPlugin(@NotNull Plugin plugin, @NotNull Object lock);
	
	/**
	 * Checks whether the plugin is locked or not
	 * @param plugin
	 * @return true if locked
	 */
	boolean isLocked(@NotNull Plugin plugin);
	
	/**
	 * Checks whether or not the plugin is locked by the given lock
	 * @param plugin
	 * @param lock
	 * @return locked
	 */
	boolean isLocked(@NotNull Plugin plugin, @NotNull Object lock);
	
	/**
	 * Clears all locks for the given Plugin and returns the number of locks cleared.
	 * @param plugin
	 * @return cleared count
	 */
	int clearLocks(@NotNull Plugin plugin);
	
	/**
	 * Returns the number of active locks.
	 * @param plugin
	 * @return lock count
	 */
	int lockCount(@NotNull Plugin plugin);
	
	/**
	 * Whether or not this Plugin is kept loaded event if no locks are set
	 * @param plugin
	 * @return true if kept loaded
	 */
	boolean isKeepLoaded(@NotNull Plugin plugin);
	
	/**
	 * Sets whether or not the Plugin should be kept loaded.
	 * @param plugin
	 * @param keepLoaded
	 */
	void setKeepLoaded(@NotNull Plugin plugin, boolean keepLoaded);
	
	@NotNull
	Collection<Plugin> getPlugins();
	
	@Nullable
	Plugin getPlugin(@NotNull String name);
	
	/**
	 * Returns a collection containing all PluginLoaders
	 * @return loaders
	 */
	@NotNull
	Collection<PluginLoader> getLoaders();
	
	/**
	 * Adds a PluginLoader
	 * @param loader
	 * @return success
	 */
	boolean addLoader(@NotNull PluginLoader loader);
	
	/**
	 * Removes a PluginLoader
	 * @param loader
	 * @return success
	 */
	boolean removeLoader(@NotNull PluginLoader loader);

	/**
	 * Returns the number of Plugins registered on this PluginManager
	 * @return count
	 */
	int getPluginCount();
	
	/**
	 * Returns a set of all features supported by this PluginManager
	 * @return features
	 */
	@NotNull
	Set<NamespacedKey> getFeatures();
	
	boolean hasFeature(@NotNull NamespacedKey feature);
	
	boolean addFeature(@NotNull NamespacedKey feature);

	boolean removeFeature(@NotNull NamespacedKey feature);
	
}
