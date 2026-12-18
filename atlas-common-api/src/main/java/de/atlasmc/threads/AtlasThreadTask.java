package de.atlasmc.threads;

import de.atlasmc.util.annotation.Nullable;

@FunctionalInterface
public interface AtlasThreadTask<T> {
	
	/**
	 * Called by the thread this tasked is registered.
	 * The given tick indicates the current tick of the thread or -1 if not called within tick e.g. shutdown or startup
	 * @param holder of the thread
	 * @param tick this task is executed on -1 if called while shutdown or startup
	 * @throws Exception
	 */
	void run(@Nullable T holder, int tick) throws Exception;

}
