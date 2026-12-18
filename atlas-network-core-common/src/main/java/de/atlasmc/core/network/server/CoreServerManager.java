package de.atlasmc.core.network.server;

import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import java.util.function.Function;

import de.atlasmc.cache.Caching;
import de.atlasmc.cache.MapCache;
import de.atlasmc.network.AtlasNetwork;
import de.atlasmc.network.io.request.NetworkType;
import de.atlasmc.network.server.Server;
import de.atlasmc.network.server.ServerGroup;
import de.atlasmc.network.server.ServerManager;
import de.atlasmc.util.concurrent.future.CompleteFuture;
import de.atlasmc.util.concurrent.future.Future;

/**
 * Wrapper for master server manager
 */
public class CoreServerManager implements ServerManager {
	
	private static final Function<String, Future<ServerGroup>> loadGroup = CoreServerManager::internalLoadGroup;
	private static final Function<UUID, Future<Server>> loadServer = CoreServerManager::internalLoadServer;
	
	private final MapCache<String, ServerGroup> groups;
	private final MapCache<UUID, Server> server;
	
	private volatile ServerGroup fallback;
	
	public CoreServerManager() {
		this.groups = new MapCache<>();
		this.server = new MapCache<>();
		Caching.register(groups);
		Caching.register(server);
	}
	
	@Override
	public ServerGroup getFallBack() {
		return fallback;
	}
	
	@Override
	public Server getServer(UUID uuid) {
		return server.get(uuid);
	}
	
	@Override
	public ServerGroup getServerGroup(String name) {
		return groups.get(name);
	}

	@Override
	public Future<ServerGroup> loadServerGroup(String name) {
		return getOrLoad(name, groups, loadGroup);
	}

	@Override
	public Future<Server> loadServer(UUID uuid) {
		return getOrLoad(uuid, server, loadServer);
	}
	
	private synchronized <T, K> Future<T> getOrLoad(K key, Map<K, T> cache, Function<K, Future<T>> loader) {
		Objects.requireNonNull(key);
		var val = cache.get(key);
		if (val != null)
			return CompleteFuture.of(val);
		return loader.apply(key);
	}
	
	private static Future<ServerGroup> internalLoadGroup(String name) {
		return AtlasNetwork.getRequestManager().request(name, NetworkType.SERVER_GROUP);
	}
	
	private static Future<Server> internalLoadServer(UUID uuid) {
		return AtlasNetwork.getRequestManager().request(uuid, NetworkType.SERVER);
	}

}
