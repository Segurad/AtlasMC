package de.atlasmc.core.plugin;

import java.io.IOException;
import java.io.InputStream;
import java.lang.reflect.InvocationTargetException;
import java.net.URL;
import java.net.URLClassLoader;
import java.security.CodeSigner;
import java.security.CodeSource;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.jar.JarEntry;
import java.util.jar.JarFile;
import java.util.jar.Manifest;

import de.atlasmc.log.Log;
import de.atlasmc.log.Logging;
import de.atlasmc.monitoring.ResourceLeaks;
import de.atlasmc.plugin.JavaPlugin;
import de.atlasmc.plugin.PluginException;

public class CoreJavaClassLoader extends URLClassLoader {

	static {
		ClassLoader.registerAsParallelCapable();
	}

	private final int id;
	private final URL url;
	private final JarFile jar;
	private final Manifest manifest;
	private final JavaPlugin plugin;
	private final Map<String, Class<?>> classCache;
	private final CoreJavaPluginLoader loader;
	
	public CoreJavaClassLoader(int id, CorePrototypeJavaPlugin prototype, ClassLoader parent) throws IOException {
		super(new URL[] { prototype.getFile().toURI().toURL() }, parent);
		this.id = id;
		this.url = prototype.getFile().toURI().toURL();
		this.jar = new JarFile(prototype.getFile());
		this.classCache = new ConcurrentHashMap<>();
		this.loader = prototype.getLoader();
		try {
			this.manifest = jar.getManifest();
			this.plugin = createPlugin(prototype);
		} catch (Throwable t) { // release the jar and monitor classes that may be leaked by the failed creation
			try {
				close();
			} catch (IOException e) {
				t.addSuppressed(e);
			}
			ResourceLeaks.monitor(this, "ClassLoader of failed plugin: " + prototype);
			throw t;
		}
	}

	private JavaPlugin createPlugin(CorePrototypeJavaPlugin prototype) {
		Class<?> mainClass = null;
		final String main = prototype.getPluginInfo().getString("main");
		try {
			mainClass = Class.forName(main, true, this);
		} catch (ClassNotFoundException e) {
			throw new PluginException("Main class not found: " + main + "!", e);
		}
		if (!JavaPlugin.class.isAssignableFrom(mainClass))
			throw new PluginException("Main class is not assignable from JavaPlugin!");
		final JavaPlugin plugin;
		try {
			plugin = (JavaPlugin) mainClass.getDeclaredConstructor().newInstance();
		} catch (InstantiationException | IllegalAccessException | IllegalArgumentException | InvocationTargetException
				| NoSuchMethodException | SecurityException e) {
			throw new PluginException("Unable to instanciate Plugin!", e);
		}
		Log logger = Logging.getLogger(plugin.getName(), "Plugin");
		plugin.init(prototype, logger);
		return plugin;
	}

	/**
	 * Closes this class loader and the plugins jar.
	 * Classes that are not loaded yet can not be loaded afterwards.
	 */
	@Override
	public void close() throws IOException {
		try {
			super.close();
		} finally {
			jar.close();
		}
	}
	
	@Override
	protected Class<?> findClass(String name) throws ClassNotFoundException {
		Class<?> clazz = findPluginClass(name); // own classes first to avoid shadowing by other plugins
		if (clazz != null)
			return clazz;
		clazz = loader.getClassByName(name, this); // try find in other plugins
		if (clazz != null)
			return clazz;
		throw new ClassNotFoundException(name);
	}

	/**
	 * Returns the class with the given name if it is contained in this plugins jar.
	 * Only acquires the class loading lock if the class is present in the jar,
	 * so lookups from other plugin class loaders can not deadlock.
	 * @param name of the class
	 * @return class or null if not contained in this jar
	 * @throws ClassNotFoundException if the class data could not be read
	 */
	Class<?> findPluginClass(String name) throws ClassNotFoundException {
		Class<?> clazz = classCache.get(name);
		if (clazz != null)
			return clazz; // this cache contained the class
		String path = name.replace('.', '/').concat(".class");
		final JarEntry entry;
		try {
			entry = jar.getJarEntry(path);
		} catch (IllegalStateException e) { // jar closed because the plugin was destroyed
			throw new ClassNotFoundException(name, e);
		}
		if (entry == null)
			return null;
		synchronized (getClassLoadingLock(name)) {
			clazz = classCache.get(name);
			if (clazz != null)
				return clazz;
			clazz = findLoadedClass(name);
			if (clazz == null) {
				final byte[] classData;
				try (InputStream in = jar.getInputStream(entry)) {
					classData = in.readAllBytes();
				} catch (IOException | IllegalStateException e) { // illegal state if the jar was closed
					throw new ClassNotFoundException(name, e);
				}
				int index = name.lastIndexOf('.');
				if (index != -1)
					definePackage(name.substring(0, index));
				// define class (code signers are only available after the entry was fully read)
				CodeSigner[] signer = entry.getCodeSigners();
				CodeSource source = new CodeSource(url, signer);
				clazz = defineClass(name, classData, 0, classData.length, source);
			}
			classCache.put(name, clazz); // add class to cache for further use
		}
		return clazz;
	}

	private void definePackage(String packageName) {
		if (getDefinedPackage(packageName) != null)
			return;
		try {
			if (this.manifest != null)
				definePackage(packageName, manifest, url);
			else
				definePackage(packageName, null, null, null, null, null, null, null);
		} catch (IllegalArgumentException e) {
			// package was defined concurrently
			if (getDefinedPackage(packageName) == null)
				throw e;
		}
	}

	public JavaPlugin getPlugin() {
		return plugin;
	}

	public int getID() {
		return id;
	}

}
