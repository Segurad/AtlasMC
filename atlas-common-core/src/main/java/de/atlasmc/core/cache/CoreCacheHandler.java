package de.atlasmc.core.cache;

import java.util.Objects;
import java.util.concurrent.atomic.AtomicBoolean;

import de.atlasmc.cache.CacheHandler;
import de.atlasmc.cache.CacheHolder;
import de.atlasmc.log.Log;
import de.atlasmc.util.ConcurrentLinkedList;
import de.atlasmc.util.ConcurrentLinkedList.LinkedListIterator;
import de.atlasmc.util.NumberConversion;
import de.atlasmc.util.ThreadWatchdog;

public class CoreCacheHandler implements CacheHandler {

	private static final int DEFAULT_INTERVAL;
	
	static {
		DEFAULT_INTERVAL = NumberConversion.toInt("de.atlasmc.cache.defaultCleanupInterval", 6000);
	}
	
	private volatile int defaultInterval = DEFAULT_INTERVAL;
	private final AtomicBoolean cleanUpNow = new AtomicBoolean();
	private volatile int lastTick;
	private final LinkedListIterator<CoreCacheHolderRef> iter;
	private final ConcurrentLinkedList<CoreCacheHolderRef> cacheQueue;
	private final Object lock = new Object();
	/**
	 * Guards registration so a holder can only be registered once
	 */
	private final Object registerLock = new Object();
	private final CoreCacheWorker worker;
	
	public CoreCacheHandler() {
		this.cacheQueue = new ConcurrentLinkedList<>();
		this.iter = cacheQueue.iterator();
		this.worker = new CoreCacheWorker(this);
		this.worker.start();
		ThreadWatchdog.watch(worker);
	}
	
	@Override
	public int getDefaultInterval() {
		return defaultInterval;
	}

	@Override
	public void setDefaultInterval(int interval) {
		this.defaultInterval = interval;
	}

	@Override
	public boolean register(CacheHolder holder) {
		return register(holder, defaultInterval);
	}

	@Override
	public boolean register(CacheHolder holder, int interval) {
		Objects.requireNonNull(holder, "holder");
		synchronized (registerLock) {
			LinkedListIterator<CoreCacheHolderRef> iter = cacheQueue.iterator();
			while (iter.hasNext()) {
				if (iter.next().refersTo(holder))
					return false; // already registered
			}
			CoreCacheHolderRef ref = new CoreCacheHolderRef(holder, interval);
			ref.nextExecution = lastTick + interval;
			cacheQueue.add(ref);
		}
		return true;
	}

	@Override
	public boolean unregister(CacheHolder holder) {
		synchronized (registerLock) {
			LinkedListIterator<CoreCacheHolderRef> iter = cacheQueue.iterator();
			while (iter.hasNext()) {
				var ref = iter.next();
				if (!ref.refersTo(holder))
					continue;
				ref.clear();
				iter.remove();
				return true;
			}
		}
		return false;
	}

	@Override
	public void cleanUpNow() {
		cleanUpNow.set(true);
	}
	
	protected boolean doCleanUp(final int tick) {	
		this.lastTick = tick;
		// a request made during this clean up is handled by the next one, a request without holders is dropped
		final boolean cleanUpNow = this.cleanUpNow.getAndSet(false);
		if (cacheQueue.isEmpty()) {
			return false;
		}
		synchronized (lock) {	
			if (cacheQueue.isEmpty()) {
				return false;
			}
			final Log log = worker.getLogger();
			final var iter = this.iter;
			iter.reset();
			while (iter.hasNext()) {
				var ref = iter.next();
				if (!cleanUpNow && ref.nextExecution - tick > 0) // overflow safe comparison
					continue;
				CacheHolder holder = ref.get();
				if (holder == null) {
					iter.remove();
					continue;
				}
				try {
					holder.cleanUp();
				} catch (Exception e) {
					log.error("Error while cache clean up!", e);
				}
				ref.nextExecution = tick + ref.interval;
			}
		}
		return true;
	}

}
