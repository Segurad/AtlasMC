package de.atlasmc.core.node.io.protocol;

import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Objects;

import org.joml.Vector3d;

import de.atlasmc.NamespacedKey;
import de.atlasmc.chat.Chat;
import de.atlasmc.core.node.plugin.channel.CorePlayerPluginChannelManager;
import de.atlasmc.core.node.recipe.CoreRecipeBook;
import de.atlasmc.io.Protocol;
import de.atlasmc.io.connection.ConnectionHandler;
import de.atlasmc.io.connection.ServerSocketConnectionHandler;
import de.atlasmc.network.player.AtlasPlayer;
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
import de.atlasmc.node.inventory.ItemStack;
import de.atlasmc.node.io.protocol.PacketProtocol;
import de.atlasmc.node.io.protocol.PlayerConnection;
import de.atlasmc.node.io.protocol.PlayerSettings;
import de.atlasmc.node.io.protocol.ProtocolAdapter;
import de.atlasmc.node.io.protocol.common.AbstractPacketCookieData;
import de.atlasmc.node.io.protocol.common.AbstractPacketCookieRequest;
import de.atlasmc.node.io.protocol.cookie.CookieClient;
import de.atlasmc.node.io.protocol.cookie.CookieManager;
import de.atlasmc.node.io.protocol.play.PacketOutDisconnect;
import de.atlasmc.node.io.protocol.play.PacketOutKeepAlive;
import de.atlasmc.node.io.protocol.play.PacketOutRecipeBookSettings;
import de.atlasmc.node.io.protocol.play.PacketOutSelectAdvancementTab;
import de.atlasmc.node.io.protocol.play.PacketOutStartConfiguration;
import de.atlasmc.node.io.protocol.play.PacketOutSynchronizePlayerPosition;
import de.atlasmc.node.io.protocol.play.PacketOutSystemChatMessage;
import de.atlasmc.node.io.socket.NodeSocket;
import de.atlasmc.node.recipe.BookType;
import de.atlasmc.node.recipe.Recipe;
import de.atlasmc.node.recipe.RecipeBook;
import de.atlasmc.node.server.InternalServer;
import de.atlasmc.plugin.channel.PluginChannelManager;
import de.atlasmc.util.annotation.ThreadSafe;
import de.atlasmc.util.enums.EnumUtil;
import io.netty.buffer.ByteBuf;
import io.netty.util.concurrent.Future;
import io.netty.util.concurrent.GenericFutureListener;

public class CorePlayerConnection implements PlayerConnection, CookieClient {
	
	private Player player;
	private final NodePlayer aplayer;
	private final ConnectionHandler connection;
	private InternalServer server;
	private final CookieManager cookieManager;
	private final PluginChannelManager pluginChannelManager;
	private final ProtocolAdapter protocol;
	private volatile boolean waitingForProtocolChange;
	
	private byte invID;
	private int teleportID;
	private boolean teleportConfirmed = true;
	private HashMap<Integer, ItemStack> dragItems;
	private NamespacedKey advancementTabID;
	
	// Client controlled values
	private final PlayerSettings settings;
	private final Location clientLocation;
	private boolean clientOnGround;
	private boolean clientPushWall;
	private boolean locationChanged;
	private float chunksPerTick;
	private int selectedTrade = -1;

	// Events
	private PlayerAnimationEvent eventAnimation;
	private PlayerMoveEvent eventMove;
	private PlayerDiggingEvent eventDigging;
	private PlayerHeldItemChangeEvent eventHeldItemChange;
	private PlayerToggleSneakEvent eventSneak;
	private PlayerToggleSprintEvent eventSprint;
	private AsyncPlayerTickEndEvent eventTickEnd;
	
	// Keep Alive
	private long lastKeepAlive; // the Time the last KeepAlive has been send or received
	private boolean keepAliveResponse;
	
