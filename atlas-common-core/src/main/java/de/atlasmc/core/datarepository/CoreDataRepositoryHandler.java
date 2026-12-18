package de.atlasmc.core.datarepository;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;

import de.atlasmc.NamespacedKey;
import de.atlasmc.datarepository.CacheRepository;
import de.atlasmc.datarepository.DataRepositoryHandler;
import de.atlasmc.datarepository.LocalRepository;
import de.atlasmc.datarepository.Repository;
import de.atlasmc.datarepository.RepositoryEntry;
import de.atlasmc.datarepository.RepositoryNamespace;
import de.atlasmc.util.concurrent.future.CompletableFuture;
import de.atlasmc.util.concurrent.future.CompleteFuture;
import de.atlasmc.util.concurrent.future.Future;
import de.atlasmc.util.concurrent.future.FutureListener;

public class CoreDataRepositoryHandler implements DataRepositoryHandler {
	
	private final CacheRepository cache;
	private final Map<String, LocalRepository> localRepos;
	private final Map<String, Repository> remotes;
	private final Map<String, Repository> repoByNamespace;
	private final Map<UUID, Repository> repoByUUID;
	
	public CoreDataRepositoryHandler(CacheRepository cache) {
		this.cache = Objects.requireNonNull(cache, "cache");
		localRepos = new ConcurrentHashMap<>();
		remotes = new ConcurrentHashMap<>();
		repoByNamespace = new ConcurrentHashMap<>();
		repoByUUID = new ConcurrentHashMap<>();
	}

	@Override
	public CacheRepository getCache() {
		return cache;
	}

	@Override
	public Collection<LocalRepository> getLocalRepos() {
		return localRepos.values();
	}

	@Override
	public Collection<Repository> getRemoteRepos() {
		return remotes.values();
	}
	
	@Override
	public Future<RepositoryEntry> getEntry(NamespacedKey key, boolean load) {
		Objects.requireNonNull(key, "key");
		try {
			if (key.hasChildKey()) {
				NamespacedKey repoKey = key.getChildKey();
				Repository repo = getRepo(key.namespace());
				return repo != null ? repo.getEntry(repoKey) : CompleteFuture.getNullFuture();
			}
			RepositoryEntry entry = getLocal(key);
			if (entry != null)
				return new CompleteFuture<>(entry);
			if (!load)
				return CompleteFuture.getNullFuture();
			return getRemote(key);
		} catch (RuntimeException e) {
			return new CompleteFuture<>(e);
		}
	}
	
	private Future<RepositoryEntry> getRemote(NamespacedKey key) {
		Repository repo = repoByNamespace.get(key.namespace());
		if (repo == null)
			return CompleteFuture.getNullFuture();
		return repo.getEntry(key);
	}
	
	private RepositoryEntry getLocal(NamespacedKey key) {
		for (LocalRepository local : localRepos.values()) {
			if (local.getNamespace(key.namespace()) == null)
				continue;
			var entry = local.getLocalEntry(key);
			if (entry != null)
				return entry;
		}
		return cache.getLocalEntry(key);
	}
	
	@Override
	public void addRepo(Repository repo) {
		if (repo == null)
			throw new IllegalArgumentException("Repo can not be null!");
		if (repo instanceof LocalRepository local) {
			if (localRepos.putIfAbsent(repo.getName(), local) != null)
				return;
		} else if (remotes.putIfAbsent(repo.getName(), repo) != null) {
			return;
		}	
		Collection<? extends RepositoryNamespace> namespaces = repo.getNamespaces();
		for (RepositoryNamespace namespace : namespaces)
			repoByNamespace.putIfAbsent(namespace.getNamespace(), repo);
		repoByUUID.put(repo.getUUID(), repo);
	}

	@Override
	public void removeRepo(Repository repo) {
		Objects.requireNonNull(repo, "repo");
		if (repo instanceof LocalRepository local) {
			if (!localRepos.remove(repo.getName(), local))
				return;
		} else if (!remotes.remove(repo.getName(), repo)) {
			return;
		}
		Collection<? extends RepositoryNamespace> namespaces = repo.getNamespaces();
		for (RepositoryNamespace namespace : namespaces)
			repoByNamespace.remove(namespace.getNamespace(), repo);
		repoByUUID.remove(repo.getUUID(), repo);
	}
	
	/**
	 * Returns a future of all present entries of the given keys.
	 * Keys that are not present or failed to load are not contained in the result.
	 */
	@Override
	public Future<Collection<RepositoryEntry>> getEntries(Collection<NamespacedKey> keys) {
		Objects.requireNonNull(keys, "keys");
		final List<RepositoryEntry> entries = new ArrayList<>(keys.size());
		if (keys.isEmpty())
			return new CompleteFuture<>(entries);
		final AtomicInteger waiting = new AtomicInteger(keys.size());
		final CompletableFuture<Collection<RepositoryEntry>> futureAll = new CompletableFuture<>();
		final FutureListener<RepositoryEntry> listener = (future) -> {
			synchronized (entries) {
				if (future.isSuccess()) {
					RepositoryEntry futureEntry = future.resultNow();
					if (futureEntry != null)
						entries.add(futureEntry);
				}
			}
			if (waiting.decrementAndGet() == 0)
				futureAll.complete(entries);
		};
		for (NamespacedKey key : keys)
			getEntry(key, true).setListener(listener);
		return futureAll;
	}

	@Override
	public Future<RepositoryEntry> getEntry(NamespacedKey key) {
		return getEntry(key, true);
	}

	@Override
	public LocalRepository getLocalRepo(String name) {
		return localRepos.get(name);
	}

	@Override
	public Repository getRepo(String name) {
		Repository repo = localRepos.get(name);
		if (repo != null)
			return repo;
		return remotes.get(name);
	}
	
	@Override
	public Repository getRepo(UUID uuid) {
		return repoByUUID.get(uuid);
	}

	@Override
	public void addRepos(Collection<Repository> repositories) {
		for (Repository repo : repositories)
			addRepo(repo);
	}

}
