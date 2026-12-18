package de.atlasmc.io.connection;

import de.atlasmc.io.Packet;
import de.atlasmc.util.annotation.NotNull;
import de.atlasmc.util.annotation.ThreadSafe;
import de.atlasmc.util.pipeline.Pipeline;

@ThreadSafe
public interface PacketListenerPipeline extends Pipeline<PacketListener> {
	
	/**
	 * Handles a packet
	 * @param handler
	 * @param packet
	 * @return if the packet was handled or not
	 */
	boolean handlePacket(@NotNull ConnectionHandler handler, @NotNull Packet packet);
	
	boolean handlePacketSync(@NotNull ConnectionHandler handler, @NotNull Packet packet);
	
}
