package de.atlasmc.datarepository;

import java.util.Collection;

import de.atlasmc.NamespacedKey;
import de.atlasmc.util.annotation.NotNull;
import de.atlasmc.util.annotation.Nullable;

public interface LocalRepository extends Repository {
	
	/**
	 * Creates a new namespace at the given path. 
	 * If a namespace with the given name already exists this method will return false.
	 * @param namespace
	 * @param path
	 * @return true if create
	 */
	boolean registerNamespace(String namespace, String path);

	/**
	 * Returns the entry for the given key. If no entry is found returns null.
	 * @param key
	 * @return entry or null
	 */
	@Nullable
	RepositoryEntry getLocalEntry(NamespacedKey key);

	/**
	 * Updates all entries of all namespaces
	 * @return returns a future of all updated entries
	 */
	@NotNull
	Collection<RepositoryEntryUpdate> update();

}
