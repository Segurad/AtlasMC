package de.atlasmc.network.io.request;

import java.util.UUID;

import de.atlasmc.plugin.AsyncPluginDataHolder;
import de.atlasmc.plugin.PluginHandle;
import de.atlasmc.util.annotation.NotNull;
import de.atlasmc.util.annotation.Nullable;
import de.atlasmc.util.concurrent.future.Future;

/**
 * Manager for requesting data from the Network and handling updates.
 * 
 */
public interface RequestManager extends AsyncPluginDataHolder {
	
	public static int DEFAULT_TIMEOUT = Integer.getInteger("de.atlasmc.network.requestmanager.defaultTimeout", 60000);
	
	@NotNull
	<Q, T> Future<T> request(NetworkType<Q> queryType, Q query, NetworkType<T> type, RequestAction action, int timeout);
	
	@NotNull
	default <T> Future<T> request(String query, NetworkType<T> type, RequestAction action, int timeout) {
		return request(NetworkType.STRING, query, type, action, timeout);
	}
	
	@NotNull
	default <T> Future<T> request(UUID query, NetworkType<T> type, RequestAction action, int timeout) {
		return request(NetworkType.UUID, query, type, action, timeout);
	}
	
	@NotNull
	default <T> Future<T> request(Integer query, NetworkType<T> type, RequestAction action, int timeout) {
		return request(NetworkType.INT, query, type, action, timeout);
	}
	
	@NotNull
	default <Q, T> Future<T> request(NetworkType<Q> queryType, Q query, NetworkType<T> type, RequestAction action) {
		return request(queryType, query, type, action, DEFAULT_TIMEOUT);
	}
	
	@NotNull
	default <T> Future<T> request(String query, NetworkType<T> type, RequestAction action) {
		return request(query, type, action, DEFAULT_TIMEOUT);
	}
	
	@NotNull
	default <T> Future<T> request(UUID query, NetworkType<T> type, RequestAction action) {
		return request(query, type, action, DEFAULT_TIMEOUT);
	}
	
	@NotNull
	default <T> Future<T> request(Integer query, NetworkType<T> type, RequestAction action) {
		return request(query, type, action, DEFAULT_TIMEOUT);
	}
	
	@NotNull
	default <Q, T> Future<T> request(NetworkType<Q> queryType, Q query, NetworkType<T> type) {
		return request(queryType, query, type, RequestAction.REQUEST, DEFAULT_TIMEOUT);
	}
	
	@NotNull
	default <T> Future<T> request(String query, NetworkType<T> type) {
		return request(query, type, RequestAction.REQUEST, DEFAULT_TIMEOUT);
	}
	
	@NotNull
	default <T> Future<T> request(UUID query, NetworkType<T> type) {
		return request(query, type, RequestAction.REQUEST, DEFAULT_TIMEOUT);
	}
	
	@NotNull
	default <T> Future<T> request(Integer query, NetworkType<T> type) {
		return request(query, type, RequestAction.REQUEST, DEFAULT_TIMEOUT);
	}
	
	@NotNull
	<T> void push(NetworkType<T> type, T data);
	
	/**
	 * Tries to register the given type with the given handler
	 * @param <T>
	 * @param type
	 * @param handler
	 * @return future
	 */
	@NotNull
	<T> Future<RegisteredType<T>> register(PluginHandle handle, NetworkType<T> type, RequestHandler<T> handler);
	
	@Nullable
	<T> RegisteredType<T> getType(NetworkType<T> type);
	
	@Nullable
	RegisteredType<?> getType(int id);
	
	@NotNull
	<T> Future<Boolean> unregister(NetworkType<T> type);
	
	void handleResponse(int transaction, ResponseStatus status, NetworkType<?> type, Object response);

}
