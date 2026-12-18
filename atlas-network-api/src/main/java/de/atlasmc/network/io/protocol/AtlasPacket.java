package de.atlasmc.network.io.protocol;

public interface AtlasPacket {

	public static final int
	CLIENT_NETWORK_STATS = 0x00,
	CLIENT_DATA_REQUEST = 0x01,
	CLIENT_DATA_RESPONSE = 0x02;
	
	public static final int
	SERVER_DATA_REQUEST = 0x00,
	SERVER_DATA_RESPONSE = 0x01;
	
}
