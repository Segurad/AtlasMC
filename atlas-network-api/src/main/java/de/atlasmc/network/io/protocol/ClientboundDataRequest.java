package de.atlasmc.network.io.protocol;

import de.atlasmc.io.DefaultPacketID;

@DefaultPacketID(packetID = AtlasPacket.CLIENT_DATA_REQUEST, definition = "data-request")
public class ClientboundDataRequest<T> extends AbstractPacketDataRequest<T> implements AtlasPacketClientbound {
	
	@Override
	public int getDefaultID() {
		return CLIENT_DATA_REQUEST;
	}
	
}
