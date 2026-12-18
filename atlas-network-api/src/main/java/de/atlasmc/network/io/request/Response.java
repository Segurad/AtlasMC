package de.atlasmc.network.io.request;

import de.atlasmc.util.annotation.NotNull;
import de.atlasmc.util.annotation.Nullable;

public interface Response<T> {
	
	@NotNull
	ResponseStatus status();
	
	@NotNull
	Response<T> status(ResponseStatus status);
	
	@Nullable
	T data();
	
	@NotNull
	Response<T> data(T data);
	
	@Nullable
	String message();
	
	@NotNull
	Response<T> message(String message);
	
	@Nullable
	NetworkType<T> type();
	
	@NotNull
	Response<T> type(NetworkType<T> type);

}
