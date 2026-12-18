package de.atlasmc.core.scheduler;

import de.atlasmc.plugin.PluginHandle;
import de.atlasmc.scheduler.AtlasTask;

class CoreRepeatingTask extends CoreRegisteredTask {

	private final long period;
	
	public CoreRepeatingTask(PluginHandle plugin, AtlasTask task, long tick, long delay, long period) {
		super(plugin, task);
		if (period < 1)
			throw new IllegalArgumentException("Period can not be lower than 1: " + period);
		this.nextTick = tick + delay;
		this.period = period;
	}

	@Override
	public long nextTick(long currentTick) {
		var next = nextPeriod(period, currentTick);
		nextTick = next;
		return next;
	}

}
