package de.atlasmc.node.map;

import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.file.Path;
import java.util.Locale;
import java.util.Objects;

import de.atlasmc.Color;
import de.atlasmc.util.annotation.NotNull;
import de.atlasmc.util.annotation.Nullable;
import de.atlasmc.node.block.Block;
import de.atlasmc.node.world.Region;
import de.atlasmc.node.world.World;

public final class MapColor {

	//https://minecraft.gamepedia.com/Map_item_format
	
	public static final int LEVEL_NORMAL = 2,
			LEVEL_LOW = 0,
			LEVEL_LOWER = 1,
			LEVEL_LOWEST = 3;
	private static final MapColorCache.Mode CACHE_MODE = MapColorCache.Mode.parse(System.getProperty("de.atlasmc.map.colorCache"));
	private static final Object CACHE_LOCK = new Object();
	private static volatile MapColorCache cache;
	private static final MapColor[] COLORS;
	public static final MapColor 
	NONE,
	GRASS,
	SAND,
	WOOL,
	FIRE,
	ICE,
	METAL,
	PLANT,
	SNOW,
	CLAY,
	
	DIRT,
	STONE,
	WATER,
	WOOD,
	QUARTZ,
	COLOR_ORANGE,
	COLOR_MAGENTA,
	COLOR_LIGHT_BLUE,
	COLOR_YELLOW,
	COLOR_LIGHT_GREEN,
	
	COLOR_PINK,
	COLOR_GRAY,
	COLOR_LIGHT_GRAY,
	COLOR_CYAN,
	COLOR_PURPLE,
	COLOR_BLUE,
	COLOR_BROWN,
	COLOR_GREEN,
	COLOR_RED,
	COLOR_BLACK,
	
	GOLD,
	DIAMOND,
	LAPIS,
	EMERALD,
	PODZOL,
	NETHER,
	TERRACOTTA_WHITE,
	TERRACOTTA_ORANGE,
	TERRACOTTA_MAGENTA,
	TERRACOTTA_LIGHT_BLUE,
	
	TERRACOTTA_YELLOW,
	TERRACOTTA_LIGHT_GREEN,
	TERRACOTTA_PINK,
	TERRACOTTA_GRAY,
	TERRACOTTA_LIGHT_GRAY,
	TERRACOTTA_CYAN,
	TERRACOTTA_PURPLE,
	TERRACOTTA_BLUE,
	TERRACOTTA_BROWN,
	TERRACOTTA_GREEN,
	
	TERRACOTTA_RED,
	TERRACOTTA_BLACK,
	CRIMSON_NYLIUM,
	CRIMSON_STEM,
	CRIMSON_HYPHAE,
	WARPED_NYLIUM,
	WARPED_STEM,
	WARPED_HYPHAE,
	WARPED_WART_BLOCK;
	
	
	static {
		COLORS = buildMapColors();
		NONE = COLORS[0];
		GRASS = COLORS[6];
		SAND = COLORS[10];
		WOOL = COLORS[14];
		FIRE = COLORS[18];
		ICE = COLORS[22];
		METAL = COLORS[26];
		PLANT = COLORS[30];
		SNOW = COLORS[34];
		CLAY = COLORS[38];
		
		DIRT = COLORS[42];
		STONE = COLORS[46];
		WATER = COLORS[50];
		WOOD = COLORS[54];
		QUARTZ = COLORS[58];
		COLOR_ORANGE = COLORS[62];
		COLOR_MAGENTA = COLORS[66];
		COLOR_LIGHT_BLUE = COLORS[70];
		COLOR_YELLOW = COLORS[74];
		COLOR_LIGHT_GREEN = COLORS[78];
		
		COLOR_PINK = COLORS[82];
		COLOR_GRAY = COLORS[86];
		COLOR_LIGHT_GRAY = COLORS[90];
		COLOR_CYAN = COLORS[94];
		COLOR_PURPLE = COLORS[98];
		COLOR_BLUE = COLORS[102];
		COLOR_BROWN = COLORS[106];
		COLOR_GREEN = COLORS[110];
		COLOR_RED = COLORS[114];
		COLOR_BLACK = COLORS[118];
		
		GOLD = COLORS[122];
		DIAMOND = COLORS[126];
		LAPIS = COLORS[130];
		EMERALD = COLORS[134];
		PODZOL = COLORS[138];
		NETHER = COLORS[142];
		TERRACOTTA_WHITE = COLORS[146];
		TERRACOTTA_ORANGE = COLORS[150];
		TERRACOTTA_MAGENTA = COLORS[154];
		TERRACOTTA_LIGHT_BLUE = COLORS[158];
		
		TERRACOTTA_YELLOW = COLORS[162];
		TERRACOTTA_LIGHT_GREEN = COLORS[166];
		TERRACOTTA_PINK = COLORS[170];
		TERRACOTTA_GRAY = COLORS[174];
		TERRACOTTA_LIGHT_GRAY = COLORS[178];
		TERRACOTTA_CYAN = COLORS[182];
		TERRACOTTA_PURPLE = COLORS[186];
		TERRACOTTA_BLUE = COLORS[190];
		TERRACOTTA_BROWN = COLORS[194];
		TERRACOTTA_GREEN = COLORS[198];
		
		TERRACOTTA_RED = COLORS[202];
		TERRACOTTA_BLACK = COLORS[206];
		CRIMSON_NYLIUM = COLORS[210];
		CRIMSON_STEM = COLORS[214];
		CRIMSON_HYPHAE = COLORS[218];
		WARPED_NYLIUM = COLORS[222];
		WARPED_STEM = COLORS[226];
		WARPED_HYPHAE = COLORS[230];
		WARPED_WART_BLOCK = COLORS[234];
	}
	
