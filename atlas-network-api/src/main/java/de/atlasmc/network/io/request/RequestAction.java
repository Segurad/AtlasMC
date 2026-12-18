package de.atlasmc.network.io.request;

import de.atlasmc.IDHolder;

public enum RequestAction implements IDHolder {

	/**
	 * Requests a object
	 */
	REQUEST(true),
	/**
	 * Requests and subscribes a object
	 */
	SUBSCRIBE(true),
	/**
	 * Subscribes a object but expects no result
	 */
	SUBSCRIBE_ONLY(false),
	/**
	 * Unsubscribes a object
	 */
	UNSUBSCRIBE(false),
	/**
	 * Update of a subscribed 
	 */
	UPDATE(true),
	/**
	 * Update if a object should be deleted
	 */
	DELETED(false);
	
	private final boolean payload;
	
	private RequestAction(boolean payload) {
		this.payload = payload;
	}
	
	@Override
	public int getID() {
		return ordinal();
	}
	
	/**
	 * Whether the requests response may have a payload
	 * @return true if payload
	 */
	public boolean hasPayload() {
		return payload;
	}
	
}