	// Recipes
	private final List<RecipeBook> recipeBooks; // TODO update on changed (currently only when change in recipes)
	private List<Recipe> recipesUnlocked;
	private List<Recipe> recipesAvailable;
	
	
	public CorePlayerConnection(AtlasPlayer player, ConnectionHandler connection, ProtocolAdapter protocol, CookieManager cookies) {
		this.connection = Objects.requireNonNull(connection, "connection");
		this.protocol = Objects.requireNonNull(protocol, "protocol");
		this.clientLocation = new Location();
		this.aplayer = new CoreNodePlayer(this, player);
		this.settings = new PlayerSettings();
		this.pluginChannelManager = new CorePlayerPluginChannelManager(this);
		this.cookieManager = Objects.requireNonNull(cookies, "cookies");
		cookies.setClient(this);
		var values = EnumUtil.getValues(BookType.class);
		CoreRecipeBook[] recipeBooks = new CoreRecipeBook[values.size()];
		int index = 0;
		for (BookType type : values)
			recipeBooks[index++] = new CoreRecipeBook(type);
		this.recipeBooks = List.of(recipeBooks);
	}
	
	@Override
	public void updateCookie(NamespacedKey key, ByteBuf payload) {
		AbstractPacketCookieData packet;
		if (isInConfiguration()) {
			packet = new de.atlasmc.node.io.protocol.configuration.ClientboundStoreCookie();
		} else {
			packet = new de.atlasmc.node.io.protocol.play.ClientboundStoreCookie();
		}
		packet.key = key;
		packet.payload = payload;
		connection.sendPacket(packet);
	}
	
	@Override
	public void requestCookie(NamespacedKey key) {
		AbstractPacketCookieRequest packet;
		if (isInConfiguration()) {
			packet = new de.atlasmc.node.io.protocol.configuration.ClientboundCookieRequest();
		} else {
			packet = new de.atlasmc.node.io.protocol.play.PacketOutCookieRequest();
		}
		packet.key = key;
		connection.sendPacket(packet);
	}
	
	@Override
	public int getInventoryID() {
		return invID;
	}
	
	@Override
	public int getNextInventoryID() {
		return ++invID;
	}

	/**
	 * 
	 * @return the current server or null if not at this note
	 */
	@Override
	@ThreadSafe
	public synchronized InternalServer getLocalSever() {
		return server;
	}
	
	@Override
	public Player getPlayer() {
		var player = this.player;
		if (player == null)
			throw new IllegalStateException("No player bound!");
		return player;
	}
	
	@Override
	public boolean hasPlayer() {
		return player != null;
	}
	
	@Override
	public void setPlayer(Player player) {
		this.player = player;
		// Reinit all Events for the new PlayerEntity
		eventAnimation = new PlayerAnimationEvent(player, null);
		eventMove = new PlayerMoveEvent(player, player.getLocation(), player.getLocation());
		eventHeldItemChange = new PlayerHeldItemChangeEvent(player, 0);
		eventSneak = new PlayerToggleSneakEvent(player, false);
		eventSprint = new PlayerToggleSprintEvent(player, false);
		eventTickEnd = new AsyncPlayerTickEndEvent(player);
		eventDigging = new PlayerDiggingEvent(player, null, null, null);
	}

	@Override
	public NodePlayer getNodePlayer() {
		return aplayer;
	}

	@Override
	public boolean hasKeepAliveResponse() {
		return keepAliveResponse;
	}

	@Override
	public long getLastKeepAlive() {
		return lastKeepAlive;
	}

	@Override
	public void sendKeepAlive() {
		if (!hasKeepAliveResponse()) 
			return;
		lastKeepAlive = System.currentTimeMillis();
		keepAliveResponse = false;
		if (isInConfiguration()) {
			de.atlasmc.node.io.protocol.configuration.ClientboundKeepAlive packet = new de.atlasmc.node.io.protocol.configuration.ClientboundKeepAlive();
			packet.keepAliveID = lastKeepAlive;
			sendPacked(packet);
		} else {
			PacketOutKeepAlive packet = new PacketOutKeepAlive();
			packet.keepAliveID = lastKeepAlive;
			sendPacked(packet);
		}
	}
	
	@Override
	public void confirmKeepAlive(long lastResponseTime) {
		lastKeepAlive = lastResponseTime;
		keepAliveResponse = true;	
	}

	@Override
	public void sendPacked(PacketProtocol packet) {
		connection.sendPacket(packet);
	}
	
