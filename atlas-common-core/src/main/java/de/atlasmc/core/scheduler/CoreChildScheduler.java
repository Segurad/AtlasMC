package de.atlasmc.core.scheduler;

import de.atlasmc.log.Log;
import de.atlasmc.scheduler.Scheduler;

public class CoreChildScheduler extends CoreAbstractScheduler {

	private final Scheduler parent;
	
	/**
	 * Creates a child of the given parent, the child has to be added to the parent by the caller
	 * @see CoreAbstractScheduler#createScheduler(Log)
	 */
	CoreChildScheduler(Scheduler parent, Log log) {
		super(log);
		this.parent = parent;
	}

	@Override
	public void shutdown() {
		super.shutdown();
		parent.removeChild(this);
	}

}
