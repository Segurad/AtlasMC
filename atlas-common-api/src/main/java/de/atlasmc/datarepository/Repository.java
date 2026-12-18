package de.atlasmc.datarepository;

import java.util.Collection;
import java.util.UUID;

import de.atlasmc.NamespacedKey;
import de.atlasmc.util.annotation.NotNull;
import de.atlasmc.util.annotation.Nullable;
import de.atlasmc.util.concurrent.future.Future;

public interface Repository {
	
	@NotNull
	String getName();
	
	@NotNull
	UUID getUUID();
	
	@Nullable
	RepositoryNamespace getNamespace(String key);
	
	@Nullable
	RepositoryNamespace getNamespace(NamespacedKey key);
	
	@NotNull
	Collection<RepositoryNamespace> getNamespaces();
	
	boolean isReadOnly();
	
	/**
	 * Returns a future for the entry. The result may be null in case the entry is not found.
	 * @param key
	 * @return future
	 */
	@NotNull
	Future<RepositoryEntry> getEntry(NamespacedKey key);

	@NotNull
	Future<Boolean> delete();

}
