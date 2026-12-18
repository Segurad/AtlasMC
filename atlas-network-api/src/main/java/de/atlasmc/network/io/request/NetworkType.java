package de.atlasmc.network.io.request;

import java.util.Objects;
import java.util.UUID;

import de.atlasmc.NamespacedKey;
import de.atlasmc.NamespacedKey.Namespaced;
import de.atlasmc.network.AtlasNode;
import de.atlasmc.network.player.AtlasPlayer;
import de.atlasmc.network.server.Server;
import de.atlasmc.network.server.ServerGroup;
import de.atlasmc.network.socket.AtlasSocket;

/**
 * Central type for identifying objects within the atlas network.
 * Each type is versioned. The nodes should only support one version of each type. 
 * Compatibility is manages on the masters side. If a type is not supported the node will be unable to connect.
 * For custom network types provided by Plugins this should be treated the same in most cases. 
 * For lazy loaded Plugins that only load in specific cases e.g. Servers network types may be registered at any time and will be validated by the master.
 * If the master is unable to support a Plugins type the Plugin is responsible for handling it.
 * @param <T>
 */
public class NetworkType<T> implements Namespaced {
	
	public static final NetworkType<String>
	STRING = new NetworkType<>(NamespacedKey.literal("atlas:string"), 0);
	public static final NetworkType<UUID>
	UUID = new NetworkType<>(NamespacedKey.literal("atlas:uuid"), 0);
	public static final NetworkType<Integer>
	INT = new NetworkType<>(NamespacedKey.literal("atlas:int"), 0);
	
	public static final NetworkType<Server>
	SERVER = new NetworkType<>(NamespacedKey.literal("atlas:server"), 0);
	public static final NetworkType<ServerGroup>
	SERVER_GROUP = new NetworkType<>(NamespacedKey.literal("atlas:server-group"), 0);
	public static final NetworkType<AtlasPlayer>
	PLAYER = new NetworkType<>(NamespacedKey.literal("atlas:player"), 0);
	public static final NetworkType<AtlasNode>
	NODE = new NetworkType<>(NamespacedKey.literal("atlas:node"), 0);
	public static final NetworkType<AtlasSocket>
	SOCKET = new NetworkType<>(NamespacedKey.literal("atlas:socket"), 0);
	
	private final NamespacedKey key;
	private final int version;
	
	public NetworkType(NamespacedKey key, int version) {
		this.key = Objects.requireNonNull(key, "key");
		this.version = version;
	}

	@Override
	public NamespacedKey getNamespacedKey() {
		return key;
	}
	
	/**
	 * Version of this type used for protocol
	 * @return version
	 */
	public int getVersion() {
		return version;
	}

}
