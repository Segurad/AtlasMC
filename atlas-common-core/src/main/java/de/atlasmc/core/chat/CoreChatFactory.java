package de.atlasmc.core.chat;

import java.io.IOException;
import java.util.List;
import java.util.Objects;

import de.atlasmc.Color;
import de.atlasmc.ColorValue;
import de.atlasmc.chat.Chat;
import de.atlasmc.chat.ChatColor;
import de.atlasmc.chat.ChatFactory;
import de.atlasmc.chat.ChatUtil;
import de.atlasmc.chat.component.BaseComponent;
import de.atlasmc.chat.component.ChatComponent;
import de.atlasmc.chat.component.TextComponent;
import de.atlasmc.nbt.NBTException;
import de.atlasmc.nbt.TagType;
import de.atlasmc.nbt.io.NBTReader;
import de.atlasmc.nbt.io.NBTWriter;
import de.atlasmc.nbt.io.SNBTStringReader;

public class CoreChatFactory implements ChatFactory {

	@Override
	public Chat asChat(CharSequence snbt, CharSequence legacy) {
		return new CoreChat(snbt != null ? snbt.toString() : null, legacy != null ? legacy.toString() : null);
	}

	@Override
	public String legacyToSNBT(CharSequence text, char formatPrefix) {
		return legacyToComponent(text, formatPrefix).toSNBTText();
	}

	@Override
	public String snbtToLegacy(CharSequence snbt, char formatPrefix) {
		if (snbt.length() == 0 || snbt.charAt(0) != '{')
			return snbt.toString();
		return componentToLegacy(snbtToComponent(snbt), formatPrefix);
	}

	@Override
	public ChatComponent snbtToComponent(CharSequence nsbt) {
		Objects.requireNonNull(nsbt, "snbt");
		try (var reader = new SNBTStringReader(nsbt)) {
			return ChatComponent.NBT_CODEC.deserialize(reader);
		} catch (IOException e) {
			throw new NBTException("Error while parsing chat!", e);
		}
	}

	@Override
	public String componentToLegacy(ChatComponent component, char formatPrefix) {
		Objects.requireNonNull(component, "component");
		StringBuilder builder = new StringBuilder();
		buildLegacy(builder, component, Style.NONE, new Style[] { Style.NONE }, formatPrefix);
		return builder.toString();
	}
	
	/**
	 * Appends the text of the component and its children.
	 * Codes are only written if the style differs from the style active in the output.
	 * A changed style is always written in full because legacy formats can only be removed by a color or reset.
	 * @param parent style of the parent component
	 * @param active the style currently active in the output
	 */
	private void buildLegacy(StringBuilder builder, ChatComponent component, Style parent, Style[] active, char formatPrefix) {
		Style style = parent.apply(component);
		if (component instanceof TextComponent text) {
			String value = text.getValue();
			if (value != null && !value.isEmpty()) {
				if (!style.equals(active[0])) {
					writeLegacyStyle(builder, style, formatPrefix);
					active[0] = style;
				}
				builder.append(value);
			}
		}
		if (component.hasExtra()) {
			for (ChatComponent child : component.getExtra()) {
				buildLegacy(builder, child, style, active, formatPrefix);
			}
		}
	}
	
	private static void writeLegacyStyle(StringBuilder builder, Style style, char formatPrefix) {
		ColorValue color = style.color();
		if (color instanceof ChatColor chat) {
			builder.append(formatPrefix).append(chat.getFormatID());
		} else if (color != null) {
			builder.append(formatPrefix).append('#').append(String.format("%06x", color.asRGB() & 0xFFFFFF));
		} else {
			builder.append(formatPrefix).append(ChatColor.RESET.getFormatID());
		}
		if (style.bold())
			builder.append(formatPrefix).append(ChatColor.BOLD.getFormatID());
		if (style.italic())
			builder.append(formatPrefix).append(ChatColor.ITALIC.getFormatID());
		if (style.obfuscated())
			builder.append(formatPrefix).append(ChatColor.OBFUSCATED.getFormatID());
		if (style.strikethrough())
			builder.append(formatPrefix).append(ChatColor.STRIKETHROUGH.getFormatID());
		if (style.underlined())
			builder.append(formatPrefix).append(ChatColor.UNDERLINE.getFormatID());
	}

