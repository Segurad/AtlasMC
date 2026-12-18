package de.atlasmc.registry;

import de.atlasmc.NamespacedAccessKey;
import de.atlasmc.NamespacedKey;
import de.atlasmc.io.ProtocolException;
import de.atlasmc.util.annotation.NotNull;
import de.atlasmc.util.annotation.Nullable;

public class RegistryKey<T> extends NamespacedAccessKey<Registry<T>> {
	
	public RegistryKey(NamespacedKey key) {
		super(key);
	}

	@Override
	public Registry<T> get() {
		return Registries.getRegistry(key);
	}
	
	public <R extends Registry<T>> R getRegistry() {
		return Registries.getRegistry(key);
	}
	
	@Nullable
	public T getValue(CharSequence key) {
		return get().get(key);
	}
	
	@Nullable
	public T getValue(int id) {
		Registry<?> reg = getRegistry();
		if (!(reg instanceof ProtocolRegistry registry))
			return null;
		@SuppressWarnings("unchecked")
		T value = (T) registry.getByID(id);
		return value;
	}
	
	/**
	 * Returns the value claimed by the id.
	 * @param id
	 * @return value
	 * @see ProtocolRegistry
	 * @throws ProtocolException if no value with the given id is present
	 */
	@NotNull
	public T getValueSafe(int id) {
		Registry<?> reg = getRegistry();
		if (!(reg instanceof ProtocolRegistry registry))
			return null;
		@SuppressWarnings("unchecked")
		T value = (T) registry.getByIDSafe(id);
		return value;
	}

}
