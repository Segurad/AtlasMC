package de.atlasmc.node.map;

import java.io.BufferedInputStream;
import java.io.BufferedOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Locale;
import java.util.Objects;

import de.atlasmc.Atlas;
import de.atlasmc.log.Log;
import de.atlasmc.util.annotation.NotNull;
import de.atlasmc.util.annotation.Nullable;
import de.atlasmc.util.annotation.ThreadSafe;
import de.atlasmc.util.annotation.UnsafeAPI;

/**
 * Immutable lookup table from RGB colors to the ID of the nearest {@link MapColor}.<br>
 * The table holds one entry per bucket of {@link #getBits()} bits per channel.
 * The cache used by {@link MapColor#matchColor(int)} is available via {@link MapColor#getCache()}.
 */
@ThreadSafe
public final class MapColorCache {

	private static final boolean GENERATE_CACHE_FILE = Boolean.parseBoolean(System.getProperty("de.atlasmc.map.colorCacheGenerate", "true"));
	private static final int CACHE_FILE_MAGIC = 0x41434D43; // "ACMC"

	private final Mode mode;
	private final byte[] cache;

	private MapColorCache(Mode mode, byte[] cache) { // for internal use
		this.mode = mode;
		this.cache = cache;
	}

	/**
	 * Returns the mode this cache was built for.
	 * @return mode
	 */
	@NotNull
	public Mode getMode() {
		return mode;
	}

	/**
	 * Returns the number of bits per color channel used as index.
	 * @return bits per channel
	 */
	public int getBits() {
		return mode.bits;
	}

	/**
	 * Returns the number of entries of this cache.
	 * @return size
	 */
	public int size() {
		return cache.length;
	}

	/**
	 * Returns the ID of the nearest MapColor to the given RGB value.<br>
	 * The alpha value is ignored, use {@link MapColor#matchColor(int)} to respect transparency.
	 * @param rgb color
	 * @return MapColor ID
	 */
	public byte matchColor(int rgb) {
		return cache[index(mode.bits, rgb)];
	}

	/**
	 * Returns the backing array of this cache.<br>
	 * The returned array is <b>NOT</b> a copy and changes will modify the results of {@link MapColor#matchColor(int)}.
	 * @return cache
	 */
	@UnsafeAPI
	@NotNull
	public byte[] getCacheUnsafe() {
		return cache;
	}

	/**
	 * Returns a copy of the backing array of this cache.
	 * @return cache copy
	 */
	@NotNull
	public byte[] getCache() {
		return cache.clone();
	}

	/**
	 * Copies this cache to the given array.
	 * @param dest array with at least {@link #size()} elements
	 * @throws IndexOutOfBoundsException if dest is too small
	 */
	public void copyTo(@NotNull byte[] dest) {
		copyTo(dest, 0);
	}

	/**
	 * Copies this cache to the given array starting at offset.
	 * @param dest array with at least offset + {@link #size()} elements
	 * @param offset start index in dest
	 * @throws IndexOutOfBoundsException if dest is too small or offset is negative
	 */
	public void copyTo(@NotNull byte[] dest, int offset) {
		Objects.requireNonNull(dest, "dest");
		Objects.checkFromIndexSize(offset, cache.length, dest.length);
		System.arraycopy(cache, 0, dest, offset, cache.length);
	}

	/**
	 * Returns the cache directory {@code <atlas.workDir>/cache/map}.
	 */
	static Path getCacheDir() {
		return Path.of(System.getProperty("atlas.workDir", "."), "cache", "map");
	}

	/**
	 * Builds the cache of the given mode and writes it to the directory.
	 * @return the written file
	 */
	static Path generateFile(Path dir, Mode mode) throws IOException {
		final Path file = dir.resolve(mode.fileName);
		writeFile(file, build(mode));
		return file;
	}

	/**
	 * Loads the cache file of the mode or builds the cache if the file is missing or invalid.
	 */
	static MapColorCache loadOrBuild(Mode mode) {
		final Log log = Atlas.getLogger(); // null outside a running server (tests, cache generation)
		final Path file = getCacheDir().resolve(mode.fileName);
		MapColorCache cache = readFile(file, mode, log);
		if (cache != null)
			return cache;
		if (mode == Mode.FULL && log != null) {
			if (GENERATE_CACHE_FILE)
				log.warn("Building the full map color cache at runtime, this takes several seconds. It will be written to {} for the next start", file);
			else
				log.warn("Building the full map color cache at runtime, this takes several seconds. Generate {} or enable de.atlasmc.map.colorCacheGenerate to avoid this", file);
		}
		cache = build(mode);
		if (GENERATE_CACHE_FILE) {
			try {
				writeFile(file, cache);
				if (log != null)
					log.info("Generated map color cache file: {}", file);
			} catch (IOException e) {
				if (log != null)
					log.error("Error while writing map color cache file: " + file, e);
			}
		}
		return cache;
	}

