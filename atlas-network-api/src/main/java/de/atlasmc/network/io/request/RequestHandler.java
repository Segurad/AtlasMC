package de.atlasmc.network.io.request;

import de.atlasmc.io.codec.StreamCodec;

public interface RequestHandler<T> {
	
	/**
	 * Handles the response of a request
	 * @param value
	 */
	void handle(T value);
	
	StreamCodec<T> getStreamCodec(NetworkType<T> type);
	
	void handleRequest(Request<T> request, Response<T> response);

}
