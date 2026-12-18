package de.atlasmc.core.datarepository;

import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.BasicFileAttributes;
import java.security.DigestException;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashSet;
import java.util.HexFormat;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.TreeMap;
import java.util.stream.Stream;

import de.atlasmc.NamespacedKey;
import de.atlasmc.datarepository.EntryFile;
import de.atlasmc.datarepository.NamespaceStatus;
import de.atlasmc.datarepository.RepositoryEntry;
import de.atlasmc.datarepository.RepositoryEntryUpdate;
import de.atlasmc.datarepository.RepositoryEntryUpdate.Change;
import de.atlasmc.datarepository.RepositoryException;
import de.atlasmc.datarepository.RepositoryNamespace;
import de.atlasmc.util.FileUtils;
import de.atlasmc.util.Pair;
import de.atlasmc.util.annotation.Nullable;
import de.atlasmc.util.concurrent.future.CompleteFuture;
import de.atlasmc.util.concurrent.future.Future;
import de.atlasmc.util.configuration.ConfigurationSection;
import de.atlasmc.util.configuration.MemoryConfigurationSection;
import de.atlasmc.util.configuration.file.JsonConfiguration;
import de.atlasmc.util.configuration.file.JsonConfigurationFactory;

/**
 *  A namespace of a local data repository
 */
class CoreLocalNamespace implements RepositoryNamespace {
	
	private static final String HASH_ALGORITHM = "md5";
	private static final int DIGEST_BUFFER_SIZE = 0x1000;
	
	private final CoreAbstractLocalRepository repo;
	private final String namespace;
	private final Path path;
	protected final Path metaDir;
	
	public CoreLocalNamespace(CoreAbstractLocalRepository repo, String namespace, Path path, Path metaDir) {
		this.repo = Objects.requireNonNull(repo, "repo");
		this.namespace = Objects.requireNonNull(namespace, "namespace");
		this.path = Objects.requireNonNull(path, "path");
		this.metaDir = Objects.requireNonNull(metaDir, "metaDir");
	}
	
	@Override
	public String getNamespace() {
		return namespace;
	}
	
	public Path getPath() {
		return path;
	}

	@Nullable
	protected ConfigurationSection loadEntry(NamespacedKey key) throws IOException {
		var file = getEntryMetaFile(key);
		if (!file.isFile())
			return null;
		return JsonConfigurationFactory.INSTANCE.load(file);
	}

	@Override
	public RepositoryEntry getEntry(NamespacedKey key) {
		if (!namespace.equals(key.namespace()))
			return null;
		return repo.getLocalEntry(key);
	}

	@Override
	public RepositoryEntry getEntry(String key) {
		return repo.getLocalEntry(NamespacedKey.of(namespace, key));
	}

	@Override
	public RepositoryEntry track(String key, String file) {
		repo.ensureWritable();
		File metaFile = getEntryMetaFile(key);
		if (metaFile.exists())
			throw new RepositoryException("Entry with name " + key + " already exist");
		Path entryPath = FileUtils.getSecurePath(path, file);
		if (entryPath == null)
			throw new RepositoryException("Path does not represent a path within the namespace");
		if (!Files.exists(entryPath))
			throw new RepositoryException("Path does not exist!");
		NamespacedKey nskey = NamespacedKey.of(namespace, key);
		JsonConfiguration config = new JsonConfiguration();
		config.set("key", nskey.toString());
		config.set("root", relativize(entryPath));
		config.set("description", null);
		ArrayList<ConfigurationSection> entryFiles = new ArrayList<>();
		config.set("files", entryFiles);
		try {
			MessageDigest totalDigest = MessageDigest.getInstance(HASH_ALGORITHM);
			MessageDigest md = MessageDigest.getInstance(HASH_ALGORITHM);
			byte[] buff = new byte[DIGEST_BUFFER_SIZE];
			int digestLength = md.getDigestLength();
			byte[] checksumBuff = digestLength == 0 ? null : new byte[digestLength];
			final List<Path> files;
			try (Stream<Path> stream = Files.walk(entryPath)) {
				// sorted by relative path for a stable total checksum, see internalUpdate
				files = stream.filter(Files::isRegularFile).sorted(Comparator.comparing(this::relativize)).toList();
			}
			for (Path entryFilePath : files) {
				BasicFileAttributes attributes = Files.readAttributes(entryFilePath, BasicFileAttributes.class);
				long lastTouch = attributes.lastModifiedTime().toMillis();
				long size = attributes.size();
				byte[] rawChecksum = fileChecksum(md, buff, entryFilePath, checksumBuff);
				totalDigest.update(rawChecksum);
				String checksum = HexFormat.of().formatHex(rawChecksum);
				MemoryConfigurationSection fileCfg = new MemoryConfigurationSection(config);
				fileCfg.set("lastTouch", lastTouch);
				fileCfg.set("size", size);
				fileCfg.set("checksum", checksum);
				fileCfg.set("file", relativize(entryFilePath));
				entryFiles.add(fileCfg);
			}
			byte[] rawTotalChecksum = totalDigest.digest();
			config.set("checksum", HexFormat.of().formatHex(rawTotalChecksum));
		} catch (IOException | NoSuchAlgorithmException e) {
			throw new RepositoryException("Error while calclating checksum!", e);
		}
		try {
			FileUtils.ensureDir(metaFile.getParentFile());
			config.save(metaFile);
		} catch (IOException e) {
			throw new RepositoryException("Error while writing meta file", e);
		}
		RepositoryEntry entry = repo.createEntry(nskey, config);
		return entry;
	}

