package de.atlasmc.network.io.request;

public enum ResponseStatus {
	
	/**
	 * Request was successfully.
	 * This does not imply that data is present in the response.
	 */
	OK(false),
	/**
	 * The requested object was not found
	 */
	NOT_FOUND(false),
	/**
	 * A error occurred while handling the request.
	 * Message in {@link Response#getMessage()}
	 */
	ERROR(true),
	/**
	 * No permission for the requested object or request type
	 */
	NO_PERMISSION(true),
	/**
	 * Used for pushing unrequested updated
	 */
	PUSH(false),
	/**
	 * Unsupported request type
	 */
	UNSUPPORTED_TYPE(true),
	/**
	 * Unsupported query type
	 */
	UNSUPPORTED_QUERY_TYPE(true);
	
	private boolean error;
	
	private ResponseStatus(boolean error) {
		this.error = error;
	}
	
	public boolean isError() {
		return error;
	}

}