	private final byte level;
	private final byte R;
	private final byte G;
	private final byte B;
	private final byte baseID;
	private final byte ID;
	private final int argb;

	private MapColor(int r, int g, int b, int level, int id, int bid) {
		this.R = (byte) r;
		this.B = (byte) b;
		this.G = (byte) g;
		this.level = (byte) level;
		this.ID = (byte) id;
		this.baseID = (byte) bid;
		this.argb = bid == 0 ? 0 : 0xFF000000 | r << 16 | g << 8 | b; // NONE is transparent
	}

	/**
	 * Returns the ARGB value of this MapColor.<br>
	 * The shades of {@link #NONE} are fully transparent (0), all other colors are opaque.
	 * @return ARGB color
	 */
	public int getARGB() {
		return argb;
	}
	
	/**
	 * 
	 * @return the Red value
	 */
	public int getB() {
		return B & 0xFF;
	}
	
	/**
	 * 
	 * @return the id of the color group
	 */
	public int getBaseID() {
		return baseID & 0xFF;
	}
	
	/**
	 * 
	 * @return the Green value
	 */
	public int getG() {
		return G & 0xFF;
	}
	
	/**
	 * 
	 * @return the color's id
	 */
	public byte getID() {
		return ID;
	}
	
	/**
	 * 
	 * @return the red value
	 */
	public int getR() {
		return R & 0xFF;
	}
	
	/**
	 * 
	 * @return true if the MapColor has a darker color
	 */
	public boolean hasDarkerColor() {
		return level != LEVEL_LOWEST;
	}
	
	/**
	 * 
	 * @return true if the MapColor has i lighter color
	 */
	public boolean hasLighterColor() {
		return level != LEVEL_NORMAL;
	}
	
	/**
	 * 
	 * @return return the Color of this MapColor
	 */
	public Color getColor() {
		return new Color(R & 0xFF, G & 0xFF, B & 0xFF);
	}
	
	public static MapData imageToMap(String name, BufferedImage buffimg) {
		if (buffimg == null) 
			return null;
		final int width = buffimg.getWidth();
		final int height = buffimg.getHeight();
		final int[] pixels = buffimg.getRGB(0, 0, width, height, null, 0, width);
		final byte[] map = new byte[width*height];
		matchColors(pixels, map);
		return new MapData(map, width, height, MapData.SOURCE_IMAGE, name);
	}
	
