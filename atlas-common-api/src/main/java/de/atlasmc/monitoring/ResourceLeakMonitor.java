package de.atlasmc.monitoring;

import java.time.Duration;

import de.atlasmc.util.annotation.NotNull;
import de.atlasmc.util.annotation.ThreadSafe;

/**
 * Monitors resources that are expected to be garbage collected e.g. destroyed plugins and their class loaders.
 * A resource that is still reachable after its timeout elapsed and enough garbage collections did run is reported as possible leak.
 * Implementations must only keep weak references to monitored resources.
 */
@ThreadSafe
public interface ResourceLeakMonitor {

	/**
	 * Monitors the given resource with {@link #getDefaultTimeout()}
	 * @param resource to monitor
	 * @param description of the resource used for reporting.
	 * Must not reference the resource e.g. by a lambda as this would keep it reachable.
	 */
	void monitor(@NotNull Object resource, @NotNull String description);

	/**
	 * Monitors the given resource
	 * @param resource to monitor
	 * @param description of the resource used for reporting
	 * @param timeout after the resource is expected to be collected
	 */
	void monitor(@NotNull Object resource, @NotNull String description, @NotNull Duration timeout);

	/**
	 * Returns the time a resource may remain reachable before it is reported
	 * @return timeout
	 */
	@NotNull
	Duration getDefaultTimeout();

	/**
	 * Returns the number of monitored resources that are not collected yet
	 * @return count
	 */
	int getMonitoredCount();

}
