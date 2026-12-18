package de.atlasmc.core.plugin;

import java.io.File;
import java.io.IOException;
import java.util.Objects;

import de.atlasmc.plugin.AbstractPrototypePlugin;
import de.atlasmc.plugin.Plugin;
import de.atlasmc.util.configuration.Configuration;

final class CorePrototypeJavaPlugin extends AbstractPrototypePlugin {

	private volatile CoreJavaClassLoader classLoader;
	private final CoreJavaPluginLoader loader;

	public CorePrototypeJavaPlugin(CoreJavaPluginLoader loader, File file, Configuration pluginInfo) {
		super(file, pluginInfo);
		this.loader = Objects.requireNonNull(loader, "loader");
	}

	@Override
	public synchronized Plugin create() throws IOException {
		CoreJavaClassLoader classLoader = this.classLoader;
		if (classLoader == null)
			this.classLoader = classLoader = loader.internalLoad(this);
		return classLoader.getPlugin();
	}

	@Override
	public synchronized void destroy() {
		CoreJavaClassLoader classLoader = this.classLoader;
		if (classLoader == null)
			return;
		classLoader.getPlugin().destroy();
		this.classLoader = null;
		loader.internalDestroy(classLoader, toString());
	}

	@Override
	public boolean isCreated() {
		return classLoader != null;
	}

	@Override
	public Plugin getPlugin() {
		CoreJavaClassLoader classLoader = this.classLoader;
		return classLoader != null ? classLoader.getPlugin() : null;
	}

	@Override
	public CoreJavaPluginLoader getLoader() {
		return loader;
	}

}