	public static BufferedImage resizeImage(BufferedImage image, int newwith, int newheight) {
		BufferedImage newimage = new BufferedImage(newwith, newheight, BufferedImage.TYPE_INT_ARGB);
		Graphics2D graphics = newimage.createGraphics();
		graphics.drawImage(image, null, 0, 0);
		graphics.dispose();
		return newimage;
	}

	/**
	 * Returns the byte ID of the nearest MapColor to the RGBA input.<br>
	 * If the alpha value is lower than 128 this method will always return the ID of {@link MapColor#NONE}
	 * @param color
	 * @return MapColor ID
	 */
	public static byte matchColor(int color) {
		return matchColor(color, initCache());
	}

	private static byte matchColor(int color, @Nullable MapColorCache cache) {
		if ((color >>> 24) < 128) // unsigned alpha, mostly transparent pixels stay transparent
			return NONE.ID;
		if (cache != null)
			return cache.matchColor(color);
		return findNearest(color >> 16 & 0xFF, color >> 8 & 0xFF, color & 0xFF);
	}

	/**
	 * Translates ARGB colors to MapColor IDs, see {@link #matchColor(int)}.
	 * @param colors ARGB colors
	 * @param dest array for the IDs with at least colors.length elements
	 * @throws IndexOutOfBoundsException if dest is too small
	 */
	public static void matchColors(@NotNull int[] colors, @NotNull byte[] dest) {
		matchColors(colors, 0, dest, 0, colors.length);
	}

	/**
	 * Translates ARGB colors to MapColor IDs, see {@link #matchColor(int)}.
	 * @param colors ARGB colors
	 * @param colorsOffset start index in colors
	 * @param dest array for the IDs
	 * @param destOffset start index in dest
	 * @param length number of colors to translate
	 * @throws IndexOutOfBoundsException if a range is outside its array
	 */
	public static void matchColors(@NotNull int[] colors, int colorsOffset, @NotNull byte[] dest, int destOffset, int length) {
		Objects.checkFromIndexSize(colorsOffset, length, colors.length);
		Objects.checkFromIndexSize(destOffset, length, dest.length);
		final MapColorCache cache = initCache();
		for (int i = 0; i < length; i++)
			dest[destOffset + i] = matchColor(colors[colorsOffset + i], cache);
	}

	/**
	 * Translates MapColor IDs to ARGB colors, see {@link #getARGB()}.
	 * @param ids MapColor IDs
	 * @param dest array for the colors with at least ids.length elements
	 * @throws IndexOutOfBoundsException if dest is too small or an ID is unknown
	 */
	public static void toARGB(@NotNull byte[] ids, @NotNull int[] dest) {
		toARGB(ids, 0, dest, 0, ids.length);
	}

	/**
	 * Translates MapColor IDs to ARGB colors, see {@link #getARGB()}.
	 * @param ids MapColor IDs
	 * @param idsOffset start index in ids
	 * @param dest array for the colors
	 * @param destOffset start index in dest
	 * @param length number of IDs to translate
	 * @throws IndexOutOfBoundsException if a range is outside its array or an ID is unknown
	 */
	public static void toARGB(@NotNull byte[] ids, int idsOffset, @NotNull int[] dest, int destOffset, int length) {
		Objects.checkFromIndexSize(idsOffset, length, ids.length);
		Objects.checkFromIndexSize(destOffset, length, dest.length);
		for (int i = 0; i < length; i++)
			dest[destOffset + i] = COLORS[ids[idsOffset + i] & 0xFF].argb;
	}

	/**
	 * Returns the cache mode selected by the property {@code de.atlasmc.map.colorCache}.
	 * @return cache mode
	 */
	@NotNull
	public static MapColorCache.Mode getCacheMode() {
		return CACHE_MODE;
	}

	/**
	 * Returns whether or not the color cache is initialized.<br>
	 * Always false if the cache mode is {@link MapColorCache.Mode#NONE}.
	 * @return true if initialized
	 */
	public static boolean isCacheInitialized() {
		return cache != null;
	}

	/**
	 * Returns the color cache without initializing it.
	 * @return cache or null if not initialized or the cache mode is {@link MapColorCache.Mode#NONE}
	 */
	@Nullable
	public static MapColorCache getCache() {
		return cache;
	}

