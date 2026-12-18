package de.atlasmc.registry;

import java.util.Collection;
import java.util.Set;

import de.atlasmc.NamespacedKey.Namespaced;
import de.atlasmc.plugin.PluginDataHolder;
import de.atlasmc.plugin.PluginHandle;
import de.atlasmc.registry.RegistryHolder.Target;
import de.atlasmc.util.annotation.NotNull;
import de.atlasmc.util.annotation.Nullable;

/**
 * Registries store objects by a given {@link CharSequence} as key.
 * @implSpec the stored key has to be a String any given {@link CharSequence} for storing must be converted to a String.
 * Retrieval from the registry may happen with any {@link CharSequence} implementation that supports equality to Strings.
 * @param <T>
 */
public interface Registry<T> extends Namespaced, PluginDataHolder {
	
	@Nullable
	T getDefault();
	
	@Nullable
	T setDefault(@Nullable T defaultEntry);
	
	@Nullable
	T get(CharSequence key);
	
	@Nullable
	T getOrDefault(CharSequence key);
	
	@Nullable
	T getOrDefault(CharSequence key, T defaultValue);
	
	/**
	 * Registers a new entry for this registry.
	 * Returns the previous entry with the given key if present.
	 * @param plugin to associate with
	 * @param key of the entry
	 * @param value of the entry
	 * @return previous or null
	 */
	@Nullable
	RegistryEntry<T> register(PluginHandle plugin, CharSequence key, T value);
	
	boolean containsKey(CharSequence key);
	
	@Nullable
	RegistryEntry<T> getEntry(CharSequence key);

	@Nullable
	RegistryEntry<T> remove(CharSequence key);
	
	int size();
	
	@NotNull
	Target getTarget();
	
	@NotNull
	Class<?> getType();
	
	@NotNull
	Collection<RegistryEntry<T>> entries();
	
	@NotNull
	Collection<T> values();
	
	@NotNull
	Set<String> keySet();
	
	@NotNull
	Set<PluginHandle> getHandles();
	
	@NotNull
	Collection<RegistryEntry<T>> getPluginEntries(PluginHandle plugin);
	
}
