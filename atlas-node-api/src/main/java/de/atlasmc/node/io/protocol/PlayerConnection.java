package de.atlasmc.node.io.protocol;

import java.util.Collection;
import java.util.List;

import org.joml.Vector3d;

import de.atlasmc.NamespacedKey;
import de.atlasmc.chat.Chat;
import de.atlasmc.chat.Messageable;
import de.atlasmc.io.connection.ConnectionHandler;
import de.atlasmc.network.AtlasNode;
import de.atlasmc.node.NodePlayer;
import de.atlasmc.node.Location;
import de.atlasmc.node.entity.Player;
import de.atlasmc.node.event.player.AsyncPlayerTickEndEvent;
import de.atlasmc.node.event.player.PlayerAnimationEvent;
import de.atlasmc.node.event.player.PlayerDiggingEvent;
import de.atlasmc.node.event.player.PlayerHeldItemChangeEvent;
import de.atlasmc.node.event.player.PlayerMoveEvent;
import de.atlasmc.node.event.player.PlayerToggleSneakEvent;
import de.atlasmc.node.event.player.PlayerToggleSprintEvent;
import de.atlasmc.node.io.protocol.cookie.CookieManager;
import de.atlasmc.node.io.socket.NodeSocket;
import de.atlasmc.node.recipe.BookType;
import de.atlasmc.node.recipe.Recipe;
import de.atlasmc.node.recipe.RecipeBook;
import de.atlasmc.node.server.InternalServer;
import de.atlasmc.plugin.channel.PluginChannelManager;
import de.atlasmc.util.annotation.InternalAPI;
import de.atlasmc.util.annotation.NotNull;
import de.atlasmc.util.annotation.Nullable;
import de.atlasmc.util.annotation.ThreadSafe;
import io.netty.util.concurrent.Future;
import io.netty.util.concurrent.GenericFutureListener;

public interface PlayerConnection extends Messageable {

	ProtocolAdapter getProtocolAdapter();
	
	ConnectionHandler getHandler();

	/**
	 * 
	 * @return the current server or null if not at this note
	 */
	@ThreadSafe
	InternalServer getLocalSever();
	
	/**
	 * Used to bind a {@link Player} Entity to this connection if the player is currently on this {@link AtlasNode}
	 * @param player
	 */
	void setPlayer(Player player);
	
	/**
	 * Returns the current {@link Player} Entity bound to this connection.
	 * In most context like Server this method should be safe to call. 
	 * This method throws a exception if no player is set to make it easier to find calls in improper context.
	 * If you need to access a the player in a context that is not guaranteed to provide a entity,
	 * either catch the exception or use {@link #hasPlayer()} to check if a player is bound
	 * @return player
	 * @throws IllegalStateException if not player is set
	 */
	@NotNull
	Player getPlayer();
	
	/**
	 * Returns whether or not a player entity is bound
	 * @return true if has player
	 */
	boolean hasPlayer();
	
	/**
	 * The node player associated with the connection
	 * @return
	 */
	NodePlayer getNodePlayer();
	
	/**
	 * Whether or not the last keep alive ping has a response
	 * @return true if response
	 */
	boolean hasKeepAliveResponse();
	
	/**
	 * The last time a keep alive confirmation was received
	 * @return time
	 */
	long getLastKeepAlive();
	
	/**
	 * Sends a keep alive to the client
	 */
	void sendKeepAlive();
	
	/**
	 * Sends a packet to the client.
	 * @param packet
	 */
	void sendPacked(PacketProtocol packet);
	
	/**
	 * Sends a packet to the client.
	 * The future will inform when the packet is send or failed.
	 * @param packet
	 * @param listener
	 */
	void sendPacket(PacketProtocol packet, GenericFutureListener<? extends Future<? super Void>> listener);

	/**
	 * 
	 * @return the current inventory id
	 */
	int getInventoryID();

	/**
	 * increments and returns the inventory id
	 * @return the new current inventory id
	 */
	int getNextInventoryID();

	/**
	 * Teleports the player and returns the id of the teleport
	 * @param x
	 * @param y
	 * @param z
	 * @param pitch
	 * @param yaw
	 * @param velocity
	 * @param flags
	 * @return teleport id
	 */
	int teleport(double x, double y, double z, float pitch, float yaw, Vector3d velocity, int flags);

	/**
	 * Teleports the player and returns the id of the teleport
	 * @param loc
	 * @param velocity
	 * @param flags
	 * @return
	 */
	int teleport(Location loc, Vector3d velocity, int flags);
	