	/**
	 * Initializes the color cache if not already done and returns it.<br>
	 * Loads the cache file or builds the cache, which can block for several seconds with {@link MapColorCache.Mode#FULL}.
	 * Otherwise the cache is initialized by the first call of {@link #matchColor(int)}.
	 * @return cache or null if the cache mode is {@link MapColorCache.Mode#NONE}
	 */
	@Nullable
	public static MapColorCache initCache() {
		MapColorCache cache = MapColor.cache;
		if (cache != null || CACHE_MODE == MapColorCache.Mode.NONE)
			return cache;
		synchronized (CACHE_LOCK) {
			cache = MapColor.cache;
			if (cache == null)
				MapColor.cache = cache = MapColorCache.loadOrBuild(CACHE_MODE);
		}
		return cache;
	}

	/**
	 * Returns the ID of the nearest non transparent MapColor by brute force.
	 */
	static byte findNearest(int r, int g, int b) {
		int index = 2;
		double distance = -1.0;
		final int length = COLORS.length;
		for (int i = 4; i < length; i++) { // skip the 4 transparent NONE shades
			final double d = getDistance(r, g, b, COLORS[i]);
			if (d < distance || distance == -1.0) {
				distance = d;
				index = i;
			}
		}
		return COLORS[index].ID;
	}
	
	public static BufferedImage mapToImage(MapData data) {
		if (data == null) 
			return null;
		final int width = data.getWidth();
		final int height = data.getHeight();
		final int[] pixels = new int[width*height];
		toARGB(data.getPixels(), 0, pixels, 0, pixels.length);
		final BufferedImage img = new BufferedImage(width, height, BufferedImage.TYPE_INT_ARGB);
		img.setRGB(0, 0, width, height, pixels, 0, width);
		return img;
	}
	
	@NotNull
	public static MapData regionToMap(final Region region, final World world) {
		Objects.requireNonNull(region, "region");
		final int width = (int) region.getWidhtX();
		final int height = (int) region.getWidhtZ();
		final byte[] map = new byte[width*height];
		final int wx = (int) region.getMinX();
		final int wz = (int) region.getMinZ();
		for (int z = 0; z < height; z++) {
			for (int x = 0; x < width; x++) {
				final Block b = world.getHighestBlockAt(wx+x, wz+z);
				MapColor c = byID(b.getType().getColorID());
				int y = world.getHighestBlockYAt(wx+x, wz+z-1);
				if (y > b.getY()) {
					int ty = world.getHighestBlockYAt(wx+x, wz+z-2);
					if (ty > y) {
						y = ty;
						ty = world.getHighestBlockYAt(wx+x, wz+z-3);
						if (ty > y) {
							c = COLORS[c.baseID*4+LEVEL_LOWEST];
						} else c = COLORS[c.baseID*4+LEVEL_LOWER];
					} else c = COLORS[c.baseID*4+LEVEL_LOW];
				}
				map[x+z*width] = c.ID;
			}
		}
		return new MapData(map, width, height, MapData.SOURCE_WORLD, world.getName());
	}
	
	/**
	 * 
	 * @param id
	 * @return the MapColor with the id
	 */
	public static MapColor byID(byte id) {
		return COLORS[id & 0xFF];
	}
	
	/**
	 * 
	 * @param id
	 * @return the MapColor with the baseID
	 */
	public static MapColor byBaseID(int id) {
		return COLORS[id*4+LEVEL_NORMAL];
	}
	
	/**
	 * Returns the Distance between RGB and {@link MapColor}
	 * @param r
	 * @param g
	 * @param b
	 * @param color
	 * @return distance
	 */
	private static double getDistance(int r, int g, int b, MapColor color) {
		final double deltaR = color.getR()-r;
		final double deltaG = color.getG()-g;
		final double deltaB = color.getB()-b;
		return (deltaR*deltaR)+(deltaG*deltaG)+(deltaB*deltaB);
	}

