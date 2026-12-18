package de.atlasmc.registry;

import de.atlasmc.io.ProtocolException;
import de.atlasmc.util.annotation.NotNull;
import de.atlasmc.util.annotation.Nullable;

/**
 * Registry of values that are additionally resolvable by their protocol id ({@link ProtocolRegistryValue#getID()}).<br>
 * Ids are resolved mostly when reading protocol data, so a id must always resolve to the base type known by the client.
 * Values may share a id e.g. server side overloads that mimic a base type on the client.
 * Such values are registered and accessible by their key as usual, but the id is claimed by the first entry registered with it:
 * <ul>
 * <li>Registering a value with a id that is already claimed does not change the entry resolved by the id.</li>
 * <li>Replacing the claiming entry by registering a value with the same key transfers the claim to the new entry.</li>
 * <li>Removing the claiming entry releases the id. The id is not passed to other entries with the same id,
 * it is claimed by the next entry registered with it.</li>
 * <li>Values with id -1 do not claim a id.</li>
 * </ul>
 * The id of a value must not change while it is registered.
 */
public interface ProtocolRegistry<T extends ProtocolRegistryValue> extends Registry<T> {

	/**
	 * Returns the value that claimed the given id
	 * @param id protocol id
	 * @return value or null if the id is not claimed
	 */
	@Nullable
	T getByID(int id);
	
	/**
	 * Returns the value that claimed the given id.
	 * @param id protocol id
	 * @return value
	 * @throws ProtocolException if no value with the given id was present
	 */
	@NotNull
	T getByIDSafe(int id);

	/**
	 * Returns the entry that claimed the given id
	 * @param id protocol id
	 * @return entry or null if the id is not claimed
	 */
	@Nullable
	RegistryEntry<T> getEntryByID(int id);
	
}
