package de.atlasmc.core.network.io.request;

import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Function;

import de.atlasmc.cache.CacheHolder;
import de.atlasmc.cache.Caching;
import de.atlasmc.io.codec.StreamCodec;
import de.atlasmc.network.AtlasNetwork;
import de.atlasmc.network.io.protocol.AbstractPacketDataRequest;
import de.atlasmc.network.io.protocol.ServerboundDataRequest;
import de.atlasmc.network.io.protocol.ServerboundDataResponse;
import de.atlasmc.network.io.request.NetworkType;
import de.atlasmc.network.io.request.RegisteredType;
import de.atlasmc.network.io.request.RequestAction;
import de.atlasmc.network.io.request.RequestException;
import de.atlasmc.network.io.request.RequestHandler;
import de.atlasmc.network.io.request.RequestManager;
import de.atlasmc.network.io.request.RequestTimeoutException;
import de.atlasmc.network.io.request.ResponseStatus;
import de.atlasmc.plugin.Plugin;
import de.atlasmc.plugin.PluginHandle;
import de.atlasmc.util.AtlasUtil;
import de.atlasmc.util.ConcurrentLinkedList;
import de.atlasmc.util.ConcurrentLinkedList.LinkedListIterator;
import de.atlasmc.util.Triple;
import de.atlasmc.util.concurrent.future.Future;
import it.unimi.dsi.fastutil.ints.Int2ObjectMap;
import it.unimi.dsi.fastutil.ints.Int2ObjectMaps;
import it.unimi.dsi.fastutil.ints.Int2ObjectOpenHashMap;
import it.unimi.dsi.fastutil.ints.Int2ReferenceMap;
import it.unimi.dsi.fastutil.ints.Int2ReferenceMaps;
import it.unimi.dsi.fastutil.ints.Int2ReferenceOpenHashMap;
import it.unimi.dsi.fastutil.objects.Reference2IntMap;
import it.unimi.dsi.fastutil.objects.Reference2IntMaps;
import it.unimi.dsi.fastutil.objects.Reference2IntOpenHashMap;

public class CoreRequestManager implements RequestManager, CacheHolder {

	private final Map<NetworkType<?>, RegisteredType<?>> registeredTypes;
	private final Int2ObjectMap<RegisteredType<?>> typeByID;
	private final Int2ObjectMap<CoreRequestFuture<?>> transactionFutures;
	private final Map<Triple<Object, RequestAction, NetworkType<?>>, CoreRequestFuture<?>> keyedFuture;
	private final ConcurrentLinkedList<CoreRequestFuture<?>> timeoutQueue;
	private final LinkedListIterator<CoreRequestFuture<?>> timeoutIter;
	private final AtomicInteger transactionID = new AtomicInteger();
	
	public CoreRequestManager() {
		this.timeoutQueue = new ConcurrentLinkedList<>();
		this.timeoutIter = timeoutQueue.iterator();
		this.transactionFutures = Int2ObjectMaps.synchronize(new Int2ObjectOpenHashMap<>());
		this.typeByID = Int2ObjectMaps.synchronize(new Int2ObjectOpenHashMap<>());
		this.keyedFuture = new ConcurrentHashMap<>();
		this.registeredTypes = new ConcurrentHashMap<>();
		Caching.register(this);
	}
	
	@Override
	public synchronized <Q, T> Future<T> request(NetworkType<Q> queryType, Q query, NetworkType<T> type, RequestAction action, int timeout) {
		Triple<Object, RequestAction, NetworkType<T>> key = Triple.of(query, action, type);
		@SuppressWarnings("unchecked")
		CoreRequestFuture<T> future = (CoreRequestFuture<T>) keyedFuture.get(key);
		if (future != null) {
			return future;
		}
		future = this.<T>createFuture(key, timeout, transactionID.getAndIncrement());
		try {
			var packet = new ServerboundDataRequest<T>();
			packet.type = type;
			packet.queryType = queryType;
			packet.query = query;
			packet.action = action;
			packet.transactionID = future.transactionID;
			AtlasNetwork.getMasterConnection().sendPacket(packet);
		} catch (Exception e) {
			future.complete(null, e);
		}
		return future;
	}
	
