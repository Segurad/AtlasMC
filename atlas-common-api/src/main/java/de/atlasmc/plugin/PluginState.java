package de.atlasmc.plugin;

/**
 * Lifecycle state of a {@link Plugin}.<br>
 * The transit states {@link #LOADING}, {@link #ENABLING}, {@link #DISABLING} and {@link #UNLOADING}
 * remain if the transition failed and indicate that the plugin may be partially initialized.
 */
public enum PluginState {

	/**
	 * Created but never loaded
	 */
	CREATED,
	LOADING,
	LOADED,
	ENABLING,
	ENABLED,
	DISABLING,
	/**
	 * Disabled but still loaded, may be enabled again
	 */
	DISABLED,
	UNLOADING,
	/**
	 * Unloaded, may be loaded again
	 */
	UNLOADED,
	/**
	 * Final state, a destroyed plugin can not be used any further
	 */
	DESTROYED;

	/**
	 * Returns whether or not the plugin is loaded.
	 * This includes {@link #LOADED}, {@link #ENABLING}, {@link #ENABLED}, {@link #DISABLING} and {@link #DISABLED}
	 * @return true if loaded
	 */
	public boolean isLoaded() {
		return switch (this) {
		case LOADED, ENABLING, ENABLED, DISABLING, DISABLED -> true;
		default -> false;
		};
	}

	/**
	 * Returns whether or not the plugin is {@link #ENABLED}
	 * @return true if enabled
	 */
	public boolean isEnabled() {
		return this == ENABLED;
	}

	/**
	 * Returns whether or not this is a transit state.
	 * A plugin remaining in a transit state failed during the transition.
	 * @return true if transit state
	 */
	public boolean isTransit() {
		return switch (this) {
		case LOADING, ENABLING, DISABLING, UNLOADING -> true;
		default -> false;
		};
	}

	/**
	 * Returns whether or not the plugin is {@link #DESTROYED}
	 * @return true if destroyed
	 */
	public boolean isDestroyed() {
		return this == DESTROYED;
	}

}
