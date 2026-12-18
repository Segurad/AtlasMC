package de.atlasmc.node.util.palette;

import static de.atlasmc.io.PacketUtil.*;

import java.util.function.ToIntFunction;

import io.netty.buffer.ByteBuf;

/**
 * Palette implementation that remaps global ids to smaller ids
 * @param <E>
 */
public class IndirectPalette<E> extends AbstractIndirectPalette<E> {	

	public IndirectPalette(int minBitsPerEntry, int capacity, int maxBitsPerEntry, ToIntFunction<E> provider) {
		super(minBitsPerEntry, capacity, maxBitsPerEntry, provider);
	}
	
	public IndirectPalette(int minBitsPerEntry, int maxBitsPerEntry, Palette<E> palette) {
		super(minBitsPerEntry, maxBitsPerEntry, palette);
	}

	@Override
	public void write(ByteBuf buf) {
		buf.writeByte(values.getBitsPerValue());
		// write palette
		if (highestEntry < 0) {
			writeVarInt(0, buf);
		} else {
			writeVarInt(highestEntry+1, buf);
			for (int i = 0; i <= highestEntry; i++) {
				Entry<E> entry = valueToEntry.get(i);
				writeVarInt(entry != null ? entry.globalValue : 0,  buf);
			}
		}
		// write data
		final long[] values = this.values.array();
		writeVarInt(values.length, buf);
		for (long value : values) {
			buf.writeLong(value);
		}
	}
	
	@Override
	public long getSerializedSize() {
		int size = 1;
		size += getVarIntLength(size());
		for (Entry<E> entry : entryMap.values()) {
			size += getVarIntLength(entry.globalValue);
		}
		int missing = size() - getEntryCount();
		if (missing > 0) {
			size += 1 * missing;
		}
		long[] values = this.values.array();
		size += getVarIntLength(values.length);
		size += values.length * 8; // use max number of bytes to represent long values as varlong
		return size;
	}
	
}
