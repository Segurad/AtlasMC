package de.atlasmc.core.scheduler;

import de.atlasmc.plugin.PluginHandle;
import de.atlasmc.scheduler.AtlasTask;

class CoreDelayedTask extends CoreRegisteredTask {

	public CoreDelayedTask(PluginHandle plugin, AtlasTask task, long tick, long delay) {
		super(plugin, task);
		this.nextTick = tick + delay;
	}

	@Override
	public long nextTick(long currentTick) {
		nextTick = -1;
		return -1;
	}
}
