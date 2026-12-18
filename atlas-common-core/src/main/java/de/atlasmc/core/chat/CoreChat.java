package de.atlasmc.core.chat;

import java.util.Objects;

import de.atlasmc.chat.Chat;
import de.atlasmc.chat.ChatUtil;
import de.atlasmc.chat.component.ChatComponent;
import de.atlasmc.util.CloneException;

public class CoreChat implements Chat {

	/**
	 * The text as given on construction, used for equality
	 */
	private final String snbt;
	private final String legacy;
	/**
	 * Lazily converted text
	 */
	private volatile String convertedSNBT;
	private volatile String convertedLegacy;

	public CoreChat(String snbt, String legacy) {
		if (snbt == null && legacy == null)
			throw new IllegalArgumentException("Only snbt or legacy may be null not both!");
		this.snbt = snbt;
		this.legacy = legacy;
	}

	@Override
	public String toLegacyText() {
		if (legacy != null)
			return legacy;
		String converted = convertedLegacy;
		if (converted == null)
			convertedLegacy = converted = ChatUtil.snbtToLegacy(snbt);
		return converted;
	}

	@Override
	public String toSNBTText() {
		if (snbt != null)
			return snbt;
		String converted = convertedSNBT;
		if (converted == null)
			convertedSNBT = converted = ChatUtil.legacyToSNBT(legacy);
		return converted;
	}

	@Override
	public String toText() {
		return snbt != null ? snbt : legacy;
	}

	@Override
	public String toString() {
		return toText();
	}

	@Override
	public int hashCode() {
		return Objects.hash(snbt, legacy);
	}

	@Override
	public boolean equals(Object obj) {
		if (this == obj)
			return true;
		if (obj == null || getClass() != obj.getClass())
			return false;
		CoreChat other = (CoreChat) obj;
		return Objects.equals(snbt, other.snbt) && Objects.equals(legacy, other.legacy);
	}

	@Override
	public boolean hasLegacy() {
		return legacy != null || convertedLegacy != null;
	}

	@Override
	public boolean hasSNBT() {
		return snbt != null || convertedSNBT != null;
	}

	@Override
	public CoreChat clone() {
		try {
			return (CoreChat) super.clone();
		} catch (CloneNotSupportedException e) {
			throw new CloneException(e);
		}
	}

	@Override
	public String toRawText() {
		if (snbt != null)
			return ChatUtil.snbtToRawText(snbt);
		return ChatUtil.legacyToRawText(legacy);
	}

	@Override
	public ChatComponent toComponent() {
		return ChatUtil.toComponent(this);
	}

	@Override
	public boolean isComponent() {
		return false;
	}

}
