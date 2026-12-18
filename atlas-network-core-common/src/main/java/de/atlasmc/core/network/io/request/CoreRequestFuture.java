package de.atlasmc.core.network.io.request;

import de.atlasmc.network.io.request.NetworkType;
import de.atlasmc.network.io.request.RequestAction;
import de.atlasmc.util.Triple;
import de.atlasmc.util.concurrent.future.CompletableFuture;

public class CoreRequestFuture<V> extends CompletableFuture<V> {

	public final long timeout;
	public final int transactionID;
	public final Triple<Object, RequestAction, NetworkType<V>> key;
	
	public CoreRequestFuture(Triple<Object, RequestAction, NetworkType<V>> key, long timeout, int transaction) {
		this.timeout = timeout;
		this.transactionID = transaction;
		this.key = key;
	}
	
}