	/**
	 * Converts legacy text to a component.
	 * Each text segment becomes a sibling with the style active at its position.
	 * Like in legacy text a color resets all formats, formats accumulate and reset clears everything.
	 */
	@Override
	public ChatComponent legacyToComponent(CharSequence legacy, char formatPrefix) {
		final TextComponent base = new TextComponent("");
		final int length = legacy.length();
		final StringBuilder text = new StringBuilder();
		TextComponent current = new TextComponent();
		for (int i = 0; i < length; i++) {
			char c = legacy.charAt(i);
			if (c != formatPrefix) {
				text.append(c);
				continue;
			}
			if (i + 1 >= length) // dangling prefix at end
				break;
			char code = legacy.charAt(i + 1);
			ChatColor format = ChatColor.getByFormatID(code);
			Color hex = null;
			if (format == null && code == '#' && isHexColor(legacy, i + 2)) // invalid hex colors are handled as unknown code
				hex = Color.fromRGB(Integer.parseInt(legacy, i + 2, i + 8, 16));
			if (format == null && hex == null) { // unknown code drop prefix and code
				i++;
				continue;
			}
			if (text.length() > 0) { // finish current segment and continue with its style
				current.setValue(text.toString());
				base.addExtra(current);
				current = copyStyle(current);
				text.setLength(0);
			}
			if (format == null) { // hex color
				ChatColor.RESET.modify(current);
				current.setColor(hex);
				i += 7;
				continue;
			}
			switch (format) {
			case BOLD, ITALIC, OBFUSCATED, STRIKETHROUGH, UNDERLINE, RESET:
				format.modify(current);
				break;
			default: // colors reset formats
				ChatColor.RESET.modify(current);
				format.modify(current);
				break;
			}
			i++;
		}
		if (text.length() > 0) {
			current.setValue(text.toString());
			base.addExtra(current);
		}
		if (!base.hasExtra())
			return base;
		List<ChatComponent> extra = base.getExtra();
		if (extra.size() == 1)
			return extra.get(0);
		return base;
	}

	private static TextComponent copyStyle(TextComponent component) {
		return new TextComponent()
				.setColor(component.getColor())
				.setBold(component.isBold())
				.setItalic(component.isItalic())
				.setUnderlined(component.isUnderlined())
				.setStrikethrough(component.isStrikethrough())
				.setObfuscated(component.isObfuscated());
	}

	@Override
	public String snbtToRawText(String snbt) {
		ChatComponent comp = snbtToComponent(snbt);
		return componentToRawText(comp);
	}

	@Override
	public String legacyToRawText(String legacy, char formatPrefix) {
		if (legacy.length() == 0)
			return legacy;
		StringBuilder builder = new StringBuilder(legacy.length());
		for (int i = 0; i < legacy.length(); i++) {
			char c = legacy.charAt(i);
			if (c == formatPrefix) {
				if (i+1 >= legacy.length()) // Return because end is reached
					continue;
				c = legacy.charAt(++i);
				if (c == '#' && isHexColor(legacy, i + 1)) // hex color (bungee style hex colors prefix each digit and are skipped as codes)
					i+=6;
				continue;
			}
			builder.append(c);
		}
		return builder.toString();
	}

	/**
	 * Returns whether or not the 6 characters at the given index are a hex color
	 * @param text to check
	 * @param start index of the first digit
	 * @return true if valid hex color
	 */
	private static boolean isHexColor(CharSequence text, int start) {
		if (start + 6 > text.length())
			return false;
		for (int i = start; i < start + 6; i++) {
			if (Character.digit(text.charAt(i), 16) == -1)
				return false;
		}
		return true;
	}

	@Override
	public String componentToRawText(ChatComponent component) {
		Objects.requireNonNull(component, "component");
		StringBuilder builder = new StringBuilder();
		buildRawText(builder, component);
		return builder.toString();
	}
	
	private void buildRawText(StringBuilder builder, ChatComponent component) {	
		if (component instanceof TextComponent text) {
			builder.append(text.getValue());
		}
		if (component.hasExtra()) {
			for (ChatComponent child : component.getExtra()) {
				buildRawText(builder, child);
			}
		}
	}

