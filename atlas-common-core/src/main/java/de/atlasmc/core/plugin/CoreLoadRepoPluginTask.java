package de.atlasmc.core.plugin;

import java.io.File;
import java.io.IOException;
import java.nio.file.Path;
import java.util.Collection;
import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;
import java.util.Map.Entry;
import java.util.concurrent.ExecutionException;
import de.atlasmc.Atlas;
import de.atlasmc.NamespacedKey;
import de.atlasmc.datarepository.DataRepositoryHandler;
import de.atlasmc.datarepository.RepositoryEntry;
import de.atlasmc.log.Log;
import de.atlasmc.plugin.Plugin;
import de.atlasmc.plugin.PluginException;
import de.atlasmc.util.FileUtils;
import de.atlasmc.util.concurrent.future.CumulativeFuture;
import de.atlasmc.util.annotation.NotNull;
import de.atlasmc.util.concurrent.future.CompletableFuture;
import de.atlasmc.util.concurrent.future.CompleteFuture;
import de.atlasmc.util.concurrent.future.Future;

public class CoreLoadRepoPluginTask implements CorePluginManagerTask {

	private final CorePluginManager manager;
	private final Log log;
	private final Map<NamespacedKey, CompletableFuture<Plugin>> entryFutures;
	private final Object pluginLock;
	
	public CoreLoadRepoPluginTask(CorePluginManager manager, Map<NamespacedKey, CompletableFuture<Plugin>> entryFutures, Object pluginLock) {
		this.manager = manager;
		this.entryFutures = entryFutures;
		this.pluginLock = pluginLock;
		log = manager.getLogger();
	}

	@Override
	public void run() {
		try {
			process();
		} catch (RuntimeException e) {
			failPending(e);
			throw e;
		}
		failPending(null);
	}

	@Override
	public void abort(Throwable cause) {
		failPending(cause);
	}

	private void process() {
		Map<NamespacedKey, Future<RepositoryEntry>> entries = fetchEntries();
		if (entries.isEmpty())
			return;
		entries = makeAvailable(entries);
		if (entries.isEmpty())
			return;
		Path tempDir = new File(Atlas.getTempDir(), "plugins/").toPath().toAbsolutePath().normalize();
		Map<File, CompletableFuture<Plugin>> files = new HashMap<>(entries.size());
		for (Entry<NamespacedKey, Future<RepositoryEntry>> entry : entries.entrySet()) {
			Future<RepositoryEntry> future = entry.getValue();
			RepositoryEntry repoEntry = future.resultNow();
			try {
				// each entry is copied to its own directory so entries with equal file names do not collide
				NamespacedKey key = repoEntry.getNamespacedKey();
				Path entryDir = FileUtils.ensureSecurePath(tempDir, key.namespace() + "/" + key.key());
				File file = FileUtils.ensureSecurePath(entryDir, repoEntry.getRoot()).toFile();
				if (manager.getRegisteredPlugin(file) == null) // do not override the jar of a loaded plugin
					repoEntry.copyTo(entryDir.toFile());
				files.put(file, entryFutures.get(entry.getKey()));
			} catch (IOException | RuntimeException e) {
				NamespacedKey key = entry.getKey();
				String msg = "Failed to copy repository entry to temp dir for plugin: " + key;
				log.error(msg, e);
				entryFutures.get(key).complete(null, new PluginException(msg, e));
			}
		}
		if (files.isEmpty())
			return;
		CoreLoadPluginTask task = new CoreLoadPluginTask(manager, files, pluginLock);
		task.run();
	}

	private Map<NamespacedKey, Future<RepositoryEntry>> makeAvailable(Map<NamespacedKey, Future<RepositoryEntry>> entries) {
		for (Entry<NamespacedKey, Future<RepositoryEntry>> entry : entries.entrySet()) {
			RepositoryEntry repoEntry = entry.getValue().resultNow();
			entry.setValue(repoEntry.makeAvailable());
		}
		if (!await(entries.values(), "Interruped while waiting for plugin repository entry data!"))
			return Map.of();
		removeFailed(entries, "Failed to load data for repositry entry: ");
		return entries;
	}

	@NotNull
	private Map<NamespacedKey, Future<RepositoryEntry>> fetchEntries() {
		DataRepositoryHandler handler = Atlas.getDataHandler();
		Map<NamespacedKey, Future<RepositoryEntry>> repoEntryFutures = new HashMap<>(entryFutures.size());
		for (NamespacedKey key : entryFutures.keySet()) {
			Future<RepositoryEntry> future;
			try {
				future = handler.getEntry(key);
			} catch (RuntimeException e) {
				future = new CompleteFuture<>(e);
			}
			repoEntryFutures.put(key, future);
		}
		if (!await(repoEntryFutures.values(), "Interruped while fetching plugin repository entries!"))
			return Map.of();
		removeFailed(repoEntryFutures, "Failed to request repositry entry: ");
		// remove entries that are not present
		Iterator<Entry<NamespacedKey, Future<RepositoryEntry>>> iter = repoEntryFutures.entrySet().iterator();
		while (iter.hasNext()) {
			Entry<NamespacedKey, Future<RepositoryEntry>> entry = iter.next();
			if (entry.getValue().resultNow() != null)
				continue;
			NamespacedKey key = entry.getKey();
			String msg = "Repository entry not found: " + key;
			log.error(msg);
			entryFutures.get(key).complete(null, new PluginException(msg));
			iter.remove();
		}
		return repoEntryFutures;
	}

	/**
	 * Waits for all given futures to be done
	 * @param futures to wait for
	 * @param interruptMsg message logged when interrupted
	 * @return false if interrupted
	 */
	private boolean await(Collection<Future<RepositoryEntry>> futures, String interruptMsg) {
		CumulativeFuture<RepositoryEntry> cumFuture = new CumulativeFuture<>(futures);
		try {
			cumFuture.get();
		} catch (InterruptedException e) {
			log.error(interruptMsg, e);
			Thread.currentThread().interrupt();
			return false;
		} catch (ExecutionException e) {
			// handled by checking the single futures
		}
		return true;
	}

	/**
	 * Removes all entries with failed futures and fails the corresponding plugin futures
	 */
	private void removeFailed(Map<NamespacedKey, Future<RepositoryEntry>> entries, String msgPrefix) {
		Iterator<Entry<NamespacedKey, Future<RepositoryEntry>>> iter = entries.entrySet().iterator();
		while (iter.hasNext()) {
			Entry<NamespacedKey, Future<RepositoryEntry>> entry = iter.next();
			Future<RepositoryEntry> value = entry.getValue();
			if (value.isSuccess())
				continue;
			NamespacedKey key = entry.getKey();
			String msg = msgPrefix + key;
			log.error(msg, value.cause());
			entryFutures.get(key).complete(null, new PluginException(msg, value.cause()));
			iter.remove();
		}
	}

	/**
	 * Completes all futures that are still pending after processing
	 * @param cause the exception that aborted processing or null
	 */
	private void failPending(Throwable cause) {
		for (Entry<NamespacedKey, CompletableFuture<Plugin>> entry : entryFutures.entrySet()) {
			CompletableFuture<Plugin> future = entry.getValue();
			if (future == null || future.isDone())
				continue;
			future.complete(null, new PluginException("Plugin was not loaded: " + entry.getKey(), cause));
		}
	}

}
