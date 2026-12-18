package de.atlasmc.plugin;

import de.atlasmc.util.annotation.NotNull;
import de.atlasmc.util.concurrent.future.Future;

/**
 * Interface for objects that may hold plugin data.
 * @see PluginDataHolder
 */
public interface AsyncPluginDataHolder {

	/**
	 * Unregisters everything bound to the given Plugin.
	 * For removing only the data bound to the Plugin instance use {@link #unregisterPluginHandle(PluginHandle)}
	 * @param plugin
	 * @return future that is true if the object contained data for the Plugin
	 * @implSpec This method should remove all data associated with all {@link PluginHandle} were {@link PluginHandle#getPlugin()} matches the given Plugin not just the Plugin itself.
	 */
	@NotNull
	Future<Boolean> unregisterPlugin(@NotNull Plugin plugin);
	
	/**
	 * Unregisters everything bound to the given PluginHandle.
	 * @param plugin
	 * @return true if the object contained data for the PluginHandle
	 */
	@NotNull
	Future<Boolean> unregisterPluginHandle(@NotNull PluginHandle handle);
	
}
