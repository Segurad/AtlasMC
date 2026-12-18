package de.atlasmc.cache;

import de.atlasmc.util.annotation.InternalAPI;
import de.atlasmc.util.annotation.ThreadSafe;

@ThreadSafe
public final class Caching {
	
	private static CacheHandler handler;
	
	private Caching() {}
	
	public static boolean register(CacheHolder holder) {
		return handler.register(holder);
	}
	
	public static boolean register(CacheHolder holder, int interval) {
		return handler.register(holder, interval);
	}
	
	public static boolean unregister(CacheHolder holder) {
		return handler.unregister(holder);
	}

	public static void cleanUpNow() {
		handler.cleanUpNow();
	}
	
	/**
	 * {@link CacheHandler#getDefaultInterval()}
	 */
	public static long getDefaultInterval() {
		return handler.getDefaultInterval();
	}
	
	/**
	 * {@link CacheHandler#setDefaultInterval(int)}
	 */
	public static void setDefaultInterval(int interval) {
		handler.setDefaultInterval(interval);
	}
	
	@InternalAPI
	public static void init(CacheHandler handler) {
		if (handler == null)
			throw new IllegalArgumentException("Handler can not be null!");
		if (Caching.handler != null)
			throw new IllegalStateException("Cache already initialized!");
		synchronized (Caching.class) {
			if (Caching.handler != null)
				throw new IllegalStateException("Cache already initialized!");
			Caching.handler = handler;
		}
	}
	
}
