package de.atlasmc.core.scheduler;

import de.atlasmc.plugin.PluginHandle;
import de.atlasmc.scheduler.AtlasTask;

class CoreCountedRepeatingTask extends CoreRegisteredTask {

	private final long period;
	private volatile long repeats;
	
	public CoreCountedRepeatingTask(PluginHandle plugin, AtlasTask task, long tick, long delay, long period, long repeats) {
		super(plugin, task);
		this.nextTick = tick + delay;
		if (period < 1)
			throw new IllegalArgumentException("Period can not be lower than 1: " + period);
		if (repeats < 1)
			throw new IllegalArgumentException("Repeats can not be lower than 1: " + repeats);
		this.period = period;
		this.repeats = repeats;
	}

	@Override
	public synchronized long nextTick(long currentTick) {
		if (--repeats <= 0) { // repeats is the number of remaining executions
			nextTick = -1;
			return -1;
		}
		var next = nextPeriod(period, currentTick);
		nextTick = next;
		return next;
	}

}
