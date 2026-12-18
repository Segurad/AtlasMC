package de.atlasmc.core.datarepository;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HexFormat;
import java.util.List;
import java.util.Objects;
import java.util.concurrent.CopyOnWriteArrayList;

import de.atlasmc.NamespacedKey;
import de.atlasmc.datarepository.Repository;
import de.atlasmc.datarepository.RepositoryEntry;
import de.atlasmc.datarepository.RepositoryException;
import de.atlasmc.datarepository.RepositoryEntryUpdate;
import de.atlasmc.util.concurrent.future.CompleteFuture;
import de.atlasmc.util.concurrent.future.Future;
import de.atlasmc.util.configuration.ConfigurationSection;
import de.atlasmc.util.configuration.ConfigurationSerializable;
import de.atlasmc.util.configuration.MemoryConfigurationSection;

public class CoreRepositoryEntry implements RepositoryEntry, ConfigurationSerializable {

	private final CoreAbstractRepository repo;
	private final NamespacedKey key;
	private final String description;
	private final String root;
	private final List<CoreEntryFile> files;
	/**
	 * Changed by updates which are synchronized on this entry
	 */
	private volatile byte[] checksum;

	public CoreRepositoryEntry(CoreAbstractLocalRepository repo, NamespacedKey key, ConfigurationSection config) {
		this.repo = Objects.requireNonNull(repo, "repo");
		this.key = Objects.requireNonNull(key, "key");
		this.root = config.getString("root");
		if (root == null)
			throw new RepositoryException("Invalid meta data, missing root of entry: " + key);
		this.description = config.getString("description");
		HexFormat hex = HexFormat.of();
		this.checksum = parseChecksum(hex, config.getString("checksum"), key, null);
		List<ConfigurationSection> fileConfigs = config.getListOfType("files", ConfigurationSection.class, List.of());
		List<CoreEntryFile> files = new ArrayList<>(fileConfigs.size());
		for (ConfigurationSection fileConfig : fileConfigs) {
			String filePath = fileConfig.getString("file");
			if (filePath == null)
				throw new RepositoryException("Invalid meta data, missing file path of entry: " + key);
			long lastTouch = fileConfig.getLong("lastTouch");
			byte[] fileChecksum = parseChecksum(hex, fileConfig.getString("checksum"), key, filePath);
			long size = fileConfig.getLong("size");
			CoreEntryFile file = new CoreEntryFile(filePath, lastTouch, fileChecksum, size);
			files.add(file);
		}
		this.files = new CopyOnWriteArrayList<>(files);
	}

	private static byte[] parseChecksum(HexFormat hex, String raw, NamespacedKey key, String file) {
		String location = file == null ? key.toString() : key + " file: " + file;
		if (raw == null)
			throw new RepositoryException("Invalid meta data, missing checksum of entry: " + location);
		try {
			return hex.parseHex(raw);
		} catch (IllegalArgumentException e) {
			throw new RepositoryException("Invalid meta data, malformed checksum of entry: " + location, e);
		}
	}

	@Override
	public byte[] checksum() {
		return checksum;
	}

	@Override
	public String getDescription() {
		return description;
	}

	@Override
	public List<? extends CoreEntryFile> getFiles() {
		return files;
	}

	@Override
	public boolean isLocalAvailable() {
		return true;
	}

	@Override
	public boolean copyTo(File destination) throws IOException {
		return copyTo(destination, true);
	}

	@Override
	public boolean copyTo(File destination, boolean override) throws IOException {
		return repo.copyEntry(this, destination, override);
	}

	@Override
	public NamespacedKey getNamespacedKey() {
		return key;
	}

	@Override
	public String getRoot() {
		return root;
	}

	@Override
	public Future<Boolean> delete() {
		return repo.delete(this);
	}

	@Override
	public boolean isTouched() throws IOException {
		return isTouched(true);
	}

	@Override
	public boolean isTouched(boolean shallow) throws IOException {
		return repo.isTouched(this, shallow);
	}

	@Override
	public Future<RepositoryEntryUpdate> update() {
		return repo.update(this);
	}

	@Override
	public boolean matchChecksum(byte[] checksum) {
		return Arrays.equals(this.checksum, checksum);
	}

	public void addFile(String file, long lastTouch, byte[] checksum, long size) {
		files.add(new CoreEntryFile(file, lastTouch, checksum, size));
	}

	public void setChecksum(byte[] checksum) {
		this.checksum = checksum;
	}

	@Override
	public boolean isDirectory() {
		return files.isEmpty() || files.size() > 1 || !files.get(0).file().equals(root);
	}

	@Override
	public <T extends ConfigurationSection> T toConfiguration(T config) {
		config.set("key", key.toString());
		config.set("root", root);
		config.set("description", description);
		config.set("checksum", HexFormat.of().formatHex(checksum));
		ArrayList<ConfigurationSection> files = new ArrayList<>(this.files.size());
		config.set("files", files);
		for (CoreEntryFile file : this.files) {
			ConfigurationSection fileCfg = new MemoryConfigurationSection(config);
			fileCfg.set("file", file.file());
			fileCfg.set("checksum", HexFormat.of().formatHex(file.checksum()));
			fileCfg.set("size", file.size());
			fileCfg.set("lastTouch", file.lastTouch());
			files.add(fileCfg);
		}
		return config;
	}

	@Override
	public Repository getRepository() {
		return repo;
	}

	@Override
	public Future<RepositoryEntry> makeAvailable() {
		return CompleteFuture.of(this);
	}

}