	@Override
	public void sendPacket(PacketProtocol packet, GenericFutureListener<? extends Future<? super Void>> listener) {
		connection.sendPacket(packet, listener);	
	}

	@Override
	public boolean hasClientLocationChanged() {
		return locationChanged;
	}
	
	@Override
	public void setClientLocationChanged(boolean changed) {
		this.locationChanged = changed;
	}

	@Override
	public Location acceptClientLocation() {
		locationChanged = false;
		return clientLocation;
	}
	
	@Override
	public Location getClientLocation() {
		return clientLocation;
	}
	
	@Override
	public int teleport(double x, double y, double z, float pitch, float yaw, Vector3d velocity, int flags) {
		PacketOutSynchronizePlayerPosition packet = new PacketOutSynchronizePlayerPosition();
		packet.x = x;
		packet.y = y;
		packet.z = z;
		packet.yaw = yaw;
		packet.pitch = pitch;
		packet.velocityX = velocity.x;
		packet.velocityY = velocity.y;
		packet.velocityZ = velocity.z;
		packet.teleportID = teleportID;
		packet.flags = flags;
		teleportConfirmed = false;
		sendPacked(packet);
		return teleportID++;
	}
	
	@Override
	public int teleport(Location loc, Vector3d velocity, int flags) {
		PacketOutSynchronizePlayerPosition packet = new PacketOutSynchronizePlayerPosition();
		packet.x = loc.x;
		packet.y = loc.y;
		packet.z = loc.z;
		packet.yaw = loc.yaw;
		packet.pitch = loc.pitch;
		packet.velocityX = velocity.x;
		packet.velocityY = velocity.y;
		packet.velocityZ = velocity.z;
		packet.teleportID = teleportID;
		packet.flags = flags;
		teleportConfirmed = false;
		sendPacked(packet);
		return teleportID++;
	}

	@Override
	public List<RecipeBook> getRecipeBooks() {
		return recipeBooks;
	}

	@Override
	public RecipeBook getRecipeBook(BookType type) {
		return recipeBooks.get(type.getID());
	}

	@Override
	public void unlockRecipes(boolean notify, Recipe... recipes) {
		// TODO implements
	}

	@Override
	public void lockRecipes(Recipe... recipes) {
		// TODO implement
	}
	
	private void setRecipeBookState(PacketOutRecipeBookSettings packet) {
		RecipeBook book = getRecipeBook(BookType.CRAFTING);
		packet.craftingOpen = book.isOpen();
		packet.craftingFilter = book.hasFilter();
		((CoreRecipeBook) book).setChanged(false);
		book = getRecipeBook(BookType.FURNACE);
		packet.smeltingOpen = book.isOpen();
		packet.smeltingFilter = book.hasFilter();
		((CoreRecipeBook) book).setChanged(false);
		book = getRecipeBook(BookType.BLAST_FURNACE);
		packet.blastFurnaceOpen = book.isOpen();
		packet.blastFurnaceFilter = book.hasFilter();
		((CoreRecipeBook) book).setChanged(false);
		book = getRecipeBook(BookType.SMOKER);
		packet.blastFurnaceOpen = book.isOpen();
		packet.blastFurnaceFilter = book.hasFilter();
		((CoreRecipeBook) book).setChanged(false);
	}

	@Override
	public void removeRecipes(Recipe... recipes) {
		for (Recipe recipe : recipes) {
			recipesAvailable.remove(recipe);
		}
		lockRecipes(recipes);
	}

	@Override
	public void addRecipes(Recipe... recipes) {
		// TODO implement
	}

	@Override
	public Collection<Recipe> getUnlockedRecipes() {
		if (recipesUnlocked == null)
			return List.of();
		return recipesUnlocked;
	}

	@Override
	public Collection<Recipe> getAvailableRecipes() {
		if (recipesAvailable == null)
			return List.of();
		return recipesAvailable;
	}

	@Override
	public int getTeleportID() {
		return teleportID - 1;
	}

	@Override
	public void confirmTeleport() {
		this.teleportConfirmed = true;	
	}

	@Override
	public boolean isTeleportConfirmed() {
		return teleportConfirmed;
	}

