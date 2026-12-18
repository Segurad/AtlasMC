package de.atlasmc.plugin;

import de.atlasmc.util.annotation.NotNull;

/**
 * Interface for types that may hold Plugin data.
 * Objects that store data using a {@link Plugin} or {@link PluginHandle} should implement this interface.
 * This interface currently does nothing by itself it just unifies the removal of Plugin Data within the lifecycle of a Plugin.
 * A specific {@link PluginLifecycleHandler} should be implemented for each type using this interface.
 */
public interface PluginDataHolder {
	
	/**
	 * Unregisters everything bound to the given Plugin.
	 * For removing only the data bound to the Plugin instance use {@link #unregisterPluginHandle(PluginHandle)}
	 * @param plugin
	 * @return true if the object contained data for the Plugin
	 * @implSpec This method should remove all data associated with all {@link PluginHandle} were {@link PluginHandle#getPlugin()} matches the given Plugin not just the Plugin itself.
	 */
	boolean unregisterPlugin(@NotNull Plugin plugin);
	
	/**
	 * Unregisters everything bound to the given PluginHandle.
	 * @param plugin
	 * @return true if the object contained data for the PluginHandle
	 */
	boolean unregisterPluginHandle(@NotNull PluginHandle handle);

}