	/**
	 * Returns the id of the last teleport
	 * @return teleport id
	 */
	int getTeleportID();
	
	/**
	 * Sets the last teleport of the client as confirmed
	 */
	void confirmTeleport();
	
	boolean isTeleportConfirmed();
	
	boolean hasClientLocationChanged();
	
	void setClientLocationChanged(boolean changed);
	
	/**
	 * Returns the last location the client send and marks it as unchanged
	 * @return location
	 */
	Location acceptClientLocation();
	
	/**
	 * Returns the last location the client send.
	 * Can be used for changes.
	 * @return
	 */
	Location getClientLocation();
	
	/**
	 * Returns all {@link RecipeBook}s of this player
	 * @return list of recipe books
	 */
	List<RecipeBook> getRecipeBooks();
	
	/**
	 * Returns the {@link RecipeBook} represented by the type
	 * @param type
	 * @return book
	 */
	RecipeBook getRecipeBook(BookType type);
	
	/**
	 * Unlock the given recipes. If the recipe isn't present it will be added to the player
	 * @param notify whether or not the player should receive a unlock notification
	 * @param recipes the recipes to unlock
	 */
	void unlockRecipes(boolean notify, Recipe... recipes);
	
	/**
	 * Locks the given recipes in the player's {@link RecipeBook} but it is still can be used
	 * @param recipes
	 */
	void lockRecipes(Recipe... recipes);
	
	/**
	 * Removes recipes from players access
	 * @param recipes
	 */
	void removeRecipes(Recipe... recipes);
	
	/**
	 * Adds recipes to players access
	 * @param recipes
	 */
	void addRecipes(Recipe... recipes);
	
	Collection<Recipe> getUnlockedRecipes();
	
	Collection<Recipe> getAvailableRecipes();
	
	PluginChannelManager getPluginChannelManager();

	/**
	 * Will disconnect the player form the network
	 * @param message
	 */
	void disconnect(Chat message);
	
	NodeSocket getSocket();
	
	/**
	 * Returns the currently open advancement tab of the player or null if none.
	 * @return tab or null
	 */
	@Nullable
	NamespacedKey getOpenAdvancementTab();
	
	/**
	 * Returns whether or not the player has a open advancement tab.
	 * @return true if open
	 */
	boolean hasOpenAdvancementTab();
	
	/**
	 * Sets the currently open advancement tab of this player or null to close.
	 * @param tab
	 * @param update true if should update to the client
	 */
	void setOpenAdvancementTab(@Nullable NamespacedKey tab, boolean update);

	PlayerAnimationEvent getEventAnimation();

	PlayerHeldItemChangeEvent getEventHeldItemChange();

	PlayerToggleSneakEvent getEventSneak();

	PlayerToggleSprintEvent getEventSprint();

	PlayerMoveEvent getEventMove();
	
	AsyncPlayerTickEndEvent getEventTickEnd();
	
	PlayerDiggingEvent getEventDigging();

	void confirmKeepAlive(long lastResponseTime);
	
	boolean isClientOnGround();
	
	/**
	 * Sets the selected trade index.
	 * Currently only the client may change the selected slot.
	 * Changing this without client input will cause a desync between server and client.
	 * @param trade
	 */
	@InternalAPI
	void setSelectedTrade(int trade);
	
	/**
	 * Returns the selected trade index or -1 if no trade selected
	 * @return index or -1
	 */
	int getSelectedTrade();
	
	/**
	 * Updates the on ground status send by the client
	 * @param onGround
	 */
	@InternalAPI
	void setClientOnGround(boolean onGround);
	
	boolean isClientPushWall();
	
	/**
	 * Updates the push wall status send by the client
	 * @param pushWall
	 */
	@InternalAPI
	void setClientPushWall(boolean pushWall);

	PlayerSettings getSettings();

	void setChunksPerTick(float chunksPerTick);
	
	float getChunksPerTick();
	
	/**
	 * Commands this client to change to configuration protocol
	 */
	void switchToConfiguration();
	
	/**
	 * Returns whether or not this client is in configuration
	 * @return true if in configuration
	 */
	boolean isInConfiguration();
	
	/**
	 * Returns whether or not a protocol change is in progress
	 * @return true if in change
	 */
	boolean isWaitingForProtocolChange();
	
	/**
	 * Changes the protocol to the new protocol
	 */
	void protocolChangeAcknowledged();

	@NotNull
	CookieManager getCookieManager();
	
}
