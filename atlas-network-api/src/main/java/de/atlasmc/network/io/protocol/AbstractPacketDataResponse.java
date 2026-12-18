package de.atlasmc.network.io.protocol;

import java.util.Objects;

import de.atlasmc.io.AbstractPacket;
import de.atlasmc.network.io.request.NetworkType;
import de.atlasmc.network.io.request.Response;
import de.atlasmc.network.io.request.ResponseStatus;
import de.atlasmc.util.annotation.NotNull;
import de.atlasmc.util.annotation.Nullable;

public abstract class AbstractPacketDataResponse<T> extends AbstractPacket implements Response<T> {
	
	/**
	 * Response data type. May be null in case a error status was send ({@link ResponseStatus#isError()}).
	 */
	@Nullable
	public NetworkType<T> type;
	/**
	 * Data for this response.
	 */
	@Nullable
	public T data;
	/**
	 * The transaction id of the response. -1 if status is {@link ResponseStatus#PUSH}.
	 */
	public int transactionID = -1;
	/**
	 * Status of the response.
	 */
	@NotNull
	public ResponseStatus status;
	/**
	 * Message for this response on failure for further detail ({@link ResponseStatus#isError()})
	 */
	@Nullable
	public String message;
	
	@Override
	public ResponseStatus status() {
		return status;
	}
	
	@Override
	public Response<T> status(ResponseStatus status) {
		this.status = Objects.requireNonNull(status, "status");
		return this;
	}
	
	@Override
	public T data() {
		return data;
	}
	
	@Override
	public Response<T> data(T data) {
		this.data = data;
		return this;
	}
	
	@Override
	public String message() {
		return message;
	}
	
	@Override
	public Response<T> message(String message) {
		this.message = message;
		return this;
	}
	
	@Override
	public NetworkType<T> type() {
		return null;
	}
	
	@Override
	public Response<T> type(NetworkType<T> type) {
		this.type = type;
		return this;
	}

}
