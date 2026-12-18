package de.atlasmc.core.plugin.lifecycle;

import de.atlasmc.plugin.Plugin;
import de.atlasmc.plugin.PluginHandle;
import de.atlasmc.plugin.PluginLifecycleHandler;
import de.atlasmc.registry.Registries;
import de.atlasmc.registry.RegistryValue;

@RegistryValue(registry = "atlas:plugin/lifecycle", key = "atlas-core:registries")
public class CorePluginRegistryLifecycle implements PluginLifecycleHandler {

	@Override
	public void onDisable(Plugin plugin) {
		Registries.removeAllPluginEntries(plugin);
	}
	
	@Override
	public void onUnloadHandle(PluginHandle plugin) {
		Registries.removeAllPluginHandleEntries(plugin);
	}
	
}
