package de.atlasmc.core.plugin;

import de.atlasmc.log.Log;
import de.atlasmc.plugin.Plugin;
import de.atlasmc.plugin.PluginException;
import de.atlasmc.util.concurrent.future.CompletableFuture;

final class CoreUnloadPluginTask implements CorePluginManagerTask {

	private final CorePluginManager manager;
	private final CoreRegisteredPlugin plugin;
	private final boolean force;
	private final CompletableFuture<Boolean> future;

	public CoreUnloadPluginTask(CorePluginManager manager, CompletableFuture<Boolean> future, CoreRegisteredPlugin plugin, boolean force) {
		this.manager = manager;
		this.plugin = plugin;
		this.force = force;
		this.future = future;
	}

	@Override
	public void run() {
		Log log = manager.getLogger();
		if (manager.getRegisteredPlugin(plugin.prototype.getName()) != plugin) {
			future.complete(true);
			log.debug("Tried to unload plugin ({}) wasn't registered anymore", plugin.prototype.toString());
			return;
		}
		if (!plugin.beginUnload(force)) { // rejects new locks from now on
			future.complete(false);
			log.debug("Tried to unload plugin ({}) but was still alive", plugin.prototype.toString());
			return;
		}
		if (force) {
			// unload plugins depending on this plugin first
			for (CoreRegisteredPlugin depending : plugin.getDepending()) {
				CompletableFuture<Boolean> dependingFuture = new CompletableFuture<>();
				new CoreUnloadPluginTask(manager, dependingFuture, depending, true).run();
				if (dependingFuture.isSuccess() && Boolean.TRUE.equals(dependingFuture.resultNow()))
					continue;
				PluginException ex = new PluginException("Unable to unload depending plugin: " + depending.prototype + " of plugin: " + plugin.prototype, dependingFuture.cause());
				log.error(ex);
				plugin.endUnload();
				future.complete(false, ex);
				return;
			}
		}
		Plugin pl = plugin.prototype.getPlugin();
		PluginException error = null;
		try {
			pl.disable();
		} catch (Exception e) {
			error = new PluginException("Error while disabling plugin: " + plugin.prototype, e);
			log.error(error);
			if (!force) { // keep plugin registered, it may be retried or forced
				plugin.endUnload();
				future.complete(false, error);
				return;
			}
		}
		try {
			pl.unload();
		} catch (Exception e) {
			error = new PluginException("Error while unloading plugin: " + plugin.prototype, e);
			log.error(error);
			if (!force) {
				plugin.endUnload();
				future.complete(false, error);
				return;
			}
		}
		manager.removePlugin(plugin);
		plugin.clearDependencies();
		plugin.clearDepending();
		plugin.clearLocks();
		plugin.setKeepLoaded(false);
		try {
			plugin.prototype.destroy(); // a new prototype is created if the plugin is loaded again
			log.debug("Plugin destroyed: {}", plugin.prototype);
		} catch (Exception e) {
			log.error(new PluginException("Error while destroying plugin: " + plugin.prototype, e));
		}
		future.complete(true); // errors of a forced unload are logged
	}

	@Override
	public void abort(Throwable cause) {
		if (!future.isDone())
			future.complete(false, cause);
	}

}