	@Override
	public NamespaceStatus getStatus() throws IOException {
		ArrayList<RepositoryEntry> touchedEntries = new ArrayList<>();
		Set<Path> roots = new HashSet<>();
		for (String entryKey : getEntryKeys()) {
			JsonConfiguration cfg = JsonConfigurationFactory.INSTANCE.load(getEntryMetaFile(entryKey));
			NamespacedKey key = NamespacedKey.of(namespace, entryKey);
			CoreRepositoryEntry entry = repo.createEntry(key, cfg);
			roots.add(resolve(entry.getRoot()));
			if (isTouched(entry, true)) {
				touchedEntries.add(entry);
			}
		}
		ArrayList<String> untracked = new ArrayList<>();
		try (Stream<Path> paths = Files.list(path)) {
			paths.forEach((child) -> {
				for (Path root : roots) {
					if (root.startsWith(child) || child.startsWith(root))
						return; // contains or is part of a tracked entry
				}
				untracked.add(relativize(child));
			});
		}
		return new CoreNamespaceStatus(this, touchedEntries, untracked);
	}

	protected boolean delete(String key) throws IOException {
		repo.ensureWritable();
		File metaFile = getEntryMetaFile(key);
		if (!metaFile.isFile())
			return false;
		JsonConfiguration config = JsonConfigurationFactory.INSTANCE.load(metaFile);
		Path fileRoot = resolve(config.getString("root"));
		if (Files.isDirectory(fileRoot)) {
			FileUtils.deleteDir(fileRoot);
		} else {
			Files.deleteIfExists(fileRoot);
		}
		Files.deleteIfExists(metaFile.toPath());
		repo.evictEntry(NamespacedKey.of(namespace, key));
		return true;
	}

	protected boolean isTouched(CoreRepositoryEntry entry, boolean shallow) throws IOException {
		MessageDigest md = null;
		byte[] buff = null;
		Set<Path> files = Set.of();
		byte[] checksumBuff = null;
		if (!shallow) {
			try {
				md = MessageDigest.getInstance(HASH_ALGORITHM);
			} catch (NoSuchAlgorithmException e) {
				throw new RepositoryException(e);
			}
			buff = new byte[DIGEST_BUFFER_SIZE];
			files = new HashSet<>(FileUtils.getFilesRecursive(resolve(entry.getRoot())));
			int digestLength = md.getDigestLength();
			checksumBuff = digestLength == 0 ? null : new byte[digestLength];
		}
		for (EntryFile file : entry.getFiles()) {
			Path filePath = resolve(file.file());
			if (!Files.exists(filePath))
				return true;
			BasicFileAttributes attributes = Files.readAttributes(filePath, BasicFileAttributes.class);
			if (attributes.lastModifiedTime().toMillis() != file.lastTouch())
				return true;
			if (attributes.size() != file.size())
				return true;
			if (!shallow) {
				files.remove(filePath);
				byte[] rawChecksum = fileChecksum(md, buff, filePath, checksumBuff);
				if (!file.matchChecksum(rawChecksum))
					return true;
			}
		}
		return !shallow && !files.isEmpty();
	}

