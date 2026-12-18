package de.atlasmc.core.scheduler;

import java.util.Objects;
import java.util.concurrent.Semaphore;

import de.atlasmc.plugin.PluginHandle;
import de.atlasmc.scheduler.AtlasTask;
import de.atlasmc.scheduler.SchedulerException;

/**
 * Base implementation for tasks that are registered to a scheduler.
 */
abstract class CoreRegisteredTask implements Runnable {
	
	/**
	 * Max number of async tasks executed in parallel or 0 for no limit
	 */
	private static final int MAX_PARALLEL_ASYNC_TASKS = Math.max(0, Integer.getInteger("de.atlasmc.scheduler.maxParallelAsyncTasks", 10));
	private static final Semaphore SEMAPHORE = new Semaphore(MAX_PARALLEL_ASYNC_TASKS);
	
	public final AtlasTask task;
	public final PluginHandle plugin;
	/**
	 * Stores the next calculated tick.
	 * Should be set to the next tick on construction
	 */
	public volatile long nextTick;
	/**
	 * Whether or not a async execution of this task is currently running
	 */
	volatile boolean running;
	/**
	 * Number of executions skipped while the current execution is running.
	 * Only accessed by the scheduler thread.
	 */
	int skipped;

	public CoreRegisteredTask(PluginHandle plugin, AtlasTask task) {
		this.task = Objects.requireNonNull(task, "task");
		this.plugin = Objects.requireNonNull(plugin, "plugin");
	}
	
	@Override
	public void run() {
		try {
			runAsync();
		} finally {
			running = false;
		}
	}
	
	private void runAsync() {
		if (MAX_PARALLEL_ASYNC_TASKS == 0) {
			task.run();
		} else {
			boolean err = false;
			try {
				try {
					SEMAPHORE.acquire();
				} catch (InterruptedException e) {
					err = true;
					throw new SchedulerException("Async task interrupted while waiting for semaphore!", e);
				}
				task.run();
			} finally {
				if (!err)
					SEMAPHORE.release();
			}
		}
	}
	
	/**
	 * Calculates the next tick this task should run at after it was executed.
	 * This should update the {@link #nextTick} variable.
	 * Will be -1 if task is ended.
	 * @param currentTick the tick the task was executed at
	 * @return tick
	 */
	public abstract long nextTick(long currentTick);
	
	/**
	 * Returns the next tick for a task that repeats with the given period.
	 * Executions missed because the scheduler fell behind are skipped.
	 * @param period of the task
	 * @param currentTick the tick the task was executed at
	 * @return next tick
	 */
	protected final long nextPeriod(long period, long currentTick) {
		long next = nextTick + period;
		if (next <= currentTick)
			next = currentTick + period;
		return next;
	}

}
