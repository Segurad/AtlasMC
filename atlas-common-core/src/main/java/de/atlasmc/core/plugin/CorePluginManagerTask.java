package de.atlasmc.core.plugin;

/**
 * Task executed by the {@link CorePluginManagerWorker}
 */
interface CorePluginManagerTask extends Runnable {

	/**
	 * Completes all futures of this task exceptionally without running it.
	 * Called if the task will not be executed e.g. because the worker was shut down.
	 * @param cause the reason
	 */
	void abort(Throwable cause);

}