	/**
	 * Generates the RGB to map color cache files.<br>
	 * Usage: {@code MapColor [quantized|full|all] [output directory]}<br>
	 * The output directory defaults to {@code <atlas.workDir>/cache/map}.
	 */
	public static void main(String[] args) throws IOException {
		final String mode = args.length > 0 ? args[0].toLowerCase(Locale.ROOT) : "all";
		final Path dir = args.length > 1 ? Path.of(args[1]) : MapColorCache.getCacheDir();
		switch (mode) {
			case "quantized" -> generateCacheFile(dir, MapColorCache.Mode.QUANTIZED);
			case "full" -> generateCacheFile(dir, MapColorCache.Mode.FULL);
			case "all" -> {
				generateCacheFile(dir, MapColorCache.Mode.QUANTIZED);
				generateCacheFile(dir, MapColorCache.Mode.FULL);
			}
			default -> {
				System.err.println("Usage: MapColor [quantized|full|all] [output directory]");
				System.exit(1);
			}
		}
	}
	
	private static void generateCacheFile(Path dir, MapColorCache.Mode mode) throws IOException {
		System.out.println("Generating " + dir.resolve(mode.getFileName()).toAbsolutePath() + " ...");
		MapColorCache.generateFile(dir, mode);
	}
	
	/**
	 * Returns the number of MapColors.
	 */
	static int getColorCount() {
		return COLORS.length;
	}
	
	/**
	 * Returns a hash of all map color RGB values, used to detect cache files of a different color table.
	 */
	static int colorTableHash() {
		int hash = 1;
		for (MapColor color : COLORS)
			hash = 31 * hash + (color.getR() << 16 | color.getG() << 8 | color.getB());
		return hash;
	}
	
	private static MapColor[] buildMapColors() {
		final int[] c = new int[] {
			0,0,0,
			127, 178, 56,
			247, 233, 163,
			199, 199, 199,
			255, 0, 0,
			160, 160, 255,
			167, 167, 167,
			0, 124, 0,
			255, 255, 255,
			164, 168, 184,
			151, 109, 77,
			112, 112, 112,
			64, 64, 255,
			143, 119, 72,
			255, 252, 245,
			216, 127, 51,
			178, 76, 216,
			102, 153, 216,
			229, 229, 51,
			127, 204, 25,
			242, 127, 165,
			76, 76, 76,
			153, 153, 153,
			76, 127, 153,
			127, 63, 178,
			51, 76, 178,
			102, 76, 51,
			102, 127, 51,
			153, 51, 51,
			25, 25, 25,
			250, 238, 77,
			92, 219, 213,
			74, 128, 255,
			0, 217, 58,
			129, 86, 49,
			112, 2, 0,
			209, 177, 161,
			159, 82, 36,
			149, 87, 108,
			112, 108, 138,
			186, 133, 36,
			103, 117, 53,
			160, 77, 78,
			57, 41, 35,
			135, 107, 98,
			87, 92, 92,
			122, 73, 88,
			76, 62, 92,
			76, 50, 35,
			76, 82, 42,
			142, 60, 46,
			37, 22, 16,
			189, 48, 49,
			148, 63, 97,
			92, 25, 29,
			22, 126, 134,
			58, 142, 140,
			86, 44, 62,
			20, 180, 133,
		};
		final int size = c.length/3;
		final MapColor[] colors = new MapColor[size*4];
		for (int i = 0; i < size; i++) {
			final int j = i;
			final int r = c[j*3];
			final int g = c[j*3+1];
			final int b = c[j*3+2];
			colors[j*4+LEVEL_LOW] = new MapColor(r*180/255, g*180/255, b*180/255, LEVEL_LOW, j*4+LEVEL_LOW, j);
			colors[j*4+LEVEL_LOWER] = new MapColor(r*220/255,g*220/255, b*220/255, LEVEL_LOWER, j*4+LEVEL_LOWER, j);
			colors[j*4+LEVEL_NORMAL] = new MapColor(r, g, b, LEVEL_NORMAL, j*4+LEVEL_NORMAL, j);
			colors[j*4+LEVEL_LOWEST] = new MapColor(r*135/255, g*135/255, b*135/255, LEVEL_LOWEST, j*4+LEVEL_LOWEST, j);
		}
		return colors;
	}
		
}
