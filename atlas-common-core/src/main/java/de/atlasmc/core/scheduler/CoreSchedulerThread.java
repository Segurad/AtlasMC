package de.atlasmc.core.scheduler;

import java.util.concurrent.ThreadFactory;

import de.atlasmc.threads.TickingThread;

public class CoreSchedulerThread extends TickingThread {
	
	private final CoreAtlasScheduler scheduler;
	private final ThreadFactory factory;
	
	public CoreSchedulerThread(CoreAtlasScheduler scheduler) {
		super("Atlas-Scheduler-Daemon", 50, scheduler.getLogger(), false);
		getLogger().sendToConsole(true);
		setDaemon(true);
		this.scheduler = scheduler;
		this.factory = Thread.ofVirtual().factory();
	}
	
	/**
	 * Starts the given task in a new virtual thread
	 * @param task to run
	 * @param exceptionHandler handler for exceptions thrown by the task
	 * @return true if the task was started
	 */
	final boolean runAsyncTask(CoreRegisteredTask task, UncaughtExceptionHandler exceptionHandler) {
		if (scheduler.isDead()) 
			return false;
		var thread = factory.newThread(task);
		thread.setUncaughtExceptionHandler(exceptionHandler);
		thread.start();
		return true;
	}
	
	@Override
	protected void tick(int tick) {
		scheduler.tickTasks(this);
	}

	/**
	 * Public to allow the scheduler to stop this thread
	 */
	@Override
	public void shutdown() {
		super.shutdown();
	}
	
}