	@Override
	public ChatComponent toComponent(Chat chat) {
		if (chat == null)
			return ChatComponent.empty();
		if (chat instanceof ChatComponent comp)
			return comp;
		if (chat.hasSNBT())
			return snbtToComponent(chat.toSNBTText());
		if (chat.hasLegacy())
			return legacyToComponent(chat.toLegacyText(), ChatUtil.DEFAULT_CHAT_FORMAT_PREFIX);
		return ChatComponent.empty();
	}

	@Override
	public String componentToConsole(ChatComponent component) {
		Objects.requireNonNull(component, "component");
		StringBuilder builder = new StringBuilder();
		buildConsole(builder, component, Style.NONE, new Style[] { Style.NONE });
		builder.append(ChatColor.RESET.asConsoleColor());
		return builder.toString();
	}
	
	/**
	 * Appends the text of the component and its children.
	 * Like {@link #buildLegacy(StringBuilder, ChatComponent, Style, Style[], char)} a changed style is written in full after a reset.
	 */
	private void buildConsole(StringBuilder builder, ChatComponent component, Style parent, Style[] active) {
		Style style = parent.apply(component);
		if (component instanceof TextComponent text) {
			String value = text.getValue();
			if (value != null && !value.isEmpty()) {
				if (!style.equals(active[0])) {
					writeConsoleStyle(builder, style);
					active[0] = style;
				}
				builder.append(value);
			}
		}
		if (component.hasExtra()) {
			for (ChatComponent child : component.getExtra()) {
				buildConsole(builder, child, style, active);
			}
		}
	}
	
	private static void writeConsoleStyle(StringBuilder builder, Style style) {
		builder.append(ChatColor.RESET.asConsoleColor());
		if (style.color() != null)
			builder.append(style.color().asConsoleColor());
		if (style.bold())
			builder.append(ChatColor.BOLD.asConsoleColor());
		if (style.italic())
			builder.append(ChatColor.ITALIC.asConsoleColor());
		if (style.obfuscated())
			builder.append(ChatColor.OBFUSCATED.asConsoleColor());
		if (style.strikethrough())
			builder.append(ChatColor.STRIKETHROUGH.asConsoleColor());
		if (style.underlined())
			builder.append(ChatColor.UNDERLINE.asConsoleColor());
	}

	@Override
	public Chat fromNBT(NBTReader reader) throws IOException {
		TagType type = reader.getType();
		if (type == TagType.STRING) {
			String text = reader.readStringTag();
			return ChatUtil.toChat(text);
		} else if (type == TagType.LIST) {
			type = reader.getListType();
			if (type != TagType.STRING)
				throw new NBTException("List was not of STRING type: " + type.name());
			reader.readNextEntry();
			ChatComponent comp = new BaseComponent();
			while (reader.getRestPayload() > 0) {
				String raw = reader.readStringTag();
				comp.addExtra(snbtToComponent(raw));
			}
			return comp;
		} else if (type == TagType.COMPOUND) {
			reader.readNextEntry();
			return ChatComponent.NBT_CODEC.deserialize(reader);
		} else {
			throw new NBTException("Unexpected element type: " + type.name());
		}
	}

	@Override
	public void toNBT(CharSequence key, Chat chat, NBTWriter writer) throws IOException {
		// a string tag is read as plain text so formatted text is always written as component
		ChatComponent comp = chat instanceof ChatComponent component ? component : chat.toComponent();
		writer.writeCompoundTag(key);
		ChatComponent.NBT_CODEC.serialize(comp, writer);
		writer.writeEndTag();
	}

	/**
	 * Effective style of a component including the style inherited from its parents
	 */
	private record Style(ColorValue color, boolean bold, boolean italic, boolean obfuscated, boolean strikethrough, boolean underlined) {
		
		static final Style NONE = new Style(null, false, false, false, false, false);
		
		/**
		 * Returns the style of the given component that is a child of a component with this style
		 * @param component child
		 * @return style of the child
		 */
		Style apply(ChatComponent component) {
			ColorValue color = component.getColor();
			if (color == ChatColor.RESET)
				return NONE;
			return new Style(color != null ? color : this.color, 
					bold || component.isBold(), 
					italic || component.isItalic(), 
					obfuscated || component.isObfuscated(), 
					strikethrough || component.isStrikethrough(), 
					underlined || component.isUnderlined());
		}
		
	}

}
