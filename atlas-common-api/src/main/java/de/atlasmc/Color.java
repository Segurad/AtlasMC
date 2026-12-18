package de.atlasmc;

import java.io.IOException;
import java.util.List;

import de.atlasmc.chat.ChatColor;
import de.atlasmc.io.codec.StreamCodec;
import de.atlasmc.nbt.NBTException;
import de.atlasmc.nbt.TagType;
import de.atlasmc.nbt.codec.CodecTags;
import de.atlasmc.nbt.codec.NBTCodec;
import de.atlasmc.nbt.io.NBTReader;
import de.atlasmc.nbt.io.NBTWriter;
import de.atlasmc.util.annotation.ThreadSafe;
import de.atlasmc.util.codec.CodecContext;

/**
 * Simple rgba color value
 */
@ThreadSafe
public final class Color implements ColorValue {
	
	public static final NBTCodec<Color> NBT_CODEC = new NBTCodec<Color>() {
		
		@Override
		public Class<?> getType() {
			return Color.class;
		}
		
		@Override
		public Color deserialize(Color value, NBTReader input, CodecContext context) throws IOException {
			switch (input.getType()) {
			case TagType.INT: {
				return Color.fromARGB(input.readIntTag());
			}
			case TagType.LIST: {
				if (input.getListType() != TagType.FLOAT)
					throw new NBTException("Expected float tag but was: " + input.getListType());
				input.readNextEntry();
				float r = input.readFloatTag();
				float g = input.readFloatTag();
				float b = input.readFloatTag();
				float a = input.getRestPayload() > 0 ? input.readFloatTag() : 0;
				Color c = Color.fromARGB(Color.asARGB(r, g, b, a));
				input.readNextEntry();
				return c;
			}
			default:
				throw new NBTException("Unexpected tag type: " + input.getType());
			}
		}
		
		@Override
		public boolean serialize(CharSequence key, Color value, NBTWriter output, CodecContext context) throws IOException {
			output.writeIntTag(key, value.asARGB());
			return true;
		}
		
		@Override
		public List<TagType> getTags() {
			return CodecTags.INT_LIST;
		}
	};
	
	public static final StreamCodec<Color> STREAM_CODEC = StreamCodec.intToObject(Color.class, Color::fromRGB, Color::asRGB);
	
	public static final Color 
	BLACK = new Color(0x00, 0x00, 0x00), 
	AQUA = new Color(0x00, 0xFF, 0xFF), 
	BLUE = new Color(0x00, 0x00, 0xFF),
	FUCHSIA = new Color(0xFF, 0x00, 0xFF), 
	GRAY =  new Color(0x80, 0x80, 0x80), 
	GREEN = new Color(0x00, 0x80, 0x00),
	LIME = new Color(0x00, 0xFF, 0x00),
	MAROON = new Color(0x80, 0x00, 0x00),
	NAVY = new Color(0x00, 0x00, 0x80),
	OLIVE = new Color(0x80, 0x80, 0x00),
	ORANGE = new Color(0xFF, 0xA5, 0x00),
	PURPLE = new Color(0x80, 0x00, 0x80),
	RED = new Color(0xFF, 0x00, 0x00), 
	SILVER = new Color(0xC0, 0xC0, 0xC0), 
	TEAL = new Color(0x00, 0x80, 0x80),
	WHITE = new Color(0xFF, 0xFF, 0xFF),
	YELLOW = new Color(0xFF, 0xFF, 0x00);
	
	private static final List<Color> VALUES;

	static {
		VALUES = List.of(
				AQUA,
				BLACK,
				BLUE,
				FUCHSIA,
				GRAY,
				GREEN,
				LIME,
				MAROON,
				NAVY,
				OLIVE,
				ORANGE,
				PURPLE,
				RED,
				SILVER,
				TEAL,
				WHITE,
				YELLOW);
	}

	public final byte r; 
	public final byte g; 
	public final byte b; 
	public final byte a;
	
	public  Color(int red, int green, int blue) {
		this(red, green, blue, 0);
	}
	
	public  Color(int red, int green, int blue, int alpha) {
		if (red < 0 || red > 255) 
			throw new IllegalArgumentException("Red is not between 0 and 255: " + red);
		if (green < 0 || green > 255) 
			throw new IllegalArgumentException("Green is not between 0 and 255: " + green);
		if (blue < 0 || blue > 255) 
			throw new IllegalArgumentException("Blue is not between 0 and 255: " + blue);
		if (alpha < 0 || alpha > 255)
			throw new IllegalArgumentException("Alpha is not between 0 and 255: " + alpha);
		this.r = (byte) red;
		this.g = (byte) green;
		this.b = (byte) blue;
		this.a = (byte) alpha;
	}
	