	@Override
	public PluginChannelManager getPluginChannelManager() {
		return pluginChannelManager;
	}
	
	@Override
	public CookieManager getCookieManager() {
		return cookieManager;
	}

	@Override
	public void disconnect(Chat message) {
		if (connection.isClosed())
			return;
		PacketOutDisconnect packet = new PacketOutDisconnect();
		packet.text = message;
		connection.sendPacket(packet, (_) -> {
			connection.close();
		});
	}

	@Override
	public NodeSocket getSocket() {
		return (NodeSocket) ((ServerSocketConnectionHandler) connection).getSocket();
	}

	@Override
	public PlayerAnimationEvent getEventAnimation() {
		return eventAnimation;
	}

	@Override
	public PlayerHeldItemChangeEvent getEventHeldItemChange() {
		return eventHeldItemChange;
	}

	@Override
	public NamespacedKey getOpenAdvancementTab() {
		return advancementTabID;
	}

	@Override
	public boolean hasOpenAdvancementTab() {
		return advancementTabID != null;
	}

	@Override
	public void setOpenAdvancementTab(NamespacedKey tab, boolean update) {
		advancementTabID = tab;
		if (!update)
			return;
		PacketOutSelectAdvancementTab packet = new PacketOutSelectAdvancementTab();
		packet.tabID = tab;
		sendPacked(packet);
	}

	@Override
	public PlayerToggleSneakEvent getEventSneak() {
		return eventSneak;
	}

	@Override
	public PlayerToggleSprintEvent getEventSprint() {
		return eventSprint;
	}

	@Override
	public PlayerMoveEvent getEventMove() {
		return eventMove;
	}
	
	@Override
	public AsyncPlayerTickEndEvent getEventTickEnd() {
		return eventTickEnd;
	}
	
	@Override
	public PlayerDiggingEvent getEventDigging() {
		return eventDigging;
	}

	@Override
	public boolean isClientOnGround() {
		return clientOnGround;
	}

	@Override
	public void setClientOnGround(boolean onGround) {
		this.clientOnGround = onGround;
	}
	
	@Override
	public boolean isClientPushWall() {
		return clientPushWall;
	}
	
	@Override
	public void setClientPushWall(boolean pushWall) {
		this.clientPushWall = pushWall;
	}

	@Override
	public PlayerSettings getSettings() {
		return settings;
	}

	@Override
	public void setChunksPerTick(float chunksPerTick) {
		this.chunksPerTick = chunksPerTick;
	}

	@Override
	public float getChunksPerTick() {
		return chunksPerTick;
	}

	@Override
	public synchronized void switchToConfiguration() {
		if (waitingForProtocolChange || isInConfiguration())
			return;
		waitingForProtocolChange = true;
		// TODO remove from server
		connection.sendPacket(new PacketOutStartConfiguration());
	}

	@Override
	public boolean isWaitingForProtocolChange() {
		return waitingForProtocolChange;
	}

	@Override
	public boolean isInConfiguration() {
		return connection.getProtocol() == protocol.getConfigurationProtocol();
	}

	@Override
	public synchronized void protocolChangeAcknowledged() {
		if (!waitingForProtocolChange)
			return;
		Protocol prot = isInConfiguration() ? protocol.getPlayProtocol() : protocol.getConfigurationProtocol();
		connection.setProtocol(prot);
		connection.getInboundListeners().addFirst("default", prot.createDefaultPacketListenerServerbound(this));
		waitingForProtocolChange = false;
	}

	@Override
	public void sendMessage(Chat chat, boolean overlay) {
		PacketOutSystemChatMessage packet = new PacketOutSystemChatMessage();
		packet.message = chat;
		packet.overlay = overlay;
		connection.sendPacket(packet);
	}

	@Override
	public void setSelectedTrade(int trade) {
		this.selectedTrade = trade;
	}

	@Override
	public int getSelectedTrade() {
		return selectedTrade;
	}

	@Override
	public ProtocolAdapter getProtocolAdapter() {
		return protocol;
	}

	@Override
	public ConnectionHandler getHandler() {
		return connection;
	}
	
	

}
