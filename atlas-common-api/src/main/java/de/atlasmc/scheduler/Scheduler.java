package de.atlasmc.scheduler;

import de.atlasmc.event.SyncThreadHolder;
import de.atlasmc.log.Log;
import de.atlasmc.log.LogHolder;
import de.atlasmc.plugin.PluginDataHolder;
import de.atlasmc.plugin.PluginHandle;
import de.atlasmc.util.annotation.InternalAPI;
import de.atlasmc.util.annotation.NotNull;
import de.atlasmc.util.annotation.ThreadSafe;

@ThreadSafe
public interface Scheduler extends LogHolder, PluginDataHolder {
	
	/**
	 * Runs a Task at the next tick
	 * @param plugin the Plugin to run the task for
	 * @param task that should be run
	 * @return task
	 */
	@NotNull
	AtlasTask runSyncTask(PluginHandle plugin, Runnable task);
	
	/**
	 * Runs a Task after a delay
	 * @param plugin the Plugin to run the task for
	 * @param task that should be run
	 * @param delay in ticks
	 * @return task
	 */
	@NotNull
	AtlasTask runSyncTaskLater(PluginHandle plugin, Runnable task, long delay);
	
	/**
	 * Runs a Task after a delay at a fixed period of time with a max amount of repeats
	 * @param plugin the Plugin to run the task for
	 * @param task that should be run
	 * @param delay in ticks
	 * @param period in ticks
	 * @param repeats number of times the task is executed, must be at least 1
	 * @return task
	 */
	@NotNull
	AtlasTask runSyncTaskFor(PluginHandle plugin, Runnable task, long delay, long period, long repeats);
	
	/**
	 * Runs a Task after a delay at a fixed period of time
	 * @param plugin the Plugin to run the task for
	 * @param task that should be run
	 * @param delay in ticks
	 * @param period in ticks
	 * @return task
	 */
	@NotNull
	AtlasTask runSyncRepeatingTask(PluginHandle plugin, Runnable task, long delay, long period);
	
	/**
	 * Runs a Task at the next tick
	 * @param plugin the Plugin to run the task for
	 * @param task that should be run
	 * @return task
	 */
	@NotNull
	AtlasTask runAsyncTask(PluginHandle plugin, Runnable task);
	
	/**
	 * Runs a Task after a delay
	 * @param plugin the Plugin to run the task for
	 * @param task that should be run
	 * @param delay
	 * @return task
	 */
	@NotNull
	AtlasTask runAsyncTaskLater(PluginHandle plugin, Runnable task, long delay);
	
	/**
	 * Runs a Task after a delay at a fixed period of time with a max amount of repeats
	 * @param plugin the Plugin to run the task for
	 * @param task that should be run
	 * @param delay
	 * @param period
	 * @param repeats number of times the task is executed, must be at least 1
	 * @return task
	 */
	@NotNull
	AtlasTask runAsyncTaskFor(PluginHandle plugin, Runnable task, long delay, long period, long repeats);
	
	/**
	 * Runs a Task after a delay at a fixed period of time
	 * @param plugin the Plugin to run the task for
	 * @param task that should be run
	 * @param delay
	 * @param period
	 * @return task
	 */
	@NotNull
	AtlasTask runAsyncRepeatingTask(PluginHandle plugin, Runnable task, long delay, long period);

	/**
	 * Runs the queued tasks for the next tick sync<br>
	 * Should only be called by the owner of this Scheduler that is the {@link SyncThreadHolder}
	 */
	@InternalAPI
	void runSyncTasks();
	
	/**
	 * Shuts this {@link Scheduler} and all children down
	 */
	void shutdown();
	
	/**
	 * Returns whether or not this Scheduler has been shut down
	 * @return true if shut down
	 */
	boolean isDead();
	
	/**
	 * Creates a new Scheduler with this Scheduler as parent
	 * @param log
	 * @return new Scheduler
	 */
	@NotNull
	Scheduler createScheduler(Log log);
	
	/**
	 * Adds a Scheduler as child.
	 * If {@link #shutdown()} is called this will be propagated to the child.
	 * If the child {@link #isDead()} it will be automatically removed if detected
	 * @param scheduler
	 * @return true if registered
	 */
	boolean addChild(Scheduler scheduler);
	
	boolean removeChild(Scheduler scheduler);

}