	public Color(Color color) {
		this(color.r & 0xFF, color.g & 0xFF, color.b & 0xFF, color.a & 0xFF);
	}
	
	private Color(int rgb) {
		this((rgb & 0xFF0000) >> 16, (rgb & 0xFF00) >> 8, rgb & 0xFF, (rgb & 0xFF000000) >> 24 & 0xFF);
	}

	public Color mixColors(Color... colors) {
		final int red = r & 0xFF;
		final int green = g & 0xFF;
		final int blue = b & 0xFF;
		int allR = red;
		int allG = green;
		int allB = blue;
		int allMax = Math.max(Math.max(red, green), blue);
		
		for (Color color : colors) {
			final int cr = color.r & 0xFF;
			final int cg = color.g & 0xFF;
			final int cb = color.b & 0xFF;
			allR += cr;
			allG += cg;
			allB += cb;
			allMax += Math.max(Math.max(cr, cg), cb);
		}
		
		float averageR = (allR / (colors.length + 1));
	    float averageG = (allG / (colors.length + 1));
	    float averageB = (allB / (colors.length + 1));
	    float averageMax = (allMax / (colors.length + 1));
	    
	    float maxOfAverage = Math.max(Math.max(averageR, averageG), averageB);
	    if (maxOfAverage == 0)
	    	return new Color(0, 0, 0);
	    float gainFactor = averageMax / maxOfAverage;
	    
	    return new Color(Math.min(255, (int)(averageR * gainFactor)), Math.min(255, (int)(averageG * gainFactor)), Math.min(255, (int)(averageB * gainFactor)));
	}

	public String toRGBString() {
		return "RGB:" + (r & 0xFF) + "," + (g & 0xFF) + "," + (b & 0xFF);
	}

	@Override
	public String toString() {
		return toRGBString();
	}

	@Override
	public int asRGB() {
		return (r & 0xFF) << 16 | (g & 0xFF) << 8 | (b & 0xFF);
	}
	
	@Override
	public int asARGB() {
		return (a & 0xFF) << 24 | (r & 0xFF) << 16 | (g & 0xFF) << 8 | (b & 0xFF);
	}

	public static Color fromRGB(int color) {
		return fromARGB(color & 0xFFFFFF);
	}
	
	public static Color fromARGB(int color) {
		if ((color & 0xFF000000) == 0) {
			for (Color c : VALUES) {
				if (c.asRGB() == color)
					return c;
			}
		}
		return new Color(color);
	}
	
	@Override
	public int hashCode() {
		final int prime = 31;
		int result = 1;
		result = prime * result + r;
		result = prime * result + g;
		result = prime * result + b;
		result = prime * result + a;
		return result;
	}
	
	@Override
	public String asConsoleColor() {
		return asConsoleColor(r & 0xFF, g & 0xFF, b & 0xFF);
	}
	
	public static String asConsoleColor(int rgb) {
		return asConsoleColor((rgb & 0xFF0000) >> 16, (rgb & 0xFF00) >> 8, rgb & 0xFF);
	}
	
	public static String asConsoleColor(int r, int g, int b) {
		return new StringBuilder(22)
				.append("\033[38;2;")
				.append(r).append(';')
				.append(g).append(';')
				.append(b).append('m')
				.toString();
	}

	@Override
	public boolean equals(Object obj) {
		if (obj == null)
			return false;
		if (obj == this)
			return true;
		if (obj.getClass() != Color.class)
			return false;
		Color color = (Color) obj;
		return r == color.r && g == color.g && b == color.b && a == color.a;
	}
	
	public static int asRGB(float r, float g, float b) {
		return asARGB(r, g, b, 0) & 0xFFFFFF;
	}
	
	public static int asARGB(float red, float green, float blue, float alpha) {
		final int r = Math.round(Math.clamp(red, 0f, 1f) * 255);
		final int g = Math.round(Math.clamp(green, 0f, 1f) * 255);
		final int b = Math.round(Math.clamp(blue, 0f, 1f) * 255);
		final int a = Math.round(Math.clamp(alpha, 0f, 1f) * 255);
		return a << 24 | r << 16 | g << 8 | b;
	}

	@Override
	public Color asColor() {
		return this;
	}

	@Override
	public ChatColor asChatColor() {
		return ChatColor.getByColor(this);
	}
	
}
