package de.atlasmc.network.io.request;

import java.util.concurrent.Future;

import de.atlasmc.IDHolder;
import de.atlasmc.io.codec.StreamCodec;
import de.atlasmc.plugin.PluginHandle;
import de.atlasmc.util.annotation.NotNull;

/**
 * Representation of a NetworkType registered on a {@link RequestManager}
 * RegisteredType
 * @param <T>
 */
public interface RegisteredType<T> extends IDHolder {
	
	@NotNull
	NetworkType<T> getType();
	
	@NotNull
	PluginHandle getPlugin();
	
	@NotNull
	StreamCodec<T> getCodec();
	
	@NotNull
	RequestHandler<T> getHandler();
	
	@NotNull
	RequestManager getManager();
	
	boolean isRegistered();
	
	@NotNull
	Future<Boolean> unregister();

}
