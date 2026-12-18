package de.atlasmc.monitoring;

import java.time.Duration;

import de.atlasmc.util.annotation.InternalAPI;
import de.atlasmc.util.annotation.Nullable;
import de.atlasmc.util.annotation.ThreadSafe;

/**
 * Access to the {@link ResourceLeakMonitor}.
 * Monitoring is optional, all calls do nothing until a monitor is initialized.
 */
@ThreadSafe
public final class ResourceLeaks {

	private static volatile ResourceLeakMonitor monitor;

	private ResourceLeaks() {}

	/**
	 * {@link ResourceLeakMonitor#monitor(Object, String)}
	 */
	public static void monitor(Object resource, String description) {
		ResourceLeakMonitor monitor = ResourceLeaks.monitor;
		if (monitor != null)
			monitor.monitor(resource, description);
	}

	/**
	 * {@link ResourceLeakMonitor#monitor(Object, String, Duration)}
	 */
	public static void monitor(Object resource, String description, Duration timeout) {
		ResourceLeakMonitor monitor = ResourceLeaks.monitor;
		if (monitor != null)
			monitor.monitor(resource, description, timeout);
	}

	/**
	 * Returns the monitor or null if not initialized
	 * @return monitor or null
	 */
	@Nullable
	public static ResourceLeakMonitor getMonitor() {
		return monitor;
	}

	@InternalAPI
	public static void init(ResourceLeakMonitor monitor) {
		if (monitor == null)
			throw new IllegalArgumentException("Monitor can not be null!");
		synchronized (ResourceLeaks.class) {
			if (ResourceLeaks.monitor != null)
				throw new IllegalStateException("ResourceLeaks already initialized!");
			ResourceLeaks.monitor = monitor;
		}
	}

}
