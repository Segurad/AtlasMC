package de.atlasmc.core.node.server.tasks;

import de.atlasmc.node.server.InternalServer;
import de.atlasmc.node.world.World;
import de.atlasmc.registry.RegistryValue;
import de.atlasmc.threads.AtlasThreadTask;
import de.atlasmc.threads.AtlasThreadTaskFactory;
import de.atlasmc.util.configuration.ConfigurationSection;

@RegistryValue(registry = "atlas:factory/atlas_thread_task", key = "atlas-core:server/tick/worlds")
public class CoreServerWorldTickTaskFactory implements AtlasThreadTaskFactory {

	@SuppressWarnings("unchecked")
	@Override
	public AtlasThreadTask<? extends InternalServer> createTask(ConfigurationSection config) {
		return (server, _) -> {
			for (World world : server.getWorlds()) {
				world.tick();
			}
		};
	}

}
