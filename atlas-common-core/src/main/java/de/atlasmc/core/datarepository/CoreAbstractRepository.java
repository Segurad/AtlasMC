package de.atlasmc.core.datarepository;

import java.io.File;
import java.io.IOException;
import java.util.Objects;
import java.util.UUID;

import de.atlasmc.datarepository.Repository;
import de.atlasmc.datarepository.RepositoryEntryUpdate;
import de.atlasmc.util.annotation.NotNull;
import de.atlasmc.util.concurrent.future.Future;

public abstract class CoreAbstractRepository implements Repository {

	private final String name;
	private final UUID uuid;
	protected final boolean readonly;
	
	public CoreAbstractRepository(@NotNull String name,  @NotNull UUID uuid, boolean readonly) {
		this.name = Objects.requireNonNull(name, "name");
		this.uuid = Objects.requireNonNull(uuid, "uuid");
		this.readonly = readonly;
	}
	
	@Override
	public String toString() {
		return name + "(" + uuid + ")";
	}
	
	@Override
	public String getName() {
		return name;
	}

	@Override
	public UUID getUUID() {
		return uuid;
	}

	@Override
	public boolean isReadOnly() {
		return readonly;
	}

	protected abstract boolean copyEntry(CoreRepositoryEntry entry, File destination, boolean override) throws IOException;

	protected abstract Future<Boolean> delete(CoreRepositoryEntry entry);

	protected abstract boolean isTouched(CoreRepositoryEntry entry, boolean shallow) throws IOException;

	protected abstract Future<RepositoryEntryUpdate> update(CoreRepositoryEntry entry);
	
}
