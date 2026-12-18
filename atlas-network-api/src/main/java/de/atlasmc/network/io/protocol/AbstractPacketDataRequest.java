package de.atlasmc.network.io.protocol;

import de.atlasmc.io.AbstractPacket;
import de.atlasmc.network.io.request.NetworkType;
import de.atlasmc.network.io.request.Request;
import de.atlasmc.network.io.request.RequestAction;
import de.atlasmc.util.annotation.NotNull;
import de.atlasmc.util.annotation.Nullable;

public abstract class AbstractPacketDataRequest<T> extends AbstractPacket implements Request<T> {
	
	/**
	 * Type for the query. May be null for no specific query.
	 */
	@Nullable
	public NetworkType<?> queryType;
	/**
	 * Query object.
	 * May only be null of the query type is null
	 */
	@Nullable
	public Object query;
	/**
	 * Requested type
	 */
	@NotNull
	public NetworkType<T> type;
	/**
	 * id of the transaction the server should respond with the same id may be -1 for no specific transaction.
	 */
	public int transactionID = -1;
	/**
	 * Action for this request
	 */
	@NotNull
	public RequestAction action;
	
	@Override
	public Object query() {
		return query;
	}
	
	@Override
	public NetworkType<?> queryType() {
		return queryType;
	}
	
	@Override
	public NetworkType<T> type() {
		return type;
	}
	
	@Override
	public RequestAction action() {
		return action;
	}
	
}
