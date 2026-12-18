package de.atlasmc.network.io.protocol;

import de.atlasmc.io.DefaultPacketID;

@DefaultPacketID(packetID = AtlasPacket.CLIENT_DATA_RESPONSE, definition = "data-response")
public class ClientboundDataResponse<T> extends AbstractPacketDataResponse<T> implements AtlasPacketClientbound {
	
	@Override
	public int getDefaultID() {
		return CLIENT_DATA_RESPONSE;
	}

}
