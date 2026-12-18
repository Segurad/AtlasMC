package de.atlasmc.core.scheduler;

import de.atlasmc.log.Log;
import de.atlasmc.util.ThreadWatchdog;

public class CoreAtlasScheduler extends CoreAbstractScheduler {
	
	private CoreSchedulerThread thread;
	
	public CoreAtlasScheduler(Log log) {
		super(log);
		thread = new CoreSchedulerThread(this);
		thread.start();
		ThreadWatchdog.watch(thread);
	}
	
	@Override
	public synchronized void shutdown() {
		if (thread == null)
			return;
		thread.shutdown();
		thread = null;
		super.shutdown();
	}

}
