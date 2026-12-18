package de.atlasmc.network.io.protocol;

import de.atlasmc.io.DefaultPacketID;

@DefaultPacketID(packetID = AtlasPacket.SERVER_DATA_RESPONSE, definition = "data-response")
public class ServerboundDataResponse<T> extends AbstractPacketDataResponse<T> implements AtlasPacketServerbound {

	@Override
	public int getDefaultID() {
		return SERVER_DATA_RESPONSE;
	}
	
}