	/**
	 * Builds a cache. Each entry holds the nearest color of the bucket's centre.
	 */
	static MapColorCache build(Mode mode) {
		if (mode == Mode.NONE)
			throw new IllegalArgumentException("Can not build a cache for mode NONE");
		final int bits = mode.bits;
		final int size = 1 << (bits * 3);
		final int mask = (1 << bits) - 1;
		final int shift = 8 - bits;
		final int centre = (1 << shift) >> 1;
		final byte[] cache = new byte[size];
		for (int i = 0; i < size; i++) {
			final int r = ((i >> (bits * 2)) & mask) << shift | centre;
			final int g = ((i >> bits) & mask) << shift | centre;
			final int b = (i & mask) << shift | centre;
			cache[i] = MapColor.findNearest(r, g, b);
		}
		return new MapColorCache(mode, cache);
	}

	private static void writeFile(Path file, MapColorCache cache) throws IOException {
		final Path dir = file.getParent();
		if (dir != null)
			Files.createDirectories(dir);
		try (DataOutputStream out = new DataOutputStream(new BufferedOutputStream(Files.newOutputStream(file)))) {
			out.writeInt(CACHE_FILE_MAGIC);
			out.writeInt(cache.mode.bits);
			out.writeInt(MapColor.colorTableHash());
			out.write(cache.cache);
		}
	}

	/**
	 * Reads a cache file written by {@link #writeFile(Path, MapColorCache)}.
	 * @return the cache or null if the file is missing, unreadable or does not match the current color table
	 */
	private static MapColorCache readFile(Path file, Mode mode, @Nullable Log log) {
		final int size = 1 << (mode.bits * 3);
		if (!Files.exists(file))
			return null; // cache files are optional
		try {
			if (!Files.isRegularFile(file) || Files.size(file) != 12 + size) { // 3 int header + cache
				if (log != null)
					log.warn("Ignoring map color cache file with invalid size, rebuilding cache: {}", file);
				return null;
			}
			final byte[] cache = new byte[size];
			try (DataInputStream in = new DataInputStream(new BufferedInputStream(Files.newInputStream(file)))) {
				if (in.readInt() != CACHE_FILE_MAGIC || in.readInt() != mode.bits || in.readInt() != MapColor.colorTableHash()) {
					if (log != null)
						log.warn("Ignoring outdated or foreign map color cache file, rebuilding cache: {}", file);
					return null;
				}
				in.readFully(cache);
			}
			final int length = MapColor.getColorCount();
			for (byte id : cache) {
				final int i = id & 0xFF;
				if (i < 4 || i >= length) { // never NONE or outside the color table
					if (log != null)
						log.warn("Ignoring corrupt map color cache file, rebuilding cache: {}", file);
					return null;
				}
			}
			return new MapColorCache(mode, cache);
		} catch (IOException e) {
			if (log != null)
				log.error("Error while reading map color cache file: " + file, e);
			return null; // fall back to building the cache
		}
	}

	private static int index(int bits, int rgb) {
		final int mask = (1 << bits) - 1;
		final int shift = 8 - bits;
		return ((rgb >> (16 + shift)) & mask) << (bits * 2) | ((rgb >> (8 + shift)) & mask) << bits | ((rgb >> shift) & mask);
	}

	/**
	 * Cache modes selected by the property {@code de.atlasmc.map.colorCache}.
	 */
	public static enum Mode {

		/**
		 * No cache, every color is matched by searching all map colors
		 */
		NONE(0, null),
		/**
		 * 6 bits per channel, 256 KiB
		 */
		QUANTIZED(6, "map_color_cache_quantized.bin"),
		/**
		 * 8 bits per channel, 16 MiB
		 */
		FULL(8, "map_color_cache_full.bin");

		private final int bits;
		private final String fileName;

		private Mode(int bits, String fileName) {
			this.bits = bits;
			this.fileName = fileName;
		}

		/**
		 * Returns the number of bits per color channel.
		 * @return bits or 0 for {@link #NONE}
		 */
		public int getBits() {
			return bits;
		}

		/**
		 * Returns the name of the cache file in {@code <atlas.workDir>/cache/map}.
		 * @return file name or null for {@link #NONE}
		 */
		@Nullable
		public String getFileName() {
			return fileName;
		}

		/**
		 * Parses a mode name case insensitive.
		 * @param value mode name
		 * @return mode or {@link #QUANTIZED} if value is null or invalid
		 */
		@NotNull
		public static Mode parse(@Nullable String value) {
			if (value == null)
				return QUANTIZED;
			return switch (value.toLowerCase(Locale.ROOT)) {
				case "none" -> NONE;
				case "full" -> FULL;
				default -> QUANTIZED; // invalid values fall back to the default
			};
		}

	}

}
