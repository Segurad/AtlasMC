package de.atlasmc.core.plugin;

import java.lang.ref.ReferenceQueue;
import java.util.Objects;

import de.atlasmc.log.Log;
import de.atlasmc.plugin.Plugin;
import de.atlasmc.util.annotation.ThreadSafe;

/**
 * Thread that watches {@link CorePluginLock}.
 * Removes it form the {@link Plugin} in case the reference to the Locking Object becomes invalid.
 */
final class CorePluginLockMonitor extends Thread {
	
	private final ReferenceQueue<?> queue;
	private final Log log;
	private volatile boolean running;
	
	public CorePluginLockMonitor(ReferenceQueue<?> queue, Log log) {
		super("Atlas-PluginLock-Daemon");
		this.queue = Objects.requireNonNull(queue, "queue");
		this.log = Objects.requireNonNull(log, "log");
		this.running = true;
		setDaemon(true);
	}

	@Override
	public void run() {
		while (running) {
			try {
				CorePluginLock lock = (CorePluginLock) queue.remove();
				lock.plugin.clearLock(lock);
			} catch (InterruptedException e) {
				if (running)
					log.error("Interrupted while wainting for next plugin lock!", e);
			}
		}
	}
	
	@ThreadSafe
	public synchronized void shutdown() {
		if (!running)
			return;
		running = false;
		interrupt(); // cancel waiting for next enqueued reference, only runs lock clean up so interrupting is safe
	}

}