	public Future<RepositoryEntryUpdate> update(CoreRepositoryEntry entry, boolean shallow) {
		try {
			return CompleteFuture.of(internalUpdate(entry, shallow));
		} catch(IOException | RuntimeException e) {
			return new CompleteFuture<>(e);
		}
	}

	protected RepositoryEntryUpdate internalUpdate(CoreRepositoryEntry entry, boolean shallow) throws IOException {
		repo.ensureWritable();
		synchronized (entry) { // entries are shared so concurrent updates of the same entry are serialized
			return internalUpdateEntry(entry, shallow);
		}
	}
	
	private RepositoryEntryUpdate internalUpdateEntry(CoreRepositoryEntry entry, boolean shallow) throws IOException {
		Path entryRoot = resolve(entry.getRoot());
		if (!Files.exists(entryRoot)) {
			File metaFile = getEntryMetaFile(entry.getNamespacedKey());
			Files.deleteIfExists(metaFile.toPath());
			repo.evictEntry(entry.getNamespacedKey());
			return new CoreRepositoryEntryUpdate(entry.getNamespacedKey(), Change.DELETED, List.of());
		}
		final MessageDigest totalChecksum;
		final MessageDigest md;
		final byte[] buff = new byte[DIGEST_BUFFER_SIZE];
		final Set<Path> files = new HashSet<>(FileUtils.getFilesRecursive(entryRoot));
		final byte[] checksumBuff;
		try {
			totalChecksum = MessageDigest.getInstance(HASH_ALGORITHM);
			md = MessageDigest.getInstance(HASH_ALGORITHM);
			int digestLength = md.getDigestLength();
			checksumBuff = digestLength == 0 ? null : new byte[digestLength];
		} catch (NoSuchAlgorithmException e) {
			throw new RepositoryException(e);
		}
		// file checksums by relative path, the total checksum is calculated in path order like in track
		final Map<String, byte[]> checksums = new TreeMap<>();
		boolean updated = false;
		Collection<? extends CoreEntryFile> entries = entry.getFiles();
		Iterator<? extends CoreEntryFile> entryIter = entries.iterator();
		ArrayList<Pair<String, Change>> changes = new ArrayList<>();
		while (entryIter.hasNext()) {
			CoreEntryFile file = entryIter.next();
			Path filePath = resolve(file.file());
			if (!Files.exists(filePath)) {
				entries.remove(file);
				updated = true;
				changes.add(Pair.of(file.file(), Change.DELETED));
				continue;
			}
			// if not shallow always re-calc checksum
			boolean fileUpdated = false;
			BasicFileAttributes attributes = Files.readAttributes(filePath, BasicFileAttributes.class);
			if (attributes.lastModifiedTime().toMillis() != file.lastTouch() || attributes.size() != file.size()) {
				fileUpdated = true;
				updated = true; // persist new attributes even if the content did not change
			}
			if (fileUpdated || !shallow) {
				file.setLastTouch(attributes.lastModifiedTime().toMillis());
				file.setSize(attributes.size());
				byte[] rawChecksum = fileChecksum(md, buff, filePath, checksumBuff);
				if (!file.matchChecksum(rawChecksum)) {
					file.setChecksum(rawChecksum.clone());
					fileUpdated = true;
					updated = true;
				}
			}
			checksums.put(file.file(), file.checksum());
			if (fileUpdated)
				changes.add(Pair.of(file.file(), Change.CHANGED));
			files.remove(filePath);
		}
		if (!files.isEmpty()) {
			updated = true;
			for (Path filePath : files.stream().sorted(Comparator.comparing(this::relativize)).toList()) {
				BasicFileAttributes attributes = Files.readAttributes(filePath, BasicFileAttributes.class);
				String rawFile = relativize(filePath);
				long lastTouch = attributes.lastModifiedTime().toMillis();
				long size = attributes.size();
				byte[] checksum = fileChecksum(md, buff, filePath, checksumBuff).clone();
				checksums.put(rawFile, checksum);
				entry.addFile(rawFile, lastTouch, checksum, size);
				changes.add(Pair.of(rawFile, Change.CREATED));
			}
		}
		for (byte[] checksum : checksums.values())
			totalChecksum.update(checksum);
		byte[] totalChecksumData = totalChecksum.digest();
		if (!entry.matchChecksum(totalChecksumData)) {
			updated = true;
			entry.setChecksum(totalChecksumData);
		}
		Change change = null;
		if (updated) {
			File metaFile = getEntryMetaFile(entry.getNamespacedKey());
			entry.toConfiguration(new JsonConfiguration()).save(metaFile);
			change = Change.CHANGED;
		}
		return new CoreRepositoryEntryUpdate(entry.getNamespacedKey(), change, changes);
	}

