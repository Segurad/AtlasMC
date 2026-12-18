package de.atlasmc.core.cache;

import java.lang.ref.WeakReference;

import de.atlasmc.cache.CacheHolder;

class CoreCacheHolderRef extends WeakReference<CacheHolder> {

	public final int interval;
	public volatile int nextExecution;
	
	public CoreCacheHolderRef(CacheHolder referent, int interval) {
		super(referent);
		this.interval = interval;
	}

}