	@SuppressWarnings("unchecked")
	private <T> CoreRequestFuture<T> createFuture(Triple<Object, RequestAction, NetworkType<T>> key, int timeout, int transaction) {
		var future = new CoreRequestFuture<T>(key, System.currentTimeMillis() + timeout, transaction);
		transactionFutures.put(transaction, future);
		Object k = key;
		var present = keyedFuture.putIfAbsent((Triple<Object, RequestAction, NetworkType<?>>) k, future);
		if (present != null)
			return (CoreRequestFuture<T>) present;
		var iter = timeoutQueue.iterator();
		while (iter.hasNext()) {
			var next = iter.next();
			if (next.timeout >= future.timeout) {
				iter.addBefore(future);
				return future;
			}
		}
		timeoutQueue.add(future);
		return future;
	}

	@Override
	public void cleanUp() {
		var time = System.currentTimeMillis();
		timeoutIter.reset();
		while (timeoutIter.hasNext()) {
			var next = timeoutIter.next();
			var timeout = next.timeout;
			if (time < timeout)
				break;
			synchronized (next) { // synchronize over future to block completion
				if (next.isDone())
					continue;
				next.complete(null, new RequestTimeoutException());
				timeoutIter.remove();
			}
		}
		timeoutIter.reset();
	}

	@Override
	public void handleResponse(int transaction, ResponseStatus status, NetworkType<?> type, Object response) {
		@SuppressWarnings("unchecked")
		var handler = (RequestHandler<Object>) registeredTypes.get(type);
		if (handler == null)
			throw new RequestException("No handler present for type: " + type);
		if (response != null)
			AtlasUtil.requireInstance(handler.getType(), response);
		handler.handle(response);
		if (transaction == -1) {
			handler.handle(response);
			return;
		}
		@SuppressWarnings("unchecked")
		var future = (CoreRequestFuture<Object>) transactionFutures.remove(transaction);
		if (future == null)
			throw new RequestException("Invalid transaction id: " + transaction);
		keyedFuture.remove(future.key, future);
		timeoutQueue.remove(future);
		handler.handle(response);
		future.complete(response);
	}

	@Override
	public <T> Future<Boolean> unregister(NetworkType<T> type) {
		// TODO Auto-generated method stub
		throw new UnsupportedOperationException("Unimplemented method 'unregister'");
	}

	@Override
	public Future<Boolean> unregisterPlugin(Plugin plugin) {
		// TODO Auto-generated method stub
		throw new UnsupportedOperationException("Unimplemented method 'unregisterPlugin'");
	}

	@Override
	public Future<Boolean> unregisterPluginHandle(PluginHandle handle) {
		// TODO Auto-generated method stub
		throw new UnsupportedOperationException("Unimplemented method 'unregisterPluginHandle'");
	}

	@Override
	public <T> Future<RegisteredType<T>> register(PluginHandle handle, NetworkType<T> type, RequestHandler<T> handler) {
		// TODO Auto-generated method stub
		throw new UnsupportedOperationException("Unimplemented method 'register'");
	}

	@SuppressWarnings("unchecked")
	@Override
	public <T> RegisteredType<T> getType(NetworkType<T> type) {
		return (RegisteredType<T>) registeredTypes.get(type);
	}

	@Override
	public RegisteredType<?> getType(int id) {
		return typeByID.get(id);
	}

	@Override
	public <T> void push(NetworkType<T> type, T data) {
		requireType(type);
		var packet = new ServerboundDataResponse<T>();
		packet.data = data;
		packet.transactionID = -1;
		packet.status = ResponseStatus.PUSH;
		packet.type = type;
	}
	
	private <T> RegisteredType<T> requireType(NetworkType<T> type) {
		Objects.requireNonNull(type, "type");
		@SuppressWarnings("unchecked")
		var registered = (RegisteredType<T>) registeredTypes.get(type);
		if (registered == null)
			throw new RequestException("Unregistered type: " + type.getNamespacedKey());
		return registered;
	}

}