	private static byte[] fileChecksum(MessageDigest md, byte[] buff, Path path, byte[] checksumBuff) throws IOException {
		try (InputStream in = Files.newInputStream(path)) {
			int bytesRead;
			while ((bytesRead = in.read(buff)) != -1) {
				md.update(buff, 0, bytesRead);
			}
			if (checksumBuff == null)
				return md.digest();
			md.digest(checksumBuff, 0, checksumBuff.length);
			return checksumBuff;
		} catch (DigestException e) {
			throw new RepositoryException("Failed to create checksum!", e);
		}
	}

	@Override
	public Collection<RepositoryEntryUpdate> update() throws IOException {
		return internalUpdate();
	}

	protected Collection<RepositoryEntryUpdate> internalUpdate() throws IOException {
		ArrayList<RepositoryEntryUpdate> changes = null;
		for (String entryKey : getEntryKeys()) {
			NamespacedKey key = NamespacedKey.of(namespace, entryKey);
			CoreRepositoryEntry entry = repo.getCachedEntry(key);
			if (entry == null) {
				JsonConfiguration cfg = JsonConfigurationFactory.INSTANCE.load(getEntryMetaFile(entryKey));
				entry = repo.createEntry(key, cfg);
			}
			RepositoryEntryUpdate update = internalUpdate(entry, false);
			if (update.getEntryChange() == null && !update.hasFilesChanged())
				continue;
			if (changes == null)
				changes = new ArrayList<>();
			changes.add(update);
		}
		return changes == null ? List.of() : changes;
	}

	/**
	 * Returns the keys of all entries tracked by this namespace
	 * @return keys
	 * @throws IOException
	 */
	protected List<String> getEntryKeys() throws IOException {
		if (!Files.isDirectory(metaDir))
			return List.of();
		try (Stream<Path> files = Files.walk(metaDir)) {
			return files.filter(Files::isRegularFile)
					.map((file) -> metaDir.relativize(file).toString().replace('\\', '/'))
					.filter((file) -> file.endsWith(".json"))
					.map((file) -> file.substring(0, file.length() - 5))
					.sorted()
					.toList();
		}
	}

	protected File getEntryMetaFile(NamespacedKey key) {
		return getEntryMetaFile(key.key());
	}

	protected File getEntryMetaFile(String key) {
		return FileUtils.ensureSecurePath(metaDir, key + ".json").toFile();
	}

	/**
	 * Resolves the given path relative to this namespace
	 * @param relative path
	 * @return resolved path
	 * @throws IllegalArgumentException if the path does not resolve to a path within this namespace
	 */
	private Path resolve(String relative) {
		return FileUtils.ensureSecurePath(path, relative);
	}

	private String relativize(Path file) {
		return path.relativize(file).toString().replace('\\', '/');
	}

	@Override
	public Future<Boolean> delete() {
		try {
			repo.ensureWritable();
			internalDelete();
			repo.removeNamespace(this);
		} catch(IOException | RuntimeException e) {
			return new CompleteFuture<>(e);
		}
		return CompleteFuture.of(true);
	}

	protected void internalDelete() throws IOException {
		FileUtils.deleteDir(metaDir);
		FileUtils.deleteDir(path);
	}

}
