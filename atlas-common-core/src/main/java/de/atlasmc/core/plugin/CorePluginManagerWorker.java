package de.atlasmc.core.plugin;

import java.util.Objects;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.LinkedBlockingQueue;

import de.atlasmc.log.Log;
import de.atlasmc.plugin.Plugin;
import de.atlasmc.plugin.PluginException;
import de.atlasmc.plugin.PluginManager;
import de.atlasmc.util.annotation.ThreadSafe;

/**
 * Worker for running Tasks of the {@link PluginManager} synchronously.
 * This is used to simplify the {@link Plugin}s livecycle handling.
 */
final class CorePluginManagerWorker extends Thread {

	/**
	 * Marks the end of the queue after shutdown
	 */
	private static final CorePluginManagerTask SHUTDOWN = new CorePluginManagerTask() {

		@Override
		public void run() {
			// not required
		}

		@Override
		public void abort(Throwable cause) {
			// not required
		}

	};

	private final BlockingQueue<CorePluginManagerTask> tasks;
	private final Log log;
	private volatile boolean running;

	public CorePluginManagerWorker(Log log) {
		super("Atlas-PluginManager-Daemon");
		this.log = log;
		this.running = true;
		this.tasks = new LinkedBlockingQueue<>();
		setDaemon(true);
	}

	@Override
	public void run() {
		while (true) {
			final CorePluginManagerTask task;
			try {
				task = tasks.take();
			} catch (InterruptedException e) {
				log.error("Interrupted while waiting for next plugin manager task!", e);
				continue;
			}
			if (task == SHUTDOWN)
				return;
			if (!running) { // tasks queued before shutdown
				abort(task);
				continue;
			}
			try {
				task.run();
			} catch (Exception e) {
				log.error("Error while running plugin manager task!", e);
			}
		}
	}

	/**
	 * Queues the given task. If the worker is shut down the task is aborted.
	 * @param task to queue
	 */
	@ThreadSafe
	public synchronized void queueTask(CorePluginManagerTask task) {
		Objects.requireNonNull(task, "task");
		if (!running) {
			abort(task);
			return;
		}
		tasks.add(task);
	}

	/**
	 * Stops this worker after the currently running task. All queued tasks are aborted.
	 */
	@ThreadSafe
	public synchronized void shutdown() {
		if (!running)
			return;
		running = false;
		tasks.add(SHUTDOWN);
	}

	private void abort(CorePluginManagerTask task) {
		try {
			task.abort(new PluginException("Plugin manager is shut down!"));
		} catch (Exception e) {
			log.error("Error while aborting plugin manager task!", e);
		}
	}

}
