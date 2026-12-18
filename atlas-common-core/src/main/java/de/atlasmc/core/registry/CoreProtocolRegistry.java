package de.atlasmc.core.registry;

import de.atlasmc.NamespacedKey;
import de.atlasmc.io.ProtocolException;
import de.atlasmc.registry.ProtocolRegistry;
import de.atlasmc.registry.ProtocolRegistryValue;
import de.atlasmc.registry.RegistryEntry;
import de.atlasmc.registry.RegistryHolder.Target;
import it.unimi.dsi.fastutil.ints.Int2ObjectMap;
import it.unimi.dsi.fastutil.ints.Int2ObjectMaps;
import it.unimi.dsi.fastutil.ints.Int2ObjectOpenHashMap;

/**
 * {@link ProtocolRegistry} where the first entry registered with a id claims it, see {@link ProtocolRegistry} for the contract.
 * {@link #onAdd(RegistryEntry)} and {@link #onRemove(RegistryEntry)} are called within the modify lock,
 * replacing a entry calls {@link #onRemove(RegistryEntry)} for the old entry before {@link #onAdd(RegistryEntry)} for the new one.
 */
public class CoreProtocolRegistry<T extends ProtocolRegistryValue> extends CoreInstanceRegistry<T> implements ProtocolRegistry<T> {

	/**
	 * Entries by the id they claimed
	 */
	private final Int2ObjectMap<RegistryEntry<T>> ENTRY_BY_ID;
	
	public CoreProtocolRegistry(NamespacedKey key, Class<?> type) {
		super(key, type);
		ENTRY_BY_ID = Int2ObjectMaps.synchronize(new Int2ObjectOpenHashMap<>());
	}
	
	@Override
	protected void onAdd(RegistryEntry<T> entry) {
		var id = entry.value().getID();
		if (id == -1)
			return;
		ENTRY_BY_ID.putIfAbsent(id, entry); // first entry claims the id, later entries with this id e.g. server side overloads do not
	}

	@Override
	protected void onRemove(RegistryEntry<T> entry) {
		ENTRY_BY_ID.remove(entry.value().getID(), entry); // only releases the id if this entry claimed it
	}
	
	@Override
	public Target getTarget() {
		return Target.PROTOCOL;
	}

	@Override
	public T getByID(int id) {
		RegistryEntry<T> entry = ENTRY_BY_ID.get(id);
		return entry == null ? null : entry.value();
	}
	
	@Override
	public T getByIDSafe(int id) {
		RegistryEntry<T> entry = ENTRY_BY_ID.get(id);
		if (entry == null)
			throw new ProtocolException("No registry (" + this + ") value found with id: " + id);
		return entry.value();
	}
	
	@Override
	public RegistryEntry<T> getEntryByID(int id) {
		return ENTRY_BY_ID.get(id);
	}

}
