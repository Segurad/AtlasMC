package de.atlasmc.plugin;

import java.io.File;
import java.io.InputStream;
import java.net.URL;
import java.util.Collection;
import java.util.List;

import de.atlasmc.NamespacedKey;
import de.atlasmc.util.annotation.InternalAPI;
import de.atlasmc.util.annotation.NotNull;
import de.atlasmc.util.annotation.Nullable;

public interface Plugin extends PluginHandle {
	
	/**
	 * Called directly after the Plugin is created.
	 * Transitions from {@link PluginState#CREATED} or {@link PluginState#UNLOADED} to {@link PluginState#LOADED}.
	 * Does nothing if already loaded.
	 * @throws IllegalStateException if the plugin can not be loaded in its current state
	 */
	void load();

	/**
	 * Called when the Plugin should be enabled.
	 * Transitions from {@link PluginState#LOADED} or {@link PluginState#DISABLED} to {@link PluginState#ENABLED}.
	 * Does nothing if already enabled.
	 * @throws IllegalStateException if the plugin can not be enabled in its current state
	 */
	void enable();

	/**
	 * Called when the Plugin should be disabled.
	 * Transitions from {@link PluginState#ENABLED} or a failed {@link PluginState#ENABLING} or {@link PluginState#DISABLING} to {@link PluginState#DISABLED}.
	 * Does nothing if not enabled.
	 * @throws IllegalStateException if the plugin is destroyed
	 */
	void disable();

	/**
	 * Called when the Plugin gets unloaded.
	 * Transitions from {@link PluginState#LOADED}, {@link PluginState#DISABLED}
	 * or a failed {@link PluginState#LOADING}, {@link PluginState#DISABLING} or {@link PluginState#UNLOADING} to {@link PluginState#UNLOADED}.
	 * Does nothing if not loaded.
	 * @throws IllegalStateException if the plugin is enabled or destroyed
	 */
	void unload();

	/**
	 * Called when the Plugin is destroyed and will not be used any further.
	 * Transitions from {@link PluginState#CREATED}, {@link PluginState#UNLOADED}
	 * or a failed {@link PluginState#LOADING} or {@link PluginState#UNLOADING} to {@link PluginState#DESTROYED}.
	 * Does nothing if already destroyed.
	 * @throws IllegalStateException if the plugin is still loaded
	 */
	@InternalAPI
	void destroy();

	/**
	 * Called when the Plugin should reload all internal configurations
	 */
	void reload();
	
	void loadConfiguration(@NotNull PluginConfiguration config);
	
	/**
	 * Loads the configuration with the given context. 
	 * If the configuration is already loaded the context will be added to the configuration.
	 * A context is not a specific object and is held as week reference and is checked by identity.
	 * In case the configuration is loaded by a server the context will be the loading server.
	 * In case {@link #loadConfiguration(PluginConfiguration)} is used the context is the plugin.
	 * @param config to load
	 * @param context used to load the configuration
	 */
	void loadConfiguration(@NotNull PluginConfiguration config, @NotNull Object context);
	
	void unloadConfiguration(@NotNull NamespacedKey config);
	
	/**
	 * Request unloading of a configuration. If any other context refers to the configuration it remains loaded
	 * @param config to unload
	 * @param context used to load the configuration
	 */
	void unloadConfiguration(@NotNull NamespacedKey config, @NotNull Object context);
	
	void reloadConfiguration(@NotNull NamespacedKey config);
	
	void reloadConfigurations();
	
	@NotNull
	Collection<PluginConfiguration> getConfigurations();
	
	@NotNull
	Version getVersion();
	
	/**
	 * Returns a list of all Authors
	 * @return authors
	 */
	@NotNull
	List<String> getAuthor();
	
	/**
	 * Returns the plugins name
	 * @return name
	 */
	@NotNull
	String getName();
	
	/**
	 * Returns the plugins description or null of none
	 * @return description or null
	 */
	@Nullable
	String getDescription();
	
	/**
	 * Returns the current lifecycle state of this Plugin
	 * @return state
	 */
	@NotNull
	PluginState getState();

	@NotNull
	PluginLoader getPluginLoader();
	
	@NotNull
	PrototypePlugin getPrototype();

	@NotNull
	File getFile();
	
	@Nullable
	InputStream getResourceAsStream(@NotNull String name);
	
	@Nullable
	URL getResource(@NotNull String name);
	
	/**
	 * Returns all handles of this Plugin.
	 * Does not include the handle representation of the Plugin itself.
	 * @return handles
	 */
	@NotNull
	Collection<PluginHandle> getHandles();

}
