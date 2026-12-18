package de.atlasmc.core.node.server.tasks;

import java.util.Queue;

import de.atlasmc.event.Event;
import de.atlasmc.event.HandlerList;
import de.atlasmc.node.server.InternalServer;
import de.atlasmc.registry.RegistryValue;
import de.atlasmc.threads.AtlasThreadTask;
import de.atlasmc.threads.AtlasThreadTaskFactory;
import de.atlasmc.util.configuration.ConfigurationSection;

@RegistryValue(registry = "atlas:factory/atlas_thread_task", key = "atlas-core:server/tick/events")
public class CoreServerEventTickTaskFactory implements AtlasThreadTaskFactory {

	@SuppressWarnings("unchecked")
	@Override
	public AtlasThreadTask<InternalServer> createTask(ConfigurationSection config) {
		return (server, _) -> {
			Queue<Event> events = server.getEventQueue();
			Event event = null;
			while ((event = events.poll()) != null) {
				HandlerList.callEvent(event);
			}
		};
	}

}
