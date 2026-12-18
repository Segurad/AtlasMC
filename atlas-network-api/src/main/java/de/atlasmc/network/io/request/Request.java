package de.atlasmc.network.io.request;

import de.atlasmc.util.annotation.NotNull;

public interface Request<T> {

	@NotNull
	Object query();
	
	NetworkType<?> queryType();
	
	@NotNull
	NetworkType<T> type();
	
	@NotNull
	RequestAction action();
	
}
