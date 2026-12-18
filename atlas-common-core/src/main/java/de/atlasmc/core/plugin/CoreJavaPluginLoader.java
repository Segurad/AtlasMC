package de.atlasmc.core.plugin;

import java.io.File;
import java.io.FileNotFoundException;
import java.io.IOException;
import java.io.InputStream;
import java.lang.ref.ReferenceQueue;
import java.lang.ref.WeakReference;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.jar.JarEntry;
import java.util.jar.JarFile;

import de.atlasmc.Atlas;
import de.atlasmc.monitoring.ResourceLeaks;
import de.atlasmc.plugin.JavaPlugin;
import de.atlasmc.plugin.Plugin;
import de.atlasmc.plugin.PluginLoader;
import de.atlasmc.util.annotation.Nullable;
import de.atlasmc.util.configuration.Configuration;
import de.atlasmc.util.configuration.file.YamlConfigurationFactory;

/**
 * Default PluginLoader only capable of loading {@link JavaPlugin}.
 * If a Plugin gets loaded holds a {@link WeakReference} to the Plugins ClassLoader for dependency class Lookup.
 */
public class CoreJavaPluginLoader implements PluginLoader {
	
	private final AtomicInteger loaderID = new AtomicInteger(); // id for the next class loader
	private final ReferenceQueue<CoreJavaClassLoader> queue;
	private final Map<Integer, LoaderRef> loaders;
	
	public CoreJavaPluginLoader() {
		loaders = new ConcurrentHashMap<>();
		queue = new ReferenceQueue<>();
	};

	@Override
	public boolean canLoad(File file) {
		if (!file.exists() || file.isDirectory()) 
			return false;
		if (!file.getPath().endsWith(".jar")) 
			return false;
		Configuration info;
		try {
			info = getInfo(file);
		} catch (IOException e) {
			return false;
		} catch (RuntimeException e) { // e.g. malformed plugin info
			Atlas.getLogger().error("Unable to read plugin info of: " + file.getPath(), e);
			return false;
		}
		if (info == null)
			return false;
		String loader = info.getString("loader");
		return loader == null || loader.equals(getClass().getName());
	}

	@Override
	public Plugin load(File file) throws IOException {
		CorePrototypeJavaPlugin prototype = preparePlugin(file);
		if (prototype == null)
			throw new IOException("File is not a plugin that can be loaded by this loader: " + file.getPath());
		return prototype.create();
	}
	
	CoreJavaClassLoader internalLoad(CorePrototypeJavaPlugin prototype) throws IOException {
		removeStaleLoaders();
		var loader = new CoreJavaClassLoader(nextLoaderID(), prototype, getClass().getClassLoader()); // releases its jar if creation fails
		var ref = new LoaderRef(loader.getID(), loader, queue);
		loaders.put(ref.id, ref);
		return loader;
	}

	/**
	 * Removes the class loader from class lookup, closes it and monitors it and its plugin for leaks
	 * @param loader to destroy
	 * @param description of the plugin
	 */
	void internalDestroy(CoreJavaClassLoader loader, String description) {
		removeStaleLoaders();
		LoaderRef ref = loaders.remove(loader.getID());
		if (ref != null)
			ref.clear(); // closed below no need to enqueue
		try {
			loader.close();
		} catch (IOException e) {
			Atlas.getLogger().error("Failed to close class loader of plugin: " + description, e);
		}
		ResourceLeaks.monitor(loader.getPlugin(), "Plugin: " + description);
		ResourceLeaks.monitor(loader, "ClassLoader of plugin: " + description);
	}
	
	private int nextLoaderID() {
		return loaderID.getAndIncrement();
	}
	

	@Override
	public CorePrototypeJavaPlugin preparePlugin(File file) throws IOException {
		removeStaleLoaders();
		Objects.requireNonNull(file, "file");
		if (!file.exists())
			throw new FileNotFoundException("File does not exist: " + file.getPath());
		if (!file.isFile())
			throw new IllegalArgumentException("The file is not a valid file: " + file.getPath());
		Configuration info = getInfo(file);
		if (info == null)
			return null;
		String loaderName = info.getString("loader");
		if (loaderName != null && !loaderName.equals(getClass().getName()))
			return null;
		return new CorePrototypeJavaPlugin(this, file, info);
	}

	/**
	 * Returns the atlas-plugin info of a jar file
	 * @param file the jar file
	 * @return info as {@link Configuration} or null if not present
	 * @throws IOException
	 */
	@Nullable
	private Configuration getInfo(File file) throws IOException {
		try (JarFile jar = new JarFile(file)) {
			JarEntry entry = jar.getJarEntry("atlas-plugin.yml");
			if (entry == null) { 
				return null;
			}
			try (InputStream in = jar.getInputStream(entry)) {
				return YamlConfigurationFactory.INSTANCE.load(in);
			}
		}
	}

	Class<?> getClassByName(String name, CoreJavaClassLoader source) {
		Class<?> clazz = null;
		for (var ref : loaders.values()) {
			var loader = ref.get();
			if (loader == null || loader == source)
				continue;
			try {
				clazz = loader.findPluginClass(name);
			} catch(ClassNotFoundException e) {
				// ignored loader failed to read class data
			}
			if (clazz != null) 
				return clazz;
		}
		return null;
	}
	
	/**
	 * Removes class loaders that were collected without being destroyed.
	 * Their jars are released by the jars own cleaner.
	 */
	private void removeStaleLoaders() {
		LoaderRef ref = null;
		while ((ref = (LoaderRef) queue.poll()) != null) {
			loaders.remove(ref.id, ref);
		}
	}

	private static final class LoaderRef extends WeakReference<CoreJavaClassLoader> {

		private final int id;

		public LoaderRef(int id, CoreJavaClassLoader referent, ReferenceQueue<CoreJavaClassLoader> queue) {
			super(referent, queue);
			this.id = id;
		}

	}

}
