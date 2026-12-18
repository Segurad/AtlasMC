package de.atlasmc.core.monitoring;

import java.lang.management.GarbageCollectorMXBean;
import java.lang.management.ManagementFactory;
import java.lang.ref.ReferenceQueue;
import java.lang.ref.WeakReference;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.TimeUnit;

import de.atlasmc.log.Log;
import de.atlasmc.monitoring.ResourceLeakMonitor;

/**
 * Monitors resources by {@link WeakReference}s.
 * A resource is reported once if it is still reachable after its timeout elapsed and at least {@link #MIN_GC_RUNS} garbage collections did run since monitoring.
 * Requiring garbage collections avoids reports of resources that are unreachable but simply not collected yet.
 * If a reported resource is collected later this is logged as well.
 */
public class CoreResourceLeakMonitor implements ResourceLeakMonitor {

	/**
	 * Default time in seconds a resource may remain reachable before it is reported
	 */
	public static final Duration DEFAULT_TIMEOUT = Duration.ofSeconds(Math.max(1, Long.getLong("de.atlasmc.monitoring.leak.timeout", 300)));
	/**
	 * Minimum number of garbage collections since monitoring before a resource is reported.
	 * Counts all collections including young collections.
	 */
	public static final int MIN_GC_RUNS = Math.max(0, Integer.getInteger("de.atlasmc.monitoring.leak.minGCRuns", 3));
	/**
	 * Requests a garbage collection before reporting resources. Intended for debugging only.
	 * Has no effect if explicit garbage collection is disabled (-XX:+DisableExplicitGC).
	 */
	public static final boolean FORCE_GC = Boolean.getBoolean("de.atlasmc.monitoring.leak.forceGC");
	/**
	 * Interval in milliseconds resources are checked
	 */
	private static final long CHECK_INTERVAL = 10_000;

	private final Log log;
	private final ReferenceQueue<Object> queue = new ReferenceQueue<>();
	private final Set<LeakRef> refs = ConcurrentHashMap.newKeySet();
	private final List<GarbageCollectorMXBean> collectors = ManagementFactory.getGarbageCollectorMXBeans();
	private volatile Thread thread;

	public CoreResourceLeakMonitor(Log log) {
		this.log = Objects.requireNonNull(log, "log");
	}

	@Override
	public void monitor(Object resource, String description) {
		monitor(resource, description, DEFAULT_TIMEOUT);
	}

	@Override
	public void monitor(Object resource, String description, Duration timeout) {
		Objects.requireNonNull(resource, "resource");
		Objects.requireNonNull(description, "description");
		Objects.requireNonNull(timeout, "timeout");
		if (timeout.isNegative())
			throw new IllegalArgumentException("Timeout must be positive: " + timeout);
		long timeoutNanos;
		try {
			timeoutNanos = timeout.toNanos();
		} catch (ArithmeticException e) {
			timeoutNanos = Long.MAX_VALUE;
		}
		refs.add(new LeakRef(resource, queue, description, System.nanoTime(), timeoutNanos, gcCount()));
		ensureRunning();
	}

	@Override
	public Duration getDefaultTimeout() {
		return DEFAULT_TIMEOUT;
	}

	@Override
	public int getMonitoredCount() {
		return refs.size();
	}

	private void ensureRunning() {
		if (thread != null)
			return;
		synchronized (this) {
			if (thread != null)
				return;
			thread = Thread.ofPlatform().daemon().name("Atlas-ResourceLeak-Daemon").start(this::run);
		}
	}

	private void run() {
		long lastCheck = System.nanoTime();
		while (true) {
			try {
				LeakRef ref = (LeakRef) queue.remove(CHECK_INTERVAL);
				while (ref != null) {
					collected(ref);
					ref = (LeakRef) queue.poll();
				}
				long now = System.nanoTime();
				if (now - lastCheck < TimeUnit.MILLISECONDS.toNanos(CHECK_INTERVAL))
					continue;
				lastCheck = now;
				check();
			} catch (InterruptedException e) {
				// the monitor is never interrupted by atlas, ignore foreign interrupts to keep monitoring present resources
				log.warn("Resource leak monitor was interrupted, interrupt ignored!", e);
			} catch (Exception e) {
				log.error("Error while monitoring resource leaks!", e);
			}
		}
	}

	private void collected(LeakRef ref) {
		if (!refs.remove(ref) || !ref.reported)
			return;
		log.info("Previously reported resource was garbage collected: {} ({}s after monitoring)", ref.description, seconds(System.nanoTime() - ref.start));
	}

	private void check() {
		final long now = System.nanoTime();
		long gcCount = gcCount();
		List<LeakRef> due = null;
		for (LeakRef ref : refs) {
			if (ref.reported || now - ref.start < ref.timeout || ref.refersTo(null))
				continue;
			if (gcCount >= 0 && gcCount - ref.gcCount < MIN_GC_RUNS)
				continue;
			if (due == null)
				due = new ArrayList<>();
			due.add(ref);
		}
		if (due == null)
			return;
		if (FORCE_GC) {
			System.gc();
			gcCount = gcCount();
		}
		for (LeakRef ref : due) {
			if (ref.refersTo(null))
				continue; // collected and will be enqueued
			ref.reported = true;
			log.warn("Possible resource leak: {} is still reachable {}s after monitoring ({} garbage collections). "
					+ "Create a heap dump and inspect the paths to GC roots of this object to find the holder.",
					ref.description, seconds(now - ref.start), gcCount >= 0 ? gcCount - ref.gcCount : "unknown");
		}
	}

	/**
	 * Returns the total number of garbage collections or -1 if not available
	 * @return count or -1
	 */
	private long gcCount() {
		long count = -1;
		for (GarbageCollectorMXBean collector : collectors) {
			long collections = collector.getCollectionCount();
			if (collections < 0)
				continue;
			count = count < 0 ? collections : count + collections;
		}
		return count;
	}

	private static long seconds(long nanos) {
		return TimeUnit.NANOSECONDS.toSeconds(nanos);
	}

	private static final class LeakRef extends WeakReference<Object> {

		private final String description;
		private final long start;
		private final long timeout;
		private final long gcCount;
		private volatile boolean reported;

		public LeakRef(Object referent, ReferenceQueue<Object> queue, String description, long start, long timeout, long gcCount) {
			super(referent, queue);
			this.description = description;
			this.start = start;
			this.timeout = timeout;
			this.gcCount = gcCount;
		}

	}

}
