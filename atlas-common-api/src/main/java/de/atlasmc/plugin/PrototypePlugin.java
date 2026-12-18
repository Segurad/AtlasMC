package de.atlasmc.plugin;

import java.io.File;
import java.io.IOException;
import java.util.List;

import de.atlasmc.NamespacedKey;
import de.atlasmc.util.annotation.NotNull;
import de.atlasmc.util.annotation.Nullable;
import de.atlasmc.util.configuration.Configuration;

public interface PrototypePlugin {
	
	/**
	 * Creates the Plugin or throws a exception if a error occures
	 * @return the Plugin
	 * @throws IOException 
	 */
	@NotNull
	Plugin create() throws IOException;
	
	/**
	 * Destroys the created Plugin by {@link Plugin#destroy()} and releases all resources held for it e.g. its class loader.
	 * Afterwards a new Plugin may be created.
	 * Does nothing if no Plugin is created.
	 * @throws IllegalStateException if the Plugin is still loaded
	 */
	void destroy();

	/**
	 * Returns whether or not the plugin is already created
	 * @return true if created
	 */
	boolean isCreated();
	
	/**
	 * Returns the name if this Plugin
	 * @return name
	 */
	@NotNull
	String getName();
	
	@NotNull
	File getFile();
	
	@NotNull
	PluginLoader getLoader();
	
	@NotNull
	Version getVersion();
	
	@NotNull
	Configuration getPluginInfo();
	
	@NotNull
	List<Dependency> getDependencies();
	
	@NotNull
	List<NamespacedKey> getRequiredFeatures();
	
	@NotNull
	List<NamespacedKey> getSoftRequiredFeatures();

	@Nullable
	Plugin getPlugin();
	
	/**
	 * 
	 * @return plugin information
	 * @implSpec {@link #getName()} + {@link #getVersion()}
	 */
	@Override
	String toString();

}
