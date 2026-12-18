package de.atlasmc.network.io.protocol;

import de.atlasmc.io.DefaultPacketID;

@DefaultPacketID(packetID = AtlasPacket.SERVER_DATA_REQUEST, definition = "data-request")
public class ServerboundDataRequest<T> extends AbstractPacketDataRequest<T> implements AtlasPacketServerbound {
	
	@Override
	public int getDefaultID() {
		return SERVER_DATA_REQUEST;
	}

}
